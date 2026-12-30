package local.cinder;

import io.netty.buffer.ByteBuf;
import net.minecraft.core.BlockPos;
import net.minecraft.core.UUIDUtil;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.handling.IPayloadContext;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Where the teammates of a player are, at any distance, for the world map. The server tells nobody about other teams. */
public final class Teammates {
    private Teammates() {}

    private static final int TICKS = 10;
    private static final Map<UUID, List<Entry>> sent = new HashMap<>();

    public static void register() {
        NeoForge.EVENT_BUS.addListener(Teammates::tick);
        NeoForge.EVENT_BUS.addListener((PlayerEvent.PlayerLoggedInEvent e) -> sent.remove(e.getEntity().getUUID()));
        NeoForge.EVENT_BUS.addListener((PlayerEvent.PlayerLoggedOutEvent e) -> sent.remove(e.getEntity().getUUID()));
    }

    private static void tick(ServerTickEvent.Post event) {
        if (event.getServer().getTickCount() % TICKS != 0) return;
        List<ServerPlayer> players = event.getServer().getPlayerList().getPlayers();
        for (ServerPlayer player : players) {
            if (!player.connection.hasChannel(Payload.TYPE)) continue;
            CinderTeam team = CinderTeam.of(player);
            List<Entry> mates = new ArrayList<>();
            if (team != null) for (ServerPlayer other : players)
                if (other != player && !other.isSpectator() && CinderTeam.of(other) == team)
                    mates.add(new Entry(other.getUUID(), other.level().dimension().location(), other.blockPosition()));
            List<Entry> before = sent.put(player.getUUID(), mates);
            // nothing was sent yet: the player may come from another world
            if (before == null || !before.equals(mates)) PacketDistributor.sendToPlayer(player, new Payload(mates));
        }
    }

    public static volatile List<Entry> client = List.of();

    public record Entry(UUID id, ResourceLocation dimension, BlockPos pos) {
        public static final StreamCodec<ByteBuf, Entry> CODEC = StreamCodec.composite(
                UUIDUtil.STREAM_CODEC, Entry::id, ResourceLocation.STREAM_CODEC, Entry::dimension, BlockPos.STREAM_CODEC, Entry::pos, Entry::new);
    }

    /** Server -> client: all teammates of this player. */
    public record Payload(List<Entry> mates) implements CustomPacketPayload {
        public static final Type<Payload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(Cinder.MOD_ID, "teammates"));
        public static final StreamCodec<ByteBuf, Payload> CODEC = Entry.CODEC.apply(ByteBufCodecs.list()).map(Payload::new, Payload::mates);

        public static void handle(Payload payload, IPayloadContext context) {
            client = List.copyOf(payload.mates());
        }

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }
}
