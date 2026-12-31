package local.artificesprintpose;

import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.neoforge.common.NeoForge;

@Mod(value = SprintPoseMod.MOD_ID, dist = Dist.CLIENT)
public class SprintPoseMod {
    public static final String MOD_ID = "artifice_sprint_pose";

    public SprintPoseMod(IEventBus modBus, ModContainer container) {
        container.registerConfig(ModConfig.Type.CLIENT, SprintPoseConfig.SPEC);
        modBus.addListener(SprintPoseConfig::onLoad);
        modBus.addListener(SprintPoseConfig::onReload);
        NeoForge.EVENT_BUS.addListener(SprintPoseState::onClientTick);
        NeoForge.EVENT_BUS.addListener(WeaponLower::onLoggingIn);
        NeoForge.EVENT_BUS.addListener(WeaponLower::onLoggingOut);
        NeoForge.EVENT_BUS.addListener(ModifierTooltipColors::onTooltip);
        NeoForge.EVENT_BUS.addListener(NoGunSwing::onInteractionKey);
        NeoForge.EVENT_BUS.addListener(RaisedGunFov::onFov);
        NeoForge.EVENT_BUS.addListener(InventoryLower::onGuiLayer);
    }
}
