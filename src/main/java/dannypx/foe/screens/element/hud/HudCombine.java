package dannypx.foe.screens.element.hud;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.reflect.TypeToken;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

/**
 * HUDs shown inside other HUDs: a host (Timers) shows its own lines and then each HUD put in it, in order, each under
 * a line with its title (as the Community Catches always sat under the timers). A HUD put inside another leaves its
 * own place on screen; split, it goes back there. Only the text HUDs can be combined (not the pet, bait, luck and
 * scale or chummer ones, whose pictures and bars wouldn't carry over). Everyone starts with the Community Catches in
 * the Timers. Saved in config/fishonmcextras/hud_combine.json.
 */
public final class HudCombine {
    private HudCombine() {}

    /// The HUDs that can be combined, by their look id, each made as a live HUD or a preview copy.
    static final Map<String, Function<Boolean, PanelElement>> PARTS = new LinkedHashMap<>();

    static {
        PARTS.put("TimersPanelElement", TimersPanelElement::new);
        PARTS.put("CommunityPanelElement", CommunityPanelElement::new);
        PARTS.put("EventsPanelElement", EventsPanelElement::new);
        PARTS.put("CrewPanelElement", CrewPanelElement::new);
        PARTS.put("ContestPanelElement", ContestPanelElement::new);
        PARTS.put("QuestPanelElement", QuestPanelElement::new);
        PARTS.put("DailyQuestPanelElement", DailyQuestPanelElement::new);
        PARTS.put("StatsPanelElement", StatsPanelElement::new);
        PARTS.put("SessionStatsPanelElement", SessionStatsPanelElement::new);
        PARTS.put("MiniEventPanelElement", MiniEventPanelElement::new);
        PARTS.put("LuckScalePanelElement", LuckScalePanelElement::new);
        PARTS.put("PowerPanelElement", PowerPanelElement::new);
        PARTS.put("GearWarningPanelElement", GearWarningPanelElement::new);
        PARTS.put("InventoryWarningPanelElement", InventoryWarningPanelElement::new);
        PARTS.put("AlertPanelElement", AlertPanelElement::new);
        PARTS.put("ChummerPanelElement", ChummerPanelElement::new);
        PARTS.put("BaitPanelElement", BaitPanelElement::new);
        PARTS.put("PetPanelElement", PetPanelElement::new);
        PARTS.put("FpsPanelElement", FpsPanelElement::new);
        PARTS.put("InstancePanelElement", InstancePanelElement::new);
        PARTS.put("LastCaughtPanelElement", LastCaughtPanelElement::new);
        PARTS.put("SeasonEventPanelElement", SeasonEventPanelElement::new);
        PARTS.put("CandyCanePanelElement", CandyCanePanelElement::new);
    }

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    static java.util.function.Supplier<Path> FILE = () -> net.fabricmc.loader.api.FabricLoader.getInstance().getConfigDir()
            .resolve(dannypx.foe.FishOnMCExtras.MOD_ID).resolve("hud_combine.json");

    /// host → the HUDs inside it, in order.
    private static Map<String, List<String>> groups;
    private static final Map<String, PanelElement> LIVE = new HashMap<>(), COPIES = new HashMap<>();

    /// Package-private for tests: everyone's start, the Community Catches inside the Timers.
    static Map<String, List<String>> defaults() {
        Map<String, List<String>> d = new LinkedHashMap<>();
        d.put("TimersPanelElement", new ArrayList<>(List.of("CommunityPanelElement")));
        return d;
    }

    private static Map<String, List<String>> groups() {
        if (groups != null) return groups;
        groups = defaults();
        try {
            Path f = FILE.get();
            if (f != null && Files.exists(f)) {
                Map<String, List<String>> read = GSON.fromJson(Files.readString(f), new TypeToken<LinkedHashMap<String, List<String>>>() {}.getType());
                if (read != null) {
                    groups = new LinkedHashMap<>();
                    read.forEach((host, members) -> {
                        if (!PARTS.containsKey(host) || members == null) return;
                        List<String> ok = new ArrayList<>();
                        for (String m : members) if (PARTS.containsKey(m) && !m.equals(host) && !ok.contains(m)) ok.add(m);
                        if (!ok.isEmpty()) groups.put(host, ok);
                    });
                }
            } else {
                // the old "Show community catches" (in the Timers) switched off: so is the Community Catches HUD
                var cfg = dannypx.foe.config.Configs.hudConfig;
                if (cfg != null && !cfg.timersShowCommunity.get()) {
                    cfg.showCommunityPanel.accept(false);
                    cfg.save();
                }
            }
        } catch (Throwable ignored) {
            // the start then
        }
        return groups;
    }

