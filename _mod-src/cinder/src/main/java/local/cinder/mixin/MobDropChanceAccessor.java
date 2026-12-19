package local.cinder.mixin;

import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Mob;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(Mob.class)
public interface MobDropChanceAccessor {
    @Invoker("getEquipmentDropChance")
    float cinder$getEquipmentDropChance(EquipmentSlot slot);
}
