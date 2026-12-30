package local.cinderarms;

import io.redspace.irons_artifice.api.GunAboutToShootEvent;
import io.redspace.irons_artifice.client.sounds.GunShotSoundSettings;
import io.redspace.irons_artifice.data.GunShotSoundStack;
import io.redspace.irons_artifice.data.ShotComponents;
import io.redspace.irons_artifice.item.AttachmentMap;
import io.redspace.irons_artifice.registry.DataComponentRegistry;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import io.redspace.irons_artifice.network.packets.ClientboundGunshotSoundPacket;
import net.neoforged.neoforge.network.PacketDistributor;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.minecraft.core.registries.Registries;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/**
 * Distanz-Schusssounds. Ersetzt Knall + Echo von Iron's Artifice für die Waffen in SETS:
 * Der Server geht beim Schuss alle Spieler der Dimension durch, wählt pro Spieler die Distanzstufe
 * (Meter = Blöcke) und schickt jedem ein eigenes Sound-Paket, auch weit außerhalb der Render Distance.
 * Ferne Sounds werden ein paar Blöcke vor dem Hörer in Richtung des Schusses abgespielt (Richtung bleibt hörbar)
 * und mit Schallgeschwindigkeit verzögert. Seit 2026-12-13 wandert der ferne Sound auf dem Client mit dem Hörer mit
 * und richtet sich jeden Tick neu zum Schussort aus (FarShotPayload + client.FollowingSound); Clients ohne das
 * Paket bekommen weiter Iron's Paket an fester Position. Mit Schalldämpfer-Aufsatz werden die Silencer-Sounds genutzt.
 */
public final class GunSounds {
    /** Distanzstufen der Dateien (Blöcke). */
    static final int[] NORMAL_TIERS = {0, 5, 20, 50, 100, 200, 350, 500, 1000};
    static final int[] SILENCER_TIERS = {0, 5, 20, 50, 100};
    /** Weiter weg ist nichts mehr zu hören. */
    static final double NORMAL_MAX_RANGE = 999;
    static final double SILENCER_MAX_RANGE = 130;
    /** Gerät 06: Druckluft statt Pulver, nur bis 400 Blöcke; _half und _full sind die aufgeladenen Schüsse (ChargeShot). */
    private static final String GERAET = "geraet_06", GERAET_SILENCER = "geraet_06_silencer";
    private static final String[] GERAET_STAGES = {"", "_half", "_full"};
    static final int[] GERAET_TIERS = {0, 5, 20, 50, 100, 200, 300, 400};
    static final double GERAET_MAX_RANGE = 400;
    /** Schallgeschwindigkeit in Blöcken pro Sekunde (0 = keine Verzögerung). */
    static final double SPEED_OF_SOUND = 343.0;
    /** Bis zu dieser Distanz kommt der Sound vom echten Schützen, darüber vom Punkt vor dem Hörer. */
    static final double NEAR_DISTANCE = 6.0;
    static final double FAR_OFFSET = 2.0;
    /** Unter dieser Distanz ist der Hörer selbst der Schütze. */
    static final double SELF_DISTANCE = 1.5;
    /** Zufälliger Pitch ±1 %. */
    static final float PITCH_VARIATION = 0.01f;
    /** Vollautomatik: ferne Sounds (> FAR_THROTTLE_DISTANCE) höchstens alle FAR_THROTTLE_TICKS pro Schütze und Hörer. */
    static final double FAR_THROTTLE_DISTANCE = 100;
    static final int FAR_THROTTLE_TICKS = 5; // jeder Schuss der Chauchat (5 Ticks), von der Falli jeder zweite

    /** Avtomat: eine Aufnahme enthält die ganze Dreier-Salve; _x2 und _x1 sind die letzten zwei Schüsse bzw. der letzte. */
    private static final String AVTOMAT = "avtomat";

