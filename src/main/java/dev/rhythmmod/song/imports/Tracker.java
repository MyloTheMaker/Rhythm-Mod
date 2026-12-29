package dev.rhythmmod.song.imports;

import dev.rhythmmod.song.Charter;
import dev.rhythmmod.song.SynthTrack;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/** Tracker music with its own samples (.mod .xm .s3m .it): played into a recording here, and its patterns become the chart. */
public final class Tracker {
    private static final int RATE = 44100, CUT = 254, OFF = 255;
    private static final class Smp { String name = ""; float[] d = {}; int from, to; boolean loop, ping; double c5 = 8363; int vol = 64; double gain = 1; }
    private static final class Ins { String name = ""; int[] map = new int[120], key; int[] x = {}, y = {}; boolean env, sus, loop; int s, ls, le, fade; }
    /** note 0 = none, 1..120 = key + 1. Effects use Impulse Tracker's letters. */
    private static final class Cell { int note, ins, vol = -1; char fx; int p; }

    private String title = "";
    private int channels, speed = 6, tempo = 125, global = 64;
    private boolean linear, instruments;
    private int[] order;
    private Cell[][][] pats;
    private Smp[] smps;
    private Ins[] ins;

    static void read(Bundle b, Set<String> taken, List<Draft> out, List<String> problems) {
        for (String n : b.charts()) {
            String e = Bundle.ext(n), base = Bundle.base(n).toLowerCase(Locale.ROOT);
            boolean old = base.startsWith("mod.") && !Bundle.packed(n); // "mod.title", the Amiga way round
            if (!old && !List.of("mod", "xm", "s3m", "it").contains(e) || taken.contains(n)) continue;
            taken.add(n);
            Importer.attempt(n, problems, () -> {
                Tracker t = new Tracker();
                t.load(b.bytes(n));
                Draft d = new Draft("Tracker module");
                String file = old ? Bundle.base(n).substring(4) : Bundle.stem(Bundle.base(n));
                d.song.title = t.title.replaceAll("[^\\p{L}\\p{N}]", "").length() < 2 ? Fnf.nice(file) : t.title.trim();
                b.add(n + ".wav", t.play(d));
                d.stem(n + ".wav", null);
                Charter.finishParts(d.song);
                out.add(d);
            });
        }
    }

    // ---------------------------------------------------------------- reading

    private static String str(byte[] d, int at, int n) { int e = at; while (e < Math.min(d.length, at + n) && d[e] != 0) e++; return new String(d, at, Math.max(0, e - at), StandardCharsets.ISO_8859_1).trim(); }
    private void load(byte[] d) {
        try {
            ByteBuffer f = ByteBuffer.wrap(d).order(ByteOrder.LITTLE_ENDIAN);
            if (str(d, 0, 17).startsWith("Extended Module")) xm(d, f);
            else if (d.length > 0x60 && str(d, 0x2C, 4).equals("SCRM")) s3m(d, f);
            else if (str(d, 0, 4).equals("IMPM")) it(d, f);
            else mod(d);
        } catch (IndexOutOfBoundsException | java.nio.BufferUnderflowException | NegativeArraySizeException e) { throw new IllegalArgumentException("the file is cut off or damaged"); }
    }
    private static float[] pcm(byte[] d, int at, int n, boolean wide, boolean signed, boolean delta) {
        n = Math.max(0, Math.min(n, (d.length - at) / (wide ? 2 : 1)));
        float[] o = new float[n];
        int v = 0;
        for (int i = 0; i < n; i++) {
            int x = wide ? d[at + i * 2] & 255 | d[at + i * 2 + 1] << 8 : d[at + i];
            if (!signed) x = wide ? (short) (x ^ 0x8000) : (byte) (x ^ 0x80);
            if (delta) x = v = wide ? (short) (v + x) : (byte) (v + x);
            o[i] = x / (wide ? 32768f : 128f);
        }
        return o;
    }
    /** ProTracker's effects (also the first sixteen of FastTracker's) */
    private static void amiga(Cell c, int fx, int p, boolean xm) {
        c.p = p;
        switch (fx) {
            case 0 -> { if (p != 0) c.fx = 'J'; }
            case 1 -> c.fx = 'F';
            case 2 -> c.fx = 'E';
            case 3 -> c.fx = 'G';
            case 4 -> c.fx = 'H';
            case 5 -> c.fx = 'L';
            case 6 -> c.fx = 'K';
            case 9 -> c.fx = 'O';
            case 10 -> { c.fx = 'D'; if ((p & 0xF0) != 0) c.p = p & 0xF0; }
            case 11 -> c.fx = 'B';
            case 12 -> c.vol = Math.min(64, p);
            case 13 -> { c.fx = 'C'; c.p = (p >> 4) * 10 + (p & 15); }
            case 15 -> c.fx = p < 32 ? 'A' : 'T';
            case 14 -> {
                int v = p & 15;
                switch (p >> 4) {
                    case 1 -> { c.fx = 'f'; c.p = v; }
                    case 2 -> { c.fx = 'e'; c.p = v; }
                    case 6 -> { c.fx = 'S'; c.p = 0xB0 | v; }
                    case 9 -> { c.fx = 'Q'; c.p = v; }
                    case 10 -> { c.fx = 'd'; c.p = v; }
                    case 11 -> { c.fx = 'd'; c.p = -v; }
                    case 12 -> { c.fx = 'S'; c.p = 0xC0 | v; }
                    case 13 -> { c.fx = 'S'; c.p = 0xD0 | v; }
                    case 14 -> { c.fx = 'S'; c.p = 0xE0 | v; }
                    default -> { }
                }
            }
            case 16 -> c.fx = 'V';
            case 20 -> { c.fx = 'S'; c.p = 0xF0 | Math.min(15, p); }
            case 27 -> { c.fx = 'Q'; c.p = p; }
            default -> { }
        }
        if (xm && c.fx == 'D' && c.p == 0) c.p = 0;
    }

