package local.cinder;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.client.renderer.entity.layers.ItemInHandLayer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import org.joml.Vector3f;

/** Everything of the Commandant and his flare that only exists on clients, besides the model. */
final class CommandantClient {
    private static final DustParticleOptions EMBER = new DustParticleOptions(new Vector3f(1f, 0.28f, 0.16f), 1.6f);

    private CommandantClient() {}

    static void init(IEventBus modBus) {
        modBus.addListener((EntityRenderersEvent.RegisterRenderers e) -> {
            e.registerEntityRenderer(CinderRegistry.COMMANDANT.get(), Renderer::new);
            e.registerEntityRenderer(CinderRegistry.COMMANDANT_FLARE_ENTITY.get(), FlareRenderer::new);
        });
        modBus.addListener((EntityRenderersEvent.RegisterLayerDefinitions e) -> e.registerLayerDefinition(CommandantModel.LAYER, CommandantModel::createLayer));
        NeoForge.EVENT_BUS.addListener((EntityJoinLevelEvent e) -> {
            if (e.getLevel().isClientSide() && e.getEntity() instanceof CommandantFlareEntity flare) {
                Minecraft.getInstance().getSoundManager().queueTickingSound(new FlareSound(flare, CinderRegistry.COMMANDANT_FLARE_RISE.get(), false));
                Minecraft.getInstance().getSoundManager().queueTickingSound(new FlareSound(flare, CinderRegistry.COMMANDANT_FLARE_BURN.get(), true));
            }
        });
    }

    // ---------------------------------------------------------------- mob

    private static final class Renderer extends MobRenderer<CommandantEntity, CommandantModel> {
        private static final ResourceLocation TEXTURE = ResourceLocation.fromNamespaceAndPath(Cinder.MOD_ID, "textures/entity/commandant.png");

        Renderer(EntityRendererProvider.Context context) {
            super(context, new CommandantModel(context.bakeLayer(CommandantModel.LAYER)), 0.5f);
            addLayer(new ItemInHandLayer<>(this, context.getItemInHandRenderer()));
        }

        @Override
        public ResourceLocation getTextureLocation(CommandantEntity entity) {
            return TEXTURE;
        }

        /** Size of the vanilla illagers. */
        @Override
        protected void scale(CommandantEntity entity, PoseStack pose, float partialTick) {
            pose.scale(0.9375f, 0.9375f, 0.9375f);
        }
    }

    // ---------------------------------------------------------------- flare

    /** A trail of smoke on the way up, then thin smoke and embers. */
    static void flareTick(CommandantFlareEntity flare, float age) {
        RandomSource random = flare.level().random;
        double x = flare.getX(), y = flare.getY(), z = flare.getZ();
        if (age < CommandantFlareEntity.RISE_TICKS) {
            int puffs = Mth.clamp((int) ((y - flare.yo) * 1.5), 1, 4);
            for (int i = 0; i < puffs; i++) {
                double back = 1 + (y - flare.yo) * i / puffs;       // never in front of the light
                flare.level().addAlwaysVisibleParticle(ParticleTypes.CAMPFIRE_COSY_SMOKE, true, x + random.nextGaussian() * 0.06, y - back, z + random.nextGaussian() * 0.06,
                        random.nextGaussian() * 0.004, 0.004, random.nextGaussian() * 0.004);
            }
            flare.level().addAlwaysVisibleParticle(ParticleTypes.FIREWORK, true, x, y - 0.3, z, random.nextGaussian() * 0.03, -0.12, random.nextGaussian() * 0.03);
        } else {
            if (flare.tickCount % 4 == 0) flare.level().addAlwaysVisibleParticle(ParticleTypes.CAMPFIRE_COSY_SMOKE, true, x, y + 1.4, z, random.nextGaussian() * 0.004, 0.05, random.nextGaussian() * 0.004);
            if (flare.tickCount % 2 == 0) flare.level().addAlwaysVisibleParticle(EMBER, true, x + random.nextGaussian() * 0.15, y - 0.3, z + random.nextGaussian() * 0.15, 0, -0.1, 0);
        }
    }

