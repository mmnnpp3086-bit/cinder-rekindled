package local.cinder;

import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.logging.LogUtils;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import org.patryk3211.powergrid.electricity.wire.BlockWireEndpoint;
import org.patryk3211.powergrid.electricity.wire.HangingWireEntity;
import org.patryk3211.powergrid.electricity.wire.IWireEndpoint;
import org.slf4j.Logger;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Removes Power Grid hanging wires whose anchor block is gone. Power Grid only removes a wire when the
 * connector block itself tells the wire it was broken; that never happens when the wire entity was not
 * loaded/registered at that moment (long wires: the entity sits at the middle of the span, often in another,
 * unloaded or lazy chunk), or when the block was removed without the block noticing (WorldEdit, /fill).
 *
 * Every 2 s every loaded hanging wire is checked: if an end's chunk is loaded and there is no electric block
 * with that terminal any more, three checks in a row, the wire is removed and drops its items like a cut wire.
 * {@code /cinderwires [radius]} lists the wires the server knows near you, {@code /cinderwires purge [radius]}
 * removes every one of them with an end that is not valid right now (also ends in unloaded chunks).
 * The client additionally drops wires it still draws although their end block is air
 * ({@link local.cinder.client.WireGhostClient}). Registered only when Power Grid is installed.
 */
public final class WireCleanup {
    private static final Logger LOG = LogUtils.getLogger();
    private static final int INTERVAL = 40;
    private static final int MISSES_TO_REMOVE = 3;
    private static final Map<UUID, Integer> MISSES = new HashMap<>();

    private WireCleanup() {}

    public static void register() {
        NeoForge.EVENT_BUS.addListener(WireCleanup::onServerTick);
        NeoForge.EVENT_BUS.addListener(WireCleanup::registerCommand);
        NeoForge.EVENT_BUS.addListener(WireCleanup::onEntityLeave);
        NeoForge.EVENT_BUS.addListener(net.neoforged.bus.api.EventPriority.LOWEST, WireCleanup::onBlockBreak);
    }

    /** A wire entity destroyed (cut, block broken, our cleanup): tell every client in that dimension. */
    private static void onEntityLeave(net.neoforged.neoforge.event.entity.EntityLeaveLevelEvent event) {
        if (!(event.getLevel() instanceof ServerLevel level)) return;
        if (!(event.getEntity() instanceof org.patryk3211.powergrid.electricity.wire.BaseWireEntity wire)) return;
        Entity.RemovalReason reason = wire.getRemovalReason();
        if (reason == null || !reason.shouldDestroy()) return; // just unloaded
        broadcast(level, WireGonePayload.wire(wire.getUUID()));
    }

    /** A wire anchor broken by a player: its wires may not even be loaded, so tell clients the position. */
    private static void onBlockBreak(net.neoforged.neoforge.event.level.BlockEvent.BreakEvent event) {
        if (event.isCanceled() || !(event.getLevel() instanceof ServerLevel level)) return;
        // Wire anchors are Power Grid blocks (connectors and devices); avoid IElectric here (needs Create on the classpath).
        if (!"powergrid".equals(net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(event.getState().getBlock()).getNamespace())) return;
        broadcast(level, WireGonePayload.anchor(event.getPos()));
    }

    private static void broadcast(ServerLevel level, WireGonePayload payload) {
        for (net.minecraft.server.level.ServerPlayer p : level.players()) {
            if (p.connection != null && p.connection.hasChannel(WireGonePayload.TYPE)) {
                net.neoforged.neoforge.network.PacketDistributor.sendToPlayer(p, payload);
            }
        }
    }

    private static void onServerTick(ServerTickEvent.Post event) {
        if (event.getServer().getTickCount() % INTERVAL != 0) return;
        Map<UUID, Integer> seen = new HashMap<>();
        for (ServerLevel level : event.getServer().getAllLevels()) {
            List<HangingWireEntity> broken = new ArrayList<>();
            for (Entity e : level.getAllEntities()) {
                if (!(e instanceof HangingWireEntity wire) || wire.isRemoved()) continue;
                if (anchorMissing(level, wire.getEndpoint1(), false) || anchorMissing(level, wire.getEndpoint2(), false)) {
                    int misses = MISSES.getOrDefault(wire.getUUID(), 0) + 1;
                    if (misses >= MISSES_TO_REMOVE) broken.add(wire);
                    else seen.put(wire.getUUID(), misses);
                }
            }
            for (HangingWireEntity wire : broken) {
                LOG.info("[cinder] removing Power Grid wire without anchor at {} ({} -> {})",
                        wire.blockPosition(), describe(level, wire.getEndpoint1()), describe(level, wire.getEndpoint2()));
                wire.kill();
            }
        }
        MISSES.clear();
        MISSES.putAll(seen);
    }

    /**
     * True when the end has no electric block with that terminal. Without {@code evenUnloaded} only when we can
     * be sure, i.e. the end's chunk is loaded.
     */
    static boolean anchorMissing(Level level, IWireEndpoint endpoint, boolean evenUnloaded) {
        if (!(endpoint instanceof BlockWireEndpoint block)) return endpoint == null;
        BlockPos pos = block.getPos();
        if (pos == null) return true;
        if (!level.hasChunk(SectionPos.blockToSectionCoord(pos.getX()), SectionPos.blockToSectionCoord(pos.getZ()))) {
            return evenUnloaded;
        }
        return !block.isValid(level);
    }

