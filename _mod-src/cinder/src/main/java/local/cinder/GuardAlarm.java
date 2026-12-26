package local.cinder;

import com.mojang.brigadier.arguments.IntegerArgumentType;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.List;

/**
 * Alarm bell of the Armored Villager: rings while it fights a player of another team. Only its own team hears it,
 * up to {@link #MAX_RANGE} blocks away. Volume, reverb and the travel time of the sound are done by the client
 * ({@link local.cinder.client.GuardBellSound}).
 */
public final class GuardAlarm {
    public static final double MAX_RANGE = 2000;
    /** Ticks between two rings. */
    public static final int INTERVAL = 100;

    private GuardAlarm() {}

    public static void register() {
        NeoForge.EVENT_BUS.addListener(GuardAlarm::onRegisterCommands);
    }

    static void ring(ServerLevel level, Vec3 origin, CinderTeam team) {
        send(level, origin, level.players().stream().filter(p -> CinderTeam.of(p) == team).toList());
    }

    private static void send(ServerLevel level, Vec3 origin, List<ServerPlayer> listeners) {
        GuardBellPayload payload = new GuardBellPayload(origin.x, origin.y, origin.z,
                0.97f + level.random.nextFloat() * 0.06f, level.random.nextLong());
        for (ServerPlayer player : listeners) {
            if (player.getEyePosition().distanceToSqr(origin) <= MAX_RANGE * MAX_RANGE
                    && player.connection.hasChannel(GuardBellPayload.TYPE)) {
                PacketDistributor.sendToPlayer(player, payload);
            }
        }
    }

    /** Test: /cinderguardbell <distance> rings only for you, from that far away in the direction you look. */
    private static void onRegisterCommands(RegisterCommandsEvent event) {
        event.getDispatcher().register(Commands.literal("cinderguardbell").requires(s -> s.hasPermission(2))
                .then(Commands.argument("distance", IntegerArgumentType.integer(0, (int) MAX_RANGE - 1)).executes(ctx -> {
                    ServerPlayer player = ctx.getSource().getPlayerOrException();
                    int distance = IntegerArgumentType.getInteger(ctx, "distance");
                    send(player.serverLevel(), player.getEyePosition().add(player.getLookAngle().scale(distance)), List.of(player));
                    ctx.getSource().sendSuccess(() -> Component.literal("Playing a guard bell from " + distance + " blocks away"), false);
                    return 1;
                })));
    }
}
