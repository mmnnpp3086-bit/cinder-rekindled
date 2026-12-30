package local.shiprecorder;

import dev.ryanhcode.sable.Sable;
import dev.ryanhcode.sable.api.SubLevelHelper;
import dev.ryanhcode.sable.companion.math.Pose3d;
import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import dev.ryanhcode.sable.sublevel.SubLevel;
import dev.ryanhcode.sable.sublevel.system.SubLevelPhysicsSystem;
import java.util.ArrayList;
import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaterniond;
import org.joml.Vector3d;
import org.joml.Vector3dc;

/**
 * Drives one ship along a route. The ship stays a normal physics body, but every substep it gets exactly the velocity
 * that leads to the next pose and is then set onto that pose, so gravity, lift and collisions cannot push it off course.
 */
final class Playback {
    /** The ship leaves after this long even if somebody still hangs on a rope. */
    private static final double DROP_TIMEOUT = 90.0;
    /** Seconds it hovers before the ropes fall, and after they are back in. */
    private static final double DROP_LEAD = 1.0;
    /** The vibration is full from this part of the top speed of the route on, unless a mission has its own speed for it,
     * and this much is left when it hovers. */
    private static final double SHAKE_FULL = 0.7, SHAKE_HOVER = 0.03;
    /** How fast the vibration follows the speed, per tick. */
    private static final double SHAKE_CHANGE = 0.04;
    /** Change of the pace per tick when the ship has to wait. */
    private static final double PACE_CHANGE = 0.04;

    final ServerSubLevel ship;
    final String name;
    final boolean loop;
    private final Route route;
    private final double speed;
    private final double shake;
    private final Vector3d anchor;
    /** Speed in blocks per tick from which on the vibration is full. */
    private final double shakeSpeed;
    /** Part of the full vibration, by the speed. */
    private double vibration;
    /** The mission that this flight belongs to, or null. */
    @Nullable
    final MissionRun run;
    /** 1 in normal flight, down to 0 when the ship slows down to wait for the squad. */
    private double pace = 1.0;
    /** Route time in ticks at the end of the last substep. */
    private double time;
    /** Seconds since the start, stops included. */
    private double clock;
    private int nextStop;
    private double stopped;
    private boolean dropping;
    private double emptySince = -1.0;
    private final Vector3d targetPosition = new Vector3d();
    private final Quaterniond targetOrientation = new Quaterniond();

    Playback(ServerSubLevel ship, String name, Route route, boolean loop, double speed, double shake) {
        this(ship, name, route, loop, speed, shake, null);
    }

    Playback(ServerSubLevel ship, String name, Route route, double shake, MissionRun run) {
        this(ship, name, route, false, 1.0, shake, run);
    }

    private Playback(ServerSubLevel ship, String name, Route route, boolean loop, double speed, double shake, @Nullable MissionRun run) {
        this.run = run;
        this.ship = ship;
        this.name = name;
        this.route = route;
        this.loop = loop;
        this.speed = speed;
        this.shake = shake;
        this.shakeSpeed = run != null && run.mission.shakeSpeed() > 0.0 ? run.mission.shakeSpeed() / 20.0 : route.topSpeed() * SHAKE_FULL;
        this.anchor = new Vector3d(ship.logicalPose().rotationPoint());
    }

    /** Puts the ship onto the first pose. */
    void begin(SubLevelPhysicsSystem physics) {
        computeTarget(0.0);
        jump(physics, ship, targetPosition, targetOrientation);
    }

    /** Puts a ship somewhere else at once, together with everything that is joined to it (wings on bearings, for
     * example) and everybody who stands on it. */
    static void jump(SubLevelPhysicsSystem physics, ServerSubLevel ship, Vector3d target, Quaterniond orientation) {
        Pose3d before = new Pose3d(ship.logicalPose());
        Quaterniond turn = new Quaterniond(orientation).mul(new Quaterniond(before.orientation()).conjugate());
        List<SubLevel> chain = List.copyOf(SubLevelHelper.getConnectedChain(ship));
        List<Entity> crew = new ArrayList<>();
        for (SubLevel part : chain) {
            crew.addAll(ship.getLevel().getEntities((Entity) null, part.boundingBox().toMojang().inflate(3.0),
                entity -> !entity.isPassenger() && !crew.contains(entity) && isOn(entity, chain)));
        }
        for (SubLevel part : chain) {
            if (part != ship && part instanceof ServerSubLevel joined && !joined.isRemoved()) {
                Vector3d position = turn.transform(new Vector3d(joined.logicalPose().position()).sub(before.position())).add(target);
                place(physics, joined, position, new Quaterniond(turn).mul(joined.logicalPose().orientation()).normalize());
            }
        }
        place(physics, ship, target, orientation);
        for (Entity entity : crew) {
            Vector3d position = turn.transform(new Vector3d(entity.getX(), entity.getY(), entity.getZ()).sub(before.position())).add(target);
            if (entity instanceof ServerPlayer player) {
                player.connection.teleport(position.x, position.y, position.z, player.getYRot(), player.getXRot());
            } else {
                entity.moveTo(position.x, position.y, position.z);
            }
            entity.setDeltaMovement(Vec3.ZERO);
        }
    }

    /** Whether the entity stands on one of these ships. Most entities around stand on none, and those in a plot move by themselves. */
    private static boolean isOn(Entity entity, List<SubLevel> ships) {
        SubLevel tracked = Sable.HELPER.getTrackingSubLevel(entity);
        return tracked != null && ships.contains(tracked) && Sable.HELPER.getContaining(entity) == null;
    }

