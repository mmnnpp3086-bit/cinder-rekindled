package local.cinder.client;

import com.mojang.logging.LogUtils;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.common.NeoForge;
import org.patryk3211.powergrid.electricity.wire.BaseWireEntity;
import org.patryk3211.powergrid.electricity.wire.BlockWireEndpoint;
import org.patryk3211.powergrid.electricity.wire.HangingWireEntity;
import org.patryk3211.powergrid.electricity.wire.IWireEndpoint;
import org.slf4j.Logger;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Client half of {@link local.cinder.WireCleanup}.
 *
 * <p>1. A hanging wire the client still has although one of its end blocks is gone (three checks, 2 s apart)
 * is dropped from the client world.
 *
 * <p>2. Roxy's Power Grid compat ("see wires from further away") keeps its own copy of every wire that left
 * entity range, renders those copies while you are more than 64 blocks from the wire's middle, and saves them in
 * {@code saves/<world>/data/roxy-power-grid-<dim>.dat}. It only forgets a copy when it sees the server destroy that
 * wire, so a wire cut/broken while out of range stays forever as a ghost (the copies are no entities: invisible to
 * /kill and our commands). Here every Roxy copy whose end block is gone is removed from Roxy's cache (and so from
 * its save file), via reflection on {@code net.rasanovum.roxy.compat.RoxyPowerGridCompat}.
 */
public final class WireGhostClient {
    private static final Logger LOG = LogUtils.getLogger();
    private static final String ROXY_COMPAT = "net.rasanovum.roxy.compat.RoxyPowerGridCompat";
    private static final Map<Integer, Integer> MISSES = new HashMap<>();
    private static final Map<UUID, Integer> ROXY_MISSES = new HashMap<>();
    private static int tick;

    private static boolean roxyLooked;
    private static Field roxyWires, roxyStored, roxyPending, roxyDirty;

    private WireGhostClient() {}

    public static void init() {
        NeoForge.EVENT_BUS.addListener(WireGhostClient::onTick);
    }

    /** Destroyed wires to keep out of Roxy's cache for a while (Roxy may re-cache one when its removal arrives). */
    private static final Map<UUID, Integer> RECENT = new HashMap<>();

    private static void onTick(ClientTickEvent.Post event) {
        ++tick;
        if (!RECENT.isEmpty()) purgeRecent();
        if (tick % 40 != 0) return;
        ClientLevel level = Minecraft.getInstance().level;
        if (level == null) { MISSES.clear(); ROXY_MISSES.clear(); return; }

        Map<Integer, Integer> seen = new HashMap<>();
        List<HangingWireEntity> ghosts = new ArrayList<>();
        for (Entity e : level.entitiesForRendering()) {
            if (!(e instanceof HangingWireEntity wire) || wire.isRemoved()) continue;
            if (endIsAir(level, wire.getEndpoint1()) || endIsAir(level, wire.getEndpoint2())) {
                int misses = MISSES.getOrDefault(wire.getId(), 0) + 1;
                if (misses >= 3) ghosts.add(wire);
                else seen.put(wire.getId(), misses);
            }
        }
        for (HangingWireEntity wire : ghosts) {
            level.removeEntity(wire.getId(), Entity.RemovalReason.DISCARDED);
        }
        MISSES.clear();
        MISSES.putAll(seen);

        cleanRoxy(level);
    }

    private static boolean endIsAir(ClientLevel level, IWireEndpoint endpoint) {
        if (!(endpoint instanceof BlockWireEndpoint block) || block.getPos() == null) return false;
        BlockPos pos = block.getPos();
        if (!level.hasChunkAt(pos)) return false;
        return level.getBlockState(pos).isAir();
    }

    /** End block known to the client and no longer an electric block with that terminal. */
    private static boolean endGone(ClientLevel level, IWireEndpoint endpoint) {
        if (!(endpoint instanceof BlockWireEndpoint block) || block.getPos() == null) return false;
        BlockPos pos = block.getPos();
        if (!level.hasChunkAt(pos)) return false;
        if (level.getBlockState(pos).isAir()) return true;
        try {
            return !block.isValid(level);
        } catch (RuntimeException e) {
            return false;
        }
    }

    // ---------------------------------------------------------------- Roxy far-wire cache

