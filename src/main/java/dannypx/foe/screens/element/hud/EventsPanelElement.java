package dannypx.foe.screens.element.hud;

import dannypx.foe.config.Configs;
import dannypx.foe.handler.logic.AlertHandler;
import dannypx.foe.handler.logic.EventTimesHandler;
import dannypx.foe.handler.logic.StoreTimerHandler;
import dannypx.foe.helper.FoeLocations;
import dannypx.foe.type.Alignment;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FontDescription;
import net.minecraft.resources.Identifier;

import java.util.ArrayList;
import java.util.List;

/**
 * Events: a Fish Frenzy (where, and how long it has left of its hour, from chat and /events)
 * and an active Fabled event (until someone catches it). Hidden when nothing is on.
 */
public class EventsPanelElement extends PanelElement {
    private static final int FRENZY_COLOR = 0x55FF55;
    private static final int FABLED_COLOR = 0xFC3E35;
    private static final int OASIS_COLOR = 0xFC54FC;
    private static final int GOLD_RUSH_COLOR = 0xFFAA00;
    private static final FontDescription ICONS = new FontDescription.Resource(
            Identifier.fromNamespaceAndPath(dannypx.foe.FishOnMCExtras.MOD_ID, "stat_icons"));

    public EventsPanelElement() {
        this(false);
    }

    public EventsPanelElement(boolean isCopy) {
        super(dannypx.foe.helper.HudFine.get(Configs.hudConfig.eventsPanelXPosition),
                dannypx.foe.helper.HudFine.get(Configs.hudConfig.eventsPanelYPosition),
                Configs.hudConfig.eventsPanelAlignment.get(),
                Component.literal("Events"),
                isCopy);
    }

    @Override protected boolean enabled() { return Configs.hudConfig.showEventsPanel.get(); }
    @Override protected float configX() { return dannypx.foe.helper.HudFine.get(Configs.hudConfig.eventsPanelXPosition); }
    @Override protected float configY() { return dannypx.foe.helper.HudFine.get(Configs.hudConfig.eventsPanelYPosition); }
    @Override protected Alignment configAlignment() { return Configs.hudConfig.eventsPanelAlignment.get(); }
    @Override protected float scale() { return Configs.hudConfig.eventsPanelScale.get(); }
    @Override protected int opacityPercent() { return Configs.hudConfig.eventsPanelOpacity.get(); }

    @Override
    protected boolean alignTextToAnchor() {
        return false;
    }

    @Override
    protected Component title() {
        return Component.literal("ᴇᴠᴇɴᴛѕ").withStyle(ChatFormatting.BOLD);
    }

    static final List<String> EVENT_BOOSTERS = List.of("money", "xp", "luck", "scale", "event");

    /// "$ Money Booster 2x · 59:12" (or "$ Booster 2x · 59:12"): a global booster and its time left, counting down.
    static Component booster(String kind, double multiplier, long msLeft) {
        String name = switch (kind) {
            case "luck" -> "Luck";
            case "scale" -> "Scale";
            case "xp" -> "XP";
            case "event" -> "Event";
            default -> "Money";
        };
        // The colours /active gives them.
        int color = switch (kind) {
            case "luck" -> 0x00AAAA;
            case "scale" -> 0x5555FF;
            case "xp" -> 0x55FFFF;
            case "event" -> 0xFF5555;
            default -> 0x55FF55;
        };
        String times = multiplier <= 0 ? "" : " " + (multiplier == Math.rint(multiplier)
                ? String.valueOf((long) multiplier) : String.valueOf(multiplier)) + "x";
        // its own picture, as on the server's profile: ♣ Luck, ⚓ Scale, the flask for XP, $ for Money
        Component icon = switch (kind) {
            case "luck" -> dannypx.foe.helper.NameTagMarker.club(color);
            case "scale" -> dannypx.foe.helper.NameTagMarker.anchor(color);
            case "xp" -> Component.literal("\uE01D").withStyle(st -> st.withFont(STAT_ICONS).withColor(color));
            case "event" -> Component.literal("✦").withColor(color);
            default -> Component.literal("$").withColor(color);
        };
        // the five pictures aren't the same width: each padded to the widest (the event's ✦ too), so the names line up
        int col = dannypx.foe.helper.NameTagMarker.widest(dannypx.foe.helper.NameTagMarker.club(color),
                dannypx.foe.helper.NameTagMarker.anchor(color), Component.literal("$"),
                Component.literal("\uE01D").withStyle(st -> st.withFont(STAT_ICONS)), Component.literal("✦"));
        icon = dannypx.foe.helper.NameTagMarker.padIcon(icon, col);
        String title = Configs.hudConfig.eventsShortBoosters.get() ? "Booster" : name + " Booster";
        return join(icon, Component.literal(" " + title).withColor(color),
                Component.literal(times).withStyle(ChatFormatting.WHITE),
                Component.literal(" · ").withStyle(ChatFormatting.DARK_GRAY),
                Component.literal(StoreTimerHandler.clock(msLeft)).withStyle(ChatFormatting.GOLD));
    }

