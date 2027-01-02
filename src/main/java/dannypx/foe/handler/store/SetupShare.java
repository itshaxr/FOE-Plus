package dannypx.foe.handler.store;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import dannypx.foe.config.Configs;
import dannypx.foe.handler.logic.LoggerHandler;
import me.fzzyhmstrs.fzzy_config.config.Config;
import me.fzzyhmstrs.fzzy_config.config.ConfigGroup;
import me.fzzyhmstrs.fzzy_config.util.Translatable;
import me.fzzyhmstrs.fzzy_config.validation.ValidatedField;
import net.minecraft.client.Minecraft;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Base64;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;
import java.util.zip.GZIPInputStream;
import java.util.zip.GZIPOutputStream;

/**
 * Share Setup (O → Settings): your foe+ setup as one code to paste anywhere, and someone else's put in from theirs.
 *
 * <p>A code has only what's changed from foe+'s own start (so it stays short), in four parts you choose: where your
 * HUDs are; what your HUDs show and how they look (with Chat Lines and alerts); your sounds; and everything else in
 * the settings. Putting one in makes those parts just like the sharer's: what the code doesn't have goes back to
 * foe+'s start. Never in a code: stats, Trade History, friends, crew, prices, Auto Tip, keybinds, your own pictures
 * on HUDs and your own sound files (a sound set to a file of the sharer's leaves yours as it is).
 *
 * <p>Before a code is put in, your whole setup is kept (setup_backup.json), so Undo puts it all back.
 */
public final class SetupShare {
    private SetupShare() {}

    /// Every code starts "FOE+"; then its version ("FOE+2:" now; "FOE+1:" codes still read).
    public static final String PREFIX = "FOE+";
    static final String V1 = "FOE+1:", V2 = "FOE+2:";
    private static final Gson GSON = new GsonBuilder().create();

    public enum Part {
        LAYOUT("HUD places", "Where each HUD sits on screen"),
        HUDS("HUDs, chat & alerts", "What every HUD shows and how it looks, Chat Lines, popups and the notifier"),
        SOUNDS("Sounds", "Every sound in Sounds (not your own sound files)"),
        OTHER("Everything else", "Inventory, chests & vault, catch ring, water rings, bobber and the rest of the settings");

        public final String title, about;

        Part(String title, String about) {
            this.title = title;
            this.about = about;
        }
    }

    /// One setting that can go in a code: where it is, its name and the group it's in on the settings page.
    public record Opt(String key, ValidatedField<?> field, String name, String group, Part part) {}

    private static final Set<String> NEVER = Set.of("enableMod", "wikiUrl", "petPriceSheetUrl", "catchRingAccuracyLog",
            "updateCheck", "catchRingDefaults2", "eventsShareTimes");

    private static List<Opt> options;

    /// Places with no name on the settings page (set by dragging in Move HUD Elements), carried in codes too.
    private static final java.util.Map<String, String> UNNAMED = java.util.Map.ofEntries(
            java.util.Map.entry("equipmentBarX", "Equipment bar across"), java.util.Map.entry("equipmentBarY", "Equipment bar down"),
            java.util.Map.entry("foeRHotbarX", "Bottom bar across"), java.util.Map.entry("foeRHotbarY", "Bottom bar down"),
            java.util.Map.entry("foeRHotbarPartsX", "Bottom bar's parts across"), java.util.Map.entry("foeRHotbarPartsY", "Bottom bar's parts down"),
            java.util.Map.entry("foeRHotbarPartsScale", "Bottom bar's parts size"),
            java.util.Map.entry("foeRHotbarArmorX", "Bottom bar's armor across"), java.util.Map.entry("foeRHotbarArmorY", "Bottom bar's armor down"),
            java.util.Map.entry("foeRHotbarArmorScale", "Bottom bar's armor size"),
            java.util.Map.entry("gameHotbarX", "Hotbar across"), java.util.Map.entry("gameHotbarY", "Hotbar down"));

    /// Every setting a code can carry, in settings order.
    public static List<Opt> options() {
        if (options != null) return options;
        List<Opt> out = new ArrayList<>();
        Object[][] configs = {{"hud", Configs.hudConfig}, {"inventory", Configs.inventoryScreenConfig},
                {"renderer", Configs.rendererConfig}, {"main", Configs.mainConfig},
                // the inspect and bait sorter settings (never the keys themselves: those aren't settings a code holds)
                {"keybind", Configs.keyBindConfig}};
        for (Object[] c : configs) {
            String id = (String) c[0];
            Config config = (Config) c[1];
            if (config == null) continue;
            List<String> groups = new ArrayList<>();
            for (Field f : config.getClass().getFields()) {
                if (Modifier.isStatic(f.getModifiers())) continue;
                Object value;
                try {
                    value = f.get(config);
                } catch (IllegalAccessException e) {
                    continue;
                }
                Translatable.Name n = f.getAnnotation(Translatable.Name.class);
                String raw = n == null ? (id.equals("hud") ? UNNAMED.get(f.getName()) : null) : n.value();
                if (value instanceof ConfigGroup) {
                    groups.add(raw == null ? f.getName() : clean(raw));
                } else if (value instanceof ValidatedField<?> v && raw != null && !NEVER.contains(f.getName())
                        && !dannypx.foe.screens.FoeSettingsScreen.HIDDEN.contains(f.getName())
                        && !dannypx.foe.screens.FoeSettingsScreen.devName(raw) && simple(v)) {
                    Part part = !id.equals("hud") ? Part.OTHER
                            : HudStyleLayoutsAccess.isPlace(f.getName()) ? Part.LAYOUT : Part.HUDS;
                    if (id.equals("hud") && UNNAMED.containsKey(f.getName()))
                        part = f.getName().endsWith("Scale") ? Part.HUDS : Part.LAYOUT;
                    if (id.equals("hud") && f.getName().startsWith("catchRing")) part = HudStyleLayoutsAccess.isPlace(f.getName())
                            || f.getName().equals("catchRingX") || f.getName().equals("catchRingY") ? Part.LAYOUT : Part.OTHER;
                    out.add(new Opt(id + "." + f.getName(), v, clean(raw), groups.isEmpty() ? "" : groups.getLast(), part));
                }
                int pops = f.getAnnotationsByType(ConfigGroup.Pop.class).length;
                for (int i = 0; i < pops && !groups.isEmpty(); i++) groups.removeLast();
            }
        }
        options = out;
        return out;
    }

    /// A setting a code can hold: on/off, a number, words or a choice (not keybinds or lists).
    private static boolean simple(ValidatedField<?> v) {
        Object d;
        try {
            d = v.getDefault();
        } catch (RuntimeException e) {
            return false;
        }
        return d instanceof Boolean || d instanceof Integer || d instanceof Float || d instanceof Double
                || d instanceof String || d instanceof Enum<?>;
    }

    static String clean(String raw) {
        return raw == null ? "" : raw.replaceAll("§.", "").replaceAll("[\\uE000-\\uF8FF]", "").trim();
    }

    private static JsonElement json(Object v) {
        if (v instanceof Boolean b) return new JsonPrimitive(b);
        if (v instanceof Number n) return new JsonPrimitive(n);
        if (v instanceof Enum<?> e) return new JsonPrimitive(e.name());
        return new JsonPrimitive(String.valueOf(v));
    }

    /// The value a code has for a setting, read for that setting's kind; null when it can't be.
    @SuppressWarnings({"unchecked", "rawtypes"})
    private static Object read(ValidatedField<?> v, JsonElement e) {
        try {
            Object d = v.getDefault();
            if (d instanceof Boolean) return e.getAsBoolean();
            if (d instanceof Integer) return e.getAsInt();
            if (d instanceof Float) return e.getAsFloat();
            if (d instanceof Double) return e.getAsDouble();
            if (d instanceof String) return e.getAsString();
            if (d instanceof Enum<?> en) return Enum.valueOf((Class) en.getDeclaringClass(), e.getAsString());
        } catch (RuntimeException ignored) {
            // not this setting's kind
        }
        return null;
    }