    private static int be(byte[] d, int at) { return (d[at] & 255) << 8 | d[at + 1] & 255; }
    private void mod(byte[] d) {
        if (d.length < 1084) throw new IllegalArgumentException("not a tracker module");
        String tag = new String(d, 1080, 4, StandardCharsets.ISO_8859_1);
        channels = switch (tag) { case "M.K.", "M!K!", "FLT4", "4CHN", "N.T.", "M&K!" -> 4; case "6CHN" -> 6; case "8CHN", "OCTA", "CD81", "OKTA" -> 8; default -> tag.matches("\\d\\dC[HN]") ? Integer.parseInt(tag.substring(0, 2)) : tag.matches("\\dCHN") ? tag.charAt(0) - '0' : 0; };
        if (channels == 0) throw new IllegalArgumentException("not a tracker module the mod knows");
        title = str(d, 0, 20);
        int n = Math.min(128, d[950] & 255), most = 0;
        order = new int[n];
        for (int i = 0; i < 128; i++) { int o = d[952 + i] & 255; if (o < 128) most = Math.max(most, o); if (i < n) order[i] = o; }
        pats = new Cell[most + 1][64][channels];
        int at = 1084;
        for (Cell[][] p : pats) for (Cell[] row : p) for (int c = 0; c < channels; c++, at += 4) {
            Cell x = row[c] = new Cell();
            if (at + 4 > d.length) continue;
            int per = (d[at] & 15) << 8 | d[at + 1] & 255;
            if (per > 0) x.note = Math.max(1, Math.min(120, (int) Math.round(12 * Math.log(428.0 / per) / Math.log(2)) + 61));
            x.ins = d[at] & 0xF0 | (d[at + 2] & 0xF0) >> 4;
            amiga(x, d[at + 2] & 15, d[at + 3] & 255, false);
        }
        smps = new Smp[32];
        for (int i = 1; i < 32; i++) {
            Smp s = smps[i] = new Smp();
            int h = 20 + (i - 1) * 30, len = be(d, h + 22) * 2, ls = be(d, h + 26) * 2, ll = be(d, h + 28) * 2, ft = d[h + 24] & 15;
            s.name = str(d, h, 22);
            s.vol = Math.min(64, d[h + 25] & 255);
            s.c5 = 8363 * Math.pow(2, (ft > 7 ? ft - 16 : ft) / 96.0);
            s.d = pcm(d, Math.min(at, d.length), len, false, true, false);
            at += len;
            if (ll > 2 && ls < s.d.length) { s.loop = true; s.from = ls; s.to = Math.min(s.d.length, ls + ll); }
        }
    }

