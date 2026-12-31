package local.cinder;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderFrameEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.network.PacketDistributor;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import strm.emfcompat.core.PoseManager;
import strm.emfcompat.core.PoseSnapshot;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * The backpack and the map board in third person: on the others, and on oneself with F5. The free hand brings the
 * backpack around the body to the front and opens it; the board comes out of it on the other side and is held in both
 * hands. All places are in pixels of the player model, relative to its body: +x is his left, +y is down, +z is behind him.
 */
public final class StanceClient {
    private StanceClient() {}

    /** as long as in first person, see BackpackClient and MapBoardClient */
    private static final float SECONDS = .5F;

    private static final class Run {
        byte wanted;
        /** 0 on the back .. 1 open in front, 0 put away .. 1 held */
        float pack, board;
    }

    private static final Map<UUID, Run> RUNS = new HashMap<>();
    private static byte sent;
    private static long last;
    /** the player in the inventory screen is being drawn, he stands there as always */
    public static boolean doll;

    static void init() {
        NeoForge.EVENT_BUS.addListener((ClientTickEvent.Post e) -> tick());
        NeoForge.EVENT_BUS.addListener((RenderFrameEvent.Pre e) -> frame());
        NeoForge.EVENT_BUS.addListener((ClientPlayerNetworkEvent.LoggingOut e) -> {
            RUNS.clear();
            sent = Stances.NONE;
        });
    }

    static void told(UUID id, byte what) {
        if (what != Stances.NONE) RUNS.computeIfAbsent(id, k -> new Run()).wanted = what;
        else if (RUNS.get(id) instanceof Run run) run.wanted = what;
    }

    private static void tick() {
        LocalPlayer player = Minecraft.getInstance().player;
        if (player == null) return;
        byte mine = !player.isAlive() || player.isSpectator() ? Stances.NONE : MapBoardClient.out() ? Stances.MAP : BackpackClient.out() ? Stances.BACKPACK : Stances.NONE;
        told(player.getUUID(), mine);
        if (mine == sent) return;
        sent = mine;
        if (player.connection.hasChannel(Stances.Mine.TYPE)) PacketDistributor.sendToServer(new Stances.Mine(mine));
    }

    private static void frame() {
        long now = System.nanoTime();
        float step = Math.min((now - last) / 1E9F, .1F) / SECONDS;
        last = now;
        // one of them has to be away before the other one comes
        for (Run run : RUNS.values()) {
            float pack = run.pack;
            run.pack = Mth.clamp(pack + (run.wanted == Stances.BACKPACK && run.board <= 0 ? step : -step), 0, 1);
            run.board = Mth.clamp(run.board + (run.wanted == Stances.MAP && pack <= 0 ? step : -step), 0, 1);
        }
        RUNS.values().removeIf(run -> run.wanted == Stances.NONE && run.pack <= 0 && run.board <= 0);
    }

    private static Run run(LivingEntity entity) {
        return doll || !(entity instanceof AbstractClientPlayer player) || ArmorClient.busy(player) || Ai2Client.busy(player) ? null : RUNS.get(entity.getUUID());
    }

    /** The own board is completely out, in third person the map screen waits for it. */
    static boolean boardOut(Player player) {
        Run run = RUNS.get(player.getUUID());
        return run != null && run.board >= 1;
    }

    // ---------------------------------------------------------------- places

    private static float ease(float x) {
        x = Mth.clamp(x, 0, 1);
        return x * x * (3 - 2 * x);
    }

    private static float ramp(float t, float from, float to) {
        return ease((t - from) / (to - from));
    }

    /** 1 if the hand that brings the backpack is his left one, otherwise -1 */
    private static int side(Player player) {
        return player.getMainArm() == HumanoidArm.RIGHT ? 1 : -1;
    }

    /** from its place around the side to the front: x, y, z, and degrees: turned outwards, tilted towards his face */
    private static final float[][] PACK = {{0, 1, 3.6F, 0, 0}, {17, 3, -2, 75, 10}, {1.5F, 3.5F, -7.5F, 0, 24}};
    private static final float[][] BOARD = {{1, 7, 3.4F, 0, 0}, {-17, 6, -1, -75, -10}, {0, 9.5F, -9.5F, 0, -48}};
    /** how far the lid opens, and how wide the board is */
    private static final float LID = 215, BOARD_WIDTH = 14.5F, BOARD_SCALE = BOARD_WIDTH / MapBoardClient.WIDTH;

    private static float[] way(float[][] way, float t, int side) {
        float a = (1 - t) * (1 - t), b = 2 * t * (1 - t), c = t * t;
        float[] at = new float[5];
        for (int i = 0; i < 5; i++) at[i] = (a * way[0][i] + b * way[1][i] + c * way[2][i]) * (i == 0 || i == 3 ? side : 1);
        return at;
    }

    /** In it, a unit is a pixel, +x is his right, +y is up and +z is towards him once it is in front. */
    private static Matrix4f place(float[] at, float scale) {
        return new Matrix4f().translate(at[0], at[1], at[2]).rotateZ(Mth.PI).rotateY(at[3] * Mth.DEG_TO_RAD).rotateX(at[4] * Mth.DEG_TO_RAD).scale(scale);
    }

    /** The middle of the upper edge of the backpack. */
    private static Matrix4f pack(float place, int side, float back) {
        float[] at = way(PACK, ramp(place, 0, .65F), side);
        at[2] += back * (1 - ramp(place, 0, .65F));
        // gives way a little while the lid is pulled open
        at[1] += .5F * Mth.sin(Mth.PI * Mth.clamp((place - .45F) / .5F, 0, 1));
        return place(at, 1);
    }

