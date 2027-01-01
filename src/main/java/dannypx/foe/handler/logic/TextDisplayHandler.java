package dannypx.foe.handler.logic;

import dannypx.foe.handler.Handler;
import dannypx.foe.type.tuple.Pair;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.world.entity.Display;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.BiFunction;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

public class TextDisplayHandler extends Handler {
    private static TextDisplayHandler INSTANCE = new TextDisplayHandler();

    public static TextDisplayHandler instance() {
        if (INSTANCE == null) {
            INSTANCE = new TextDisplayHandler();
        }
        return INSTANCE;
    }

    //region Fields
    public static final String MARKER = "\uF064";
    /// FOE-R's logo (in the default font), shown before FOE-R users' names.
    private static final String ICON_CHAR = "\uDB80\uDC6A";
    /// FOE+'s logo (in this mod's own font, so it can't clash with the server's glyphs), shown
    /// before FOE+ users' names instead.
    private static final Component FOE_PLUS_ICON = Component.literal("\uE000").withStyle(style -> style
            .withFont(new net.minecraft.network.chat.FontDescription.Resource(
                    net.minecraft.resources.Identifier.fromNamespaceAndPath(dannypx.foe.FishOnMCExtras.MOD_ID, "foe_plus_icon"))));

    private final Map<UUID, String> USERS = new ConcurrentHashMap<>();
    /// Players using FOE+ (this merged build); they get a + after their name.
    private final Map<UUID, String> FOE_PLUS_USERS = new ConcurrentHashMap<>();
    private volatile Pattern foePlusPattern = buildPattern(Set.of());
    private final Map<Display.TextDisplay, Entry> CACHE = new WeakHashMap<>();
    { dannypx.foe.handler.logic.MemoryGuard.register("nameTags", CACHE::size, CACHE::clear); }
    private volatile Pattern pattern = build();

    public record Entry(Component source, int lineWidth, Component prefixed, Display.TextDisplay.CachedInfo info,
                        boolean animated, long builtAt) {}

    /// The FOE+ developer (@phckd): their name tag gets a rainbow + instead of the gold one.
    public static final UUID DEV_UUID = UUID.fromString("2ec73f99-8e46-49ca-993a-618df38d6171");
    /// Players given the developer's rainbow + too (their tag animates like the developer's; nothing else of the
    /// developer's comes with it).
    public static final java.util.List<UUID> RAINBOW = java.util.List.of(
            UUID.fromString("c118efff-de7d-42ac-bc8b-4012f8871770"),
            UUID.fromString("97650fa3-384c-436e-8016-ebdaa2dbad49"),
            UUID.fromString("1444eb9a-fc24-47ac-8962-63160df55dcd"));   // also a beta tester: the rainbow comes first

    /// Players given a + of their own that moves between two colours, like the rainbow one does through all of them:
    /// {from, to}.
    public static final java.util.Map<UUID, int[]> GRADIENT = java.util.Map.of(
            // Manager red to Admiral purple (the colours of the server's own Manager and Admiral badges)
            UUID.fromString("b1232dd4-845e-45d0-bb86-b3bfdca0c543"), new int[]{0xE54B5D, 0xAD3BE2},
            // Staff blue to Designer pink, as their STAFF badge
            UUID.fromString("c118efff-de7d-42ac-bc8b-4012f8871770"), new int[]{0x3D7CE0, 0xF15BB5},
            // Admin red, Lead Designer magenta, Designer pink, as their ADMIN badge
            UUID.fromString("f0ad633e-c54c-4af6-8ade-bd49286116b1"), new int[]{0xD04D44, 0xBB3999, 0xFF5BE9},
            // his evergreen pulsing into a bright green (Aidan: evergreen to darker evergreen was too dark)
            UUID.fromString("29e5272a-543f-4ba9-a3cb-cd5ec8d3dde1"), new int[]{0x05472A, 0x3DDC84},
            // aqua to pastel pink (just the +)
            UUID.fromString("4bb09b56-b73a-4dfe-b0ad-0bb4fe9621ed"), new int[]{0x55FFFF, 0xFFB3D9});

