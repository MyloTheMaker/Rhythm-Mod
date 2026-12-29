package dev.rhythmmod.client;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.rhythmmod.RhythmMod;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URI;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import net.minecraft.client.Minecraft;

/** Song sites that let programs search them and hand out their files without an account. Nothing here runs until you open the browser in the song menu. */
final class Online {
    record FileInfo(String name, String url, long size, String note) {}
    static final class Item {
        String id = "", title = "", by = "", info = "", page = "";
        boolean mature;
        /** null = ask the site first */
        List<FileInfo> files;
    }
    record Page(List<Item> items, boolean more) {}

    abstract static class Site {
        final String name, about, home;
        /** hosts files may come from, redirects included */
        final List<String> hosts;
        Site(String name, String about, String home, String... hosts) { this.name = name; this.about = about; this.home = home; this.hosts = List.of(hosts); }
        /** page counts from 0; q may be empty */
        abstract Page search(String q, int page) throws Exception;
        List<FileInfo> files(Item i) throws Exception { return i.files; }
    }

    private static final ExecutorService WORK = Executors.newSingleThreadExecutor(r -> { Thread t = new Thread(r, "Rhythm Mod browser"); t.setDaemon(true); return t; });
    interface Task<T> { T run() throws Exception; }
    /** Away from the game, then back in it with the answer or the reason there is none. */
    static <T> void ask(Task<T> t, java.util.function.BiConsumer<T, String> then) {
        WORK.execute(() -> {
            T out = null;
            String err = null;
            try { out = t.run(); } catch (Throwable e) { RhythmMod.LOG.warn("Song browser: {}", e.toString()); err = e instanceof java.net.UnknownHostException ? "Can't reach the site. Are you online?" : e instanceof java.net.SocketTimeoutException ? "The site takes too long to answer" : e.getMessage() == null ? e.toString() : e.getMessage(); }
            T o = out;
            String s = err;
            Minecraft.getInstance().execute(() -> then.accept(o, s));
        });
    }

    // ---------------------------------------------------------------- asking

    private static String enc(String s) { return URLEncoder.encode(s, StandardCharsets.UTF_8); }
    private static HttpURLConnection open(String url, List<String> hosts) throws IOException {
        URI u = URI.create(url);
        String h = u.getHost() == null ? "" : u.getHost().toLowerCase(Locale.ROOT);
        if (!"https".equals(u.getScheme()) || hosts.stream().noneMatch(x -> h.equals(x) || h.endsWith("." + x))) throw new IOException("the site sent us somewhere else (" + h + "), so nothing was downloaded");
        HttpURLConnection c = (HttpURLConnection) u.toURL().openConnection();
        c.setInstanceFollowRedirects(false);
        c.setConnectTimeout(12000);
        c.setReadTimeout(30000);
        c.setRequestProperty("User-Agent", "RhythmMod (Minecraft mod; github.com/MyloTheMaker/Rhythm-Mod)");
        return c;
    }
    private static HttpURLConnection follow(String url, List<String> hosts) throws IOException {
        for (int hop = 0; hop < 6; hop++) {
            HttpURLConnection c = open(url, hosts);
            int code = c.getResponseCode();
            if (code / 100 != 3) { check(code); return c; }
            String to = c.getHeaderField("Location");
            c.disconnect();
            if (to == null) break;
            url = URI.create(url).resolve(to.replace(" ", "%20")).toString();
        }
        throw new IOException("the site keeps sending us around");
    }
    private static void check(int code) throws IOException {
        if (code == 200) return;
        throw new IOException(code == 429 ? "The site asks to slow down. Try again in a minute." : code == 404 ? "The site doesn't have that any more" : code == 403 ? "The site doesn't allow that" : "The site has a problem (error " + code + ")");
    }
    private static JsonElement json(HttpURLConnection c) throws IOException {
        try (InputStream in = c.getInputStream()) { return JsonParser.parseString(new String(in.readNBytes(12 << 20), StandardCharsets.UTF_8)); }
        catch (com.google.gson.JsonParseException e) { throw new IOException("The site sent something unreadable"); }
    }
    private static JsonElement get(Site s, String url) throws IOException { return json(follow(url, s.hosts)); }

