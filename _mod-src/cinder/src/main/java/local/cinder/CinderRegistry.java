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

    /** AI-2: heals until full health or damage */
    public static final DeferredHolder<MobEffect, Ai2Effect> FIRST_AID = EFFECTS.register("first_aid", Ai2Effect::new);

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

    public static final DeferredItem<Ai2Item> AI2_ORANGE =
            ITEMS.register("ai2_orange", () -> new Ai2Item(0, new Item.Properties().stacksTo(16)));
    public static final DeferredItem<Ai2Item> AI2_BLUE =
            ITEMS.register("ai2_blue", () -> new Ai2Item(1, new Item.Properties().stacksTo(16)));
    /** open, take the syringe, inject, close, throw away, land */
    public static final java.util.List<DeferredHolder<net.minecraft.sounds.SoundEvent, net.minecraft.sounds.SoundEvent>> AI2_SOUNDS =
            java.util.stream.Stream.of("open", "take", "inject", "close", "throw", "land").map(name -> SOUNDS.register("item.ai2." + name,
                    () -> net.minecraft.sounds.SoundEvent.createVariableRangeEvent(
                            net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(Cinder.MOD_ID, "item.ai2." + name)))).toList();

    /** Bundle for No Man's Land bandages, null without that mod ({@link MedkitItem} extends its BandageItem). */
    public static final DeferredItem<Item> MEDKIT = net.neoforged.fml.ModList.get().isLoaded("nomansland")
            ? ITEMS.register("medkit", () -> MedkitItem.create()) : null;

    /** Number of emeralds in a {@link WalletItem} (missing = none). */
    public static final DeferredHolder<net.minecraft.core.component.DataComponentType<?>, net.minecraft.core.component.DataComponentType<Integer>> WALLET_EMERALDS =
            DATA_COMPONENTS.registerComponentType("wallet_emeralds", b -> b
                    .persistent(com.mojang.serialization.Codec.INT)
                    .networkSynchronized(net.minecraft.network.codec.ByteBufCodecs.VAR_INT));

    public static final DeferredItem<WalletItem> WALLET =
            ITEMS.register("wallet", () -> new WalletItem(new Item.Properties().stacksTo(1)));

    /** The keys in a {@link KeytoolItem} (missing = none). */
    public static final DeferredHolder<net.minecraft.core.component.DataComponentType<?>, net.minecraft.core.component.DataComponentType<KeytoolItem.Keys>> KEYTOOL_KEYS =
            DATA_COMPONENTS.registerComponentType("keytool_keys", b -> b
                    .persistent(KeytoolItem.Keys.CODEC)
                    .networkSynchronized(KeytoolItem.Keys.STREAM_CODEC));

    public static final DeferredItem<KeytoolItem> KEYTOOL =
            ITEMS.register("keytool", () -> new KeytoolItem(new Item.Properties().stacksTo(1)));

    public static final DeferredItem<WeaponCrateItem> WEAPON_CRATE =
            ITEMS.register("weapon_crate", () -> new WeaponCrateItem(new Item.Properties().stacksTo(1)));
    /** Metal box for 2048 items of any kind */
    public static final DeferredItem<ItemCrateItem> ITEM_CRATE =
            ITEMS.register("item_crate", () -> new ItemCrateItem(new Item.Properties().stacksTo(1)));
    /** opens the locked crates */
    public static final DeferredItem<BoltCutterItem> BOLT_CUTTER =
            ITEMS.register("bolt_cutter", () -> new BoltCutterItem(new Item.Properties().durability(BoltCutterItem.CUTS).setNoRepair()));
    public static final DeferredItem<LockedWeaponCrateItem> LOCKED_WEAPON_CRATE =
            ITEMS.register("locked_weapon_crate", () -> new LockedWeaponCrateItem(new Item.Properties().durability(BoltCutterItem.CUTS).setNoRepair()));

    public static final DeferredItem<RaidPotionItem> RAID_POTION =
            ITEMS.register("raid_potion", () -> new RaidPotionItem(new Item.Properties().stacksTo(1).rarity(Rarity.RARE)));

    public static final DeferredBlock<BannerStoneBlock> BANNER_STONE = BLOCKS.register("banner_stone",
            () -> new BannerStoneBlock(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.STONE)
                    .sound(SoundType.LODESTONE)
                    .requiresCorrectToolForDrops()
                    .strength(5f, 2000f)));

    /** Meant for the team ME systems, does nothing yet */
    public static final DeferredBlock<ItemHatchBlock> ITEM_HATCH = BLOCKS.register("item_hatch",
            () -> new ItemHatchBlock(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.TERRACOTTA_YELLOW)
                    .sound(SoundType.NETHERITE_BLOCK)
                    .noOcclusion()
                    .strength(3f, 6f)));

    public static final DeferredBlock<MidWaystoneBlock> MID_WAYSTONE = BLOCKS.register("mid_waystone",
            () -> new MidWaystoneBlock(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.COLOR_YELLOW)
                    .sound(SoundType.STONE)
                    .requiresCorrectToolForDrops()
                    .strength(5f, 2000f)));

    /** Deepslate waystone that is only reachable with a {@link BlackMarketScrollItem}. */
    public static final DeferredBlock<BlackMarketWaystoneBlock> BLACK_MARKET_WAYSTONE = BLOCKS.register("black_market_waystone",
            () -> new BlackMarketWaystoneBlock(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.DEEPSLATE)
                    .sound(SoundType.DEEPSLATE)
                    .requiresCorrectToolForDrops()
                    .strength(5f, 2000f)));
    public static final DeferredItem<BlackMarketScrollItem> BLACK_MARKET_SCROLL =
            ITEMS.register("black_market_scroll", () -> new BlackMarketScrollItem(new Item.Properties().rarity(Rarity.UNCOMMON)));
    /** Pillager scroll that calls in the ornithopter mob drop of ship_recorder. */
    public static final DeferredItem<SpecialOrderScrollItem> SPECIAL_ORDER_SCROLL =
            ITEMS.register("special_order_scroll", () -> new SpecialOrderScrollItem(new Item.Properties().rarity(Rarity.UNCOMMON)));

    public static final DeferredRegister<BlockEntityType<?>> BLOCK_ENTITIES =
            DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, Cinder.MOD_ID);

    public static final DeferredRegister<net.minecraft.world.entity.EntityType<?>> ENTITY_TYPES =
            DeferredRegister.create(Registries.ENTITY_TYPE, Cinder.MOD_ID);

    /** Look for Easy NPC's Doppler. Not MobCategory.MISC, the Doppler's model list skips those. */
    public static final DeferredHolder<net.minecraft.world.entity.EntityType<?>, net.minecraft.world.entity.EntityType<GunTraderEntity>> GUN_TRADER =
            ENTITY_TYPES.register("gun_trader", () -> net.minecraft.world.entity.EntityType.Builder
                    .of(GunTraderEntity::new, net.minecraft.world.entity.MobCategory.CREATURE)
                    .sized(0.6f, 1.95f).eyeHeight(1.62f).clientTrackingRange(10).build("gun_trader"));

    /** Another look for Easy NPC's Doppler. */
    public static final DeferredHolder<net.minecraft.world.entity.EntityType<?>, net.minecraft.world.entity.EntityType<OwlPrincessEntity>> OWL_PRINCESS =
            ENTITY_TYPES.register("owl_princess", () -> net.minecraft.world.entity.EntityType.Builder
                    .of(OwlPrincessEntity::new, net.minecraft.world.entity.MobCategory.CREATURE)
                    .sized(0.6f, 1.95f).eyeHeight(1.62f).clientTrackingRange(10).build("owl_princess"));

    /** Armed team guards, one type per team so the Doppler can offer each shirt colour. */
    public static final Map<CinderTeam, DeferredHolder<net.minecraft.world.entity.EntityType<?>, net.minecraft.world.entity.EntityType<ArmoredVillagerEntity>>> ARMORED_VILLAGERS =
            new EnumMap<>(CinderTeam.class);
    /** Neutral one with a gray shirt, belongs to no team. */
    public static final DeferredHolder<net.minecraft.world.entity.EntityType<?>, net.minecraft.world.entity.EntityType<ArmoredVillagerEntity>> ARMORED_VILLAGER_GRAY =
            registerArmoredVillager("gray");
    public static final java.util.List<DeferredItem<net.neoforged.neoforge.common.DeferredSpawnEggItem>> ARMORED_VILLAGER_EGGS = new java.util.ArrayList<>();

    private static DeferredHolder<net.minecraft.world.entity.EntityType<?>, net.minecraft.world.entity.EntityType<ArmoredVillagerEntity>> registerArmoredVillager(String color) {
        String id = "armored_villager_" + color;
        return ENTITY_TYPES.register(id, () -> net.minecraft.world.entity.EntityType.Builder
                .of(ArmoredVillagerEntity::new, net.minecraft.world.entity.MobCategory.CREATURE)
                .sized(0.6f, 1.95f).eyeHeight(1.62f).clientTrackingRange(10).build(id));
    }

    private static DeferredItem<net.neoforged.neoforge.common.DeferredSpawnEggItem> registerArmoredVillagerEgg(String color,
            java.util.function.Supplier<net.minecraft.world.entity.EntityType<ArmoredVillagerEntity>> type, net.minecraft.world.item.DyeColor shirt) {
        return ITEMS.register("armored_villager_" + color + "_spawn_egg", () ->
                new net.neoforged.neoforge.common.DeferredSpawnEggItem(type, 0x63524A,
                        shirt.getTextureDiffuseColor() & 0xFFFFFF, new Item.Properties()));
    }

    // ---- Tallboy, pillager on stilts

    public static final DeferredHolder<net.minecraft.world.entity.EntityType<?>, net.minecraft.world.entity.EntityType<TallboyEntity>> TALLBOY =
            ENTITY_TYPES.register("tallboy", () -> net.minecraft.world.entity.EntityType.Builder
                    .of(TallboyEntity::new, net.minecraft.world.entity.MobCategory.MONSTER)
                    .sized(1.2f, 7.6f).eyeHeight(7f).clientTrackingRange(10).build("tallboy"));
    public static final DeferredItem<net.neoforged.neoforge.common.DeferredSpawnEggItem> TALLBOY_EGG =
            ITEMS.register("tallboy_spawn_egg", () -> new net.neoforged.neoforge.common.DeferredSpawnEggItem(TALLBOY, 0x303133, 0x503422, new Item.Properties()));
    /** The same with a Locked Weapon Crate between the stilts, which he drops. */
    public static final DeferredHolder<net.minecraft.world.entity.EntityType<?>, net.minecraft.world.entity.EntityType<TallboyCarrierEntity>> TALLBOY_CARRIER =
            ENTITY_TYPES.register("tallboy_carrier", () -> net.minecraft.world.entity.EntityType.Builder
                    .of(TallboyCarrierEntity::new, net.minecraft.world.entity.MobCategory.MONSTER)
                    .sized(1.2f, 7.6f).eyeHeight(7f).clientTrackingRange(10).build("tallboy_carrier"));
    public static final DeferredItem<net.neoforged.neoforge.common.DeferredSpawnEggItem> TALLBOY_CARRIER_EGG =
            ITEMS.register("tallboy_carrier_spawn_egg", () -> new net.neoforged.neoforge.common.DeferredSpawnEggItem(TALLBOY_CARRIER, 0x303133, 0xA8743C, new Item.Properties()));
    public static final DeferredHolder<net.minecraft.sounds.SoundEvent, net.minecraft.sounds.SoundEvent>
            TALLBOY_STEP = tallboySound("step"),
            TALLBOY_LIFT = tallboySound("lift"),
            TALLBOY_STOMP = tallboySound("stomp"),
            TALLBOY_WINDUP = tallboySound("windup"),
            TALLBOY_PUFF = tallboySound("puff"),
            TALLBOY_BELL = tallboySound("bell"),
            TALLBOY_ENGINE = tallboySound("engine"),
            TALLBOY_DEATH = tallboySound("death"),
            TALLBOY_CLANG = tallboySound("clang");

    private static DeferredHolder<net.minecraft.sounds.SoundEvent, net.minecraft.sounds.SoundEvent> tallboySound(String name) {
        return SOUNDS.register("entity.tallboy." + name, () -> net.minecraft.sounds.SoundEvent.createVariableRangeEvent(
                net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(Cinder.MOD_ID, "entity.tallboy." + name)));
    }

    // ---- Specillager, pillager with night vision and a suppressed Falli

    public static final DeferredHolder<net.minecraft.sounds.SoundEvent, net.minecraft.sounds.SoundEvent>
            SPECILLAGER_STEP = specillagerSound("step", 28), SPECILLAGER_GEAR = specillagerSound("gear", 16);

    private static DeferredHolder<net.minecraft.sounds.SoundEvent, net.minecraft.sounds.SoundEvent> specillagerSound(String name, float range) {
        return SOUNDS.register("entity.specillager." + name, () -> net.minecraft.sounds.SoundEvent.createFixedRangeEvent(
                net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(Cinder.MOD_ID, "entity.specillager." + name), range));
    }

    public static final DeferredHolder<net.minecraft.world.entity.EntityType<?>, net.minecraft.world.entity.EntityType<SpecillagerEntity>> SPECILLAGER =
            ENTITY_TYPES.register("specillager", () -> net.minecraft.world.entity.EntityType.Builder
                    .of(SpecillagerEntity::new, net.minecraft.world.entity.MobCategory.MONSTER)
                    .sized(0.6f, 1.95f).eyeHeight(1.62f).clientTrackingRange(10).build("specillager"));
    public static final DeferredItem<net.neoforged.neoforge.common.DeferredSpawnEggItem> SPECILLAGER_EGG =
            ITEMS.register("specillager_spawn_egg", () -> new net.neoforged.neoforge.common.DeferredSpawnEggItem(SPECILLAGER, 0x3F3E42, 0x3C3D2A, new Item.Properties()));

    // ---- Commandant, pillager officer with revolver, horn and flare launcher

    /** The far ones are heard 200 blocks away, the others only add the direct sound close by. */
    public static final DeferredHolder<net.minecraft.sounds.SoundEvent, net.minecraft.sounds.SoundEvent>
            COMMANDANT_HORN = commandantSound("horn", 64), COMMANDANT_HORN_FAR = commandantSound("horn_far", 200),
            COMMANDANT_FLARE = commandantSound("flare", 64), COMMANDANT_FLARE_FAR = commandantSound("flare_far", 200),
            COMMANDANT_FLARE_RISE = commandantSound("flare_rise", 96), COMMANDANT_FLARE_BURN = commandantSound("flare_burn", 128);

    private static DeferredHolder<net.minecraft.sounds.SoundEvent, net.minecraft.sounds.SoundEvent> commandantSound(String name, float range) {
        return SOUNDS.register("entity.commandant." + name, () -> net.minecraft.sounds.SoundEvent.createFixedRangeEvent(
                net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(Cinder.MOD_ID, "entity.commandant." + name), range));
    }

    public static final DeferredHolder<net.minecraft.world.entity.EntityType<?>, net.minecraft.world.entity.EntityType<CommandantEntity>> COMMANDANT =
            ENTITY_TYPES.register("commandant", () -> net.minecraft.world.entity.EntityType.Builder
                    .of(CommandantEntity::new, net.minecraft.world.entity.MobCategory.MONSTER)
                    .sized(0.6f, 1.95f).eyeHeight(1.62f).nameTagOffset(2.9f).clientTrackingRange(10).build("commandant"));
    public static final DeferredItem<net.neoforged.neoforge.common.DeferredSpawnEggItem> COMMANDANT_EGG =
            ITEMS.register("commandant_spawn_egg", () -> new net.neoforged.neoforge.common.DeferredSpawnEggItem(COMMANDANT, 0x2A2D3A, 0xC9A04A, new Item.Properties()));
    /** Clients move it on their own, see CommandantFlareEntity. */
    public static final DeferredHolder<net.minecraft.world.entity.EntityType<?>, net.minecraft.world.entity.EntityType<CommandantFlareEntity>> COMMANDANT_FLARE_ENTITY =
            ENTITY_TYPES.register("commandant_flare", () -> net.minecraft.world.entity.EntityType.Builder
                    .<CommandantFlareEntity>of(CommandantFlareEntity::new, net.minecraft.world.entity.MobCategory.MISC)
                    .sized(0.4f, 0.4f).fireImmune().clientTrackingRange(32).updateInterval(20).build("commandant_flare"));

    // ---- Musketeer, pillager with bayoneted musket and iron sword

    /** The far one is heard 100 blocks away, the other only adds the direct sound close by. */
    public static final DeferredHolder<net.minecraft.sounds.SoundEvent, net.minecraft.sounds.SoundEvent>
            MUSKETEER_WHISTLE = musketeerSound("whistle", 48), MUSKETEER_WHISTLE_FAR = musketeerSound("whistle_far", 100);

    private static DeferredHolder<net.minecraft.sounds.SoundEvent, net.minecraft.sounds.SoundEvent> musketeerSound(String name, float range) {
        return SOUNDS.register("entity.musketeer." + name, () -> net.minecraft.sounds.SoundEvent.createFixedRangeEvent(
                net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(Cinder.MOD_ID, "entity.musketeer." + name), range));
    }

    public static final DeferredHolder<net.minecraft.world.entity.EntityType<?>, net.minecraft.world.entity.EntityType<MusketeerEntity>> MUSKETEER =
            ENTITY_TYPES.register("musketeer", () -> net.minecraft.world.entity.EntityType.Builder
                    .of(MusketeerEntity::new, net.minecraft.world.entity.MobCategory.MONSTER)
                    .sized(0.6f, 1.95f).eyeHeight(1.62f).clientTrackingRange(10).build("musketeer"));
    public static final DeferredItem<net.neoforged.neoforge.common.DeferredSpawnEggItem> MUSKETEER_EGG =
            ITEMS.register("musketeer_spawn_egg", () -> new net.neoforged.neoforge.common.DeferredSpawnEggItem(MUSKETEER, 0x5E6468, 0x7A5232, new Item.Properties()));

    // ---- Slithering Trader, pack snail on a slime trail

    public static final DeferredBlock<SlimeTrailBlock> SLIME_TRAIL = BLOCKS.register("slime_trail",
            () -> new SlimeTrailBlock(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.COLOR_LIGHT_GREEN)
                    .sound(SoundType.SLIME_BLOCK)
                    .strength(-1f, 3600000f).noLootTable()
                    .noCollission().noOcclusion()
                    .isValidSpawn((state, level, pos, type) -> false)
                    .pushReaction(net.minecraft.world.level.material.PushReaction.BLOCK)));
    public static final DeferredHolder<net.minecraft.world.entity.EntityType<?>, net.minecraft.world.entity.EntityType<SlitheringTraderEntity>> SLITHERING_TRADER =
            ENTITY_TYPES.register("slithering_trader", () -> net.minecraft.world.entity.EntityType.Builder
                    .of(SlitheringTraderEntity::new, net.minecraft.world.entity.MobCategory.CREATURE)
                    .sized(1.7f, 2.3f).eyeHeight(0.9f).fireImmune().clientTrackingRange(10).build("slithering_trader"));
    public static final DeferredItem<net.neoforged.neoforge.common.DeferredSpawnEggItem> SLITHERING_TRADER_EGG =
            ITEMS.register("slithering_trader_spawn_egg", () -> new net.neoforged.neoforge.common.DeferredSpawnEggItem(SLITHERING_TRADER, 0xCFC391, 0x85493A, new Item.Properties()));
    public static final DeferredHolder<net.minecraft.sounds.SoundEvent, net.minecraft.sounds.SoundEvent> SLITHERING_TRADER_CRAWL =
            SOUNDS.register("entity.slithering_trader.crawl", () -> net.minecraft.sounds.SoundEvent.createFixedRangeEvent(
                    net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(Cinder.MOD_ID, "entity.slithering_trader.crawl"), 10));

    // ---- ornithopter sound, invisible dev block

    public static final DeferredBlock<OrnithopterSoundBlock> ORNITHOPTER_SOUND = BLOCKS.register("ornithopter_sound",
            () -> new OrnithopterSoundBlock(BlockBehaviour.Properties.of()
                    .strength(-1f, 3600000.8f).noLootTable()
                    .noCollission().noOcclusion()
                    .isValidSpawn((state, level, pos, type) -> false)
                    .isRedstoneConductor((state, level, pos) -> false)
                    .isSuffocating((state, level, pos) -> false)
                    .isViewBlocking((state, level, pos) -> false)
                    .pushReaction(net.minecraft.world.level.material.PushReaction.BLOCK)));
    @SuppressWarnings("DataFlowIssue")
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<OrnithopterSoundBlock.Source>> ORNITHOPTER_SOUND_BE =
            BLOCK_ENTITIES.register("ornithopter_sound", () -> BlockEntityType.Builder.of(OrnithopterSoundBlock.Source::new,
                    ORNITHOPTER_SOUND.get()).build(null));
    /** One loop per distance stage, nearest first. */
    public static final java.util.List<DeferredHolder<net.minecraft.sounds.SoundEvent, net.minecraft.sounds.SoundEvent>> ORNITHOPTER_LOOPS =
            java.util.Arrays.stream(OrnithopterSounds.STAGES).map(CinderRegistry::ornithopterSound).toList();

    private static DeferredHolder<net.minecraft.sounds.SoundEvent, net.minecraft.sounds.SoundEvent> ornithopterSound(String distance) {
        return SOUNDS.register("ornithopter." + distance, () -> net.minecraft.sounds.SoundEvent.createVariableRangeEvent(
                net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(Cinder.MOD_ID, "ornithopter." + distance)));
    }

    // ---- candle holders of the Armored Villagers (GuardHolderBlock)

    public static final Map<CinderTeam, DeferredBlock<GuardHolderBlock>> GUARD_HOLDERS = new EnumMap<>(CinderTeam.class);
    /** What other teams' candle holders turn into, decoration only. */
    public static final DeferredBlock<CandleHolderBlock> ENEMY_CANDLE_HOLDER =
            BLOCKS.register("enemy_candle_holder", () -> new CandleHolderBlock(candleHolder(MapColor.COLOR_BLACK)));
    public static final DeferredItem<ContractScrollItem> CONTRACT_SCROLL =
            ITEMS.register("contract_scroll", () -> new ContractScrollItem(guardItem().stacksTo(16).rarity(Rarity.UNCOMMON)));
    /** Game time at which the fallen guard of a mined candle holder can return (missing = ready). */
    public static final DeferredHolder<net.minecraft.core.component.DataComponentType<?>, net.minecraft.core.component.DataComponentType<Long>> GUARD_READY_AT =
            DATA_COMPONENTS.registerComponentType("guard_ready_at", b -> b
                    .persistent(com.mojang.serialization.Codec.LONG)
                    .networkSynchronized(net.minecraft.network.codec.ByteBufCodecs.VAR_LONG));

    @SuppressWarnings("DataFlowIssue")
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<GuardHolderBlockEntity>> GUARD_HOLDER_BE =
            BLOCK_ENTITIES.register("guard_holder", () -> BlockEntityType.Builder.of(GuardHolderBlockEntity::new,
                    GUARD_HOLDERS.values().stream().map(DeferredBlock::get).toArray(net.minecraft.world.level.block.Block[]::new)).build(null));

    /**
     * Banner Stone zones put everyone into adventure mode, so these items may be used on any block there.
     * Where they really can be placed is decided in GuardHolders.
     */
    private static Item.Properties guardItem() {
        return new Item.Properties().component(net.minecraft.core.component.DataComponents.CAN_PLACE_ON,
                new net.minecraft.world.item.AdventureModePredicate(java.util.List.of(
                        net.minecraft.advancements.critereon.BlockPredicate.Builder.block().build()), false));
    }

    /** Mines like obsidian (also in the tags mineable/pickaxe and needs_diamond_tool). */
    private static BlockBehaviour.Properties candleHolder(MapColor color) {
        return BlockBehaviour.Properties.of().mapColor(color).sound(SoundType.LANTERN).noOcclusion()
                .requiresCorrectToolForDrops().strength(50f, 1200f).lightLevel(CandleHolderBlock::light)
                .pushReaction(net.minecraft.world.level.material.PushReaction.BLOCK);
    }

    @SuppressWarnings("DataFlowIssue")
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<BannerStoneBlockEntity>> BANNER_STONE_BE =
            BLOCK_ENTITIES.register("banner_stone",
                    () -> BlockEntityType.Builder.of(BannerStoneBlockEntity::new, BANNER_STONE.get()).build(null));

    static {
        ITEMS.registerSimpleBlockItem(BANNER_STONE);
        ITEMS.registerSimpleBlockItem(MID_WAYSTONE);
        ITEMS.registerSimpleBlockItem(ITEM_HATCH);
        ITEMS.registerSimpleBlockItem(SLIME_TRAIL);
        ITEMS.registerSimpleBlockItem(ORNITHOPTER_SOUND, new Item.Properties().rarity(Rarity.EPIC));
        ITEMS.registerSimpleBlockItem(ENEMY_CANDLE_HOLDER);
        ITEMS.registerSimpleBlockItem(BLACK_MARKET_WAYSTONE);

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

            String color = team.name().toLowerCase(java.util.Locale.ROOT);
            DeferredBlock<GuardHolderBlock> holder = BLOCKS.register(color + "_candle_holder",
                    () -> new GuardHolderBlock(team, candleHolder(mapColor)));
            ITEMS.registerSimpleBlockItem(holder, guardItem());
            GUARD_HOLDERS.put(team, holder);

            var guard = registerArmoredVillager(color);
            ARMORED_VILLAGERS.put(team, guard);
            ARMORED_VILLAGER_EGGS.add(registerArmoredVillagerEgg(color, guard, team.dyeColor()));
        }

        ARMORED_VILLAGER_EGGS.add(registerArmoredVillagerEgg("gray", ARMORED_VILLAGER_GRAY, net.minecraft.world.item.DyeColor.LIGHT_GRAY));

        TABS.register("main", () -> CreativeModeTab.builder()
                .title(Component.translatable("itemGroup.cinder"))
                .icon(() -> new ItemStack(WAYSTONES.get(CinderTeam.LIME).get()))
                .displayItems((params, out) -> {
                    WAYSTONES.values().forEach(b -> out.accept(b.get()));
                    PORTSTONES.values().forEach(b -> out.accept(b.get()));
                    out.accept(MID_WAYSTONE.get());
                    out.accept(BLACK_MARKET_WAYSTONE.get());
                    out.accept(BLACK_MARKET_SCROLL.get());
                    out.accept(SPECIAL_ORDER_SCROLL.get());
                    out.accept(RAID_POTION.get());
                    out.accept(GAS_MASK.get());
                    out.accept(GAS_MASK_FILTER.get());
                    if (MEDKIT != null) out.accept(MEDKIT.get());
                    out.accept(AI2_ORANGE.get());
                    out.accept(AI2_BLUE.get());
                    out.accept(WALLET.get());
                    out.accept(KEYTOOL.get());
                    out.accept(ITEM_CRATE.get());
                    out.accept(ITEM_HATCH.get());
                    out.accept(WEAPON_CRATE.get());
                    out.accept(LockedWeaponCrateItem.cursed(LOCKED_WEAPON_CRATE.get(), params.holders()));
                    out.accept(BOLT_CUTTER.get());
                    out.accept(BANNER_STONE.get());
                    for (CinderTeam team : CinderTeam.values()) out.accept(TeamBanners.create(team, 1));
                    out.accept(TeamBanners.createEnemy(1));
                    out.accept(CONTRACT_SCROLL.get());
                    GUARD_HOLDERS.values().forEach(b -> out.accept(b.get()));
                    out.accept(ENEMY_CANDLE_HOLDER.get());
                    ARMORED_VILLAGER_EGGS.forEach(e -> out.accept(e.get()));
                    out.accept(TALLBOY_EGG.get());
                    out.accept(TALLBOY_CARRIER_EGG.get());
                    out.accept(SPECILLAGER_EGG.get());
                    out.accept(COMMANDANT_EGG.get());
                    out.accept(MUSKETEER_EGG.get());
                    out.accept(SLITHERING_TRADER_EGG.get());
                    out.accept(SLIME_TRAIL.get());
                    out.accept(ORNITHOPTER_SOUND.get());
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
        ENTITY_TYPES.register(modBus);
        RECIPE_SERIALIZERS.register(modBus);
        DATA_COMPONENTS.register(modBus);
        SOUNDS.register(modBus);
    }
}