    //region Making a code
    /// The setup as JSON. `full` (a backup): every setting, your pictures and sound files too.
    public static JsonObject export(Set<Part> parts, boolean full) {
        JsonObject root = new JsonObject();
        root.addProperty("v", 1);
        Minecraft mc = Minecraft.getInstance();
        root.addProperty("by", mc.player != null ? mc.player.getGameProfile().name() : mc.getUser().getName());
        root.addProperty("mod", modVersion());
        root.addProperty("made", System.currentTimeMillis());
        JsonArray ps = new JsonArray();
        for (Part p : parts) ps.add(p.name());
        root.add("parts", ps);
        JsonObject cfg = new JsonObject();
        for (Opt o : options()) {
            if (!parts.contains(o.part())) continue;
            if (!full && o.field().isDefault()) continue;
            cfg.add(o.key(), json(o.field().get()));
        }
        root.add("cfg", cfg);
        if (parts.contains(Part.HUDS)) {
            root.add("looks", HudLooks.shareExport(full));
            root.add("combine", dannypx.foe.screens.element.hud.HudCombine.shareExport());
            root.add("beside", dannypx.foe.screens.element.hud.HudCombine.shareExportBeside());
        }
        if (parts.contains(Part.LAYOUT)) {
            root.add("places", dannypx.foe.helper.HudFine.shareExport());
            root.add("styles", HudStyleLayouts.shareExport(full));
        }
        if (parts.contains(Part.SOUNDS)) {
            List<String> skipped = new ArrayList<>();
            root.add("sounds", NotifySounds.shareExport(full, skipped));
            JsonArray keep = new JsonArray();
            skipped.forEach(keep::add);
            root.add("keepSounds", keep);
        }
        return root;
    }

    /// The setup as a share code: "FOE+2:" and the setup written short (each setting by a 4-letter tag, not its
    /// name), packed and in URL-safe base 64.
    public static String code(Set<Part> parts) {
        return encode2(export(parts, false));
    }

    /// What a code can share.
    public enum Pick {
        ALL("Everything", "Your HUDs in both HUD Styles, your sounds and the rest of your settings"),
        FOE_PLUS("FOE+ HUDs", "Your HUDs as you have them in the FOE+ HUD Style: where they sit, what they show and how they look"),
        FOE_R("FOE-R HUDs", "Your HUDs as you have them in the FOE-R HUD Style: where they sit, what they show and how they look"),
        SOUNDS("Sounds", "Every sound in Sounds (not your own sound files)");

        public final String title, about;

        Pick(String title, String about) {
            this.title = title;
            this.about = about;
        }
    }

    public static String code(Pick pick) {
        return encode2(export(pick));
    }

    /// The same whenever nothing's changed (a code says when it was made, so two made later aren't alike).
    public static String sameness(Pick pick) {
        JsonObject o = export(pick);
        o.remove("made");
        return o.toString();
    }

    public static JsonObject export(Pick pick) {
        return switch (pick) {
            case ALL -> export(EnumSet.allOf(Part.class), false);
            case SOUNDS -> export(EnumSet.of(Part.SOUNDS), false);
            case FOE_PLUS -> exportStyle(PLUS);
            case FOE_R -> exportStyle(FOER);
        };
    }

    /// Just your HUDs in one HUD Style: as they are now if it's the style you use, else as you last had them in it.
    private static JsonObject exportStyle(dannypx.foe.type.HudStyle style) {
        JsonObject root = export(EnumSet.of(Part.LAYOUT, Part.HUDS), false);
        root.addProperty("only", style.name());
        root.remove("styles");
        JsonObject cfg = root.getAsJsonObject("cfg");
        cfg.remove("hud.hudStyle");
        if (Configs.hudConfig.hudStyle.get() != style) {
            JsonObject copy = HudStyleLayouts.copyOf(style);
            if (copy != null) {
                for (Opt o : options()) {
                    String f = o.key().substring(o.key().indexOf('.') + 1);
                    if (!o.key().startsWith("hud.") || !HudStyleLayouts.isPlace(f)) continue;
                    cfg.remove(o.key());
                    Object v = copy.has(f) ? read(o.field(), copy.get(f)) : null;
                    if (v != null && !same(v, o.field().getDefault())) cfg.add(o.key(), json(v));
                }
            }
            // the exact places are the style you use now's
            root.add("places", new JsonObject());
        }
        return root;
    }

    //region Short codes (FOE+2)
    private static final String DIGITS = "0123456789abcdefghijklmnopqrstuvwxyz";

    /// A setting's 4-letter tag (from its name, the same in every foe+), or its whole name when two share a tag.
    private static java.util.Map<String, String> tags;
    private static java.util.Map<String, String> untags;

