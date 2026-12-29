package dev.rhythmmod.client;

import dev.rhythmmod.song.imports.Bundle;
import io.github.jaredmdobson.concentus.OpusDecoder;
import java.io.BufferedInputStream;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.concurrent.TimeUnit;
import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.AudioInputStream;
import javax.sound.sampled.AudioSystem;
import javazoom.jl.decoder.Bitstream;
import javazoom.jl.decoder.Decoder;
import javazoom.jl.decoder.Header;
import javazoom.jl.decoder.SampleBuffer;
import net.minecraft.client.sounds.JOrbisAudioStream;
import org.jflac.FLACDecoder;
import org.jflac.PCMProcessor;
import org.jflac.metadata.StreamInfo;
import org.jflac.util.ByteData;

/** Sound as plain numbers: 16 bit, one or two channels. */
public record Pcm(short[] data, int channels, int rate) {
    public double ms() { return data.length * 1000.0 / channels / rate; }

    private static final class Out {
        short[] a = new short[1 << 20];
        int n;
        void add(int v) { if (n == a.length) a = Arrays.copyOf(a, a.length + (a.length >> 1)); a[n++] = (short) Math.max(-32768, Math.min(32767, v)); }
        Pcm done(int channels, int rate) {
            if (n == 0 || rate <= 0) throw new IllegalArgumentException("there's no sound in it");
            if (channels <= 2) return new Pcm(Arrays.copyOf(a, n), channels, rate);
            short[] s = new short[n / channels * 2]; // more than two: left and right halves together
            for (int i = 0; i < s.length / 2; i++) for (int c = 0; c < 2; c++) { int v = 0, k = 0; for (int j = c; j < channels; j += 2, k++) v += a[i * channels + j]; s[i * 2 + c] = (short) (v / Math.max(1, k)); }
            return new Pcm(s, 2, rate);
        }
    }

    public static Pcm read(String name, byte[] d) throws IOException {
        try {
            String head = new String(d, 0, Math.min(64, d.length), StandardCharsets.ISO_8859_1);
            if (head.startsWith("OggS")) return head.contains("OpusHead") ? opus(d) : ogg(d);
            if (head.startsWith("fLaC")) return flac(d);
            if (head.startsWith("RIFF") || head.startsWith("FORM") || head.startsWith(".snd")) return wav(d);
            if (Bundle.ext(name).equals("mp3") || head.startsWith("ID3")) return mp3(d);
            throw new IOException("the mod can't read that kind of audio");
        } catch (IOException e) { throw e; } catch (Exception | LinkageError e) { throw new IOException(name + " can't be played (" + e.getMessage() + ")", e); }
    }

    private static Pcm ogg(byte[] d) throws IOException {
        try (JOrbisAudioStream s = new JOrbisAudioStream(new ByteArrayInputStream(d))) {
            Out o = new Out();
            while (s.readChunk(v -> o.add(Math.round(v * 32767)))) { }
            return o.done(s.getFormat().getChannels(), (int) s.getFormat().getSampleRate());
        }
    }

    private static Pcm mp3(byte[] d) throws Exception {
        Bitstream b = new Bitstream(new ByteArrayInputStream(d));
        Decoder dec = new Decoder();
        Out o = new Out();
        int ch = 0, rate = 0;
        for (Header h; (h = b.readFrame()) != null; b.closeFrame()) {
            SampleBuffer s = (SampleBuffer) dec.decodeFrame(h, b);
            if (ch == 0) { ch = s.getChannelCount(); rate = s.getSampleFrequency(); }
            short[] x = s.getBuffer();
            for (int i = 0; i < s.getBufferLength(); i++) o.add(x[i]);
        }
        return o.done(Math.max(1, ch), rate);
    }

    private static Pcm flac(byte[] d) throws Exception {
        Out o = new Out();
        int[] f = new int[3];
        FLACDecoder dec = new FLACDecoder(new ByteArrayInputStream(d));
        dec.addPCMProcessor(new PCMProcessor() {
            @Override public void processStreamInfo(StreamInfo i) { f[0] = i.getChannels(); f[1] = i.getSampleRate(); f[2] = i.getBitsPerSample(); }
            @Override public void processPCM(ByteData p) {
                byte[] b = p.getData();
                int w = Math.max(1, (f[2] + 7) / 8);
                for (int i = 0; i + w <= p.getLen(); i += w) o.add(w == 1 ? ((b[i] & 255) - 128) << 8 : b[i + w - 1] << 8 | b[i + w - 2] & 255);
            }
        });
        dec.decode();
        return o.done(f[0], f[1]);
    }

