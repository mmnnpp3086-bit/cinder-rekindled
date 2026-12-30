package local.shiprecorder;

import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Vec3i;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;

/** One flight of a {@link Mission}: does what is due at its points. */
final class MissionRun {
    /** The ship does not wait longer than this for somebody who still hangs on a rope (ticks). */
    private static final int WAIT = 1200;

    /** Ticks before the first and after the last action during which the world below the ship is loaded. */
    private static final int LOADED_AROUND = 100;

    final Mission mission;
    private final ServerSubLevel ship;
    private final int[] arrivals;
    /** Ticks of the route between which the world below the ship is loaded. */
    private final int loadFrom, loadUntil;
    /** From the blocks of the original ship to those of this one, zero unless it is a copy. */
    private final Vec3i offset;
    /** Where the ship goes when it is over, null for a copy, which is removed then. */
    @Nullable
    final Home home;
    private final Passengers guards;
    private int next;
    private boolean waiting;
    private int waited;

    MissionRun(Mission mission, ServerSubLevel ship, int[] arrivals, Vec3i offset, @Nullable Home home) {
        this.mission = mission;
        this.ship = ship;
        this.arrivals = arrivals;
        this.offset = offset;
        this.home = home;
        this.guards = new Passengers(ship);
        int first = arrivals.length;
        int last = -1;
        for (int i = 0; i < arrivals.length; i++) {
            if (!mission.points().get(i).actions().isEmpty()) {
                first = Math.min(first, i);
                last = i;
            }
        }
        this.loadFrom = last < 0 ? 0 : arrivals[first] - LOADED_AROUND;
        this.loadUntil = last < 0 ? Integer.MAX_VALUE : arrivals[last] + LOADED_AROUND;
    }

    /** Once per tick, after the ship has moved. @param time ticks of the route that are flown */
    void tick(double time) {
        while (next < arrivals.length && time >= arrivals[next]) {
            for (String action : mission.points().get(next).actions()) {
                act(action);
            }
            next++;
        }
        if (waiting && (squadDone() || ++waited > WAIT)) {
            waiting = false;
        }
        guards.tick();
    }

    boolean isFarOut(double time) {
        return time < loadFrom || time > loadUntil;
    }

    /** Part of the usual vibration on the stretch that is flown now. */
    double shake() {
        return mission.points().get(Math.min(next, arrivals.length - 1)).shake();
    }

    /** The ship may not leave yet. */
    boolean isWaiting() {
        return waiting;
    }

    private boolean squadDone() {
        return winches().stream().noneMatch(RappelWinchBlockEntity::isBusy);
    }

    private List<RappelWinchBlockEntity> winches() {
        return RappelWinchBlockEntity.on(ship);
    }

    private void act(String action) {
        switch (action) {
            case "guards" -> mission.guards().forEach(this::addGuard);
            case "alarm" -> DropAlarm.play(ship.getLevel(), ship.logicalPose().position());
            case "drop" -> {
                List<RappelWinchBlockEntity> winches = winches();
                if (winches.isEmpty()) {
                    ShipRecorder.LOGGER.warn("The ship of mission {} has no Rappel Winch, nobody ropes down", mission.name());
                }
                winches.forEach(winch -> winch.startDrop(mission.squad(), mission.squadInterval()));
            }
            case "wait_for_squad" -> waiting = !squadDone();
            case "remove_guards" -> guards.removeAll();
            default -> throw new IllegalStateException(action);
        }
    }

    private void addGuard(Mission.Guard guard) {
        BlockPos a = guard.floorA().offset(offset);
        BlockPos b = guard.floorB().offset(offset);
        double y = Math.max(top(a), top(b));
        guards.add(new Vec3((a.getX() + b.getX() + 1) / 2.0, y, (a.getZ() + b.getZ() + 1) / 2.0), guard.look());
    }

    private double top(BlockPos pos) {
        ServerLevel level = ship.getLevel();
        BlockState state = level.getBlockState(pos);
        VoxelShape shape = state.getCollisionShape(level, pos);
        return pos.getY() + (shape.isEmpty() ? 1.0 : shape.max(net.minecraft.core.Direction.Axis.Y));
    }

    int guardsAlive() {
        return guards.alive();
    }

    void end() {
        guards.removeAll();
        if (!ship.isRemoved()) {
            winches().forEach(RappelWinchBlockEntity::cancel);
        }
    }
}
