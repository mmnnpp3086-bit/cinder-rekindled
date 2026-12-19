package local.qsarmstweaks;

import io.redspace.irons_artifice.data.HandOccupancy;
import io.redspace.irons_artifice.item.GunItem;
import io.redspace.irons_artifice.item.ReloadState;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.event.tick.EntityTickEvent;

/** Two-handed = Iron's gun whose default hand occupancy is BOTH (musket, rifles...), not pistols. */
public final class TwoHanded {
    private TwoHanded() {
    }

    public static boolean isTwoHanded(ItemStack stack) {
        return !stack.isEmpty() && stack.getItem() instanceof GunItem gun
                && gun.getGun().defaultOccupancy() == HandOccupancy.BOTH;
    }

    /** The given stack is a two-handed gun held in the entity's off hand (and not also its main-hand stack). */
    public static boolean isOffhandTwoHander(LivingEntity entity, ItemStack stack) {
        return entity != null && stack == entity.getOffhandItem() && stack != entity.getMainHandItem() && isTwoHanded(stack);
    }

    /**
     * Runs before Q's Arms' off-hand reload ticking (EntityTickEvent.Post): an off-hand two-hander that is
     * mid-reload (e.g. swapped over while reloading) loses its reload instead of finishing it there.
     */
    public static void onEntityTick(EntityTickEvent.Pre event) {
        if (event.getEntity() instanceof LivingEntity living) {
            ItemStack off = living.getOffhandItem();
            if (isOffhandTwoHander(living, off) && GunItem.isReloading(off)) {
                ReloadState.remove(off);
            }
        }
    }

    /** Off-hand item is hidden if it is a two-hander itself, or if the main hand holds a two-hander. */
    public static boolean hideOffhand(LivingEntity entity) {
        if (entity == null) {
            return false;
        }
        ItemStack off = entity.getOffhandItem();
        if (off.isEmpty()) {
            return false;
        }
        return isTwoHanded(off) || isTwoHanded(entity.getMainHandItem());
    }
}
