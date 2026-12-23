package local.cinderarms;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.InteractionHand;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/** Client -> Server: Abzug beim Nachladen gedrückt (StagedReload). Der Schuss folgt direkt danach als normales Paket von Iron's bzw. Q's Arms. */
public record AbortReloadPayload(boolean offhand) implements CustomPacketPayload {
    public static final Type<AbortReloadPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(CinderArms.MODID, "abort_reload"));

    public static final StreamCodec<RegistryFriendlyByteBuf, AbortReloadPayload> CODEC = StreamCodec.of(
            (buf, p) -> buf.writeBoolean(p.offhand()),
            buf -> new AbortReloadPayload(buf.readBoolean()));

    public static void handle(AbortReloadPayload p, IPayloadContext context) {
        StagedReload.abort(context.player(), p.offhand() ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND);
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
