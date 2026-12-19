package local.qsarmstweaks.mixin;

import io.redspace.irons_artifice.data.ShotComponentMap;
import io.redspace.irons_artifice.data.ShotComponents;
import io.redspace.irons_artifice.data.Value;
import io.redspace.irons_artifice.data.ValueModifier;
import io.redspace.irons_artifice.modifier.ValueStackModifier;
import io.redspace.irons_artifice.modifier.modifiers.ScattershotModifier;
import java.util.function.Consumer;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Scattershot: every bullet deals the damage a single bullet of that gun would deal.
 * Iron's Bullet.resolveDamage divides DAMAGE by PROJECTILE_COUNT, so when Scattershot raises the count
 * (e.g. 1 -> 4) DAMAGE is multiplied by the same ratio. Guns that already fire several pellets keep their
 * per-pellet damage. Client + server (tooltip and real damage stay in sync).
 */
@Mixin(value = ValueStackModifier.class, remap = false)
public abstract class ValueStackModifierMixin {
    @Unique
    private static final ThreadLocal<Double> QS_ARMS_TWEAKS$COUNT_BEFORE = new ThreadLocal<>();

    @Inject(method = "apply", at = @At("HEAD"))
    private void qs_arms_tweaks$countBefore(ShotComponentMap components, CallbackInfo ci) {
        if ((Object) this instanceof ScattershotModifier) {
            QS_ARMS_TWEAKS$COUNT_BEFORE.set(qs_arms_tweaks$count(components));
        }
    }

    @Inject(method = "apply", at = @At("TAIL"))
    private void qs_arms_tweaks$fullDamagePerBullet(ShotComponentMap components, CallbackInfo ci) {
        if (!((Object) this instanceof ScattershotModifier)) {
            return;
        }
        Double before = QS_ARMS_TWEAKS$COUNT_BEFORE.get();
        QS_ARMS_TWEAKS$COUNT_BEFORE.remove();
        if (before == null) {
            return;
        }
        double ratio = qs_arms_tweaks$count(components) / Math.max(1.0, before);
        if (ratio > 1.0) {
            components.modifyValue(ShotComponents.DAMAGE,
                    new ValueModifier(ratio - 1.0, ValueModifier.Operation.MULTIPLY_TOTAL));
        }
    }

    @Inject(method = "getDescriptionText", at = @At("TAIL"))
    private void qs_arms_tweaks$fullDamageTooltip(Consumer<Component> builder, CallbackInfo ci) {
        if ((Object) this instanceof ScattershotModifier) {
            builder.accept(Component.translatable("tooltip.qs_arms_tweaks.scattershot_full_damage")
                    .withStyle(ChatFormatting.GREEN));
        }
    }

    @Unique
    private static double qs_arms_tweaks$count(ShotComponentMap components) {
        Value value = components.getOrDefault(ShotComponents.PROJECTILE_COUNT);
        return value == null ? 1.0 : Math.max(1.0, Math.round(value.compute()));
    }
}
