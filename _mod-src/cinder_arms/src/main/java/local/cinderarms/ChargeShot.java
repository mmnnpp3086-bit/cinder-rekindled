package local.cinderarms;

import com.mojang.brigadier.arguments.IntegerArgumentType;
import io.redspace.irons_artifice.api.GunAboutToShootEvent;
import io.redspace.irons_artifice.api.GunShootEvent;
import io.redspace.irons_artifice.data.ParticleBurst;
import io.redspace.irons_artifice.data.ShotComponents;
import io.redspace.irons_artifice.data.ValueModifier;
import io.redspace.irons_artifice.item.FireDelayState;
import io.redspace.irons_artifice.item.FireOutcome;
import io.redspace.irons_artifice.item.GunItem;
import io.redspace.irons_artifice.item.GunplayManager;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.Util;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import software.bernie.geckolib.animatable.GeoItem;

/**
 * Gerät 06, Serverseite: Abzug halten lädt auf, Loslassen schießt. Bis zu 50 % schnellere Kugel nach 3 s, dazwischen linear; danach
 * bleibt der Schuss voll. Der Client meldet nur Drücken, Loslassen und Abbrechen (ChargeInputPayload), die Zeit läuft hier.
 * Abzug und Anzeige auf dem Client: client/ChargeTrigger, client/ChargeVisuals.
 */
public final class ChargeShot {
    /** Zeit bis ganz voll. */
    public static final int CHARGE_MS = 3000;
    /** Kugeltempo bei voller Ladung: +50 %. */
    public static final double BONUS = 0.5;
    /** Um so viel weniger streut ein voll geladener Schuss eines Mobs. */
    private static final double MOB_PRECISION = 0.65;
    /** Kürzer gehalten ist ein normaler Schuss. */
    public static final int TAP_MS = 150;
    /** Pakete brauchen nicht immer gleich lang: so knapp vor voll zählt als voll. */
    private static final int LENIENCY_MS = 100;
    /** So spät erfahren es die anderen, damit einzelne Schüsse kein Ansauggeräusch auslösen. */
    private static final int ANNOUNCE_MS = 200;
    /** Danach regelmäßig neu, für alle, die gerade erst dazukommen, und für den Ort des Tons. */
    private static final int REPEAT_TICKS = 10;
    /** Das Ansaugen ist höchstens so weit zu hören (Blöcke). */
    public static final double SOUND_RANGE = 128;
    /** Etwas mehr, damit es am Rand nicht flackert. */
    private static final double SEND_RANGE = SOUND_RANGE + 16;

    private static final class Charge {
        final ServerPlayer player;
        final ServerLevel level;
        final int slot, sequence;
        final long gun, start;
        boolean announced;
        int ticks;

        Charge(ServerPlayer player, long gun, int sequence, long start) {
            this.player = player;
            this.level = player.serverLevel();
            this.slot = player.getInventory().selected;
            this.gun = gun;
            this.sequence = sequence;
            this.start = start;
        }

        int elapsed() {
            return (int) Math.max(0, Util.getMillis() - start);
        }

        boolean stillValid() {
            return !player.isRemoved() && player.serverLevel() == level && player.getInventory().selected == slot
                    && ready(player) && GeoItem.getId(player.getMainHandItem()) == gun;
        }

        ChargeStatePayload payload(ChargeStatePayload.State state) {
            return new ChargeStatePayload(player.getId(), gun, sequence, state, elapsed(), soundPosition(player));
        }
    }

    private static final Map<UUID, Charge> CHARGES = new HashMap<>();
    /** Ladung des Schusses, der gerade abgegeben wird. */
    private static LivingEntity firing;
    private static double firingCharge;

    private ChargeShot() {}

