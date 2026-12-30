package dannypx.foe.handler.logic;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemLore;

import dannypx.foe.helper.FoeLocations;
import dannypx.foe.item.FishTagObject;
import dannypx.foe.item.TagObject;

import java.util.ArrayList;
import java.util.Locale;
import java.util.Map;
import java.util.List;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Reads your daily missions from the "Daily Missions" item in the server's main menu and keeps
 * them up to date from chat. Ported from FOECollab's DailyQuestHandler (AGPL-3.0).
 * Open the main menu once per session so the panel has something to show.
 */
public class DailyQuestHandler {
    private static DailyQuestHandler INSTANCE = new DailyQuestHandler();

    /** Title of the server's main menu, which holds the Daily Missions item. */
    public static final String MAIN_MENU_SCREEN_CONTAINER = "할";

    private static final Pattern DAILY_QUEST_PATTERN = Pattern.compile("\\|\\s*(?<goal>.+?)\\s*\\((?<progress>\\d+)\\s*/\\s*(?<needed>\\d+)\\)");
    private static final Pattern MISSION_NAME_PATTERN = Pattern.compile("^\\s*-\\s+\\x{1F3A3}\\s+(?<goal>.*?)\\s*(?<done>\\u2714)?\\s*$");
    private static final Pattern MISSION_PROGRESS_PATTERN = Pattern.compile("^\\s*\\u2517\\s*\\((?<progress>[\\d,]+)\\s*/\\s*(?<needed>[\\d,]+)\\)\\s*$");
    private static final Pattern MISSION_SECTION_PATTERN = Pattern.compile("^\\s*(?<name>\\S.*?) Missions\\s*$");
    /** Last character of the tooltip frame glyphs that start every lore line. */
    private static final char LORE_FRAME_END = '';

    public final List<Quest> quests = new ArrayList<>();
    private boolean menuOpen = false;
    private boolean initialized = false;

    public static DailyQuestHandler instance() {
        if (INSTANCE == null) {
            INSTANCE = new DailyQuestHandler();
        }
        return INSTANCE;
    }

    public boolean isInitialized() {
        return initialized;
    }

    public void setMenuOpen(boolean open) {
        this.menuOpen = open;
    }

    public void onReceiveMessage(Component message) {
        String plain = message.getString();
        if (plain.startsWith("QUEST Complete [")) {
            updateQuest("Quests Completed");
            requestRefresh();
        } else if (NEW_DAY.matcher(plain).find()) {
            // "DAILY MISSIONS » Your daily missions are now available. Location Missions: Oil Rig (/daily)": yesterday's
            // are over, and the place is known at once (its missions as soon as /menu can be read)
            quests.clear();
            Matcher at = NEW_PLACE.matcher(plain);
            announced = at.find() ? placeIn(at.group("place")) : null;
            newDay = true;
            askedAgainAt = System.currentTimeMillis();
            SilentMenuHandler.instance().requestSoon(AFTER_CATCH_DELAY_MS);
        } else if (missionLine(plain, System.currentTimeMillis())) {
            requestRefresh();
        } else if (plain.startsWith("DAILY MISSIONS")) {
            // "You have completed every Oil Rig mission today!"
            Matcher all = PLACE_DONE.matcher(plain);
            if (all.find()) {
                FoeLocations.Location done = placeIn(all.group("place"));
                if (done != null) quests.removeIf(q -> placeOf(q) == done);
                if (done == announced) announced = null;
            }
            // "DAILY MISSIONS » MISSION COMPLETE / - Contest Participation ✓ / ┗ (1/1)": the server's own numbers
            if (!applyMissionMessage(quests, plain) && plain.startsWith("DAILY MISSIONS » Contest Participation")) {
                updateQuest("Contest Participation");
            }
            requestRefresh();
        }
    }

    /// "\nDAILY MISSIONS » MISSION COMPLETE", and in its own message right after it " - 🎣 Anywhere  ✔\n    ┗ (250/250)\n".
    private static final Pattern COMPLETE_HEADING = Pattern.compile("^\\s*DAILY MISSIONS\\b.*\\bMISSION COMPLETE\\s*$");
    static final long COMPLETE_MS = 3_000L;
    private long completeAt = 0L;

