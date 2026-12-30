package local.cinder;

import net.minecraft.ChatFormatting;
import net.minecraft.core.Holder;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.TagKey;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Equipable;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;

import java.util.List;
import java.util.function.Predicate;

/**
 * Helmet with 1 Bounce (see {@link BulletArmor}) and one slot for each of the tags cinder:nvg, helmetback and
 * helmetheadset, and three for cinder:card. It runs its modules while it is worn.
 */
public class BumpHelmetItem extends ModularItem implements Equipable {
    public static final int CARDS = 3;
    private static final List<TagKey<Item>> SINGLE = List.of(ArmorItems.NVG, ArmorItems.HELMET_BACK, ArmorItems.HELMET_HEADSET);

    public BumpHelmetItem(Properties properties) {
        super(properties);
    }

    @Override
    public EquipmentSlot getEquipmentSlot() {
        return EquipmentSlot.HEAD;
    }

    @Override
    public Holder<SoundEvent> getEquipSound() {
        return ArmorItems.GEAR_IN;
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        return swapWithEquipmentSlot(this, level, player, hand);
    }

    @Override
    public boolean fits(ItemStack host, List<ItemStack> inside, ItemStack module) {
        if (module.is(ArmorItems.CARD)) return inside.stream().filter(s -> s.is(ArmorItems.CARD)).count() < CARDS;
        for (TagKey<Item> tag : SINGLE) {
            if (module.is(tag)) return inside.stream().noneMatch(s -> s.is(tag));
        }
        return false;
    }

    /** The first module like this on the helmet the entity wears, for looking only. */
    public static ItemStack worn(LivingEntity entity, Predicate<ItemStack> which) {
        ItemStack helmet = entity.getItemBySlot(EquipmentSlot.HEAD);
        if (helmet.getItem() instanceof BumpHelmetItem) {
            for (ItemStack module : peek(helmet)) if (which.test(module)) return module;
        }
        return ItemStack.EMPTY;
    }

    public static ItemStack wornGlasses(LivingEntity entity) {
        return worn(entity, s -> s.getItem() instanceof PanoGlassesItem);
    }

    // ---------------------------------------------------------------- night vision

    static void toggleNightVision(Player player) {
        ItemStack helmet = player.getItemBySlot(EquipmentSlot.HEAD);
        if (!(helmet.getItem() instanceof BumpHelmetItem) || !player.isAlive() || player.isSpectator()) return;
        List<ItemStack> inside = modules(helmet);
        for (ItemStack glasses : inside) {
            if (!(glasses.getItem() instanceof PanoGlassesItem)) continue;
            if (glasses.has(ArmorItems.NIGHT_VISION.get())) {
                glasses.remove(ArmorItems.NIGHT_VISION.get());
                ArmorItems.play(player, ArmorItems.NV_OFF, .55F);
            } else {
                glasses.set(ArmorItems.NIGHT_VISION.get(), true);
                if (PanoGlassesItem.charge(glasses) <= 0 && !freshBattery(inside, glasses)) {
                    player.level().playSound(null, player.getX(), player.getEyeY(), player.getZ(), SoundEvents.LEVER_CLICK, SoundSource.PLAYERS, .4F, 1.6F);
                } else {
                    ArmorItems.play(player, ArmorItems.NV_ON, .55F);
                }
            }
            setModules(helmet, inside);
            return;
        }
    }

    /** Trades the battery of the glasses for the first charged one in the pouch. */
    private static boolean freshBattery(List<ItemStack> helmet, ItemStack glasses) {
        List<ItemStack> device = modules(glasses);
        if (!BatteryPouchItem.swap(device, helmet)) return false;
        setModules(glasses, device);
        return true;
    }

    /** Once a second. */
    private static void drain(ItemStack helmet, Player player) {
        List<ItemStack> inside = modules(helmet);
        for (ItemStack glasses : inside) {
            if (!(glasses.getItem() instanceof PanoGlassesItem) || !glasses.has(ArmorItems.NIGHT_VISION.get())) continue;
            List<ItemStack> battery = modules(glasses);
            int charge = PanoGlassesItem.charge(glasses);
            if (charge > 0) {
                battery.getFirst().set(ArmorItems.CHARGE.get(), --charge);
                setModules(glasses, battery);
            }
            if (charge <= 0) {
                if (freshBattery(inside, glasses)) ArmorItems.play(player, ArmorItems.NV_SWAP, .5F);
                else if (battery.isEmpty() || !battery.getFirst().has(ArmorItems.NIGHT_VISION.get())) {
                    // remember on the battery that its end was heard
                    if (battery.isEmpty()) return;
                    battery.getFirst().set(ArmorItems.NIGHT_VISION.get(), true);
                    setModules(glasses, battery);
                    ArmorItems.play(player, ArmorItems.NV_DEAD, .55F);
                } else return;
            }
            setModules(helmet, inside);
            return;
        }
    }

    @Override
    public void inventoryTick(ItemStack stack, Level level, Entity entity, int slot, boolean selected) {
        if (!(entity instanceof Player player) || player.getItemBySlot(EquipmentSlot.HEAD) != stack) return;
        if (!level.isClientSide && player.tickCount % 20 == 0 && !player.isSpectator()) drain(stack, player);
        if (ArmorItems.HEADSET != null) HeadsetItem.tickWorn(stack, player);
    }

    // ---------------------------------------------------------------- tooltip

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.literal("1 Bounce").withStyle(ChatFormatting.GREEN).append(Component.literal(" (ignores a headshot every 10 s)").withStyle(ChatFormatting.GRAY)));
    }
}