    /// Which HUDs are inside which, for a share code.
    public static com.google.gson.JsonElement shareExport() {
        return GSON.toJsonTree(groups());
    }

    /// Puts in which HUDs are inside which from a share code (only HUDs that can be combined; none: the start).
    public static void shareImport(com.google.gson.JsonElement in) {
        Map<String, List<String>> next = new LinkedHashMap<>();
        try {
            if (in != null && in.isJsonObject()) {
                Map<String, List<String>> read = GSON.fromJson(in, new TypeToken<LinkedHashMap<String, List<String>>>() {}.getType());
                if (read != null) read.forEach((host, members) -> {
                    if (!PARTS.containsKey(host) || members == null) return;
                    List<String> ok = new ArrayList<>();
                    for (String m : members) if (PARTS.containsKey(m) && !m.equals(host) && !ok.contains(m)) ok.add(m);
                    if (!ok.isEmpty()) next.put(host, ok);
                });
            }
        } catch (RuntimeException ignored) {
            // nothing combined then
        }
        groups = next;
        save();
        if (tidyBeside(beside())) saveBeside();
    }

    /// What's joined as a code has it, to look at ({@link #swap}): nothing of yours changes.
    public static Object[] viewOf(com.google.gson.JsonElement inside, com.google.gson.JsonElement next) {
        Map<String, List<String>> g = new LinkedHashMap<>();
        Map<String, String[]> b = new LinkedHashMap<>();
        try {
            Map<String, List<String>> read = inside == null || !inside.isJsonObject() ? null : GSON.fromJson(inside, new TypeToken<LinkedHashMap<String, List<String>>>() {}.getType());
            if (read != null) read.forEach((host, members) -> {
                if (!PARTS.containsKey(host) || members == null) return;
                List<String> ok = new ArrayList<>();
                for (String m : members) if (PARTS.containsKey(m) && !m.equals(host) && !ok.contains(m)) ok.add(m);
                if (!ok.isEmpty()) g.put(host, ok);
            });
            Map<String, String[]> sides = next == null || !next.isJsonObject() ? null : GSON.fromJson(next, new TypeToken<LinkedHashMap<String, String[]>>() {}.getType());
            if (sides != null) sides.forEach((m, v) -> {
                if (v != null && (v.length == 2 || v.length == 3) && PARTS.containsKey(m) && PARTS.containsKey(v[0]) && !m.equals(v[0])) b.put(m, v);
            });
        } catch (RuntimeException ignored) {
            // nothing joined then
        }
        Object[] was = swap(new Object[]{g, b});
        try {
            tidyBeside(b);
        } finally {
            swap(was);
        }
        return new Object[]{g, b};
    }

    /// Puts another set of what's joined in place (never saved) and returns the one that was there, to put back.
    @SuppressWarnings("unchecked")
    public static Object[] swap(Object[] to) {
        Object[] was = {groups(), beside()};
        groups = (Map<String, List<String>>) to[0];
        beside = (Map<String, String[]>) to[1];
        return was;
    }

    private static void save() {
        dannypx.foe.handler.store.HudLooks.changed();
        try {
            Path f = FILE.get();
            Files.createDirectories(f.getParent());
            dannypx.foe.helper.WholeFile.write(f, GSON.toJson(groups()));
        } catch (Throwable ignored) {
            // kept for this session
        }
    }

    public static boolean combinable(String id) {
        return PARTS.containsKey(id);
    }

    /// The HUDs inside `host`, in order (none when it holds none).
    public static List<String> members(String host) {
        return List.copyOf(groups().getOrDefault(host, List.of()));
    }

    /// The HUD `member` is inside, or null.
    public static String hostOf(String member) {
        for (var e : groups().entrySet()) if (e.getValue().contains(member)) return e.getKey();
        return null;
    }

