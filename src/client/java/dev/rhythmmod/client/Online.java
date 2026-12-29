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
    /** url can also be "text:..." for a file written here; spare = where to try when the first place fails */
    record FileInfo(String name, String url, long size, String note, String spare) { FileInfo(String name, String url, long size, String note) { this(name, url, size, note, null); } }
    static final class Item {
        String id = "", title = "", by = "", info = "", page = "";
        boolean mature;
        /** a short bit of it to listen to, if the site has one */
        String sound = "";
        /** null = ask the site first */
        List<FileInfo> files;
    }
    record Page(List<Item> items, boolean more) {}

    abstract static class Site {
        final String name, about, home;
        /** hosts files may come from, redirects included */
        final List<String> hosts;
        /** the site keeps its files on other people's servers */
        boolean elsewhere;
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
        if (!"https".equals(u.getScheme()) || hosts.stream().noneMatch(x -> x.equals("*") ? h.contains(".") && !h.matches("[\\d.]+|.*[\\[:].*|.*\\.(local|lan|internal|home|arpa)") : h.equals(x) || h.endsWith("." + x))) throw new IOException("the site sent us somewhere else (" + h + "), so nothing was downloaded");
        HttpURLConnection c = (HttpURLConnection) u.toURL().openConnection();
        c.setInstanceFollowRedirects(false);
        c.setConnectTimeout(12000);
        c.setReadTimeout(30000);
        c.setRequestProperty("User-Agent", "RhythmMod (Minecraft mod; github.com/MyloTheMaker/Rhythm-Mod)");
        return c;
    }
    /** Names on the internet can still point at the home network. */
    private static void outside(String host) throws IOException { for (var a : java.net.InetAddress.getAllByName(host)) if (a.isLoopbackAddress() || a.isSiteLocalAddress() || a.isLinkLocalAddress() || a.isAnyLocalAddress()) throw new IOException("that link doesn't lead to the internet"); }
    private static HttpURLConnection follow(String url, List<String> hosts) throws IOException {
        for (int hop = 0; hop < 6; hop++) {
            HttpURLConnection c = open(url, hosts);
            if (hosts.contains("*")) outside(c.getURL().getHost());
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

    /** The bit of a song a site offers for listening. */
    static Pcm listen(String url) throws IOException {
        HttpURLConnection c = follow(url, List.of("ppy.sh", "beatsaver.com", "*"));
        try (InputStream in = c.getInputStream()) {
            byte[] b = in.readNBytes(14 << 20);
            String head = new String(b, 0, Math.min(4, b.length), StandardCharsets.ISO_8859_1);
            return Pcm.read(head.startsWith("OggS") ? "x.ogg" : head.startsWith("RIFF") ? "x.wav" : head.startsWith("fLaC") ? "x.flac" : "x.mp3", b).cut(0, 30000);
        }
    }
    private static JsonObject obj(JsonElement e) { return e != null && e.isJsonObject() ? e.getAsJsonObject() : new JsonObject(); }
    private static JsonArray arr(JsonObject o, String k) { JsonElement e = o.get(k); return e != null && e.isJsonArray() ? e.getAsJsonArray() : new JsonArray(); }
    private static String str(JsonObject o, String k) { JsonElement e = o.get(k); return e != null && e.isJsonPrimitive() ? e.getAsString() : ""; }
    private static double num(JsonObject o, String k) { try { JsonElement e = o.get(k); return e != null && e.isJsonPrimitive() ? e.getAsDouble() : 0; } catch (NumberFormatException e) { return 0; } }
    static String size(long b) { return b <= 0 ? "" : b < 1 << 20 ? Math.max(1, b >> 10) + " KB" : b < 1L << 30 ? String.format(Locale.ROOT, "%.1f MB", b / 1048576.0) : String.format(Locale.ROOT, "%.2f GB", b / 1073741824.0); }
    private static String time(double sec) { return sec <= 0 ? "" : String.format("%d:%02d", (int) sec / 60, (int) sec % 60); }
    private static String join(String... p) { StringBuilder s = new StringBuilder(); for (String x : p) if (x != null && !x.isBlank()) s.append(s.isEmpty() ? "" : "   ").append(x); return s.toString(); }

    // ---------------------------------------------------------------- the sites

    private static final class GameBanana extends Site {
        private final int game;
        GameBanana(String name, String about, String home, int game) { super(name, about, home, "gamebanana.com"); this.game = game; }
        @Override Page search(String q, int page) throws Exception {
            String api = "https://gamebanana.com/apiv11";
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
                i.sound = str(last, "previewURL");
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

    /** osu! itself needs an account, so this asks the public mirrors that osu! tools use. */
    private static final class Osu extends Site {
        Osu() { super("osu!", "osu! maps from the public mirrors osu.direct and Mino", "https://osu.ppy.sh/beatmapsets", "osu.direct", "catboy.best"); elsewhere = true; }
        @Override Page search(String q, int page) throws Exception {
            String ask = "?" + (q.isBlank() ? "" : "q=" + enc(q) + "&") + "amount=25&offset=" + page * 25;
            JsonElement r;
            try { r = get(this, "https://osu.direct/api/v2/search" + ask); } catch (IOException e) { r = get(this, "https://catboy.best/api/v2/search" + ask); }
            JsonArray sets = r.isJsonArray() ? r.getAsJsonArray() : arr(obj(r), "beatmapsets");
            List<Item> l = new ArrayList<>();
            for (JsonElement e : sets) {
                JsonObject d = obj(e);
                long id = (long) num(d, "id");
                if (id <= 0 || "true".equals(str(d, "nsfw"))) continue;
                Item i = new Item();
                i.id = String.valueOf(id);
                i.title = str(d, "title");
                i.by = str(d, "artist");
                java.util.Set<String> modes = new java.util.TreeSet<>();
                double sec = 0;
                for (JsonElement m : arr(d, "beatmaps")) { modes.add(new String[]{"osu", "taiko", "catch", "mania"}[(int) num(obj(m), "mode_int") & 3]); sec = Math.max(sec, num(obj(m), "total_length")); }
                i.info = join("map by " + str(d, "creator"), String.join(" ", modes), time(sec), arr(d, "beatmaps").size() + " charts");
                i.page = "https://osu.ppy.sh/beatmapsets/" + id;
                i.sound = "https://b.ppy.sh/preview/" + id + ".mp3";
                i.files = List.of(new FileInfo(id + ".osz", "https://osu.direct/api/d/" + id + "?noVideo=1", 0, "", "https://catboy.best/d/" + id + "n"));
                l.add(i);
            }
            return new Page(l, sets.size() >= 25);
        }
    }

    private static final class TootTally extends Site {
        TootTally() { super("Trombone", "Trombone Champ charts from TootTally", "https://toottally.com/search/", "toottally.com"); elsewhere = true; }
        @Override Page search(String q, int page) throws Exception {
            JsonObject r = obj(get(this, "https://toottally.com/api/chartsearch/?song_name=" + enc(q) + "&page_size=25&page=" + (page + 1)));
            List<Item> l = new ArrayList<>();
            for (JsonElement e : arr(r, "results")) {
                JsonObject d = obj(e);
                Item i = new Item();
                i.id = String.valueOf((long) num(d, "id"));
                i.title = str(d, "name");
                i.by = str(d, "author");
                i.info = join(str(d, "charter").isBlank() ? "" : "chart by " + str(d, "charter"), time(num(d, "song_length")));
                i.page = "https://toottally.com/song/" + i.id + "/";
                String at = link(str(d, "mirror"), str(d, "download"));
                i.files = at == null ? List.of() : List.of(new FileInfo(i.title + ".zip", at, 0, ""));
                l.add(i);
            }
            return new Page(l, !str(r, "next").isBlank());
        }
        /** Charts are kept wherever their makers put them: these are the places that hand out the file itself. */
        private static String link(String mirror, String link) {
            if (mirror.endsWith(".zip")) return mirror;
            if (link.startsWith("https://pixeldrain.com/u/")) return link.replace("/u/", "/api/file/");
            if (link.startsWith("https://drive.google.com/file/d/")) return "https://drive.google.com/uc?export=download&id=" + link.substring(32).replaceAll("[/?].*", "");
            return link.startsWith("https://db.trombone.fyi/") || link.startsWith("https://pixeldrain.com/api/file/") || link.startsWith("https://") && link.replaceAll("\\?.*", "").endsWith(".zip") ? link : null;
        }
    }

    private static final class Folk extends Site {
        Folk() { super("Folk tunes", "Jigs, reels and waltzes from The Session, played by the mod", "https://thesession.org/tunes", "thesession.org"); }
        @Override Page search(String q, int page) throws Exception {
            JsonObject r = obj(get(this, "https://thesession.org/tunes/" + (q.isBlank() ? "popular?" : "search?q=" + enc(q) + "&") + "format=json&perpage=25&page=" + (page + 1)));
            List<Item> l = new ArrayList<>();
            for (JsonElement e : arr(r, "tunes")) {
                JsonObject d = obj(e);
                Item i = new Item();
                i.id = String.valueOf((long) num(d, "id"));
                i.title = str(d, "name");
                i.info = str(d, "type");
                i.page = "https://thesession.org/tunes/" + i.id;
                l.add(i);
            }
            return new Page(l, page + 1 < num(r, "pages"));
        }
        @Override List<FileInfo> files(Item i) throws Exception {
            JsonObject r = obj(get(this, "https://thesession.org/tunes/" + Long.parseLong(i.id) + "?format=json"));
            String type = str(r, "type").toLowerCase(Locale.ROOT);
            String[] beat = switch (type) { case "jig" -> new String[]{"6/8", "3/8=112"}; case "slide" -> new String[]{"12/8", "3/8=120"}; case "slip jig" -> new String[]{"9/8", "3/8=112"}; case "polka" -> new String[]{"2/4", "1/4=130"}; case "waltz", "mazurka" -> new String[]{"3/4", "1/4=140"}; case "three-two" -> new String[]{"3/2", "1/4=170"}; case "hornpipe", "barndance", "strathspey", "march" -> new String[]{"4/4", "1/4=150"}; default -> new String[]{"4/4", "1/4=190"}; };
            List<FileInfo> l = new ArrayList<>();
            for (JsonElement e : arr(r, "settings")) {
                JsonObject s = obj(e);
                String body = str(s, "abc").replace("\r", "").replace('!', '\n').trim(), key = str(s, "key");
                if (body.isEmpty()) continue;
                // three times through, the way it's played
                l.add(new FileInfo(i.title + " " + (l.size() + 1) + ".abc", "text:X:1\nT:" + i.title.replace('\n', ' ') + "\nC:Traditional\nM:" + beat[0] + "\nL:1/8\nQ:" + beat[1] + "\nK:" + key + "\n" + (body + "\n").repeat(3), 0, "In " + key));
                if (l.size() >= 24) break;
            }
            return l;
        }
    }

    private static final class Openverse extends Site {
        Openverse() { super("Free music", "Creative Commons songs from Openverse. The mod makes the chart.", "https://openverse.org/audio", "openverse.org"); elsewhere = true; }
        @Override Page search(String q, int page) throws Exception {
            JsonObject r = obj(get(this, "https://api.openverse.org/v1/audio/?q=" + enc(q.isBlank() ? "electronic" : q) + "&category=music&page_size=20&page=" + (page + 1)));
            List<Item> l = new ArrayList<>();
            for (JsonElement e : arr(r, "results")) {
                JsonObject d = obj(e);
                if (!str(d, "url").startsWith("https://")) continue;
                Item i = new Item();
                i.id = str(d, "id");
                i.title = str(d, "title");
                i.by = str(d, "creator");
                i.mature = "true".equals(str(d, "mature"));
                i.info = join(time(num(d, "duration") / 1000), "CC " + str(d, "license").toUpperCase(Locale.ROOT) + " " + str(d, "license_version"), str(d, "provider"));
                i.page = str(d, "foreign_landing_url");
                i.sound = str(d, "url").matches("(?i).*\\.(mp3|ogg|wav|flac)(\\?.*)?") || str(d, "filetype").equals("mp3") ? str(d, "url") : "";
                String type = str(d, "filetype");
                i.files = List.of(new FileInfo((i.by.isBlank() ? "" : i.by.replace(" - ", " ") + " - ") + i.title + "." + (type.matches("[a-z0-9]{2,5}") ? type : "mp3"), str(d, "url"), (long) num(d, "filesize"), ""));
                l.add(i);
            }
            return new Page(l, page + 1 < num(r, "page_count"));
        }
    }

    private static final class Commons extends Site {
        Commons() { super("Classical", "Recordings and MIDI files from Wikimedia Commons", "https://commons.wikimedia.org/wiki/Category:Audio_files_of_music", "wikimedia.org"); }
        @Override Page search(String q, int page) throws Exception {
            JsonObject r = obj(get(this, "https://commons.wikimedia.org/w/api.php?action=query&format=json&formatversion=2&generator=search&gsrnamespace=6&gsrlimit=30&gsroffset=" + page * 30 + "&gsrsearch=" + enc("filetype:audio " + (q.isBlank() ? "piano sonata" : q)) + "&prop=imageinfo&iiprop=" + enc("url|size|mime|extmetadata") + "&iiextmetadatafilter=" + enc("Artist|LicenseShortName")));
            List<JsonObject> pages = new ArrayList<>();
            for (JsonElement e : arr(obj(r.get("query")), "pages")) pages.add(obj(e));
            pages.sort(java.util.Comparator.comparingDouble(p -> num(p, "index")));
            List<Item> l = new ArrayList<>();
            for (JsonObject p : pages) {
                JsonArray a = arr(p, "imageinfo");
                if (a.isEmpty()) continue;
                JsonObject d = obj(a.get(0)), m = obj(d.get("extmetadata"));
                boolean midi = str(d, "mime").contains("midi");
                if (!midi && num(d, "size") < 300_000) continue; // somebody saying a word
                Item i = new Item();
                String file = str(p, "title").replaceFirst("^[^:]*:", "");
                i.id = file;
                i.title = file.replaceFirst("\\.[A-Za-z0-9]{2,5}$", "").replace('_', ' ');
                i.by = str(obj(m.get("Artist")), "value").replaceAll("<[^>]*>", "").replaceAll("\\s+", " ").trim();
                i.info = join(midi ? "MIDI" : time(num(d, "duration")), size((long) num(d, "size")), str(obj(m.get("LicenseShortName")), "value"));
                i.page = str(d, "descriptionurl");
                i.files = List.of(new FileInfo(file, str(d, "url"), (long) num(d, "size"), ""));
                l.add(i);
            }
            return new Page(l, r.has("continue"));
        }
    }

    private static final class NetLabels extends Site {
        NetLabels() { super("Netlabels", "Free albums from the Internet Archive. The mod makes the charts.", "https://archive.org/details/netlabels", "archive.org"); }
        @Override Page search(String q, int page) throws Exception {
            String words = q.replaceAll("[^\\p{L}\\p{N} ]", " ").trim();
            JsonObject r = obj(obj(get(this, "https://archive.org/advancedsearch.php?q=" + enc("collection:netlabels AND mediatype:audio" + (words.isEmpty() ? "" : " AND (" + words.toLowerCase(Locale.ROOT) + ")")) + "&" + enc("fl[]") + "=" + enc("identifier,title,creator,downloads") + "&" + enc("sort[]") + "=" + enc("downloads desc") + "&rows=25&page=" + (page + 1) + "&output=json")).get("response"));
            List<Item> l = new ArrayList<>();
            for (JsonElement e : arr(r, "docs")) {
                JsonObject d = obj(e);
                Item i = new Item();
                i.id = str(d, "identifier");
                if (!i.id.matches("[A-Za-z0-9_.-]+")) continue;
                i.title = str(d, "title").isBlank() ? i.id : str(d, "title");
                i.by = d.get("creator") != null && d.get("creator").isJsonArray() && !arr(d, "creator").isEmpty() ? arr(d, "creator").get(0).getAsString() : str(d, "creator");
                i.info = String.format(Locale.ROOT, "album   %,d downloads", (long) num(d, "downloads"));
                i.page = "https://archive.org/details/" + i.id;
                l.add(i);
            }
            return new Page(l, num(r, "numFound") > (page + 1) * 25);
        }
        @Override List<FileInfo> files(Item i) throws Exception {
            java.util.Map<String, FileInfo> l = new java.util.TreeMap<>();
            for (JsonElement e : arr(obj(get(this, "https://archive.org/metadata/" + i.id)), "files")) {
                JsonObject f = obj(e);
                String n = str(f, "name"), ext = n.substring(n.lastIndexOf('.') + 1).toLowerCase(Locale.ROOT), stem = n.substring(0, Math.max(0, n.lastIndexOf('.'))).replaceAll("_(vbr|64kb)$", "");
                if (!ext.equals("mp3") && !ext.equals("ogg") || n.contains("_64kb") || l.containsKey(stem) && !ext.equals("mp3")) continue;
                StringBuilder path = new StringBuilder();
                for (String part : n.split("/")) path.append('/').append(enc(part).replace("+", "%20"));
                String t = str(f, "title").isBlank() ? stem.substring(stem.lastIndexOf('/') + 1) : str(f, "title");
                l.put(stem, new FileInfo((i.by.isBlank() ? "" : i.by.replace(" - ", " ") + " - ") + t + "." + ext, "https://archive.org/download/" + i.id + path, (long) num(f, "size"), t));
            }
            return new ArrayList<>(l.values());
        }
    }

    /** Thousands of levels for A Dance of Fire and Ice, rated by the people who play them. */
    private static final class Tuf extends Site {
        Tuf() { super("ADOFAI", "A Dance of Fire and Ice levels from The Universal Forum, with their original look", "https://tuforums.com/levels", "tuforums.com"); elsewhere = true; }
        @Override Page search(String q, int page) throws Exception {
            JsonObject r = obj(get(this, "https://api.tuforums.com/v2/database/levels?query=" + enc(q) + "&sort=CLEARS_DESC&offset=" + page * 25 + "&limit=25"));
            List<Item> l = new ArrayList<>();
            for (JsonElement e : arr(r, "results")) {
                JsonObject d = obj(e);
                if ("true".equals(str(d, "isDeleted")) || "true".equals(str(d, "isHidden"))) continue;
                Item i = new Item();
                i.id = String.valueOf((long) num(d, "id"));
                i.title = str(d, "song").replaceAll("<[^>]*>", "");
                i.by = str(d, "artist");
                // the letter says how hard: P is for everybody, G for the good ones, U for the best in the world
                i.info = join(str(obj(d.get("difficulty")), "name"), "level by " + str(d, "creator"), time(num(d, "levelLengthInMs") / 1000), (int) num(d, "clears") + " clears");
                i.page = "https://tuforums.com/levels/" + i.id;
                String at = TootTally.link("", str(d, "dlLink")), old = TootTally.link("", str(d, "legacyDllink"));
                if (str(d, "dlLink").startsWith("https://api.tuforums.com/cdn/")) at = str(d, "dlLink");
                if (at == null) { at = old; old = null; }
                i.files = at == null ? List.of() : List.of(new FileInfo(i.title + ".zip", at, 0, "", old));
                l.add(i);
            }
            return new Page(l, "true".equals(str(r, "hasMore")));
        }
    }

    static final List<Site> SITES = List.of(
        new GameBanana("FNF", "Friday Night Funkin' mods from GameBanana", "https://gamebanana.com/games/8694", 8694),
        new Osu(), new Tuf(), new Encore(), new BeatSaver(), new TootTally(), new BitMidi(), new Folk(), new Openverse(), new Commons(), new NetLabels());

    /** Good places that need an account, or don't let programs in: these open in the web browser. */
    static final String[][] LINKS = {
        {"Note Block World", "Note block songs (free account)", "https://noteblock.world"},
        {"StepMania Online", "Packs for StepMania", "https://search.stepmaniaonline.net"}, {"Etterna", "Packs for Etterna", "https://etternaonline.com/packs"},
        {"Quaver", "Quaver maps (free account)", "https://quavergame.com/maps"}, {"BMS Search", "BMS songs", "https://bmssearch.net"}, {"The Mod Archive", "Tracker modules (.mod .xm .s3m .it)", "https://modarchive.org"}, {"RhythmVerse", "Clone Hero and Rock Band charts", "https://rhythmverse.co"},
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
            if (f.url.startsWith("text:")) { Files.writeString(to, f.url.substring(5)); return to; }
            List<String> from = s.elsewhere ? List.of("*") : s.hosts;
            HttpURLConnection c;
            try { c = follow(f.url, from); } catch (IOException e) { if (f.spare == null) throw e; c = follow(f.spare, from); }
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