    /// " · Shards 1 in 25": what the event does, unless descriptions are turned off.
    private static Component description(String text) {
        if (!Configs.hudConfig.eventsDescriptions.get()) return Component.empty();
        return join(Component.literal(" · ").withStyle(ChatFormatting.DARK_GRAY),
                Component.literal(text).withStyle(ChatFormatting.GRAY));
    }

    /// FOE+'s small pictures (the fish for a Fish Frenzy, as the cryptids have theirs).
    private static final net.minecraft.network.chat.FontDescription STAT_ICONS = new net.minecraft.network.chat.FontDescription.Resource(
            net.minecraft.resources.Identifier.fromNamespaceAndPath(dannypx.foe.FishOnMCExtras.MOD_ID, "stat_icons"));

    /// " at Hawaii", or nothing with places turned off; " at GL" with short place names.
    private static Component at(String location) {
        if (!Configs.hudConfig.eventsShowPlaces.get()) return Component.empty();
        return join(Component.literal(" at ").withStyle(ChatFormatting.DARK_GRAY), place(location));
    }

    /// Short place names for the Events panel: the first word where it says which place, letters where it doesn't.
    static final String[][] SHORT_PLACES = {
            {"Toledo Bend Reservoir", "Toledo"}, {"Toledo Bend", "Toledo"}, {"Great Lakes", "GL"}, {"Key West", "KW"},
            {"Mediterranean Sea", "Med"}, {"Lofoten Islands", "Lofoten"}, {"Danube River", "Danube"},
            {"Amazon River", "Amazon"}, {"Murray River", "Murray"}, {"Kenai River", "Kenai"}, {"Nile River", "Nile"},
            {"Cypress Lake", "Cypress"}, {"Lake Biwa", "Biwa"}};

    /// Package-private for tests: a place's short name ("Great Lakes" → "GL"), or the name as it is.
    static String shortPlace(String location) {
        if (location == null) return "";
        for (String[] s : SHORT_PLACES) if (location.trim().equalsIgnoreCase(s[0])) return s[1];
        return location;
    }

    /// The place in its own colours (as in /tt), short when Short place names is on.
    private static Component place(String location) {
        if (!Configs.hudConfig.eventsShortPlaces.get()) return FoeLocations.styledName(location);
        String s = shortPlace(location);
        // a name cut at its end ("Toledo") keeps the colours letter by letter; letters ("GL") take the place's colour
        if (location.toLowerCase(java.util.Locale.ROOT).startsWith(s.toLowerCase(java.util.Locale.ROOT))) return FoeLocations.styledName(s);
        int c = FoeLocations.nameColor(FoeLocations.fromName(location));
        return c < 0 ? Component.literal(s).withStyle(ChatFormatting.AQUA) : Component.literal(s).withColor(c);
    }

    /// "🐟 Fish Frenzy at Hawaii 33:37"
    static Component frenzy(String location, long msLeft) {
        return join(Component.literal("\uE01C").withStyle(st -> st.withFont(STAT_ICONS).withColor(FRENZY_COLOR)),
                Component.literal(" Fish Frenzy").withColor(FRENZY_COLOR),
                at(location),
                Component.literal((Configs.hudConfig.eventsShowPlaces.get() ? " " : " · ") + StoreTimerHandler.clock(msLeft)).withStyle(ChatFormatting.GOLD));
    }

    /// "♣ Blooming Oasis · +100% Pet Luck · 14:30" (the description can be turned off)
    static Component oasis(long msLeft, boolean exact) {
        return join(Component.literal("♣ Blooming Oasis").withColor(OASIS_COLOR),
                description("+100% Pet Luck"),
                msLeft > 0 ? Component.literal(" · " + StoreTimerHandler.clock(msLeft)).withStyle(ChatFormatting.GOLD)
                        : Component.empty());
    }

    /// "⚠ Gold Rush · Shards 1 in 25 · 14:30" (the description can be turned off)
    static Component goldRush(long msLeft, boolean exact) {
        return join(Component.literal("⚠ Gold Rush").withColor(GOLD_RUSH_COLOR),
                description("Shards 1 in 25"),
                msLeft > 0 ? Component.literal(" · " + StoreTimerHandler.clock(msLeft)).withStyle(ChatFormatting.GOLD)
                        : Component.empty());
    }

