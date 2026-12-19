package local.qsarmstweaks.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import io.redspace.irons_artifice.item.GunItem;
import io.redspace.irons_artifice.item.GunplayManager;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Clockwork-Waffen machen nach jedem N-ten Schuss des Magazins eine kurze Zusatzpause:
 * Clockwork Rifle alle 2 Schuss, Clockwork SMG alle 4 Schuss, jeweils +2 Ticks (100 ms).
 * Gezählt wird über das Magazin (Schuss Nr. = Kapazität - Rest nach dem Schuss), nicht pro Feuerstoß.
 * Läuft in tryFire auf Client und Server gleich, weil beide den Magazinstand vor dem Schuss sehen.
 */
@Mixin(value = GunplayManager.class, remap = false)
public abstract class ClockworkPauseMixin {
    @Unique
    private static final int qs_arms_tweaks$PAUSE_TICKS = 2;

    @WrapOperation(
            method = "tryFire",
            at = @At(value = "INVOKE",
                    target = "Lio/redspace/irons_artifice/item/GunplayManager;beginFireDelay(Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/world/item/ItemStack;IF)V"))
    private static void qs_arms_tweaks$clockworkPause(LivingEntity shooter, ItemStack stack, int ticks, float pitch,
                                                      Operation<Void> original, LivingEntity s2, Vec3 direction) {
        int every = qs_arms_tweaks$pauseEvery(stack);
        if (every > 0 && stack.getItem() instanceof GunItem gun) {
            int capacity = gun.getGun().magazineCapacity();
            int remainingAfterShot = GunItem.getMagazine(stack).count() - 1;
            int shotNumber = capacity - remainingAfterShot;
            if (remainingAfterShot > 0 && shotNumber > 0 && shotNumber % every == 0) {
                ticks += qs_arms_tweaks$PAUSE_TICKS;
            }
        }
        original.call(shooter, stack, ticks, pitch);
    }

    @Unique
    private static int qs_arms_tweaks$pauseEvery(ItemStack stack) {
        ResourceLocation id = BuiltInRegistries.ITEM.getKey(stack.getItem());
        String s = id.toString();
        if (s.equals("irons_artifice:clockwork_rifle")) return 2;
        if (s.equals("cinder_arms:clockwork_smg")) return 4;
        return 0;
    }
}
