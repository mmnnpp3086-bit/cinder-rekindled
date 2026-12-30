package local.cinderarms.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import io.redspace.irons_artifice.menu.GunContainer;
import io.redspace.irons_artifice.modifier.ModifierItem;
import io.redspace.irons_artifice.modifier.modifiers.SuppressorAttachmentModifier;
import local.cinderarms.AvtomatReload;
import local.cinderarms.CinderArms;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

/** Regeln, welcher Modifier auf welche Waffe passt. Gilt nur beim Einsetzen, schon Eingebautes bleibt drin. */
@Mixin(value = GunContainer.class, remap = false)
public abstract class GunContainerMixin {
    /** Diese Aufsätze schließen sich gegenseitig aus (data/cinder_arms/tags/item/exclusive_aim_modifiers.json). */
    @Unique
    private static final TagKey<Item> cinder_arms$EXCLUSIVE_AIM_MODIFIERS =
            TagKey.create(Registries.ITEM, ResourceLocation.fromNamespaceAndPath("cinder_arms", "exclusive_aim_modifiers"));

    /** Auf den Avtomat passt kein Schalldämpfer, die VSS hat ihn schon eingebaut. */
    @ModifyReturnValue(method = "canPlaceItem", at = @At("RETURN"))
    private boolean cinder_arms$noSuppressorOnAvtomat(boolean allowed, int slot, ItemStack modifier) {
        return allowed && !(modifier.getItem() instanceof ModifierItem item && item.getModifier() instanceof SuppressorAttachmentModifier
                && (AvtomatReload.isAvtomat(((GunContainer) (Object) this).getGunStack()) || ((GunContainer) (Object) this).getGunStack().is(CinderArms.VSS.get())));
    }

    /** Höchstens einer aus Ember Sight, Scope und Grip-Hold Stabilization; im selben Slot tauschen geht. */
    @ModifyReturnValue(method = "canPlaceItem", at = @At("RETURN"))
    private boolean cinder_arms$oneAimModifier(boolean allowed, int slot, ItemStack modifier) {
        if (!allowed || !modifier.is(cinder_arms$EXCLUSIVE_AIM_MODIFIERS)) return allowed;
        GunContainer container = (GunContainer) (Object) this;
        for (int i = 0; i < container.getContainerSize(); i++) {
            if (i != slot && container.getItem(i).is(cinder_arms$EXCLUSIVE_AIM_MODIFIERS)) return false;
        }
        return true;
    }
}
