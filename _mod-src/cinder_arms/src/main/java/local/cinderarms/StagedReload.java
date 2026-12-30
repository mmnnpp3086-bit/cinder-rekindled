package local.cinderarms;

import io.redspace.irons_artifice.data.ReloadResult;
import io.redspace.irons_artifice.item.GunItem;
import io.redspace.irons_artifice.item.GunplayManager;
import io.redspace.irons_artifice.item.ReloadState;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

/**
 * Nachladen Patrone für Patrone: Iron's füllt das Magazin erst am Ende der Animation. Bei allen Waffen, die einzeln oder mit
 * Ladestreifen laden, kommt jede Patrone hier genau dann ins Magazin (und aus dem Inventar), wenn die Hand sie in der Animation
 * hineindrückt (mixin/ReloadStateMixin). Abbrechen: client/ReloadAbort und AbortReloadPayload.
 * Die Zeiten sind Sekunden auf der Nachlade-Animation, wie in tools/.../Gen*Animations.java bzw. den Animationen von Iron's und epiaa.
 */
public final class StagedReload {
    /** Zeitpunkt auf der Animation und wie viele Patronen dann drin sind. */
    public record Insert(double time, int rounds) {}

    /** Gleichmäßige Folge von Handgriffen: erster Zeitpunkt, Abstand, Anzahl. */
    private record Loop(double first, double period, int count) {}

    private static final Map<ResourceLocation, Loop> LOOPS = Map.ofEntries(
            loop("cinder_arms:vetterli_71", 0.8 + 0.25, 0.4, CinderGuns.VETTERLI_71_MAGAZINE),
            loop("cinder_arms:vetterli_71_cyclone", 0.8 + 0.25, 0.4, CinderGuns.VETTERLI_71_CYCLONE_MAGAZINE),
            loop("cinder_arms:ranger_73", 0.6 + 0.26, 0.4, CinderGuns.RANGER_73_MAGAZINE),
            loop("cinder_arms:frontier_73c", 0.6 + 0.26, 0.4, CinderGuns.FRONTIER_73C_MAGAZINE),
            loop("cinder_arms:alamo", 0.9 + 0.31, 0.5, CinderGuns.ALAMO_MAGAZINE),
            loop("cinder_arms:conversion", 0.7 + 0.86, 1.1, CinderGuns.CONVERSION_MAGAZINE),
            loop("cinder_arms:conversion_chain", 0.7 + 0.86, 1.1, CinderGuns.CONVERSION_CHAIN_MAGAZINE),
            loop("cinder_arms:uppercut", CinderGuns.CONVERSION_LOOP_START + LongCartridgeAdjuster.PUSHED_IN, CinderGuns.UPPERCUT_ROUND, CinderGuns.CONVERSION_MAGAZINE),
            loop("cinder_arms:chaincut", CinderGuns.CONVERSION_LOOP_START + LongCartridgeAdjuster.PUSHED_IN, CinderGuns.UPPERCUT_ROUND, CinderGuns.CONVERSION_CHAIN_MAGAZINE),
            loop("cinder_arms:gallup", 0.4 + 0.8, 1.0, CinderGuns.GALLUP_MAGAZINE),
            // ein Handgriff für das ganze Magazin; geschossen wird erst, wenn der Ladehebel wieder vorne ist (Ende des Nachladens)
            loop("cinder_arms:falli", CinderGuns.FALLI_MAGAZINE_IN, 1.0, 1),
            loop("cinder_arms:geraet_06", CinderGuns.GERAET_06_MAGAZINE_IN, 1.0, 1),
            loop("cinder_arms:berthier_chauchat", CinderGuns.BERTHIER_CHAUCHAT_MAGAZINE_IN, 1.0, 1),
            loop("cinder_arms:chauchat", CinderGuns.CHAUCHAT_MAGAZINE_IN, 1.0, 1),
            loop("cinder_arms:ppr", CinderGuns.PPR_MAGAZINE_IN, 1.0, 1),
            loop("cinder_arms:ppr_cutter", CinderGuns.PPR_MAGAZINE_IN, 1.0, 1),
            // Lercker: das Magazin zählt erst, wenn die Kappe wieder vorne ist
            loop("cinder_arms:lercker", CinderGuns.LERCKER_RELEASE + 0.04, 1.0, 1),
            loop("cinder_arms:lercker_elite", CinderGuns.LERCKER_RELEASE + 0.04, 1.0, 1),
            loop("cinder_arms:vss", CinderGuns.VSS_MAGAZINE_IN, 1.0, 1),
            // die Animation hat nur vier Handgriffe, das Magazin fasst im Pack 6 (qs_arms_tweaks): dann manchmal zwei auf einmal
            loop("irons_artifice:arquebus", 0.8333, 0.3333, 4),
            // der Sprung zu den fehlenden Patronen (1,1 s) liegt direkt auf dem ersten Handgriff
            loop("epiaa:bolt_action_rifle", 1.1, 0.4, 5));

    /** Mosin-Nagant und Avtomat: Ladestreifen ganz hineingedrückt / einzelne Patrone drin, ab Beginn des Handgriffs. */
    private static final double CLIP_IN = 0.64, ROUND_IN = 0.32;

    private static final double EPSILON = 1.0E-4;

    private StagedReload() {}

    private static Map.Entry<ResourceLocation, Loop> loop(String id, double first, double period, int count) {
        return Map.entry(ResourceLocation.parse(id), new Loop(first, period, count));
    }

