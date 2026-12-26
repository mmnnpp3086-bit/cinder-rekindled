package local.cinder.client;

import local.cinder.Cinder;
import net.minecraft.client.resources.sounds.Sound;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.sounds.AudioStream;
import net.minecraft.client.sounds.SoundBufferLibrary;
import net.minecraft.client.sounds.SoundManager;
import net.minecraft.client.sounds.WeighedSoundEvents;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundSource;
import net.neoforged.neoforge.client.event.sound.PlaySoundEvent;
import org.lwjgl.BufferUtils;

import javax.sound.sampled.AudioFormat;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.concurrent.CompletableFuture;

/**
 * The clicks of the Specillager's radio. Simple Radio's recordings are stereo, and OpenAL plays stereo without any direction or distance,
 * as if it were at the listener's own ear. This wraps the sound and mixes its two channels into one while it is read, so that
 * it comes from where he is. (The entries in sounds.json have to stay on "stream", only streamed sounds ask for their stream.)
 */
final class SpecillagerRadioSound implements SoundInstance {
    private final SoundInstance sound;

    private SpecillagerRadioSound(SoundInstance sound) {
        this.sound = sound;
    }

    static void onPlay(PlaySoundEvent event) {
        SoundInstance sound = event.getSound();
        if (sound == null) return;
        ResourceLocation id = sound.getLocation();
        if (id.getNamespace().equals(Cinder.MOD_ID) && id.getPath().matches("entity\\.specillager\\.radio_(open|close)")) event.setSound(new SpecillagerRadioSound(sound));
    }

    @Override
    public CompletableFuture<AudioStream> getStream(SoundBufferLibrary library, Sound file, boolean looping) {
        return sound.getStream(library, file, looping).thenApply(stream -> stream.getFormat().getChannels() == 2 ? new Mono(stream) : stream);
    }

    @Override public ResourceLocation getLocation() { return sound.getLocation(); }
    @Override public WeighedSoundEvents resolve(SoundManager manager) { return sound.resolve(manager); }
    @Override public Sound getSound() { return sound.getSound(); }
    @Override public SoundSource getSource() { return sound.getSource(); }
    @Override public boolean isLooping() { return sound.isLooping(); }
    @Override public boolean isRelative() { return sound.isRelative(); }
    @Override public int getDelay() { return sound.getDelay(); }
    @Override public float getVolume() { return sound.getVolume(); }
    @Override public float getPitch() { return sound.getPitch(); }
    @Override public double getX() { return sound.getX(); }
    @Override public double getY() { return sound.getY(); }
    @Override public double getZ() { return sound.getZ(); }
    @Override public SoundInstance.Attenuation getAttenuation() { return sound.getAttenuation(); }
    @Override public boolean canStartSilent() { return sound.canStartSilent(); }
    @Override public boolean canPlaySound() { return sound.canPlaySound(); }

    /** 16 bit stereo in, 16 bit mono out. */
    private record Mono(AudioStream stereo) implements AudioStream {
        @Override
        public AudioFormat getFormat() {
            AudioFormat format = stereo.getFormat();
            return new AudioFormat(format.getSampleRate(), 16, 1, true, format.isBigEndian());
        }

        @Override
        public ByteBuffer read(int size) throws IOException {
            ByteBuffer in = stereo.read(size * 2);
            if (in == null) return null;
            in.order(ByteOrder.nativeOrder());
            ByteBuffer out = BufferUtils.createByteBuffer(in.remaining() / 4 * 2);
            while (in.remaining() >= 4) out.putShort((short) ((in.getShort() + in.getShort()) / 2));
            return out.flip();
        }

        @Override
        public void close() throws IOException {
            stereo.close();
        }
    }
}
