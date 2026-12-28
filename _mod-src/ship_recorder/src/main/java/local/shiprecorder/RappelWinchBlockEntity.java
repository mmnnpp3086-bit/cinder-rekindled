package local.shiprecorder;

import dev.ryanhcode.sable.Sable;
import dev.ryanhcode.sable.mixinterface.clip_overwrite.ClipContextExtension;
import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import dev.ryanhcode.sable.sublevel.SubLevel;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.neoforged.neoforge.event.EventHooks;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;

/** Lets a squad down on a rope. Works on a flying ship as well as on normal ground. */
public class RappelWinchBlockEntity extends BlockEntity {
    /** Mark on mobs that hang on a rope, to free those that were saved in the middle of it. */
    private static final String HANGING = "ship_recorder:hanging";
    /** 96 blocks, and some slack because the ship bobs and the arm sits above its floor. */
    static final double MAX_ROPE = 100.0;
    public static final int MAX_SQUAD = 8;
    /** Blocks per tick at which the rope falls and is wound up. */
    private static final double ROPE_SPEED = 1.6;
    /** Blocks per tick at which the squad slides down, and the slower end just above the ground. */
    private static final double SLIDE = 0.45, LAND = 0.18;
    private static final int TICKS_BETWEEN = 26;

    private enum State { IDLE, LOWER, DROP, RAISE }

    private static final class Climber {
        final Mob mob;
        /** From the rope to the mob, which hangs beside it and faces it. */
        final Vec3 side;
        double depth;

        Climber(Mob mob, Vec3 side) {
            this.mob = mob;
            this.side = side;
            this.depth = mob.getBbHeight();
        }
    }

    private int squad = 3;
    private ResourceLocation mobId = ResourceLocation.fromNamespaceAndPath("cinder", "specillager");
    private State state = State.IDLE;
    private int left;
    private int cooldown;
    private final List<Climber> climbers = new ArrayList<>();
    /** Length of the rope in blocks; the client follows it smoothly. */
    private double rope, ropeO;
    private double syncedRope;

    public RappelWinchBlockEntity(BlockPos pos, BlockState state) {
        super(ShipRecorder.RAPPEL_WINCH_ENTITY.get(), pos, state);
    }

    /** All winches of a ship. */
    static List<RappelWinchBlockEntity> on(ServerSubLevel ship) {
        List<RappelWinchBlockEntity> found = new ArrayList<>();
        for (var holder : ship.getPlot().getLoadedChunks()) {
            for (BlockEntity entity : holder.getChunk().getBlockEntities().values()) {
                if (entity instanceof RappelWinchBlockEntity winch) {
                    found.add(winch);
                }
            }
        }
        return found;
    }

    boolean isBusy() {
        return state != State.IDLE;
    }

    void startDrop() {
        if (state == State.IDLE) {
            left = squad;
            cooldown = 0;
            state = State.LOWER;
            sound(SoundEvents.CHAIN_PLACE, 0.8F);
        }
    }

    int cycleSquad(int by) {
        squad = Math.floorMod(squad - 1 + by, MAX_SQUAD) + 1;
        setChanged();
        return squad;
    }

    void setSquad(int size) {
        squad = Mth.clamp(size, 1, MAX_SQUAD);
        setChanged();
    }

    /** Where the rope leaves the arm, in the coordinates of the block. */
    public Vec3 ropeStart() {
        Direction facing = getBlockState().getValue(RappelWinchBlock.FACING);
        return Vec3.atCenterOf(worldPosition).add(facing.getStepX() * 0.95, getBlockState().getValue(RappelWinchBlock.HANGING) ? -0.2 : 0.12, facing.getStepZ() * 0.95);
    }

    public double rope(float partialTick) {
        return Mth.lerp(partialTick, ropeO, rope);
    }

    // ---------------------------------------------------------------- ticking

    static void clientTick(Level level, BlockPos pos, BlockState blockState, RappelWinchBlockEntity winch) {
        winch.ropeO = winch.rope;
        double missing = winch.syncedRope - winch.rope;
        winch.rope += Math.abs(missing) < 0.01 ? missing : missing * 0.5;
    }

    static void serverTick(Level level, BlockPos pos, BlockState blockState, RappelWinchBlockEntity winch) {
        if (winch.state != State.IDLE) {
            winch.run((ServerLevel) level);
        }
    }

    private void run(ServerLevel level) {
        Vec3 top = Sable.HELPER.projectOutOfSubLevel(level, ropeStart());
        double ground = groundBelow(level, top);
        switch (state) {
            case LOWER -> {
                if (ground < 0.0) {
                    ShipRecorder.LOGGER.warn("Rappel winch at {} has no ground within {} blocks below", BlockPos.containing(top), MAX_ROPE);
                    state = State.RAISE;
                } else {
                    rope = Math.min(ground, rope + ROPE_SPEED);
                    if (rope >= ground - 0.01) {
                        state = State.DROP;
                    }
                }
            }
            case DROP -> {
                rope = ground < 0.0 ? rope : ground;
                if (left > 0 && --cooldown <= 0) {
                    left--;
                    cooldown = TICKS_BETWEEN;
                    spawn(level, top);
                }
                slide(top);
                if (left == 0 && climbers.isEmpty()) {
                    state = State.RAISE;
                    sound(SoundEvents.CHAIN_STEP, 0.7F);
                }
            }
            case RAISE -> {
                rope = Math.max(0.0, rope - ROPE_SPEED);
                if (rope == 0.0) {
                    state = State.IDLE;
                }
            }
            default -> {
            }
        }
        if (Math.abs(rope - syncedRope) > 0.02 || rope == 0.0 && syncedRope != 0.0) {
            syncedRope = rope;
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
        }
    }

