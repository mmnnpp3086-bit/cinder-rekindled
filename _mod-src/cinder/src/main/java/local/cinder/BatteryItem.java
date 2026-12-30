package local.cinder;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;

import java.util.List;

/** Runs the night vision for ten minutes or a headset for twenty minutes of radio. An empty one stays as it is. */
public class BatteryItem extends Item {
    /** seconds of night vision, one for every two seconds of radio */
    public static final int FULL = 600;

    public BatteryItem(Properties properties) {
        super(properties);
    }

    public static int charge(ItemStack battery) {
        return Mth.clamp(battery.getOrDefault(ArmorItems.CHARGE.get(), FULL), 0, FULL);
    }

    static String percent(int charge) {
        return Mth.ceil(charge * 100F / FULL) + "%";
    }

    static int color(float full) {
        return Mth.hsvToRgb(full / 3, 1, 1);
    }

    @Override
    public boolean isBarVisible(ItemStack stack) {
        return true;
    }

    @Override
    public int getBarWidth(ItemStack stack) {
        return Mth.ceil(13F * charge(stack) / FULL);
    }

    @Override
    public int getBarColor(ItemStack stack) {
        return color((float) charge(stack) / FULL);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.literal("Charge: " + percent(charge(stack))).withStyle(ChatFormatting.GRAY));
    }
}
