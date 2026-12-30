package local.cinder;

import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;

import java.util.List;

/** Hangs on the {@link BeltItem} or a {@link ChestRigItem} like the chorus fruit; each one makes putting on an {@link ArmorPlateItem} faster. */
public class WeldingTankItem extends Item {
    public static final float FASTER = .15F;

    public WeldingTankItem(Properties properties) {
        super(properties);
    }

    /** 1 without a tank */
    static float speed(Player player) {
        int tanks = 0;
        for (ItemStack host : List.of(ChestRigItem.on(player), BeltItem.worn(player))) {
            for (ItemStack module : ModularItem.peek(host)) if (module.getItem() instanceof WeldingTankItem) tanks++;
        }
        return 1 + FASTER * tanks;
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(ModulesTooltip.WELDS);
    }
}
