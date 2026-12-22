package local.cinderarms;

import io.redspace.irons_artifice.item.GunItem;
import io.redspace.irons_artifice.item.ReloadState;
import io.redspace.irons_artifice.item.animation_adjuster.AnimationAdjuster;
import net.minecraft.world.item.ItemStack;
import software.bernie.geckolib.animation.AnimationState;
import software.bernie.geckolib.constant.DataTickets;
import software.bernie.geckolib.model.GeoModel;

/** Ladestreifen und einzelne Patrone sind nur zu sehen, solange die Hand sie beim Nachladen hält. */
public final class AvtomatClipAdjuster implements AnimationAdjuster {
    @Override
    public void adjust(AnimationState<GunItem> state, GeoModel<GunItem> model) {
        ItemStack stack = state.getData(DataTickets.ITEMSTACK);
        ReloadState reload = stack == null ? null : ReloadState.get(stack);
        boolean clip = false, clipRounds = false, cartridge = false;
        if (reload != null) {
            int rounds = reload.roundsToLoad();
            double t = AnimationAdjuster.reloadProgressSeconds(state);
            double singles = AvtomatReload.singlesStart(rounds);
            if (t >= AvtomatReload.OPEN && t < singles) {
                double c = (t - AvtomatReload.OPEN) % AvtomatReload.CLIP;
                clip = c >= 0.02 && c < 0.98;
                // danach im Magazin verschwunden
                clipRounds = c >= 0.02 && c < 0.66;
            } else if (t >= singles && t < AvtomatReload.closeStart(rounds)) {
                double r = (t - singles) % AvtomatReload.ROUND;
                cartridge = r >= 0.02 && r < 0.34;
            }
        }
        // clip zuerst: setHidden gilt auch für die Kinder
        show(model, "clip", clip);
        show(model, "clip_rounds", clipRounds);
        show(model, "cartridge", cartridge);
    }

    private static void show(GeoModel<GunItem> model, String bone, boolean visible) {
        model.getBone(bone).ifPresent(b -> b.setHidden(!visible));
    }
}
