package local.cinder.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.logging.LogUtils;
import net.minecraft.client.Minecraft;
import net.neoforged.neoforge.client.event.RenderGuiEvent;
import net.neoforged.neoforge.client.event.RenderHandEvent;
import net.neoforged.neoforge.common.NeoForge;
import org.slf4j.Logger;

import java.util.Arrays;

/**
 * Workaround + diagnosis for a rare bug where the HUD and the first-person hand suddenly render
 * semi-transparent until restart. The most likely cause is another mod leaving RenderSystem's shader
 * colour (ColorModulator) at an alpha below 1. Right before the HUD and before each hand is drawn,
 * the shader colour is checked; if it is not white/opaque it is reset and the leak is logged
 * (a few times per session), so the log shows what was going on when it happened.
 */
public final class RenderStateGuard {
    private static final Logger LOG = LogUtils.getLogger();
    private static final int MAX_LOGS = 5;
    private static int logged;

    private RenderStateGuard() {}

    public static void init() {
        NeoForge.EVENT_BUS.addListener(RenderStateGuard::beforeGui);
        NeoForge.EVENT_BUS.addListener(RenderStateGuard::beforeHand);
    }

    private static void beforeGui(RenderGuiEvent.Pre event) {
        check("HUD");
    }

    private static void beforeHand(RenderHandEvent event) {
        check("hand " + event.getHand());
    }

    private static void check(String where) {
        float[] c = RenderSystem.getShaderColor();
        if (c[0] == 1.0f && c[1] == 1.0f && c[2] == 1.0f && c[3] == 1.0f) return;
        if (logged < MAX_LOGS) {
            logged++;
            Minecraft mc = Minecraft.getInstance();
            LOG.warn("[cinder] Render-State-Leck vor {}: shaderColor={} screen={} -> auf 1,1,1,1 zurueckgesetzt ({}/{})",
                    where, Arrays.toString(c), mc.screen == null ? "none" : mc.screen.getClass().getName(),
                    logged, MAX_LOGS);
        }
        RenderSystem.setShaderColor(1.0f, 1.0f, 1.0f, 1.0f);
    }
}
