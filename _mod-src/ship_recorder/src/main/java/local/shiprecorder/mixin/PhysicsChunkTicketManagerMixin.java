package local.shiprecorder.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import dev.ryanhcode.sable.sublevel.system.ticket.PhysicsChunkTicketManager;
import local.shiprecorder.ShipRecorder;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Sable loads every chunk below a ship that is kept loaded, and generates it on the server thread if it is new. Far out
 * nobody needs these chunks, so a mission ship is left out there.
 */
@Mixin(value = PhysicsChunkTicketManager.class, remap = false)
abstract class PhysicsChunkTicketManagerMixin {
    @WrapOperation(method = "update", at = @At(value = "INVOKE", target = "Ldev/ryanhcode/sable/sublevel/ServerSubLevel;isRemoved()Z"))
    private boolean shiprecorder$skipFarOut(ServerSubLevel ship, Operation<Boolean> original) {
        return original.call(ship) || ShipRecorder.isFarOut(ship);
    }
}
