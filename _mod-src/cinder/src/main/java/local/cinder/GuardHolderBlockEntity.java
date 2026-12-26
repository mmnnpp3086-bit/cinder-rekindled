package local.cinder;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;

/**
 * Keeps track of the guards of a team candle holder, one slot per candle. Server only; the client just sees the
 * block state. A slot is either alive (guard id), called (spawns next tick) or fallen (candle out, with cooldown).
 */
public class GuardHolderBlockEntity extends BlockEntity {
    /** A guard that can't be found for this long without having died is replaced; if it turns up again it removes itself. */
    private static final int MISSING_CHECKS = 30;
    private static final int CHECK_INTERVAL = 40;

    /** Game time of the next alarm bell, shared by all guards of this holder. */
    long nextBell;

    private static final class Slot {
        @Nullable UUID guard;
        boolean called;
        long readyAt;
        int missing;

        boolean burns() {
            return guard != null || called;
        }
    }

    private final List<Slot> slots = new ArrayList<>();

    public GuardHolderBlockEntity(BlockPos pos, BlockState state) {
        super(CinderRegistry.GUARD_HOLDER_BE.get(), pos, state);
    }

    // ---------------------------------------------------------------- slots

    /** One more candle was placed. The guard appears next tick, after protection mods had their say on the placement. */
    void addSlot(ServerLevel level, BlockState state, long readyAt) {
        if (slots.size() >= state.getValue(CandleHolderBlock.CANDLES)) return;
        Slot slot = new Slot();
        slot.readyAt = readyAt;
        slot.called = readyAt <= level.getGameTime();
        slots.add(slot);
        setChanged();
    }

    /** Ends of the cooldowns that are still running. */
    List<Long> cooldowns(long now) {
        return slots.stream().filter(s -> !s.burns() && s.readyAt > now).map(s -> s.readyAt).toList();
    }

    boolean isGuard(UUID id) {
        for (Slot slot : slots) if (id.equals(slot.guard)) return true;
        return false;
    }

    void onGuardDeath(ServerLevel level, UUID id) {
        for (Slot slot : slots) {
            if (!id.equals(slot.guard)) continue;
            slot.guard = null;
            slot.called = false;
            slot.readyAt = level.getGameTime() + GuardHolders.cooldownTicks();
            setChanged();
            level.playSound(null, worldPosition, SoundEvents.CANDLE_EXTINGUISH, SoundSource.BLOCKS, 1f, 1f);
            updateState(level, worldPosition, getBlockState());
            return;
        }
    }

    /** A player lights the candle of a fallen guard. */
    boolean callBack(ServerLevel level, Player player) {
        CinderTeam team = team();
        if (!player.isCreative() && CinderTeam.of(player) != team) {
            player.displayClientMessage(Component.literal("Only Team ").withStyle(ChatFormatting.RED)
                    .append(Component.literal(team.teamName).withStyle(team.color))
                    .append(Component.literal(" can light this candle").withStyle(ChatFormatting.RED)), true);
            return false;
        }
        Slot fallen = slots.stream().filter(s -> !s.burns()).min(Comparator.comparingLong(s -> s.readyAt)).orElse(null);
        if (fallen == null) return false;
        long left = fallen.readyAt - level.getGameTime();
        if (left > 0 && !player.isCreative() && !GuardHolders.RELIGHT_SKIPS_COOLDOWN.get()) {
            long seconds = (left + 19) / 20;
            player.displayClientMessage(Component.literal(String.format(java.util.Locale.ROOT,
                    "This guard can return in %d:%02d", seconds / 60, seconds % 60)).withStyle(ChatFormatting.RED), true);
            return false;
        }
        fallen.called = true;
        setChanged();
        return true;
    }

    /** The holder is gone: its guards leave with it. */
    void dismissGuards(ServerLevel level) {
        for (Slot slot : slots) {
            Entity guard = slot.guard == null ? null : level.getEntity(slot.guard);
            if (guard != null) dismiss(level, guard);
        }
    }

    static void dismiss(ServerLevel level, Entity guard) {
        level.sendParticles(ParticleTypes.POOF, guard.getX(), guard.getY() + 1, guard.getZ(), 15, 0.3, 0.6, 0.3, 0.02);
        guard.discard();
    }

    private CinderTeam team() {
        return ((GuardHolderBlock) getBlockState().getBlock()).team();
    }

    // ---------------------------------------------------------------- tick

