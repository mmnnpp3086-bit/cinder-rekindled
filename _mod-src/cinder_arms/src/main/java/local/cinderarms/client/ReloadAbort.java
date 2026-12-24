package local.cinderarms.client;

import com.qs.armsaddon.config.ModConfig;
import com.qs.armsaddon.gun.AutoReloaderManager;
import com.qs.armsaddon.gun.OffhandGunManager;
import io.redspace.irons_artifice.client.Keybinds;
import io.redspace.irons_artifice.item.GunItem;
import io.redspace.irons_artifice.item.GunplayManager;
import io.redspace.irons_artifice.item.ReloadState;
import local.artificesprintpose.WeaponLower;
import local.cinderarms.AbortReloadPayload;
import local.cinderarms.StagedReload;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.LeverBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * Nachladen abbrechen, das Geladene bleibt drin:
 * <ul>
 *   <li>Abzug: nur mit geladenen Patronen (mixin/InputHandlerMixin, mixin/OffhandFireMixin)</li>
 *   <li>Rechtsklick, noch einmal die Nachladetaste, Waffe senken: immer, bei allen Waffen</li>
 * </ul>
 * Danach ist Schießen LOCK_TICKS lang gesperrt, und ein beim Abbruch gehaltener Abzug muss erst losgelassen werden.
 */
public final class ReloadAbort {
    /** 200 ms. */
    public static final int LOCK_TICKS = 4;

    private static final boolean QS_ARMS = ModList.get().isLoaded("qs_arms_addon");
    private static final boolean SPRINT_POSE = ModList.get().isLoaded("artifice_sprint_pose");

    private static int lock;
    private static boolean attackHeldSinceAbort, useHeldSinceAbort;
    private static boolean useHeldLastTick, loweredLastTick;

    private ReloadAbort() {}

