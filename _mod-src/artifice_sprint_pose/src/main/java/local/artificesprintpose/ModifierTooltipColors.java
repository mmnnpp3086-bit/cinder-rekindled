package local.artificesprintpose;

import java.util.List;

import io.redspace.irons_artifice.modifier.ModifierItem;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.network.chat.TextColor;
import net.neoforged.neoforge.event.entity.player.ItemTooltipEvent;

/** Gun modifier tooltips: the aqua effect texts ("Explode on Hit", ...) are shown in white instead. */
public final class ModifierTooltipColors {
    private static final TextColor AQUA = TextColor.fromLegacyFormat(ChatFormatting.AQUA);
    private static final TextColor WHITE = TextColor.fromLegacyFormat(ChatFormatting.WHITE);

    private ModifierTooltipColors() {
    }

    public static void onTooltip(ItemTooltipEvent event) {
        if (!(event.getItemStack().getItem() instanceof ModifierItem)) {
            return;
        }
        List<Component> lines = event.getToolTip();
        for (int i = 1; i < lines.size(); i++) {
            Component line = lines.get(i);
            if (containsAqua(line)) {
                lines.set(i, recolor(line));
            }
        }
    }

    private static boolean containsAqua(Component c) {
        if (AQUA.equals(c.getStyle().getColor())) {
            return true;
        }
        for (Component sibling : c.getSiblings()) {
            if (containsAqua(sibling)) {
                return true;
            }
        }
        return false;
    }

    private static MutableComponent recolor(Component c) {
        Style style = c.getStyle();
        if (AQUA.equals(style.getColor())) {
            style = style.withColor(WHITE);
        }
        MutableComponent copy = c.plainCopy().setStyle(style);
        for (Component sibling : c.getSiblings()) {
            copy.append(recolor(sibling));
        }
        return copy;
    }
}
