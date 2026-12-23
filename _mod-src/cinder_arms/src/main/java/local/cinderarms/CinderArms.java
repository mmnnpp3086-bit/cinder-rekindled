package local.cinderarms;

import io.redspace.irons_artifice.IronsArtifice;
import io.redspace.irons_artifice.item.GunItem;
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

    public CinderArms(IEventBus modBus, ModContainer container) {
        ITEMS.register(modBus);
        modBus.addListener(CinderArms::onBuildCreativeTabs);
        GunSounds.register(modBus);
        DistanceSounds.register();
        ShriekSounds.register();
        BellSounds.register();
        AvtomatBurst.register();
        if (net.neoforged.fml.loading.FMLEnvironment.dist.isClient()) {
            local.cinderarms.client.ShriekSound.register();
            local.cinderarms.client.AvtomatRecoil.register();
        }
        modBus.addListener(CinderArms::registerPayloads);
    }

    private static void registerPayloads(net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent event) {
        event.registrar("1").optional()
                .playToClient(FarShotPayload.TYPE, FarShotPayload.CODEC, FarShotPayload::handle)
                .playToClient(ShriekPayload.TYPE, ShriekPayload.CODEC, ShriekPayload::handle)
                .playToClient(BellPayload.TYPE, BellPayload.CODEC, BellPayload::handle)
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
        }
    }
}
