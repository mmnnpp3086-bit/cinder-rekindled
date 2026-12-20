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

    public CinderArms(IEventBus modBus, ModContainer container) {
        ITEMS.register(modBus);
        modBus.addListener(CinderArms::onBuildCreativeTabs);
        GunSounds.register(modBus);
        DistanceSounds.register();
        ShriekSounds.register();
        BellSounds.register();
        if (net.neoforged.fml.loading.FMLEnvironment.dist.isClient()) local.cinderarms.client.ShriekSound.register();
        modBus.addListener(CinderArms::registerPayloads);
    }

    private static void registerPayloads(net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent event) {
        event.registrar("1").optional()
                .playToClient(FarShotPayload.TYPE, FarShotPayload.CODEC, FarShotPayload::handle)
                .playToClient(ShriekPayload.TYPE, ShriekPayload.CODEC, ShriekPayload::handle)
                .playToClient(BellPayload.TYPE, BellPayload.CODEC, BellPayload::handle);
    }

    public static void onBuildCreativeTabs(BuildCreativeModeTabContentsEvent event) {
        if (event.getTabKey().equals(IronsArtifice.CREATIVE_TAB.getKey())) {
            event.accept(CLOCKWORK_SMG);
            event.accept(OVER_UNDER);
        }
    }
}
