package local.cinderarms;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/** Server -> Client: ein Sculk Shrieker an x/y/z schreit (siehe ShriekSounds und client.ShriekSound). */
public record ShriekPayload(double x, double y, double z, float pitch, long seed) implements CustomPacketPayload {
    public static final Type<ShriekPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(CinderArms.MODID, "shriek"));

    public static final StreamCodec<RegistryFriendlyByteBuf, ShriekPayload> CODEC = StreamCodec.of(
            (buf, p) -> {
                buf.writeDouble(p.x());
                buf.writeDouble(p.y());
                buf.writeDouble(p.z());
                buf.writeFloat(p.pitch());
                buf.writeLong(p.seed());
            },
            buf -> new ShriekPayload(buf.readDouble(), buf.readDouble(), buf.readDouble(), buf.readFloat(), buf.readLong()));

    public static void handle(ShriekPayload p, IPayloadContext context) {
        context.enqueueWork(() -> local.cinderarms.client.ShriekSound.play(p.x(), p.y(), p.z(), p.pitch(), p.seed()));
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}