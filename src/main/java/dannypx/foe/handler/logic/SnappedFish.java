package dannypx.foe.handler.logic;

import dannypx.foe.config.Configs;
import dannypx.foe.handler.store.NotifySounds;
import dannypx.foe.handler.store.VariantTracker;
import dannypx.foe.helper.FishRarity;
import dannypx.foe.helper.FoeChat;
import dannypx.foe.helper.FoeLocations;
import dannypx.foe.mixin.accessor.GuiAccessor;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FontDescription;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * A fish that snapped your line: "[FOE+] You snapped [badge] Yellow Perch, seems like a skill issue." and its sound.
 *
 * Yours only: nothing but your own reel bar (above your hotbar, sent to nobody else) turning all red ever sets it off.
 * Which fish it was is on the "LOST FISH SUMMARY" the server puts up near you; everyone nearby sees those, so which one is
 * yours goes by how long its fight was ("Catch Duration: 10s", from the bite to the snap: yours was timed), and by how
 * near it is to your line. A fish a cryptid took isn't a snap.
 */
public final class SnappedFish {
    private SnappedFish() {}

    public static final String SOUND_ID = "fish_snapped";
    /// The server's own sound for it.
    public static final String SERVER_SOUND = "minecraft:failure";
    static final String SUMMARY = "LOST FISH SUMMARY";
    /// The reel bar all red (failure.png in the server's fishing fonts).
    private static final char RED_BAR = '\uEFF1';

    /// How long after it to wait for the summary (and a cryptid's line), at least and at most.
    static final long WAIT_MS = 300L, GIVE_UP_MS = 3_000L, CRYPTID_MS = 4_000L;
    /// How near your line it is, for one whose fight was as long as yours, and for one that doesn't say.
    static final double FAR = 40.0, NEAR = 6.0;
    /// How far off its seconds may be from yours (it's told in whole ones, and yours starts with the bar).
    static final double SECONDS_OFF = 2.0;

    /// A lost fish summary that came up: when, where, and its text.
    record Summary(long at, double x, double z, Component text) {}

    private static final ArrayDeque<Summary> summaries = new ArrayDeque<>();
    private static final Set<UUID> seen = new LinkedHashSet<>();

    private static Component lastBar;
    /// The bobber of the fight on now (or just over), when its bar was last sent, and where it was.
    private static int fightHook = -1, toldHook = -1, biteHook = -1;
    private static long barAt = 0L, foughtFrom = 0L, biteAt = 0L;
    private static double hookX, hookZ;
    private static double meX, meZ;
    private static long snappedAt = 0L, caughtAt = 0L, cryptidAt = 0L;

    //region What the server says
    /// A floating text near you changed.
    public static void onDisplay(UUID id, double x, double z, Component text) {
        if (text == null || !text.getString().startsWith(SUMMARY) || !seen.add(id)) return;
        // (its fish and size can come a moment after its first line: then it's read when they do)
        if (text.getString().split("\n").length < 4) { seen.remove(id); return; }
        if (seen.size() > 64) seen.remove(seen.iterator().next());
        summaries.addLast(new Summary(System.currentTimeMillis(), x, z, text));
        while (summaries.size() > 16) summaries.pollFirst();
    }

    /// A catch of yours (its title, or the fish itself): that fight ended well.
    public static void onCatch() {
        caughtAt = System.currentTimeMillis();
    }

    /// BITE! came up (a title: yours alone; the server sends it again while it lasts, so only a bobber's first counts).
    public static void onBite() {
        var player = Minecraft.getInstance().player;
        if (player == null || player.fishing == null || player.fishing.getId() == biteHook) return;
        biteHook = player.fishing.getId();
        biteAt = System.currentTimeMillis();
    }

    /// The server's "CRYPTID SIGHTING" line: your fish was taken, not snapped.
    public static void onCryptid() {
        cryptidAt = System.currentTimeMillis();
    }

