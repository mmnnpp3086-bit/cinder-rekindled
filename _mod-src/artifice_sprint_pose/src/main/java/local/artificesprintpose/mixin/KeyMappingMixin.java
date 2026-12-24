package local.artificesprintpose.mixin;

import java.util.List;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import local.artificesprintpose.GunKeyPriority;
import net.minecraft.client.KeyMapping;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Gun keybinds win over other mods' keybinds on the same key while a gun is held (see GunKeyPriority). */
@Mixin(KeyMapping.class)
public abstract class KeyMappingMixin {
    @ModifyExpressionValue(method = "click", at = @At(value = "INVOKE",
            target = "Lnet/neoforged/neoforge/client/settings/KeyMappingLookup;getAll(Lcom/mojang/blaze3d/platform/InputConstants$Key;)Ljava/util/List;"))
    private static List<KeyMapping> artifice_sprint_pose$gunKeyClick(List<KeyMapping> bound) {
        return GunKeyPriority.filterPressed(bound);
    }

    @ModifyExpressionValue(method = "set", at = @At(value = "INVOKE",
            target = "Lnet/neoforged/neoforge/client/settings/KeyMappingLookup;getAll(Lcom/mojang/blaze3d/platform/InputConstants$Key;Z)Ljava/util/List;"))
    private static List<KeyMapping> artifice_sprint_pose$gunKeyDown(List<KeyMapping> bound, @Local(argsOnly = true) boolean down) {
        return down ? GunKeyPriority.filterPressed(bound) : bound; // releasing always reaches every keybind
    }

    /** setAll presses every physically held key again when a screen closes. */
    @WrapOperation(method = "setAll", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/KeyMapping;setDown(Z)V"))
    private static void artifice_sprint_pose$gunKeyHeld(KeyMapping key, boolean down, Operation<Void> original) {
        original.call(key, down && !GunKeyPriority.isSuppressed(key));
    }
}
