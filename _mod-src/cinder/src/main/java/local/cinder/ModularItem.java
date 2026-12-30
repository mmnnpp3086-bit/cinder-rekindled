package local.cinder;

import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.entity.SlotAccess;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ClickAction;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.inventory.tooltip.TooltipComponent;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemUtils;
import net.minecraft.world.item.component.ItemContainerContents;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * An item with slots that are filled like a bundle: right-click with a module puts one in, right-click with nothing takes
 * the last one out. A module that does not fit itself is handed on to the modules inside (a battery on the helmet goes
 * into the glasses or the headset, then into the pouch). The clicks are static for hosts that extend something else.
 */
public abstract class ModularItem extends Item implements ModularHost {
    protected ModularItem(Properties properties) {
        super(properties);
    }

    // ---------------------------------------------------------------- contents

    /** Copies, the last one put in comes last. */
    public static List<ItemStack> modules(ItemStack host) {
        List<ItemStack> list = new ArrayList<>();
        host.getOrDefault(ArmorItems.MODULES.get(), ItemContainerContents.EMPTY).nonEmptyItemsCopy().forEach(list::add);
        return list;
    }

    /** For looking only, don't change them. */
    public static Iterable<ItemStack> peek(ItemStack host) {
        return host.getOrDefault(ArmorItems.MODULES.get(), ItemContainerContents.EMPTY).nonEmptyItems();
    }

    public static void setModules(ItemStack host, List<ItemStack> modules) {
        if (modules.isEmpty()) host.remove(ArmorItems.MODULES.get());
        else host.set(ArmorItems.MODULES.get(), ItemContainerContents.fromItems(modules));
    }

    /** Puts one of these in; true if it found a place. The given stack is not changed. */
    public static boolean insert(ItemStack host, ItemStack module) {
        if (!(host.getItem() instanceof ModularHost item) || module.isEmpty()) return false;
        List<ItemStack> inside = modules(host);
        if (item.fits(host, inside, module)) {
            inside.add(module.copyWithCount(1));
            setModules(host, inside);
            return true;
        }
        for (boolean pouch : new boolean[]{false, true}) {
            for (ItemStack inner : inside) {
                if (inner.getItem() instanceof BatteryPouchItem != pouch || !insert(inner, module)) continue;
                setModules(host, inside);
                return true;
            }
        }
        return false;
    }

    /** Charge of the battery that runs this item, or -1 without one. */
    public static int battery(ItemStack device) {
        for (ItemStack module : peek(device)) if (module.getItem() instanceof BatteryItem) return BatteryItem.charge(module);
        return -1;
    }

    private static ItemStack removeLast(ItemStack host) {
        List<ItemStack> inside = modules(host);
        if (inside.isEmpty()) return ItemStack.EMPTY;
        ItemStack last = inside.removeLast();
        setModules(host, inside);
        last.remove(ArmorItems.NIGHT_VISION.get());
        return last;
    }

    // ---------------------------------------------------------------- clicks

    @Override
    public boolean overrideStackedOnOther(ItemStack host, Slot slot, ClickAction action, Player player) {
        return clickWith(host, slot, action, player);
    }

    @Override
    public boolean overrideOtherStackedOnMe(ItemStack host, ItemStack other, Slot slot, ClickAction action, Player player, SlotAccess access) {
        return clickOn(host, other, slot, action, player, access);
    }

    /** The host is on the cursor. */
    static boolean clickWith(ItemStack host, Slot slot, ClickAction action, Player player) {
        if (host.getCount() != 1 || action != ClickAction.SECONDARY) return false;
        ItemStack other = slot.getItem();
        if (other.isEmpty()) {
            ItemStack removed = removeLast(host);
            if (!removed.isEmpty()) {
                sound(player, ArmorItems.GEAR_OUT.get());
                ItemStack rest = slot.safeInsert(removed);
                if (!rest.isEmpty()) insert(host, rest);
            }
            return true;
        }
        if (slot.mayPickup(player) && insert(host, other)) {
            slot.safeTake(1, 1, player);
            sound(player, ArmorItems.GEAR_IN.get());
            return true;
        }
        // this may be a module for the other one
        return !(other.getItem() instanceof ModularHost);
    }

    /** The host is in the slot. */
    static boolean clickOn(ItemStack host, ItemStack other, Slot slot, ClickAction action, Player player, SlotAccess access) {
        if (host.getCount() != 1 || action != ClickAction.SECONDARY || !slot.allowModification(player)) return false;
        if (other.isEmpty()) {
            ItemStack removed = removeLast(host);
            if (removed.isEmpty()) return false;
            sound(player, ArmorItems.GEAR_OUT.get());
            access.set(removed);
            slot.setChanged();
            return true;
        }
        if (insert(host, other)) {
            other.shrink(1);
            sound(player, ArmorItems.GEAR_IN.get());
            slot.setChanged();
        } else if (other.getCount() == 1 && other.getItem() instanceof BatteryItem) {
            // a battery on the cursor changes places with the one inside
            List<ItemStack> inside = modules(host);
            for (int i = 0; i < inside.size(); i++) {
                if (!(inside.get(i).getItem() instanceof BatteryItem) || host.getItem() instanceof BatteryPouchItem) continue;
                access.set(inside.set(i, other.copy()));
                setModules(host, inside);
                sound(player, ArmorItems.GEAR_IN.get());
                slot.setChanged();
                break;
            }
        }
        return true; // full, or nothing for it: like a bundle, no swapping of the two
    }

    private static void sound(Player player, SoundEvent sound) {
        player.playSound(sound, 0.8F, 0.95F + player.level().getRandom().nextFloat() * 0.1F);
    }

    /** A burnt item lets go of its modules. */
    @Override
    public void onDestroyed(ItemEntity entity) {
        spill(entity);
    }

    static void spill(ItemEntity entity) {
        List<ItemStack> inside = modules(entity.getItem());
        setModules(entity.getItem(), List.of());
        ItemUtils.onContainerDestroyed(entity, inside);
    }

    /** No hand bob when only the contents change. */
    @Override
    public boolean shouldCauseReequipAnimation(ItemStack oldStack, ItemStack newStack, boolean slotChanged) {
        return slotChanged || !ItemStack.isSameItem(oldStack, newStack);
    }

    // ---------------------------------------------------------------- tooltip

    @Override
    public Optional<TooltipComponent> getTooltipImage(ItemStack stack) {
        return ModulesTooltip.of(stack);
    }
}
