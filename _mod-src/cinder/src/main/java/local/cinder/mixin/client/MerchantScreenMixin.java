package local.cinder.mixin.client;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.MerchantScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.MerchantMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.trading.MerchantOffer;
import net.minecraft.world.item.trading.MerchantOffers;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * The Slithering Trader's list changes while its screen is open. Vanilla expects it to only grow: it would crash once the
 * selected trade is beyond the end. Keeps the same trade selected wherever it moves, or selects none.
 */
@Mixin(MerchantScreen.class)
public abstract class MerchantScreenMixin extends AbstractContainerScreen<MerchantMenu> {
    @Shadow private int shopItem;
    @Shadow int scrollOff;
    @Unique private MerchantOffers cinder$shown;

    private MerchantScreenMixin(MerchantMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
    }

    @Inject(method = "render", at = @At("HEAD"))
    private void cinder$followOffers(GuiGraphics graphics, int mouseX, int mouseY, float partialTick, CallbackInfo ci) {
        MerchantOffers offers = this.menu.getOffers();
        MerchantOffers before = this.cinder$shown;
        this.cinder$shown = offers;
        if (before != null && before != offers) {
            // the first one also stands for "none selected" and stays the first
            MerchantOffer selected = this.shopItem > 0 && this.shopItem < before.size() ? before.get(this.shopItem) : null;
            int index = 0;
            if (selected != null) {
                if (this.shopItem < offers.size() && cinder$same(selected, offers.get(this.shopItem))) {
                    index = this.shopItem;
                } else {
                    while (index < offers.size() && !cinder$same(selected, offers.get(index))) index++;
                    if (index == offers.size()) index = 0;
                }
            }
            this.shopItem = index;
            this.menu.setSelectionHint(index);
        }
        this.shopItem = Mth.clamp(this.shopItem, 0, Math.max(0, offers.size() - 1));
        this.scrollOff = Mth.clamp(this.scrollOff, 0, Math.max(0, offers.size() - 7));
        if (offers.isEmpty()) {
            // vanilla only updates its trade buttons while there are trades
            for (GuiEventListener child : this.children()) {
                if (child instanceof Button button && button.getClass().getEnclosingClass() == MerchantScreen.class) button.visible = false;
            }
        }
    }

    @Unique
    private static boolean cinder$same(MerchantOffer a, MerchantOffer b) {
        return ItemStack.matches(a.getBaseCostA(), b.getBaseCostA()) && ItemStack.matches(a.getCostB(), b.getCostB())
                && ItemStack.matches(a.getResult(), b.getResult());
    }
}
