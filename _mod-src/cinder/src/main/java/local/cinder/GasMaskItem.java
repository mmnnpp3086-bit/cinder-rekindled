package local.cinder;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Equipable;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;

import java.util.List;

/**
 * Gas Mask (look of the Create Big Cannons gas mask): worn on the head, protects against Ecological Succession
 * while its filter has time left ({@link CinderRegistry#FILTER_TICKS}, 3 min). The filter only runs down while
 * the succession effect would hit the wearer; the mask itself never breaks. New filter: {@link GasMaskFilterItem}.
 */
public class GasMaskItem extends Item implements Equipable {
    public static final int FILTER_TICKS_MAX = 3 * 60 * 20;

    public GasMaskItem(Properties properties) {
        super(properties);
    }

    @Override
    public EquipmentSlot getEquipmentSlot() {
        return EquipmentSlot.HEAD;
    }

    public static boolean isWorn(LivingEntity entity) {
        return entity.getItemBySlot(EquipmentSlot.HEAD).getItem() instanceof GasMaskItem;
    }

    public static int filterTicks(ItemStack stack) {
        return stack.getOrDefault(CinderRegistry.FILTER_TICKS.get(), FILTER_TICKS_MAX);
    }

    public static void setFilterTicks(ItemStack stack, int ticks) {
        stack.set(CinderRegistry.FILTER_TICKS.get(), Math.max(0, Math.min(FILTER_TICKS_MAX, ticks)));
    }

    /** True if the entity wears a Gas Mask whose filter still has time left. */
    public static boolean protects(LivingEntity entity) {
        ItemStack head = entity.getItemBySlot(EquipmentSlot.HEAD);
        return head.getItem() instanceof GasMaskItem && filterTicks(head) > 0;
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.literal("Protects against Ecological Succession").withStyle(ChatFormatting.GREEN));
        int ticks = filterTicks(stack);
        int seconds = (ticks + 19) / 20;
        tooltip.add(ticks > 0
                ? Component.literal(String.format("Filter: %d:%02d", seconds / 60, seconds % 60)).withStyle(ChatFormatting.WHITE)
                : Component.literal("Filter: 0:00 (used up)").withStyle(ChatFormatting.WHITE));
    }
}
