package local.cinder;

import net.minecraft.ChatFormatting;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.TagKey;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ClickAction;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;

import java.util.ArrayList;
import java.util.List;

/**
 * Opens a Locked Weapon Crate: held on the cursor, every click on the crate wears both down. The {@link #CUTS third} one
 * breaks both and leaves a normal Weapon Crate, without the curse, with {@link #WEAPONS} worn weapons in it.
 */
public class BoltCutterItem extends Item {
    /** clicks for one crate, the durability of both items */
    public static final int CUTS = 3;
    private static final int WEAPONS = 3;
    /** what is left of the durability of the weapons */
    private static final float WORST = .1F, BEST = .7F;
    /** what can be in a crate; new guns are in it by the tag of Iron's Artifice */
    public static final TagKey<Item> LOOT = TagKey.create(Registries.ITEM, ArmorItems.id("locked_weapon_crate_loot"));

    public BoltCutterItem(Properties properties) {
        super(properties);
    }

    @Override
    public boolean overrideStackedOnOther(ItemStack cutter, Slot slot, ClickAction action, Player player) {
        return cut(cutter, slot, player);
    }

    /** False if there is no crate to cut in this slot. Runs on both sides like every click. */
    public static boolean cut(ItemStack cutter, Slot slot, Player player) {
        ItemStack crate = slot.getItem();
        if (!(cutter.getItem() instanceof BoltCutterItem) || !(crate.getItem() instanceof LockedWeaponCrateItem) || !slot.allowModification(player)) return false;
        boolean open = crate.getDamageValue() + 1 >= crate.getMaxDamage(), worn = cutter.getDamageValue() + 1 >= cutter.getMaxDamage();
        if (open) {
            // what is inside is up to the server; only in the creative inventory the client decides
            slot.setByPlayer(player.level().isClientSide() && !player.isCreative() ? new ItemStack(CinderRegistry.WEAPON_CRATE.get()) : opened(player.getRandom()));
        } else {
            ItemStack cut = crate.copy();
            cut.setDamageValue(crate.getDamageValue() + 1);
            slot.setByPlayer(cut);
        }
        float pitch = .8F + .1F * crate.getDamageValue();
        player.playSound(SoundEvents.SHEEP_SHEAR, .9F, pitch - .2F);
        if (open) {
            player.playSound(SoundEvents.CHAIN_BREAK, 1, .8F);
            player.playSound(SoundEvents.BARREL_OPEN, .8F, .9F);
        } else player.playSound(SoundEvents.CHAIN_HIT, 1, pitch);
        if (worn) {
            player.playSound(SoundEvents.ITEM_BREAK, .8F, .9F);
            cutter.shrink(1);
        } else cutter.setDamageValue(cutter.getDamageValue() + 1);
        return true;
    }

    /** A Weapon Crate with different worn weapons, neither loaded nor with anything attached. */
    static ItemStack opened(RandomSource random) {
        List<Item> pool = new ArrayList<>();
        BuiltInRegistries.ITEM.getTagOrEmpty(LOOT).forEach(item -> pool.add(item.value()));
        List<ItemStack> weapons = new ArrayList<>();
        while (weapons.size() < WEAPONS && !pool.isEmpty()) {
            ItemStack weapon = new ItemStack(pool.remove(random.nextInt(pool.size())));
            if (weapon.isDamageableItem()) weapon.setDamageValue(Math.round(weapon.getMaxDamage() * (1 - WORST - random.nextFloat() * (BEST - WORST))));
            if (WeaponCrateItem.GUNS) ArtificeContents.unload(weapon);
            weapons.add(weapon);
        }
        ItemStack crate = new ItemStack(CinderRegistry.WEAPON_CRATE.get());
        WeaponCrateItem.setItems(crate, weapons);
        return crate;
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.literal("Click on a Locked Weapon Crate to cut it open").withStyle(ChatFormatting.GRAY));
    }
}