    private void xm(byte[] d, ByteBuffer f) {
        title = str(d, 17, 20);
        int head = f.getInt(60), n = f.getShort(64), np = f.getShort(70), ni = f.getShort(72), at = 60 + head;
        channels = f.getShort(68);
        if (channels < 1 || channels > 64 || np < 0 || ni < 0) throw new IllegalArgumentException("the file is damaged");
        linear = (f.getShort(74) & 1) != 0;
        speed = Math.max(1, f.getShort(76));
        tempo = Math.max(32, f.getShort(78));
        order = new int[Math.min(256, n)];
        for (int i = 0; i < order.length; i++) order[i] = d[80 + i] & 255;
        pats = new Cell[np][][];
        for (int p = 0; p < np; p++) {
            int hl = f.getInt(at), rows = Math.max(1, Math.min(1024, f.getShort(at + 5) & 0xFFFF)), size = f.getShort(at + 7) & 0xFFFF, q = at + hl, end = q + size;
            pats[p] = new Cell[rows][channels];
            for (Cell[] row : pats[p]) for (int c = 0; c < channels; c++) {
                Cell x = row[c] = new Cell();
                if (q >= end) continue;
                int m = d[q] & 255, note = 0, vol = 0, fx = 0, par = 0;
                if ((m & 128) != 0) q++; else m = 31;
                if ((m & 1) != 0) note = d[q++] & 255;
                if ((m & 2) != 0) x.ins = d[q++] & 255;
                if ((m & 4) != 0) vol = d[q++] & 255;
                if ((m & 8) != 0) fx = d[q++] & 255;
                if ((m & 16) != 0) par = d[q++] & 255;
                x.note = note == 97 ? OFF : note > 0 && note < 97 ? note + 12 : 0;
                amiga(x, fx, par, true);
                if (vol >= 0x10 && vol <= 0x50) x.vol = vol - 0x10;
                else if (vol >= 0xF0 && x.fx == 0) { x.fx = 'G'; x.p = (vol & 15) * 16; }
                else if (vol >= 0x60 && vol < 0x80 && x.fx == 0) { x.fx = 'D'; x.p = vol < 0x70 ? vol & 15 : (vol & 15) << 4; }
                else if (vol >= 0x80 && vol < 0xA0 && x.fx == 0) { x.fx = 'd'; x.p = vol < 0x90 ? -(vol & 15) : vol & 15; }
            }
            at = end;
        }
        instruments = true;
        ins = new Ins[ni + 1];
        List<Smp> all = new ArrayList<>(List.of(new Smp()));
        for (int i = 1; i <= ni && at + 29 <= d.length; i++) {
            Ins x = ins[i] = new Ins();
            int size = f.getInt(at), c = f.getShort(at + 27) & 0xFFFF, base = all.size();
            x.name = str(d, at + 4, 22);
            if (c > 0) {
                for (int k = 0; k < 96; k++) x.map[k + 12] = base + (d[at + 33 + k] & 255);
                int pts = Math.min(12, d[at + 225] & 255), type = d[at + 233];
                x.x = new int[pts]; x.y = new int[pts];
                for (int k = 0; k < pts; k++) { x.x[k] = f.getShort(at + 129 + k * 4); x.y[k] = f.getShort(at + 131 + k * 4); }
                x.env = (type & 1) != 0 && pts > 0; x.sus = (type & 2) != 0; x.loop = (type & 4) != 0;
                x.s = d[at + 227]; x.ls = d[at + 228]; x.le = d[at + 229];
                x.fade = f.getShort(at + 239) & 0xFFFF;
            }
            int sh = c > 0 ? Math.max(40, f.getInt(at + 29)) : 40, q = at + size, data = q + c * sh;
            for (int k = 0; k < c; k++, q += sh) {
                Smp s = new Smp();
                all.add(s);
                if (q + 40 > d.length) continue;
                int len = f.getInt(q), ls = f.getInt(q + 4), ll = f.getInt(q + 8), t = d[q + 14];
                boolean wide = (t & 16) != 0;
                s.name = str(d, q + 18, 22);
                s.vol = Math.min(64, d[q + 12] & 255);
                s.c5 = 8363 * Math.pow(2, (d[q + 16] + d[q + 13] / 128.0) / 12);
                s.d = data < d.length ? pcm(d, data, wide ? len / 2 : len, wide, true, true) : new float[0];
                s.from = wide ? ls / 2 : ls; s.to = Math.min(s.d.length, s.from + (wide ? ll / 2 : ll));
                s.loop = (t & 3) != 0 && s.to - s.from > 1; s.ping = (t & 3) == 2;
                data += len;
            }
            at = data;
        }
        smps = all.toArray(new Smp[0]);
    }

    private static void letters(Cell x, int cmd, int p, boolean s3m) {
        if (cmd < 1 || cmd > 26) return;
        x.fx = (char) ('A' + cmd - 1);
        x.p = p;
        switch (x.fx) {
            case 'C' -> { if (s3m) x.p = (p >> 4) * 10 + (p & 15); }
            case 'E', 'F' -> { if (p >= 0xF0) { x.fx = Character.toLowerCase(x.fx); x.p = p & 15; } else if (p >= 0xE0) { x.fx = x.fx == 'E' ? 'x' : 'y'; x.p = p & 15; } }
            case 'D' -> { if ((p & 15) == 15 && p > 15) { x.fx = 'd'; x.p = p >> 4; } else if (p >> 4 == 15 && (p & 15) != 0) { x.fx = 'd'; x.p = -(p & 15); } }
            case 'Q' -> x.p = p & 15;
            case 'V' -> x.p = s3m ? p : p / 2;
            default -> { }
        }
    }

