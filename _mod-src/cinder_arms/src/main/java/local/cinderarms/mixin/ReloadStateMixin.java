package local.cinderarms.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import io.redspace.irons_artifice.data.ReloadCueStack;
import io.redspace.irons_artifice.item.ReloadState;
import io.redspace.irons_artifice.item.TopLoadConfig;
import local.cinderarms.AvtomatReload;
import local.cinderarms.MosinReload;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

@Mixin(value = ReloadState.class, remap = false)
public abstract class ReloadStateMixin {
    /** Volles Nachladen (Iron's übergibt dann kein TopLoadConfig): die Mosin-Nagant nimmt den Ladestreifen. */
    @ModifyVariable(method = "start", at = @At("HEAD"), argsOnly = true)
    private static TopLoadConfig cinder_arms$stripperClip(TopLoadConfig topLoad, ItemStack stack) {
        return MosinReload.skipFor(stack, topLoad);
    }

    /** Avtomat: die Dauer hängt von Ladestreifen und einzelnen Patronen ab. */
    @ModifyVariable(method = "start", at = @At("HEAD"), argsOnly = true, ordinal = 0)
    private static int cinder_arms$avtomatTime(int ticks, ItemStack stack, int ticksArg, double speed, int rounds) {
        return AvtomatReload.isAvtomat(stack) ? AvtomatReload.ticks(rounds) : ticks;
    }

    /** Avtomat: Sounds passend zur Animation dieser Patronenzahl. */
    @ModifyExpressionValue(method = "tickReload", at = @At(value = "INVOKE",
            target = "Lio/redspace/irons_artifice/gun/GunProfile;reloadCues()Lio/redspace/irons_artifice/data/ReloadCueStack;"))
    private static ReloadCueStack cinder_arms$avtomatCues(ReloadCueStack cues, @Local(argsOnly = true) ItemStack stack) {
        ReloadState state = ReloadState.get(stack);
        return state != null && AvtomatReload.isAvtomat(stack) ? AvtomatReload.cues(state.roundsToLoad()) : cues;
    }
}
