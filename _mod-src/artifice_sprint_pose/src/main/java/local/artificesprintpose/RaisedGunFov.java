package local.artificesprintpose;

import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.neoforged.neoforge.client.event.ComputeFovModifierEvent;

/** Movement speed changes the vanilla FOV; takes the RaisedGunSlowdown part out so lowering the gun does not zoom. */
final class RaisedGunFov {
    private RaisedGunFov() {}

    static void onFov(ComputeFovModifierEvent event) {
        Player player = event.getPlayer();
        AttributeInstance speed = player.getAttribute(Attributes.MOVEMENT_SPEED);
        float walk = player.getAbilities().getWalkingSpeed();
        if (speed == null || walk == 0f || !speed.hasModifier(RaisedGunSlowdown.ID)) return;
        double slowed = speed.getValue() / walk;
        double full = slowed / (1.0 - RaisedGunSlowdown.PENALTY);
        double change = event.getFovModifier() * ((full + 1.0) / (slowed + 1.0) - 1.0);
        double scale = Minecraft.getInstance().options.fovEffectScale().get();
        event.setNewFovModifier((float) (event.getNewFovModifier() + scale * change));
    }
}
