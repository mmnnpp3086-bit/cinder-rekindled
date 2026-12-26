package local.cinder;

import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.TagKey;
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
import net.neoforged.fml.ModList;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Weapon Crate: a bundle for up to {@link #CAPACITY} weapons of any kind, filled and emptied with right-clicks in the
 * inventory like the {@link MedkitItem}. The weapon put in last comes out first.
 */
public class WeaponCrateItem extends Item {
    public static final int CAPACITY = 8;
    /** What fits besides the guns of Iron's Artifice and its addons, which are recognized by their class. */
    public static final TagKey<Item> WEAPONS =
            TagKey.create(Registries.ITEM, ResourceLocation.fromNamespaceAndPath(Cinder.MOD_ID, "weapon_crate_weapons"));

    private static final boolean GUNS = ModList.get().isLoaded("irons_artifice");

    public WeaponCrateItem(Properties properties) {
        super(properties.component(DataComponents.BUNDLE_CONTENTS, BundleContents.EMPTY));
    }

    // ---------------------------------------------------------------- contents

    private static BundleContents contents(ItemStack crate) {
        return crate.getOrDefault(DataComponents.BUNDLE_CONTENTS, BundleContents.EMPTY);
    }

    private static void setItems(ItemStack crate, List<ItemStack> items) {
        crate.set(DataComponents.BUNDLE_CONTENTS, items.isEmpty() ? BundleContents.EMPTY : new BundleContents(List.copyOf(items)));
    }

    public static int count(ItemStack crate) {
        int count = 0;
        for (ItemStack stack : contents(crate).items()) count += stack.getCount();
        return count;
    }

    public static boolean accepts(ItemStack stack) {
        return !stack.isEmpty() && stack.canFitInsideContainerItems()
                && (stack.is(WEAPONS) || GUNS && ArtificeContents.isGun(stack));
    }

    private static boolean hasRoom(ItemStack crate, ItemStack weapon) {
        return accepts(weapon) && count(crate) < CAPACITY;
    }

    /** Puts one weapon on top. Check {@link #hasRoom} first. */
    private static void insert(ItemStack crate, ItemStack weapon) {
        List<ItemStack> items = new ArrayList<>();
        items.add(weapon);
        contents(crate).itemsCopy().forEach(items::add);
        setItems(crate, items);
    }

    private static ItemStack removeTop(ItemStack crate) {
        List<ItemStack> items = new ArrayList<>();
        contents(crate).itemsCopy().forEach(items::add);
        if (items.isEmpty()) return ItemStack.EMPTY;
        ItemStack top = items.removeFirst();
        setItems(crate, items);
        return top;
    }

    // ---------------------------------------------------------------- inventory clicks, same as the vanilla bundle

    @Override
    public boolean overrideStackedOnOther(ItemStack crate, Slot slot, ClickAction action, Player player) {
        if (crate.getCount() != 1 || action != ClickAction.SECONDARY) return false;
        ItemStack other = slot.getItem();
        if (other.isEmpty()) {
            ItemStack removed = removeTop(crate);
            if (!removed.isEmpty()) {
                ItemStack rest = slot.safeInsert(removed);
                if (rest.isEmpty()) sound(player, SoundEvents.BUNDLE_REMOVE_ONE);
                else insert(crate, rest);
            }
        } else if (hasRoom(crate, other)) {
            ItemStack taken = slot.safeTake(1, 1, player);
            if (!taken.isEmpty()) {
                insert(crate, taken);
                sound(player, SoundEvents.BUNDLE_INSERT);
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
        } else if (hasRoom(crate, other)) {
            insert(crate, other.split(1));
            sound(player, SoundEvents.BUNDLE_INSERT);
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

    // ---------------------------------------------------------------- display (drawn by WeaponCrateClient)

    public record Tooltip(List<ItemStack> weapons) implements TooltipComponent {}

    @Override
    public Optional<TooltipComponent> getTooltipImage(ItemStack crate) {
        if (crate.has(DataComponents.HIDE_TOOLTIP) || crate.has(DataComponents.HIDE_ADDITIONAL_TOOLTIP)) return Optional.empty();
        List<ItemStack> weapons = new ArrayList<>();
        contents(crate).items().forEach(weapons::add);
        return Optional.of(new Tooltip(weapons));
    }

    @Override
    public void appendHoverText(ItemStack crate, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.literal(count(crate) + "/" + CAPACITY + " Weapons").withStyle(ChatFormatting.GRAY));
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
