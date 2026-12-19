package local.cinder;

import io.netty.buffer.ByteBuf;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.TrialSpawnerBlockEntity;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.saveddata.SavedData;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.event.level.ChunkEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.handling.IPayloadContext;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Remembers every trial spawner and every Create mechanical mixer / press the server has seen (scanned when a
 * chunk loads, plus placing/breaking) and sends them to the players for map waypoints: mixers and presses to
 * everyone, trial spawners only to players in creative mode.
 */
public final class TrialSpawnerWaypoints {
    private TrialSpawnerWaypoints() {}

    private static final String DATA_NAME = "cinder_trial_spawners";
    private static final Map<ServerLevel, Set<ChunkPos>> PENDING = new HashMap<>();
    private static boolean changed;

    public static void register() {
        NeoForge.EVENT_BUS.addListener(TrialSpawnerWaypoints::onChunkLoad);
        NeoForge.EVENT_BUS.addListener(TrialSpawnerWaypoints::onServerTick);
        NeoForge.EVENT_BUS.addListener(TrialSpawnerWaypoints::onPlace);
        NeoForge.EVENT_BUS.addListener(TrialSpawnerWaypoints::onBreak);
        NeoForge.EVENT_BUS.addListener(TrialSpawnerWaypoints::onLogin);
        NeoForge.EVENT_BUS.addListener(TrialSpawnerWaypoints::onGameModeChange);
    }

    // ---------------------------------------------------------------- tracking

    private static void onChunkLoad(ChunkEvent.Load event) {
        if (!(event.getLevel() instanceof ServerLevel level)) return;
        synchronized (PENDING) {
            PENDING.computeIfAbsent(level, l -> new LinkedHashSet<>()).add(event.getChunk().getPos());
        }
    }

    private static void onServerTick(ServerTickEvent.Post event) {
        Map<ServerLevel, Set<ChunkPos>> work = null;
        synchronized (PENDING) {
            if (!PENDING.isEmpty()) {
                work = new HashMap<>(PENDING);
                PENDING.clear();
            }
        }
        if (work != null) {
            work.forEach((level, chunks) -> {
                Data data = Data.get(level);
                for (ChunkPos cp : chunks) {
                    LevelChunk chunk = level.getChunkSource().getChunkNow(cp.x, cp.z);
                    if (chunk != null && data.scan(chunk)) changed = true;
                }
            });
        }
        if (changed && event.getServer().getTickCount() % 20 == 0) {
            changed = false;
            for (ServerPlayer p : event.getServer().getPlayerList().getPlayers()) send(p, p.isCreative());
        }
    }

    /** Kinds of tracked blocks (also sent to the client). */
    public static final int TRIAL_SPAWNER = 0, MIXER = 1, PRESS = 2;
    private static final ResourceLocation MIXER_ID = ResourceLocation.fromNamespaceAndPath("create", "mechanical_mixer");
    private static final ResourceLocation PRESS_ID = ResourceLocation.fromNamespaceAndPath("create", "mechanical_press");

    /** Kind of this block, or -1 if it is not tracked. */
    static int kindOf(BlockState state) {
        if (state.is(Blocks.TRIAL_SPAWNER)) return TRIAL_SPAWNER;
        ResourceLocation id = BuiltInRegistries.BLOCK.getKey(state.getBlock());
        if (MIXER_ID.equals(id)) return MIXER;
        if (PRESS_ID.equals(id)) return PRESS;
        return -1;
    }

    private static void onPlace(BlockEvent.EntityPlaceEvent event) {
        int kind = kindOf(event.getPlacedBlock());
        if (kind >= 0 && event.getLevel() instanceof ServerLevel level) {
            Data data = Data.get(level);
            Integer old = data.positions.put(event.getPos().asLong(), kind);
            if (old == null || old != kind) {
                data.setDirty();
                changed = true;
            }
        }
    }

    private static void onBreak(BlockEvent.BreakEvent event) {
        LevelAccessor la = event.getLevel();
        if (kindOf(event.getState()) >= 0 && la instanceof ServerLevel level) {
            if (Data.get(level).positions.remove(event.getPos().asLong()) != null) {
                Data.get(level).setDirty();
                changed = true;
            }
        }
    }

