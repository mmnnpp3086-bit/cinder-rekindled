package local.cinder;

import net.minecraft.core.component.DataComponentMap;
import net.minecraft.core.component.DataComponentPredicate;
import net.minecraft.core.component.PatchedDataComponentMap;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.inventory.MerchantMenu;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.trading.ItemCost;
import net.minecraft.world.item.trading.Merchant;
import net.minecraft.world.item.trading.MerchantOffer;
import net.minecraft.world.item.trading.MerchantOffers;
import net.minecraft.world.level.Explosion;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.function.Predicate;

import local.cinder.PriceList.Price;

/**
 * Pack snail that trades while it crawls along a slime trail ({@link SlimeTrailBlock}). Without slime below it, it rests.
 * It can't be hurt or pushed, only /kill and the void remove it. Every player gets an own trading screen, so several can
 * trade at once. Creative players edit the trades with sneak + right click.
 */
public class SlitheringTraderEntity extends PathfinderMob {
    /** Half a block per second. */
    static final double SPEED = 0.5 / 20;
    private static final int TURN_TICKS = 80;
    /** Trading ends when the player is further away than this. */
    private static final double TRADE_RANGE = 8;
    /** Ticks for one wave through the foot. */
    private static final float WAVE = 40;

    private static final EntityDataAccessor<Boolean> CRAWLING =
            SynchedEntityData.defineId(SlitheringTraderEntity.class, EntityDataSerializers.BOOLEAN);

    @Nullable
    private SlimeTrailPath path;
    /** Remaining ticks of turning around at the end of the trail. */
    private int turning;
    private float turnFrom;
    private MerchantOffers offers = new MerchantOffers();

    // client: 0 resting .. 1 crawling, and the number of waves so far
    private float crawl, crawlO, wave, waveO;

    public SlitheringTraderEntity(EntityType<? extends SlitheringTraderEntity> type, Level level) {
        super(type, level);
        setPersistenceRequired();
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Mob.createMobAttributes().add(Attributes.MAX_HEALTH, 40).add(Attributes.MOVEMENT_SPEED, 0)
                .add(Attributes.KNOCKBACK_RESISTANCE, 1);
    }

    @Override
    protected void registerGoals() {
        goalSelector.addGoal(1, new LookAtPlayerGoal(this, Player.class, 8, 0.05f));
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(CRAWLING, false);
    }

    // ---------------------------------------------------------------- crawling

    @Override
    public void travel(Vec3 input) {
        if (level().isClientSide) return;
        boolean moved = false;
        if (path != null && !path.isOnTrail()) {
            path = null;
            turning = 0;
        }
        if (path == null && onGround() && tickCount % 10 == 0) path = SlimeTrailPath.start(level(), blockPosition(), getYRot(), SPEED);
        if (path != null) {
            if (turning > 0) {
                turning--;
                float t = 1 - turning / (float) TURN_TICKS;
                face(turnFrom + 180 * t * t * (3 - 2 * t));
                moved = true;
            } else {
                switch (path.advance(SPEED)) {
                    case MOVED -> {
                        moved = true;
                        face(path.yRot(getYRot()));
                    }
                    case END -> {
                        path.reverse();
                        turning = TURN_TICKS;
                        turnFrom = getYRot();
                    }
                    case WAIT -> {}
                }
            }
            setDeltaMovement(Vec3.ZERO);
            setPos(path.position());
            setOnGround(true);
            resetFallDistance();
        } else {
            setDeltaMovement(0, getDeltaMovement().y, 0);     // only falls
            super.travel(Vec3.ZERO);
        }
        if (entityData.get(CRAWLING) != moved) entityData.set(CRAWLING, moved);
    }

    private void face(float yRot) {
        setYRot(Mth.wrapDegrees(yRot));
        yBodyRot = getYRot();
    }

    /** The body always points along the trail, only the head looks around. */
    @Override
    protected float tickHeadTurn(float yRot, float animStep) {
        yBodyRot = getYRot();
        return animStep;
    }

    @Override
    public int getMaxHeadYRot() {
        return 45;
    }

    @Override
    public void aiStep() {
        super.aiStep();
        if (!level().isClientSide) return;
        crawlO = crawl;
        waveO = wave;
        crawl = Mth.approach(crawl, entityData.get(CRAWLING) ? 1 : 0, 0.1f);
        if (crawl <= 0) return;
        wave += crawl / WAVE;
        if (Mth.floor(wave) != Mth.floor(waveO) && !isSilent()) {
            level().playLocalSound(getX(), getY(), getZ(), CinderRegistry.SLITHERING_TRADER_CRAWL.get(), SoundSource.NEUTRAL,
                    1, 0.9f + random.nextFloat() * 0.2f, false);
        }
    }

