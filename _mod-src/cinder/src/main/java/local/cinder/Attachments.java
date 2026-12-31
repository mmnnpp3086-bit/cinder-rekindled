package local.cinder;

import net.minecraft.advancements.CriteriaTriggers;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.stats.Stats;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityEvent;
import net.minecraft.world.entity.EquipmentSlotGroup;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemAttributeModifiers;
import net.minecraft.world.level.gameevent.GameEvent;
import net.neoforged.neoforge.common.CommonHooks;
import net.neoforged.neoforge.common.EffectCures;

import java.util.List;

/** What the attachments of a worn {@link BeltItem} or {@link ChestRigItem} do for him. */
public final class Attachments {
    /** how much faster he moves with each Rabbit's Foot, the vanilla item */
    static final double FOOT = .05;
    /** from Iron's Artifice */
    private static final ResourceLocation RELOAD_SPEED = ResourceLocation.fromNamespaceAndPath("irons_artifice", "reload_speed_multiplier");

    private Attachments() {
    }

    static ResourceLocation reloadId(EquipmentSlotGroup slot) {
        return ArmorItems.id(slot == EquipmentSlotGroup.CHEST ? "carrier_pouches" : "belt_pouches");
    }

    static ResourceLocation moveId(EquipmentSlotGroup slot) {
        return ArmorItems.id(slot == EquipmentSlotGroup.CHEST ? "carrier_foot" : "belt_foot");
    }

    static ResourceLocation mineId(EquipmentSlotGroup slot) {
        return ArmorItems.id(slot == EquipmentSlotGroup.CHEST ? "carrier_crowbar" : "belt_crowbar");
    }

    /** One modifier for all of a kind on the same host, since equal ids replace each other. */
    static ItemAttributeModifiers attributes(ItemStack host, EquipmentSlotGroup slot, ItemAttributeModifiers without) {
        double reload = 0, move = 0, mine = 0;
        for (ItemStack module : ModularItem.peek(host)) {
            if (module.is(ArmorItems.CARRIER_POUCHES.get())) reload += ChestRigItem.FASTER;
            else if (module.getItem() instanceof MagPouchItem) reload += MagPouchItem.FASTER;
            else if (module.is(Items.RABBIT_FOOT)) move += FOOT;
            else if (module.getItem() instanceof CrowbarItem) mine += CrowbarItem.FASTER;
        }
        ItemAttributeModifiers all = without;
        var speed = BuiltInRegistries.ATTRIBUTE.getHolder(RELOAD_SPEED);
        if (reload > 0 && speed.isPresent()) all = all.withModifierAdded(speed.get(), modifier(reloadId(slot), reload), slot);
        if (move > 0) all = all.withModifierAdded(Attributes.MOVEMENT_SPEED, modifier(moveId(slot), move), slot);
        if (mine > 0) all = all.withModifierAdded(Attributes.BLOCK_BREAK_SPEED, modifier(mineId(slot), mine), slot);
        return all;
    }

    /** Uses up an attached Totem of Undying, with everything that one in the hand does when he dies. */
    public static boolean useTotem(LivingEntity entity, DamageSource source) {
        if (entity.level().isClientSide() || source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) return false;
        for (ItemStack host : List.of(ChestRigItem.on(entity), BeltItem.worn(entity))) {
            List<ItemStack> modules = ModularItem.modules(host);
            for (int i = 0; i < modules.size(); i++) {
                ItemStack totem = modules.get(i);
                // the event knows hands only, this counts as the other hand
                if (!totem.is(Items.TOTEM_OF_UNDYING) || !CommonHooks.onLivingUseTotem(entity, source, totem, InteractionHand.OFF_HAND)) continue;
                modules.remove(i);
                ModularItem.setModules(host, modules);
                if (entity instanceof ServerPlayer player) {
                    player.awardStat(Stats.ITEM_USED.get(Items.TOTEM_OF_UNDYING), 1);
                    CriteriaTriggers.USED_TOTEM.trigger(player, totem);
                    player.gameEvent(GameEvent.ITEM_INTERACT_FINISH);
                }
                entity.setHealth(1);
                entity.removeEffectsCuredBy(EffectCures.PROTECTED_BY_TOTEM);
                entity.addEffect(new MobEffectInstance(MobEffects.REGENERATION, 900, 1));
                entity.addEffect(new MobEffectInstance(MobEffects.ABSORPTION, 100, 1));
                entity.addEffect(new MobEffectInstance(MobEffects.FIRE_RESISTANCE, 800, 0));
                entity.level().broadcastEntityEvent(entity, EntityEvent.TALISMAN_ACTIVATE);
                return true;
            }
        }
        return false;
    }

    private static AttributeModifier modifier(ResourceLocation id, double faster) {
        return new AttributeModifier(id, faster, AttributeModifier.Operation.ADD_MULTIPLIED_BASE);
    }
}
