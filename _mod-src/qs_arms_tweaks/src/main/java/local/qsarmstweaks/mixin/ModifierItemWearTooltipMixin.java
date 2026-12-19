package local.qsarmstweaks.mixin;

import io.redspace.irons_artifice.data.ComponentType;
import io.redspace.irons_artifice.data.ValueModifier;
import io.redspace.irons_artifice.modifier.ModifierItem;
import io.redspace.irons_artifice.utils.Utils;
import java.util.List;
import local.qsarmstweaks.GunDurability;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Wear modifiers: "+1 Wear" stat line directly under the other modifier stats, formatted like them (red = bad). */
@Mixin(value = ModifierItem.class, remap = false)
public abstract class ModifierItemWearTooltipMixin {
    @Inject(method = "appendHoverText", at = @At("TAIL"))
    private void qs_arms_tweaks$wearLine(ItemStack stack, Item.TooltipContext context, List<Component> tooltip,
                                         TooltipFlag flag, CallbackInfo ci) {
        if (GunDurability.isWearModifier(stack)) {
            tooltip.add(Component.literal(" ").append(Utils.formatValueModifierDescription(
                    new ValueModifier(GunDurability.WEAR_PER_MODIFIER, ValueModifier.Operation.ADD),
                    Component.translatable("tooltip.qs_arms_tweaks.wear"),
                    ComponentType.Sentiment.NEGATIVE)));
        }
    }
}
