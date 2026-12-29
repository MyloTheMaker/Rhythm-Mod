package dev.rhythmmod.client;

import dev.rhythmmod.RhythmMod;
import java.nio.ShortBuffer;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.sounds.SoundSource;
import org.lwjgl.openal.AL10;
import org.lwjgl.openal.AL11;
import org.lwjgl.system.MemoryUtil;

/** Plays a song's recordings together, on the game's own sound device, and knows exactly where in the song it is. */
public final class SongPlayer {
    public record Track(String part, Pcm pcm) {}
    private static final class Voice { int source, buffer; String part; double ms; float level = 1; }

    private final List<Voice> voices = new ArrayList<>();
    private Voice clock;
    private double at, rate = 1;
    private long last = System.nanoTime();
    private boolean running, sounding;
    /** previews come and go softly */
    float fade = 1;

    /** On the render thread. */
    public SongPlayer(List<Track> tracks, double startAt, double rate) {
        at = startAt;
        this.rate = rate;
        try {
            AL10.alGetError();
            for (Track t : tracks) {
                Voice v = new Voice();
                v.part = t.part;
                v.ms = t.pcm.ms();
                v.buffer = AL10.alGenBuffers();
                ShortBuffer b = MemoryUtil.memAllocShort(t.pcm.data().length);
                try { b.put(t.pcm.data()).flip(); AL10.alBufferData(v.buffer, t.pcm.channels() == 1 ? AL10.AL_FORMAT_MONO16 : AL10.AL_FORMAT_STEREO16, b, t.pcm.rate()); } finally { MemoryUtil.memFree(b); }
                v.source = AL10.alGenSources();
                AL10.alSourcei(v.source, AL10.AL_BUFFER, v.buffer);
                AL10.alSourcei(v.source, AL10.AL_SOURCE_RELATIVE, AL10.AL_TRUE);
                AL10.alSourcef(v.source, AL10.AL_ROLLOFF_FACTOR, 0);
                AL10.alSourcef(v.source, AL10.AL_PITCH, (float) rate);
                int err = AL10.alGetError();
                if (err != 0) throw new IllegalStateException("OpenAL error " + err);
                voices.add(v);
                if (clock == null || v.ms > clock.ms) clock = v;
            }
        } catch (Throwable e) { RhythmMod.LOG.warn("Playing without sound: {}", e.toString()); close(); }
    }

    public boolean running() { return running; }

    /** Where the song is right now, in ms. Follows the sound card, smoothed, since it only reports in steps. */
    public double time() {
        long now = System.nanoTime();
        double dt = (now - last) / 1e6;
        last = now;
        if (!running) return at;
        at += dt * rate;
        if (!sounding && at >= 0 && clock != null) begin();
        if (sounding && clock != null) {
            if (AL10.alGetSourcei(clock.source, AL10.AL_SOURCE_STATE) == AL10.AL_PLAYING) {
                double heard = AL10.alGetSourcef(clock.source, AL11.AL_SEC_OFFSET) * 1000, off = heard - at;
                at += Math.abs(off) > 90 ? off : off * Math.min(1, dt / 400);
            } else if (AL10.alGetError() != 0) clock = null; // the sound device went away: carry on in silence
        }
        return at;
    }

    private void begin() {
        sounding = true;
        for (Voice v : voices) if (at < v.ms) AL10.alSourcef(v.source, AL11.AL_SEC_OFFSET, (float) (at / 1000));
        for (Voice v : voices) if (at < v.ms) AL10.alSourcePlay(v.source);
        AL10.alGetError();
    }
    public void play() { last = System.nanoTime(); running = true; }
    public void pause() { time(); running = false; sounding = false; for (Voice v : voices) AL10.alSourcePause(v.source); }
    public void seek(double ms) { for (Voice v : voices) AL10.alSourceStop(v.source); sounding = false; at = ms; last = System.nanoTime(); }

    /** Every frame: how loud each part is. Parts whose player just missed go quiet. */
    public void mix(java.util.function.Predicate<String> quiet) {
        var o = Minecraft.getInstance().options;
        float all = (float) (Config.now.volume * o.getSoundSourceVolume(SoundSource.MASTER));
        for (Voice v : voices) {
            float want = v.part != null && quiet.test(v.part) ? .12f : 1;
            v.level += (want - v.level) * .35f;
            AL10.alSourcef(v.source, AL10.AL_GAIN, all * v.level * fade);
        }
    }

    public void close() {
        running = false;
        try { for (Voice v : voices) { AL10.alSourceStop(v.source); AL10.alDeleteSources(v.source); AL10.alDeleteBuffers(v.buffer); } AL10.alGetError(); } catch (Throwable ignored) {}
        voices.clear();
        clock = null;
    }
}
