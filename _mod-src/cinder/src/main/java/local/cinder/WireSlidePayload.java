package local.cinder;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/**
 * Client -> server: the player started (true) or stopped (false) sliding along a Power Grid iron wire.
 * The slide itself is simulated on the client ({@link local.cinder.client.WireSlideClient}); the server only
 * suppresses fall damage, the flying kick and the "moved wrongly" check while the player hangs ({@link WireSlide}).
 */
public record WireSlidePayload(boolean hanging) implements CustomPacketPayload {
    public static final Type<WireSlidePayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(Cinder.MOD_ID, "wire_slide"));

    public static final StreamCodec<ByteBuf, WireSlidePayload> CODEC =
            ByteBufCodecs.BOOL.map(WireSlidePayload::new, WireSlidePayload::hanging);

    public static void handle(WireSlidePayload payload, IPayloadContext context) {
        if (!ModList.get().isLoaded(WireSlide.POWERGRID)) return;
        if (context.player() instanceof ServerPlayer player) {
            WireSlide.setHanging(player, payload.hanging());
        }
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
