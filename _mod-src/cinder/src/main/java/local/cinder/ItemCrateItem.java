package local.cinder;

import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.SlotAccess;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ClickAction;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.inventory.tooltip.TooltipComponent;
import net.minecraft.world.item.BundleItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemUtils;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.BundleContents;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Item Crate: holds up to {@link #CAPACITY} items of any kinds, filled and emptied with right-clicks in the inventory
 * like the {@link WeaponCrateItem}, but by the stack. The kind put in last comes out first.
 */
public class ItemCrateItem extends Item {
    public static final int CAPACITY = 2048;
    /** The most a saved stack may hold. Bigger stacks (Stack Size Tweaks) are split up inside. */
    private static final int MAX_ENTRY = 99;

    public ItemCrateItem(Properties properties) {
        super(properties.component(DataComponents.BUNDLE_CONTENTS, BundleContents.EMPTY));
    }

    // ---------------------------------------------------------------- contents

    public static BundleContents contents(ItemStack crate) {
        return crate.getOrDefault(DataComponents.BUNDLE_CONTENTS, BundleContents.EMPTY);
    }

    private static List<ItemStack> copyItems(ItemStack crate) {
        List<ItemStack> items = new ArrayList<>();
        contents(crate).itemsCopy().forEach(items::add);
        return items;
    }

    private static void setItems(ItemStack crate, List<ItemStack> items) {
        crate.set(DataComponents.BUNDLE_CONTENTS, items.isEmpty() ? BundleContents.EMPTY : new BundleContents(List.copyOf(items)));
    }

    public static int count(ItemStack crate) {
        int count = 0;
        for (ItemStack stack : contents(crate).items()) count += stack.getCount();
        return count;
    }

    /** No containers for loose items (that would be endless room), and nothing with the Curse of Teleportation. */
    public static boolean accepts(ItemStack stack) {
        return !stack.isEmpty() && stack.canFitInsideContainerItems()
                && !(stack.getItem() instanceof ItemCrateItem) && !(stack.getItem() instanceof WeaponCrateItem)
                && !(stack.getItem() instanceof BundleItem) && !stack.has(DataComponents.CONTAINER)
                && !TeleportationCurse.isCursed(stack);
    }

    /** How many of this stack still fit. */
    public static int room(ItemStack crate, ItemStack stack) {
        return accepts(stack) ? Math.min(stack.getCount(), CAPACITY - count(crate)) : 0;
    }

    /** Puts all of it on top, together with what is already there of the same kind. Check {@link #room} first. */
    public static void insert(ItemStack crate, ItemStack added) {
        List<ItemStack> same = new ArrayList<>(), others = new ArrayList<>();
        int total = added.getCount();
        for (ItemStack stack : copyItems(crate)) {
            if (ItemStack.isSameItemSameComponents(stack, added)) total += stack.getCount();
            else others.add(stack);
        }
        int entry = Math.min(added.getMaxStackSize(), MAX_ENTRY);
        for (; total > 0; total -= entry) same.add(added.copyWithCount(Math.min(total, entry)));
        same.addAll(others);
        setItems(crate, same);
    }

    /** Up to one full stack of the topmost kind. */
    public static ItemStack removeTop(ItemStack crate) {
        List<ItemStack> items = copyItems(crate);
        if (items.isEmpty()) return ItemStack.EMPTY;
        ItemStack top = items.removeFirst();
        while (!items.isEmpty() && top.getCount() < top.getMaxStackSize() && ItemStack.isSameItemSameComponents(top, items.getFirst())) {
            ItemStack next = items.getFirst();
            top.grow(next.split(top.getMaxStackSize() - top.getCount()).getCount());
            if (next.isEmpty()) items.removeFirst();
        }
        setItems(crate, items);
        return top;
    }

    /** Empties the crate, e.g. when its owner dies with an insured one ({@link Insurance}). */
    public static List<ItemStack> removeAll(ItemStack crate) {
        List<ItemStack> items = copyItems(crate);
        setItems(crate, List.of());
        return items;
    }

    // ---------------------------------------------------------------- inventory clicks, same as the vanilla bundle

    @Override
    public boolean overrideStackedOnOther(ItemStack crate, Slot slot, ClickAction action, Player player) {
        if (crate.getCount() != 1 || action != ClickAction.SECONDARY) return false;
        ItemStack other = slot.getItem();
        if (other.isEmpty()) {
            ItemStack removed = removeTop(crate);
            if (!removed.isEmpty()) {
                int count = removed.getCount();
                ItemStack rest = slot.safeInsert(removed);
                if (rest.getCount() < count) sound(player, SoundEvents.BUNDLE_REMOVE_ONE);
                if (!rest.isEmpty()) insert(crate, rest);
            }
        } else {
            int room = room(crate, other);
            if (room > 0) {
                ItemStack taken = slot.safeTake(other.getCount(), room, player);
                if (!taken.isEmpty()) {
                    insert(crate, taken);
                    sound(player, SoundEvents.BUNDLE_INSERT);
                }
            }
        }
        return true;
    }

    @Override
    public boolean overrideOtherStackedOnMe(ItemStack crate, ItemStack other, Slot slot, ClickAction action, Player player,
                                            SlotAccess access) {
        if (crate.getCount() != 1 || action != ClickAction.SECONDARY || !slot.allowModification(player)) return false;
        if (other.isEmpty()) {
            ItemStack removed = removeTop(crate);
            if (!removed.isEmpty()) {
                sound(player, SoundEvents.BUNDLE_REMOVE_ONE);
                access.set(removed);
            }
        } else {
            int room = room(crate, other);
            if (room > 0) {
                insert(crate, other.split(room));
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

    // ---------------------------------------------------------------- display (drawn by ItemCrateClient)

    public record Tooltip(BundleContents contents) implements TooltipComponent {}

    @Override
    public Optional<TooltipComponent> getTooltipImage(ItemStack crate) {
        if (crate.has(DataComponents.HIDE_TOOLTIP) || crate.has(DataComponents.HIDE_ADDITIONAL_TOOLTIP)) return Optional.empty();
        BundleContents contents = contents(crate);
        return contents.isEmpty() ? Optional.empty() : Optional.of(new Tooltip(contents));
    }

    @Override
    public void appendHoverText(ItemStack crate, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.literal(count(crate) + "/" + CAPACITY + " Items").withStyle(ChatFormatting.GRAY));
    }

    @Override
    public void onDestroyed(ItemEntity entity) {
        BundleContents contents = entity.getItem().get(DataComponents.BUNDLE_CONTENTS);
        if (contents != null) {
            entity.getItem().set(DataComponents.BUNDLE_CONTENTS, BundleContents.EMPTY);
            ItemUtils.onContainerDestroyed(entity, contents.itemsCopy());
        }
    }
}
