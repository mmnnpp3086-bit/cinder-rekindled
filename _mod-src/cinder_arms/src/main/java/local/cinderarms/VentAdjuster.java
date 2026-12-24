package local.cinderarms;

import io.redspace.irons_artifice.item.GunItem;
import io.redspace.irons_artifice.item.animation_adjuster.AnimationAdjuster;
import software.bernie.geckolib.animation.AnimationState;
import software.bernie.geckolib.model.GeoModel;

/** Gerät 06: Lamellen im Handschutz öffnen sich beim Aufladen. Wird nur beim Zeichnen aufgerufen, also nur auf dem Client. */
public final class VentAdjuster implements AnimationAdjuster {
    @Override
    public void adjust(AnimationState<GunItem> state, GeoModel<GunItem> model) {
        local.cinderarms.client.VentAir.moveLouvres(state, model);
    }
}