    /** 0 to 1: lights up within half a second, flickers and dies down in the last two seconds. */
    private static float brightness(CommandantFlareEntity flare, float partialTick) {
        float age = flare.age(partialTick);
        float flicker = 0.9f + 0.07f * Mth.sin(age * 2.3f) + 0.05f * Mth.sin(age * 3.7f + 1);
        return flicker * Mth.clamp(age / 8, 0.3f, 1) * Mth.clamp((CommandantFlareEntity.LIFE - age) / 40, 0, 1);
    }

    /** A white-hot star in a red glow. The glow gets bigger with the distance, so the signal can be seen from far away. */
    private static final class FlareRenderer extends EntityRenderer<CommandantFlareEntity> {
        private static final ResourceLocation TEXTURE = ResourceLocation.fromNamespaceAndPath(Cinder.MOD_ID, "textures/entity/commandant_flare.png");

        FlareRenderer(EntityRendererProvider.Context context) {
            super(context);
        }

        @Override
        public ResourceLocation getTextureLocation(CommandantFlareEntity flare) {
            return TEXTURE;
        }

        @Override
        public void render(CommandantFlareEntity flare, float yaw, float partialTick, PoseStack pose, MultiBufferSource buffers, int light) {
            float bright = brightness(flare, partialTick), far = (float) Math.sqrt(entityRenderDispatcher.distanceToSqr(flare));
            VertexConsumer buffer = buffers.getBuffer(RenderType.eyes(TEXTURE));
            pose.pushPose();
            pose.translate(0, flare.getBbHeight() / 2, 0);
            pose.mulPose(entityRenderDispatcher.cameraOrientation());
            glow(pose, buffer, 0.5f, 4f + far * 0.07f, 0, bright * 0.75f, bright * 0.13f, bright * 0.07f);
            glow(pose, buffer, 0.5f, 1.7f + far * 0.028f, 0.02f, bright, bright * 0.42f, bright * 0.2f);
            glow(pose, buffer, 0, 0.9f + far * 0.014f, 0.04f, bright, bright * 0.93f, bright * 0.8f);
            pose.popPose();
        }

        private static void glow(PoseStack stack, VertexConsumer buffer, float u, float size, float front, float red, float green, float blue) {
            PoseStack.Pose pose = stack.last();
            for (int i = 0; i < 4; i++) {
                boolean right = i == 1 || i == 2, up = i > 1;
                buffer.addVertex(pose, right ? size : -size, up ? size : -size, front).setColor(red, green, blue, 1).setUv(right ? u + 0.5f : u, up ? 0 : 1)
                        .setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightTexture.FULL_BRIGHT).setNormal(pose, 0, 1, 0);
            }
        }

        @Override
        protected int getBlockLightLevel(CommandantFlareEntity flare, BlockPos pos) {
            return 15;
        }
    }

    /** Follows the flare: the hiss of the way up, or the burning until the end. */
    private static final class FlareSound extends AbstractTickableSoundInstance {
        private final CommandantFlareEntity flare;

        FlareSound(CommandantFlareEntity flare, SoundEvent sound, boolean burning) {
            super(sound, SoundSource.HOSTILE, SoundInstance.createUnseededRandom());
            this.flare = flare;
            looping = burning;
            delay = 0;
            follow();
        }

        /** The hiss belongs to the start, not to a flare that only just came into view. */
        @Override
        public boolean canPlaySound() {
            return looping || flare.age(0) < 20;
        }

        @Override
        public boolean canStartSilent() {
            return true;
        }

        @Override
        public void tick() {
            if (flare.isRemoved() || flare.age(0) >= CommandantFlareEntity.LIFE) stop();
            else follow();
        }

        private void follow() {
            x = flare.getX();
            y = flare.getY();
            z = flare.getZ();
            float age = flare.age(0);
            if (looping) volume = Mth.clamp(age / CommandantFlareEntity.RISE_TICKS, 0, 1) * Mth.clamp((CommandantFlareEntity.LIFE - age) / 40, 0, 1);
        }
    }
}
