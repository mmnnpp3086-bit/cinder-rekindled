package local.artificesprintpose;

import com.mojang.logging.LogUtils;
import java.lang.reflect.Field;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.EffectRenderingInventoryScreen;
import net.minecraft.client.player.LocalPlayer;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.client.event.RenderGuiLayerEvent;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;

/**
 * While the player's own inventory is open, the gun is lowered and the crosshair is hidden. Nothing is remembered here:
 * once it is closed, the gun is back in the state it had before (raised, or lowered with the key).
 */
final class InventoryLower {
    private InventoryLower() {}

    /** Cinder's backpack animation: true from the key press on, before the screen opens. Null without Cinder. */
    private static final Field BACKPACK_WANTED = findBackpack();

    private static Field findBackpack() {
        if (!ModList.get().isLoaded("cinder")) return null;
        try {
            Field field = Class.forName("local.cinder.BackpackClient").getDeclaredField("wanted");
            field.setAccessible(true);
            return field;
        } catch (ReflectiveOperationException | RuntimeException e) {
            LogUtils.getLogger().warn("[artifice_sprint_pose] No backpack animation in Cinder, the gun is lowered when the inventory screen opens", e);
            return null;
        }
    }

    /** True while the own inventory is open or on its way out of the backpack. */
    static boolean isOpen() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return false;
        if (isInventory(mc.screen)) return true;
        if (BACKPACK_WANTED == null || mc.screen != null) return false;
        try {
            return BACKPACK_WANTED.getBoolean(null);
        } catch (IllegalAccessException e) {
            return false;
        }
    }

    /** Survival and creative inventory, and the equipment pages of Accessories and Curios that belong to it. */
    private static boolean isInventory(Screen screen) {
        if (screen == null) return false;
        if (screen instanceof EffectRenderingInventoryScreen<?>) return true;
        String name = screen.getClass().getName();
        return name.startsWith("io.wispforest.accessories.") || name.startsWith("top.theillusivec4.curios.");
    }

    /** The game does not notice a released use key while a screen is open, so aiming would go on behind the inventory. */
    static void tick() {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        if (player != null && mc.gameMode != null && player.isUsingItem() && SprintPoseState.isGun(player.getUseItem()) && isOpen()) {
            mc.gameMode.releaseUsingItem(player);
        }
    }

    static void onGuiLayer(RenderGuiLayerEvent.Pre event) {
        if (event.getName().equals(VanillaGuiLayers.CROSSHAIR) && isOpen()) event.setCanceled(true);
    }
}