    private static Pcm wav(byte[] d) throws Exception {
        try (AudioInputStream in = AudioSystem.getAudioInputStream(new BufferedInputStream(new ByteArrayInputStream(d)))) {
            AudioFormat f = in.getFormat();
            AudioInputStream s = in;
            boolean plain = (f.getEncoding() == AudioFormat.Encoding.PCM_SIGNED) && f.getSampleSizeInBits() % 8 == 0;
            if (!plain) { f = new AudioFormat(AudioFormat.Encoding.PCM_SIGNED, f.getSampleRate(), 16, f.getChannels(), f.getChannels() * 2, f.getSampleRate(), false); s = AudioSystem.getAudioInputStream(f, in); }
            byte[] b = s.readAllBytes();
            int w = f.getSampleSizeInBits() / 8;
            Out o = new Out();
            for (int i = 0; i + w <= b.length; i += w) o.add(w == 1 ? b[i] << 8 : f.isBigEndian() ? b[i] << 8 | b[i + 1] & 255 : b[i + w - 1] << 8 | b[i + w - 2] & 255);
            return o.done(f.getChannels(), (int) f.getSampleRate());
        }
    }

    /** Opus in Ogg: put the packets back together from the pages, then decode them one by one. */
    private static Pcm opus(byte[] d) throws Exception {
        Out o = new Out();
        OpusDecoder dec = null;
        int ch = 2, at = 0, packets = 0, skip = 0;
        ByteArrayOutputStream packet = new ByteArrayOutputStream();
        short[] out = new short[5760 * 2];
        while (at + 27 <= d.length && d[at] == 'O' && d[at + 1] == 'g') {
            int segs = d[at + 26] & 255, body = at + 27 + segs;
            for (int i = 0; i < segs; i++) {
                int len = d[at + 27 + i] & 255;
                if (body + len > d.length) return o.done(ch, 48000);
                packet.write(d, body, len);
                body += len;
                if (len == 255) continue;
                byte[] p = packet.toByteArray();
                packet.reset();
                if (packets++ == 0) { ch = Math.max(1, Math.min(2, p[9])); skip = (p[10] & 255 | (p[11] & 255) << 8) * ch; if (p[9] > 2) throw new IOException("surround Opus isn't supported"); dec = new OpusDecoder(48000, ch); }
                else if (packets > 2 && p.length > 0) { int n = dec.decode(p, 0, p.length, out, 0, 5760, false) * ch; for (int k = 0; k < n; k++) if (skip > 0) skip--; else o.add(out[k]); }
            }
            at = body;
        }
        return o.done(ch, 48000);
    }

    /** From the end to the start, where the end is at the given time. */
    Pcm backwards(double length) {
        int n = (int) (length / 1000 * rate), have = data.length / channels;
        short[] o = new short[n * channels];
        for (int i = 0; i < n; i++) { int f = n - 1 - i; if (f < have) for (int c = 0; c < channels; c++) o[i * channels + c] = data[f * channels + c]; }
        return new Pcm(o, channels, rate);
    }
    /** A piece of it. */
    Pcm cut(double from, double length) {
        int a = Math.max(0, Math.min(data.length / channels, (int) (from / 1000 * rate))), b = Math.min(data.length / channels, a + (int) (length / 1000 * rate));
        return new Pcm(Arrays.copyOfRange(data, a * channels, Math.max(a, b) * channels), channels, rate);
    }

    /** One channel of plain numbers, for the chart maker. */
    public float[] mono() {
        float[] f = new float[data.length / channels];
        for (int i = 0; i < f.length; i++) { int v = 0; for (int c = 0; c < channels; c++) v += data[i * channels + c]; f[i] = v / (32768f * channels); }
        return f;
    }

    // ---------------------------------------------------------------- everything else goes through ffmpeg, if there is one

    static String ffmpeg() {
        for (String n : new String[]{"ffmpeg", "ffmpeg.exe"}) { Path p = Config.dir().resolve(n); if (Files.isRegularFile(p)) return p.toAbsolutePath().toString(); }
        return "ffmpeg";
    }
    /** M4A, WMA, videos... to Ogg Vorbis. */
    public static byte[] convert(String name, byte[] d) throws IOException {
        Path in = Files.createTempFile("rhythm", "." + Bundle.ext(name)), out = Files.createTempFile("rhythm", ".ogg");
        try {
            Files.write(in, d);
            Process p;
            try { p = new ProcessBuilder(ffmpeg(), "-y", "-nostdin", "-loglevel", "error", "-i", in.toString(), "-vn", "-ac", "2", "-c:a", "libvorbis", "-q:a", "5", out.toString()).redirectErrorStream(true).redirectOutput(ProcessBuilder.Redirect.DISCARD).start(); }
            catch (IOException e) { throw new IOException(Bundle.ext(name).toUpperCase() + " files need ffmpeg. Install it, or put ffmpeg in config/rhythmmod. MP3, OGG, WAV, FLAC and Opus work without it."); }
            if (!p.waitFor(5, TimeUnit.MINUTES)) { p.destroyForcibly(); throw new IOException("converting " + name + " took too long"); }
            byte[] o = Files.readAllBytes(out);
            if (p.exitValue() != 0 || o.length < 100) throw new IOException("ffmpeg couldn't read " + name);
            return o;
        } catch (InterruptedException e) { throw new IOException(e); } finally { Files.deleteIfExists(in); Files.deleteIfExists(out); }
    }
}
