package local.cinder;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.ArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.suggestion.SuggestionProvider;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.event.RegisterCommandsEvent;

import javax.annotation.Nullable;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

/**
 * {@code //cinderzone} – marks and edits Cinder zones from the WorldEdit selection (//pos1, //pos2, //wand ...).
 *
 * <pre>
 * //cinderzone create &lt;name&gt; &lt;pvpadventure|savezone|pvpraid&gt; [team]   new zone from the selection
 * //cinderzone assign [name]                  give a zone the selected area (no name: the Banner Stone /
 *                                             team waystone inside the selection)
 * //cinderzone type &lt;name&gt; &lt;type&gt; [team]        change the zone type
 * //cinderzone attribute &lt;name&gt; [&lt;attribute&gt; on|off]  zone properties (ecological_succession; steal, on by default)
 * //cinderzone select &lt;name&gt;                  load a zone's area into the WorldEdit selection
 * //cinderzone reset &lt;name&gt;                   Banner Stone / waystone zone back to the default 32 blocks
 * //cinderzone remove &lt;name&gt;
 * //cinderzone list
 * //cinderzone here                           zones at your position
 * </pre>
 */
public final class ZoneCommand {
    private ZoneCommand() {}

    private static final SuggestionProvider<CommandSourceStack> ZONES = (ctx, builder) ->
            SharedSuggestionProvider.suggest(ZoneData.get(ctx.getSource().getServer()).zones().stream().map(ZoneData.Zone::name), builder);
    private static final SuggestionProvider<CommandSourceStack> TYPES = (ctx, builder) ->
            SharedSuggestionProvider.suggest(Arrays.stream(ZoneData.ZoneType.values()).map(ZoneData.ZoneType::id), builder);
    private static final SuggestionProvider<CommandSourceStack> ATTRIBUTES = (ctx, builder) ->
            SharedSuggestionProvider.suggest(Arrays.stream(ZoneData.ZoneAttribute.values()).map(ZoneData.ZoneAttribute::id), builder);
    private static final SuggestionProvider<CommandSourceStack> TEAMS = (ctx, builder) ->
            SharedSuggestionProvider.suggest(Arrays.stream(CinderTeam.values()).map(t -> t.name().toLowerCase(Locale.ROOT)), builder);

    static boolean hasWorldEdit() {
        return ModList.get().isLoaded("worldedit");
    }

    public static void register(RegisterCommandsEvent event) {
        CommandDispatcher<CommandSourceStack> dispatcher = event.getDispatcher();
        // WorldEdit-style double slash: the brigadier literal itself starts with "/"
        dispatcher.register(Commands.literal("/cinderzone")
                .requires(src -> src.hasPermission(2))
                .executes(ZoneCommand::help)
                .then(Commands.literal("create")
                        .then(Commands.argument("name", StringArgumentType.word())
                                .then(typeAndTeam(ctx -> create(ctx, null), ctx -> create(ctx, team(ctx))))))
                .then(Commands.literal("assign")
                        .executes(ctx -> assign(ctx, null))
                        .then(Commands.argument("name", StringArgumentType.word()).suggests(ZONES)
                                .executes(ctx -> assign(ctx, StringArgumentType.getString(ctx, "name")))))
                .then(Commands.literal("type")
                        .then(Commands.argument("name", StringArgumentType.word()).suggests(ZONES)
                                .then(typeAndTeam(ctx -> setType(ctx, null), ctx -> setType(ctx, team(ctx))))))
                .then(Commands.literal("attribute")
                        .then(Commands.argument("name", StringArgumentType.word()).suggests(ZONES)
                                .executes(ZoneCommand::listAttributes)
                                .then(Commands.argument("attribute", StringArgumentType.word()).suggests(ATTRIBUTES)
                                        .then(Commands.literal("on").executes(ctx -> setAttribute(ctx, true)))
                                        .then(Commands.literal("off").executes(ctx -> setAttribute(ctx, false))))))
                .then(Commands.literal("select")
                        .then(Commands.argument("name", StringArgumentType.word()).suggests(ZONES).executes(ZoneCommand::select)))
                .then(Commands.literal("reset")
                        .then(Commands.argument("name", StringArgumentType.word()).suggests(ZONES).executes(ZoneCommand::reset)))
                .then(Commands.literal("remove")
                        .then(Commands.argument("name", StringArgumentType.word()).suggests(ZONES).executes(ZoneCommand::remove)))
                .then(Commands.literal("list").executes(ZoneCommand::list))
                .then(Commands.literal("here").executes(ZoneCommand::here)));
    }

    private interface Run {
        int run(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException;
    }

