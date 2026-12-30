package local.cinder;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.UseAnim;
import net.minecraft.world.level.Level;

import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

/**
 * Goes on the worn carrier by holding right-click: wipe the attachments away, then hold a plate to the chest and weld it on, one after the other as long as there is room, a plate and a
 * use of a {@link PlateWelderItem}. Wiping the attachments back is only animation ({@link ArmorClient}). Letting go early
 * keeps what is already welded.
 */
public class ArmorPlateItem extends Item {
    /** ticks: wipe the attachments away, meanwhile the first plate comes; put one plate on; wipe back */
    public static final int WIPE = 10, INSERT = 60, CLOSE = 13;
    /** within putting one on: it is out and on its way to the chest, the welder comes, the seam is closed */
    public static final int OUT = 10, WELD = 20, DONE = 60;

    /** One use, fixed when it starts so that both sides and all viewers agree on its length. */
    public record Plan(float hp, int count, float speed) {
        static Plan of(Player player) {
            ItemStack carrier = IronCarrierItem.worn(player);
            float hp = carrier.isEmpty() ? IronCarrierItem.FULL : IronCarrierItem.hp(carrier);
            int free = IronCarrierItem.PLATES - IronCarrierItem.plates(hp);
            return new Plan(hp, Mth.clamp(Math.min(plates(player), PlateWelderItem.uses(player)), 1, Math.max(1, free)), WeldingTankItem.speed(player));
        }

        /** in the ticks above, which pass faster with a {@link WeldingTankItem} */
        int end() {
            return count * INSERT;
        }

        /** the real length */
        int ticks() {
            return Mth.ceil(end() / speed - .001F);
        }

        /** where in the plan he is after so many real ticks */
        float at(int used) {
            return Mth.clamp(used * speed, 0, end());
        }
    }

    private static final Map<Player, Plan> PLANS = Collections.synchronizedMap(new WeakHashMap<>());

    public ArmorPlateItem(Properties properties) {
        super(properties);
    }

    private static int plates(Player player) {
        int count = 0;
        for (int i = 0; i < player.getInventory().getContainerSize(); i++) {
            ItemStack stack = player.getInventory().getItem(i);
            if (stack.getItem() instanceof ArmorPlateItem) count += stack.getCount();
        }
        // other players' inventories are unknown here, only their hands
        return Math.max(count, Math.max(held(player.getMainHandItem()), held(player.getOffhandItem())));
    }

    private static int held(ItemStack stack) {
        return stack.getItem() instanceof ArmorPlateItem ? stack.getCount() : 0;
    }

    public static Plan plan(Player player) {
        return PLANS.computeIfAbsent(player, Plan::of);
    }

    @Override
    public int getUseDuration(ItemStack stack, LivingEntity entity) {
        if (!(entity instanceof Player player)) return INSERT;
        if (player.getUseItem().isEmpty()) PLANS.put(player, Plan.of(player));
        return plan(player).ticks();
    }

    @Override
    public UseAnim getUseAnimation(ItemStack stack) {
        return UseAnim.NONE;
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand), carrier = IronCarrierItem.worn(player);
        String problem = carrier.isEmpty() ? "You need to wear an Iron Carrier" : IronCarrierItem.hp(carrier) >= IronCarrierItem.FULL && !ArmorPieceItem.damaged(player) ? "Your armor is full"
                : PlateWelderItem.uses(player) <= 0 ? "You need a Plate Welder" : null;
        if (problem != null) {
            if (level.isClientSide) player.displayClientMessage(Component.literal(problem), true);
            return InteractionResultHolder.fail(stack);
        }
        player.startUsingItem(hand);
        return InteractionResultHolder.consume(stack);
    }

    @Override
    public void onUseTick(Level level, LivingEntity entity, ItemStack stack, int remaining) {
        if (level.isClientSide || !(entity instanceof Player player)) return;
        ItemStack carrier = IronCarrierItem.worn(player);
        if (carrier.isEmpty()) {
            player.stopUsingItem();
            return;
        }
        Plan plan = plan(player);
        int used = plan.ticks() - remaining, done = (int) (plan.at(used) / INSERT);
        // the last one is put in at the end of the use
        if (done > (int) (plan.at(used - 1) / INSERT) && done < plan.count) insert(player, carrier, stack);
    }

    @Override
    public ItemStack finishUsingItem(ItemStack stack, Level level, LivingEntity entity) {
        if (entity instanceof Player player) {
            ItemStack carrier = IronCarrierItem.worn(player);
            Plan plan = plan(player);
            if (carrier.isEmpty()) return stack;
            if (!level.isClientSide) insert(player, carrier, stack);
            // known before the server tells it, or a held button would start over with a full carrier
            else {
                float hp = plan.hp;
                for (int i = 0; i < plan.count; i++) hp = with(hp);
                IronCarrierItem.setHp(carrier, hp);
                ArmorPieceItem.mend(player);
            }
        }
        return stack;
    }

    /** One more plate; without a free place it replaces the damaged one. */
    private static float with(float hp) {
        return (IronCarrierItem.plates(hp) < IronCarrierItem.PLATES ? hp : hp - IronCarrierItem.damaged(hp)) + IronCarrierItem.PLATE;
    }

    private static void insert(Player player, ItemStack carrier, ItemStack held) {
        if (PlateWelderItem.uses(player) <= 0) return;
        IronCarrierItem.setHp(carrier, with(IronCarrierItem.hp(carrier)));
        ArmorPieceItem.mend(player);
        if (player.hasInfiniteMaterials()) return;
        if (player instanceof ServerPlayer owner) PlateWelderItem.wear(owner);
        // the last one in the hand goes last, the use would end without it
        ItemStack from = held;
        for (int i = 0; held.getCount() <= 1 && i < player.getInventory().getContainerSize(); i++) {
            ItemStack other = player.getInventory().getItem(i);
            if (other != held && other.getItem() instanceof ArmorPlateItem) {
                from = other;
                break;
            }
        }
        from.shrink(1);
    }

    @Override
    public boolean shouldCauseReequipAnimation(ItemStack oldStack, ItemStack newStack, boolean slotChanged) {
        return slotChanged || !ItemStack.isSameItem(oldStack, newStack);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.literal("+5 Armor").withStyle(ChatFormatting.BLUE));
        tooltip.add(Component.literal("Hold right-click while wearing a carrier, needs a Plate Welder").withStyle(ChatFormatting.GRAY));
    }
}
