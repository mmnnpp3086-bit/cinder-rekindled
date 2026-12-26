package local.cinder.client;

import local.cinder.CinderRegistry;
import local.cinder.WeaponCrateItem;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipComponent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.RegisterClientTooltipComponentFactoriesEvent;
import net.neoforged.neoforge.client.event.RegisterItemDecorationsEvent;

import java.util.List;

/** Number of weapons on the icon, and the 4x2 slots in the tooltip. */
public final class WeaponCrateClient {
    private WeaponCrateClient() {}

    public static void init(IEventBus modBus) {
        modBus.addListener((RegisterItemDecorationsEvent e) ->
                e.register(CinderRegistry.WEAPON_CRATE.get(), WeaponCrateClient::renderCount));
        modBus.addListener((RegisterClientTooltipComponentFactoriesEvent e) ->
                e.register(WeaponCrateItem.Tooltip.class, tooltip -> new Slots(tooltip.weapons())));
    }

    private static boolean renderCount(GuiGraphics graphics, Font font, ItemStack crate, int x, int y) {
        int count = WeaponCrateItem.count(crate);
        if (count > 0) {
            String text = Integer.toString(count);
            graphics.pose().pushPose();
            graphics.pose().translate(0, 0, 200);
            graphics.drawString(font, text, x + 17 - font.width(text), y + 9, 0xFFFFFF, true);
            graphics.pose().popPose();
        }
        return false;
    }

    private record Slots(List<ItemStack> weapons) implements ClientTooltipComponent {
        private static final ResourceLocation SLOT = ResourceLocation.withDefaultNamespace("container/slot");
        private static final int COLUMNS = 4, SIZE = 18;

        @Override
        public int getHeight() {
            return SIZE * WeaponCrateItem.CAPACITY / COLUMNS + 4;
        }

        @Override
        public int getWidth(Font font) {
            return SIZE * COLUMNS;
        }

        @Override
        public void renderImage(Font font, int x, int y, GuiGraphics graphics) {
            for (int i = 0; i < WeaponCrateItem.CAPACITY; i++) {
                int slotX = x + i % COLUMNS * SIZE, slotY = y + i / COLUMNS * SIZE;
                graphics.blitSprite(SLOT, slotX, slotY, 0, SIZE, SIZE);
                if (i < weapons.size()) {
                    graphics.renderItem(weapons.get(i), slotX + 1, slotY + 1, i);
                    graphics.renderItemDecorations(font, weapons.get(i), slotX + 1, slotY + 1);
                }
            }
        }
    }
}
