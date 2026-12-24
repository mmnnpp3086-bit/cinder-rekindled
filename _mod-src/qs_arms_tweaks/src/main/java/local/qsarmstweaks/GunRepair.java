package local.qsarmstweaks;

import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.event.AnvilUpdateEvent;

/**
 * Anvil repair for every gun with durability (see GunDurability):
 * each Create sheet restores REPAIR_PER_SHEET durability and costs 1 XP level.
 * Clockwork guns (item id contains "clockwork", e.g. irons_artifice:clockwork_rifle,
 * cinder_arms:clockwork_smg) and the Gallup Shotgun (brass frame) take Brass Sheets, all other guns Iron Sheets.
 * Does not raise the item's anvil work penalty (REPAIR_COST).
 */
public final class GunRepair {
    private GunRepair() {
    }

    public static final int REPAIR_PER_SHEET = 100;
    public static final ResourceLocation IRON_SHEET = ResourceLocation.parse("create:iron_sheet");
    public static final ResourceLocation BRASS_SHEET = ResourceLocation.parse("create:brass_sheet");

    public static boolean isClockwork(ItemStack gun) {
        return BuiltInRegistries.ITEM.getKey(gun.getItem()).getPath().contains("clockwork");
    }

    private static final ResourceLocation GALLUP = ResourceLocation.parse("cinder_arms:gallup");

    public static boolean takesBrass(ItemStack gun) {
        return isClockwork(gun) || GALLUP.equals(BuiltInRegistries.ITEM.getKey(gun.getItem()));
    }

    /** The sheet item that repairs this gun (Items.AIR if Create is missing). */
    public static Item repairSheet(ItemStack gun) {
        return BuiltInRegistries.ITEM.get(takesBrass(gun) ? BRASS_SHEET : IRON_SHEET);
    }

    /** Game bus (fires client side only): "Repair: <sheet> (anvil)" line on every gun with durability. */
    public static void onTooltip(net.neoforged.neoforge.event.entity.player.ItemTooltipEvent event) {
        ItemStack stack = event.getItemStack();
        if (!GunDurability.hasDurability(stack)) {
            return;
        }
        Item sheet = repairSheet(stack);
        if (sheet == Items.AIR) {
            return;
        }
        event.getToolTip().add(Component.translatable("tooltip.qs_arms_tweaks.gun_repair",
                        sheet.getDescription(), REPAIR_PER_SHEET)
                .withStyle(net.minecraft.ChatFormatting.GRAY));
    }

    /** Game bus. */
    public static void onAnvilUpdate(AnvilUpdateEvent event) {
        ItemStack left = event.getLeft();
        ItemStack right = event.getRight();
        if (left.isEmpty() || right.isEmpty() || !GunDurability.hasDurability(left) || !left.isDamaged()) {
            return;
        }
        Item sheet = repairSheet(left);
        if (sheet == Items.AIR || !right.is(sheet)) {
            return;
        }

        int damage = left.getDamageValue();
        int sheets = Math.min(right.getCount(), (damage + REPAIR_PER_SHEET - 1) / REPAIR_PER_SHEET);
        ItemStack out = left.copy();
        out.setDamageValue(Math.max(0, damage - sheets * REPAIR_PER_SHEET));
        long cost = sheets;

        // Renaming in the same step, like vanilla
        String name = event.getName();
        if (name == null || name.isBlank()) {
            if (left.has(DataComponents.CUSTOM_NAME)) {
                out.remove(DataComponents.CUSTOM_NAME);
                cost++;
            }
        } else if (!name.equals(left.getHoverName().getString())) {
            out.set(DataComponents.CUSTOM_NAME, Component.literal(name));
            cost++;
        }

        event.setOutput(out);
        event.setCost(cost);
        event.setMaterialCost(sheets);
    }
}
