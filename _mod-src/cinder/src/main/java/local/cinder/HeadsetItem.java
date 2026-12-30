package local.cinder;

import com.codinglitch.simpleradio.SimpleRadioApi;
import com.codinglitch.simpleradio.core.SimpleRadioComponents;
import com.codinglitch.simpleradio.core.registry.items.WalkieTalkieItem;
import com.codinglitch.simpleradio.radio.RadioSpeaker;
import com.codinglitch.simpleradio.routers.Router;
import net.minecraft.ChatFormatting;
import net.minecraft.core.Holder;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.SlotAccess;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ClickAction;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.inventory.tooltip.TooltipComponent;
import net.minecraft.world.item.Equipable;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.BiConsumer;
import java.util.function.Predicate;

/**
 * Headset: a walkie-talkie of Simple Radio for the head, either as a module of the helmet or worn alone. The frequency is
 * set at the Radiosmither. When worn it listens all the time and talks with Simple Radio's own key (the mixins in
 * local.cinderradio show it to that mod like one in an accessory slot). It needs a battery, which only drains while
 * something is sent or received.
 * Only loaded when Simple Radio is installed.
 */
public class HeadsetItem extends WalkieTalkieItem implements ModularHost {
    /** ticks of radio for one unit of charge: a full battery lasts 20 minutes */
    private static final int TICKS_PER_CHARGE = 20 * 60 * 20 / BatteryItem.FULL;
    /** {ticks of radio that are not taken from the battery yet, last tick that was counted}, by the connection; server only */
    private static final Map<UUID, int[]> USED = new HashMap<>();

    private HeadsetItem(Properties properties) {
        super(properties);
    }

    /** Worn without a helmet, with its own place for a battery pouch. */
    private static final class Solo extends HeadsetItem implements Equipable {
        Solo(Properties properties) {
            super(properties);
        }

        @Override
        public EquipmentSlot getEquipmentSlot() {
            return EquipmentSlot.HEAD;
        }

        @Override
        public Holder<SoundEvent> getEquipSound() {
            return ArmorItems.GEAR_IN;
        }

        @Override
        public boolean fits(ItemStack host, List<ItemStack> inside, ItemStack module) {
            return super.fits(host, inside, module) || module.is(ArmorItems.HELMET_BACK) && inside.stream().noneMatch(s -> s.is(ArmorItems.HELMET_BACK));
        }

