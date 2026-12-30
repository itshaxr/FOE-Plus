package dannypx.foe.handler.logic;

import dannypx.foe.handler.store.NotifySounds;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SoundInstance;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * The server's own sounds for a catch and for a bite (BITE!), so the ones you set in O → Settings → Sounds replace them
 * instead of playing over them.
 * <ul>
 * <li>Catch ("Fish caught (server's sound)"): the server pack's "success_sound". On plays it (or the sound you pick
 * instead), Off mutes it. Muted only while you fish.</li>
 * <li>Bite ("Fish bite (BITE!)"): while that's on, the server's own bite sound is stopped and yours plays alone.</li>
 * </ul>
 * In case the server changes its sounds, FOE+ also listens: a sound that plays with nearly every catch (or bite), and
 * isn't the bobber's cast or reel, is taken for that one.
 */
public final class CatchSound {
    private CatchSound() {}

    /// "Fish caught": the server's catch sound for Common to Legendary fish, or yours in its place (Mythical and the
    /// rest have their own).
    public static final String ID = "catch_common_rare_epic";
    public static final String BITE_ID = "fish_bite";

    /// Sounds that play anyway, or all around you: never taken for the catch or bite sound.
    static final String[] NOT_IT = {"entity.fishing_bobber.retrieve", "entity.fishing_bobber.throw", "block.", "ambient.", "weather.",
            "music", "entity.player.splash", "entity.generic.splash", "entity.generic.swim", "entity.player.swim", "item.armor", "ui.",
            "entity.item.pickup", "ambience"};
    /// For a catch the bobber's splash doesn't count either (it can splash any time); for a bite it may be the one.
    static final String[] NOT_CATCH = {"entity.fishing_bobber"};

    private record Heard(String id, long at, SoundInstance sound) {}

    private static final ArrayDeque<Heard> heard = new ArrayDeque<>();

    /// One sound to learn: the sounds heard round each of the last times it happened, and the one found.
    static final class Learner {
        final long before, after;
        final boolean catchSound;
        /// How many times it must have been heard with it (and 3 in 4 of the times) to be taken for it.
        int need = NEED;
        /// A shard's sound: what plays with every catch isn't it.
        boolean shard = false;
        final ArrayDeque<Set<String>> rounds = new ArrayDeque<>();
        final List<Long> pending = new ArrayList<>();
        String learned;
        /// Every sound that plays with nearly every one (a bite can bring the bobber's splash and a sound of the
        /// server's own together).
        Set<String> all = new HashSet<>();
        /// Sounds that repeat round a bite: never taken for it.
        final Set<String> noisy = new HashSet<>();

        Learner(long before, long after, boolean catchSound, String start) {
            this.before = before;
            this.after = after;
            this.catchSound = catchSound;
            this.learned = start;
        }

