package local.cinder;

import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;

import java.util.List;

/** A spare magazine for the {@link BeltItem} or a {@link ChestRigItem}, at the same places as the welding tank; each one makes guns reload faster, see {@link Attachments}. */
public class MagPouchItem extends Item {
    public static final double FASTER = .05;

    public MagPouchItem(Properties properties) {
        super(properties);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(ModulesTooltip.MAG);
    }
}
