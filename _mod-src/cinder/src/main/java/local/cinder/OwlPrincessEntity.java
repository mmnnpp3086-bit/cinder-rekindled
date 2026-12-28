package local.cinder;

import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.Level;

/**
 * Crowned owl lady in a purple dress. Only a look, like {@link GunTraderEntity}: Easy NPC's Doppler takes the model of any
 * registered mob, so dialogs, trades and AI all come from the Doppler.
 */
public class OwlPrincessEntity extends PathfinderMob {
    public OwlPrincessEntity(EntityType<? extends OwlPrincessEntity> type, Level level) {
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
