package local.cinder;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.SlotAccess;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ClickAction;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemUtils;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.TooltipFlag;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Wallet: a bundle for up to {@link #CAPACITY} emeralds, filled and emptied with right-clicks in the inventory like the
 * {@link MedkitItem}. Right-clicking a shop with it pays from the wallet, see {@link ShopQuickBuy}.
 *
 * <p>Only the number of emeralds is stored ({@link CinderRegistry#WALLET_EMERALDS}). Not stackable, so the Insurance
 * enchantment can go on it and keeps the emeralds along with it.
 */
public class WalletItem extends Item {
    public static final int CAPACITY = 10_000;

    public WalletItem(Properties properties) {
        super(properties);
    }

    // ---------------------------------------------------------------- contents

    public static int count(ItemStack wallet) {
        return Math.clamp(wallet.getOrDefault(CinderRegistry.WALLET_EMERALDS.get(), 0), 0, CAPACITY);
    }

    private static void setCount(ItemStack wallet, int count) {
        if (count <= 0) wallet.remove(CinderRegistry.WALLET_EMERALDS.get());
        else wallet.set(CinderRegistry.WALLET_EMERALDS.get(), Math.min(count, CAPACITY));
    }

    /** Takes the emeralds out if there are enough of them, otherwise changes nothing and returns false. */
    public static boolean spend(ItemStack wallet, int amount) {
        int count = count(wallet);
        if (amount < 0 || count < amount) return false;
        setCount(wallet, count - amount);
        return true;
    }

    /** Plain emeralds only: renamed or otherwise special ones would lose their data. */
    public static boolean accepts(ItemStack stack) {
        return ItemStack.isSameItemSameComponents(stack, new ItemStack(Items.EMERALD));
    }

    /** How many of these emeralds still fit. */
    private static int room(ItemStack wallet, ItemStack emeralds) {
        return accepts(emeralds) ? Math.min(emeralds.getCount(), CAPACITY - count(wallet)) : 0;
    }

    /** Takes out one full stack (Stack Size Tweaks decides how much that is), or what is left. */
    private static ItemStack removeStack(ItemStack wallet) {
        int amount = Math.min(count(wallet), Items.EMERALD.getDefaultMaxStackSize());
        return spend(wallet, amount) && amount > 0 ? new ItemStack(Items.EMERALD, amount) : ItemStack.EMPTY;
    }

    // ---------------------------------------------------------------- inventory clicks, same as the vanilla bundle

    @Override
    public boolean overrideStackedOnOther(ItemStack wallet, Slot slot, ClickAction action, Player player) {
        if (wallet.getCount() != 1 || action != ClickAction.SECONDARY) return false;
        ItemStack other = slot.getItem();
        if (other.isEmpty()) {
            ItemStack removed = removeStack(wallet);
            if (!removed.isEmpty()) {
                sound(player, SoundEvents.BUNDLE_REMOVE_ONE);
                ItemStack rest = slot.safeInsert(removed);
                setCount(wallet, count(wallet) + rest.getCount());
            }
        } else {
            int room = room(wallet, other);
            if (room > 0) {
                ItemStack taken = slot.safeTake(other.getCount(), room, player);
                if (!taken.isEmpty()) {
                    setCount(wallet, count(wallet) + taken.getCount());
                    sound(player, SoundEvents.BUNDLE_INSERT);
                }
            }
        }
        return true;
    }

    @Override
    public boolean overrideOtherStackedOnMe(ItemStack wallet, ItemStack other, Slot slot, ClickAction action, Player player,
                                            SlotAccess access) {
        if (wallet.getCount() != 1 || action != ClickAction.SECONDARY || !slot.allowModification(player)) return false;
        if (other.isEmpty()) {
            ItemStack removed = removeStack(wallet);
            if (!removed.isEmpty()) {
                sound(player, SoundEvents.BUNDLE_REMOVE_ONE);
                access.set(removed);
            }
        } else {
            int room = room(wallet, other);
            if (room > 0) {
                other.shrink(room);
                setCount(wallet, count(wallet) + room);
                sound(player, SoundEvents.BUNDLE_INSERT);
            }
        }
        return true;
    }

    private static void sound(Player player, SoundEvent sound) {
        player.playSound(sound, 0.8F, 0.8F + player.level().getRandom().nextFloat() * 0.4F);
    }

    /** No hand bob when only the contents change. */
    @Override
    public boolean shouldCauseReequipAnimation(ItemStack oldStack, ItemStack newStack, boolean slotChanged) {
        return slotChanged || !ItemStack.isSameItem(oldStack, newStack);
    }

    // ---------------------------------------------------------------- display (the count on the icon is in WalletClient)

    @Override
    public void appendHoverText(ItemStack wallet, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.literal(String.format(Locale.ROOT, "%,d/%,d Emeralds", count(wallet), CAPACITY))
                .withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.literal("Right-click a shop to pay").withStyle(ChatFormatting.GRAY));
    }

    @Override
    public void onDestroyed(ItemEntity entity) {
        ItemStack wallet = entity.getItem();
        List<ItemStack> emeralds = new ArrayList<>();
        for (ItemStack stack = removeStack(wallet); !stack.isEmpty(); stack = removeStack(wallet)) emeralds.add(stack);
        if (!emeralds.isEmpty()) ItemUtils.onContainerDestroyed(entity, emeralds);
    }
}
