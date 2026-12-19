package local.cinder;

import net.lucab.shops.block.entity.AbstractShopEntity;
import net.lucab.shops.properties.PermissionLevel;
import net.lucab.shops.screen.ShopScreenHandlerOwner;
import net.lucab.shops.screen.ToggleButtonID;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;

/**
 * Spudacious Shops: a customer right-clicking a shop block while holding the shop's payment item
 * in the main hand buys exactly one trade (if they carry enough of it), without opening the GUI.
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

        AbstractShopEntity.InventoryDelegate shopInv = shop.getInventoryDelegate(player);
        ItemStack payment = shopInv.getItem(76);
        ItemStack vending = shopInv.getItem(77);
        if (payment.isEmpty() || vending.isEmpty()) return;
        if (!ShopScreenHandlerOwner.canUseInTrade(held, payment)) return;

        event.setCanceled(true);
        event.setCancellationResult(InteractionResult.SUCCESS);

        if (level.isClientSide()) {
            // canTrade shows its own error message (out of stock / not enough currency) only on the client.
            shopInv.canTrade(player);
            return;
        }

        if (!shop.isShopFunctional() || !shopInv.canTrade(player)) return;
        shopInv.trade(player.getInventory());
        shopInv.setChanged();
        player.containerMenu.broadcastChanges();
        level.playSound(null, event.getPos(), SoundEvents.ITEM_PICKUP, SoundSource.PLAYERS, 0.4F, 1.2F);
    }
}
