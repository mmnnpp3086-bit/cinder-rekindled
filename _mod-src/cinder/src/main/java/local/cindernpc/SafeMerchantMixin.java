package local.cindernpc;

import de.markusbordihn.easynpc.data.trading.SafeMerchantData;
import de.markusbordihn.easynpc.entity.easynpc.data.TradingDataCapable;
import local.cinder.NpcTrades;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.trading.MerchantOffer;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Each trading screen has its own player, see {@link NpcTrades}. */
@Mixin(SafeMerchantData.class)
public abstract class SafeMerchantMixin implements NpcTrades.Seat {
    @Shadow @Final private TradingDataCapable<?> tradingData;
    @Unique private Player cinder$player;
    /** False for the merchants Easy NPC only makes to end all trading. */
    @Unique private boolean cinder$used;

    @Override
    public Object cinder$npc() {
        return tradingData;
    }

    @Override
    public void cinder$leave() {
        cinder$player = null;
        NpcTrades.leave(this);
    }

    @Inject(method = "getTradingPlayer", at = @At("HEAD"), cancellable = true)
    private void cinder$ownPlayer(CallbackInfoReturnable<Player> cir) {
        boolean gone = tradingData instanceof Entity npc && npc.isRemoved();
        cir.setReturnValue(gone ? null : cinder$player);
    }

    @Inject(method = "setTradingPlayer", at = @At("HEAD"), cancellable = true)
    private void cinder$setOwnPlayer(Player player, CallbackInfo ci) {
        ci.cancel();
        if (player != null) {
            cinder$player = player;
            cinder$used = true;
            NpcTrades.join(this);
        } else if (cinder$used) {
            cinder$leave();
        } else {
            NpcTrades.closeAll(tradingData);
        }
    }

    /** The NPC's trade actions and rewards go to the player it currently knows. */
    @Inject(method = "notifyTrade", at = @At("HEAD"))
    private void cinder$beforeTrade(MerchantOffer offer, CallbackInfo ci) {
        tradingData.setTradingPlayer(cinder$player);
    }

    @Inject(method = "notifyTrade", at = @At("RETURN"))
    private void cinder$afterTrade(MerchantOffer offer, CallbackInfo ci) {
        tradingData.setTradingPlayer(null);
        NpcTrades.refreshOthers(this);
    }

    /** Opening can restock the NPC, which replaces its offers. */
    @Inject(method = "openTradingScreen", at = @At("RETURN"))
    private void cinder$afterOpen(Player player, Component name, int level, CallbackInfo ci) {
        NpcTrades.refreshOthers(this);
    }
}
