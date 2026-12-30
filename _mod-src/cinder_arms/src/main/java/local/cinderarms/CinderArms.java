package local.cinderarms;

import io.redspace.irons_artifice.IronsArtifice;
import io.redspace.irons_artifice.item.GunItem;
import io.redspace.irons_artifice.modifier.ModifierItem;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

/** Cinder Arms: zusätzliche Iron's-Artifice-Waffen für Cinder. */
@Mod(CinderArms.MODID)
public final class CinderArms {
    public static final String MODID = "cinder_arms";

    /** Haltbarkeit: 1 Punkt pro Schuss (Abzug macht qs_arms_tweaks für jede beschädigbare Iron-Waffe). */
    public static final int SMG_DURABILITY = 500;

    public static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(MODID);

    /** Clockwork SMG: Clockwork Rifle mit 20er-Magazin, Revolver-Schuss, Flintlock-Kugeltempo, +1 Streuung. */
    public static final DeferredItem<GunItem> CLOCKWORK_SMG =
            ITEMS.registerItem("clockwork_smg", props -> new GunItem(props.durability(SMG_DURABILITY), CinderGuns.CLOCKWORK_SMG));

    /** Haltbarkeit wie Blunderbuss (qs_arms_tweaks GunDurability: 200). */
    public static final int OVER_UNDER_DURABILITY = 200;

    /** Over/Under: Blunderbuss-Modell und -Animationen, Musket-Werte, 1 Projektil pro Schuss. */
    public static final DeferredItem<GunItem> OVER_UNDER =
            ITEMS.registerItem("over_under", props -> new GunItem(props.durability(OVER_UNDER_DURABILITY), CinderGuns.OVER_UNDER));

    /** Haltbarkeit wie Musket (qs_arms_tweaks GunDurability: 100). */
    public static final int TRAPDOOR_RIFLE_DURABILITY = 100;

    /** Trapdoor Rifle: eigenes Hinterlader-Modell auf Basis der Musket, Musket-Werte. */
    public static final DeferredItem<GunItem> TRAPDOOR_RIFLE =
            ITEMS.registerItem("trapdoor_rifle", props -> new GunItem(props.durability(TRAPDOOR_RIFLE_DURABILITY), CinderGuns.TRAPDOOR_RIFLE));

    /** Haltbarkeit zwischen Arquebus (400) und Bolt Action Rifle (600). */
    public static final int VETTERLI_71_DURABILITY = 500;

    /** Vetterli: Repetierer mit eigenem Modell, 7 Schuss. */
    public static final DeferredItem<GunItem> VETTERLI_71 =
            ITEMS.registerItem("vetterli_71", props -> new GunItem(props.durability(VETTERLI_71_DURABILITY), CinderGuns.VETTERLI_71));

    /** Vetterli Cyclone: halbautomatische kurze Vetterli, 4 Schuss, Haltbarkeit wie die Vetterli. */
    public static final DeferredItem<GunItem> VETTERLI_71_CYCLONE =
            ITEMS.registerItem("vetterli_71_cyclone", props -> new GunItem(props.durability(VETTERLI_71_DURABILITY), CinderGuns.VETTERLI_71_CYCLONE));

    /** Haltbarkeit wie die Bolt Action Rifle (qs_arms_tweaks GunDurability: 600). */
    public static final int MOSIN_NAGANT_DURABILITY = 600;

    /** Mosin-Nagant: Repetierer, 5 Schuss, leer mit Ladestreifen nachgeladen. */
    public static final DeferredItem<GunItem> MOSIN_NAGANT =
            ITEMS.registerItem("mosin_nagant", props -> new GunItem(props.durability(MOSIN_NAGANT_DURABILITY), CinderGuns.MOSIN_NAGANT));

    /** 1 Punkt pro Kugel, also 300 volle Salven. */
    public static final int AVTOMAT_DURABILITY = 900;

    /** Avtomat: automatische Mosin-Nagant mit Trommelmagazin, 15 Schuss, Dreier-Salve. */
    public static final DeferredItem<AvtomatItem> AVTOMAT =
            ITEMS.registerItem("avtomat", props -> new AvtomatItem(props.durability(AVTOMAT_DURABILITY), CinderGuns.AVTOMAT));