    /// The name of each one's moving +.
    static final java.util.Map<UUID, String> GRADIENT_NAMES = java.util.Map.of(
            UUID.fromString("b1232dd4-845e-45d0-bb86-b3bfdca0c543"), "Manager → Admiral",
            UUID.fromString("c118efff-de7d-42ac-bc8b-4012f8871770"), "Staff → Designer",
            UUID.fromString("f0ad633e-c54c-4af6-8ade-bd49286116b1"), "Admin → Lead Designer → Designer",
            UUID.fromString("29e5272a-543f-4ba9-a3cb-cd5ec8d3dde1"), "Evergreen → Bright Green",
            UUID.fromString("4bb09b56-b73a-4dfe-b0ad-0bb4fe9621ed"), "Aqua → Pastel Pink");

    /// The developer, or a player given the rainbow + (or a moving + of their own).
    public static boolean rainbow(UUID uuid) {
        return uuid != null && (uuid.equals(DEV_UUID) || RAINBOW.contains(uuid) || GRADIENT.containsKey(uuid));
    }

    /// This player's moving +: their own two colours, or the rainbow.
    public static Component specialMarker(UUID uuid, long nowMs) {
        int[] g = uuid == null ? null : GRADIENT.get(uuid);
        return g == null ? dannypx.foe.helper.NameTagMarker.devMarker(nowMs) : dannypx.foe.helper.NameTagMarker.gradientMarker(g, nowMs);
    }

    /// The name of this special +: Rainbow, or the player's own.
    public static String specialName(UUID uuid) {
        return uuid != null && GRADIENT_NAMES.containsKey(uuid) ? GRADIENT_NAMES.get(uuid) : "Rainbow";
    }

    /// How often the developer's rainbow + changes colour.
    private static final long DEV_MARKER_FRAME_MS = 50L;
    private String lastSpecialNames = null;

    /// FOE+ beta testers: their name tag gets a green + instead of the gold one.
    public static final java.util.List<UUID> BETA_TESTERS = java.util.List.of(
            UUID.fromString("1444eb9a-fc24-47ac-8962-63160df55dcd"));

    /// A player's current name, from the server's player list (or yours, if it's you).
    private static String nameOf(UUID uuid) {
        Minecraft mc = Minecraft.getInstance();
        if (mc == null) return null;
        if (mc.player != null && uuid.equals(mc.player.getUUID())) return mc.player.getGameProfile().name();
        if (mc.getConnection() == null) return null;
        var info = mc.getConnection().getPlayerInfo(uuid);
        return info == null ? null : info.getProfile().name();
    }

    private static String ownName() {
        Minecraft mc = Minecraft.getInstance();
        return mc == null ? null : mc.getUser().getName();
    }

    /// Names of the rainbow + players who are online (the developer first).
    private static java.util.List<String> devNames() {
        java.util.List<String> names = new java.util.ArrayList<>();
        String dev = nameOf(DEV_UUID);
        if (dev != null && !dev.isEmpty()) names.add(dev);
        for (UUID uuid : RAINBOW) {
            String name = nameOf(uuid);
            if (name != null && !name.isEmpty()) names.add(name);
        }
        for (UUID uuid : GRADIENT.keySet()) {
            String name = nameOf(uuid);
            if (name != null && !name.isEmpty()) names.add(name);
        }
        return names;
    }

    private static UUID rainbowUuid(String name) {
        if (name != null && name.equalsIgnoreCase(nameOf(DEV_UUID))) return DEV_UUID;
        for (UUID uuid : RAINBOW) if (name != null && name.equalsIgnoreCase(nameOf(uuid))) return uuid;
        for (UUID uuid : GRADIENT.keySet()) if (name != null && name.equalsIgnoreCase(nameOf(uuid))) return uuid;
        return DEV_UUID;
    }

    /// Names of the beta testers who are online.
    private static java.util.List<String> betaNames() {
        java.util.List<String> names = new java.util.ArrayList<>();
        for (UUID uuid : BETA_TESTERS) {
            String name = nameOf(uuid);
            if (name != null && !name.isEmpty()) names.add(name);
        }
        return names;
    }

    //endregion

    //region Methods
    @Override
    public void init() {
        this.clear();
    }