    public static void register() {
        // vor Iron's und Q's Arms, damit die Nachladetaste nicht gleich wieder nachlädt
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, ReloadAbort::beforeGunInput);
        // nach artifice_sprint_pose, das die Waffe im selben Tick senkt
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, ReloadAbort::afterGunInput);
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, ReloadAbort::onUseKey);
    }

    // ---- Abzug ----

    public static boolean possible(LocalPlayer player, InteractionHand hand) {
        return StagedReload.canAbort(player.getItemInHand(hand)) && serverKnows(player);
    }

    public static void abort(LocalPlayer player, InteractionHand hand) {
        PacketDistributor.sendToServer(new AbortReloadPayload(hand == InteractionHand.OFF_HAND));
        ReloadState.remove(player.getItemInHand(hand));
        Minecraft minecraft = Minecraft.getInstance();
        lock = LOCK_TICKS;
        attackHeldSinceAbort = minecraft.options.keyAttack.isDown();
        useHeldSinceAbort = minecraft.options.keyUse.isDown();
    }

    /** Gerade erst abgebrochen: noch nicht schießen. */
    public static boolean blocksFire(LocalPlayer player, InteractionHand hand) {
        boolean attackKey = hand == InteractionHand.MAIN_HAND != (QS_ARMS && Qs.inverted(player));
        return lock > 0 || (attackKey ? attackHeldSinceAbort : useHeldSinceAbort);
    }

    /** Zwei Waffen mit getauschten Tasten: die Angriffstaste ist der Abzug der Nebenhand (ChargeTrigger). */
    static boolean keyFiresOffhand(LocalPlayer player) {
        return QS_ARMS && Qs.inverted(player);
    }

    /** Getauschte Tasten: beim Blick auf eine Tür oder Kiste meldet Q's Arms den gehaltenen Abzug als losgelassen. */
    static boolean triggerStillHeld(LocalPlayer player) {
        return keyFiresOffhand(player) && Minecraft.getInstance().options.keyUse.isDown();
    }

    // ---- Rechtsklick, Nachladetaste, Senken ----

    private static void beforeGunInput(ClientTickEvent.Post event) {
        Minecraft minecraft = Minecraft.getInstance();
        LocalPlayer player = minecraft.player;
        if (lock > 0) lock--;
        attackHeldSinceAbort &= minecraft.options.keyAttack.isDown();
        useHeldSinceAbort &= minecraft.options.keyUse.isDown();
        useHeldLastTick = minecraft.options.keyUse.isDown();
        if (player == null || minecraft.screen != null || !anyCancellable(player) || QS_ARMS && Qs.otherGunNeedsReload(player)) return;
        boolean pressed = false;
        while (Keybinds.RELOAD.consumeClick()) pressed = true;
        if (pressed) cancelAll(player);
    }

    private static void afterGunInput(ClientTickEvent.Post event) {
        LocalPlayer player = Minecraft.getInstance().player;
        boolean lowered = SPRINT_POSE && player != null && Lowering.isLowered();
        if (lowered && !loweredLastTick) cancelAll(player);
        loweredLastTick = lowered;
    }

    /** Nur ein neuer Druck zählt; Vanilla löst eine gehaltene Taste alle 4 Ticks wieder aus. */
    private static void onUseKey(InputEvent.InteractionKeyMappingTriggered event) {
        Minecraft minecraft = Minecraft.getInstance();
        LocalPlayer player = minecraft.player;
        if (!event.isUseItem() || useHeldLastTick || player == null || !anyCancellable(player)) return;
        // zwei Pistolen: Rechtsklick ist der Abzug der anderen, die gerade nicht nachlädt
        if (QS_ARMS && Qs.useKeyFiresReadyGun(player)) return;
        if (!player.isShiftKeyDown() && looksAtInteractiveBlock(minecraft)) return;
        cancelAll(player);
        lock++; // beforeGunInput zählt noch in diesem Tick einmal herunter
        event.setSwingHand(false);
        event.setCanceled(true);
    }

    private static boolean serverKnows(LocalPlayer player) {
        return player.connection.hasChannel(AbortReloadPayload.TYPE);
    }

    private static boolean cancellable(LocalPlayer player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        return !player.isSpectator() && stack.getItem() instanceof GunItem && GunItem.isReloading(stack) && serverKnows(player)
                && !(QS_ARMS && Qs.wouldRestart(stack));
    }

    private static boolean anyCancellable(LocalPlayer player) {
        return cancellable(player, InteractionHand.MAIN_HAND) || cancellable(player, InteractionHand.OFF_HAND);
    }

    private static void cancelAll(LocalPlayer player) {
        for (InteractionHand hand : InteractionHand.values()) if (cancellable(player, hand)) abort(player, hand);
    }

    /** Türen, Truhen und Knöpfe gehen beim Nachladen weiter normal auf. */
    private static boolean looksAtInteractiveBlock(Minecraft minecraft) {
        if (minecraft.level == null || !(minecraft.hitResult instanceof BlockHitResult hit) || hit.getType() == HitResult.Type.MISS) return false;
        BlockState state = minecraft.level.getBlockState(hit.getBlockPos());
        return state.getMenuProvider(minecraft.level, hit.getBlockPos()) != null || state.getBlock() instanceof LeverBlock
                || state.is(BlockTags.BUTTONS) || state.is(BlockTags.DOORS) || state.is(BlockTags.TRAPDOORS) || state.is(BlockTags.FENCE_GATES);
    }

    /** Nur geladen, wenn artifice_sprint_pose da ist. */
    private static final class Lowering {
        static boolean isLowered() {
            return WeaponLower.isLowered();
        }
    }

    /** Nur geladen, wenn Q's Arms da ist. */
    private static final class Qs {
        /** Mit zwei Waffen kann man die Tasten in der Config von Q's Arms tauschen. */
        static boolean inverted(LocalPlayer player) {
            return OffhandGunManager.hasGunsInBothHands(player) && ModConfig.INVERT_DUAL_WIELD_FIRING.get();
        }

        static boolean useKeyFiresReadyGun(LocalPlayer player) {
            return OffhandGunManager.hasGunsInBothHands(player)
                    && !GunItem.isReloading(player.getItemInHand(inverted(player) ? InteractionHand.MAIN_HAND : InteractionHand.OFF_HAND));
        }

        /** Zwei Pistolen: der zweite Druck lädt wie bisher erst die andere nach. */
        static boolean otherGunNeedsReload(LocalPlayer player) {
            if (!OffhandGunManager.hasGunsInBothHands(player) || !player.hasInfiniteMaterials() && GunplayManager.countBullets(player) <= 0) return false;
            for (InteractionHand hand : InteractionHand.values()) {
                ItemStack stack = player.getItemInHand(hand);
                if (!GunItem.isReloading(stack) && GunItem.getMagazine(stack).missing(((GunItem) stack.getItem()).magazineCapacity()) > 0) return true;
            }
            return false;
        }

        /** Mechanical Reloader: eine leere Waffe würde sofort wieder von vorn anfangen. */
        static boolean wouldRestart(ItemStack stack) {
            return GunItem.getMagazine(stack).isEmpty() && AutoReloaderManager.getMechanicalReloaderCount(stack) > 0;
        }
    }
}