    /// Whether `member` can go inside `host`: both text HUDs, the member not holding any itself, the host not inside
    /// another.
    public static boolean canCombine(String host, String member) {
        if (!combinable(host) || !combinable(member) || host.equals(member)) return false;
        if (!members(member).isEmpty()) return false;
        if (hostOf(host) != null) return false;
        return !members(host).contains(member);
    }

    /// Puts `member` inside `host`, at the end (out of any other HUD first).
    public static void combine(String host, String member) {
        combine(host, member, Integer.MAX_VALUE);
    }

    /// The same, under the first `at` you see in there (0: right under `host`'s own lines).
    public static void combine(String host, String member, int at) {
        if (!canCombine(host, member)) return;
        split(member);
        List<String> list = groups().computeIfAbsent(host, k -> new ArrayList<>());
        list.add(among(list, at), member);
        save();
        if (tidyBeside(beside())) saveBeside();
    }

    /// Where in `list` one goes to have `at` of those you see over it (at the end: after the ones switched off too).
    private static int among(List<String> list, int at) {
        int i = 0;
        for (int seen = 0; i < list.size(); i++) if (on(list.get(i)) && seen++ >= at) break;
        return i;
    }

    /// Puts `member` back in its own place.
    public static void split(String member) {
        for (var it = groups().entrySet().iterator(); it.hasNext(); ) {
            var e = it.next();
            if (e.getValue().remove(member) && e.getValue().isEmpty()) it.remove();
        }
        save();
    }

    /// The HUDs inside `host` that are switched on, in order: the ones you see in its box.
    public static List<String> membersOn(String host) {
        List<String> out = new ArrayList<>(members(host));
        out.removeIf(m -> !on(m));
        return out;
    }

    /// The HUDs beside `host` that are switched on.
    public static List<String> besideOn(String host) {
        List<String> out = new ArrayList<>(besideOf(host));
        out.removeIf(m -> !on(m));
        return out;
    }

    /// Every HUD you see in `host`'s box: itself, the ones inside it and the ones beside it (with those stacked there).
    public static List<String> box(String host) {
        List<String> out = new ArrayList<>();
        out.add(host);
        out.addAll(membersOn(host));
        for (String side : besideOn(host)) {
            out.add(side);
            out.addAll(membersOn(side));
        }
        return out;
    }

    /// Takes `id` out of the box it's in, whichever part of it that is: one inside another, one beside another, or the
    /// top one (the next one then holds the rest, in the same place). It's back at its own place, or for the top one
    /// still where the box is: Move HUDs then puts it somewhere clear. False when it wasn't in a box with others.
    public static boolean takeOut(String id) {
        // one with pictures keeps the shape it has in the box (the Pet went from narrow to wide as it came out):
        // under another HUD that's narrow, as the top one it's as you set it
        String host = hostOf(id);
        java.util.Map<String, Boolean> shapes = new java.util.LinkedHashMap<>();
        if (host != null) {
            shapes.put(id, true);
            if (membersOn(host).size() == 1) shapes.put(host, dannypx.foe.handler.store.HudLooks.narrow(host, true));
        } else if (!membersOn(id).isEmpty()) {
            shapes.put(id, dannypx.foe.handler.store.HudLooks.narrow(id, true));
            // the one that was under it, on its own now
            if (membersOn(id).size() == 1) shapes.put(membersOn(id).getFirst(), true);
        }
        if (!apart(id)) return false;
        shapes.forEach((h, narrow) -> {
            PanelElement p = part(h, true);
            if (p != null && p.hasIcons() && (dannypx.foe.handler.store.HudLooks.narrow(h, false) != narrow || dannypx.foe.handler.store.HudLooks.get(h).twoColumns))
                dannypx.foe.handler.store.HudLooks.setNarrow(h, false, narrow);
        });
        return true;
    }

