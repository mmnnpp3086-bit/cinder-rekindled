package local.shiprecorder;

import com.mojang.brigadier.arguments.DoubleArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.builder.RequiredArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.exceptions.DynamicCommandExceptionType;
import dev.ryanhcode.sable.api.command.SubLevelArgumentType;
import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import java.io.IOException;
import java.util.Locale;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import org.joml.Quaterniond;
import org.joml.Vector3d;

/**
 * /shiprec start &lt;ship&gt; &lt;route&gt;, stop &lt;ship&gt;, play &lt;ship&gt; &lt;route&gt; [once|loop] [recorded|here] [speed],
 * release &lt;ship&gt;, drop &lt;ship&gt;, plan ... (see {@link ShipPlanCommand}), delete &lt;route&gt;, list, status, compare &lt;a&gt; &lt;b&gt;. A ship is a Sable selector (@v = the one looked at) or its UUID.
 */
final class ShipRecorderCommand {
    static final DynamicCommandExceptionType ERROR = new DynamicCommandExceptionType(o -> Component.literal(o.toString()));
    /** Blocks per tick on the added stretch that closes a loop. */
    private static final double RETURN_SPEED = 0.4;

    static void register(RegisterCommandsEvent event) {
        LiteralArgumentBuilder<CommandSourceStack> root = Commands.literal("shiprec").requires(s -> s.hasPermission(2));
        root.then(Commands.literal("start").then(ship().then(
            Commands.argument("route", StringArgumentType.word()).executes(ShipRecorderCommand::start))));
        root.then(Commands.literal("stop").then(ship().executes(ShipRecorderCommand::stop)));
        root.then(Commands.literal("release").then(ship().executes(ShipRecorderCommand::release)));
        root.then(Commands.literal("delete").then(route("route").executes(ShipRecorderCommand::delete)));
        root.then(Commands.literal("list").executes(ShipRecorderCommand::list));
        root.then(Commands.literal("status").executes(ShipRecorderCommand::status));
        root.then(Commands.literal("compare").then(route("a").then(route("b").executes(ShipRecorderCommand::compare))));

        RequiredArgumentBuilder<CommandSourceStack, String> route = route("route");
        route.executes(ctx -> play(ctx, false, false, 1.0));
        for (boolean loop : new boolean[] {false, true}) {
            LiteralArgumentBuilder<CommandSourceStack> mode = Commands.literal(loop ? "loop" : "once");
            mode.executes(ctx -> play(ctx, loop, false, 1.0));
            for (boolean here : new boolean[] {false, true}) {
                mode.then(Commands.literal(here ? "here" : "recorded")
                    .executes(ctx -> play(ctx, loop, here, 1.0))
                    .then(Commands.argument("speed", DoubleArgumentType.doubleArg(0.05, 10.0))
                        .executes(ctx -> play(ctx, loop, here, DoubleArgumentType.getDouble(ctx, "speed")))));
            }
            route.then(mode);
        }
        root.then(ShipPlanCommand.build());
        root.then(Commands.literal("drop").then(ship().executes(ShipRecorderCommand::drop)));
        root.then(Commands.literal("play").then(ship().then(route)));
        event.getDispatcher().register(root);
    }

    static RequiredArgumentBuilder<CommandSourceStack, ?> ship() {
        return Commands.argument("ship", SubLevelArgumentType.singleSubLevel());
    }

    private static RequiredArgumentBuilder<CommandSourceStack, String> route(String argument) {
        return Commands.argument(argument, StringArgumentType.word())
            .suggests((ctx, builder) -> SharedSuggestionProvider.suggest(Route.list(ctx.getSource().getServer()), builder));
    }

    private static int start(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        ServerSubLevel ship = SubLevelArgumentType.getSingleSubLevel(ctx, "ship");
        String name = StringArgumentType.getString(ctx, "route");
        if (!Route.isValidName(name)) {
            throw ERROR.create("Route names may only use letters, digits, _ and -");
        }
        if (Route.exists(ctx.getSource().getServer(), name)
            || ShipRecorder.RECORDINGS.values().stream().anyMatch(r -> r.name.equals(name))) {
            throw ERROR.create("Route " + name + " already exists, pick another name");
        }
        if (ShipRecorder.RECORDINGS.containsKey(ship.getUniqueId())) {
            throw ERROR.create("This ship is already being recorded");
        }
        ShipRecorder.RECORDINGS.put(ship.getUniqueId(), new Recording(ship, name));
        return say(ctx, "Recording " + label(ship) + " as " + name + ". Stop with /shiprec stop");
    }

    private static int stop(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        ServerSubLevel ship = SubLevelArgumentType.getSingleSubLevel(ctx, "ship");
        Recording recording = ShipRecorder.RECORDINGS.get(ship.getUniqueId());
        if (recording == null) {
            throw ERROR.create("This ship is not being recorded");
        }
        if (recording.size() == 0) {
            throw ERROR.create("Nothing recorded yet, try again in a moment");
        }
        try {
            Route route = ShipRecorder.finish(ctx.getSource().getServer(), recording);
            return say(ctx, format("Saved route %s: %.1f s, %d poses", recording.name, route.size() / 20.0, route.size()));
        } catch (IOException e) {
            ShipRecorder.LOGGER.error("Could not save ship route {}", recording.name, e);
            throw ERROR.create("Could not save the route, see the server log");
        }
    }

