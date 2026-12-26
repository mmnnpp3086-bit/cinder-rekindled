package local.cinder;

import net.blay09.mods.balm.api.Balm;
import net.blay09.mods.waystones.api.WaystoneTeleportContext;
import net.blay09.mods.waystones.api.WaystoneTypes;
import net.blay09.mods.waystones.api.event.WaystoneTeleportEntityEvent;
import net.blay09.mods.waystones.api.event.WaystoneTeleportEvent;
import net.minecraft.ChatFormatting;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.particles.ItemParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.Enchantment;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.EntityTeleportEvent;

import java.util.List;

/**
 * Curse of Teleportation (data/cinder/enchantment/teleportation_curse.json): the item breaks, contents included, when its
 * holder teleports with a waystone, portstone, scroll or ender pearl. The Locked Weapon Crate always has it.
 * Warp plates and the Black Market Scroll are allowed, see {@link #isAllowed}.
 *
 * <p>Works on the event Waystones fires for every single entity, whatever started the teleport. Mounts, leashed animals and
 * chest boats that carry a cursed item are left behind, and containers a cursed item could hide in block the teleport.
 * Other shortcuts are closed by mixins: portals and the ender chest.
 */
public final class TeleportationCurse {
    public static final ResourceKey<Enchantment> KEY = ResourceKey.create(Registries.ENCHANTMENT,
            ResourceLocation.fromNamespaceAndPath(Cinder.MOD_ID, "teleportation_curse"));

    private TeleportationCurse() {}

