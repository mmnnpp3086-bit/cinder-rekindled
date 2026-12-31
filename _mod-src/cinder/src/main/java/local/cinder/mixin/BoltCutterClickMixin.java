package local.cinder.mixin;

import local.cinder.BoltCutterItem;
import local.cinder.StealGuard;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ClickType;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** A quick second click arrives as a double click, which collects items. With the Bolt Cutter on a crate it cuts too. */
@Mixin(AbstractContainerMenu.class)
public abstract class BoltCutterClickMixin {
    @Inject(method = "doClick", at = @At("HEAD"), cancellable = true)
    private void cinder$cutTwice(int slotId, int button, ClickType type, Player player, CallbackInfo ci) {
        AbstractContainerMenu menu = (AbstractContainerMenu) (Object) this;
        if (type != ClickType.PICKUP_ALL || slotId < 0 || slotId >= menu.slots.size() || StealGuard.blocksClick(menu, slotId, ClickType.PICKUP, player)) return;
        if (BoltCutterItem.cut(menu.getCarried(), menu.getSlot(slotId), player)) ci.cancel();
    }
}
