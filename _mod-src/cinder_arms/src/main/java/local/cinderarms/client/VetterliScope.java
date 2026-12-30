package local.cinderarms.client;

import io.redspace.irons_artifice.IronsArtifice;
import io.redspace.irons_artifice.client.gun.AttachmentGeoRenderer;
import io.redspace.irons_artifice.client.gun.SimpleItemGeoModel;
import java.util.Optional;
import local.cinderarms.CinderArms;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import software.bernie.geckolib.animatable.GeoAnimatable;

/** Iron's Scope mit auseinandergezogenen Streben (geo/item/vetterli_scope.geo.json), Textur bleibt die von Iron's. */
public final class VetterliScope {
    private static final ResourceLocation SCOPE = IronsArtifice.id("spyglass_scope");
    private static final ResourceLocation MODEL = ResourceLocation.fromNamespaceAndPath(CinderArms.MODID, "geo/item/vetterli_scope.geo.json");
    private static AttachmentGeoRenderer renderer;

    private VetterliScope() {}

    public static Optional<AttachmentGeoRenderer> rendererFor(ItemStack gun, ResourceLocation attachment) {
        if (gun == null || !SCOPE.equals(attachment) || !(gun.is(CinderArms.VETTERLI_71.get()) || gun.is(CinderArms.VETTERLI_71_CYCLONE.get())
                || gun.is(CinderArms.MOSIN_NAGANT.get()) || gun.is(CinderArms.AVTOMAT.get())
                || gun.is(CinderArms.RANGER_73.get()) || gun.is(CinderArms.FRONTIER_73C.get())
                || gun.is(CinderArms.GERAET_06.get()) || gun.is(CinderArms.CHAUCHAT.get())
                || gun.is(CinderArms.BERTHIER.get()) || gun.is(CinderArms.BERTHIER_CHAUCHAT.get())
                || gun.is(CinderArms.PPR.get()) || gun.is(CinderArms.LERCKER.get())
                || gun.is(CinderArms.PPR_CUTTER.get()) || gun.is(CinderArms.LERCKER_ELITE.get()))) return Optional.empty();
        if (renderer == null) {
            renderer = new AttachmentGeoRenderer(new SimpleItemGeoModel<GeoAnimatable>("irons_artifice", "spyglass_scope", "model/spyglass_scope", "empty") {
                @Override
                public ResourceLocation getModelResource(GeoAnimatable animatable) {
                    return MODEL;
                }
            });
        }
        return Optional.of(renderer);
    }
}
