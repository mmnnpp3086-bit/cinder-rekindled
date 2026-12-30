package local.cinder;

import net.minecraft.ChatFormatting;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.tags.TagKey;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.EquipmentSlotGroup;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Equipable;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.ItemAttributeModifiers;
import net.minecraft.world.level.Level;

import java.util.List;

/**
 * Holds two armor plates of 5 HP that take the bullets for the chest, see {@link BulletArmor}. Only their sum is stored:
 * a damaged plate always takes everything until it is gone, so at most one of them is damaged. New ones come with both.
 * Attachments go on like on the helmet; there is one place for each of the tags cinder:carrierfront and carrierleft.
 */
public class IronCarrierItem extends ModularItem implements Equipable {
    public static final float PLATE = 5;
    public static final int PLATES = 2;
    public static final float FULL = PLATE * PLATES;

    /** how much faster guns reload with the pouches */
    public static final double FASTER = .15;
    private static final ResourceLocation RELOAD_SPEED = ResourceLocation.fromNamespaceAndPath("irons_artifice", "reload_speed_multiplier");

    public IronCarrierItem(Properties properties) {
        super(properties);
    }

    @Override
    public EquipmentSlot getEquipmentSlot() {
        return EquipmentSlot.CHEST;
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
        for (TagKey<Item> tag : List.of(ArmorItems.CARRIER_FRONT, ArmorItems.CARRIER_LEFT)) {
            if (module.is(tag)) return inside.stream().noneMatch(s -> s.is(tag));
        }
        return false;
    }

    /** What is at the front, or nothing; for looking only. */
    public static ItemStack front(ItemStack carrier) {
        for (ItemStack module : peek(carrier)) if (module.is(ArmorItems.CARRIER_FRONT)) return module;
        return ItemStack.EMPTY;
    }

    /** The pouches keep the ammo at hand: guns reload faster. The attribute is from Iron's Artifice. */
    @Override
    public ItemAttributeModifiers getDefaultAttributeModifiers(ItemStack stack) {
        if (!front(stack).is(ArmorItems.CARRIER_POUCHES.get())) return super.getDefaultAttributeModifiers(stack);
        return BuiltInRegistries.ATTRIBUTE.getHolder(RELOAD_SPEED).map(speed -> ItemAttributeModifiers.builder()
                .add(speed, new AttributeModifier(ArmorItems.id("carrier_pouches"), FASTER, AttributeModifier.Operation.ADD_MULTIPLIED_BASE), EquipmentSlotGroup.CHEST).build())
                .orElse(ItemAttributeModifiers.EMPTY);
    }

    public static ItemStack worn(LivingEntity entity) {
        ItemStack chest = entity.getItemBySlot(EquipmentSlot.CHEST);
        return chest.getItem() instanceof IronCarrierItem ? chest : ItemStack.EMPTY;
    }

    public static float hp(ItemStack carrier) {
        return Mth.clamp(carrier.getOrDefault(ArmorItems.ARMOR_HP.get(), FULL), 0, FULL);
    }

    public static void setHp(ItemStack carrier, float hp) {
        carrier.set(ArmorItems.ARMOR_HP.get(), hp < .01F ? 0 : Math.min(hp, FULL));
    }

    /** plates inside, the damaged one included */
    public static int plates(float hp) {
        return Mth.ceil(hp / PLATE - .001F);
    }

    /** HP of the damaged plate, or 0 */
    public static float damaged(float hp) {
        float rest = hp - PLATE * Mth.floor(hp / PLATE + .001F);
        return rest < .01F ? 0 : rest;
    }

    static String number(float hp) {
        return hp == Mth.floor(hp) ? Integer.toString((int) hp) : String.format(java.util.Locale.ROOT, "%.1f", hp);
    }

    @Override
    public boolean isBarVisible(ItemStack stack) {
        return true;
    }

    @Override
    public int getBarWidth(ItemStack stack) {
        return Mth.ceil(13 * hp(stack) / FULL);
    }

    @Override
    public int getBarColor(ItemStack stack) {
        return 0x8FB4D8;
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        float hp = hp(stack);
        tooltip.add(Component.literal("Armor: " + number(hp) + " / " + number(FULL)).withStyle(ChatFormatting.BLUE));
        tooltip.add(Component.literal("Takes bullets that hit the chest").withStyle(ChatFormatting.GRAY));
    }
}
