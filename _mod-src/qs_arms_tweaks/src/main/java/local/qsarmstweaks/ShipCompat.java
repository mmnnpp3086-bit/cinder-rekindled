package local.qsarmstweaks;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * Create Aeronautics / Sable compatibility for guns.
 * Only this class is loaded when Sable is missing; all Sable calls live in {@link Sable}.
 */
public final class ShipCompat {
    private ShipCompat() {}

    private static Boolean loaded;

    public static boolean loaded() {
        Boolean l = loaded;
        if (l == null) {
            try {
                Class.forName("dev.ryanhcode.sable.Sable", false, ShipCompat.class.getClassLoader());
                l = true;
            } catch (Throwable t) {
                l = false;
            }
            loaded = l;
        }
        return l;
    }

    /**
     * Q's Arms Addon replaces the bullet's Level.clip with its own block walk, which
     * never sees Sable sub-levels (ships). Run Sable's sub-level clip on top and return
     * the nearer hit, or null to keep the original result.
     */
    public static BlockHitResult clipShips(Level level, ClipContext context, BlockHitResult main) {
        if (!loaded()) return null;
        return Sable.clipShips(level, context, main);
    }

    /** Movement of the entity relative to the ship it stands on (per tick). */
    public static Vec3 relativeMotion(Entity entity, Vec3 delta) {
        if (!loaded()) return delta;
        return Sable.relativeMotion(entity, delta);
    }

    static final class Sable {
        private Sable() {}

        static BlockHitResult clipShips(Level level, ClipContext context, BlockHitResult main) {
            dev.ryanhcode.sable.mixinterface.clip_overwrite.ClipContextExtension ext =
                (dev.ryanhcode.sable.mixinterface.clip_overwrite.ClipContextExtension) (Object) context;
            boolean previous = ext.sable$isIgnoreMainLevel();
            BlockHitResult ship;
            ext.sable$setIgnoreMainLevel(true);
            try {
                ship = level.clip(context);
            } finally {
                ext.sable$setIgnoreMainLevel(previous);
            }
            if (ship == null || ship.getType() == HitResult.Type.MISS) return null;
            if (main != null && main.getType() != HitResult.Type.MISS) {
                Vec3 from = context.getFrom();
                var helper = dev.ryanhcode.sable.Sable.HELPER;
                Vec3 shipWorld = helper.projectOutOfSubLevel(level, ship.getLocation());
                Vec3 mainWorld = helper.projectOutOfSubLevel(level, main.getLocation());
                if (from.distanceToSqr(shipWorld) >= from.distanceToSqr(mainWorld)) return null;
            }
            return ship;
        }

        static Vec3 relativeMotion(Entity entity, Vec3 delta) {
            var helper = dev.ryanhcode.sable.Sable.HELPER;
            dev.ryanhcode.sable.sublevel.SubLevel ship = helper.getTrackingOrVehicleSubLevel(entity);
            if (ship == null) return delta;
            Vec3 local = ship.logicalPose().transformPositionInverse(entity.position());
            Vec3 shipVelocity = helper.getVelocity(entity.level(), ship, local); // blocks per second
            return delta.subtract(shipVelocity.scale(1.0 / 20.0));
        }
    }
}
