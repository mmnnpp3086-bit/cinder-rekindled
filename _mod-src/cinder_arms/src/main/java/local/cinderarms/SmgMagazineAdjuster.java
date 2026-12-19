package local.cinderarms;

import io.redspace.irons_artifice.item.GunItem;
import io.redspace.irons_artifice.item.MagazineContents;
import io.redspace.irons_artifice.item.animation_adjuster.AnimationAdjuster;
import java.util.Optional;
import software.bernie.geckolib.animation.AnimationState;
import software.bernie.geckolib.cache.object.GeoBone;
import software.bernie.geckolib.model.GeoModel;

/**
 * Wie Iron's HARMONICA_MAGAZINE, aber für 20 Schuss: das Magazin rutscht pro Schuss ein Stück zur Seite.
 * Voll = Position 0, leer = MAG_TRAVEL Pixel. Das Original rechnet fest mit 10 Schuss und 4 Pixeln.
 * MAG_TRAVEL passt zum 10 Pixel breiten Magazin im neuen Modell (10 - 4 = 6, wie beim Original 8 - 4 = 4)
 * und muss zur Startposition der reload-Animation (magazine position x bei 0.0 s) passen.
 */
public final class SmgMagazineAdjuster implements AnimationAdjuster {
    public static final float MAG_TRAVEL = 6.0f;

    @Override
    public void adjust(AnimationState<GunItem> state, GeoModel<GunItem> model) {
        double reloadSeconds = AnimationAdjuster.reloadProgressSeconds(state);
        MagazineContents mag = state.getData(GunItem.MAGAZINE_ANIMATION_TICKET);
        Optional<GeoBone> bone = model.getBone("magazine");
        if (bone.isEmpty() || mag == null) return;
        if (reloadSeconds > 0.42) return; // ab hier übernimmt die reload-Animation
        float empty = 1.0f - Math.min(mag.count(), CinderGuns.SMG_MAGAZINE) / (float) CinderGuns.SMG_MAGAZINE;
        GeoBone b = bone.get();
        b.updatePosition(MAG_TRAVEL * empty, 0f, 0f);
        b.resetStateChanges();
    }
}