    private static boolean apart(String id) {
        if (hostOf(id) != null) { split(id); return true; }
        List<String> in = membersOn(id), side = besideOn(id);
        if (besideHost(id) != null) {
            if (in.isEmpty()) { unsetBeside(id); return true; }
            // the ones stacked under it stay at the side
            String next = in.getFirst();
            List<String> rest = new ArrayList<>(members(id));
            rest.remove(next);
            groups().remove(id);
            if (!rest.isEmpty()) groups().put(next, rest);
            beside().put(next, beside().remove(id));
            save();
            saveBeside();
            return true;
        }
        if (in.isEmpty() && side.isEmpty()) return false;
        String top = in.isEmpty() ? side.getFirst() : in.getFirst();
        if (!in.isEmpty()) {
            List<String> rest = new ArrayList<>(members(id));
            rest.remove(top);
            groups().remove(id);
            if (!rest.isEmpty()) groups().put(top, rest);
        }
        beside().remove(top);
        for (var e : beside().entrySet()) if (e.getValue()[0].equals(id)) {
            String[] v = e.getValue().clone();
            v[0] = top;
            e.setValue(v);
        }
        copyPlace(id, top);
        save();
        tidyBeside(beside());
        saveBeside();
        return true;
    }

    /// Moves `member` one up (-1) or down (+1) inside its host (past any that are switched off: you don't see those).
    public static void move(String member, int by) {
        String host = hostOf(member);
        if (host == null) return;
        List<String> list = groups().get(host);
        int i = list.indexOf(member), j = i + by;
        while (j >= 0 && j < list.size() && !on(list.get(j))) j += by;
        if (j < 0 || j >= list.size()) return;
        list.remove(i);
        list.add(j, member);
        save();
    }

    /// Moves `member` one up, and the first one up to the top: it then holds the others (the one that held them first
    /// under it) and takes that one's place on screen, so the box stays where it was.
    public static void up(String member) {
        String host = hostOf(member);
        if (host == null) return;
        List<String> list = groups().get(host);
        List<String> seen = membersOn(host);
        if (seen.indexOf(member) > 0) { move(member, -1); return; }
        List<String> rest = new ArrayList<>(list);
        rest.remove(member);
        rest.addFirst(host);
        groups().remove(host);
        groups().put(member, rest);
        String[] side = beside().remove(host);
        // stacked at another's side: it's the one at that side now
        if (side != null) beside().put(member, side);
        else copyPlace(host, member);
        save();
        if (tidyBeside(beside()) || side != null) saveBeside();
    }

    /// Moves `id` one down; the top one (the HUD holding the others) swaps with the first under it.
    public static void down(String id) {
        if (hostOf(id) != null) { move(id, 1); return; }
        List<String> seen = membersOn(id);
        if (!seen.isEmpty()) up(seen.getFirst());
    }

    /// Puts HUD `to` where HUD `from` is (its spot, corner and size), when both have one in the settings.
    static void copyPlace(String from, String to) {
        try {
            var cfg = dannypx.foe.config.Configs.hudConfig;
            if (cfg == null) return;
            for (String what : new String[]{"XPosition", "YPosition", "Alignment", "Scale"}) {
                Object a = field(cfg, from, what), b = field(cfg, to, what);
                if (!(a instanceof me.fzzyhmstrs.fzzy_config.validation.ValidatedField<?> va)
                        || !(b instanceof me.fzzyhmstrs.fzzy_config.validation.ValidatedField<?> vb)) continue;
                @SuppressWarnings("unchecked")
                var into = (me.fzzyhmstrs.fzzy_config.validation.ValidatedField<Object>) vb;
                // its exact place, not only the whole percent (the box moved a little)
                if (va instanceof me.fzzyhmstrs.fzzy_config.validation.number.ValidatedInt ia && vb instanceof me.fzzyhmstrs.fzzy_config.validation.number.ValidatedInt ib) {
                    dannypx.foe.helper.HudFine.set(ib, dannypx.foe.helper.HudFine.get(ia));
                    continue;
                }
                Object v = va.get();
                // a corner the other can't take (a centre one) is left as it was
                try { into.accept(v); } catch (RuntimeException ignored) { }
            }
            cfg.save();
        } catch (Throwable ignored) {
            // it keeps its own place
        }
    }

    /// The setting "eventsPanelXPosition" for "EventsPanelElement" and "XPosition", or null.
    private static Object field(Object cfg, String id, String what) {
        if (!id.endsWith("PanelElement")) return null;
        String base = Character.toLowerCase(id.charAt(0)) + id.substring(1, id.length() - "Element".length());
        try {
            return cfg.getClass().getField(base + what).get(cfg);
        } catch (ReflectiveOperationException e) {
            return null;
        }
    }

