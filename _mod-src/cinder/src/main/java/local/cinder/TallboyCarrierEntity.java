package local.cinder;

import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

import javax.annotation.Nullable;

/** Tallboy with a Locked Weapon Crate on chains between his stilts. The crate falls down when he dies (loot table). */
public class TallboyCarrierEntity extends TallboyEntity {
    /** Bottom of the hanging crate above his feet. */
    private static final float CRATE_HEIGHT = 4.6f;

    public TallboyCarrierEntity(EntityType<? extends TallboyCarrierEntity> type, Level level) {
        super(type, level);
    }

    @Nullable
    @Override
    public ItemEntity spawnAtLocation(ItemStack stack, float offsetY) {
        if (!stack.is(CinderRegistry.LOCKED_WEAPON_CRATE.get())) return super.spawnAtLocation(stack, offsetY);
        ItemEntity crate = super.spawnAtLocation(LockedWeaponCrateItem.cursed(stack.getItem(), registryAccess()), CRATE_HEIGHT);
        if (crate != null) crate.setDeltaMovement(0, 0, 0);      // straight down from where it hung
        return crate;
    }
}
