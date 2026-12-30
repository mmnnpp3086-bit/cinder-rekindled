package local.cindermap;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import local.cinder.MapBoardClient;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

/** Xaero's world map on the map board: drawn onto the sheet only, with the mouse where it points on the sheet. */
@Pseudo
@Mixin(targets = "xaero.map.gui.GuiMap", remap = false)
public abstract class MapScreenMixin extends Screen {
    private MapScreenMixin() {
        super(null);
    }

    @Unique
    private boolean cinder$board() {
        return MapBoardClient.onBoard((Screen) (Object) this);
    }

    @WrapMethod(method = "render", remap = false)
    private void cinder$render(GuiGraphics graphics, int x, int y, float partial, Operation<Void> original) {
        // the usual call for the window comes when the map is already on the board
        if (!cinder$board() || MapBoardClient.drawing()) original.call(graphics, x, y, partial);
    }

    /** Not explored yet is paper, not black. */
    @WrapOperation(method = "render", at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/platform/GlStateManager;_clearColor(FFFF)V"), remap = false)
    private void cinder$paper(float r, float g, float b, float a, Operation<Void> original) {
        if (cinder$board()) original.call(MapBoardClient.PAPER_R, MapBoardClient.PAPER_G, MapBoardClient.PAPER_B, 1F);
        else original.call(r, g, b, a);
    }

    @WrapMethod(method = "mouseClicked", remap = false)
    private boolean cinder$clicked(double x, double y, int button, Operation<Boolean> original) {
        if (!cinder$board()) return original.call(x, y, button);
        try (MapBoardClient.Sheet sheet = new MapBoardClient.Sheet()) {
            return !sheet.over() || original.call(sheet.guiX(), sheet.guiY(), button);
        }
    }

    @WrapMethod(method = "mouseReleased", remap = false)
    private boolean cinder$released(double x, double y, int button, Operation<Boolean> original) {
        if (!cinder$board()) return original.call(x, y, button);
        try (MapBoardClient.Sheet sheet = new MapBoardClient.Sheet()) {
            return original.call(sheet.guiX(), sheet.guiY(), button);
        }
    }

    @WrapMethod(method = "mouseScrolled", remap = false)
    private boolean cinder$scrolled(double x, double y, double dx, double dy, Operation<Boolean> original) {
        if (!cinder$board()) return original.call(x, y, dx, dy);
        try (MapBoardClient.Sheet sheet = new MapBoardClient.Sheet()) {
            return original.call(sheet.guiX(), sheet.guiY(), dx, dy);
        }
    }

    /** One can walk with the map in the hands, also in singleplayer. */
    @Override
    public boolean isPauseScreen() {
        return !cinder$board() && super.isPauseScreen();
    }

    /** The world is still there around the board. */
    @WrapMethod(method = "shouldSkipWorldRender", remap = false)
    private boolean cinder$world(Operation<Boolean> original) {
        return !cinder$board() && original.call();
    }
}
