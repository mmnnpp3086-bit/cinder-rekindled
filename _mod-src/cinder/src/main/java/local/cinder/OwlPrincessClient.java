package local.cinder;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.client.renderer.entity.layers.ItemInHandLayer;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;

/** Renderer of the Owl Princess, which the Doppler borrows as well. */
final class OwlPrincessClient {
    private OwlPrincessClient() {}

    static void init(IEventBus modBus) {
        modBus.addListener((EntityRenderersEvent.RegisterRenderers e) -> e.registerEntityRenderer(CinderRegistry.OWL_PRINCESS.get(), Renderer::new));
    }

    private static final class Renderer extends MobRenderer<OwlPrincessEntity, OwlPrincessModel> {
        private static final ResourceLocation TEXTURE = ResourceLocation.fromNamespaceAndPath(Cinder.MOD_ID, "textures/entity/owl_princess.png");

        Renderer(EntityRendererProvider.Context context) {
            super(context, new OwlPrincessModel(), 0.5f);
            addLayer(new ItemInHandLayer<>(this, context.getItemInHandRenderer()));
        }

        @Override
        public ResourceLocation getTextureLocation(OwlPrincessEntity entity) {
            return TEXTURE;
        }

        /** Size of players and villagers. */
        @Override
        protected void scale(OwlPrincessEntity entity, PoseStack pose, float partialTick) {
            pose.scale(0.9375f, 0.9375f, 0.9375f);
        }
    }
}
