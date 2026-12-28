package local.shiprecorder;

import static local.shiprecorder.ShipRecorderCommand.ERROR;
import static local.shiprecorder.ShipRecorderCommand.format;
import static local.shiprecorder.ShipRecorderCommand.label;
import static local.shiprecorder.ShipRecorderCommand.say;
import static local.shiprecorder.ShipRecorderCommand.ship;

import com.mojang.brigadier.arguments.DoubleArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.builder.RequiredArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import dev.ryanhcode.sable.api.command.SubLevelArgumentType;
import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import java.io.IOException;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.commands.arguments.coordinates.Vec3Argument;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaterniond;
import org.joml.Quaterniondc;
import org.joml.Vector3d;

/**
 * /shiprec plan add &lt;plan&gt; &lt;ship&gt; (its current position), addpos &lt;plan&gt; &lt;pos&gt; [yaw [pitch roll]], hover &lt;plan&gt; &lt;seconds&gt;, drop &lt;plan&gt;
 * (both for the last point), undo, show, delete, fly &lt;ship&gt; &lt;plan&gt; [speed] [shake] [once|loop].
 */
final class ShipPlanCommand {
    private static final double SPEED = 14.0;
    private static final double SHAKE = 1.0;

    private interface Edit {
        String apply(FlightPlan plan) throws CommandSyntaxException;
    }

    static LiteralArgumentBuilder<CommandSourceStack> build() {
        LiteralArgumentBuilder<CommandSourceStack> root = Commands.literal("plan");
        root.then(Commands.literal("add").then(plan().then(ship().executes(ShipPlanCommand::add))));
        root.then(Commands.literal("addpos").then(plan().then(Commands.argument("pos", Vec3Argument.vec3())
            .executes(ctx -> addPos(ctx, 0))
            .then(angle("yaw").executes(ctx -> addPos(ctx, 1))
                .then(angle("pitch").then(angle("roll").executes(ctx -> addPos(ctx, 3))))))));
        root.then(Commands.literal("hover").then(plan().then(Commands.argument("seconds", DoubleArgumentType.doubleArg(0.0, 600.0))
            .executes(ctx -> edit(ctx, plan -> {
                double seconds = DoubleArgumentType.getDouble(ctx, "seconds");
                FlightPlan.Point last = plan.points.removeLast();
                plan.points.add(new FlightPlan.Point(last.position(), last.orientation(), seconds, last.drop()));
                return format("The ship hovers %.1f s at point %d", seconds, plan.points.size());
            })))));
        root.then(Commands.literal("drop").then(plan().executes(ctx -> edit(ctx, plan -> {
            FlightPlan.Point last = plan.points.removeLast();
            plan.points.add(new FlightPlan.Point(last.position(), last.orientation(), last.stop(), true));
            return "The squad ropes down at point " + plan.points.size();
        }))));
        root.then(Commands.literal("undo").then(plan().executes(ctx -> edit(ctx, plan -> {
            plan.points.removeLast();
            return "Removed the last point, " + plan.points.size() + " left";
        }))));
        root.then(Commands.literal("show").then(plan().executes(ShipPlanCommand::show)));
        root.then(Commands.literal("list").executes(ctx -> {
            var plans = FlightPlan.list(ctx.getSource().getServer());
            say(ctx, plans.isEmpty() ? "No flight plans yet" : "Flight plans: " + String.join(", ", plans));
            return plans.size();
        }));
        root.then(Commands.literal("delete").then(plan().executes(ShipPlanCommand::delete)));
        var shake = Commands.argument("shake", DoubleArgumentType.doubleArg(0.0, 5.0)).executes(ctx -> fly(ctx, get(ctx, "speed"), get(ctx, "shake"), false));
        shake.then(Commands.literal("once").executes(ctx -> fly(ctx, get(ctx, "speed"), get(ctx, "shake"), false)));
        shake.then(Commands.literal("loop").executes(ctx -> fly(ctx, get(ctx, "speed"), get(ctx, "shake"), true)));
        root.then(Commands.literal("fly").then(ship().then(plan()
            .executes(ctx -> fly(ctx, SPEED, SHAKE, false))
            .then(Commands.argument("speed", DoubleArgumentType.doubleArg(0.5, 60.0))
                .executes(ctx -> fly(ctx, get(ctx, "speed"), SHAKE, false))
                .then(shake)))));
        return root;
    }

    private static RequiredArgumentBuilder<CommandSourceStack, Double> angle(String name) {
        return Commands.argument(name, DoubleArgumentType.doubleArg(-360.0, 360.0));
    }

    static Quaterniond orientation(double yaw, double pitch, double roll) {
        return new Quaterniond().rotationYXZ(-Math.toRadians(yaw), Math.toRadians(pitch), Math.toRadians(roll));
    }

    /** Yaw, pitch and roll in degrees, the reverse of {@link #orientation}. */
    static Vector3d angles(Quaterniondc orientation) {
        Vector3d euler = orientation.getEulerAnglesYXZ(new Vector3d());
        return new Vector3d(-Math.toDegrees(euler.y), Math.toDegrees(euler.x), Math.toDegrees(euler.z));
    }

    private static double get(CommandContext<CommandSourceStack> ctx, String argument) {
        return DoubleArgumentType.getDouble(ctx, argument);
    }

    private static RequiredArgumentBuilder<CommandSourceStack, String> plan() {
        return Commands.argument("plan", StringArgumentType.word())
            .suggests((ctx, builder) -> SharedSuggestionProvider.suggest(FlightPlan.list(ctx.getSource().getServer()), builder));
    }

