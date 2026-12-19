package local.artificesprintpose;

import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.phys.Vec3;

/**
 * CS-style jump penalty: every jump within the reset window lowers the next jump,
 * until the player has not jumped for the configured time.
 */
public final class JumpPenalty {
    private static int consecutiveJumps = 0;
    private static long lastJumpTick = Long.MIN_VALUE;
    /** Multiplier for the jump currently being executed; 1 outside of a jump. */
    private static float activeMultiplier = 1f;
    /** Horizontal speed multiplier for the jump currently being executed. */
    private static float activeSpeedMultiplier = 1f;

    private JumpPenalty() {}

    public static void beginJump(LocalPlayer player) {
        if (!SprintPoseConfig.JUMP_PENALTY_ENABLED.get()) {
            activeMultiplier = 1f;
            activeSpeedMultiplier = 1f;
            return;
        }
        long now = player.level().getGameTime();
        long resetTicks = Math.round(SprintPoseConfig.JUMP_PENALTY_RESET_SECONDS.get() * 20.0);
        long since = now - lastJumpTick;
        if (lastJumpTick == Long.MIN_VALUE || since < 0 || since >= resetTicks) {
            consecutiveJumps = 0;
        }
        float perJump = SprintPoseConfig.JUMP_PENALTY_PER_JUMP.get().floatValue();
        float min = SprintPoseConfig.JUMP_PENALTY_MIN_MULTIPLIER.get().floatValue();
        activeMultiplier = Math.max(min, 1f - perJump * consecutiveJumps);
        float speedPerJump = SprintPoseConfig.SPEED_PENALTY_PER_JUMP.get().floatValue();
        float speedMin = SprintPoseConfig.SPEED_PENALTY_MIN_MULTIPLIER.get().floatValue();
        activeSpeedMultiplier = Math.max(speedMin, 1f - speedPerJump * consecutiveJumps);
        consecutiveJumps++;
        lastJumpTick = now;
    }

    /** Called after the jump velocity has been applied: slows the horizontal momentum of the jump. */
    public static void endJump(LocalPlayer player) {
        float m = activeSpeedMultiplier;
        if (m < 1f) {
            Vec3 v = player.getDeltaMovement();
            player.setDeltaMovement(v.x * m, v.y, v.z * m);
        }
        if (player.isSprinting() && isSprintLocked(player)) player.setSprinting(false);
        activeMultiplier = 1f;
        activeSpeedMultiplier = 1f;
    }

    /**
     * True after the configured number of consecutive jumps, until the penalty resets.
     * While true the player cannot sprint.
     */
    public static boolean isSprintLocked(LocalPlayer player) {
        if (!SprintPoseConfig.JUMP_PENALTY_ENABLED.get()) return false;
        int limit = SprintPoseConfig.STOP_SPRINT_AFTER_JUMPS.get();
        if (limit <= 0 || consecutiveJumps < limit || lastJumpTick == Long.MIN_VALUE) return false;
        long since = player.level().getGameTime() - lastJumpTick;
        long resetTicks = Math.round(SprintPoseConfig.JUMP_PENALTY_RESET_SECONDS.get() * 20.0);
        return since >= 0 && since < resetTicks;
    }

    public static float multiplier() {
        return activeMultiplier;
    }
}