    /// "🦶 Witching Hour at Cypress Lake · 2:10"
    static Component cryptid(AlertHandler.Alert alert, String location, long msLeft) {
        return join(alert.iconText(), Component.literal(alert.displayName).withColor(alert.color),
                at(location),
                msLeft > 0 ? Component.literal(" · " + StoreTimerHandler.clock(msLeft)).withStyle(ChatFormatting.GOLD) : Component.empty());
    }

    /// "★ Fabled Fish at Danube River · up 12:03"
    static Component fabled(String location, long msSince) {
        return join(Component.literal("★ Fabled Fish").withColor(FABLED_COLOR),
                at(location.isEmpty() ? "Unknown location" : location),
                msSince >= 0
                        ? Component.literal(" · up " + StoreTimerHandler.clock(msSince)).withStyle(ChatFormatting.GOLD)
                        : Component.literal(" · until caught").withStyle(ChatFormatting.GOLD));
    }

    /// "⚡ Thunderstorm · +100 Bite Speed · 4:12" (or "· up 3:12" while how long it lasts isn't
    /// known yet). The weather is the same everywhere, so no place. The description can be turned off.
    static Component weather(dannypx.foe.handler.logic.WeatherEventHandler.Kind kind, long msLeft, long msSince) {
        return join(Component.literal(kind.icon + " " + kind.displayName).withColor(kind.color),
                description(kind.description),
                msLeft >= 0 ? Component.literal(" · " + StoreTimerHandler.clock(msLeft)).withStyle(ChatFormatting.GOLD)
                        : Component.literal(" · up " + StoreTimerHandler.clock(Math.max(0L, msSince))).withStyle(ChatFormatting.GOLD));
    }

    /// "⌒ Rainbow · +500 Luck · 4:12" in the rainbow's colours (or "· up 3:12", or nothing, while its time isn't known).
    static Component rainbow(long msLeft, long msSince) {
        int[] colours = {0xFF5555, 0xFFAA00, 0xFFFF55, 0x55FF55, 0x55FFFF, 0x5599FF, 0xD27BFF};
        String word = "⌒ Rainbow";
        net.minecraft.network.chat.MutableComponent name = Component.empty();
        for (int i = 0; i < word.length(); i++) name.append(Component.literal(String.valueOf(word.charAt(i))).withColor(colours[i % colours.length]));
        return join(name, description("+500 Luck"),
                msLeft >= 0 ? Component.literal(" · " + StoreTimerHandler.clock(msLeft)).withStyle(ChatFormatting.GOLD)
                        : msSince >= 0 ? Component.literal(" · up " + StoreTimerHandler.clock(msSince)).withStyle(ChatFormatting.GOLD)
                        : Component.empty());
    }

    /// "○ Full Moon 🌊 🌙 · 1:04": the moon with the icons of the cryptids out with it, on one line.
    static Component moonWith(Component moonName, List<AlertHandler.Alert> cryptids, long msLeft) {
        net.minecraft.network.chat.MutableComponent icons = Component.empty();
        if (!cryptids.isEmpty()) icons.append(Component.literal(" "));
        for (AlertHandler.Alert a : cryptids) icons.append(a.iconText());     // each icon has its space after it
        return join(moonName, icons,
                msLeft >= 0 ? Component.literal((cryptids.isEmpty() ? " · " : "· ") + StoreTimerHandler.clock(msLeft)).withStyle(ChatFormatting.GOLD) : Component.empty());
    }

    /// "○ Blood Moon · 5:10" (or just the name while how long moons last isn't known).
    static Component moon(dannypx.foe.handler.logic.MoonTimerHandler.Moon moon, long msLeft) {
        return join(Component.literal("○ " + moon.displayName).withColor(moon.color),
                msLeft >= 0 ? Component.literal(" · " + StoreTimerHandler.clock(msLeft)).withStyle(ChatFormatting.GOLD) : Component.empty());
    }

    /// The cryptids out with the moon (Bessie and the Rougarou come with it), as the Events panel would show them.
    private static List<AlertHandler.Alert> moonCryptids(dannypx.foe.config.HUDConfig c) {
        List<AlertHandler.Alert> out = new ArrayList<>();
        if (!c.eventsShowCryptids.get()) return out;
        for (AlertHandler.Active a : AlertHandler.instance().active())
            if (a.alert().kind == AlertHandler.Kind.MOON && AlertHandler.enabled(a.alert())) out.add(a.alert());
        return out;
    }

    /// This frame's moon line has its cryptids on it.
    private boolean combinedMoon = false;

