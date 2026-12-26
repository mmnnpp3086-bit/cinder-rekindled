package local.cinder.client;

import io.redspace.irons_artifice.client.gun.GunArmPoses;
import io.redspace.irons_artifice.item.GunItem;
import local.cinder.TallboyEntity;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;

/** Only touched when Iron's Artifice is loaded. */
final class TallboyGunPose {
    /** The lowered gun of the players, see ThirdPersonSprintPose in artifice_sprint_pose. */
    private static final float PITCH = 40 * Mth.DEG_TO_RAD, INWARD = 15 * Mth.DEG_TO_RAD;

    private TallboyGunPose() {}

    static void apply(TallboyModel model, TallboyEntity entity, float lowered) {
        ItemStack stack = entity.getMainHandItem();
        if (!(stack.getItem() instanceof GunItem gun)) return;
        GunArmPoses.poseFor(gun).applyTransform(model, entity, entity.getMainArm());
        if (lowered <= 0) return;
        float eased = lowered * lowered * (3 - 2 * lowered);
        lower(model.rightArm, eased, -1);
        lower(model.leftArm, eased, 1);
    }

    private static void lower(ModelPart arm, float amount, int side) {
        arm.xRot = Math.min(arm.xRot + PITCH * amount, Math.max(arm.xRot, 0));
        arm.yRot += INWARD * amount * side;
    }

    static boolean isReloading(TallboyEntity entity) {
        return GunItem.isReloading(entity.getMainHandItem());
    }
}
