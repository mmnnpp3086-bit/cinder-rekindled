package local.cinder;

import net.lucab.shops.block.custom.ShelfShopBlock;
import net.lucab.shops.block.entity.AbstractShopEntity;
import net.lucab.shops.properties.PermissionLevel;
import net.lucab.shops.screen.ShopScreenHandlerOwner;
import net.lucab.shops.screen.ToggleButtonID;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;

import javax.annotation.Nullable;

/**
 * Spudacious Shops: a customer right-clicking a shop block while holding the shop's payment item
 * in the main hand buys exactly one trade (if they carry enough of it), without opening the GUI.
 * A {@link WalletItem} in the main hand works the same way at shops that take emeralds, paid from the wallet, and a
 * {@link KeytoolItem} at shops that take one of its two kinds of keys.
 * Shop staff (owner/manager/clerk...) keep the normal behaviour so they can still edit the shop.
 * Only loaded when spudaciousshops is present (see {@link Cinder}).
 */
public final class ShopQuickBuy {
    public static final String SHOPS_MOD_ID = "spudaciousshops";

    private ShopQuickBuy() {}

    public static void register() {
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGH, ShopQuickBuy::onRightClickBlock);
    }

    private static void onRightClickBlock(PlayerInteractEvent.RightClickBlock event) {
        if (event.getHand() != InteractionHand.MAIN_HAND) return;
        Player player = event.getEntity();
        Level level = event.getLevel();
        ItemStack held = player.getMainHandItem();
        if (held.isEmpty()) return;
        if (!(level.getBlockEntity(event.getPos()) instanceof AbstractShopEntity shop)) return;
        if (!shop.managementFunctional()) return;

        boolean creativeShop = shop.getSettingsDelegate(player).getState(ToggleButtonID.CreativeToggle);
        PermissionLevel perm = creativeShop && !player.isCreative() ? PermissionLevel.CUSTOMER : shop.quickUserSignIn(player);
        if (perm.canViewShopScreen()) return; // staff: open the normal shop screen

        AbstractShopEntity.InventoryDelegate shopInv = clickedInventory(event, shop, player);
        if (shopInv == null) return;
        ItemStack payment = shopInv.getItem(76);
        ItemStack vending = shopInv.getItem(77);
        if (payment.isEmpty() || vending.isEmpty()) return;
        boolean wallet = held.getItem() instanceof WalletItem && WalletItem.accepts(payment)
                || held.getItem() instanceof KeytoolItem && KeytoolItem.accepts(payment);
        if (!wallet && !ShopScreenHandlerOwner.canUseInTrade(held, payment)) return;

        event.setCanceled(true);
        event.setCancellationResult(InteractionResult.SUCCESS);

        if (wallet) {
            boolean paid = payFromHeld(player, held, shop, shopInv, payment.copy());
            if (paid && !level.isClientSide()) playSound(event, level);
            return;
        }
        if (level.isClientSide()) {
            // canTrade shows its own error message (out of stock / not enough currency) only on the client.
            shopInv.canTrade(player);
            return;
        }

        if (!shop.isShopFunctional() || !shopInv.canTrade(player)) return;
        shopInv.trade(player.getInventory());
        shopInv.setChanged();
        player.containerMenu.broadcastChanges();
        playSound(event, level);
    }

    private static void playSound(PlayerInteractEvent.RightClickBlock event, Level level) {
        level.playSound(null, event.getPos(), SoundEvents.ITEM_PICKUP, SoundSource.PLAYERS, 0.4F, 1.2F);
    }

    /** Shelf shops hold two trades: the one of the shelf that was clicked, same rule as the shop mod's own screen. */
    @Nullable
    private static AbstractShopEntity.InventoryDelegate clickedInventory(PlayerInteractEvent.RightClickBlock event,
                                                                         AbstractShopEntity shop, Player player) {
        BlockState state = shop.getBlockState();
        if (state.getBlock() instanceof ShelfShopBlock) {
            SlabType shelves = state.getValue(ShelfShopBlock.SHELVES_ENABLED);
            double y = event.getHitVec().getLocation().y - event.getPos().getY();
            if (shelves == SlabType.TOP || shelves == SlabType.DOUBLE && y > 0.5) return shop.getOtherInventoryDelegate(player);
        }
        return shop.getInventoryDelegate(player);
    }

    /**
     * One trade paid from the held Wallet or Keytool. The shop mod only looks for the payment in an Inventory, so it is handed the exact
     * price there. On the client this only shows the error message, if there is one.
     */
    private static boolean payFromHeld(Player player, ItemStack wallet, AbstractShopEntity shop,
                                       AbstractShopEntity.InventoryDelegate shopInv, ItemStack price) {
        if (!shop.isShopFunctional()) return false;

        // canTrade checks the player's own inventory: hold the price for the moment, so that only the shop's stock and
        // register can make it fail (it shows its own message for those)
        Inventory inventory = player.getInventory();
        int slot = inventory.selected;
        boolean canTrade;
        inventory.items.set(slot, price.copy());
        try {
            canTrade = shopInv.canTrade(player);
        } finally {
            inventory.items.set(slot, wallet);
        }
        if (!canTrade) return false;

        boolean keytool = wallet.getItem() instanceof KeytoolItem;
        if ((keytool ? KeytoolItem.count(wallet, price) : WalletItem.count(wallet)) < price.getCount()) {
            if (player.level().isClientSide()) {
                player.displayClientMessage(Component.literal(!keytool ? "Not enough Emeralds in your Wallet"
                        : "Not enough " + price.getHoverName().getString() + "s on your Keyring"), true);
            }
            return false;
        }
        if (player.level().isClientSide()) return true;

        if (keytool) KeytoolItem.spend(wallet, price);
        else WalletItem.spend(wallet, price.getCount());
        Inventory till = new Inventory(player); // goes in with the price, comes back with the goods
        till.setItem(0, price.copy());
        shopInv.trade(till);
        shopInv.setChanged();
        for (int i = 0; i < till.getContainerSize(); i++) {
            ItemStack bought = till.removeItemNoUpdate(i);
            if (!bought.isEmpty()) inventory.placeItemBackInInventory(bought);
        }
        player.containerMenu.broadcastChanges();
        return true;
    }
}
