package local.cinder;

import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

/**
 * Altes Custom-Item "Rag" (Papier mit Slimefun-Daten PublicBukkitValues."slimefun:slimefun_item" = "RAG",
 * stammt aus der Mosslorn-Map) wird zu normalen No-Man's-Land-Bandagen, sobald es im Inventar liegt
 * oder im GUI angeklickt wird (Cursor-Stack). Gleiche Anzahl.
 */
public final class RagToBandage {
    private static final ResourceLocation BANDAGE = ResourceLocation.fromNamespaceAndPath("nomansland", "bandage");

    private RagToBandage() {}

    public static void register() {
        NeoForge.EVENT_BUS.addListener(RagToBandage::onPlayerTick);
    }

    private static void onPlayerTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        if (player.tickCount % 5 != 0) return;
        Item bandage = BuiltInRegistries.ITEM.get(BANDAGE);
        if (bandage == Items.AIR) return;

        Inventory inv = player.getInventory();
        for (int slot = 0; slot < inv.getContainerSize(); slot++) {
            ItemStack stack = inv.getItem(slot);
            if (isRag(stack)) inv.setItem(slot, new ItemStack(bandage, stack.getCount()));
        }
        ItemStack carried = player.containerMenu.getCarried();
        if (isRag(carried)) {
            player.containerMenu.setCarried(new ItemStack(bandage, carried.getCount()));
            player.containerMenu.broadcastChanges();
        }
    }

    public static boolean isRag(ItemStack stack) {
        if (stack.isEmpty() || !stack.is(Items.PAPER)) return false;
        CustomData data = stack.get(DataComponents.CUSTOM_DATA);
        if (data != null) {
            CompoundTag tag = data.copyTag();
            if ("RAG".equals(tag.getCompound("PublicBukkitValues").getString("slimefun:slimefun_item"))) return true;
        }
        Component name = stack.get(DataComponents.CUSTOM_NAME);
        return name != null && "Rag".equals(name.getString().trim());
    }
}
