package local.cinder.mixin;

import net.lucab.shops.block.entity.AbstractShopEntity;
import net.lucab.shops.block.entity.ShopInventory;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Which shop (and which of a shelf's two trades) an open shop menu belongs to, see {@link local.cinder.ShopTurn}. */
@Pseudo
@Mixin(targets = "net.lucab.shops.block.entity.AbstractShopEntity$InventoryDelegate", remap = false)
public interface ShopInventoryDelegateAccessor {
    @Accessor(value = "this$0", remap = false)
    AbstractShopEntity cinder$shop();

    @Accessor(value = "inventory", remap = false)
    ShopInventory cinder$inventory();
}
