package local.cinder;

import com.farcr.nomansland.common.item.BandageItem;
import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.SlotAccess;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ClickAction;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.inventory.tooltip.TooltipComponent;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemUtils;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.BundleContents;
import net.minecraft.world.level.Level;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Medkit: a bundle that only takes No Man's Land bandages ({@link #CAPACITY} in total). Right-click applies the bandage
 * on top (the one put in last), on yourself or on another entity like a loose bandage.
 *
 * <p>Extends BandageItem so No Man's Land's wrap animation, sound and target handling apply to it as they are; the effect
 * comes from the stored bandage's own finishUsingItem. Not stackable, so the Insurance enchantment can go on it, and
 * the bandages (stored in the item) are kept along with it. Only loaded when No Man's Land is installed.
 */
public class MedkitItem extends BandageItem {
    /** Total bandages, independent of their stack size (Stack Size Tweaks changes that). */
    public static final int CAPACITY = 128;

    private MedkitItem(Properties properties) {
        super(properties);
    }

    /** Returns Item so that callers don't load this class (and BandageItem) without No Man's Land. */
    static Item create() {
        return new MedkitItem(new Item.Properties().stacksTo(1)
                .component(DataComponents.BUNDLE_CONTENTS, BundleContents.EMPTY));
    }

    // ---------------------------------------------------------------- contents

    private static BundleContents contents(ItemStack kit) {
        return kit.getOrDefault(DataComponents.BUNDLE_CONTENTS, BundleContents.EMPTY);
    }

    private static List<ItemStack> copyItems(ItemStack kit) {
        List<ItemStack> items = new ArrayList<>();
        contents(kit).itemsCopy().forEach(items::add);
        return items;
    }

    private static void setItems(ItemStack kit, List<ItemStack> items) {
        kit.set(DataComponents.BUNDLE_CONTENTS, items.isEmpty() ? BundleContents.EMPTY : new BundleContents(List.copyOf(items)));
    }

    public static int count(ItemStack kit) {
        int count = 0;
        for (ItemStack stack : contents(kit).items()) count += stack.getCount();
        return count;
    }

    /** The bandage a right-click uses next (don't modify), or EMPTY. */
    public static ItemStack next(ItemStack kit) {
        BundleContents contents = contents(kit);
        return contents.isEmpty() ? ItemStack.EMPTY : contents.getItemUnsafe(0);
    }

    private static boolean accepts(ItemStack stack) {
        return stack.getItem() instanceof BandageItem && !(stack.getItem() instanceof MedkitItem);
    }

    /** How many of these bandages still fit. */
    private static int room(ItemStack kit, ItemStack bandages) {
        return accepts(bandages) ? Math.min(bandages.getCount(), CAPACITY - count(kit)) : 0;
    }

    /**
     * Puts all given bandages on top, merged with the same kind. Check {@link #room} first. The contents are kept as
     * normal stacks (at most the max stack size, and 99, the most an ItemStack can be saved with).
     */
    private static void insert(ItemStack kit, ItemStack bandages) {
        List<ItemStack> items = copyItems(kit);
        int total = bandages.getCount();
        for (var it = items.iterator(); it.hasNext(); ) {
            ItemStack stack = it.next();
            if (!ItemStack.isSameItemSameComponents(stack, bandages)) continue;
            total += stack.getCount();
            it.remove();
        }
        int max = Math.clamp(bandages.getMaxStackSize(), 1, 99);
        List<ItemStack> top = new ArrayList<>();
        for (; total > 0; total -= max) top.add(bandages.copyWithCount(Math.min(total, max)));
        items.addAll(0, top);
        setItems(kit, items);
    }

    private static ItemStack removeTop(ItemStack kit) {
        List<ItemStack> items = copyItems(kit);
        if (items.isEmpty()) return ItemStack.EMPTY;
        ItemStack top = items.removeFirst();
        setItems(kit, items);
        return top;
    }

    // ---------------------------------------------------------------- inventory clicks, same as the vanilla bundle

