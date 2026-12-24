package local.cinder;

import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.neoforged.bus.api.IEventBus;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

import java.util.EnumMap;
import java.util.Map;

public final class CinderRegistry {
    public static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(Cinder.MOD_ID);
    public static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(Cinder.MOD_ID);
    public static final DeferredRegister<CreativeModeTab> TABS = DeferredRegister.create(Registries.CREATIVE_MODE_TAB, Cinder.MOD_ID);

    public static final DeferredRegister<MobEffect> EFFECTS = DeferredRegister.create(Registries.MOB_EFFECT, Cinder.MOD_ID);

    public static final DeferredRegister<RecipeSerializer<?>> RECIPE_SERIALIZERS =
            DeferredRegister.create(Registries.RECIPE_SERIALIZER, Cinder.MOD_ID);

    /** Shapeless crafting that hands the "keep" ingredient back (e.g. Maple Syrup Bottle for Medicinal Bandage). */
    public static final DeferredHolder<RecipeSerializer<?>, ShapelessKeepRecipe.Serializer> SHAPELESS_KEEP =
            RECIPE_SERIALIZERS.register("shapeless_keep", ShapelessKeepRecipe.Serializer::new);

    public static final Map<CinderTeam, DeferredBlock<TeamWaystoneBlock>> WAYSTONES = new EnumMap<>(CinderTeam.class);
    public static final Map<CinderTeam, DeferredBlock<TeamPortstoneBlock>> PORTSTONES = new EnumMap<>(CinderTeam.class);

    /** Lets the holder stay in survival inside enemy pvpraid zones (team waystones). */
    public static final DeferredHolder<MobEffect, MobEffect> RAID =
            EFFECTS.register("raid", () -> new MobEffect(MobEffectCategory.BENEFICIAL, 0x8B1A1A) {});

    public static final DeferredRegister.DataComponents DATA_COMPONENTS =
            DeferredRegister.createDataComponents(Registries.DATA_COMPONENT_TYPE, Cinder.MOD_ID);

    public static final DeferredRegister<net.minecraft.sounds.SoundEvent> SOUNDS =
            DeferredRegister.create(Registries.SOUND_EVENT, Cinder.MOD_ID);
    /** the three ratchet clicks of screwing in a Gas Mask Filter, in order */
    public static final java.util.List<net.neoforged.neoforge.registries.DeferredHolder<net.minecraft.sounds.SoundEvent, net.minecraft.sounds.SoundEvent>> FILTER_TWIST =
            java.util.stream.IntStream.rangeClosed(1, 3).mapToObj(i -> SOUNDS.register("item.gas_mask_filter.twist_" + i,
                    () -> net.minecraft.sounds.SoundEvent.createVariableRangeEvent(
                            net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(Cinder.MOD_ID, "item.gas_mask_filter.twist_" + i)))).toList();

    /** Remaining Gas Mask filter time in ticks (missing = full, {@link GasMaskItem#FILTER_TICKS_MAX}). */
    public static final DeferredHolder<net.minecraft.core.component.DataComponentType<?>, net.minecraft.core.component.DataComponentType<Integer>> FILTER_TICKS =
            DATA_COMPONENTS.registerComponentType("filter_ticks", b -> b
                    .persistent(com.mojang.serialization.Codec.INT)
                    .networkSynchronized(net.minecraft.network.codec.ByteBufCodecs.VAR_INT));

    public static final DeferredItem<GasMaskItem> GAS_MASK =
            ITEMS.register("gas_mask", () -> new GasMaskItem(new Item.Properties().stacksTo(1)));
    public static final DeferredItem<GasMaskFilterItem> GAS_MASK_FILTER =
            ITEMS.register("gas_mask_filter", () -> new GasMaskFilterItem(new Item.Properties().stacksTo(16)));

    /** Bundle for No Man's Land bandages, null without that mod ({@link MedkitItem} extends its BandageItem). */
    public static final DeferredItem<Item> MEDKIT = net.neoforged.fml.ModList.get().isLoaded("nomansland")
            ? ITEMS.register("medkit", () -> MedkitItem.create()) : null;

