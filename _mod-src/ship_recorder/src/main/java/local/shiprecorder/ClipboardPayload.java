package local.shiprecorder;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/** Puts a text into the clipboard of the player. */
public record ClipboardPayload(String text) implements CustomPacketPayload {
    public static final Type<ClipboardPayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(ShipRecorder.ID, "clipboard"));
    static final StreamCodec<RegistryFriendlyByteBuf, ClipboardPayload> CODEC = StreamCodec.composite(ByteBufCodecs.STRING_UTF8, ClipboardPayload::text, ClipboardPayload::new);

    @Override
    public Type<ClipboardPayload> type() {
        return TYPE;
    }
}
