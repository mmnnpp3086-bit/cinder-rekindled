package local.cinder.client;

import com.mojang.logging.LogUtils;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.client.event.RenderFrameEvent;
import net.neoforged.neoforge.common.NeoForge;
import org.slf4j.Logger;

/**
 * Fixes the invisible first-person hand and see-through inventory (Veil 4.3.2, bundled in Sable).
 * Veil draws the hand into a framebuffer that wraps the colour texture of the main render target, and only rebuilds it
 * when the size changes. Smooth Loading Screen resizes the main target for its world panorama and back again without
 * telling the game renderer: the size is the same afterwards, the texture is not, and the hand (plus Spatial GUI's
 * screens, drawn in the same pass) ends up in a deleted texture until the window is resized or the game restarts.
 */
public final class VeilHandFix {
    private static final Logger LOG = LogUtils.getLogger();
    private static boolean mainTargetRecreated;
    private static boolean failed;

    private VeilHandFix() {}

    public static void init() {
        if (!ModList.get().isLoaded("veil")) return;
        NeoForge.EVENT_BUS.addListener((RenderFrameEvent.Pre e) -> {
            if (mainTargetRecreated) refresh();
        });
    }

    /** Called when the textures of the main render target were created again. Texture ids get reused, so they can't be compared. */
    public static void onMainTargetRecreated() {
        mainTargetRecreated = true;
    }

    /** Same as what Veil does on a window resize; it builds the framebuffers again when they are needed. */
    private static void refresh() {
        mainTargetRecreated = false;
        if (failed) return;
        try {
            for (String name : new String[]{"VeilFirstPersonRenderer", "VeilBloomRenderer"}) {
                Class.forName("foundry.veil.impl.client.render.pipeline." + name).getMethod("free").invoke(null);
            }
            LOG.debug("[cinder] Main render target was recreated, reset Veil's hand framebuffer");
        } catch (ReflectiveOperationException | LinkageError ex) {
            failed = true;
            LOG.warn("[cinder] Could not reset Veil's hand framebuffer, the hand may turn invisible", ex);
        }
    }
}
