package local.cinder.client;

import com.mojang.blaze3d.vertex.PoseStack;
import local.cinder.Cinder;
import local.cinder.GunTraderEntity;
import net.minecraft.client.model.VillagerModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.client.renderer.entity.layers.CrossedArmsItemLayer;
import net.minecraft.resources.ResourceLocation;

/** Vanilla villager model and scale with the Gun Trader texture; a held item lies in the crossed arms. */
public class GunTraderRenderer extends MobRenderer<GunTraderEntity, VillagerModel<GunTraderEntity>> {
    private static final ResourceLocation TEXTURE =
            ResourceLocation.fromNamespaceAndPath(Cinder.MOD_ID, "textures/entity/gun_trader.png");

    public GunTraderRenderer(EntityRendererProvider.Context context) {
        super(context, new VillagerModel<>(context.bakeLayer(ModelLayers.VILLAGER)), 0.5f);
        addLayer(new CrossedArmsItemLayer<>(this, context.getItemInHandRenderer()));
    }

    @Override
    public ResourceLocation getTextureLocation(GunTraderEntity entity) {
        return TEXTURE;
    }

    @Override
    protected void scale(GunTraderEntity entity, PoseStack pose, float partialTick) {
        pose.scale(0.9375f, 0.9375f, 0.9375f);
    }
}
