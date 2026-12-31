package local.cinder.client;

import com.mojang.logging.LogUtils;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.RandomSource;
import net.neoforged.fml.ModList;

import java.lang.reflect.Field;
import java.lang.reflect.Method;

/**
 * A headshot on the Brass Mask or the Gas Mask cracks its glass somewhere: the effect QS Arms Addon shows when he shoots at his own camera in
 * third person. It is that mod's own drawing, only told another place; it has no public method for that. Without
 * the mod there are only the sounds.
 */
public final class MaskCrack {
    private MaskCrack() {}

    /** how long the crack stays, as in the original */
    private static final int TICKS = 80;
    private static Method impact, shards;
    private static Field shakeTicks, shake;
    private static boolean looked;

    public static void hit() {
        Minecraft mc = Minecraft.getInstance();
        boolean gas = GasMaskClient.visible(mc);
        if (!gas && !BrassMaskView.visible(mc)) return;
        RandomSource random = mc.player.getRandom();
        // inside the window of the overlay, which is wider and higher up on the Gas Mask, not right at its edge
        float x = mc.getWindow().getGuiScaledWidth() * (.5F + (random.nextFloat() - .5F) * (gas ? .74F : .60F)),
                y = mc.getWindow().getGuiScaledHeight() * ((gas ? .43F : .47F) + (random.nextFloat() - .5F) * (gas ? .32F : .42F));
        find();
        if (impact != null) {
            try {
                impact.invoke(null, x, y, 6.5F + random.nextFloat() * 2.2F, TICKS);
                shards.invoke(null, x, y, 50 + random.nextInt(20));
                shakeTicks.setInt(null, 6);
                shake.setFloat(null, 4.5F);
            } catch (ReflectiveOperationException e) {
                LogUtils.getLogger().warn("No crack in the mask", e);
                impact = null;
            }
        }
        mc.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.GLASS_BREAK, .95F + random.nextFloat() * .18F, 1));
        mc.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.ITEM_BREAK, 1.15F + random.nextFloat() * .2F, .65F));
    }

    private static void find() {
        if (looked) return;
        looked = true;
        if (!ModList.get().isLoaded("qs_arms_addon")) return;
        try {
            Class<?> effect = Class.forName("com.qs.armsaddon.client.FourthWallBreakEffect");
            shards = effect.getDeclaredMethod("spawnTriangularShards", float.class, float.class, int.class);
            shakeTicks = effect.getDeclaredField("screenShakeTicks");
            shake = effect.getDeclaredField("screenShakeIntensity");
            Method add = effect.getDeclaredMethod("addImpact", float.class, float.class, float.class, int.class);
            shards.setAccessible(true);
            shakeTicks.setAccessible(true);
            shake.setAccessible(true);
            add.setAccessible(true);
            impact = add;
        } catch (ReflectiveOperationException | RuntimeException e) {
            LogUtils.getLogger().warn("QS Arms Addon has no glass effect any more", e);
        }
    }
}
