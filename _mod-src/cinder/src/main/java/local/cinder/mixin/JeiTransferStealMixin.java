package local.cinder.mixin;

import local.cinder.StealGuard;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.Slot;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.List;

/** Zones with steal off: JEI's "+" button would hand the old contents of a furnace, brewing stand, ... to the player. */
@Pseudo
@Mixin(targets = "mezz.jei.common.transfer.BasicRecipeTransferHandlerServer")
public abstract class JeiTransferStealMixin {
    @Inject(method = "setItemsWithResult", at = @At("HEAD"), cancellable = true)
    private static void cinder$noStealing(Player player, List<?> operations, List<Slot> craftingSlots, List<Slot> inventorySlots,
                                          boolean maxTransfer, boolean requireCompleteSets, CallbackInfoReturnable<Boolean> cir) {
        if (StealGuard.isMenuLocked(player.containerMenu, player)) cir.setReturnValue(false);
    }
}
