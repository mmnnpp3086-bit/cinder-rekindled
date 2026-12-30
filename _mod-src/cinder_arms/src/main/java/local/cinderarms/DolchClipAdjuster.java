package local.cinderarms;

import io.redspace.irons_artifice.item.GunItem;
import io.redspace.irons_artifice.item.animation_adjuster.AnimationAdjuster;
import software.bernie.geckolib.animation.AnimationState;
import software.bernie.geckolib.model.GeoModel;

/** Ladestreifen und einzelne Patrone sind nur zu sehen, solange die Hand sie beim Nachladen hält. */
public final class DolchClipAdjuster implements AnimationAdjuster {
    @Override
    public void adjust(AnimationState<GunItem> state, GeoModel<GunItem> model) {
        double t = AnimationAdjuster.reloadProgressSeconds(state);
        // clip zuerst: setHidden gilt auch für die Kinder
        show(model, "clip", t >= DolchReload.OPEN + 0.02 && t < DolchReload.CLIP_END - 0.02);
        // im Magazin verschwunden
        show(model, "clip_rounds", t >= DolchReload.OPEN + 0.02 && t < DolchReload.OPEN + DolchReload.CLIP_IN + 0.02);
        double round = (t - DolchReload.CLIP_END) % DolchReload.ROUND;
        show(model, "cartridge", t >= DolchReload.CLIP_END && t < DolchReload.CLOSE && round >= 0.02 && round < DolchReload.ROUND_IN + 0.02);
    }

    private static void show(GeoModel<GunItem> model, String bone, boolean visible) {
        model.getBone(bone).ifPresent(b -> b.setHidden(!visible));
    }
}