    private void s3m(byte[] d, ByteBuffer f) {
        title = str(d, 0, 28);
        int no = f.getShort(0x20), ni = f.getShort(0x22), np = f.getShort(0x24);
        boolean signed = f.getShort(0x2A) == 1;
        global = Math.min(64, d[0x30] & 255);
        speed = Math.max(1, d[0x31] & 255);
        tempo = Math.max(32, d[0x32] & 255);
        channels = 32;
        order = new int[no];
        for (int i = 0; i < no; i++) order[i] = d[0x60 + i] & 255;
        smps = new Smp[ni + 1];
        for (int i = 1; i <= ni; i++) {
            Smp s = smps[i] = new Smp();
            int h = (f.getShort(0x60 + no + (i - 1) * 2) & 0xFFFF) * 16;
            if (h == 0 || h + 0x50 > d.length || d[h] != 1) continue;
            int len = f.getInt(h + 0x10), fl = d[h + 0x1F], at = ((d[h + 0xD] & 255) << 16 | f.getShort(h + 0xE) & 0xFFFF) * 16;
            s.name = str(d, h + 0x30, 28);
            s.vol = Math.min(64, d[h + 0x1C] & 255);
            s.c5 = Math.max(100, f.getInt(h + 0x20));
            s.d = at < d.length ? pcm(d, at, len, (fl & 4) != 0, signed, false) : new float[0];
            s.from = f.getInt(h + 0x14); s.to = Math.min(s.d.length, f.getInt(h + 0x18));
            s.loop = (fl & 1) != 0 && s.to - s.from > 1;
        }
        pats = new Cell[np][64][channels];
        for (int p = 0; p < np; p++) {
            for (Cell[] row : pats[p]) for (int c = 0; c < channels; c++) row[c] = new Cell();
            int q = (f.getShort(0x60 + no + ni * 2 + p * 2) & 0xFFFF) * 16;
            if (q == 0) continue;
            q += 2;
            for (int row = 0; row < 64 && q < d.length; ) {
                int m = d[q++] & 255;
                if (m == 0) { row++; continue; }
                Cell x = pats[p][row][m & 31];
                if ((d[0x40 + (m & 31)] & 255) >= 16) x = new Cell(); // switched off, or an AdLib channel
                if ((m & 32) != 0) { int note = d[q++] & 255; x.ins = d[q++] & 255; x.note = note == 254 ? CUT : note < 254 ? (note >> 4) * 12 + (note & 15) + 13 : 0; }
                if ((m & 64) != 0) { int v = d[q++] & 255; if (v <= 64) x.vol = v; }
                if ((m & 128) != 0) { int c = d[q++] & 255, v = d[q++] & 255; letters(x, c, v, true); }
            }
        }
    }

