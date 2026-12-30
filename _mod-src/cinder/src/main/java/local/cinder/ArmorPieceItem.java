package local.cinder;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;

import java.util.List;

/**
 * A module with some armor HP of its own, on top of those of the {@link IronCarrierItem} and used up after them. Without
 * a carrier it does nothing. Welding an armor plate on mends all that he wears.
 */
public class ArmorPieceItem extends Item {
    public final float full;

    public ArmorPieceItem(Properties properties, float full) {
        super(properties);
        this.full = full;
    }

    /** Whether it can have armor HP on this host at all. */
    boolean belongs(ItemStack host) {
        return true;
    }

    /** Whether its armor HP are there right now. */
    boolean counts(ItemStack host, ItemStack piece) {
        return true;
    }

    public static float hp(ItemStack piece) {
        return piece.getItem() instanceof ArmorPieceItem item ? Mth.clamp(piece.getOrDefault(ArmorItems.ARMOR_HP.get(), item.full), 0, item.full) : 0;
    }

    private static void setHp(ItemStack piece, float hp) {
        if (hp >= ((ArmorPieceItem) piece.getItem()).full) piece.remove(ArmorItems.ARMOR_HP.get());
        else piece.set(ArmorItems.ARMOR_HP.get(), hp < .01F ? 0 : hp);
    }

    /** What he wears such pieces on, the first is used up first. Nothing without a carrier. */
    private static List<ItemStack> hosts(LivingEntity entity) {
        ItemStack carrier = IronCarrierItem.worn(entity), helmet = entity.getItemBySlot(EquipmentSlot.HEAD);
        if (carrier.isEmpty()) return List.of();
        return List.of(carrier, BeltItem.worn(entity), helmet.getItem() instanceof BumpHelmetItem ? helmet : ItemStack.EMPTY);
    }

    /** All pieces he wears: what is left, or with full what they could have. */
    public static float worn(LivingEntity entity, boolean full) {
        float sum = 0;
        for (ItemStack host : hosts(entity)) for (ItemStack piece : ModularItem.peek(host)) {
            if (piece.getItem() instanceof ArmorPieceItem item && item.counts(host, piece)) sum += full ? item.full : hp(piece);
        }
        return sum;
    }

    /** Uses them up for this damage and returns what is left of it. */
    static float take(LivingEntity entity, float damage) {
        for (ItemStack host : hosts(entity)) {
            List<ItemStack> inside = ModularItem.modules(host);
            boolean changed = false;
            for (ItemStack piece : inside) {
                float hp = hp(piece);
                if (damage <= 0 || hp <= 0 || !((ArmorPieceItem) piece.getItem()).counts(host, piece)) continue;
                setHp(piece, Math.max(0, hp - damage));
                damage = Math.max(0, damage - hp);
                changed = true;
            }
            if (changed) ModularItem.setModules(host, inside);
        }
        return damage;
    }

    static boolean damaged(LivingEntity entity) {
        for (ItemStack host : hosts(entity)) for (ItemStack piece : ModularItem.peek(host)) {
            if (piece.getItem() instanceof ArmorPieceItem item && item.belongs(host) && hp(piece) < item.full) return true;
        }
        return false;
    }

    static void mend(LivingEntity entity) {
        for (ItemStack host : hosts(entity)) {
            List<ItemStack> inside = ModularItem.modules(host);
            boolean changed = false;
            for (ItemStack piece : inside) {
                if (!(piece.getItem() instanceof ArmorPieceItem item) || hp(piece) >= item.full) continue;
                setHp(piece, item.full);
                changed = true;
            }
            if (changed) ModularItem.setModules(host, inside);
        }
    }

    Component effect() {
        return Component.literal("+" + IronCarrierItem.number(full) + " Armor").withStyle(ChatFormatting.BLUE);
    }

    @Override
    public boolean isBarVisible(ItemStack stack) {
        return hp(stack) < full;
    }

    @Override
    public int getBarWidth(ItemStack stack) {
        return Mth.ceil(13 * hp(stack) / full);
    }

    @Override
    public int getBarColor(ItemStack stack) {
        return 0x8FB4D8;
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(effect());
        if (hp(stack) < full) tooltip.add(Component.literal("Armor: " + IronCarrierItem.number(hp(stack)) + " / " + IronCarrierItem.number(full)).withStyle(ChatFormatting.GRAY));
    }
}
