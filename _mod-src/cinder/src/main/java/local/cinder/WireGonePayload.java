package local.cinder;

import io.netty.buffer.ByteBuf;
import net.minecraft.core.BlockPos;
import net.minecraft.core.UUIDUtil;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.network.handling.IPayloadContext;

import java.util.UUID;

/**
 * Server -> client: a Power Grid wire is gone for good. Either the wire entity itself was destroyed
 * ({@code uuid}), or a block that wires hang from was broken ({@code pos}; covers wires whose entity was not
 * even loaded). The client drops matching copies from Roxy's far-wire cache
 * ({@link local.cinder.client.WireGhostClient#forget}), so no ghost stays behind even when it happened far away.
 */
public record WireGonePayload(boolean byPos, UUID uuid, BlockPos pos) implements CustomPacketPayload {
    public static final Type<WireGonePayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(Cinder.MOD_ID, "wire_gone"));

    public static final StreamCodec<ByteBuf, WireGonePayload> CODEC = StreamCodec.composite(
            ByteBufCodecs.BOOL, WireGonePayload::byPos,
            UUIDUtil.STREAM_CODEC, WireGonePayload::uuid,
            BlockPos.STREAM_CODEC, WireGonePayload::pos,
            WireGonePayload::new);

    public static WireGonePayload wire(UUID uuid) {
        return new WireGonePayload(false, uuid, BlockPos.ZERO);
    }

    public static WireGonePayload anchor(BlockPos pos) {
        return new WireGonePayload(true, new UUID(0, 0), pos.immutable());
    }

    public static void handle(WireGonePayload payload, IPayloadContext context) {
        if (!ModList.get().isLoaded(WireSlide.POWERGRID)) return;
        local.cinder.client.WireGhostClient.forget(payload);
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
