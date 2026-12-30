package local.cinderradio;

import com.codinglitch.simpleradio.platform.NeoForgeCompatPlatform;
import com.codinglitch.simpleradio.radio.RadioManager;
import local.cinder.HeadsetItem;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.function.Predicate;

/** The headset on a helmet counts as worn: Simple Radio finds it and keeps its connection alive. */
@Mixin(NeoForgeCompatPlatform.class)
public class PlatformMixin {
    @Inject(method = "getAccessory", at = @At("RETURN"), cancellable = true)
    private void cinder$headset(Player player, Predicate<ItemStack> filter, CallbackInfoReturnable<ItemStack> cir) {
        if (!cir.getReturnValue().isEmpty()) return;
        ItemStack headset = HeadsetItem.worn(player, filter);
        if (!headset.isEmpty()) cir.setReturnValue(headset);
    }

    @Inject(method = "verifyEntityCollection", at = @At("RETURN"), cancellable = true)
    private void cinder$keep(Entity entity, Predicate<ItemStack> filter, CallbackInfoReturnable<RadioManager.CollectionResult> cir) {
        if (cir.getReturnValue() == RadioManager.CollectionResult.PASS && entity instanceof Player player && !HeadsetItem.worn(player, filter).isEmpty()) {
            cir.setReturnValue(RadioManager.CollectionResult.IGNORE);
        }
    }
}