    public void addModUser(UUID uuid, String name) {
        this.USERS.put(uuid, name);
        this.SEEN.put(uuid, name);
        this.SEEN_PLUS.putIfAbsent(uuid, false);
        this.rebuild();
    }

    /// A player left. FOE+ users stay remembered (their + stays in the tab list and over their heads, next
    /// session too); they're only forgotten when you're near them and their FOE+ doesn't answer.
    public void removeModUser(UUID uuid) {
        boolean changed = this.USERS.remove(uuid) != null;
        if (changed) this.rebuild();
    }

    public void addFoePlusUser(UUID uuid, String name) {
        this.SEEN.put(uuid, name);
        this.SEEN_PLUS.put(uuid, true);
        long now = System.currentTimeMillis();
        Long met = this.FOE_PLUS_MET.put(uuid, now);
        // (written down again when it's someone new, or a day since they were last met)
        if (name.equals(this.FOE_PLUS_USERS.put(uuid, name)) && met != null && now - met < 86_400_000L) return;
        this.rebuild();
        saveKnown();
    }

    /// Someone remembered as a FOE+ user was near you and their FOE+ didn't answer: they don't use it now.
    public void forgetFoePlusUser(UUID uuid) {
        this.SEEN_PLUS.computeIfPresent(uuid, (k, v) -> false);
        if (this.FOE_PLUS_USERS.remove(uuid) == null) return;
        this.FOE_PLUS_COLORS.remove(uuid);
        this.FOE_PLUS_MET.remove(uuid);
        this.rebuild();
        saveKnown();
    }

    //region Remembered FOE+ users
    /// Saved: every FOE+ user you've been near (and the colour of their +), so the + is there from the
    /// moment you join, without walking by them first. Package-private for tests.
    static java.util.function.Supplier<java.nio.file.Path> KNOWN_FILE = () -> net.fabricmc.loader.api.FabricLoader.getInstance()
            .getConfigDir().resolve(dannypx.foe.FishOnMCExtras.MOD_ID).resolve("foe_plus_users.json");

    static final class Known {
        Map<String, String> names = new java.util.LinkedHashMap<>();
        Map<String, Integer> colors = new java.util.LinkedHashMap<>();
        /// When their FOE+ was last heard from.
        Map<String, Long> met = new java.util.LinkedHashMap<>();
    }

    private final Map<UUID, Long> FOE_PLUS_MET = new ConcurrentHashMap<>();
    /// Not heard from in this long: not remembered any more (the next hello brings their + back).
    static final long KEEP_KNOWN_MS = 30L * 86_400_000L;

    private void loadKnown() {
        try {
            java.nio.file.Path f = KNOWN_FILE.get();
            if (f == null || !java.nio.file.Files.exists(f)) return;
            Known k = new com.google.gson.Gson().fromJson(java.nio.file.Files.readString(f), Known.class);
            if (k == null || k.names == null) return;
            long now = System.currentTimeMillis();
            k.names.forEach((id, name) -> {
                try {
                    // (kept from before the time was: counted from now)
                    Long met = k.met == null ? null : k.met.get(id);
                    if (met != null && now - met > KEEP_KNOWN_MS) return;
                    this.FOE_PLUS_USERS.put(UUID.fromString(id), name);
                    this.FOE_PLUS_MET.put(UUID.fromString(id), met == null ? now : met);
                } catch (IllegalArgumentException ignored) {
                    // a broken line
                }
            });
            if (k.colors != null) k.colors.forEach((id, c) -> {
                try {
                    this.FOE_PLUS_COLORS.put(UUID.fromString(id), c);
                } catch (IllegalArgumentException ignored) {
                    // a broken line
                }
            });
        } catch (Throwable ignored) {
            // nothing remembered yet
        }
    }

    private void saveKnown() {
        try {
            Known k = new Known();
            this.FOE_PLUS_USERS.forEach((id, name) -> k.names.put(id.toString(), name));
            this.FOE_PLUS_COLORS.forEach((id, c) -> { if (this.FOE_PLUS_USERS.containsKey(id)) k.colors.put(id.toString(), c); });
            this.FOE_PLUS_USERS.forEach((id, name) -> k.met.put(id.toString(), this.FOE_PLUS_MET.getOrDefault(id, System.currentTimeMillis())));
            java.nio.file.Path f = KNOWN_FILE.get();
            java.nio.file.Files.createDirectories(f.getParent());
            dannypx.foe.helper.WholeFile.write(f, new com.google.gson.GsonBuilder().setPrettyPrinting().create().toJson(k));
        } catch (Throwable ignored) {
            // remembered for this session
        }
    }
    //endregion

