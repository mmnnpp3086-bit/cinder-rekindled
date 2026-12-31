package local.cinder;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.network.chat.Component;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipComponent;
import net.neoforged.neoforge.client.event.GatherSkippedAttributeTooltipsEvent;
import net.neoforged.neoforge.client.event.RegisterClientTooltipComponentFactoriesEvent;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.resources.PlayerSkin;
import net.minecraft.world.entity.player.PlayerModelPart;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleProvider;
import net.minecraft.client.particle.ParticleRenderType;
import net.minecraft.client.particle.SpriteSet;
import net.minecraft.client.particle.TextureSheetParticle;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.client.renderer.item.ItemProperties;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.PlayerSkin;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.event.entity.player.ItemTooltipEvent;
import net.minecraft.world.item.Items;
import net.minecraft.world.entity.EquipmentSlotGroup;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModList;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.ModelEvent;
import net.neoforged.neoforge.client.event.RegisterParticleProvidersEvent;
import net.neoforged.neoforge.client.extensions.common.IClientItemExtensions;
import net.neoforged.neoforge.client.extensions.common.RegisterClientExtensionsEvent;
import net.neoforged.neoforge.client.model.data.ModelData;
import net.neoforged.neoforge.common.NeoForge;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import strm.emfcompat.core.PoseManager;
import strm.emfcompat.core.PoseSnapshot;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Supplier;

/**
 * Looks of the modular armor: the helmet with its modules, the carrier on the chest, the belt, the sparks, and the animation of
 * the {@link ArmorPlateItem} in first and third person. The left hand always wipes and welds, the right one
 * brings the plates.
 */
public final class ArmorClient {
    private ArmorClient() {}

    private static final List<ModelResourceLocation> ALL = new ArrayList<>();

    static ModelResourceLocation part(String name) {
        return standalone("item/armor/part/" + name);
    }

    static ModelResourceLocation standalone(String path) {
        ModelResourceLocation id = ModelResourceLocation.standalone(ArmorItems.id(path));
        ALL.add(id);
        return id;
    }

    private static final ModelResourceLocation SHELL = part("shell"), MASK = part("brass_mask"), HELMET_PLATE = part("helmet_plate"), IRON_HELMET_PLATE = part("iron_helmet_plate"), PANO = part("pano"), PHONES = part("headset"), POUCH = part("battery_pouch"), RADIO = part("radio_headset"), RADIO_POUCH = part("radio_pouch"),
            BASE = part("carrier_base"), LEG_BRASS_LEFT = part("brass_leg_plate_left"), LEG_BRASS_RIGHT = part("brass_leg_plate_right"), LEG_IRON_LEFT = part("iron_leg_plate_left"), LEG_IRON_RIGHT = part("iron_leg_plate_right"), BRASS_LEFT = part("brass_pauldron_left"), BRASS_RIGHT = part("brass_pauldron_right"), IRON_LEFT = part("iron_pauldron_left"), IRON_RIGHT = part("iron_pauldron_right"), RIG = part("leather_rig"), POUCHES = part("carrier_pouches"), BELT = part("belt"), CHORUS_HOLDER = part("chorus_fruit_holder"), CHORUS_FRUIT = part("chorus_fruit"), TANK = part("welding_tank"), MAG_POUCH = part("mag_pouch"), MED_POUCH = part("med_pouch"), MED_BAG = part("med_bag"), CROWBAR = part("crowbar"), BELT_LOOP = part("belt_loop"),
            FLAME = part("welder_flame"), SPARK = part("welder_spark"), SEAM = part("welder_seam"), WELDER = ModelResourceLocation.standalone(ArmorItems.id("item/plate_welder")), PLATE = ModelResourceLocation.standalone(ArmorItems.id("item/armor_plate"));
    private static final List<ModelResourceLocation> CARDS = ArmorItems.CARD_NAMES.stream().map(n -> part("playcard_" + n)).toList();

    static void init(IEventBus modBus) {
        BackpackLayer.init();
        ShirtClient.init();
        modBus.addListener((ModelEvent.RegisterAdditional e) -> {
            ALL.forEach(e::register);
            e.register(PLATE);
            e.register(WELDER);
        });
        modBus.addListener((RegisterClientExtensionsEvent e) -> {
            e.registerItem(renderer(Helmet::new), ArmorItems.BUMP_HELMET.get());
            if (ArmorItems.RADIO_HEADSET != null) e.registerItem(renderer(Radio::new), ArmorItems.RADIO_HEADSET.get());
        });
        modBus.addListener((FMLClientSetupEvent e) -> e.enqueueWork(() -> {
            for (ChestRigItem rig : List.of(ArmorItems.IRON_CARRIER.get(), ArmorItems.LEATHER_RIG.get())) ItemProperties.register(rig, ArmorItems.id("pouches"),
                    (stack, level, entity, seed) -> ChestRigItem.front(stack).is(ArmorItems.CARRIER_POUCHES.get()) ? 1 : 0);
            ItemProperties.register(ArmorItems.CHORUS_HOLDER.get(), ArmorItems.id("fruit"), (stack, level, entity, seed) -> ChorusHolderItem.isFull(stack) ? 1 : 0);
        }));
        modBus.addListener((EntityRenderersEvent.AddLayers e) -> {
            for (PlayerSkin.Model skin : e.getSkins()) {
                if (e.getSkin(skin) instanceof PlayerRenderer renderer) {
                    renderer.addLayer(new Carrier<>(renderer));
                    renderer.addLayer(new BackpackLayer(renderer));
                }
            }
            // armor stands, and mobs built like players
            for (EntityType<?> type : e.getEntityTypes()) {
                if (e.getRenderer(type) instanceof LivingEntityRenderer<?, ?> renderer && renderer.getModel() instanceof HumanoidModel<?>) body(renderer);
            }
        });
        modBus.addListener((RegisterParticleProvidersEvent e) -> e.registerSpriteSet(ArmorItems.SPARK.get(), SparkProvider::new));
        modBus.addListener((RegisterClientTooltipComponentFactoriesEvent e) -> e.register(ModulesTooltip.class, Rows::new));
        // the bonus of an attachment is already below its name
        NeoForge.EVENT_BUS.addListener((GatherSkippedAttributeTooltipsEvent e) -> {
            for (EquipmentSlotGroup slot : List.of(EquipmentSlotGroup.CHEST, EquipmentSlotGroup.LEGS)) {
                e.skipId(Attachments.reloadId(slot));
                e.skipId(Attachments.moveId(slot));
            }
        });
        // the other attachments say it themselves, this one is from vanilla (what a totem does is known)
        NeoForge.EVENT_BUS.addListener((ItemTooltipEvent e) -> {
            if (e.getItemStack().is(Items.RABBIT_FOOT)) e.getToolTip().add(Math.min(1, e.getToolTip().size()), ModulesTooltip.MOVES);
        });
        NeoForge.EVENT_BUS.addListener((ClientTickEvent.Post e) -> tick());
    }

