package local.cinder;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;

import java.util.List;

/** Welds the {@link ArmorPlateItem} to the carrier; it only has to be in the inventory. One use for each plate. */
public class PlateWelderItem extends Item {
    public static final int USES = 100;

    public PlateWelderItem(Properties properties) {
        super(properties);
    }

    /** plates that can be welded with what the player carries */
    static int uses(Player player) {
        if (player.hasInfiniteMaterials()) return Integer.MAX_VALUE;
        int uses = 0;
        for (int i = 0; i < player.getInventory().getContainerSize(); i++) {
            ItemStack stack = player.getInventory().getItem(i);
            if (stack.getItem() instanceof PlateWelderItem) uses += stack.getMaxDamage() - stack.getDamageValue();
        }
        return uses;
    }

    /** Uses up the most worn one first. */
    static void wear(ServerPlayer player) {
        ItemStack welder = ItemStack.EMPTY;
        for (int i = 0; i < player.getInventory().getContainerSize(); i++) {
            ItemStack stack = player.getInventory().getItem(i);
            if (stack.getItem() instanceof PlateWelderItem && (welder.isEmpty() || stack.getDamageValue() > welder.getDamageValue())) welder = stack;
        }
        if (welder.isEmpty()) return;
        welder.hurtAndBreak(1, player.serverLevel(), player, broken ->
                player.level().playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.ITEM_BREAK, SoundSource.PLAYERS, .8F, .9F));
    }

    @Override
    public boolean shouldCauseReequipAnimation(ItemStack oldStack, ItemStack newStack, boolean slotChanged) {
        return slotChanged || !ItemStack.isSameItem(oldStack, newStack);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.literal("Plates left: " + (stack.getMaxDamage() - stack.getDamageValue()) + " / " + stack.getMaxDamage()).withStyle(ChatFormatting.BLUE));
        tooltip.add(Component.literal("Keep it in your inventory to put in Armor Plates").withStyle(ChatFormatting.GRAY));
    }
}
