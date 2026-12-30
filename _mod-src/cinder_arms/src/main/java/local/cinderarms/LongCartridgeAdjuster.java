package local.cinderarms;

import io.redspace.irons_artifice.item.GunItem;
import io.redspace.irons_artifice.item.animation_adjuster.AnimationAdjuster;
import software.bernie.geckolib.animation.AnimationState;
import software.bernie.geckolib.model.GeoModel;

/** Uppercut und Chaincut: die lange Patrone ist nur zu sehen, solange die Hand sie beim Nachladen hält (Zeiten: tools/uppercut/GenUppercutAnimations.java). */
public final class LongCartridgeAdjuster implements AnimationAdjuster {
    /** Innerhalb einer Patrone: Hand mit der neuen Patrone da, Patrone ganz drin. */
    static final double IN_HAND = 0.64, PUSHED_IN = 0.94;

    @Override
    public void adjust(AnimationState<GunItem> state, GeoModel<GunItem> model) {
        double t = AnimationAdjuster.reloadProgressSeconds(state) - CinderGuns.CONVERSION_LOOP_START;
        double round = t % CinderGuns.UPPERCUT_ROUND;
        boolean visible = t >= 0 && round >= IN_HAND && round < PUSHED_IN + 0.05;
        model.getBone("cartridge").ifPresent(b -> b.setHidden(!visible));
    }
}