    private static IClientItemExtensions renderer(Supplier<BlockEntityWithoutLevelRenderer> create) {
        return new IClientItemExtensions() {
            private BlockEntityWithoutLevelRenderer renderer;

            @Override
            public BlockEntityWithoutLevelRenderer getCustomRenderer() {
                return renderer == null ? renderer = create.get() : renderer;
            }
        };
    }

    @SuppressWarnings("unchecked")
    private static <T extends LivingEntity> void body(LivingEntityRenderer<?, ?> renderer) {
        var body = (LivingEntityRenderer<T, HumanoidModel<T>>) renderer;
        body.addLayer(new Carrier<>(body));
    }

    static void model(PoseStack pose, MultiBufferSource buffers, int light, int overlay, ModelResourceLocation id) {
        model(pose, buffers, light, overlay, Minecraft.getInstance().getModelManager().getModel(id), ItemStack.EMPTY, 1);
    }

    private static final RandomSource RANDOM = RandomSource.create();

    /** Fades instead of cutting out. */
    private static void model(PoseStack pose, MultiBufferSource buffers, int light, int overlay, ModelResourceLocation id, float alpha) {
        model(pose, buffers, light, overlay, Minecraft.getInstance().getModelManager().getModel(id), ItemStack.EMPTY, alpha);
    }

    /** The item is asked for the colour of tinted faces, which every flat item has. With an empty one Sodium takes what other mods have registered for air. */
    private static void model(PoseStack pose, MultiBufferSource buffers, int light, int overlay, BakedModel baked, ItemStack item, float alpha) {
        if (alpha > .99F) Minecraft.getInstance().getItemRenderer().renderModelLists(baked, item, light, overlay, pose, buffers.getBuffer(Sheets.cutoutBlockSheet()));
        else if (alpha > .01F) quads(pose, buffers.getBuffer(Sheets.translucentCullBlockSheet()), light, overlay, baked, 0xFFFFFF, alpha);
    }

    /** For gray models that take a colour. */
    static void tinted(PoseStack pose, MultiBufferSource buffers, int light, int overlay, ModelResourceLocation id, int color) {
        quads(pose, buffers.getBuffer(Sheets.cutoutBlockSheet()), light, overlay, Minecraft.getInstance().getModelManager().getModel(id), color, 1);
    }

    private static void quads(PoseStack pose, VertexConsumer to, int light, int overlay, BakedModel baked, int color, float alpha) {
        float red = (color >> 16 & 255) / 255F, green = (color >> 8 & 255) / 255F, blue = (color & 255) / 255F;
        for (int side = 0; side <= 6; side++) {
            RANDOM.setSeed(42);
            for (BakedQuad quad : baked.getQuads(null, side == 6 ? null : Direction.values()[side], RANDOM, ModelData.EMPTY, null)) {
                to.putBulkData(pose.last(), quad, red, green, blue, alpha, light, overlay, true);
            }
        }
    }

    // ---------------------------------------------------------------- tooltip

    /** One row for each attachment: its icon, with the charge as the usual bar, and its name. */
    private record Rows(ModulesTooltip tooltip) implements ClientTooltipComponent {
        private static final int TEXT = 20;

        private static int row(ItemStack module) {
            return ModulesTooltip.effect(module) == null ? 18 : 21;
        }

        @Override
        public int getHeight() {
            int height = 1;
            for (ItemStack module : tooltip.modules()) height += row(module);
            return height;
        }

        @Override
        public int getWidth(Font font) {
            int width = 0;
            for (ItemStack module : tooltip.modules()) {
                Component effect = ModulesTooltip.effect(module);
                width = Math.max(width, TEXT + Math.max(font.width(module.getHoverName()), effect == null ? 0 : font.width(effect)));
            }
            return width;
        }

        @Override
        public void renderText(Font font, int x, int y, Matrix4f matrix, MultiBufferSource.BufferSource buffers) {
            for (ItemStack module : tooltip.modules()) {
                Component effect = ModulesTooltip.effect(module);
                if (effect != null) font.drawInBatch(effect, x + TEXT, y + 10, 0xFFFFFFFF, true, matrix, buffers, Font.DisplayMode.NORMAL, 0, LightTexture.FULL_BRIGHT);
                font.drawInBatch(module.getHoverName(), x + TEXT, effect == null ? y + 4 : y, 0xFFFFFFFF, true, matrix, buffers, Font.DisplayMode.NORMAL, 0, LightTexture.FULL_BRIGHT);
                y += row(module);
            }
        }

        @Override
        public void renderImage(Font font, int x, int y, GuiGraphics graphics) {
            for (ItemStack module : tooltip.modules()) {
                int at = y + (row(module) - 18) / 2;
                graphics.renderItem(module, x, at);
                graphics.renderItemDecorations(font, module, x, at);
                y += row(module);
            }
        }
    }

    // ---------------------------------------------------------------- helmet

    /** Everywhere, vanilla draws it on heads as an item. All parts are modelled where they sit on the head. */
    private static final class Helmet extends BlockEntityWithoutLevelRenderer {
        /** left side of the shell, from the front to the back: height, depth and tilt of the cards */
        private static final float[][] FAN = {{0, -2.6F, 11}, {.45F, .1F, -3}, {.1F, 2.7F, -13}};

        Helmet() {
            super(Minecraft.getInstance().getBlockEntityRenderDispatcher(), Minecraft.getInstance().getEntityModels());
        }

        @Override
        public void renderByItem(ItemStack stack, ItemDisplayContext context, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
            model(pose, buffers, light, overlay, SHELL);
            int card = 0;
            for (ItemStack module : ModularItem.peek(stack)) {
                if (module.getItem() instanceof PanoGlassesItem) {
                    pose.pushPose();
                    // folded up while they are off
                    if (!module.has(ArmorItems.NIGHT_VISION.get())) pose.rotateAround(Axis.XP.rotationDegrees(82), .5F, 10.5F / 16, 2.8F / 16);
                    model(pose, buffers, light, overlay, PANO);
                    pose.popPose();
                } else if (module.is(ArmorItems.BRASS_MASK.get())) {
                    pose.pushPose();
                    // turns on the bolts at the temples
                    if (!BumpHelmetItem.isDown(module)) pose.rotateAround(Axis.XP.rotationDegrees(78), .5F, 10.55F / 16, 6.2F / 16);
                    model(pose, buffers, light, overlay, MASK);
                    pose.popPose();
                } else if (module.is(ArmorItems.HELMET_PLATE_ITEM.get())) {
                    model(pose, buffers, light, overlay, HELMET_PLATE);
                } else if (module.is(ArmorItems.IRON_HELMET_PLATE.get())) {
                    model(pose, buffers, light, overlay, IRON_HELMET_PLATE);
                } else if (module.getItem() instanceof BatteryPouchItem) {
                    model(pose, buffers, light, overlay, POUCH);
                } else if (module.is(ArmorItems.CARD) && card < FAN.length) {
                    for (int i = 0; i < CARDS.size(); i++) {
                        if (!module.is(ArmorItems.CARDS.get(i).get())) continue;
                        float[] at = FAN[card];
                        pose.pushPose();
                        // his left is -x in the model; the card itself is centred on its lower end
                        pose.translate((8 - 4.76F - (card == 1 ? .07F : 0) - 8) / 16, (4 + 5.9F + at[0] - 8) / 16, at[1] / 16);
                        pose.rotateAround(Axis.XP.rotationDegrees(at[2]), .5F, .5F, .5F);
                        model(pose, buffers, light, overlay, CARDS.get(i));
                        pose.popPose();
                    }
                    card++;
                } else if (module.is(ArmorItems.HELMET_HEADSET)) {
                    model(pose, buffers, light, overlay, PHONES);
                }
            }
        }
    }