        /** Goes on the head; the talk key works from there. */
        @Override
        public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
            return swapWithEquipmentSlot(this, level, player, hand);
        }
    }

    /** Returns Item so that callers don't load this class without Simple Radio. */
    static Item create(boolean solo) {
        Item.Properties properties = new Item.Properties().stacksTo(1);
        return solo ? new Solo(properties) : new HeadsetItem(properties);
    }

    private static boolean is(ItemStack stack) {
        return stack.getItem() instanceof HeadsetItem;
    }

    // ---------------------------------------------------------------- on the head

    /** A copy of the headset on the head, alone or on the helmet, if Simple Radio looks for something like it. */
    public static ItemStack worn(Player player, Predicate<ItemStack> filter) {
        ItemStack head = player.getItemBySlot(EquipmentSlot.HEAD);
        if (head.getItem() instanceof Solo) return filter.test(head) ? head.copy() : ItemStack.EMPTY;
        return BumpHelmetItem.worn(player, s -> is(s) && filter.test(s)).copy();
    }

    /** @param action gets the headset, and what is next to it on the helmet */
    private static boolean change(ItemStack head, BiConsumer<ItemStack, List<ItemStack>> action) {
        if (head.getItem() instanceof Solo) {
            action.accept(head, List.of());
            return true;
        }
        if (!(head.getItem() instanceof BumpHelmetItem)) return false;
        List<ItemStack> inside = ModularItem.modules(head);
        for (ItemStack headset : inside) {
            if (!is(headset)) continue;
            ItemStack before = headset.copy();
            action.accept(headset, inside);
            if (!ItemStack.matches(before, headset)) ModularItem.setModules(head, inside);
            return true;
        }
        return false;
    }

    static void tickWorn(ItemStack helmet, Player player) {
        change(helmet, (headset, inside) -> ((HeadsetItem) headset.getItem()).tick(headset, player, inside));
    }

    /** The talk key went down or up; false if there is no headset. */
    public static boolean talk(Player player, boolean talking) {
        return change(player.getItemBySlot(EquipmentSlot.HEAD), (headset, inside) -> {
            HeadsetItem item = (HeadsetItem) headset.getItem();
            boolean powered = ModularItem.battery(headset) > 0;
            if (talking) {
                if (powered) item.begin(headset, player);
                else if (!player.level().isClientSide) dead(player);
            } else if (powered || using(headset)) {
                item.end(headset, player);
            }
        });
    }

    // ---------------------------------------------------------------- battery

    @Override
    public boolean fits(ItemStack host, List<ItemStack> inside, ItemStack module) {
        return module.getItem() instanceof BatteryItem && inside.stream().noneMatch(s -> s.getItem() instanceof BatteryItem);
    }

    private static boolean using(ItemStack headset) {
        return headset.getOrDefault(SimpleRadioComponents.USING, false);
    }

    private static void dead(Entity at) {
        at.level().playSound(null, at.getX(), at.getEyeY(), at.getZ(), SoundEvents.LEVER_CLICK, SoundSource.PLAYERS, .3F, 1.7F);
    }

    /** One more tick of radio; true when it is time for the next unit of charge. Simple Radio ticks some of them twice. */
    private static boolean count(UUID reference, int tick) {
        int[] used = USED.computeIfAbsent(reference, r -> new int[]{0, -1});
        if (used[1] == tick) return false;
        used[1] = tick;
        if (++used[0] < TICKS_PER_CHARGE) return false;
        used[0] = 0;
        return true;
    }

    /** Something comes out of it right now. */
    private static boolean receiving(UUID reference) {
        Router speaker = SimpleRadioApi.getRouterSided(reference, "RadioSpeaker", false);
        return speaker != null && (speaker.getActivityTime() > 0 || speaker instanceof RadioSpeaker s && s.isSpeaking);
    }

    @Override
    public void entityTick(ItemStack stack, Entity entity) {
        tick(stack, entity, List.of());
    }

    private void tick(ItemStack stack, Entity entity, List<ItemStack> around) {
        super.entityTick(stack, entity);
        power(stack, entity, around);
    }

    /** @param around where else a battery pouch may be, besides inside */
    private void power(ItemStack stack, Entity entity, List<ItemStack> around) {
        UUID reference = stack.get(SimpleRadioComponents.REFERENCE);
        if (reference == null || entity.isRemoved()) return;
        boolean client = entity.level().isClientSide;
        int charge = ModularItem.battery(stack);
        if (!client) {
            boolean ended = false;
            if (charge > 0 && (using(stack) || receiving(reference)) && count(reference, entity.tickCount)) {
                List<ItemStack> inside = ModularItem.modules(stack);
                for (ItemStack battery : inside) if (battery.getItem() instanceof BatteryItem) battery.set(ArmorItems.CHARGE.get(), charge - 1);
                ModularItem.setModules(stack, inside);
                ended = --charge == 0;
            }
            if (ended || charge <= 0 && entity.tickCount % 20 == 0) {
                List<ItemStack> inside = ModularItem.modules(stack);
                if (BatteryPouchItem.swap(inside, inside) || BatteryPouchItem.swap(inside, around)) {
                    ModularItem.setModules(stack, inside);
                    charge = ModularItem.battery(stack);
                    ArmorItems.play(entity, ArmorItems.NV_SWAP, .5F);
                } else if (ended) {
                    dead(entity);
                }
            }
            if (charge <= 0 && using(stack)) end(stack, entity);
        }
        // off without a battery; while it talks it does not listen, like every walkie-talkie
        boolean listens = charge > 0 && !using(stack);
        Router receiver = SimpleRadioApi.getRouterSided(reference, "RadioReceiver", client);
        if (receiver != null && receiver.isActive() != listens) receiver.setActive(listens);
    }

    // ---------------------------------------------------------------- in the hand and the inventory

    @Override
    public void inventoryTick(ItemStack stack, Level level, Entity entity, int slot, boolean selected) {
        // "selected" only compares numbers, it is also true for the armor slot of the same number
        boolean held = selected && entity instanceof LivingEntity living && living.getMainHandItem() == stack;
        super.inventoryTick(stack, level, entity, slot, held);
        if (held) power(stack, entity, List.of());
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (ModularItem.battery(stack) > 0) return super.use(level, player, hand);
        if (!level.isClientSide) dead(player);
        return InteractionResultHolder.fail(stack);
    }

    /** The battery can end before the hand lets go. */
    @Override
    public void releaseUsing(ItemStack stack, Level level, LivingEntity user, int remainingUseTicks) {
        if (using(stack)) super.releaseUsing(stack, level, user, remainingUseTicks);
    }

    @Override
    public boolean shouldCauseReequipAnimation(ItemStack oldStack, ItemStack newStack, boolean slotChanged) {
        return slotChanged || !ItemStack.isSameItem(oldStack, newStack);
    }

    @Override
    public boolean overrideStackedOnOther(ItemStack host, Slot slot, ClickAction action, Player player) {
        return ModularItem.clickWith(host, slot, action, player);
    }

    @Override
    public boolean overrideOtherStackedOnMe(ItemStack host, ItemStack other, Slot slot, ClickAction action, Player player, SlotAccess access) {
        return ModularItem.clickOn(host, other, slot, action, player, access);
    }

    @Override
    public void onDestroyed(ItemEntity entity) {
        super.onDestroyed(entity);
        ModularItem.spill(entity);
    }

    // ---------------------------------------------------------------- bar and tooltip

    @Override
    public boolean isBarVisible(ItemStack stack) {
        return ModularItem.battery(stack) >= 0;
    }

    @Override
    public int getBarWidth(ItemStack stack) {
        return Mth.ceil(13F * Math.max(0, ModularItem.battery(stack)) / BatteryItem.FULL);
    }

    @Override
    public int getBarColor(ItemStack stack) {
        return BatteryItem.color((float) Math.max(0, ModularItem.battery(stack)) / BatteryItem.FULL);
    }

    private static ItemStack first(ItemStack host, Predicate<ItemStack> which) {
        for (ItemStack module : ModularItem.peek(host)) if (which.test(module)) return module;
        return ItemStack.EMPTY;
    }

    @Override
    public Optional<TooltipComponent> getTooltipImage(ItemStack stack) {
        return ModulesTooltip.of(stack);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> components, TooltipFlag tooltip) {
        super.appendHoverText(stack, context, components, tooltip);
        boolean solo = this instanceof Solo;
        if (solo) components.add(Component.literal("Worn without a helmet").withStyle(ChatFormatting.BLUE));
        components.add(Component.literal(solo ? "Worn: hold " : "On a helmet: hold ").append(Component.keybind("key.simpleradio.use_handheld")).append(" to talk").withStyle(ChatFormatting.GRAY));
    }
}
