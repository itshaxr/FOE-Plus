package dannypx.foe.screens.element.hud;

import dannypx.foe.config.Configs;
import dannypx.foe.handler.logic.FishSessionHandler;
import dannypx.foe.handler.store.ConstantDataHandler;
import dannypx.foe.handler.store.StatsDataHandler;
import dannypx.foe.item.TagObject;
import dannypx.foe.item.FishTagObject;
import java.util.Map;
import dannypx.foe.type.Alignment;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;

/// All-time fishing stats in FOE's panel style: fish caught, fish/hour, fish time, quests, pets,
/// shards, then counts per rarity and variant with their share and dry streak. Layout ported from
/// FOECollab's FishTrackerHudHandler (AGPL-3.0); the numbers come from FOE-R's stats tracker.
public class StatsPanelElement extends PanelElement {
    @Override public boolean usesBadges() { return true; }

    static final List<String> RARITIES = List.of("common", "rare", "epic", "legendary", "mythical");
    /// The GIGANTIC badge: a glyph image in this mod's tag font, drawn like the server's rarity
    /// badges (the text shadow gives it the same dark drop shadow).
    public static final Component GIGANTIC_BADGE = Component.literal("\uE910").withStyle(style -> style
            .withColor(ChatFormatting.WHITE)
            .withFont(new net.minecraft.network.chat.FontDescription.Resource(
                    net.minecraft.resources.Identifier.fromNamespaceAndPath(dannypx.foe.FishOnMCExtras.MOD_ID, "tags"))));
    private Component giganticLine = null;

    static final List<String> VARIANTS = List.of("albino", "melanistic", "trophy", "fabled", "candycane");

    /// FOE+'s own little icons (font fishonmcextras:stat_icons), white so the line's colour tints them.
    private static final net.minecraft.network.chat.FontDescription ICON_FONT = new net.minecraft.network.chat.FontDescription.Resource(
            net.minecraft.resources.Identifier.fromNamespaceAndPath(dannypx.foe.FishOnMCExtras.MOD_ID, "stat_icons"));
    static final String ROD = "\uE010", PAW = "\uE011", SHARD = "\uE012", CAPSULE = "\uE013", BOLT = "\uE014";
    static final int CAUGHT_COLOR = 0x00AA00, PET_COLOR = 0xFF55FF, SHARD_COLOR = 0xFFAA00, CAPSULE_COLOR = 0xFF5555, BOTTLE_COLOR = 0xFFFF55;

    public StatsPanelElement() {
        this(false);
    }

    public StatsPanelElement(boolean isCopy) {
        super(dannypx.foe.helper.HudFine.get(Configs.hudConfig.statsPanelXPosition),
                dannypx.foe.helper.HudFine.get(Configs.hudConfig.statsPanelYPosition),
                Configs.hudConfig.statsPanelAlignment.get(),
                Component.literal("All-Time Stats Panel"),
                isCopy);
    }

    @Override protected boolean enabled() { return Configs.hudConfig.showStatsPanel.get(); }
    @Override protected float configX() { return dannypx.foe.helper.HudFine.get(Configs.hudConfig.statsPanelXPosition); }
    @Override protected float configY() { return dannypx.foe.helper.HudFine.get(Configs.hudConfig.statsPanelYPosition); }
    @Override protected Alignment configAlignment() { return Configs.hudConfig.statsPanelAlignment.get(); }
    @Override protected float scale() { return Configs.hudConfig.statsPanelScale.get(); }
    @Override protected int opacityPercent() { return Configs.hudConfig.statsPanelOpacity.get(); }
    @Override protected dannypx.foe.type.TextAlign textAlign() { return Configs.hudConfig.statsPanelTextAlign.get(); }

    @Override
    protected Component title() {
        return Component.literal("ᴀʟʟ-ᴛɪᴍᴇ ѕᴛᴀᴛѕ").withStyle(ChatFormatting.BOLD);
    }