    public static final DeferredItem<RaidPotionItem> RAID_POTION =
            ITEMS.register("raid_potion", () -> new RaidPotionItem(new Item.Properties().stacksTo(1).rarity(Rarity.RARE)));

    public static final DeferredBlock<BannerStoneBlock> BANNER_STONE = BLOCKS.register("banner_stone",
            () -> new BannerStoneBlock(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.STONE)
                    .sound(SoundType.LODESTONE)
                    .requiresCorrectToolForDrops()
                    .strength(5f, 2000f)));

    public static final DeferredBlock<MidWaystoneBlock> MID_WAYSTONE = BLOCKS.register("mid_waystone",
            () -> new MidWaystoneBlock(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.COLOR_YELLOW)
                    .sound(SoundType.STONE)
                    .requiresCorrectToolForDrops()
                    .strength(5f, 2000f)));

    public static final DeferredRegister<BlockEntityType<?>> BLOCK_ENTITIES =
            DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, Cinder.MOD_ID);

    @SuppressWarnings("DataFlowIssue")
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<BannerStoneBlockEntity>> BANNER_STONE_BE =
            BLOCK_ENTITIES.register("banner_stone",
                    () -> BlockEntityType.Builder.of(BannerStoneBlockEntity::new, BANNER_STONE.get()).build(null));

    static {
        ITEMS.registerSimpleBlockItem(BANNER_STONE);
        ITEMS.registerSimpleBlockItem(MID_WAYSTONE);

        for (CinderTeam team : CinderTeam.values()) {
            MapColor mapColor = switch (team) {
                case BLUE -> MapColor.COLOR_BLUE;
                case RED -> MapColor.COLOR_RED;
                case LIME -> MapColor.COLOR_LIGHT_GREEN;
                case ORANGE -> MapColor.COLOR_ORANGE;
            };
            DeferredBlock<TeamWaystoneBlock> block = BLOCKS.register(team.waystoneId(), () -> new TeamWaystoneBlock(team,
                    BlockBehaviour.Properties.of()
                            .mapColor(mapColor)
                            .sound(SoundType.STONE)
                            .requiresCorrectToolForDrops()
                            .strength(5f, 2000f)));
            ITEMS.register(team.waystoneId(), () -> new BlockItem(block.get(), new Item.Properties()));
            WAYSTONES.put(team, block);

            DeferredBlock<TeamPortstoneBlock> portstone = BLOCKS.register(team.portstoneId(), () -> new TeamPortstoneBlock(team,
                    BlockBehaviour.Properties.of()
                            .mapColor(mapColor)
                            .sound(SoundType.STONE)
                            .requiresCorrectToolForDrops()
                            .strength(5f, 2000f)));
            ITEMS.register(team.portstoneId(), () -> new BlockItem(portstone.get(), new Item.Properties()));
            PORTSTONES.put(team, portstone);
        }

        TABS.register("main", () -> CreativeModeTab.builder()
                .title(Component.translatable("itemGroup.cinder"))
                .icon(() -> new ItemStack(WAYSTONES.get(CinderTeam.LIME).get()))
                .displayItems((params, out) -> {
                    WAYSTONES.values().forEach(b -> out.accept(b.get()));
                    PORTSTONES.values().forEach(b -> out.accept(b.get()));
                    out.accept(MID_WAYSTONE.get());
                    out.accept(RAID_POTION.get());
                    out.accept(GAS_MASK.get());
                    out.accept(GAS_MASK_FILTER.get());
                    if (MEDKIT != null) out.accept(MEDKIT.get());
                    out.accept(BANNER_STONE.get());
                    for (CinderTeam team : CinderTeam.values()) out.accept(TeamBanners.create(team, 1));
                    out.accept(TeamBanners.createEnemy(1));
                })
                .build());
    }

    private CinderRegistry() {}

    public static void register(IEventBus modBus) {
        BLOCKS.register(modBus);
        ITEMS.register(modBus);
        TABS.register(modBus);
        EFFECTS.register(modBus);
        BLOCK_ENTITIES.register(modBus);
        RECIPE_SERIALIZERS.register(modBus);
        DATA_COMPONENTS.register(modBus);
        SOUNDS.register(modBus);
    }
}
