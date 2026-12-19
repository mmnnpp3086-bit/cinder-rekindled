package local.cinder;

import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.logging.LogUtils;
import local.cinder.mixin.ChunkMapAccessor;
import local.cinder.mixin.TrialSpawnerDataAccessor;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ChunkHolder;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.SpawnData;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.TrialSpawnerBlockEntity;
import net.minecraft.world.level.block.entity.trialspawner.TrialSpawner;
import net.minecraft.world.level.block.entity.trialspawner.TrialSpawnerData;
import net.minecraft.world.level.block.entity.trialspawner.TrialSpawnerState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.saveddata.SavedData;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.level.ChunkEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import org.slf4j.Logger;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * {@code /cindertrials reset} (op): ends the cooldown of every trial spawner, like vanilla does when the cooldown
 * runs out (ominous spawners turn normal again, detected players/mobs are forgotten, state back to "waiting for
 * players"). Spawners in loaded chunks are reset at once; the time of the reset is saved per dimension, and spawners
 * in chunks that load later are reset then if their cooldown started before that time.
 * {@code /cindertrials reset <radius>} only resets the loaded spawners within that many blocks of you.
 */
public final class TrialReset {
    private static final Logger LOG = LogUtils.getLogger();
    private static final String DATA_NAME = "cinder_trial_reset";
    private static final Map<ServerLevel, Set<ChunkPos>> PENDING = new HashMap<>();

    private TrialReset() {}

    public static void register() {
        NeoForge.EVENT_BUS.addListener(TrialReset::registerCommand);
        NeoForge.EVENT_BUS.addListener(TrialReset::onChunkLoad);
        NeoForge.EVENT_BUS.addListener(TrialReset::onServerTick);
    }

    // ---------------------------------------------------------------- command

    private static void registerCommand(RegisterCommandsEvent event) {
        event.getDispatcher().register(Commands.literal("cindertrials")
                .requires(src -> src.hasPermission(2))
                .then(Commands.literal("reset")
                        .executes(TrialReset::resetAll)
                        .then(Commands.argument("radius", IntegerArgumentType.integer(1, 30000000))
                                .executes(ctx -> resetNear(ctx, IntegerArgumentType.getInteger(ctx, "radius"))))));
    }

    private static int resetAll(CommandContext<CommandSourceStack> ctx) {
        MinecraftServer server = ctx.getSource().getServer();
        int count = 0;
        for (ServerLevel level : server.getAllLevels()) {
            ResetData.get(level).setResetAt(level.getGameTime());
            for (ChunkHolder holder : ((ChunkMapAccessor) level.getChunkSource().chunkMap).cinder$getChunks()) {
                ChunkPos cp = holder.getPos();
                LevelChunk chunk = level.getChunkSource().getChunkNow(cp.x, cp.z);
                if (chunk != null) count += resetChunk(level, chunk, Long.MAX_VALUE);
            }
        }
        int n = count;
        LOG.info("[cinder] /cindertrials reset: {} loaded trial spawners reset", n);
        ctx.getSource().sendSuccess(() -> Component.literal(n + " Trial Spawner zurückgesetzt (geladene Chunks). "
                + "Spawner in nicht geladenen Chunks werden beim nächsten Laden zurückgesetzt.").withStyle(ChatFormatting.GOLD), true);
        return n;
    }

    private static int resetNear(CommandContext<CommandSourceStack> ctx, int radius) {
        ServerLevel level = ctx.getSource().getLevel();
        BlockPos at = BlockPos.containing(ctx.getSource().getPosition());
        long r2 = (long) radius * radius;
        int minCx = (at.getX() - radius) >> 4, maxCx = (at.getX() + radius) >> 4;
        int minCz = (at.getZ() - radius) >> 4, maxCz = (at.getZ() + radius) >> 4;
        int count = 0;
        for (int cx = minCx; cx <= maxCx; cx++) {
            for (int cz = minCz; cz <= maxCz; cz++) {
                LevelChunk chunk = level.getChunkSource().getChunkNow(cx, cz);
                if (chunk == null) continue;
                for (BlockEntity be : new ArrayList<>(chunk.getBlockEntities().values())) {
                    if (be instanceof TrialSpawnerBlockEntity spawner && be.getBlockPos().distSqr(at) <= r2
                            && reset(level, spawner, Long.MAX_VALUE)) {
                        count++;
                    }
                }
            }
        }
        int n = count;
        ctx.getSource().sendSuccess(() -> Component.literal(n + " Trial Spawner im Umkreis von " + radius
                + " Blöcken zurückgesetzt.").withStyle(ChatFormatting.GOLD), true);
        return n;
    }

    // ---------------------------------------------------------------- reset

    private static int resetChunk(ServerLevel level, LevelChunk chunk, long resetAt) {
        int count = 0;
        for (BlockEntity be : new ArrayList<>(chunk.getBlockEntities().values())) {
            if (be instanceof TrialSpawnerBlockEntity spawner && reset(level, spawner, resetAt)) count++;
        }
        return count;
    }

    /**
     * Ends the cooldown of a spawner in COOLDOWN whose cooldown started at or before {@code resetAt} (game time).
     * Same steps as vanilla at the end of a cooldown, and keeps a spawn-egg mob like {@code TrialSpawnerStateMixin}.
     */
    private static boolean reset(ServerLevel level, TrialSpawnerBlockEntity be, long resetAt) {
        TrialSpawner spawner = be.getTrialSpawner();
        if (spawner.getState() != TrialSpawnerState.COOLDOWN) return false;
        TrialSpawnerData data = spawner.getData();
        TrialSpawnerDataAccessor accessor = (TrialSpawnerDataAccessor) data;
        if (resetAt != Long.MAX_VALUE) {
            long started = accessor.cinder$getCooldownEndsAt() - spawner.getTargetCooldownLength();
            if (started > resetAt) return false;
        }
        BlockPos pos = be.getBlockPos();
        spawner.removeOminous(level, pos);
        Optional<SpawnData> before = accessor.cinder$getNextSpawnData();
        data.reset();
        if (spawner.getConfig().spawnPotentialsDefinition().isEmpty()
                && before.isPresent() && before.get().getEntityToSpawn().contains("id", 8)) {
            accessor.cinder$setNextSpawnData(before);
        }
        spawner.setState(level, TrialSpawnerState.WAITING_FOR_PLAYERS);
        spawner.markUpdated();
        return true;
    }

    // ---------------------------------------------------------------- chunks loaded later

    private static void onChunkLoad(ChunkEvent.Load event) {
        if (!(event.getLevel() instanceof ServerLevel level) || event.isNewChunk()) return;
        if (ResetData.get(level).resetAt < 0) return;
        synchronized (PENDING) {
            PENDING.computeIfAbsent(level, l -> new LinkedHashSet<>()).add(event.getChunk().getPos());
        }
    }

    private static void onServerTick(ServerTickEvent.Post event) {
        Map<ServerLevel, Set<ChunkPos>> work;
        synchronized (PENDING) {
            if (PENDING.isEmpty()) return;
            work = new HashMap<>(PENDING);
            PENDING.clear();
        }
        work.forEach((level, chunks) -> {
            long resetAt = ResetData.get(level).resetAt;
            int count = 0;
            for (ChunkPos cp : chunks) {
                LevelChunk chunk = level.getChunkSource().getChunkNow(cp.x, cp.z);
                if (chunk != null) count += resetChunk(level, chunk, resetAt);
            }
            if (count > 0) LOG.info("[cinder] reset {} trial spawners in chunks loaded after /cindertrials reset", count);
        });
    }

    /** Game time of the last {@code /cindertrials reset} in that dimension (-1 = never). */
    static final class ResetData extends SavedData {
        long resetAt = -1;

        static ResetData get(ServerLevel level) {
            return level.getDataStorage().computeIfAbsent(
                    new SavedData.Factory<>(ResetData::new, ResetData::load, null), DATA_NAME);
        }

        private static ResetData load(CompoundTag tag, HolderLookup.Provider registries) {
            ResetData d = new ResetData();
            d.resetAt = tag.getLong("reset_at");
            return d;
        }

        void setResetAt(long time) {
            resetAt = time;
            setDirty();
        }

        @Override
        public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
            tag.putLong("reset_at", resetAt);
            return tag;
        }
    }
}