    private static ArgumentBuilder<CommandSourceStack, ?> typeAndTeam(Run withoutTeam, Run withTeam) {
        return Commands.argument("type", StringArgumentType.word()).suggests(TYPES)
                .executes(withoutTeam::run)
                .then(Commands.argument("team", StringArgumentType.word()).suggests(TEAMS).executes(withTeam::run));
    }

    // ---------------------------------------------------------------- helpers

    private static int fail(CommandContext<CommandSourceStack> ctx, String message) {
        ctx.getSource().sendFailure(Component.literal(message));
        return 0;
    }

    private static void ok(CommandContext<CommandSourceStack> ctx, Component message) {
        ctx.getSource().sendSuccess(() -> message, true);
    }

    @Nullable
    private static CinderTeam team(CommandContext<CommandSourceStack> ctx) {
        String id = StringArgumentType.getString(ctx, "team");
        for (CinderTeam t : CinderTeam.values()) {
            if (t.name().equalsIgnoreCase(id) || t.teamName.equalsIgnoreCase(id)) return t;
        }
        return null;
    }

    private static boolean teamGiven(CommandContext<CommandSourceStack> ctx) {
        return ctx.getNodes().stream().anyMatch(n -> n.getNode().getName().equals("team"));
    }

    @Nullable
    private static WorldEditBridge.Selection selection(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        ServerPlayer player = ctx.getSource().getPlayerOrException();
        if (!hasWorldEdit()) {
            fail(ctx, "WorldEdit is not installed.");
            return null;
        }
        WorldEditBridge.Selection sel = WorldEditBridge.selection(player);
        if (sel == null) fail(ctx, "Select an area with WorldEdit first (//pos1 and //pos2 or //wand).");
        return sel;
    }

    private static MutableComponent describe(ZoneData.Zone zone) {
        ChatFormatting color = switch (zone.type()) {
            case SAVEZONE -> ChatFormatting.GREEN;
            case PVPADVENTURE -> ChatFormatting.GOLD;
            case WILD -> ChatFormatting.DARK_GREEN;
            case PVPRAID -> zone.team() != null ? zone.team().color : ChatFormatting.RED;
        };
        int dx = zone.max().getX() - zone.min().getX() + 1;
        int dy = zone.max().getY() - zone.min().getY() + 1;
        int dz = zone.max().getZ() - zone.min().getZ() + 1;
        MutableComponent c = Component.literal(zone.name()).withStyle(ChatFormatting.WHITE)
                .append(Component.literal(" " + zone.type().id()).withStyle(color));
        if (zone.team() != null) c.append(Component.literal(" " + zone.team().teamName).withStyle(zone.team().color));
        c.append(Component.literal(" " + zone.min().toShortString() + " -> " + zone.max().toShortString()
                + " (" + dx + "x" + dy + "x" + dz + ")").withStyle(ChatFormatting.GRAY));
        for (ZoneData.ZoneAttribute attribute : ZoneData.ZoneAttribute.values()) {
            boolean on = zone.has(attribute);
            if (on == attribute.defaultOn()) continue;
            c.append(Component.literal((on ? " +" : " -") + attribute.id()).withStyle(on ? ChatFormatting.DARK_AQUA : ChatFormatting.RED));
        }
        if (zone.anchor() != null) {
            String what = zone.anchorKind() == ZoneData.Anchor.BANNER_STONE ? "Banner Stone" : "Team Waystone";
            c.append(Component.literal(" [" + what + " " + zone.anchor().toShortString() + "]").withStyle(ChatFormatting.DARK_GRAY));
        }
        return c;
    }

    // ---------------------------------------------------------------- subcommands

    private static int help(CommandContext<CommandSourceStack> ctx) {
        String[] lines = {
                "//cinderzone create <name> <pvpadventure|savezone|pvpraid|wild> [team]",
                "//cinderzone assign [name]  - selection becomes the zone's area",
                "//cinderzone type <name> <type> [team]",
                "//cinderzone attribute <name> [ecological_succession|steal on|off]",
                "//cinderzone select <name> | reset <name> | remove <name>",
                "//cinderzone list | here"};
        ctx.getSource().sendSuccess(() -> Component.literal("Cinder zones (uses your WorldEdit selection):").withStyle(ChatFormatting.GOLD), false);
        for (String line : lines) ctx.getSource().sendSuccess(() -> Component.literal(line).withStyle(ChatFormatting.GRAY), false);
        return 1;
    }

