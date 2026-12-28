package local.shiprecorder;

import net.minecraft.core.Holder;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import org.joml.Vector3dc;

/** The double honk at the start of a drop. Far away another recording with more echo is played. */
final class DropAlarm {
    /** Blocks up to which it is heard. */
    private static final double RANGE = 600.0;
    /** Where the volume would reach zero, the attenuation_distance in sounds.json: at 600 blocks a third is left. */
    static final float FADE = 900.0F;
    private static final double FAR = 120.0;

    static void play(ServerLevel level, Vector3dc at) {
        long seed = level.random.nextLong();
        for (ServerPlayer player : level.players()) {
            double distance = at.distance(player.getX(), player.getY(), player.getZ());
            if (distance < RANGE) {
                Holder<SoundEvent> sound = distance < FAR ? ShipRecorder.HONK_NEAR : ShipRecorder.HONK_FAR;
                player.connection.send(new ClientboundSoundPacket(sound, SoundSource.HOSTILE, at.x(), at.y(), at.z(), 1.0F, 1.0F, seed));
            }
        }
    }

    private DropAlarm() {
    }
}
