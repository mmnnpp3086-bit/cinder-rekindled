package local.regennodes;

import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;

@Mod(RegenNodes.MOD_ID)
public class RegenNodes {
    public static final String MOD_ID = "regen_nodes";

    public RegenNodes(IEventBus modBus, ModContainer container) {
        container.registerConfig(ModConfig.Type.COMMON, RegenConfig.SPEC);
        RegenBlocks.register(modBus);
    }
}
