package local.cinder;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.TagKey;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.Container;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.level.BlockDropsEvent;

/**
 * Global: abgebaute Bloecke droppen nichts, ausser Bloecke die Items speichern.
 * Ausnahmen:
 *  - Block-Tag minecraft:shulker_boxes
 *  - Block-Tag cinder:keeps_drops (per Datapack/KubeJS erweiterbar)
 *  - alle Bloecke aus KEEP_NAMESPACES (regen_nodes)
 *  - Blaetter, wenn sie mit einer Schere abgebaut werden (ohne Schere weiterhin nichts)
 *  - Bloecke deren Block-Entity Items haelt (Container oder Item-Handler, z.B. Kisten, Faesser, Ofen, Mod-Lager)
 * Gesperrt per Tag cinder:never_drops (hat Vorrang vor der Container-Regel, nicht vor dem Shulker-/keeps_drops-Tag).
 * Inhalte von Containern droppen weiterhin wie in Vanilla.
 */
public final class NoBlockDrops {
    public static final TagKey<Block> KEEPS_DROPS =
            TagKey.create(Registries.BLOCK, ResourceLocation.fromNamespaceAndPath(Cinder.MOD_ID, "keeps_drops"));
    public static final TagKey<Block> NEVER_DROPS =
            TagKey.create(Registries.BLOCK, ResourceLocation.fromNamespaceAndPath(Cinder.MOD_ID, "never_drops"));

    /** Alle Bloecke dieser Mods droppen normal (z.B. regen_nodes-Erze). */
    private static final java.util.Set<String> KEEP_NAMESPACES = java.util.Set.of("regen_nodes");

    private NoBlockDrops() {}

    public static void register() {
        NeoForge.EVENT_BUS.addListener(NoBlockDrops::onBlockDrops);
    }

    private static void onBlockDrops(BlockDropsEvent event) {
        if (keepsDrops(event)) return;
        event.getDrops().clear();
        addReplacementDrops(event);
    }

    /** Feste Ersatz-Drops: Spinnennetz 1-3 Faden, Hoehlenranken 1 Stock. */
    private static void addReplacementDrops(BlockDropsEvent event) {
        BlockState state = event.getState();
        ItemStack stack = ItemStack.EMPTY;
        if (state.is(Blocks.COBWEB)) {
            stack = new ItemStack(Items.STRING, 1 + event.getLevel().random.nextInt(3));
        } else if (state.is(Blocks.CAVE_VINES) || state.is(Blocks.CAVE_VINES_PLANT)) {
            stack = new ItemStack(Items.STICK);
        }
        if (stack.isEmpty()) return;
        BlockPos pos = event.getPos();
        var level = event.getLevel();
        double x = pos.getX() + 0.5 + Mth.nextDouble(level.random, -0.25, 0.25);
        double y = pos.getY() + 0.5 + Mth.nextDouble(level.random, -0.25, 0.25) - EntityType.ITEM.getHeight() / 2.0;
        double z = pos.getZ() + 0.5 + Mth.nextDouble(level.random, -0.25, 0.25);
        ItemEntity item = new ItemEntity(level, x, y, z, stack);
        item.setDefaultPickUpDelay();
        event.getDrops().add(item);
    }

    /** Alle Blaetter inkl. Mods: Tag minecraft:leaves oder von LeavesBlock abgeleitet. */
    private static boolean isLeaves(BlockState state) {
        return state.is(BlockTags.LEAVES) || state.getBlock() instanceof net.minecraft.world.level.block.LeavesBlock;
    }

    private static boolean isShears(ItemStack tool) {
        return tool.canPerformAction(net.neoforged.neoforge.common.ItemAbilities.SHEARS_DIG)
                || tool.is(net.neoforged.neoforge.common.Tags.Items.TOOLS_SHEAR);
    }

    private static boolean keepsDrops(BlockDropsEvent event) {
        BlockState state = event.getState();
        if (state.is(BlockTags.SHULKER_BOXES) || state.is(KEEPS_DROPS)) return true;
        if (isLeaves(state) && isShears(event.getTool())) return true;
        if (KEEP_NAMESPACES.contains(BuiltInRegistries.BLOCK.getKey(state.getBlock()).getNamespace())) return true;
        BlockEntity be = event.getBlockEntity();
        // Team-/Feind-Banner droppen immer (vor never_drops)
        if (be instanceof net.minecraft.world.level.block.entity.BannerBlockEntity banner
                && TeamBanners.isTeamOrEnemyName(banner.components().get(net.minecraft.core.component.DataComponents.ITEM_NAME))) {
            return true;
        }
        if (state.is(NEVER_DROPS)) return false;
        if (be == null) return false;
        if (be instanceof Container) return true;
        try {
            return Capabilities.ItemHandler.BLOCK.getCapability(event.getLevel(), event.getPos(), state, be, null) != null;
        } catch (RuntimeException e) {
            return false;
        }
    }
}
