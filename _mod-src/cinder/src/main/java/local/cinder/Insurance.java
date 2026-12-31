package local.cinder;

import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.ItemEnchantments;
import net.minecraft.world.level.GameRules;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;

/**
 * Verzauberung cinder:insurance (Datapack: data/cinder/enchantment/insurance.json).
 * Items mit Insurance droppen beim Tod nicht, sondern bleiben im Inventar (gleicher Slot, inkl. Ruestung/Offhand).
 * Eine Item Crate bleibt leer zurueck, ihr Inhalt droppt am Todesort.
 * Curios- und Accessories-Slots werden ueber deren Drop-Regeln behandelt.
 * Anwendbar auf alle nicht stapelbaren Items (max stack size 1), siehe EnchantmentMixin.
 */
public final class Insurance {
    public static final ResourceKey<Enchantment> KEY =
            ResourceKey.create(Registries.ENCHANTMENT, ResourceLocation.fromNamespaceAndPath(Cinder.MOD_ID, "insurance"));
    /** Leerer Platzhalter-Tag als supported_items; der Mixin ersetzt ihn durch "max stack size 1". */
    public static final TagKey<Item> SUPPORTED_TAG =
            TagKey.create(Registries.ITEM, ResourceLocation.fromNamespaceAndPath(Cinder.MOD_ID, "enchantable/insurance"));

    private static final String DATA_KEY = "cinder_insured_items";

    private Insurance() {}

    public static void register() {
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, Insurance::onDeath);
        NeoForge.EVENT_BUS.addListener(Insurance::onClone);
        if (ModList.get().isLoaded("curios")) InsuranceCurios.register();
        if (ModList.get().isLoaded("accessories")) InsuranceAccessories.register();
    }

    public static boolean isInsured(ItemStack stack) {
        // Sonst kaeme eine verfluchte Kiste durch Sterben ohne Laufen ueber die Map.
        if (stack.isEmpty() || TeleportationCurse.isCursed(stack)) return false;
        // Team-Waystones (Items) sind immer versichert.
        if (stack.getItem() instanceof net.minecraft.world.item.BlockItem blockItem
                && blockItem.getBlock() instanceof TeamWaystoneBlock) return true;
        ItemEnchantments enchants = stack.getEnchantments();
        for (Holder<Enchantment> holder : enchants.keySet()) {
            if (holder.is(KEY)) return true;
        }
        return false;
    }

    /** Vor dem Drop: versicherte Items aus dem Inventar nehmen und im (persistierten) Spielerdaten-Tag merken. */
    private static void onDeath(LivingDeathEvent event) {
        if (event.isCanceled()) return;
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        if (player.level().getGameRules().getBoolean(GameRules.RULE_KEEPINVENTORY) || player.isSpectator()) return;

        Inventory inv = player.getInventory();
        ListTag list = new ListTag();
        for (int slot = 0; slot < inv.getContainerSize(); slot++) {
            ItemStack stack = inv.getItem(slot);
            if (!isInsured(stack)) continue;
            if (stack.getItem() instanceof ItemCrateItem) {
                for (ItemStack content : ItemCrateItem.removeAll(stack)) player.drop(content, true, false);
            }
            CompoundTag entry = new CompoundTag();
            entry.putInt("Slot", slot);
            entry.put("Item", stack.save(player.registryAccess()));
            list.add(entry);
            inv.setItem(slot, ItemStack.EMPTY);
        }
        if (list.isEmpty()) return;
        // PlayerPersisted wird von NeoForge beim Respawn mitkopiert und mit der Spielerdatei gespeichert,
        // also auch bei Relog/Server-Neustart auf dem Todesbildschirm sicher.
        CompoundTag persisted = persisted(player);
        ListTag existing = persisted.getList(DATA_KEY, Tag.TAG_COMPOUND);
        existing.addAll(list);
        persisted.put(DATA_KEY, existing);
    }

    private static void onClone(PlayerEvent.Clone event) {
        if (!event.isWasDeath()) return;
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        Player original = event.getOriginal();
        CompoundTag origPersisted = persisted(original);
        CompoundTag newPersisted = persisted(player);
        ListTag list = origPersisted.getList(DATA_KEY, Tag.TAG_COMPOUND);
        if (list.isEmpty()) list = newPersisted.getList(DATA_KEY, Tag.TAG_COMPOUND);
        origPersisted.remove(DATA_KEY);
        newPersisted.remove(DATA_KEY);
        if (list.isEmpty()) return;

        Inventory inv = player.getInventory();
        for (int i = 0; i < list.size(); i++) {
            CompoundTag entry = list.getCompound(i);
            ItemStack stack = ItemStack.parseOptional(player.registryAccess(), entry.getCompound("Item"));
            if (stack.isEmpty()) continue;
            int slot = entry.getInt("Slot");
            if (slot >= 0 && slot < inv.getContainerSize() && inv.getItem(slot).isEmpty()) {
                inv.setItem(slot, stack);
            } else if (!inv.add(stack)) {
                player.drop(stack, false);
            }
        }
    }

    private static CompoundTag persisted(Player player) {
        CompoundTag data = player.getPersistentData();
        if (!data.contains(Player.PERSISTED_NBT_TAG, Tag.TAG_COMPOUND)) {
            data.put(Player.PERSISTED_NBT_TAG, new CompoundTag());
        }
        return data.getCompound(Player.PERSISTED_NBT_TAG);
    }
}
