package local.cinder;

import io.netty.buffer.ByteBuf;
import net.minecraft.core.UUIDUtil;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import net.minecraft.resources.ResourceLocation;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** Who has the backpack open or the map in his hands, so that the others see it. Only for the looks, nothing depends on it. */
public final class Stances {
    private Stances() {}

    public static final byte NONE = 0, BACKPACK = 1, MAP = 2;

    /** on the server, without those who do neither */
    private static final Map<UUID, Byte> now = new HashMap<>();

    static void register() {
        NeoForge.EVENT_BUS.addListener((PlayerEvent.PlayerLoggedInEvent e) -> {
            if (e.getEntity() instanceof ServerPlayer player) now.forEach((id, what) -> send(player, new Others(id, what)));
        });
        NeoForge.EVENT_BUS.addListener((PlayerEvent.PlayerLoggedOutEvent e) -> {
            if (e.getEntity() instanceof ServerPlayer player) set(player, NONE);
        });
    }

    private static void set(ServerPlayer player, byte what) {
        Byte before = what == NONE ? now.remove(player.getUUID()) : now.put(player.getUUID(), what);
        if ((before == null ? NONE : before) == what) return;
        for (ServerPlayer other : player.server.getPlayerList().getPlayers()) if (other != player) send(other, new Others(player.getUUID(), what));
    }

    private static void send(ServerPlayer to, Others payload) {
        if (to.connection.hasChannel(Others.TYPE)) PacketDistributor.sendToPlayer(to, payload);
    }

    /** Client -> server: what I do now. */
    public record Mine(byte what) implements CustomPacketPayload {
        public static final Type<Mine> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(Cinder.MOD_ID, "my_stance"));
        public static final StreamCodec<ByteBuf, Mine> CODEC = ByteBufCodecs.BYTE.map(Mine::new, Mine::what);

        public static void handle(Mine payload, IPayloadContext context) {
            if (context.player() instanceof ServerPlayer player && payload.what >= NONE && payload.what <= MAP) set(player, payload.what);
        }

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    /** Server -> client: what someone else does now. */
    public record Others(UUID id, byte what) implements CustomPacketPayload {
        public static final Type<Others> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(Cinder.MOD_ID, "stance"));
        public static final StreamCodec<ByteBuf, Others> CODEC = StreamCodec.composite(UUIDUtil.STREAM_CODEC, Others::id, ByteBufCodecs.BYTE, Others::what, Others::new);

        public static void handle(Others payload, IPayloadContext context) {
            StanceClient.told(payload.id, payload.what);
        }

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }
}