    private void it(byte[] d, ByteBuffer f) {
        title = str(d, 4, 26);
        int no = f.getShort(0x20), ni = f.getShort(0x22), ns = f.getShort(0x24), np = f.getShort(0x26), cmwt = f.getShort(0x2A), flags = f.getShort(0x2C), at = 0xC0 + no;
        instruments = (flags & 4) != 0;
        linear = (flags & 8) != 0;
        global = Math.min(128, d[0x30] & 255) / 2;
        speed = Math.max(1, d[0x32] & 255);
        tempo = Math.max(32, d[0x33] & 255);
        channels = 64;
        order = new int[no];
        for (int i = 0; i < no; i++) order[i] = d[0xC0 + i] & 255;
        ins = new Ins[ni + 1];
        for (int i = 1; i <= ni && instruments; i++) {
            Ins x = ins[i] = new Ins();
            int h = f.getInt(at + (i - 1) * 4);
            x.name = str(d, h + 0x20, 26);
            x.key = new int[120];
            for (int k = 0; k < 120; k++) { x.key[k] = d[h + 0x40 + k * 2] & 255; x.map[k] = d[h + 0x41 + k * 2] & 255; }
            if (cmwt < 0x200) { x.fade = (f.getShort(h + 0x18) & 0xFFFF) * 64; continue; }
            x.fade = (f.getShort(h + 0x14) & 0xFFFF) * 32;
            int e = h + 0x130, fl = d[e], pts = Math.min(25, d[e + 1] & 255);
            x.x = new int[pts]; x.y = new int[pts];
            for (int k = 0; k < pts; k++) { x.y[k] = d[e + 6 + k * 3]; x.x[k] = f.getShort(e + 7 + k * 3); }
            x.env = (fl & 1) != 0 && pts > 0; x.loop = (fl & 2) != 0; x.sus = (fl & 4) != 0;
            x.ls = d[e + 2]; x.le = d[e + 3]; x.s = d[e + 5];
        }
        smps = new Smp[ns + 1];
        for (int i = 1; i <= ns; i++) {
            Smp s = smps[i] = new Smp();
            int h = f.getInt(at + ni * 4 + (i - 1) * 4), fl = d[h + 0x12], len = f.getInt(h + 0x30), q = f.getInt(h + 0x48), cvt = d[h + 0x2E];
            s.name = str(d, h + 0x14, 26);
            if ((fl & 1) == 0 || len <= 0 || q >= d.length) continue;
            s.gain = Math.min(64, d[h + 0x11] & 255) / 64.0;
            s.vol = Math.min(64, d[h + 0x13] & 255);
            s.c5 = Math.max(100, f.getInt(h + 0x3C));
            s.d = (fl & 8) != 0 ? squeezed(d, q, Math.min(len, 30_000_000), (fl & 2) != 0, (cvt & 4) != 0) : pcm(d, q, len, (fl & 2) != 0, (cvt & 1) != 0, (cvt & 4) != 0);
            boolean sus = (fl & 32) != 0;
            s.from = f.getInt(h + (sus ? 0x40 : 0x34)); s.to = Math.min(s.d.length, f.getInt(h + (sus ? 0x44 : 0x38)));
            s.loop = (fl & 48) != 0 && s.to - s.from > 1; s.ping = (fl & (sus ? 128 : 64)) != 0;
        }
        pats = new Cell[np][][];
        for (int p = 0; p < np; p++) {
            int q = f.getInt(at + (ni + ns) * 4 + p * 4), rows = q == 0 ? 64 : Math.max(1, Math.min(1024, f.getShort(q + 2)));
            pats[p] = new Cell[rows][channels];
            for (Cell[] row : pats[p]) for (int c = 0; c < channels; c++) row[c] = new Cell();
            if (q == 0) continue;
            int end = Math.min(d.length, q + 8 + (f.getShort(q) & 0xFFFF));
            q += 8;
            int[] mask = new int[64], ln = new int[64], li = new int[64], lv = new int[64], lc = new int[64], lp = new int[64];
            for (int row = 0; row < rows && q < end; ) {
                int m = d[q++] & 255;
                if (m == 0) { row++; continue; }
                int c = m - 1 & 63;
                if ((m & 128) != 0) mask[c] = d[q++] & 255;
                int k = mask[c];
                Cell x = pats[p][row][c];
                if ((k & 1) != 0) ln[c] = d[q++] & 255;
                if ((k & 2) != 0) li[c] = d[q++] & 255;
                if ((k & 4) != 0) lv[c] = d[q++] & 255;
                if ((k & 8) != 0) { lc[c] = d[q++] & 255; lp[c] = d[q++] & 255; }
                if ((k & 0x11) != 0) x.note = ln[c] < 120 ? ln[c] + 1 : ln[c] == 254 ? CUT : OFF;
                if ((k & 0x22) != 0) x.ins = li[c];
                if ((k & 0x88) != 0) letters(x, lc[c], lp[c], false);
                if ((k & 0x44) != 0) {
                    int v = lv[c];
                    if (v <= 64) x.vol = v;
                    else if (x.fx == 0) {
                        if (v < 75) { x.fx = 'd'; x.p = v - 65; } else if (v < 85) { x.fx = 'd'; x.p = 75 - v; } else if (v < 95) { x.fx = 'D'; x.p = v - 85 << 4; } else if (v < 105) { x.fx = 'D'; x.p = v - 95; }
                        else if (v >= 193 && v < 203) { x.fx = 'G'; x.p = new int[]{0, 1, 4, 8, 16, 32, 64, 96, 128, 255}[v - 193]; }
                    }
                }
            }
        }
    }
    /** Impulse Tracker's packed samples: differences in as few bits as they fit, in blocks of 32 KB. */
    private static float[] squeezed(byte[] d, int at, int len, boolean wide, boolean twice) {
        float[] o = new float[len];
        int full = wide ? 17 : 9, blk = wide ? 0x4000 : 0x8000;
        for (int done = 0; done < len && at + 2 <= d.length; ) {
            int size = d[at] & 255 | (d[at + 1] & 255) << 8, n = Math.min(blk, len - done), width = full, d1 = 0, d2 = 0;
            long bit = (at + 2) * 8L, end = Math.min(d.length, at + 2 + size) * 8L;
            at += 2 + size;
            for (int i = 0; i < n; ) {
                if (bit + width > end) break;
                int v = 0;
                for (int k = 0; k < width; k++, bit++) v |= (d[(int) (bit >> 3)] >> (bit & 7) & 1) << k;
                if (width < 7) {
                    if (v == 1 << width - 1) { int g = 0, bits = wide ? 4 : 3; if (bit + bits > end) break; for (int k = 0; k < bits; k++, bit++) g |= (d[(int) (bit >> 3)] >> (bit & 7) & 1) << k; g++; width = g < width ? g : g + 1; continue; }
                } else if (width < full) {
                    int border = (wide ? 0xFFFF : 0xFF) >> full - width, low = border - (wide ? 8 : 4);
                    if (v > low && v <= low + (wide ? 16 : 8)) { v -= low; width = v < width ? v : v + 1; continue; }
                } else if ((v & 1 << full - 1) != 0) { width = (v & 255) + 1; if (width > full) break; continue; }
                int x = width < (wide ? 16 : 8) ? v << 32 - width >> 32 - width : wide ? (short) v : (byte) v;
                d1 = wide ? (short) (d1 + x) : (byte) (d1 + x);
                d2 = wide ? (short) (d2 + d1) : (byte) (d2 + d1);
                o[done + i++] = (twice ? d2 : d1) / (wide ? 32768f : 128f);
            }
            done += n;
        }
        return o;
    }

    // ---------------------------------------------------------------- playing

    private static final class Ch {
        Smp s; Ins in; int inst, vol, memD, memE, memF, memG, memH, memO, memQ, vib, cut = -1, delay = -1, loopRow, loops, arp, envAt;
        double at, pitch, goal; boolean on, off, back; double fade = 1; Cell late;
        double[] open; // the note being written down
    }
    private double slide(double pitch, double by) { // by > 0 goes up
        if (linear) return pitch + by / 16;
        double per = 428 * Math.pow(2, (60 - pitch) / 12) - by;
        return 60 - 12 * Math.log(Math.max(20, per) / 428) / Math.log(2);
    }

