package local.cinder;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;

import java.util.List;

/**
 * A thick jacket, furry or a bomber jacket: worn and attached like a {@link ShirtItem}, but it stands off from the body
 * and lies flat only below armor.
 */
public class FurJacketItem extends ShirtItem {
    /** each is the item name_jacket; textures and models are made by fur_jacket/tools/fur.py bomber_jacket/tools/bomber.py tactical_jacket/tools/tactical.py
     * plush_chem_jacket/tools/plush_chem.py and red_nord/tools/red_nord.py */
    public static final List<String> NAMES = List.of("black_fur", "white_fur", "black_red_fur", "black_bomber", "brown_bomber", "green_tactical", "black_tactical",
            "camo_plush", "chem", "nord");
    /** how far the straps of the backpack stand off around the body, as a factor */
    final float wide, deep;

    public FurJacketItem(Properties properties, boolean fur) {
        super(properties);
        wide = fur ? 1.12F : 1.08F;
        deep = fur ? 1.42F : 1.13F;
    }

    private static final List<String> NO_STRAPS = List.of("green_tactical", "black_tactical", "camo_plush", "chem");

    /** The straps of the backpack would cover patches, pouches or the collar of these; they count as worn below. */
    static boolean hidesStraps(ItemStack chest) {
        for (String name : NO_STRAPS) if (chest.is(ArmorItems.JACKETS.get(NAMES.indexOf(name)).get())) return true;
        return false;
    }

    /** Whether he wears one with nothing above it. */
    static boolean alone(LivingEntity entity) {
        return entity.getItemBySlot(net.minecraft.world.entity.EquipmentSlot.CHEST).getItem() instanceof FurJacketItem;
    }
}
