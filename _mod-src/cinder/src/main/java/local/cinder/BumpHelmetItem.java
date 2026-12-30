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
 * Helmet with 1 Bounce (see {@link BulletArmor}) and one slot for each of the tags cinder:nvg, helmetmask, helmetback,
 * helmetheadset and helmetplate, and three for cinder:card. Glasses and mask are in each other's way: only one of the
 * two. It runs its modules while it is worn.
 * With an Iron Helmet Plate it has armor HP instead of Bounces and the armor also takes headshots.
 */
public class BumpHelmetItem extends ModularItem implements Equipable {
    public static final int CARDS = 3;
    /** what a Bounce is worth in armor HP with an Iron Helmet Plate */
    public static final float BOUNCE_HP = 2;
    private static final List<TagKey<Item>> SINGLE = List.of(ArmorItems.HELMET_BACK, ArmorItems.HELMET_HEADSET, ArmorItems.HELMET_PLATE);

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
        if (module.is(ArmorItems.NVG) || module.is(ArmorItems.HELMET_MASK)) return inside.stream().noneMatch(s -> s.is(ArmorItems.NVG) || s.is(ArmorItems.HELMET_MASK));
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

    /** The mask on the worn helmet, or empty. It is down while it has {@link ArmorItems#NIGHT_VISION}. */
    public static ItemStack wornMask(LivingEntity entity) {
        return worn(entity, s -> s.is(ArmorItems.HELMET_MASK));
    }

    public static boolean isDown(ItemStack mask) {
        return mask.has(ArmorItems.NIGHT_VISION.get());
    }

    /** Whether it has an Iron Helmet Plate. */
    public static boolean isIron(ItemStack helmet) {
        for (ItemStack module : peek(helmet)) if (module.is(ArmorItems.IRON_HELMET_PLATE.get())) return true;
        return false;
    }

    /** How many headshots it takes before it needs time again: its own and the mask while that is down. */
    public static int bounces(ItemStack helmet) {
        int count = 1;
        for (ItemStack module : peek(helmet)) if (module.is(ArmorItems.HELMET_MASK) && isDown(module)) count++;
        return count;
    }

    // ---------------------------------------------------------------- the key: mask up and down, night vision

    static void toggle(Player player) {
        ItemStack helmet = player.getItemBySlot(EquipmentSlot.HEAD);
        if (!(helmet.getItem() instanceof BumpHelmetItem) || !player.isAlive() || player.isSpectator()) return;
        List<ItemStack> inside = modules(helmet);
        for (ItemStack glasses : inside) {
            if (glasses.is(ArmorItems.HELMET_MASK)) {
                boolean down = !isDown(glasses);
                if (down) glasses.set(ArmorItems.NIGHT_VISION.get(), true);
                else glasses.remove(ArmorItems.NIGHT_VISION.get());
                setModules(helmet, inside);
                player.level().playSound(null, player.getX(), player.getEyeY(), player.getZ(), down ? SoundEvents.IRON_TRAPDOOR_CLOSE : SoundEvents.IRON_TRAPDOOR_OPEN,
                        SoundSource.PLAYERS, .35F, down ? 1.5F : 1.7F);
                return;
            }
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
        int count = bounces(stack);
        if (isIron(stack)) {
            tooltip.add(Component.literal("+" + IronCarrierItem.number(count * BOUNCE_HP) + " Armor").withStyle(ChatFormatting.GREEN)
                    .append(Component.literal(count == 1 ? " (instead of 1 Bounce)" : " (instead of " + count + " Bounces)").withStyle(ChatFormatting.GRAY)));
            return;
        }
        tooltip.add(Component.literal(count == 1 ? "1 Bounce" : count + " Bounces").withStyle(ChatFormatting.GREEN)
                .append(Component.literal(count == 1 ? " (ignores a headshot every 10 s)" : " (ignores " + count + " headshots every 10 s)").withStyle(ChatFormatting.GRAY)));
    }
}
