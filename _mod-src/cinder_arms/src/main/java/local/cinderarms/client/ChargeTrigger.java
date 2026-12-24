package local.cinderarms.client;

import io.redspace.irons_artifice.client.RecoilManager;
import io.redspace.irons_artifice.data.FireMode;
import io.redspace.irons_artifice.gun.ShotProfile;
import io.redspace.irons_artifice.item.FireDelayState;
import io.redspace.irons_artifice.item.GunItem;
import io.redspace.irons_artifice.item.GunplayManager;
import local.artificesprintpose.SprintPoseState;
import local.cinderarms.ChargeInputPayload;
import local.cinderarms.ChargeShot;
import local.cinderarms.Geraet06Item;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.network.PacketDistributor;
import software.bernie.geckolib.animatable.GeoItem;

/**
 * Abzug der Gerät 06: halten lädt auf, loslassen schießt (mixin/ChargeTriggerMixin ruft das jeden Tick auf). Slotwechsel, Nachladen,
 * gesenkte Waffe, Sprinten, ein offenes Menü und Tod brechen ab; danach muss der Abzug neu gedrückt werden.
 * Mit dem Mechanical Repeater schießt sie wie jede andere Waffe automatisch, ohne Aufladen.
 */
public final class ChargeTrigger {
    private static final boolean SPRINT_POSE = ModList.get().isLoaded("artifice_sprint_pose");

    /** Gedrückt, aber das Aufladen hat noch nicht angefangen (Feuerpause, Waffe kommt gerade erst hoch). */
    private static boolean armed;
    private static boolean charging;
    private static int sequence;
    private static LocalPlayer owner;
    private static Level level;
    private static int slot;
    private static long gun, started;
    /** Taste seit dem letzten Tick gedrückt, auch wenn sie schon wieder oben ist. */
    private static boolean clicked;

    private ChargeTrigger() {}

    public static void register() {
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, ChargeTrigger::onAttackKey);
    }

    private static void onAttackKey(InputEvent.InteractionKeyMappingTriggered event) {
        if (event.isAttack()) clicked = true;
    }

    /** Neuer Druck auf den Abzug. True: das Aufladen übernimmt, Iron's schießt nicht selbst. */
    public static boolean press(ShotProfile profile, LocalPlayer player) {
        if (!chargeable(profile, player)) return false;
        if (!ReloadAbort.blocksFire(player, InteractionHand.MAIN_HAND)) arm(player);
        return true;
    }

    /** Leeres Magazin und Nachladen laufen wie bei jeder Waffe. */
    private static boolean chargeable(ShotProfile profile, LocalPlayer player) {
        ItemStack stack = profile.itemStack();
        return Geraet06Item.isGeraet(stack) && profile.fireMode() == FireMode.SEMI && !player.isSpectator() && !GunItem.isReloading(stack)
                && !GunItem.getMagazine(stack).isEmpty() && player.connection.hasChannel(ChargeInputPayload.TYPE);
    }

    private static void arm(LocalPlayer player) {
        armed = true;
        owner = player;
        level = player.level();
        slot = player.getInventory().selected;
        gun = GeoItem.getId(player.getMainHandItem());
    }

    /** Jeden Tick, nachdem Iron's den Abzug abgefragt hat. */
    public static void tick(Minecraft minecraft, LocalPlayer player, boolean held) {
        boolean tapped = clicked && !held;
        clicked = false;
        if (!armed && !charging) {
            if (!tapped || !Geraet06Item.isGeraet(player.getMainHandItem()) || minecraft.screen != null || !minecraft.mouseHandler.isMouseGrabbed()
                    || !chargeable(compose(player), player) || ReloadAbort.keyFiresOffhand(player) || ReloadAbort.blocksFire(player, InteractionHand.MAIN_HAND)) return;
            arm(player);
        }
        boolean interrupted = interrupted(minecraft, player);
        boolean blocked = SPRINT_POSE && Sprinting.blocksFire();
        if (charging) {
            if (interrupted || blocked) abort();
            else if (!held && !ReloadAbort.triggerStillHeld(player)) release(player);
            return;
        }
        if (interrupted) {
            armed = false;
            return;
        }
        if (!blocked && !FireDelayState.isActive(player, player.getMainHandItem()) && !ReloadAbort.blocksFire(player, InteractionHand.MAIN_HAND)) {
            begin(player);
            if (!held) release(player);
        } else if (!held) {
            armed = false;
        }
    }

    private static boolean interrupted(Minecraft minecraft, LocalPlayer player) {
        ItemStack stack = player.getMainHandItem();
        return minecraft.screen != null || !minecraft.mouseHandler.isMouseGrabbed() || player != owner || player.level() != level
                || !player.isAlive() || player.isSpectator() || player.getInventory().selected != slot
                || !Geraet06Item.isGeraet(stack) || GeoItem.getId(stack) != gun || GunItem.isReloading(stack) || GunItem.getMagazine(stack).isEmpty();
    }

    private static void begin(LocalPlayer player) {
        armed = false;
        charging = true;
        started = Util.getMillis();
        send(ChargeInputPayload.Action.START, ++sequence, Vec3.ZERO);
        ChargeVisuals.start(player.getId(), gun, 0, true, player.position());
    }

    private static void release(LocalPlayer player) {
        ShotProfile profile = compose(player);
        if (!GunplayManager.tryFire(player, player.getLookAngle()).fired()) {
            abort();
            return;
        }
        charging = false;
        send(ChargeInputPayload.Action.RELEASE, sequence, player.getLookAngle());
        RecoilManager.applyRecoil(profile);
        ChargeVisuals.fired(player.getId(), gun, (float) ChargeShot.charge((int) (Util.getMillis() - started)));
    }

    private static void abort() {
        charging = false;
        if (Minecraft.getInstance().getConnection() != null) send(ChargeInputPayload.Action.ABORT, sequence, Vec3.ZERO);
        ChargeVisuals.aborted(owner.getId());
    }

    /** Der Server hat dieses Aufladen beendet. */
    static void endedByServer(int which) {
        if (!charging || which != sequence) return;
        charging = false;
        ChargeVisuals.aborted(owner.getId());
    }

    /** Welt verlassen. */
    static void reset() {
        armed = charging = clicked = false;
        owner = null;
        level = null;
    }

    private static ShotProfile compose(LocalPlayer player) {
        ItemStack stack = player.getMainHandItem();
        return GunplayManager.compose(player, ((GunItem) stack.getItem()).getGun(), stack);
    }

    private static void send(ChargeInputPayload.Action action, int which, Vec3 direction) {
        PacketDistributor.sendToServer(new ChargeInputPayload(action, which, direction));
    }

    /** Nur geladen, wenn artifice_sprint_pose da ist. */
    private static final class Sprinting {
        static boolean blocksFire() {
            return SprintPoseState.shouldBlockFire();
        }
    }
}
