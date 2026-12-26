package local.cinder.client;

import io.redspace.irons_artifice.client.gun.GunArmPoses;
import io.redspace.irons_artifice.item.FireDelayState;
import io.redspace.irons_artifice.item.GunItem;
import local.cinder.ArmoredVillagerEntity;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.world.item.ItemStack;

/** Gun poses of the Illificer; only touched when Iron's Artifice is loaded. */
final class GuardGunPose {
    private GuardGunPose() {}

    static boolean holdsGun(ArmoredVillagerEntity entity) {
        return entity.getMainHandItem().getItem() instanceof GunItem;
    }

    /** Aims or reloads if the guard is fighting; false = gun is just carried. */
    static boolean aim(HumanoidModel<ArmoredVillagerEntity> model, ArmoredVillagerEntity entity) {
        ItemStack gun = entity.getMainHandItem();
        if (!entity.isAggressive() && !FireDelayState.isActive(entity, gun) && !GunItem.isReloading(gun)) return false;
        GunArmPoses.poseFor((GunItem) gun.getItem()).applyTransform(model, entity, entity.getMainArm());
        return true;
    }
}
