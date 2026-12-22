package local.artificesprintpose;

import io.redspace.irons_artifice.item.GunItem;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

/**
 * Holding a gun that is not lowered makes the player 10 % slower.
 * Lowered = the gun is really down: lowered with the key (LoweredSync) or by sprinting. While reloading the gun is up.
 * Runs on the server only, the attribute modifier is synced to the client by the game
 * (same approach as Cinder's SprintMomentum, which adds its bonus on top while sprinting).
 */
public final class RaisedGunSlowdown {
    static final ResourceLocation ID = ResourceLocation.fromNamespaceAndPath(SprintPoseMod.MOD_ID, "raised_gun");
    static final double PENALTY = 0.10;

    private static final AttributeModifier MODIFIER =
            new AttributeModifier(ID, -PENALTY, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);

    private RaisedGunSlowdown() {}

    static void onPlayerTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        AttributeInstance speed = player.getAttribute(Attributes.MOVEMENT_SPEED);
        if (speed == null) return;
        boolean slow = isGunRaised(player);
        if (slow == speed.hasModifier(ID)) return;
        if (slow) speed.addTransientModifier(MODIFIER);
        else speed.removeModifier(ID);
    }

    private static boolean isGunRaised(ServerPlayer player) {
        ItemStack main = player.getMainHandItem(), off = player.getOffhandItem();
        boolean mainGun = main.getItem() instanceof GunItem, offGun = off.getItem() instanceof GunItem;
        if ((!mainGun && !offGun) || player.isSpectator()) return false;
        if ((mainGun && GunItem.isReloading(main)) || (offGun && GunItem.isReloading(off))) return true;
        return !player.isSprinting() && !LoweredSync.isLoweredOnServer(player);
    }
}
