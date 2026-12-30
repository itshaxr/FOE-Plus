package dannypx.foe.handler.logic;

import net.minecraft.ChatFormatting;

import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Where a new pet came from. The server says "PET DROP! You pulled a COMMON Lynx Pet" when you fish one up; a pet
 * from a contest, an event or your daily missions comes with the server's own words about that contest or event instead. Only a pet
 * fished up (with its "PET DROP!") counts in your stats, all time and this session, and its dry streaks; a reward pet gets its own
 * popup and isn't counted, and a pet with neither (where it came from isn't known) isn't counted or told.
 */
public final class PetSourceHandler {
    private static final PetSourceHandler INSTANCE = new PetSourceHandler();
    public static PetSourceHandler instance() { return INSTANCE; }

    public enum Source { FISHED, CONTEST, EVENT, QUEST, DAILY, UNKNOWN }

    /// "PET DROP! You pulled a ...": a pet fished up. Only yours counts: the server also tells everyone when someone
    /// else pulls a big one ("PET DROP! Name caught a MYTHICAL ..."), and that line is never hidden or counted.
    static final Pattern PET_DROP = Pattern.compile("^\\s*PET DROP!\\s*([A-Za-z0-9_]+)\\b", Pattern.CASE_INSENSITIVE);

    /// Whether a "PET DROP!" line is your own: "You pulled a ..." or, for the big ones the server tells everyone
    /// about, your name ("PET DROP! phckd caught a MYTHICAL Eagle Pet"). Package-private for tests.
    static boolean ownDrop(String text, String you) {
        java.util.regex.Matcher m = PET_DROP.matcher(text);
        if (!m.find()) return false;
        String who = m.group(1);
        return who.equalsIgnoreCase("you") || (you != null && !you.isEmpty() && who.equalsIgnoreCase(you));
    }

    private static String myName() {
        try {
            var p = net.minecraft.client.Minecraft.getInstance().player;
            return p == null ? null : p.getGameProfile().name();
        } catch (RuntimeException | NoClassDefFoundError e) {
            return null;                                    // (the tests run without the game)
        }
    }
    /// A contest's results or prizes ("CONTEST » You placed #2", "Contest rewards", "won the contest").
    /// (the server's own: "FISHING CONTEST PLACEMENT", then "Rewards:" and the prizes, a pet among them)
    static final Pattern CONTEST = Pattern.compile("\\bcontest\\b.*\\b(reward|rewards|prize|prizes|won|winner|winners|placed|place|placement|results?|#\\d)\\b"
            + "|\\b(reward|rewards|prize|won|placed)\\b.*\\bcontest\\b", Pattern.CASE_INSENSITIVE);
    /// An event's reward ("COMMUNITY EVENT » Reward", "MINI EVENT » MISSION COMPLETE", "event milestone reached").
    static final Pattern EVENT = Pattern.compile("\\bevent\\b.*\\b(reward|rewards|prize|milestone|claimed|complete|completed|unlocked|received)\\b"
            + "|\\b(reward|rewards|prize|milestone|claimed)\\b.*\\bevent\\b", Pattern.CASE_INSENSITIVE);

    /// Daily missions or quests done ("DAILY MISSIONS » You have completed all base daily missions!", "Quest complete").
    static final Pattern QUEST = Pattern.compile("\\b(missions?|quests?)\\b.*\\b(complete|completed|reward|rewards|claimed|finished)\\b"
            + "|\\b(complete|completed|reward|rewards|claimed|finished)\\b.*\\b(missions?|quests?)\\b", Pattern.CASE_INSENSITIVE);

    /// "AUCTION HOUSE » Purchased 1x Shark Pet from Name for $4K": a pet you bought, never a reward or a catch.
    static final Pattern PURCHASED = Pattern.compile("auction\\s*house\\b.*?\\bpurchased\\s+[\\d,]+\\s*x\\s+(.+?)\\s+from\\s",
            Pattern.CASE_INSENSITIVE);
    /// A bought pet turning up this long after its purchase line (or its line this long after it) is that purchase.
    static final long BOUGHT_MS = 60_000L;
    /// Pets bought lately: name (lower case) → when.
    private final java.util.List<java.util.Map.Entry<String, Long>> bought = new java.util.ArrayList<>();