    @Override
    public boolean overrideStackedOnOther(ItemStack kit, Slot slot, ClickAction action, Player player) {
        if (kit.getCount() != 1 || action != ClickAction.SECONDARY) return false;
        ItemStack other = slot.getItem();
        if (other.isEmpty()) {
            ItemStack removed = removeTop(kit);
            if (!removed.isEmpty()) {
                sound(player, SoundEvents.BUNDLE_REMOVE_ONE);
                ItemStack rest = slot.safeInsert(removed);
                if (!rest.isEmpty()) insert(kit, rest);
            }
        } else {
            int room = room(kit, other);
            if (room > 0) {
                ItemStack taken = slot.safeTake(other.getCount(), room, player);
                if (!taken.isEmpty()) {
                    insert(kit, taken);
                    sound(player, SoundEvents.BUNDLE_INSERT);
                }
            }
        }
        return true;
    }

    @Override
    public boolean overrideOtherStackedOnMe(ItemStack kit, ItemStack other, Slot slot, ClickAction action, Player player,
                                            SlotAccess access) {
        if (kit.getCount() != 1 || action != ClickAction.SECONDARY || !slot.allowModification(player)) return false;
        if (other.isEmpty()) {
            ItemStack removed = removeTop(kit);
            if (!removed.isEmpty()) {
                sound(player, SoundEvents.BUNDLE_REMOVE_ONE);
                access.set(removed);
            }
        } else {
            int room = room(kit, other);
            if (room > 0) {
                insert(kit, other.split(room));
                sound(player, SoundEvents.BUNDLE_INSERT);
            }
        }
        return true;
    }

    private static void sound(Player player, SoundEvent sound) {
        player.playSound(sound, 0.8F, 0.8F + player.level().getRandom().nextFloat() * 0.4F);
    }

    // ---------------------------------------------------------------- bandaging

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack kit = player.getItemInHand(hand);
        if (next(kit).isEmpty()) {
            if (level.isClientSide()) player.displayClientMessage(Component.literal("The Medkit is empty"), true);
            return InteractionResultHolder.fail(kit);
        }
        return super.use(level, player, hand);
    }

    @Override
    public InteractionResult interactLivingEntity(ItemStack kit, Player player, LivingEntity target, InteractionHand hand) {
        return next(kit).isEmpty() ? InteractionResult.PASS : super.interactLivingEntity(kit, player, target, hand);
    }

    /** Lets the top bandage do its thing (heal, cure, potion effects; also on the target picked above) and uses it up. */
    @Override
    public ItemStack finishUsingItem(ItemStack kit, Level level, LivingEntity entity) {
        List<ItemStack> items = copyItems(kit);
        if (items.isEmpty()) return kit;
        ItemStack top = items.getFirst();
        ItemStack used = top.copyWithCount(1);
        used.getItem().finishUsingItem(used, level, entity);
        if (used.isEmpty()) { // still there in creative
            top.shrink(1);
            if (top.isEmpty()) items.removeFirst();
            setItems(kit, items);
        }
        return kit;
    }

    /** No hand bob when only the contents change. */
    @Override
    public boolean shouldCauseReequipAnimation(ItemStack oldStack, ItemStack newStack, boolean slotChanged) {
        return slotChanged || !ItemStack.isSameItem(oldStack, newStack);
    }

    // ---------------------------------------------------------------- display

    /** One entry per kind of bandage, with the total count of that kind. The count on the icon is drawn by MedkitClient. */
    public record Tooltip(List<ItemStack> kinds) implements TooltipComponent {}

    @Override
    public Optional<TooltipComponent> getTooltipImage(ItemStack kit) {
        if (kit.has(DataComponents.HIDE_TOOLTIP) || kit.has(DataComponents.HIDE_ADDITIONAL_TOOLTIP)) return Optional.empty();
        List<ItemStack> kinds = new ArrayList<>();
        for (ItemStack stack : contents(kit).items()) {
            ItemStack same = null;
            for (ItemStack kind : kinds) if (ItemStack.isSameItemSameComponents(kind, stack)) same = kind;
            if (same != null) same.grow(stack.getCount());
            else kinds.add(stack.copy());
        }
        return kinds.isEmpty() ? Optional.empty() : Optional.of(new Tooltip(kinds));
    }

    @Override
    public void appendHoverText(ItemStack kit, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.literal(count(kit) + "/" + CAPACITY + " Bandages").withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.literal("Right-click to apply a bandage").withStyle(ChatFormatting.GRAY));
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
