package local.cinder;

import net.minecraft.world.item.ItemStack;

import java.util.List;

/** An item with slots, see {@link ModularItem} for how they are filled. */
public interface ModularHost {
    /** Whether one more of this fits next to what is already in there. */
    boolean fits(ItemStack host, List<ItemStack> inside, ItemStack module);
}
