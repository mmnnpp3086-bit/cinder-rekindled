package local.cinderarms.client;

import io.redspace.irons_artifice.IronsArtifice;
import io.redspace.irons_artifice.client.gun.AttachmentGeoRenderer;
import io.redspace.irons_artifice.client.gun.SimpleItemGeoModel;
import java.util.Optional;
import local.cinderarms.CanSuppressor;
import local.cinderarms.CinderArms;
import local.cinderarms.GallupItem;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import software.bernie.geckolib.animatable.GeoAnimatable;

/** Schalldämpfer zweimal nebeneinander, einer pro Lauf: Iron's (geo/item/gallup_suppressor.geo.json, Textur bleibt die von Iron's) und Can. */
public final class GallupSuppressor {
    private static final ResourceLocation SUPPRESSOR = IronsArtifice.id("suppressor");
    private static final ResourceLocation MODEL = ResourceLocation.fromNamespaceAndPath(CinderArms.MODID, "geo/item/gallup_suppressor.geo.json");
    private static AttachmentGeoRenderer renderer, canRenderer;

    private GallupSuppressor() {}

    public static Optional<AttachmentGeoRenderer> rendererFor(ItemStack gun, ResourceLocation attachment) {
        if (gun != null && CanSuppressor.ID.equals(attachment) && GallupItem.isGallup(gun)) {
            if (canRenderer == null) {
                canRenderer = new AttachmentGeoRenderer(new SimpleItemGeoModel<>(CinderArms.MODID, "can_suppressor_gallup", "model/can_suppressor_gallup", "empty"));
            }
            return Optional.of(canRenderer);
        }
        if (gun == null || !SUPPRESSOR.equals(attachment) || !GallupItem.isGallup(gun)) return Optional.empty();
        if (renderer == null) {
            renderer = new AttachmentGeoRenderer(new SimpleItemGeoModel<GeoAnimatable>("irons_artifice", "suppressor", "model/suppressor", "empty") {
                @Override
                public ResourceLocation getModelResource(GeoAnimatable animatable) {
                    return MODEL;
                }
            });
        }
        return Optional.of(renderer);
    }
}
