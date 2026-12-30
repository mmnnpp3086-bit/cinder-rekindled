package local.cindermap;

import com.mojang.blaze3d.platform.Window;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(Window.class)
public interface WindowAccessor {
    @Accessor("width") void cinder$width(int width);
    @Accessor("height") void cinder$height(int height);
    @Accessor("framebufferWidth") void cinder$framebufferWidth(int width);
    @Accessor("framebufferHeight") void cinder$framebufferHeight(int height);
    @Accessor("guiScale") void cinder$guiScale(double scale);
    @Accessor("guiScaledWidth") void cinder$guiScaledWidth(int width);
    @Accessor("guiScaledHeight") void cinder$guiScaledHeight(int height);
}