    private byte[] play(Draft d) {
        float[] out = new float[RATE * 60];
        Ch[] ch = new Ch[channels];
        for (int i = 0; i < channels; i++) ch[i] = new Ch();
        Map<String, List<double[]>> played = new LinkedHashMap<>(); // instrument: time, length, pitch, loudness
        Map<String, Smp> sounds = new LinkedHashMap<>();
        double now = 0;
        Set<Long> been = new HashSet<>();
        int spd = speed, tmp = tempo, gv = global;
        double lastBpm = 0;
        song:
        for (int o = 0, row = 0; o < order.length; ) {
            int p = order[o];
            if (p >= pats.length || pats[p] == null) { if (p == 255 && !(linear && ins != null && p < pats.length)) break; o++; row = 0; continue; }
            if (row >= pats[p].length) row = 0;
            boolean looping = false;
            for (Ch c : ch) looping |= c.loops > 0;
            if (!looping && !been.add((long) o << 20 | row)) break;
            Cell[] cells = pats[p][row];
            int nextO = o, nextRow = row + 1, extra = 0;
            for (Cell x : cells) if (x.fx == 'S' && x.p >> 4 == 14) extra = Math.max(extra, x.p & 15);
            for (Cell x : cells) if (x.fx == 'A' && x.p > 0) spd = x.p; else if (x.fx == 'T' && x.p >= 32) tmp = x.p; else if (x.fx == 'V') gv = Math.min(64, x.p);
            double bpm = tmp * 24.0 / (spd * 4); // four rows are a beat
            if (Math.abs(bpm - lastBpm) > .01 && bpm > 20) { d.song.timing.add(new double[]{now, bpm}); lastBpm = bpm; }
            for (int i = 0; i < channels; i++) {
                Ch c = ch[i];
                Cell x = cells[i];
                c.cut = c.delay = -1;
                c.arp = 0;
                if (x.fx == 'S') {
                    int v = x.p & 15;
                    switch (x.p >> 4) { case 12 -> c.cut = v; case 13 -> { if (v > 0) { c.delay = v; c.late = x; } } case 15 -> c.cut = OFF + v; case 11 -> { if (v == 0) c.loopRow = row; else if (c.loops == 0) { c.loops = v; nextRow = c.loopRow; } else if (--c.loops > 0) nextRow = c.loopRow; } default -> { } }
                }
                if (c.delay < 0) strike(c, x, now, played, sounds);
                switch (x.fx) {
                    case 'B' -> { nextO = x.p; nextRow = 0; if (x.p <= o && x.p < order.length && been.contains((long) x.p << 20)) nextO = order.length; }
                    case 'C' -> { if (nextO == o) nextO = o + 1; nextRow = x.p; }
                    case 'f' -> c.pitch = slide(c.pitch, x.p);
                    case 'e' -> c.pitch = slide(c.pitch, -x.p);
                    case 'y' -> c.pitch = slide(c.pitch, x.p / 4.0);
                    case 'x' -> c.pitch = slide(c.pitch, -x.p / 4.0);
                    case 'd' -> c.vol = Math.max(0, Math.min(64, c.vol + x.p));
                    case 'D', 'K', 'L' -> { if (x.p != 0) c.memD = x.p; }
                    case 'E' -> { if (x.p != 0) c.memE = x.p; }
                    case 'F' -> { if (x.p != 0) c.memF = x.p; }
                    case 'G' -> { if (x.p != 0) c.memG = x.p; }
                    case 'H' -> { if (x.p >> 4 != 0) c.memH = c.memH & 15 | x.p & 0xF0; if ((x.p & 15) != 0) c.memH = c.memH & 0xF0 | x.p & 15; }
                    case 'Q' -> { if (x.p != 0) c.memQ = x.p; }
                    default -> { }
                }
            }
            int ticks = spd * (1 + extra);
            for (int t = 0; t < ticks; t++) {
                int n0 = (int) (now * RATE / 1000), n1 = (int) ((now + 2500.0 / tmp) * RATE / 1000);
                if (n1 >= RATE * 720) break song;
                if (n1 + 2 >= out.length) out = Arrays.copyOf(out, Math.max(n1 + 2, out.length * 2));
                for (int i = 0; i < channels; i++) {
                    Ch c = ch[i];
                    Cell x = cells[i];
                    if (t == c.delay && c.late != null) { strike(c, c.late, now, played, sounds); c.late = null; }
                    if (t == c.cut) c.vol = 0;
                    if (c.cut >= OFF && t == c.cut - OFF) { c.off = true; }
                    double bend = 0;
                    if (t % spd != 0) switch (x.fx) {
                        case 'D' -> c.vol = Math.max(0, Math.min(64, c.vol + (c.memD >> 4 != 0 ? c.memD >> 4 : -(c.memD & 15))));
                        case 'E' -> c.pitch = slide(c.pitch, -c.memE);
                        case 'F' -> c.pitch = slide(c.pitch, c.memF);
                        case 'G' -> glide(c, c.memG);
                        case 'L' -> { glide(c, c.memG); c.vol = Math.max(0, Math.min(64, c.vol + (c.memD >> 4 != 0 ? c.memD >> 4 : -(c.memD & 15)))); }
                        case 'K' -> c.vol = Math.max(0, Math.min(64, c.vol + (c.memD >> 4 != 0 ? c.memD >> 4 : -(c.memD & 15))));
                        case 'Q' -> { if (c.memQ > 0 && t % c.memQ == 0) { c.at = 0; c.back = false; } }
                        default -> { }
                    }
                    if (x.fx == 'H' || x.fx == 'K') { bend = Math.sin(c.vib * Math.PI / 32) * (c.memH & 15) * .11; if (t % spd != 0) c.vib = c.vib + (c.memH >> 4) & 63; }
                    if (x.fx == 'J') bend = new int[]{0, x.p >> 4, x.p & 15}[t % spd % 3];
                    if (c.on && c.s != null) voice(c, out, n0, n1, bend, gv);
                    if (c.on && c.in != null) envelope(c);
                    if (c.open != null && (!c.on || c.vol == 0 || c.off)) { c.open[1] = now - c.open[0]; c.open = null; }
                }
                now += 2500.0 / tmp;
            }
            if (nextO != o) { o = nextO; row = nextRow; for (Ch c : ch) { c.loopRow = 0; c.loops = 0; } } else if (nextRow >= pats[p].length) { o++; row = 0; for (Ch c : ch) { c.loopRow = 0; c.loops = 0; } } else row = nextRow;
        }
        for (Ch c : ch) if (c.open != null) c.open[1] = now - c.open[0];
        if (played.isEmpty()) throw new IllegalArgumentException("there's no music in it");
        parts(d, played, sounds);
        int n = (int) Math.min(out.length, now * RATE / 1000 + 1);
        float top = .05f;
        for (int i = 0; i < n; i++) top = Math.max(top, Math.abs(out[i]));
        ByteBuffer w = ByteBuffer.allocate(44 + n * 2).order(ByteOrder.LITTLE_ENDIAN);
        w.put("RIFF".getBytes()).putInt(36 + n * 2).put("WAVEfmt ".getBytes()).putInt(16).putShort((short) 1).putShort((short) 1).putInt(RATE).putInt(RATE * 2).putShort((short) 2).putShort((short) 16).put("data".getBytes()).putInt(n * 2);
        for (int i = 0; i < n; i++) w.putShort((short) (out[i] / top * 29000));
        return w.array();
    }

