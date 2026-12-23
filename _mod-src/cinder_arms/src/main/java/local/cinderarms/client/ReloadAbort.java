package local.cinderarms.client;

import io.redspace.irons_artifice.item.ReloadState;
import local.cinderarms.AbortReloadPayload;
import local.cinderarms.StagedReload;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.InteractionHand;
import net.neoforged.neoforge.network.PacketDistributor;

/** Abzug beim Nachladen: der eigene Client beendet das Nachladen sofort, damit der Schuss ohne Verzögerung rausgeht. */
public final class ReloadAbort {
    private ReloadAbort() {}

    public static boolean possible(LocalPlayer player, InteractionHand hand) {
        return StagedReload.canAbort(player.getItemInHand(hand)) && player.connection.hasChannel(AbortReloadPayload.TYPE);
    }

    /** Direkt vor dem Schuss. Die Animation bricht der Server ab, dann geht sie ohne Lücke in die Feuer-Animation über. */
    public static void abort(LocalPlayer player, InteractionHand hand) {
        PacketDistributor.sendToServer(new AbortReloadPayload(hand == InteractionHand.OFF_HAND));
        ReloadState.remove(player.getItemInHand(hand));
    }
}
