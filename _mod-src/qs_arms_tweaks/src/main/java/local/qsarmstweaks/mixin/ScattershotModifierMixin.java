package local.qsarmstweaks.mixin;

import io.redspace.irons_artifice.data.ShotComponents;
import io.redspace.irons_artifice.data.ValueModifier;
import io.redspace.irons_artifice.modifier.modifiers.ScattershotModifier;
import java.util.HashMap;
import java.util.Map;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

/**
 * Scattershot: bullet spread +1.5 instead of Iron's +3.0, 75% bullet speed, Iron's +25% damage removed
 * (each bullet deals full damage instead, see ValueStackModifierMixin); +2 projectiles instead of +3.
 * Swaps the value map passed to ValueStackModifier, so apply() and the tooltip both use it. Client + server.
 */
@Mixin(value = ScattershotModifier.class, remap = false)
public abstract class ScattershotModifierMixin {
    @Unique
    private static final double QS_ARMS_TWEAKS$SPREAD = 1.5;
    @Unique
    private static final double QS_ARMS_TWEAKS$PROJECTILES = 2.0;

    @ModifyArg(method = "<init>", at = @At(value = "INVOKE",
            target = "Lio/redspace/irons_artifice/modifier/ValueStackModifier;<init>(Ljava/util/Map;)V"))
    private static Map<Object, Object> qs_arms_tweaks$lowerSpread(Map<Object, Object> original) {
        Map<Object, Object> map = new HashMap<>(original);
        map.put(ShotComponents.PROJECTILE_COUNT, new ValueModifier(QS_ARMS_TWEAKS$PROJECTILES, ValueModifier.Operation.ADD));
        map.put(ShotComponents.SPREAD, new ValueModifier(QS_ARMS_TWEAKS$SPREAD, ValueModifier.Operation.ADD));
        map.remove(ShotComponents.DAMAGE); // full damage per bullet: see ValueStackModifierMixin
        map.put(ShotComponents.BULLET_SPEED, new ValueModifier(-0.25, ValueModifier.Operation.MULTIPLY_TOTAL));
        return Map.copyOf(map);
    }
}