    /** Alle Handgriffe dieses Nachladens in Reihenfolge, zusammen roundsToLoad Patronen; leer bei Waffen, die alles auf einmal laden. */
    public static List<Insert> inserts(ItemStack stack, ReloadState state) {
        int rounds = state.roundsToLoad();
        List<Insert> all = new ArrayList<>();
        if (rounds <= 0) return all;
        if (AvtomatReload.isAvtomat(stack)) {
            for (int i = 0; i < AvtomatReload.clips(rounds); i++) {
                all.add(new Insert(AvtomatReload.OPEN + AvtomatReload.CLIP * i + CLIP_IN, AvtomatReload.CLIP_ROUNDS));
            }
            for (int i = 0; i < AvtomatReload.singles(rounds); i++) {
                all.add(new Insert(AvtomatReload.singlesStart(rounds) + AvtomatReload.ROUND * i + ROUND_IN, 1));
            }
            return all;
        }
        List<Double> times = new ArrayList<>();
        if (stack.is(CinderArms.MOSIN_NAGANT.get())) {
            addIfPlayed(times, state, MosinReload.OPEN + CLIP_IN);
            for (double start = MosinReload.CLIP_END; start < MosinReload.CLOSE - EPSILON; start += MosinReload.ROUND) {
                addIfPlayed(times, state, start + ROUND_IN);
            }
        } else if (stack.is(CinderArms.BERTHIER.get())) {
            addIfPlayed(times, state, BerthierReload.OPEN + BerthierReload.CLIP_IN);
            for (double start = BerthierReload.CLIP_END; start < BerthierReload.CLOSE - EPSILON; start += BerthierReload.ROUND) {
                addIfPlayed(times, state, start + BerthierReload.ROUND_IN);
            }
        } else if (stack.is(CinderArms.DOLCH_96.get())) {
            addIfPlayed(times, state, DolchReload.OPEN + DolchReload.CLIP_IN);
            for (double start = DolchReload.CLIP_END; start < DolchReload.CLOSE - EPSILON; start += DolchReload.ROUND) {
                addIfPlayed(times, state, start + DolchReload.ROUND_IN);
            }
        } else {
            Loop loop = LOOPS.get(BuiltInRegistries.ITEM.getKey(stack.getItem()));
            if (loop == null) return all;
            for (int i = 0; i < loop.count(); i++) addIfPlayed(times, state, loop.first() + loop.period() * i);
        }
        // normalerweise ein Handgriff pro Patrone (Ladestreifen: einer für alle)
        int n = times.size(), done = 0;
        for (int i = 0; i < n; i++) {
            int upTo = Math.ceilDiv(rounds * (i + 1), n);
            if (upTo > done) all.add(new Insert(times.get(i), upTo - done));
            done = upTo;
        }
        return all;
    }

    /** Was Iron's überspringt, sieht man nicht und zählt nicht. */
    private static void addIfPlayed(List<Double> times, ReloadState state, double time) {
        boolean skipped = state.hasSkip() && time > state.skipAt() + EPSILON && time <= state.skipTo() + EPSILON;
        if (!skipped && time < state.duration()) times.add(time);
    }

    private static int loadedAt(List<Insert> inserts, double progress) {
        int rounds = 0;
        for (Insert insert : inserts) if (insert.time() <= progress + EPSILON) rounds += insert.rounds();
        return rounds;
    }

    /**
     * Nur Server, nach jedem Tick des Nachladens.
     * @param before Stand vor dem Tick
     * @param finished Ergebnis von Iron's: nicht null, wenn die Animation fertig ist (dann würde Iron's das Magazin füllen)
     * @return null, wenn hier schon alles geladen wurde
     */
    @Nullable
    public static ReloadState afterTick(ItemStack stack, Entity owner, ReloadState before, @Nullable ReloadState finished) {
        // Mechanical Reloader (Q's Arms) lädt auch weggesteckte Waffen nach: ohne Animation, also wie bisher alles am Ende
        if (!(owner instanceof LivingEntity living) || living.getMainHandItem() != stack && living.getOffhandItem() != stack) return finished;
        List<Insert> inserts = inserts(stack, before);
        if (inserts.isEmpty()) return finished;

        double reached = before.progress() + before.speed() / 20.0;
        int target = finished != null ? before.roundsToLoad() : loadedAt(inserts, reached);
        // leeres Magazin: auch das nachholen, was während des Wegsteckens fällig war
        int already = GunItem.getMagazine(stack).isEmpty() ? 0 : loadedAt(inserts, before.progress());
        if (target > already) {
            ReloadResult result = GunplayManager.attemptFinishReload(living, stack, target - already);
            if (result == ReloadResult.NO_AMMO) {
                // Munition ist unterwegs verschwunden
                stop(living, stack);
                if (living instanceof Player player) GunItem.playReloadFeedback(player.level(), player, result);
            }
        }
        return null;
    }

    /** Kann der Abzug das Nachladen abbrechen? Nur wenn schon etwas im Magazin ist. */
    public static boolean canAbort(ItemStack stack) {
        ReloadState state = ReloadState.get(stack);
        return state != null && stack.getItem() instanceof GunItem && !GunItem.getMagazine(stack).isEmpty() && !inserts(stack, state).isEmpty();
    }

    /** Server: Nachladen abbrechen (jede Waffe), das Geladene bleibt. Die Animation endet für alle Spieler in der Nähe. */
    public static void abort(LivingEntity living, InteractionHand hand) {
        ItemStack stack = living.getItemInHand(hand);
        if (living.isAlive() && !living.isSpectator() && stack.getItem() instanceof GunItem && ReloadState.has(stack)) stop(living, stack);
    }

    private static void stop(LivingEntity living, ItemStack stack) {
        ReloadState.remove(stack);
        GunplayManager.cancelGunAnimation(living, stack);
    }
}