    private static JsonObject obj(JsonElement e) { return e != null && e.isJsonObject() ? e.getAsJsonObject() : new JsonObject(); }
    private static JsonArray arr(JsonObject o, String k) { JsonElement e = o.get(k); return e != null && e.isJsonArray() ? e.getAsJsonArray() : new JsonArray(); }
    private static String str(JsonObject o, String k) { JsonElement e = o.get(k); return e != null && e.isJsonPrimitive() ? e.getAsString() : ""; }
    private static double num(JsonObject o, String k) { try { JsonElement e = o.get(k); return e != null && e.isJsonPrimitive() ? e.getAsDouble() : 0; } catch (NumberFormatException e) { return 0; } }
    static String size(long b) { return b <= 0 ? "" : b < 1 << 20 ? Math.max(1, b >> 10) + " KB" : b < 1L << 30 ? String.format(Locale.ROOT, "%.1f MB", b / 1048576.0) : String.format(Locale.ROOT, "%.2f GB", b / 1073741824.0); }
    private static String time(double sec) { return sec <= 0 ? "" : String.format("%d:%02d", (int) sec / 60, (int) sec % 60); }
    private static String join(String... p) { StringBuilder s = new StringBuilder(); for (String x : p) if (x != null && !x.isBlank()) s.append(s.isEmpty() ? "" : "   ").append(x); return s.toString(); }

    // ---------------------------------------------------------------- the sites

    private static final class GameBanana extends Site {
        private final String wanted;
        private int game;
        GameBanana(String name, String about, String home, int game, String wanted) { super(name, about, home, "gamebanana.com"); this.game = game; this.wanted = wanted; }
        @Override Page search(String q, int page) throws Exception {
            String api = "https://gamebanana.com/apiv11";
            if (game == 0) for (JsonElement e : arr(obj(get(this, api + "/Util/Search/Results?_sModelName=Game&_sOrder=best_match&_sSearchString=" + enc(wanted) + "&_nPage=1")), "_aRecords")) if (str(obj(e), "_sName").equalsIgnoreCase(wanted)) { game = (int) num(obj(e), "_idRow"); break; }
            if (game == 0) throw new IOException("GameBanana doesn't list " + wanted + " right now");
            JsonObject o = obj(get(this, q.length() < 3 ? api + "/Game/" + game + "/Subfeed?_nPage=" + (page + 1) + "&_sSort=default&_csvModelInclusions=Mod"
                : api + "/Util/Search/Results?_sModelName=Mod&_sOrder=best_match&_idGameRow=" + game + "&_sSearchString=" + enc(q) + "&_csvFields=" + enc("name,description,article,attribs,studio,owner,credits") + "&_nPage=" + (page + 1)));
            List<Item> l = new ArrayList<>();
            for (JsonElement e : arr(o, "_aRecords")) {
                JsonObject r = obj(e);
                if (r.has("_sModelName") && !str(r, "_sModelName").equals("Mod")) continue;
                Item i = new Item();
                i.id = String.valueOf((long) num(r, "_idRow"));
                i.title = str(r, "_sName");
                i.by = str(obj(r.get("_aSubmitter")), "_sName");
                i.page = str(r, "_sProfileUrl");
                i.mature = "true".equals(str(r, "_bHasContentRatings"));
                String kind = str(obj(r.get("_aSubCategory")), "_sName");
                i.info = join(kind.isEmpty() ? str(obj(r.get("_aRootCategory")), "_sName") : kind, (int) num(r, "_nLikeCount") + " likes");
                l.add(i);
            }
            return new Page(l, !"true".equals(str(obj(o.get("_aMetadata")), "_bIsComplete")) && !l.isEmpty());
        }
        @Override List<FileInfo> files(Item i) throws Exception {
            List<FileInfo> l = new ArrayList<>();
            for (JsonElement e : arr(obj(get(this, "https://gamebanana.com/apiv11/Mod/" + Long.parseLong(i.id) + "/ProfilePage")), "_aFiles")) { JsonObject f = obj(e); l.add(new FileInfo(str(f, "_sFile"), str(f, "_sDownloadUrl"), (long) num(f, "_nFilesize"), str(f, "_sDescription"))); }
            return l;
        }
    }

