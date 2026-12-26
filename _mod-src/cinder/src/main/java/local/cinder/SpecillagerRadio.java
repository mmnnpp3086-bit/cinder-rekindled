package local.cinder;

import net.minecraft.core.Holder;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.neoforged.fml.ModList;

/** The radio on his backpack dies with him: Simple Radio's opening and closing click, then a short circuit, one of several at random. */
final class SpecillagerRadio {
    private static final float RANGE = 32;

    private SpecillagerRadio() {}

    /** Once per tick while he falls over, counted from 1. */
    static void dying(SpecillagerEntity mob, int tick) {
        if (tick == 1) play(mob, "radio_open", 1);
        if (tick == 7) play(mob, "radio_close", 1);
        if (tick == 12) play(mob, "radio_death", 0.8f);
    }

    /**
     * At his place instead of on him, because he is gone before the radio has finished. Cinder's own events point at
     * Simple Radio's recordings for the clicks; the client makes them come from there, see SpecillagerRadioSound.
     */
    private static void play(SpecillagerEntity mob, String name, float volume) {
        if (!(mob.level() instanceof ServerLevel level) || !name.equals("radio_death") && !ModList.get().isLoaded("simpleradio")) return;
        // not registered, so clients and servers without it can still connect to each other
        Holder<SoundEvent> sound = Holder.direct(SoundEvent.createFixedRangeEvent(
                ResourceLocation.fromNamespaceAndPath(Cinder.MOD_ID, "entity.specillager." + name), RANGE));
        level.playSeededSound(null, mob.getX(), mob.getY() + 1, mob.getZ(), sound, SoundSource.HOSTILE, volume, 1, mob.getRandom().nextLong());
    }
}
