package local.shiprecorder.client;

import local.shiprecorder.ShipRecorder;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;

@EventBusSubscriber(modid = ShipRecorder.ID, bus = EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
final class ShipRecorderClient {
    @SubscribeEvent
    static void renderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerBlockEntityRenderer(ShipRecorder.RAPPEL_WINCH_ENTITY.get(), context -> new RappelWinchRenderer());
    }

    private ShipRecorderClient() {
    }
}
