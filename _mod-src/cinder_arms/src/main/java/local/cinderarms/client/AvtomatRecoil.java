package local.cinderarms.client;

import io.redspace.irons_artifice.client.RecoilManager;
import io.redspace.irons_artifice.gun.ShotProfile;
import io.redspace.irons_artifice.item.GunItem;
import local.cinderarms.AvtomatBurst;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.common.NeoForge;

/** Kamera-Rückstoß für den zweiten und dritten Schuss der Salve; die Schüsse selbst feuert der Server (AvtomatBurst). */
public final class AvtomatRecoil {
    private static ShotProfile profile;
    private static int slot, shot, wait;

    private AvtomatRecoil() {}

    public static void register() {
        NeoForge.EVENT_BUS.addListener(AvtomatRecoil::onClientTick);
    }

    /** Nach dem ersten Schuss, dessen Rückstoß Iron's schon angewendet hat. */
    public static void begin(ShotProfile first, LocalPlayer player) {
        profile = first;
        slot = player.getInventory().selected;
        shot = 1;
        wait = AvtomatBurst.INTERVAL;
    }

    private static void onClientTick(ClientTickEvent.Post event) {
        if (profile == null || Minecraft.getInstance().isPaused()) return;
        LocalPlayer player = Minecraft.getInstance().player;
        ItemStack held = player == null ? ItemStack.EMPTY : player.getMainHandItem();
        int left = profile.magazineContents().count() - shot;
        if (left <= 0 || !player.isAlive() || player.getInventory().selected != slot || !held.is(profile.itemStack().getItem()) || GunItem.isReloading(held)) {
            profile = null;
            return;
        }
        if (--wait > 0) return;
        // Iron's leitet die seitliche Richtung aus der Zahl der Patronen ab, wie auf dem Server
        RecoilManager.applyRecoil(new ShotProfile(profile.itemStack(), profile.gun(), profile.magazineContents().with(left), profile.components()));
        wait = AvtomatBurst.INTERVAL;
        if (++shot >= AvtomatBurst.SHOTS) profile = null;
    }
}
