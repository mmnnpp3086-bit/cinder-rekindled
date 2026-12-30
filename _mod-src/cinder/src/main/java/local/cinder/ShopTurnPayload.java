package local.cinder;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import org.joml.Quaternionf;

/** Client to server: new orientation of the item shown by the shop whose owner menu the player has open; null = default. */
public record ShopTurnPayload(Quaternionf turn) implements CustomPacketPayload {
    public static final Type<ShopTurnPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(Cinder.MOD_ID, "shop_turn"));
    public static final StreamCodec<FriendlyByteBuf, ShopTurnPayload> CODEC = StreamCodec.of(
            (buf, p) -> buf.writeNullable(p.turn, (b, q) -> b.writeQuaternion(q)),
            buf -> new ShopTurnPayload(buf.readNullable(b -> b.readQuaternion())));

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void handle(ShopTurnPayload payload, IPayloadContext context) {
        if (ModList.get().isLoaded(ShopQuickBuy.SHOPS_MOD_ID)) ShopTurn.handle(payload.turn, context.player());
    }
}
