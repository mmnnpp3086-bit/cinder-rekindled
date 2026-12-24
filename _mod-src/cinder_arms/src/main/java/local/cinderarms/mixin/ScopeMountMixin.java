package local.cinderarms.mixin;

import io.redspace.irons_artifice.client.gun.AttachmentGeoRenderer;
import io.redspace.irons_artifice.client.gun.AttachmentRenderableRegistry;
import io.redspace.irons_artifice.client.gun.GunInHandRenderer;
import java.util.Optional;
import local.cinderarms.client.EmberSightRenderer;
import local.cinderarms.client.GallupSuppressor;
import local.cinderarms.client.VetterliScope;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/** Vetterli, Vetterli Cyclone, Mosin-Nagant, Avtomat, Ranger, Frontier, Gerät 06, Berthier (auch Chauchat), Chauchat, PPR und Lercker bekommen das Scope mit eigener Halterung, die Gallup zwei Schalldämpfer, alle anderen Waffen behalten die Aufsätze von Iron's. */
@Mixin(value = GunInHandRenderer.class, remap = false)
public abstract class ScopeMountMixin {
    @Redirect(method = "handleAttachmentRendering", at = @At(value = "INVOKE",
            target = "Lio/redspace/irons_artifice/client/gun/AttachmentRenderableRegistry;get(Lnet/minecraft/resources/ResourceLocation;)Ljava/util/Optional;"))
    private Optional<AttachmentGeoRenderer> cinder_arms$vetterliScope(ResourceLocation id) {
        ItemStack gun = ((GunInHandRenderer) (Object) this).getCurrentItemStack();
        Optional<AttachmentGeoRenderer> own = VetterliScope.rendererFor(gun, id).or(() -> GallupSuppressor.rendererFor(gun, id)).or(() -> EmberSightRenderer.rendererFor(gun, id));
        return own.isPresent() ? own : AttachmentRenderableRegistry.get(id);
    }
}