    @Override
    protected List<Component> lines() {
        StatsDataHandler.StatsDataModel stats = StatsDataHandler.instance().getStatsData();
        FishSessionHandler session = FishSessionHandler.instance();
        List<Component> lines = new ArrayList<>();
        int fishTotal = stats.fishTotal;

        StatsDataHandler handler = StatsDataHandler.instance();
        int capsules = handler.rareCatchAmount(dannypx.foe.handler.logic.RareCatchHandler.INFUSION_CAPSULE);
        int bottles = handler.rareCatchAmount(dannypx.foe.handler.logic.RareCatchHandler.LIGHTNING_BOTTLE);

        // Caught, with the share of your catches that were fish (pets, capsules and bottles
        // are the other things you pull).
        // the catch rate the server shows (the same as the top bar's); FOE+'s own share of fish
        // among everything you pulled only when the server's isn't there
        String serverRate = dannypx.foe.handler.fetch.ScoreboardHandler.instance().getCatchRate().getString().trim();
        String rate = serverRate.matches("[0-9.]+%") ? serverRate : fishShare(fishTotal, stats.petTotal + capsules + bottles);
        lines.add(join(named("Caught", CAUGHT_COLOR, ROD), white(String.valueOf(fishTotal) + " "),
                Configs.hudConfig.statsPanelShowCatchRate.get() ? Component.literal(rate).withStyle(ChatFormatting.GREEN) : Component.empty()));
        lines.add(join(plain("Fish/Hour "), white(String.format("%.1f", session.getFishPerHour()))));
        lines.add(join(plain("Fish Time "), white(formatTime(session.getFishTimeMs()))));
        lines.add(join(plain("Quests "), white(String.valueOf(stats.questsCompleted))));
        lines.add(Component.empty());

        lines.add(namedLine("Pets", PET_COLOR, PAW, handler.petsShown(), handler.petDryStreak()));
        // each pet rarity under it, with its dry streak (fish since your last of it): off unless switched on
        if (Configs.hudConfig.statsPanelShowPetRarities.get()) {
            Map<String, StatsDataHandler.Stat<Integer, Integer>> pets = stats.petData.getOrDefault(TagObject.RARITY, Map.of());
            boolean rewards = Configs.hudConfig.statsCountRewardPets.get();
            int petsTotal = handler.petsShown();
            for (String rarity : RARITIES) {
                StatsDataHandler.Stat<Integer, Integer> stat = pets.get(rarity);
                int amount = (stat == null || stat.amount() == null ? 0 : stat.amount()) + (rewards ? handler.rewardPets(TagObject.RARITY, rarity) : 0);
                int dryStreak = stat == null || stat.caughtOn() == null ? fishTotal : Math.max(0, fishTotal - stat.caughtOn());
                lines.add(join(ConstantDataHandler.instance().getConstantFishComponent(rarity),
                        white(" " + amount + " "),
                        share(amount, petsTotal, true),
                        Component.literal("(" + dryStreak + ")").withStyle(ChatFormatting.GRAY)));
            }
            // pets and their rarities are a section of their own: shards, capsules and bottles start a new one
            lines.add(Component.empty());
        }
        lines.add(namedLine("Shards", SHARD_COLOR, SHARD, handler.shardsShown(), handler.shardDryStreak()));
        if (Configs.hudConfig.statsPanelShowCapsules.get()) {
            lines.add(namedLine("Infusion", CAPSULE_COLOR, CAPSULE, capsules,
                    handler.rareCatchStreak(dannypx.foe.handler.logic.RareCatchHandler.INFUSION_CAPSULE)));
        }
        if (Configs.hudConfig.statsPanelShowBottles.get()) {
            lines.add(namedLine("Bottle", BOTTLE_COLOR, BOLT, bottles,
                    handler.rareCatchStreak(dannypx.foe.handler.logic.RareCatchHandler.LIGHTNING_BOTTLE)));
        }
        lines.add(Component.empty());

        Map<String, StatsDataHandler.Stat<Integer, Integer>> rarities = stats.fishData.getOrDefault(TagObject.RARITY, Map.of());
        boolean rarityDry = Configs.hudConfig.statsPanelShowRarityDry.get();
        for (String rarity : RARITIES) {
            StatsDataHandler.Stat<Integer, Integer> stat = rarities.get(rarity);
            int amount = stat == null ? 0 : stat.amount();
            if (!rarityDry) {
                lines.add(join(ConstantDataHandler.instance().getConstantFishComponent(rarity),
                        white(" " + amount + " "),
                        share(amount, fishTotal, false)));
                continue;
            }
            // fish since your last of this rarity, as Gigantic and the variants show it
            int dryStreak = stat == null ? fishTotal : Math.max(0, fishTotal - stat.caughtOn());
            lines.add(join(ConstantDataHandler.instance().getConstantFishComponent(rarity),
                    white(" " + amount + " "),
                    share(amount, fishTotal, true),
                    Component.literal("(" + dryStreak + ")").withStyle(ChatFormatting.GRAY)));
        }
        // Gigantic size: count, share and dry streak, like the variants.
        if (Configs.hudConfig.statsPanelShowGigantic.get()) {
            StatsDataHandler.Stat<Integer, Integer> gigantic = stats.fishData
                    .getOrDefault(FishTagObject.FISH_SIZE, Map.of()).get("gigantic");
            int amount = gigantic == null ? 0 : gigantic.amount();
            int dryStreak = gigantic == null ? fishTotal : fishTotal - gigantic.caughtOn();
            giganticLine = join(GIGANTIC_BADGE,
                    white(" " + amount + " "),
                    share(amount, fishTotal, Configs.hudConfig.statsPanelShowVariantDry.get()),
                    Configs.hudConfig.statsPanelShowVariantDry.get() ? Component.literal("(" + dryStreak + ")").withStyle(ChatFormatting.GRAY) : Component.empty());
            lines.add(giganticLine);
        }
        lines.add(Component.empty());

        Map<String, StatsDataHandler.Stat<Integer, Integer>> variants = stats.fishData.getOrDefault(FishTagObject.VARIANT, Map.of());
        for (String variant : VARIANTS) {
            StatsDataHandler.Stat<Integer, Integer> stat = variants.get(variant);
            // Candy Cane: once you've caught one, or while the Christmas event is on
            if (variant.equals("candycane") && stat == null && !christmas()) continue;
            int amount = stat == null ? 0 : stat.amount();
            int dryStreak = stat == null ? fishTotal : fishTotal - stat.caughtOn();
            lines.add(join(badge(variant),
                    white(" " + amount + " "),
                    share(amount, fishTotal, Configs.hudConfig.statsPanelShowVariantDry.get()),
                    Configs.hudConfig.statsPanelShowVariantDry.get() ? Component.literal("(" + dryStreak + ")").withStyle(ChatFormatting.GRAY) : Component.empty()));
        }

        if (Configs.hudConfig.statsPanelShowValueXp.get()) {
            lines.add(Component.empty());
            lines.add(join(plain("Value "), Component.literal("$" + compact(stats.fishValueTotal) + " ").withStyle(ChatFormatting.GREEN),
                    plain("("), Component.literal("$" + compact(session.perHour(stats.fishTimeValue)) + "/HR").withStyle(ChatFormatting.GREEN), plain(")")));
            lines.add(join(plain("XP "), Component.literal(compact(stats.fishXpTotal) + " ").withStyle(ChatFormatting.AQUA),
                    plain("("), Component.literal(compact(session.perHour(stats.fishTimeXp)) + "/HR").withStyle(ChatFormatting.AQUA), plain(")")));
        }

        return lines;
    }

