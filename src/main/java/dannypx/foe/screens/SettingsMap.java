package dannypx.foe.screens;

import dannypx.foe.config.Configs;
import dannypx.foe.handler.logic.LoggerHandler;
import dannypx.foe.screens.FoeSettingsScreen.Node;
import me.fzzyhmstrs.fzzy_config.config.Config;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Where every setting sits in the settings screen, and what it's called there: read from data/settings_map.txt (how it's
 * written is at its top). An option the file doesn't name still shows: on the page of its group, or on the last one, so
 * a new setting is never lost.
 */
final class SettingsMap {
    /// A topic, down the left: its cards, with the headings between them.
    static final class Topic {
        String name, icon, blurb;
        int scene, colour, dark;
        /// Pages, and headings (Strings) before them.
        final List<Object> cards = new ArrayList<>();

        List<Page> pages() {
            List<Page> out = new ArrayList<>();
            for (Object o : cards) if (o instanceof Page p) out.add(p);
            return out;
        }
    }

    /// A page of options: a card in its topic. `on` is the switch of what it's about, or null.
    static final class Page {
        Topic topic;
        String id, name, icon, words, blurb;
        Node on;
        /// Only there with the FOE-R HUD style.
        boolean foeR;
        final List<String> groups = new ArrayList<>();
        final List<Section> sections = new ArrayList<>();
    }

    /// Some lines under a heading: in 1 to 3 columns, or with several controls a line under `heads`.
    static final class Section {
        String name;
        int cols = 1;
        List<String> heads;
        Page page;
        final List<Line> lines = new ArrayList<>();
    }

    /// One line: its controls (null: a gap), or a button to another screen (`link`).
    static final class Line {
        final List<Node> nodes = new ArrayList<>();
        String name, desc, link, button;
        /// A place on screen: `nodes` holds its X, this its Y.
        Node placeY;

        /// Everything it changes.
        List<Node> all() {
            List<Node> out = new ArrayList<>();
            for (Node n : nodes) if (n != null) out.add(n);
            if (placeY != null) out.add(placeY);
            return out;
        }

        /// The option's own words, when they say more than what's written on the line.
        String more() {
            String own = nodes.isEmpty() || nodes.getFirst() == null ? "" : nodes.getFirst().desc;
            return own.length() > desc.length() + 12 ? own : "";
        }
    }

    final List<Topic> topics = new ArrayList<>();
    private final Map<String, Node> byField = new LinkedHashMap<>();
    /// The groups, by their field's name.
    private final Map<String, Node> groups = new HashMap<>();
    private final Set<String> never = new HashSet<>();
    /// Package-private for tests: names in the file that aren't settings, and settings it doesn't name.
    final List<String> unknown = new ArrayList<>(), unplaced = new ArrayList<>();

    SettingsMap(List<FoeSettingsScreen.Category> configs) {
        Set<Node> dev = new HashSet<>();
        for (var c : configs) {
            index(c.root());
            if (c.dev()) {
                List<Node> all = new ArrayList<>();
                c.root().options(all);
                dev.addAll(all);
            }
        }
        read();
        fill(configs, dev);
        gone();
        for (Topic t : topics) for (Page p : t.pages()) p.sections.removeIf(s -> s.lines.isEmpty());
    }

    /// FOE+'s bobbers and 3D pets, once FishOnMC has its own: their options and buttons go.
    private void gone() {
        Set<String> gone = new HashSet<>();
        if (dannypx.foe.handler.logic.ServerLooks.bobbers()) gone.addAll(List.of("bobbermodel", "bobber", "showNewFishingHook", "bobberShape", "bobberScale", "bobberFacesYou", "showOtherBobberStyles"));
        if (dannypx.foe.handler.logic.ServerLooks.pets()) gone.addAll(List.of("pets3d", "pets3dMine"));
        if (gone.isEmpty()) return;
        for (Topic t : topics) for (Page p : t.pages()) {
            if (p.on != null && gone.contains(p.on.fieldName)) {
                p.on = null;
                p.blurb = "What shows at your bobber.";
            }
            for (Section s : p.sections) s.lines.removeIf(l -> l.link != null ? gone.contains(l.link) : !l.nodes.isEmpty() && l.nodes.getFirst() != null && gone.contains(l.nodes.getFirst().fieldName));
        }
    }

