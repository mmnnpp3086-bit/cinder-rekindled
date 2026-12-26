package local.cinder;

import com.github.wolfiewaffle.config.BaseConfig;
import com.github.wolfiewaffle.datamap.WeightValue;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.BundleContents;
import net.minecraft.world.item.component.ItemContainerContents;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.ItemTooltipEvent;
import net.neoforged.neoforge.registries.datamaps.DataMapType;
import net.neoforged.neoforge.registries.datamaps.RegisterDataMapTypesEvent;

import java.util.Locale;

/**
 * Inventory Weight only knows the weight of an item itself, so whatever is inside a container weighs nothing there. This
 * adds the contents, minus the container's Weight Reduction.
 *
 * <p>The reduction is a data map: data/cinder/data_maps/item/container_weight.json, 0 = contents weigh the full amount,
 * 1 = nothing. Containers that are not listed keep the old behaviour. The container's own weight is Inventory Weight's
 * data map (data/inventory_weight/data_maps/item/weight.json). The mixin InventoryWeightMixin feeds the result in.
 */
public final class ContainerWeight {
    public static final String WEIGHT_MOD_ID = "inventory_weight";

    public record Reduction(float reduction) {
        static final Codec<Reduction> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.floatRange(0, 1).fieldOf("reduction").forGetter(Reduction::reduction)).apply(i, Reduction::new));
    }

    public static final DataMapType<Item, Reduction> REDUCTION = DataMapType.builder(
                    ResourceLocation.fromNamespaceAndPath(Cinder.MOD_ID, "container_weight"), Registries.ITEM, Reduction.CODEC)
            .synced(Reduction.CODEC, false).build();

    private static final boolean ARTIFICE = ModList.get().isLoaded("irons_artifice");
    /** Containers inside containers: nobody nests this deep, it only stops broken data from recursing forever. */
    private static final int MAX_DEPTH = 8;

    private ContainerWeight() {}

    /** Only call this when Inventory Weight is installed, like everything else in this class. */
    public static void register(IEventBus modBus) {
        modBus.addListener((RegisterDataMapTypesEvent event) -> event.register(REDUCTION));
        // after Inventory Weight's own "Weight ..." line
        NeoForge.EVENT_BUS.addListener(EventPriority.LOW, ContainerWeight::onTooltip);
    }

    /** What the contents of one such container add to its weight. */
    public static float contents(ItemStack container) {
        return contents(container, 0);
    }

    private static float contents(ItemStack container, int depth) {
        if (container.isEmpty() || depth >= MAX_DEPTH) return 0;
        Reduction data = container.getItemHolder().getData(REDUCTION);
        if (data == null || data.reduction() >= 1) return 0;

        float weight = 0;
        if (container.getItem() instanceof WalletItem) {
            weight += WalletItem.count(container) * own(new ItemStack(Items.EMERALD));
        }
        BundleContents bundle = container.get(DataComponents.BUNDLE_CONTENTS);
        if (bundle != null) weight += sum(bundle.items(), depth);
        ItemContainerContents box = container.get(DataComponents.CONTAINER);
        if (box != null) weight += sum(box.nonEmptyItems(), depth);
        if (ARTIFICE) weight += sum(ArtificeContents.bullets(container), depth);
        return weight * (1 - data.reduction());
    }

    private static float sum(Iterable<ItemStack> stacks, int depth) {
        float weight = 0;
        for (ItemStack stack : stacks) weight += (own(stack) + contents(stack, depth + 1)) * stack.getCount();
        return weight;
    }

    /** Weight of a single item without its contents, as Inventory Weight sees it. */
    private static float own(ItemStack stack) {
        WeightValue value = stack.getItemHolder().getData(WeightValue.EXAMPLE_DATA);
        return value != null ? value.weight() : BaseConfig.defWeight.get().floatValue();
    }

    private static void onTooltip(ItemTooltipEvent event) {
        ItemStack stack = event.getItemStack();
        Reduction data = stack.getItemHolder().getData(REDUCTION);
        if (data == null || BaseConfig.onlyArmor.get()) return;
        float contents = contents(stack);
        if (contents > 0) {
            event.getToolTip().add(Component.literal(String.format(Locale.ROOT, "Contents Weight %.1f", contents))
                    .withStyle(ChatFormatting.GOLD));
        }
        event.getToolTip().add(Component.literal(Math.round(data.reduction() * 100) + "% Weight Reduction")
                .withStyle(ChatFormatting.BLUE));
    }
}