    private static String hash4(String key) {
        int h = key.hashCode() & 0x7fffffff;
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < 4; i++) { b.append(DIGITS.charAt(h % 36)); h /= 36; }
        return b.toString();
    }

    private static void buildTags() {
        if (tags != null) return;
        java.util.Map<String, Integer> count = new java.util.HashMap<>();
        for (Opt o : options()) count.merge(hash4(o.key()), 1, Integer::sum);
        tags = new java.util.HashMap<>();
        untags = new java.util.HashMap<>();
        for (Opt o : options()) {
            String t = count.get(hash4(o.key())) == 1 ? hash4(o.key()) : "~" + o.key();
            tags.put(o.key(), t);
            untags.put(t, o.key());
        }
    }

    private static String tag(String key) {
        buildTags();
        String t = tags.get(key);
        return t != null ? t : "~" + key;
    }

    private static String untag(String t) {
        buildTags();
        if (t.startsWith("~")) return t.substring(1);
        String k = untags.get(t);
        if (k != null) return k;
        // a code from another FOE+ version: there a tag was unique that two settings share here (or the other way
        // round). Found by its tag when only one setting here has it, else left out (and said in the log)
        String found = null;
        for (Opt o : options()) {
            if (!hash4(o.key()).equals(t)) continue;
            if (found != null) {
                LoggerHandler.info("Share Setup: tag " + t + " is two settings here (" + found + ", " + o.key() + "): left out");
                return null;
            }
            found = o.key();
        }
        return found;
    }

    private static String esc(String s) {
        return s.replace("\\", "\\\\").replace(";", "\\;").replace("=", "\\=");
    }

    /// "a=1;b=x" read back, with \ escapes.
    private static List<String[]> pairs(String text) {
        List<String[]> out = new ArrayList<>();
        StringBuilder k = new StringBuilder(), v = new StringBuilder();
        StringBuilder cur = k;
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c == '\\' && i + 1 < text.length()) { cur.append(text.charAt(++i)); continue; }
            if (c == '=' && cur == k) { cur = v; continue; }
            if (c == ';') { if (k.length() > 0) out.add(new String[]{k.toString(), v.toString()}); k.setLength(0); v.setLength(0); cur = k; continue; }
            cur.append(c);
        }
        if (k.length() > 0) out.add(new String[]{k.toString(), v.toString()});
        return out;
    }

    private static String shortValue(JsonElement e) {
        if (e.isJsonPrimitive() && e.getAsJsonPrimitive().isBoolean()) return e.getAsBoolean() ? "1" : "0";
        if (e.isJsonPrimitive() && e.getAsJsonPrimitive().isNumber()) {
            double d = e.getAsDouble();
            if (d == Math.rint(d) && Math.abs(d) < 1e12) return Long.toString((long) d);
            return Float.toString(e.getAsFloat());
        }
        return e.getAsString();
    }

    private static final String[] SOUND_FIELDS = {"on", "sound", "volume", "pitch", "source", "echoPitch", "echoVolume", "echo2Pitch", "muted"};

    static String encode2(JsonObject root) {
        JsonObject o = new JsonObject();
        o.addProperty("b", root.has("by") ? root.get("by").getAsString() : "");
        o.addProperty("m", root.has("mod") ? root.get("mod").getAsString() : "");
        o.addProperty("t", root.has("made") ? root.get("made").getAsLong() / 1000L : 0L);
        StringBuilder p = new StringBuilder();
        if (root.has("parts")) for (JsonElement e : root.getAsJsonArray("parts")) p.append(e.getAsString().charAt(0));
        o.addProperty("p", p.toString());
        if (root.has("only")) o.addProperty("o", root.get("only").getAsString());
        StringBuilder c = new StringBuilder();
        JsonObject cfg = root.getAsJsonObject("cfg");
        // (only plain values: a broken settings file can hold anything)
        if (cfg != null) for (var e : cfg.entrySet()) if (e.getValue().isJsonPrimitive()) c.append(esc(tag(e.getKey()))).append('=').append(esc(shortValue(e.getValue()))).append(';');
        o.addProperty("c", c.toString());
        if (root.has("places") && root.get("places").isJsonObject()) {
            StringBuilder f = new StringBuilder();
            for (var e : root.getAsJsonObject("places").entrySet()) if (e.getValue().isJsonPrimitive()) f.append(esc(tag(e.getKey()))).append('=').append(shortValue(e.getValue())).append(';');
            o.addProperty("f", f.toString());
        }
        if (root.has("styles") && root.get("styles").isJsonObject() && root.getAsJsonObject("styles").size() > 0) {
            JsonObject y = new JsonObject();
            for (var st : root.getAsJsonObject("styles").entrySet()) {
                if (!st.getValue().isJsonObject()) continue;
                StringBuilder b = new StringBuilder();
                for (var e : st.getValue().getAsJsonObject().entrySet())
                    if (e.getValue().isJsonPrimitive()) b.append(esc(tag("hud." + e.getKey()))).append('=').append(esc(shortValue(e.getValue()))).append(';');
                y.addProperty(st.getKey(), b.toString());
            }
            o.add("y", y);
        }
        if (root.has("looks") && root.getAsJsonObject("looks").size() > 0) o.add("l", root.get("looks"));
        if (root.has("combine")) o.add("g", root.get("combine"));
        if (root.has("beside") && root.get("beside").isJsonObject() && root.getAsJsonObject("beside").size() > 0) o.add("x", root.get("beside"));
        if (root.has("sounds")) {
            JsonObject s = new JsonObject();
            for (var e : root.getAsJsonObject("sounds").entrySet()) {
                if (!e.getValue().isJsonObject()) continue;
                JsonObject st = e.getValue().getAsJsonObject();
                JsonArray a = new JsonArray();
                for (String k : SOUND_FIELDS) {
                    JsonElement v = st.get(k);
                    if (v == null) a.add(com.google.gson.JsonNull.INSTANCE);
                    else if (v.isJsonPrimitive() && v.getAsJsonPrimitive().isBoolean()) a.add(v.getAsBoolean() ? 1 : 0);
                    else a.add(v);
                }
                s.add(e.getKey(), a);
            }
            o.add("s", s);
            if (root.has("keepSounds") && root.getAsJsonArray("keepSounds").size() > 0) o.add("k", root.get("keepSounds"));
        }
        try {
            byte[] raw = GSON.toJson(o).getBytes(StandardCharsets.UTF_8);
            java.util.zip.Deflater d = new java.util.zip.Deflater(java.util.zip.Deflater.BEST_COMPRESSION, true);
            d.setInput(raw);
            d.finish();
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buf = new byte[4096];
            while (!d.finished()) out.write(buf, 0, d.deflate(buf));
            d.end();
            return V2 + Base64.getUrlEncoder().withoutPadding().encodeToString(out.toByteArray());
        } catch (Exception e) {
            LoggerHandler.error(e);
            return "";
        }
    }

    /// A FOE+2 code back to the setup as JSON (the same as a FOE+1 code's).
    static JsonObject decode2(byte[] packed) throws Exception {
        java.util.zip.Inflater inf = new java.util.zip.Inflater(true);
        inf.setInput(packed);
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buf = new byte[4096];
        while (!inf.finished()) {
            int n = inf.inflate(buf);
            if (n == 0 && (inf.needsInput() || inf.needsDictionary())) break;
            out.write(buf, 0, n);
            if (out.size() > 2_000_000) throw new IllegalStateException("too big");
        }
        inf.end();
        JsonObject o = GSON.fromJson(out.toString(StandardCharsets.UTF_8), JsonObject.class);
        if (o == null) throw new IllegalStateException("empty");
        JsonObject root = new JsonObject();
        root.addProperty("v", 1);
        root.addProperty("by", o.has("b") ? o.get("b").getAsString() : "");
        root.addProperty("mod", o.has("m") ? o.get("m").getAsString() : "");
        root.addProperty("made", o.has("t") ? o.get("t").getAsLong() * 1000L : 0L);
        JsonArray parts = new JsonArray();
        String p = o.has("p") ? o.get("p").getAsString() : "";
        for (Part part : Part.values()) if (p.indexOf(part.name().charAt(0)) >= 0) parts.add(part.name());
        root.add("parts", parts);
        if (o.has("o")) root.addProperty("only", o.get("o").getAsString());
        JsonObject cfg = new JsonObject();
        if (o.has("c")) for (String[] kv : pairs(o.get("c").getAsString())) {
            String key = untag(kv[0]);
            Opt opt = key == null ? null : find(key);
            if (opt == null) continue;
            Object d = opt.field().getDefault();
            try {
                if (d instanceof Boolean) cfg.addProperty(key, kv[1].equals("1") || kv[1].equalsIgnoreCase("true"));
                else if (d instanceof Number) cfg.addProperty(key, Double.parseDouble(kv[1]));
                else cfg.addProperty(key, kv[1]);
            } catch (NumberFormatException ignored) {
                // left out
            }
        }
        root.add("cfg", cfg);
        if (o.has("f")) {
            JsonObject places = new JsonObject();
            for (String[] kv : pairs(o.get("f").getAsString())) {
                String key = untag(kv[0]);
                if (key == null) continue;
                try {
                    places.addProperty(key, Float.parseFloat(kv[1]));
                } catch (NumberFormatException ignored) {}
            }
            root.add("places", places);
        }
        if (o.has("y") && o.get("y").isJsonObject()) {
            JsonObject styles = new JsonObject();
            for (var st : o.getAsJsonObject("y").entrySet()) {
                if (!st.getValue().isJsonPrimitive()) continue;
                JsonObject one = new JsonObject();
                for (String[] kv : pairs(st.getValue().getAsString())) {
                    String key = untag(kv[0]);
                    if (key == null || !key.startsWith("hud.")) continue;
                    String f = key.substring(4);
                    if (!HudStyleLayouts.isPlace(f)) continue;
                    try {
                        one.addProperty(f, Integer.parseInt(kv[1]));
                    } catch (NumberFormatException e) {
                        one.addProperty(f, kv[1]);
                    }
                }
                styles.add(st.getKey(), one);
            }
            root.add("styles", styles);
        }
        root.add("looks", o.has("l") ? o.get("l") : new JsonObject());
        if (o.has("g")) root.add("combine", o.get("g"));
        if (o.has("x")) root.add("beside", o.get("x"));
        if (o.has("s")) {
            JsonObject sounds = new JsonObject();
            for (var e : o.getAsJsonObject("s").entrySet()) {
                if (!e.getValue().isJsonArray()) continue;
                JsonArray a = e.getValue().getAsJsonArray();
                JsonObject st = new JsonObject();
                for (int i = 0; i < SOUND_FIELDS.length && i < a.size(); i++) {
                    JsonElement v = a.get(i);
                    if (v == null || v.isJsonNull()) continue;
                    String k = SOUND_FIELDS[i];
                    if (k.equals("on") || k.equals("muted")) st.addProperty(k, v.getAsInt() != 0);
                    else st.add(k, v);
                }
                sounds.add(e.getKey(), st);
            }
            root.add("sounds", sounds);
            root.add("keepSounds", o.has("k") ? o.get("k") : new JsonArray());
        }
        return root;
    }
    //endregion

    static String encode(JsonObject root) {
        try {
            ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            try (GZIPOutputStream gz = new GZIPOutputStream(bytes)) {
                gz.write(GSON.toJson(root).getBytes(StandardCharsets.UTF_8));
            }
            return PREFIX + Base64.getEncoder().encodeToString(bytes.toByteArray());
        } catch (Exception e) {
            LoggerHandler.error(e);
            return "";
        }
    }

    private static String modVersion() {
        return net.fabricmc.loader.api.FabricLoader.getInstance().getModContainer(dannypx.foe.FishOnMCExtras.ID)
                .map(m -> m.getMetadata().getVersion().getFriendlyString()).orElse("?");
    }
    //endregion

    //region Reading a code
    /// A code read back, or why it couldn't be.
    public record Read(JsonObject root, String error) {
        public boolean ok() { return root != null; }

        public String by() { return str("by"); }
        public String mod() { return str("mod"); }
        public long made() { return root != null && root.has("made") ? root.get("made").getAsLong() : 0L; }

        /// The one HUD Style a "foe+ HUDs" / "FOE-R HUDs" code is for, or null (an "Everything" or "Sounds" code).
        public dannypx.foe.type.HudStyle only() {
            try {
                return root != null && root.has("only") ? dannypx.foe.type.HudStyle.valueOf(root.get("only").getAsString()) : null;
            } catch (RuntimeException e) {
                return null;
            }
        }

        /// What the code is, in words.
        public String kind() {
            var o = only();
            if (o != null) return o == dannypx.foe.type.HudStyle.FOE_R ? "FOE-R HUDs" : "FOE+ HUDs";
            Set<Part> ps = parts();
            if (ps.equals(EnumSet.of(Part.SOUNDS))) return "Sounds";
            return ps.size() == Part.values().length ? "Everything" : "Part of a setup";
        }

        private String str(String k) {
            return root != null && root.has(k) && root.get(k).isJsonPrimitive() ? root.get(k).getAsString() : "";
        }

        /// The parts the code has.
        public Set<Part> parts() {
            Set<Part> out = EnumSet.noneOf(Part.class);
            if (root == null || !root.has("parts") || !root.get("parts").isJsonArray()) return out;
            for (JsonElement e : root.getAsJsonArray("parts")) {
                try {
                    out.add(Part.valueOf(e.getAsString()));
                } catch (RuntimeException ignored) {
                    // a part this foe+ doesn't know
                }
            }
            return out;
        }

        JsonObject obj(String k) {
            return root != null && root.has(k) && root.get(k).isJsonObject() ? root.getAsJsonObject(k) : null;
        }
    }

    /// Reads a code, wherever it is in the text pasted (a whole Discord message is fine).
    public static Read decode(String text) {
        if (text == null || text.isBlank()) return new Read(null, "");
        int at2 = text.indexOf(V2), at1 = text.indexOf(V1);
        if (at2 < 0 && at1 < 0) {
            if (text.contains("FOE+") && text.matches("(?s).*FOE\\+[3-9]:.*")) return new Read(null, "That code is from a newer FOE+: update FOE+ to use it");
            return new Read(null, "That isn't a FOE+ setup code (it looks like FOE+K7M4QX)");
        }
        boolean v2 = at2 >= 0;
        int at = v2 ? at2 : at1;
        StringBuilder b64 = new StringBuilder();
        for (int i = at + V2.length(); i < text.length(); i++) {
            char c = text.charAt(i);
            boolean ok = Character.isLetterOrDigit(c) || (v2 ? c == '-' || c == '_' : c == '+' || c == '/' || c == '=');
            if (ok) b64.append(c);
            else if (!Character.isWhitespace(c)) break;
        }
        if (v2) {
            try {
                JsonObject root = decode2(Base64.getUrlDecoder().decode(b64.toString()));
                return new Read(root, null);
            } catch (Exception e) {
                return new Read(null, "That code is broken or cut short (copy all of it)");
            }
        }
        try {
            byte[] zipped = Base64.getDecoder().decode(b64.toString());
            String json;
            try (GZIPInputStream gz = new GZIPInputStream(new ByteArrayInputStream(zipped))) {
                byte[] out = gz.readNBytes(2_000_000);
                json = new String(out, StandardCharsets.UTF_8);
            }
            JsonObject root = GSON.fromJson(json, JsonObject.class);
            if (root == null || !root.has("v")) return new Read(null, "That code is broken or cut short");
            if (root.get("v").getAsInt() > 1) return new Read(null, "That code is from a newer FOE+: update FOE+ to use it");
            return new Read(root, null);
        } catch (Exception e) {
            return new Read(null, "That code is broken or cut short (copy all of it)");
        }
    }
    //endregion

    //region What a code would change
    /// One thing a code would change: its part, where it is, what, from and to.
    public record Change(Part part, String where, String what, String from, String to) {}

    /// Everything the code would change in the chosen parts, against your setup now.
    public static List<Change> changes(Read r, Set<Part> chosen) {
        List<Change> out = new ArrayList<>();
        if (!r.ok()) return out;
        JsonObject cfg = r.obj("cfg");
        Set<Part> has = r.parts();
        var only = r.only();
        boolean elsewhere = only != null && Configs.hudConfig.hudStyle.get() != only;
        if (elsewhere && chosen.contains(Part.LAYOUT))
            out.add(new Change(Part.LAYOUT, "HUD places", "Where your HUDs go in the " + (only == FOER ? "FOE-R" : "FOE+") + " style (you use the other now)", "yours", "theirs"));
        for (Opt o : options()) {
            if (!chosen.contains(o.part()) || !has.contains(o.part())) continue;
            if (only != null && (o.key().equals("hud.hudStyle") || (elsewhere && placeOpt(o)))) continue;
            Object next = o.field().getDefault();
            if (cfg != null && cfg.has(o.key())) {
                Object v = read(o.field(), cfg.get(o.key()));
                if (v != null) next = v;
            }
            Object now = o.field().get();
            if (!same(now, next)) out.add(new Change(o.part(), o.group(), o.name(), show(now), show(next)));
        }
        if (chosen.contains(Part.SOUNDS) && has.contains(Part.SOUNDS)) {
            JsonObject sounds = r.obj("sounds");
            Set<String> keep = keepSounds(r);
            for (NotifySounds.Kind k : NotifySounds.KINDS) {
                if (keep.contains(k.id())) continue;
                NotifySounds.Setting now = NotifySounds.get(k.id());
                NotifySounds.Setting next = NotifySounds.defaults(k.id());
                if (sounds != null && sounds.has(k.id())) {
                    try {
                        NotifySounds.Setting s = GSON.fromJson(sounds.get(k.id()), NotifySounds.Setting.class);
                        if (s != null) next = s;
                    } catch (RuntimeException ignored) {}
                }
                if (!GSON.toJsonTree(now).equals(GSON.toJsonTree(next)))
                    out.add(new Change(Part.SOUNDS, "Sounds", NotifySounds.kindName(k.id()), soundWords(k.id(), now), soundWords(k.id(), next)));
            }
        }
        if (chosen.contains(Part.HUDS) && has.contains(Part.HUDS)) {
            // HUDs put inside other HUDs: each host and what it holds
            JsonObject now = dannypx.foe.screens.element.hud.HudCombine.shareExport() instanceof JsonObject o ? o : new JsonObject();
            JsonObject next = r.obj("combine") != null ? r.obj("combine") : new JsonObject();
            Set<String> hosts = new java.util.LinkedHashSet<>(next.keySet());
            hosts.addAll(now.keySet());
            for (String host : hosts) {
                String from = members(now.get(host)), to = members(next.get(host));
                if (!from.equals(to)) out.add(new Change(Part.HUDS, "Combined HUDs", hudName(host) + " holds", from, to));
            }
            // each HUD's look from the HUD Editor (spacing, colours, lines; your pictures stay)
            JsonObject lookNow = HudLooks.shareExport(false), lookNext = r.obj("looks") != null ? r.obj("looks") : new JsonObject();
            Set<String> ids = new java.util.TreeSet<>(lookNext.keySet());
            ids.addAll(lookNow.keySet());
            for (String id : ids) {
                JsonElement a1 = lookNow.get(id), b1 = lookNext.get(id);
                if (Objects.equals(a1, b1)) continue;
                out.add(new Change(Part.HUDS, "HUD Editor", hudName(id) + " look", a1 == null ? "as it starts" : "yours", b1 == null ? "as it starts" : "theirs"));
            }
        }
        if (chosen.contains(Part.LAYOUT) && has.contains(Part.LAYOUT)) {
            JsonElement fineNow = elsewhere ? r.obj("places") : dannypx.foe.helper.HudFine.shareExport();
            JsonObject fineNext = r.obj("places") != null ? r.obj("places") : new JsonObject();
            if (!fineNext.equals(fineNow))
                out.add(new Change(Part.LAYOUT, "HUD places", "Exact places (to the pixel)", count(fineNow) + " HUDs", fineNext.size() + " HUDs"));
            JsonObject styles = r.obj("styles");
            if (styles != null) for (String st : styles.keySet()) {
                String nm = st.equals("FOE_R") ? "FOE-R style" : st.equals("FOE_PLUS") ? "FOE+ style" : st;
                // only when theirs differs from where yours go in that style
                JsonObject mine = null;
                try { mine = HudStyleLayouts.copyOf(dannypx.foe.type.HudStyle.valueOf(st)); } catch (RuntimeException ignored) {}
                if (mine != null && mine.equals(styles.get(st))) continue;
                out.add(new Change(Part.LAYOUT, "HUD places", "Where HUDs go when you switch to the " + nm, "yours", "theirs"));
            }
        }
        return out;
    }

    private static int count(JsonElement e) {
        return e != null && e.isJsonObject() ? e.getAsJsonObject().size() : 0;
    }

    /// "Community Catches, Events" from a host's list (or "nothing").
    private static String members(JsonElement e) {
        if (e == null || !e.isJsonArray() || e.getAsJsonArray().isEmpty()) return "nothing";
        List<String> n = new ArrayList<>();
        for (JsonElement m : e.getAsJsonArray()) n.add(hudName(m.getAsString()));
        return String.join(", ", n);
    }

    private static String hudName(String id) {
        try {
            String n = dannypx.foe.screens.element.hud.HudCombine.name(id);
            if (n != null && !n.equals(id)) return n;
        } catch (RuntimeException ignored) {}
        String n = id.replace("PanelElement", "").replace("Element", "");
        return n.replaceAll("([a-z])([A-Z])", "$1 $2");
    }

    private static Set<String> keepSounds(Read r) {
        Set<String> keep = new HashSet<>();
        if (r.root() != null && r.root().has("keepSounds") && r.root().get("keepSounds").isJsonArray())
            for (JsonElement e : r.root().getAsJsonArray("keepSounds")) keep.add(e.getAsString());
        return keep;
    }

    /// The sounds the code leaves as you have them (the sharer's own files), by name.
    public static List<String> keptSoundNames(Read r) {
        List<String> out = new ArrayList<>();
        for (String id : keepSounds(r)) out.add(NotifySounds.kindName(id));
        return out;
    }

    private static boolean same(Object a, Object b) {
        if (a instanceof Number x && b instanceof Number y) return Math.abs(x.doubleValue() - y.doubleValue()) < 1e-6;
        return Objects.equals(a, b);
    }

    private static String show(Object v) {
        if (v instanceof Boolean b) return b ? "On" : "Off";
        if (v instanceof Float f) return f == Math.rint(f) ? String.valueOf(Math.round(f)) : String.format(Locale.ROOT, "%.2f", f);
        if (v instanceof Double d) return d == Math.rint(d) ? String.valueOf(Math.round(d)) : String.format(Locale.ROOT, "%.2f", d);
        if (v instanceof Enum<?> e) {
            String n = e.name().replace('_', ' ').toLowerCase(Locale.ROOT);
            return n.isEmpty() ? n : Character.toUpperCase(n.charAt(0)) + n.substring(1);
        }
        String s = String.valueOf(v);
        return s.isEmpty() ? "(none)" : s;
    }

    private static String soundWords(String id, NotifySounds.Setting s) {
        if (s.muted) return "None (muted)";
        String sound = s.sound == null || s.sound.isBlank() ? "Server's own" : s.sound.replace("minecraft:", "").replace("foeplus:file/", "file: ").replace("foeplus:", "");
        if (!s.on) return sound + " (off)";
        return sound + (Math.abs(s.volume - 1f) > 0.01 ? String.format(Locale.ROOT, " · %d%%", Math.round(s.volume * 100)) : "");
    }

    /// One HUD on the little screen in the preview: its name and box, each 0-1 of the screen.
    /// A box on the preview (0-1 of the screen). A HUD's: its HUD Editor id (`look`), and the HUDs combined into it,
    /// stacked under it and beside it on its left and right (their names; ones stacked at a side together, a line each),
    /// drawn as the one box they make.
    public record Box(String name, float x, float y, float w, float h, boolean bar, String look,
                      List<String> stacked, List<String> left, List<String> right) {
        public Box(String name, float x, float y, float w, float h, boolean bar) {
            this(name, x, y, w, h, bar, null, List.of(), List.of(), List.of());
        }

        /// The HUDs it's made of, in order, with how each sits ("Timers", "Social (inside)", "All-Time Stats (left)").
        public List<String> partsTold() {
            List<String> out = new ArrayList<>();
            for (String s : left) for (String n : s.split("\n")) out.add(n + " (on its left)");
            for (String n : stacked) out.add(n + " (inside, under it)");
            for (String s : right) for (String n : s.split("\n")) out.add(n + " (on its right)");
            return out;
        }
    }

    /// A HUD the preview draws: its settings' stem, name, HUD Editor id (null: not a text HUD), "show it" switch, the
    /// one HUD Style it's only in (null: both), whether it only sits top-centre, and its usual size.
    private record Hud(String stem, String name, String look, String show, dannypx.foe.type.HudStyle only, boolean topOnly, int w, int h) {}

    private static final dannypx.foe.type.HudStyle PLUS = dannypx.foe.type.HudStyle.FOE_PLUS, FOER = dannypx.foe.type.HudStyle.FOE_R;
    private static final List<Hud> HUD_LIST = List.of(
            new Hud("contestPanel", "Contest", "ContestPanelElement", "showContestPanel", null, false, 110, 50),
            new Hud("dailyQuestPanel", "Daily Quests", "DailyQuestPanelElement", "showDailyQuestPanel", null, false, 120, 60),
            new Hud("statsPanel", "All-Time Stats", "StatsPanelElement", "showStatsPanel", null, false, 120, 80),
            new Hud("questPanel", "Quests", "QuestPanelElement", "showQuestPanel", null, false, 120, 60),
            new Hud("petPanel", "Pet", "PetPanelElement", "showPetPanel", null, false, 120, 70),
            new Hud("baitPanel", "Bait", "BaitPanelElement", "showBaitPanel", null, false, 120, 28),
            new Hud("alertPanel", "Alerts", "AlertPanelElement", "showAlertPanel", null, false, 110, 30),
            new Hud("luckScalePanel", "Luck & Scale", "LuckScalePanelElement", "showLuckScalePanel", null, false, 110, 30),
            new Hud("powerPanel", "Power", "PowerPanelElement", "showPowerPanel", null, false, 110, 30),
            new Hud("timersPanel", "Timers", "TimersPanelElement", "showTimersPanel", null, false, 120, 60),
            new Hud("communityPanel", "Community Catches", "CommunityPanelElement", "showCommunityPanel", null, false, 120, 40),
            new Hud("crewPanel", "Crew", "CrewPanelElement", "showCrewPanel", null, false, 110, 40),
            new Hud("eventsPanel", "Events", "EventsPanelElement", "showEventsPanel", null, false, 120, 40),
            new Hud("miniEventPanel", "Mini Event", "MiniEventPanelElement", "showMiniEventPanel", null, false, 120, 40),
            new Hud("seasonEventPanel", "Event", "SeasonEventPanelElement", "showSeasonEventPanel", null, false, 120, 40),
            new Hud("candyCanePanel", "Candy Canes", "CandyCanePanelElement", "seasonEventCandyOwnPanel", null, false, 80, 14),
            new Hud("sessionStatsPanel", "Session Stats", "SessionStatsPanelElement", "showSessionStatsPanel", null, false, 120, 70),
            new Hud("gearWarning", "Gear Warning", "GearWarningPanelElement", "showGearWarning", null, false, 120, 30),
            new Hud("inventoryWarningPanel", "Inventory Warning", "InventoryWarningPanelElement", "showInventoryWarningPanel", null, false, 120, 24),
            new Hud("chummerPanel", "Chummer", "ChummerPanelElement", "showChummerPanel", null, false, 110, 30),
            new Hud("fpsPanel", "FPS", "FpsPanelElement", "showFpsPanel", null, false, 60, 14),
            new Hud("instancePanel", "Instance", "InstancePanelElement", "showInstancePanel", null, false, 90, 14),
            new Hud("lastCaughtPanel", "Last Caught", "LastCaughtPanelElement", "showLastCaughtPanel", null, false, 120, 40),
            new Hud("profileElement", "Profile", null, "showProfileElement", FOER, false, 160, 42),
            new Hud("petElement", "Pet (FOE-R box)", null, "showPetElement", FOER, false, 160, 42),
            new Hud("locationElement", "Location", null, "showLocationElement", FOER, false, 160, 36),
            new Hud("catchPopup", "Catch popup", null, "showCatchPopup", null, true, 160, 60),
            new Hud("petPopup", "Pet popup", null, "showPetPopup", null, true, 160, 60),
            new Hud("notifierElement", "Notifier", null, "showNotifierElement", null, false, 200, 30));

    /// The HUD Style the code's setup uses.
    public static dannypx.foe.type.HudStyle styleOf(Read r) {
        if (r.only() != null) return r.only();
        return val(r, "hudStyle", null) instanceof dannypx.foe.type.HudStyle st ? st : PLUS;
    }

    /// Whether the code has their own places for `style` (the style they don't use now): kept from when they last used it.
    public static boolean hasStyle(Read r, dannypx.foe.type.HudStyle style) {
        if (style == styleOf(r)) return true;
        JsonObject styles = r.obj("styles");
        return styles != null && styles.has(style.name()) && styles.get(style.name()).isJsonObject();
    }

    /// A HUD setting with the code put in: the code's (or the setting's start, for one it didn't change) when the code
    /// has that part, else yours as it is. `layout`: one HUD Style's own places, over the code's.
    private static Object val(Read r, String field, JsonObject layout) {
        Opt o = find("hud." + field);
        if (layout != null && layout.has(field) && o != null) {
            Object v = read(o.field(), layout.get(field));
            if (v != null) return v;
        }
        if (o != null) return r.parts().contains(o.part()) ? valueIn(o, r.obj("cfg")) : o.field().get();
        try {
            Object f = Configs.hudConfig.getClass().getField(field).get(Configs.hudConfig);
            return f instanceof ValidatedField<?> v ? v.get() : null;
        } catch (ReflectiveOperationException | RuntimeException e) {
            return null;
        }
    }

    private static float num(Object v, float or) {
        return v instanceof Number n ? n.floatValue() : or;
    }

    /// A HUD's place (0-1): its exact place (kept when dragged) while it still says the same whole percent.
    private static float place(Read r, String field, JsonObject layout, JsonObject exact) {
        float whole = num(val(r, field, layout), 0f);
        String k = "hud." + field;
        if (exact != null && exact.has(k)) {
            try {
                float e = exact.get(k).getAsFloat();
                if (Math.round(e * 100f) == Math.round(whole)) return e;
            } catch (RuntimeException ignored) {}
        }
        return whole / 100f;
    }

    /// Every HUD that shows with the code put in, in `style`, where it'd be on your screen (at your screen's shape).
    public static List<Box> boxes(Read r, dannypx.foe.type.HudStyle style) {
        List<Box> out = new ArrayList<>();
        Minecraft mc = Minecraft.getInstance();
        float sw = Math.max(1, mc.getWindow().getGuiScaledWidth()), sh = Math.max(1, mc.getWindow().getGuiScaledHeight());
        JsonObject layout = null;
        if (style != styleOf(r)) {
            JsonObject styles = r.obj("styles");
            if (styles != null && styles.has(style.name()) && styles.get(style.name()).isJsonObject()) layout = styles.getAsJsonObject(style.name());
        }
        JsonObject exact = r.parts().contains(Part.LAYOUT) ? r.obj("places")
                : dannypx.foe.helper.HudFine.shareExport() instanceof JsonObject o ? o : null;
        JsonObject combine = r.parts().contains(Part.HUDS) ? r.obj("combine")
                : dannypx.foe.screens.element.hud.HudCombine.shareExport() instanceof JsonObject o ? o : null;
        if (r.parts().contains(Part.HUDS) && combine == null) combine = new JsonObject();
        JsonObject beside = r.parts().contains(Part.HUDS) ? r.obj("beside")
                : dannypx.foe.screens.element.hud.HudCombine.shareExportBeside() instanceof JsonObject o ? o : null;
        if (beside == null) beside = new JsonObject();
        boolean foeR = style == FOER;

        // the bars across the screen
        if (!foeR && Boolean.TRUE.equals(val(r, "showTopBar", null))) {
            float s = num(val(r, "topBarScale", null), 1f);
            out.add(new Box("Top bar", 0f, 0f, 1f, Math.min(0.2f, (8 * 2 + 9) * s / sh), true));
        }
        if (foeR && Boolean.TRUE.equals(val(r, "showFoeRHotbar", null))) {
            float s = num(val(r, "foeRHotbarScale", null), 1f), w = 184 * s, h = 24 * s;
            float px = num(val(r, "foeRHotbarX", null), -1f), py = num(val(r, "foeRHotbarY", null), -1f);
            float x = px < 0 || py < 0 ? sw / 2f - w / 2f : px / 100f * sw, y = px < 0 || py < 0 ? sh - h : py / 100f * sh;
            out.add(rect("Bottom bar", x, y, w, h, sw, sh, true));
        } else {
            float hs = num(val(r, "gameHotbarScale", null), 1f), hx = num(val(r, "gameHotbarX", null), -1f), hy = num(val(r, "gameHotbarY", null), -1f);
            float hw = 182 * hs, hh2 = 22 * hs;
            out.add(rect("Hotbar", hx < 0 || hy < 0 ? sw / 2f - hw / 2f : hx / 100f * sw, hx < 0 || hy < 0 ? sh - hh2 : hy / 100f * sh, hw, hh2, sw, sh, true));
        }
        if (Boolean.TRUE.equals(val(r, "showEquipmentBar", null)) && !(foeR && Boolean.TRUE.equals(val(r, "showFoeRHotbar", null)))) {
            float s = num(val(r, "equipmentBarScale", null), 0.8f), w = 130 * s, h = 21 * s;
            float px = num(val(r, "equipmentBarX", null), -1f), py = num(val(r, "equipmentBarY", null), -1f);
            float x, y;
            if (px < 0 || py < 0) {
                x = (Math.round(sw / 2f / s) - 65) * s;
                y = (Math.round(sh / s) - num(val(r, "equipmentBarOffsetFromBottom", null), 28f) - 20) * s;
            } else { x = px / 100f * sw; y = py / 100f * sh; }
            out.add(rect("Equipment bar", x, y, w, h, sw, sh, true));
        }

        for (Hud h : HUD_LIST) {
            if (h.only() != null && h.only() != style) continue;
            if (!Boolean.TRUE.equals(val(r, h.show(), null))) continue;
            if (h.stem().equals("petPopup") && val(r, "petCatchStyle", null) == dannypx.foe.type.CatchPopupStyle.BOX) continue;
            // inside another HUD that's showing: it shows there, not on its own
            if (h.look() != null && combine != null) {
                String host = hostIn(combine, h.look());
                Hud hh = host == null ? null : HUD_LIST.stream().filter(x -> host.equals(x.look())).findFirst().orElse(null);
                if (hh != null && Boolean.TRUE.equals(val(r, hh.show(), null))) continue;
            }
            // beside another HUD that's showing: a column of that one's box, not a box of its own
            if (h.look() != null) {
                String bh = besideHostIn(beside, h.look());
                Hud bhh = bh == null ? null : HUD_LIST.stream().filter(x -> bh.equals(x.look())).findFirst().orElse(null);
                if (bhh != null && Boolean.TRUE.equals(val(r, bhh.show(), null))) continue;
            }
            float x = place(r, h.stem() + "XPosition", layout, exact), y = place(r, h.stem() + "YPosition", layout, exact);
            dannypx.foe.type.Alignment a = h.topOnly() ? dannypx.foe.type.Alignment.TOP
                    : val(r, h.stem() + "Alignment", layout) instanceof dannypx.foe.type.Alignment al ? al : dannypx.foe.type.Alignment.TOP_LEFT;
            float scale = num(val(r, h.stem() + "Scale", null), 1f);
            float[] own = sizeOf(h, scale);
            float w = own[0], hh = own[1];
            // the HUDs inside it, one under another, and those beside it: the one box they make together
            List<String> stacked = new ArrayList<>(), left = new ArrayList<>(), rightOf = new ArrayList<>();
            if (h.look() != null && combine != null && combine.has(h.look()) && combine.get(h.look()).isJsonArray()) {
                for (JsonElement m : combine.getAsJsonArray(h.look())) {
                    Hud mh = m.isJsonPrimitive() ? HUD_LIST.stream().filter(xx -> m.getAsString().equals(xx.look())).findFirst().orElse(null) : null;
                    if (mh == null || !Boolean.TRUE.equals(val(r, mh.show(), null))) continue;
                    float[] ms = sizeOf(mh, scale);
                    w = Math.max(w, ms[0]);
                    hh += ms[1] - 8 * scale;
                    stacked.add(mh.name());
                }
            }
            if (h.look() != null) for (var e : beside.entrySet()) {
                if (!e.getValue().isJsonArray() || e.getValue().getAsJsonArray().size() < 2) continue;
                if (!h.look().equals(e.getValue().getAsJsonArray().get(0).getAsString())) continue;
                Hud mh = HUD_LIST.stream().filter(xx -> e.getKey().equals(xx.look())).findFirst().orElse(null);
                if (mh == null || !Boolean.TRUE.equals(val(r, mh.show(), null))) continue;
                float[] ms = sizeOf(mh, scale);
                String names = mh.name();
                // the ones stacked there under it
                if (combine != null && combine.has(e.getKey()) && combine.get(e.getKey()).isJsonArray()) for (JsonElement m : combine.getAsJsonArray(e.getKey())) {
                    Hud uh = m.isJsonPrimitive() ? HUD_LIST.stream().filter(xx -> m.getAsString().equals(xx.look())).findFirst().orElse(null) : null;
                    if (uh == null || !Boolean.TRUE.equals(val(r, uh.show(), null))) continue;
                    float[] us = sizeOf(uh, scale);
                    ms = new float[]{Math.max(ms[0], us[0]), ms[1] + us[1] - 8 * scale};
                    names += "\n" + uh.name();
                }
                w += ms[0] - 20 * scale;
                hh = Math.max(hh, ms[1]);
                ("left".equals(e.getValue().getAsJsonArray().get(1).getAsString()) ? left : rightOf).add(names);
            }
            boolean right = a == dannypx.foe.type.Alignment.TOP_RIGHT || a == dannypx.foe.type.Alignment.BOTTOM_RIGHT || a == dannypx.foe.type.Alignment.RIGHT;
            boolean bottom = a == dannypx.foe.type.Alignment.BOTTOM_LEFT || a == dannypx.foe.type.Alignment.BOTTOM_RIGHT || a == dannypx.foe.type.Alignment.BOTTOM;
            boolean centred = a == dannypx.foe.type.Alignment.TOP || a == dannypx.foe.type.Alignment.BOTTOM || a == dannypx.foe.type.Alignment.CENTER;
            float ax = right ? sw - sw * x : sw * x, ay = bottom ? sh - sh * y : sh * y;
            float bx = centred ? ax - w / 2f : right ? ax - w : ax, by = bottom ? ay - hh : ay;
            Box plain = rect(h.name(), bx, by, w, hh, sw, sh, false);
            out.add(new Box(plain.name(), plain.x(), plain.y(), plain.w(), plain.h(), false, h.look(), stacked, left, rightOf));
            continue;
        }
        if (Boolean.TRUE.equals(val(r, "catchRingOn", null))) {
            float side = 2 * dannypx.foe.handler.renderer.CatchRing.reach(num(val(r, "catchRingScale", null), 1f));
            float cx = num(val(r, "catchRingX", null), 45f) / 100f * sw, cy = num(val(r, "catchRingY", null), 50f) / 100f * sh;
            out.add(rect("Catch ring", cx - side / 2f, cy - side / 2f, side, side, sw, sh, false));
        }
        return out;
    }

    private static Object curScale(String stem) {
        try {
            Object f = Configs.hudConfig.getClass().getField(stem + "Scale").get(Configs.hudConfig);
            return f instanceof ValidatedField<?> v ? v.get() : null;
        } catch (ReflectiveOperationException | RuntimeException e) {
            return null;
        }
    }

    /// A HUD's size on its own (GUI pixels) at `scale`: as yours is drawn now when it's on its own, else about the usual.
    private static float[] sizeOf(Hud h, float scale) {
        float w = h.w() * scale, hh = h.h() * scale;
        if (h.look() == null) return new float[]{w, hh};
        boolean mineAlone = dannypx.foe.screens.element.hud.HudCombine.members(h.look()).isEmpty()
                && dannypx.foe.screens.element.hud.HudCombine.besideOf(h.look()).isEmpty();
        int[] drawn = dannypx.foe.screens.element.hud.PanelElement.DRAWN.get(h.look());
        if (mineAlone && drawn != null && drawn[2] > 4 && drawn[3] > 4) {
            Object mine = curScale(h.stem());
            float ms = mine instanceof Number n && n.floatValue() > 0 ? n.floatValue() : 1f;
            w = drawn[2] / ms * scale;
            hh = drawn[3] / ms * scale;
        }
        return new float[]{w, hh};
    }

    /// The HUD `member` is set beside in a code's "beside" (member → [host, side]), or null.
    private static String besideHostIn(JsonObject beside, String member) {
        JsonElement v = beside.get(member);
        return v != null && v.isJsonArray() && v.getAsJsonArray().size() >= 1 ? v.getAsJsonArray().get(0).getAsString() : null;
    }

    /// A HUD's look as it would be with this code: theirs when the code has HUD looks, else yours.
    public static HudLooks.Look lookOf(Read r, String look) {
        if (look == null) return new HudLooks.Look();
        JsonObject theirs = r != null && r.parts().contains(Part.HUDS) ? r.obj("looks") : null;
        if (theirs == null) return HudLooks.get(look);
        HudLooks.Look l = new HudLooks.Look();
        if (theirs.has(look)) {
            try {
                HudLooks.Look read = new com.google.gson.Gson().fromJson(theirs.get(look), HudLooks.Look.class);
                if (read != null) l = read;
            } catch (RuntimeException ignored) {
                // their look for it can't be read: the usual
            }
        }
        return l;
    }

    private static String hostIn(JsonObject combine, String member) {
        for (var e : combine.entrySet()) {
            if (!e.getValue().isJsonArray()) continue;
            for (JsonElement m : e.getValue().getAsJsonArray())
                if (m.isJsonPrimitive() && member.equals(m.getAsString())) return e.getKey();
        }
        return null;
    }

    /// A box in GUI pixels, kept on screen, as 0-1 of the screen.
    private static Box rect(String name, float x, float y, float w, float h, float sw, float sh, boolean bar) {
        w = Math.min(w, sw);
        h = Math.min(h, sh);
        x = Math.max(0, Math.min(sw - w, x));
        y = Math.max(0, Math.min(sh - h, y));
        return new Box(name, x / sw, y / sh, w / sw, h / sh, bar);
    }

    private static Object valueIn(Opt o, JsonObject cfg) {
        if (cfg != null && cfg.has(o.key())) {
            Object v = read(o.field(), cfg.get(o.key()));
            if (v != null) return v;
        }
        return o.field().getDefault();
    }

    private static Opt find(String key) {
        for (Opt o : options()) if (o.key().equals(key)) return o;
        return null;
    }

    //endregion

    //region Looking at a code
    /// Your HUDs as they'd be with a code (or as they are), to draw without changing anything of yours: its settings are put
    /// in place only while {@link #run} runs, quietly (no listeners, nothing saved), and yours are back right after.
    public static final class View {
        private static Field stored;
        private static boolean looked = false;
        /// (by which setting it is: two can be alike)
        private final java.util.Map<ValidatedField<?>, Object> values = new java.util.IdentityHashMap<>();
        private java.util.Map<String, HudLooks.Look> looks = null;
        private Object[] joined = null;
        private java.util.Map<String, Float> exact = null;
        private boolean in = false;

        private static Field stored() {
            if (!looked) {
                looked = true;
                try {
                    stored = ValidatedField.class.getDeclaredField("storedValue");
                    stored.setAccessible(true);
                } catch (ReflectiveOperationException | RuntimeException e) {
                    LoggerHandler.info("Share Setup: no preview (" + e + ")");
                }
            }
            return stored;
        }

        /// Whether another setup can be shown at all.
        public static boolean works() {
            return stored() != null;
        }

        @SuppressWarnings({"unchecked", "rawtypes"})
        private void set(ValidatedField<?> f, Object v) {
            if (v == null) return;
            // (as putting it in would: a value that isn't allowed is brought into line, or left out)
            try {
                v = ((ValidatedField) f).correctEntry(v, me.fzzyhmstrs.fzzy_config.entry.EntryValidator.ValidationType.STRONG).get();
            } catch (RuntimeException e) {
                return;
            }
            if (v != null) values.put(f, v);
        }

        public void run(Runnable draw) {
            if (in || stored() == null) {
                draw.run();
                return;
            }
            ValidatedField<?>[] fields = values.keySet().toArray(new ValidatedField<?>[0]);
            Object[] was = new Object[fields.length];
            java.util.Map<String, HudLooks.Look> wasLooks = looks == null ? null : HudLooks.swap(looks);
            Object[] wasJoined = joined == null ? null : dannypx.foe.screens.element.hud.HudCombine.swap(joined);
            java.util.Map<String, Float> wasExact = exact == null ? null : dannypx.foe.helper.HudFine.swap(exact);
            int n = 0;
            in = true;
            try {
                for (; n < was.length; n++) {
                    was[n] = stored.get(fields[n]);
                    stored.set(fields[n], values.get(fields[n]));
                }
                draw.run();
            } catch (IllegalAccessException e) {
                LoggerHandler.error(e);
            } finally {
                in = false;
                for (int i = 0; i < n; i++) try {
                    stored.set(fields[i], was[i]);
                } catch (IllegalAccessException e) {
                    LoggerHandler.error(e);
                }
                if (wasLooks != null) HudLooks.swap(wasLooks);
                if (wasJoined != null) dannypx.foe.screens.element.hud.HudCombine.swap(wasJoined);
                if (wasExact != null) dannypx.foe.helper.HudFine.swap(wasExact);
            }
        }
    }

    /// Your own HUDs, as they are.
    public static View view() {
        View v = new View();
        quiet(v);
        return v;
    }

    /// What only shows now and then (and would be over the rest with its made-up lines) isn't in the picture.
    private static void quiet(View v) {
        var c = Configs.hudConfig;
        for (ValidatedField<?> f : List.of(c.showAlertPanel, c.showGearWarning, c.showInventoryWarningPanel, c.showChummerPanel, c.showNotifierElement)) v.set(f, false);
    }

    /// Your HUDs with the chosen parts of a code put in, in `style`.
    public static View view(Read r, Set<Part> chosen, dannypx.foe.type.HudStyle style) {
        View v = new View();
        JsonObject cfg = r.obj("cfg"), layout = null;
        boolean places = chosen.contains(Part.LAYOUT) && r.parts().contains(Part.LAYOUT), looks = chosen.contains(Part.HUDS) && r.parts().contains(Part.HUDS);
        if (places && style != styleOf(r)) {
            JsonObject styles = r.obj("styles");
            if (styles != null && styles.has(style.name()) && styles.get(style.name()).isJsonObject()) layout = styles.getAsJsonObject(style.name());
        } else if (!places && style != Configs.hudConfig.hudStyle.get()) layout = HudStyleLayouts.copyOf(style);
        for (Opt o : options()) {
            if (!o.key().startsWith("hud.")) continue;
            if (chosen.contains(o.part()) && r.parts().contains(o.part())) v.set(o.field(), valueIn(o, cfg));
            String f = o.key().substring(4);
            if (layout != null && HudStyleLayouts.isPlace(f) && layout.has(f)) v.set(o.field(), read(o.field(), layout.get(f)));
        }
        v.set(Configs.hudConfig.hudStyle, style);
        if (looks) {
            v.looks = HudLooks.viewOf(r.obj("looks"));
            v.joined = dannypx.foe.screens.element.hud.HudCombine.viewOf(r.root().get("combine"), r.root().get("beside"));
        }
        // (the exact places are the ones of the style it was made in)
        if (places) v.exact = dannypx.foe.helper.HudFine.viewOf(layout == null ? r.root().get("places") : null);
        else if (layout != null) v.exact = dannypx.foe.helper.HudFine.viewOf(null);
        quiet(v);
        return v;
    }
    //endregion

    //region Putting a code in
    private static Path backupFile() {
        return net.fabricmc.loader.api.FabricLoader.getInstance().getConfigDir()
                .resolve(dannypx.foe.FishOnMCExtras.MOD_ID).resolve("setup_backup.json");
    }

    /// Puts the code's chosen parts in, after keeping your whole setup for Undo. Returns how many settings changed.
    public static int apply(Read r, Set<Part> chosen) {
        if (!r.ok()) return 0;
        Set<Part> parts = EnumSet.copyOf(chosen.isEmpty() ? EnumSet.allOf(Part.class) : chosen);
        parts.retainAll(r.parts());
        if (parts.isEmpty()) return 0;
        int changed = changes(r, parts).size();
        // your setup as it is now, all of it, for Undo
        try {
            JsonObject backup = export(EnumSet.allOf(Part.class), true);
            Files.createDirectories(backupFile().getParent());
            dannypx.foe.helper.WholeFile.write(backupFile(), GSON.toJson(backup));
        } catch (Exception e) {
            LoggerHandler.error(e);
        }
        put(r, parts, false);
        LoggerHandler.info("Share Setup: put in " + r.by() + "'s setup (" + parts + "), " + changed + " changes");
        return changed;
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static void put(Read r, Set<Part> parts, boolean full) {
        JsonObject cfg = r.obj("cfg");
        // a code for one HUD Style: your HUD Style stays; if it's the other one, its places go to that style's copy
        var only = full ? null : r.only();
        boolean elsewhere = only != null && Configs.hudConfig.hudStyle.get() != only;
        JsonObject slot = new JsonObject();
        for (Opt o : options()) {
            if (!parts.contains(o.part())) continue;
            if (only != null && o.key().equals("hud.hudStyle")) continue;
            if (elsewhere && placeOpt(o)) {
                Object v = cfg != null && cfg.has(o.key()) ? read(o.field(), cfg.get(o.key())) : null;
                slot.add(o.key().substring(4), json(v != null ? v : o.field().getDefault()));
                continue;
            }
            Object next = o.field().getDefault();
            if (cfg != null && cfg.has(o.key())) {
                Object v = read(o.field(), cfg.get(o.key()));
                if (v != null) next = v;
                else if (full) continue;
            } else if (full) continue;
            try {
                var res = ((ValidatedField) o.field()).validateAndSet(next);
                if (res.isError()) LoggerHandler.info("Share Setup: " + o.key() + " kept as it was (" + next + " isn't allowed)");
            } catch (RuntimeException e) {
                LoggerHandler.error(e);
            }
        }
        if (parts.contains(Part.HUDS)) {
            HudLooks.shareImport(r.obj("looks"), full);
            dannypx.foe.screens.element.hud.HudCombine.shareImport(r.root().get("combine"));
            dannypx.foe.screens.element.hud.HudCombine.shareImportBeside(r.root().get("beside"));
        }
        if (parts.contains(Part.LAYOUT)) {
            if (elsewhere) HudStyleLayouts.putCopy(only, slot);
            else dannypx.foe.helper.HudFine.shareImport(r.root().get("places"));
            if (only == null) HudStyleLayouts.shareImport(r.obj("styles"));
        }
        if (parts.contains(Part.SOUNDS)) NotifySounds.shareImport(r.obj("sounds"), keepSounds(r));
        Configs.hudConfig.save();
        Configs.inventoryScreenConfig.save();
        Configs.rendererConfig.save();
        Configs.mainConfig.save();
        Configs.keyBindConfig.save();
        HudStyleLayouts.adopt();
        // every setting the code had: check it took (one that didn't is named in the log)
        if (cfg != null) for (Opt o : options()) {
            if (!parts.contains(o.part()) || !cfg.has(o.key()) || placeOpt(o) && elsewhere) continue;
            Object want = read(o.field(), cfg.get(o.key()));
            if (want != null && !same(want, o.field().get()))
                LoggerHandler.info("Share Setup: " + o.key() + " is " + o.field().get() + ", the code has " + want);
        }
    }

    //region HUD presets: just where your HUDs are, which are on, their sizes, and which are combined
    /// Whether a setting is part of a HUD's layout: its place (corner, across, down), its size, or whether the HUD
    /// shows at all (never what's on it or how it looks).
    static boolean layoutOpt(Opt o) {
        if (!o.key().startsWith("hud.")) return false;
        String n = o.key().substring(4);
        if (o.part() == Part.LAYOUT) return true;
        if (n.endsWith("Scale")) return true;
        return n.matches("show\\w*(Element|Panel|Bar|Hotbar|Popup|Armor|Parts|Bait|Lock)") && o.field().get() instanceof Boolean;
    }

    /// Your HUD layout as it is now (for a HUD preset).
    public static JsonObject layoutSnapshot() {
        JsonObject root = new JsonObject();
        JsonObject cfg = new JsonObject();
        for (Opt o : options()) if (layoutOpt(o)) cfg.add(o.key(), json(o.field().get()));
        root.add("cfg", cfg);
        root.add("combine", dannypx.foe.screens.element.hud.HudCombine.shareExport());
        root.add("beside", dannypx.foe.screens.element.hud.HudCombine.shareExportBeside());
        root.add("places", dannypx.foe.helper.HudFine.shareExport());
        return root;
    }

    /// Puts a HUD preset's layout in. A HUD the preset doesn't know (one added since) is left as it is.
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static void putLayout(JsonObject root) {
        if (root == null) return;
        JsonObject cfg = root.has("cfg") && root.get("cfg").isJsonObject() ? root.getAsJsonObject("cfg") : new JsonObject();
        for (Opt o : options()) {
            if (!layoutOpt(o) || !cfg.has(o.key())) continue;
            Object v = read(o.field(), cfg.get(o.key()));
            if (v == null) continue;
            try {
                ((ValidatedField) o.field()).validateAndSet(v);
            } catch (RuntimeException e) {
                LoggerHandler.error(e);
            }
        }
        if (root.has("combine")) dannypx.foe.screens.element.hud.HudCombine.shareImport(root.get("combine"));
        if (root.has("beside")) dannypx.foe.screens.element.hud.HudCombine.shareImportBeside(root.get("beside"));
        if (root.has("places")) dannypx.foe.helper.HudFine.shareImport(root.get("places"));
        Configs.hudConfig.save();
    }
    //endregion

    /// A HUD's place setting (kept for each HUD Style).
    private static boolean placeOpt(Opt o) {
        return o.key().startsWith("hud.") && HudStyleLayouts.isPlace(o.key().substring(4));
    }

    /// Whether there's a setup kept from before the last code was put in.
    public static boolean canUndo() {
        return Files.exists(backupFile());
    }

    /// When that setup was kept (0: none).
    public static long backupMade() {
        try {
            JsonObject o = GSON.fromJson(Files.readString(backupFile()), JsonObject.class);
            return o != null && o.has("made") ? o.get("made").getAsLong() : 0L;
        } catch (Exception e) {
            return 0L;
        }
    }

    /// Puts back the setup from before the last code: everything as it was. The kept copy then goes.
    public static boolean undo() {
        try {
            JsonObject o = GSON.fromJson(Files.readString(backupFile()), JsonObject.class);
            if (o == null) return false;
            put(new Read(o, null), EnumSet.allOf(Part.class), true);
            Files.deleteIfExists(backupFile());
            LoggerHandler.info("Share Setup: put your setup back as it was");
            return true;
        } catch (Exception e) {
            LoggerHandler.error(e);
            return false;
        }
    }
    //endregion

    /// Lets this class ask HudStyleLayouts which settings are a HUD's place.
    static final class HudStyleLayoutsAccess {
        static boolean isPlace(String field) {
            return HudStyleLayouts.isPlace(field);
        }
    }
}