    private void glide(Ch c, double by) { if (c.pitch < c.goal) c.pitch = Math.min(c.goal, slide(c.pitch, by)); else c.pitch = Math.max(c.goal, slide(c.pitch, -by)); }

    private void strike(Ch c, Cell x, double now, Map<String, List<double[]>> played, Map<String, Smp> sounds) {
        if (x.ins > 0) c.inst = x.ins;
        if (x.note == CUT) { c.on = false; }
        else if (x.note == OFF) { c.off = true; if (c.in == null || !c.in.env && c.in.fade == 0) c.on = false; }
        else {
            Ins in = instruments && c.inst < ins.length ? ins[c.inst] : null;
            int key = x.note > 0 ? x.note - 1 : -1, id = !instruments ? c.inst : in == null || key < 0 ? -1 : in.map[key];
            Smp s = id > 0 && id < smps.length ? smps[id] : null;
            if (key >= 0) {
                int k = in != null && in.key != null ? in.key[key] : key;
                if ((x.fx == 'G' || x.fx == 'L') && c.on && c.s != null) c.goal = k;
                else if (s != null && s.d.length > 0) {
                    c.s = s; c.in = in; c.pitch = c.goal = k; c.at = 0; c.on = true; c.off = c.back = false; c.fade = 1; c.envAt = 0; c.vib = 0;
                    if (x.fx == 'O') { if (x.p != 0) c.memO = x.p; c.at = Math.min(c.memO * 256.0, s.d.length - 1); }
                    if (c.open != null) c.open[1] = now - c.open[0];
                    String name = (instruments ? "i" + c.inst + "/" : "") + id;
                    c.open = new double[]{now, 100, k, (x.vol >= 0 ? x.vol : x.ins > 0 ? s.vol : c.vol) / 64.0};
                    if (c.open[3] > .05) played.computeIfAbsent(name, q -> new ArrayList<>()).add(c.open);
                    if (sounds.putIfAbsent(name, s) == null && in != null && !in.name.isBlank() && s.name.isBlank()) s.name = in.name;
                } else c.on = false;
            }
            if (x.ins > 0 && c.s != null) { c.vol = c.s.vol; c.fade = 1; if (key >= 0) c.off = false; }
        }
        if (x.vol >= 0) c.vol = x.vol;
    }

