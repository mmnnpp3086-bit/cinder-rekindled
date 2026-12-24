package local.cinder.client;

import com.farcr.nomansland.client.extensions.BandageClientItemExtensions;
import local.cinder.Cinder;
import local.cinder.CinderRegistry;
import local.cinder.MedkitItem;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipComponent;
import net.minecraft.client.renderer.item.ItemProperties;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import net.neoforged.neoforge.client.event.RegisterClientTooltipComponentFactoriesEvent;
import net.neoforged.neoforge.client.event.RegisterColorHandlersEvent;
import net.neoforged.neoforge.client.event.RegisterItemDecorationsEvent;
import net.neoforged.neoforge.client.extensions.common.RegisterClientExtensionsEvent;

import java.util.List;

/**
 * Client side of the Medkit: No Man's Land's first-person wrap animation, and while bandaging the hand holds the bandage
 * that is being applied instead of the bag (model overrides in models/item/medkit.json). Only loaded with No Man's Land.
 */
public final class MedkitClient {
    private MedkitClient() {}

    public static void init(IEventBus modBus) {
        modBus.addListener((RegisterItemDecorationsEvent e) -> e.register(CinderRegistry.MEDKIT.get(), MedkitClient::renderCount));
        modBus.addListener((RegisterClientTooltipComponentFactoriesEvent e) ->
                e.register(MedkitItem.Tooltip.class, ContentsTooltip::new));
        modBus.addListener((RegisterClientExtensionsEvent e) ->
                e.registerItem(new BandageClientItemExtensions(), CinderRegistry.MEDKIT.get()));
        // the bandage_with_potion model tints its second layer
        modBus.addListener((RegisterColorHandlersEvent.Item e) -> e.register((stack, layer) -> {
            var potion = MedkitItem.next(stack).get(DataComponents.POTION_CONTENTS);
            return layer == 1 && potion != null ? 0xFF000000 | potion.getColor() : -1;
        }, CinderRegistry.MEDKIT.get()));
        modBus.addListener((FMLClientSetupEvent e) -> e.enqueueWork(() -> ItemProperties.register(CinderRegistry.MEDKIT.get(),
                ResourceLocation.fromNamespaceAndPath(Cinder.MOD_ID, "bandaging"),
                (stack, level, entity, seed) -> bandaging(stack, entity))));
    }

    /** Number of bandages on the icon, drawn like the count of a normal stack (so Stack Size Tweaks' font applies). */
    private static boolean renderCount(GuiGraphics graphics, Font font, ItemStack kit, int x, int y) {
        int count = MedkitItem.count(kit);
        if (count > 0) {
            graphics.renderItemDecorations(font, MedkitItem.next(kit).copyWithCount(count), x, y, count == 1 ? "1" : null);
        }
        return false;
    }

    /** One row: every kind of bandage in the kit with its total count, the one used next first. */
    private record ContentsTooltip(List<ItemStack> kinds) implements ClientTooltipComponent {
        private static final int SLOT = 20;

        ContentsTooltip(MedkitItem.Tooltip tooltip) {
            this(tooltip.kinds());
        }

        @Override
        public int getHeight() {
            return SLOT;
        }

        @Override
        public int getWidth(Font font) {
            return kinds.size() * SLOT;
        }

        @Override
        public void renderImage(Font font, int x, int y, GuiGraphics graphics) {
            for (int i = 0; i < kinds.size(); i++) {
                ItemStack stack = kinds.get(i);
                graphics.renderItem(stack, x + i * SLOT, y);
                graphics.renderItemDecorations(font, stack, x + i * SLOT, y, stack.getCount() == 1 ? "1" : null);
            }
        }
    }

    /** 0 = show the bag, otherwise which bandage model to show (thresholds in models/item/medkit.json). */
    private static float bandaging(ItemStack stack, LivingEntity entity) {
        if (entity == null || !entity.isUsingItem() || entity.getUseItem() != stack) return 0.0f;
        ItemStack bandage = MedkitItem.next(stack);
        if (bandage.isEmpty()) return 0.0f;
        return switch (BuiltInRegistries.ITEM.getKey(bandage.getItem()).getPath()) {
            case "antidote_bandage" -> 0.5f;
            case "medicinal_bandage" -> 0.75f;
            case "warding_bandage" -> 1.0f;
            default -> bandage.has(DataComponents.POTION_CONTENTS) ? 0.25f : 0.125f;
        };
    }
}
