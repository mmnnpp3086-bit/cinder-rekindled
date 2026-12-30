package local.cinder;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.tooltip.TooltipComponent;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/** What is attached to an item, below its name: icon, name and effect each. Nothing about slots and nothing if nothing is attached. */
public record ModulesTooltip(List<ItemStack> modules) implements TooltipComponent {
    static final Component FASTER = Component.literal("+" + Math.round(IronCarrierItem.FASTER * 100) + "% Reload Speed").withStyle(ChatFormatting.BLUE),
            EATS = Component.literal("Eats the fruit at " + ChorusHolderItem.LOW + " HP or less").withStyle(ChatFormatting.BLUE);

    /** What this one does for him, for the line below its name, or null. */
    static Component effect(ItemStack module) {
        return module.is(ArmorItems.CARRIER_POUCHES.get()) ? FASTER : module.is(ArmorItems.CHORUS_HOLDER.get()) ? EATS : null;
    }

    static Optional<TooltipComponent> of(ItemStack host) {
        List<ItemStack> modules = new ArrayList<>();
        ModularItem.peek(host).forEach(modules::add);
        return modules.isEmpty() ? Optional.empty() : Optional.of(new ModulesTooltip(modules));
    }
}
