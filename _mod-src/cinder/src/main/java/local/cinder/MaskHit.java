package local.cinder;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.handling.IPayloadContext;

import java.util.Map;
import java.util.WeakHashMap;

/** Tells a player that a bullet hit the Brass Mask or Gas Mask in front of his face. */
public record MaskHit() implements CustomPacketPayload {
    public static final Type<MaskHit> TYPE = new Type<>(ArmorItems.id("mask_hit"));
    public static final StreamCodec<RegistryFriendlyByteBuf, MaskHit> CODEC = StreamCodec.unit(new MaskHit());
    private static final Map<ServerPlayer, Long> LAST = new WeakHashMap<>();

    /** Once for all pellets of a shot. */
    static void send(ServerPlayer player) {
        Long now = player.level().getGameTime();
        if (!now.equals(LAST.put(player, now)) && player.connection.hasChannel(TYPE)) PacketDistributor.sendToPlayer(player, new MaskHit());
    }

    static void handle(MaskHit payload, IPayloadContext context) {
        local.cinder.client.MaskCrack.hit();
    }

    @Override
    public Type<MaskHit> type() {
        return TYPE;
    }
}
