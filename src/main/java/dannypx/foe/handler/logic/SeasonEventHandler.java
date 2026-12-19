package dannypx.foe.handler.logic;

import dannypx.foe.config.Configs;
import net.minecraft.client.Minecraft;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemLore;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The server's seasonal event from /event (Christmas 2026): its missions with their progress, your event points and
 * the reward tier (Threshold) you're on. Read from the /event menu, when you open it and quietly now and then (after
 * catches, every few minutes while the event is on); nothing is guessed in between.
 */
public class SeasonEventHandler {
    private static final SeasonEventHandler INSTANCE = new SeasonEventHandler();

    public static SeasonEventHandler instance() {
        return INSTANCE;
    }

    /// The /event menu's title.
    public static final String TITLE = "\uEEE4\uD568";

    /// One mission: its name (the server's text after the 🎣), its progress line ("(0/100) [0 pts|2 pts] ∞"), done/goal,
    /// and whether it repeats (∞) or pays per catch (Partial).
    public record Mission(Component name, Component progress, long done, long goal, boolean repeats) {
        public boolean complete() {
            return goal > 0 && done >= goal;
        }
    }

    private final List<Mission> missions = new ArrayList<>();
    private final List<Long> thresholds = new ArrayList<>();
    private long points = -1;
    private long readAt = 0L;
    /// The last time /event was asked for quietly and whether it answered with the menu.
    private long askedAt = 0L;
    private int unanswered = 0;
    private boolean caughtSinceRead = false;

    static final Pattern COUNT = Pattern.compile("\\(\\s*([\\d,]+)\\s*/\\s*([\\d,]+)\\s*\\)");
    static final Pattern NEED = Pattern.compile("\\[\\s*[\\d.,]+[KkMm]?\\s*pts\\s*\\|\\s*([\\d.,]+[KkMm]?)\\s*pts\\s*]");
    static final Pattern TOTAL = Pattern.compile("Event Missions\\s*→\\s*([\\d.,]+[KkMm]?)\\s*pts", Pattern.CASE_INSENSITIVE);

    public boolean active() {
        return points >= 0 && !missions.isEmpty();
    }

    public List<Mission> missions() {
        return List.copyOf(missions);
    }

    public long points() {
        return points;
    }

    /// Thresholds reached (0..all).
    public int tier() {
        int t = 0;
        for (long need : thresholds) if (points >= need) t++;
        return t;
    }

    public int tiers() {
        return thresholds.size();
    }

    /// Points needed for the next threshold, or -1 when all are reached.
    public long nextNeed() {
        for (long need : thresholds) if (points < need) return need;
        return -1;
    }

    public long readAt() {
        return readAt;
    }

    /// "1.3K" → 1300, "2,400" → 2400.
    static long amount(String s) {
        if (s == null) return -1;
        s = s.trim().replace(",", "");
        double mult = 1;
        if (s.endsWith("K") || s.endsWith("k")) { mult = 1_000; s = s.substring(0, s.length() - 1); }
        else if (s.endsWith("M") || s.endsWith("m")) { mult = 1_000_000; s = s.substring(0, s.length() - 1); }
        try {
            return Math.round(Double.parseDouble(s) * mult);
        } catch (NumberFormatException e) {
            return -1;
        }
    }

    private static List<Component> lore(ItemStack stack) {
        ItemLore l = stack.get(DataComponents.LORE);
        return l == null ? List.of() : l.lines();
    }

    /// Package-private for tests: the text from {@code from} on, in its own colours.
    static Component after(Component line, int from) {
        return dannypx.foe.screens.element.hud.PanelElement.slice(line, from, line.getString().length());
    }

    /// Reads the /event menu's items. True when it was the event menu (it held the missions book).
    public boolean readMenu(List<ItemStack> items) {
        List<Mission> found = new ArrayList<>();
        List<Long> needs = new ArrayList<>();
        long total = -1;
        for (ItemStack s : items) {
            if (s == null || s.isEmpty()) continue;
            String name = s.getHoverName().getString().trim();
            if (name.startsWith("Threshold")) {
                for (Component l : lore(s)) {
                    Matcher m = NEED.matcher(l.getString());
                    if (m.find()) { needs.add(amount(m.group(1))); break; }
                }
            }
            Matcher t = TOTAL.matcher(name);
            if (t.find()) {
                total = amount(t.group(1));
                List<Component> lines = lore(s);
                for (int i = 0; i < lines.size(); i++) {
                    String text = lines.get(i).getString();
                    int rod = text.indexOf("🎣");
                    if (rod < 0) continue;
                    Component missionName = after(lines.get(i), rod + "🎣".length());
                    if (i + 1 >= lines.size()) break;
                    Component prog = lines.get(i + 1);
                    String p = prog.getString();
                    int corner = p.indexOf('┗');
                    if (corner >= 0) prog = after(prog, corner + 1);
                    Matcher c = COUNT.matcher(prog.getString());
                    long done = 0, goal = 0;
                    if (c.find()) {
                        done = amount(c.group(1));
                        goal = amount(c.group(2));
                    }
                    found.add(new Mission(missionName, prog, done, goal, prog.getString().contains("∞")));
                    i++;
                }
            }
        }
        if (total < 0 || found.isEmpty()) return false;
        needs.sort(Long::compare);
        missions.clear();
        missions.addAll(found);
        thresholds.clear();
        thresholds.addAll(needs);
        points = total;
        readAt = System.currentTimeMillis();
        unanswered = 0;
        caughtSinceRead = false;
        LoggerHandler.info("Event: " + points + " pts, tier " + tier() + "/" + tiers() + ", " + missions.size() + " missions");
        return true;
    }

    /// From the packet listener: a menu's items arrived; when it's the /event menu you opened, read it.
    public void onContent(int containerId, List<ItemStack> items) {
        Minecraft mc = Minecraft.getInstance();
        if (!(mc.screen instanceof net.minecraft.client.gui.screens.inventory.AbstractContainerScreen<?> c)) return;
        if (c.getMenu().containerId != containerId || !TITLE.equals(c.getTitle().getString())) return;
        List<ItemStack> menu = items.size() > 36 ? items.subList(0, items.size() - 36) : items;
        readMenu(menu);
    }

    public void onJoin() {
        askedAt = 0L;
        unanswered = 0;
        if (wanted()) SilentMenuHandler.instance().requestEvent(45_000L, false);
    }

    public void onFishCaught() {
        caughtSinceRead = true;
    }

    private static boolean wanted() {
        return Configs.hudConfig.showSeasonEventPanel.get() && Configs.hudConfig.seasonEventAutoRefresh.get();
    }

    /// Every tick: a quiet read every few minutes once you've caught something since the last (no event answering
    /// twice in a row: it's over, asked again only after a while).
    public void tick() {
        if (!wanted()) return;
        long now = System.currentTimeMillis();
        long gap = unanswered >= 2 ? 30 * 60_000L : (caughtSinceRead ? 3 * 60_000L : 15 * 60_000L);
        if (now - Math.max(readAt, askedAt) < gap) return;
        if (askedAt > 0 && readAt < askedAt) unanswered++;
        askedAt = now;
        SilentMenuHandler.instance().requestEvent(0L, caughtSinceRead);
    }
}