        void tick(long now) {
            for (var it = pending.iterator(); it.hasNext(); ) {
                long at = it.next();
                if (now < at + after) continue;
                it.remove();
                Map<String, Integer> times = new HashMap<>();
                for (Heard h : heard) if (h.at() >= at - before && h.at() <= at + after) times.merge(h.id(), 1, Integer::sum);
                // a sound heard again and again round one (the fish's splashes as it swims in, the reel's clicks while
                // you reel it in) is never the bite's or the catch's own sound, which plays once
                int often = catchSound ? 3 : 4;
                for (var e : times.entrySet()) if (e.getValue() >= often) noisy.add(e.getKey());
                Set<String> round = new HashSet<>(times.keySet());
                round.removeAll(noisy);
                if (shard) {
                    round.removeAll(CATCH.all);
                    if (CATCH.learned != null) round.remove(CATCH.learned);
                    // a sound that plays with ordinary catches too is never a shard's own
                    round.removeAll(commonWithCatches());
                }
                rounds.addLast(round);
                // in the log, so a bite sound FOE+ doesn't catch can be seen
                if (!catchSound) LoggerHandler.info("Bite sound: heard around this bite: " + new java.util.TreeSet<>(round)
                        + " (taken for the server's: " + new java.util.TreeSet<>(all) + ")");
                else if (this == CATCH) LoggerHandler.info("Catch sound: heard around this catch: " + new java.util.TreeSet<>(times.keySet()));
                while (rounds.size() > KEEP) rounds.pollFirst();
                String found = pick(rounds, catchSound, need);
                // the server pack's own catch sound, while it's still heard with the catches, stays the one
                boolean keepSuccess = this == CATCH && SUCCESS.equals(learned)
                        && rounds.stream().filter(r -> r.contains(SUCCESS)).count() * 2 >= rounds.size();
                if (found != null && !keepSuccess && !found.equals(learned)) {
                    learned = found;
                    LoggerHandler.info((shard ? "Shard" : "Catch") + " sound: the server's is " + found);
                }
                if (learned != null && noisy.contains(learned)) learned = this == CATCH ? SUCCESS : null;
                if (shard && learned != null && commonWithCatches().contains(learned)) {
                    LoggerHandler.info("Shard sound: " + learned + " plays with ordinary catches too, so it isn't the shard's");
                    learned = null;
                }
                Set<String> every = pickAll(rounds, catchSound);
                if (!catchSound) {
                    every.removeAll(noisy);
                    // one taken before (or saved) that turns out to repeat: dropped
                    if (all.removeAll(noisy)) {
                        saveBite(all);
                        LoggerHandler.info("Bite sound: no longer taken for the server's (it repeats): " + new java.util.TreeSet<>(noisy));
                    }
                }
                if (!every.isEmpty() && !every.equals(all)) {
                    // a sound once learned stays (one bite without it doesn't let it through again)
                    if (!catchSound) every.addAll(all);
                    if (!every.equals(all)) {
                        all = every;
                        if (!catchSound) {
                            saveBite(every);
                            LoggerHandler.info("Bite sound: the server's bite sound is " + new java.util.TreeSet<>(every));
                        }
                    }
                }
            }
        }
    }

    static final int KEEP = 8, NEED = 3;
    static final String SUCCESS = "minecraft:success_sound";
    static final Learner CATCH = new Learner(2500L, 1500L, true, SUCCESS);
    /// The server's sound for a climate shard (it comes with the shard's chat line).
    static final Learner SHARD = new Learner(2000L, 1500L, true, null);
    static {
        SHARD.shard = true;
        SHARD.need = 2;
    }
    public static final String SHARD_ID = "shard_caught";

    /// Package-private for tests: the sounds heard round at least 1 in 4 of your recent catches (once 4 have been
    /// heard): those play with ordinary fish, so none of them is a shard's own sound.
    static Set<String> commonWithCatches() {
        Set<String> out = new HashSet<>();
        if (CATCH.rounds.size() < 4) return out;
        Map<String, Integer> count = new HashMap<>();
        for (Set<String> r : CATCH.rounds) for (String id : r) count.merge(id, 1, Integer::sum);
        for (var e : count.entrySet()) if (e.getValue() * 4 >= CATCH.rounds.size()) out.add(e.getKey());
        return out;
    }
    /// The server's bite sound can come well before the BITE! title (the title comes a moment later), or a little after
    /// it (a far bobber's sound comes late).
    static final Learner BITE = new Learner(1500L, 1200L, false, null);

    private static long fishingUntil = 0L, biteAt = 0L;
    /// The bobber that has had its bite (its BITE! came): until it's reeled in, the reeling's own sounds play.
    private static int bitHook = -1;
    private static long loggedAt = 0L;
    /// True while FOE+ plays its own sound (not one to listen to).
    public static boolean own = false;

    /// The sound FOE+ takes for the server's catch sound, or null.
    public static String learned() {
        return CATCH.learned;
    }

    /// Where the bite sounds learned are kept, so yours replaces the server's from the first bite next time too.
    private static java.nio.file.Path biteFile() {
        return net.fabricmc.loader.api.FabricLoader.getInstance().getConfigDir().resolve(dannypx.foe.FishOnMCExtras.MOD_ID).resolve("bite_sound.txt");
    }

