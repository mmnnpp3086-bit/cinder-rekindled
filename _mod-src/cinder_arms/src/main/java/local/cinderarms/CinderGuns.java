package local.cinderarms;

import io.redspace.irons_artifice.client.sounds.GunShotSoundSettings;
import io.redspace.irons_artifice.data.FireMode;
import io.redspace.irons_artifice.data.MuzzleFlashType;
import io.redspace.irons_artifice.item.animation_adjuster.AnimationAdjuster;
import io.redspace.irons_artifice.data.PlayableSound;
import io.redspace.irons_artifice.data.RecoilProfile;
import io.redspace.irons_artifice.data.ShotComponentTemplate;
import io.redspace.irons_artifice.gun.ArmPoseKind;
import io.redspace.irons_artifice.gun.GunProfile;
import io.redspace.irons_artifice.gun.Guns;
import io.redspace.irons_artifice.registry.IronsArtificeSounds;
import net.minecraft.sounds.SoundEvents;

/**
 * Werte der Clockwork Rifle (Iron's Artifice 1.2.0, Guns.CLOCKWORK_RIFLE) mit den Cinder-Änderungen.
 * Im Spiel lassen sich Schaden/Streuung/Kugeltempo zusätzlich über
 * config/irons_artifice-server.toml ([[guns.overrides]] item = "cinder_arms:clockwork_smg") anpassen.
 */
public final class CinderGuns {
    /** Magazingröße der SMG (Rifle: 10). */
    public static final int SMG_MAGAZINE = 20;

    /** Rifle: Streuung 2.0 im Code, in Cinder per Config auf 2.1 gesetzt. SMG = 2.1 + 1 + 0.5 (Accuracy -1, dann nochmal -0,5). */
    public static final double SMG_SPREAD = 3.6;

    /** Schaden (Rifle: 7). */
    public static final double SMG_DAMAGE = 6.0;

    /** Nachladezeit in Ticks: Rifle 30 + 0,25 s (5 Ticks). */
    public static final int SMG_RELOAD_TICKS = 35;

    /** Flintlock nutzt bulletSpeedMultiplier(0.75); die Rifle das Standardtempo. */
    public static final double FLINTLOCK_BULLET_SPEED_MULTIPLIER = 0.75;

    public static final GunProfile CLOCKWORK_SMG = GunProfile.builder(
                    SMG_MAGAZINE,
                    6,          // Modifier-Slots wie Rifle (der Cinder-Patch von Iron's Artifice setzt ohnehin fest 3)
                    SMG_RELOAD_TICKS,
                    FireMode.AUTO,
                    ArmPoseKind.RIFLE,
                    ShotComponentTemplate.builder(
                                    SMG_DAMAGE,
                                    SMG_SPREAD,
                                    0.05,       // Rückstoß auf den Spieler wie Rifle
                                    4,          // Feuerpause in Ticks wie Rifle
                                    RecoilProfile.of(7.5f, 0.35f, 0.6f, 6969))
                            .bulletSpeedMultiplier(FLINTLOCK_BULLET_SPEED_MULTIPLIER)
                            // Platzhalter: der echte Schuss-Sound kommt aus GunSounds (Distanz-System)
                            .gunshotSound(
                                    GunShotSoundSettings.standardShot(IronsArtificeSounds.BLACKPOWDER_REVOLVER_SHOOT, 1.0f),
                                    GunShotSoundSettings.standardEcho(IronsArtificeSounds.BULLET_ECHO_GENERIC_PISTOL, 0.9f),
                                    PlayableSound.holder(SoundEvents.DISPENSER_FAIL))
                            .build())
            // Magazin-Sounds und Equip-Sound der Rifle
            .reloadCues(Guns.CLOCKWORK_RIFLE.reloadCues())
            .equipSound(Guns.CLOCKWORK_RIFLE.equipSound())
            .animationAdjusters(new SmgMagazineAdjuster())
            .build();

    /** Over/Under: zwei Läufe (Blunderbuss-Modell mit Doppelhahn-Animation) = 2 Schuss pro Ladung. */
    public static final int OVER_UNDER_MAGAZINE = 2;

    /** Musket: Streuung 0.5 im Code, in Cinder per Config auf 1.0 gesetzt. */
    public static final double OVER_UNDER_SPREAD = 1.0;

    /**
     * Over/Under: Modell, Animationen, Nachlade-Sounds der Blunderbuss, Werte der Musket, 1 Projektil pro Schuss
     * (Blunderbuss: 8). Nachlade-Cues laufen auf der Animations-Zeitachse und skalieren mit der Nachladezeit mit.
     */
    public static final GunProfile OVER_UNDER = GunProfile.builder(
                    OVER_UNDER_MAGAZINE,
                    5,          // Modifier-Slots wie Musket
                    30,         // Nachladezeit Blunderbuss (1,5 s), auf Nutzerwunsch statt Musket (60)
                    FireMode.SEMI,
                    ArmPoseKind.RIFLE,
                    ShotComponentTemplate.builder(
                                    18.0,       // Schaden Musket
                                    OVER_UNDER_SPREAD,
                                    0.0,        // Rückstoß auf den Spieler wie Musket
                                    1,          // Feuerpause wie Musket
                                    RecoilProfile.of(30.0f, 0.45f, 1.9f, 111))
                            .bulletSpeedMultiplier(1.5)
                            // Platzhalter: der echte Schuss-Sound kommt aus GunSounds (Distanz-System)
                            .gunshotSound(
                                    GunShotSoundSettings.standardShot(IronsArtificeSounds.MUSKET_SHOOT, 1.0f),
                                    GunShotSoundSettings.standardEcho(IronsArtificeSounds.BULLET_ECHO_MUZZLELOADER, 1.15f),
                                    PlayableSound.holder(SoundEvents.DISPENSER_FAIL))
                            .muzzleFlash(MuzzleFlashType.LARGE)
                            .build())
            .reloadCues(Guns.BLUNDERBUSS.reloadCues())
            .equipSound(Guns.BLUNDERBUSS.equipSound())
            .animationAdjusters(AnimationAdjuster.DOUBLE_BARREL_HAMMER)
            .build();

    private CinderGuns() {}
}
