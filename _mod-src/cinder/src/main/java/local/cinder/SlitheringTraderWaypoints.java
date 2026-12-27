package local.cinder;

import io.netty.buffer.ByteBuf;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.UUIDUtil;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.saveddata.SavedData;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.handling.IPayloadContext;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Where the Slithering Traders are, for everyone's map waypoints. Remembers the last place of those in unloaded chunks;
 * they don't crawl there.
 */
public final class SlitheringTraderWaypoints {
    private SlitheringTraderWaypoints() {}

    private static final String DATA_NAME = "cinder_slithering_traders";
    private static boolean changed;

    public static void register() {
        NeoForge.EVENT_BUS.addListener(SlitheringTraderWaypoints::onServerTick);
        NeoForge.EVENT_BUS.addListener(SlitheringTraderWaypoints::onLogin);
    }

    /** Called every tick by each trader on the server. */
    static void moved(SlitheringTraderEntity trader) {
        if (!(trader.level() instanceof ServerLevel level)) return;
        Data data = Data.get(level.getServer());
        Payload.Entry entry = new Payload.Entry(trader.getUUID(), level.dimension().location(), trader.blockPosition());
        if (!entry.equals(data.traders.put(entry.id(), entry))) markChanged(data);
    }

    static void removed(SlitheringTraderEntity trader) {
        if (!(trader.level() instanceof ServerLevel level)) return;
        Data data = Data.get(level.getServer());
        if (data.traders.remove(trader.getUUID()) != null) markChanged(data);
    }

    private static void markChanged(Data data) {
        data.setDirty();
        changed = true;
    }

    private static void onServerTick(ServerTickEvent.Post event) {
        MinecraftServer server = event.getServer();
        if (server.getTickCount() % 20 != 0) return;
        Data data = Data.get(server);
        if (data.traders.values().removeIf(entry -> isGone(server, entry))) markChanged(data);
        if (!changed) return;
        changed = false;
        for (ServerPlayer player : server.getPlayerList().getPlayers()) send(player);
    }

    /** Its place is loaded, but it isn't there, e.g. after the world was restored from a backup. */
    private static boolean isGone(MinecraftServer server, Payload.Entry entry) {
        ServerLevel level = server.getLevel(ResourceKey.create(Registries.DIMENSION, entry.dimension()));
        return level == null || level.areEntitiesLoaded(ChunkPos.asLong(entry.pos())) && level.getEntity(entry.id()) == null;
    }

    private static void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) send(player);
    }

    private static void send(ServerPlayer player) {
        if (!player.connection.hasChannel(Payload.TYPE)) return;
        PacketDistributor.sendToPlayer(player, new Payload(List.copyOf(Data.get(player.server).traders.values())));
    }

    private static final class Data extends SavedData {
        final Map<UUID, Payload.Entry> traders = new LinkedHashMap<>();

        static Data get(MinecraftServer server) {
            return server.overworld().getDataStorage().computeIfAbsent(new SavedData.Factory<>(Data::new, Data::load, null), DATA_NAME);
        }

        private static Data load(CompoundTag tag, HolderLookup.Provider registries) {
            Data data = new Data();
            for (Tag t : tag.getList("Traders", Tag.TAG_COMPOUND)) {
                CompoundTag c = (CompoundTag) t;
                ResourceLocation dimension = ResourceLocation.tryParse(c.getString("Dimension"));
                if (dimension == null || !c.hasUUID("Id")) continue;
                UUID id = c.getUUID("Id");
                data.traders.put(id, new Payload.Entry(id, dimension, BlockPos.of(c.getLong("Pos"))));
            }
            return data;
        }

        @Override
        public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
            ListTag list = new ListTag();
            for (Payload.Entry entry : traders.values()) {
                CompoundTag c = new CompoundTag();
                c.putUUID("Id", entry.id());
                c.putString("Dimension", entry.dimension().toString());
                c.putLong("Pos", entry.pos().asLong());
                list.add(c);
            }
            tag.put("Traders", list);
            return tag;
        }
    }

    /** Server -> client: all Slithering Traders. */
    public record Payload(List<Entry> traders) implements CustomPacketPayload {
        public static final Type<Payload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(Cinder.MOD_ID, "slithering_traders"));

        public record Entry(UUID id, ResourceLocation dimension, BlockPos pos) {
            public static final StreamCodec<ByteBuf, Entry> CODEC = StreamCodec.composite(
                    UUIDUtil.STREAM_CODEC, Entry::id, ResourceLocation.STREAM_CODEC, Entry::dimension,
                    BlockPos.STREAM_CODEC, Entry::pos, Entry::new);
        }

        public static final StreamCodec<ByteBuf, Payload> CODEC =
                Entry.CODEC.apply(ByteBufCodecs.list()).map(Payload::new, Payload::traders);

        public static volatile List<Entry> clientTraders = List.of();
        public static volatile int clientVersion;

        public static void setClient(List<Entry> traders) {
            clientTraders = traders;
            clientVersion++;
        }

        public static void handle(Payload payload, IPayloadContext context) {
            setClient(payload.traders());
        }

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }
}
