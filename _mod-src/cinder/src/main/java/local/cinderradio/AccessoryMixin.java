package local.cinderradio;

import com.codinglitch.simpleradio.compat.AccessoryCompat;
import com.codinglitch.simpleradio.core.registry.items.TransceiverItem;
import local.cinder.HeadsetItem;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Simple Radio's talk key on the headset of a helmet, on both sides. A radio in an accessory slot goes first, as without us. */
@Mixin(AccessoryCompat.class)
public class AccessoryMixin {
    @Inject(method = "setHandheld", at = @At("HEAD"), cancellable = true)
    private static void cinder$headset(Player player, boolean state, CallbackInfo ci) {
        if (AccessoryCompat.getAccessory(player, s -> s.getItem() instanceof TransceiverItem && !(s.getItem() instanceof HeadsetItem)).isEmpty()
                && HeadsetItem.talk(player, state)) ci.cancel();
    }
}
