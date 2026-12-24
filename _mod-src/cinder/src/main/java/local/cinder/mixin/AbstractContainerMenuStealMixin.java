package local.cinder.mixin;

import local.cinder.StealGuard;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ClickType;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Zones with steal off: ignores clicks that would take items out of a container. Runs on both sides, so the client
 * doesn't predict them; if it does anyway, the server's change broadcast right after the click corrects it.
 */
@Mixin(AbstractContainerMenu.class)
public abstract class AbstractContainerMenuStealMixin {
    @Inject(method = "clicked", at = @At("HEAD"), cancellable = true)
    private void cinder$noStealing(int slotId, int button, ClickType type, Player player, CallbackInfo ci) {
        if (StealGuard.blocksClick((AbstractContainerMenu) (Object) this, slotId, type, player)) ci.cancel();
    }
}