    /// The server says a mission is done: that one goes, by its name and its number. True when `plain` is part of that.
    boolean missionLine(String plain, long now) {
        String text = plain.replace("\\n", "\n");
        if (COMPLETE_HEADING.matcher(text).matches()) {
            completeAt = now;
            return true;
        }
        if (now - completeAt > COMPLETE_MS) return false;
        String goal = null;
        boolean any = false;
        for (String line : text.split("\n")) {
            Matcher name = MISSION_NAME_PATTERN.matcher(line);
            if (name.matches()) {
                goal = name.group("done") == null ? null : name.group("goal").trim();
                continue;
            }
            Matcher numbers = MISSION_PROGRESS_PATTERN.matcher(line);
            if (goal == null || !numbers.matches()) continue;
            String done = goal;
            int needed = parseCount(numbers.group("needed"));
            // one of them, should two have the same name and number (the furthest along)
            quests.stream().filter(q -> q.goal.trim().equals(done) && q.needed == needed)
                    .max(java.util.Comparator.comparingInt(q -> q.progress)).ifPresent(quests::remove);
            goal = null;
            any = true;
        }
        return any;
    }

    /// Counted here, before the server has said so: up to one away at most. Only the server's word (its MISSION COMPLETE,
    /// or /menu) finishes a mission and takes it off, so one that isn't done never goes from the list.
    private static void count(Quest quest, int by) {
        quest.progress = Math.max(quest.progress, Math.min(quest.progress + by, quest.needed - 1));
    }

    private static final Pattern NEW_DAY = Pattern.compile("^\\s*DAILY MISSIONS\\b[\\s\\S]*\\bnow available\\b");
    private static final Pattern NEW_PLACE = Pattern.compile("Location Missions:\\s*(?<place>[^(\\n]+)");
    private static final Pattern PLACE_DONE = Pattern.compile("completed every (?<place>.+?) mission");
    /// Where today's location missions are, from chat, until /menu has been read (null: not said, or read).
    private FoeLocations.Location announced = null;
    /// New missions came and haven't been read yet: asked for again now and then (you may be fishing without a break).
    private boolean newDay = false;
    private long askedAgainAt = 0L;
    private String logged = "";

    /// The place a name or a heading is about, however it's written ("Oil Rig Missions", in small capitals or not).
    static FoeLocations.Location placeIn(String words) {
        if (words == null || words.isBlank()) return null;
        String plain = dannypx.foe.helper.TextHelper.normalLetter(words).toLowerCase(Locale.ROOT).replaceAll("[^a-z]+", " ").trim();
        FoeLocations.Location at = locationNamedIn(plain);
        if (at != null) return at;
        String name = plain.replaceAll("\\bmissions?\\b", "").replace(" ", "");
        return name.length() < 4 ? null : FoeLocations.fromName(name);
    }

    /// Where a mission is done, or null when it's anywhere.
    private static FoeLocations.Location placeOf(Quest q) {
        FoeLocations.Location at = placeIn(q.section);
        return at != null ? at : q.goal == null ? null : locationNamedIn(q.goal.toLowerCase(Locale.ROOT));
    }

    /// Package-private for tests: a DAILY MISSIONS message naming missions puts in their numbers (the "(1/1)" under
    /// each), or marks them done (a ✓ or MISSION COMPLETE). True when it named one of yours.
    static boolean applyMissionMessage(List<Quest> quests, String plain) {
        boolean any = false;
        boolean complete = plain.toUpperCase(java.util.Locale.ROOT).contains("MISSION COMPLETE");
        for (Quest q : new ArrayList<>(quests)) {
            int at = plain.indexOf(q.goal);
            if (at < 0) continue;
            any = true;
            // the numbers after its name (before the next mission's)
            String after = plain.substring(at + q.goal.length());
            int nextMission = after.indexOf("\n- ");
            if (nextMission >= 0) after = after.substring(0, nextMission);
            Matcher m = Pattern.compile("\\(\\s*([\\d,]+)\\s*/\\s*([\\d,]+)\\s*\\)").matcher(after);
            boolean numbers = m.find();
            if (numbers) {
                try { q.progress = Math.max(q.progress, Integer.parseInt(m.group(1).replace(",", ""))); } catch (NumberFormatException ignored) {}
            }
            boolean ticked = after.indexOf('\u2714') >= 0 || after.indexOf('\u2713') >= 0;
            if (ticked || (complete && !numbers)) q.progress = Math.max(q.progress, q.needed);
            if (q.isDone()) quests.remove(q);
        }
        return any;
    }

