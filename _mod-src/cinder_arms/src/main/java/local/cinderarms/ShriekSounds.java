package local.cinderarms;

import java.util.List;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.VanillaGameEvent;

/**
 * Sculk Shrieker über die Distanz-Sound-Engine: Der Server schickt jeden Schrei an alle Spieler der Dimension
 * innerhalb von MAX_RANGE (vanilla: ca. 27 Blöcke hörbar), mit Schallverzögerung wie bei den Schüssen.
 * Lautstärke und Hall regelt der Client laufend nach seiner Entfernung (client.ShriekSound), der dort auch
 * den vanilla Sound ersetzt. Clients ohne das Paket hören weiter den vanilla Sound.
 */
public final class ShriekSounds {
    /** Hörweite in Blöcken. */
    public static final double MAX_RANGE = 250;

    private ShriekSounds() {}

    public static void register() {
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, ShriekSounds::onGameEvent);
        NeoForge.EVENT_BUS.addListener(ShriekSounds::onRegisterCommands);
    }

    private static void onGameEvent(VanillaGameEvent event) {
        if (!event.getVanillaEvent().is(GameEvent.SHRIEK.key()) || !(event.getLevel() instanceof ServerLevel level)) return;
        BlockState state = level.getBlockState(BlockPos.containing(event.getEventPosition()));
        // Unter Wasser bleibt der Shrieker wie in vanilla stumm.
        if (!state.is(Blocks.SCULK_SHRIEKER) || state.getValue(BlockStateProperties.WATERLOGGED)) return;
        emit(level, event.getEventPosition(), level.players());
    }

    private static void emit(ServerLevel level, Vec3 origin, Iterable<ServerPlayer> listeners) {
        RandomSource random = level.getRandom();
        // Tonhöhe wie vanilla (0.6 - 1.0), für alle Hörer gleich.
        ShriekPayload payload = new ShriekPayload(origin.x, origin.y, origin.z,
                0.6f + random.nextFloat() * 0.4f, random.nextLong());
        DistanceSounds.send(level, origin, MAX_RANGE, listeners, payload);
    }

    /** Test: /cindershriek <distance> spielt nur dir einen Schrei aus dieser Entfernung in Blickrichtung vor. */
    private static void onRegisterCommands(RegisterCommandsEvent event) {
        event.getDispatcher().register(Commands.literal("cindershriek").requires(s -> s.hasPermission(2))
                .then(Commands.argument("distance", com.mojang.brigadier.arguments.IntegerArgumentType.integer(0, (int) MAX_RANGE - 1))
                        .executes(ctx -> {
                            CommandSourceStack src = ctx.getSource();
                            ServerPlayer player = src.getPlayerOrException();
                            int dist = com.mojang.brigadier.arguments.IntegerArgumentType.getInteger(ctx, "distance");
                            emit(player.serverLevel(), player.getEyePosition().add(player.getLookAngle().scale(dist)), List.of(player));
                            src.sendSuccess(() -> Component.literal("Playing a shriek from " + dist + " blocks away"), false);
                            return 1;
                        })));
    }
}