package local.cinder;

import local.cinder.mixin.MobDropChanceAccessor;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.TagKey;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.raid.Raider;
import net.minecraft.world.item.BannerItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.EnchantmentEffectComponents;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.level.storage.loot.parameters.LootContextParamSets;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.living.LivingDropsEvent;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;

/**
 * Fuer bestimmte Mobs (Illager, Hexe, ...) droppt NUR deren eigene Loot Table (unsere aus dem
 * Datapack cinder_illager_loot): keine Ausruestungs-Drops, keine Global Loot Modifier, keine
 * Extra-Drops anderer Mods. Ausnahme: Items, die der Mob vom Boden aufgehoben hat (Drop-Chance &gt; 1),
 * ausser dem Captain-Banner von Raidern. XP bleibt unveraendert.
 */
public final class LootTableOnlyDrops {
    public static final TagKey<EntityType<?>> LOOT_TABLE_ONLY =
            TagKey.create(Registries.ENTITY_TYPE, ResourceLocation.fromNamespaceAndPath(Cinder.MOD_ID, "loot_table_only"));

    private static final Set<ResourceLocation> TYPES = Set.of(
            ResourceLocation.parse("minecraft:pillager"),
            ResourceLocation.parse("minecraft:vindicator"),
            ResourceLocation.parse("minecraft:evoker"),
            ResourceLocation.parse("minecraft:vex"),
            ResourceLocation.parse("minecraft:ravager"),
            ResourceLocation.parse("minecraft:witch"),
            ResourceLocation.parse("takesapillage:archer"),
            ResourceLocation.parse("takesapillage:skirmisher"),
            ResourceLocation.parse("takesapillage:legioner"),
            ResourceLocation.parse("irons_artifice:illificer"),
            ResourceLocation.parse("qs_arms_addon:red_illificer"));

    /** Vom Boden aufgehobene Items, gemerkt beim Tod (vor dem Vanilla-Drop, der die Slots leert). */
    private static final Map<LivingEntity, List<ItemStack>> PICKED_UP = new WeakHashMap<>();

    private LootTableOnlyDrops() {}

    public static void register() {
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, LootTableOnlyDrops::onDeath);
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, LootTableOnlyDrops::onDrops);
    }

    public static boolean isAffected(LivingEntity entity) {
        EntityType<?> type = entity.getType();
        return TYPES.contains(BuiltInRegistries.ENTITY_TYPE.getKey(type)) || type.is(LOOT_TABLE_ONLY);
    }

    private static void onDeath(LivingDeathEvent event) {
        LivingEntity entity = event.getEntity();
        if (event.isCanceled() || entity.level().isClientSide() || !isAffected(entity)) return;
        if (!(entity instanceof Mob mob)) return;
        List<ItemStack> kept = new ArrayList<>();
        for (EquipmentSlot slot : EquipmentSlot.values()) {
            ItemStack stack = mob.getItemBySlot(slot);
            if (stack.isEmpty()) continue;
            float chance = ((MobDropChanceAccessor) mob).cinder$getEquipmentDropChance(slot);
            if (chance <= 1.0F) continue;
            if (EnchantmentHelper.has(stack, EnchantmentEffectComponents.PREVENT_EQUIPMENT_DROP)) continue;
            // Captain-/Raid-Banner zaehlt nicht als aufgehobenes Item
            if (mob instanceof Raider && slot == EquipmentSlot.HEAD && stack.getItem() instanceof BannerItem) continue;
            kept.add(stack.copy());
        }
        PICKED_UP.put(entity, kept);
    }

    private static void onDrops(LivingDropsEvent event) {
        LivingEntity entity = event.getEntity();
        if (!(entity.level() instanceof ServerLevel level) || !isAffected(entity)) return;
        List<ItemStack> kept = PICKED_UP.remove(entity);

        event.getDrops().clear();
        if (kept != null) {
            for (ItemStack stack : kept) addDrop(event, level, entity, stack);
        }

        DamageSource source = event.getSource();
        ResourceKey<LootTable> key = entity.getLootTable();
        LootTable table = level.getServer().reloadableRegistries().getLootTable(key);
        if (table == LootTable.EMPTY) return;

        LootParams.Builder builder = new LootParams.Builder(level)
                .withParameter(LootContextParams.THIS_ENTITY, entity)
                .withParameter(LootContextParams.ORIGIN, entity.position())
                .withParameter(LootContextParams.DAMAGE_SOURCE, source)
                .withOptionalParameter(LootContextParams.ATTACKING_ENTITY, source.getEntity())
                .withOptionalParameter(LootContextParams.DIRECT_ATTACKING_ENTITY, source.getDirectEntity());
        Player player = null;
        if (source.getEntity() instanceof Player p) {
            player = p;
        } else if (event.isRecentlyHit() && entity.getKillCredit() instanceof Player p) {
            player = p;
        }
        if (player != null) {
            builder = builder.withParameter(LootContextParams.LAST_DAMAGE_PLAYER, player).withLuck(player.getLuck());
        }
        LootParams params = builder.create(LootContextParamSets.ENTITY);
        // Raw = ohne Global Loot Modifier
        table.getRandomItemsRaw(params, stack -> {
            // wie Vanilla createStackSplitter: zu grosse Stacks aufteilen
            while (stack.getCount() > stack.getMaxStackSize()) {
                addDrop(event, level, entity, stack.split(stack.getMaxStackSize()));
            }
            if (!stack.isEmpty()) addDrop(event, level, entity, stack);
        });
    }

    private static void addDrop(LivingDropsEvent event, ServerLevel level, LivingEntity entity, ItemStack stack) {
        if (stack.isEmpty()) return;
        if (entity instanceof TallboyCarrierEntity) { entity.captureDrops(event.getDrops()); entity.spawnAtLocation(stack, 0); entity.captureDrops(null); return; } // his crate falls from the chains
        ItemEntity item = new ItemEntity(level, entity.getX(), entity.getY(), entity.getZ(), stack);
        item.setDefaultPickUpDelay();
        event.getDrops().add(item);
    }
}
