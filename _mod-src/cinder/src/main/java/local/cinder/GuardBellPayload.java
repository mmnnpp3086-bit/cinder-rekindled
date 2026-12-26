package local.cinder;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/** Server -> client: a guard of the player's team at x/y/z rings its bell (see {@link GuardAlarm}). */
public record GuardBellPayload(double x, double y, double z, float pitch, long seed) implements CustomPacketPayload {
    public static final Type<GuardBellPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(Cinder.MOD_ID, "guard_bell"));

    public static final StreamCodec<ByteBuf, GuardBellPayload> CODEC = StreamCodec.composite(
            ByteBufCodecs.DOUBLE, GuardBellPayload::x, ByteBufCodecs.DOUBLE, GuardBellPayload::y,
            ByteBufCodecs.DOUBLE, GuardBellPayload::z, ByteBufCodecs.FLOAT, GuardBellPayload::pitch,
            ByteBufCodecs.VAR_LONG, GuardBellPayload::seed, GuardBellPayload::new);

    public static void handle(GuardBellPayload p, IPayloadContext context) {
        context.enqueueWork(() -> local.cinder.client.GuardBellSound.play(p));
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
