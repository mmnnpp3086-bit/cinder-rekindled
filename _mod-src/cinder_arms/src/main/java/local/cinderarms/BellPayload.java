package local.cinderarms;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/** Server -> Client: eine Desk Bell (create:desk_bell) an x/y/z läutet (siehe BellSounds und client.BellSound). */
public record BellPayload(double x, double y, double z, float pitch, long seed) implements CustomPacketPayload {
    public static final Type<BellPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(CinderArms.MODID, "bell"));

    public static final StreamCodec<RegistryFriendlyByteBuf, BellPayload> CODEC = StreamCodec.of(
            (buf, p) -> {
                buf.writeDouble(p.x());
                buf.writeDouble(p.y());
                buf.writeDouble(p.z());
                buf.writeFloat(p.pitch());
                buf.writeLong(p.seed());
            },
            buf -> new BellPayload(buf.readDouble(), buf.readDouble(), buf.readDouble(), buf.readFloat(), buf.readLong()));

    public static void handle(BellPayload p, IPayloadContext context) {
        context.enqueueWork(() -> local.cinderarms.client.BellSound.play(p.x(), p.y(), p.z(), p.pitch(), p.seed()));
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
