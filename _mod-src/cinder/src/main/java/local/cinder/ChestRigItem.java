package local.cinder;

import net.minecraft.core.Holder;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.tags.TagKey;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.EquipmentSlotGroup;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Equipable;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemAttributeModifiers;
import net.minecraft.world.level.Level;

import java.util.List;

/**
 * Worn on the chest and carries attachments: one place for each of the tags cinder:carrierfront, carrierleft and
 * shirt, which is worn below it. On its
 * own this is the Leather Rig, which does not protect; the {@link IronCarrierItem} adds the armor.
 */
public class ChestRigItem extends ModularItem implements Equipable {
    /** how much faster guns reload with the bullet pouch */
    public static final double FASTER = .15;

    public ChestRigItem(Properties properties) {
        super(properties);
    }

    /** The rig or carrier he wears, or nothing. */
    public static ItemStack on(LivingEntity entity) {
        ItemStack chest = entity.getItemBySlot(EquipmentSlot.CHEST);
        return chest.getItem() instanceof ChestRigItem ? chest : ItemStack.EMPTY;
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
        for (TagKey<Item> tag : List.of(ArmorItems.CARRIER_FRONT, ArmorItems.CARRIER_LEFT, ArmorItems.SHIRT)) {
            if (module.is(tag)) return inside.stream().noneMatch(s -> s.is(tag));
        }
        return false;
    }

    /** What is at the front, or nothing; for looking only. */
    public static ItemStack front(ItemStack rig) {
        for (ItemStack module : peek(rig)) if (module.is(ArmorItems.CARRIER_FRONT)) return module;
        return ItemStack.EMPTY;
    }

    @Override
    public ItemAttributeModifiers getDefaultAttributeModifiers(ItemStack stack) {
        return Attachments.attributes(stack, EquipmentSlotGroup.CHEST, super.getDefaultAttributeModifiers(stack));
    }
}