    /** Waffe -> {normaler Satz oder null = immer schallgedämpft, Schalldämpfer-Satz oder null} (Dateien unter assets/cinder_arms/sounds/gun/). */
    static final Map<String, String[]> SETS = new HashMap<>();
    static {
        SETS.put("irons_artifice:flintlock", new String[]{"sparks_pistol", "sparks_pistol_silencer"});
        SETS.put("irons_artifice:musket", new String[]{"sparks", "sparks_silencer"});
        SETS.put("irons_artifice:blunderbuss", new String[]{"homestead_78", "krag_silencer"});
        SETS.put("irons_artifice:blackpowder_revolver", new String[]{"scottfield", "maynard_sniper_silencer"});
        SETS.put("irons_artifice:six_shooter", new String[]{"bornheim_no_3", "bornheim_no_3_silencer"});
        SETS.put("irons_artifice:clockwork_rifle", new String[]{"centennial", "centennial_shorty_silencer"});
        SETS.put("irons_artifice:arquebus", new String[]{"carbine_1865_aperture", "carbine_1865_silencer"});
        SETS.put("cinder_arms:clockwork_smg", new String[]{"frontier_73c", "frontier_73c_silencer"});
        SETS.put("cinder_arms:over_under", new String[]{"sparks", "sparks_silencer"});
        SETS.put("cinder_arms:trapdoor_rifle", new String[]{"sparks", "sparks_silencer"});
        SETS.put("cinder_arms:vetterli_71", new String[]{"vetterli_71", "vetterli_71_silencer"});
        SETS.put("cinder_arms:vetterli_71_cyclone", new String[]{"vetterli_71_cyclone", "vetterli_71_silencer"});
        SETS.put("cinder_arms:mosin_nagant", new String[]{"mosin_nagant", "krag_silencer"});
        SETS.put("cinder_arms:avtomat", new String[]{AVTOMAT, null});
        // Ranger und Frontier haben auch in der Vorlage dieselbe Aufnahme
        SETS.put("cinder_arms:ranger_73", new String[]{"frontier_73c", "frontier_73c_silencer"});
        SETS.put("cinder_arms:frontier_73c", new String[]{"frontier_73c", "frontier_73c_silencer"});
        SETS.put("cinder_arms:alamo", new String[]{"alamo", "krag_silencer"});
        SETS.put("cinder_arms:romero", new String[]{"alamo", "krag_silencer"});
        SETS.put("cinder_arms:conversion", new String[]{"conversion", "nagant_m1895_silencer"});
        SETS.put("cinder_arms:conversion_chain", new String[]{"conversion", "nagant_m1895_silencer"});
        SETS.put("cinder_arms:uppercut", new String[]{"uppercut", "sparks_pistol_silencer"}); // Schalldämpfer wie die Dolch
        SETS.put("cinder_arms:chaincut", new String[]{"uppercut", "sparks_pistol_silencer"});
        SETS.put("cinder_arms:gallup", new String[]{"homestead_78", "krag_silencer"});
        SETS.put("cinder_arms:falli", new String[]{"lemat", "frontier_73c_silencer"});
        SETS.put("cinder_arms:geraet_06", new String[]{GERAET, GERAET_SILENCER});
        SETS.put("cinder_arms:berthier", new String[]{"berthier_1892", "sparks_silencer"});
        SETS.put("cinder_arms:berthier_chauchat", new String[]{"berthier_1892", "sparks_silencer"});
        SETS.put("cinder_arms:chauchat", new String[]{"berthier_1892", "sparks_silencer"});
        SETS.put("cinder_arms:ppr", new String[]{"bornheim_no_3", "bornheim_no_3_silencer"}); // wie der Six-Shooter
        SETS.put("cinder_arms:ppr_cutter", SETS.get("cinder_arms:ppr"));
        SETS.put("cinder_arms:lercker", new String[]{"scottfield", "maynard_sniper_silencer"}); // wie der Black Powder Revolver
        SETS.put("cinder_arms:lercker_elite", SETS.get("cinder_arms:lercker"));
        SETS.put("cinder_arms:vss", new String[]{null, "carbine_1865_silencer"}); // immer wie die Arquebus mit Schalldämpfer
        SETS.put("cinder_arms:dolch_96", new String[]{"dolch_96", "sparks_pistol_silencer"});
        SETS.put("epiaa:bolt_action_rifle", new String[]{"krag", "krag_silencer"});
        SETS.put("epiaa:sawn_off", new String[]{"homestead_78", "krag_silencer"});
    }

