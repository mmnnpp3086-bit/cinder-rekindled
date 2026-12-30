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

import java.util.EnumMap;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Worn at the hips, in the leggings slot. Has four places for attachments, each with its own tag. */
public class BeltItem extends ModularItem implements Equipable {
    /** As the wearer sees it, in the order they are filled. The front one sits left of the buckle. */
    public enum Place {
        LEFT(ArmorItems.BELT_LEFT), FRONT(ArmorItems.BELT_FRONT), RIGHT(ArmorItems.BELT_RIGHT), BACK(ArmorItems.BELT_BACK);

        public final TagKey<Item> tag;

        Place(TagKey<Item> tag) {
            this.tag = tag;
        }
    }

    public BeltItem(Properties properties) {
        super(properties);
    }

    /** What sits where, for looking only. */
    public static Map<Place, ItemStack> places(ItemStack belt) {
        Map<Place, ItemStack> places = new EnumMap<>(Place.class);
        for (ItemStack module : peek(belt)) place(places, module, EnumSet.noneOf(Place.class));
        return places;
    }

    /** Takes the first free place it has a tag for. If there is none, something that fits elsewhere too moves over. */
    private static boolean place(Map<Place, ItemStack> taken, ItemStack module, Set<Place> tried) {
        for (Place place : Place.values()) {
            if (!module.is(place.tag) || taken.containsKey(place)) continue;
            taken.put(place, module);
            return true;
        }
        for (Place place : Place.values()) {
            if (!module.is(place.tag) || !tried.add(place) || !place(taken, taken.get(place), tried)) continue;
            taken.put(place, module);
            return true;
        }
        return false;
    }

    @Override
    public boolean fits(ItemStack host, List<ItemStack> inside, ItemStack module) {
        return place(places(host), module, EnumSet.noneOf(Place.class));
    }

    @Override
    public ItemAttributeModifiers getDefaultAttributeModifiers(ItemStack stack) {
        return Attachments.attributes(stack, EquipmentSlotGroup.LEGS, super.getDefaultAttributeModifiers(stack));
    }

    /** What is at the front, or nothing. */
    public static ItemStack front(ItemStack belt) {
        return places(belt).getOrDefault(Place.FRONT, ItemStack.EMPTY);
    }

    public static ItemStack worn(LivingEntity entity) {
        ItemStack legs = entity.getItemBySlot(EquipmentSlot.LEGS);
        return legs.getItem() instanceof BeltItem ? legs : ItemStack.EMPTY;
    }

    @Override
    public EquipmentSlot getEquipmentSlot() {
        return EquipmentSlot.LEGS;
    }

    @Override
    public Holder<SoundEvent> getEquipSound() {
        return ArmorItems.GEAR_IN;
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        return swapWithEquipmentSlot(this, level, player, hand);
    }
}
