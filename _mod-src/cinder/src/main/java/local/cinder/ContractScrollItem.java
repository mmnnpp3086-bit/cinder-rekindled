package local.cinder;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.item.context.UseOnContext;

import java.util.List;

/** Hires an Armored Villager: places a candle holder in the colour of the player's team and is used up. */
public class ContractScrollItem extends Item {
    public ContractScrollItem(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResult useOn(UseOnContext context) {
        Player player = context.getPlayer();
        CinderTeam team = CinderTeam.of(player);
        if (team == null) {
            if (player != null && !context.getLevel().isClientSide) {
                player.displayClientMessage(Component.literal("You need to be in a team to hire a guard").withStyle(ChatFormatting.RED), true);
            }
            return InteractionResult.FAIL;
        }
        return ((BlockItem) CinderRegistry.GUARD_HOLDERS.get(team).asItem()).place(new BlockPlaceContext(context));
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("item.cinder.contract_scroll.desc").withStyle(ChatFormatting.GRAY));
    }
}