    /** The headset that is worn alone, with its pouch on the strap at the neck. */
    private static final class Radio extends BlockEntityWithoutLevelRenderer {
        Radio() {
            super(Minecraft.getInstance().getBlockEntityRenderDispatcher(), Minecraft.getInstance().getEntityModels());
        }

        @Override
        public void renderByItem(ItemStack stack, ItemDisplayContext context, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
            model(pose, buffers, light, overlay, RADIO);
            for (ItemStack module : ModularItem.peek(stack)) {
                if (module.getItem() instanceof BatteryPouchItem) model(pose, buffers, light, overlay, RADIO_POUCH);
            }
        }
    }

    // ---------------------------------------------------------------- time line of the plate, in ticks

    private static final int WIPE = ArmorPlateItem.WIPE, INSERT = ArmorPlateItem.INSERT, CLOSE = ArmorPlateItem.CLOSE,
            OUT = ArmorPlateItem.OUT, WELD = ArmorPlateItem.WELD, DONE = ArmorPlateItem.DONE;
    /** within putting one on: the plate is at the chest, the welder is lit, the plate starts to fade */
    private static final float SEATED = 16, LIT = WELD + 8, FADE = DONE - 10;

    private static final class Run {
        ArmorPlateItem.Plan plan;
        /** ticks of use, at most the end of the plan */
        float time;
        /** ticks since the use ended, or -1 */
        float tail = -1;
        int heard = -1;
        /** goes on right after another one, the attachments are still away */
        boolean wiped;
        int slot;
    }

    private static final Map<Integer, Run> RUNS = new HashMap<>();

    private static boolean using(Player player) {
        return player.isUsingItem() && player.getUseItem().getItem() instanceof ArmorPlateItem;
    }

