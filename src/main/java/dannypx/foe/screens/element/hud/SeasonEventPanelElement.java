package dannypx.foe.screens.element.hud;

import dannypx.foe.config.Configs;
import dannypx.foe.handler.logic.SeasonEventHandler;
import dannypx.foe.type.Alignment;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The server's seasonal event (/event): the reward tier you're on and how far to the next, then each mission with its
 * progress, like the Mini Event panel. Hidden while no event has been read.
 */
public class SeasonEventPanelElement extends PanelElement {
    @Override public boolean usesBadges() { return true; }

    public SeasonEventPanelElement() {
        this(false);
    }

    public SeasonEventPanelElement(boolean isCopy) {
        super(dannypx.foe.helper.HudFine.get(Configs.hudConfig.seasonEventPanelXPosition),
                dannypx.foe.helper.HudFine.get(Configs.hudConfig.seasonEventPanelYPosition),
                Configs.hudConfig.seasonEventPanelAlignment.get(),
                Component.literal("Christmas Event"),
                isCopy);
    }

    @Override protected boolean enabled() { return Configs.hudConfig.showSeasonEventPanel.get(); }
    @Override protected float configX() { return dannypx.foe.helper.HudFine.get(Configs.hudConfig.seasonEventPanelXPosition); }
    @Override protected float configY() { return dannypx.foe.helper.HudFine.get(Configs.hudConfig.seasonEventPanelYPosition); }
    @Override protected Alignment configAlignment() { return Configs.hudConfig.seasonEventPanelAlignment.get(); }
    @Override protected float scale() { return Configs.hudConfig.seasonEventPanelScale.get(); }
    @Override protected int opacityPercent() { return Configs.hudConfig.seasonEventPanelOpacity.get(); }

    @Override
    protected boolean alignTextToAnchor() {
        return false;
    }

    @Override
    protected Component title() {
        return Component.literal("ᴄʜʀɪsᴛᴍᴀs ᴇᴠᴇɴᴛ").withStyle(ChatFormatting.BOLD);
    }

    /// 1300 → "1.3K", 2500000 → "2.5M", 820 → "820".
    static String shortNum(long v) {
        if (v >= 1_000_000) return trim(v / 1_000_000.0) + "M";
        if (v >= 1_000) return trim(v / 1_000.0) + "K";
        return String.valueOf(v);
    }

    private static String trim(double d) {
        String s = String.format(java.util.Locale.ROOT, "%.1f", d);
        return s.endsWith(".0") ? s.substring(0, s.length() - 2) : s;
    }

    /// The tier bar's line (blank: the bar is drawn over it, the box's width).
    static final String BAR = " ".repeat(22);
    /// The bar's fill now (0..1).
    private float barFill = 0f;

    /// 7720 → "7.72K": as fine as the server says it (/event has no more digits), never rounded up.
    static String finePoints(long v) {
        long unit = v >= 1_000_000 ? 1_000_000 : v >= 1_000 ? 1_000 : 0;
        if (unit == 0) return String.valueOf(v);
        return String.format(java.util.Locale.ROOT, "%d.%02d%s", v / unit, v % unit * 100 / unit, unit == 1_000 ? "K" : "M");
    }

    /// "Tier 2/7 ⇥ 820 pts", the bar, and "Tier 3 at 1.3K ⇥ 480 to go". With every tier reached, only your points
    /// ("Total Points 7.72K"): there's nothing left to fill.
    static List<Component> head(int tier, int tiers, long points, long start, long next) {
        List<Component> out = new ArrayList<>();
        if (next < 0) {
            out.add(join(Component.literal("Total Points ").withStyle(ChatFormatting.GRAY),
                    Component.literal(finePoints(points)).withStyle(ChatFormatting.GOLD)));
            return out;
        }
        out.add(join(Component.literal("Tier ").withStyle(ChatFormatting.GRAY),
                Component.literal(String.valueOf(tier)).withStyle(ChatFormatting.GOLD),
                Component.literal("/" + tiers).withStyle(ChatFormatting.GRAY), TAB,
                Component.literal(shortNum(points) + " pts").withStyle(ChatFormatting.GOLD)));
        if (Configs.hudConfig.seasonEventTierBar.get()) out.add(Component.literal(BAR));
        out.add(join(Component.literal("Tier " + (tier + 1) + " at ").withStyle(ChatFormatting.GRAY),
                Component.literal(shortNum(next)).withStyle(ChatFormatting.GOLD), TAB,
                Component.literal(shortNum(next - points) + " to go").withStyle(ChatFormatting.GRAY)));
        return out;
    }

