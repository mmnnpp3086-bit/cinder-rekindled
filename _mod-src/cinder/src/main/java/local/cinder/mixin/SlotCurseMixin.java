package local.cinder.mixin;

import local.cinder.TeleportationCurse;
import net.minecraft.world.Container;
import net.minecraft.world.inventory.PlayerEnderChestContainer;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** An ender chest would carry items with the Curse of Teleportation across the map. */
@Mixin(Slot.class)
public abstract class SlotCurseMixin {
    @Shadow @Final public Container container;

    @Inject(method = "mayPlace", at = @At("HEAD"), cancellable = true)
    private void cinder$noCurseInEnderChest(ItemStack stack, CallbackInfoReturnable<Boolean> cir) {
        if (container instanceof PlayerEnderChestContainer && TeleportationCurse.isCursed(stack)) cir.setReturnValue(false);
    }
}