    static void saveBite(Set<String> ids) {
        try {
            java.nio.file.Files.createDirectories(biteFile().getParent());
            dannypx.foe.helper.WholeFile.write(biteFile(), String.join("\n", new java.util.TreeSet<>(ids)));
        } catch (Exception | LinkageError e) {
            // learned again next time
        }
    }

    private static boolean biteLoaded = false;

    private static void loadBite() {
        if (biteLoaded) return;
        biteLoaded = true;
        try {
            if (!java.nio.file.Files.exists(biteFile())) return;
            Set<String> ids = new HashSet<>();
            for (String l : java.nio.file.Files.readAllLines(biteFile())) if (!l.isBlank()) ids.add(l.trim());
            if (BITE.all.isEmpty()) BITE.all = ids;
        } catch (Exception | LinkageError e) {
            // learned again
        }
    }

    /// The sound FOE+ takes for the server's bite sound, or null (not heard enough bites yet).
    public static Set<String> learnedBite() {
        return BITE.all;
    }

    /// Package-private for tests: the sound among these rounds' sounds that plays in at least 3 of them and 3 in 4 of
    /// them, the most often; null when none does yet.
    static String pick(java.util.Collection<Set<String>> rounds, boolean catchSound) {
        return pick(rounds, catchSound, NEED);
    }

    static String pick(java.util.Collection<Set<String>> rounds, boolean catchSound, int need) {
        if (rounds.size() < need) return null;
        Map<String, Integer> count = new HashMap<>();
        for (Set<String> r : rounds) for (String id : r) if (!excluded(id, catchSound)) count.merge(id, 1, Integer::sum);
        String best = null;
        int bestN = 0;
        for (var e : count.entrySet()) {
            if (e.getValue() > bestN || (e.getValue() == bestN && best != null && e.getKey().compareTo(best) < 0)) {
                best = e.getKey();
                bestN = e.getValue();
            }
        }
        if (best == null || bestN < need || bestN * 4 < rounds.size() * 3) return null;
        return best;
    }

    /// Package-private for tests: every sound that passes {@link #pick}'s test.
    static Set<String> pickAll(java.util.Collection<Set<String>> rounds, boolean catchSound) {
        Set<String> out = new HashSet<>();
        // a bite's sound is learned from 2 bites (each one missed is your sound and the server's both playing)
        int need = catchSound ? NEED : 2;
        if (rounds.size() < need) return out;
        Map<String, Integer> count = new HashMap<>();
        for (Set<String> r : rounds) for (String id : r) if (!excluded(id, catchSound)) count.merge(id, 1, Integer::sum);
        for (var e : count.entrySet()) if (e.getValue() >= need && e.getValue() * 4 >= rounds.size() * 3) out.add(e.getKey());
        return out;
    }

    static String pick(java.util.Collection<Set<String>> rounds) {
        return pick(rounds, true);
    }

    /// What a server may play for a bite that the list above would otherwise pass over (a note block's ding, a splash).
    static final String[] BITE_MAY_BE = {"block.note_block", "entity.player.splash", "entity.generic.splash", "entity.experience_orb", "entity.player.levelup"};

    static boolean excluded(String id, boolean catchSound) {
        String path = id.contains(":") ? id.substring(id.indexOf(':') + 1) : id;
        if (!catchSound) for (String n : BITE_MAY_BE) if (path.startsWith(n)) return false;
        for (String n : NOT_IT) if (path.startsWith(n)) return true;
        if (catchSound) for (String n : NOT_CATCH) if (path.startsWith(n)) return true;
        return false;
    }

    /// The bite sound is replaced while "Fish bite (BITE!)" is on with a sound of yours, or silenced with None. On with
    /// "Server's own" (no sound of yours), or off, the server's own plays.
    private static boolean replacingBite() {
        try {
            NotifySounds.Setting s = NotifySounds.get(BITE_ID);
            return s.muted || (s.on && s.sound != null && !s.sound.isBlank());
        } catch (Throwable t) {
            return false;
        }
    }