    static float fill(long points, long start, long next) {
        if (next < 0) return 1f;
        if (next <= start) return 0f;
        return Math.max(0f, Math.min(1f, (points - start) / (float) (next - start)));
    }

    /// The tier bar, drawn on its blank line the box's width (the FOE+ bar, or the game's thin line in its style).
    @Override
    protected void beforeLine(net.minecraft.client.gui.GuiGraphicsExtractor g, net.minecraft.client.gui.Font font, Component line, int x, int y) {
        if (!line.getString().equals(BAR)) return;
        int w = lineRightEdge > x ? Math.max(font.width(line), lineRightEdge - x) : font.width(line);
        int gold = 0xFFFFAA00;
        if (GameXpBar.gameStyle()) {
            int filled = Math.round(barFill * w), ly = y + 3;
            g.fill(x + 1, ly + 1, x + filled + 1, ly + 2, 0xFF3F2A00);
            g.fill(x + filled + 1, ly + 1, x + w + 1, ly + 2, 0xFF151515);
            g.fill(x, ly, x + filled, ly + 1, gold);
            g.fill(x + filled, ly, x + w, ly + 1, 0xFF555555);
            return;
        }
        PetPanelElement.drawBar(g, x, y + 3, w, barFill, GameXpBar.foeLight(0xFFFFC94D, 0xFFAA00), GameXpBar.foeDark(0xFFB87400, 0xFFAA00), false, 3);
    }

    /// "Total Candy Canes : 12".
    static Component candy(long n) {
        return join(Component.literal("Total ").withStyle(ChatFormatting.GRAY), cane("Candy Canes"), Component.literal(" : ").withStyle(ChatFormatting.GRAY),
                Component.literal(n < 0 ? "?" : shortNum(n)).withStyle(ChatFormatting.RED));
    }

    /// "Unique Candy Canes : 40/355": the species you've caught as Candy Cane, as the Variant Tracker counts them.
    static Component unique(int caught, int of) {
        return join(Component.literal("Unique ").withStyle(ChatFormatting.GRAY), cane("Candy Canes"), Component.literal(" : ").withStyle(ChatFormatting.GRAY),
                Component.literal(String.valueOf(caught)).withStyle(ChatFormatting.RED),
                Component.literal(of > 0 ? "/" + of : "").withStyle(ChatFormatting.DARK_GRAY));
    }

    /// `text` with its letters light red and white in turn, like a candy cane (spaces skipped, so the stripes run on).
    public static Component caneWord(String text) {
        return cane(text);
    }

    static Component cane(String text) {
        net.minecraft.network.chat.MutableComponent out = Component.empty();
        int n = 0;
        for (char ch : text.toCharArray()) {
            if (ch == ' ') { out.append(Component.literal(" ")); continue; }
            out.append(Component.literal(String.valueOf(ch)).withColor(n++ % 2 == 0 ? 0xFF6E6E : 0xFFFFFF));
        }
        return out;
    }

    /// Both Candy Cane lines.
    static List<Component> candyLines(long total) {
        int[] u = dannypx.foe.helper.Safe.get("unique candy canes", dannypx.foe.screens.VariantBook::uniqueCandyCanes, new int[]{0, 0});
        return List.of(candy(total), unique(u[0], u[1]));
    }

    /// "Total Candy Canes 36 ⇥ Unique 20/355", on one line (the Event panel).
    static Component candyRow(long total) {
        int[] u = dannypx.foe.helper.Safe.get("unique candy canes", dannypx.foe.screens.VariantBook::uniqueCandyCanes, new int[]{0, 0});
        return candyRow(total, u[0], u[1]);
    }

