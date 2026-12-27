package local.cinder.client;

import com.mojang.datafixers.util.Either;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import local.cinder.PriceList;
import local.cinder.PriceList.Price;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipComponent;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.network.chat.Style;
import net.minecraft.network.chat.TextColor;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.inventory.tooltip.TooltipComponent;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.client.event.RegisterClientTooltipComponentFactoriesEvent;
import net.neoforged.neoforge.client.event.RenderTooltipEvent;
import net.neoforged.neoforge.common.NeoForge;

/**
 * Item tooltips: shows the price as "number + emerald icon" below the name and drops the blue mod name (JEI) and
 * creative tab (creative inventory) lines. Prices: {@link PriceList}.
 */
public final class ItemPrices {
    private static final ResourceLocation EMERALD = ResourceLocation.withDefaultNamespace("textures/item/emerald.png");

    private static Set<String> modNames;

    private ItemPrices() {}

    public static void init(IEventBus modBus) {
        modBus.addListener((RegisterClientTooltipComponentFactoriesEvent e) -> e.register(Price.class, PriceLine::new));
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, ItemPrices::onTooltip);
    }

    private static void onTooltip(RenderTooltipEvent.GatherComponents event) {
        ItemStack stack = event.getItemStack();
        List<Either<FormattedText, TooltipComponent>> lines = event.getTooltipElements();
        if (stack.isEmpty() || lines.isEmpty()) return;
        Set<String> labels = new HashSet<>(modNames());
        CreativeModeTabs.allTabs().forEach(tab -> labels.add(normalize(tab.getDisplayName().getString())));
        // The first line is the item's name and always stays
        lines.subList(1, lines.size()).removeIf(line -> line.left().filter(text -> isBlueLabel(text, labels)).isPresent());
        Price price = PriceList.find(stack);
        if (price != null) lines.add(1, Either.right(price));
    }

    private static Set<String> modNames() {
        if (modNames == null) {
            Set<String> names = new HashSet<>();
            ModList.get().getMods().forEach(mod -> names.add(normalize(mod.getDisplayName())));
            modNames = names;
        }
        return modNames;
    }

    private static String normalize(String text) {
        String plain = ChatFormatting.stripFormatting(text);
        return plain == null ? "" : plain.trim().toLowerCase(Locale.ROOT);
    }

    /** True for a line that is entirely blue and says nothing but the name of a mod or creative tab. */
    private static boolean isBlueLabel(FormattedText text, Set<String> labels) {
        String string = text.getString();
        if (!labels.contains(normalize(string))) return false;
        if (string.startsWith(ChatFormatting.BLUE.toString())) return true;
        TextColor blue = TextColor.fromLegacyFormat(ChatFormatting.BLUE);
        return text.visit((style, part) -> part.isBlank() || blue.equals(style.getColor())
                ? Optional.empty() : Optional.of(false), Style.EMPTY).isEmpty();
    }

    private record PriceLine(Price price) implements ClientTooltipComponent {
        private String amount() {
            return Integer.toString(price.count());
        }

        private String suffix() {
            return price.per() == 1 ? "" : "for " + price.per();
        }

        @Override
        public int getHeight() {
            return 18;
        }

        @Override
        public int getWidth(Font font) {
            return font.width(amount()) + 18 + (price.per() == 1 ? 0 : 3 + font.width(suffix()));
        }

        @Override
        public void renderImage(Font font, int x, int y, GuiGraphics graphics) {
            int icon = x + font.width(amount()) + 2;
            graphics.drawString(font, amount(), x, y + 4, 0xFFFFFF);
            graphics.blit(EMERALD, icon, y, 0, 0, 16, 16, 16, 16);
            if (price.per() != 1) graphics.drawString(font, suffix(), icon + 19, y + 4, 0xAAAAAA);
        }
    }
}
