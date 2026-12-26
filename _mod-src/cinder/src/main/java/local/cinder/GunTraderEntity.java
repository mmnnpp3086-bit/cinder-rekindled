package local.cinder;

import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.Level;

/**
 * Villager with eye patch, monocle, lumberjack shirt and leather apron. Only a look: Easy NPC's Doppler can take
 * the model of any registered mob (never a custom skin), so trades, dialogs and AI all come from the Doppler.
 */
public class GunTraderEntity extends PathfinderMob {
    public GunTraderEntity(EntityType<? extends GunTraderEntity> type, Level level) {
        super(type, level);
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Mob.createMobAttributes().add(Attributes.MOVEMENT_SPEED, 0.5);
    }

    @Override
    public boolean removeWhenFarAway(double distanceToClosestPlayer) {
        return false;
    }
}
