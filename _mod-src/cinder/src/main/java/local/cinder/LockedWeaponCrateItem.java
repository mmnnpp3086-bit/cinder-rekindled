package local.cinder;

import net.minecraft.ChatFormatting;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;

import java.util.List;

/** Locked Weapon Crate: only a {@link BoltCutterItem} opens it, and it always carries the {@link TeleportationCurse}. */
public class LockedWeaponCrateItem extends Item {
    public LockedWeaponCrateItem(Properties properties) {
        super(properties);
    }

    /** Enchantments are data, so the curse can't be a default component. Commands and loot get it from inventoryTick. */
    public static ItemStack cursed(Item item, HolderLookup.Provider registries) {
        ItemStack crate = new ItemStack(item);
        addCurse(crate, registries);
        return crate;
    }

    private static void addCurse(ItemStack crate, HolderLookup.Provider registries) {
        registries.lookup(Registries.ENCHANTMENT).flatMap(lookup -> lookup.get(TeleportationCurse.KEY))
                .filter(curse -> crate.getEnchantments().getLevel(curse) == 0)
                .ifPresent(curse -> crate.enchant(curse, 1));
    }

    @Override
    public void inventoryTick(ItemStack crate, Level level, Entity holder, int slot, boolean selected) {
        if (!level.isClientSide()) addCurse(crate, level.registryAccess());
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack crate = player.getItemInHand(hand);
        if (level.isClientSide()) player.displayClientMessage(Component.literal("The crate is locked, cut it open with a Bolt Cutter"), true);
        player.playSound(SoundEvents.CHEST_LOCKED, 0.8F, 1);
        return InteractionResultHolder.fail(crate);
    }

    /** Not into bundles and shulker boxes, that would smuggle it past the curse. */
    @Override
    public boolean canFitInsideContainerItems(ItemStack crate) {
        return false;
    }

    @Override
    @Deprecated
    public boolean canFitInsideContainerItems() {
        return false;
    }

    /** No enchantment glint on the wood. */
    @Override
    public boolean isFoil(ItemStack crate) {
        return false;
    }

    @Override
    public void appendHoverText(ItemStack crate, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.literal("Breaks if you use a waystone, scroll or ender pearl!").withStyle(ChatFormatting.RED));
    }
}