    private static void place(SubLevelPhysicsSystem physics, ServerSubLevel body, Vector3d position, Quaterniond orientation) {
        physics.getPipeline().resetVelocity(body);
        physics.getPipeline().teleport(body, position, orientation);
        body.updateLastPose();
        body.updateBoundingBox();
        body.forceUpdateGlobalBounds();
    }

    /** Once per tick: waits at stops and lets the crew down. */
    void tick() {
        if (run != null) {
            run.tick(time);
            pace = Math.clamp(pace + (run.isWaiting() ? -PACE_CHANGE : PACE_CHANGE), 0.0, 1.0);
        }
        Route.Stop stop = currentStop();
        double fast = stop != null || shakeSpeed < 1.0E-6 ? 0.0 : Math.min(1.0, route.speed(time) * pace / shakeSpeed);
        if (run != null) {
            fast *= run.shake();
        }
        vibration += (Math.max(SHAKE_HOVER, fast) - vibration) * SHAKE_CHANGE;
        if (stop == null) {
            return;
        }
        stopped += 0.05;
        boolean leave;
        if (stop.drop()) {
            if (!dropping && stopped >= DROP_LEAD) {
                dropping = true;
                emptySince = -1.0;
                RappelWinchBlockEntity.on(ship).forEach(RappelWinchBlockEntity::startDrop);
            }
            if (dropping && RappelWinchBlockEntity.on(ship).stream().noneMatch(RappelWinchBlockEntity::isBusy)) {
                emptySince = emptySince < 0.0 ? stopped : emptySince;
            }
            leave = emptySince >= 0.0 && stopped >= emptySince + DROP_LEAD && stopped >= stop.seconds() || stopped >= DROP_TIMEOUT;
        } else {
            leave = stopped >= stop.seconds();
        }
        if (leave) {
            stopped = 0.0;
            dropping = false;
            nextStop++;
        }
    }

    private Route.Stop currentStop() {
        if (nextStop >= route.stops().size()) {
            return null;
        }
        Route.Stop stop = route.stops().get(nextStop);
        return time >= stop.index() ? stop : null;
    }

    void beforeSubstep(SubLevelPhysicsSystem physics, double timeStep) {
        clock += timeStep;
        advance(timeStep * 20.0 * speed);
        computeTarget(time);

        Vector3d linear = new Vector3d(targetPosition).sub(ship.logicalPose().position()).div(timeStep);
        Vector3d angular = rotationVector(ship.logicalPose().orientation(), targetOrientation).div(timeStep);
        var pipeline = physics.getPipeline();
        linear.sub(pipeline.getLinearVelocity(ship, new Vector3d()));
        angular.sub(pipeline.getAngularVelocity(ship, new Vector3d()));
        pipeline.addLinearAndAngularVelocity(ship, linear, angular);
    }

    private void advance(double ticks) {
        if (currentStop() != null) {
            return;
        }
        time += ticks * pace;
        if (nextStop < route.stops().size()) {
            time = Math.min(time, route.stops().get(nextStop).index());
        }
        int end = route.size() - 1;
        if (time >= end) {
            // a stop on the last pose is waited for before the loop starts over
            if (loop && end > 0 && nextStop >= route.stops().size()) {
                time %= end;
                nextStop = 0;
            } else {
                time = end;
            }
        }
    }

    void afterSubstep(SubLevelPhysicsSystem physics) {
        physics.getPipeline().teleport(ship, targetPosition, targetOrientation);
        physics.updatePose(ship);
    }

    /** Non-looping route is over; the ship hovers at the last pose until it is released. */
    boolean isHolding() {
        return !loop && time >= route.size() - 1 && nextStop >= route.stops().size();
    }

    /** The ship is far out where nothing happens, so the world below is not loaded for it. */
    boolean isFarOut() {
        return run != null && run.isFarOut(time);
    }

    String state() {
        if (run != null) {
            return ", mission with " + run.guardsAlive() + " guards" + (run.isWaiting() ? ", waiting for the squad" : "");
        }
        if (currentStop() != null) {
            return dropping ? ", dropping the squad" : ", hovering";
        }
        return isHolding() ? ", holding at the end" : loop ? ", looping" : "";
    }

    double seconds() {
        return time / 20.0;
    }

    double lengthSeconds() {
        return (route.size() - 1) / 20.0;
    }

    /** The physics position of a ship is its centre of mass, which moves when blocks are lost; the anchor does not. */
    private void computeTarget(double routeTime) {
        route.sample(routeTime, targetPosition, targetOrientation);
        Shake.apply(clock, shake * vibration, targetPosition, targetOrientation);
        Vector3dc centerOfMass = ship.logicalPose().rotationPoint();
        targetPosition.add(targetOrientation.transform(new Vector3d(centerOfMass).sub(anchor)));
    }

    private static Vector3d rotationVector(Quaterniond from, Quaterniond to) {
        Quaterniond delta = new Quaterniond(to).mul(new Quaterniond(from).conjugate()).normalize();
        if (delta.w < 0.0) {
            delta.set(-delta.x, -delta.y, -delta.z, -delta.w);
        }
        Vector3d axis = new Vector3d(delta.x, delta.y, delta.z);
        double sin = axis.length();
        return sin < 1.0E-9 ? axis.zero() : axis.mul(2.0 * Math.atan2(sin, delta.w) / sin);
    }
}
