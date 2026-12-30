package local.cinder;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;

import java.util.List;

/** Up to three spare batteries at the back of the helmet; glasses and headset change theirs for a charged one on their own. */
public class BatteryPouchItem extends ModularItem {
    public static final int CAPACITY = 3;

    public BatteryPouchItem(Properties properties) {
        super(properties);
    }

    @Override
    public boolean fits(ItemStack host, List<ItemStack> inside, ItemStack module) {
        return inside.size() < CAPACITY && module.getItem() instanceof BatteryItem;
    }

    /** Trades the battery of a device (its modules) for the first charged one in a pouch among these; the caller stores both lists. */
    static boolean swap(List<ItemStack> device, List<ItemStack> around) {
        for (ItemStack pouch : around) {
            if (!(pouch.getItem() instanceof BatteryPouchItem)) continue;
            List<ItemStack> spares = modules(pouch);
            for (int i = 0; i < spares.size(); i++) {
                if (BatteryItem.charge(spares.get(i)) <= 0) continue;
                ItemStack fresh = spares.remove(i);
                int at = 0;
                while (at < device.size() && !(device.get(at).getItem() instanceof BatteryItem)) at++;
                if (at < device.size()) spares.add(i, device.set(at, fresh));
                else device.addFirst(fresh);
                setModules(pouch, spares);
                return true;
            }
        }
        return false;
    }

    private static float full(ItemStack pouch) {
        int sum = 0;
        for (ItemStack battery : peek(pouch)) sum += BatteryItem.charge(battery);
        return (float) sum / (CAPACITY * BatteryItem.FULL);
    }

    @Override
    public boolean isBarVisible(ItemStack stack) {
        return stack.has(ArmorItems.MODULES.get());
    }

    @Override
    public int getBarWidth(ItemStack stack) {
        return Mth.ceil(13 * full(stack));
    }

    @Override
    public int getBarColor(ItemStack stack) {
        return BatteryItem.color(full(stack));
    }
}
