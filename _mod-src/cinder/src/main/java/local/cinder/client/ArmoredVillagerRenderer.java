package local.cinder.client;

import com.mojang.blaze3d.vertex.PoseStack;
import local.cinder.ArmoredVillagerEntity;
import local.cinder.Cinder;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.client.renderer.entity.layers.ItemInHandLayer;
import net.minecraft.resources.ResourceLocation;

/** One renderer per shirt colour (four teams + neutral gray); only the texture differs. */
public class ArmoredVillagerRenderer extends MobRenderer<ArmoredVillagerEntity, ArmoredVillagerModel> {
    private final ResourceLocation texture;

    public ArmoredVillagerRenderer(EntityRendererProvider.Context context, String color) {
        super(context, new ArmoredVillagerModel(context.bakeLayer(ArmoredVillagerModel.LAYER)), 0.5f);
        this.texture = ResourceLocation.fromNamespaceAndPath(Cinder.MOD_ID,
                "textures/entity/armored_villager_" + color + ".png");
        addLayer(new ItemInHandLayer<>(this, context.getItemInHandRenderer()));
    }

    @Override
    public ResourceLocation getTextureLocation(ArmoredVillagerEntity entity) {
        return texture;
    }

    @Override
    protected void scale(ArmoredVillagerEntity entity, PoseStack pose, float partialTick) {
        pose.scale(0.9375f, 0.9375f, 0.9375f);
    }
}
