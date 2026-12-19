package local.cinderarms;

import net.minecraft.core.Holder;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/**
 * Server -> Client: ferner Schuss. Der Client spielt ihn als mitwandernden Sound ab, der jeden Tick
 * FAR_OFFSET Blöcke vor dem Hörer in Richtung des echten Schussorts sitzt (siehe client.FollowingSound).
 */
public record FarShotPayload(Holder<SoundEvent> sound, SoundSource source, double x, double y, double z,
                             float offset, float volume, float pitch, long seed) implements CustomPacketPayload {
    public static final Type<FarShotPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(CinderArms.MODID, "far_shot"));

    public static final StreamCodec<RegistryFriendlyByteBuf, FarShotPayload> CODEC = StreamCodec.of(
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
            buf -> new FarShotPayload(SoundEvent.STREAM_CODEC.decode(buf), buf.readEnum(SoundSource.class),
                    buf.readDouble(), buf.readDouble(), buf.readDouble(),
                    buf.readFloat(), buf.readFloat(), buf.readFloat(), buf.readLong()));

    public static void handle(FarShotPayload p, IPayloadContext context) {
        context.enqueueWork(() -> local.cinderarms.client.FollowingSound.play(p.sound().value(), p.source(),
                p.x(), p.y(), p.z(), p.offset(), p.volume(), p.pitch(), p.seed()));
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