    private static int add(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        ServerSubLevel ship = SubLevelArgumentType.getSingleSubLevel(ctx, "ship");
        return append(ctx, new Vector3d(ship.logicalPose().position()), new Quaterniond(ship.logicalPose().orientation()));
    }

    private static int addPos(CommandContext<CommandSourceStack> ctx, int angles) throws CommandSyntaxException {
        Vec3 pos = Vec3Argument.getVec3(ctx, "pos");
        Quaterniond orientation = angles == 0 ? null
            : orientation(get(ctx, "yaw"), angles == 3 ? get(ctx, "pitch") : 0.0, angles == 3 ? get(ctx, "roll") : 0.0);
        return append(ctx, new Vector3d(pos.x, pos.y, pos.z), orientation);
    }

    /** @param orientation null to keep that of the point before */
    private static int append(CommandContext<CommandSourceStack> ctx, Vector3d position, Quaterniond orientation) throws CommandSyntaxException {
        String name = StringArgumentType.getString(ctx, "plan");
        if (!Route.isValidName(name)) {
            throw ERROR.create("Plan names may only use letters, digits, _ and -");
        }
        MinecraftServer server = ctx.getSource().getServer();
        String dimension = ctx.getSource().getLevel().dimension().location().toString();
        FlightPlan plan = FlightPlan.exists(server, name) ? load(server, name) : new FlightPlan(dimension);
        if (!plan.dimension.equals(dimension)) {
            throw ERROR.create("Plan " + name + " belongs to " + plan.dimension);
        }
        if (orientation == null) {
            orientation = plan.points.isEmpty() ? new Quaterniond() : new Quaterniond(plan.points.getLast().orientation());
        }
        plan.points.add(new FlightPlan.Point(position, orientation, 0.0, false));
        save(server, name, plan);
        return say(ctx, format("Point %d of %s: %.1f %.1f %.1f", plan.points.size(), name, position.x, position.y, position.z));
    }

    private static int edit(CommandContext<CommandSourceStack> ctx, Edit edit) throws CommandSyntaxException {
        String name = StringArgumentType.getString(ctx, "plan");
        FlightPlan plan = load(ctx.getSource().getServer(), name);
        if (plan.points.isEmpty()) {
            throw ERROR.create("Plan " + name + " has no points");
        }
        String message = edit.apply(plan);
        save(ctx.getSource().getServer(), name, plan);
        return say(ctx, message);
    }

    private static int show(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        String name = StringArgumentType.getString(ctx, "plan");
        FlightPlan plan = load(ctx.getSource().getServer(), name);
        say(ctx, "Plan " + name + " in " + plan.dimension + ":");
        for (int i = 0; i < plan.points.size(); i++) {
            FlightPlan.Point p = plan.points.get(i);
            say(ctx, format("  %d: %.1f %.1f %.1f%s%s", i + 1, p.position().x, p.position().y, p.position().z,
                p.stop() > 0.0 ? format(", hover %.1f s", p.stop()) : "", p.drop() ? ", squad drop" : ""));
        }
        return plan.points.size();
    }

    private static int delete(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        String name = StringArgumentType.getString(ctx, "plan");
        load(ctx.getSource().getServer(), name);
        try {
            FlightPlan.delete(ctx.getSource().getServer(), name);
        } catch (IOException e) {
            ShipRecorder.LOGGER.error("Could not delete flight plan {}", name, e);
            throw ERROR.create("Could not delete plan " + name + ", see the server log");
        }
        return say(ctx, "Deleted plan " + name);
    }

    private static int fly(CommandContext<CommandSourceStack> ctx, double speed, double shake, boolean loop) throws CommandSyntaxException {
        ServerSubLevel ship = SubLevelArgumentType.getSingleSubLevel(ctx, "ship");
        String name = StringArgumentType.getString(ctx, "plan");
        FlightPlan plan = load(ctx.getSource().getServer(), name);
        if (plan.points.size() < 2) {
            throw ERROR.create("Plan " + name + " needs at least two points");
        }
        if (!plan.dimension.equals(ship.getLevel().dimension().location().toString())) {
            throw ERROR.create("Plan " + name + " belongs to " + plan.dimension);
        }
        Route route = plan.toRoute(speed);
        if (loop) {
            route = route.closed(speed / 20.0);
        }
        ShipRecorder.release(ship);
        ShipRecorder.startPlayback(new Playback(ship, name, route, loop, 1.0, shake));
        return say(ctx, format("%s flies plan %s (%.1f s without stops%s)", label(ship), name, (route.size() - 1) / 20.0, loop ? ", looping" : ""));
    }

    private static FlightPlan load(MinecraftServer server, String name) throws CommandSyntaxException {
        if (!FlightPlan.exists(server, name)) {
            throw ERROR.create("There is no plan " + name);
        }
        try {
            return FlightPlan.load(server, name);
        } catch (IOException e) {
            ShipRecorder.LOGGER.error("Could not read flight plan {}", name, e);
            throw ERROR.create("Could not read plan " + name + ", see the server log");
        }
    }

    private static void save(MinecraftServer server, String name, FlightPlan plan) throws CommandSyntaxException {
        try {
            plan.save(server, name);
        } catch (IOException e) {
            ShipRecorder.LOGGER.error("Could not save flight plan {}", name, e);
            throw ERROR.create("Could not save plan " + name + ", see the server log");
        }
    }

    private ShipPlanCommand() {
    }
}