    private static void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer p) send(p, p.isCreative());
    }

    private static void onGameModeChange(PlayerEvent.PlayerChangeGameModeEvent event) {
        if (event.getEntity() instanceof ServerPlayer p) send(p, event.getNewGameMode() == GameType.CREATIVE);
    }

    private static void send(ServerPlayer player, boolean creative) {
        if (!player.connection.hasChannel(Payload.TYPE)) return;
        PacketDistributor.sendToPlayer(player, snapshot(player.server, creative));
    }

    private static Payload snapshot(MinecraftServer server, boolean creative) {
        List<Payload.Entry> list = new ArrayList<>();
        for (ServerLevel level : server.getAllLevels()) {
            ResourceLocation dim = level.dimension().location();
            Data.get(level).positions.forEach((pos, kind) -> {
                if (kind != TRIAL_SPAWNER || creative) list.add(new Payload.Entry(dim, BlockPos.of(pos), kind));
            });
        }
        return new Payload(list);
    }

    /** Known tracked block positions of one dimension, with their kind. */
    static final class Data extends SavedData {
        final Map<Long, Integer> positions = new HashMap<>();

        static Data get(ServerLevel level) {
            return level.getDataStorage().computeIfAbsent(new SavedData.Factory<>(Data::new, Data::load, null), DATA_NAME);
        }

        private static Data load(CompoundTag tag, HolderLookup.Provider registries) {
            Data d = new Data();
            for (long l : tag.getLongArray("positions")) d.positions.put(l, TRIAL_SPAWNER);
            for (long l : tag.getLongArray("mixers")) d.positions.put(l, MIXER);
            for (long l : tag.getLongArray("presses")) d.positions.put(l, PRESS);
            return d;
        }

        /** Replaces the known spawners inside this chunk by what it holds now. True if something changed. */
        boolean scan(LevelChunk chunk) {
            Map<Long, Integer> found = new HashMap<>();
            for (BlockEntity be : new ArrayList<>(chunk.getBlockEntities().values())) {
                int kind = kindOf(be.getBlockState());
                if (kind >= 0) found.put(be.getBlockPos().asLong(), kind);
            }
            ChunkPos cp = chunk.getPos();
            boolean dirty = positions.keySet().removeIf(l -> {
                BlockPos p = BlockPos.of(l);
                return (p.getX() >> 4) == cp.x && (p.getZ() >> 4) == cp.z && !found.containsKey(l);
            });
            for (Map.Entry<Long, Integer> e : found.entrySet()) {
                Integer old = positions.put(e.getKey(), e.getValue());
                if (old == null || !old.equals(e.getValue())) dirty = true;
            }
            if (dirty) setDirty();
            return dirty;
        }

        @Override
        public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
            tag.putLongArray("positions", ofKind(TRIAL_SPAWNER));
            tag.putLongArray("mixers", ofKind(MIXER));
            tag.putLongArray("presses", ofKind(PRESS));
            return tag;
        }

        private long[] ofKind(int kind) {
            return positions.entrySet().stream().filter(e -> e.getValue() == kind).mapToLong(Map.Entry::getKey).toArray();
        }
    }

    // ---------------------------------------------------------------- payload

    /** Server -> client: all known tracked blocks (trial spawners only for creative players). */
    public record Payload(List<Entry> spawners) implements CustomPacketPayload {
        public static final Type<Payload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(Cinder.MOD_ID, "trial_spawners"));

        public record Entry(ResourceLocation dimension, BlockPos pos, int kind) {
            public static final StreamCodec<ByteBuf, Entry> CODEC = StreamCodec.composite(
                    ResourceLocation.STREAM_CODEC, Entry::dimension, BlockPos.STREAM_CODEC, Entry::pos,
                    ByteBufCodecs.VAR_INT, Entry::kind, Entry::new);
        }

        public static final StreamCodec<ByteBuf, Payload> CODEC =
                Entry.CODEC.apply(ByteBufCodecs.list()).map(Payload::new, Payload::spawners);

        public static volatile List<Entry> clientSpawners = List.of();
        public static volatile int clientVersion;

        public static void handle(Payload payload, IPayloadContext context) {
            clientSpawners = payload.spawners();
            clientVersion++;
        }

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }
}
