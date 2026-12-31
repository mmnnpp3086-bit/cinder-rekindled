package local.cinder;

import com.mojang.serialization.Codec;
import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.particles.ParticleType;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.Equipable;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.ItemContainerContents;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModList;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;
import net.neoforged.neoforge.event.entity.living.LivingEquipmentChangeEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

import java.util.List;
import java.util.stream.Stream;

/**
 * The modular armor system: everything it registers. "Armor" here never means vanilla armor.
 * What it does against bullets is in {@link BulletArmor}, the looks and animations are in {@link ArmorClient}.
 */
public final class ArmorItems {
    private ArmorItems() {}

    /** what sits in the slots of a {@link ModularItem} */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<ItemContainerContents>> MODULES =
            CinderRegistry.DATA_COMPONENTS.registerComponentType("modules", b -> b
                    .persistent(ItemContainerContents.CODEC).networkSynchronized(ItemContainerContents.STREAM_CODEC).cacheEncoding());
    /** seconds of night vision left in a battery */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<Integer>> CHARGE =
            CinderRegistry.DATA_COMPONENTS.registerComponentType("battery_charge", b -> b
                    .persistent(Codec.INT).networkSynchronized(ByteBufCodecs.VAR_INT));
    /** on glasses: switched on; on a mask: folded down (both are what the key does to them) */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<Boolean>> NIGHT_VISION =
            CinderRegistry.DATA_COMPONENTS.registerComponentType("night_vision", b -> b
                    .persistent(Codec.BOOL).networkSynchronized(ByteBufCodecs.BOOL));
    /** what is left of the plates in a carrier */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<Float>> ARMOR_HP =
            CinderRegistry.DATA_COMPONENTS.registerComponentType("armor_hp", b -> b
                    .persistent(Codec.FLOAT).networkSynchronized(ByteBufCodecs.FLOAT));

    // one module of each kind on a helmet, except for the cards
    public static final TagKey<Item> NVG = tag("nvg"), HELMET_BACK = tag("helmetback"), HELMET_HEADSET = tag("helmetheadset"), HELMET_PLATE = tag("helmetplate"), HELMET_MASK = tag("helmetmask"), CARD = tag("card"), CARRIER_FRONT = tag("carrierfront"), CARRIER_LEFT = tag("carrierleft"), SHIRT = tag("shirt"), SHOULDER_LEFT = tag("shoulderleft"), SHOULDER_RIGHT = tag("shoulderright"),
            BELT_RIGHT = tag("beltright"), BELT_LEFT = tag("beltleft"), BELT_FRONT = tag("beltfront"), BELT_BACK = tag("beltback");

