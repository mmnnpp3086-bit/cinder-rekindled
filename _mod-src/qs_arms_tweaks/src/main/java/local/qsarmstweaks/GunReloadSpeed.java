package local.qsarmstweaks;

import io.redspace.irons_artifice.data.ShotComponentMap;
import io.redspace.irons_artifice.data.ShotComponents;
import io.redspace.irons_artifice.data.Value;
import io.redspace.irons_artifice.gun.GunProfile;
import io.redspace.irons_artifice.gun.Guns;

/**
 * Base reload speed of selected guns (GunProfileReloadSpeedMixin). Reload time, animation, sound cues and the
 * tooltip all scale with this value, and reload modifiers multiply on top of it.
 */
public final class GunReloadSpeed {
    private GunReloadSpeed() {
    }

    /** Musket: 4 s instead of 3 s. */
    public static final double MUSKET_RELOAD_SECONDS = 4.0;

    /** Black Powder Revolver: 3 s instead of 2 s. */
    public static final double BLACKPOWDER_REVOLVER_RELOAD_SECONDS = 3.0;

    /** Six-Shooter: 2 s instead of 1 s. */
    public static final double SIX_SHOOTER_RELOAD_SECONDS = 2.0;

    /** Blunderbuss: 2 s instead of 1.5 s (Over/Under in cinder_arms matches). */
    public static final double BLUNDERBUSS_RELOAD_SECONDS = 2.0;

    public static void apply(GunProfile profile, ShotComponentMap base) {
        double seconds;
        if (profile == Guns.MUSKET) {
            seconds = MUSKET_RELOAD_SECONDS;
        } else if (profile == Guns.BLACKPOWDER_REVOLVER) {
            seconds = BLACKPOWDER_REVOLVER_RELOAD_SECONDS;
        } else if (profile == Guns.SIX_SHOOTER) {
            seconds = SIX_SHOOTER_RELOAD_SECONDS;
        } else if (profile == Guns.BLUNDERBUSS) {
            seconds = BLUNDERBUSS_RELOAD_SECONDS;
        } else {
            return;
        }
        base.set(ShotComponents.RELOAD_SPEED_MULTIPLIER, Value.of(profile.reloadTimeTicks() / 20.0 / seconds));
    }
}
