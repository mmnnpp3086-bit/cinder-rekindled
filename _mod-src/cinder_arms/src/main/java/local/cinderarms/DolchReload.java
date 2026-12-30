package local.cinderarms;

import io.redspace.irons_artifice.item.TopLoadConfig;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

/**
 * Nachladen der Dolch 96, wie bei der Mosin-Nagant (MosinReload) beide Wege in einer Animation (Zeiten: tools/dolch_96/GenDolchAnimations.java):
 * Verschluss auf (0 - 0,7 s), Ladestreifen mit zehn Patronen (0,7 - 2,0 s), neun einzelne Patronen (2,0 - 5,6 s), Verschluss zu (5,6 - 6,2 s).
 * Leer und genug Munition für ein volles Magazin: Ladestreifen, dann direkt zum Schließen. Sonst jede fehlende Patrone einzeln.
 */
public final class DolchReload {
    public static final double OPEN = 0.7, CLIP_END = 2.0, ROUND = 0.4, CLOSE = 5.6, END = 6.2;

    /** Ladestreifen ganz leer gedrückt / einzelne Patrone drin, ab Beginn des Handgriffs. */
    public static final double CLIP_IN = 0.8, ROUND_IN = 0.26;

    public static final TopLoadConfig SINGLES = new TopLoadConfig(OPEN, CLOSE - ROUND, ROUND);
    /** loopDuration 0: der Sprung hängt nicht von der Patronenzahl ab. */
    public static final TopLoadConfig CLIP = new TopLoadConfig(CLIP_END, CLOSE, 0.0);

    /** Ganze Zeitleiste. */
    public static final int TIMELINE_TICKS = (int) Math.round(END * 20);
    /** Dauer mit Ladestreifen (2,6 s), steht so auch im Tooltip. */
    public static final int CLIP_TICKS = (int) Math.round((END - (CLOSE - CLIP_END)) * 20);

    private DolchReload() {}

    @Nullable
    public static TopLoadConfig skipFor(ItemStack stack, @Nullable TopLoadConfig topLoad) {
        return topLoad == null && stack.is(CinderArms.DOLCH_96.get()) ? CLIP : topLoad;
    }
}