    public static final DeferredItem<BumpHelmetItem> BUMP_HELMET = CinderRegistry.ITEMS.register("bump_helmet",
            () -> new BumpHelmetItem(new Item.Properties().stacksTo(1)));
    public static final DeferredItem<PanoGlassesItem> PANO_GLASSES = CinderRegistry.ITEMS.register("pano_glasses",
            () -> new PanoGlassesItem(new Item.Properties().stacksTo(1)));
    public static final DeferredItem<HelmetPlateItem> HELMET_PLATE_ITEM = CinderRegistry.ITEMS.register("helmet_plate",
            () -> new HelmetPlateItem(new Item.Properties().stacksTo(1)));
    /** the Bounces become armor HP and the armor also takes headshots, see {@link BulletArmor} */
    public static final DeferredItem<ArmorPieceItem> IRON_HELMET_PLATE = CinderRegistry.ITEMS.register("iron_helmet_plate", () -> new ArmorPieceItem(new Item.Properties().stacksTo(1), BumpHelmetItem.BOUNCE_HP) {
        @Override
        Component effect() {
            return ModulesTooltip.HEAD;
        }

        @Override
        public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
            tooltip.add(ModulesTooltip.CONVERTS);
            super.appendHoverText(stack, context, tooltip, flag);
        }
    });
    public static final DeferredItem<BrassMaskItem> BRASS_MASK = CinderRegistry.ITEMS.register("brass_mask",
            () -> new BrassMaskItem(new Item.Properties().stacksTo(1)));
    public static final DeferredItem<BatteryItem> BATTERY = CinderRegistry.ITEMS.register("battery",
            () -> new BatteryItem(new Item.Properties().stacksTo(16)));
    public static final DeferredItem<BatteryPouchItem> BATTERY_POUCH = CinderRegistry.ITEMS.register("battery_pouch",
            () -> new BatteryPouchItem(new Item.Properties().stacksTo(1)));
    /** null without Simple Radio, whose walkie-talkie it extends */
    public static final DeferredItem<Item> HEADSET = ModList.get().isLoaded("simpleradio")
            ? CinderRegistry.ITEMS.register("headset", () -> HeadsetItem.create(false)) : null;
    /** the one to wear without a helmet, null as above */
    public static final DeferredItem<Item> RADIO_HEADSET = HEADSET == null ? null
            : CinderRegistry.ITEMS.register("radio_headset", () -> HeadsetItem.create(true));
    public static final List<String> CARD_NAMES = List.of("one", "two", "three", "four", "five", "six", "seven");
    public static final List<DeferredItem<Item>> CARDS = CARD_NAMES.stream()
            .map(n -> CinderRegistry.ITEMS.register("playcard_" + n, () -> new Item(new Item.Properties().stacksTo(16)))).toList();
    public static final DeferredItem<IronCarrierItem> IRON_CARRIER = CinderRegistry.ITEMS.register("iron_carrier",
            () -> new IronCarrierItem(new Item.Properties().stacksTo(1)));
    public static final DeferredItem<ArmorPieceItem> BRASS_PAULDRON = CinderRegistry.ITEMS.register("brass_pauldron",
            () -> new ArmorPieceItem(new Item.Properties().stacksTo(1), 2));
    /** the armor also takes what hits the arm below it, see {@link BulletArmor} */
    public static final DeferredItem<Item> IRON_PAULDRON = CinderRegistry.ITEMS.register("iron_pauldron", () -> new Item(new Item.Properties().stacksTo(1)) {
        @Override
        public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
            tooltip.add(ModulesTooltip.ARM);
        }
    });
    public static final DeferredItem<ArmorPieceItem> BRASS_LEG_PLATE = CinderRegistry.ITEMS.register("brass_leg_plate",
            () -> new ArmorPieceItem(new Item.Properties().stacksTo(1), 4));
    /** the armor also takes what hits the legs */
    public static final DeferredItem<Item> IRON_LEG_PLATE = CinderRegistry.ITEMS.register("iron_leg_plate", () -> new Item(new Item.Properties().stacksTo(1)) {
        @Override
        public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
            tooltip.add(ModulesTooltip.LEGS);
        }
    });
    public static final DeferredItem<ChestRigItem> LEATHER_RIG = CinderRegistry.ITEMS.register("leather_rig",
            () -> new ChestRigItem(new Item.Properties().stacksTo(1)));
    public static final List<DeferredItem<ShirtItem>> SHIRTS = ShirtItem.NAMES.stream()
            .map(n -> CinderRegistry.ITEMS.register(n + "_shirt", () -> new ShirtItem(new Item.Properties().stacksTo(1)))).toList();
    public static final List<DeferredItem<FurJacketItem>> JACKETS = FurJacketItem.NAMES.stream()
            .map(n -> CinderRegistry.ITEMS.register(n + "_jacket", () -> new FurJacketItem(new Item.Properties().stacksTo(1), n.endsWith("fur")))).toList();
    public static final DeferredItem<ArmorPlateItem> ARMOR_PLATE = CinderRegistry.ITEMS.register("armor_plate",
            () -> new ArmorPlateItem(new Item.Properties().stacksTo(4)));

    public static final DeferredItem<Item> CARRIER_POUCHES = CinderRegistry.ITEMS.register("carrier_pouches", () -> new Item(new Item.Properties().stacksTo(16)) {
        @Override
        public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
            tooltip.add(ModulesTooltip.FASTER);
        }
    });
    public static final DeferredItem<BeltItem> BELT = CinderRegistry.ITEMS.register("belt",
            () -> new BeltItem(new Item.Properties().stacksTo(1)));
    public static final DeferredItem<WeldingTankItem> WELDING_TANK = CinderRegistry.ITEMS.register("welding_tank",
            () -> new WeldingTankItem(new Item.Properties().stacksTo(16)));
    public static final DeferredItem<MagPouchItem> MAG_POUCH = CinderRegistry.ITEMS.register("mag_pouch",
            () -> new MagPouchItem(new Item.Properties().stacksTo(16)));
    public static final DeferredItem<CrowbarItem> CROWBAR = CinderRegistry.ITEMS.register("crowbar",
            () -> new CrowbarItem(new Item.Properties().stacksTo(16)));
    public static final DeferredItem<MedPouchItem> MED_POUCH = CinderRegistry.ITEMS.register("med_pouch",
            () -> new MedPouchItem(new Item.Properties().stacksTo(16)));
    public static final DeferredItem<ChorusHolderItem> CHORUS_HOLDER = CinderRegistry.ITEMS.register("chorus_fruit_holder",
            () -> new ChorusHolderItem(new Item.Properties().stacksTo(1)));
    public static final DeferredItem<PlateWelderItem> PLATE_WELDER = CinderRegistry.ITEMS.register("plate_welder",
            () -> new PlateWelderItem(new Item.Properties().durability(PlateWelderItem.USES)));

    private static final DeferredRegister<ParticleType<?>> PARTICLES = DeferredRegister.create(Registries.PARTICLE_TYPE, Cinder.MOD_ID);
    public static final DeferredHolder<ParticleType<?>, SimpleParticleType> SPARK = PARTICLES.register("armor_spark", () -> new SimpleParticleType(true));

    public static final DeferredHolder<SoundEvent, SoundEvent> HIT = sound("hit"), BOUNCE = sound("bounce"), BREAK = sound("break"),
            NV_ON = sound("nv_on"), NV_OFF = sound("nv_off"), NV_DEAD = sound("nv_dead"), NV_SWAP = sound("nv_swap"),
            OPEN = sound("open"), CLOSE = sound("close"), PLATE_OUT = sound("plate_out"), PLATE_IN = sound("plate_in"),
            WELD = sound("weld"), GEAR_IN = sound("gear_in"), GEAR_OUT = sound("gear_out");

    private static TagKey<Item> tag(String name) {
        return TagKey.create(Registries.ITEM, id(name));
    }

    static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(Cinder.MOD_ID, path);
    }

    private static DeferredHolder<SoundEvent, SoundEvent> sound(String name) {
        return CinderRegistry.SOUNDS.register("item.armor." + name, () -> SoundEvent.createVariableRangeEvent(id("item.armor." + name)));
    }

    static void play(Entity at, DeferredHolder<SoundEvent, SoundEvent> sound, float volume) {
        at.level().playSound(null, at.getX(), at.getEyeY(), at.getZ(), sound.get(), SoundSource.PLAYERS, volume, .96F + at.getRandom().nextFloat() * .08F);
    }

    private static boolean isWorn(ItemStack stack, EquipmentSlot slot) {
        return stack.getItem() instanceof ModularHost && stack.getItem() instanceof Equipable worn && worn.getEquipmentSlot() == slot;
    }

    static void register(IEventBus modBus) {
        PARTICLES.register(modBus);
        BulletArmor.register();
        // putting on is the item's own equip sound, vanilla has none for taking off
        NeoForge.EVENT_BUS.addListener((LivingEquipmentChangeEvent e) -> {
            if (e.getEntity().isAlive() && isWorn(e.getFrom(), e.getSlot()) && !isWorn(e.getTo(), e.getSlot())) play(e.getEntity(), GEAR_OUT, 1);
        });
        NeoForge.EVENT_BUS.addListener((PlayerTickEvent.Post e) -> {
            if (e.getEntity() instanceof ServerPlayer player) ChorusHolderItem.tick(player);
        });
        modBus.addListener((RegisterPayloadHandlersEvent e) -> e.registrar("1").optional().playToServer(Toggle.TYPE, Toggle.CODEC, Toggle::handle)
                .playToClient(MaskHit.TYPE, MaskHit.CODEC, MaskHit::handle));
        modBus.addListener((BuildCreativeModeTabContentsEvent e) -> {
            if (!e.getTabKey().location().getNamespace().equals(Cinder.MOD_ID)) return;
            Stream.of(BUMP_HELMET, HELMET_PLATE_ITEM, IRON_HELMET_PLATE, BRASS_MASK, PANO_GLASSES, BATTERY, BATTERY_POUCH).forEach(e::accept);
            if (HEADSET != null) {
                e.accept(HEADSET);
                e.accept(RADIO_HEADSET);
            }
            CARDS.forEach(e::accept);
            e.accept(IRON_CARRIER);
            e.accept(BRASS_PAULDRON);
            e.accept(IRON_PAULDRON);
            e.accept(LEATHER_RIG);
            e.accept(CARRIER_POUCHES);
            e.accept(BELT);
            e.accept(BRASS_LEG_PLATE);
            e.accept(IRON_LEG_PLATE);
            e.accept(CHORUS_HOLDER);
            e.accept(WELDING_TANK);
            e.accept(MAG_POUCH);
            e.accept(MED_POUCH);
            e.accept(CROWBAR);
            e.accept(ARMOR_PLATE);
            e.accept(PLATE_WELDER);
            SHIRTS.forEach(e::accept);
            JACKETS.forEach(e::accept);
        });
        if (FMLEnvironment.dist == Dist.CLIENT) ArmorClient.init(modBus);
    }

    /** The wearer pressed the key for the glasses or the mask. */
    public record Toggle() implements CustomPacketPayload {
        public static final Type<Toggle> TYPE = new Type<>(id("toggle_night_vision"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Toggle> CODEC = StreamCodec.unit(new Toggle());

        static void handle(Toggle payload, IPayloadContext context) {
            BumpHelmetItem.toggle(context.player());
        }

        @Override
        public Type<Toggle> type() {
            return TYPE;
        }
    }
}