    private static int play(CommandContext<CommandSourceStack> ctx, boolean loop, boolean here, double speed) throws CommandSyntaxException {
        ServerSubLevel ship = SubLevelArgumentType.getSingleSubLevel(ctx, "ship");
        String name = StringArgumentType.getString(ctx, "route");
        Route route = load(ctx, name);
        if (here) {
            route = route.startingAt(new Vector3d(ship.logicalPose().position()), new Quaterniond(ship.logicalPose().orientation()));
        } else if (!route.dimension().equals(ship.getLevel().dimension().location().toString())) {
            throw ERROR.create("Route " + name + " was recorded in " + route.dimension());
        }
        if (loop) {
            route = route.closed(RETURN_SPEED);
        }
        ShipRecorder.release(ship);
        ShipRecorder.startPlayback(new Playback(ship, name, route, loop, speed, 0.0));
        return say(ctx, format("%s flies route %s (%.1f s%s)", label(ship), name, (route.size() - 1) / 20.0 / speed, loop ? ", looping" : ""));
    }

    private static int release(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        ServerSubLevel ship = SubLevelArgumentType.getSingleSubLevel(ctx, "ship");
        if (!ShipRecorder.release(ship)) {
            throw ERROR.create("This ship is not flying a route");
        }
        return say(ctx, label(ship) + " is back under normal physics");
    }

    /** Lets the squads of all winches on a ship down, wherever it is. */
    private static int drop(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        ServerSubLevel ship = SubLevelArgumentType.getSingleSubLevel(ctx, "ship");
        var winches = RappelWinchBlockEntity.on(ship);
        if (winches.isEmpty()) {
            throw ERROR.create("There is no Rappel Winch on this ship");
        }
        winches.forEach(RappelWinchBlockEntity::startDrop);
        return say(ctx, "Dropping the squad from " + winches.size() + " winch(es)");
    }

    private static int delete(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        String name = StringArgumentType.getString(ctx, "route");
        if (!Route.exists(ctx.getSource().getServer(), name)) {
            throw ERROR.create("There is no route " + name);
        }
        try {
            Route.delete(ctx.getSource().getServer(), name);
        } catch (IOException e) {
            ShipRecorder.LOGGER.error("Could not delete ship route {}", name, e);
            throw ERROR.create("Could not delete route " + name + ", see the server log");
        }
        return say(ctx, "Deleted route " + name);
    }

    private static int list(CommandContext<CommandSourceStack> ctx) {
        var routes = Route.list(ctx.getSource().getServer());
        say(ctx, routes.isEmpty() ? "No routes recorded yet" : "Routes: " + String.join(", ", routes));
        return routes.size();
    }

    private static int status(CommandContext<CommandSourceStack> ctx) {
        for (Recording r : ShipRecorder.RECORDINGS.values()) {
            say(ctx, format("REC %s: %s, %.1f s", r.name, label(r.ship), r.size() / 20.0));
        }
        for (Playback p : ShipRecorder.PLAYBACKS.values()) {
            var pos = p.ship.logicalPose().position();
            say(ctx, format("PLAY %s: %s, %.1f / %.1f s%s, at %.2f %.2f %.2f", p.name, label(p.ship), p.seconds(), p.lengthSeconds(),
                p.state(), pos.x, pos.y, pos.z));
        }
        int count = ShipRecorder.RECORDINGS.size() + ShipRecorder.PLAYBACKS.size();
        if (count == 0) {
            say(ctx, "Nothing is being recorded or played");
        }
        return count;
    }

    /** Largest distance between two routes, with the start of b shifted by up to 10 ticks to line them up. */
    private static int compare(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        Route a = load(ctx, StringArgumentType.getString(ctx, "a"));
        Route b = load(ctx, StringArgumentType.getString(ctx, "b"));
        double best = Double.MAX_VALUE;
        double bestAngle = 0.0;
        int bestShift = 0;
        for (int shift = -10; shift <= 10; shift++) {
            double distance = 0.0;
            double angle = 0.0;
            int count = 0;
            for (int i = Math.max(0, -shift); i < a.size() && i + shift < b.size(); i++, count++) {
                distance = Math.max(distance, a.position(i, new Vector3d()).distance(b.position(i + shift, new Vector3d())));
                double dot = Math.abs(a.orientation(i, new Quaterniond()).dot(b.orientation(i + shift, new Quaterniond())));
                angle = Math.max(angle, Math.toDegrees(2.0 * Math.acos(Math.min(1.0, dot))));
            }
            if (count > 0 && distance < best) {
                best = distance;
                bestAngle = angle;
                bestShift = shift;
            }
        }
        return say(ctx, format("Largest deviation: %.5f blocks, %.4f degrees (shift %d ticks, %d and %d poses)",
            best, bestAngle, bestShift, a.size(), b.size()));
    }

    private static Route load(CommandContext<CommandSourceStack> ctx, String name) throws CommandSyntaxException {
        if (!Route.exists(ctx.getSource().getServer(), name)) {
            throw ERROR.create("There is no route " + name);
        }
        try {
            return Route.load(ctx.getSource().getServer(), name);
        } catch (IOException e) {
            ShipRecorder.LOGGER.error("Could not read ship route {}", name, e);
            throw ERROR.create("Could not read route " + name + ", see the server log");
        }
    }

    static String label(ServerSubLevel ship) {
        return ship.getName() != null ? ship.getName() : ship.getUniqueId().toString();
    }

    static String format(String pattern, Object... args) {
        return String.format(Locale.ROOT, pattern, args);
    }

    static int say(CommandContext<CommandSourceStack> ctx, String message) {
        ctx.getSource().sendSuccess(() -> Component.literal(message), true);
        return 1;
    }

    private ShipRecorderCommand() {
    }
}
