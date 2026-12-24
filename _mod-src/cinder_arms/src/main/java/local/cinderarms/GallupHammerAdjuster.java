package local.cinderarms;

import io.redspace.irons_artifice.item.GunItem;
import io.redspace.irons_artifice.item.MagazineContents;
import io.redspace.irons_artifice.item.ReloadState;
import io.redspace.irons_artifice.item.animation_adjuster.AnimationAdjuster;
import net.minecraft.world.item.ItemStack;
import software.bernie.geckolib.animation.AnimationState;
import software.bernie.geckolib.cache.object.GeoBone;
import software.bernie.geckolib.constant.DataTickets;
import software.bernie.geckolib.model.GeoModel;

/** Gallup: der Hahn eines abgeschossenen Laufs bleibt unten, bis der Hebel ihn spannt. Ungerade Zahl: rechter Lauf leer. */
public final class GallupHammerAdjuster implements AnimationAdjuster {
    /** Beginn des ersten Hebel-Hubs ohne Sprung und wann er die Hähne mitnimmt, wie in GenGallupAnimations.java. */
    private static final double FIRST_STROKE = 0.4, COCK_FROM = 0.04, COCK_TO = 0.18;

    @Override
    public void adjust(AnimationState<GunItem> state, GeoModel<GunItem> model) {
        MagazineContents magazine = state.getData(GunItem.MAGAZINE_ANIMATION_TICKET);
        int count = magazine == null ? 0 : magazine.count();
        double cocked = 0;
        ItemStack stack = state.getData(DataTickets.ITEMSTACK);
        ReloadState reload = stack == null ? null : ReloadState.get(stack);
        if (reload != null) {
            double stroke = (reload.hasSkip() ? reload.skipTo() : FIRST_STROKE) + COCK_FROM;
            cocked = Math.clamp((AnimationAdjuster.reloadProgressSeconds(state) - stroke) / (COCK_TO - COCK_FROM), 0.0, 1.0);
        }
        if (cocked >= 1) return;
        if (count % 2 == 1 || count == 0) lower(model, "hammer_right", cocked);
        if (count == 0) lower(model, "hammer_left", cocked);
    }

    private static void lower(GeoModel<GunItem> model, String name, double cocked) {
        GeoBone bone = model.getBone(name).orElse(null);
        if (bone == null) return;
        if (cocked <= 0) AnimationAdjuster.restoreRestRotation(bone);
        else bone.setRotX((float) (bone.getRotX() * cocked));
    }
}