    private static void tick() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) {
            RUNS.clear();
            return;
        }
        if (mc.isPaused()) return;
        FLYING.removeIf(Flying::gone);
        RUNS.keySet().removeIf(id -> !(mc.level.getEntity(id) instanceof Player player) || !player.isAlive());
        for (AbstractClientPlayer player : mc.level.players()) {
            Run run = RUNS.get(player.getId());
            if (using(player)) {
                if (run == null || run.tail >= 0) {
                    boolean wiped = run != null && run.tail < 4 && run.time >= WIPE;
                    RUNS.put(player.getId(), run = new Run());
                    run.wiped = wiped;
                    if (wiped) run.heard = 2;
                    run.plan = ArmorPlateItem.plan(player);
                    run.slot = player.getInventory().selected;
                }
                run.time = run.plan.at(run.plan.ticks() - player.getUseItemRemainingTicks());
            } else if (run != null) {
                // the two sides are a few ticks apart at most
                if (run.tail < 0 && run.time > run.plan.end() - 4 * run.plan.speed()) run.time = run.plan.end();
                if (++run.tail == 4 && run.time > 2) sound(player, ArmorItems.CLOSE.get());
                boolean putAway = player == mc.player && (run.slot != player.getInventory().selected || player.isUsingItem());
                if (run.tail >= CLOSE || run.time < 2 || putAway) {
                    RUNS.remove(player.getId());
                    if (player == mc.player) mc.gameRenderer.itemInHandRenderer.itemUsed(net.minecraft.world.InteractionHand.MAIN_HAND);
                }
                continue;
            } else {
                continue;
            }
            for (int t = run.heard + 1; t <= run.time; t++) {
                int within = t % INSERT;
                if (t == 2) sound(player, ArmorItems.OPEN.get());
                if (t >= run.plan.end()) continue;
                if (within == (int) SEATED - 1) sound(player, ArmorItems.PLATE_IN.get());
                if (within == (int) LIT) mc.getSoundManager().play(new WeldSound(player, run));
            }
            run.heard = (int) run.time;
            Now now = new Now(run, 0);
            if (!now.welding()) continue;
            if (player != mc.player || !mc.options.getCameraType().isFirstPerson()) sparks(mc.level, player);
            else for (int i = 0; i < 2; i++) FLYING.add(new Flying(seam(now.seam()).add(0, 0, -.3F)));
        }
    }

    private static void sound(Player player, SoundEvent sound) {
        player.level().playLocalSound(player.getX(), player.getEyeY() - .4, player.getZ(), sound, SoundSource.PLAYERS, .8F, .96F + player.getRandom().nextFloat() * .08F, false);
    }

    /** From the chest of someone else who welds. */
    private static void sparks(ClientLevel level, Player player) {
        float yaw = player.yBodyRot * Mth.DEG_TO_RAD, fx = -Mth.sin(yaw), fz = Mth.cos(yaw);
        for (int i = 0; i < 2; i++) {
            double side = (player.getRandom().nextFloat() - .5) * .3;
            level.addParticle(ArmorItems.SPARK.get(), player.getX() + fx * .32 - fz * side, player.getY() + (player.isCrouching() ? .85 : 1.05) + player.getRandom().nextFloat() * .25, player.getZ() + fz * .32 + fx * side,
                    fx * .1 + (player.getRandom().nextFloat() - .5) * .22, player.getRandom().nextFloat() * .16, fz * .1 + (player.getRandom().nextFloat() - .5) * .22);
        }
    }

    /** As long as the arc burns, ends with it. */
    private static final class WeldSound extends AbstractTickableSoundInstance {
        private final Player player;
        private final Run run;
        private final int until;

        WeldSound(Player player, Run run) {
            super(ArmorItems.WELD.get(), SoundSource.PLAYERS, player.getRandom());
            this.player = player;
            this.run = run;
            until = (int) run.time / INSERT * INSERT + DONE;
            volume = .7F;
            pitch = .97F + player.getRandom().nextFloat() * .06F;
            // with a tank the arc burns shorter
            pitch *= Math.min(run.plan.speed(), 1.2F);
            follow();
        }

        private void follow() {
            x = player.getX();
            y = player.getEyeY() - .4;
            z = player.getZ();
        }

        @Override
        public void tick() {
            follow();
            if (player.isRemoved() || run.tail >= 0 && run.time < until - 2 || RUNS.get(player.getId()) != run || run.plan.speed() > 1 && run.time >= until) {
                volume -= .25F;
                if (volume <= 0) stop();
            }
        }
    }

    /** The animation of a player at this moment, or null. */
    private static final class Now {
        final Run run;
        final float t, tail;
        /** within the current plate, or -1 */
        final float insert;
        /** what is left of the attachments: 0 wiped away .. 1 there */
        final float attached;

        Now(Run run, float partial) {
            this.run = run;
            boolean ended = run.tail >= 0;
            t = ended ? run.time : Math.min(run.time + partial * run.plan.speed(), run.plan.end());
            tail = ended ? run.tail + partial : -1;
            int done = Math.min((int) (t / INSERT), run.plan.count());
            insert = done >= run.plan.count() ? -1 : t - done * INSERT;
            attached = Math.max(run.wiped ? 0 : 1 - ramp(t, 5, WIPE), ended ? ramp(tail, 5, 9) : 0);
        }

        /** whether it is not the first one, so the welder is already in the hand */
        boolean next() {
            return t >= INSERT;
        }

        boolean welding() {
            return tail < 0 && insert >= LIT && insert < DONE - 2;
        }

        /** 0 .. 1 */
        float welder() {
            float shrink = tail < 0 ? 1 : 1 - ramp(tail, 0, 4);
            return shrink * (insert < 0 ? t >= run.plan.end() ? 1 : 0 : next() ? 1 : ramp(insert, WELD - 2, LIT));
        }

        /** how far the flame is around the plate, 0 .. 1 */
        float seam() {
            return Mth.clamp((insert - LIT) / (DONE - 2 - LIT), 0, 1);
        }

        float plateSize() {
            float gone = tail < 0 ? 1 : 1 - ramp(tail, 0, 5);
            return gone * (insert < 0 ? 0 : ramp(insert, 0, OUT));
        }

        float plateAlpha() {
            return insert < 0 ? 0 : 1 - ramp(insert, FADE, DONE - 1);
        }

        /** 0 in the hand at the hip .. 1 at the chest */
        float seated() {
            return ramp(insert, OUT, SEATED);
        }
    }

    private static Now now(LivingEntity entity, float partial) {
        Run run = entity instanceof Player ? RUNS.get(entity.getId()) : null;
        return run == null || run.tail >= CLOSE ? null : new Now(run, partial);
    }

    // ---------------------------------------------------------------- key frames

    private static float ramp(float t, float from, float to) {
        float x = Mth.clamp((t - from) / (to - from), 0, 1);
        return x * x * (3 - 2 * x);
    }

    /** keys: {time, values...}, eased between them */
    private static float[] keys(float t, float[]... keys) {
        int i = 0;
        while (i < keys.length - 2 && t > keys[i + 1][0]) i++;
        float[] a = keys[i], b = keys[i + 1], out = new float[a.length - 1];
        float f = ramp(t, a[0], b[0]);
        for (int k = 0; k < out.length; k++) out[k] = Mth.lerp(f, a[k + 1], b[k + 1]);
        return out;
    }

    private static float[] key(float time, float... values) {
        float[] key = new float[values.length + 1];
        key[0] = time;
        System.arraycopy(values, 0, key, 1, values.length);
        return key;
    }

    // ---------------------------------------------------------------- carrier, in the space of its models

    /** the plate on the front of the carrier, and its outer face; model pixels */
    private static final float PLATE_Y = 9, PLATE_Z = 4.2F, FACE_Z = 4.0F;

    /** Where the flame is, model pixels: once around the plate, trembling a little. */
    private static Vector3f seam(float way) {
        float w = Mth.clamp(way, 0, 1) * 4, f = w - (int) w;
        float x = 2.7F, y = 3.1F;
        Vector3f at = switch ((int) w) {
            case 0 -> new Vector3f(Mth.lerp(f, -x, x), y, 0);
            case 1 -> new Vector3f(x, Mth.lerp(f, y, -y), 0);
            case 2 -> new Vector3f(Mth.lerp(f, x, -x), -y, 0);
            default -> new Vector3f(-x, w >= 4 ? y : Mth.lerp(f, -y, y), 0);
        };
        return at.add(8 + .22F * Mth.sin(way * 97), PLATE_Y + .22F * Mth.sin(way * 131), FACE_Z);
    }

    /** The short glowing seam behind the flame, in the space of the carrier. */
    private static void glow(PoseStack pose, MultiBufferSource buffers, int overlay, Now now) {
        if (!now.welding()) return;
        for (int i = 0; i < 7; i++) {
            float way = now.seam() - i * .012F;
            if (way < 0) break;
            dot(pose, buffers, overlay, i < 2 ? SPARK : SEAM, seam(way), .34F * (1 - i / 9F));
        }
    }

    private static void dot(PoseStack pose, MultiBufferSource buffers, int overlay, ModelResourceLocation id, Vector3f at, float size) {
        pose.pushPose();
        pose.translate(at.x / 16, at.y / 16, at.z / 16);
        pose.scale(size, size, size);
        pose.translate(-.5F, -.5F, -.5F);
        model(pose, buffers, LightTexture.FULL_BRIGHT, overlay, id);
        pose.popPose();
    }

    /** grip and flame of the welder in its model */
    private static final Vector3f GRIP = new Vector3f(8, 5.5F, 8).div(16), TIP = new Vector3f(8, 21.9F, 3.6F).div(16);

    /** Held at its bottle, with the nozzle at the tip. Returns the grip. into: the direction into what it welds. */
    private static Vector3f welder(PoseStack pose, MultiBufferSource buffers, int light, int overlay, Vector3f tip, Vector3f from, Vector3f into, float scale, Now now) {
        Vector3f axis = new Vector3f(TIP).sub(GRIP), dir = new Vector3f(tip).sub(from).normalize();
        Vector3f grip = new Vector3f(dir).mul(-axis.length() * scale).add(tip);
        float size = scale * now.welder();
        if (size < .01F) return grip;
        pose.pushPose();
        pose.translate(grip.x, grip.y, grip.z);
        pose.mulPose(frame(dir, into).mul(frame(axis.normalize(), new Vector3f(0, 0, -1)).transpose()).getNormalizedRotation(new Quaternionf()));
        pose.scale(size, size, size);
        pose.translate(-GRIP.x, -GRIP.y, -GRIP.z);
        model(pose, buffers, light, overlay, WELDER);
        if (now.welding()) {
            float flicker = .8F + .3F * Mth.sin(now.t * 5.1F) * Mth.sin(now.t * 3.3F);
            pose.translate(TIP.x, TIP.y, TIP.z);
            pose.scale(flicker, flicker, flicker);
            pose.translate(-TIP.x, -TIP.y, -TIP.z);
            model(pose, buffers, LightTexture.FULL_BRIGHT, overlay, FLAME);
        }
        pose.popPose();
        return grip;
    }

    private static Matrix3f frame(Vector3f along, Vector3f side) {
        Vector3f b = new Vector3f(along).mul(-along.dot(side)).add(side).normalize();
        return new Matrix3f(along, b, new Vector3f(along).cross(b));
    }

    /** At the sides things hang lower, below the hand, on a loop around the belt. */
    private static void side(PoseStack pose, MultiBufferSource buffers, int light, int overlay, ItemStack module, int left) {
        pose.pushPose();
        moveTo(pose, 4.65F * left, SIDE_Y, 0, 90 * left);
        model(pose, buffers, light, overlay, BELT_LOOP);
        pose.popPose();
        hang(pose, buffers, light, overlay, module, 1, 4.65F * left, SIDE_Y, 0, 90 * left);
    }

    private static final float SIDE_Y = 11.1F;

    /** the straps of the rig are closer to the body than the plate, model pixels */
    private static final float RIG_IN = .5F;

    private static void attachments(PoseStack pose, MultiBufferSource buffers, int light, int overlay, ItemStack carrier, Now now) {
        float alpha = now == null ? 1 : now.attached;
        for (ItemStack module : ModularItem.peek(carrier)) {
            if (module.is(ArmorItems.CARRIER_POUCHES.get())) {
                pose.pushPose();
                if (!(carrier.getItem() instanceof IronCarrierItem)) pose.translate(0, 0, RIG_IN / 16);
                model(pose, buffers, light, overlay, POUCHES, alpha);
                pose.popPose();
            }
            // on the buckles, in front of the arm
            else if (module.is(ArmorItems.CARRIER_LEFT)) hang(pose, buffers, light, overlay, module, alpha, 4.45F, 6.1F, -3.3F, 90);
        }
    }

    private static final ResourceLocation PATCH = ArmorItems.id("item/armor/name_patch");
    /** the flat name patch on the upper step of the front plate, below the buckles, model pixels: middle, size, depth */
    private static final float PATCH_X = 8, PATCH_Y = 11.38F, PATCH_W = 5.5F, PATCH_H = 1.3F, PATCH_Z = 4.75F, RIG_PATCH_Z = 5.2F;
    /** blocks; further away only the colour is drawn, which is a single quad */
    private static final double NAME_DISTANCE = 12;

    /** The colour of his team, white without a team. */
    static int teamColor(Player player) {
        CinderTeam team = CinderTeam.of(player);
        if (team != null) return team.dyeColor().getTextureDiffuseColor() & 0xFFFFFF;
        return player.getTeam() != null && player.getTeam().getColor().getColor() != null ? player.getTeam().getColor().getColor() : 0xFFFFFF;
    }

    /** The name of the player on a patch in the colour of his team, facing -z around the middle of x. Height of its middle, size and depth in model pixels. */
    static void patch(PoseStack pose, MultiBufferSource buffers, int light, int overlay, Player player, float alpha, float middle, float w, float h, float z) {
        if (alpha < .01F) return;
        int color = teamColor(player);
        TextureAtlasSprite sprite = Minecraft.getInstance().getTextureAtlas(InventoryMenu.BLOCK_ATLAS).apply(PATCH);
        VertexConsumer to = buffers.getBuffer(alpha > .99F ? Sheets.cutoutBlockSheet() : Sheets.translucentCullBlockSheet());
        for (int i = 0; i < 4; i++) {
            int x = i >= 2 ? 1 : 0, y = i == 1 || i == 2 ? 1 : 0;
            to.addVertex(pose.last(), (PATCH_X + (x - .5F) * w) / 16, (middle + (y - .5F) * h) / 16, z / 16)
                    .setColor((int) (Math.min(1, alpha) * 255) << 24 | color).setUv(sprite.getU((1 - x) * 22 / 32F), sprite.getV((1 - y) * 6 / 16F)).setOverlay(overlay).setLight(light).setNormal(pose.last(), 0, 0, -1);
        }
        if (alpha < .99F) return;

        if (Minecraft.getInstance().getEntityRenderDispatcher().distanceToSqr(player) > NAME_DISTANCE * NAME_DISTANCE) return;
        Font font = Minecraft.getInstance().font;
        String name = player.getGameProfile().getName();
        int width = Math.max(1, font.width(name) - 1);
        float scale = Math.min((w - .6F) / width, (h - .4F) / 7) / 16;
        boolean white = color == 0xFFFFFF;
        pose.pushPose();
        pose.translate(PATCH_X / 16, middle / 16, (z - .03F) / 16);
        pose.scale(-scale, -scale, scale);
        font.drawInBatch(name, -width / 2F, -3.5F, white ? 0xFF1E1A1A : 0xFFF4F0E6, false, pose.last().pose(), buffers, Font.DisplayMode.POLYGON_OFFSET, 0, light);
        pose.popPose();
    }

    /** One plate around the origin; its face is towards -z. */
    private static void plate(PoseStack pose, MultiBufferSource buffers, int light, int overlay, float size, float alpha) {
        if (size < .01F) return;
        pose.scale(.5F * size, .5F * size, .3F * size);
        pose.translate(-.5F, -8.5F / 16, -7.65F / 16);
        model(pose, buffers, light, overlay, PLATE, alpha);
    }

    private static final class Carrier<T extends LivingEntity, M extends HumanoidModel<T>> extends RenderLayer<T, M> {
        Carrier(RenderLayerParent<T, M> parent) {
            super(parent);
        }

        @Override
        public void render(PoseStack pose, MultiBufferSource buffers, int light, T entity, float limbSwing, float limbSwingAmount, float partial, float age, float headYaw, float headPitch) {
            boolean carrier = !ChestRigItem.on(entity).isEmpty(), belt = !BeltItem.worn(entity).isEmpty(), shirt = !ShirtItem.on(entity).isEmpty();
            if (entity.isInvisible() || !carrier && !belt && !shirt) return;
            int overlay = LivingEntityRenderer.getOverlayCoords(entity, 0);
            pose.pushPose();
            if (entity.isBaby()) {
                pose.scale(.5F, .5F, .5F);
                pose.translate(0, 1.5F, 0);
            }
            if (shirt) ShirtClient.render(getParentModel(), pose, buffers, light, overlay, entity);
            if (belt) belt(getParentModel(), pose, buffers, light, overlay, BeltItem.worn(entity));
            if (carrier) carrier(getParentModel(), pose, buffers, light, overlay, entity, now(entity, partial));
            pose.popPose();
        }
    }

    private static void belt(HumanoidModel<?> model, PoseStack pose, MultiBufferSource buffers, int light, int overlay, ItemStack belt) {
        pose.pushPose();
        model.body.translateAndRotate(pose);
        pose.translate(.5F, 14 / 16F, -.5F);
        pose.scale(-1, -1, 1);
        model(pose, buffers, light, overlay, BELT);
        BeltItem.places(belt).forEach((place, module) -> {
            switch (place) {
                case RIGHT -> side(pose, buffers, light, overlay, module, -1);
                case LEFT -> side(pose, buffers, light, overlay, module, 1);
                case FRONT -> hang(pose, buffers, light, overlay, module, 1, 2.95F, 10.1F, -2.6F, 0);
                case BACK -> hang(pose, buffers, light, overlay, module, 1, 0, 10.1F, 2.6F, 180);
            }
        });
        pose.popPose();
        ItemStack front = BeltItem.front(belt);
        boolean brass = front.is(ArmorItems.BRASS_LEG_PLATE.get());
        if (!brass && !front.is(ArmorItems.IRON_LEG_PLATE.get())) return;
        limb(model.leftLeg, pose, buffers, light, overlay, brass ? LEG_BRASS_LEFT : LEG_IRON_LEFT, 0);
        limb(model.rightLeg, pose, buffers, light, overlay, brass ? LEG_BRASS_RIGHT : LEG_IRON_RIGHT, 0);
    }

    /** the Rabbit's Foot and the totem: size, and how far the middle is below the upper end and off the body, model pixels */
    private static final float ITEM_SIZE = .36F, ITEM_DOWN = 2.3F, ITEM_OUT = .6F;

    private static void moveTo(PoseStack pose, float x, float y, float z, float turn) {
        pose.translate(-x / 16, (6 - y) / 16, z / 16);
        pose.rotateAround(Axis.YP.rotationDegrees(turn), .5F, .5F, .5F);
    }

    /** An attachment on the body: where its upper end is, in model pixels of the body (his left is +x), and where it faces. */
    private static void hang(PoseStack pose, MultiBufferSource buffers, int light, int overlay, ItemStack module, float alpha, float x, float y, float z, float turn) {
        Item item = module.getItem();
        ModelResourceLocation part = item instanceof WeldingTankItem ? TANK : item instanceof MagPouchItem ? MAG_POUCH : item instanceof CrowbarItem ? CROWBAR : item instanceof MedPouchItem ? turn == 180 ? MED_BAG : MED_POUCH
                : item instanceof ChorusHolderItem ? CHORUS_HOLDER : null;
        boolean vanilla = item == Items.RABBIT_FOOT || item == Items.TOTEM_OF_UNDYING;
        if (part == null && !vanilla) return;
        pose.pushPose();
        moveTo(pose, x, y, z, turn);
        // everything hangs upright, but at the back it lies across, except for the fruit; there the med pouch is a whole bag
        if (part != CHORUS_HOLDER && part != MED_BAG && turn == 180) {
            // the crowbar is longer, its middle goes to the middle of the belt
            pose.translate(0, (part == CROWBAR ? 3.1F : 1.6F) / 16, 0);
            pose.rotateAround(Axis.ZP.rotationDegrees(90), .5F, (part == TANK ? 5.3F : part == CROWBAR ? 3.8F : 5.7F) / 16, .5F);
        }
        if (vanilla) {
            // the item itself, its picture to the outside
            pose.translate(.5F, .5F - ITEM_DOWN / 16, .5F - ITEM_OUT / 16);
            pose.mulPose(Axis.YP.rotationDegrees(180));
            pose.scale(ITEM_SIZE, ITEM_SIZE, 1);
            pose.translate(-.5F, -.5F, -.5F);
            model(pose, buffers, light, overlay, Minecraft.getInstance().getItemRenderer().getItemModelShaper().getItemModel(module), module, alpha);
        } else model(pose, buffers, light, overlay, part, alpha);
        if (part == CHORUS_HOLDER && ChorusHolderItem.isFull(module)) model(pose, buffers, light, overlay, CHORUS_FRUIT, alpha);
        pose.popPose();
    }

    /** The carrier or the rig and what the animation adds, on a posed model. */
    private static void carrier(HumanoidModel<?> model, PoseStack pose, MultiBufferSource buffers, int light, int overlay, LivingEntity entity, Now now) {
        pose.pushPose();
        model.body.translateAndRotate(pose);
        pose.translate(.5F, 14 / 16F, -.5F);
        pose.scale(-1, -1, 1);
        ItemStack worn = ChestRigItem.on(entity);
        boolean iron = worn.getItem() instanceof IronCarrierItem;
        model(pose, buffers, light, overlay, iron ? BASE : RIG);
        attachments(pose, buffers, light, overlay, worn, now);
        if (entity instanceof Player player) patch(pose, buffers, light, overlay, player, now == null ? 1 : now.attached, PATCH_Y, PATCH_W, PATCH_H, iron ? PATCH_Z : RIG_PATCH_Z);
        if (now != null) glow(pose, buffers, overlay, now);
        pose.popPose();
        if (iron) {
            ItemStack[] shoulders = IronCarrierItem.shoulders(ModularItem.peek(worn));
            boolean slim = entity instanceof AbstractClientPlayer player && player.getSkin().model() == PlayerSkin.Model.SLIM;
            for (int side = 0; side < 2; side++) pauldron(side == 0 ? model.leftArm : model.rightArm, pose, buffers, light, overlay, shoulders[side], side == 0, slim);
        }
        if (now != null) hands(model, pose, buffers, light, overlay, now);
    }

    /** Moves with the arm. */
    private static void pauldron(ModelPart arm, PoseStack pose, MultiBufferSource buffers, int light, int overlay, ItemStack module, boolean left, boolean slim) {
        ModelResourceLocation part = module.is(ArmorItems.BRASS_PAULDRON.get()) ? left ? BRASS_LEFT : BRASS_RIGHT : module.is(ArmorItems.IRON_PAULDRON.get()) ? left ? IRON_LEFT : IRON_RIGHT : null;
        // slim arms are a pixel narrower on the outside
        if (part != null) limb(arm, pose, buffers, light, overlay, part, !slim ? 0 : left ? -.7F : .7F);
    }

    /** A part that is modelled in the space of an arm or a leg; aside: model pixels to his left. */
    static void limb(ModelPart limb, PoseStack pose, MultiBufferSource buffers, int light, int overlay, ModelResourceLocation part, float aside) {
        pose.pushPose();
        limb.translateAndRotate(pose);
        pose.translate(.5F + aside / 16, .5F, -.5F);
        pose.scale(-1, -1, 1);
        model(pose, buffers, light, overlay, part);
        pose.popPose();
    }

    /** What he holds: the plate on its way between the hip and the chest, the welder with its flame at the seam. */
    private static void hands(HumanoidModel<?> model, PoseStack pose, MultiBufferSource buffers, int light, int overlay, Now now) {
        PoseStack chest = new PoseStack(), right = new PoseStack(), left = new PoseStack();
        model.body.translateAndRotate(chest);
        chest.translate(.5F, 14 / 16F, -.5F);
        chest.scale(-1, -1, 1);
        if (now.plateSize() > 0) {
            model.translateToHand(HumanoidArm.RIGHT, right);
            // origin in the hand, the face of the plate towards the outside
            right.translate(-1 / 16F, 11.5F / 16, -3.2F / 16);
            right.mulPose(Axis.XP.rotationDegrees(14));
            right.scale(-1, -1, 1);
            Matrix4f seat = new Matrix4f(chest.last().pose()).translate(.5F, PLATE_Y / 16, PLATE_Z / 16), hand = right.last().pose();
            float f = now.seated();
            pose.pushPose();
            Vector3f at = hand.getTranslation(new Vector3f()).lerp(seat.getTranslation(new Vector3f()), f);
            pose.translate(at.x, at.y, at.z);
            pose.mulPose(hand.getNormalizedRotation(new Quaternionf()).slerp(seat.getNormalizedRotation(new Quaternionf()), f));
            plate(pose, buffers, light, overlay, now.plateSize(), now.plateAlpha());
            pose.popPose();
        }
        if (now.welder() > 0) {
            model.translateToHand(HumanoidArm.LEFT, left);
            Vector3f from = left.last().pose().transformPosition(new Vector3f(1 / 16F, 10 / 16F, 0));
            Vector3f into = chest.last().pose().transformDirection(new Vector3f(0, 0, 1));
            Vector3f tip = chest.last().pose().transformPosition(seam(now.seam()).div(16));
            // before the arc burns and after it the nozzle stays away from the chest
            tip.lerp(new Vector3f(from).add(new Vector3f(into).mul(-.12F)).add(-.22F, -.12F, 0), 1 - aim(now));
            welder(pose, buffers, light, overlay, tip, from, into, .5F, now);
        }
    }

    /** 0 the welder rests .. 1 its nozzle is at the seam */
    private static float aim(Now now) {
        return now.insert < 0 || now.tail >= 0 ? 0 : ramp(now.insert, LIT - 5, LIT) * (1 - ramp(now.insert, DONE - 2, DONE));
    }

    // ---------------------------------------------------------------- arms in third person

    /** True while both hands are busy with the animation, for the vanilla held item layer. */
    public static boolean hidesHeldItem(LivingEntity entity, HumanoidArm arm) {
        return now(entity, 0) != null;
    }

    /** After the vanilla arm pose. Not for the first person arms, those are set up with an age of 0. */
    public static void poseArms(LivingEntity entity, HumanoidModel<?> model, float age) {
        if (age == 0 || !(entity instanceof AbstractClientPlayer player)) return;
        Now now = now(player, partial());
        if (now == null) {
            if (POSED.remove(player.getUUID())) EmfCompat.clear(player);
            return;
        }
        poseArms(model, now);
        if (EMF_COMPAT) {
            POSED.add(player.getUUID());
            EmfCompat.save(player, model);
        }
    }

    private static void poseArms(HumanoidModel<?> model, Now now) {
        float in = now.tail < 0 ? ramp(now.t, 0, 2.5F) : 1 - ramp(now.tail, 9.5F, CLOSE);
        // degrees: pitch and inward yaw
        float[] left = {-38, 12}, right = {6, -6};
        Vector3f seam = seam(now.seam());
        float aim = aim(now);
        left[0] = Mth.lerp(aim, left[0], -54 - (seam.y - PLATE_Y) * 4);
        left[1] = Mth.lerp(aim, left[1], 16 + (seam.x - 8) * 3.5F);
        if (now.tail >= 0) left = keys(now.tail, key(0, left), key(3, WIPE_FROM), key(9, WIPE_TO), key(CLOSE, WIPE_TO));
        else if (now.run.wiped) in = 1;
        else if (now.t < WIPE) left = keys(now.t, key(0, WIPE_FROM), key(3, WIPE_FROM), key(WIPE - 1, WIPE_TO), key(WIPE, WIPE_TO));
        else left[0] = Mth.lerp(ramp(now.t, WIPE, WIPE + 6), WIPE_TO[0], left[0]);
        float[] holds = {-52, 34};
        if (now.insert >= 0) right = keys(now.insert, key(OUT, right), key(SEATED, holds), key(LIT + 8, holds), key(LIT + 16, right));
        pose(model.leftArm, in, 1, left);
        pose(model.rightArm, in, -1, right);
    }

    /** the left hand at the shoulders and below the pouches */
    private static final float[] WIPE_FROM = {-98, 44}, WIPE_TO = {-26, 20};

    private static void pose(ModelPart arm, float weight, int side, float[] degrees) {
        arm.xRot = Mth.lerp(weight, arm.xRot, degrees[0] * Mth.DEG_TO_RAD);
        arm.yRot = Mth.lerp(weight, arm.yRot, side * degrees[1] * Mth.DEG_TO_RAD);
        arm.zRot = Mth.lerp(weight, arm.zRot, 0);
    }

    private static float partial() {
        return Minecraft.getInstance().getTimer().getGameTimeDeltaPartialTick(true);
    }

    private static final boolean EMF_COMPAT = ModList.get().isLoaded("emf_compat_core");
    private static final Set<UUID> POSED = new HashSet<>();

    /** Player animation packs (Fresh Animations with EMF) set the arms again after this; the EMF compat core then restores ours. */
    private static final class EmfCompat {
        private static final String SOURCE = "cinder_armor";

        static {
            PoseManager.setSourcePriority(SOURCE, 400);
        }

        static void save(Player player, HumanoidModel<?> model) {
            PoseManager.savePoses(player.getUUID(), SOURCE, new PoseSnapshot(model.leftArm), new PoseSnapshot(model.rightArm));
        }

        static void clear(Player player) {
            PoseManager.clearPoses(player.getUUID(), SOURCE);
        }
    }

    // ---------------------------------------------------------------- first person

    /** eyes of a bent head, model pixels; and where they look: 0 ahead, 90 straight down, more is back at the chest */
    private static final Vector3f EYES = new Vector3f(0, -7, -10.5F);
    private static final float LOOK = 106;

    /** 0 the carrier is out of view .. 1 it is in view; the camera itself stays free */
    private static float looks(Now now) {
        return now.tail >= 0 ? 1 - ramp(now.tail, 7, CLOSE) : now.run.wiped ? 1 : ramp(now.t, 0, 5);
    }

    /**
     * wide and slim arms, only for the first person. Not the model of the renderer: animation mods and packs move or
     * hide the parts of that one.
     */
    private static final PlayerModel<?>[] OWN = new PlayerModel<?>[2];

    static PlayerModel<?> ownModel(LocalPlayer player) {
        boolean slim = player.getSkin().model() == PlayerSkin.Model.SLIM;
        PlayerModel<?> model = OWN[slim ? 1 : 0];
        if (model == null) model = OWN[slim ? 1 : 0] = new PlayerModel<>(LayerDefinition.create(PlayerModel.createMesh(CubeDeformation.NONE, slim), 64, 64).bakeRoot(), slim);
        model.leftSleeve.visible = player.isModelPartShown(PlayerModelPart.LEFT_SLEEVE);
        model.rightSleeve.visible = player.isModelPartShown(PlayerModelPart.RIGHT_SLEEVE);
        return model;
    }

    /** Both hands are busy with a plate. */
    static boolean busy(Player player) {
        return RUNS.containsKey(player.getId());
    }

    /** Called before the hands are drawn; true if this animation was drawn instead of both: his carrier and his arms, with the same movements that others see. */
    public static boolean renderInsteadOfHands(PoseStack pose, MultiBufferSource.BufferSource buffers, LocalPlayer player, int light, float partial) {
        Now now = now(player, partial);
        if (now == null) return false;
        PlayerModel<?> model = ownModel(player);
        model.leftArm.resetPose();
        model.rightArm.resetPose();
        poseArms(model, now);
        model.leftSleeve.copyFrom(model.leftArm);
        model.rightSleeve.copyFrom(model.rightArm);

        float look = Mth.lerp(looks(now), LOOK - 50, LOOK) * Mth.DEG_TO_RAD, sin = Mth.sin(look), cos = Mth.cos(look);
        pose.pushPose();
        // his left is +x and his feet are +y in the model
        pose.mulPose(new Matrix4f(-1, 0, 0, 0, 0, -cos, -sin, 0, 0, -sin, cos, 0, 0, 0, 0, 1));
        pose.translate(-EYES.x / 16, -EYES.y / 16, -EYES.z / 16);
        if (!player.isInvisible()) {
            VertexConsumer skin = buffers.getBuffer(RenderType.entityTranslucent(player.getSkin().texture()));
            for (ModelPart part : List.of(model.leftArm, model.leftSleeve, model.rightArm, model.rightSleeve)) {
                part.render(pose, skin, light, OverlayTexture.NO_OVERLAY);
            }
        }
        ShirtClient.render(model, pose, buffers, light, OverlayTexture.NO_OVERLAY, player);
        carrier(model, pose, buffers, light, OverlayTexture.NO_OVERLAY, player, now);
        buffers.endBatch();
        model.body.translateAndRotate(pose);
        pose.translate(.5F, 14 / 16F, -.5F);
        pose.scale(-1, -1, 1);
        for (Flying spark : FLYING) spark.draw(pose, buffers, partial);
        buffers.endBatch();
        pose.popPose();
        return true;
    }

    /** The sparks of an armor hit once more for the first person, where his body is not in the world: model pixels in the space of the carrier. */
    private static final class Flying {
        private static final RenderType TYPE = RenderType.entityCutoutNoCull(ArmorItems.id("textures/particle/armor_spark.png"));
        final Vector3f at, before = new Vector3f(), speed;
        final int life = 6 + RANDOM.nextInt(10);
        final float size = .72F + RANDOM.nextFloat() * .72F;
        int age;

        Flying(Vector3f at) {
            this.at = at;
            before.set(at);
            speed = new Vector3f((RANDOM.nextFloat() - .5F) * 3.4F, (RANDOM.nextFloat() - .35F) * 2.6F, -.5F - RANDOM.nextFloat() * 1.6F);
        }

        boolean gone() {
            before.set(at);
            at.add(speed);
            speed.mul(.92F).add(0, -.35F, 0);
            return ++age >= life;
        }

        void draw(PoseStack pose, MultiBufferSource buffers, float partial) {
            float f = Math.min(1, (age + partial) / life), half = size * (1 - .7F * f) / 16;
            Vector3f middle = pose.last().pose().transformPosition(new Vector3f(before).lerp(at, partial).div(16));
            int green = (int) (255 * Mth.lerp(f, 1, .38F)), blue = (int) (255 * Mth.lerp(Math.min(1, f * 1.8F), .82F, .08F));
            VertexConsumer to = buffers.getBuffer(TYPE);
            for (int i = 0; i < 4; i++) {
                int x = i == 1 || i == 2 ? 1 : 0, y = i >= 2 ? 1 : 0;
                to.addVertex(middle.x + (x * 2 - 1) * half, middle.y + (y * 2 - 1) * half, middle.z, 0xFF000000 | 255 << 16 | green << 8 | blue, x, 1 - y, OverlayTexture.NO_OVERLAY, LightTexture.FULL_BRIGHT, 0, 1, 0);
            }
        }
    }

    private static final List<Flying> FLYING = new ArrayList<>();

    // ---------------------------------------------------------------- sparks

    private record SparkProvider(SpriteSet sprites) implements ParticleProvider<SimpleParticleType> {
        @Override
        public Particle createParticle(SimpleParticleType type, ClientLevel level, double x, double y, double z, double vx, double vy, double vz) {
            Spark spark = new Spark(level, x, y, z, vx, vy, vz);
            spark.pickSprite(sprites);
            return spark;
        }
    }

    /** White hot, then orange, then gone; falls and jumps off the ground. */
    private static final class Spark extends TextureSheetParticle {
        Spark(ClientLevel level, double x, double y, double z, double vx, double vy, double vz) {
            super(level, x, y, z);
            xd = vx;
            yd = vy;
            zd = vz;
            gravity = 1.1F;
            friction = .92F;
            lifetime = 6 + random.nextInt(10);
            quadSize = .045F + random.nextFloat() * .045F;
            setSize(.02F, .02F);
            color();
        }

        private void color() {
            float f = (float) age / lifetime;
            setColor(1, Mth.lerp(f, 1, .38F), Mth.lerp(Math.min(1, f * 1.8F), .82F, .08F));
        }

        @Override
        public void tick() {
            double fall = yd;
            super.tick();
            if (onGround && fall < -.05) yd = -fall * .45;
            color();
        }

        @Override
        public float getQuadSize(float partial) {
            return quadSize * (1 - .7F * (age + partial) / lifetime);
        }

        @Override
        protected int getLightColor(float partial) {
            return LightTexture.FULL_BRIGHT;
        }

        @Override
        public ParticleRenderType getRenderType() {
            return ParticleRenderType.PARTICLE_SHEET_OPAQUE;
        }
    }
}
