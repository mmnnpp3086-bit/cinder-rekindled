package local.qsarmstweaks;

import io.redspace.irons_artifice.data.ShotComponentMap;
import io.redspace.irons_artifice.data.ShotComponents;
import io.redspace.irons_artifice.data.Value;
import io.redspace.irons_artifice.gun.GunProfile;
import io.redspace.irons_artifice.gun.Guns;

/** Base damage of selected guns (GunProfileReloadSpeedMixin). DAMAGE is the sum of all pellets of one shot. */
public final class GunDamage {
    private GunDamage() {
    }

    /** Blunderbuss: 20 per shot (8 x 2.5) instead of 22, same as the Alamo and Romero in cinder_arms. */
    public static final double BLUNDERBUSS_DAMAGE = 20.0;

    public static void apply(GunProfile profile, ShotComponentMap base) {
        if (profile == Guns.BLUNDERBUSS) {
            base.set(ShotComponents.DAMAGE, Value.of(BLUNDERBUSS_DAMAGE));
        }
    }
}