    public static void onLeave() {
        summaries.clear();
        seen.clear();
        lastBar = null;
        fightHook = toldHook = biteHook = -1;
        barAt = foughtFrom = biteAt = snappedAt = caughtAt = cryptidAt = 0L;
    }

    /// Whether the server's own sound is kept quiet now: you're in a fight, and FOE+ has its own (or None) for it.
    public static boolean mutes(String soundId) {
        if (!SERVER_SOUND.equals(soundId) || barAt == 0L || System.currentTimeMillis() - barAt > 2_000L) return false;
        try {
            if (!Configs.mainConfig.enableMod.get()) return false;
            NotifySounds.Setting s = NotifySounds.get(SOUND_ID);
            return s.muted || (s.on && s.sound != null && !s.sound.isBlank());
        } catch (RuntimeException e) {
            return false;
        }
    }
    //endregion

    public static void tick(Minecraft mc) {
        if (mc.player == null || mc.level == null) return;
        long now = System.currentTimeMillis();
        boolean out = FishSessionHandler.lineOut(mc);
        int hook = out ? mc.player.fishing.getId() : -1;
        // where your bobber is; once it's gone, where it was stays
        if (out && (hook == fightHook || now - barAt > GIVE_UP_MS)) {
            hookX = mc.player.fishing.getX();
            hookZ = mc.player.fishing.getZ();
        }
        meX = mc.player.getX();
        meZ = mc.player.getZ();

        GuiAccessor gui = (GuiAccessor) mc.gui.hud;
        Component bar = gui.getOverlayMessageTime() > 0 ? gui.getOverlayMessageString() : null;
        if (bar != null && bar != lastBar) {
            int what = bar(bar);
            if (what > 0) {
                if (out && hook != fightHook) {
                    fightHook = hook;
                    foughtFrom = now;
                    snappedAt = 0L;
                    hookX = mc.player.fishing.getX();
                    hookZ = mc.player.fishing.getZ();
                }
                barAt = now;
                if (what == 2 && fightHook != toldHook && snappedAt == 0L) snappedAt = now;
            }
        }
        lastBar = bar;

        if (fightHook != -1 && fightHook != toldHook && snappedAt != 0L) {
            look(mc);
            decide(now);
        }
        while (!summaries.isEmpty() && now - summaries.peekFirst().at() > 6_000L) summaries.pollFirst();
    }

    /// While one is waited for: the texts standing around you, should one have come some other way than usual.
    private static void look(Minecraft mc) {
        for (net.minecraft.world.entity.Entity e : mc.level.entitiesForRendering())
            if (e instanceof net.minecraft.world.entity.Display.TextDisplay t) onDisplay(t.getUUID(), t.getX(), t.getZ(), t.getText());
    }

    private static void decide(long now) {
        long at = snappedAt;
        if (now - at < WAIT_MS) return;
        if (caughtAt >= at - 1_500L && caughtAt > foughtFrom + 250L) { done("caught"); return; }
        if (cryptidAt >= at - CRYPTID_MS) { done("a cryptid took it"); return; }
        double seconds = foughtFrom == 0L ? -1 : (at - foughtFrom) / 1000.0;
        double bitten = biteHook == fightHook && biteAt != 0L ? (at - biteAt) / 1000.0 : seconds;
        Summary lost = yours(summaries, at, seconds, bitten, hookX, hookZ, meX, meZ, now - at > 1_000L);
        if (lost == null && now - at <= GIVE_UP_MS) return;
        StringBuilder all = new StringBuilder();
        for (Summary s : summaries) if (Math.abs(s.at() - at) <= GIVE_UP_MS) all.append(String.format(Locale.ROOT, " [%s%.1f blocks from your line, %.1f from your bobber, %.1f from you, %d ms after, %s]",
                s == lost ? "yours: " : "", fromLine(s, hookX, hookZ, meX, meZ), Math.hypot(s.x() - hookX, s.z() - hookZ), Math.hypot(s.x() - meX, s.z() - meZ), s.at() - at,
                s.text().getString().replace("\n", " / ")));
        LoggerHandler.info(String.format(Locale.ROOT, "Snapped: the reel bar went red after %.1fs (%.1fs from the bite), told %d ms later; summaries:%s", seconds, bitten, now - at, all.isEmpty() ? " none" : all));
        tell(lost == null ? null : lost.text());
    }