    static Component candyRow(long total, int caught, int of) {
        return join(Component.literal("Total ").withStyle(ChatFormatting.GRAY), cane("Candy Canes"), Component.literal(" "),
                Component.literal(total < 0 ? "?" : shortNum(total)).withStyle(ChatFormatting.RED), TAB,
                Component.literal("Unique ").withStyle(ChatFormatting.GRAY), Component.literal(String.valueOf(caught)).withStyle(ChatFormatting.RED),
                Component.literal(of > 0 ? "/" + of : "").withStyle(ChatFormatting.GRAY));
    }

    private static final Pattern COUNT = Pattern.compile("\\(\\s*[\\d,]+\\s*/\\s*[\\d,]+\\s*\\)");
    private static final Pattern PER = Pattern.compile("\\|\\s*([\\d.,]+[KkMm]?)\\s*pts\\s*]");

    /// A mission's three columns: its count ("5/100"), the points a completion pays ("+2") and how it repeats
    /// ("∞", "P" for Partial, "✔" for a one-time mission that's done).
    record Row(Component name, Component count, Component pts, Component flag) {}

    static Row row(SeasonEventHandler.Mission m) {
        Component name = MiniEventPanelElement.tidy(MiniEventPanelElement.badged(m.name()), true);
        if (name.getString().isBlank()) name = Component.literal("Catch").withStyle(ChatFormatting.WHITE);
        String p = m.progress().getString();
        Component count = m.goal() > 0
                ? Component.literal(shortNum(m.done()) + "/" + shortNum(m.goal())).withStyle(m.complete() ? ChatFormatting.GREEN : ChatFormatting.WHITE)
                : Component.literal(p.trim()).withStyle(ChatFormatting.GRAY);
        Matcher per = PER.matcher(p);
        Component pts = per.find() ? Component.literal("+" + per.group(1)).withStyle(ChatFormatting.GREEN) : Component.empty();
        String kind = m.complete() && !m.repeats() ? "✔" : p.contains("∞") ? "∞" : p.toLowerCase(java.util.Locale.ROOT).contains("partial") ? "P" : "";
        return new Row(name, count, pts, Component.literal(kind).withStyle(kind.equals("✔") ? ChatFormatting.GREEN : ChatFormatting.GRAY));
    }

    /// The rows as lines, their counts, points and marks each in a column of its own (padded to the widest).
    static List<Component> rowLines(List<Row> rows) {
        net.minecraft.client.gui.Font font = net.minecraft.client.Minecraft.getInstance().font;
        int wc = 0, wp = 0, wf = 0;
        for (Row r : rows) {
            wc = Math.max(wc, font.width(r.count()));
            wp = Math.max(wp, font.width(r.pts()));
            wf = Math.max(wf, font.width(r.flag()));
        }
        List<Component> out = new ArrayList<>();
        for (Row r : rows) {
            Component right = join(padLeft(r.count(), wc, font), Component.literal("  "), padLeft(r.pts(), wp, font),
                    wf > 0 ? Component.literal(" ") : Component.empty(), padLeft(r.flag(), wf, font));
            out.add(join(r.name(), TAB, right));
        }
        return out;
    }

    /// `c` pushed right to `w` pixels with one-pixel gaps (so a column's numbers end in line).
    private static Component padLeft(Component c, int w, net.minecraft.client.gui.Font font) {
        net.minecraft.network.chat.MutableComponent out = Component.empty();
        for (int i = font.width(c); i < w; i++) out.append(dannypx.foe.helper.NameTagMarker.GAP_ONE);
        return out.append(c);
    }

    /// Which group a mission goes in: 0 Missions, 1 Rarity, 2 Candy Cane, 3 Big Catches.
    static int group(SeasonEventHandler.Mission m) {
        String t = m.name().getString();
        String plain = t.toLowerCase(java.util.Locale.ROOT);
        boolean glyphs = false, rarity = false, big = plain.contains("gigantic") || t.contains("ɢɪɢᴀɴᴛɪᴄ"), other = false;
        for (char ch : t.toCharArray()) {
            if (ch < '\uE000' || ch > '\uF8FF') continue;
            glyphs = true;
            if (ch >= '\uF033' && ch <= '\uF036') rarity = true;
            else if (ch == '\uF037' || (ch >= '\uF041' && ch <= '\uF044')) big = true;
            else other = true;
        }
        if (big) return 3;
        if (other) return 2;
        if (rarity) return 1;
        return glyphs ? 2 : 0;
    }

