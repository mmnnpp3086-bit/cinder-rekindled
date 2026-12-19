package local.cinder.mixin.client;

import local.cinder.WaystoneCooldownPayload;
import net.blay09.mods.waystones.api.Waystone;
import net.blay09.mods.waystones.client.gui.widget.AbstractWaystoneButton;
import net.blay09.mods.waystones.client.gui.widget.WaystoneButton;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.Locale;

/**
 * Waystone selection menu: a waystone the player is on cooldown for (see local.cinder.WaystoneCooldowns)
 * is greyed out (button inactive) and its countdown (m:ss) is drawn inside the button on its left side.
 */
@Mixin(value = WaystoneButton.class, remap = false)
public abstract class WaystoneButtonCooldownMixin extends AbstractWaystoneButton {
    /** Whether the button was active before Cinder disabled it for the cooldown. */
    @Unique private Boolean cinder$activeBeforeCooldown;

    protected WaystoneButtonCooldownMixin(int x, int y, int width, Waystone waystone, OnPress pressable) {
        super(x, y, width, waystone, pressable);
    }

    @Inject(method = "renderWidget", at = @At("HEAD"))
    private void cinder$updateCooldown(GuiGraphics g, int mouseX, int mouseY, float partialTicks, CallbackInfo ci) {
        long left = WaystoneCooldownPayload.clientRemaining(waystone.getWaystoneUid());
        if (left > 0) {
            if (cinder$activeBeforeCooldown == null) cinder$activeBeforeCooldown = this.active;
            this.active = false;
        } else if (cinder$activeBeforeCooldown != null) {
            this.active = cinder$activeBeforeCooldown;
            cinder$activeBeforeCooldown = null;
        }
    }

    @Inject(method = "renderWidget", at = @At("TAIL"))
    private void cinder$renderCountdown(GuiGraphics g, int mouseX, int mouseY, float partialTicks, CallbackInfo ci) {
        long left = WaystoneCooldownPayload.clientRemaining(waystone.getWaystoneUid());
        if (left <= 0) return;
        long s = (left + 999) / 1000;
        String text = String.format(Locale.ROOT, "%d:%02d", s / 60, s % 60);
        Font font = Minecraft.getInstance().font;
        g.drawString(font, text, getX() + 4, getY() + 6, ChatFormatting.RED.getColor());
    }
}