    /// "Catch Duration: 10s", "Catch Duration: 1m 5s" → its seconds, or -1.
    static int seconds(String summary) {
        for (String line : summary.split("\n")) {
            String l = CompPage.plain(line);
            if (!l.startsWith("catch duration")) continue;
            var m = java.util.regex.Pattern.compile("(?:(\\d+) ?m(?:in)?)? ?(?:(\\d+)(?:\\.\\d+)? ?s)?").matcher(l.substring(l.indexOf(':') + 1).trim());
            if (m.find() && (m.group(1) != null || m.group(2) != null))
                return (m.group(1) == null ? 0 : Integer.parseInt(m.group(1)) * 60) + (m.group(2) == null ? 0 : Integer.parseInt(m.group(2)));
        }
        return -1;
    }

    private static double fromLine(Summary s, double hx, double hz, double px, double pz) {
        double dx = px - hx, dz = pz - hz, len = dx * dx + dz * dz;
        double t = len < 1e-6 ? 0 : Math.max(0, Math.min(1, ((s.x() - hx) * dx + (s.z() - hz) * dz) / len));
        return Math.hypot(s.x() - (hx + t * dx), s.z() - (hz + t * dz));
    }

    /// Package-private for tests: the summary that's yours, or null. One whose fight was as long as yours, the nearest to
    /// your line (from you to your bobber); once `settle`, one near your line that doesn't say how long, when it's the only
    /// one there. One whose fight was longer or shorter than yours is someone else's.
    static Summary yours(java.util.Collection<Summary> all, long at, double seconds, double bitten, double hx, double hz, double px, double pz, boolean settle) {
        Summary best = null, near = null;
        double bestAt = FAR;
        int nearby = 0;
        for (Summary s : all) {
            if (s.at() < at - 1_500L || s.at() > at + GIVE_UP_MS) continue;
            double d = fromLine(s, hx, hz, px, pz);
            int says = seconds(s.text().getString());
            if (seconds >= 0 && says >= 0 && (Math.abs(says - seconds) <= SECONDS_OFF || Math.abs(says - bitten) <= SECONDS_OFF)) {
                if (d <= bestAt) { bestAt = d; best = s; }
            } else if (d <= NEAR && (seconds < 0 || says < 0)) { near = s; nearby++; }
        }
        return best != null ? best : settle && nearby == 1 ? near : null;
    }

    private static void done(String why) {
        if (why != null && snappedAt != 0L) LoggerHandler.info("Snapped: not told (" + why + ")");
        toldHook = fightHook;
        snappedAt = 0L;
    }

    private static void tell(Component summary) {
        done(null);
        if (!Configs.mainConfig.enableMod.get()) return;
        dannypx.foe.helper.Safe.run("snapped fish line", () -> {
            if (Configs.hudConfig.snappedFishMessage.get()) FoeChat.send(message(summary, here()));
        });
        dannypx.foe.helper.Safe.run("snapped fish sound", () -> NotifySounds.play(SOUND_ID));
    }

    private static String here() {
        FoeLocations.Location l = PetLocationHandler.currentLocation();
        return l == null ? null : l.id;
    }

    //region Reading it
    /// 0: not the reel bar, 1: the reel bar, 2: the reel bar all red.
    static int bar(Component c) {
        int[] what = {0};
        c.visit((style, text) -> {
            if (style.getFont() instanceof FontDescription.Resource r && r.id().getPath().startsWith("fishing"))
                what[0] = Math.max(what[0], text.indexOf(RED_BAR) >= 0 ? 2 : 1);
            return Optional.empty();
        }, Style.EMPTY);
        return what[0];
    }

