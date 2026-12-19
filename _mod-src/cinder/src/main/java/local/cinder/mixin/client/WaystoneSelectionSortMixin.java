package local.cinder.mixin.client;

import local.cinder.CinderTeam;
import net.blay09.mods.waystones.api.Waystone;
import net.blay09.mods.waystones.client.gui.screen.WaystoneSelectionScreenBase;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.Comparator;
import java.util.Locale;

/**
 * Waystone list order, whatever sort mode the player picked: own team waystone first,
 * "Guilde Craine" second, then the normal sorting.
 */
@Mixin(value = WaystoneSelectionScreenBase.class, remap = false)
public abstract class WaystoneSelectionSortMixin {
    private static final String CINDER$PINNED_SECOND = "guilde craine";

    @Inject(method = "getSorting", at = @At("RETURN"), cancellable = true)
    private void cinder$pinTeamWaystones(CallbackInfoReturnable<Comparator<Waystone>> cir) {
        Comparator<Waystone> pinned = Comparator.comparingInt(WaystoneSelectionSortMixin::cinder$rank);
        Comparator<Waystone> original = cir.getReturnValue();
        cir.setReturnValue(original != null ? pinned.thenComparing(original) : pinned);
    }

    private static int cinder$rank(Waystone waystone) {
        String name = waystone.getName().getString().trim();
        CinderTeam own = CinderTeam.of(Minecraft.getInstance().player);
        CinderTeam named = CinderTeam.byTeamName(name);
        if (named != null && (own == null || named == own)) return 0;
        if (name.toLowerCase(Locale.ROOT).equals(CINDER$PINNED_SECOND)) return 1;
        return 2;
    }
}
