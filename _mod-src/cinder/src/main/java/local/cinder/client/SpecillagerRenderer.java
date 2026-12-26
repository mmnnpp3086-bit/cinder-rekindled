package local.cinder.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import local.cinder.Cinder;
import local.cinder.SpecillagerEntity;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.ItemInHandRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BannerRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.client.renderer.entity.layers.ItemInHandLayer;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.resources.model.ModelBakery;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.raid.Raid;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BannerPatternLayers;

import java.util.Arrays;
import java.util.stream.Stream;

public class SpecillagerRenderer extends MobRenderer<SpecillagerEntity, SpecillagerModel> {
    /** Dark gray, dark olive and the 16 dyes. */
    private static final ResourceLocation[] SHIRTS = Stream.concat(Stream.of("specillager", "specillager_olive"),
            Arrays.stream(DyeColor.values()).map(dye -> "specillager_" + dye.getName())).map(SpecillagerRenderer::texture).toArray(ResourceLocation[]::new);

    private static ResourceLocation texture(String name) {
        return ResourceLocation.fromNamespaceAndPath(Cinder.MOD_ID, "textures/entity/" + name + ".png");
    }

    public SpecillagerRenderer(EntityRendererProvider.Context context) {
        super(context, new SpecillagerModel(context.bakeLayer(SpecillagerModel.LAYER)), 0.5f);
        addLayer(new Hands(this, context.getItemInHandRenderer()));
        addLayer(new Banner(this, context.bakeLayer(SpecillagerModel.BANNER_LAYER).getChild("flag")));
    }

    /** A random shirt, every one keeps his. */
    @Override
    public ResourceLocation getTextureLocation(SpecillagerEntity entity) {
        return SHIRTS[SpecillagerModel.shirt(entity, SHIRTS.length)];
    }

    /** Size of the vanilla illagers. */
    @Override
    protected void scale(SpecillagerEntity entity, PoseStack pose, float partialTick) {
        pose.scale(0.9375f, 0.9375f, 0.9375f);
    }

    /** Draws the free hand itself: qs_arms_tweaks hides it for everybody with a two-handed gun. */
    private static final class Hands extends ItemInHandLayer<SpecillagerEntity, SpecillagerModel> {
        private final ItemInHandRenderer items;

        Hands(SpecillagerRenderer renderer, ItemInHandRenderer items) {
            super(renderer, items);
            this.items = items;
        }

        @Override
        protected void renderArmWithItem(LivingEntity entity, ItemStack stack,
                                         ItemDisplayContext context, HumanoidArm arm,
                                         PoseStack pose, MultiBufferSource buffers, int light) {
            if (arm == entity.getMainArm()) {
                super.renderArmWithItem(entity, stack, context, arm, pose, buffers, light);
                return;
            }
            if (stack.isEmpty()) return;
            boolean left = arm == HumanoidArm.LEFT;
            pose.pushPose();
            getParentModel().translateToHand(arm, pose);
            pose.mulPose(Axis.XP.rotationDegrees(-90));
            pose.mulPose(Axis.YP.rotationDegrees(180));
            pose.translate((left ? -1 : 1) / 16f, 0.125f, -0.625f);
            items.renderItem(entity, stack, context, left, pose, buffers, light);
            pose.popPose();
        }
    }

    /** Vanilla's own ominous banner, hanging out of the roll under the backpack. */
    private static final class Banner extends RenderLayer<SpecillagerEntity, SpecillagerModel> {
        private static final float SCALE = 0.6f;
        private final ModelPart flag;
        private ClientLevel level;
        private BannerPatternLayers patterns = BannerPatternLayers.EMPTY;

        Banner(SpecillagerRenderer renderer, ModelPart flag) {
            super(renderer);
            this.flag = flag;
        }

        @Override
        public void render(PoseStack pose, MultiBufferSource buffers, int light, SpecillagerEntity entity, float limbSwing, float limbSwingAmount,
                           float partialTick, float age, float headYaw, float headPitch) {
            if (entity.isInvisible()) return;
            if (level != entity.level()) {                       // the patterns belong to the world's registry
                level = (ClientLevel) entity.level();
                patterns = Raid.getLeaderBannerInstance(level.registryAccess().lookupOrThrow(Registries.BANNER_PATTERN))
                        .getOrDefault(DataComponents.BANNER_PATTERNS, BannerPatternLayers.EMPTY);
            }
            pose.pushPose();
            getParentModel().toBanner(pose);
            pose.scale(SCALE, SCALE, SCALE * 0.5f);
            BannerRenderer.renderPatterns(pose, buffers, light, LivingEntityRenderer.getOverlayCoords(entity, 0), flag, ModelBakery.BANNER_BASE, true,
                    DyeColor.WHITE, patterns);
            pose.popPose();
        }
    }
}