    public float crawl(float partialTick) {
        return Mth.lerp(partialTick, crawlO, crawl);
    }

    public float wave(float partialTick) {
        return Mth.lerp(partialTick, waveO, wave);
    }

    // ---------------------------------------------------------------- map waypoint

    @Override
    public void tick() {
        super.tick();
        if (!level().isClientSide && !isRemoved()) SlitheringTraderWaypoints.moved(this);
    }

    @Override
    public void remove(RemovalReason reason) {
        if (reason.shouldDestroy()) SlitheringTraderWaypoints.removed(this);
        super.remove(reason);
    }

    // ---------------------------------------------------------------- trading

    @Override
    protected InteractionResult mobInteract(Player player, InteractionHand hand) {
        if (hand != InteractionHand.MAIN_HAND || !isAlive()) return InteractionResult.PASS;
        if (!level().isClientSide) {
            if (player.isCreative() && player.isSecondaryUseActive()) {
                editTrades(player);
            } else {
                Shop shop = new Shop(player);
                if (shop.trades.isEmpty()) {
                    player.displayClientMessage(Component.translatable(player.isCreative()
                            ? "entity.cinder.slithering_trader.no_trades_creative" : "entity.cinder.slithering_trader.no_trades"), true);
                } else {
                    shop.openTradingScreen(player, getDisplayName(), 0);
                }
            }
        }
        return InteractionResult.sidedSuccess(level().isClientSide);
    }

    private static final int TRADES = 18;

    /** Double chest, each row holds three trades of three slots: price, second price or empty, goods. */
    private void editTrades(Player player) {
        SimpleContainer slots = new SimpleContainer(TRADES * 3) {
            @Override
            public boolean stillValid(Player player) {
                return player.isCreative() && isInReach(player);
            }

            @Override
            public void stopOpen(Player player) {
                if (!player.level().isClientSide) readTrades(this);
            }
        };
        for (int i = 0; i < Math.min(offers.size(), TRADES); i++) {
            MerchantOffer offer = offers.get(i);
            slots.setItem(i * 3, offer.getBaseCostA().copy());
            slots.setItem(i * 3 + 1, offer.getCostB().copy());
            slots.setItem(i * 3 + 2, offer.getResult().copy());
        }
        player.openMenu(new SimpleMenuProvider((id, inventory, p) -> new ChestMenu(MenuType.GENERIC_9x6, id, inventory, slots, 6),
                Component.translatable("entity.cinder.slithering_trader.edit")));
    }

    private void readTrades(SimpleContainer slots) {
        MerchantOffers edited = new MerchantOffers();
        for (int i = 0; i < TRADES; i++) {
            ItemStack first = slots.getItem(i * 3), second = slots.getItem(i * 3 + 1), goods = slots.getItem(i * 3 + 2);
            if (first.isEmpty()) {
                first = second;
                second = ItemStack.EMPTY;
            }
            if (first.isEmpty() || goods.isEmpty()) continue;
            edited.add(new MerchantOffer(cost(first), second.isEmpty() ? Optional.empty() : Optional.of(cost(second)), goods.copy(),
                    Integer.MAX_VALUE, 0, 0));
        }
        offers = edited;
    }

    /** Plain items accept any stack of that item; special ones (potions, named, damaged) must match. */
    private static ItemCost cost(ItemStack stack) {
        DataComponentPredicate components = stack.isComponentsPatchEmpty() ? DataComponentPredicate.EMPTY
                : DataComponentPredicate.allOf(PatchedDataComponentMap.fromPatch(DataComponentMap.EMPTY, stack.getComponentsPatch()));
        return new ItemCost(stack.getItemHolder(), stack.getCount(), components);
    }

    private boolean isInReach(Player player) {
        return isAlive() && !isRemoved() && player.level() == level() && distanceToSqr(player) < TRADE_RANGE * TRADE_RANGE;
    }

    /** One entry of the trade list per item, and per motif or banner for those. */
    private record Goods(Item item, DataComponentPredicate components) {}

    /**
     * The trades as seen by one player: buys everything on the {@link PriceList}, plus the trades set up by hand. Lists only
     * what the player can pay for right now. The snail crawls on meanwhile.
     */
    private final class Shop implements Merchant {
        private final Player player;
        private final MerchantOffers extra = offers;
        /** Every purchase listed so far, so that the same trade stays the same object. */
        private final Map<Goods, MerchantOffer> purchases = new HashMap<>();
        private MerchantOffers trades;
        /** Only while {@link ShopMenu} moves goods. */
        private boolean silent;

