package local.artificesprintpose.mixin;

import java.util.function.Consumer;

import io.redspace.irons_artifice.data.ShotComponentMap;
import io.redspace.irons_artifice.data.ShotComponents;
import io.redspace.irons_artifice.data.ValueModifier;
import io.redspace.irons_artifice.modifier.modifiers.SuppressorAttachmentModifier;
import io.redspace.irons_artifice.utils.Utils;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Suppressor: additionally -25% bullet speed, on every gun that can mount it. Runs on client and server. */
@Mixin(value = SuppressorAttachmentModifier.class, remap = false)
public abstract class SuppressorAttachmentModifierMixin {
    @Unique
    private static final ValueModifier artifice_sprint_pose$SPEED =
            new ValueModifier(-0.25, ValueModifier.Operation.MULTIPLY_TOTAL);

    @Inject(method = "apply", at = @At("TAIL"))
    private void artifice_sprint_pose$slowerBullet(ShotComponentMap components, CallbackInfo ci) {
        components.modifyValue(ShotComponents.BULLET_SPEED, artifice_sprint_pose$SPEED);
    }

    @Inject(method = "getDescriptionText", at = @At("TAIL"))
    private void artifice_sprint_pose$speedTooltip(Consumer<Component> out, CallbackInfo ci) {
        out.accept(Utils.formatValueModifierDescription(artifice_sprint_pose$SPEED, ShotComponents.BULLET_SPEED));
    }
}