    /// A sound is about to play: true to stop it.
    public static boolean onPlay(SoundInstance sound, String id) {
        if (NotifySounds.SERVER_BUBBLE.equals(id)) return true;   // never (the mixin stops it first; this is a second guard)
        if (own || id == null) return false;
        if (SnappedFish.mutes(id)) return true;                   // a fish of yours snapped: FOE+'s own sound for it plays
        loadBite();
        long now = System.currentTimeMillis();
        heard.addLast(new Heard(id, now, sound));
        while (!heard.isEmpty() && now - heard.peekFirst().at() > 6000L) heard.pollFirst();
        // the server's bubble: never heard (it went off for menu clicks and quest claims too). Where it's the sound
        // you've picked, or the server's own catch sound, FOE+ plays its own copy instead (NotifySounds.OWN_BUBBLE)
        if (id.equals(NotifySounds.SERVER_BUBBLE)) return true;
        // the server's bite sound: never heard while yours is on. It can come before the BITE! title, so it's stopped
        // whenever your line is out and waiting for a bite, and just after a BITE! (yours plays with the title)
        if (BITE.all.contains(id) && replacingBite()) {
            // just after BITE!, or with the bobber's bite flag up: it's the bite's
            if (now - biteAt <= BITE.after || hookBiting()) {
                if (now - loggedAt > 2000L) {
                    loggedAt = now;
                    LoggerHandler.info("Bite sound: the server's " + id + " muted (yours plays instead)");
                }
                return true;
            }
            // before any bite: the same note block also rings for a private message or a roll, so it's only held a
            // moment; when no bite comes it plays after all (a burst of the same sound, a roll, goes straight through)
            if (waitingForBite() && !burst(id, now)) {
                holding.add(new Held(sound, now, true));
                return true;
            }
        }
        if (!fishing(now)) return false;
        // the server's achievement sound ("challenge complete") after a catch: muted only while you've picked your
        // own sound (or None) for Fish caught. With "Server's own" it's the server's catch sound, so it plays (it was
        // always muted before, so "Server's own" played nothing)
        if (id.equals(CHALLENGE) && replacingCatch()) {
            if (now - loggedAt > 2000L) {
                loggedAt = now;
                LoggerHandler.info("Catch sound: the server's " + id + " muted");
            }
            return true;
        }
        // the server's shard sound: muted when you've picked your own (it plays with the shard's chat line) or turned
        // it off; your sound is never played from here, only from the shard's line, so it can't go off with other fish
        if (SHARD.learned != null && SHARD.learned.equals(id) && !commonWithCatches().contains(id)) {
            NotifySounds.Setting s = NotifySounds.get(SHARD_ID);
            return !s.on || s.muted || (s.sound != null && !s.sound.isBlank());
        }
        // the server's catch sound (its note block "pling", learned from your catches) and the little pop of the
        // fish landing in your inventory: while you've picked your own sound (or None) for Common, Rare and Epic fish,
        // both are muted for every catch, never held back or played again. Yours plays for Common, Rare and Epic
        // fish; other fish have their own sounds (Mythical, Gigantic...). The bite's pling is left to the bite.
        // (only the pling is the bite's too, so only it waits until the bite is past: a quick catch, or a recast
        // straight after one, let the achievement sound through)
        boolean biteToo = id.equals(PLING) || id.equals(CATCH.learned);
        if (replacingCatch() && isCatchSound(id) && (!biteToo || !waitingForBite() && now - biteAt > 1500L)) {
            // a catch just now: its sound
            if (now - caughtAt <= 1500L) {
                if (now - loggedAt > 2000L) {
                    loggedAt = now;
                    LoggerHandler.info("Catch sound: the server's " + id + " muted (Fish caught: yours)");
                }
                return true;
            }
            // not fishing (no line out lately) or in a menu (claiming a quest, the bubble of a menu click): no fish is
            // coming, so it plays now, as the server meant (held, it played a second and a half late)
            Minecraft mcNow = Minecraft.getInstance();
            if (!fishing(now) || mcNow.gui.screen() instanceof net.minecraft.client.gui.screens.inventory.AbstractContainerScreen<?>) return false;
            // else held a moment: a fish landing in the next second and a half makes it the catch's; none, and it
            // plays after all (a private message's ding, a roll, while you were reeling)
            if (!burst(id, now)) {
                holding.add(new Held(sound, now, false));
                return true;
            }
        }
        return false;
    }