        Shop(Player player) {
            this.player = player;
            trades = affordable(player.getInventory().items);
        }

        /** Trades that can be paid with these stacks, the cheapest item first and the most valuable last. */
        private MerchantOffers affordable(List<ItemStack> stacks) {
            Map<Goods, Price> wanted = new HashMap<>();
            for (ItemStack stack : stacks) {
                Price price = PriceList.find(stack);
                if (price != null && has(stacks, s -> ItemStack.isSameItemSameComponents(s, stack), price.per())) {
                    wanted.put(new Goods(stack.getItem(), PriceList.required(stack)), price);
                }
            }
            MerchantOffers result = new MerchantOffers();
            wanted.entrySet().stream()
                    .sorted(Comparator.<Map.Entry<Goods, Price>>comparingDouble(e -> (double) e.getValue().count() / e.getValue().per())
                            .thenComparingInt(e -> e.getValue().order())
                            .thenComparing(e -> BuiltInRegistries.ITEM.getKey(e.getKey().item()))
                            .thenComparingInt(e -> e.getKey().components().hashCode()))
                    .forEach(e -> result.add(purchases.computeIfAbsent(e.getKey(), goods -> new MerchantOffer(
                            new ItemCost(goods.item().builtInRegistryHolder(), e.getValue().per(), goods.components()),
                            new ItemStack(Items.EMERALD, e.getValue().count()), Integer.MAX_VALUE, 0, 0))));
            for (MerchantOffer offer : extra) {
                if (has(stacks, offer.getItemCostA()::test, offer.getItemCostA().count())
                        && offer.getItemCostB().map(cost -> has(stacks, cost::test, cost.count())).orElse(true)) result.add(offer);
            }
            return result;
        }

        private static boolean has(List<ItemStack> stacks, Predicate<ItemStack> matches, int count) {
            int found = 0;
            for (ItemStack stack : stacks) {
                if (!stack.isEmpty() && matches.test(stack)) found += stack.getCount();
            }
            return found >= count;
        }

        @Override
        public void setTradingPlayer(@Nullable Player player) {}

        /** Same as the default, but with an own menu. */
        @Override
        public void openTradingScreen(Player player, Component name, int level) {
            OptionalInt id = player.openMenu(new SimpleMenuProvider((i, inventory, p) -> new ShopMenu(i, inventory, this), name));
            if (id.isPresent() && !trades.isEmpty()) {
                player.sendMerchantOffers(id.getAsInt(), trades, level, getVillagerXp(), showProgressBar(), canRestock());
            }
        }

        /** The menu closes as soon as this is no longer its player. */
        @Nullable
        @Override
        public Player getTradingPlayer() {
            return isInReach(player) ? player : null;
        }

        @Override
        public MerchantOffers getOffers() {
            return trades;
        }

        @Override
        public void overrideOffers(MerchantOffers offers) {}

        @Override
        public void notifyTrade(MerchantOffer offer) {
            if (player.containerMenu instanceof ShopMenu menu) menu.payRest(offer);
        }

        @Override
        public void notifyTradeUpdated(ItemStack stack) {}

        @Override
        public int getVillagerXp() {
            return 0;
        }

        @Override
        public void overrideXp(int xp) {}

        @Override
        public boolean showProgressBar() {
            return false;
        }

        @Override
        public SoundEvent getNotifyTradeSound() {
            return CinderRegistry.SLITHERING_TRADER_CRAWL.get();
        }

        @Override
        public boolean isClientSide() {
            return silent;
        }
    }

    /** Keeps the trade list up to date with what the player has. */
    private static final class ShopMenu extends MerchantMenu {
        private final Shop shop;
        /** The trade the player clicked in the list; null for the first one, which lets vanilla look for any that fits. */
        @Nullable
        private MerchantOffer selected;

        ShopMenu(int id, Inventory inventory, Shop shop) {
            super(id, inventory, shop);
            this.shop = shop;
        }

        @Override
        public void setSelectionHint(int index) {
            selected = index > 0 && index < shop.trades.size() ? shop.trades.get(index) : null;
            super.setSelectionHint(index);
        }

        /** Every tick and after every click. */
        @Override
        public void broadcastChanges() {
            updateTrades();
            super.broadcastChanges();
        }

