package local.cinder;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderFrameEvent;
import net.neoforged.neoforge.client.event.RenderHandEvent;
import net.neoforged.neoforge.client.event.ScreenEvent;
import net.neoforged.neoforge.common.NeoForge;
import com.mojang.math.Axis;
import org.joml.Matrix3f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * The inventory key, here in first person, {@link StanceClient} shows the same in third person: the free hand pulls the backpack to the front and opens it, then the inventory
 * comes out of it, with Spatial GUI as a screen in the world. Closing is the same backwards. There is one position on
 * the time line that only changes its direction, so pressing the key again and again neither jumps nor starts over.
 */
public final class BackpackClient {
    private BackpackClient() {}

    /** seconds for the backpack and for the screen, and the place on the time line at which the lid is open */
    private static final float SECONDS = .5F, SCREEN_SECONDS = .2F, OPENED = .8F;

    /** the player wants it in front; the screen that belongs to it is open; the last screen came out of it */
    private static boolean wanted, shown, ours;
    /** 0 on the back .. 1 in front and open, 0 in the backpack .. 1 the screen is at its place */
    private static float place, screen;
    private static long last, heard;
    private static final boolean GUNS = ModList.get().isLoaded("irons_artifice");
    private static boolean away;

    static void init() {
        NeoForge.EVENT_BUS.addListener((ClientTickEvent.Pre e) -> tick());
        NeoForge.EVENT_BUS.addListener((RenderFrameEvent.Pre e) -> frame());
        NeoForge.EVENT_BUS.addListener((ScreenEvent.Opening e) -> {
            if (!shown) ours = false;
        });
        NeoForge.EVENT_BUS.addListener((RenderHandEvent e) -> {
            if (e.getHand() == InteractionHand.OFF_HAND && active()) e.setCanceled(true);
        });
        if (ModList.get().isLoaded("punchy")) Punchy.init();
    }

    /** Its official API. */
    private static final class Punchy {
        static void init() {
            punchy.api.PunchyApi.hideLayers("cinder_backpack", (player, left) -> active() && left == (side() < 0) ? punchy.api.PunchyApi.LAYER_ARM | punchy.api.PunchyApi.LAYER_ITEM : 0);
        }
    }

    /** The second hand on the guns of Iron's Artifice. */
    private static final class Guns {
        static void free(LocalPlayer player, boolean away) {
            var arms = io.redspace.irons_artifice.client.gun.FirstPersonArmsModel.forSkin(player.getSkin().model());
            if (arms != null) (side() < 0 ? arms.leftArm : arms.rightArm).visible = !away;
        }
    }

    private static boolean active() {
        return place > 0 && Minecraft.getInstance().options.getCameraType().isFirstPerson();
    }

    /** Taken off the back, for the others. */
    static boolean out() {
        return wanted || shown;
    }

    /** where the free hand is: -1 left, 1 right */
    private static int side() {
        LocalPlayer player = Minecraft.getInstance().player;
        return player != null && player.getMainArm() == HumanoidArm.LEFT ? 1 : -1;
    }

    // ---------------------------------------------------------------- key and time

    /** Before the game handles its keys. */
    private static void tick() {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        if (player == null || mc.level == null || mc.gameMode == null || !player.isAlive() || player.isSpectator()) {
            wanted = shown = false;
            place = 0;
            return;
        }
        if (shown && mc.screen == null) {
            shown = wanted = false;
            sound(false);
        }
        boolean free = mc.screen == null && mc.getOverlay() == null && !mc.gameMode.isServerControlledInventory()
                && !player.isSleeping() && !ArmorClient.busy(player) && !Ai2Client.busy(player);
        if (!shown && !free) wanted = false;
        // otherwise the game opens it as usual
        if (!free) return;
        while (mc.options.keyInventory.consumeClick()) {
            wanted = !wanted;
            sound(wanted);
        }
        if (wanted && place >= OPENED) {
            shown = ours = true;
            mc.getTutorial().onOpenInventory();
            mc.setScreen(new InventoryScreen(player));
            if (mc.screen == null) shown = wanted = false;
        }
    }

    private static void frame() {
        long now = System.nanoTime();
        float passed = Math.min((now - last) / 1E9F, .1F);
        last = now;
        screen = Mth.clamp(screen + (shown ? passed : -passed) / SCREEN_SECONDS, 0, 1);
        // backwards the screen goes in first, then the lid closes
        if (wanted || screen < .4F) place = Mth.clamp(place + (wanted ? passed : -passed) / SECONDS, 0, 1);
        LocalPlayer player = Minecraft.getInstance().player;
        if (player != null && GUNS && (active() || away)) Guns.free(player, away = active());
    }

    private static void sound(boolean open) {
        long now = System.nanoTime();
        LocalPlayer player = Minecraft.getInstance().player;
        if (player == null || now - heard < 400_000_000L) return;
        heard = now;
        player.playSound(open ? SoundEvents.ARMOR_EQUIP_LEATHER.value() : SoundEvents.BUNDLE_INSERT, .6F, open ? .9F : .8F);
    }

    // ---------------------------------------------------------------- the screen of Spatial GUI