    /// /foe users: who this session has seen running FOE-R or FOE+ (for checking name tag logos).
    /// Everyone this session's mod has detected (they're only detected while near you), kept
    /// after they move to another instance; true for FOE+ users. Cleared when you leave.
    private final Map<UUID, String> SEEN = new ConcurrentHashMap<>();
    private final Map<UUID, Boolean> SEEN_PLUS = new ConcurrentHashMap<>();

    /// /foe users: who uses FOE-R or FOE+ among the players you've been near this session and
    /// who are still online (and you). Mods can only find each other nearby, never server-wide.
    public void printDetectedUsers() {
        Minecraft mc = Minecraft.getInstance();
        java.util.List<String> foer = new java.util.ArrayList<>();
        java.util.List<String> plus = new java.util.ArrayList<>();
        if (mc.player != null) plus.add(mc.player.getName().getString() + " (you)");
        for (Map.Entry<UUID, String> e : this.SEEN.entrySet()) {
            boolean online = mc.getConnection() != null && mc.getConnection().getPlayerInfo(e.getKey()) != null;
            if (!online || (mc.player != null && e.getKey().equals(mc.player.getUUID()))) continue;
            if (Boolean.TRUE.equals(this.SEEN_PLUS.get(e.getKey()))) plus.add(e.getValue());
            else foer.add(e.getValue());
        }
        java.util.Collections.sort(foer, String.CASE_INSENSITIVE_ORDER);
        java.util.Collections.sort(plus, String.CASE_INSENSITIVE_ORDER);
        dannypx.foe.helper.FoeChat.send(dannypx.foe.helper.FoeChat.line("USERS", dannypx.foe.helper.FoeChat.AQUA)
                .append(dannypx.foe.helper.FoeChat.text("FOE+ (" + plus.size() + "): "))
                .append(dannypx.foe.helper.FoeChat.white(String.join(", ", plus))));
        dannypx.foe.helper.FoeChat.send(dannypx.foe.helper.FoeChat.line("USERS", dannypx.foe.helper.FoeChat.AQUA)
                .append(dannypx.foe.helper.FoeChat.text("FOE-R (" + foer.size() + "): "))
                .append(dannypx.foe.helper.FoeChat.white(foer.isEmpty() ? "none seen yet" : String.join(", ", foer))));
        dannypx.foe.helper.FoeChat.send(dannypx.foe.helper.FoeChat.line(null, dannypx.foe.helper.FoeChat.AQUA)
                .append(Component.literal("Online players you've been near this session. Mods only find each other nearby.").withStyle(net.minecraft.ChatFormatting.DARK_GRAY)));
    }

    /// The + colour other FOE+ users picked (index into NameTagMarker.PLUS_COLORS).
    private final Map<UUID, Integer> FOE_PLUS_COLORS = new ConcurrentHashMap<>();

    public void setFoePlusColor(UUID uuid, int index) {
        Integer old = this.FOE_PLUS_COLORS.put(uuid, index);
        if (old == null || old != index) {
            this.rebuild();
            saveKnown();
        }
    }

    /// The + colours other FOE+ users picked on the colour wheel (RGB), when they did.
    private final Map<UUID, Integer> FOE_PLUS_RGB = new ConcurrentHashMap<>();

    public void setFoePlusRgb(UUID uuid, int rgb) {
        Integer old = rgb < 0 ? this.FOE_PLUS_RGB.remove(uuid) : this.FOE_PLUS_RGB.put(uuid, rgb);
        if (old == null ? rgb >= 0 : old != rgb) this.rebuild();
    }