    /// 248.49M, 343.86K, 950: two decimals with K/M/B/T from a thousand up. Package-private for tests.
    static String compact(double v) {
        if (!(v > 0)) return "0";
        String[] units = {"", "K", "M", "B", "T"};
        int i = 0;
        while (v >= 999.995 && i < units.length - 1) { v /= 1000; i++; }
        return i == 0 ? String.valueOf(Math.round(v)) : String.format(java.util.Locale.ROOT, "%.2f%s", v, units[i]);
    }

    /// "Total Pets 🐾 " : "Total" in grey, the name and its icon in the item's colour (Session Stats).
    static Component total(String name, int color, String icon) {
        return join(plain("Total "), named(name, color, icon));
    }

    /// "Pets 🐾 ": the name and its icon in the item's colour (All-Time Stats, which has no "Total").
    static Component named(String name, int color, String icon) {
        return join(Component.literal(name + " ").withColor(color),
                Component.literal(icon).withStyle(style -> style.withFont(ICON_FONT).withColor(color)),
                Component.literal(" "));
    }

    /// "Total Pets 🐾 1721 (657)": amount, and the dry streak in brackets ("?" until it's known).
    static Component totalLine(String name, int color, String icon, int amount, int dryStreak) {
        return countLine(total(name, color, icon), amount, dryStreak);
    }