    /** the opening of the backpack on the screen, from the middle: right and up, 1 is the upper edge */
    private static final float MOUTH_X = .12F, MOUTH_Y = -.52F;

    /** In the space of the screen in the world, its middle is the origin and +y is up. */
    public static void screen(PoseStack pose) {
        if (!ours || screen >= 1) return;
        float at = ease(screen), distance = 1.25F * (float) Math.tan(Math.toRadians(Minecraft.getInstance().options.fov().get() / 2F));
        pose.translate(MOUTH_X * side() * distance * (1 - at), MOUTH_Y * distance * (1 - at), 0);
        float size = Mth.lerp(at, .06F, 1);
        pose.scale(size, size, size);
    }

    // ---------------------------------------------------------------- first person

    private static float ease(float x) {
        x = Mth.clamp(x, 0, 1);
        return x * x * (3 - 2 * x);
    }

    private static float ramp(float t, float from, float to) {
        return ease((t - from) / (to - from));
    }

    /** the middle of its upper edge in blocks, and how it is turned in degrees: behind the shoulder, beside the player, in front of him */
    private static final float[][] WAY = {{.95F, -.05F, .25F, 10, 70, 25}, {.80F, -.18F, -.55F, 18, 42, 16}, {.12F, -.38F, -1.0F, 34, 5, 2}};
    /** the same while the screen is open: held beside it, so that it covers no slot */
    private static final float[] BESIDE = {1.04F, -.40F, -1.15F, 32, 10, 5};
    private static final float LID = 165;

    /** Before both hands are drawn; the other one stays as it is. */
    public static void render(PoseStack pose, MultiBufferSource.BufferSource buffers, LocalPlayer player, int light, float partial) {
        if (!active() || player.isInvisible()) return;
        int side = side();
        float t = ramp(place, 0, .6F), a = (1 - t) * (1 - t), b = 2 * t * (1 - t), c = t * t;
        float[] at = new float[6];
        for (int i = 0; i < 6; i++) at[i] = a * WAY[0][i] + b * WAY[1][i] + c * WAY[2][i];
        float aside = ours ? ease(screen) : 0;
        for (int i = 0; i < 6; i++) at[i] = Mth.lerp(aside, at[i], BESIDE[i]);
        // gives way a little while the lid is pulled open
        at[1] -= .035F * Mth.sin(Mth.PI * Mth.clamp((place - .45F) / .5F, 0, 1));
        Quaternionf turn = new Quaternionf().rotationYXZ(at[4] * side * Mth.DEG_TO_RAD, at[3] * Mth.DEG_TO_RAD, -at[5] * side * Mth.DEG_TO_RAD);
        Vector3f top = new Vector3f(at[0] * side, at[1], at[2]);
        Vector3f hand = new Vector3f(5.6F * side, -2.2F, .3F).div(16).rotate(turn).add(top);

        pose.pushPose();
        // like the hands behind the camera
        pose.mulPose(Axis.XP.rotationDegrees((player.getViewXRot(partial) - Mth.lerp(partial, player.xBobO, player.xBob)) * .1F));
        pose.mulPose(Axis.YP.rotationDegrees((player.getViewYRot(partial) - Mth.lerp(partial, player.yBobO, player.yBob)) * .1F));
        arm(pose, buffers, player, light, hand, new Vector3f(Mth.lerp(aside, 1.0F, 1.4F) * side, -1.15F, -.35F), side);
        pose.translate(top.x, top.y, top.z);
        pose.mulPose(turn);
        BackpackLayer.held(pose, buffers, light, OverlayTexture.NO_OVERLAY, player, LID * ramp(place, .45F, OPENED), at[3]);
        pose.popPose();
        buffers.endBatch();
    }

    static void arm(PoseStack pose, MultiBufferSource buffers, LocalPlayer player, int light, Vector3f hand, Vector3f elbow, int side) {
        PlayerModel<?> model = ArmorClient.ownModel(player);
        boolean right = side > 0;
        ModelPart arm = right ? model.rightArm : model.leftArm, sleeve = right ? model.rightSleeve : model.leftSleeve;
        arm.resetPose();
        sleeve.copyFrom(arm);
        Vector3f y = new Vector3f(hand).sub(elbow).normalize(), z = new Vector3f(0, 1, .25F);
        z.sub(new Vector3f(y).mul(z.dot(y))).normalize();
        pose.pushPose();
        pose.translate(hand.x, hand.y, hand.z);
        pose.mulPose(new Matrix3f(new Vector3f(y).cross(z), y, z).getNormalizedRotation(new Quaternionf()));
        // the end of the hand in the model
        pose.translate((right ? 6 : -6) / 16F, -12 / 16F, 0);
        VertexConsumer skin = buffers.getBuffer(RenderType.entityTranslucent(player.getSkin().texture()));
        arm.render(pose, skin, light, OverlayTexture.NO_OVERLAY);
        if (sleeve.visible) sleeve.render(pose, skin, light, OverlayTexture.NO_OVERLAY);
        ShirtClient.sleeve(arm, !right, pose, buffers, light, player);
        pose.popPose();
    }
}