    private static int create(CommandContext<CommandSourceStack> ctx, @Nullable CinderTeam team) throws CommandSyntaxException {
        String name = StringArgumentType.getString(ctx, "name").toLowerCase(Locale.ROOT);
        ZoneData.ZoneType type = ZoneData.ZoneType.byId(StringArgumentType.getString(ctx, "type"));
        if (!ZoneData.isValidName(name)) return fail(ctx, "Zone names may only use a-z, 0-9, _ and - (max 48).");
        if (type == null) return fail(ctx, "Unknown zone type. Use pvpadventure, savezone, pvpraid or wild.");
        if (teamGiven(ctx) && team == null) return fail(ctx, "Unknown team. Use blue, red, lime or orange.");
        WorldEditBridge.Selection sel = selection(ctx);
        if (sel == null) return 0;
        ZoneData data = ZoneData.get(ctx.getSource().getServer());
        if (type == ZoneData.ZoneType.PVPRAID && team == null) {
            // take the team from a team waystone inside the selection
            for (ZoneData.Zone z : data.anchoredInside(sel.dimension(), sel.min(), sel.max())) {
                if (z.anchorKind() == ZoneData.Anchor.TEAM_WAYSTONE && z.team() != null) {
                    team = z.team();
                    break;
                }
            }
            if (team == null) return fail(ctx, "pvpraid zones need a team: //cinderzone create " + name + " pvpraid <blue|red|lime|orange>");
        }
        ZoneData.Zone zone = data.create(name, type, team, sel.dimension(), sel.min(), sel.max());
        if (zone == null) return fail(ctx, "A zone called '" + name + "' already exists. Use //cinderzone assign " + name + " to change its area.");
        ok(ctx, Component.literal("Created zone ").withStyle(ChatFormatting.GREEN).append(describe(zone)));
        return 1;
    }

    private static int assign(CommandContext<CommandSourceStack> ctx, @Nullable String name) throws CommandSyntaxException {
        WorldEditBridge.Selection sel = selection(ctx);
        if (sel == null) return 0;
        ZoneData data = ZoneData.get(ctx.getSource().getServer());
        ZoneData.Zone zone;
        if (name != null) {
            zone = data.get(name);
            if (zone == null) return fail(ctx, "No zone called '" + name + "'.");
        } else {
            List<ZoneData.Zone> inside = data.anchoredInside(sel.dimension(), sel.min(), sel.max());
            if (inside.isEmpty()) {
                return fail(ctx, "No Banner Stone or Team Waystone inside the selection. Use //cinderzone assign <name> or create.");
            }
            if (inside.size() > 1) {
                return fail(ctx, "Several Banner Stones / Team Waystones in the selection ("
                        + String.join(", ", inside.stream().map(ZoneData.Zone::name).toList()) + "). Use //cinderzone assign <name>.");
            }
            zone = inside.get(0);
        }
        data.setArea(zone, sel.dimension(), sel.min(), sel.max());
        MutableComponent msg = Component.literal("Assigned selection to ").withStyle(ChatFormatting.GREEN).append(describe(zone));
        ok(ctx, msg);
        if (zone.anchor() != null && !zone.containsBlock(sel.dimension(), zone.anchor())) {
            ctx.getSource().sendSuccess(() -> Component.literal("Note: the zone's own block is outside the new area.")
                    .withStyle(ChatFormatting.YELLOW), false);
        }
        return 1;
    }

    private static int setType(CommandContext<CommandSourceStack> ctx, @Nullable CinderTeam team) {
        ZoneData data = ZoneData.get(ctx.getSource().getServer());
        String name = StringArgumentType.getString(ctx, "name");
        ZoneData.Zone zone = data.get(name);
        if (zone == null) return fail(ctx, "No zone called '" + name + "'.");
        ZoneData.ZoneType type = ZoneData.ZoneType.byId(StringArgumentType.getString(ctx, "type"));
        if (type == null) return fail(ctx, "Unknown zone type. Use pvpadventure, savezone, pvpraid or wild.");
        if (teamGiven(ctx) && team == null) return fail(ctx, "Unknown team. Use blue, red, lime or orange.");
        if (type == ZoneData.ZoneType.PVPRAID && team == null) team = zone.team();
        if (type == ZoneData.ZoneType.PVPRAID && team == null) {
            return fail(ctx, "pvpraid zones need a team: //cinderzone type " + zone.name() + " pvpraid <blue|red|lime|orange>");
        }
        data.setType(zone, type, team);
        ok(ctx, Component.literal("Changed zone ").withStyle(ChatFormatting.GREEN).append(describe(zone)));
        return 1;
    }

    private static int listAttributes(CommandContext<CommandSourceStack> ctx) {
        ZoneData.Zone zone = ZoneData.get(ctx.getSource().getServer()).get(StringArgumentType.getString(ctx, "name"));
        if (zone == null) return fail(ctx, "No zone called '" + StringArgumentType.getString(ctx, "name") + "'.");
        for (ZoneData.ZoneAttribute attribute : ZoneData.ZoneAttribute.values()) {
            boolean on = zone.has(attribute);
            ctx.getSource().sendSuccess(() -> Component.literal(attribute.id() + ": ").withStyle(ChatFormatting.GRAY)
                    .append(Component.literal(on ? "on" : "off").withStyle(on ? ChatFormatting.GREEN : ChatFormatting.RED)), false);
        }
        return 1;
    }