    public static void register() {
        Balm.getEvents().onEvent(WaystoneTeleportEvent.Pre.class, TeleportationCurse::onTeleportPre);
        Balm.getEvents().onEvent(WaystoneTeleportEntityEvent.Pre.class, TeleportationCurse::onEntityPre);
        Balm.getEvents().onEvent(WaystoneTeleportEntityEvent.Post.class, TeleportationCurse::onEntityPost);
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, TeleportationCurse::onEnderPearl);
    }

    /** The two ways to teleport that leave cursed items alone, for riders, mounts and dropped items too. */
    private static boolean isAllowed(WaystoneTeleportContext context) {
        return context.getWarpItem().is(CinderRegistry.BLACK_MARKET_SCROLL)
                || context.getFromWaystone().filter(from -> from.getWaystoneType().equals(WaystoneTypes.WARP_PLATE)).isPresent();
    }

    public static boolean isCursed(ItemStack stack) {
        if (stack.isEmpty()) return false;
        if (stack.getItem() instanceof LockedWeaponCrateItem) return true;
        for (Holder<Enchantment> enchantment : stack.getEnchantments().keySet()) if (enchantment.is(KEY)) return true;
        return false;
    }

    /** True if a cursed item is somewhere inside this container item, however deep. */
    private static boolean hidesCursed(ItemStack stack, HolderLookup.Provider registries) {
        return !stack.isEmpty() && !isCursed(stack) && containsCursed(stack.save(registries));
    }

    private static boolean isOrHidesCursed(ItemStack stack, HolderLookup.Provider registries) {
        return isCursed(stack) || hidesCursed(stack, registries);
    }

    /** Searches saved data, so it also covers the containers and mounts of other mods. */
    private static boolean containsCursed(Tag tag) {
        if (tag instanceof ListTag list) {
            for (Tag element : list) if (containsCursed(element)) return true;
        } else if (tag instanceof CompoundTag compound) {
            if (compound.getString("id").equals(CinderRegistry.LOCKED_WEAPON_CRATE.getId().toString())) return true;
            for (String key : compound.getAllKeys()) {
                if (key.equals("Offers")) continue; // what a villager sells is not cargo
                Tag value = compound.get(key);
                if (key.equals("minecraft:enchantments") && value instanceof CompoundTag enchantments) {
                    String curse = KEY.location().toString();
                    if (enchantments.contains(curse) || enchantments.getCompound("levels").contains(curse)) return true;
                } else if (containsCursed(value)) {
                    return true;
                }
            }
        }
        return false;
    }

    private static List<ServerPlayer> playersOn(Entity entity) {
        return entity.getSelfAndPassengers()
                .filter(e -> e instanceof ServerPlayer player && !player.isSpectator())
                .map(ServerPlayer.class::cast).toList();
    }

    /** Before anything is paid for: refuse if a cursed item is hidden in a container the player carries. */
    private static void onTeleportPre(WaystoneTeleportEvent.Pre event) {
        if (isAllowed(event.getContext())) return;
        for (ServerPlayer player : playersOn(event.getContext().getEntity().getRootVehicle())) {
            returnMenuItems(player);
            Inventory inventory = player.getInventory();
            for (int slot = 0; slot < inventory.getContainerSize(); slot++) {
                ItemStack stack = inventory.getItem(slot);
                if (!hidesCursed(stack, player.registryAccess())) continue;
                event.setCanceled(true);
                player.displayClientMessage(Component.literal("Curse of Teleportation: Take the cursed item out of your ")
                        .append(stack.getHoverName()).append(" first!").withStyle(ChatFormatting.RED), true);
                return;
            }
        }
    }

    private static void onEntityPre(WaystoneTeleportEntityEvent.Pre event) {
        if (event.isCanceled() || isAllowed(event.getContext())) return;
        Entity entity = event.getEntity();
        // An item on the cursor or in a crafting grid would come back once the menu closes on the other side
        for (ServerPlayer player : playersOn(entity)) returnMenuItems(player);

        if (entity instanceof ServerPlayer || entity instanceof ItemEntity item && isCursed(item.getItem())) return;
        if (!containsCursed(entity.saveWithoutId(new CompoundTag()))) return;
        event.setCanceled(true);
        Component message = Component.literal("Curse of Teleportation: Your ").append(entity.getDisplayName())
                .append(" can't teleport with cursed cargo!").withStyle(ChatFormatting.RED);
        if (event.getContext().getEntity() instanceof ServerPlayer player) player.displayClientMessage(message, false);
        else for (ServerPlayer player : playersOn(entity)) player.displayClientMessage(message, true);
    }

    /** Puts what is on the cursor or in a crafting grid back into the inventory if something cursed is among it. */
    private static void returnMenuItems(ServerPlayer player) {
        boolean cursed = isOrHidesCursed(player.containerMenu.getCarried(), player.registryAccess());
        for (Slot slot : player.containerMenu.slots) {
            if (cursed) break;
            cursed = slot.container != player.getInventory() && isOrHidesCursed(slot.getItem(), player.registryAccess());
        }
        if (cursed) player.closeContainer();
    }

    /**
     * Nether, End and gateway portals don't work for anyone or anything that carries a cursed item.
     * Called by PortalProcessorCurseMixin once per try, right before the destination is looked up.
     */
    public static boolean blocksPortal(Entity entity) {
        List<ServerPlayer> players = playersOn(entity);
        players.forEach(TeleportationCurse::returnMenuItems);
        // Player passengers are not part of the saved data of their mount
        boolean blocked = !(entity instanceof ServerPlayer) && containsCursed(entity.saveWithoutId(new CompoundTag()));
        for (ServerPlayer player : players) blocked |= carriesCursed(player);
        if (blocked) {
            for (ServerPlayer player : players) {
                player.displayClientMessage(Component.literal("Curse of Teleportation: You can't take a cursed item through a portal!")
                        .withStyle(ChatFormatting.RED), true);
            }
        }
        return blocked;
    }

    private static boolean carriesCursed(ServerPlayer player) {
        Inventory inventory = player.getInventory();
        for (int slot = 0; slot < inventory.getContainerSize(); slot++) {
            ItemStack stack = inventory.getItem(slot);
            if (isOrHidesCursed(stack, player.registryAccess())) return true;
        }
        return false;
    }

    private static void onEntityPost(WaystoneTeleportEntityEvent.Post event) {
        if (!event.getTeleportResult().isSuccessful() || isAllowed(event.getContext())) return;
        Entity entity = event.getTeleportResult().entity();
        if (entity instanceof ItemEntity item) {
            if (!isCursed(item.getItem())) return;
            breakEffects(item, item.getItem());
            item.discard();
            return;
        }
        // Riders of a mount that is teleported by itself move along without an event of their own
        for (ServerPlayer player : playersOn(entity)) breakItems(player);
    }

    /** Fired right before the pearl moves its thrower; not cancelled by anyone at this point. */
    private static void onEnderPearl(EntityTeleportEvent.EnderPearl event) {
        ServerPlayer player = event.getPlayer();
        if (player.isSpectator()) return;
        returnMenuItems(player);
        breakItems(player);
    }

    private static void breakItems(ServerPlayer player) {
        Inventory inventory = player.getInventory();
        for (int slot = 0; slot < inventory.getContainerSize(); slot++) {
            ItemStack stack = inventory.getItem(slot);
            if (!isCursed(stack)) continue;
            inventory.setItem(slot, ItemStack.EMPTY);
            breakEffects(player, stack);
            player.displayClientMessage(Component.literal("Curse of Teleportation: Your ").append(stack.getHoverName())
                    .append(" broke apart!").withStyle(ChatFormatting.RED), false);
        }
    }

    private static void breakEffects(Entity entity, ItemStack stack) {
        if (!(entity.level() instanceof ServerLevel level)) return;
        level.sendParticles(new ItemParticleOption(ParticleTypes.ITEM, stack.copy()),
                entity.getX(), entity.getY() + 1, entity.getZ(), 40, 0.3, 0.4, 0.3, 0.1);
        level.playSound(null, entity.blockPosition(), SoundEvents.ZOMBIE_BREAK_WOODEN_DOOR,
                SoundSource.PLAYERS, 0.6F, 1.1F);
    }
}