    /// A "PET DROP!" this close before a new pet: it was fished.
    static final long DROP_MS = 15_000L;
    /// A contest or event reward line this close before a new pet (with no "PET DROP!"): it was that reward.
    static final long REWARD_MS = 60_000L;

    private long dropAt = -1, contestAt = -1, eventAt = -1, questAt = -1, dailyAt = -1;
    /// The last "PETS » ..." line (a pet equipped, unequipped or merged) or pet menu seen open: a pet turning up
    /// around then was moved or merged by you, never a reward.
    private long petsLineAt = -1, petMenuAt = -1;
    /// "Equipped your Koala Pet", "Pet unequipped!", "You cannot move your active pet...", a merge or a skin.
    /// A reward's list naming a pet it gave: " +  Koala Pet" (quests, missions, events) or " Wolf Pet" (a contest's
    /// "Rewards:"). A reward pet is only told if its reward named it: a pet you bought or moved at the same moment
    /// never had a line.
    static final Pattern LISTED = Pattern.compile("^(?:\\+\\s+)?(?:\\d+x\\s+)?([A-Za-z][A-Za-z' -]*?)\\s+Pet$");
    /// Pets named by rewards lately: species (lower case), when, and the reward it was listed under.
    private record Listed(String species, long at, Source source) { }
    private final java.util.List<Listed> listed = new java.util.ArrayList<>();
    /// The last reward heading seen (in the order the lines came: several can come in the same moment, like daily
    /// missions then a mini event mission), and when.
    private Source lastHeading = Source.UNKNOWN;
    private long lastHeadingAt = -1;

    /// The reward that named this pet in the last minute (each named pet is claimed once), or null if none did.
    public Source claimListed(String petName) {
        return claimListedSource(petName, System.currentTimeMillis());
    }

    /// Package-private for tests.
    boolean claimListedAt(String petName, long now) {
        return claimListedSource(petName, now) != null;
    }

    /// Package-private for tests.
    Source claimListedSource(String petName, long now) {
        String name = ChatFormatting.stripFormatting(petName == null ? "" : petName);
        if (name == null) return null;
        name = name.replaceAll("[\\uE000-\\uF8FF]", " ").trim().toLowerCase(Locale.ROOT);
        if (name.endsWith(" pet")) name = name.substring(0, name.length() - 4).trim();
        if (name.isEmpty()) return null;
        listed.removeIf(e -> Math.abs(now - e.at()) > BOUGHT_MS);
        for (var it = listed.iterator(); it.hasNext(); ) {
            Listed l = it.next();
            // the same species ("Koala"; a word in front, like a rarity, is fine): "Rabbit" isn't "Marsh Rabbit"
            if (name.equals(l.species()) || name.endsWith(" " + l.species())) { it.remove(); return l.source(); }
        }
        return null;
    }

    static final Pattern MOVED = Pattern.compile("\\b(equip|equipped|unequipped|move|moved|merg\\w*|skin\\w*)\\b", Pattern.CASE_INSENSITIVE);
    static final long YOURS_MS = 10_000L;

    /// The server's "PET DROP!" line can be hidden: FOE+ shows its own PET PULLED! line for the pet.
    public static boolean hideDropLine(String raw) {
        String text = ChatFormatting.stripFormatting(raw == null ? "" : raw);
        if (text == null) return false;
        text = text.replaceAll("[\\uE000-\\uF8FF]", " ").trim();
        var c = dannypx.foe.config.Configs.hudConfig;
        // only the "You pulled" line: the server's announcement to everyone with your name in it (a mythical pet)
        // stays, with FOE+'s own line after it
        return ownDrop(text, null) && !text.contains(": ") && c.showPetCatchChat.get() && c.hideServerPullLines.get();
    }

