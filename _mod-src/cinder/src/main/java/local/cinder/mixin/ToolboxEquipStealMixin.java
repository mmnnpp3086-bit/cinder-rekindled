package local.cinder.mixin;

import local.cinder.StealGuard;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Zones with steal off: Create's radial toolbox menu can't link a hotbar slot to a toolbox (which would refill it). */
@Pseudo
@Mixin(targets = "com.simibubi.create.content.equipment.toolbox.ToolboxEquipPacket")
public abstract class ToolboxEquipStealMixin {
    @Shadow @Final
    private BlockPos toolboxPos;

    @Inject(method = "handle", at = @At("HEAD"), cancellable = true)
    private void cinder$noStealing(ServerPlayer player, CallbackInfo ci) {
        if (toolboxPos != null && StealGuard.isLocked(player, toolboxPos)) ci.cancel(); // null = unlink, stays allowed
    }
}
