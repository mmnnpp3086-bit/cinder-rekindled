package local.cinder;

import io.netty.buffer.ByteBuf;
import net.minecraft.core.UUIDUtil;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.handling.IPayloadContext;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Server -> client: outline these players for {@code durationMs} (see {@link BellAlarm}). Only sent to the
 * ringer's team, so nobody else sees the outline. The colour is vanilla's: the scoreboard team colour.
 * Applied by {@link local.cinder.mixin.client.EntityBellGlowMixin}.
 */
public record BellGlowPayload(List<UUID> players, int durationMs) implements CustomPacketPayload {
    public static final Type<BellGlowPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(Cinder.MOD_ID, "bell_glow"));

    public static final StreamCodec<ByteBuf, BellGlowPayload> CODEC = StreamCodec.composite(
            UUIDUtil.STREAM_CODEC.apply(ByteBufCodecs.list()), BellGlowPayload::players,
            ByteBufCodecs.VAR_INT, BellGlowPayload::durationMs,
            BellGlowPayload::new);

    /** Client side: player -> System.currentTimeMillis() when the outline ends. */
    private static final Map<UUID, Long> CLIENT_UNTIL = new ConcurrentHashMap<>();

    public static void handle(BellGlowPayload payload, IPayloadContext context) {
        long until = System.currentTimeMillis() + payload.durationMs();
        CLIENT_UNTIL.values().removeIf(old -> old <= System.currentTimeMillis());
        payload.players().forEach(uuid -> CLIENT_UNTIL.put(uuid, until));
    }

    public static boolean isOutlined(UUID player) {
        if (CLIENT_UNTIL.isEmpty()) return false;
        Long until = CLIENT_UNTIL.get(player);
        return until != null && until > System.currentTimeMillis();
    }

    public static void clearClient() {
        CLIENT_UNTIL.clear();
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