    /** Ranger: Unterhebelrepetierer mit langem Röhrenmagazin, 16 Schuss, Haltbarkeit wie die Vetterli. */
    public static final DeferredItem<GunItem> RANGER_73 =
            ITEMS.registerItem("ranger_73", props -> new GunItem(props.durability(VETTERLI_71_DURABILITY), CinderGuns.RANGER_73));

    /** Frontier: Ranger mit kurzem Magazin, 8 Schuss. */
    public static final DeferredItem<GunItem> FRONTIER_73C =
            ITEMS.registerItem("frontier_73c", props -> new GunItem(props.durability(VETTERLI_71_DURABILITY), CinderGuns.FRONTIER_73C));

    /** Haltbarkeit zwischen Blunderbuss (200) und Sawn-off (300). */
    public static final int ALAMO_DURABILITY = 250;

    /** Alamo: Kipplauf-Shotgun mit Röhrenmagazin, 5 Schuss. */
    public static final DeferredItem<GunItem> ALAMO =
            ITEMS.registerItem("alamo", props -> new GunItem(props.durability(ALAMO_DURABILITY), CinderGuns.ALAMO));

    /** Romero: einschüssige Alamo, Haltbarkeit wie die Alamo. */
    public static final DeferredItem<GunItem> ROMERO =
            ITEMS.registerItem("romero", props -> new GunItem(props.durability(ALAMO_DURABILITY), CinderGuns.ROMERO));

    /** Haltbarkeit zwischen Black Powder Revolver (300) und Six-Shooter (500). */
    public static final int CONVERSION_DURABILITY = 400;

    /** Conversion: Patronen-Revolver, 6 Schuss. */
    public static final DeferredItem<GunItem> CONVERSION =
            ITEMS.registerItem("conversion", props -> new GunItem(props.durability(CONVERSION_DURABILITY), CinderGuns.CONVERSION));

    /** Conversion Chain: Conversion mit Kette aus 17 Kammern. */
    public static final DeferredItem<GunItem> CONVERSION_CHAIN =
            ITEMS.registerItem("conversion_chain", props -> new GunItem(props.durability(CONVERSION_DURABILITY), CinderGuns.CONVERSION_CHAIN));

    /** Uppercut: wuchtige Conversion für lange Patronen, 6 Schuss. */
    public static final DeferredItem<GunItem> UPPERCUT =
            ITEMS.registerItem("uppercut", props -> new GunItem(props.durability(CONVERSION_DURABILITY), CinderGuns.UPPERCUT));

    /** Chaincut: Uppercut mit Kette aus 17 Kammern. */
    public static final DeferredItem<GunItem> CHAINCUT =
            ITEMS.registerItem("chaincut", props -> new GunItem(props.durability(CONVERSION_DURABILITY), CinderGuns.CHAINCUT));

    /** Haltbarkeit wie die Blunderbuss (qs_arms_tweaks GunDurability: 200), Reparatur mit Brass Sheets (qs_arms_tweaks GunRepair). */
    public static final int GALLUP_DURABILITY = 200;

    /** Gallup Shotgun: doppelläufig mit Trommel und Unterhebel, 4 Schuss, Werte der Blunderbuss. */
    public static final DeferredItem<GallupItem> GALLUP =
            ITEMS.registerItem("gallup", props -> new GallupItem(props.durability(GALLUP_DURABILITY), CinderGuns.GALLUP));

    /** Haltbarkeit wie Mosin-Nagant und Bolt Action Rifle, Reparatur mit Iron Sheets. */
    public static final int FALLI_DURABILITY = 600;

    /** Falli: vollautomatischer FN-FAL-Prototyp mit gekürztem Lauf, 20 Schuss im Wechselmagazin. */
    public static final DeferredItem<GunItem> FALLI =
            ITEMS.registerItem("falli", props -> new GunItem(props.durability(FALLI_DURABILITY), CinderGuns.FALLI));

    /** Haltbarkeit wie die Falli, Reparatur mit Iron Sheets. */
    public static final int GERAET_06_DURABILITY = 600;

    /** Gerät 06: halbautomatisch, 30 Schuss, aufladbarer Schuss (ChargeShot). */
    public static final DeferredItem<Geraet06Item> GERAET_06 =
            ITEMS.registerItem("geraet_06", props -> new Geraet06Item(props.durability(GERAET_06_DURABILITY), CinderGuns.GERAET_06));