    /// The HUD with this id: the live one, or a preview copy.
    public static PanelElement part(String id, boolean copy) {
        Map<String, PanelElement> cache = copy ? COPIES : LIVE;
        PanelElement p = cache.get(id);
        if (p != null || !PARTS.containsKey(id)) return p;
        // made outside the map: making a HUD builds its lines, which can ask for the HUDs inside it
        p = PARTS.get(id).apply(copy);
        PanelElement had = cache.putIfAbsent(id, p);
        return had != null ? had : p;
    }

    /// A HUD's name ("Events").
    public static String name(String id) {
        PanelElement p = part(id, true);
        if (p == null) return id;
        String n = p.message == null ? id : p.message.getString().trim();
        return n.endsWith(" Panel") ? n.substring(0, n.length() - " Panel".length()) : n;
    }

    /// Whether the HUD `id` shows anywhere: switched on, and (inside another) that one switched on too.
    public static boolean visible(String id) {
        PanelElement p = part(id, false);
        if (p == null || !p.enabled()) return false;
        String host = hostOf(id);
        return host == null || shownInHost(id);
    }

    /// Whether `id` is inside a host that is showing, so it doesn't show in its own place.
    public static boolean shownInHost(String id) {
        String host = hostOf(id);
        if (host == null) return false;
        PanelElement h = part(host, false);
        if (h == null || !h.enabled()) return false;
        // only while the host really draws it: a host that doesn't (one drawn its own way, or not on screen) would
        // otherwise leave it shown nowhere
        Long at = DRAWN.get(id);
        return at != null && System.nanoTime() - at < 1_500_000_000L;
    }

    /// For Move HUD Elements: whether it moves with its host there. Yes when its host draws it in game, or when it has
    /// nothing to show in game right now (its host's preview shows it). Not when its host doesn't draw it (it would be
    /// nowhere): then it's its own box to move.
    public static boolean movesWithHost(String id) {
        String host = hostOf(id);
        if (host == null) return false;
        PanelElement h = part(host, false);
        if (h == null || !h.carries() || hostOf(host) != null || popsUp(host)) return false;
        if (shownInHost(id)) return true;
        PanelElement self = part(id, false);
        return self == null || !self.enabled() || self.partLines().isEmpty();
    }

    /// For Move HUD Elements: whether it's a column of another HUD's box there. Not when that one has no box itself (it's
    /// off, in the top bar, or inside another HUD): then it's its own box to move.
    public static boolean movesBeside(String id) {
        String host = besideHost(id);
        if (host == null || besideHost(host) != null || hostOf(host) != null || popsUp(host)) return false;
        PanelElement h = part(host, false);
        return h != null && h.carries();
    }

    /// One that's only there while something's wrong (Move HUDs has them under Pop-ups): what's joined to it is in its
    /// own place the rest of the time, so that place is there to move too.
    private static boolean popsUp(String id) {
        return id.equals("GearWarningPanelElement") || id.equals("InventoryWarningPanelElement");
    }

    /// When each HUD was last drawn inside its host.
    private static final java.util.Map<String, Long> DRAWN = new java.util.concurrent.ConcurrentHashMap<>();

    /// A host drew `id` inside it just now.
    static void drawn(String id) {
        DRAWN.put(id, System.nanoTime());
    }

    /// `host` has no box right now: what's joined to it isn't drawn there any more.
    static void boxGone(String host) {
        if (DRAWN.isEmpty()) return;
        for (String id : members(host)) DRAWN.remove(id);
        for (var e : beside().entrySet()) if (e.getValue()[0].equals(host)) DRAWN.remove(e.getKey());
    }

    //region Side by side
    /// HUDs set beside another (their own boxes, side by side, moving together): member → {host, "right"|"left"},
    /// and where it sits top to bottom when it's shorter than the host ("0" its top, "0.5" the middle, "1" the bottom;
    /// none: its top).
    /// Saved in config/fishonmcextras/hud_beside.json.
    private static Map<String, String[]> beside;
    static java.util.function.Supplier<Path> BESIDE_FILE = () -> net.fabricmc.loader.api.FabricLoader.getInstance().getConfigDir()
            .resolve(dannypx.foe.FishOnMCExtras.MOD_ID).resolve("hud_beside.json");

