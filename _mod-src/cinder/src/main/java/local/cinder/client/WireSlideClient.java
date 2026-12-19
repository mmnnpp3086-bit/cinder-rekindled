package local.cinder.client;

import local.cinder.WireCurve;
import local.cinder.WireSlidePayload;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import org.patryk3211.powergrid.electricity.wire.HangingWireEntity;

/**
 * Wire sliding, client side. Right-click a Power Grid iron wire with a Create wrench to hang below it
 * (like Create's chain conveyors). The ride is simulated here, along the wire's real catenary curve:
 * gravity acts along the slope, so you speed up going down, slow down / roll back going up and settle
 * in the sag; W/S pull yourself along a little. At a pole the ride continues on the connected iron wire
 * that best matches your movement and view direction, losing speed for sharp turns.
 * Jump = let go with a small hop, sneak = drop; both keep the current momentum.
 */
public final class WireSlideClient {
    private static final ResourceLocation WRENCH = ResourceLocation.fromNamespaceAndPath("create", "wrench");

    private static final double GRAVITY = 0.08;      // vanilla player gravity, applied along the slope
    private static final double LINEAR_DRAG = 0.996;  // per tick
    private static final double QUAD_DRAG = 0.035;    // per tick, * u * |u| -> ~1.2 blocks/tick top speed on steep wire
    private static final double PULL = 0.012;         // W/S hand-over-hand acceleration
    private static final double MAX_SPEED = 1.6;
    private static final double HANG_GAP = 0.5;       // wire to top of head (* scale), same as Create's chain conveyor
    private static final double JUMP_BOOST = 0.42;
    private static final int SUBSTEPS = 4;

    private static WireCurve curve;
    private static double x;      // local position on the curve
    private static double u;      // speed along the curve (blocks/tick, + = towards terminal 2)
    private static boolean jumpWasDown;
    private static Level rideLevel;

    private WireSlideClient() {}

    public static void init() {
        NeoForge.EVENT_BUS.addListener(WireSlideClient::onUse);
        NeoForge.EVENT_BUS.addListener(WireSlideClient::onPlayerTick);
        NeoForge.EVENT_BUS.addListener((ClientPlayerNetworkEvent.LoggingOut e) -> curve = null);
    }

    public static boolean isHanging() {
        return curve != null;
    }

    // ---------------------------------------------------------------- attach

    private static void onUse(InputEvent.InteractionKeyMappingTriggered event) {
        if (!event.isUseItem() || event.getHand() != InteractionHand.MAIN_HAND) return;
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        if (player == null || player.isSpectator()) return;
        if (!WRENCH.equals(BuiltInRegistries.ITEM.getKey(player.getMainHandItem().getItem()))) return;

        if (curve != null) { // wrench again while hanging = let go
            detach(player, false);
            event.setCanceled(true);
            event.setSwingHand(false);
            return;
        }

        double reach = player.blockInteractionRange();
        Vec3 eye = player.getEyePosition();
        Vec3 look = player.getLookAngle();
        double maxT = reach;
        HitResult hit = mc.hitResult;
        if (hit instanceof BlockHitResult bhr && hit.getType() == HitResult.Type.BLOCK) {
            maxT = Math.min(maxT, bhr.getLocation().distanceTo(eye) + 0.5);
        }

        WireCurve best = null;
        double bestX = 0, bestScore = Double.MAX_VALUE;
        for (HangingWireEntity wire : WireCurve.wiresNear(player.level(), eye, reach + 1)) {
            WireCurve c = WireCurve.of(wire);
            if (c == null) continue;
            for (double lx = -c.half(); lx <= c.half(); lx += 0.1) {
                Vec3 v = c.point(lx).subtract(eye);
                double t = v.dot(look);
                if (t < 0 || t > maxT) continue;
                double d = v.subtract(look.scale(t)).length();
                if (d < 0.6 && d + t * 0.01 < bestScore) {
                    bestScore = d + t * 0.01;
                    best = c;
                    bestX = lx;
                }
            }
        }
        if (best == null) return;

        event.setCanceled(true);
        event.setSwingHand(true);
        attach(player, best, Math.max(-best.half(), Math.min(best.half(), bestX)));
    }

    private static void attach(LocalPlayer player, WireCurve c, double lx) {
        curve = c;
        x = lx;
        u = player.getDeltaMovement().dot(c.tangent(lx)); // keep momentum when jumping onto the wire
        jumpWasDown = true; // ignore a jump key that is already held
        rideLevel = player.level();
        player.resetFallDistance();
        Minecraft.getInstance().getSoundManager().play(net.minecraft.client.resources.sounds.SimpleSoundInstance.forUI(SoundEvents.CHAIN_HIT, 1.0f, 0.5f));
        send(true);
    }

    private static void detach(LocalPlayer player, boolean jump) {
        if (curve == null) return;
        Vec3 vel = curve.tangent(x).scale(u);
        if (jump) vel = vel.add(0, JUMP_BOOST, 0);
        curve = null;
        player.setDeltaMovement(vel);
        player.resetFallDistance();
        send(false);
    }

