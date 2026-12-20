package local.cinderarms;

import com.mojang.brigadier.arguments.IntegerArgumentType;
import java.util.List;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.PlayLevelSoundEvent;
import net.neoforged.neoforge.event.RegisterCommandsEvent;

/**
 * Creates Desk Bell über die Distanz-Sound-Engine: Der Server fängt Creates Glockensound ab und
 * schickt stattdessen jedem Spieler innerhalb von MAX_RANGE ein BellPayload. Lautstärke und Hall regelt der
 * Client (client.BellSound). Gilt für jedes Läuten: Hand, Deployer und Aufzug.
 */
public final class BellSounds {
    /** Hörweite in Blöcken. */
    public static final double MAX_RANGE = 64;

    private static final ResourceLocation CREATE_BELL = ResourceLocation.fromNamespaceAndPath("create", "desk_bell");
    /** Tonhöhe, mit der Create die Glocke spielt. */
    private static final float PITCH = 1.0f;

    private BellSounds() {}

    public static void register() {
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, BellSounds::onPlaySound);
        NeoForge.EVENT_BUS.addListener(BellSounds::onRegisterCommands);
    }

    private static void onPlaySound(PlayLevelSoundEvent.AtPosition event) {
        if (event.getSound() == null) return;
        if (!event.getSound().value().getLocation().equals(CREATE_BELL)) return;
        if (!(event.getLevel() instanceof ServerLevel level)) {
            // Create spielt die Glocke beim Läutenden zusätzlich lokal ab: stumm, wenn der Server unser Paket schickt.
            if (local.cinderarms.client.BellSound.serverSendsBells()) event.setCanceled(true);
            return;
        }
        event.setCanceled(true);
        Vec3 origin = event.getPosition();
        // Glocke auf einem Schiff: Blockposition -> echte Position in der Welt.
        if (ModList.get().isLoaded("sable")) origin = SableShips.toWorld(level, origin);
        emit(level, origin, event.getNewPitch(), level.players());

        // Clients ohne das Paket hören weiter den normalen Glockensound.
        float range = event.getSound().value().getRange(event.getNewVolume());
        long seed = level.getRandom().nextLong();
        for (ServerPlayer player : level.players()) {
            if (player.connection.hasChannel(BellPayload.TYPE) || player.position().distanceTo(origin) > range) continue;
            player.connection.send(new ClientboundSoundPacket(event.getSound(), event.getSource(),
                    origin.x, origin.y, origin.z, event.getNewVolume(), event.getNewPitch(), seed));
        }
    }

    private static void emit(ServerLevel level, Vec3 origin, float pitch, Iterable<ServerPlayer> listeners) {
        DistanceSounds.send(level, origin, MAX_RANGE, listeners,
                new BellPayload(origin.x, origin.y, origin.z, pitch, level.getRandom().nextLong()));
    }

    /** Test: /cinderbell <distance> spielt nur dir die Glocke aus dieser Entfernung in Blickrichtung vor. */
    private static void onRegisterCommands(RegisterCommandsEvent event) {
        event.getDispatcher().register(Commands.literal("cinderbell").requires(s -> s.hasPermission(2))
                .then(Commands.argument("distance", IntegerArgumentType.integer(0, (int) MAX_RANGE - 1))
                        .executes(ctx -> {
                            CommandSourceStack src = ctx.getSource();
                            ServerPlayer player = src.getPlayerOrException();
                            int dist = IntegerArgumentType.getInteger(ctx, "distance");
                            emit(player.serverLevel(), player.getEyePosition().add(player.getLookAngle().scale(dist)), PITCH, List.of(player));
                            src.sendSuccess(() -> Component.literal("Playing a bell from " + dist + " blocks away"), false);
                            return 1;
                        })));
    }

    /** Nur geladen, wenn Sable installiert ist. */
    private static final class SableShips {
        static Vec3 toWorld(ServerLevel level, Vec3 pos) {
            return dev.ryanhcode.sable.Sable.HELPER.projectOutOfSubLevel(level, pos);
        }
    }
}