    private long contestCounted = -1;

    /// You're on a contest's board (your first placement in it): Contest Participation goes up at once, once a
    /// contest, without waiting for the server's mission message or the next menu read.
    public void onContestEntry() {
        long contest = System.currentTimeMillis() / (60L * 60L * 1000L);
        if (contest == contestCounted) return;
        contestCounted = contest;
        updateQuest("Contest Participation");
    }

    /// Items in a menu arrive a few ticks after it opens, so scan every tick while it's open.
    public void tick() {
        Minecraft mc = Minecraft.getInstance();
        this.tickAutoRefresh(mc);
        if (!menuOpen || !(mc.gui.screen() instanceof AbstractContainerScreen<?> screen)) {
            return;
        }
        List<ItemStack> items = new ArrayList<>();
        for (Slot slot : screen.getMenu().slots) {
            if (!(slot.container instanceof Inventory)) items.add(slot.getItem());
        }
        this.readMenu(items);
    }

    /// Reads the Daily Missions item among a menu's items (the open main menu, or a /menu read
    /// in the background by {@link SilentMenuHandler}). The server's numbers replace ours.
    public void readMenu(List<ItemStack> items) {
        for (ItemStack stack : items) {
            if (stack == null || stack.getItem() != Items.END_CRYSTAL || !"Daily Missions".equals(stack.getHoverName().getString())) continue;
            ItemLore lore = stack.get(DataComponents.LORE);
            if (lore == null) continue;
            quests.clear();
            quests.addAll(parseQuests(lore.lines().stream().map(Component::getString).toList()));
            initialized = true;
            newDay = false;
            announced = null;
            // which missions and where, once each time they change (for "it isn't on my map")
            StringBuilder now = new StringBuilder();
            for (Quest q : quests) now.append(now.isEmpty() ? "" : ", ").append(q.section).append(" / ").append(q.goal);
            if (!now.toString().equals(logged)) {
                logged = now.toString();
                LoggerHandler.info("Daily missions read: " + logged + " -> on the map: " + unfinishedPlaces());
            }
            return;
        }
    }

    //region Background refresh
    /// After a catch the server needs a moment to count it.
    private static final long AFTER_CATCH_DELAY_MS = 1_500L;
    private boolean requestedOnJoin = false;

    private void tickAutoRefresh(Minecraft mc) {
        if (mc.player == null) {
            requestedOnJoin = false;
            return;
        }
        // Load them on joining, without having to open /menu first (for the travel map too, with the HUD off).
        if (!requestedOnJoin && dannypx.foe.config.Configs.hudConfig.dailyQuestAutoRefresh.get() && dannypx.foe.handler.fetch.TabOverlayHandler.instance().isInInstance()) {
            requestedOnJoin = true;
            SilentMenuHandler.instance().request(1_500L);
        }
        if (newDay && System.currentTimeMillis() - askedAgainAt > 60_000L) {
            askedAgainAt = System.currentTimeMillis();
            SilentMenuHandler.instance().requestSoon(0L);
        }
    }

    private static boolean autoRefreshOn() {
        return dannypx.foe.config.Configs.hudConfig.showDailyQuestPanel.get()
                && dannypx.foe.config.Configs.hudConfig.dailyQuestAutoRefresh.get();
    }

    /// Catches are counted on the panel straight away; the real numbers from /menu are only
    /// fetched now and then (when you've stopped fishing for a bit), never after every catch.
    private static void requestRefresh() {
        if (autoRefreshOn()) SilentMenuHandler.instance().request(AFTER_CATCH_DELAY_MS);
    }
    //endregion

    //region Per-catch progress
    /// What a catch was, for matching it against the mission goals.
    public record Catch(String fishName, String group, String rarity, String variant, String size, FoeLocations.Location here) {}

