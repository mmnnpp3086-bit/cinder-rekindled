package local.artificesprintpose;

import io.redspace.irons_artifice.client.Keybinds;
import io.redspace.irons_artifice.item.GunItem;
import io.redspace.irons_artifice.network.packets.ServerboundOpenModifierMenuPacket;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * Manual weapon lowering on Iron's "open modifier menu" key (default G).
 * <ul>
 *   <li>Tap: toggle lowered / raised. While lowered (toggle) the gun cannot fire; tap again to raise.</li>
 *   <li>Hold: lower the gun and open the attachment (modifier) screen. The gun stays lowered after
 *       closing the screen until the attack key is pressed, which raises it.</li>
 * </ul>
 * Uses the exact same pose / transition as the sprint lowering (SprintPoseState / ThirdPersonSprintPose).
 * The lowered state is sent to the server (LoweredSync), which shows it to the other players.
 */
public final class WeaponLower {
    public enum Mode { RAISED, TOGGLED, MENU }

    private static Mode mode = Mode.RAISED;

    // key tracking
    private static boolean pendingPress = false;
    private static boolean tracking = false;
    private static boolean wasDown = false;
    private static boolean menuOpened = false;
    private static int heldTicks = 0;
    private static int lastSlot = -1;

    /** Last state sent to the current server; the server assumes "raised" after login. */
    private static boolean lastSent = false;

    private WeaponLower() {}

    public static boolean enabled() {
        return SprintPoseConfig.LOWER_KEY_ENABLED.get();
    }

    /** True while the local player's gun is manually lowered, or the own inventory is open. */
    public static boolean isLowered() {
        if (mode != Mode.RAISED && enabled()) return true;
        LocalPlayer player = Minecraft.getInstance().player;
        return player != null && holdsGun(player) && InventoryLower.isOpen();
    }

    /** Called from the InputHandler mixin whenever Iron's consumes a click of the modifier menu key. */
    public static void onKeyClick() {
        pendingPress = true;
    }

    private static boolean holdsGun(LocalPlayer player) {
        return SprintPoseState.isGun(player.getMainHandItem()) || SprintPoseState.isGun(player.getOffhandItem());
    }

    private static void openMenu(LocalPlayer player) {
        // same check as Iron's InputHandler#tryOpenModifierMenu
        if (player.getMainHandItem().getItem() instanceof GunItem) {
            PacketDistributor.sendToServer(ServerboundOpenModifierMenuPacket.INSTANCE);
        }
    }

    private static void reset() {
        mode = Mode.RAISED;
        pendingPress = false;
        tracking = false;
        wasDown = false;
        menuOpened = false;
        heldTicks = 0;
        lastSlot = -1;
    }

    static void onLoggingIn(ClientPlayerNetworkEvent.LoggingIn event) {
        lastSent = false;
    }

    static void onLoggingOut(ClientPlayerNetworkEvent.LoggingOut event) {
        LoweredSync.clearClient();
    }

    /** Tells the server when the state changed; called after every tick. */
    static void sync() {
        LocalPlayer player = Minecraft.getInstance().player;
        if (player == null) return;
        boolean lowered = isLowered();
        if (lowered == lastSent) return;
        if (!player.connection.hasChannel(LoweredSync.SetLowered.TYPE)) return; // server without this mod version
        lastSent = lowered;
        PacketDistributor.sendToServer(new LoweredSync.SetLowered(lowered));
    }

    static void tick() {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        if (player == null || !enabled()) {
            reset();
            return;
        }

        // drawing another hotbar slot always starts raised
        int slot = player.getInventory().selected;
        if (lastSlot != -1 && slot != lastSlot) mode = Mode.RAISED;
        lastSlot = slot;

        if (!holdsGun(player) || player.isSpectator()) {
            mode = Mode.RAISED;
        }

        // ---- key handling ----
        boolean down = mc.screen == null && Keybinds.OPEN_MODIFIER_MENU.isDown();
        boolean pressed = pendingPress || (down && !wasDown);
        pendingPress = false;
        wasDown = down;

        if (!tracking && pressed && mc.screen == null) {
            tracking = true;
            menuOpened = false;
            heldTicks = 0;
        }

        if (tracking) {
            if (down) {
                heldTicks++;
                if (!menuOpened && heldTicks >= SprintPoseConfig.LOWER_KEY_HOLD_TICKS.get()) {
                    menuOpened = true;
                    if (player.getMainHandItem().getItem() instanceof GunItem) {
                        mode = Mode.MENU;
                        openMenu(player);
                    }
                }
            } else {
                // released (or a screen opened, which releases all keys)
                if (!menuOpened && holdsGun(player)) {
                    mode = mode == Mode.RAISED ? Mode.TOGGLED : Mode.RAISED;
                }
                tracking = false;
            }
        }

        // ---- raising ----
        if (mode != Mode.RAISED) {
            // aiming down the scope always brings the gun back up
            if (SprintPoseState.isAiming(player)) {
                mode = Mode.RAISED;
            } else if (mode == Mode.MENU && mc.screen == null && mc.options.keyAttack.isDown()) {
                // after the attachment screen: the first shot input raises the gun
                // (firing stays blocked until it is mostly up, like after sprinting)
                mode = Mode.RAISED;
            }
        }
    }
}
