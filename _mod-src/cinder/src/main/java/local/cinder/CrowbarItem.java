package local.cinder;

import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;

import java.util.List;

/** A crowbar for the {@link BeltItem} or a {@link ChestRigItem}, at the same places as the {@link MagPouchItem}; each one makes him mine faster, see {@link Attachments}. */
public class CrowbarItem extends Item {
    public static final double FASTER = .15;

    public CrowbarItem(Properties properties) {
        super(properties);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(ModulesTooltip.MINES);
    }
}
