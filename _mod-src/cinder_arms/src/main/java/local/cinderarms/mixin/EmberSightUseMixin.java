package local.cinderarms.mixin;

import io.redspace.irons_artifice.item.GunItem;
import local.cinderarms.EmberSight;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Ember Sight: Rechtsklick halten zielt, ohne das Fernrohr-Overlay von Iron's. */
@Mixin(GunItem.class)
public abstract class EmberSightUseMixin {
    @Inject(method = "use", at = @At("HEAD"), cancellable = true)
    private void cinder_arms$aim(Level level, Player player, InteractionHand hand, CallbackInfoReturnable<InteractionResultHolder<ItemStack>> cir) {
        ItemStack stack = player.getItemInHand(hand);
        if (hand != InteractionHand.MAIN_HAND || !EmberSight.canAim(stack) || GunItem.isReloading(stack)) return;
        player.playSound(SoundEvents.ARMOR_EQUIP_LEATHER.value(), 0.25F, 1.5F);
        player.startUsingItem(hand);
        cir.setReturnValue(InteractionResultHolder.consume(stack));
    }

    @Inject(method = "getUseDuration", at = @At("HEAD"), cancellable = true)
    private void cinder_arms$aimDuration(ItemStack stack, LivingEntity user, CallbackInfoReturnable<Integer> cir) {
        if (EmberSight.canAim(stack)) cir.setReturnValue(72000);
    }
}
