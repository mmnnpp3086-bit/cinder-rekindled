package local.cinder;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.ItemInHandRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;

import java.util.Arrays;

/** Everything of the Musketeer that only exists on clients, besides the model. */
final class MusketeerClient {
    private MusketeerClient() {}

    static void init(IEventBus modBus) {
        modBus.addListener((EntityRenderersEvent.RegisterRenderers e) -> e.registerEntityRenderer(CinderRegistry.MUSKETEER.get(), Renderer::new));
        modBus.addListener((EntityRenderersEvent.RegisterLayerDefinitions e) -> e.registerLayerDefinition(MusketeerModel.LAYER, MusketeerModel::createLayer));
    }

    private static final class Renderer extends MobRenderer<MusketeerEntity, MusketeerModel> {
        /** The shirts of the Specillager. */
        private static final ResourceLocation[] SHIRTS = Arrays.stream(new String[] {"", "_olive", "_white", "_light_gray", "_gray", "_black", "_brown", "_red",
                        "_orange", "_yellow", "_lime", "_green", "_cyan", "_light_blue", "_blue", "_purple", "_magenta", "_pink"})
                .map(name -> ResourceLocation.fromNamespaceAndPath(Cinder.MOD_ID, "textures/entity/musketeer" + name + ".png")).toArray(ResourceLocation[]::new);

        Renderer(EntityRendererProvider.Context context) {
            super(context, new MusketeerModel(context.bakeLayer(MusketeerModel.LAYER)), 0.5f);
            addLayer(new Weapons(this, context.getItemInHandRenderer()));
        }

        /** A random shirt, every one keeps his. */
        @Override
        public ResourceLocation getTextureLocation(MusketeerEntity entity) {
            return SHIRTS[Math.floorMod(entity.getUUID().hashCode(), SHIRTS.length)];
        }

        /** Size of the vanilla illagers. */
        @Override
        protected void scale(MusketeerEntity entity, PoseStack pose, float partialTick) {
            pose.scale(0.9375f, 0.9375f, 0.9375f);
        }
    }

    /** Musket where the pose wants it, whichever hand holds it, and the sword in his hand or on his hip. */
    private static final class Weapons extends RenderLayer<MusketeerEntity, MusketeerModel> {
        private static final ItemStack SWORD = new ItemStack(Items.IRON_SWORD);
        private final ItemInHandRenderer items;

        Weapons(Renderer renderer, ItemInHandRenderer items) {
            super(renderer);
            this.items = items;
        }

        @Override
        public void render(PoseStack pose, MultiBufferSource buffers, int light, MusketeerEntity entity, float limbSwing, float limbSwingAmount,
                           float partialTick, float age, float headYaw, float headPitch) {
            if (entity.isInvisible()) return;
            ItemStack main = entity.getMainHandItem();
            boolean drawn = main.is(Items.IRON_SWORD);
            ItemStack gun = drawn ? entity.getOffhandItem() : main;
            if (!gun.isEmpty()) {
                pose.pushPose();
                getParentModel().translateToGun(pose);
                items.renderItem(entity, gun, ItemDisplayContext.THIRD_PERSON_RIGHT_HAND, false, pose, buffers, light);
                pose.popPose();
            }
            pose.pushPose();
            if (drawn) {
                getParentModel().translateToHand(HumanoidArm.RIGHT, pose);
                pose.mulPose(Axis.XP.rotationDegrees(-90));
                pose.mulPose(Axis.YP.rotationDegrees(180));
                pose.translate(1 / 16f, 0.125f, -0.625f);
                items.renderItem(entity, main, ItemDisplayContext.THIRD_PERSON_RIGHT_HAND, false, pose, buffers, light);
            } else {
                getParentModel().translateToSheath(pose);
                items.renderItem(entity, SWORD, ItemDisplayContext.NONE, false, pose, buffers, light);
            }
            pose.popPose();
        }
    }
}
