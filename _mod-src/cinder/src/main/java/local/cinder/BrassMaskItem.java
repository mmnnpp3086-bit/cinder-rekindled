package local.cinder;

import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

/** Face shield for the helmet: a Bounce while it is down, or armor HP instead if the helmet has an Iron Helmet Plate. */
public class BrassMaskItem extends ArmorPieceItem {
    public BrassMaskItem(Properties properties) {
        super(properties, BumpHelmetItem.BOUNCE_HP);
    }

    @Override
    boolean belongs(ItemStack host) {
        return BumpHelmetItem.isIron(host);
    }

    @Override
    boolean counts(ItemStack host, ItemStack mask) {
        return belongs(host) && BumpHelmetItem.isDown(mask);
    }

    @Override
    Component effect() {
        return ModulesTooltip.BOUNCE_DOWN;
    }
}
