package local.cinderarms.mixin;

import io.redspace.irons_artifice.client.gun.AttachmentGeoRenderer;
import io.redspace.irons_artifice.client.gun.AttachmentRenderableRegistry;
import io.redspace.irons_artifice.client.gun.GunInHandRenderer;
import java.util.Optional;
import local.cinderarms.client.VetterliScope;
import net.minecraft.resources.ResourceLocation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/** Vetterli, Vetterli Cyclone, Mosin-Nagant, Avtomat, Ranger und Frontier bekommen das Scope mit eigener Halterung, alle anderen Waffen behalten das von Iron's. */
@Mixin(value = GunInHandRenderer.class, remap = false)
public abstract class ScopeMountMixin {
    @Redirect(method = "handleAttachmentRendering", at = @At(value = "INVOKE",
            target = "Lio/redspace/irons_artifice/client/gun/AttachmentRenderableRegistry;get(Lnet/minecraft/resources/ResourceLocation;)Ljava/util/Optional;"))
    private Optional<AttachmentGeoRenderer> cinder_arms$vetterliScope(ResourceLocation id) {
        Optional<AttachmentGeoRenderer> own = VetterliScope.rendererFor(((GunInHandRenderer) (Object) this).getCurrentItemStack(), id);
        return own.isPresent() ? own : AttachmentRenderableRegistry.get(id);
    }
}