    private static final Map<String, String> RARITY_GLYPHS = Map.of(
            "common", "\uF033", "rare", "\uF034", "epic", "\uF035", "legendary", "\uF036", "mythical", "\uF037");
    private static final Map<String, String> VARIANT_GLYPHS = Map.of(
            "albino", "\uF041", "melanistic", "\uF042", "trophy", "\uF043", "fabled", "\uF044");
    private static final List<String> SIZES = List.of("baby", "juvenile", "adult", "large", "gigantic");

    /// A server badge glyph the mission matching knows (a rarity or a variant).
    static boolean isKnownBadge(char c) {
        String s = String.valueOf(c);
        return RARITY_GLYPHS.containsValue(s) || VARIANT_GLYPHS.containsValue(s);
    }
    /// Goals with these words are not "catch a fish" goals (they have their own triggers or none).
    private static final Pattern NOT_A_CATCH_GOAL = Pattern.compile(
            "\\b(quests?|contests?|shards?|sell|sold|earn|spend|pets?|baits?|lures?|crates?|levels?|money|coins?)\\b|\\$");
    private static final Pattern GENERIC_CATCH = Pattern.compile("\\b(anywhere|any|fish|fishes)\\b");

    /// Called for every fish you catch: every unfinished mission it counts for goes up by one,
    /// straight away, so the panel never waits for the main menu to be reopened.
    public void onFishCaught(FishTagObject fish) {
        // Exact numbers from the server shortly after; the guess below shows up instantly.
        requestRefresh();
        if (quests.isEmpty()) return;
        applyCatch(quests, catchOf(fish));
    }

    /// A caught fish as the mission matching sees it (also used by the Mini Event panel).
    static Catch catchOf(FishTagObject fish) {
        String rarity = fish.getRarity().toLowerCase(Locale.ROOT);
        if (rarity.equals("mythic")) rarity = "mythical";
        return new Catch(fish.getName().getString(), fish.getString("group"), rarity,
                fish.getVariant().toLowerCase(Locale.ROOT), fish.getFishSize().toLowerCase(Locale.ROOT),
                PetLocationHandler.currentLocation());
    }

    /// Called for every other item you catch; shards count for the shard missions.
    public void onItemCaught(TagObject item, int count) {
        if (quests.isEmpty() || !item.getType().toLowerCase(Locale.ROOT).contains("shard")) return;
        requestRefresh();
        FoeLocations.Location here = PetLocationHandler.currentLocation();
        for (Quest quest : quests) {
            if (quest.goal.toLowerCase(Locale.ROOT).contains("shard") && sectionAllows(quest.section, here)) count(quest, Math.max(1, count));
        }
    }

    /// Adds the catch to every quest it counts for. Package-private for tests.
    static void applyCatch(List<Quest> quests, Catch caught) {
        for (Quest quest : quests) if (countsCatch(quest.goal, quest.section, caught)) count(quest, 1);
    }

    /// Whether a mission goal (under its section header) counts this catch. Package-private for tests.
    static boolean countsCatch(String goal, String section, Catch c) {
        if (goal == null || goal.isBlank()) return false;
        String g = goal.toLowerCase(Locale.ROOT);
        if (NOT_A_CATCH_GOAL.matcher(g).find()) return false;

        // Location: a location section ("Danube River Missions") or a location named in the goal
        // only counts there.
        if (!sectionAllows(section, c.here())) return false;
        FoeLocations.Location goalLocation = locationNamedIn(g);
        if (goalLocation != null && goalLocation != c.here()) return false;

        // Rarity / variant / size named in the goal (as a server glyph or a word) must match.
        boolean constrained = goalLocation != null;
        for (Map.Entry<String, String> rarity : RARITY_GLYPHS.entrySet()) {
            boolean named = goal.contains(rarity.getValue()) || hasWord(g, rarity.getKey())
                    || (rarity.getKey().equals("mythical") && hasWord(g, "mythic"));
            if (named) {
                if (!rarity.getKey().equals(c.rarity())) return false;
                constrained = true;
            }
        }
        for (Map.Entry<String, String> variant : VARIANT_GLYPHS.entrySet()) {
            if (goal.contains(variant.getValue()) || hasWord(g, variant.getKey())) {
                if (!variant.getKey().equals(c.variant())) return false;
                constrained = true;
            }
        }
        for (String size : SIZES) {
            if (hasWord(g, size)) {
                if (!size.equals(c.size())) return false;
                constrained = true;
            }
        }

        // A specific fish or fish family ("Rainbow Trout", "Perches").
        String name = c.fishName() == null ? "" : c.fishName().toLowerCase(Locale.ROOT).trim();
        if (!name.isEmpty() && g.contains(name)) return true;
        String group = c.group() == null ? "" : c.group().toLowerCase(Locale.ROOT).trim();
        if (!group.isEmpty() && (hasWord(g, group) || hasWord(g, plural(group)))) return true;

        // Otherwise only generic goals ("Catch 50 Fish", "Anywhere") or ones that only set
        // conditions we checked above ("Catch 3 <mythical glyph>").
        return GENERIC_CATCH.matcher(g).find() || (constrained && !mentionsOtherWords(g));
    }