    /// A server sound held back for a moment: `bite` the bite's kind (dropped if BITE! comes), else the catch's
    /// (dropped if a fish lands).
    private record Held(SoundInstance sound, long at, boolean bite) {}
    private static final List<Held> holding = new ArrayList<>();
    static final long HOLD_BITE_MS = 600L, HOLD_CATCH_MS = 1500L;

    /// The same sound three times or more in the last second: a roll or a tune, never one bite or catch.
    private static boolean burst(String id, long now) {
        int n = 0;
        for (Heard h : heard) if (h.id().equals(id) && now - h.at() <= 1000L) n++;
        return n >= 3;
    }

    /// Your bobber's bite flag (the server sets it the moment a fish bites).
    private static boolean hookBiting() {
        try {
            Minecraft mc = Minecraft.getInstance();
            var hook = mc.player == null ? null : mc.player.fishing;
            return hook != null && hook.getEntityData().get(dannypx.foe.mixin.accessor.FishingHookAccessor.foe$dataBiting());
        } catch (Throwable t) {
            return false;
        }
    }

    /// Held sounds whose moment has passed: the ones no bite or catch claimed play now.
    private static void releaseHolding(long now) {
        if (holding.isEmpty()) return;
        var sm = Minecraft.getInstance().getSoundManager();
        for (var it = holding.iterator(); it.hasNext(); ) {
            Held h = it.next();
            boolean claimed = h.bite() ? biteAt >= h.at() - 100L && biteAt - h.at() <= HOLD_BITE_MS
                    : caughtAt >= h.at() - 1500L && caughtAt - h.at() <= HOLD_CATCH_MS;
            if (claimed) { it.remove(); continue; }
            if (now - h.at() < (h.bite() ? HOLD_BITE_MS : HOLD_CATCH_MS)) continue;
            it.remove();
            own = true;
            try { sm.play(h.sound()); } catch (Throwable ignored) {} finally { own = false; }
        }
    }

    //region Fish caught (Common, Rare, Epic)
    private static final List<String> held = new ArrayList<>();

    /// The catch's own sound: the little pop of the fish landing in your inventory (the game's item pickup sound).
    /// Only that one: the other sounds round a catch (the server pack's, the XP's) play as they always have, never
    /// held back or played again.
    static final String PICKUP = "minecraft:entity.item.pickup";

    /// The server's catch sound as heard on FishOnMC (a note block pling when the catch finishes): muted from the
    /// first catch, before FOE+ has heard enough catches to learn it.
    static final String PLING = "minecraft:block.note_block.pling";
    /// The achievement sound the server plays faintly on some catches.
    static final String CHALLENGE = "minecraft:ui.toast.challenge_complete";

    /// Every sound the server plays when a catch finishes, as heard round each catch on FishOnMC: the pop
    /// ("bubble pop"), the achievement sound ("challenge complete"), the pling, and the fish landing in your
    /// inventory. All of them go while you've picked your own catch sound.
    static final java.util.Set<String> CATCH_SOUNDS = java.util.Set.of(PICKUP, PLING,
            "minecraft:block.bubble_column.bubble_pop", "minecraft:ui.toast.challenge_complete");

    static boolean isCatchSound(String id) {
        return CATCH_SOUNDS.contains(id) || id.equals(CATCH.learned);
    }
    private static long heldAt = 0L, caughtAt = 0L;
    private static boolean caughtCre = false;

    /// The server's catch sound is replaced only when you picked a sound of your own for it (while it's on), or
    /// None. "Server's own" (no sound picked, the default) or switched off: the server's own plays.
    static boolean replacingCatch() {
        try {
            NotifySounds.Setting s = NotifySounds.get(ID);
            return s.muted || (s.on && s.sound != null && !s.sound.isBlank());
        } catch (Throwable t) {
            return false;
        }
    }

