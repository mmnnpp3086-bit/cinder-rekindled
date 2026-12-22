package local.cinderarms;

import io.redspace.irons_artifice.data.PlayableSound;
import io.redspace.irons_artifice.data.ReloadCue;
import io.redspace.irons_artifice.data.ReloadCueStack;
import io.redspace.irons_artifice.registry.IronsArtificeSounds;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;

/**
 * Nachladen des Avtomat: je fünf fehlende Patronen ein Ladestreifen, der Rest einzeln (7 = ein Ladestreifen + 2 Patronen).
 * Iron's kann in einer Nachlade-Animation nur eine Stelle überspringen, das reicht dafür nicht. Deshalb hat jede Anzahl
 * eine eigene Animation "reload_n" mit eigener Dauer und eigenen Sounds (mixin/ReloadStateMixin, mixin/GunplayManagerMixin):
 * Verschluss auf (0,7 s), Ladestreifen (je 1,0 s), einzelne Patronen (je 0,5 s), Verschluss zu (0,8 s).
 * Die Zeiten stehen genauso in tools/avtomat/GenAvtomatAnimations.java.
 */
public final class AvtomatReload {
    public static final int CLIP_ROUNDS = 5;
    public static final double OPEN = 0.7, CLIP = 1.0, ROUND = 0.5, CLOSE = 0.8;

    private AvtomatReload() {}

    public static boolean isAvtomat(ItemStack stack) {
        return stack.is(CinderArms.AVTOMAT.get());
    }

    public static int clips(int rounds) {
        return rounds / CLIP_ROUNDS;
    }

    public static int singles(int rounds) {
        return rounds % CLIP_ROUNDS;
    }

    /** Beginn der einzelnen Patronen. */
    public static double singlesStart(int rounds) {
        return OPEN + CLIP * clips(rounds);
    }

    /** Beginn des Schließens. */
    public static double closeStart(int rounds) {
        return singlesStart(rounds) + ROUND * singles(rounds);
    }

    public static int ticks(int rounds) {
        return (int) Math.round((closeStart(rounds) + CLOSE) * 20);
    }

    public static String animation(int rounds) {
        return "reload_" + Mth.clamp(rounds, 1, CinderGuns.AVTOMAT_MAGAZINE);
    }

    public static ReloadCueStack cues(int rounds) {
        List<ReloadCue> cues = new ArrayList<>();
        cues.add(new ReloadCue(0.0f, PlayableSound.of(IronsArtificeSounds.SIX_SHOOTER_HOLSTER, 1.25f, 0.75f, 0.85f)));
        cues.add(new ReloadCue(0.4f, PlayableSound.of(GunSounds.BOLT_OPEN, 1.25f, 0.95f, 1.05f)));
        for (int i = 0; i < clips(rounds); i++) {
            double start = OPEN + CLIP * i;
            cues.add(new ReloadCue((float) (start + 0.27), PlayableSound.of(GunSounds.CLIP_SEAT, 1.25f, 1.0f, 1.1f)));
            cues.add(new ReloadCue((float) (start + 0.45), PlayableSound.of(IronsArtificeSounds.CLOCKWORK_RIFLE_INSERT_MAG, 1.25f, 1.05f, 1.15f)));
        }
        for (int i = 0; i < singles(rounds); i++) {
            cues.add(new ReloadCue((float) (singlesStart(rounds) + ROUND * i + 0.12), PlayableSound.of(IronsArtificeSounds.ARQUEBUS_LOAD, 1.25f, 0.95f, 1.1f)));
        }
        cues.add(new ReloadCue((float) (closeStart(rounds) + 0.27), PlayableSound.of(GunSounds.BOLT_CLOSE, 1.25f, 0.95f, 1.05f)));
        return ReloadCueStack.of(cues.toArray(new ReloadCue[0]));
    }
}