    private static boolean sectionAllows(String section, FoeLocations.Location here) {
        if (section == null || section.isBlank()) return true;
        FoeLocations.Location sectionLocation = locationNamedIn(section.toLowerCase(Locale.ROOT));
        return sectionLocation == null || sectionLocation == here;
    }

    /// Location names as players write them, matched as whole words.
    private static final Map<FoeLocations.Location, List<String>> LOCATION_WORDS = Map.ofEntries(
            Map.entry(FoeLocations.Location.CYPRESS_LAKE, List.of("cypress lake", "cypress")),
            Map.entry(FoeLocations.Location.KENAI_RIVER, List.of("kenai river", "kenai")),
            Map.entry(FoeLocations.Location.LAKE_BIWA, List.of("lake biwa", "biwa")),
            Map.entry(FoeLocations.Location.MURRAY_RIVER, List.of("murray river", "murray")),
            Map.entry(FoeLocations.Location.EVERGLADES, List.of("everglades")),
            Map.entry(FoeLocations.Location.KEY_WEST, List.of("key west")),
            Map.entry(FoeLocations.Location.TOLEDO_BEND, List.of("toledo bend", "toledo")),
            Map.entry(FoeLocations.Location.GREAT_LAKES, List.of("great lakes")),
            Map.entry(FoeLocations.Location.DANUBE_RIVER, List.of("danube river", "danube")),
            Map.entry(FoeLocations.Location.OIL_RIG, List.of("oil rig")),
            Map.entry(FoeLocations.Location.AMAZON_RIVER, List.of("amazon river", "amazon")),
            Map.entry(FoeLocations.Location.MEDITERRANEAN_SEA, List.of("mediterranean sea", "mediterranean", "med sea")),
            Map.entry(FoeLocations.Location.CAPE_COD, List.of("cape cod")),
            Map.entry(FoeLocations.Location.HAWAII, List.of("hawaii")),
            Map.entry(FoeLocations.Location.CAIRNS, List.of("cairns")),
            Map.entry(FoeLocations.Location.LOFOTEN_ISLANDS, List.of("lofoten islands", "lofoten")),
            Map.entry(FoeLocations.Location.NILE_RIVER, List.of("nile river", "nile")));

    static FoeLocations.Location locationNamedIn(String lower) {
        for (Map.Entry<FoeLocations.Location, List<String>> entry : LOCATION_WORDS.entrySet()) {
            for (String word : entry.getValue()) {
                if (hasWord(lower, word)) return entry.getKey();
            }
        }
        return null;
    }

    /// After removing numbers, glyphs, filler words and the place's whole name ("Lofoten Islands", so a goal that's
    /// only the place counts every catch there), is anything left (like a fish name we
    /// didn't match)? Then the goal is about something else.
    private static boolean mentionsOtherWords(String lower) {
        String rest = lower.replaceAll("[\\uE000-\\uF8FF]", " ")
                .replaceAll("\\b(catch|caught|reel|in|a|an|the|of|at|on|x|common|rare|epic|legendary|mythical|mythic|albino|melanistic|trophy|fabled|baby|juvenile|adult|large|gigantic)\\b", " ")
                .replaceAll("[^a-z]", " ").trim();
        for (List<String> words : LOCATION_WORDS.values()) {
            for (String word : words) rest = rest.replace(word, " ");
        }
        return !rest.isBlank();
    }

