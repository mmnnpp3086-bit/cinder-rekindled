package local.cinder;

import io.netty.buffer.ByteBuf;
import net.minecraft.core.UUIDUtil;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.handling.IPayloadContext;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Server -> client: all running waystone cooldowns of the player (waystone uid -> remaining ms).
 * Used by the waystone selection menu to grey out waystones on cooldown and show a countdown.
 */
public record WaystoneCooldownPayload(Map<UUID, Long> remaining) implements CustomPacketPayload {
    public static final Type<WaystoneCooldownPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(Cinder.MOD_ID, "waystone_cooldowns"));

    public static final StreamCodec<ByteBuf, WaystoneCooldownPayload> CODEC =
            ByteBufCodecs.<ByteBuf, UUID, Long, Map<UUID, Long>>map(HashMap::new, UUIDUtil.STREAM_CODEC, ByteBufCodecs.VAR_LONG)
                    .map(WaystoneCooldownPayload::new, WaystoneCooldownPayload::remaining);

    /** Client side: waystone uid -> System.currentTimeMillis() when the cooldown ends. */
    private static final Map<UUID, Long> CLIENT_UNTIL = new HashMap<>();

    public static void handle(WaystoneCooldownPayload payload, IPayloadContext context) {
        context.enqueueWork(() -> {
            long now = System.currentTimeMillis();
            CLIENT_UNTIL.clear();
            payload.remaining().forEach((uid, ms) -> CLIENT_UNTIL.put(uid, now + ms));
        });
    }

    /** Client side: remaining cooldown in ms of a waystone (0 = none). */
    public static long clientRemaining(UUID waystone) {
        Long until = CLIENT_UNTIL.get(waystone);
        if (until == null) return 0;
        long left = until - System.currentTimeMillis();
        return Math.max(0, left);
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