    static final String[] GROUPS = {"ᴍɪssɪᴏɴs", "ʀᴀʀɪᴛʏ", "ᴄᴀɴᴅʏ ᴄᴀɴᴇ", "ʙɪɢ ᴄᴀᴛᴄʜᴇs"};

    /// The missions: in their groups, each under a titled line (or one list with sections off).
    static List<Component> missionLines(List<SeasonEventHandler.Mission> missions) {
        List<List<Row>> groups = new ArrayList<>();
        for (int i = 0; i < GROUPS.length; i++) groups.add(new ArrayList<>());
        boolean sections = Configs.hudConfig.seasonEventSections.get();
        List<Row> all = new ArrayList<>();
        for (SeasonEventHandler.Mission m : missions) {
            if (m.complete() && !m.repeats() && Configs.hudConfig.seasonEventHideDone.get()) continue;
            Row r = row(m);
            all.add(r);
            groups.get(sections ? group(m) : 0).add(r);
        }
        List<Component> out = new ArrayList<>();
        if (all.isEmpty()) return out;
        if (!sections) {
            out.add(titledRule(GROUPS[0]));
            out.addAll(rowLines(all));
            return out;
        }
        // padded to the widest over every group, so the columns line up down the whole panel
        List<Component> lined = rowLines(all);
        java.util.Map<Row, Component> byRow = new java.util.IdentityHashMap<>();
        for (int i = 0; i < all.size(); i++) byRow.put(all.get(i), lined.get(i));
        for (int g = 0; g < GROUPS.length; g++) {
            if (groups.get(g).isEmpty()) continue;
            out.add(titledRule(GROUPS[g]));
            for (Row r : groups.get(g)) out.add(byRow.get(r));
        }
        return out;
    }

    @Override
    protected List<Component> lines() {
        SeasonEventHandler e = SeasonEventHandler.instance();
        List<Component> lines = new ArrayList<>();
        if (!e.active()) return lines;
        barFill = fill(e.points(), e.tierStart(), e.nextNeed());
        lines.addAll(head(e.tier(), e.tiers(), e.points(), e.tierStart(), e.nextNeed()));
        if (Configs.hudConfig.seasonEventCandy.get() && !Configs.hudConfig.seasonEventCandyOwnPanel.get()) {
            // (right under your points when they're all there is above it)
            if (e.nextNeed() >= 0) lines.add(Component.empty());
            lines.add(candyRow(e.candyCanes()));
        }
        lines.addAll(missionLines(e.missions()));
        return lines;
    }

    @Override
    protected List<Component> previewLines() {
        barFill = fill(1400, 750, 2400);
        List<Component> lines = new ArrayList<>(head(3, 7, 1400, 750, 2400));
        if (Configs.hudConfig.seasonEventCandy.get() && !Configs.hudConfig.seasonEventCandyOwnPanel.get()) {
            lines.add(Component.empty());
            lines.add(candyRow(36, 20, 355));
        }
        List<SeasonEventHandler.Mission> sample = List.of(
                new SeasonEventHandler.Mission(Component.literal(" Freshwater").withStyle(ChatFormatting.AQUA),
                        Component.literal(" (5/100) [0 pts|2 pts] ∞").withStyle(ChatFormatting.GRAY), 5, 100, true),
                new SeasonEventHandler.Mission(Component.literal(" Saltwater").withStyle(ChatFormatting.AQUA),
                        Component.literal(" (79/100) [0 pts|3 pts] ∞").withStyle(ChatFormatting.GRAY), 79, 100, true),
                new SeasonEventHandler.Mission(Component.literal(" Anywhere").withStyle(ChatFormatting.GREEN),
                        Component.literal(" (864/3000) [0 pts|50 pts] ∞").withStyle(ChatFormatting.GRAY), 864, 3000, true),
                new SeasonEventHandler.Mission(Component.literal(" Any Pet").withStyle(ChatFormatting.GREEN),
                        Component.literal(" (3/5) [0 pts|100 pts] Partial").withStyle(ChatFormatting.GRAY), 3, 5, false));
        lines.addAll(missionLines(sample));
        return lines;
    }
}