    private static double env(Ch c) {
        Ins e = c.in;
        if (e == null || !e.env) return 1;
        int k = 0;
        while (k + 1 < e.x.length && e.x[k + 1] <= c.envAt) k++;
        double v = e.y[k];
        if (k + 1 < e.x.length && e.x[k + 1] > e.x[k]) v += (e.y[k + 1] - e.y[k]) * (c.envAt - e.x[k]) / (double) (e.x[k + 1] - e.x[k]);
        return Math.max(0, Math.min(1, v / 64));
    }
    private static void envelope(Ch c) {
        Ins e = c.in;
        if (e.env) {
            if (e.sus && !c.off && e.s >= 0 && e.s < e.x.length && c.envAt == e.x[e.s]) return;
            c.envAt++;
            if (e.loop && e.le < e.x.length && e.ls <= e.le && e.ls >= 0 && c.envAt > e.x[e.le]) c.envAt = e.x[e.ls];
            else if (c.envAt > e.x[e.x.length - 1]) { c.envAt = e.x[e.x.length - 1]; if (e.y[e.x.length - 1] == 0) c.on = false; }
        }
        if (c.off) { c.fade -= e.fade / 32768.0; if (c.fade <= 0) c.on = false; if (!e.env && e.fade == 0) c.on = false; }
    }

    private static void voice(Ch c, float[] out, int n0, int n1, double bend, int gv) {
        Smp s = c.s;
        double step = s.c5 * Math.pow(2, (c.pitch + bend - 60) / 12) / RATE;
        float vol = (float) (c.vol / 64.0 * s.gain * env(c) * c.fade * gv / 64);
        float[] d = s.d;
        for (int i = n0; i < n1; i++) {
            if (s.loop) {
                int len = s.to - s.from;
                if (!c.back && c.at >= s.to) { if (s.ping) { c.back = true; c.at = Math.max(s.from, 2.0 * s.to - c.at - 1); } else c.at = s.from + (c.at - s.from) % len; }
                else if (c.back && c.at <= s.from) { c.back = false; c.at = Math.min(s.to - 1, 2.0 * s.from - c.at); }
            } else if (c.at >= d.length) { c.on = false; return; }
            int k = Math.max(0, (int) c.at);
            if (k >= d.length) k = d.length - 1;
            int next = k + 1 < (s.loop ? s.to : d.length) ? k + 1 : s.loop && !s.ping ? s.from : k;
            float a = d[k], fr = (float) (c.at - k);
            out[i] += (a + (d[next] - a) * fr) * vol;
            c.at += c.back ? -step : step;
        }
    }

    // ---------------------------------------------------------------- the chart

    private static void parts(Draft d, Map<String, List<double[]>> played, Map<String, Smp> sounds) {
        SynthTrack drums = new SynthTrack();
        drums.drums = true;
        int k = 0;
        for (Map.Entry<String, List<double[]>> e : played.entrySet()) {
            Smp s = sounds.get(e.getKey());
            String low = s.name.toLowerCase(Locale.ROOT);
            long pitches = e.getValue().stream().mapToInt(n -> (int) n[2]).distinct().count();
            int kit = low.matches(".*(kick|bassdr|bass dr|\\bbd).*") ? 36 : low.matches(".*(snare|clap|\\bsd|rim).*") ? 38 : low.matches(".*(hat|\\bhh|shaker|ride|tamb).*") ? 42 : low.matches(".*(crash|cymb).*") ? 49 : low.matches(".*(tom|conga|bongo|perc|drum).*") ? 45 : -1;
            if (kit < 0 && !s.loop && pitches <= 2 && s.d.length / s.c5 < 1.2) { // a short sound that's always the same: how bright it is tells which drum
                int cross = 0, n = Math.min(s.d.length, 6000);
                for (int i = 1; i < n; i++) if (s.d[i] >= 0 != s.d[i - 1] >= 0) cross++;
                double hz = cross / 2.0 / Math.max(1, n) * s.c5;
                kit = hz < 250 ? 36 : hz < 1800 ? 38 : 42;
            }
            if (kit > 0) { for (double[] n : e.getValue()) drums.notes.add(new double[]{n[0], 60, kit, n[3]}); continue; }
            double mean = e.getValue().stream().mapToDouble(n -> n[2]).average().orElse(60) + 12 * Math.log(s.c5 / 8363) / Math.log(2);
            SynthTrack t = new SynthTrack();
            t.notes.addAll(e.getValue());
            String[][] by = {{"bass", "bass_guitar"}, {"piano", "piano"}, {"guit", "electric_guitar"}, {"gtr", "electric_guitar"}, {"string", "violin"}, {"flute", "flute"}, {"organ", "organ"}, {"bell", "xylophone"}, {"brass", "trumpet"}, {"sax", "saxophone"}, {"harp", "harp"}, {"voice", "microphone"}, {"choir", "microphone"}, {"vocal", "microphone"}};
            String inst = null;
            for (String[] x : by) if (inst == null && low.contains(x[0])) inst = x[1];
            if (inst == null) inst = mean < 46 ? "bass_guitar" : k % 3 == 2 ? "launchpad" : "keytar";
            Charter.partFrom(d.song, t, inst.equals("bass_guitar") ? "Bass" : "Voice " + ++k, inst);
        }
        if (!drums.notes.isEmpty()) Charter.partFrom(d.song, drums, "Drums", "drum_kit");
    }
    private Tracker() {}
}