    void serverTick(ServerLevel level, BlockPos pos, BlockState state) {
        int candles = state.getValue(CandleHolderBlock.CANDLES);
        long now = level.getGameTime();
        // set by command / structure: no slots yet
        while (slots.size() < candles) addSlot(level, state, 0);
        while (slots.size() > candles) {
            Slot gone = slots.remove(slots.size() - 1);
            Entity guard = gone.guard == null ? null : level.getEntity(gone.guard);
            if (guard != null) dismiss(level, guard);
            setChanged();
        }

        boolean check = (now + pos.asLong()) % CHECK_INTERVAL == 0;
        for (Slot slot : slots) {
            if (slot.guard != null) {
                if (!check) continue;
                if (level.getEntity(slot.guard) != null) {
                    slot.missing = 0;
                } else if (++slot.missing >= MISSING_CHECKS) {
                    slot.guard = null;
                    slot.missing = 0;
                    slot.called = true;
                    setChanged();
                }
            } else if (!slot.called && GuardHolders.AUTO_RESPAWN.get() && now >= slot.readyAt) {
                slot.called = true;
                setChanged();
            }
            if (slot.called) spawn(level, pos, slot);
        }
        updateState(level, pos, state);
        if (check) GuardHolders.Data.get(level).put(pos, team(), candles, burning());
    }

    private int burning() {
        return (int) slots.stream().filter(Slot::burns).count();
    }

    private void updateState(ServerLevel level, BlockPos pos, BlockState state) {
        int burning = Math.min(burning(), state.getValue(CandleHolderBlock.CANDLES));
        if (state.getValue(CandleHolderBlock.LIT_CANDLES) != burning) {
            level.setBlock(pos, state.setValue(CandleHolderBlock.LIT_CANDLES, burning), 3);
            GuardHolders.Data.get(level).put(pos, team(), state.getValue(CandleHolderBlock.CANDLES), burning);
        }
    }

    private void spawn(ServerLevel level, BlockPos pos, Slot slot) {
        ArmoredVillagerEntity guard = CinderRegistry.ARMORED_VILLAGERS.get(team()).get().create(level);
        if (guard == null) return;
        BlockPos spot = findSpot(level, pos, guard);
        guard.moveTo(spot.getX() + 0.5, spot.getY(), spot.getZ() + 0.5, level.random.nextFloat() * 360f, 0f);
        guard.setHolder(pos);
        guard.finalizeSpawn(level, level.getCurrentDifficultyAt(spot), MobSpawnType.MOB_SUMMONED, null);
        // the id has to be known before the guard's first tick, it leaves when its holder doesn't know it
        slot.guard = guard.getUUID();
        if (!level.addFreshEntity(guard)) {
            slot.guard = null; // refused by another mod: tried again next tick
            return;
        }
        guard.shout(net.minecraft.sounds.SoundEvents.VILLAGER_YES);
        slot.called = false;
        slot.missing = 0;
        setChanged();
        level.sendParticles(ParticleTypes.POOF, guard.getX(), guard.getY() + 1, guard.getZ(), 15, 0.3, 0.6, 0.3, 0.02);
    }

    /** A free block next to the holder, else the holder's own block. */
    private static BlockPos findSpot(ServerLevel level, BlockPos pos, ArmoredVillagerEntity guard) {
        List<BlockPos> around = new ArrayList<>();
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                if (dx != 0 || dz != 0) around.add(pos.offset(dx, 0, dz));
            }
        }
        Collections.shuffle(around, new java.util.Random(level.random.nextLong()));
        for (int dy : new int[]{0, 1, -1}) {
            for (BlockPos side : around) {
                BlockPos p = side.above(dy);
                AABB box = guard.getType().getDimensions().makeBoundingBox(p.getX() + 0.5, p.getY(), p.getZ() + 0.5);
                if (level.getBlockState(p.below()).isFaceSturdy(level, p.below(), net.minecraft.core.Direction.UP)
                        && level.noCollision(box) && !level.containsAnyLiquid(box)) return p;
            }
        }
        return pos;
    }

    // ---------------------------------------------------------------- saving

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        ListTag list = new ListTag();
        for (Slot slot : slots) {
            CompoundTag t = new CompoundTag();
            if (slot.guard != null) t.putUUID("Guard", slot.guard);
            t.putBoolean("Called", slot.called);
            t.putLong("ReadyAt", slot.readyAt);
            list.add(t);
        }
        tag.put("Guards", list);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        slots.clear();
        for (Tag t : tag.getList("Guards", Tag.TAG_COMPOUND)) {
            CompoundTag c = (CompoundTag) t;
            Slot slot = new Slot();
            if (c.hasUUID("Guard")) slot.guard = c.getUUID("Guard");
            slot.called = c.getBoolean("Called");
            slot.readyAt = c.getLong("ReadyAt");
            slots.add(slot);
        }
    }
}
