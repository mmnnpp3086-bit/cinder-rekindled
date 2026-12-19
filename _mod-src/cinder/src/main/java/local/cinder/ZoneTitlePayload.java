package local.cinder;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/** Server -> client: zone transition title (drawn by {@link ZoneTitleOverlay} at half the vanilla title size). */
public record ZoneTitlePayload(Component title, Component subtitle) implements CustomPacketPayload {
    public static final Type<ZoneTitlePayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(Cinder.MOD_ID, "zone_title"));

    public static final StreamCodec<RegistryFriendlyByteBuf, ZoneTitlePayload> CODEC = StreamCodec.composite(
            ComponentSerialization.STREAM_CODEC, ZoneTitlePayload::title,
            ComponentSerialization.STREAM_CODEC, ZoneTitlePayload::subtitle,
            ZoneTitlePayload::new);

    public static void handle(ZoneTitlePayload payload, IPayloadContext context) {
        context.enqueueWork(() -> ZoneTitleOverlay.show(payload.title(), payload.subtitle()));
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
