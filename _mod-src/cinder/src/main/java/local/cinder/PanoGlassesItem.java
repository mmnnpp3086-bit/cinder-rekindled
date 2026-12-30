package local.cinder;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;

import java.util.List;

/** Night vision for a helmet, with one battery inside. The view is in local.cinder.client.NightVisionView. */
public class PanoGlassesItem extends ModularItem {
    public PanoGlassesItem(Properties properties) {
        super(properties);
    }

    @Override
    public boolean fits(ItemStack host, List<ItemStack> inside, ItemStack module) {
        return inside.isEmpty() && module.getItem() instanceof BatteryItem;
    }

    /** seconds left, or -1 without a battery */
    public static int charge(ItemStack glasses) {
        return battery(glasses);
    }

    @Override
    public boolean isBarVisible(ItemStack stack) {
        return charge(stack) >= 0;
    }

    @Override
    public int getBarWidth(ItemStack stack) {
        return Mth.ceil(13F * Math.max(0, charge(stack)) / BatteryItem.FULL);
    }

    @Override
    public int getBarColor(ItemStack stack) {
        return BatteryItem.color((float) Math.max(0, charge(stack)) / BatteryItem.FULL);
    }
}