    /// The colour-wheel colour of this player's + (yours from your settings), or -1.
    private int customColor(UUID uuid) {
        if (uuid == null) return -1;
        Minecraft mc = Minecraft.getInstance();
        if (mc != null && mc.player != null && uuid.equals(mc.player.getUUID()))
            return dannypx.foe.screens.element.hud.GameXpBar.parse(dannypx.foe.config.Configs.rendererConfig.foePlusCustomColor.get());
        return this.FOE_PLUS_RGB.getOrDefault(uuid, -1);
    }

    /// The + for this player: their colour-wheel colour when they picked one, else `fallback`.
    private Component markerOr(UUID uuid, Component fallback) {
        int rgb = customColor(uuid);
        return rgb >= 0 ? dannypx.foe.helper.NameTagMarker.rgbMarker(rgb) : fallback;
    }

    /// You picked a new colour for your own +: build the tags again.
    public void onOwnColorChanged() {
        this.clearCache();
    }

    /// What this player picked: yours from your settings, others' from their colour message
    /// (-1 when nothing was received).
    private int chosenColor(UUID uuid, int ownColor) {
        Minecraft mc = Minecraft.getInstance();
        if (uuid == null) return -1;
        if (mc != null && mc.player != null && uuid.equals(mc.player.getUUID())) return ownColor;
        return this.FOE_PLUS_COLORS.getOrDefault(uuid, -1);
    }

    private static UUID betaUuid(String name) {
        for (UUID uuid : BETA_TESTERS) {
            if (name.equalsIgnoreCase(nameOf(uuid))) return uuid;
        }
        return null;
    }

    /// The UUID of the FOE+ user with this name (you included), or null.
    private UUID uuidOf(String name, String ownName) {
        Minecraft mc = Minecraft.getInstance();
        if (ownName != null && ownName.equalsIgnoreCase(name) && mc != null && mc.player != null) return mc.player.getUUID();
        for (Map.Entry<UUID, String> e : this.FOE_PLUS_USERS.entrySet()) if (e.getValue().equalsIgnoreCase(name)) return e.getKey();
        return null;
    }

    private int colorOf(String name, String ownName, int ownColor) {
        if (ownName != null && ownName.equalsIgnoreCase(name)) return ownColor;
        for (Map.Entry<UUID, String> e : this.FOE_PLUS_USERS.entrySet()) {
            if (e.getValue().equalsIgnoreCase(name)) return this.FOE_PLUS_COLORS.getOrDefault(e.getKey(), 0);
        }
        return 0;
    }

    /// The + a player shows in the tab list after their name, in the colour they picked (the developer's rainbow and
    /// the beta testers' green unless they picked a colour), or null when they aren't seen running FOE+.
    public Component tabMarker(UUID uuid) {
        if (uuid == null || !dannypx.foe.config.Configs.rendererConfig.showFoePlusTabMarker.get()) return null;
        Minecraft mc = Minecraft.getInstance();
        int ownColor = dannypx.foe.config.Configs.rendererConfig.foePlusColor.get();
        boolean own = mc != null && mc.player != null && uuid.equals(mc.player.getUUID());
        int picked = chosenColor(uuid, ownColor);
        if (rainbow(uuid)) {
            return markerOr(uuid, dannypx.foe.helper.NameTagMarker.isListColor(picked) ? dannypx.foe.helper.NameTagMarker.colorMarker(picked)
                    : specialMarker(uuid, System.currentTimeMillis()));
        }
        if (BETA_TESTERS.contains(uuid)) {
            return markerOr(uuid, dannypx.foe.helper.NameTagMarker.isListColor(picked) ? dannypx.foe.helper.NameTagMarker.colorMarker(picked)
                    : dannypx.foe.helper.NameTagMarker.BETA_MARKER);
        }
        if (own || this.FOE_PLUS_USERS.containsKey(uuid)) return markerOr(uuid, dannypx.foe.helper.NameTagMarker.colorMarker(Math.max(0, picked)));
        return null;
    }

    /// Package-private for tests: the FOE+ icon before FOE+ users' names above their heads is on.
    static java.util.function.BooleanSupplier SHOW_ICON = () -> dannypx.foe.config.Configs.rendererConfig.showFoePlusIcon.get();

    public boolean isFoePlusUser(UUID uuid) {
        return this.FOE_PLUS_USERS.containsKey(uuid);
    }

