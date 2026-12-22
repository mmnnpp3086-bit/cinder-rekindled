package local.qsarmstweaks;

import com.qs.armsaddon.entity.RedIllificer;
import com.qs.armsaddon.init.ModEntities;
import io.redspace.irons_artifice.IronsArtifice;
import io.redspace.irons_artifice.modifier.ModifierItem;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.common.DeferredSpawnEggItem;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

@Mod(QsArmsTweaks.MOD_ID)
public class QsArmsTweaks {
    public static final String MOD_ID = "qs_arms_tweaks";

    public static final int RED_ILLIFICER_BG = 0x8E1B1B;
    public static final int RED_ILLIFICER_SPOTS = 0x2E2A2A;
    public static final int ADMIRAL_BG = 0x1C2D4F;
    public static final int ADMIRAL_SPOTS = 0xD4AF37;

    public static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(MOD_ID);

    @SuppressWarnings("unchecked")
    public static final DeferredItem<DeferredSpawnEggItem> RED_ILLIFICER_SPAWN_EGG = ITEMS.register(
            "red_illificer_spawn_egg",
            () -> new DeferredSpawnEggItem(() -> (EntityType<RedIllificer>) ModEntities.RED_ILLIFICER.get(),
                    RED_ILLIFICER_BG, RED_ILLIFICER_SPOTS, new Item.Properties()));

    public static final DeferredItem<AdmiralDrownedSpawnEggItem> ADMIRAL_DROWNED_SPAWN_EGG = ITEMS.register(
            "admiral_drowned_spawn_egg", () -> new AdmiralDrownedSpawnEggItem(new Item.Properties()));

    public static final DeferredItem<ModifierItem> SLUG_MODIFIER = ITEMS.registerItem(
            "slug_modifier", props -> new ModifierItem(props.stacksTo(1), new SlugModifier()));

    public QsArmsTweaks(IEventBus modBus) {
        ITEMS.register(modBus);
        modBus.addListener(QsArmsTweaks::addCreative);
        NeoForge.EVENT_BUS.addListener(TwoHanded::onEntityTick);
        modBus.addListener(GunDurability::onModifyDefaultComponents);
        modBus.addListener(GunCapacity::onModifyDefaultComponents);
        NeoForge.EVENT_BUS.addListener(GunDurability::onGunShot);
        NeoForge.EVENT_BUS.addListener(GunRepair::onAnvilUpdate);
        NeoForge.EVENT_BUS.addListener(GunRepair::onTooltip);    }

    private static void addCreative(BuildCreativeModeTabContentsEvent event) {
        if (event.getTabKey() == CreativeModeTabs.SPAWN_EGGS) {
            event.accept(RED_ILLIFICER_SPAWN_EGG.get());
            event.accept(ADMIRAL_DROWNED_SPAWN_EGG.get());
        } else if (event.getTabKey().equals(IronsArtifice.CREATIVE_TAB.getKey())) {
            event.accept(SLUG_MODIFIER.get());
        }
    }
}
