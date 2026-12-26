package local.shiprecorder;

import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import dev.ryanhcode.sable.sublevel.system.SubLevelPhysicsSystem;
import org.joml.Quaterniond;
import org.joml.Vector3d;
import org.joml.Vector3dc;

/**
 * Drives one ship along a route. The ship stays a normal physics body, but every substep it gets exactly the velocity
 * that leads to the next pose and is then set onto that pose, so gravity, lift and collisions cannot push it off course.
 */
final class Playback {
    final ServerSubLevel ship;
    final String name;
    final boolean loop;
    private final Route route;
    private final double speed;
    private final Vector3d anchor;
    /** Route time in ticks at the end of the last substep. */
    private double time;
    private final Vector3d targetPosition = new Vector3d();
    private final Quaterniond targetOrientation = new Quaterniond();

    Playback(ServerSubLevel ship, String name, Route route, boolean loop, double speed) {
        this.ship = ship;
        this.name = name;
        this.route = route;
        this.loop = loop;
        this.speed = speed;
        this.anchor = new Vector3d(ship.logicalPose().rotationPoint());
    }

    /** Puts the ship onto the first pose. */
    void begin(SubLevelPhysicsSystem physics) {
        computeTarget(0.0);
        physics.getPipeline().resetVelocity(ship);
        physics.getPipeline().teleport(ship, targetPosition, targetOrientation);
        ship.updateLastPose();
        ship.updateBoundingBox();
        ship.forceUpdateGlobalBounds();
    }

    void beforeSubstep(SubLevelPhysicsSystem physics, double timeStep) {
        time += timeStep * 20.0 * speed;
        int end = route.size() - 1;
        if (loop && end > 0) {
            time %= end;
        } else if (time > end) {
            time = end;
        }
        computeTarget(time);

        Vector3d linear = new Vector3d(targetPosition).sub(ship.logicalPose().position()).div(timeStep);
        Vector3d angular = rotationVector(ship.logicalPose().orientation(), targetOrientation).div(timeStep);
        var pipeline = physics.getPipeline();
        linear.sub(pipeline.getLinearVelocity(ship, new Vector3d()));
        angular.sub(pipeline.getAngularVelocity(ship, new Vector3d()));
        pipeline.addLinearAndAngularVelocity(ship, linear, angular);
    }

    void afterSubstep(SubLevelPhysicsSystem physics) {
        physics.getPipeline().teleport(ship, targetPosition, targetOrientation);
        physics.updatePose(ship);
    }

    /** Non-looping route is over; the ship hovers at the last pose until it is released. */
    boolean isHolding() {
        return !loop && time >= route.size() - 1;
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
