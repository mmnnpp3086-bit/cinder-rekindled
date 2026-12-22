package local.cinderarms;

import io.redspace.irons_artifice.item.GunItem;
import io.redspace.irons_artifice.item.animation_adjuster.AnimationAdjuster;
import software.bernie.geckolib.animation.AnimationState;
import software.bernie.geckolib.model.GeoModel;

/** Ladestreifen und einzelne Patrone sind nur zu sehen, solange die Hand sie beim Nachladen hält. */
public final class MosinClipAdjuster implements AnimationAdjuster {
    @Override
    public void adjust(AnimationState<GunItem> state, GeoModel<GunItem> model) {
        double t = AnimationAdjuster.reloadProgressSeconds(state);
        // clip zuerst: setHidden gilt auch für die Kinder
        show(model, "clip", t >= MosinReload.OPEN + 0.02 && t < MosinReload.CLIP_END - 0.02);
        // im Magazin verschwunden
        show(model, "clip_rounds", t >= MosinReload.OPEN + 0.02 && t < MosinReload.OPEN + 0.66);
        double round = (t - MosinReload.CLIP_END) % MosinReload.ROUND;
        show(model, "cartridge", t >= MosinReload.CLIP_END && t < MosinReload.CLOSE && round >= 0.02 && round < 0.34);
    }

    private static void show(GeoModel<GunItem> model, String bone, boolean visible) {
        model.getBone(bone).ifPresent(b -> b.setHidden(!visible));
    }
}