    private void index(Node in) {
        for (Node n : in.children) {
            if (n.group()) {
                groups.put(n.fieldName, n);
                index(n);
            } else byField.putIfAbsent(n.fieldName, n);
        }
    }

    private void read() {
        try (InputStream in = SettingsMap.class.getResourceAsStream("/assets/fishonmcextras/data/settings_map.txt")) {
            if (in == null) return;
            BufferedReader r = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8));
            Topic topic = null;
            Page page = null;
            Section section = null;
            boolean foeR = false;
            for (String l; (l = r.readLine()) != null; ) {
                if (l.isBlank() || l.startsWith("#")) continue;
                boolean mark = l.length() > 2 && l.charAt(1) == ' ' && "THPSLX".indexOf(l.charAt(0)) >= 0;
                String[] a = (mark ? l.substring(2) : l).split("\\|", -1);
                switch (mark ? l.charAt(0) : 'O') {
                    case 'X' -> never.addAll(List.of(a[0].split(",")));
                    case 'T' -> {
                        topic = new Topic();
                        topic.name = a[0];
                        topic.icon = a[1];
                        topic.scene = Integer.parseInt(a[2]);
                        topic.colour = 0xFF000000 | Integer.parseInt(a[3], 16);
                        topic.dark = 0xFF000000 | Integer.parseInt(a[4], 16);
                        topic.blurb = a[5];
                        topics.add(topic);
                        foeR = false;
                    }
                    case 'H' -> {
                        topic.cards.add(a[0]);
                        foeR = a[0].contains("FOE-R");
                    }
                    case 'P' -> {
                        page = new Page();
                        page.topic = topic;
                        page.id = a[0];
                        page.name = a[1];
                        page.icon = a[2];
                        page.on = a[3].equals("-") ? null : option(a[3]);
                        if (!a[4].equals("-")) page.groups.addAll(List.of(a[4].split(",")));
                        page.words = a[5];
                        page.blurb = a[6];
                        page.foeR = foeR;
                        topic.cards.add(page);
                    }
                    case 'S' -> {
                        section = new Section();
                        section.name = a[0];
                        section.page = page;
                        if (a[1].startsWith("=")) section.heads = List.of(a[1].substring(1).split(","));
                        else section.cols = Integer.parseInt(a[1]);
                        page.sections.add(section);
                    }
                    case 'L' -> {
                        Line x = new Line();
                        x.link = a[0];
                        x.name = a[1];
                        x.button = a[2];
                        x.desc = a[3].equals(".") ? "" : a[3];
                        section.lines.add(x);
                    }
                    default -> {
                        Line x = new Line();
                        for (String f : a[0].split("\\+")) x.nodes.add(f.equals("-") ? null : option(f));
                        // (a setting that's gone: its line goes too)
                        if (x.nodes.getFirst() == null) continue;
                        x.name = a[1].isEmpty() ? x.nodes.getFirst().name : a[1];
                        x.desc = a[2].isEmpty() ? x.nodes.getFirst().desc : a[2].equals(".") ? "" : a[2];
                        section.lines.add(x);
                    }
                }
            }
        } catch (Exception e) {
            LoggerHandler.error("Settings: couldn't read the map of them: " + e);
        }
    }

    private Node option(String field) {
        Node n = byField.get(field);
        if (n == null) unknown.add(field);
        return n;
    }

    /// The options the file doesn't name: a HUD's place, size and colours together, anything else under "More".
    private void fill(List<FoeSettingsScreen.Category> configs, Set<Node> dev) {
        Set<Node> placed = new HashSet<>();
        for (Topic t : topics) for (Page p : t.pages()) {
            // (a page's own switch is drawn at its top)
            if (p.on != null) placed.add(p.on);
            for (Section s : p.sections) for (Line l : s.lines) placed.addAll(l.all());
        }
        for (String f : never) if (byField.get(f) != null) placed.add(byField.get(f));
        for (Topic t : topics) for (Page p : t.pages()) {
            List<Node> all = new ArrayList<>();
            for (String g : p.groups) {
                if (g.startsWith("config:")) {
                    for (var c : configs) {
                        boolean mine = switch (g.substring(7)) {
                            case "autotip" -> c.root().config == Configs.autotipConfig;
                            case "keys" -> c.root().config == Configs.keyBindConfig;
                            default -> c.dev();
                        };
                        if (mine) c.root().options(all);
                    }
                } else if (groups.get(g) != null) groups.get(g).options(all);
            }
            all.removeIf(placed::contains);
            place(p, all);
            placed.addAll(all);
        }
        // anything still left (a setting added since, not in the file yet): on the last page that isn't the developer's
        List<Node> left = new ArrayList<>();
        for (Node n : byField.values()) if (!placed.contains(n) && !dev.contains(n)) left.add(n);
        for (Node n : left) unplaced.add(n.fieldName);
        if (left.isEmpty() || topics.isEmpty()) return;
        List<Page> last = topics.getLast().pages();
        more(last.get(Math.max(0, last.size() - 2)), left);
    }

    private static void more(Page p, List<Node> nodes) {
        if (nodes.isEmpty()) return;
        Section s = new Section();
        s.name = p.sections.isEmpty() ? "Options" : "More";
        s.page = p;
        for (Node n : nodes) s.lines.add(line(n, n.name, n.desc));
        p.sections.add(s);
    }

    private static Line line(Node n, String name, String desc) {
        Line l = new Line();
        l.nodes.add(n);
        l.name = name;
        l.desc = desc;
        return l;
    }

    private void place(Page p, List<Node> nodes) {
        Section s = new Section();
        s.name = "Place and look";
        s.cols = 2;
        s.page = p;
        List<Node> rest = new ArrayList<>();
        for (Node n : nodes) {
            String f = n.fieldName;
            if (f.endsWith("YPosition") && byField.containsKey(f.substring(0, f.length() - 9) + "XPosition")) continue;
            if (f.endsWith("XPosition")) {
                Line l = line(n, "Place", "");
                l.placeY = byField.get(f.substring(0, f.length() - 9) + "YPosition");
                s.lines.add(l);
            } else if (f.endsWith("Alignment")) s.lines.add(line(n, "Corner", "The corner or side it's kept from, so it stays put when the window changes size."));
            else if (f.endsWith("Scale")) s.lines.add(line(n, "Size", ""));
            else if (f.endsWith("Opacity")) s.lines.add(line(n, "Background", "How dark the box behind it is. 0 is none."));
            else if (f.endsWith("OffsetFromBottom")) s.lines.add(line(n, "From the bottom", ""));
            else if (f.endsWith("BorderColor")) s.lines.add(line(n, "Border", n.desc));
            else if (f.endsWith("BoxColor")) s.lines.add(line(n, "Box", n.desc));
            else if (f.endsWith("XpBarColor")) s.lines.add(line(n, "XP bar", n.desc));
            else rest.add(n);
        }
        more(p, rest);
        if (!s.lines.isEmpty()) p.sections.add(s);
    }

    //region Finding
    /// The page an option is on (or the one whose switch it is), or null.
    Page pageOf(Object entry) {
        for (Topic t : topics) for (Page p : t.pages()) if (p.on != null && p.on.entry == entry) return p;
        for (Topic t : topics) for (Page p : t.pages()) if (lineOf(p, entry) != null) return p;
        return null;
    }

    static Line lineOf(Page p, Object entry) {
        for (Section s : p.sections) for (Line l : s.lines) for (Node n : l.all()) if (n.entry == entry) return l;
        return null;
    }

    Page pageOfGroup(String group) {
        for (Topic t : topics) for (Page p : t.pages()) if (p.groups.contains(group)) return p;
        return null;
    }

    Page page(String id) {
        for (Topic t : topics) for (Page p : t.pages()) if (p.id.equals(id)) return p;
        return null;
    }

    Topic topic(String name) {
        for (Topic t : topics) if (t.name.equalsIgnoreCase(name)) return t;
        return null;
    }

    /// Where a whole config's settings start: a page, or a topic.
    Object startOf(Object config) {
        if (config == Configs.autotipConfig) return page("autotip");
        if (config == Configs.keyBindConfig) return topic("Keys");
        if (config == Configs.inventoryScreenConfig) return topic("Items");
        if (config == Configs.rendererConfig) return topic("World");
        if (config == Configs.mainConfig) return topic("Game");
        if (config == Configs.hudConfig) return topic("HUDs");
        return config instanceof Config ? page("developer") : null;
    }
    //endregion
}
