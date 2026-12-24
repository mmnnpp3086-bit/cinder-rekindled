package local.cinderarms;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;

/**
 * Falli: 350 Schuss pro Minute sind 3,43 Ticks pro Schuss. Weil Iron's nur ganze Ticks kennt, wechseln sich 3 und 4 Ticks so ab,
 * dass es im Mittel genau stimmt. Dazu nach jedem fünften Schuss des Magazins dieselbe kurze Pause wie bei Clockwork Rifle und SMG
 * (qs_arms_tweaks ClockworkPauseMixin). Eingebaut in mixin/GunplayManagerMixin, Tooltip in mixin/GunItemReloadTooltipMixin.
 */
public final class FalliFire {
    public static final double SHOTS_PER_MINUTE = 350;
    /** Ticks pro Schuss, nicht gerundet. */
    public static final double FIRE_DELAY = 20 * 60 / SHOTS_PER_MINUTE;

    public static final int PAUSE_EVERY = 5;
    public static final int PAUSE_TICKS = 2;

    private FalliFire() {}

    public static boolean isFalli(ItemStack stack) {
        return stack.is(CinderArms.FALLI.get());
    }

    /**
     * Feuerpause nach diesem Schuss, auf Client und Server gleich, weil nur der Magazinstand zählt.
     * @param loaded Patronen vor dem Schuss
     * @param fireRate Faktor der Modifier, 1 = normal
     */
    public static int fireDelay(LivingEntity shooter, ItemStack stack, int loaded, int used, double fireRate) {
        if (shooter.level().isClientSide()) loaded = GallupItem.predict(shooter, stack, loaded, used);
        int left = loaded - used;
        int shot = CinderGuns.FALLI_MAGAZINE - left;
        double period = FIRE_DELAY / Math.max(0.01, fireRate);
        int ticks = Math.max(1, (int) (Math.round(period * shot) - Math.round(period * (shot - 1))));
        return left > 0 && shot > 0 && shot % PAUSE_EVERY == 0 ? ticks + PAUSE_TICKS : ticks;
    }
}
