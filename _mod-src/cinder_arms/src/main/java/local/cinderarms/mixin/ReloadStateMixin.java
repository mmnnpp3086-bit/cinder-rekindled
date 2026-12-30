package local.cinderarms.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.sugar.Local;
import io.redspace.irons_artifice.data.ReloadCueStack;
import io.redspace.irons_artifice.item.GunItem;
import io.redspace.irons_artifice.item.ReloadState;
import io.redspace.irons_artifice.item.TopLoadConfig;
import local.cinderarms.AvtomatReload;
import local.cinderarms.BerthierReload;
import local.cinderarms.DolchReload;
import local.cinderarms.MosinReload;
import local.cinderarms.StagedReload;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

@Mixin(value = ReloadState.class, remap = false)
public abstract class ReloadStateMixin {
    /** Patronen in dem Moment laden, in dem sie in der Animation hineinkommen, nicht erst am Ende (StagedReload). */
    @WrapMethod(method = "tickReload")
    private static ReloadState cinder_arms$loadInStages(ItemStack stack, GunItem gun, Entity owner, Operation<ReloadState> original) {
        ReloadState before = ReloadState.get(stack);
        ReloadState finished = original.call(stack, gun, owner);
        return before == null || owner.level().isClientSide() ? finished : StagedReload.afterTick(stack, owner, before, finished);
    }

    /** Volles Nachladen (Iron's übergibt dann kein TopLoadConfig): Mosin-Nagant, Berthier und Dolch 96 nehmen den Ladestreifen. */
    @ModifyVariable(method = "start", at = @At("HEAD"), argsOnly = true)
    private static TopLoadConfig cinder_arms$stripperClip(TopLoadConfig topLoad, ItemStack stack) {
        return DolchReload.skipFor(stack, MosinReload.skipFor(stack, BerthierReload.skipFor(stack, topLoad)));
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