    /** The middle of the board. It is small while it is still in the backpack. */
    private static Matrix4f board(float place, int side) {
        float t = ramp(place, .15F, 1);
        return place(way(BOARD, t, side), BOARD_SCALE * Mth.lerp(ramp(t, 0, .5F), .5F, 1));
    }

    private static Matrix4f body(ModelPart body) {
        return new Matrix4f().translate(body.x, body.y, body.z).rotateZYX(body.zRot, body.yRot, body.xRot);
    }

    // ---------------------------------------------------------------- drawing

    /** The backpack is in his hands. */
    static boolean packOff(AbstractClientPlayer player) {
        return run(player) instanceof Run run && run.pack > 0;
    }

    static void pack(PoseStack pose, MultiBufferSource buffers, int light, int overlay, AbstractClientPlayer player, HumanoidModel<?> model, float back) {
        float place = run(player).pack;
        Matrix4f at = pack(place, side(player), back);
        pose.pushPose();
        model.body.translateAndRotate(pose);
        pose.scale(1 / 16F, 1 / 16F, 1 / 16F);
        pose.mulPose(at);
        pose.scale(16, 16, 16);
        BackpackLayer.held(pose, buffers, light, overlay, player, LID * ramp(place, .45F, .8F), PACK[2][4] * ramp(place, 0, .65F));
        pose.popPose();
    }

    static void board(PoseStack pose, MultiBufferSource buffers, int light, AbstractClientPlayer player, HumanoidModel<?> model, float partial) {
        if (!(run(player) instanceof Run run) || run.board <= .15F) return;
        pose.pushPose();
        model.body.translateAndRotate(pose);
        pose.scale(1 / 16F, 1 / 16F, 1 / 16F);
        pose.mulPose(board(run.board, side(player)));
        MapBoardClient.held(pose, buffers, light, Mth.rotLerp(partial, player.yBodyRotO, player.yBodyRot), run.board);
        pose.popPose();
    }

    // ---------------------------------------------------------------- arms

    /** For the vanilla held item layer: the hand has something else in it. */
    public static boolean hidesHeldItem(LivingEntity entity, HumanoidArm arm) {
        Run run = run(entity);
        return run != null && (run.board >= .2F || run.pack > 0 && arm != entity.getMainArm());
    }

    /** After the vanilla arm pose. Not for the first person arms, those are set up with an age of 0. */
    public static void poseArms(LivingEntity entity, HumanoidModel<?> model, float age) {
        if (age == 0 || !(entity instanceof AbstractClientPlayer player)) return;
        Run run = run(player);
        if (run == null || run.pack <= 0 && run.board <= 0) {
            if (POSED.remove(player.getUUID())) EmfCompat.clear(player);
            return;
        }
        int side = side(player);
        ModelPart free = side > 0 ? model.leftArm : model.rightArm, main = side > 0 ? model.rightArm : model.leftArm;
        Matrix4f body = body(model.body);
        if (run.pack > 0) {
            Matrix4f pack = pack(run.pack, side, 0).mulLocal(body);
            aim(free, side, pack.transformPosition(new Vector3f(-5.2F * side, -4.5F, 0)), ramp(run.pack, 0, .2F));
            // an empty one opens the lid and looks for something inside
            if (player.getMainHandItem().isEmpty()) {
                float in = ramp(run.pack, .75F, 1);
                Vector3f to = new Vector3f(2.2F * side + in * Mth.sin(age * .23F), 1.5F - 2 * in + .8F * in * Mth.sin(age * .37F), -1);
                aim(main, -side, pack.transformPosition(to), ramp(run.pack, .35F, .55F));
            }
        } else {
            Matrix4f board = board(run.board, side).mulLocal(body);
            // the hand of the side where it comes from takes it, the other one joins in front
            float x = MapBoardClient.WIDTH / 2 + 2;
            aim(main, -side, board.transformPosition(new Vector3f(x * side, -14, -4)), ramp(run.board, 0, .25F));
            aim(free, side, board.transformPosition(new Vector3f(-x * side, -14, -4)), ramp(run.board, .5F, .95F));
        }
        if (EMF_COMPAT) {
            POSED.add(player.getUUID());
            EmfCompat.save(player, model);
        }
    }

    /** Turns the arm so that its hand points there, without twisting it. side: 1 for the left arm. */
    private static void aim(ModelPart arm, int side, Vector3f to, float weight) {
        // the middle of the arm is beside its joint
        Vector3f along = to.sub(arm.x + side, arm.y, arm.z).normalize();
        Quaternionf turn = new Quaternionf().rotationZYX(arm.zRot, arm.yRot, arm.xRot).slerp(new Quaternionf().rotationTo(new Vector3f(0, 1, 0), along), weight);
        Vector3f angles = turn.getEulerAnglesZYX(new Vector3f());
        arm.setRotation(angles.x, angles.y, angles.z);
    }

    private static final boolean EMF_COMPAT = ModList.get().isLoaded("emf_compat_core");
    private static final Set<UUID> POSED = new HashSet<>();

    /** Player animation packs (Fresh Animations with EMF) set the arms again after this; the EMF compat core then restores ours. */
    private static final class EmfCompat {
        private static final String SOURCE = "cinder_stance";

        static {
            PoseManager.setSourcePriority(SOURCE, 390);
        }

        static void save(Player player, HumanoidModel<?> model) {
            PoseManager.savePoses(player.getUUID(), SOURCE, new PoseSnapshot(model.leftArm), new PoseSnapshot(model.rightArm));
        }

        static void clear(Player player) {
            PoseManager.clearPoses(player.getUUID(), SOURCE);
        }
    }
}
