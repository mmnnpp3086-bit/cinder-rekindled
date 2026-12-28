package local.shiprecorder;

import dev.ryanhcode.sable.mixinterface.entity.entity_sublevel_collision.EntityMovementExtension;
import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import dev.ryanhcode.sable.sublevel.SubLevel;
import java.util.ArrayList;
import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.phys.Vec3;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.event.EventHooks;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;

/** Mobs that a ship moves: guards that stand still on board, and the squad on the ropes. */
final class Passengers {
    static final ResourceLocation SPECILLAGER = ResourceLocation.fromNamespaceAndPath("cinder", "specillager");
    private static final boolean GUNS = ModList.get().isLoaded("irons_artifice");
    /** Mark on mobs that hang on a rope, to free those that were saved in the middle of it. */
    private static final String HANGING = "ship_recorder:hanging";
    /** Mark on guards; saved ones are left over, because the flight puts up new ones. */
    private static final String GUARD = "ship_recorder:guard";

    /** A place on board. The mob comes and goes with the chunks that the ship flies through; once killed it stays dead. */
    private static final class Place {
        final Vec3 position;
        final Vec3 look;
        Mob mob;
        boolean dead;

        Place(Vec3 position, Vec3 look) {
            this.position = position;
            this.look = look;
        }
    }

    private final ServerSubLevel ship;
    private final List<Place> places = new ArrayList<>();

    Passengers(ServerSubLevel ship) {
        this.ship = ship;
    }

    /** @param position feet, in the coordinates of the ship's blocks; @param look direction in the same coordinates */
    void add(Vec3 position, Vec3 look) {
        places.add(new Place(position, look));
    }

    /** Once per tick, after the ship has moved. */
    void tick() {
        ServerLevel level = ship.getLevel();
        for (Place place : places) {
            if (place.mob != null && place.mob.isRemoved() && place.mob.getRemovalReason() == Entity.RemovalReason.KILLED || place.mob != null && place.mob.isDeadOrDying()) {
                place.dead = true;
            }
            if (place.dead) {
                continue;
            }
            Vec3 at = ship.logicalPose().transformPosition(place.position);
            Vec3 look = ship.logicalPose().transformNormal(place.look);
            float yaw = (float) Math.toDegrees(Mth.atan2(-look.x, look.z));
            if (!level.isPositionEntityTicking(BlockPos.containing(at))) {
                if (place.mob != null) {
                    place.mob.discard();
                    place.mob = null;
                }
                continue;
            }
            if (place.mob == null || place.mob.isRemoved()) {
                place.mob = spawn(level, at, yaw, ship);
                if (place.mob == null) {
                    continue;
                }
            }
            Mob mob = place.mob;
            mob.setPos(at);
            face(mob, yaw);
            mob.setDeltaMovement(Vec3.ZERO);
            mob.resetFallDistance();
            ((EntityMovementExtension) mob).sable$setTrackingSubLevel(ship);
        }
    }

    void removeAll() {
        for (Place place : places) {
            if (place.mob != null) {
                place.mob.discard();
            }
        }
        places.clear();
    }

    int alive() {
        return (int) places.stream().filter(place -> !place.dead).count();
    }

    @Nullable
    private static Mob spawn(ServerLevel level, Vec3 at, float yaw, ServerSubLevel ship) {
        Mob mob = create(level, SPECILLAGER);
        if (mob == null) {
            return null;
        }
        mob.moveTo(at.x, at.y, at.z, yaw, 0.0F);
        prepare(level, mob, ship);
        mob.getPersistentData().remove(HANGING);
        mob.getPersistentData().putBoolean(GUARD, true);
        return level.addFreshEntity(mob) ? mob : null;
    }

    /** The mob with this id, or a pillager if there is none. */
    @Nullable
    static Mob create(ServerLevel level, ResourceLocation id) {
        EntityType<?> type = BuiltInRegistries.ENTITY_TYPE.getOptional(id).orElse(EntityType.PILLAGER);
        return type.create(level) instanceof Mob mob ? mob : null;
    }

    /** Turns the body to where the mob aims, or to this side if it has no target. */
    static void face(Mob mob, float yaw) {
        if (mob.getTarget() == null) {
            mob.setYHeadRot(yaw);
            mob.setXRot(0.0F);
        } else {
            yaw = mob.getYHeadRot();
        }
        mob.setYRot(yaw);
        mob.setYBodyRot(yaw);
    }

    /** Equips a mob and keeps it from walking until {@link #letGo}. With a gun it shoots, without one it is stiff. */
    static void prepare(ServerLevel level, Mob mob, @Nullable SubLevel ship) {
        EventHooks.finalizeMobSpawn(mob, level, level.getCurrentDifficultyAt(mob.blockPosition()), MobSpawnType.EVENT, null);
        mob.setPersistenceRequired();
        mob.setNoAi(!GUNS || !PassengerGunGoal.giveTo(mob, ship));
        mob.setNoGravity(true);
        mob.getPersistentData().putBoolean(HANGING, true);
    }

    static void letGo(Mob mob) {
        if (GUNS) {
            PassengerGunGoal.takeFrom(mob);
        }
        mob.setNoAi(false);
        mob.setNoGravity(false);
        mob.getPersistentData().remove(HANGING);
        ((EntityMovementExtension) mob).sable$setTrackingSubLevel(null);
    }

    static void register() {
        if (GUNS) {
            PassengerGunGoal.register();
        }
    }

    static void onJoin(EntityJoinLevelEvent event) {
        if (!event.loadedFromDisk() || !(event.getEntity() instanceof Mob mob)) {
            return;
        }
        CompoundTag data = mob.getPersistentData();
        if (data.getBoolean(GUARD)) {
            event.setCanceled(true);
        } else if (data.getBoolean(HANGING)) {
            letGo(mob);
        }
    }
}
