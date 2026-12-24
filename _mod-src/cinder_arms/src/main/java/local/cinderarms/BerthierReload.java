package local.cinderarms;

import io.redspace.irons_artifice.item.TopLoadConfig;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

/**
 * Nachladen der Berthier, wie bei der Mosin-Nagant beide Wege in einer Animation (Zeiten: tools/berthier/GenBerthierAnimations.java):
 * Verschluss auf (0 - 0,8 s), Ladestreifen (0,8 - 1,6 s), zwei einzelne Patronen (1,6 - 2,4 s), Verschluss zu (2,4 - 3,2 s).
 * Leer und genug Munition: der ganze Dreier-Ladestreifen, 2,4 s. Sonst einzeln wie die Vetterli, 1,6 s + 0,4 s pro Patrone.
 */
public final class BerthierReload {
    public static final double OPEN = 0.8, CLIP_END = 1.6, ROUND = 0.4, CLOSE = 2.4, END = 3.2;
    /** Ladestreifen ganz hineingedrückt / einzelne Patrone drin, ab Beginn des Handgriffs. */
    public static final double CLIP_IN = 0.55, ROUND_IN = 0.26;

    public static final TopLoadConfig SINGLES = new TopLoadConfig(OPEN, CLOSE - ROUND, ROUND);
    /** loopDuration 0: der Sprung hängt nicht von der Patronenzahl ab. */
    public static final TopLoadConfig CLIP = new TopLoadConfig(CLIP_END, CLOSE, 0.0);

    /** Ganze Zeitleiste. */
    public static final int TIMELINE_TICKS = (int) Math.round(END * 20);
    /** Dauer mit Ladestreifen (2,4 s), steht so auch im Tooltip. */
    public static final int CLIP_TICKS = (int) Math.round((END - (CLOSE - CLIP_END)) * 20);

    private BerthierReload() {}

    @Nullable
    public static TopLoadConfig skipFor(ItemStack stack, @Nullable TopLoadConfig topLoad) {
        return topLoad == null && stack.is(CinderArms.BERTHIER.get()) ? CLIP : topLoad;
    }
}