    /** Alle Sounds werden registriert: Iron's Gunshot-Paket kann nur registrierte Sounds übertragen. */
    public static final DeferredRegister<SoundEvent> SOUNDS = DeferredRegister.create(Registries.SOUND_EVENT, CinderArms.MODID);
    private static final Map<String, Holder<SoundEvent>> HOLDERS = new HashMap<>();
    private static final Holder<SoundEvent> SILENT = reg("silent");
    /** Verschluss-Sounds der Vetterli; sounds.json verweist auf die Dateien der Bolt Action Rifle (epiaa). */
    public static final Holder<SoundEvent> BOLT_OPEN = reg("bolt.open");
    public static final Holder<SoundEvent> BOLT_CLOSE = reg("bolt.close");
    public static final Holder<SoundEvent> BOLT_EQUIP = reg("bolt.equip");
    /** Ladestreifen der Mosin-Nagant wird angesetzt (Datei der Bolt Action Rifle). */
    public static final Holder<SoundEvent> CLIP_SEAT = reg("clip.seat");
    /** Aufladen der Gerät 06 (client/ChargeSound): ansaugen, voll gehalten, abgebrochen. */
    public static final Holder<SoundEvent> CHARGE_SUCK = reg("geraet_06.suck");
    public static final Holder<SoundEvent> CHARGE_HOLD = reg("geraet_06.hold");
    public static final Holder<SoundEvent> CHARGE_RELEASE = reg("geraet_06.release");
    /** Ausrüsten der Gerät 06: Schubstock gleitet heraus und rastet ein. */
    public static final Holder<SoundEvent> GERAET_EQUIP = reg("geraet_06.equip");
    /** Aufladen als reiner Hall. */
    public static final Holder<SoundEvent> CHARGE_SUCK_REVERB = reg("geraet_06.suck_reverb");
    public static final Holder<SoundEvent> CHARGE_HOLD_REVERB = reg("geraet_06.hold_reverb");
    public static final Holder<SoundEvent> CHARGE_RELEASE_REVERB = reg("geraet_06.release_reverb");
    static {
        for (String[] set : SETS.values()) {
            if (set[0] != null) registerSet(set[0], tiers(set[0]));
            if (set[1] != null) registerSet(set[1], SILENCER_TIERS);
        }
        registerSet(AVTOMAT + "_x2", NORMAL_TIERS);
        registerSet(AVTOMAT + "_x1", NORMAL_TIERS);
        for (String stage : GERAET_STAGES) {
            registerSet(GERAET + stage, GERAET_TIERS);
            registerSet(GERAET_SILENCER + stage, SILENCER_TIERS);
        }
    }

    private static int[] tiers(String set) {
        return GERAET.equals(set) ? GERAET_TIERS : NORMAL_TIERS;
    }

    private static double maxRange(String set) {
        return GERAET.equals(set) ? GERAET_MAX_RANGE : NORMAL_MAX_RANGE;
    }

    private static void registerSet(String base, int[] tiers) {
        for (int t : tiers) HOLDERS.computeIfAbsent(base + "_" + t, n -> reg("gun." + n));
        // Eigener Schuss (was der Schütze selbst hört): lautere Variante der Stufe 0 (ca. +25 %).
        HOLDERS.computeIfAbsent(base + "_self", n -> reg("gun." + n));
    }

    private static final List<Pending> PENDING = new ArrayList<>();
    private static final Map<Long, Long> LAST_FAR = new HashMap<>();
    private static long tick;

    /**
     * farOrigin: bei fernen Schüssen der Schussort. Die Richtung wird dann erst beim Abspielen berechnet,
     * damit sie stimmt, auch wenn sich der Hörer während der Schall-Verzögerung bewegt hat
     * (z. B. auf einem fliegenden Aeronautics-Schiff, Pferd oder Elytra).
     */
    private record Pending(long due, ServerPlayer player, Holder<SoundEvent> sound,
                           double x, double y, double z, float volume, float pitch, long seed, Vec3 farOrigin) {}

    static final org.slf4j.Logger LOG = org.slf4j.LoggerFactory.getLogger("cinder_arms");
    /** Debug-Ausgabe im latest.log (vorübergehend an). */
    static boolean DEBUG = true;

    private GunSounds() {}

