package local.cinderarms;

import io.redspace.irons_artifice.gun.GunProfile;
import io.redspace.irons_artifice.item.GunItem;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import software.bernie.geckolib.animation.AnimatableManager;
import software.bernie.geckolib.animation.AnimationController;
import software.bernie.geckolib.animation.RawAnimation;

/** Avtomat: eine Nachlade-Animation pro Patronenzahl (AvtomatReload), Salve im Tooltip. */
public final class AvtomatItem extends GunItem {
    public AvtomatItem(Properties properties, GunProfile profile) {
        super(properties, profile);
    }

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
        super.registerControllers(controllers);
        for (AnimationController<?> controller : controllers.controllers()) {
            if (!TRIGGERED_ANIMATION_CONTROLLER.equals(controller.getName())) continue;
            for (int n = 1; n <= CinderGuns.AVTOMAT_MAGAZINE; n++) {
                String name = AvtomatReload.animation(n);
                controller.triggerableAnim(name, RawAnimation.begin().thenPlay(name));
            }
        }
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        int before = tooltip.size();
        super.appendHoverText(stack, context, tooltip, flag);
        // unter die erste Zeile (Schaden)
        tooltip.add(Math.min(before + 1, tooltip.size()), Component.literal(" ").append(Component.translatable("tooltip.cinder_arms.burst",
                Component.literal(String.valueOf(AvtomatBurst.SHOTS)).withStyle(ChatFormatting.GREEN))).withStyle(ChatFormatting.DARK_GREEN));
    }
}
