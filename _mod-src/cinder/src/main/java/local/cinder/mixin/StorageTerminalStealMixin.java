package local.cinder.mixin;

import local.cinder.StealGuard;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.AbstractContainerMenu;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Zones with steal off: Tom's Storage terminals send their own packet instead of slot clicks.
 * Putting items in (space click, or clicking with something on the cursor) stays possible.
 */
@Pseudo
@Mixin(targets = "com.tom.storagemod.menu.StorageTerminalMenu")
public abstract class StorageTerminalStealMixin {
    @Shadow
    protected Inventory pinv;

    @Inject(method = "onInteract", at = @At("HEAD"), cancellable = true)
    private void cinder$noStealing(@Coerce Object clicked, @Coerce Object action, boolean mod, CallbackInfo ci) {
        AbstractContainerMenu menu = (AbstractContainerMenu) (Object) this;
        boolean puts = switch (((Enum<?>) action).name()) {
            case "SPACE_CLICK" -> true;
            case "PULL_OR_PUSH_STACK", "GET_HALF", "GET_QUARTER" -> !menu.getCarried().isEmpty();
            default -> false;
        };
        if (!puts && StealGuard.isMenuLocked(menu, pinv.player)) ci.cancel();
    }
}
