package local.cinder;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import io.netty.buffer.ByteBuf;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.SlotAccess;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ClickAction;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemUtils;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.VaultBlock;
import net.minecraft.world.level.block.entity.vault.VaultBlockEntity;
import net.minecraft.world.level.block.entity.vault.VaultState;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.fml.ModLoadingContext;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.TriState;
import net.neoforged.neoforge.event.ModifyDefaultComponentsEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;

import java.util.ArrayList;
import java.util.List;

/**
 * Keyring (its id is still "keytool", so that existing ones survive the rename): holds up to {@link #CAPACITY} Trial Keys and as many Ominous Trial Keys, filled and emptied with right-clicks
 * in the inventory like the {@link WalletItem}. Right-clicking a vault with it uses the matching key from it, right-clicking a
 * shop that takes keys pays with them ({@link ShopQuickBuy}).
 *
 * <p>Taking keys out starts with the kind that was put in last, then alternates while there are both kinds in it.
 */
public class KeytoolItem extends Item {
    /** Per kind. */
    public static final int CAPACITY = 512;

    /** @param ominousNext which kind comes out next, if there are both */
    public record Keys(int trial, int ominous, boolean ominousNext) {
        public static final Keys NONE = new Keys(0, 0, false);
        public static final Codec<Keys> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.INT.optionalFieldOf("trial", 0).forGetter(Keys::trial),
                Codec.INT.optionalFieldOf("ominous", 0).forGetter(Keys::ominous),
                Codec.BOOL.optionalFieldOf("ominous_next", false).forGetter(Keys::ominousNext)).apply(i, Keys::new));
        public static final StreamCodec<ByteBuf, Keys> STREAM_CODEC = StreamCodec.composite(
                ByteBufCodecs.VAR_INT, Keys::trial, ByteBufCodecs.VAR_INT, Keys::ominous, ByteBufCodecs.BOOL, Keys::ominousNext, Keys::new);

        public Keys {
            trial = Math.clamp(trial, 0, CAPACITY);
            ominous = Math.clamp(ominous, 0, CAPACITY);
        }

        public int count(boolean ofOminous) {
            return ofOminous ? ominous : trial;
        }

        private Keys with(boolean ofOminous, int count, boolean next) {
            return ofOminous ? new Keys(trial, count, next) : new Keys(count, ominous, next);
        }
    }

    public KeytoolItem(Properties properties) {
        super(properties);
    }

    public static void register() {
        // last, so that whatever protects the vault can cancel the click first
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, KeytoolItem::onRightClickBlock);
        // the keys' own names in the same colours, everywhere an item name is shown
        ModLoadingContext.get().getActiveContainer().getEventBus().addListener((ModifyDefaultComponentsEvent event) -> {
            event.modify(Items.TRIAL_KEY, builder -> builder.set(DataComponents.ITEM_NAME, name(Items.TRIAL_KEY, TRIAL_COLOR)));
            event.modify(Items.OMINOUS_TRIAL_KEY, builder -> builder.set(DataComponents.ITEM_NAME, name(Items.OMINOUS_TRIAL_KEY, OMINOUS_COLOR)));
        });
    }

    private static Component name(Item key, int color) {
        return Component.translatable(key.getDescriptionId()).withColor(color);
    }

    // ---------------------------------------------------------------- contents

    public static Keys keys(ItemStack tool) {
        return tool.getOrDefault(CinderRegistry.KEYTOOL_KEYS.get(), Keys.NONE);
    }

    private static void set(ItemStack tool, Keys keys) {
        if (keys.trial() == 0 && keys.ominous() == 0) tool.remove(CinderRegistry.KEYTOOL_KEYS.get());
        else tool.set(CinderRegistry.KEYTOOL_KEYS.get(), keys);
    }

    public static Item item(boolean ominous) {
        return ominous ? Items.OMINOUS_TRIAL_KEY : Items.TRIAL_KEY;
    }

    /** Plain keys only: renamed or otherwise special ones would lose their data. */
    private static boolean isKey(ItemStack stack, boolean ominous) {
        return ItemStack.isSameItemSameComponents(stack, new ItemStack(item(ominous)));
    }

    /** Whether a shop price can be paid with keys from here, see {@link ShopQuickBuy}. */
    public static boolean accepts(ItemStack price) {
        return isKey(price, price.is(Items.OMINOUS_TRIAL_KEY));
    }

    /** How many keys of the price's kind are in it. */
    public static int count(ItemStack tool, ItemStack price) {
        return keys(tool).count(price.is(Items.OMINOUS_TRIAL_KEY));
    }

    /** Takes the price out, only call this if there are enough keys. */
    public static void spend(ItemStack tool, ItemStack price) {
        Keys keys = keys(tool);
        boolean ominous = price.is(Items.OMINOUS_TRIAL_KEY);
        set(tool, keys.with(ominous, keys.count(ominous) - price.getCount(), keys.ominousNext()));
    }

    /** How many of these keys still fit. */
    private static int room(ItemStack tool, ItemStack stack) {
        boolean ominous = stack.is(Items.OMINOUS_TRIAL_KEY);
        return isKey(stack, ominous) ? Math.min(stack.getCount(), CAPACITY - keys(tool).count(ominous)) : 0;
    }

    private static void add(ItemStack tool, boolean ominous, int amount) {
        Keys keys = keys(tool);
        if (amount > 0) set(tool, keys.with(ominous, keys.count(ominous) + amount, ominous));
    }

    /** Takes out one full stack of one kind (Stack Size Tweaks decides how much that is), or what is left of it. */
    private static ItemStack removeStack(ItemStack tool) {
        Keys keys = keys(tool);
        boolean ominous = keys.trial() == 0 || keys.ominous() > 0 && keys.ominousNext();
        int amount = Math.min(keys.count(ominous), item(ominous).getDefaultMaxStackSize());
        if (amount == 0) return ItemStack.EMPTY;
        set(tool, keys.with(ominous, keys.count(ominous) - amount, !ominous));
        return new ItemStack(item(ominous), amount);
    }

    // ---------------------------------------------------------------- vaults

    private static void onRightClickBlock(PlayerInteractEvent.RightClickBlock event) {
        ItemStack tool = event.getItemStack();
        if (!(tool.getItem() instanceof KeytoolItem) || event.getUseBlock() == TriState.FALSE) return;
        Player player = event.getEntity();
        // sneaking never reaches the vault with a key in hand either
        if (player.isSpectator() || player.isSecondaryUseActive()) return;
        Level level = event.getLevel();
        BlockPos pos = event.getPos();
        BlockState state = level.getBlockState(pos);
        if (!(state.getBlock() instanceof VaultBlock) || state.getValue(VaultBlock.STATE) != VaultState.ACTIVE) return;

        // the client does not know which key the vault takes, it only swings the arm like with a key
        if (!level.isClientSide()) {
            if (!(level.getBlockEntity(pos) instanceof VaultBlockEntity vault)) return;
            ItemStack wanted = vault.getConfig().keyItem();
            boolean ominous = wanted.is(Items.OMINOUS_TRIAL_KEY);
            if (!isKey(wanted, ominous)) return; // a vault with some other key: nothing the Keytool could hold
            Keys keys = keys(tool);
            int count = keys.count(ominous);
            if (count < wanted.getCount()) {
                player.displayClientMessage(Component.literal(ominous ? "No Ominous Trial Key on your Keyring" : "No Trial Key on your Keyring")
                        .withStyle(ChatFormatting.RED), true);
                return; // the vault makes its own "wrong key" sound
            }
            // the vault does the rest as if the keys were in the hand: it only takes one if this player has not opened it yet
            ItemStack inHand = new ItemStack(item(ominous), count);
            ItemInteractionResult result = state.useItemOn(inHand, level, player, event.getHand(), event.getHitVec());
            if (inHand.getCount() != count) set(tool, keys.with(ominous, inHand.getCount(), keys.ominousNext()));
            if (!result.consumesAction()) return;
        }
        event.setCanceled(true);
        event.setCancellationResult(InteractionResult.SUCCESS);
    }

    // ---------------------------------------------------------------- inventory clicks, same as the vanilla bundle

    @Override
    public boolean overrideStackedOnOther(ItemStack tool, Slot slot, ClickAction action, Player player) {
        if (tool.getCount() != 1 || action != ClickAction.SECONDARY) return false;
        ItemStack other = slot.getItem();
        if (other.isEmpty()) {
            Keys before = keys(tool);
            ItemStack removed = removeStack(tool);
            if (!removed.isEmpty()) {
                boolean ominous = removed.is(Items.OMINOUS_TRIAL_KEY);
                int amount = removed.getCount();
                int rest = slot.safeInsert(removed).getCount();
                if (rest == amount) { // the slot takes no keys
                    set(tool, before);
                } else {
                    add(tool, ominous, rest);
                    sound(player, SoundEvents.BUNDLE_REMOVE_ONE);
                }
            }
        } else {
            int room = room(tool, other);
            if (room > 0) {
                boolean ominous = other.is(Items.OMINOUS_TRIAL_KEY);
                ItemStack taken = slot.safeTake(other.getCount(), room, player);
                if (!taken.isEmpty()) {
                    add(tool, ominous, taken.getCount());
                    sound(player, SoundEvents.BUNDLE_INSERT);
                }
            }
        }
        return true;
    }

    @Override
    public boolean overrideOtherStackedOnMe(ItemStack tool, ItemStack other, Slot slot, ClickAction action, Player player,
                                            SlotAccess access) {
        if (tool.getCount() != 1 || action != ClickAction.SECONDARY || !slot.allowModification(player)) return false;
        if (other.isEmpty()) {
            ItemStack removed = removeStack(tool);
            if (!removed.isEmpty()) {
                sound(player, SoundEvents.BUNDLE_REMOVE_ONE);
                access.set(removed);
            }
        } else {
            int room = room(tool, other);
            if (room > 0) {
                add(tool, other.is(Items.OMINOUS_TRIAL_KEY), room);
                other.shrink(room);
                sound(player, SoundEvents.BUNDLE_INSERT);
            }
        }
        return true;
    }

    private static void sound(Player player, SoundEvent sound) {
        player.playSound(sound, 0.8F, 0.8F + player.level().getRandom().nextFloat() * 0.4F);
    }

    /** No hand bob when only the contents change. */
    @Override
    public boolean shouldCauseReequipAnimation(ItemStack oldStack, ItemStack newStack, boolean slotChanged) {
        return slotChanged || !ItemStack.isSameItem(oldStack, newStack);
    }

    // ---------------------------------------------------------------- display (the counts on the icon are in KeytoolClient)

    @Override
    public void appendHoverText(ItemStack tool, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        Keys keys = keys(tool);
        tooltip.add(Component.literal(keys.trial() + "/" + CAPACITY + " Trial Keys").withColor(TRIAL_COLOR));
        tooltip.add(Component.literal(keys.ominous() + "/" + CAPACITY + " Ominous Trial Keys").withColor(OMINOUS_COLOR));
        tooltip.add(Component.literal("Right-click a vault to use a key").withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.literal("Right-click a shop to pay with keys").withStyle(ChatFormatting.GRAY));
    }

    /** Copper and oxidized copper, as in the two vanilla key textures. */
    public static final int TRIAL_COLOR = 0xD67B5B, OMINOUS_COLOR = 0x69C09C;

    @Override
    public void onDestroyed(ItemEntity entity) {
        ItemStack tool = entity.getItem();
        List<ItemStack> keys = new ArrayList<>();
        for (ItemStack stack = removeStack(tool); !stack.isEmpty(); stack = removeStack(tool)) keys.add(stack);
        if (!keys.isEmpty()) ItemUtils.onContainerDestroyed(entity, keys);
    }
}
