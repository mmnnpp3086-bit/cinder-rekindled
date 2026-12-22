package local.cinderarms.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import io.redspace.irons_artifice.menu.GunContainer;
import io.redspace.irons_artifice.modifier.ModifierItem;
import io.redspace.irons_artifice.modifier.modifiers.SuppressorAttachmentModifier;
import local.cinderarms.AvtomatReload;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Auf den Avtomat passt kein Schalldämpfer. */
@Mixin(value = GunContainer.class, remap = false)
public abstract class GunContainerMixin {
    @ModifyReturnValue(method = "canPlaceItem", at = @At("RETURN"))
    private boolean cinder_arms$noSuppressorOnAvtomat(boolean allowed, int slot, ItemStack modifier) {
        return allowed && !(modifier.getItem() instanceof ModifierItem item && item.getModifier() instanceof SuppressorAttachmentModifier
                && AvtomatReload.isAvtomat(((GunContainer) (Object) this).getGunStack()));
    }
}