    public boolean contains(UUID uuid) {
        return this.USERS.containsKey(uuid);
    }

    public boolean matches(String text) {
        return this.pattern.matcher(text).find();
    }

    private void rebuild() {
        this.pattern = build();
        this.foePlusPattern = buildPattern(new LinkedHashSet<>(this.FOE_PLUS_USERS.values()));
        Minecraft mc = Minecraft.getInstance();
        if (mc != null) mc.execute(this::clearCache);
        else this.clearCache();
    }

    private void clearCache() {
        this.CACHE.clear();
    }

    /// A new session: who's been seen is forgotten, but the remembered FOE+ users are back straight away.
    public void clear() {
        SEEN.clear();
        SEEN_PLUS.clear();
        USERS.clear();
        FOE_PLUS_USERS.clear();
        FOE_PLUS_COLORS.clear();
        loadKnown();
        rebuild();
    }

    public void onLeave() {
        this.clear();
    }

    public Component apply(Component original) {
        return applyFor(original, devNames(), betaNames(), System.currentTimeMillis(),
                dannypx.foe.config.Configs.rendererConfig.showFoePlusMarker.get(), ownName(),
                dannypx.foe.config.Configs.rendererConfig.foePlusColor.get());
    }

    /// Package-private for tests: the rainbow + players' (the developer's) and beta testers' names if they're online.
    Component applyFor(Component original, java.util.List<String> devNames, java.util.List<String> betaNames, long nowMs, boolean markers,
                       String ownName, int ownColor) {
        String s = original.getString();
        if (!s.contains(MARKER)) return original;
        String devName = devNames.stream().filter(n -> isDevTag(s, n)).findFirst().orElse(null);
        boolean dev = devName != null;
        UUID devId = dev ? rainbowUuid(devName) : DEV_UUID;
        String beta = dev ? null : betaNames.stream().filter(n -> isDevTag(s, n)).findFirst().orElse(null);
        if (!dev && beta == null && !this.matches(s)) return original;
        Component named;
        if (!markers) named = original;
        else if (dev) {
            // The developer (or a rainbow + player): rainbow, unless they picked one of the normal colours.
            int picked = chosenColor(devId, ownColor);
            named = customColor(devId) >= 0
                    ? dannypx.foe.helper.NameTagMarker.insertAfter(original, devName, dannypx.foe.helper.NameTagMarker.rgbMarker(customColor(devId)))
                    : dannypx.foe.helper.NameTagMarker.isListColor(picked)
                    ? dannypx.foe.helper.NameTagMarker.insertAfter(original, devName, dannypx.foe.helper.NameTagMarker.colorMarker(picked))
                    : dannypx.foe.helper.NameTagMarker.insertAfter(original, devName, specialMarker(devId, nowMs));
        } else if (beta != null) {
            // A beta tester: green, unless they picked one of the normal colours.
            UUID betaId = betaUuid(beta);
            int picked = chosenColor(betaId, ownColor);
            named = dannypx.foe.helper.NameTagMarker.insertAfter(original, beta, markerOr(betaId, dannypx.foe.helper.NameTagMarker.isListColor(picked)
                    ? dannypx.foe.helper.NameTagMarker.colorMarker(picked) : dannypx.foe.helper.NameTagMarker.BETA_MARKER));
        }
        else {
            // Everyone else: the + in the colour they picked (gold until they pick one).
            java.util.regex.Matcher m = this.foePlusPattern.matcher(s);
            named = m.find()
                    ? dannypx.foe.helper.NameTagMarker.insertAfter(original, m.group(),
                            markerOr(uuidOf(m.group(), ownName), dannypx.foe.helper.NameTagMarker.colorMarker(colorOf(m.group(), ownName, ownColor))))
                    : original;
        }
        // FOE+ users (you, the developer, beta testers, anyone seen running FOE+) get the FOE+
        // logo; FOE-R users keep FOE-R's.
        boolean foePlus = dev || beta != null || this.foePlusPattern.matcher(s).find();
        if (foePlus && !SHOW_ICON.getAsBoolean()) return named;     // the FOE+ icon turned off
        Component icon = foePlus ? FOE_PLUS_ICON : Component.literal(ICON_CHAR);
        return Component.empty().append(icon).append(" ").append(named);
    }

