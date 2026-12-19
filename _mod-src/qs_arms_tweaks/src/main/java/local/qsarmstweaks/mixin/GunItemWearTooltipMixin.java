package local.qsarmstweaks.mixin;

import io.redspace.irons_artifice.item.GunItem;
import java.util.List;
import local.qsarmstweaks.GunDurability;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Guns with durability: "N Wear" stat line in Iron's stat block (after Ammo Capacity, before the modifier-slot line),
 * same style as Damage/Reload/etc. Value green at 1, red when modifiers raise it.
 */
@Mixin(value = GunItem.class, remap = false)
public abstract class GunItemWearTooltipMixin {
    @Unique
    private static final String QS_ARMS_TWEAKS$SLOT_LINE_KEY = "irons_artifice.tooltip.modifier_count";

    @Inject(method = "appendHoverText", at = @At("TAIL"))
    private void qs_arms_tweaks$wearStat(ItemStack stack, Item.TooltipContext context, List<Component> tooltip,
                                         TooltipFlag flag, CallbackInfo ci) {
        if (!GunDurability.hasDurability(stack)) {
            return;
        }
        int wear = GunDurability.wearPerShot(stack);
        Component value = Component.literal(String.valueOf(wear))
                .withStyle(wear > 1 ? ChatFormatting.RED : ChatFormatting.GREEN);
        Component line = Component.literal(" ")
                .append(Component.translatable("tooltip.qs_arms_tweaks.wear_stat", value))
                .withStyle(wear > 1 ? ChatFormatting.RED : ChatFormatting.DARK_GREEN);

        int index = tooltip.size();
        for (int i = 0; i < tooltip.size(); i++) {
            if (tooltip.get(i).getContents() instanceof TranslatableContents t
                    && QS_ARMS_TWEAKS$SLOT_LINE_KEY.equals(t.getKey())) {
                index = i;
                break;
            }
        }
        tooltip.add(index, line);
    }
}