    private static final class BeatSaver extends Site {
        BeatSaver() { super("Beat Saber", "Maps from BeatSaver", "https://beatsaver.com", "beatsaver.com"); }
        @Override Page search(String q, int page) throws Exception {
            String order = q.isBlank() ? "Rating" : "Relevance";
            List<Item> l = new ArrayList<>();
            for (JsonElement e : arr(obj(get(this, "https://api.beatsaver.com/search/text/" + page + "?q=" + enc(q) + "&order=" + order + "&sortOrder=" + order)), "docs")) {
                JsonObject d = obj(e), m = obj(d.get("metadata"));
                JsonArray v = arr(d, "versions");
                if (v.isEmpty() || "true".equals(str(d, "nsfw"))) continue;
                Item i = new Item();
                i.id = str(d, "id");
                i.title = str(m, "songName").isBlank() ? str(d, "name") : str(m, "songName");
                i.by = str(m, "songAuthorName");
                JsonObject last = obj(v.get(v.size() - 1));
                i.info = join("map by " + str(m, "levelAuthorName"), time(num(m, "duration")), Math.round(num(m, "bpm")) + " BPM", arr(last, "diffs").size() + " charts");
                i.page = "https://beatsaver.com/maps/" + i.id;
                i.files = List.of(new FileInfo(i.id + ".zip", str(last, "downloadURL"), 0, ""));
                l.add(i);
            }
            return new Page(l, l.size() >= 15);
        }
    }

    private static final class Encore extends Site {
        Encore() { super("Clone Hero", "Charts from Chorus Encore", "https://www.enchor.us", "enchor.us"); }
        @Override Page search(String q, int page) throws Exception {
            JsonObject b = new JsonObject();
            b.addProperty("search", q.isBlank() ? "*" : q);
            b.addProperty("per_page", 25);
            b.addProperty("page", page + 1);
            for (String k : new String[]{"instrument", "difficulty", "drumType", "sort"}) b.add(k, com.google.gson.JsonNull.INSTANCE);
            b.addProperty("drumsReviewed", false);
            HttpURLConnection c = open("https://api.enchor.us/v1/search", hosts);
            c.setRequestMethod("POST");
            c.setDoOutput(true);
            c.setRequestProperty("Content-Type", "application/json");
            try (OutputStream o = c.getOutputStream()) { o.write(b.toString().getBytes(StandardCharsets.UTF_8)); }
            check(c.getResponseCode() == 201 ? 200 : c.getResponseCode());
            JsonObject r = obj(json(c));
            List<Item> l = new ArrayList<>();
            for (JsonElement e : arr(r, "data")) {
                JsonObject d = obj(e);
                String md5 = str(d, "md5");
                if (!md5.matches("[0-9a-f]{32}")) continue;
                Item i = new Item();
                i.id = md5;
                i.title = (str(d, "chartName").isBlank() ? str(d, "name") : str(d, "chartName")).replaceAll("<[^>]*>", "");
                i.by = str(d, "artist").replaceAll("<[^>]*>", "");
                i.info = join("chart by " + str(d, "charter").replaceAll("<[^>]*>", ""), time(num(d, "song_length") / 1000), str(d, "genre"));
                i.page = "https://www.enchor.us";
                i.files = List.of(new FileInfo(md5 + ".sng", "https://files.enchor.us/" + md5 + ("true".equals(str(d, "hasVideoBackground")) ? "_novideo" : "") + ".sng", 0, ""));
                l.add(i);
            }
            return new Page(l, num(r, "found") > (page + 1) * 25);
        }
    }

