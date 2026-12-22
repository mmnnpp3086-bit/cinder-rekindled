package local.cinderarms;

import io.redspace.irons_artifice.item.TopLoadConfig;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

/**
 * Nachladen der Mosin-Nagant. Die eine Nachlade-Animation enthält beide Wege (Zeiten: tools/mosin_nagant/GenMosinAnimations.java):
 * Verschluss auf (0 - 0,7 s), Ladestreifen (0,7 - 1,7 s), vier einzelne Patronen (1,7 - 3,7 s), Verschluss zu (3,7 - 4,5 s).
 * Teilweise geladen: Iron's TopLoadConfig SINGLES springt über den Ladestreifen zu den fehlenden Patronen.
 * Komplett leer und genug Munition für ein volles Magazin: Iron's würde ohne Sprung alles abspielen, stattdessen
 * springt CLIP nach dem Ladestreifen direkt zum Schließen (mixin/ReloadStateMixin).
 * Leer mit weniger als fünf Patronen im Inventar: kein voller Ladestreifen, also einzeln.
 */
public final class MosinReload {
    public static final double OPEN = 0.7, CLIP_END = 1.7, ROUND = 0.5, CLOSE = 3.7, END = 4.5;

    public static final TopLoadConfig SINGLES = new TopLoadConfig(OPEN, CLOSE - ROUND, ROUND);
    /** loopDuration 0: der Sprung hängt nicht von der Patronenzahl ab. */
    public static final TopLoadConfig CLIP = new TopLoadConfig(CLIP_END, CLOSE, 0.0);

    /** Ganze Zeitleiste. */
    public static final int TIMELINE_TICKS = (int) Math.round(END * 20);
    /** Dauer mit Ladestreifen (2,5 s), steht so auch im Tooltip. */
    public static final int CLIP_TICKS = (int) Math.round((END - (CLOSE - CLIP_END)) * 20);

    private MosinReload() {}

    @Nullable
    public static TopLoadConfig skipFor(ItemStack stack, @Nullable TopLoadConfig topLoad) {
        return topLoad == null && stack.is(CinderArms.MOSIN_NAGANT.get()) ? CLIP : topLoad;
    }
}
