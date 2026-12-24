package local.cinderarms;

import io.redspace.irons_artifice.item.AttachmentMap;
import io.redspace.irons_artifice.item.GunItem;
import io.redspace.irons_artifice.item.animation_adjuster.AnimationAdjuster;
import io.redspace.irons_artifice.registry.DataComponentRegistry;
import net.minecraft.world.item.ItemStack;
import software.bernie.geckolib.animation.AnimationState;
import software.bernie.geckolib.constant.DataTickets;
import software.bernie.geckolib.model.GeoModel;

/** Chauchat: mit Ember Sight liegt das Klappvisier nach hinten um, sonst stünde es mitten im Glas. */
public final class ChauchatSightAdjuster implements AnimationAdjuster {
    @Override
    public void adjust(AnimationState<GunItem> state, GeoModel<GunItem> model) {
        ItemStack stack = state.getData(DataTickets.ITEMSTACK);
        boolean folded = stack != null && EmberSight.ID.equals(
                stack.getOrDefault(DataComponentRegistry.ATTACHMENT.get(), AttachmentMap.EMPTY).attachments().get(EmberSight.BONE));
        model.getBone("rear_sight").ifPresent(b -> b.setRotX(folded ? (float) Math.toRadians(-88.0) : 0.0F));
    }
}
