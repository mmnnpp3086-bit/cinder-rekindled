package local.cinder;

import net.minecraft.core.Holder;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Equipable;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

import java.util.List;

/**
 * A Hawaiian shirt, only for the looks. Worn on the chest by itself, or attached to a {@link ChestRigItem} (tag cinder:shirt)
 * and then worn below it. The clicks are those of the {@link ModularItem} it is attached to.
 */
public class ShirtItem extends Item implements Equipable {
    /** each is the item name_shirt; textures and models are made by hawaii_shirts/tools/shirt.py, red_hawaii by red_nord/tools/red_nord.py */
    public static final List<String> NAMES = List.of("hibiscus", "palm_sunset", "banana_leaf", "pineapple", "night_plumeria", "flamingo",
            "hibiscus_plum", "palm_lagoon", "banana_leaf_night", "pineapple_cocoa", "plumeria_lavender", "flamingo_lagoon",
            "toucan", "koi", "turtle", "surf", "paradise", "coconut", "red_hawaii");

    public ShirtItem(Properties properties) {
        super(properties);
    }

    /** The shirt he wears, by itself or below his armor, or nothing; for looking only. */
    public static ItemStack on(LivingEntity entity) {
        ItemStack chest = entity.getItemBySlot(EquipmentSlot.CHEST);
        if (chest.getItem() instanceof ShirtItem) return chest;
        if (chest.getItem() instanceof ChestRigItem) for (ItemStack module : ModularItem.peek(chest)) if (module.getItem() instanceof ShirtItem) return module;
        return ItemStack.EMPTY;
    }

    @Override
    public EquipmentSlot getEquipmentSlot() {
        return EquipmentSlot.CHEST;
    }

    @Override
    public Holder<SoundEvent> getEquipSound() {
        return SoundEvents.ARMOR_EQUIP_LEATHER;
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        return swapWithEquipmentSlot(this, level, player, hand);
    }
}
