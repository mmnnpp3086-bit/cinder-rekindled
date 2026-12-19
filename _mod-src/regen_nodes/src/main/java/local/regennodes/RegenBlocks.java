package local.regennodes;

import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.valueproviders.ConstantInt;
import net.minecraft.util.valueproviders.IntProvider;
import net.minecraft.util.valueproviders.UniformInt;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.properties.NoteBlockInstrument;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.material.PushReaction;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class RegenBlocks {
    public static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(RegenNodes.MOD_ID);
    public static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(RegenNodes.MOD_ID);
    public static final DeferredRegister<CreativeModeTab> TABS = DeferredRegister.create(Registries.CREATIVE_MODE_TAB, RegenNodes.MOD_ID);

    private static final float UNBREAKABLE_RESISTANCE = 3_600_000f;

    private enum Base { STONE, DEEPSLATE, NETHER_GOLD, NETHER_QUARTZ, DEBRIS }

    static {
        ore("coal_ore", Base.STONE, UniformInt.of(0, 2));
        ore("deepslate_coal_ore", Base.DEEPSLATE, UniformInt.of(0, 2));
        ore("copper_ore", Base.STONE, ConstantInt.ZERO);
        ore("deepslate_copper_ore", Base.DEEPSLATE, ConstantInt.ZERO);
        ore("iron_ore", Base.STONE, ConstantInt.ZERO);
        ore("deepslate_iron_ore", Base.DEEPSLATE, ConstantInt.ZERO);
        ore("gold_ore", Base.STONE, ConstantInt.ZERO);
        ore("deepslate_gold_ore", Base.DEEPSLATE, ConstantInt.ZERO);
        ore("redstone_ore", Base.STONE, UniformInt.of(1, 5));
        ore("deepslate_redstone_ore", Base.DEEPSLATE, UniformInt.of(1, 5));
        ore("lapis_ore", Base.STONE, UniformInt.of(2, 5));
        ore("deepslate_lapis_ore", Base.DEEPSLATE, UniformInt.of(2, 5));
        ore("diamond_ore", Base.STONE, UniformInt.of(3, 7));
        ore("deepslate_diamond_ore", Base.DEEPSLATE, UniformInt.of(3, 7));
        ore("emerald_ore", Base.STONE, UniformInt.of(3, 7));
        ore("deepslate_emerald_ore", Base.DEEPSLATE, UniformInt.of(3, 7));
        ore("nether_gold_ore", Base.NETHER_GOLD, UniformInt.of(0, 1));
        ore("nether_quartz_ore", Base.NETHER_QUARTZ, UniformInt.of(2, 5));
        ore("ancient_debris", Base.DEBRIS, ConstantInt.ZERO);
        if (ModList.get().isLoaded("create")) {
            ore("zinc_ore", Base.STONE, ConstantInt.ZERO);
            ore("deepslate_zinc_ore", Base.DEEPSLATE, ConstantInt.ZERO);
        }

        TABS.register("main", () -> CreativeModeTab.builder()
                .title(Component.translatable("itemGroup.regen_nodes"))
                .icon(() -> new ItemStack(ITEMS.getEntries().iterator().next().get()))
                .displayItems((params, out) -> ITEMS.getEntries().forEach(e -> out.accept(e.get())))
                .build());
    }

    private RegenBlocks() {}

    private static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(RegenNodes.MOD_ID, path);
    }

    private static void ore(String name, Base base, IntProvider xp) {
        String depletedName = "depleted_" + name;
        DeferredBlock<Block> oreRef = DeferredBlock.createBlock(id(name));
        DeferredBlock<Block> depletedRef = DeferredBlock.createBlock(id(depletedName));

        var oreBlock = BLOCKS.register(name, () -> new RegenOreBlock(xp, oreProperties(base), depletedRef));
        var depletedBlock = BLOCKS.register(depletedName, () -> new DepletedOreBlock(depletedProperties(base), oreRef));
        ITEMS.registerSimpleBlockItem(name, oreBlock);
        ITEMS.registerSimpleBlockItem(depletedName, depletedBlock);
    }

    private static BlockBehaviour.Properties oreProperties(Base base) {
        BlockBehaviour.Properties p = BlockBehaviour.Properties.of()
                .requiresCorrectToolForDrops()
                .pushReaction(PushReaction.BLOCK);
        switch (base) {
            case STONE -> p.mapColor(MapColor.STONE).instrument(NoteBlockInstrument.BASEDRUM).strength(3.0f).sound(SoundType.STONE);
            case DEEPSLATE -> p.mapColor(MapColor.DEEPSLATE).instrument(NoteBlockInstrument.BASEDRUM).strength(4.5f).sound(SoundType.DEEPSLATE);
            case NETHER_GOLD -> p.mapColor(MapColor.NETHER).instrument(NoteBlockInstrument.BASEDRUM).strength(3.0f).sound(SoundType.NETHER_GOLD_ORE);
            case NETHER_QUARTZ -> p.mapColor(MapColor.NETHER).instrument(NoteBlockInstrument.BASEDRUM).strength(3.0f).sound(SoundType.NETHER_ORE);
            case DEBRIS -> p.mapColor(MapColor.COLOR_BLACK).strength(30.0f).sound(SoundType.ANCIENT_DEBRIS);
        }
        return p.explosionResistance(UNBREAKABLE_RESISTANCE);
    }

    private static BlockBehaviour.Properties depletedProperties(Base base) {
        BlockBehaviour.Properties p = BlockBehaviour.Properties.of()
                .strength(-1.0f, UNBREAKABLE_RESISTANCE)
                .noLootTable()
                .pushReaction(PushReaction.BLOCK)
                .instrument(NoteBlockInstrument.BASEDRUM);
        switch (base) {
            case STONE -> p.mapColor(MapColor.STONE).sound(SoundType.STONE);
            case DEEPSLATE -> p.mapColor(MapColor.DEEPSLATE).sound(SoundType.DEEPSLATE);
            case NETHER_GOLD, NETHER_QUARTZ, DEBRIS -> p.mapColor(MapColor.NETHER).sound(SoundType.NETHERRACK);
        }
        return p;
    }

    public static void register(IEventBus modBus) {
        BLOCKS.register(modBus);
        ITEMS.register(modBus);
        TABS.register(modBus);
    }
}
