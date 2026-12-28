package dannypx.foe.handler.logic;

import dannypx.foe.config.Configs;
import me.fzzyhmstrs.fzzy_config.validation.misc.ValidatedBoolean;
import me.fzzyhmstrs.fzzy_config.validation.number.ValidatedInt;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Auto-tipping, ported from FishOnAutotip by Kimberlyow (GPL-3.0).
 * Watches chat for reaction winners and chummer placements and runs /pay with the amount you set.
 * <ul>
 *   <li>/pay has a 3 second cooldown on FishOnMC, so tips that arrive together are queued and
 *       sent 3 seconds apart instead of being dropped.</li>
 *   <li>Never tips yourself, players on your ignore list, or past your session spending limit.</li>
 *   <li>FishOnMC's minimum /pay is $100.</li>
 * </ul>
 */
public class AutotipHandler {
    private static AutotipHandler INSTANCE = new AutotipHandler();

    // [A-Za-z0-9_]{2,16}: Minecraft usernames (legacy 2-letter names included).
    private static final Pattern REACTION = Pattern.compile("REACTIONS » ([A-Za-z0-9_]{2,16}) has typed");
    private static final Pattern CHUMMER = Pattern.compile("CHUMMER » ([A-Za-z0-9_]{2,16}) activated a (.) Chummer");
    private static final long PAY_COOLDOWN_MS = 3000L;
    private static final int MAX_QUEUE = 5;

    /// `tries`: how many times it's been tried again after "not online".
    public record Tip(String player, int amount, String reason, long time, int tries) {
        public Tip(String player, int amount, String reason, long time) { this(player, amount, reason, time, 0); }
    }

    private final ArrayDeque<Tip> queue = new ArrayDeque<>();
    private final List<Tip> log = new ArrayList<>();
    private long lastPayTime = 0L;
    private long sessionTotal = 0L;
    private int sessionCount = 0;

    //region Lifetime: every tip that went through, kept on your computer (config/fishonmcextras/autotip_lifetime.json)
    private static final class Lifetime { long total = 0L; int count = 0; }
    private static Lifetime lifetime;

    private static java.nio.file.Path lifetimeFile() {
        return net.fabricmc.loader.api.FabricLoader.getInstance().getConfigDir().resolve(dannypx.foe.FishOnMCExtras.MOD_ID).resolve("autotip_lifetime.json");
    }

    private static Lifetime lifetime() {
        if (lifetime != null) return lifetime;
        lifetime = new Lifetime();
        try {
            if (java.nio.file.Files.exists(lifetimeFile())) {
                Lifetime l = new com.google.gson.Gson().fromJson(java.nio.file.Files.readString(lifetimeFile()), Lifetime.class);
                if (l != null) lifetime = l;
            }
        } catch (Exception e) {
            LoggerHandler.error(e);
        }
        return lifetime;
    }

    private static void saveLifetime() {
        try {
            java.nio.file.Files.createDirectories(lifetimeFile().getParent());
            dannypx.foe.helper.WholeFile.write(lifetimeFile(), new com.google.gson.GsonBuilder().setPrettyPrinting().create().toJson(lifetime()));
        } catch (Exception e) {
            LoggerHandler.error(e);
        }
    }

    /// Everything you've tipped, and how many tips (since FOE+ started keeping count).
    public long getLifetimeTotal() { return lifetime().total; }
    public int getLifetimeCount() { return lifetime().count; }
    public int getSessionCount() { return sessionCount; }

    public void resetLifetime() {
        lifetime = new Lifetime();
        saveLifetime();
    }
    //endregion

    public static AutotipHandler instance() {
        if (INSTANCE == null) {
            INSTANCE = new AutotipHandler();
        }
        return INSTANCE;
    }

    public long getSessionTotal() {
        return sessionTotal;
    }

    /// Most recent tips first.
    public List<Tip> getLog() {
        List<Tip> copy = new ArrayList<>(log);
        Collections.reverse(copy);
        return copy;
    }

