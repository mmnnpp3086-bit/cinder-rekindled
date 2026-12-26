package local.cinder.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import local.cinder.Cinder;
import local.cinder.CinderRegistry;
import local.cinder.TallboyCarrierEntity;
import local.cinder.TallboyEntity;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.client.renderer.entity.layers.ItemInHandLayer;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;

public class TallboyRenderer extends MobRenderer<TallboyEntity, TallboyModel> {
    private static final ResourceLocation TEXTURE = texture("tallboy"), GLOW = texture("tallboy_glow"), BEAM = texture("tallboy_beam");

    private static ResourceLocation texture(String name) {
        return ResourceLocation.fromNamespaceAndPath(Cinder.MOD_ID, "textures/entity/" + name + ".png");
    }

    public TallboyRenderer(EntityRendererProvider.Context context) {
        super(context, new TallboyModel(context.bakeLayer(TallboyModel.LAYER)), 0.8f);
        addLayer(new ItemInHandLayer<>(this, context.getItemInHandRenderer()));
        addLayer(new Lights(this));
        addLayer(new Cargo(this, context.getItemRenderer()));
    }

    @Override
    public ResourceLocation getTextureLocation(TallboyEntity entity) {
        return TEXTURE;
    }

    /** The crate below the Tallboy Carrier: the item's own model. Gone once he is dead, then it lies on the ground. */
    private static final class Cargo extends RenderLayer<TallboyEntity, TallboyModel> {
        private static final float SCALE = 0.83f;
        private final ItemRenderer items;
        private ItemStack crate = ItemStack.EMPTY;

        Cargo(TallboyRenderer renderer, ItemRenderer items) {
            super(renderer);
            this.items = items;
        }

        @Override
        public void render(PoseStack pose, MultiBufferSource buffers, int light, TallboyEntity entity, float limbSwing, float limbSwingAmount,
                           float partialTick, float age, float headYaw, float headPitch) {
            if (!(entity instanceof TallboyCarrierEntity) || entity.isInvisible() || entity.isDeadOrDying()) return;
            if (crate.isEmpty()) crate = new ItemStack(CinderRegistry.LOCKED_WEAPON_CRATE.get());
            pose.pushPose();
            getParentModel().toCargo(pose);
            pose.scale(SCALE, SCALE, SCALE);
            items.renderStatic(crate, ItemDisplayContext.NONE, light, OverlayTexture.NO_OVERLAY, pose, buffers, entity.level(), entity.getId());
            pose.popPose();
        }
    }

    /** Eyes of the mask and the search light with its beam. */
    private static final class Lights extends RenderLayer<TallboyEntity, TallboyModel> {
        private static final float LENGTH = 88, START = 1.4f, END = 12;

        Lights(TallboyRenderer renderer) {
            super(renderer);
        }

        @Override
        public void render(PoseStack pose, MultiBufferSource buffers, int light, TallboyEntity entity, float limbSwing, float limbSwingAmount,
                           float partialTick, float age, float headYaw, float headPitch) {
            if (entity.isInvisible() || entity.deathTime > 0) return;
            getParentModel().renderLights(pose, buffers.getBuffer(RenderType.eyes(GLOW)));
            float alpha = 0.08f + 0.27f * TallboyClient.state(entity).dark;
            pose.pushPose();
            getParentModel().toLamp(pose);
            pose.scale(1 / 16f, 1 / 16f, 1 / 16f);
            VertexConsumer buffer = buffers.getBuffer(RenderType.entityTranslucentEmissive(BEAM));
            for (int i = 0; i < 3; i++) {                        // three crossed sheets, fading out in the texture
                pose.pushPose();
                pose.mulPose(com.mojang.math.Axis.ZP.rotationDegrees(i * 60));
                PoseStack.Pose last = pose.last();
                vertex(buffer, last, -START, -3.4f, 0, 0, alpha);
                vertex(buffer, last, START, -3.4f, 1, 0, alpha);
                vertex(buffer, last, END, -LENGTH, 1, 1, alpha);
                vertex(buffer, last, -END, -LENGTH, 0, 1, alpha);
                pose.popPose();
            }
            pose.popPose();
        }

        private static void vertex(VertexConsumer buffer, PoseStack.Pose pose, float x, float z, float u, float v, float alpha) {
            buffer.addVertex(pose, x, 0, z).setColor(1f, 0.86f, 0.55f, alpha).setUv(u, v).setOverlay(OverlayTexture.NO_OVERLAY)
                    .setLight(LightTexture.FULL_BRIGHT).setNormal(pose, 0, -1, 0);
        }
    }
}