    /** Berthier: Repetierer, 3 Schuss, leer mit Ladestreifen nachgeladen, Haltbarkeit wie die Vetterli. */
    public static final DeferredItem<GunItem> BERTHIER =
            ITEMS.registerItem("berthier", props -> new GunItem(props.durability(VETTERLI_71_DURABILITY), CinderGuns.BERTHIER));

    /** Berthier Chauchat: Berthier mit dem halbrunden Magazin der Chauchat, 25 Schuss. */
    public static final DeferredItem<GunItem> BERTHIER_CHAUCHAT =
            ITEMS.registerItem("berthier_chauchat", props -> new GunItem(props.durability(VETTERLI_71_DURABILITY), CinderGuns.BERTHIER_CHAUCHAT));

    /** 28 volle Magazine. */
    public static final int CHAUCHAT_DURABILITY = 700;

    /** Chauchat: langsames Maschinengewehr, 25 Schuss. */
    public static final DeferredItem<GunItem> CHAUCHAT =
            ITEMS.registerItem("chauchat", props -> new GunItem(props.durability(CHAUCHAT_DURABILITY), CinderGuns.CHAUCHAT));

/** Wie der Six-Shooter (qs_arms_tweaks GunDurability: 500), Reparatur mit Iron Sheets. */
public static final int PPR_DURABILITY = 500;

/** PPR: halbautomatische Maschinenpistole mit Schubstock, 10 Schuss, Schusswerte und Sounds des Six-Shooter. */
public static final DeferredItem<GunItem> PPR =
        ITEMS.registerItem("ppr", props -> new GunItem(props.durability(PPR_DURABILITY), CinderGuns.PPR));

    /** Wie die PPR, Reparatur mit Iron Sheets. */
    public static final int LERCKER_DURABILITY = 500;

    /** Lercker: kleine halbautomatische Maschinenpistole mit Schubstock, 10 Schuss, Schusswerte und Sounds des Black Powder Revolver. */
    public static final DeferredItem<GunItem> LERCKER =
            ITEMS.registerItem("lercker", props -> new GunItem(props.durability(LERCKER_DURABILITY), CinderGuns.LERCKER));

    /** PPR Cutter: PPR mit Holzschaft, Lauf auf einer Schiene, Klappgriff und gebogenem Magazin, Haltbarkeit wie die PPR. */
    public static final DeferredItem<GunItem> PPR_CUTTER =
            ITEMS.registerItem("ppr_cutter", props -> new GunItem(props.durability(PPR_DURABILITY), CinderGuns.PPR_CUTTER));

    /** Lercker Elite: Lercker mit Holzschaft, längerem Lauf und 20 Schuss, Haltbarkeit wie die Lercker. */
    public static final DeferredItem<GunItem> LERCKER_ELITE =
            ITEMS.registerItem("lercker_elite", props -> new GunItem(props.durability(LERCKER_DURABILITY), CinderGuns.LERCKER_ELITE));

    /** Wie Falli und Mosin-Nagant, Reparatur mit Iron Sheets. */
    public static final int VSS_DURABILITY = 600;

    /** VSS: halbautomatisch mit fest eingebautem Schalldämpfer, 15 Schuss im Wechselmagazin. */
    public static final DeferredItem<GunItem> VSS =
            ITEMS.registerItem("vss", props -> new GunItem(props.durability(VSS_DURABILITY), CinderGuns.VSS));

    /** Wie der Six-Shooter (qs_arms_tweaks GunDurability: 500), Reparatur mit Iron Sheets. */
    public static final int DOLCH_96_DURABILITY = 500;

    /** Dolch 96: halbautomatische Pistole mit festem Magazin, 10 Schuss, leer mit Ladestreifen nachgeladen. */
    public static final DeferredItem<GunItem> DOLCH_96 =
            ITEMS.registerItem("dolch_96", props -> new GunItem(props.durability(DOLCH_96_DURABILITY), CinderGuns.DOLCH_96));

    /** Ember Sight: offenes Reflexvisier als Aufsatz für jede Waffe mit attachment_optic. */
    public static final DeferredItem<ModifierItem> EMBER_SIGHT =
            ITEMS.registerItem("ember_sight_modifier", props -> new ModifierItem(props.stacksTo(1), new EmberSight()));