    /** Distance to the ground straight below, or -1. The own ship does not count, other ships do. */
    private double groundBelow(ServerLevel level, Vec3 top) {
        ClipContext ray = new ClipContext(top, top.subtract(0.0, MAX_ROPE, 0.0), ClipContext.Block.COLLIDER, ClipContext.Fluid.ANY, CollisionContext.empty());
        ((ClipContextExtension) ray).sable$setIgnoredSubLevel(Sable.HELPER.getContaining(this));
        BlockHitResult hit = level.clip(ray);
        return hit.getType() == HitResult.Type.MISS ? -1.0 : top.y - Sable.HELPER.projectOutOfSubLevel(level, hit.getLocation()).y;
    }

    private void spawn(ServerLevel level, Vec3 top) {
        EntityType<?> type = BuiltInRegistries.ENTITY_TYPE.getOptional(mobId).orElse(EntityType.PILLAGER);
        if (!(type.create(level) instanceof Mob mob)) {
            return;
        }
        SubLevel ship = Sable.HELPER.getContaining(this);
        Direction facing = getBlockState().getValue(RappelWinchBlock.FACING);
        Vec3 out = new Vec3(facing.getStepX(), 0.0, facing.getStepZ());
        if (ship != null) {
            out = ship.logicalPose().transformNormal(out);
        }
        Climber climber = new Climber(mob, new Vec3(out.x, 0.0, out.z).normalize().scale(0.3));
        float yaw = (float) Math.toDegrees(Mth.atan2(out.x, -out.z));
        mob.moveTo(top.x + climber.side.x, top.y - climber.depth, top.z + climber.side.z, yaw, 0.0F);
        mob.setYHeadRot(yaw);
        mob.setYBodyRot(yaw);
        EventHooks.finalizeMobSpawn(mob, level, level.getCurrentDifficultyAt(mob.blockPosition()), MobSpawnType.EVENT, null);
        mob.setPersistenceRequired();
        mob.setNoAi(true);
        mob.setNoGravity(true);
        mob.getPersistentData().putBoolean(HANGING, true);
        climbers.add(climber);
        if (!level.addFreshEntity(mob)) {
            climbers.remove(climber);
        }
        level.playSound(null, top.x, top.y, top.z, SoundEvents.LEASH_KNOT_PLACE, SoundSource.HOSTILE, 1.0F, 0.8F);
    }

    /** Depth is the way from the top of the rope to the feet. */
    private void slide(Vec3 top) {
        for (Iterator<Climber> it = climbers.iterator(); it.hasNext();) {
            Climber climber = it.next();
            Mob mob = climber.mob;
            if (!mob.isAlive() || mob.isRemoved()) {
                letGo(mob);
                it.remove();
                continue;
            }
            double toGround = rope - climber.depth;
            climber.depth = Math.min(rope, climber.depth + (toGround < 1.5 ? LAND : SLIDE));
            mob.setPos(top.x + climber.side.x, top.y - climber.depth, top.z + climber.side.z);
            mob.setDeltaMovement(Vec3.ZERO);
            mob.resetFallDistance();
            if (climber.depth >= rope - 0.01) {
                letGo(mob);
                // everybody steps aside in another direction, so that the next one has room
                mob.setDeltaMovement(climber.side.yRot((left % 3 - 1) * 1.2F).scale(1.2));
                it.remove();
            }
        }
    }

    private static void letGo(Mob mob) {
        mob.setNoAi(false);
        mob.setNoGravity(false);
        mob.getPersistentData().remove(HANGING);
    }

    private void sound(net.minecraft.sounds.SoundEvent sound, float pitch) {
        if (level != null) {
            Vec3 at = Sable.HELPER.projectOutOfSubLevel(level, ropeStart());
            level.playSound(null, at.x, at.y, at.z, sound, SoundSource.BLOCKS, 1.5F, pitch);
        }
    }

    /** The winch is gone or unloaded: whoever still hangs on the rope falls. */
    @Override
    public void setRemoved() {
        climbers.forEach(climber -> letGo(climber.mob));
        climbers.clear();
        super.setRemoved();
    }

    static void onJoin(EntityJoinLevelEvent event) {
        if (event.loadedFromDisk() && event.getEntity() instanceof Mob mob && mob.getPersistentData().getBoolean(HANGING)) {
            letGo(mob);
        }
    }

    // ---------------------------------------------------------------- saving

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.putInt("Squad", squad);
        tag.putString("Mob", mobId.toString());
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        if (tag.contains("Squad")) {
            squad = Mth.clamp(tag.getInt("Squad"), 1, MAX_SQUAD);
        }
        ResourceLocation id = ResourceLocation.tryParse(tag.getString("Mob"));
        if (id != null && !id.getPath().isEmpty()) {
            mobId = id;
        }
        if (tag.contains("Rope")) {
            syncedRope = tag.getDouble("Rope");
        }
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        CompoundTag tag = saveCustomOnly(registries);
        tag.putDouble("Rope", syncedRope);
        return tag;
    }

    @Override
    public ClientboundBlockEntityDataPacket getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }
}
