package local.artificesprintpose;

import io.redspace.irons_artifice.item.GunItem;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.client.event.InputEvent;

/**
 * Right-clicking a block or entity with a gun makes vanilla swing the hand, which flings the whole gun model
 * around in first person (and twists the arm in third person). This suppresses that swing for guns
 * (Iron's guns and every addon gun built on GunItem, e.g. cinder_arms' Clockwork SMG). The interaction itself
 * still happens, only the swing animation is skipped. Iron's already does the same for left-click.
 */
public final class NoGunSwing {
    private NoGunSwing() {}

    public static boolean enabled() {
        return SprintPoseConfig.NO_GUN_SWING.get();
    }

    public static boolean isGun(ItemStack stack) {
        return stack.getItem() instanceof GunItem;
    }

    static void onInteractionKey(InputEvent.InteractionKeyMappingTriggered event) {
        if (!event.isUseItem() || !enabled()) return;
        LocalPlayer player = Minecraft.getInstance().player;
        if (player != null && isGun(player.getItemInHand(event.getHand()))) {
            event.setSwingHand(false);
        }
    }
}