    public void onReceiveMessage(Component message) {
        if (!Configs.autotipConfig.enabled.get()) return;
        String text = message.getString();
        if (!text.contains("»")) return;

        var config = Configs.autotipConfig;
        if (text.startsWith("REACTIONS »")) {
            Matcher m = REACTION.matcher(text);
            if (m.find()) consider(m.group(1), config.tipReactions, config.reactionAmount, "reaction");
        } else if (text.startsWith("CHUMMER »")) {
            Matcher m = CHUMMER.matcher(text);
            if (!m.find()) return;
            switch (m.group(2)) {
                case "" -> consider(m.group(1), config.tipCommonChummer, config.commonChummerAmount, "common chummer");
                case "" -> consider(m.group(1), config.tipRareChummer, config.rareChummerAmount, "rare chummer");
                case "" -> consider(m.group(1), config.tipEpicChummer, config.epicChummerAmount, "epic chummer");
                case "" -> consider(m.group(1), config.tipLegendaryChummer, config.legendaryChummerAmount, "legendary chummer");
                case "" -> consider(m.group(1), config.tipMythicalChummer, config.mythicalChummerAmount, "mythical chummer");
                default -> { }
            }
        }
    }

    private void consider(String player, ValidatedBoolean enabled, ValidatedInt amount, String reason) {
        Minecraft mc = Minecraft.getInstance();
        if (!enabled.get() || amount.get() < 100 || mc.player == null) return;
        if (mc.player.getName().getString().equalsIgnoreCase(player)) return;
        if (isIgnored(player)) return;
        if (queue.size() >= MAX_QUEUE) return;
        queue.add(new Tip(player, amount.get(), reason, System.currentTimeMillis()));
    }

    private static boolean isIgnored(String player) {
        String list = Configs.autotipConfig.ignoredPlayers.get();
        if (list.isBlank()) return false;
        return Arrays.stream(list.split("[,\\s]+"))
                .anyMatch(name -> name.equalsIgnoreCase(player));
    }

    /// The tip just sent, waiting for the server's answer to its /pay, and until when.
    private Tip pending = null;
    private long pendingUntil = 0L;

    /// The server's answer to the tip just sent. "PAY » You sent $500 to Steve!": it went through, and FOE+'s
    /// [FOE+] AUTO TIP line says so in its place (the server's is hidden). "PAY » Steve is not online.": it didn't,
    /// so it isn't counted towards the session limit and FOE+ says it couldn't tip them (the server's line stays).
    public boolean hidePayLine(String text) {
        if (pending == null) return false;
        if (System.currentTimeMillis() > pendingUntil) { pending = null; return false; }
        String t = text.trim();
        if (!t.startsWith("PAY")) return false;
        String lower = t.toLowerCase(Locale.ROOT);
        if (!lower.contains(pending.player().toLowerCase(Locale.ROOT))) return false;
        Tip tip = pending;
        if (t.contains("You sent")) {
            pending = null;
            lifetime().total += tip.amount();
            lifetime().count++;
            saveLifetime();
            if (!Configs.autotipConfig.announceTips.get()) return false;
            // [FOE+] AUTO TIP Tipped Steve $500 · reaction
            dannypx.foe.helper.FoeChat.send(dannypx.foe.helper.FoeChat.line("AUTO TIP", dannypx.foe.helper.FoeChat.GOLD)
                    .append(dannypx.foe.helper.FoeChat.text("Tipped "))
                    .append(dannypx.foe.helper.FoeChat.white(tip.player()))
                    .append(Component.literal(" $" + String.format(Locale.ROOT, "%,d", (long) tip.amount())).withStyle(ChatFormatting.GREEN))
                    .append(dannypx.foe.helper.FoeChat.sep())
                    .append(reasonComponent(tip.reason())));
            return true;
        }
        if (lower.contains("not online") || lower.contains("not found") || lower.contains("never played")) {
            pending = null;
            sessionTotal -= tip.amount();
            sessionCount = Math.max(0, sessionCount - 1);
            log.remove(tip);
            boolean again = lower.contains("not online") && tip.tries() < RETRIES.length;
            // The server sometimes answers the first /pay in a while with "not online" for someone who is (3% of
            // reaction tips, always the first after 5+ minutes without one); the same /pay a moment later goes
            // through. So the first time it's tried again quietly in 3 s, the server's line hidden too.
            boolean quiet = again && tip.tries() == 0;
            if (again) {
                if (retrying.size() >= 20) retrying.clear();
                retrying.add(new Retry(new Tip(tip.player(), tip.amount(), tip.reason(), tip.time(), tip.tries() + 1),
                        System.currentTimeMillis() + RETRIES[tip.tries()]));
            }
            if (quiet) return true;
            if (Configs.autotipConfig.announceTips.get()) {
                dannypx.foe.helper.FoeChat.send(dannypx.foe.helper.FoeChat.line("AUTO TIP", dannypx.foe.helper.FoeChat.GOLD)
                        .append(dannypx.foe.helper.FoeChat.text("Couldn't tip "))
                        .append(dannypx.foe.helper.FoeChat.white(tip.player()))
                        .append(dannypx.foe.helper.FoeChat.sep())
                        .append(dannypx.foe.helper.FoeChat.text("the server says they're not online"))
                        .append(dannypx.foe.helper.FoeChat.sep())
                        .append(dannypx.foe.helper.FoeChat.text(again ? "trying again in " + RETRIES[tip.tries()] / 1000L + "s" : "gave up")));
            }
        }
        return false;
    }

