package local.cinderarms;

import io.redspace.irons_artifice.item.GunItem;
import io.redspace.irons_artifice.item.animation_adjuster.AnimationAdjuster;
import software.bernie.geckolib.animation.AnimationState;
import software.bernie.geckolib.model.GeoModel;

/** Ladestreifen und einzelne Patrone sind nur zu sehen, bis sie im Magazin der Berthier verschwunden sind. */
public final class BerthierClipAdjuster implements AnimationAdjuster {
    @Override
    public void adjust(AnimationState<GunItem> state, GeoModel<GunItem> model) {
        double t = AnimationAdjuster.reloadProgressSeconds(state);
        show(model, "clip", t >= BerthierReload.OPEN + 0.02 && t < BerthierReload.OPEN + BerthierReload.CLIP_IN + 0.05);
        double round = (t - BerthierReload.CLIP_END) % BerthierReload.ROUND;
        show(model, "cartridge", t >= BerthierReload.CLIP_END && t < BerthierReload.CLOSE && round >= 0.02 && round < BerthierReload.ROUND_IN + 0.02);
    }

    private static void show(GeoModel<GunItem> model, String bone, boolean visible) {
        model.getBone(bone).ifPresent(b -> b.setHidden(!visible));
    }
}