    /** Server says a wire (or every wire on an anchor block) is gone: drop it from Roxy's cache right away. */
    @SuppressWarnings("unchecked")
    public static void forget(local.cinder.WireGonePayload payload) {
        if (!lookUpRoxy()) return;
        try {
            Map<UUID, Object> wires = (Map<UUID, Object>) roxyWires.get(null);
            Map<UUID, Object> stored = (Map<UUID, Object>) roxyStored.get(null);
            Map<UUID, Object> pending = (Map<UUID, Object>) roxyPending.get(null);
            List<UUID> remove = new ArrayList<>();
            if (!payload.byPos()) {
                remove.add(payload.uuid());
            } else {
                for (Map<UUID, Object> map : List.of(wires, pending)) {
                    for (Map.Entry<UUID, Object> e : map.entrySet()) {
                        if (e.getValue() instanceof BaseWireEntity w
                                && (at(w.getEndpoint1(), payload.pos()) || at(w.getEndpoint2(), payload.pos()))) {
                            remove.add(e.getKey());
                        }
                    }
                }
            }
            for (UUID uuid : remove) RECENT.put(uuid, tick + 200);
            boolean changed = false;
            for (UUID uuid : remove) {
                wires.remove(uuid);
                pending.remove(uuid);
                if (stored.remove(uuid) != null) changed = true;
            }
            if (changed) {
                roxyDirty.setBoolean(null, true);
                LOG.info("[cinder] removed {} wire(s) from Roxy's far-render cache ({})", remove.size(),
                        payload.byPos() ? "anchor " + payload.pos().toShortString() + " broken" : "wire destroyed");
            }
        } catch (ReflectiveOperationException | RuntimeException e) {
            LOG.warn("[cinder] cleaning Roxy's wire cache failed, giving up: {}", e.toString());
            roxyWires = null;
        }
    }

    @SuppressWarnings("unchecked")
    private static void purgeRecent() {
        RECENT.values().removeIf(until -> until < tick);
        if (RECENT.isEmpty() || !lookUpRoxy()) return;
        try {
            Map<UUID, Object> wires = (Map<UUID, Object>) roxyWires.get(null);
            Map<UUID, Object> stored = (Map<UUID, Object>) roxyStored.get(null);
            Map<UUID, Object> pending = (Map<UUID, Object>) roxyPending.get(null);
            boolean changed = false;
            for (UUID uuid : RECENT.keySet()) {
                wires.remove(uuid);
                pending.remove(uuid);
                if (stored.remove(uuid) != null) changed = true;
            }
            if (changed) roxyDirty.setBoolean(null, true);
        } catch (ReflectiveOperationException | RuntimeException e) {
            RECENT.clear();
        }
    }

    private static boolean at(IWireEndpoint endpoint, BlockPos pos) {
        return endpoint instanceof BlockWireEndpoint b && pos.equals(b.getPos());
    }

    private static boolean lookUpRoxy() {
        if (!roxyLooked) {
            roxyLooked = true;
            try {
                Class<?> c = Class.forName(ROXY_COMPAT);
                roxyWires = c.getDeclaredField("WIRES");
                roxyStored = c.getDeclaredField("STORED_WIRES");
                roxyPending = c.getDeclaredField("PENDING_WIRES");
                roxyDirty = c.getDeclaredField("storeDirty");
                for (Field f : new Field[]{roxyWires, roxyStored, roxyPending, roxyDirty}) f.setAccessible(true);
            } catch (ClassNotFoundException e) {
                roxyWires = null; // Roxy not installed
            } catch (ReflectiveOperationException | RuntimeException e) {
                LOG.warn("[cinder] Roxy found but its Power Grid wire cache could not be accessed: {}", e.toString());
                roxyWires = null;
            }
        }
        return roxyWires != null;
    }

    @SuppressWarnings("unchecked")
    private static void cleanRoxy(ClientLevel level) {
        if (!lookUpRoxy()) return;
        try {
            Map<UUID, Object> wires = (Map<UUID, Object>) roxyWires.get(null);
            Map<UUID, Object> stored = (Map<UUID, Object>) roxyStored.get(null);
            Map<UUID, Object> pending = (Map<UUID, Object>) roxyPending.get(null);
            if (wires == null || wires.isEmpty()) { ROXY_MISSES.clear(); return; }

            Map<UUID, Integer> seen = new HashMap<>();
            List<UUID> remove = new ArrayList<>();
            for (Iterator<Map.Entry<UUID, Object>> it = wires.entrySet().iterator(); it.hasNext(); ) {
                Map.Entry<UUID, Object> entry = it.next();
                if (!(entry.getValue() instanceof BaseWireEntity copy)) continue;
                if (endGone(level, copy.getEndpoint1()) || endGone(level, copy.getEndpoint2())) {
                    int misses = ROXY_MISSES.getOrDefault(entry.getKey(), 0) + 1;
                    if (misses >= 3) remove.add(entry.getKey());
                    else seen.put(entry.getKey(), misses);
                }
            }
            for (UUID uuid : remove) {
                wires.remove(uuid);
                pending.remove(uuid);
                stored.remove(uuid);
                LOG.info("[cinder] removed ghost wire {} from Roxy's far-render cache (end block gone)", uuid);
            }
            if (!remove.isEmpty()) roxyDirty.setBoolean(null, true); // Roxy rewrites its .dat on its next tick
            ROXY_MISSES.clear();
            ROXY_MISSES.putAll(seen);
        } catch (ReflectiveOperationException | RuntimeException e) {
            LOG.warn("[cinder] cleaning Roxy's wire cache failed, giving up: {}", e.toString());
            roxyWires = null;
        }
    }
}