    public static void register(net.neoforged.bus.api.IEventBus modBus) {
        SOUNDS.register(modBus);
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, GunSounds::onAboutToShoot);
        NeoForge.EVENT_BUS.addListener(GunSounds::onServerTick);
        NeoForge.EVENT_BUS.addListener(GunSounds::onRegisterCommands);
    }

    private static Holder<SoundEvent> reg(String path) {
        return SOUNDS.register(path, () -> SoundEvent.createVariableRangeEvent(
                ResourceLocation.fromNamespaceAndPath(CinderArms.MODID, path)));
    }

    private static Holder<SoundEvent> holder(String name) {
        return HOLDERS.get(name);
    }

    public static void onAboutToShoot(GunAboutToShootEvent event) {
        try {
            handleShot(event);
        } catch (Throwable t) {
            LOG.error("[cinder_arms] Fehler im Distanz-Schusssound", t);
        }
    }

    private static void handleShot(GunAboutToShootEvent event) {
        if (event.isCanceled()) return;
        LivingEntity shooter = event.getEntity();
        Level level = shooter.level();
        if (level.isClientSide() || !(level instanceof ServerLevel server)) return;

        ItemStack stack = event.getShotProfile().itemStack();
        String id = String.valueOf(BuiltInRegistries.ITEM.getKey(stack.getItem()));
        String[] set = SETS.get(id);
        if (set == null) return;

        // Knall + Echo von Iron's stumm schalten (Modifier-Akzente wie Blitz/Eis bleiben).
        event.getShotProfile().modify(ShotComponents.GUNSHOT_SOUND, (GunShotSoundStack s) -> {
            s.setBaseSound(silent(s.getBaseSound()));
            s.setEchoSound(silent(s.getEchoSound()));
        });

        // Der Sound des ersten Schusses enthält schon die ganze Salve.
        if (AvtomatBurst.isFollowUp(shooter)) return;

        boolean silenced = set[0] == null || set[1] != null && hasSuppressor(stack);
        String base = silenced ? set[1] : set[0];
        if (AVTOMAT.equals(base)) {
            int shots = event.getShotProfile().magazineContents().count();
            if (shots < AvtomatBurst.SHOTS) base += "_x" + Math.max(1, shots);
        }
        int[] tiers = silenced ? SILENCER_TIERS : tiers(set[0]);
        double maxRange = silenced ? SILENCER_MAX_RANGE : maxRange(set[0]);
        if (Geraet06Item.isGeraet(stack)) base += GERAET_STAGES[ChargeShot.firingStage(shooter)];
        Vec3 origin = shooter.getEyePosition();
        if (DEBUG) LOG.info("[cinder_arms] Schuss {} silenced={} set={} players={}", id, silenced, base, server.players().size());

        emit(shooter.getId(), origin, base, tiers, maxRange, server.players(), true);
    }

    public static void onServerTick(ServerTickEvent.Post event) {
        tick++;
        if (!PENDING.isEmpty()) {
            Iterator<Pending> it = PENDING.iterator();
            while (it.hasNext()) {
                Pending p = it.next();
                if (p.due() <= tick) {
                    if (!p.player().isRemoved()) send(p);
                    it.remove();
                }
            }
        }
        if ((tick % 1200) == 0) LAST_FAR.values().removeIf(t -> tick - t > FAR_THROTTLE_TICKS);
    }

    /**
     * Schickt den Sound über Iron's eigenes Gunshot-Paket an genau diesen Spieler. Dieser Weg wird auf dem Client
     * nachweislich abgespielt (das vanilla ClientboundSoundPacket kam im Modpack nicht an). Iron's spielt es ohne
     * Distanz-Abschwächung, aber mit Richtung; die Lautstärke-Kurve (start/peak/end) ist so gewählt, dass bei jeder
     * Entfernung volle Lautstärke herauskommt, die Lautheit steckt in der Distanzstufe selbst.
     */
    private static void send(Pending p) {
        if (p.sound() == null) { LOG.warn("[cinder_arms] Sound fehlt (null)"); return; }
        if (p.farOrigin() != null && p.player().connection.hasChannel(FarShotPayload.TYPE)) {
            // Ferner Schuss: der Client lässt ihn mitwandern und richtet ihn jeden Tick neu zum Schussort aus.
            Vec3 o = p.farOrigin();
            if (DEBUG) LOG.info("[cinder_arms]  sende mitwandernd an {}: Ursprung {} {} {}", p.player().getId(), Math.round(o.x), Math.round(o.y), Math.round(o.z));
            PacketDistributor.sendToPlayer(p.player(), new FarShotPayload(p.sound(), SoundSource.NEUTRAL,
                    o.x, o.y, o.z, (float) FAR_OFFSET, 1.0f, p.pitch(), p.seed()));
            return;
        }
        GunShotSoundSettings settings = new GunShotSoundSettings(p.sound(), p.pitch(), p.pitch(), -1000f, 0f, 100000f);
        double x = p.x(), y = p.y(), z = p.z();
        if (p.farOrigin() != null) {
            Vec3 ear = p.player().getEyePosition();
            Vec3 dir = p.farOrigin().subtract(ear);
            if (dir.lengthSqr() > 1.0E-6) {
                Vec3 at = ear.add(dir.normalize().scale(FAR_OFFSET));
                x = at.x; y = at.y; z = at.z;
            }
        }
        if (DEBUG) LOG.info("[cinder_arms]  sende an {}: {} {} {}", p.player().getId(), x, y, z);
        PacketDistributor.sendToPlayer(p.player(), new ClientboundGunshotSoundPacket(SoundSource.NEUTRAL,
                x, y, z, List.of(settings)));
    }

    /** Schickt jedem Hörer den Sound seiner Distanzstufe (Richtung, Verzögerung, Pitch). */
    static void emit(int shooterId, Vec3 origin, String base, int[] tiers, double maxRange,
                     Iterable<ServerPlayer> listeners, boolean throttle) {
        for (ServerPlayer player : listeners) {
            Vec3 ear = player.getEyePosition();
            double dist = ear.distanceTo(origin);
            if (dist > maxRange) continue;

            if (throttle && dist > FAR_THROTTLE_DISTANCE) {
                long key = ((long) shooterId << 32) ^ (player.getId() & 0xffffffffL);
                Long last = LAST_FAR.get(key);
                if (last != null && tick - last < FAR_THROTTLE_TICKS) continue;
                LAST_FAR.put(key, tick);
            }

            Holder<SoundEvent> snd = holder(base + "_" + nearestTier(tiers, dist));
            if (player.getId() == shooterId && snd != null) {
                // Eigener Schuss: an den Spieler gebunden (vanilla Entity-Sound), damit er beim Laufen mitwandert.
                Holder<SoundEvent> self = holder(base + "_self");
                if (self != null) snd = self;
                float pitchSelf = 1.0f + (ThreadLocalRandom.current().nextFloat() * 2f - 1f) * PITCH_VARIATION;
                player.connection.send(new net.minecraft.network.protocol.game.ClientboundSoundEntityPacket(
                        snd, SoundSource.PLAYERS, player, 2.0f, pitchSelf, ThreadLocalRandom.current().nextLong()));
                if (DEBUG) LOG.info("[cinder_arms]  -> Schütze {} sound={} (an Spieler gebunden)", player.getId(), base + "_" + nearestTier(tiers, dist));
                continue;
            }
            double x, y, z;
            float volume;
            Vec3 farOrigin = null;
            if (dist < SELF_DISTANCE) {
                // Eigener Schuss: Quelle und Ohr liegen aufeinander, die Richtung wäre zufällig. Daher 1 Block vor das Gesicht.
                Vec3 p = ear.add(player.getLookAngle().scale(1.0));
                x = p.x; y = p.y; z = p.z;
                volume = 2.0f;
            } else if (dist <= NEAR_DISTANCE) {
                x = origin.x; y = origin.y; z = origin.z;
                volume = 2.0f;
            } else {
                Vec3 p = ear.add(origin.subtract(ear).normalize().scale(FAR_OFFSET));
                x = p.x; y = p.y; z = p.z;
                volume = 1.0f;
                farOrigin = origin;
            }
            ThreadLocalRandom r = ThreadLocalRandom.current();
            float pitch = 1.0f + (r.nextFloat() * 2f - 1f) * PITCH_VARIATION;
            long delay = SPEED_OF_SOUND > 0 && dist > NEAR_DISTANCE ? Math.round(dist / SPEED_OF_SOUND * 20.0) : 0;
            Pending pd = new Pending(tick + delay, player, snd, x, y, z, volume, pitch, r.nextLong(), farOrigin);
            if (DEBUG) LOG.info("[cinder_arms]  -> Spieler {} dist={} sound={} delay={} pos={} {} {} ohr={} {} {}", player.getId(), Math.round(dist), base + "_" + nearestTier(tiers, dist), delay, Math.round(x), Math.round(y), Math.round(z), Math.round(ear.x), Math.round(ear.y), Math.round(ear.z));
            if (delay == 0) send(pd); else PENDING.add(pd);
        }
    }

    /** /cindercharge: voll geladener Schuss von dort. */
    static void emitCharged(ServerPlayer listener, Vec3 origin) {
        emit(-1, origin, GERAET + "_full", GERAET_TIERS, GERAET_MAX_RANGE, List.of(listener), false);
    }

    /**
     * Test ohne zweiten Spieler: /cindersound <distanz> [schalldaempfer] spielt dir den Schuss der Waffe in deiner Hand so vor,
     * als käme er aus <distanz> Blöcken in Blickrichtung (Stufe, Richtung und Verzögerung wie echt).
     */
    public static void onRegisterCommands(net.neoforged.neoforge.event.RegisterCommandsEvent event) {
        event.getDispatcher().register(net.minecraft.commands.Commands.literal("cindersound")
                .then(net.minecraft.commands.Commands.argument("distanz", com.mojang.brigadier.arguments.IntegerArgumentType.integer(0, 1200))
                        .executes(ctx -> testSound(ctx, false))
                        .then(net.minecraft.commands.Commands.literal("schalldaempfer").executes(ctx -> testSound(ctx, true)))));
    }

    private static int testSound(com.mojang.brigadier.context.CommandContext<net.minecraft.commands.CommandSourceStack> ctx, boolean silenced)
            throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        net.minecraft.commands.CommandSourceStack src = ctx.getSource();
        ServerPlayer player = src.getPlayerOrException();
        int dist = com.mojang.brigadier.arguments.IntegerArgumentType.getInteger(ctx, "distanz");
        String id = String.valueOf(BuiltInRegistries.ITEM.getKey(player.getMainHandItem().getItem()));
        String[] set = SETS.get(id);
        if (set == null) {
            src.sendFailure(net.minecraft.network.chat.Component.literal("Keine Waffe mit Distanzsounds in der Hand (" + id + ")"));
            return 0;
        }
        silenced = set[0] == null || silenced && set[1] != null;
        String base = silenced ? set[1] : set[0];
        int[] tiers = silenced ? SILENCER_TIERS : tiers(set[0]);
        Vec3 origin = player.getEyePosition().add(player.getLookAngle().scale(Math.max(dist, 0.01)));
        double maxRange = silenced ? SILENCER_MAX_RANGE : maxRange(set[0]);
        emit(-1, origin, base, tiers, maxRange, List.of(player), false);
        String msg = dist > maxRange ? "Aus " + dist + " Blöcken ist nichts mehr zu hören (Reichweite " + (int) maxRange + ")"
                : "Teste " + base + "_" + nearestTier(tiers, dist) + " aus " + dist + " Blöcken vor dir";
        src.sendSuccess(() -> net.minecraft.network.chat.Component.literal(msg), false);
        return 1;
    }

    /** Nächste Stufe auf logarithmischer Skala (0/5/20/50/... liegen ungleichmäßig). */
    static int nearestTier(int[] tiers, double dist) {
        double ld = Math.log(dist + 2.0);
        int best = tiers[0];
        double bestDiff = Double.MAX_VALUE;
        for (int t : tiers) {
            double diff = Math.abs(Math.log(t + 2.0) - ld);
            if (diff < bestDiff) { bestDiff = diff; best = t; }
        }
        return best;
    }

    private static GunShotSoundSettings silent(GunShotSoundSettings s) {
        if (s == null) return null;
        return new GunShotSoundSettings(SILENT, s.minPitch(), s.maxPitch(), s.start(), s.peak(), s.end());
    }

    public static boolean hasSuppressor(ItemStack stack) {
        AttachmentMap map = stack.get(DataComponentRegistry.ATTACHMENT.get());
        if (map == null || map.attachments() == null) return false;
        for (ResourceLocation rl : map.attachments().values()) {
            if (rl != null && rl.getPath().contains("suppressor")) return true;
        }
        return false;
    }
}
