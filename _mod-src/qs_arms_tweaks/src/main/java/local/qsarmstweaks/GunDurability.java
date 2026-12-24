package local.qsarmstweaks;

import io.redspace.irons_artifice.api.GunShootEvent;
import io.redspace.irons_artifice.item.GunItem;
import io.redspace.irons_artifice.item.ReloadState;
import io.redspace.irons_artifice.modifier.GunModifier;
import io.redspace.irons_artifice.modifier.ModifierItem;
import io.redspace.irons_artifice.modifier.modifiers.AntigravityModifier;
import io.redspace.irons_artifice.modifier.modifiers.BlackpowderChargeModifier;
import io.redspace.irons_artifice.modifier.modifiers.ChainLightningModifier;
import io.redspace.irons_artifice.modifier.modifiers.FrozenJacketModifier;
import io.redspace.irons_artifice.modifier.modifiers.HairTriggerModifier;
import io.redspace.irons_artifice.modifier.modifiers.IncendiaryTipModifier;
import io.redspace.irons_artifice.modifier.modifiers.ScattershotModifier;
import io.redspace.irons_artifice.modifier.modifiers.SingularityChargeModifier;
import io.redspace.irons_artifice.modifier.modifiers.OverchargedPowderModifier;
import io.redspace.irons_artifice.modifier.modifiers.SuppressorAttachmentModifier;
import java.util.Map;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.event.ModifyDefaultComponentsEvent;

/**
 * Guns get real durability (max_damage component): -1 per shot, break like a tool at 0.
 * The vanilla bar at the bottom of the slot then shows durability; the ammo bar moves to the top
 * (client: GunAmmoDecorator).
 */
public final class GunDurability {
    private GunDurability() {
    }

    /** Item id -> max durability (shots). */
    public static final Map<String, Integer> MAX_DURABILITY = Map.of(
            "irons_artifice:flintlock", 70,
            "irons_artifice:musket", 100,
            "irons_artifice:blunderbuss", 200,
            "irons_artifice:blackpowder_revolver", 300,
            "irons_artifice:six_shooter", 500,
            "irons_artifice:arquebus", 400,
            "irons_artifice:clockwork_rifle", 500,
            "epiaa:bolt_action_rifle", 600,
            "epiaa:sawn_off", 300);

    /** Mod bus: give the listed guns max_damage + damage 0 as default components (also applies to existing stacks). */
    public static void onModifyDefaultComponents(ModifyDefaultComponentsEvent event) {
        MAX_DURABILITY.forEach((id, max) -> {
            ResourceLocation rl = ResourceLocation.parse(id);
            if (BuiltInRegistries.ITEM.containsKey(rl)) {
                Item item = BuiltInRegistries.ITEM.get(rl);
                event.modify(item, b -> b.set(DataComponents.MAX_DAMAGE, max).set(DataComponents.DAMAGE, 0));
            }
        });
    }

    /** True for guns that got durability, i.e. whose bottom bar now shows durability instead of ammo. */
    public static boolean hasDurability(ItemStack stack) {
        return stack.getItem() instanceof GunItem && stack.isDamageableItem();
    }

    /** Game bus, server side: one durability per shot fired by a player (main hand or Q's off-hand). */
    public static void onGunShot(GunShootEvent.Post event) {
        if (!(event.getEntity() instanceof Player player) || player.level().isClientSide()) {
            return;
        }
        ItemStack stack = event.getShotProfile().itemStack();
        if (!hasDurability(stack)) {
            return;
        }
        EquipmentSlot slot;
        if (stack == player.getMainHandItem()) {
            slot = EquipmentSlot.MAINHAND;
        } else if (stack == player.getOffhandItem()) {
            slot = EquipmentSlot.OFFHAND;
        } else {
            return;
        }
        stack.hurtAndBreak(wearPerShot(stack), player, slot);
    }

    /** Extra durability per shot for each installed wear modifier; Scattershot and the Can suppressor cost more. */
    private static final int WEAR_PER_MODIFIER = 1;
    private static final int SCATTERSHOT_WEAR = 2;
    private static final int CAN_WEAR = 3;
    /** Subclass of Iron's suppressor from cinder_arms (optional mod, so matched by id). */
    private static final ResourceLocation CAN = ResourceLocation.fromNamespaceAndPath("cinder_arms", "can_suppressor_modifier");

    /** Modifier classes that cost extra durability per shot (additive). */
    private static boolean isWearModifier(GunModifier modifier) {
        return modifier instanceof SuppressorAttachmentModifier
                || modifier instanceof OverchargedPowderModifier
                || modifier instanceof HairTriggerModifier
                || modifier instanceof IncendiaryTipModifier
                || modifier instanceof ChainLightningModifier // Voltaic Core
                || modifier instanceof FrozenJacketModifier
                || modifier instanceof BlackpowderChargeModifier
                || modifier instanceof ScattershotModifier
                || modifier instanceof AntigravityModifier // Antigravity Powder
                || modifier instanceof SingularityChargeModifier;
    }

    /** Extra durability per shot this modifier item costs, 0 if it is no wear modifier. */
    public static int extraWear(ItemStack stack) {
        if (!(stack.getItem() instanceof ModifierItem item) || !isWearModifier(item.getModifier())) {
            return 0;
        }
        if (CAN.equals(BuiltInRegistries.ITEM.getKey(item))) {
            return CAN_WEAR;
        }
        return item.getModifier() instanceof ScattershotModifier ? SCATTERSHOT_WEAR : WEAR_PER_MODIFIER;
    }

    /** Durability lost per shot: 1 + the extra wear of every modifier installed in the gun (DataComponents.CONTAINER). */
    public static int wearPerShot(ItemStack gun) {
        int wear = 1;
        ItemContainerContents contents = gun.getOrDefault(DataComponents.CONTAINER, ItemContainerContents.EMPTY);
        for (ItemStack modifier : contents.nonEmptyItems()) {
            wear += extraWear(modifier);
        }
        return wear;
    }
    // Tooltips: mixin/GunItemWearTooltipMixin and mixin/ModifierItemWearTooltipMixin.

    // --- ammo bar values (Iron's original GunItem bar logic) ---

    public static int ammoBarWidth(ItemStack stack, GunItem gun) {
        if (GunItem.isReloading(stack)) {
            return Mth.clamp((int) (ReloadState.get(stack).percent(0.0F) * 13.0F), 0, 13);
        }
        int count = GunItem.getMagazine(stack).count();
        return Mth.clamp(Math.round(count * 13.0F / gun.magazineCapacity()), 0, 13);
    }

    public static int ammoBarColor(ItemStack stack) {
        return GunItem.isReloading(stack) ? 0xAAAAAA : GunItem.AMMO_BAR_COLOR;
    }

    // --- durability bar values (vanilla Item logic) ---

    public static int durabilityBarWidth(ItemStack stack) {
        return Math.round(13.0F - stack.getDamageValue() * 13.0F / stack.getMaxDamage());
    }

    public static int durabilityBarColor(ItemStack stack) {
        int max = stack.getMaxDamage();
        float f = Math.max(0.0F, (max - (float) stack.getDamageValue()) / max);
        return Mth.hsvToRgb(f / 3.0F, 1.0F, 1.0F);
    }
}
