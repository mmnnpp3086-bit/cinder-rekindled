package local.qsarmstweaks.client;

import local.qsarmstweaks.QsArmsTweaks;
import local.qsarmstweaks.TwoHanded;
import net.minecraft.client.Minecraft;
import net.minecraft.util.FastColor;
import net.minecraft.world.InteractionHand;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterColorHandlersEvent;
import net.neoforged.neoforge.client.event.RenderHandEvent;

public final class QsArmsTweaksClient {
    private QsArmsTweaksClient() {
    }

    @EventBusSubscriber(modid = QsArmsTweaks.MOD_ID, value = Dist.CLIENT, bus = EventBusSubscriber.Bus.MOD)
    public static final class ModBus {
        @SubscribeEvent
        public static void itemColors(RegisterColorHandlersEvent.Item event) {
            event.register((stack, tint) -> FastColor.ARGB32.opaque(tint == 0 ? QsArmsTweaks.ADMIRAL_BG : QsArmsTweaks.ADMIRAL_SPOTS),
                    QsArmsTweaks.ADMIRAL_DROWNED_SPAWN_EGG.get());
        }

        @SubscribeEvent
        public static void itemDecorations(net.neoforged.neoforge.client.event.RegisterItemDecorationsEvent event) {
            GunAmmoDecorator.register(event);
        }

        @SubscribeEvent
        public static void bakedModels(net.neoforged.neoforge.client.event.ModelEvent.ModifyBakingResult event) {
            GunGuiScale.register(event);
        }
    }

    @EventBusSubscriber(modid = QsArmsTweaks.MOD_ID, value = Dist.CLIENT)
    public static final class GameBus {
        /** First person: don't draw the off-hand item next to / as a two-handed gun. */
        @SubscribeEvent
        public static void onRenderHand(RenderHandEvent event) {
            if (event.getHand() == InteractionHand.OFF_HAND && TwoHanded.hideOffhand(Minecraft.getInstance().player)) {
                event.setCanceled(true);
            }
        }
    }
}
