package local.cinder;

import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.BeaconMenu;
import net.minecraft.world.inventory.CartographyTableMenu;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.CraftingMenu;
import net.minecraft.world.inventory.EnchantmentMenu;
import net.minecraft.world.inventory.GrindstoneMenu;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.inventory.ItemCombinerMenu;
import net.minecraft.world.inventory.LoomMenu;
import net.minecraft.world.inventory.MerchantMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.inventory.StonecutterMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.PlayerContainerEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.SlotItemHandler;
import net.neoforged.neoforge.items.wrapper.InvWrapper;
import net.neoforged.neoforge.items.wrapper.PlayerArmorInvWrapper;
import net.neoforged.neoforge.items.wrapper.PlayerInvWrapper;
import net.neoforged.neoforge.items.wrapper.PlayerMainInvWrapper;
import net.neoforged.neoforge.items.wrapper.PlayerOffhandInvWrapper;
import net.neoforged.neoforge.network.PacketDistributor;

import javax.annotation.Nullable;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Zone attribute {@link ZoneData.ZoneAttribute#STEAL}: where it is turned off, nobody can take items out of a
 * container GUI (chests, furnaces, hoppers, modded storage, ...), neither into the inventory / onto the cursor nor by
 * dropping them. Opening, looking, tooltips and putting items in still work.
 *
 * <p>Applies if the player or the opened block / entity is inside such a zone. Creative players are exempt.
 * The player's own menus and workstations that don't store anything (crafting table, anvil, trading, ...) are not
 * affected, see {@link #isExempt}. The rule itself is enforced by {@code AbstractContainerMenuStealMixin}; menus with
 * their own packets have separate mixins (Tom's Storage terminals, Create toolbox, JEI recipe transfer).
 */
public final class StealGuard {
    /** Modded menus that only hold the player's own things or don't store anything (by class name, all optional). */
    private static final Set<String> EXEMPT_MODDED = Set.of(
            "io.wispforest.accessories.menu.variants.AccessoriesMenuBase",
            "top.theillusivec4.curios.common.inventory.container.CuriosContainer",
            "io.redspace.irons_artifice.menu.GunModifierMenu",
            "net.mehvahdjukaar.supplementaries.common.inventories.RedMerchantMenu");

    private static final ClassValue<Boolean> EXEMPT = new ClassValue<>() {
        @Override
        protected Boolean computeValue(Class<?> type) {
            for (Class<?> c = type; c != null; c = c.getSuperclass()) {
                if (EXEMPT_MODDED.contains(c.getName())) return true;
            }
            return false;
        }
    };

    /** Block or entity position a player last right-clicked, with the game time. */
    private record Click(BlockPos pos, long time) {}

    /** The open menu of a player and where it was opened. */
    private record Source(AbstractContainerMenu menu, BlockPos pos) {}

    private static final Map<UUID, Click> LAST_CLICK = new HashMap<>();
    private static final Map<UUID, Source> SOURCES = new HashMap<>();
    /** Lock state last sent to each online player. */
    private static final Map<UUID, Boolean> LAST_SENT = new HashMap<>();

    private StealGuard() {}

    public static void register() {
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, (PlayerInteractEvent.RightClickBlock e) -> onClick(e, e.getPos()));
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, (PlayerInteractEvent.EntityInteract e) -> onClick(e, e.getTarget().blockPosition()));
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, (PlayerInteractEvent.EntityInteractSpecific e) -> onClick(e, e.getTarget().blockPosition()));
        NeoForge.EVENT_BUS.addListener(StealGuard::onOpen);
        NeoForge.EVENT_BUS.addListener((PlayerEvent.PlayerLoggedInEvent e) -> forget(e.getEntity().getUUID()));
        NeoForge.EVENT_BUS.addListener((PlayerEvent.PlayerLoggedOutEvent e) -> forget(e.getEntity().getUUID()));
    }

    private static void forget(UUID player) {
        LAST_CLICK.remove(player);
        SOURCES.remove(player);
        LAST_SENT.remove(player);
    }

    private static void onClick(PlayerInteractEvent event, BlockPos pos) {
        if (event.getEntity() instanceof ServerPlayer player) {
            LAST_CLICK.put(player.getUUID(), new Click(pos.immutable(), player.level().getGameTime()));
        }
    }

    private static void onOpen(PlayerContainerEvent.Open event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        Click click = LAST_CLICK.get(player.getUUID());
        if (click != null && click.time() == player.level().getGameTime()) {
            SOURCES.put(player.getUUID(), new Source(event.getContainer(), click.pos()));
        } else {
            SOURCES.remove(player.getUUID());
        }
        sync(player);
    }

    /** Tells the client about a changed lock state. Runs with the zone update and whenever a menu opens. */
    static void sync(ServerPlayer player) {
        boolean locked = isLocked(player);
        Boolean previous = LAST_SENT.put(player.getUUID(), locked);
        if (previous == null || previous != locked) {
            PacketDistributor.sendToPlayer(player, new StealLockPayload(locked));
        }
    }

    // ---------------------------------------------------------------- rule

    /** True if the player can't take items out of the container that is open right now. */
    public static boolean isLocked(Player player) {
        if (!(player instanceof ServerPlayer serverPlayer)) {
            return player.level().isClientSide() && StealLockPayload.clientLocked;
        }
        Source source = SOURCES.get(player.getUUID());
        return isLocked(serverPlayer, source != null && source.menu() == player.containerMenu ? source.pos() : null);
    }

    /** Server only: same for a container at a given position (null = only the player's own position counts). */
    public static boolean isLocked(ServerPlayer player, @Nullable BlockPos container) {
        if (player.isCreative()) return false;
        ResourceKey<Level> dim = player.level().dimension();
        for (ZoneData.Zone zone : ZoneData.get(player.server).zones()) {
            if (zone.has(ZoneData.ZoneAttribute.STEAL)) continue;
            if (zone.contains(dim, player.getX(), player.getY(), player.getZ())
                    || container != null && zone.containsBlock(dim, container)) {
                return true;
            }
        }
        return false;
    }

    /** The player's own menus, and workstations / trades that hand the player's own items back instead of storing them. */
    public static boolean isExempt(AbstractContainerMenu menu) {
        return menu instanceof InventoryMenu
                || menu instanceof CraftingMenu
                || menu instanceof ItemCombinerMenu // anvil, smithing table
                || menu instanceof GrindstoneMenu
                || menu instanceof StonecutterMenu
                || menu instanceof LoomMenu
                || menu instanceof CartographyTableMenu
                || menu instanceof EnchantmentMenu
                || menu instanceof BeaconMenu
                || menu instanceof MerchantMenu
                || EXEMPT.get(menu.getClass());
    }

    /** True if the open menu is a container the player may not take anything out of. */
    public static boolean isMenuLocked(AbstractContainerMenu menu, Player player) {
        return !isExempt(menu) && isLocked(player);
    }

    /** True if this click would take something out of a locked container. */
    public static boolean blocksClick(AbstractContainerMenu menu, int slotId, ClickType type, Player player) {
        return takesItem(menu, slotId, type) && isMenuLocked(menu, player);
    }

    private static boolean takesItem(AbstractContainerMenu menu, int slotId, ClickType type) {
        ItemStack carried = menu.getCarried();
        if (type == ClickType.PICKUP_ALL) { // double click: collects matching items from every slot
            if (carried.isEmpty()) return false;
            for (Slot slot : menu.slots) {
                if (!isPlayerSlot(slot) && ItemStack.isSameItemSameComponents(slot.getItem(), carried)) return true;
            }
            return false;
        }
        if (slotId < 0 || slotId >= menu.slots.size()) return false;
        Slot slot = menu.slots.get(slotId);
        if (isPlayerSlot(slot) || !slot.hasItem()) return false;
        return switch (type) {
            // only adding to the same stack is putting something in; everything else takes or swaps
            case PICKUP -> carried.isEmpty() || !slot.mayPlace(carried)
                    || !ItemStack.isSameItemSameComponents(slot.getItem(), carried);
            case QUICK_MOVE, SWAP, THROW -> true;
            default -> false; // CLONE is creative only, QUICK_CRAFT (dragging) only puts items in
        };
    }

    private static boolean isPlayerSlot(Slot slot) {
        if (slot.container instanceof Inventory) return true;
        if (!(slot instanceof SlotItemHandler handlerSlot)) return false;
        IItemHandler handler = handlerSlot.getItemHandler();
        return handler instanceof PlayerMainInvWrapper
                || handler instanceof PlayerInvWrapper
                || handler instanceof PlayerArmorInvWrapper
                || handler instanceof PlayerOffhandInvWrapper
                || handler instanceof InvWrapper wrapper && wrapper.getInv() instanceof Inventory;
    }
}