    /** Can: Schalldämpfer aus einer Energy-Drink-Dose, wirkt wie der Suppressor, +3 Wear (qs_arms_tweaks GunDurability). */
    public static final DeferredItem<ModifierItem> CAN_SUPPRESSOR =
            ITEMS.registerItem("can_suppressor_modifier", props -> new ModifierItem(props.stacksTo(1), new CanSuppressor()));

    public CinderArms(IEventBus modBus, ModContainer container) {
        ITEMS.register(modBus);
        modBus.addListener(CinderArms::onBuildCreativeTabs);
        GunSounds.register(modBus);
        DistanceSounds.register();
        ShriekSounds.register();
        BellSounds.register();
        AvtomatBurst.register();
        ChargeShot.register();
        EmberSight.register();
        if (net.neoforged.fml.loading.FMLEnvironment.dist.isClient()) {
            local.cinderarms.client.ShriekSound.register();
            local.cinderarms.client.AvtomatRecoil.register();
            local.cinderarms.client.ReloadAbort.register();
            local.cinderarms.client.ChargeTrigger.register();
            local.cinderarms.client.ChargeVisuals.register();
            modBus.addListener(local.cinderarms.client.ChargeBar::register);
            local.cinderarms.client.ReflexAim.register();
            modBus.addListener((net.neoforged.neoforge.client.event.EntityRenderersEvent.RegisterRenderers event) -> {
                io.redspace.irons_artifice.client.gun.AttachmentRenderableRegistry.register(EmberSight.ID, new local.cinderarms.client.EmberSightRenderer(new org.joml.Matrix4f()));
                io.redspace.irons_artifice.client.gun.AttachmentRenderableRegistry.register(CanSuppressor.ID, new io.redspace.irons_artifice.client.gun.AttachmentGeoRenderer(
                        new io.redspace.irons_artifice.client.gun.SimpleItemGeoModel<>(MODID, "can_suppressor", "model/can_suppressor", "empty")));
            });
        }
        modBus.addListener(CinderArms::registerPayloads);
    }

    private static void registerPayloads(net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent event) {
        event.registrar("1").optional()
                .playToClient(FarShotPayload.TYPE, FarShotPayload.CODEC, FarShotPayload::handle)
                .playToClient(ShriekPayload.TYPE, ShriekPayload.CODEC, ShriekPayload::handle)
                .playToClient(BellPayload.TYPE, BellPayload.CODEC, BellPayload::handle)
                .playToClient(ChargeStatePayload.TYPE, ChargeStatePayload.CODEC, ChargeStatePayload::handle)
                .playToServer(ChargeInputPayload.TYPE, ChargeInputPayload.CODEC, ChargeInputPayload::handle)
                .playToServer(AbortReloadPayload.TYPE, AbortReloadPayload.CODEC, AbortReloadPayload::handle);
    }

    public static void onBuildCreativeTabs(BuildCreativeModeTabContentsEvent event) {
        if (event.getTabKey().equals(IronsArtifice.CREATIVE_TAB.getKey())) {
            event.accept(CLOCKWORK_SMG);
            event.accept(OVER_UNDER);
            event.accept(TRAPDOOR_RIFLE);
            event.accept(VETTERLI_71);
            event.accept(VETTERLI_71_CYCLONE);
            event.accept(MOSIN_NAGANT);
            event.accept(AVTOMAT);
            event.accept(RANGER_73);
            event.accept(FRONTIER_73C);
            event.accept(ALAMO);
            event.accept(ROMERO);
            event.accept(CONVERSION);
            event.accept(CONVERSION_CHAIN);
            event.accept(UPPERCUT);
            event.accept(CHAINCUT);
            event.accept(GALLUP);
            event.accept(FALLI);
            event.accept(GERAET_06);
            event.accept(BERTHIER);
            event.accept(BERTHIER_CHAUCHAT);
            event.accept(CHAUCHAT);
            event.accept(PPR);
            event.accept(PPR_CUTTER);
            event.accept(LERCKER);
            event.accept(LERCKER_ELITE);
            event.accept(VSS);
            event.accept(DOLCH_96);
            event.accept(EMBER_SIGHT);
            event.accept(CAN_SUPPRESSOR);
        }
    }
}