    private static final Map<Character, String> RARITY = Map.of('\uF033', "common", '\uF034', "rare", '\uF035', "epic", '\uF036', "legendary", '\uF037', "mythical");
    private static final Map<Character, String> VARIANT = Map.of('\uF041', "albino", '\uF042', "melanistic", '\uF043', "trophy", '\uF044', "fabled", '\uF225', "candycane");

    /// "[FOE+] You snapped [EPIC] Tiger Shark, seems like a skill issue." from the server's summary (null: there was
    /// none), caught at `location` (its id, or null).
    static Component message(Component summary, String location) {
        MutableComponent out = FoeChat.prefix().append(FoeChat.text("You snapped "));
        Component name = summary == null ? null : fishName(summary, location);
        if (name == null) return out.append(FoeChat.text("a fish, seems like a skill issue."));
        String rarity = null, variant = null;
        for (char ch : summary.getString().toCharArray()) {
            if (rarity == null) rarity = RARITY.get(ch);
            if (variant == null) variant = VARIANT.get(ch);
        }
        if (rarity == null && location != null) rarity = FishRarity.of(location, VariantTracker.idFor(name.getString()));
        Component badge = FoeChat.rarityWord(rarity), var = variant == null ? null : FoeChat.variantWord(variant);
        if (badge != null) out.append(badge).append(Component.literal(" "));
        if (var != null) out.append(var).append(Component.literal(" "));
        for (String l : summary.getString().split("\n")) if (CompPage.plain(l).equals("gigantic")) {
            out.append(FoeChat.GIGANTIC_THEN);
            break;
        }
        return out.append(name).append(FoeChat.text(", seems like a skill issue."));
    }

    /// The fish's name in the summary, in the server's colors: the line that's a species FOE+ knows, else the one with
    /// the fish's picture after it. Null when neither is there.
    static Component fishName(Component summary, String location) {
        List<Map.Entry<Character, Style>> all = new ArrayList<>();
        summary.visit((style, text) -> {
            for (char ch : text.toCharArray()) all.add(Map.entry(ch, style));
            return Optional.empty();
        }, Style.EMPTY);
        Set<String> known = new LinkedHashSet<>();
        if (location != null) for (var s : VariantTracker.instance().speciesAt(location)) known.add(s.id());
        for (var l : VariantTracker.species().values()) for (var s : l) known.add(s.id());
        List<Map.Entry<Character, Style>> pictured = null;
        int from = 0;
        for (int i = 0; i <= all.size(); i++) {
            if (i < all.size() && all.get(i).getKey() != '\n') continue;
            List<Map.Entry<Character, Style>> line = new ArrayList<>(all.subList(from, i));
            from = i + 1;
            boolean picture = !line.isEmpty() && glyph(line.getLast().getKey());
            line.removeIf(e -> glyph(e.getKey()));
            while (!line.isEmpty() && Character.isWhitespace(line.getFirst().getKey())) line.removeFirst();
            while (!line.isEmpty() && Character.isWhitespace(line.getLast().getKey())) line.removeLast();
            StringBuilder plain = new StringBuilder();
            for (var e : line) plain.append(e.getKey());
            String id = VariantTracker.idFor(plain.toString());
            if (id.length() < 3) continue;
            if (known.contains(id)) return styled(line);
            if (picture && pictured == null && plain.indexOf(":") < 0) pictured = line;
        }
        return pictured == null ? null : styled(pictured);
    }

    private static boolean glyph(char c) {
        return c >= '\uE000' && c <= '\uF8FF' || c >= '\uAC00' && c <= '\uD7AF' || Character.isSurrogate(c);
    }

    private static Component styled(List<Map.Entry<Character, Style>> chars) {
        MutableComponent out = Component.empty();
        StringBuilder run = new StringBuilder();
        for (int i = 0; i < chars.size(); i++) {
            run.append(chars.get(i).getKey());
            if (i + 1 < chars.size() && chars.get(i + 1).getValue().equals(chars.get(i).getValue())) continue;
            out.append(Component.literal(run.toString()).setStyle(chars.get(i).getValue()));
            run.setLength(0);
        }
        return out;
    }
    //endregion
}