    private static String describe(Level level, IWireEndpoint endpoint) {
        if (endpoint == null) return "none";
        if (!(endpoint instanceof BlockWireEndpoint block)) return endpoint.type().name();
        BlockPos pos = block.getPos();
        boolean loaded = level.hasChunk(SectionPos.blockToSectionCoord(pos.getX()), SectionPos.blockToSectionCoord(pos.getZ()));
        String state = !loaded ? "unloaded" : block.isValid(level) ? "ok" : "MISSING (" + level.getBlockState(pos).getBlock().getName().getString() + ")";
        return pos.getX() + " " + pos.getY() + " " + pos.getZ() + " " + state;
    }

    // ---------------------------------------------------------------- /cinderwires

    private static void registerCommand(RegisterCommandsEvent event) {
        event.getDispatcher().register(Commands.literal("cinderwires")
                .requires(src -> src.hasPermission(2))
                .executes(ctx -> list(ctx, 64))
                .then(Commands.argument("radius", IntegerArgumentType.integer(1, 30000000))
                        .executes(ctx -> list(ctx, IntegerArgumentType.getInteger(ctx, "radius"))))
                .then(Commands.literal("killid")
                        .then(Commands.argument("id", IntegerArgumentType.integer())
                                .executes(ctx -> killId(ctx, IntegerArgumentType.getInteger(ctx, "id")))))
                .then(Commands.literal("purge")
                        .executes(ctx -> purge(ctx, 64))
                        .then(Commands.argument("radius", IntegerArgumentType.integer(1, 30000000))
                                .executes(ctx -> purge(ctx, IntegerArgumentType.getInteger(ctx, "radius"))))));
    }

    private static List<HangingWireEntity> near(CommandSourceStack src, int radius) {
        Vec3 at = src.getPosition();
        List<HangingWireEntity> list = new ArrayList<>();
        for (Entity e : src.getLevel().getAllEntities()) {
            if (e instanceof HangingWireEntity wire && !wire.isRemoved() && touches(wire, at, radius)) list.add(wire);
        }
        return list;
    }

    /** Either end or the entity itself within the radius (horizontal). */
    private static boolean touches(HangingWireEntity wire, Vec3 at, int radius) {
        double r2 = (double) radius * radius;
        for (Vec3 p : new Vec3[]{wire.position(), wire.terminalPos1, wire.terminalPos2}) {
            if (p == null) continue;
            double dx = p.x - at.x, dz = p.z - at.z;
            if (dx * dx + dz * dz <= r2) return true;
        }
        return false;
    }

    private static int list(CommandContext<CommandSourceStack> ctx, int radius) {
        CommandSourceStack src = ctx.getSource();
        ServerLevel level = src.getLevel();
        List<HangingWireEntity> wires = near(src, radius);
        int total = 0;
        for (Entity e : level.getAllEntities()) if (e instanceof org.patryk3211.powergrid.electricity.wire.BaseWireEntity) total++;
        int all = total;
        src.sendSuccess(() -> Component.literal("Power Grid wire entities loaded in this dimension: " + all), false);
        src.sendSuccess(() -> Component.literal("Power Grid hanging wires on the server within " + radius + ": " + wires.size())
                .withStyle(ChatFormatting.GOLD), false);
        for (HangingWireEntity w : wires) {
            String line = BuiltinName.of(w) + " @ " + w.blockPosition().toShortString()
                    + " | " + describe(level, w.getEndpoint1()) + " | " + describe(level, w.getEndpoint2());
            src.sendSuccess(() -> Component.literal(line), false);
        }
        return wires.size();
    }

    /** Removes the wire entity with that network id (shown by /cinderwiresclient) in any dimension. */
    private static int killId(CommandContext<CommandSourceStack> ctx, int id) {
        CommandSourceStack src = ctx.getSource();
        for (ServerLevel level : src.getServer().getAllLevels()) {
            Entity e = level.getEntity(id);
            if (e instanceof org.patryk3211.powergrid.electricity.wire.BaseWireEntity) {
                String where = level.dimension().location() + " " + e.blockPosition().toShortString();
                LOG.info("[cinder] /cinderwires killid {} removed {} at {}", id, e.getClass().getSimpleName(), where);
                e.kill();
                src.sendSuccess(() -> Component.literal("Removed wire #" + id + " at " + where).withStyle(ChatFormatting.GOLD), true);
                return 1;
            }
        }
        src.sendFailure(Component.literal("The server has no wire entity #" + id + " (then it only exists on your client)."));
        return 0;
    }

    private static int purge(CommandContext<CommandSourceStack> ctx, int radius) {
        CommandSourceStack src = ctx.getSource();
        ServerLevel level = src.getLevel();
        int removed = 0;
        for (HangingWireEntity w : near(src, radius)) {
            if (anchorMissing(level, w.getEndpoint1(), true) || anchorMissing(level, w.getEndpoint2(), true)) {
                LOG.info("[cinder] /cinderwires purge removed wire at {} ({} -> {})",
                        w.blockPosition(), describe(level, w.getEndpoint1()), describe(level, w.getEndpoint2()));
                w.kill();
                removed++;
            }
        }
        int n = removed;
        src.sendSuccess(() -> Component.literal("Removed " + n + " wire(s) with a missing or unloaded end.")
                .withStyle(ChatFormatting.GOLD), true);
        return removed;
    }

    private static final class BuiltinName {
        static String of(HangingWireEntity w) {
            return w.getItem() == null ? "?" : net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(w.getItem()).getPath();
        }
    }
}