    private static void send(boolean hanging) {
        ClientPacketListener conn = Minecraft.getInstance().getConnection();
        if (conn != null && conn.hasChannel(WireSlidePayload.TYPE)) {
            PacketDistributor.sendToServer(new WireSlidePayload(hanging));
        }
    }

    // ---------------------------------------------------------------- ride

    private static void onPlayerTick(PlayerTickEvent.Post event) {
        if (curve == null) return;
        Minecraft mc = Minecraft.getInstance();
        if (event.getEntity() != mc.player) return;
        LocalPlayer player = mc.player;

        if (!player.isAlive() || player.isSpectator() || player.getAbilities().flying || player.isPassenger()
                || player.level() != rideLevel) {
            curve = null;
            send(false);
            return;
        }
        WireCurve fresh = WireCurve.of(curve.wire()); // the wire may have been cut or moved
        if (fresh == null) { detach(player, false); return; }
        curve = fresh;

        boolean jumpDown = player.input.jumping;
        if (jumpDown && !jumpWasDown) { detach(player, true); return; }
        jumpWasDown = jumpDown;
        if (player.input.shiftKeyDown) { detach(player, false); return; }

        double prevX = x;
        WireCurve prevCurve = curve;

        // W/S: pull along the wire in the direction you look
        Vec3 lookH = new Vec3(player.getLookAngle().x, 0, player.getLookAngle().z);
        if (lookH.lengthSqr() > 1e-4) lookH = lookH.normalize();
        double pull = PULL * player.input.forwardImpulse * Math.signum(lookH.x * curve.normal().x + lookH.z * curve.normal().z);

        for (int i = 0; i < SUBSTEPS; i++) {
            double m = curve.slope(x);
            double inv = 1.0 / Math.sqrt(1.0 + m * m);
            double acc = -GRAVITY * m * inv + pull;
            u += acc / SUBSTEPS;
            u *= Math.pow(LINEAR_DRAG, 1.0 / SUBSTEPS);
            u -= QUAD_DRAG * u * Math.abs(u) / SUBSTEPS;
            u = Math.max(-MAX_SPEED, Math.min(MAX_SPEED, u));
            x += u * inv / SUBSTEPS;

            if (x > curve.half() || x < -curve.half()) {
                if (!continueOnNextWire(player, lookH)) {
                    x = Math.max(-curve.half(), Math.min(curve.half(), x));
                    u = 0;
                    break;
                }
            }
        }

        Vec3 target = feetAt(player, curve, x);
        // Bump into walls/blocks along the way (but pass through the poles at the wire ends).
        double fromEnd = curve.half() - Math.abs(x);
        if (fromEnd > 1.2 && !player.level().noCollision(player, player.getDimensions(player.getPose()).makeBoundingBox(target))) {
            curve = prevCurve;
            x = prevX;
            u = 0;
            target = feetAt(player, curve, x);
        }

        player.setPos(target.x, target.y, target.z);
        player.setDeltaMovement(curve.tangent(x).scale(u));
        player.setOnGround(false);
        player.resetFallDistance();
    }

    private static Vec3 feetAt(LocalPlayer player, WireCurve c, double lx) {
        return c.point(lx).subtract(0, player.getBbHeight() + HANG_GAP * player.getScale(), 0);
    }

    /**
     * Ran past the end of the current wire: pick the connected iron wire at that pole whose direction best
     * matches where we are going (and a bit where we look), and carry the momentum over, minus a turn loss.
     */
    private static boolean continueOnNextWire(LocalPlayer player, Vec3 lookH) {
        boolean atEnd2 = x > 0;
        double endX = atEnd2 ? curve.half() : -curve.half();
        Vec3 end = curve.point(endX);
        Vec3 inDir = curve.tangent(endX).scale(atEnd2 ? 1 : -1); // direction of travel when arriving
        Vec3 inH = new Vec3(inDir.x, 0, inDir.z).normalize();
        double speed = Math.abs(u);

        WireCurve best = null;
        double bestEntry = 0, bestSign = 0, bestScore = -Double.MAX_VALUE, bestCos = 0;
        for (HangingWireEntity wire : WireCurve.wiresNear(player.level(), end, 0.5)) {
            if (wire == curve.wire()) continue;
            WireCurve c = WireCurve.of(wire);
            if (c == null) continue;
            for (int s = -1; s <= 1; s += 2) {
                double entry = s * c.half();
                if (c.point(entry).distanceToSqr(end) > 0.3 * 0.3) continue;
                double sign = -s; // entering at -half -> move towards +x
                Vec3 outDir = c.tangent(entry).scale(sign);
                Vec3 outH = new Vec3(outDir.x, 0, outDir.z).normalize();
                double turn = outH.dot(inH);
                if (turn < -0.3) continue; // no near U-turns
                double score = turn + 0.6 * outH.dot(lookH);
                if (score > bestScore) {
                    bestScore = score;
                    best = c;
                    bestEntry = entry;
                    bestSign = sign;
                    bestCos = outDir.dot(inDir);
                }
            }
        }
        if (best == null) return false;

        curve = best;
        x = bestEntry + bestSign * 0.02;
        u = bestSign * speed * Math.max(0.35, 0.5 + 0.5 * bestCos);
        return true;
    }
}
