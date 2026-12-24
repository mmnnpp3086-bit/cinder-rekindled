package local.cinderarms;

import io.redspace.irons_artifice.gun.GunProfile;
import io.redspace.irons_artifice.item.GunItem;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;

/** Gerät 06: Abzug halten lädt den Schuss auf (ChargeShot). */
public final class Geraet06Item extends GunItem {
    public Geraet06Item(Properties properties, GunProfile profile) {
        super(properties, profile);
    }

    public static boolean isGeraet(ItemStack stack) {
        return stack.getItem() instanceof Geraet06Item;
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        int before = tooltip.size();
        super.appendHoverText(stack, context, tooltip, flag);
        // unter Schaden und Kugeltempo
        tooltip.add(Math.min(before + 2, tooltip.size()), Component.literal(" ").append(Component.translatable("tooltip.cinder_arms.charge",
                Component.literal("+" + Math.round(ChargeShot.BONUS * 100) + "%").withStyle(ChatFormatting.GREEN))).withStyle(ChatFormatting.DARK_GREEN));
    }
}
