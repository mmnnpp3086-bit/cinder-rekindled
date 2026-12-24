package local.cinderarms.client;

import local.cinderarms.ChargeShot;
import local.cinderarms.CinderArms;
import local.cinderarms.Geraet06Item;
import net.minecraft.Util;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FastColor;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;
import software.bernie.geckolib.animatable.GeoItem;

/** Schmale Leiste links neben dem Fadenkreuz, füllt sich beim Aufladen der Gerät 06 von unten nach oben. Voll: kurzer Blitz, dann heller. */
public final class ChargeBar {
    private static final int WIDTH = 2, HEIGHT = 22, GAP = 14;
    private static final int BACK = 0x70000000, FILL = 0xE0B9D3DE, FULL = 0xFFFFFFFF;
    private static final int FLASH_MS = 250;

    private ChargeBar() {}

    public static void register(RegisterGuiLayersEvent event) {
        event.registerAbove(VanillaGuiLayers.CROSSHAIR, ResourceLocation.fromNamespaceAndPath(CinderArms.MODID, "charge_bar"), ChargeBar::render);
    }

    private static void render(GuiGraphics graphics, DeltaTracker delta) {
        Minecraft minecraft = Minecraft.getInstance();
        LocalPlayer player = minecraft.player;
        if (player == null || minecraft.options.hideGui || !minecraft.options.getCameraType().isFirstPerson()) return;
        ItemStack stack = player.getMainHandItem();
        if (!Geraet06Item.isGeraet(stack)) return;
        ChargeVisuals.Charge charge = ChargeVisuals.get(player, GeoItem.getId(stack));
        if (charge == null || charge.stop >= 0 || charge.elapsed() < ChargeShot.TAP_MS) return;

        int right = graphics.guiWidth() / 2 - GAP, left = right - WIDTH;
        int bottom = graphics.guiHeight() / 2 + HEIGHT / 2, top = bottom - HEIGHT;
        int sinceFull = charge.elapsed() - ChargeShot.CHARGE_MS;
        graphics.fill(left - 1, top - 1, right + 1, bottom + 1, BACK);
        if (sinceFull >= 0) {
            float flash = Math.max(0, 1 - sinceFull / (float) FLASH_MS);
            float pulse = 0.85f + 0.15f * Mth.cos(sinceFull / 160f);
            if (flash > 0) graphics.fill(left - 1, top - 1, right + 1, bottom + 1, FastColor.ARGB32.color((int) (200 * flash), FULL));
            graphics.fill(left, top, right, bottom, FastColor.ARGB32.color((int) (255 * pulse), FULL));
            return;
        }
        float filled = HEIGHT * charge.level();
        int whole = (int) filled;
        graphics.fill(left, bottom - whole, right, bottom, FILL);
        // angefangene Zeile halb durchsichtig, sonst ruckelt es bei kleiner GUI-Skalierung
        int part = (int) (FastColor.ARGB32.alpha(FILL) * (filled - whole));
        if (part > 8) graphics.fill(left, bottom - whole - 1, right, bottom - whole, FastColor.ARGB32.color(part, FILL));
    }
}
