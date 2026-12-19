package local.qsarmstweaks.client;

import io.redspace.irons_artifice.item.GunItem;
import local.qsarmstweaks.GunDurability;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.client.IItemDecorator;
import net.neoforged.neoforge.client.event.RegisterItemDecorationsEvent;

/** Ammo / reload bar of guns with durability, mirrored to the top edge of the slot. */
public final class GunAmmoDecorator implements IItemDecorator {
    private static final GunAmmoDecorator INSTANCE = new GunAmmoDecorator();

    public static void register(RegisterItemDecorationsEvent event) {
        BuiltInRegistries.ITEM.forEach(item -> {
            if (item instanceof GunItem) {
                event.register(item, INSTANCE);
            }
        });
    }

    @Override
    public boolean render(GuiGraphics g, Font font, ItemStack stack, int x, int y) {
        if (!(stack.getItem() instanceof GunItem gun) || !GunDurability.hasDurability(stack)) {
            return false;
        }
        int width = GunDurability.ammoBarWidth(stack, gun);
        int color = GunDurability.ammoBarColor(stack);
        int left = x + 2;
        int top = y + 1;
        // vanilla bottom bar: colour row on top, black row below -> mirrored: black row on top, colour below
        g.fill(RenderType.guiOverlay(), left, top, left + 13, top + 2, 0xFF000000);
        g.fill(RenderType.guiOverlay(), left, top + 1, left + width, top + 2, color | 0xFF000000);
        return false;
    }
}