    /// Every game message (never hides any).
    public boolean onGameMessage(String raw) {
        note(raw, System.currentTimeMillis());
        return true;
    }

    /// Package-private for tests.
    void note(String raw, long now) {
        String text = ChatFormatting.stripFormatting(raw == null ? "" : raw);
        if (text == null || text.isBlank()) return;
        text = text.replaceAll("[\\uE000-\\uF8FF]", " ").trim();
        // a reward naming a pet it gave (one per line of the list)
        for (String line : text.split("\\n")) {
            java.util.regex.Matcher l = LISTED.matcher(line.trim());
            if (l.matches() && !line.contains("»")) {
                listed.removeIf(e -> now - e.at() > BOUGHT_MS);
                // under the reward heading just before it (UNKNOWN: none lately; then the pet's own source is used)
                Source under = lastHeadingAt >= 0 && now - lastHeadingAt <= REWARD_MS ? lastHeading : Source.UNKNOWN;
                if (listed.size() < 20) listed.add(new Listed(l.group(1).trim().toLowerCase(Locale.ROOT), now, under));
            }
        }
        if (ownDrop(text, myName())) { dropAt = now; lookSoon(); return; }
        if (text.startsWith("PETS »") || text.startsWith("PETS >>")) {
            // only a pet you equipped, unequipped, moved, merged or reskinned: "Your Koala Pet is now level 46 → 47"
            // (a reward's lxp levelling your pet, right as the reward's pet comes in) is nothing you did with a pet
            if (MOVED.matcher(text).find()) petsLineAt = now;
            return;
        }
        java.util.regex.Matcher buy = PURCHASED.matcher(text);
        if (buy.find()) {
            String name = buy.group(1).trim().toLowerCase(Locale.ROOT);
            if (name.endsWith(" pet")) {
                bought.removeIf(e -> now - e.getValue() > BOUGHT_MS);
                bought.add(java.util.Map.entry(name, now));
            }
            return;
        }
        if (PET_DROP.matcher(text).find()) return;          // someone else's pet
        // a player's chat ("[Rank] Name: I won a contest...") never counts as the server's words; the server's own
        // contest and event lines have no "Name: " in them
        if (text.contains(": ")) return;
        // nor does their chat with a "»" ("! [302] Name » got my contest rewards", "[CREW CHAT] Name » quest completed"):
        // that used to make the next pet you moved or merged a contest or quest pet
        if (saidByPlayer(text)) return;
        String lower = text.toLowerCase(Locale.ROOT);
        if (CONTEST.matcher(lower).find()) { contestAt = now; lastHeading = Source.CONTEST; lastHeadingAt = now; lookSoon(); }
        else if (EVENT.matcher(lower).find()) { eventAt = now; lastHeading = Source.EVENT; lastHeadingAt = now; lookSoon(); }
        else if (QUEST.matcher(lower).find()) {
            // "DAILY MISSIONS » You have completed all base daily missions!": a daily missions pet, not a quest's
            if (lower.contains("daily")) dailyAt = now; else questAt = now;
            lastHeading = lower.contains("daily") ? Source.DAILY : Source.QUEST;
            lastHeadingAt = now;
            lookSoon();
        }
    }

    static boolean saidByPlayer(String text) {
        try {
            return dannypx.foe.handler.store.LogBackfill.playerSaid(text);
        } catch (RuntimeException | NoClassDefFoundError e) {
            return text.startsWith("!") || text.startsWith("[");
        }
    }

    /// After a line saying you got a pet: look for it in your inventory straight away, and again half a second and
    /// two seconds on (in case it comes in after the line).
    private static void lookSoon() {
        try {
            // at once (the pet is usually in already), then again in case it comes in a moment later
            CodeExecuterHandler.runLater(1, () -> CatchingHandler.instance().lookForNewPets());
            CodeExecuterHandler.runLater(10, () -> CatchingHandler.instance().lookForNewPets());
            CodeExecuterHandler.runLater(40, () -> CatchingHandler.instance().lookForNewPets());
        } catch (RuntimeException | NoClassDefFoundError ignored) {
            // (the tests run without the game)
        }
    }

