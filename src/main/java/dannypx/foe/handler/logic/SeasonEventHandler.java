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
    /// "Your Candy Canes" from the menu (-1: not read), and Candy Cane fish caught since that read.
    private long candyCanes = -1;
    private int candySince = 0;
    /// Candy Cane fish caught this game, for before the menu is read.
    private int candyCaught = 0;

    static final Pattern COUNT = Pattern.compile("\\(\\s*([\\d,]+)\\s*/\\s*([\\d,]+)\\s*\\)");
    static final Pattern NEED = Pattern.compile("\\[\\s*[\\d.,]+[KkMm]?\\s*pts\\s*\\|\\s*([\\d.,]+[KkMm]?)\\s*pts\\s*]");
    static final Pattern YOURS = Pattern.compile("Your Candy Canes:\\s*([\\d.,]+[KkMm]?)", Pattern.CASE_INSENSITIVE);
    /// "CHRISTMAS 2026 EVENT MISSION [+5 pts]" at the start of the server's own message (a player's chat never starts so)
    static final Pattern MISSION_MSG = Pattern.compile("^\\s*[A-Z0-9 ]*EVENT MISSION\\s*\\[\\+\\s*([\\d.,]+[KkMm]?)\\s*pts\\s*]");
    /// "CHRISTMAS 2026 EVENT THRESHOLD tier up! [207 pts|200 pts]"
    static final Pattern TIER_MSG = Pattern.compile("^\\s*[A-Z0-9 ]*EVENT THRESHOLD\\b.*?\\[\\s*([\\d.,]+[KkMm]?)\\s*pts\\s*\\|");
    static final Pattern TOTAL = Pattern.compile("Event Missions\\s*→\\s*([\\d.,]+[KkMm]?)\\s*pts", Pattern.CASE_INSENSITIVE);

    /// Whether there's an event to show: read, and not over (once its end has passed, only if the server still has one).
    public boolean active() {
        return points >= 0 && !missions.isEmpty() && !ChristmasEvent.endedSince(readAt);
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

    /// Your Candy Canes: the menu's count plus the Candy Cane fish caught since, or -1 when not known yet.
    /// The points the tier you're on needed (0 below the first): where the bar to the next tier starts.
    public long tierStart() {
        long start = 0;
        for (long need : thresholds) if (points >= need) start = need;
        return start;
    }

    public long candyCanes() {
        return candyCanes < 0 ? -1 : candyCanes + candySince;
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
        long total = -1, yourCandy = -1;
        for (ItemStack s : items) {
            if (s == null || s.isEmpty()) continue;
            String name = s.getHoverName().getString().trim();
            if (name.startsWith("Threshold")) {
                for (Component l : lore(s)) {
                    Matcher m = NEED.matcher(l.getString());
                    if (m.find()) { needs.add(amount(m.group(1))); break; }
                }
            }
            if (name.equals("Community Camaraderie")) {
                for (Component l : lore(s)) {
                    Matcher y = YOURS.matcher(l.getString());
                    if (y.find()) yourCandy = amount(y.group(1));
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
        if (yourCandy >= 0) { candyCanes = yourCandy; candySince = 0; }
        readAt = System.currentTimeMillis();
        // where Unique missions stand now: the next new Candy Cane moves them
        uniqueSeen = dannypx.foe.helper.Safe.get("unique at read", () -> dannypx.foe.screens.VariantBook.uniqueCandyCanesNow()[0], -1);
        unanswered = 0;
        caughtSinceRead = false;
        LoggerHandler.info("Event: " + points + " pts, tier " + tier() + "/" + tiers() + ", " + missions.size() + " missions");
        return true;
    }

    /// From the packet listener: a menu's items arrived; when it's the /event menu you opened, read it.
    public void onContent(int containerId, List<ItemStack> items) {
        Minecraft mc = Minecraft.getInstance();
        if (!(mc.gui.screen() instanceof net.minecraft.client.gui.screens.inventory.AbstractContainerScreen<?> c)) return;
        if (c.getMenu().containerId != containerId || !TITLE.equals(c.getTitle().getString())) return;
        List<ItemStack> menu = items.size() > 36 ? items.subList(0, items.size() - 36) : items;
        readMenu(menu);
    }

    public void onJoin() {
        askedAt = 0L;
        unanswered = 0;
        if (wanted()) SilentMenuHandler.instance().requestEvent(8_000L, true);   // soon after you join, between casts
    }

    /// After a catch, the panel is read again this soon (once per this long at most, however fast you fish).
    static final long REREAD_AFTER_CATCH_MS = 30_000L;

    public void onFishCaught(dannypx.foe.item.FishTagObject fish) {
        caughtSinceRead = true;
        // the panel follows your catches: /event read a few seconds on, while your line is back in the water
        long now = System.currentTimeMillis();
        if (wanted() && unanswered < 2 && now - Math.max(readAt, askedAt) >= REREAD_AFTER_CATCH_MS) {
            askedAt = now;
            SilentMenuHandler.instance().requestEvent(3_000L, true);
        }
        String v = fish == null || fish.getVariant() == null ? "" : fish.getVariant().toLowerCase(Locale.ROOT).replaceAll("[^a-z]", "");
        if (v.equals("candycane")) {
            candyCaught++;
            if (candyCanes >= 0) candySince++;
        }
        dannypx.foe.helper.Safe.run("event missions per catch", () -> countCatch(fish, v));
    }

    /// Different Candy Cane species caught (by name), as last counted: a catch that adds one moves "Unique" missions.
    private int uniqueSeen = -1;
    /// When the server's own line last set a mission (name|points): that catch is in it already.
    private final java.util.Map<String, Long> fromChatAt = new java.util.HashMap<>();

    /// A catch moves the missions it counts for at once (the server only says so in chat when points come with it):
    /// "Anywhere" for every fish, "Freshwater" / "Saltwater" for the water you're at, a badge mission ("COMMON",
    /// "CANDY CANE", "MYTHICAL CANDY CANE"...) when the fish carries every badge the mission shows, a "Unique" one
    /// when it's a Candy Cane you didn't have yet. Only progress moves here; points come from the server's own line,
    /// and the next /event read puts everything exactly as the server has it.
    private void countCatch(dannypx.foe.item.FishTagObject fish, String variant) {
        if (fish == null || missions.isEmpty()) return;
        java.util.Set<Character> has = new java.util.HashSet<>();
        try {
            for (Component l : fish.getLore()) for (char ch : l.getString().toCharArray()) if (ch >= '\uE000' && ch <= '\uF8FF') has.add(ch);
        } catch (RuntimeException ignored) {
            // no lore: badge missions stay as they are
        }
        var place = PetLocationHandler.currentLocation();
        java.util.Set<dannypx.foe.helper.RodWater.Water> water = place == null ? java.util.Set.of() : dannypx.foe.helper.RodWater.at(place);
        boolean candy = variant.equals("candycane");
        int unique = -1;
        if (candy) {
            int[] u = dannypx.foe.helper.Safe.get("unique now", dannypx.foe.screens.VariantBook::uniqueCandyCanesNow, new int[]{-1, 0});
            unique = u[0];
        }
        boolean newUnique = candy && uniqueSeen >= 0 && unique > uniqueSeen;
        if (unique >= 0) uniqueSeen = unique;
        for (int i = 0; i < missions.size(); i++) {
            Mission m = missions.get(i);
            if (m.goal() <= 0 || m.complete()) continue;
            String text = m.name().getString();
            String words = text.replaceAll("[\uE000-\uF8FF]", "").toLowerCase(Locale.ROOT).replaceAll("\\s+", " ").trim();
            java.util.Set<Character> needs = new java.util.HashSet<>();
            for (char ch : text.toCharArray()) if (ch >= '\uE000' && ch <= '\uF8FF') needs.add(ch);
            boolean counts;
            if (words.contains("unique")) counts = newUnique && !needs.isEmpty() && has.containsAll(needs);
            else if (!needs.isEmpty()) counts = words.isEmpty() && has.containsAll(needs);
            else counts = switch (words) {
                case "anywhere" -> true;
                // the Everglades has both waters: left to the next read
                case "freshwater" -> water.size() == 1 && water.contains(dannypx.foe.helper.RodWater.Water.FRESH);
                case "saltwater" -> water.size() == 1 && water.contains(dannypx.foe.helper.RodWater.Water.SALT);
                default -> false;
            };
            if (!counts) continue;
            // the server's line for this catch came first and already counted it
            Matcher pp = Pattern.compile("\\|\\s*([\\d.,]+[KkMm]?)\\s*pts").matcher(m.progress().getString());
            Long said = fromChatAt.get(key(text) + "|" + (pp.find() ? pp.group(1) : null));
            if (said != null && System.currentTimeMillis() - said < 4_000L) continue;
            long done = m.done() + 1;
            String prog = COUNT.matcher(m.progress().getString()).replaceFirst("(" + done + "/" + m.goal() + ")");
            missions.set(i, new Mission(m.name(), Component.literal(prog).withStyle(net.minecraft.ChatFormatting.GRAY), done, m.goal(), m.repeats()));
        }
    }

    /// Candy Cane fish caught this game (before /event has been read).
    public int candyCaughtThisGame() {
        return candyCaught;
    }

    /// The server's own news as it happens: a mission moved ("CHRISTMAS 2026 EVENT MISSION [+5 pts]", the mission and
    /// its new progress) or you reached a new tier. Points and progress change at once, no /event needed.
    public void onGameMessage(Component message) {
        String text = message.getString();
        Matcher m = MISSION_MSG.matcher(text);
        if (m.find()) {
            long add = amount(m.group(1));
            if (points >= 0 && add > 0) points += add;
            String[] lines = text.split("\n");
            String nameLine = null, progLine = null;
            for (String l : lines) {
                int rod = l.indexOf("🎣");
                if (rod >= 0) nameLine = l.substring(rod + "🎣".length());
                int corner = l.indexOf('┗');
                if (corner >= 0) progLine = l.substring(corner + 1);
            }
            if (nameLine != null && progLine != null) update(nameLine, progLine);
            return;
        }
        Matcher t = TIER_MSG.matcher(text);
        if (t.find()) {
            long now = amount(t.group(1));
            if (now > points) points = now;
            caughtSinceRead = true;        // read /event again soon for the rest
        }
    }

    private static String key(String name) {
        String plain = net.minecraft.ChatFormatting.stripFormatting(name);
        return plain == null ? "" : plain.replaceAll("\\s+", " ").trim();
    }

    /// A mission's new progress from chat: the one with the same name and the same points per completion.
    private void update(String name, String prog) {
        Matcher per = Pattern.compile("\\|\\s*([\\d.,]+[KkMm]?)\\s*pts").matcher(prog);
        String perPts = per.find() ? per.group(1) : null;
        Matcher c = COUNT.matcher(prog);
        if (!c.find()) return;
        long done = amount(c.group(1)), goal = amount(c.group(2));
        for (int i = 0; i < missions.size(); i++) {
            Mission old = missions.get(i);
            if (!key(old.name().getString()).equals(key(name))) continue;
            Matcher op = Pattern.compile("\\|\\s*([\\d.,]+[KkMm]?)\\s*pts").matcher(old.progress().getString());
            if (perPts != null && op.find() && !op.group(1).equals(perPts)) continue;
            missions.set(i, new Mission(old.name(), Component.literal(prog).withStyle(net.minecraft.ChatFormatting.GRAY), done, goal, old.repeats()));
            fromChatAt.put(key(old.name().getString()) + "|" + perPts, System.currentTimeMillis());
            return;
        }
    }

    private static boolean wanted() {
        return Configs.hudConfig.showSeasonEventPanel.get() && Configs.hudConfig.seasonEventAutoRefresh.get();
    }

    /// Every tick: a quiet read every few minutes once you've caught something since the last (no event answering
    /// twice in a row: it's over, asked again only after a while).
    public void tick() {
        if (!wanted()) return;
        long now = System.currentTimeMillis();
        // after a catch: read again within half a minute (mission progress moves with every fish, and the server only
        // says so in chat when points come with it)
        long gap = unanswered >= 2 ? 30 * 60_000L : (caughtSinceRead ? REREAD_AFTER_CATCH_MS : 15 * 60_000L);
        if (now - Math.max(readAt, askedAt) < gap) return;
        // only a read that was sent and got no menu counts as unanswered (one that waited for you to stop fishing doesn't)
        if (askedAt > 0 && readAt < askedAt && SilentMenuHandler.instance().lastSent(SilentMenuHandler.Target.EVENT) >= askedAt) unanswered++;
        askedAt = now;
        // between casts (it doesn't wait for you to stop fishing, which a steady fisher never does)
        SilentMenuHandler.instance().requestEvent(0L, true);
    }
}