    private static Map<String, String[]> beside() {
        if (beside != null) return beside;
        beside = new LinkedHashMap<>();
        try {
            Path f = BESIDE_FILE.get();
            if (f != null && Files.exists(f)) {
                Map<String, String[]> read = GSON.fromJson(Files.readString(f), new TypeToken<LinkedHashMap<String, String[]>>() {}.getType());
                if (read != null) read.forEach((m, v) -> {
                    if (v != null && (v.length == 2 || v.length == 3) && PARTS.containsKey(m) && PARTS.containsKey(v[0]) && !m.equals(v[0])) beside.put(m, v);
                });
            }
        } catch (Throwable ignored) {
            // none then
        }
        if (tidyBeside(beside)) saveBeside();
        return beside;
    }

    /// A HUD beside one that's since gone inside another has nothing to sit beside: it goes beside the one holding it,
    /// else back to its own place. One that's inside a HUD isn't beside one too. True when it changed.
    private static boolean tidyBeside(Map<String, String[]> all) {
        boolean changed = false;
        for (String member : new ArrayList<>(all.keySet())) {
            String[] v = all.get(member);
            String top = hostOf(v[0]);
            boolean lost = hostOf(member) != null || all.containsKey(v[0]);
            if (!lost && top == null) continue;
            changed = true;
            all.remove(member);
            if (lost || top.equals(member) || hostOf(top) != null || all.containsKey(top)) continue;
            String[] moved = v.clone();
            moved[0] = top;
            all.put(member, moved);
        }
        return changed;
    }

    private static void saveBeside() {
        dannypx.foe.handler.store.HudLooks.changed();
        try {
            Path f = BESIDE_FILE.get();
            Files.createDirectories(f.getParent());
            dannypx.foe.helper.WholeFile.write(f, GSON.toJson(beside()));
        } catch (Throwable ignored) {
            // kept for this session
        }
    }

    /// The HUD `member` sits beside, or null.
    public static String besideHost(String member) {
        String[] v = beside().get(member);
        return v == null ? null : v[0];
    }

    /// Whether `member` sits on its host's left (else its right).
    public static boolean besideLeft(String member) {
        String[] v = beside().get(member);
        return v != null && "left".equals(v[1]);
    }

    /// Where `member` sits top to bottom beside its host, when it's shorter: 0 its top, 1 its bottom.
    public static float besideDown(String member) {
        String[] v = beside().get(member);
        if (v == null || v.length < 3) return 0f;
        try {
            float f = Float.parseFloat(v[2]);
            return Float.isFinite(f) ? Math.max(0f, Math.min(1f, f)) : 0f;
        } catch (NumberFormatException e) {
            return 0f;
        }
    }

    /// The HUDs beside `host`.
    public static List<String> besideOf(String host) {
        List<String> out = new ArrayList<>();
        for (var e : beside().entrySet()) if (e.getValue()[0].equals(host)) out.add(e.getKey());
        return out;
    }

    /// The HUD holding the whole box `id` is in, whichever part of it that is (itself when it's on its own).
    public static String topOf(String id) {
        String at = id;
        for (int i = 0; i < 3; i++) {
            String up = hostOf(at) != null ? hostOf(at) : besideHost(at);
            if (up == null || !on(up)) return at;
            at = up;
        }
        return at;
    }

    /// The HUDs set at `host`'s left (or right) that you see there, each at its own height (and holding the ones stacked
    /// under it).
    public static List<String> sideOn(String host, boolean left) {
        List<String> out = besideOn(host);
        out.removeIf(s -> besideLeft(s) != left);
        return out;
    }

    /// Whether `member` can go beside `host`: two text HUDs, neither already beside another, `member` not inside one
    /// (that's showing).
    public static boolean canSetBeside(String host, String member) {
        if (!combinable(host) || !combinable(member) || host.equals(member)) return false;
        if (besideHost(host) != null || hostOf(member) != null && on(hostOf(member)) || hostOf(host) != null) return false;
        if (!besideOf(member).isEmpty()) return false;
        return true;
    }

    /// Puts `member` beside `host`, on its `left` or right, `down` of the way down it (0 its top, 0.5 the middle, 1 its
    /// bottom) when it's shorter. A side takes as many as you like, each at its own height.
    public static void setBeside(String host, String member, boolean left, float down) {
        if (!canSetBeside(host, member)) return;
        if (hostOf(member) != null) split(member);
        String side = left ? "left" : "right";
        float d = Float.isFinite(down) ? Math.max(0f, Math.min(1f, down)) : 0f;
        beside().remove(member);
        beside().put(member, d <= 0f ? new String[]{host, side} : new String[]{host, side, String.valueOf(Math.round(d * 1000f) / 1000f)});
        save();
        saveBeside();
    }