    public static void register() {
        NeoForge.EVENT_BUS.addListener(ChargeShot::onServerTick);
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGH, ChargeShot::onAboutToShoot);
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, ChargeShot::removeMuzzleFlash);
        NeoForge.EVENT_BUS.addListener(ChargeShot::onShot);
        NeoForge.EVENT_BUS.addListener(ChargeShot::onRegisterCommands);
        NeoForge.EVENT_BUS.addListener(ChargeShot::onLogout);
        NeoForge.EVENT_BUS.addListener((ServerStoppedEvent event) -> {
            CHARGES.clear();
            TESTS.clear();
        });
    }

    /** Ladung von 0 bis 1 nach dieser Zeit. */
    public static double charge(int elapsed) {
        return elapsed <= TAP_MS ? 0 : elapsed >= CHARGE_MS - LENIENCY_MS ? 1 : (double) elapsed / CHARGE_MS;
    }

    private static boolean ready(ServerPlayer player) {
        ItemStack stack = player.getMainHandItem();
        return player.isAlive() && !player.isSpectator() && Geraet06Item.isGeraet(stack) && !GunItem.isReloading(stack)
                && !GunItem.getMagazine(stack).isEmpty() && player.containerMenu == player.inventoryMenu;
    }

    static void start(ServerPlayer player, int sequence) {
        abort(player);
        ItemStack stack = player.getMainHandItem();
        if (!ready(player)) {
            send(player, new ChargeStatePayload(player.getId(), 0, sequence, ChargeStatePayload.State.ABORTED, 0, player.position()));
            return;
        }
        // in der Feuerpause gedrückt: zählt erst ab ihrem Ende
        long wait = FireDelayState.isActive(player, stack) ? FireDelayState.remaining(player) * 50L : 0;
        CHARGES.put(player.getUUID(), new Charge(player, GeoItem.getOrAssignId(stack, player.serverLevel()), sequence, Util.getMillis() + wait));
    }

    static void release(ServerPlayer player, Vec3 direction) {
        Charge charge = CHARGES.remove(player.getUUID());
        if (charge == null) return;
        if (!charge.stillValid()) {
            tellOthers(charge, ChargeStatePayload.State.ABORTED);
            return;
        }
        firing = player;
        firingCharge = charge(charge.elapsed());
        FireOutcome outcome;
        try {
            outcome = GunplayManager.tryFire(player, direction);
        } finally {
            firing = null;
        }
        // wie ServerboundFireGunPacket: einen Tick zu früh angekommen
        if (outcome == FireOutcome.FIRE_DELAY_ACTIVE) GunplayManager.queueEarlyShot(player, direction);
        // ein Schuss hat es schon gemeldet (onShot)
        if (!outcome.fired()) tellOthers(charge, ChargeStatePayload.State.ABORTED);
    }

    static void abort(ServerPlayer player) {
        Charge charge = CHARGES.remove(player.getUUID());
        if (charge != null) tellOthers(charge, ChargeStatePayload.State.ABORTED);
    }

    // ---- Mobs: laden selbst (cinder, TallboyGunGoal), hier nur Anzeige, Ton und der Schuss ----

    /** Ein Mob lädt seit elapsed ms. Alle paar Ticks aufrufen, sonst hört es bei den Clients auf. */
    public static void mobCharging(LivingEntity mob, int elapsed) {
        tellAll(mob, ChargeStatePayload.State.CHARGING, elapsed);
    }

    public static void mobAbort(LivingEntity mob) {
        tellAll(mob, ChargeStatePayload.State.ABORTED, 0);
    }

    /** Schießt mit dieser Ladung; false, wenn kein Schuss kam. */
    public static boolean mobRelease(LivingEntity mob, Vec3 direction, int elapsed) {
        firing = mob;
        firingCharge = charge(elapsed);
        boolean fired;
        try {
            fired = GunplayManager.tryFire(mob, direction).fired();
        } finally {
            firing = null;
        }
        if (!fired) mobAbort(mob);
        return fired;
    }

    private static void tellAll(LivingEntity mob, ChargeStatePayload.State state, int elapsed) {
        ItemStack stack = mob.getMainHandItem();
        if (!(mob.level() instanceof ServerLevel level) || !Geraet06Item.isGeraet(stack)) return;
        ChargeStatePayload payload = new ChargeStatePayload(mob.getId(), GeoItem.getOrAssignId(stack, level), 0, state, elapsed, soundPosition(mob));
        for (ServerPlayer player : List.copyOf(level.players())) {
            if (state != ChargeStatePayload.State.CHARGING || inRange(player, mob)) send(player, payload);
        }
    }

    private static void onAboutToShoot(GunAboutToShootEvent event) {
        if (firing == null || event.getEntity() != firing || firingCharge <= 0) return;
        event.getShotProfile().modifyValue(ShotComponents.BULLET_SPEED, new ValueModifier(BONUS * firingCharge, ValueModifier.Operation.MULTIPLY_TOTAL));
        // Iron's Artifice lässt Mobs dreimal so stark streuen; wer 3 s hörbar lädt, soll auf 40 bis 60 Blöcke auch treffen
        if (!(firing instanceof ServerPlayer)) {
            event.getShotProfile().modifyValue(ShotComponents.SPREAD, new ValueModifier(-MOB_PRECISION * firingCharge, ValueModifier.Operation.MULTIPLY_TOTAL));
        }
    }

    /** Druckluft statt Pulver: kein Feuer und kein Rauch vom Schalldämpfer, der Luftstoß an der Mündung kommt aus client/VentAir. */
    private static void removeMuzzleFlash(GunAboutToShootEvent event) {
        if (!Geraet06Item.isGeraet(event.getShotProfile().itemStack())) return;
        event.getShotProfile().modify(ShotComponents.MUZZLE_FLASH, flash -> {
            flash.types().clear();
            flash.airBursts().remove(ParticleBurst.SMOKE);
        });
    }

    private static void onServerTick(ServerTickEvent.Post event) {
        tickTests();
        if (CHARGES.isEmpty()) return;
        List<Charge> ended = new ArrayList<>();
        for (Charge charge : CHARGES.values()) {
            if (!charge.stillValid()) {
                ended.add(charge);
            } else if (charge.elapsed() >= ANNOUNCE_MS && charge.ticks++ % REPEAT_TICKS == 0) {
                charge.announced = true;
                tellOthers(charge, ChargeStatePayload.State.CHARGING);
            }
        }
        for (Charge charge : ended) {
            CHARGES.remove(charge.player.getUUID());
            tellOthers(charge, ChargeStatePayload.State.ABORTED);
            send(charge.player, charge.payload(ChargeStatePayload.State.ABORTED));
        }
    }

    /** Stufe des Schusses, der gerade abgegeben wird, für den Schuss-Sound: 0 normal, 1 halb, 2 voll geladen. */
    static int firingStage(LivingEntity shooter) {
        return firing != shooter || firingCharge < 0.3 ? 0 : firingCharge < 0.85 ? 1 : 2;
    }

    /** Jeder Schuss bläst die Lüftungsschlitze frei, auch ohne Aufladen (Mechanical Repeater). */
    private static void onShot(GunShootEvent.Post event) {
        if (!(event.getEntity() instanceof LivingEntity shooter) || !(shooter.level() instanceof ServerLevel level) || !Geraet06Item.isGeraet(event.getShotProfile().itemStack())) return;
        boolean charged = firing == shooter;
        ChargeStatePayload payload = new ChargeStatePayload(shooter.getId(), GeoItem.getId(event.getShotProfile().itemStack()), 0,
                ChargeStatePayload.State.FIRED, charged ? (int) (firingCharge * CHARGE_MS) : 0, soundPosition(shooter));
        for (ServerPlayer player : List.copyOf(level.players())) {
            // der Schütze hat es bei einem aufgeladenen Schuss selbst schon gezeigt
            if (player != shooter || !charged) send(player, payload);
        }
    }

    private static boolean inRange(ServerPlayer listener, LivingEntity shooter) {
        return listener.level() == shooter.level() && listener.distanceToSqr(shooter) <= SEND_RANGE * SEND_RANGE;
    }

    /** Ungefähr auf Höhe der Waffe. */
    public static Vec3 soundPosition(Entity holder) {
        return holder.getEyePosition().subtract(0, 0.3, 0);
    }

    // ---- /cindercharge ----

    private record Test(ServerPlayer player, int id, Vec3 at, long start, boolean fire) {}

    private static final List<Test> TESTS = new ArrayList<>();
    private static final int TEST_MS = 4000;

    /**
     * Test ohne zweiten Spieler: /cindercharge <distanz> [abbruch] spielt dir das Aufladen so vor, als käme es aus dieser Entfernung in
     * Blickrichtung, 4 s, am Ende voll geladener Schuss oder Abbruch.
     */
    private static void onRegisterCommands(RegisterCommandsEvent event) {
        event.getDispatcher().register(Commands.literal("cindercharge").requires(source -> source.hasPermission(2))
                .then(Commands.argument("distanz", IntegerArgumentType.integer(0, 1000))
                        .executes(context -> test(context.getSource().getPlayerOrException(), IntegerArgumentType.getInteger(context, "distanz"), true))
                        .then(Commands.literal("abbruch")
                                .executes(context -> test(context.getSource().getPlayerOrException(), IntegerArgumentType.getInteger(context, "distanz"), false)))));
    }

    private static int test(ServerPlayer player, int distance, boolean fire) {
        Vec3 at = player.getEyePosition().add(player.getLookAngle().scale(Math.max(distance, 0.01)));
        TESTS.add(new Test(player, -1000 - TESTS.size(), at, Util.getMillis(), fire));
        player.sendSystemMessage(Component.literal(distance > SOUND_RANGE ? "Ansaugen: aus " + distance + " Blöcken nicht zu hören (Reichweite " + (int) SOUND_RANGE + ")"
                : "Ansaugen aus " + distance + " Blöcken vor dir"));
        return 1;
    }

    private static void tickTests() {
        TESTS.removeIf(test -> {
            int elapsed = (int) (Util.getMillis() - test.start());
            boolean over = elapsed >= TEST_MS || test.player().isRemoved();
            boolean near = test.player().getEyePosition().distanceTo(test.at()) <= SEND_RANGE;
            if (near || over) {
                send(test.player(), new ChargeStatePayload(test.id(), 0, 0, !over ? ChargeStatePayload.State.CHARGING
                        : test.fire() ? ChargeStatePayload.State.FIRED : ChargeStatePayload.State.ABORTED, elapsed, test.at()));
            }
            if (over && test.fire() && !test.player().isRemoved()) GunSounds.emitCharged(test.player(), test.at());
            return over;
        });
    }

    private static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) abort(player);
    }

    private static void send(ServerPlayer player, ChargeStatePayload payload) {
        if (!player.hasDisconnected() && player.connection.hasChannel(ChargeStatePayload.TYPE)) PacketDistributor.sendToPlayer(player, payload);
    }

    private static void tellOthers(Charge charge, ChargeStatePayload.State state) {
        if (!charge.announced) return;
        ChargeStatePayload payload = charge.payload(state);
        for (ServerPlayer other : List.copyOf(charge.level.players())) {
            // das Ende erfahren alle, auch wer inzwischen weiter weg ist
            if (other != charge.player && (state != ChargeStatePayload.State.CHARGING || inRange(other, charge.player))) send(other, payload);
        }
    }
}