    /// "Pets 🐾 1721 (657)", as {@link #totalLine} without "Total".
    static Component namedLine(String name, int color, String icon, int amount, int dryStreak) {
        return countLine(named(name, color, icon), amount, dryStreak);
    }

    private static Component countLine(Component label, int amount, int dryStreak) {
        return join(label, white(amount + " "),
                Component.literal("(" + (dryStreak < 0 ? "?" : String.valueOf(dryStreak)) + ")").withStyle(ChatFormatting.GRAY));
    }

    static Component plain(String text) {
        return Component.literal(text).withStyle(ChatFormatting.GRAY);
    }

    /// 99.73%: fish out of everything you've pulled. Package-private for tests.
    static String fishShare(int fish, int other) {
        int all = fish + Math.max(0, other);
        if (all <= 0) return "0%";
        return String.format(java.util.Locale.ROOT, "%.2f%%", fish * 100.0 / all);
    }

    static Component white(String text) {
        return Component.literal(text).withStyle(ChatFormatting.WHITE);
    }

    /// 39.7, 0.02, 0.002: more decimals for rarer things, like FOE.
    /// Whether the stats HUDs show their percentages (HUD settings → All-Time Stats → Show percentages).
    static boolean showPercent() {
        return Configs.hudConfig.statsPanelShowPercent.get();
    }

    /// "(6.3%)" after a count (with a space after it when more follows), or nothing when percentages are off.
    static Component share(int amount, int total, boolean more) {
        if (!showPercent()) return Component.empty();
        return label("(" + percent(amount, total) + "%)" + (more ? " " : ""));
    }

    static String percent(int amount, int total) {
        if (total <= 0) return "0";
        double pct = amount * 100.0 / total;
        if (pct == 0) return "0";
        if (pct < 0.01) return String.format("%.3f", pct);
        if (pct < 1) return String.format("%.2f", pct);
        return String.format("%.1f", pct);
    }

    @Override
    protected List<Component> previewLines() {
        return lines();
    }

    /// A variant's badge as the server shows it.
    static Component badge(String variant) {
        // Candy Cane: the server's badge, glyph F225 (FOE+ never learns it from a catch: the fish carry no badge text)
        if (variant.equals("candycane")) return Component.literal("\uF225").withStyle(net.minecraft.ChatFormatting.WHITE);
        return ConstantDataHandler.instance().getConstantFishComponent(variant);
    }

    /// The Christmas event's time of year (December to January 6).
    static boolean christmas() {
        java.time.LocalDate d = java.time.LocalDate.now();
        return d.getMonthValue() == 12 || (d.getMonthValue() == 1 && d.getDayOfMonth() <= 6);
    }

}