    /// Tries again after "not online": quietly in 3 s, then 20 s, then 2 minutes.
    static final long[] RETRIES = {3_000L, 20_000L, 120_000L};
    private record Retry(Tip tip, long at) { }
    private final java.util.List<Retry> retrying = new java.util.ArrayList<>();

    /// Tips to try again whose time has come go back in the queue.
    private void checkRetries(long now) {
        if (retrying.isEmpty()) return;
        for (var it = retrying.iterator(); it.hasNext(); ) {
            Retry r = it.next();
            if (now >= r.at()) { queue.add(r.tip()); it.remove(); }
        }
    }

    /// The name to /pay: the player's own name from the player list (in its own case), or the name as it was in chat
    /// when they aren't in the list.
    static String payName(String shown) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.getConnection() == null) return shown;
        var online = mc.getConnection().getOnlinePlayers();
        // the same name only (the server has no nicknames): never a different player whose name looks like it
        for (var info : online) if (info.getProfile().name().equalsIgnoreCase(shown)) return info.getProfile().name();
        return shown;
    }

    /// Sends queued tips, one per /pay cooldown.
    public void tick() {
        long now = System.currentTimeMillis();
        if (!Configs.autotipConfig.enabled.get()) {
            queue.clear();
            retrying.clear();
            return;
        }
        checkRetries(now);
        if (queue.isEmpty()) return;
        if (now - lastPayTime < PAY_COOLDOWN_MS) return;

        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.getConnection() == null) {
            queue.clear();
            return;
        }

        Tip tip = queue.poll();
        int limit = Configs.autotipConfig.sessionLimit.get();
        if (limit > 0 && sessionTotal + tip.amount() > limit) {
            if (Configs.autotipConfig.announceTips.get()) {
                dannypx.foe.helper.FoeChat.send(dannypx.foe.helper.FoeChat.line("AUTO TIP", dannypx.foe.helper.FoeChat.GOLD)
                        .append(dannypx.foe.helper.FoeChat.text("Session limit reached"))
                        .append(dannypx.foe.helper.FoeChat.sep())
                        .append(dannypx.foe.helper.FoeChat.text("skipped "))
                        .append(dannypx.foe.helper.FoeChat.white(tip.player())));
            }
            return;
        }

        tip = new Tip(payName(tip.player()), tip.amount(), tip.reason(), tip.time(), tip.tries());
        lastPayTime = now;
        sessionTotal += tip.amount();
        sessionCount++;
        log.add(tip);
        if (log.size() > 20) log.removeFirst();
        mc.getConnection().sendCommand("pay " + tip.player() + " " + tip.amount());
        dannypx.foe.handler.store.NotifySounds.play("auto_tip");
        // FOE+ says it was tipped once the server says it went through (hidePayLine)
        pending = tip;
        pendingUntil = now + 15_000L;
    }

    /// "common chummer" -> <common badge> chummer (the server's rarity badge, as in chat and on
    /// items); anything else (e.g. "reaction") as plain text.
    private static final java.util.Map<String, String> RARITY_BADGES = java.util.Map.of(
            "common", "\uF033", "rare", "\uF034", "epic", "\uF035", "legendary", "\uF036", "mythical", "\uF037");

    public static Component reasonComponent(String reason) {
        String lower = reason.toLowerCase(Locale.ROOT);
        if (lower.endsWith(" chummer")) {
            String badge = RARITY_BADGES.get(lower.substring(0, lower.length() - " chummer".length()).trim());
            if (badge != null) {
                return Component.empty()
                        .append(Component.literal(badge).withStyle(ChatFormatting.WHITE))
                        .append(dannypx.foe.helper.FoeChat.text(" chummer"));
            }
        }
        return dannypx.foe.helper.FoeChat.text(lower);
    }
}
