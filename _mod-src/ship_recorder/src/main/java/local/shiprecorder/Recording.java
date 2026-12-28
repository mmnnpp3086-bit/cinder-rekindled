package local.shiprecorder;

import dev.ryanhcode.sable.companion.math.Pose3d;
import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import java.util.Arrays;
import java.util.List;
import org.joml.Vector3d;

/** A running recording of one ship. */
final class Recording {
    /** 30 minutes. */
    static final int MAX_TICKS = 20 * 60 * 30;

    final ServerSubLevel ship;
    final String name;
    /** Point on the ship that is recorded. Fixed, so that lost blocks (new centre of mass) cause no jump. */
    private final Vector3d anchor;
    private double[] data = new double[Route.STRIDE * 1200];
    private int size;

    Recording(ServerSubLevel ship, String name) {
        this.ship = ship;
        this.name = name;
        this.anchor = new Vector3d(ship.logicalPose().rotationPoint());
    }

    void sample() {
        if ((size + 1) * Route.STRIDE > data.length) {
            data = Arrays.copyOf(data, data.length * 2);
        }
        Pose3d pose = ship.logicalPose();
        Route.write(data, size++, pose.transformPosition(new Vector3d(anchor)), pose.orientation());
    }

    int size() {
        return size;
    }

    Route toRoute() {
        String dimension = ship.getLevel().dimension().location().toString();
        return new Route(dimension, Arrays.copyOf(data, size * Route.STRIDE), List.of());
    }
}