        private void updateTrades() {
            List<ItemStack> stacks = new ArrayList<>(shop.player.getInventory().items);
            stacks.add(getSlot(PAYMENT1_SLOT).getItem());
            stacks.add(getSlot(PAYMENT2_SLOT).getItem());
            stacks.add(getCarried());
            MerchantOffers trades = shop.affordable(stacks);
            if (trades.equals(shop.trades)) return;
            shop.trades = trades;
            int index = Math.max(0, trades.indexOf(selected));  // MerchantScreenMixin does the same on the client
            setSelectionHint(index);                           // also updates the goods, unless there are no trades left
            if (trades.isEmpty()) getSlot(RESULT_SLOT).set(ItemStack.EMPTY);
            shop.player.sendMerchantOffers(containerId, trades, 0, shop.getVillagerXp(), shop.showProgressBar(), shop.canRestock());
        }

        /** The goods slot holds one stack at most; whatever a trade gives beyond that goes straight to the inventory. */
        private void payRest(MerchantOffer offer) {
            ItemStack goods = offer.getResult();
            int rest = goods.getCount() - getSlot(RESULT_SLOT).container.getMaxStackSize(goods);
            if (rest > 0) shop.player.getInventory().placeItemBackInInventory(goods.copyWithCount(rest));
        }

        private boolean hasRoomFor(ItemStack goods) {
            int room = 0;
            for (int i = RESULT_SLOT + 1; i < slots.size(); i++) {
                ItemStack stack = getSlot(i).getItem();
                if (stack.isEmpty()) room += getSlot(i).getMaxStackSize(goods);
                else if (ItemStack.isSameItemSameComponents(stack, goods)) room += Math.max(0, getSlot(i).getMaxStackSize(stack) - stack.getCount());
            }
            return room >= goods.getCount();
        }

        /**
         * Shift click on the goods makes the vanilla menu play a sound at its merchant, which has to be an entity for that;
         * {@link Shop} isn't. Vanilla would also swallow goods that don't fit.
         */
        @Override
        public ItemStack quickMoveStack(Player player, int slot) {
            if (slot == RESULT_SLOT && !hasRoomFor(getSlot(slot).getItem())) return ItemStack.EMPTY;
            shop.silent = true;                                // no sound
            try {
                return super.quickMoveStack(player, slot);
            } finally {
                shop.silent = false;
            }
        }
    }

    // ---------------------------------------------------------------- can't be hurt, moved or taken along

    @Override
    public boolean isInvulnerableTo(DamageSource source) {
        return !source.is(DamageTypeTags.BYPASSES_INVULNERABILITY) || super.isInvulnerableTo(source);
    }

    @Override
    public boolean canBeSeenAsEnemy() {
        return false;
    }

    @Override
    public boolean canBeAffected(MobEffectInstance effect) {
        return false;
    }

    @Override
    public void knockback(double strength, double x, double z) {}

    @Override
    public void push(Entity entity) {}

    @Override
    public void push(double x, double y, double z) {}

    @Override
    protected void pushEntities() {}

    @Override
    public boolean isPushable() {
        return false;
    }

    @Override
    public boolean isPushedByFluid() {
        return false;
    }

    @Override
    public boolean ignoreExplosion(Explosion explosion) {
        return true;
    }

    @Override
    public boolean displayFireAnimation() {
        return false;
    }

    @Override
    public boolean canBeLeashed() {
        return false;
    }

    @Override
    public boolean startRiding(Entity vehicle, boolean force) {
        return false;
    }

    @Override
    public boolean canUsePortal(boolean allowPassengers) {
        return false;
    }

    @Override
    public boolean removeWhenFarAway(double distance) {
        return false;
    }

    /** Head, tail and cargo reach beyond the hitbox. */
    @Override
    public AABB getBoundingBoxForCulling() {
        return getBoundingBox().inflate(1.2, 0.5, 1.2);
    }

    // ---------------------------------------------------------------- saving

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        MerchantOffers.CODEC.encodeStart(registryAccess().createSerializationContext(NbtOps.INSTANCE), offers)
                .resultOrPartial().ifPresent(t -> tag.put("Offers", t));
        if (path != null) {
            tag.put("Trail", path.save());
            tag.putInt("Turning", turning);
            tag.putFloat("TurnFrom", turnFrom);
        }
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        if (tag.contains("Offers")) {
            MerchantOffers.CODEC.parse(registryAccess().createSerializationContext(NbtOps.INSTANCE), tag.get("Offers"))
                    .resultOrPartial().ifPresent(o -> offers = o);
        }
        path = tag.contains("Trail") ? SlimeTrailPath.load(level(), tag.getCompound("Trail")) : null;
        turning = tag.getInt("Turning");
        turnFrom = tag.getFloat("TurnFrom");
    }
}
