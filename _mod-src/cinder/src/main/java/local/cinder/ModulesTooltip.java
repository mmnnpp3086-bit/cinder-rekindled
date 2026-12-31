package local.cinder;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.tooltip.TooltipComponent;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/** What is attached to an item, below its name: icon, name and effect each. Nothing about slots and nothing if nothing is attached. */
public record ModulesTooltip(List<ItemStack> modules) implements TooltipComponent {
    static final Component FASTER = Component.literal("+" + Math.round(ChestRigItem.FASTER * 100) + "% Reload Speed").withStyle(ChatFormatting.BLUE),
            MAG = Component.literal("+" + Math.round(MagPouchItem.FASTER * 100) + "% Reload Speed").withStyle(ChatFormatting.BLUE),
            WELDS = Component.literal("+" + Math.round(WeldingTankItem.FASTER * 100) + "% Welding Speed").withStyle(ChatFormatting.BLUE),
            TREATS = Component.literal("+" + Math.round(MedPouchItem.FASTER * 100) + "% Treatment Speed").withStyle(ChatFormatting.BLUE),
            MOVES = Component.literal("+" + Math.round(Attachments.FOOT * 100) + "% Move Speed").withStyle(ChatFormatting.BLUE),
            MINES = Component.literal("+" + Math.round(CrowbarItem.FASTER * 100) + "% Haste").withStyle(ChatFormatting.BLUE),
            LEGS = Component.literal("Armor takes hits on both legs").withStyle(ChatFormatting.BLUE),
            ARM = Component.literal("Armor takes hits on this arm").withStyle(ChatFormatting.BLUE),
            HEAD = Component.literal("Armor takes headshots").withStyle(ChatFormatting.BLUE),
            CONVERTS = Component.literal("Turns each Bounce into +" + IronCarrierItem.number(BumpHelmetItem.BOUNCE_HP) + " Armor").withStyle(ChatFormatting.BLUE),
            BOUNCE_DOWN = Component.literal("+1 Bounce while down").withStyle(ChatFormatting.BLUE),
            SAVES = Component.literal("Saves you from death once").withStyle(ChatFormatting.BLUE),
            EATS = Component.literal("Eats the fruit at " + ChorusHolderItem.LOW + " HP or less").withStyle(ChatFormatting.BLUE);

    /** What this one does for him, for the line below its name, or null. */
    static Component effect(ItemStack module) {
        return module.is(ArmorItems.CARRIER_POUCHES.get()) ? FASTER : module.is(ArmorItems.CHORUS_HOLDER.get()) ? EATS : module.is(ArmorItems.WELDING_TANK.get()) ? WELDS : module.is(ArmorItems.MAG_POUCH.get()) ? MAG
                : module.is(ArmorItems.MED_POUCH.get()) ? TREATS : module.is(ArmorItems.CROWBAR.get()) ? MINES : module.is(Items.RABBIT_FOOT) ? MOVES : module.is(Items.TOTEM_OF_UNDYING) ? SAVES
                : module.getItem() instanceof ArmorPieceItem piece ? piece.effect() : module.is(ArmorItems.IRON_PAULDRON.get()) ? ARM : module.is(ArmorItems.IRON_LEG_PLATE.get()) ? LEGS : null;
    }

    static Optional<TooltipComponent> of(ItemStack host) {
        List<ItemStack> modules = new ArrayList<>();
        ModularItem.peek(host).forEach(modules::add);
        return modules.isEmpty() ? Optional.empty() : Optional.of(new ModulesTooltip(modules));
    }
}