    /// Where a pet that just turned up came from.
    public Source sourceOfNewPet() {
        return sourceAt(System.currentTimeMillis());
    }

    /// Package-private for tests: the server's "PET DROP!" wins; then the latest contest, event or quest reward
    /// line, if recent; else where it came from isn't known, and it's never counted as fished.
    Source sourceAt(long now) {
        if (dropAt >= 0 && now - dropAt <= DROP_MS) return Source.FISHED;
        // the most recent reward line wins
        Source best = Source.UNKNOWN;
        long bestAt = -1;
        long[] at = {contestAt, eventAt, questAt, dailyAt};
        Source[] kind = {Source.CONTEST, Source.EVENT, Source.QUEST, Source.DAILY};
        for (int i = 0; i < at.length; i++) {
            if (at[i] >= 0 && now - at[i] <= REWARD_MS && at[i] >= bestAt) { best = kind[i]; bestAt = at[i]; }
        }
        return best;
    }

    /// Whether a pet turning up now was one you moved, equipped, unequipped or merged (a "PETS »" line, or a pet
    /// menu open, within ten seconds either side): never a reward.
    public boolean petYouMoved() {
        notePetMenu();
        return petYouMovedAt(System.currentTimeMillis());
    }

    /// Package-private for tests.
    boolean petYouMovedAt(long now) {
        return (petsLineAt >= 0 && Math.abs(now - petsLineAt) <= YOURS_MS) || (petMenuAt >= 0 && Math.abs(now - petMenuAt) <= YOURS_MS);
    }

    /// A pet menu (pets, merging, the pet shop, the auction house...) open right now.
    public void notePetMenu() {
        try {
            var screen = net.minecraft.client.Minecraft.getInstance().gui.screen();
            if (screen instanceof net.minecraft.client.gui.screens.inventory.AbstractContainerScreen<?>) {
                String title = ChatFormatting.stripFormatting(screen.getTitle().getString());
                if (title != null && (title.toLowerCase(Locale.ROOT).contains("pet") || title.toLowerCase(Locale.ROOT).contains("auction")
                        // the auction house: a pet that turns up while it's open is one you bought or are looking at, never a reward
                        || title.contains(dannypx.foe.handler.fetch.GenericContainerScreenHandler.AUCTION_HOUSE_SCREEN_CONTAINER)))
                    petMenuAt = System.currentTimeMillis();
            }
        } catch (RuntimeException | NoClassDefFoundError ignored) {
        }
    }

    /// Package-private for tests.
    void petsLine(long at) { petsLineAt = at; }

    /// A contest or event reward line came in recently (so a pet turning up now, outside a catch, is a reward).
    public boolean rewardRecently() {
        Source s = sourceOfNewPet();
        return s != Source.FISHED && s != Source.UNKNOWN;
    }

    /// Whether a pet that just turned up is one you bought on the auction house (its purchase line came within a
    /// minute); a match is used up, so a second pet of the same name needs its own purchase line.
    public boolean wasBought(String petName) {
        return boughtAt(petName, System.currentTimeMillis());
    }

    /// Package-private for tests.
    boolean boughtAt(String petName, long now) {
        String name = ChatFormatting.stripFormatting(petName == null ? "" : petName);
        if (name == null) return false;
        name = name.replaceAll("[\\uE000-\\uF8FF]", " ").trim().toLowerCase(Locale.ROOT);
        if (name.isEmpty()) return false;
        bought.removeIf(e -> Math.abs(now - e.getValue()) > BOUGHT_MS);
        for (var it = bought.iterator(); it.hasNext(); ) {
            String b = it.next().getKey();
            if (name.contains(b) || b.contains(name)) { it.remove(); return true; }
        }
        return false;
    }

    /// The pet's been dealt with: the next one needs its own "PET DROP!" or reward line.
    public void used(Source s) {
        if (s == Source.FISHED) dropAt = -1;
    }
}
