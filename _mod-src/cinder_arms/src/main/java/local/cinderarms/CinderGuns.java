package local.cinderarms;

import java.util.ArrayList;
import java.util.List;
import io.redspace.irons_artifice.client.sounds.GunShotSoundSettings;
import io.redspace.irons_artifice.data.FireCycleCue;
import io.redspace.irons_artifice.data.FireCycleCueStack;
import io.redspace.irons_artifice.data.FireMode;
import io.redspace.irons_artifice.data.HandOccupancy;
import io.redspace.irons_artifice.data.MuzzleFlashType;
import io.redspace.irons_artifice.item.TopLoadConfig;
import io.redspace.irons_artifice.item.animation_adjuster.AnimationAdjuster;
import io.redspace.irons_artifice.data.PlayableSound;
import io.redspace.irons_artifice.data.RecoilProfile;
import io.redspace.irons_artifice.data.ReloadCue;
import io.redspace.irons_artifice.data.ReloadCueStack;
import io.redspace.irons_artifice.data.ShotComponentTemplate;
import io.redspace.irons_artifice.data.ShotComponents;
import io.redspace.irons_artifice.gun.ArmPoseKind;
import io.redspace.irons_artifice.gun.GunProfile;
import io.redspace.irons_artifice.gun.GunState;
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

    /** Nachladezeit 2 s wie die Blunderbuss (qs_arms_tweaks GunReloadSpeed). Über das Tempo statt die Ticks, damit Animation und Cues mitskalieren. */
    public static final double OVER_UNDER_RELOAD_SPEED = 1.5 / 2.0;

    /**
     * Over/Under: Modell, Animationen, Nachlade-Sounds der Blunderbuss, Werte der Musket, 1 Projektil pro Schuss
     * (Blunderbuss: 8). Nachlade-Cues laufen auf der Animations-Zeitachse und skalieren mit der Nachladezeit mit.
     */
    public static final GunProfile OVER_UNDER = GunProfile.builder(
                    OVER_UNDER_MAGAZINE,
                    5,          // Modifier-Slots wie Musket
                    30,         // Zeitachse der Blunderbuss-Animation (1,5 s), mit OVER_UNDER_RELOAD_SPEED real 2 s
                    FireMode.SEMI,
                    ArmPoseKind.RIFLE,
                    ShotComponentTemplate.builder(
                                    18.0,       // Schaden Musket
                                    OVER_UNDER_SPREAD,
                                    0.0,        // Rückstoß auf den Spieler wie Musket
                                    1,          // Feuerpause wie Musket
                                    RecoilProfile.of(30.0f, 0.45f, 1.9f, 111))
                            .value(ShotComponents.RELOAD_SPEED_MULTIPLIER, OVER_UNDER_RELOAD_SPEED)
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

    /**
     * Trapdoor Rifle: Hinterlader-Variante der Musket mit eigenem Modell und exakt den Musket-Werten
     * (Streuung wie im Pack per Config: 1.0). Idle/Feuern/Equip nutzen die Musket-Animationen,
     * Nachladen ist eine eigene Animation über die Klappe (tools/trapdoor_rifle/GenReload.java), daher kein MUZZLE_LOAD_OFFSET.
     */
    public static final double TRAPDOOR_RIFLE_SPREAD = 1.0;

    public static final GunProfile TRAPDOOR_RIFLE = GunProfile.builder(
                    Guns.MUSKET.magazineCapacity(),
                    Guns.MUSKET.modifierSlots(),
                    Guns.MUSKET.reloadTimeTicks(),
                    Guns.MUSKET.fireMode(),
                    Guns.MUSKET.armPoseKind(),
                    ShotComponentTemplate.builder(
                                    18.0,       // Schaden Musket
                                    TRAPDOOR_RIFLE_SPREAD,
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
            // Zeiten in Sekunden auf der Nachlade-Animation: Klappe auf, einlegen, Klappe zu, Hahn spannen
            .reloadCues(ReloadCueStack.of(
                    new ReloadCue(0.0f, PlayableSound.of(IronsArtificeSounds.SIX_SHOOTER_HOLSTER, 1.25f, 0.75f, 0.85f)),
                    new ReloadCue(0.64f, PlayableSound.of(IronsArtificeSounds.ARQUEBUS_OPEN_BREECH, 1.25f, 0.95f, 1.1f)),
                    new ReloadCue(1.5f, PlayableSound.of(IronsArtificeSounds.ARQUEBUS_LOAD, 1.25f, 0.9f, 1.1f)),
                    new ReloadCue(1.9f, PlayableSound.of(IronsArtificeSounds.ARQUEBUS_CLOSE_BREECH, 1.25f, 0.95f, 1.1f)),
                    new ReloadCue(2.28f, PlayableSound.of(IronsArtificeSounds.COCK_HAMMER, 1.25f, 0.85f, 0.95f))))
            .equipSound(Guns.MUSKET.equipSound())
            .animationAdjusters(AnimationAdjuster.LOWER_HAMMER)
            .build();

    /** Vetterli: 6 im Röhrenmagazin + 1 im Lauf. */
    public static final int VETTERLI_71_MAGAZINE = 7;

    /** Zwischen Arquebus (12) und Bolt Action Rifle (16). */
    public static final double VETTERLI_71_DAMAGE = 14.0;
    public static final double VETTERLI_71_SPREAD = 1.1;

    /** 1,4 s zwischen zwei Schüssen = Länge der Feuer-Animation mit dem Repetieren. */
    public static final int VETTERLI_71_FIRE_DELAY = 28;

    /**
     * Vetterli: Repetierer mit eigenem Modell und eigenen Animationen (tools/vetterli_71/).
     * Die Zeiten unten gehören zur Zeitleiste in GenAnimations.java: der Verschluss geht auf und bleibt offen,
     * dann kommen nur die fehlenden Patronen (TopLoadConfig überspringt den Rest), danach geht der Verschluss zu.
     */
    public static final GunProfile VETTERLI_71 = GunProfile.builder(
                    VETTERLI_71_MAGAZINE,
                    5,
                    88,         // 4,4 s für alle sieben; sonst 1,6 s + 0,4 s pro Patrone
                    FireMode.SEMI,
                    ArmPoseKind.RIFLE,
                    ShotComponentTemplate.builder(
                                    VETTERLI_71_DAMAGE,
                                    VETTERLI_71_SPREAD,
                                    0.0,
                                    VETTERLI_71_FIRE_DELAY,
                                    RecoilProfile.of(35.0f, 0.5f, -1.9f, 1871))
                            // Platzhalter: der echte Schuss-Sound kommt aus GunSounds (Distanz-System)
                            .gunshotSound(
                                    GunShotSoundSettings.standardShot(IronsArtificeSounds.ARQUEBUS_SHOOT, 1.0f),
                                    GunShotSoundSettings.standardEcho(IronsArtificeSounds.BULLET_ECHO_GENERIC, 1.5f),
                                    PlayableSound.holder(SoundEvents.DISPENSER_FAIL))
                            .muzzleFlash(MuzzleFlashType.LARGE)
                            .build())
            .topLoadConfig(new TopLoadConfig(0.8, 3.2, 0.4))
            .reloadCues(ReloadCueStack.of(
                    new ReloadCue(0.0f, PlayableSound.of(IronsArtificeSounds.SIX_SHOOTER_HOLSTER, 1.25f, 0.75f, 0.85f)),
                    new ReloadCue(0.32f, PlayableSound.of(GunSounds.BOLT_OPEN, 1.25f, 0.95f, 1.05f)),
                    new ReloadCue(0.98f, PlayableSound.of(IronsArtificeSounds.ARQUEBUS_LOAD, 1.25f, 0.95f, 1.1f)),
                    new ReloadCue(1.38f, PlayableSound.of(IronsArtificeSounds.ARQUEBUS_LOAD, 1.25f, 0.95f, 1.1f)),
                    new ReloadCue(1.78f, PlayableSound.of(IronsArtificeSounds.ARQUEBUS_LOAD, 1.25f, 0.95f, 1.1f)),
                    new ReloadCue(2.18f, PlayableSound.of(IronsArtificeSounds.ARQUEBUS_LOAD, 1.25f, 0.95f, 1.1f)),
                    new ReloadCue(2.58f, PlayableSound.of(IronsArtificeSounds.ARQUEBUS_LOAD, 1.25f, 0.95f, 1.1f)),
                    new ReloadCue(2.98f, PlayableSound.of(IronsArtificeSounds.ARQUEBUS_LOAD, 1.25f, 0.95f, 1.1f)),
                    new ReloadCue(3.38f, PlayableSound.of(IronsArtificeSounds.ARQUEBUS_LOAD, 1.25f, 0.95f, 1.1f)),
                    new ReloadCue(3.87f, PlayableSound.of(GunSounds.BOLT_CLOSE, 1.25f, 0.95f, 1.05f))))
            .equipSound(PlayableSound.of(GunSounds.BOLT_EQUIP, 0.5f, 0.9f, 1.1f))
            // Anteil an der Feuerpause: Verschluss auf (0,44 s), Verschluss zu (0,92 s)
            .fireCycleCues(FireCycleCueStack.of(
                    new FireCycleCue(0.31f, PlayableSound.of(GunSounds.BOLT_OPEN, 1.0f, 0.95f, 1.05f)),
                    new FireCycleCue(0.65f, PlayableSound.of(GunSounds.BOLT_CLOSE, 1.0f, 0.95f, 1.05f))))
            .build();

    /** Vetterli Cyclone: 3 im Magazin + 1 im Lauf. */
    public static final int VETTERLI_71_CYCLONE_MAGAZINE = 4;

    /** Etwas unter der Vetterli (Vorlage: 120 statt 130). */
    public static final double VETTERLI_71_CYCLONE_DAMAGE = 13.0;

    /** Vetterli + 1. */
    public static final double VETTERLI_71_CYCLONE_SPREAD = 2.1;

    /** Kürzerer Lauf: 10 % langsamere Kugel als die Vetterli (Vorlage: 370 statt 410 m/s). */
    public static final double VETTERLI_71_CYCLONE_BULLET_SPEED_MULTIPLIER = 0.9;

    /** 0,6 s zwischen zwei Schüssen, der Gasdruck repetiert. */
    public static final int VETTERLI_71_CYCLONE_FIRE_DELAY = 12;

    /**
     * Vetterli Cyclone: halbautomatische, kurze Vetterli mit eigenem Modell und Animationen (tools/vetterli_71_cyclone/).
     * Nachladen wie bei der Vetterli (Verschluss auf, fehlende Patronen, Verschluss zu), Zeiten in GenCycloneAnimations.java.
     */
    public static final GunProfile VETTERLI_71_CYCLONE = GunProfile.builder(
                    VETTERLI_71_CYCLONE_MAGAZINE,
                    5,
                    64,         // 3,2 s für alle vier; sonst 1,6 s + 0,4 s pro Patrone
                    FireMode.SEMI,
                    ArmPoseKind.RIFLE,
                    ShotComponentTemplate.builder(
                                    VETTERLI_71_CYCLONE_DAMAGE,
                                    VETTERLI_71_CYCLONE_SPREAD,
                                    0.0,
                                    VETTERLI_71_CYCLONE_FIRE_DELAY,
                                    RecoilProfile.of(35.0f, 0.5f, -1.9f, 1872))
                            .bulletSpeedMultiplier(VETTERLI_71_CYCLONE_BULLET_SPEED_MULTIPLIER)
                            // Platzhalter: der echte Schuss-Sound kommt aus GunSounds (Distanz-System)
                            .gunshotSound(
                                    GunShotSoundSettings.standardShot(IronsArtificeSounds.ARQUEBUS_SHOOT, 1.0f),
                                    GunShotSoundSettings.standardEcho(IronsArtificeSounds.BULLET_ECHO_GENERIC, 1.5f),
                                    PlayableSound.holder(SoundEvents.DISPENSER_FAIL))
                            .muzzleFlash(MuzzleFlashType.LARGE)
                            .build())
            .topLoadConfig(new TopLoadConfig(0.8, 2.0, 0.4))
            .reloadCues(ReloadCueStack.of(
                    new ReloadCue(0.0f, PlayableSound.of(IronsArtificeSounds.SIX_SHOOTER_HOLSTER, 1.25f, 0.75f, 0.85f)),
                    new ReloadCue(0.38f, PlayableSound.of(GunSounds.BOLT_OPEN, 1.25f, 0.95f, 1.05f)),
                    new ReloadCue(0.98f, PlayableSound.of(IronsArtificeSounds.ARQUEBUS_LOAD, 1.25f, 0.95f, 1.1f)),
                    new ReloadCue(1.38f, PlayableSound.of(IronsArtificeSounds.ARQUEBUS_LOAD, 1.25f, 0.95f, 1.1f)),
                    new ReloadCue(1.78f, PlayableSound.of(IronsArtificeSounds.ARQUEBUS_LOAD, 1.25f, 0.95f, 1.1f)),
                    new ReloadCue(2.18f, PlayableSound.of(IronsArtificeSounds.ARQUEBUS_LOAD, 1.25f, 0.95f, 1.1f)),
                    new ReloadCue(2.66f, PlayableSound.of(GunSounds.BOLT_CLOSE, 1.25f, 0.95f, 1.05f))))
            .equipSound(PlayableSound.of(GunSounds.BOLT_EQUIP, 0.5f, 0.9f, 1.1f))
            .build();

    /** Mosin-Nagant: 5 Schuss, ein Ladestreifen. */
    public static final int MOSIN_NAGANT_MAGAZINE = 5;

    /** Zwischen Bolt Action Rifle (16) und Musket (18). */
    public static final double MOSIN_NAGANT_DAMAGE = 17.0;

    /** Genauestes Gewehr mit Magazin (Bolt Action Rifle im Pack: 1.05). */
    public static final double MOSIN_NAGANT_SPREAD = 0.95;

    /** Vorlage: 615 m/s, die schnellste Kugel der Gewehre hier (Vetterli: 410); etwas unter der Musket (1.5). */
    public static final double MOSIN_NAGANT_BULLET_SPEED_MULTIPLIER = 1.3;

    /** 1,6 s zwischen zwei Schüssen = Länge der Feuer-Animation mit dem Repetieren (Bolt Action Rifle: 1,5 s). */
    public static final int MOSIN_NAGANT_FIRE_DELAY = 32;

    /**
     * Mosin-Nagant: Repetierer mit eigenem Modell und eigenen Animationen (tools/mosin_nagant/).
     * Leer: ganzer Ladestreifen mit einem Handgriff, 2,5 s. Sonst jede fehlende Patrone einzeln, 1,5 s + 0,5 s pro Patrone.
     * Wie die beiden Wege in eine Zeitleiste passen, steht in MosinReload.
     */
    public static final GunProfile MOSIN_NAGANT = GunProfile.builder(
                    MOSIN_NAGANT_MAGAZINE,
                    5,
                    MosinReload.TIMELINE_TICKS,
                    FireMode.SEMI,
                    ArmPoseKind.RIFLE,
                    ShotComponentTemplate.builder(
                                    MOSIN_NAGANT_DAMAGE,
                                    MOSIN_NAGANT_SPREAD,
                                    0.0,
                                    MOSIN_NAGANT_FIRE_DELAY,
                                    RecoilProfile.of(42.0f, 0.5f, -1.9f, 1891))
                            .bulletSpeedMultiplier(MOSIN_NAGANT_BULLET_SPEED_MULTIPLIER)
                            // Platzhalter: der echte Schuss-Sound kommt aus GunSounds (Distanz-System)
                            .gunshotSound(
                                    GunShotSoundSettings.standardShot(IronsArtificeSounds.ARQUEBUS_SHOOT, 1.0f),
                                    GunShotSoundSettings.standardEcho(IronsArtificeSounds.BULLET_ECHO_GENERIC, 1.5f),
                                    PlayableSound.holder(SoundEvents.DISPENSER_FAIL))
                            .muzzleFlash(MuzzleFlashType.LARGE)
                            .build())
            .topLoadConfig(MosinReload.SINGLES)
            .reloadCues(ReloadCueStack.of(
                    new ReloadCue(0.0f, PlayableSound.of(IronsArtificeSounds.SIX_SHOOTER_HOLSTER, 1.25f, 0.75f, 0.85f)),
                    new ReloadCue(0.3f, PlayableSound.of(GunSounds.BOLT_OPEN, 1.25f, 0.95f, 1.05f)),
                    // Ladestreifen ansetzen, alle fünf hineindrücken
                    new ReloadCue(0.97f, PlayableSound.of(GunSounds.CLIP_SEAT, 1.25f, 1.0f, 1.1f)),
                    new ReloadCue(1.15f, PlayableSound.of(IronsArtificeSounds.CLOCKWORK_RIFLE_INSERT_MAG, 1.25f, 1.05f, 1.15f)),
                    // einzelne Patronen
                    new ReloadCue(1.82f, PlayableSound.of(IronsArtificeSounds.ARQUEBUS_LOAD, 1.25f, 0.95f, 1.1f)),
                    new ReloadCue(2.32f, PlayableSound.of(IronsArtificeSounds.ARQUEBUS_LOAD, 1.25f, 0.95f, 1.1f)),
                    new ReloadCue(2.82f, PlayableSound.of(IronsArtificeSounds.ARQUEBUS_LOAD, 1.25f, 0.95f, 1.1f)),
                    new ReloadCue(3.32f, PlayableSound.of(IronsArtificeSounds.ARQUEBUS_LOAD, 1.25f, 0.95f, 1.1f)),
                    new ReloadCue(3.97f, PlayableSound.of(GunSounds.BOLT_CLOSE, 1.25f, 0.95f, 1.05f))))
            .equipSound(PlayableSound.of(GunSounds.BOLT_EQUIP, 0.5f, 0.9f, 1.1f))
            // Anteil an der Feuerpause: Verschluss auf (0,5 s), Verschluss zu (1,04 s)
            .fireCycleCues(FireCycleCueStack.of(
                    new FireCycleCue(0.31f, PlayableSound.of(GunSounds.BOLT_OPEN, 1.0f, 0.95f, 1.05f)),
                    new FireCycleCue(0.65f, PlayableSound.of(GunSounds.BOLT_CLOSE, 1.0f, 0.95f, 1.05f))))
            .animationAdjusters(new MosinClipAdjuster())
            .build();

    /** Avtomat: drei Ladestreifen. */
    public static final int AVTOMAT_MAGAZINE = 15;

    /** Pro Kugel; eine ganze Salve macht 27 (Mosin-Nagant: 17 pro Schuss). */
    public static final double AVTOMAT_DAMAGE = 9.0;

    /** Mosin-Nagant: 0.95. */
    public static final double AVTOMAT_SPREAD = 1.4;

    /** 1,2 s von Salve zu Salve (AvtomatBurst: 0,1 s zwischen den drei Schüssen). */
    public static final int AVTOMAT_FIRE_DELAY = 24;

    /**
     * Avtomat: Mosin-Nagant mit Laufmantel, Trommelmagazin und automatischem Verschluss, eigenes Modell und Animationen (tools/avtomat/).
     * Ein Abzug = drei Schüsse (AvtomatBurst). Nachladen mit so vielen Ladestreifen wie möglich, der Rest einzeln (AvtomatReload):
     * leer 4,5 s, sonst 1,5 s + 1 s pro Ladestreifen + 0,5 s pro einzelner Patrone. Kein Schalldämpfer (mixin/GunContainerMixin).
     */
    public static final GunProfile AVTOMAT = GunProfile.builder(
                    AVTOMAT_MAGAZINE,
                    5,
                    AvtomatReload.ticks(AVTOMAT_MAGAZINE),
                    FireMode.SEMI,
                    ArmPoseKind.RIFLE,
                    ShotComponentTemplate.builder(
                                    AVTOMAT_DAMAGE,
                                    AVTOMAT_SPREAD,
                                    0.0,
                                    AVTOMAT_FIRE_DELAY,
                                    // pro Kugel: der Rückstoß zieht die zweite und dritte Kugel um etwa 2 und 4 Grad hoch
                                    RecoilProfile.of(5.0f, 0.4f, -1.9f, 1915))
                            .bulletSpeedMultiplier(MOSIN_NAGANT_BULLET_SPEED_MULTIPLIER)
                            // Platzhalter: der echte Schuss-Sound kommt aus GunSounds (Distanz-System)
                            .gunshotSound(
                                    GunShotSoundSettings.standardShot(IronsArtificeSounds.ARQUEBUS_SHOOT, 1.0f),
                                    GunShotSoundSettings.standardEcho(IronsArtificeSounds.BULLET_ECHO_GENERIC, 1.5f),
                                    PlayableSound.holder(SoundEvents.DISPENSER_FAIL))
                            .muzzleFlash(MuzzleFlashType.LARGE)
                            .build())
            .reloadCues(AvtomatReload.cues(AVTOMAT_MAGAZINE))
            .equipSound(PlayableSound.of(GunSounds.BOLT_EQUIP, 0.5f, 0.9f, 1.1f))
            .animationAdjusters(new AvtomatClipAdjuster())
            .build();

    /** Ranger: 15 im Röhrenmagazin + 1 im Lauf, Frontier: 7 + 1 (wie die Vorlagen). */
    public static final int RANGER_73_MAGAZINE = 16;
    public static final int FRONTIER_73C_MAGAZINE = 8;

    /** Wie die Arquebus; die Vorlage liegt mit 110 unter Vetterli (130) und Cyclone (120). */
    public static final double RANGER_73_DAMAGE = 12.0;

    /** Vetterli: 1.1. */
    public static final double RANGER_73_SPREAD = 1.2;

    /** 1,2 s zwischen zwei Schüssen = Länge der Feuer-Animation mit dem Unterhebel (Vorlage: auch 1,2 s). */
    public static final int RANGER_73_FIRE_DELAY = 24;

    public static final GunProfile RANGER_73 = winchester(RANGER_73_MAGAZINE, RecoilProfile.of(28.0f, 0.45f, -1.7f, 1873));

    /** Leichter als die Ranger, daher etwas mehr Rückstoß (Vorlage: 5 statt 4). */
    public static final GunProfile FRONTIER_73C = winchester(FRONTIER_73C_MAGAZINE, RecoilProfile.of(31.0f, 0.47f, -1.7f, 1874));

    /**
     * Ranger und Frontier: Unterhebelrepetierer mit eigenem Modell und Animationen (tools/ranger_73/).
     * Zeiten wie in GenRangerAnimations.java: 0,6 s bis zur ersten Patrone, 0,4 s pro fehlender Patrone, 0,5 s danach.
     */
    private static GunProfile winchester(int magazine, RecoilProfile recoil) {
        double loopStart = 0.6, round = 0.4;
        double end = loopStart + round * magazine;
        List<ReloadCue> cues = new ArrayList<>();
        cues.add(new ReloadCue(0.0f, PlayableSound.of(IronsArtificeSounds.SIX_SHOOTER_HOLSTER, 1.25f, 0.75f, 0.85f)));
        for (int i = 0; i < magazine; i++) {
            cues.add(new ReloadCue((float) (loopStart + round * i + 0.2), PlayableSound.of(IronsArtificeSounds.ARQUEBUS_LOAD, 1.25f, 1.0f, 1.15f)));
        }
        return GunProfile.builder(
                        magazine,
                        5,
                        (int) Math.round((end + 0.5) * 20),
                        FireMode.SEMI,
                        ArmPoseKind.RIFLE,
                        ShotComponentTemplate.builder(RANGER_73_DAMAGE, RANGER_73_SPREAD, 0.0, RANGER_73_FIRE_DELAY, recoil)
                                // Platzhalter: der echte Schuss-Sound kommt aus GunSounds (Distanz-System)
                                .gunshotSound(
                                        GunShotSoundSettings.standardShot(IronsArtificeSounds.ARQUEBUS_SHOOT, 1.0f),
                                        GunShotSoundSettings.standardEcho(IronsArtificeSounds.BULLET_ECHO_GENERIC, 1.5f),
                                        PlayableSound.holder(SoundEvents.DISPENSER_FAIL))
                                .muzzleFlash(MuzzleFlashType.LARGE)
                                .build())
                .topLoadConfig(new TopLoadConfig(loopStart, end - round, round))
                .reloadCues(ReloadCueStack.of(cues.toArray(new ReloadCue[0])))
                .equipSound(PlayableSound.of(GunSounds.BOLT_EQUIP, 0.5f, 0.95f, 1.15f))
                // Anteil an der Feuerpause: Hebel auf (0,34 s), Hebel zu (0,72 s)
                .fireCycleCues(FireCycleCueStack.of(
                        new FireCycleCue(0.28f, PlayableSound.of(GunSounds.BOLT_OPEN, 1.0f, 1.05f, 1.15f)),
                        new FireCycleCue(0.6f, PlayableSound.of(GunSounds.BOLT_CLOSE, 1.0f, 1.05f, 1.15f))))
                .build();
    }

    /** Romero Alamo (ID bleibt alamo): 4 im Röhrenmagazin + 1 im Lauf (Vorlage: 4+1). */
    public static final int ALAMO_MAGAZINE = 5;

    /** Gesamtschaden aller Kugeln wie Blunderbuss (8 x 2,5; Blunderbuss: qs_arms_tweaks GunDamage). */
    public static final double ALAMO_DAMAGE = 20.0;
    public static final int ALAMO_PELLETS = 8;

    /** Engere Garbe als die Blunderbuss (7.0). */
    public static final double ALAMO_SPREAD = 5.0;

    /** 2 s zwischen zwei Schüssen = Länge der Feuer-Animation: Lauf abkippen, Lader führt nach, zuklappen (Vorlage: 2,8 s). */
    public static final int ALAMO_FIRE_DELAY = 40;

    /**
     * Alamo: Kipplauf-Shotgun mit Röhrenmagazin und Lader an der linken Seite, eigenes Modell und Animationen (tools/alamo/).
     * Nachladen wie bei den Vetterlis: aufklappen, nur die fehlenden Patronen, zuklappen. Zeiten in GenAlamoAnimations.java.
     */
    public static final GunProfile ALAMO = GunProfile.builder(
                    ALAMO_MAGAZINE,
                    5,
                    86,         // 4,3 s für alle fünf; sonst 1,8 s + 0,5 s pro Patrone
                    FireMode.SEMI,
                    ArmPoseKind.RIFLE,
                    ShotComponentTemplate.builder(
                                    ALAMO_DAMAGE,
                                    ALAMO_SPREAD,
                                    0.5,        // Rückstoß auf den Spieler (Blunderbuss: 0.75)
                                    ALAMO_FIRE_DELAY,
                                    RecoilProfile.of(35.0f, 0.4f, 2.0f, 1877))
                            .projectileCount(ALAMO_PELLETS)
                            // Platzhalter: der echte Schuss-Sound kommt aus GunSounds (Distanz-System)
                            .gunshotSound(
                                    GunShotSoundSettings.standardShot(IronsArtificeSounds.BLUNDERBUSS_SHOOT, 1.0f),
                                    GunShotSoundSettings.standardEcho(IronsArtificeSounds.BULLET_ECHO_MUZZLELOADER, 0.75f),
                                    PlayableSound.holder(SoundEvents.DISPENSER_FAIL))
                            .muzzleFlash(MuzzleFlashType.LARGE)
                            .build())
            .topLoadConfig(new TopLoadConfig(0.9, 2.9, 0.5))
            .reloadCues(ReloadCueStack.of(
                    new ReloadCue(0.2f, PlayableSound.of(IronsArtificeSounds.BLUNDERBUSS_RELOAD_OPEN, 1.25f, 0.9f, 1.0f)),
                    new ReloadCue(0.64f, PlayableSound.of(GunSounds.BOLT_OPEN, 1.25f, 0.85f, 0.95f)),
                    new ReloadCue(1.16f, PlayableSound.of(IronsArtificeSounds.ARQUEBUS_LOAD, 1.25f, 0.85f, 1.0f)),
                    new ReloadCue(1.66f, PlayableSound.of(IronsArtificeSounds.ARQUEBUS_LOAD, 1.25f, 0.85f, 1.0f)),
                    new ReloadCue(2.16f, PlayableSound.of(IronsArtificeSounds.ARQUEBUS_LOAD, 1.25f, 0.85f, 1.0f)),
                    new ReloadCue(2.66f, PlayableSound.of(IronsArtificeSounds.ARQUEBUS_LOAD, 1.25f, 0.85f, 1.0f)),
                    new ReloadCue(3.16f, PlayableSound.of(IronsArtificeSounds.ARQUEBUS_LOAD, 1.25f, 0.85f, 1.0f)),
                    new ReloadCue(3.55f, PlayableSound.of(GunSounds.BOLT_CLOSE, 1.25f, 0.85f, 0.95f)),
                    new ReloadCue(3.94f, PlayableSound.of(IronsArtificeSounds.BLUNDERBUSS_RELOAD_CLOSE, 1.25f, 0.9f, 1.0f))))
            .equipSound(Guns.BLUNDERBUSS.equipSound())
            // Anteil an der Feuerpause: aufklappen (0,44 s), Lader zurück (0,9 s), Lader vor (1,16 s), zuklappen (1,72 s)
            .fireCycleCues(FireCycleCueStack.of(
                    new FireCycleCue(0.22f, PlayableSound.of(IronsArtificeSounds.BLUNDERBUSS_RELOAD_OPEN, 1.0f, 0.9f, 1.0f)),
                    new FireCycleCue(0.45f, PlayableSound.of(GunSounds.BOLT_OPEN, 1.0f, 0.85f, 0.95f)),
                    new FireCycleCue(0.58f, PlayableSound.of(GunSounds.BOLT_CLOSE, 1.0f, 0.85f, 0.95f)),
                    new FireCycleCue(0.86f, PlayableSound.of(IronsArtificeSounds.BLUNDERBUSS_RELOAD_CLOSE, 1.0f, 0.9f, 1.0f))))
            .build();

    /** Romero: einschüssige Alamo ohne Magazin, sonst dieselben Werte. */
    public static final int ROMERO_MAGAZINE = 1;

    /**
     * Romero: Kipplauf-Shotgun mit eigenem Modell und Animationen auf Basis der Alamo (tools/romero/).
     * Nachladen dauert so lange wie eine Patrone bei der Alamo, Zeiten in GenRomeroAnimations.java.
     */
    public static final GunProfile ROMERO = GunProfile.builder(
                    ROMERO_MAGAZINE,
                    5,
                    46,         // 2,3 s
                    FireMode.SEMI,
                    ArmPoseKind.RIFLE,
                    ShotComponentTemplate.builder(
                                    ALAMO_DAMAGE,
                                    ALAMO_SPREAD,
                                    0.5,
                                    13,         // Länge der Feuer-Animation (0,65 s), kein Lader
                                    RecoilProfile.of(35.0f, 0.4f, 2.0f, 77))
                            .projectileCount(ALAMO_PELLETS)
                            // Platzhalter: der echte Schuss-Sound kommt aus GunSounds (Distanz-System)
                            .gunshotSound(
                                    GunShotSoundSettings.standardShot(IronsArtificeSounds.BLUNDERBUSS_SHOOT, 1.0f),
                                    GunShotSoundSettings.standardEcho(IronsArtificeSounds.BULLET_ECHO_MUZZLELOADER, 0.75f),
                                    PlayableSound.holder(SoundEvents.DISPENSER_FAIL))
                            .muzzleFlash(MuzzleFlashType.LARGE)
                            .build())
            .reloadCues(ReloadCueStack.of(
                    new ReloadCue(0.22f, PlayableSound.of(IronsArtificeSounds.BLUNDERBUSS_RELOAD_OPEN, 1.25f, 0.9f, 1.0f)),
                    new ReloadCue(1.2f, PlayableSound.of(IronsArtificeSounds.ARQUEBUS_LOAD, 1.25f, 0.85f, 1.0f)),
                    new ReloadCue(1.69f, PlayableSound.of(IronsArtificeSounds.BLUNDERBUSS_RELOAD_CLOSE, 1.25f, 0.9f, 1.0f))))
            .equipSound(Guns.BLUNDERBUSS.equipSound())
            .build();

    /** Conversion: Trommel mit 6 Kammern; Chain: Kette mit 17 Kammern (beides wie die Vorlage). */
    public static final int CONVERSION_MAGAZINE = 6;
    public static final int CONVERSION_CHAIN_MAGAZINE = 17;

    /** Wie der Six-Shooter (8), Wunsch des Nutzers; gilt für beide Conversions. */
    public static final double CONVERSION_DAMAGE = 8.0;

    /** Black Powder Revolver im Pack: 1.3, Six-Shooter: 2.5. Die Chain streut wie in der Vorlage 50 % mehr. */
    public static final double CONVERSION_SPREAD = 1.2;
    public static final double CONVERSION_CHAIN_SPREAD = 1.8;

    /** Vorlage: 300 m/s (Vetterli: 410). */
    public static final double CONVERSION_BULLET_SPEED_MULTIPLIER = 0.8;

    /** 0,6 s zwischen zwei Schüssen, der Hahn wird jedes Mal von Hand gespannt. */
    public static final int CONVERSION_FIRE_DELAY = 12;

    /** Conversion: eigenes Modell und Animationen (tools/conversion/). 1,2 s + 1,1 s pro fehlender Patrone: Hülse mit dem Stift ausstoßen, neue Patrone einlegen. */
    public static final GunProfile CONVERSION = conversion(CONVERSION_MAGAZINE, CONVERSION_SPREAD, RecoilProfile.of(25.0f, 0.38f, 1.7f, 1851));

    /** Conversion Chain: wie die Conversion, auch 1,2 s + 1,1 s pro fehlender Patrone, etwas weniger Rückstoß. */
    public static final GunProfile CONVERSION_CHAIN = conversion(CONVERSION_CHAIN_MAGAZINE, CONVERSION_CHAIN_SPREAD, RecoilProfile.of(20.0f, 0.38f, 1.7f, 1852));

    /** Zeiten wie in GenConversionAnimations.java: 0,7 s bis zur ersten Patrone, 1,1 s pro Patrone (Hülse ausstoßen, neue einlegen), 0,5 s danach. */
    private static GunProfile conversion(int magazine, double spread, RecoilProfile recoil) {
        double loopStart = 0.7, round = 1.1;
        double end = loopStart + round * magazine;
        List<ReloadCue> cues = new ArrayList<>();
        cues.add(new ReloadCue(0.1f, PlayableSound.of(IronsArtificeSounds.COCK_HAMMER, 1.0f, 1.15f, 1.25f)));
        cues.add(new ReloadCue(0.36f, PlayableSound.of(IronsArtificeSounds.SIX_SHOOTER_HOLSTER, 1.25f, 0.95f, 1.05f)));
        for (int i = 0; i < magazine; i++) {
            double start = loopStart + round * i;
            cues.add(new ReloadCue((float) (start + 0.18), PlayableSound.of(IronsArtificeSounds.ARQUEBUS_OPEN_BREECH, 1.0f, 1.3f, 1.45f)));
            cues.add(new ReloadCue((float) (start + 0.82), PlayableSound.of(IronsArtificeSounds.ARQUEBUS_LOAD, 1.0f, 1.2f, 1.35f)));
        }
        cues.add(new ReloadCue((float) (end + 0.28), PlayableSound.of(IronsArtificeSounds.COCK_HAMMER, 1.25f, 0.95f, 1.05f)));
        return GunProfile.builder(
                        magazine,
                        5,
                        (int) Math.round((end + 0.5) * 20),
                        FireMode.SEMI,
                        ArmPoseKind.PISTOL,
                        ShotComponentTemplate.builder(CONVERSION_DAMAGE, spread, 0.0, CONVERSION_FIRE_DELAY, recoil)
                                .bulletSpeedMultiplier(CONVERSION_BULLET_SPEED_MULTIPLIER)
                                // Platzhalter: der echte Schuss-Sound kommt aus GunSounds (Distanz-System)
                                .gunshotSound(
                                        GunShotSoundSettings.standardShot(IronsArtificeSounds.BLACKPOWDER_REVOLVER_SHOOT, 1.0f),
                                        GunShotSoundSettings.standardEcho(IronsArtificeSounds.BULLET_ECHO_GENERIC_PISTOL, 0.9f),
                                        PlayableSound.holder(SoundEvents.DISPENSER_FAIL))
                                .muzzleFlash(MuzzleFlashType.LARGE)
                                .build())
                .topLoadConfig(new TopLoadConfig(loopStart, end - round, round))
                .reloadCues(ReloadCueStack.of(cues.toArray(new ReloadCue[0])))
                .equipSound(Guns.BLACKPOWDER_REVOLVER.equipSound())
                // Anteil an der Feuerpause: Hahn gespannt bei 0,44 s
                .fireCycleCues(FireCycleCueStack.of(new FireCycleCue(0.7f, PlayableSound.of(IronsArtificeSounds.COCK_HAMMER, 1.0f, 0.9f, 1.1f))))
                .occupancy(GunState.RELOAD, HandOccupancy.BOTH)
                .build();
    }

    private CinderGuns() {}
}
