package local.cinder;

import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;

import java.util.List;

/**
 * Hangs at the same places as the mag pouch; each one makes bandages (also out of the Medkit) and the {@link Ai2Item}
 * faster. They ask {@link #ticks} for their use duration, which the animations follow.
 */
public class MedPouchItem extends Item {
    public static final float FASTER = .15F;

    public MedPouchItem(Properties properties) {
        super(properties);
    }

    /** How long something takes him that takes this long without a pouch. */
    public static int ticks(LivingEntity entity, int ticks) {
        int pouches = 0;
        for (ItemStack host : List.of(ChestRigItem.on(entity), BeltItem.worn(entity))) {
            for (ItemStack module : ModularItem.peek(host)) if (module.getItem() instanceof MedPouchItem) pouches++;
        }
        return pouches == 0 ? ticks : Math.round(ticks / (1 + FASTER * pouches));
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(ModulesTooltip.TREATS);
    }
}