    private static boolean hasWord(String text, String word) {
        return Pattern.compile("(?<![a-z])" + Pattern.quote(word) + "(?![a-z])").matcher(text).find();
    }

    private static String plural(String word) {
        if (word.endsWith("s") || word.endsWith("x") || word.endsWith("ch") || word.endsWith("sh")) return word + "es";
        if (word.endsWith("y") && word.length() > 2 && "aeiou".indexOf(word.charAt(word.length() - 2)) < 0) {
            return word.substring(0, word.length() - 1) + "ies";
        }
        return word + "s";
    }
    //endregion

    private void updateQuest(String goal) {
        Quest match = null;
        for (Quest quest : quests) {
            if (quest.goal.equals(goal)) { match = quest; break; }
            if (match == null && quest.goal.contains(goal)) match = quest;
        }
        if (match == null) return;
        count(match, 1);
    }

    /// Unfinished missions in the Daily Missions tooltip, in order. Reads the two-line layout and
    /// falls back to the old one-line layout ({@code | Goal (progress/needed)}).
    static List<Quest> parseQuests(List<String> lore) {
        List<Quest> out = new ArrayList<>();
        String section = "";
        String goal = null;
        boolean goalDone = false;

        for (String raw : lore) {
            String line = raw.substring(raw.lastIndexOf(LORE_FRAME_END) + 1);

            Matcher name = MISSION_NAME_PATTERN.matcher(line);
            if (name.matches()) {
                goal = name.group("goal");
                goalDone = name.group("done") != null;
                continue;
            }

            Matcher progress = MISSION_PROGRESS_PATTERN.matcher(line);
            if (goal != null && progress.matches()) {
                Quest quest = new Quest(goal, parseCount(progress.group("progress")),
                        parseCount(progress.group("needed")), out.size() + 1, section);
                if (!goalDone && !quest.isDone() && !goal.isBlank()) out.add(quest);
                goal = null;
                continue;
            }

            Matcher header = MISSION_SECTION_PATTERN.matcher(line);
            if (header.matches() && !"Daily".equals(header.group("name"))) {
                section = line.strip();
                continue;
            }

            Optional<Quest> oldFormat = parseQuestLine(line, out.size() + 1);
            if (oldFormat.isPresent() && !oldFormat.get().isDone()) out.add(oldFormat.get());
        }
        return out;
    }

    private static int parseCount(String count) {
        return Integer.parseInt(count.replace(",", ""));
    }

    private static Optional<Quest> parseQuestLine(String line, int slot) {
        if (!line.contains("|") || !line.contains("(") || !line.contains(")")) return Optional.empty();
        Matcher matcher = DAILY_QUEST_PATTERN.matcher(line);
        if (!matcher.find()) return Optional.empty();
        return Optional.of(new Quest(matcher.group("goal").trim(),
                Integer.parseInt(matcher.group("progress")),
                Integer.parseInt(matcher.group("needed")), slot, ""));
    }

    /// The places with a daily mission still to do there (its section or its goal names the place); missions you can
    /// do anywhere aren't in it. For the travel map.
    public java.util.Set<FoeLocations.Location> unfinishedPlaces() {
        java.util.Set<FoeLocations.Location> out = java.util.EnumSet.noneOf(FoeLocations.Location.class);
        if (announced != null) out.add(announced);
        for (Quest q : new ArrayList<>(quests)) {
            if (q.isDone()) continue;
            FoeLocations.Location at = placeOf(q);
            if (at != null) out.add(at);
        }
        return out;
    }

    public static class Quest {
        public final String goal;
        public int progress;
        public final int needed;
        public final int slot;
        /** Header the mission sits under in the tooltip ("Base Missions"), empty when unknown. */
        public final String section;

        public Quest(String goal, int progress, int needed, int slot, String section) {
            this.goal = goal;
            this.progress = progress;
            this.needed = needed;
            this.slot = slot;
            this.section = section;
        }

        public boolean isDone() {
            return needed > 0 && progress >= needed;
        }
    }
}
