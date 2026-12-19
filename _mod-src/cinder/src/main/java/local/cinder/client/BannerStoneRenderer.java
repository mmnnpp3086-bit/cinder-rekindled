package local.cinder.client;

import com.mojang.blaze3d.vertex.PoseStack;
import local.cinder.BannerStoneBlock;
import local.cinder.BannerStoneBlockEntity;
import local.cinder.CinderTeam;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BeaconRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Team-coloured beacon beam above a Banner Stone captured by a team; goes through all blocks. */
public class BannerStoneRenderer implements BlockEntityRenderer<BannerStoneBlockEntity> {
    public BannerStoneRenderer(BlockEntityRendererProvider.Context context) {}

    @Override
    public void render(BannerStoneBlockEntity be, float partialTick, PoseStack poseStack, MultiBufferSource buffer,
                       int packedLight, int packedOverlay) {
        Level level = be.getLevel();
        if (level == null) return;
        CinderTeam owner = BannerStoneBlock.owner(level, be.getBlockPos());
        if (owner == null) return;
        BeaconRenderer.renderBeaconBeam(poseStack, buffer, BeaconRenderer.BEAM_LOCATION, partialTick, 1.0f,
                level.getGameTime(), 1, BeaconRenderer.MAX_RENDER_Y, owner.dyeColor().getTextureDiffuseColor(),
                0.2f, 0.25f);
    }

    @Override
    public boolean shouldRenderOffScreen(BannerStoneBlockEntity be) {
        return true;
    }

    @Override
    public int getViewDistance() {
        return 256;
    }

    @Override
    public boolean shouldRender(BannerStoneBlockEntity be, Vec3 cameraPos) {
        return Vec3.atCenterOf(be.getBlockPos()).multiply(1, 0, 1)
                .closerThan(cameraPos.multiply(1, 0, 1), getViewDistance());
    }

    @Override
    public AABB getRenderBoundingBox(BannerStoneBlockEntity be) {
        return AABB.INFINITE;
    }
}
