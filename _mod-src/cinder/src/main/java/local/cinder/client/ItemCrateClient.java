package local.cinder.client;

import local.cinder.CinderRegistry;
import local.cinder.ItemCrateItem;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipComponent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemStackLinkedSet;
import net.minecraft.world.item.component.BundleContents;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.RegisterClientTooltipComponentFactoriesEvent;
import net.neoforged.neoforge.client.event.RegisterItemDecorationsEvent;

import it.unimi.dsi.fastutil.objects.Object2IntLinkedOpenCustomHashMap;

import java.util.ArrayList;
import java.util.List;

/** Number of items on the icon, and one slot per kind of item in the tooltip. */
public final class ItemCrateClient {
    private ItemCrateClient() {}

    public static void init(IEventBus modBus) {
        modBus.addListener((RegisterItemDecorationsEvent e) ->
                e.register(CinderRegistry.ITEM_CRATE.get(), ItemCrateClient::renderCount));
        modBus.addListener((RegisterClientTooltipComponentFactoriesEvent e) ->
                e.register(ItemCrateItem.Tooltip.class, tooltip -> slots(tooltip.contents())));
    }

    private static boolean renderCount(GuiGraphics graphics, Font font, ItemStack crate, int x, int y) {
        int count = ItemCrateItem.count(crate);
        if (count > 0) drawCount(graphics, font, count, x, y);
        return false;
    }

    /** Bottom right like a stack size, smaller when it wouldn't fit. */
    private static void drawCount(GuiGraphics graphics, Font font, int count, int x, int y) {
        String text = Integer.toString(count);
        float scale = Math.min(1, 17F / font.width(text));
        graphics.pose().pushPose();
        graphics.pose().translate(x + 17, y + 17, 200);
        graphics.pose().scale(scale, scale, 1);
        graphics.drawString(font, text, -font.width(text), -8, 0xFFFFFF, true);
        graphics.pose().popPose();
    }

    // The tooltip is built anew every frame, but the contents object only changes with a click
    private static BundleContents lastContents;
    private static Slots lastSlots;

    private static Slots slots(BundleContents contents) {
        if (contents != lastContents) {
            var totals = new Object2IntLinkedOpenCustomHashMap<ItemStack>(ItemStackLinkedSet.TYPE_AND_TAG);
            for (ItemStack stack : contents.items()) totals.addTo(stack, stack.getCount());
            List<Kind> kinds = new ArrayList<>();
            totals.object2IntEntrySet().forEach(e -> kinds.add(new Kind(e.getKey().copyWithCount(1), e.getIntValue())));
            lastSlots = new Slots(kinds);
            lastContents = contents;
        }
        return lastSlots;
    }

    private record Kind(ItemStack stack, int count) {}

    private record Slots(List<Kind> kinds) implements ClientTooltipComponent {
        private static final ResourceLocation SLOT = ResourceLocation.withDefaultNamespace("container/slot");
        private static final int COLUMNS = 8, MAX_ROWS = 5, SIZE = 18;

        private int shown() {
            return Math.min(kinds.size(), COLUMNS * MAX_ROWS);
        }

        private int slotsHeight() {
            return (shown() + COLUMNS - 1) / COLUMNS * SIZE;
        }

        private String more() {
            return "+" + (kinds.size() - shown()) + " more";
        }

        @Override
        public int getHeight() {
            return slotsHeight() + (kinds.size() > shown() ? 14 : 4);
        }

        @Override
        public int getWidth(Font font) {
            return SIZE * Math.min(shown(), COLUMNS);
        }

        @Override
        public void renderImage(Font font, int x, int y, GuiGraphics graphics) {
            for (int i = 0; i < shown(); i++) {
                Kind kind = kinds.get(i);
                int slotX = x + i % COLUMNS * SIZE, slotY = y + i / COLUMNS * SIZE;
                graphics.blitSprite(SLOT, slotX, slotY, 0, SIZE, SIZE);
                graphics.renderItem(kind.stack(), slotX + 1, slotY + 1, i);
                graphics.renderItemDecorations(font, kind.stack(), slotX + 1, slotY + 1);
                if (kind.count() > 1) drawCount(graphics, font, kind.count(), slotX + 1, slotY + 1);
            }
            if (kinds.size() > shown()) graphics.drawString(font, more(), x + 1, y + slotsHeight() + 2, 0xAAAAAA, true);
        }
    }
}
