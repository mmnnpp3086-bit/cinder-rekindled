package local.chunkchallenge;

import local.chunkchallenge.client.TimerHud;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

/**
 * Chunk Challenge: /start starts a timer (HUD above the hotbar). From then on every player is
 * locked into the chunk he stands in by a per-player world border; every chunk entered for the
 * first time is turned into one random whitelisted block (obsidian is never replaced) and gets
 * one random glowing mob.
 */
@Mod(ChunkChallenge.MOD_ID)
public class ChunkChallenge {
    public static final String MOD_ID = "chunk_challenge";

    public ChunkChallenge(IEventBus modBus, Dist dist) {
        modBus.addListener(ChunkChallenge::registerPayloads);
        Challenge.register(NeoForge.EVENT_BUS);
        if (dist.isClient()) {
            TimerHud.init(modBus);
        }
    }

    private static void registerPayloads(RegisterPayloadHandlersEvent event) {
        event.registrar("1").optional()
                .playToClient(TimerPayload.TYPE, TimerPayload.CODEC, TimerPayload::handle);
    }
}
