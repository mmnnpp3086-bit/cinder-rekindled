package local.cinder;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.EnumSet;

/** The first time a player comes close: he eats his one chorus fruit within two seconds, is gone, and comes back from somewhere else. */
final class SpecillagerChorusGoal extends Goal {
    private static final int EAT_TICKS = 40, HIDE_TICKS = 40;
    private static final double CLOSE = 6;
    private static final double MIN = 12, MAX = 24, FROM_TARGET = 12;

    private final SpecillagerEntity mob;
    private int ticks;

    SpecillagerChorusGoal(SpecillagerEntity mob) {
        this.mob = mob;
        setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
    }

    @Override
    public boolean canUse() {
        if (!mob.hasFruit() || mob.isPassenger()) return false;
        Player near = mob.level().getNearestPlayer(mob.getX(), mob.getY(), mob.getZ(), CLOSE, p -> p instanceof Player player && mob.canAttack(player));
        if (near == null || !mob.getSensing().hasLineOfSight(near)) return false;
        mob.setTarget(near);
        return true;
    }

    /** Once begun he finishes it, also when the player looks away. */
    @Override
    public boolean canContinueToUse() {
        return ticks < EAT_TICKS && mob.isAlive();
    }

    @Override
    public boolean requiresUpdateEveryTick() {
        return true;
    }

    @Override
    public void start() {
        ticks = 0;
        mob.takeFruit();
        mob.getNavigation().stop();
        mob.getMoveControl().strafe(0, 0);
        mob.setAggressive(true);
        mob.setAction(SpecillagerEntity.ACTION_EAT, new ItemStack(Items.CHORUS_FRUIT));
    }

    @Override
    public void stop() {
        mob.setAction(SpecillagerEntity.ACTION_NONE, ItemStack.EMPTY);
        mob.setAggressive(false);
    }

    @Override
    public void tick() {
        LivingEntity target = mob.getTarget();
        if (target != null) mob.getLookControl().setLookAt(target, 30, 30);
        if (target != null && !mob.sidestep.tick(target, 14, 64)) mob.sidestep.back(target);
        ticks++;
        if (ticks >= 5 && ticks % 4 == 0 && ticks < EAT_TICKS) mob.eatEffects(mob.getOffhandItem());
        if (ticks == EAT_TICKS) {
            mob.playSound(SoundEvents.PLAYER_BURP, 0.5f, 0.9f + mob.getRandom().nextFloat() * 0.1f);
            if (vanish(target)) mob.hiding = HIDE_TICKS;
        }
    }

    /** Behind cover if there is any, otherwise just away. */
    private boolean vanish(LivingEntity target) {
        ServerLevel level = (ServerLevel) mob.level();
        RandomSource random = mob.getRandom();
        Vec3 from = mob.position();
        for (int i = 0; i < 48; i++) {
            double angle = random.nextDouble() * Math.PI * 2, distance = MIN + random.nextDouble() * (MAX - MIN);
            Vec3 to = ground(level, from.x + Math.cos(angle) * distance, from.y, from.z + Math.sin(angle) * distance);
            if (to == null || target != null && (to.distanceToSqr(target.position()) < FROM_TARGET * FROM_TARGET || i < 32 && visible(level, target, to))) continue;
            if (!mob.randomTeleport(to.x, to.y, to.z, true)) continue;
            if (GameManager.inSaveZone(level.getServer(), mob)) {
                mob.teleportTo(from.x, from.y, from.z);
                continue;
            }
            level.playSound(null, from.x, from.y, from.z, SoundEvents.CHORUS_FRUIT_TELEPORT, SoundSource.HOSTILE, 1, 1);
            mob.playSound(SoundEvents.CHORUS_FRUIT_TELEPORT, 1, 1);
            mob.resetFallDistance();
            return true;
        }
        return false;
    }

    private static Vec3 ground(ServerLevel level, double x, double y, double z) {
        BlockPos.MutableBlockPos pos = BlockPos.containing(x, y + 7, z).mutable();
        if (!level.isLoaded(pos)) return null;
        for (int i = 0; i < 18; i++, pos.move(0, -1, 0)) {
            if (level.getBlockState(pos).blocksMotion()) return i == 0 ? null : new Vec3(pos.getX() + 0.5, pos.getY() + 1, pos.getZ() + 0.5);
        }
        return null;
    }

    private boolean visible(ServerLevel level, LivingEntity target, Vec3 feet) {
        return level.clip(new ClipContext(target.getEyePosition(), feet.add(0, 1.5, 0), ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, mob)).getType() == HitResult.Type.MISS;
    }
}