    @Override
    protected List<Component> lines() {
        combinedMoon = false;
        List<Component> lines = new ArrayList<>();
        EventTimesHandler events = EventTimesHandler.instance();
        var c = Configs.hudConfig;
        if (c.eventsShowFrenzy.get() && events.frenzyActive()) lines.add(frenzy(events.frenzyLocation(), events.frenzyRemainingMs()));
        if (c.eventsShowOasis.get() && events.oasisActive()) lines.add(oasis(events.oasisRemainingMs(), events.oasisExact()));
        if (c.eventsShowGoldRush.get() && events.goldRushActive()) lines.add(goldRush(events.goldRushRemainingMs(), events.goldRushExact()));
        // rain, thunderstorms and supercells (where you are, or still going where you left them)
        if (Configs.hudConfig.eventsShowWeather.get()) {
            long now = System.currentTimeMillis();
            var weather = dannypx.foe.handler.logic.WeatherEventHandler.instance();
            for (var w : weather.active()) {
                boolean on = switch (w.kind) {
                    case RAIN -> c.eventsShowRain.get();
                    case THUNDERSTORM -> c.eventsShowThunderstorm.get();
                    case SUPERCELL -> c.eventsShowSupercell.get();
                };
                if (on) lines.add(weather(w.kind, weather.msLeft(w, now), now - w.startedAt));
            }
            // a rainbow (it follows a storm, which is then over)
            if (c.eventsShowRainbow.get() && AlertHandler.instance().isRainbowUp())
                lines.add(rainbow(AlertHandler.instance().rainbowMsLeft(), AlertHandler.instance().rainbowSinceMs()));
            var moon = dannypx.foe.handler.logic.MoonTimerHandler.instance().getCurrentMoon();
            if (!c.eventsShowMoon.get()) { /* moons off */ }
            else if (moon != null && c.eventsCombineMoon.get()) {
                // the moon's cryptids (Bessie, Rougarou) on its line, as icons; they're left out below
                lines.add(moonWith(Component.literal("○ " + moon.displayName).withColor(moon.color), moonCryptids(c), AlertHandler.instance().moonMsLeft()));
                combinedMoon = true;
            }
            else if (moon != null) lines.add(moon(moon, AlertHandler.instance().moonMsLeft()));
            // up by the schedule, chat not in yet (which moon it is comes with that line)
            else if (dannypx.foe.handler.logic.MoonTimerHandler.instance().scheduledUp())
                lines.add(join(Component.literal("○ Moon").withColor(0xDDDDDD),
                        Component.literal(" · " + StoreTimerHandler.clock(AlertHandler.instance().moonMsLeft())).withStyle(ChatFormatting.GOLD)));
        }
        StoreTimerHandler boosters = StoreTimerHandler.instance();
        // Every global booster that's on: Money, XP, Luck and Scale (Luck and Scale also show next to
        // their numbers on the Luck & Scale panel).
        for (String kind : EVENT_BOOSTERS) {
            if (!c.eventsShowBoosters.get()) break;
            long left = boosters.boosterRemainingMs(kind);
            if (left > 0) lines.add(booster(kind, boosters.boosterMultiplier(kind), left));
        }
        AlertHandler alerts = AlertHandler.instance();
        // cryptids that are out (the Alerts panel counts down to them)
        for (AlertHandler.Active a : alerts.active()) {
            if (a.alert() == AlertHandler.Alert.FABLED || !AlertHandler.enabled(a.alert()) || !c.eventsShowCryptids.get()) continue;
            if (combinedMoon && a.alert().kind == AlertHandler.Kind.MOON) continue;      // on the moon's line
            lines.add(cryptid(a.alert(), alerts.locationLabel(a.alert()), a.msLeft()));
        }
        if (c.eventsShowFabled.get() && alerts.isFabledActive()) {
            long since = -1;
            for (AlertHandler.Active a : alerts.active()) if (a.alert() == AlertHandler.Alert.FABLED) since = a.msSince();
            lines.add(fabled(alerts.fabledLocationName(), since));
        }
        return lines;
    }

    @Override
    protected List<Component> previewLines() {
        return List.of(frenzy("Hawaii", 33 * 60_000L + 37_000L), oasis(14 * 60_000L + 30_000L, false),
                goldRush(11 * 60_000L + 12_000L, false),
                weather(dannypx.foe.handler.logic.WeatherEventHandler.Kind.THUNDERSTORM, 4 * 60_000L + 12_000L, 0L),
                moon(dannypx.foe.handler.logic.MoonTimerHandler.Moon.BLOOD, 5 * 60_000L + 10_000L),
                booster("money", 2, 59 * 60_000L + 12_000L),
                booster("luck", 2, 41 * 60_000L + 8_000L),
                fabled("Danube River", 12 * 60_000L + 3_000L));
    }
}
