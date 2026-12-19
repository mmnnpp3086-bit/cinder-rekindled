package local.cinder;

import local.cinder.mixin.ServerGamePacketListenerAccessor;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import org.patryk3211.powergrid.electricity.wire.HangingWireEntity;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

/**
 * Server side of wire sliding (Create wrench + Power Grid iron wire). While a player hangs on a wire:
 * no fall damage builds up, no "flying is not enabled" kick, and the server does not reject the move
 * when the player briefly passes through a pole at a wire junction (noPhysics).
 * Registered only when Power Grid is installed.
 */
public final class WireSlide {
    public static final String POWERGRID = "powergrid";
    private static final Set<UUID> HANGING = new HashSet<>();

    private WireSlide() {}

    public static void register() {
        NeoForge.EVENT_BUS.addListener(WireSlide::onPlayerTick);
        NeoForge.EVENT_BUS.addListener((PlayerEvent.PlayerLoggedOutEvent e) -> HANGING.remove(e.getEntity().getUUID()));
        NeoForge.EVENT_BUS.addListener((PlayerEvent.PlayerChangedDimensionEvent e) -> HANGING.remove(e.getEntity().getUUID()));
        NeoForge.EVENT_BUS.addListener((LivingDeathEvent e) -> HANGING.remove(e.getEntity().getUUID()));
    }

    static void setHanging(ServerPlayer player, boolean hanging) {
        player.resetFallDistance();
        if (hanging && nearIronWire(player)) {
            HANGING.add(player.getUUID());
        } else {
            HANGING.remove(player.getUUID());
            createPose(player, false);
        }
    }

    // Create's chain conveyor hanging pose: Create renders it for every player in ServerChainConveyorHandler's list
    // (synced to all clients, entries expire after 20 ticks), so we keep our sliding players in that list.
    private static java.lang.reflect.Method createTtl, createStop;
    private static boolean createLooked;

    private static void createPose(ServerPlayer player, boolean hanging) {
        if (!createLooked) {
            createLooked = true;
            try {
                Class<?> c = Class.forName("com.simibubi.create.content.kinetics.chainConveyor.ServerChainConveyorHandler");
                createTtl = c.getMethod("handleTTLPacket", Player.class);
                createStop = c.getMethod("handleStopRidingPacket", Player.class);
            } catch (ReflectiveOperationException | RuntimeException e) {
                createTtl = null;
            }
        }
        if (createTtl == null) return;
        try {
            (hanging ? createTtl : createStop).invoke(null, player);
        } catch (ReflectiveOperationException | RuntimeException e) {
            createTtl = null;
        }
    }

    private static void onPlayerTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        if (!HANGING.contains(player.getUUID())) return;
        if (player.isSpectator() || !player.isAlive() || (player.tickCount % 10 == 0 && !nearIronWire(player))) {
            HANGING.remove(player.getUUID());
            createPose(player, false);
            return;
        }
        createPose(player, true);
        player.resetFallDistance();
        // Player.tick resets noPhysics at its start; set here it holds while the next move packets are handled.
        player.noPhysics = true;
        if (player.connection != null) {
            ((ServerGamePacketListenerAccessor) player.connection).cinder$setAboveGroundTickCount(0);
        }
    }

    /** Anti-abuse: an iron wire must pass within a few blocks of the player's head. */
    private static boolean nearIronWire(Player player) {
        Vec3 head = player.getEyePosition();
        for (HangingWireEntity wire : WireCurve.wiresNear(player.level(), head, 4.0)) {
            WireCurve curve = WireCurve.of(wire);
            if (curve == null) continue;
            if (curve.point(curve.closestX(head)).distanceToSqr(head) < 4.0 * 4.0) return true;
        }
        return false;
    }
}