    /// Long held-item names over pets, shortened ("Equipped Item: Titan's Graceful Necklace" → "Titan's
    /// Necklace"), keeping their colours. The text itself when there's nothing to shorten.
    public static Component shortNames(Component text) {
        if (text == null || !text.getString().contains("Graceful Necklace")) return text;
        net.minecraft.network.chat.MutableComponent out = Component.empty();
        text.visit((style, part) -> {
            out.append(Component.literal(part.replaceAll("(Titan[\u2019']s) Graceful Necklace", "$1 Necklace")).withStyle(style));
            return java.util.Optional.empty();
        }, net.minecraft.network.chat.Style.EMPTY);
        return out;
    }

    private static boolean isDevTag(String text, String devName) {
        if (devName == null || devName.isEmpty()) return false;
        return Pattern.compile("(?<![A-Za-z0-9_])" + Pattern.quote(devName) + "(?![A-Za-z0-9_])").matcher(text).find();
    }

    public Entry get(Display.TextDisplay display, Component source, int lineWidth, BiFunction<Component, Integer, Display.TextDisplay.CachedInfo> splitter) {
        // The developer or a beta tester joining or leaving changes their tag: build the tags again.
        java.util.List<String> devNames = devNames();
        java.util.List<String> betaNames = betaNames();
        // the settings are part of it too, so turning the + or the icon off shows at once
        String special = devNames + "|" + betaNames + "|" + dannypx.foe.config.Configs.rendererConfig.showFoePlusMarker.get()
                + "|" + SHOW_ICON.getAsBoolean() + "|" + dannypx.foe.helper.DuoBadge.name();
        if (!special.equals(lastSpecialNames)) {
            lastSpecialNames = special;
            this.CACHE.clear();
        }
        Entry e = this.CACHE.get(display);
        long now = System.currentTimeMillis();
        if (e != null && e.source() == source && e.lineWidth() == lineWidth
                && (!e.animated() || now - e.builtAt() < DEV_MARKER_FRAME_MS)) {
            return e;
        }

        boolean markers = dannypx.foe.config.Configs.rendererConfig.showFoePlusMarker.get();
        Component prefixed = this.applyFor(dannypx.foe.helper.DuoBadge.applyTag(shortNames(source)), devNames, betaNames, now, markers, ownName(),
                dannypx.foe.config.Configs.rendererConfig.foePlusColor.get());
        Display.TextDisplay.CachedInfo info =
                prefixed == source ? null : splitter.apply(prefixed, lineWidth);
        // Only the developer's tag animates (and is rebuilt a few times a second); every other
        // tag is built once and kept.
        boolean animated = prefixed != source && devNames.stream().anyMatch(n -> isDevTag(source.getString(), n)) && markers;

        e = new Entry(source, lineWidth, prefixed, info, animated, now);
        this.CACHE.put(display, e);
        return e;
    }

    private Pattern build() {
        Set<String> names = new LinkedHashSet<>(this.USERS.values());
        names.addAll(this.FOE_PLUS_USERS.values()); // remembered ones too
        return buildPattern(names);
    }

    /// Whole-name pattern for these players, always including you (you use this mod too).
    private static Pattern buildPattern(Set<String> others) {
        Set<String> names = new LinkedHashSet<>();
        Minecraft mc = Minecraft.getInstance();
        if (mc != null) names.add(mc.getUser().getName());
        names.addAll(others);
        names.removeIf(n -> n == null || n.isBlank());
        // No names: match nothing. An empty alternation would match every name tag.
        if (names.isEmpty()) return Pattern.compile("(?!)");

        String alternation = names.stream()
                .map(Pattern::quote)
                .collect(Collectors.joining("|"));

        return Pattern.compile("(?<![A-Za-z0-9_])(?:" + alternation + ")(?![A-Za-z0-9_])");
    }
    //endregion

    //region Dev

    /// Field, Pair<Value, Tooltip>
    @Override
    protected Map<String, Pair<MutableComponent, MutableComponent>> _getFields() {
        return Map.of(
                "key", Pair.of(Component.literal("value"), Component.empty())
        );
    }
    //endregion
}
