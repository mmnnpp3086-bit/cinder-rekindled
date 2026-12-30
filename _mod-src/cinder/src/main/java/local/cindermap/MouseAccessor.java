package local.cindermap;

import net.minecraft.client.MouseHandler;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(MouseHandler.class)
public interface MouseAccessor {
    @Accessor("xpos") void cinder$x(double x);
    @Accessor("ypos") void cinder$y(double y);
}
