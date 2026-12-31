package local.cinder;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.inventory.MerchantMenu;
import net.minecraft.world.item.trading.Merchant;
import net.minecraft.world.item.trading.MerchantOffers;

import java.util.Collections;
import java.util.List;
import java.util.Set;
import java.util.WeakHashMap;

/**
 * Lets several players trade with the same Easy NPC at once. Easy NPC makes one merchant per opened trading screen, but all
 * of them share the one trading player of the NPC. With SafeMerchantMixin each keeps its own player instead. The offers and
 * their stock stay shared, so the other screens are updated after every trade. Server thread only.
 */
public final class NpcTrades {
    private NpcTrades() {}

    /** One player's trading screen at an NPC, implemented by Easy NPC's merchant. */
    public interface Seat extends Merchant {
        Object cinder$npc();

        void cinder$leave();
    }

    private static final Set<Seat> SEATS = Collections.newSetFromMap(new WeakHashMap<>());

    public static void join(Seat seat) {
        SEATS.add(seat);
    }

    public static void leave(Seat seat) {
        SEATS.remove(seat);
    }

    /** The NPC died or left: every screen closes on its player's next tick. */
    public static void closeAll(Object npc) {
        for (Seat seat : List.copyOf(SEATS)) {
            if (seat.cinder$npc() == npc) seat.cinder$leave();
        }
    }

    /** Shows the current stock to everyone else at this NPC, and takes sold out goods out of their result slot. */
    public static void refreshOthers(Seat trader) {
        for (Seat seat : List.copyOf(SEATS)) {
            if (seat == trader || seat.cinder$npc() != trader.cinder$npc()) continue;
            if (!(seat.getTradingPlayer() instanceof ServerPlayer player) || !(player.containerMenu instanceof MerchantMenu menu)) continue;
            MerchantOffers offers = seat.getOffers();
            menu.slotsChanged(null);
            player.sendMerchantOffers(menu.containerId, offers, seat.getVillagerXp(), 0, seat.showProgressBar(), false);
        }
    }
}