    static boolean commonRareEpic(String rarity) {
        String r = rarity == null ? "" : rarity.toLowerCase(java.util.Locale.ROOT).trim();
        return r.equals("common") || r.equals("rare") || r.equals("epic") || r.equals("legendary");
    }

    /// A fish is in your inventory: for a Common, Rare or Epic one your sound (if you picked one); for any other the
    /// server's own catch sound, played as it was held back.
    public static void onCaughtFish(String rarity) {
        long now = System.currentTimeMillis();
        caughtAt = now;
        caughtCre = commonRareEpic(rarity);
        held.clear();
        NotifySounds.Setting s = NotifySounds.get(ID);
        if (!replacingCatch()) {
            // "Server's own": its bubble is always muted now, so FOE+'s copy of it plays for every catch, as the
            // server's did
            if (!s.muted) {
                NotifySounds.Setting bubble = new NotifySounds.Setting();
                bubble.sound = NotifySounds.SERVER_BUBBLE;
                bubble.on = true;
                bubble.volume = s.volume > 0 ? s.volume : 1f;
                bubble.pitch = 1f;
                NotifySounds.play(bubble, false);
            }
            return;
        }
        if (!caughtCre) return;
        if (s.on && !s.muted && s.sound != null && !s.sound.isBlank()) NotifySounds.play(s, false);
    }

    /// The server's catch sound that was held back, played now.
    private static void releaseHeld() {
        List<String> ids = new ArrayList<>(held);
        held.clear();
        for (String id : ids) {
            NotifySounds.Setting server = new NotifySounds.Setting();
            server.sound = id;
            server.on = true;
            // the pickup pop as the game plays it (quiet, high)
            server.volume = 0.2f;
            server.pitch = 1.6f;
            NotifySounds.play(server, false);
        }
    }
    //endregion

    private static long shardPlayedAt = 0L;

    /// A shard was caught (its chat line came): your shard sound plays now (once), and FOE+ listens for the server's.
    public static void onShard() {
        long now = System.currentTimeMillis();
        SHARD.pending.add(now);
        NotifySounds.Setting s = NotifySounds.get(SHARD_ID);
        if (s.on && s.sound != null && !s.sound.isBlank() && now - shardPlayedAt > 1500L) {
            shardPlayedAt = now;
            own = true;
            try { NotifySounds.play(s, false); } finally { own = false; }
        }
    }

    /// Your line is out and hasn't had its bite yet.
    private static boolean waitingForBite() {
        Minecraft mc = Minecraft.getInstance();
        return mc.player != null && mc.player.fishing != null && mc.player.fishing.getId() != bitHook;
    }

    private static boolean fishing(long now) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player != null && mc.player.fishing != null) fishingUntil = now + 3000L;
        return now <= fishingUntil;
    }

    /// A fish was caught (found in your inventory).
    public static void onCatch() {
        CATCH.pending.add(System.currentTimeMillis());
    }

    /// BITE! came up (call before FOE+'s own bite sound plays): the server's bite sound that has just started stops.
    public static void onBite() {
        loadBite();
        long now = System.currentTimeMillis();
        biteAt = now;
        Minecraft mc = Minecraft.getInstance();
        if (mc.player != null && mc.player.fishing != null) bitHook = mc.player.fishing.getId();
        BITE.pending.add(now);
        if (BITE.all.isEmpty() || !replacingBite()) return;
        var sm = Minecraft.getInstance().getSoundManager();
        for (Heard h : heard) if (now - h.at() <= BITE.before && BITE.all.contains(h.id()) && h.sound() != null) sm.stop(h.sound());
    }

    public static void tick() {
        long now = System.currentTimeMillis();
        // held back and no fish came (a shard, a junk item...): the server's sound plays after all
        if (!held.isEmpty() && now - heldAt > 2000L) releaseHeld();
        releaseHolding(now);
        fishing(now);
        CATCH.tick(now);
        BITE.tick(now);
        SHARD.tick(now);
    }
}
