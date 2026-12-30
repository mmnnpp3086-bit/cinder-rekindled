package local.cinder;

import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.TooltipFlag;

import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

/** Holds one chorus fruit on the {@link BeltItem} or the {@link IronCarrierItem}, which is eaten on its own once the wearer is badly hurt: with the sounds, but the hands stay free. */
public class ChorusHolderItem extends ModularItem {
    /** HP */
    public static final int LOW = 8;
    /** ticks */
    private static final int EATING = 30;

    /** ticks each one has been eating; server only */
    private static final Map<Player, Integer> PROGRESS = new WeakHashMap<>();

    public ChorusHolderItem(Properties properties) {
        super(properties);
    }

    @Override
    public boolean fits(ItemStack host, List<ItemStack> inside, ItemStack module) {
        return inside.isEmpty() && module.is(Items.CHORUS_FRUIT);
    }

    public static boolean isFull(ItemStack holder) {
        return peek(holder).iterator().hasNext();
    }

    /** Every tick. Once begun he finishes it, also if he is healed meanwhile. */
    static void tick(ServerPlayer player) {
        Integer before = PROGRESS.get(player);
        if (before == null && player.getHealth() > LOW) return;
        if (player.isAlive() && !player.isCreative() && !player.isSpectator()) {
            for (ItemStack host : List.of(IronCarrierItem.worn(player), BeltItem.worn(player))) {
                List<ItemStack> attached = modules(host);
                for (ItemStack holder : attached) {
                    if (!(holder.getItem() instanceof ChorusHolderItem) || !isFull(holder)) continue;
                    int ticks = before == null ? 1 : before + 1;
                    if (ticks < EATING) {
                        PROGRESS.put(player, ticks);
                        // like vanilla eating
                        if (ticks % 4 == 1) player.level().playSound(null, player.getX(), player.getEyeY(), player.getZ(), SoundEvents.GENERIC_EAT, SoundSource.PLAYERS,
                                .5F + .5F * player.getRandom().nextInt(2), 1 + (player.getRandom().nextFloat() - player.getRandom().nextFloat()) * .2F);
                        return;
                    }
                    PROGRESS.remove(player);
                    ItemStack fruit = modules(holder).getFirst();
                    setModules(holder, List.of());
                    setModules(host, attached);
                    fruit.finishUsingItem(player.level(), player);
                    return;
                }
            }
        }
        PROGRESS.remove(player);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(ModulesTooltip.EATS);
    }
}