    private static final class BitMidi extends Site {
        BitMidi() { super("MIDI", "MIDI files from BitMidi", "https://bitmidi.com", "bitmidi.com"); }
        @Override Page search(String q, int page) throws Exception {
            JsonObject r = obj(obj(get(this, "https://bitmidi.com/api/midi/" + (q.isBlank() ? "all?" : "search?q=" + enc(q) + "&") + "page=" + page)).get("result"));
            List<Item> l = new ArrayList<>();
            for (JsonElement e : arr(r, "results")) {
                JsonObject d = obj(e);
                long id = (long) num(d, "id");
                if (id <= 0) continue;
                Item i = new Item();
                i.id = String.valueOf(id);
                i.title = str(d, "name").replaceFirst("(?i)\\.(mid|midi|kar)$", "").replace('_', ' ');
                i.info = (int) num(d, "plays") + " plays";
                i.page = "https://bitmidi.com/" + str(d, "slug");
                i.files = List.of(new FileInfo(i.title + ".mid", "https://bitmidi.com/uploads/" + id + ".mid", 0, ""));
                l.add(i);
            }
            return new Page(l, page + 1 < num(r, "pageTotal"));
        }
    }

    static final List<Site> SITES = List.of(
        new GameBanana("FNF", "Friday Night Funkin' mods from GameBanana", "https://gamebanana.com/games/8694", 8694, "Friday Night Funkin'"),
        new GameBanana("Deltarune", "Deltarune mods from GameBanana. Only the ones with rhythm charts in them can be imported.", "https://gamebanana.com", 0, "Deltarune"),
        new Encore(), new BeatSaver(), new BitMidi());

    /** Good places that need an account, or don't let programs in: these open in the web browser. */
    static final String[][] LINKS = {
        {"osu!", "osu! maps, all modes (free account)", "https://osu.ppy.sh/beatmapsets"}, {"Note Block World", "Note block songs (free account)", "https://noteblock.world"},
        {"StepMania Online", "Packs for StepMania", "https://search.stepmaniaonline.net"}, {"Etterna", "Packs for Etterna", "https://etternaonline.com/packs"},
        {"Quaver", "Quaver maps (free account)", "https://quavergame.com/maps"}, {"BMS Search", "BMS songs", "https://bmssearch.net"},
        {"UltraStar database", "Karaoke texts (bring your own music)", "https://usdb.animux.de"}, {"ABC Notation", "Sheet music as text, mostly folk", "https://abcnotation.com"}, {"BeepBox", "Make a song, export it as JSON", "https://www.beepbox.co"}};

    // ---------------------------------------------------------------- downloading

    static volatile String downloading = "";
    static volatile double progress = -1;
    private static volatile boolean stop;
    static boolean busy() { return progress >= 0; }
    static void cancel() { stop = true; }

    /** Gets one file and hands it to the importer. */
    static void download(Site s, Item i, FileInfo f, java.util.function.Consumer<String> then) {
        if (busy()) return;
        progress = 0;
        stop = false;
        downloading = i.title;
        ask(() -> {
            Files.createDirectories(Library.downloads());
            String name = f.name.replaceAll("[^\\p{L}\\p{N} _.()-]", "_").replaceAll("^\\.+", "");
            if (name.length() > 80) name = name.substring(name.length() - 80);
            Path to = Library.downloads().resolve(name.isBlank() ? "song" : name);
            HttpURLConnection c = follow(f.url, s.hosts);
            long all = c.getContentLengthLong() > 0 ? c.getContentLengthLong() : f.size, most = 3L << 30, got = 0;
            try (InputStream in = c.getInputStream(); OutputStream out = Files.newOutputStream(to)) {
                byte[] b = new byte[1 << 16];
                for (int k; (k = in.read(b)) > 0; ) {
                    if (stop) throw new IOException("Stopped");
                    if ((got += k) > most) throw new IOException("That file is too big");
                    out.write(b, 0, k);
                    progress = all > 0 ? Math.min(1, got / (double) all) : 0;
                }
            } catch (IOException e) { Files.deleteIfExists(to); throw e; }
            return to;
        }, (p, err) -> {
            progress = -1;
            if (p == null) { then.accept(err); return; }
            Library.NEWS.add("Downloaded " + i.title + ". Importing...");
            Library.downloaded(p, () -> then.accept(null));
        });
    }
    private Online() {}
}
