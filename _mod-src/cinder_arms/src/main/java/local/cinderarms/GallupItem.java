package local.cinderarms;

import io.redspace.irons_artifice.gun.GunProfile;
import io.redspace.irons_artifice.item.FireDelayState;
import io.redspace.irons_artifice.item.GunItem;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import software.bernie.geckolib.GeckoLibConstants;
import software.bernie.geckolib.animation.AnimatableManager;
import software.bernie.geckolib.animation.AnimationController;
import software.bernie.geckolib.animation.RawAnimation;

/**
 * Gallup Shotgun: zwei Läufe, vier Kammern. Nach jedem Paar (gerade Patronenzahl übrig) dreht der Unterhebel die Trommel mit zwei
 * Hüben weiter, das ist die lange Feuerpause; zwischen den beiden Läufen liegt nur die kurze der Blunderbuss.
 * Bei ungerader Zahl kommt zuerst der eine Schuss, dann der Hebel: 3 = 1 + Hebel + 2. Eingebaut in mixin/GunplayManagerMixin.
 */
public final class GallupItem extends GunItem {
    /** Schuss und zwei Hebel-Hübe, Länge der Animation fire_lever (GenGallupAnimations.java). */
    public static final int LEVER_TICKS = 28;
    /** Feuerraten-Modifier machen auch den Hebel schneller, aber nie schneller als das. */
    public static final int MIN_LEVER_TICKS = 10;

    /** So lange gilt auf dem Client die eigene Rechnung, bis das Magazin vom Server angekommen ist. */
    private static final int PREDICTION_TICKS = 10;

    /** Nur Client: Stand nach dem letzten eigenen Schuss. */
    private static long predictedGun = Long.MIN_VALUE, predictedAt;
    private static int predictedLeft;

    public GallupItem(Properties properties, GunProfile profile) {
        super(properties, profile);
    }

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
        super.registerControllers(controllers);
        for (AnimationController<?> controller : controllers.controllers()) {
            if (!TRIGGERED_ANIMATION_CONTROLLER.equals(controller.getName())) continue;
            for (String name : new String[]{"fire_right", "fire_left", "fire_lever"}) {
                controller.triggerableAnim(name, RawAnimation.begin().thenPlay(name));
            }
        }
    }

    public static boolean isGallup(ItemStack stack) {
        return stack.getItem() instanceof GallupItem;
    }

    /**
     * Feuerpause nach diesem Schuss.
     * @param loaded Patronen vor dem Schuss
     * @param ticks Feuerpause zwischen den beiden Läufen
     * @param fireRate Faktor der Modifier, 1 = normal
     */
    public static int fireDelay(LivingEntity shooter, ItemStack stack, int loaded, int used, int ticks, double fireRate) {
        if (shooter.level().isClientSide()) loaded = predict(shooter, stack, loaded, used);
        int left = loaded - used;
        return left > 0 && left % 2 == 0 ? Math.max(MIN_LEVER_TICKS, (int) Math.round(LEVER_TICKS / Math.max(0.01, fireRate))) : ticks;
    }

    /** Bei schnellen Schüssen kennt der Client das Magazin nach dem letzten Schuss noch nicht (auch FalliFire). */
    static int predict(LivingEntity shooter, ItemStack stack, int loaded, int used) {
        Long id = stack.get(GeckoLibConstants.STACK_ANIMATABLE_ID_COMPONENT.get());
        long gun = id == null ? Long.MIN_VALUE : id, now = shooter.level().getGameTime();
        if (gun == predictedGun && now >= predictedAt && now - predictedAt < PREDICTION_TICKS && predictedLeft >= used) loaded = Math.min(loaded, predictedLeft);
        predictedGun = gun;
        predictedAt = now;
        predictedLeft = loaded - used;
        return loaded;
    }

    /** Läuft gerade die lange Pause mit dem Hebel? */
    public static boolean isLevering(FireDelayState state) {
        return state.duration() >= MIN_LEVER_TICKS;
    }

    /** Server, nach dem Schuss: welcher Lauf, und danach der Hebel? */
    public static String fireAnimation(LivingEntity shooter, ItemStack stack) {
        if (isLevering(FireDelayState.get(shooter))) return "fire_lever";
        return getMagazine(stack).isEmpty() ? "fire_left" : "fire_right";
    }
}
