package local.cinder;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;

import java.util.List;

/**
 * Holds two armor plates of 5 HP that take the bullets for the chest, see {@link BulletArmor}. Only their sum is stored:
 * a damaged plate always takes everything until it is gone, so at most one of them is damaged. New ones come with both.
 * Besides the places of the rig it has one on each shoulder, for the tags cinder:shoulderleft and shoulderright.
 */
public class IronCarrierItem extends ChestRigItem {
    public static final float PLATE = 5;
    public static final int PLATES = 2;
    public static final float FULL = PLATE * PLATES;

    public IronCarrierItem(Properties properties) {
        super(properties);
    }

    public static ItemStack worn(LivingEntity entity) {
        ItemStack chest = entity.getItemBySlot(EquipmentSlot.CHEST);
        return chest.getItem() instanceof IronCarrierItem ? chest : ItemStack.EMPTY;
    }

    @Override
    public boolean fits(ItemStack host, List<ItemStack> inside, ItemStack module) {
        return super.fits(host, inside, module) || shoulder(module, shoulders(inside)) >= 0;
    }

    /** What is on his left and his right shoulder. What fits on both goes to the left one first. */
    public static ItemStack[] shoulders(Iterable<ItemStack> modules) {
        ItemStack[] on = {ItemStack.EMPTY, ItemStack.EMPTY};
        for (ItemStack module : modules) {
            int side = shoulder(module, on);
            if (side >= 0) on[side] = module;
        }
        return on;
    }

    private static int shoulder(ItemStack module, ItemStack[] on) {
        return module.is(ArmorItems.SHOULDER_LEFT) && on[0].isEmpty() ? 0 : module.is(ArmorItems.SHOULDER_RIGHT) && on[1].isEmpty() ? 1 : -1;
    }

    public static float hp(ItemStack carrier) {
        return Mth.clamp(carrier.getOrDefault(ArmorItems.ARMOR_HP.get(), FULL), 0, FULL);
    }

    public static void setHp(ItemStack carrier, float hp) {
        carrier.set(ArmorItems.ARMOR_HP.get(), hp < .01F ? 0 : Math.min(hp, FULL));
    }

    /** plates inside, the damaged one included */
    public static int plates(float hp) {
        return Mth.ceil(hp / PLATE - .001F);
    }

    /** HP of the damaged plate, or 0 */
    public static float damaged(float hp) {
        float rest = hp - PLATE * Mth.floor(hp / PLATE + .001F);
        return rest < .01F ? 0 : rest;
    }

    static String number(float hp) {
        return hp == Mth.floor(hp) ? Integer.toString((int) hp) : String.format(java.util.Locale.ROOT, "%.1f", hp);
    }

    @Override
    public boolean isBarVisible(ItemStack stack) {
        return true;
    }

    @Override
    public int getBarWidth(ItemStack stack) {
        return Mth.ceil(13 * hp(stack) / FULL);
    }

    @Override
    public int getBarColor(ItemStack stack) {
        return 0x8FB4D8;
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        float hp = hp(stack);
        tooltip.add(Component.literal("Armor: " + number(hp) + " / " + number(FULL)).withStyle(ChatFormatting.BLUE));
        tooltip.add(Component.literal("Takes bullets that hit the chest").withStyle(ChatFormatting.GRAY));
    }
}
