package local.cinder.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.sugar.Local;
import local.cinder.MedPouchItem;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemCooldowns;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * No Man's Land bandages: the normal 2 s wrap animation stays, but there is no cooldown afterwards
 * (bandageCooldown in nomansland-common.toml is ignored), and the Medicinal Bandage heals 8 HP (4 hearts)
 * instead of the shared config value. The Med Pouch makes the wrapping faster. Common mixin: must be on client and server.
 */
@Pseudo
@Mixin(targets = "com.farcr.nomansland.common.item.BandageItem")
public abstract class BandageItemMixin {
    @Unique private static final float MEDICINAL_HEAL = 8.0f;
    @Unique private static final ResourceLocation MEDICINAL =
            ResourceLocation.fromNamespaceAndPath("nomansland", "medicinal_bandage");

    /** No shared cooldown after use (all four addCooldown calls in finishUsingItem are skipped). */
    @Redirect(method = "finishUsingItem", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/item/ItemCooldowns;addCooldown(Lnet/minecraft/world/item/Item;I)V"),
            require = 1, allow = 8)
    private void cinder$noCooldown(ItemCooldowns cooldowns, Item item, int ticks) {
    }

    /** Also for the Medkit, which extends it. No Man's Land's own animation follows the duration. */
    @ModifyReturnValue(method = "getUseDuration", at = @At("RETURN"))
    private int cinder$medPouch(int ticks, @Local(argsOnly = true) LivingEntity entity) {
        return MedPouchItem.ticks(entity, ticks);
    }

    @ModifyArg(method = "finishUsingItem",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/LivingEntity;heal(F)V"))
    private float cinder$medicinalHeal(float amount, @Local(argsOnly = true) ItemStack stack) {
        return MEDICINAL.equals(BuiltInRegistries.ITEM.getKey(stack.getItem())) ? MEDICINAL_HEAL : amount;
    }
}
