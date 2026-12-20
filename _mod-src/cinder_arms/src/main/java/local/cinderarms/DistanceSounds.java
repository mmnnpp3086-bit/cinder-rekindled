package local.cinderarms;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

/** Gemeinsamer Versand für Shrieker und Glocke: Reichweite prüfen und je nach Entfernung mit Schallverzögerung senden. */
final class DistanceSounds {
    private record Pending(long due, ServerPlayer player, ServerLevel level, CustomPacketPayload payload) {}

    private static final List<Pending> PENDING = new ArrayList<>();
    private static long tick;

    private DistanceSounds() {}

    static void register() {
        NeoForge.EVENT_BUS.addListener(DistanceSounds::onServerTick);
    }

    static void send(ServerLevel level, Vec3 origin, double maxRange, Iterable<ServerPlayer> listeners, CustomPacketPayload payload) {
        for (ServerPlayer player : listeners) {
            double dist = player.getEyePosition().distanceTo(origin);
            if (dist > maxRange || !player.connection.hasChannel(payload.type())) continue;
            long delay = dist > GunSounds.NEAR_DISTANCE ? Math.round(dist / GunSounds.SPEED_OF_SOUND * 20.0) : 0;
            if (delay == 0) PacketDistributor.sendToPlayer(player, payload);
            else PENDING.add(new Pending(tick + delay, player, level, payload));
        }
    }

    private static void onServerTick(ServerTickEvent.Post event) {
        tick++;
        Iterator<Pending> it = PENDING.iterator();
        while (it.hasNext()) {
            Pending p = it.next();
            if (p.due() > tick) continue;
            it.remove();
            if (!p.player().isRemoved() && p.player().serverLevel() == p.level()) {
                PacketDistributor.sendToPlayer(p.player(), p.payload());
            }
        }
    }
}
