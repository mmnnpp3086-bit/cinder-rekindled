package local.cinder.client;

import com.mojang.brigadier.context.CommandContext;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RegisterClientCommandsEvent;
import net.neoforged.neoforge.common.NeoForge;
import org.patryk3211.powergrid.electricity.wire.BaseWireEntity;
import org.patryk3211.powergrid.electricity.wire.BlockWireEndpoint;
import org.patryk3211.powergrid.electricity.wire.HangingWireEntity;
import org.patryk3211.powergrid.electricity.wire.IWireEndpoint;

/**
 * Client-only diagnostics for ghost wires: {@code /cinderwiresclient} lists every Power Grid wire entity the
 * client knows (with its ends and the block there) and every entity whose box the view ray passes through.
 */
public final class WireDebugCommand {
    private WireDebugCommand() {}

    public static void init() {
        NeoForge.EVENT_BUS.addListener((RegisterClientCommandsEvent e) ->
                e.getDispatcher().register(Commands.literal("cinderwiresclient").executes(WireDebugCommand::run)
                        .then(Commands.literal("remove").executes(WireDebugCommand::remove))));
    }

    private static int run(CommandContext<CommandSourceStack> ctx) {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        ClientLevel level = mc.level;
        if (player == null || level == null) return 0;
        int wires = 0;
        for (Entity e : level.entitiesForRendering()) {
            if (!(e instanceof BaseWireEntity w)) continue;
            wires++;
            String extra = "";
            if (w instanceof HangingWireEntity h) {
                extra = " t1=" + vec(h.terminalPos1) + " t2=" + vec(h.terminalPos2) + " curve=" + (h.curveParams != null);
            }
            say(player, ChatFormatting.YELLOW, e.getClass().getSimpleName() + " #" + e.getId() + " item=" + item(w)
                    + " pos=" + vec(e.position()) + " removed=" + e.isRemoved() + extra);
            say(player, ChatFormatting.GRAY, "  E1 " + end(level, w.getEndpoint1()) + " | E2 " + end(level, w.getEndpoint2()));
        }
        say(player, ChatFormatting.GOLD, "Power Grid wire entities on this client (whole world): " + wires + " of " + level.getEntityCount() + " entities");

        Vec3 eye = player.getEyePosition();
        Vec3 far = eye.add(player.getLookAngle().scale(64));
        int hits = 0;
        for (Entity e : level.entitiesForRendering()) {
            if (e == player) continue;
            AABB box = e.getBoundingBoxForCulling();
            if (box.contains(eye) || box.clip(eye, far).isPresent()) {
                hits++;
                ResourceLocation id = BuiltInRegistries.ENTITY_TYPE.getKey(e.getType());
                say(player, ChatFormatting.AQUA, "in view: " + id + " (" + e.getClass().getName() + ") #" + e.getId() + " pos=" + vec(e.position()));
            }
        }
        say(player, ChatFormatting.GOLD, "Entities along your view (64 blocks): " + hits);
        return wires;
    }

    /** Drops the wire entities your view ray passes through from the client world only (ghosts). */
    private static int remove(CommandContext<CommandSourceStack> ctx) {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        ClientLevel level = mc.level;
        if (player == null || level == null) return 0;
        Vec3 eye = player.getEyePosition();
        Vec3 far = eye.add(player.getLookAngle().scale(64));
        java.util.List<Entity> hit = new java.util.ArrayList<>();
        for (Entity e : level.entitiesForRendering()) {
            if (!(e instanceof BaseWireEntity)) continue;
            AABB box = e.getBoundingBox().inflate(0.5);
            if (box.contains(eye) || box.clip(eye, far).isPresent()) { hit.add(e); continue; }
            // Fallback (wires inside a Sable sub-level have their entity box elsewhere): the drawn span near you.
            if (e instanceof HangingWireEntity h && h.terminalPos1 != null && h.terminalPos2 != null
                    && segmentDistance(player.position(), h.terminalPos1, h.terminalPos2) < 8) hit.add(e);
        }
        for (Entity e : hit) {
            say(player, ChatFormatting.GOLD, "Removed client-side wire #" + e.getId() + " at " + vec(e.position()));
            level.removeEntity(e.getId(), Entity.RemovalReason.DISCARDED);
        }
        if (hit.isEmpty()) say(player, ChatFormatting.RED, "No wire entity along your view.");
        return hit.size();
    }

    private static double segmentDistance(Vec3 p, Vec3 a, Vec3 b) {
        Vec3 ab = b.subtract(a);
        double len2 = ab.lengthSqr();
        double t = len2 < 1e-6 ? 0 : Math.max(0, Math.min(1, p.subtract(a).dot(ab) / len2));
        return a.add(ab.scale(t)).distanceTo(p);
    }

    private static String item(BaseWireEntity w) {
        return w.getItem() == null ? "?" : BuiltInRegistries.ITEM.getKey(w.getItem()).toString();
    }

    private static String end(ClientLevel level, IWireEndpoint endpoint) {
        if (endpoint == null) return "none";
        if (!(endpoint instanceof BlockWireEndpoint b) || b.getPos() == null) return endpoint.type().name();
        BlockPos p = b.getPos();
        String block = level.hasChunkAt(p) ? BuiltInRegistries.BLOCK.getKey(level.getBlockState(p).getBlock()).toString() : "unloaded";
        return p.toShortString() + " t" + b.getTerminal() + " = " + block;
    }

    private static String vec(Vec3 v) {
        return v == null ? "null" : String.format("%.1f %.1f %.1f", v.x, v.y, v.z);
    }

    private static void say(LocalPlayer player, ChatFormatting color, String text) {
        player.displayClientMessage(Component.literal(text).withStyle(color), false);
    }
}