    /// Stacks `member` with `onto`, one that's beside a HUD: `at` of the way down the ones you see there (0: over them all).
    public static void stackBeside(String onto, String member, int at) {
        String host = besideHost(onto);
        if (host == null || onto.equals(member) || !canSetBeside(host, member)) return;
        if (hostOf(member) != null) split(member);
        beside().remove(member);
        String[] was = beside().remove(onto);
        List<String> there = new ArrayList<>(members(onto));
        there.addFirst(onto);
        groups().remove(onto);
        List<String> mine = new ArrayList<>(members(member));
        mine.addFirst(member);
        groups().remove(member);
        there.addAll(among(there, at), mine);
        // the first one you see holds the others
        String top = there.stream().filter(HudCombine::on).findFirst().orElse(member);
        there.remove(top);
        if (!there.isEmpty()) groups().put(top, there);
        beside().put(top, was);
        save();
        saveBeside();
    }

    /// How far down each of the ones at a side goes, from where each is set (`want`) and how tall it is, in order from the
    /// top: none over another, and all inside `room` when they fit in it. No Minecraft in it, for tests.
    static int[] settle(int[] want, int[] tall, int gap, int room) {
        int n = want.length, total = -gap;
        for (int h : tall) total += h + gap;
        int[] out = new int[n];
        int y = 0;
        for (int i = 0; i < n; i++) { out[i] = Math.max(want[i], y); y = out[i] + tall[i] + gap; }
        int end = Math.max(room, total);
        for (int i = n - 1; i >= 0; i--) { out[i] = Math.max(0, Math.min(out[i], end - tall[i])); end = out[i] - gap; }
        return out;
    }

    /// Takes `member` from beside its host (back to its own place).
    public static void unsetBeside(String member) {
        if (beside().remove(member) != null) saveBeside();
    }

    /// Share codes: which HUDs sit beside which.
    public static com.google.gson.JsonElement shareExportBeside() {
        return GSON.toJsonTree(beside());
    }

    public static void shareImportBeside(com.google.gson.JsonElement in) {
        Map<String, String[]> next = new LinkedHashMap<>();
        try {
            if (in != null && in.isJsonObject()) {
                Map<String, String[]> read = GSON.fromJson(in, new TypeToken<LinkedHashMap<String, String[]>>() {}.getType());
                if (read != null) read.forEach((m, v) -> {
                    if (v != null && (v.length == 2 || v.length == 3) && PARTS.containsKey(m) && PARTS.containsKey(v[0]) && !m.equals(v[0])) next.put(m, v);
                });
            }
        } catch (RuntimeException ignored) {
            // none then
        }
        tidyBeside(next);
        beside = next;
        saveBeside();
    }

    /// Whether `id` is beside a HUD that is showing it as a column of its box, so it doesn't show in its own place.
    public static boolean shownBeside(String id) {
        String host = besideHost(id);
        if (host == null || !on(host)) return false;
        Long at = DRAWN.get(id);
        return at != null && System.nanoTime() - at < 1_500_000_000L;
    }

    /// The same, without making the HUD when there isn't one yet (safe while HUDs are being made).
    static boolean onIfMade(String id) {
        PanelElement p = LIVE.get(id);
        return p == null || p.enabled();
    }

    /// Whether the HUD `id` is switched on (for the HUD mover).
    public static boolean on(String id) {
        PanelElement p = part(id, false);
        return p != null && p.enabled();
    }

    /// The room between two HUDs side by side.
    public static final int BESIDE_GAP = 2;

    /// Where a HUD `w`×`h` beside another goes (screen units, its top-left), given that one's box; it lines up with its
    /// host's top (or bottom, for a host anchored at the bottom).
    public static int[] besidePlace(String member, int[] host, int w, int h, boolean hostAtBottom) {
        int x = besideLeft(member) ? host[0] - BESIDE_GAP - w : host[0] + host[2] + BESIDE_GAP;
        int y = hostAtBottom ? host[1] + host[3] - h : host[1];
        return new int[]{x, y};
    }
    //endregion
}
