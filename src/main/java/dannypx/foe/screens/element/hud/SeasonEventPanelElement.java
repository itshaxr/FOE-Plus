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
                Component.literal("Event"),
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

    /// "Tier 2/7 · 820 pts" and the next tier's line.
    static List<Component> head(int tier, int tiers, long points, long next) {
        List<Component> out = new ArrayList<>();
        out.add(join(Component.literal("Tier ").withStyle(ChatFormatting.GRAY),
                Component.literal(tier + "/" + tiers).withStyle(tier >= tiers ? ChatFormatting.GREEN : ChatFormatting.WHITE),
                Component.literal(" · ").withStyle(ChatFormatting.DARK_GRAY),
                Component.literal(shortNum(points) + " pts").withStyle(ChatFormatting.GOLD)));
        if (next < 0) out.add(Component.literal("Every tier reached ✔").withStyle(ChatFormatting.GREEN));
        else out.add(join(Component.literal("Tier " + (tier + 1) + " at ").withStyle(ChatFormatting.GRAY),
                Component.literal(shortNum(next) + " pts").withStyle(ChatFormatting.WHITE),
                Component.literal(" (" + shortNum(next - points) + " to go)").withStyle(ChatFormatting.DARK_GRAY)));
        return out;
    }

    private static final Pattern COUNT = Pattern.compile("\\(\\s*[\\d,]+\\s*/\\s*[\\d,]+\\s*\\)");
    private static final Pattern PER = Pattern.compile("\\|\\s*([\\d.,]+[KkMm]?)\\s*pts\\s*]");

    /// One mission: its name, then "(0/100) +2 pts ∞" (the points a completion pays, and ∞ / Partial as the server
    /// marks them), with a ✔ once a one-time mission is done.
    static Component mission(SeasonEventHandler.Mission m) {
        Component name = MiniEventPanelElement.tidy(MiniEventPanelElement.badged(m.name()), true);
        if (name.getString().isBlank()) name = Component.literal("Catch").withStyle(ChatFormatting.WHITE);
        String p = m.progress().getString();
        Matcher c = COUNT.matcher(p);
        Component count = c.find() ? Component.literal(c.group().replace(" ", "")).withStyle(m.complete() ? ChatFormatting.GREEN : ChatFormatting.WHITE)
                : Component.literal(p.trim()).withStyle(ChatFormatting.GRAY);
        Matcher per = PER.matcher(p);
        Component pts = per.find() ? Component.literal(" +" + per.group(1) + " pts").withStyle(ChatFormatting.GOLD) : Component.empty();
        String kind = p.contains("∞") ? " ∞" : p.toLowerCase(java.util.Locale.ROOT).contains("partial") ? " Partial" : "";
        Component tail = join(count, pts, Component.literal(kind).withStyle(ChatFormatting.GRAY));
        if (m.complete() && !m.repeats()) tail = join(tail, Component.literal(" ✔").withStyle(ChatFormatting.GREEN));
        return join(name, TAB, tail);
    }

    @Override
    protected List<Component> lines() {
        SeasonEventHandler e = SeasonEventHandler.instance();
        List<Component> lines = new ArrayList<>();
        if (!e.active()) return lines;
        lines.addAll(head(e.tier(), e.tiers(), e.points(), e.nextNeed()));
        for (SeasonEventHandler.Mission m : e.missions()) {
            if (m.complete() && !m.repeats() && Configs.hudConfig.seasonEventHideDone.get()) continue;
            lines.add(mission(m));
        }
        return lines;
    }

    @Override
    protected List<Component> previewLines() {
        List<Component> lines = new ArrayList<>(head(2, 7, 820, 1300));
        lines.add(mission(new SeasonEventHandler.Mission(Component.literal(" Freshwater").withStyle(ChatFormatting.AQUA),
                Component.literal(" (37/100) [0 pts|2 pts] ∞").withStyle(ChatFormatting.GRAY), 37, 100, true)));
        lines.add(mission(new SeasonEventHandler.Mission(Component.literal(" Saltwater").withStyle(ChatFormatting.AQUA),
                Component.literal(" (12/100) [0 pts|3 pts] ∞").withStyle(ChatFormatting.GRAY), 12, 100, true)));
        lines.add(mission(new SeasonEventHandler.Mission(Component.literal(" Anywhere").withStyle(ChatFormatting.AQUA),
                Component.literal(" (420/3000) [0 pts|500 pts]").withStyle(ChatFormatting.GRAY), 420, 3000, false)));
        lines.add(mission(new SeasonEventHandler.Mission(Component.literal(" Any Pet").withStyle(ChatFormatting.AQUA),
                Component.literal(" (1/5) [0 pts|100 pts] Partial").withStyle(ChatFormatting.GRAY), 1, 5, false)));
        return lines;
    }
}
