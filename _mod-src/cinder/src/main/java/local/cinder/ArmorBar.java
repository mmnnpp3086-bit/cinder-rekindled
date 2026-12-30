package local.cinder;

import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderGuiLayerEvent;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;

/**
 * Replaces the vanilla armor bar: small armor plates that show the armor HP of the Iron Carrier and of each {@link ArmorPieceItem} and act like the
 * hearts (1 plate = 2 HP, half and empty ones, blinking when HP are lost or added, shaking when almost gone). Vanilla
 * armor points are not shown any more; without a carrier there is no bar.
 */
@EventBusSubscriber(modid = "cinder", value = Dist.CLIENT)
public final class ArmorBar {
    private static final ResourceLocation EMPTY = sprite("empty"), EMPTY_BLINKING = sprite("empty_blinking"),
            FULL = sprite("full"), HALF = sprite("half"), FULL_BLINKING = sprite("full_blinking"), HALF_BLINKING = sprite("half_blinking");
    private static final int LOW = 2;
    private static final RandomSource RANDOM = RandomSource.create();

    /** what is worn now, what it was before the last change (shown while blinking), -1 = none */
    private static int now = -1, before;
    /** how many it could be */
    private static int most;
    private static long changed;
    private static int blinkUntil;

    private ArmorBar() {
    }

    private static ResourceLocation sprite(String name) {
        return ArmorItems.id("hud/armor_plate_" + name);
    }

    @SubscribeEvent
    static void instead(RenderGuiLayerEvent.Pre event) {
        if (!event.getName().equals(VanillaGuiLayers.ARMOR_LEVEL)) return;
        event.setCanceled(true);
        Minecraft mc = Minecraft.getInstance();
        if (mc.options.hideGui || mc.gameMode == null || !mc.gameMode.canHurtPlayer() || !(mc.getCameraEntity() instanceof Player player)) return;
        ItemStack carrier = IronCarrierItem.worn(player);
        int max = Mth.ceil((carrier.isEmpty() ? 0 : IronCarrierItem.FULL) + ArmorPieceItem.worn(player, true));
        // something put on or taken off is not a hit
        if (max != most) now = -1;
        most = max;
        if (max == 0) return;
        draw(event.getGuiGraphics(), mc, Mth.ceil((carrier.isEmpty() ? 0 : IronCarrierItem.hp(carrier)) + ArmorPieceItem.worn(player, false)));
    }

    /** the timing is the one of the hearts in {@link net.minecraft.client.gui.Gui} */
    private static void draw(GuiGraphics graphics, Minecraft mc, int hp) {
        int tick = mc.gui.getGuiTicks();
        long time = Util.getMillis();
        if (now < 0 || tick < blinkUntil - 20) {
            before = hp;
            blinkUntil = 0;
        } else if (hp != now) {
            blinkUntil = tick + (hp < now ? 20 : 10);
            changed = time;
        }
        now = hp;
        if (time - changed > 1000) before = hp;
        boolean blink = blinkUntil > tick && (blinkUntil - tick) / 3 % 2 == 1;

        int left = graphics.guiWidth() / 2 - 91, top = graphics.guiHeight() - mc.gui.leftHeight;
        RANDOM.setSeed(tick * 312871L);
        RenderSystem.enableBlend();
        for (int i = 0; i * 2 < most; i++) {
            int x = left + i * 8, y = top + (hp > 0 && hp <= LOW ? RANDOM.nextInt(2) : 0);
            graphics.blitSprite(blink ? EMPTY_BLINKING : EMPTY, x, y, 9, 9);
            if (blink) part(graphics, before - i * 2, FULL_BLINKING, HALF_BLINKING, x, y);
            part(graphics, hp - i * 2, FULL, HALF, x, y);
        }
        RenderSystem.disableBlend();
        mc.gui.leftHeight += 10;
    }

    private static void part(GuiGraphics graphics, int hp, ResourceLocation full, ResourceLocation half, int x, int y) {
        if (hp > 0) graphics.blitSprite(hp > 1 ? full : half, x, y, 9, 9);
    }
}
