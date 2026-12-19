package local.artificesprintpose.mixin;

import io.redspace.irons_artifice.data.ComponentType;
import io.redspace.irons_artifice.data.ShotComponents;
import io.redspace.irons_artifice.data.ValueModifier;
import io.redspace.irons_artifice.utils.Utils;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Modifier stat lines in Iron's tooltips:
 * - multipliers are shown as the resulting value ("75% Recoil", "150% Bullet Speed"), never as a delta
 * - flat values are shown signed ("+2 Piercing", "-1 Bullet Spread")
 * - green when the change is good for the player, red when it is bad (spread down = green, recoil up = red)
 */
@Mixin(value = Utils.class, remap = false)
public abstract class ValueModifierTooltipMixin {

    @Inject(method = "formatValueModifierDescription(Lio/redspace/irons_artifice/data/ValueModifier;Lio/redspace/irons_artifice/data/ComponentType;)Lnet/minecraft/network/chat/Component;",
            at = @At("HEAD"), cancellable = true)
    private static void artifice_sprint_pose$formatTyped(ValueModifier modifier, ComponentType<?> type,
                                                         CallbackInfoReturnable<Component> cir) {
        cir.setReturnValue(artifice_sprint_pose$format(modifier, Utils.getComponentTranslate(type),
                artifice_sprint_pose$sentiment(type)));
    }

    @Inject(method = "formatValueModifierDescription(Lio/redspace/irons_artifice/data/ValueModifier;Lnet/minecraft/network/chat/Component;Lio/redspace/irons_artifice/data/ComponentType$Sentiment;)Lnet/minecraft/network/chat/Component;",
            at = @At("HEAD"), cancellable = true)
    private static void artifice_sprint_pose$formatNamed(ValueModifier modifier, Component name,
                                                         ComponentType.Sentiment sentiment,
                                                         CallbackInfoReturnable<Component> cir) {
        cir.setReturnValue(artifice_sprint_pose$format(modifier, name, sentiment));
    }

    /** Iron's leaves a few stats NEUTRAL (yellow); give them a direction so they turn green/red too. */
    @Unique
    private static ComponentType.Sentiment artifice_sprint_pose$sentiment(ComponentType<?> type) {
        if (type == ShotComponents.LEECH || type == ShotComponents.SOUL_CHANCE
                || type == ShotComponents.SOUL_DAMAGE || type == ShotComponents.ACCELERATING) {
            return ComponentType.Sentiment.POSITIVE;
        }
        return type.sentiment();
    }

    @Unique
    private static Component artifice_sprint_pose$format(ValueModifier modifier, Component name,
                                                         ComponentType.Sentiment sentiment) {
        double amount = modifier.amount();
        String text;
        if (modifier.operation() == ValueModifier.Operation.ADD) {
            text = (amount < 0 ? "-" : "+") + Utils.DECIMAL_FORMAT.format(Math.abs(amount));
        } else {
            text = Utils.DECIMAL_FORMAT.format(Math.max(0.0, (1.0 + amount) * 100.0)) + "%";
        }

        ChatFormatting color;
        if (amount == 0.0 || sentiment == ComponentType.Sentiment.NEUTRAL) {
            color = ChatFormatting.YELLOW;
        } else {
            boolean better = (amount > 0) == (sentiment == ComponentType.Sentiment.POSITIVE);
            color = better ? ChatFormatting.GREEN : ChatFormatting.RED;
        }
        return Component.literal(text + " ").append(name).withStyle(color);
    }
}
