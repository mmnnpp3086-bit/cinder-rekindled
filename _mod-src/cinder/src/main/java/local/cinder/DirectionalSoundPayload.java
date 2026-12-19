package local.cinder;

import net.minecraft.core.Holder;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/**
 * Server -> client: a map-wide sound that comes from a fixed world position (e.g. a Banner Stone).
 * The client plays it {@code offset} blocks in front of the camera, pointing at the origin, and re-aims it
 * every tick while it plays ({@link local.cinder.client.FollowingSound}), so it moves with the listener.
 */
public record DirectionalSoundPayload(Holder<SoundEvent> sound, SoundSource source, double x, double y, double z,
                                      float offset, float volume, float pitch, long seed) implements CustomPacketPayload {
    public static final Type<DirectionalSoundPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(Cinder.MOD_ID, "directional_sound"));

    public static final StreamCodec<RegistryFriendlyByteBuf, DirectionalSoundPayload> CODEC = StreamCodec.of(
            (buf, p) -> {
                SoundEvent.STREAM_CODEC.encode(buf, p.sound());
                buf.writeEnum(p.source());
                buf.writeDouble(p.x());
                buf.writeDouble(p.y());
                buf.writeDouble(p.z());
                buf.writeFloat(p.offset());
                buf.writeFloat(p.volume());
                buf.writeFloat(p.pitch());
                buf.writeLong(p.seed());
            },
            buf -> new DirectionalSoundPayload(SoundEvent.STREAM_CODEC.decode(buf), buf.readEnum(SoundSource.class),
                    buf.readDouble(), buf.readDouble(), buf.readDouble(),
                    buf.readFloat(), buf.readFloat(), buf.readFloat(), buf.readLong()));

    public static void handle(DirectionalSoundPayload p, IPayloadContext context) {
        context.enqueueWork(() -> local.cinder.client.FollowingSound.play(p.sound().value(), p.source(),
                p.x(), p.y(), p.z(), p.offset(), p.volume(), p.pitch(), p.seed()));
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
