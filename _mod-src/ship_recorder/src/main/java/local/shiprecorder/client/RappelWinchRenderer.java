package local.shiprecorder.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.ryanhcode.sable.Sable;
import dev.ryanhcode.sable.sublevel.ClientSubLevel;
import local.shiprecorder.RappelWinchBlockEntity;
import local.shiprecorder.ShipRecorder;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaterniond;
import org.joml.Quaternionf;

/** Draws the rope. It hangs straight down in the world, however the ship is tilted. */
public class RappelWinchRenderer implements BlockEntityRenderer<RappelWinchBlockEntity> {
    private static final ResourceLocation ROPE = ResourceLocation.fromNamespaceAndPath(ShipRecorder.ID, "textures/block/rappel_rope.png");
    private static final float HALF_WIDTH = 1.0F / 16.0F;

    @Override
    public void render(RappelWinchBlockEntity winch, float partialTick, PoseStack poseStack, MultiBufferSource buffers, int light, int overlay) {
        double length = winch.rope(partialTick);
        if (length < 0.02 || winch.getLevel() == null) {
            return;
        }
        BlockPos pos = winch.getBlockPos();
        Vec3 start = winch.ropeStart();
        ClientSubLevel ship = Sable.HELPER.getContainingClient(winch);
        Vec3 worldStart = start;
        poseStack.pushPose();
        poseStack.translate(start.x - pos.getX(), start.y - pos.getY(), start.z - pos.getZ());
        if (ship != null) {
            worldStart = ship.renderPose().transformPosition(start);
            poseStack.mulPose(new Quaternionf(new Quaterniond(ship.renderPose().orientation()).conjugate()));
        }
        VertexConsumer buffer = buffers.getBuffer(RenderType.entityCutoutNoCull(ROPE));
        // one piece per block, so that the rope is lit where it is
        for (double y = 0.0; y < length; y += 1.0) {
            float from = (float) y;
            float to = (float) Math.min(length, y + 1.0);
            int here = LevelRenderer.getLightColor(winch.getLevel(), BlockPos.containing(worldStart.x, worldStart.y - from - 0.5, worldStart.z));
            piece(poseStack.last(), buffer, from, to, here);
        }
        poseStack.popPose();
    }

    private static void piece(PoseStack.Pose pose, VertexConsumer buffer, float from, float to, int light) {
        float w = HALF_WIDTH;
        side(pose, buffer, -w, -w, w, -w, from, to, light, 0, -1);
        side(pose, buffer, w, -w, w, w, from, to, light, 1, 0);
        side(pose, buffer, w, w, -w, w, from, to, light, 0, 1);
        side(pose, buffer, -w, w, -w, -w, from, to, light, -1, 0);
    }

    private static void side(PoseStack.Pose pose, VertexConsumer buffer, float x1, float z1, float x2, float z2, float from, float to, int light, float nx, float nz) {
        float v = to - from;
        vertex(pose, buffer, x1, -from, z1, 0.0F, 0.0F, light, nx, nz);
        vertex(pose, buffer, x1, -to, z1, 0.0F, v, light, nx, nz);
        vertex(pose, buffer, x2, -to, z2, 0.125F, v, light, nx, nz);
        vertex(pose, buffer, x2, -from, z2, 0.125F, 0.0F, light, nx, nz);
    }

    private static void vertex(PoseStack.Pose pose, VertexConsumer buffer, float x, float y, float z, float u, float v, int light, float nx, float nz) {
        buffer.addVertex(pose, x, y, z).setColor(-1).setUv(u, v).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(pose, nx, 0.0F, nz);
    }

    @Override
    public AABB getRenderBoundingBox(RappelWinchBlockEntity winch) {
        return new AABB(winch.getBlockPos()).inflate(2.0 + winch.rope(1.0F));
    }

    @Override
    public boolean shouldRenderOffScreen(RappelWinchBlockEntity winch) {
        return true;
    }

    @Override
    public int getViewDistance() {
        return 256;
    }
}
