package local.cinder;

import local.cinder.mixin.ShopInventoryDelegateAccessor;
import net.lucab.shops.block.entity.AbstractShopEntity;
import net.lucab.shops.block.entity.CrateShopEntity;
import net.lucab.shops.block.entity.ShelfShopEntity;
import net.lucab.shops.screen.ShopScreenHandlerOwner;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.level.block.state.BlockState;
import org.joml.Quaternionf;

import javax.annotation.Nullable;

/**
 * Spud's Shops: how the displayed item of a shop is turned. Kept in the persistent data of the shop's block entity, so it is
 * saved with the shop and reaches every client with the shop's normal update packet.
 * <p>
 * The orientation is relative to the shop's own facing. Shops that show a single item (hook, angled, window sill, rug) can be
 * turned freely; the ones showing several (shelf, crate) turn every item in place, so only the angle around the vertical counts.
 * Only loaded when spudaciousshops is present.
 */
public final class ShopTurn {
    private static final String KEY = "cinder_turn", KEY_TOP = "cinder_turn_top";

    private ShopTurn() {}

    /** The trade a shop menu is open for: shelves hold two, each with its own orientation. */
    public record Target(AbstractShopEntity shop, boolean top, boolean mayEdit) {}

    @Nullable
    public static Target target(AbstractContainerMenu menu, Player player) {
        if (!(menu instanceof ShopScreenHandlerOwner)) return null;
        for (Slot slot : menu.slots) {
            if (!(slot.container instanceof AbstractShopEntity.InventoryDelegate delegate)) continue;
            ShopInventoryDelegateAccessor access = (ShopInventoryDelegateAccessor) (Object) delegate;
            AbstractShopEntity shop = access.cinder$shop();
            AbstractShopEntity.InventoryDelegate other = shop.getOtherInventoryDelegate(player);
            boolean top = other != null && ((ShopInventoryDelegateAccessor) (Object) other).cinder$inventory() == access.cinder$inventory();
            return new Target(shop, top, delegate.checkPermissions().canEditTrades());
        }
        return null;
    }

    /** Shows several items at once: these only turn around the vertical. */
    public static boolean severalItems(AbstractShopEntity shop) {
        return shop instanceof ShelfShopEntity || shop instanceof CrateShopEntity;
    }

    /** Null if the shop was never turned. */
    @Nullable
    public static Quaternionf get(AbstractShopEntity shop, boolean top) {
        CompoundTag data = shop.getPersistentData();
        if (!data.contains(top ? KEY_TOP : KEY)) return null;
        CompoundTag tag = data.getCompound(top ? KEY_TOP : KEY);
        // an empty tag stands for "default again": the client keeps its old data if the whole block of data went missing
        return tag.contains("w") ? clean(new Quaternionf(tag.getFloat("x"), tag.getFloat("y"), tag.getFloat("z"), tag.getFloat("w"))) : null;
    }

    public static void set(AbstractShopEntity shop, boolean top, @Nullable Quaternionf turn) {
        CompoundTag tag = new CompoundTag();
        if (turn != null) {
            tag.putFloat("x", turn.x);
            tag.putFloat("y", turn.y);
            tag.putFloat("z", turn.z);
            tag.putFloat("w", turn.w);
        }
        shop.getPersistentData().put(top ? KEY_TOP : KEY, tag);
    }

    /** Angle around the vertical, in radians. */
    public static float yaw(Quaternionf turn) {
        return 2 * (float) Math.atan2(turn.y, turn.w);
    }

    @Nullable
    private static Quaternionf clean(Quaternionf turn) {
        float length = turn.lengthSquared();
        return Float.isFinite(length) && length > 1.0E-4F ? turn.normalize() : null;
    }

    static void handle(@Nullable Quaternionf turn, Player player) {
        Target target = target(player.containerMenu, player);
        if (target == null || !target.mayEdit || target.shop.isRemoved() || target.shop.getLevel() == null) return;
        if (turn != null) {
            turn = clean(new Quaternionf(turn));
            if (turn == null) return;
            if (severalItems(target.shop)) turn.rotationY(yaw(turn));
        }
        set(target.shop, target.top, turn);
        target.shop.setChanged();
        BlockState state = target.shop.getBlockState();
        target.shop.getLevel().sendBlockUpdated(target.shop.getBlockPos(), state, state, 3);
    }
}
