package local.cinderarms;

import io.redspace.irons_artifice.item.GunplayManager;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/**
 * Salve des Avtomat: ein Abzug = drei Schüsse im Abstand von 0,1 s. Der Client meldet nur den ersten Schuss, die beiden
 * anderen feuert der Server in die aktuelle Blickrichtung des Schützen (unabhängig von Netzwerk-Schwankungen). Jeder ist
 * ein normaler Schuss von Iron's: eigene Patrone, eigener Verschleiß, eigener Rückstoß. Sind weniger als drei Patronen im
 * Magazin, kommen nur diese. Waffe weglegen oder nachladen bricht die Salve ab.
 * Die Feuerpause läuft ab dem ersten Schuss für die ganze Salve (mixin/GunplayManagerMixin), Kamera: client/AvtomatRecoil.
 */
public final class AvtomatBurst {
    public static final int SHOTS = 3;
    /** Ticks zwischen den Schüssen einer Salve. */
    public static final int INTERVAL = 2;
    /** Kürzeste Feuerpause, auch mit Feuerraten-Modifiern: die nächste Salve beginnt erst nach der laufenden. */
    public static final int MIN_DELAY = SHOTS * INTERVAL;

    private static final class Pending {
        final LivingEntity shooter;
        final ItemStack stack;
        final Vec3 direction;
        int left = SHOTS - 1;
        int wait = INTERVAL;

        Pending(LivingEntity shooter, ItemStack stack, Vec3 direction) {
            this.shooter = shooter;
            this.stack = stack;
            this.direction = direction;
        }
    }

    private static final List<Pending> PENDING = new ArrayList<>();
    /** Schütze, dessen Folgeschuss gerade läuft. Im Einzelspieler ruft auch der Client-Thread tryFire auf, dort ist es ein anderes Objekt. */
    private static volatile LivingEntity following;

    private AvtomatBurst() {}

    public static void register() {
        NeoForge.EVENT_BUS.addListener(AvtomatBurst::onServerTick);
        NeoForge.EVENT_BUS.addListener((ServerStoppedEvent event) -> PENDING.clear());
    }

    /** Zweiter oder dritter Schuss einer Salve. */
    public static boolean isFollowUp(LivingEntity shooter) {
        return shooter != null && shooter == following;
    }

    /** Nur Server: erster Schuss, die übrigen folgen. */
    public static void begin(LivingEntity shooter, ItemStack stack, Vec3 direction) {
        PENDING.removeIf(p -> p.shooter == shooter);
        PENDING.add(new Pending(shooter, stack, direction));
    }

    private static void onServerTick(ServerTickEvent.Post event) {
        if (PENDING.isEmpty()) return;
        for (Iterator<Pending> it = PENDING.iterator(); it.hasNext(); ) {
            Pending p = it.next();
            if (--p.wait > 0) continue;
            if (!fire(p) || --p.left <= 0) it.remove();
            else p.wait = INTERVAL;
        }
    }

    private static boolean fire(Pending p) {
        if (p.shooter.isRemoved() || p.stack.isEmpty() || p.shooter.getMainHandItem() != p.stack) return false;
        following = p.shooter;
        try {
            return GunplayManager.tryFire(p.shooter, p.shooter instanceof Player ? p.shooter.getLookAngle() : p.direction).fired();
        } finally {
            following = null;
        }
    }
}
