package local.cinder.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import local.cinder.Cinder;
import local.cinder.CinderRegistry;
import local.cinder.SlitheringTraderEntity;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import org.joml.Matrix3f;
import org.joml.Quaternionf;

public class SlitheringTraderRenderer extends MobRenderer<SlitheringTraderEntity, SlitheringTraderModel> {
    private static final ResourceLocation TEXTURE =
            ResourceLocation.fromNamespaceAndPath(Cinder.MOD_ID, "textures/entity/slithering_trader.png");

    public SlitheringTraderRenderer(EntityRendererProvider.Context context) {
        super(context, new SlitheringTraderModel(context.bakeLayer(SlitheringTraderModel.LAYER)), 0.9f);
        addLayer(new Cargo(this, context.getItemRenderer()));
    }

    @Override
    public ResourceLocation getTextureLocation(SlitheringTraderEntity entity) {
        return TEXTURE;
    }

    /** Weapon Crate and Ranger on the right side of the shell, both are the items' own models. Same numbers as tools/model.py. */
    private static final class Cargo extends RenderLayer<SlitheringTraderEntity, SlitheringTraderModel> {
        /** Lid to the outside, hinges down. */
        private static final Quaternionf CRATE = new Quaternionf().setFromNormalized(new Matrix3f(0, 0, -1, -1, 0, 0, 0, 1, 0));
        private static final float CRATE_SCALE = 0.72f, RANGER_SCALE = 0.6f;
        private final ItemRenderer items;
        private ItemStack crate = ItemStack.EMPTY, ranger = ItemStack.EMPTY;

        Cargo(SlitheringTraderRenderer renderer, ItemRenderer items) {
            super(renderer);
            this.items = items;
        }

        @Override
        public void render(PoseStack pose, MultiBufferSource buffers, int light, SlitheringTraderEntity entity, float limbSwing,
                           float limbSwingAmount, float partialTick, float age, float headYaw, float headPitch) {
            if (entity.isInvisible()) return;
            if (crate.isEmpty()) {
                crate = new ItemStack(CinderRegistry.WEAPON_CRATE.get());
                ranger = new ItemStack(BuiltInRegistries.ITEM.get(ResourceLocation.fromNamespaceAndPath("cinder_arms", "ranger_73")));
            }
            pose.pushPose();
            getParentModel().toShell(pose);
            pose.pushPose();
            pose.translate(-8.4f / 16, -7.2f / 16, 1f / 16);
            pose.mulPose(CRATE);
            pose.scale(CRATE_SCALE, CRATE_SCALE, CRATE_SCALE);
            pose.translate(0, 0.5f, 0);
            draw(crate, pose, buffers, light, entity);
            pose.popPose();
            pose.translate(-11.0f / 16, -16.6f / 16, 1f / 16);
            pose.mulPose(Axis.XP.rotation(-0.12f));
            pose.scale(RANGER_SCALE, RANGER_SCALE, RANGER_SCALE);
            pose.translate(0, 0, 10f / 16);
            pose.mulPose(Axis.ZP.rotationDegrees(180));
            draw(ranger, pose, buffers, light, entity);
            pose.popPose();
        }

        private void draw(ItemStack stack, PoseStack pose, MultiBufferSource buffers, int light, SlitheringTraderEntity entity) {
            items.renderStatic(stack, ItemDisplayContext.NONE, light, OverlayTexture.NO_OVERLAY, pose, buffers, entity.level(), entity.getId());
        }
    }
}