    private static int setAttribute(CommandContext<CommandSourceStack> ctx, boolean on) {
        ZoneData data = ZoneData.get(ctx.getSource().getServer());
        String name = StringArgumentType.getString(ctx, "name");
        ZoneData.Zone zone = data.get(name);
        if (zone == null) return fail(ctx, "No zone called '" + name + "'.");
        ZoneData.ZoneAttribute attribute = ZoneData.ZoneAttribute.byId(StringArgumentType.getString(ctx, "attribute"));
        if (attribute == null) return fail(ctx, "Unknown attribute. Use ecological_succession or steal.");
        boolean changed = data.setAttribute(zone, attribute, on);
        ok(ctx, Component.literal(changed ? (on ? "Enabled " : "Disabled ") + attribute.id() + " for "
                : attribute.id() + " was already " + (on ? "on" : "off") + " for ").withStyle(ChatFormatting.GREEN).append(describe(zone)));
        return changed ? 1 : 0;
    }

    private static int select(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        ServerPlayer player = ctx.getSource().getPlayerOrException();
        if (!hasWorldEdit()) return fail(ctx, "WorldEdit is not installed.");
        ZoneData.Zone zone = ZoneData.get(ctx.getSource().getServer()).get(StringArgumentType.getString(ctx, "name"));
        if (zone == null) return fail(ctx, "No zone called '" + StringArgumentType.getString(ctx, "name") + "'.");
        ServerLevel level = ctx.getSource().getServer().getLevel(zone.dimension());
        if (level == null) return fail(ctx, "The zone's dimension is not loaded.");
        WorldEditBridge.select(player, level, zone.min(), zone.max());
        ctx.getSource().sendSuccess(() -> Component.literal("Selected ").withStyle(ChatFormatting.GREEN).append(describe(zone)), false);
        return 1;
    }

    private static int reset(CommandContext<CommandSourceStack> ctx) {
        ZoneData data = ZoneData.get(ctx.getSource().getServer());
        ZoneData.Zone zone = data.get(StringArgumentType.getString(ctx, "name"));
        if (zone == null) return fail(ctx, "No zone called '" + StringArgumentType.getString(ctx, "name") + "'.");
        if (!data.resetArea(zone)) return fail(ctx, "Only Banner Stone / Team Waystone zones have a default area.");
        ok(ctx, Component.literal("Reset zone ").withStyle(ChatFormatting.GREEN).append(describe(zone)));
        return 1;
    }

    private static int remove(CommandContext<CommandSourceStack> ctx) {
        ZoneData data = ZoneData.get(ctx.getSource().getServer());
        String name = StringArgumentType.getString(ctx, "name");
        ZoneData.Zone zone = data.get(name);
        if (zone == null) return fail(ctx, "No zone called '" + name + "'.");
        data.remove(zone.name());
        ok(ctx, Component.literal("Removed zone " + zone.name()).withStyle(ChatFormatting.GREEN));
        if (zone.anchor() != null) {
            ctx.getSource().sendSuccess(() -> Component.literal("The block still exists; break and place it again to get a new default zone.")
                    .withStyle(ChatFormatting.YELLOW), false);
        }
        return 1;
    }

    private static int list(CommandContext<CommandSourceStack> ctx) {
        var zones = ZoneData.get(ctx.getSource().getServer()).zones();
        if (zones.isEmpty()) {
            ctx.getSource().sendSuccess(() -> Component.literal("No zones yet.").withStyle(ChatFormatting.GRAY), false);
            return 0;
        }
        ctx.getSource().sendSuccess(() -> Component.literal(zones.size() + " zone(s):").withStyle(ChatFormatting.GOLD), false);
        for (ZoneData.Zone zone : zones) {
            ctx.getSource().sendSuccess(() -> Component.literal(zone.dimension().location().getPath() + " ")
                    .withStyle(ChatFormatting.DARK_GRAY).append(describe(zone)), false);
        }
        return zones.size();
    }

    private static int here(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        ServerPlayer player = ctx.getSource().getPlayerOrException();
        int n = 0;
        for (ZoneData.Zone zone : ZoneData.get(ctx.getSource().getServer()).zones()) {
            if (zone.contains(player.level().dimension(), player.getX(), player.getY(), player.getZ())) {
                ctx.getSource().sendSuccess(() -> describe(zone), false);
                n++;
            }
        }
        if (n == 0) ctx.getSource().sendSuccess(() -> Component.literal("You are not in any zone.").withStyle(ChatFormatting.GRAY), false);
        return n;
    }
}
