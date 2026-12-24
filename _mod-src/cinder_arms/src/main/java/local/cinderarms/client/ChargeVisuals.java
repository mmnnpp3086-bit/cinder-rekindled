package local.cinderarms.client;

import it.unimi.dsi.fastutil.ints.Int2ObjectMap;
import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import local.cinderarms.ChargeShot;
import local.cinderarms.ChargeStatePayload;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.common.NeoForge;

/** Wer gerade seine Gerät 06 auflädt oder abgefeuert hat: für Lamellen und Luft (VentAir), Leiste (ChargeBar) und Ton (ChargeSound). */
public final class ChargeVisuals {
    /** So lange gehen die Lamellen nach einem Abbruch wieder zu. */
    private static final int CLOSE_MS = 260;
    /** Ansaugen und Abbruch erst ab hier hörbar, einzelne Schüsse bleiben ohne. */
    private static final int SOUND_FROM_MS = 200, HISS_MS = 350;
    /** Der Server meldet jedes Aufladen alle ChargeShot.REPEAT_TICKS neu; bleibt das aus, ist es vorbei. */
    private static final int LOST_MS = 1800;
    /** Luftstoß beim Schuss: ohne Ladung kürzer als die Feuerpause (250 ms), voll geladen länger. */
    private static final int BLAST_MS = 240, BLAST_FULL_MS = 650;

    static final class Charge {
        final long gun, start;
        final boolean own;
        long stop = -1, heard = Util.getMillis();
        Vec3 position;
        final ChargeSound sound = new ChargeSound();

        Charge(long gun, long start, boolean own, Vec3 position) {
            this.gun = gun;
            this.start = start;
            this.own = own;
            this.position = position;
        }

        int elapsed() {
            return (int) ((stop < 0 ? Util.getMillis() : stop) - start);
        }

        /** 0 bis 1, nach dem Abbruch schnell zurück auf 0. */
        float level() {
            float charge = Mth.clamp(elapsed() / (float) ChargeShot.CHARGE_MS, 0, 1);
            return stop < 0 ? charge : charge * Math.max(0, 1 - (Util.getMillis() - stop) / (float) CLOSE_MS);
        }

        private void update(int entity) {
            if (stop >= 0) return;
            Entity holder = Minecraft.getInstance().level.getEntity(entity);
            if (holder != null) position = ChargeShot.soundPosition(holder);
            if (elapsed() >= SOUND_FROM_MS) sound.update(own ? null : position, elapsed());
        }
    }

    /** Luftstoß eines Schusses. */
    static final class Blast {
        final long gun, start = Util.getMillis();
        final float power;
        final int duration;

        Blast(long gun, float power) {
            this.gun = gun;
            this.power = power;
            this.duration = (int) Mth.lerp(power, BLAST_MS, BLAST_FULL_MS);
        }

        /** 0 bis 1 über die Dauer, darüber vorbei. */
        float progress() {
            return (Util.getMillis() - start) / (float) duration;
        }
    }

    private static final Int2ObjectMap<Charge> CHARGES = new Int2ObjectOpenHashMap<>();
    private static final Int2ObjectMap<Blast> BLASTS = new Int2ObjectOpenHashMap<>();

    private ChargeVisuals() {}

    public static void register() {
        NeoForge.EVENT_BUS.addListener(ChargeVisuals::onClientTick);
        NeoForge.EVENT_BUS.addListener((ClientPlayerNetworkEvent.LoggingOut event) -> clear());
    }

    /** Ladung dieser Waffe in der Hand des Trägers, null wenn sie nicht aufgeladen wird. */
    static Charge get(Entity holder, long gun) {
        Charge charge = holder == null || CHARGES.isEmpty() ? null : CHARGES.get(holder.getId());
        return charge != null && charge.gun == gun ? charge : null;
    }

    static Blast blast(Entity holder, long gun) {
        Blast blast = holder == null || BLASTS.isEmpty() ? null : BLASTS.get(holder.getId());
        return blast != null && blast.gun == gun && blast.progress() < 1 ? blast : null;
    }

    public static void receive(ChargeStatePayload p) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.level == null) return;
        boolean own = minecraft.player != null && minecraft.player.getId() == p.entity();
        switch (p.state()) {
            case CHARGING -> {
                Charge running = CHARGES.get(p.entity());
                if (running != null && running.stop < 0 && running.gun == p.gun()) {
                    running.heard = Util.getMillis();
                    running.position = p.position();
                } else {
                    start(p.entity(), p.gun(), p.elapsed(), own, p.position());
                }
            }
            case FIRED -> fired(p.entity(), p.gun(), p.elapsed() / (float) ChargeShot.CHARGE_MS);
            case ABORTED -> {
                if (own) ChargeTrigger.endedByServer(p.sequence());
                else aborted(p.entity());
            }
        }
    }

    static void start(int entity, long gun, int elapsed, boolean own, Vec3 position) {
        Charge old = CHARGES.put(entity, new Charge(gun, Util.getMillis() - elapsed, own, position));
        if (old != null) old.sound.end();
    }

    static void fired(int entity, long gun, float power) {
        Charge charge = CHARGES.remove(entity);
        if (charge != null) charge.sound.end();
        BLASTS.put(entity, new Blast(gun, Mth.clamp(power, 0, 1)));
    }

    static void aborted(int entity) {
        Charge charge = CHARGES.get(entity);
        if (charge == null || charge.stop >= 0) return;
        charge.stop = Util.getMillis();
        charge.sound.end();
        if (charge.elapsed() >= HISS_MS) ChargeSound.hiss(charge.own ? null : charge.position, charge.level());
    }

    private static void clear() {
        CHARGES.values().forEach(charge -> charge.sound.end());
        CHARGES.clear();
        BLASTS.clear();
        ChargeTrigger.reset();
    }

    private static void onClientTick(ClientTickEvent.Post event) {
        if (Minecraft.getInstance().level == null) return;
        BLASTS.values().removeIf(blast -> blast.progress() >= 1);
        CHARGES.int2ObjectEntrySet().removeIf(entry -> {
            Charge charge = entry.getValue();
            boolean lost = charge.stop < 0 && !charge.own && Util.getMillis() - charge.heard > LOST_MS;
            if (lost || charge.stop >= 0 && charge.level() <= 0) {
                charge.sound.end();
                return true;
            }
            charge.update(entry.getIntKey());
            return false;
        });
    }
}
