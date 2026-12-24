package local.cinder.mixin;

import local.cinder.StealGuard;
import net.minecraft.network.protocol.game.ServerboundContainerButtonClickPacket;
import net.minecraft.network.protocol.game.ServerboundPlaceRecipePacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.inventory.LecternMenu;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Zones with steal off: the recipe book (hands a furnace's old input back to the player) and the lectern's
 * "Take Book" button. Injected after the thread check at the start of both methods.
 */
@Mixin(ServerGamePacketListenerImpl.class)
public abstract class ServerGamePacketListenerStealMixin {
    @Shadow
    public ServerPlayer player;

    @Inject(method = "handlePlaceRecipe", cancellable = true,
            at = @At(value = "INVOKE", target = "Lnet/minecraft/server/level/ServerPlayer;resetLastActionTime()V"))
    private void cinder$noStealingByRecipeBook(ServerboundPlaceRecipePacket packet, CallbackInfo ci) {
        if (StealGuard.isMenuLocked(player.containerMenu, player)) ci.cancel();
    }

    @Inject(method = "handleContainerButtonClick", cancellable = true,
            at = @At(value = "INVOKE", target = "Lnet/minecraft/server/level/ServerPlayer;resetLastActionTime()V"))
    private void cinder$noBookStealing(ServerboundContainerButtonClickPacket packet, CallbackInfo ci) {
        if (packet.buttonId() == LecternMenu.BUTTON_TAKE_BOOK && player.containerMenu instanceof LecternMenu
                && StealGuard.isMenuLocked(player.containerMenu, player)) {
            ci.cancel();
        }
    }
}
