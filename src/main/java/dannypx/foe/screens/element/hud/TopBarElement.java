package dannypx.foe.screens.element.hud;

import dannypx.foe.config.Configs;
import dannypx.foe.handler.fetch.BossEventHandler;
import dannypx.foe.handler.fetch.ScoreboardHandler;
import dannypx.foe.handler.fetch.TabOverlayHandler;
import dannypx.foe.handler.logic.LoadingHandler;
import dannypx.foe.screens.element.Element;
import dannypx.foe.type.Alignment;
import dannypx.foe.type.TopBarClock;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;

/**
 * FOE's always-on top bar: name, level and level progress on the left; location, catch range,
 * climate, weather and time in the middle; balance, credits and catches on the right. Every piece can go
 * anywhere else on it (the Top Bar page, O → HUDs → Top Bar).
 * Ported from FOECollab's BarHud / BarHudHandler (AGPL-3.0); the data comes from FOE-R's
 * scoreboard, tab and boss bar readers.
 */
public class TopBarElement extends Element {
    private static final int PADDING = 8;
    /// The least space kept between the middle and either side.
    private static final int SIDE_GAP = 12;

    //region Its pieces
    /// What can be on the bar. Each has its switch in the settings and its place (left, middle or right, and after what),
    /// which the Top Bar page changes. `family`: pieces of the same one stand close together.
    public enum Piece {
        NAME("Your name", 0), LEVEL("Level", 0), LEVEL_BAR("Level progress", 0),
        PLACE("Place", 1), SPOT("Spot", 1), RANGE("Level range", 1), CLIMATE("Climate", 1), WEATHER("Weather", 1), TIME("Game time", 1),
        BALANCE("Balance", 2), CREDITS("Credits", 2), CATCHES("Catches", 3), TPS("TPS & ping", 4), FPS("FPS", 4),
        INSTANCE("Instance", 5), CLOCK("Real time", 6);

        public final String label;
        final int family;

        Piece(String label, int family) {
            this.label = label;
            this.family = family;
        }

        private me.fzzyhmstrs.fzzy_config.validation.misc.ValidatedBoolean setting() {
            var c = Configs.hudConfig;
            return switch (this) {
                case NAME -> c.topBarShowName;
                case LEVEL -> c.topBarShowLevel;
                case LEVEL_BAR -> c.topBarShowLevelBar;
                case PLACE -> c.topBarShowLocation;
                case SPOT -> c.topBarShowSpot;
                case RANGE -> c.topBarShowRange;
                case CLIMATE -> c.topBarShowClimate;
                case WEATHER -> c.topBarShowWeather;
                case TIME -> c.topBarShowTime;
                case BALANCE -> c.topBarShowBalance;
                case CREDITS -> c.topBarShowCredits;
                case CATCHES -> c.topBarShowCatches;
                case TPS -> c.topBarShowTpsPing;
                case FPS -> c.topBarShowFps;
                case INSTANCE -> c.topBarShowInstance;
                case CLOCK -> c.topBarShowClock;
            };
        }

        public boolean on() {
            return setting().get();
        }

        /// (Saved by who calls it.)
        public void on(boolean now) {
            setting().accept(now);
        }
    }

    /// Left, middle and right as FOE+ has them.
    private static final List<List<Piece>> START = List.of(
            List.of(Piece.NAME, Piece.LEVEL, Piece.LEVEL_BAR, Piece.INSTANCE),
            List.of(Piece.PLACE, Piece.SPOT, Piece.RANGE, Piece.CLIMATE, Piece.WEATHER, Piece.TIME),
            List.of(Piece.BALANCE, Piece.CREDITS, Piece.CATCHES, Piece.TPS, Piece.FPS, Piece.CLOCK));

    private static String orderOf = null;
    private static List<List<Piece>> order = START;

    /// The pieces on the left, in the middle and on the right, in order: yours, or FOE+'s.
    public static List<List<Piece>> order() {
        String now = Configs.hudConfig.topBarOrder.get();
        if (!now.equals(orderOf)) {
            order = read(now);
            orderOf = now;
        }
        return order;
    }

    /// Package-private for tests: "NAME,LEVEL|PLACE|CLOCK" as three lists. Every piece is in there once: one that's not
    /// written (new since, say) goes where FOE+ has it.
    static List<List<Piece>> read(String text) {
        if (text.isBlank()) return START;
        List<List<Piece>> out = List.of(new ArrayList<>(), new ArrayList<>(), new ArrayList<>());
        EnumSet<Piece> seen = EnumSet.noneOf(Piece.class);
        String[] sides = text.split("\\|", -1);
        for (int i = 0; i < 3 && i < sides.length; i++) for (String n : sides[i].split(",")) for (Piece p : Piece.values())
            if (p.name().equals(n.trim().toUpperCase(Locale.ROOT)) && seen.add(p)) out.get(i).add(p);
        for (int i = 0; i < 3; i++) for (Piece p : START.get(i)) if (seen.add(p)) out.get(i).add(p);
        return out;
    }

    /// Keeps another order (FOE+'s own: kept as nothing).
    public static void order(List<List<Piece>> to) {
        String text = to.equals(START) ? "" : String.join("|", to.stream().map(side -> String.join(",", side.stream().map(Piece::name).toList())).toList());
        Configs.hudConfig.topBarOrder.accept(text);
        Configs.hudConfig.save();
    }

    public static List<List<Piece>> start() {
        return START;
    }

    public static boolean moved() {
        return !order().equals(START);
    }

    /// What gives way on a narrow screen, a few at a time, the least missed first (null: the words before the numbers).
    private static final List<EnumSet<Piece>> GIVE = new ArrayList<>();
    static {
        GIVE.add(EnumSet.noneOf(Piece.class));
        GIVE.add(EnumSet.of(Piece.RANGE, Piece.CLIMATE));
        GIVE.add(EnumSet.of(Piece.WEATHER, Piece.TIME));
        GIVE.add(EnumSet.of(Piece.LEVEL_BAR));
        GIVE.add(EnumSet.of(Piece.TPS, Piece.FPS));
        GIVE.add(null);
        GIVE.add(EnumSet.of(Piece.CLOCK));
        GIVE.add(EnumSet.of(Piece.INSTANCE));
        GIVE.add(EnumSet.of(Piece.SPOT));
    }

    /// One side of the bar with what's left at a step down (see GIVE). `sample`: a piece with nothing to show now shows
    /// what it looks like.
    static Component side(List<Piece> pieces, int step, boolean sample) {
        return side(pieces, step, sample, null);
    }

    /// `at`: told each piece that's in it, with what's in front of it.
    private static Component side(List<Piece> pieces, int step, boolean sample, java.util.function.BiConsumer<Piece, Component[]> at) {
        boolean labels = true;
        for (int i = 0; i <= step; i++) if (GIVE.get(i) == null) labels = false;
        EnumSet<Piece> gone = gone(step);
        MutableComponent out = Component.empty().withStyle(ChatFormatting.WHITE);
        Piece last = null;
        for (Piece p : pieces) {
            if (!p.on() || gone.contains(p)) continue;
            Component c = piece(p, last, labels);
            if (c == null && sample) c = sample(p);
            if (c == null) continue;
            if (last != null) out.append(between(last, p, labels));
            if (at != null) at.accept(p, new Component[]{out.copy(), c});
            out.append(c);
            last = p;
        }
        return out;
    }

    private static EnumSet<Piece> gone(int step) {
        EnumSet<Piece> gone = EnumSet.noneOf(Piece.class);
        for (int i = 0; i <= step; i++) if (GIVE.get(i) != null) gone.addAll(GIVE.get(i));
        return gone;
    }

    /// The pieces there was no room for when the bar was last drawn.
    private static EnumSet<Piece> noRoom = EnumSet.noneOf(Piece.class);

    /// Whether a piece that's on isn't on the bar, for want of room.
    public static boolean noRoom(Piece p) {
        return noRoom.contains(p) && p.on();
    }

    private static Component between(Piece a, Piece b, boolean labels) {
        if (a == Piece.PLACE && b == Piece.SPOT || a == Piece.SPOT && b == Piece.PLACE) return Component.literal(" · ").withStyle(ChatFormatting.DARK_GRAY);
        if (a.family == 4 && b.family == 4) return Component.literal("  ");
        return Component.literal(a.family == b.family ? " " : labels ? "    " : "   ");
    }

    /// One piece as it is now, or null when there's nothing to show. `before`: the piece it stands after.
    private static Component piece(Piece p, Piece before, boolean labels) {
        var cfg = Configs.hudConfig;
        Minecraft mc = Minecraft.getInstance();
        BossEventHandler boss = BossEventHandler.instance();
        ScoreboardHandler scoreboard = ScoreboardHandler.instance();
        switch (p) {
            case NAME -> { return some(TabOverlayHandler.instance().getPlayerName()); }
            case LEVEL -> {
                // in the colours your level has in chat (a gradient at high levels), once one of your
                // messages has been seen; until then the old purple
                String lv = scoreboard.getLevel().getString().trim();
                if (lv.isEmpty()) return null;
                Component chatColours = dannypx.foe.handler.logic.LevelStyleHandler.instance().level(lv);
                return chatColours != null ? chatColours : level(scoreboard.getLevel());
            }
            case LEVEL_BAR -> { return levelBar(mc.player != null ? mc.player.experienceProgress : 0f); }
            case PLACE -> {
                // in the place's own colour, as the travel map shows it
                Component location = boss.getLocation();
                String place = location.getString().replaceAll("[\\uE000-\\uF8FF]", "").trim();
                return place.isEmpty() ? some(location) : dannypx.foe.helper.FoeLocations.styledName(place);
            }
            case SPOT -> { return spot(); }
            case RANGE -> {
                String min = scoreboard.getLocationMin().getString().trim(), max = scoreboard.getLocationMax().getString().trim();
                return min.isEmpty() || max.isEmpty() || Objects.equals(min, max) || !rangeMakesSense(min, max) ? null : range(min, max);
            }
            case CLIMATE -> {
                // the spot takes the climate's place, keeping the bar short
                Component spot = cfg.topBarShowSpot.get() ? spot() : null;
                if (spot != null && !"Spawn".equals(spot.getString())) return null;
                Climate climate = CLIMATES.get(boss.getLocation().getString().toLowerCase(Locale.ROOT).replaceAll("[^a-z]", ""));
                return climate == null ? null : boxed(climate);
            }
            case WEATHER -> { return boss.getTime().getString().isBlank() ? null : some(boss.getWeather()); }
            case TIME -> { return boss.getTime().getString().isBlank() ? null : dannypx.foe.helper.SmoothClock.topBar(boss.getTime()); }
            case BALANCE -> {
                // The scoreboard's wallet already starts with its own "$"; keep only ours.
                return balance(scoreboard.getWallet().getString().trim().replaceFirst("^\\$\\s*", ""), labels);
            }
            case CREDITS -> {
                MutableComponent out = Component.empty();
                if (labels && !cfg.topBarShowBalance.get()) out.append(Component.literal("ʙᴀʟᴀɴᴄᴇ: ").withStyle(ChatFormatting.GRAY));
                // the server's coin icon, in its own font: it's on the credits line but not always
                // in the number's part of it
                // part of it, and in its own font, which plain text would lose
                Component inValue = dannypx.foe.handler.fetch.ScoreboardHandler.glyphs(scoreboard.getCredits());
                out.append(inValue.getString().isEmpty() ? scoreboard.getCreditsIcon() : inValue);
                String value = scoreboard.getCredits().getString().replaceAll("[\\uE000-\\uF8FF]", "").trim();
                return out.append(Component.literal(value).withStyle(ChatFormatting.YELLOW));
            }
            case CATCHES -> { return catches(scoreboard.getCatches().getString().trim(), scoreboard.getCatchRate().getString().trim(), labels); }
            case TPS -> { return mc.player == null ? null : TpsPing.now(); }
            case FPS -> {
                int fps = mc.getFps();
                return Component.empty().append(Component.literal("ꜰᴘѕ ").withStyle(ChatFormatting.GRAY))
                        .append(Component.literal(String.valueOf(fps)).withColor(fps >= 60 ? 0x55FF55 : fps >= 30 ? 0xFFFF55 : 0xFF5555));
            }
            case INSTANCE -> {
                TabOverlayHandler tab = TabOverlayHandler.instance();
                String n = tab.isInInstance() ? InstancePanelElement.name(tab.getInstance()) : "";
                return n.isEmpty() ? null : instance(n.replaceFirst("^Instance ", ""), labels);
            }
            case CLOCK -> { return clock(System.currentTimeMillis(), cfg.topBarClock.get(), cfg.topBarClock24.get(), java.time.ZoneId.systemDefault()); }
        }
        return null;
    }

    private static Component some(Component c) {
        return c.getString().isEmpty() ? null : c;
    }

    private static Component level(Component level) {
        return Component.empty().append(Component.literal("[").withStyle(ChatFormatting.DARK_GRAY))
                .append(level.copy().withStyle(ChatFormatting.LIGHT_PURPLE))
                .append(Component.literal("]").withStyle(ChatFormatting.DARK_GRAY));
    }

    private static Component levelBar(float progress) {
        int filled = Math.round(progress * 20), barColour = GameXpBar.colour(Configs.hudConfig.topBarXpBarColor::get);
        return Component.empty()
                .append(GameXpBar.gameStyle() ? GameXpBar.bar(progress, 20, barColour) : Component.empty()
                        .append(Component.literal(" ".repeat(filled)).withStyle(s -> s.withColor(barColour < 0 ? 0x55FF55 : barColour).withStrikethrough(true)))
                        .append(Component.literal(" ".repeat(20 - filled)).withStyle(ChatFormatting.DARK_GRAY, ChatFormatting.STRIKETHROUGH)))
                .append(Component.literal(" (").withStyle(ChatFormatting.DARK_GRAY))
                .append(Component.literal(Math.round(progress * 100) + "%").withStyle(ChatFormatting.GRAY))
                .append(Component.literal(")").withStyle(ChatFormatting.DARK_GRAY));
    }

    private static Component range(String min, String max) {
        return Component.empty().append(Component.literal("(").withStyle(ChatFormatting.DARK_GRAY))
                .append(Component.literal(min).withStyle(ChatFormatting.GOLD))
                .append(Component.literal("/").withStyle(ChatFormatting.GRAY))
                .append(Component.literal(max).withStyle(ChatFormatting.GOLD))
                .append(Component.literal(")").withStyle(ChatFormatting.DARK_GRAY));
    }

    private static Component boxed(Climate climate) {
        return Component.empty().append(Component.literal("[").withStyle(ChatFormatting.DARK_GRAY)).append(climate.tag())
                .append(Component.literal("]").withStyle(ChatFormatting.DARK_GRAY));
    }

    private static Component balance(String amount, boolean labels) {
        MutableComponent out = Component.empty();
        if (labels) out.append(Component.literal("ʙᴀʟᴀɴᴄᴇ: ").withStyle(ChatFormatting.GRAY));
        return out.append(Component.literal("$").withStyle(ChatFormatting.DARK_GREEN))
                .append(dannypx.foe.helper.NameTagMarker.GAP_WIDE)   // a two-pixel gap after the "$"
                .append(Component.literal(amount).withStyle(ChatFormatting.GREEN));
    }

    private static Component catches(String caught, String rate, boolean labels) {
        MutableComponent out = Component.empty();
        if (labels) out.append(Component.literal("ᴄᴀᴛᴄʜᴇѕ: ").withStyle(ChatFormatting.GRAY));
        return out.append(Component.literal(caught).withStyle(ChatFormatting.RED))
                .append(Component.literal(" (").withStyle(ChatFormatting.DARK_GRAY))
                .append(Component.literal(rate).withStyle(ChatFormatting.GREEN))
                .append(Component.literal(")").withStyle(ChatFormatting.DARK_GRAY));
    }

    private static Component instance(String which, boolean labels) {
        return Component.empty().append(Component.literal(labels ? "ɪɴѕᴛᴀɴᴄᴇ " : "ɪɴѕᴛ ").withStyle(ChatFormatting.GRAY))
                .append(Component.literal(which).withStyle(ChatFormatting.AQUA));
    }

    /// Package-private for tests: the real time, yours and the server's (Eastern time, which its events go by).
    static Component clock(long now, TopBarClock which, boolean full, java.time.ZoneId here) {
        var how = java.time.format.DateTimeFormatter.ofPattern(full ? "HH:mm" : "h:mm a", Locale.US);
        var at = java.time.Instant.ofEpochMilli(now);
        MutableComponent out = Component.empty();
        if (which != TopBarClock.SERVER) out.append(Component.literal("ʏᴏᴜ ").withStyle(ChatFormatting.GRAY)).append(Component.literal(at.atZone(here).format(how)).withStyle(ChatFormatting.WHITE));
        if (which == TopBarClock.BOTH) out.append(Component.literal("  "));
        if (which != TopBarClock.MINE) out.append(Component.literal("ѕᴇʀᴠᴇʀ ").withStyle(ChatFormatting.GRAY)).append(Component.literal(at.atZone(SERVER_ZONE).format(how)).withStyle(ChatFormatting.WHITE));
        return out;
    }

    private static final java.time.ZoneId SERVER_ZONE = java.time.ZoneId.of("America/New_York");

    /// What a piece looks like, for when there's nothing to show right now.
    private static Component sample(Piece p) {
        return switch (p) {
            case NAME -> Component.literal(Minecraft.getInstance().getUser().getName());
            case LEVEL -> level(Component.literal("100"));
            case PLACE -> dannypx.foe.helper.FoeLocations.styledName("Cypress Lake");
            case SPOT -> Component.literal("Big Bear Dock").withStyle(ChatFormatting.GRAY);
            case RANGE -> range("1", "50");
            case WEATHER -> Component.literal("☀").withColor(0xFFB400);
            case TIME -> Component.literal("1:04PM").withStyle(ChatFormatting.GRAY);
            case INSTANCE -> instance("5", true);
            default -> null;
        };
    }
    //endregion

    /// `text` cut to `width`, ending in "…", keeping its colours.
    static Component cut(Font font, Component text, int width) {
        if (font.width(text) <= width) return text;
        int dots = font.width("…");
        net.minecraft.network.chat.FormattedText kept = font.substrByWidth(text, Math.max(0, width - dots));
        MutableComponent out = Component.empty();
        kept.visit((style, str) -> { out.append(Component.literal(str).withStyle(style)); return java.util.Optional.empty(); },
                net.minecraft.network.chat.Style.EMPTY);
        return out.append(Component.literal("…").withStyle(ChatFormatting.DARK_GRAY));
    }

    /// Climate per location (from FOECollab's LocationInfo), drawn as a two-colour gradient.
    static final Map<String, Climate> CLIMATES = Map.ofEntries(
            Map.entry("cypresslake", Climate.SUBTROPICAL),
            Map.entry("spawn", Climate.SUBTROPICAL),
            Map.entry("kenairiver", Climate.SUBARCTIC),
            Map.entry("lakebiwa", Climate.SUBTROPICAL),
            Map.entry("murrayriver", Climate.SEMI_ARID),
            Map.entry("everglades", Climate.SAVANNA),
            Map.entry("keywest", Climate.SAVANNA),
            Map.entry("toledobend", Climate.SUBTROPICAL),
            Map.entry("greatlakes", Climate.CONTINENTAL),
            Map.entry("danuberiver", Climate.CONTINENTAL),
            Map.entry("oilrig", Climate.SAVANNA),
            Map.entry("amazonriver", Climate.RAINFOREST),
            Map.entry("mediterraneansea", Climate.MEDITERRANEAN),
            Map.entry("capecod", Climate.OCEANIC),
            Map.entry("hawaii", Climate.SAVANNA),
            Map.entry("cairns", Climate.MONSOON),
            Map.entry("lofotenislands", Climate.SUBARCTIC),
            Map.entry("nileriver", Climate.ARID));

    public TopBarElement() {
        super(0, 0, 0, 0, Alignment.TOP_LEFT, Component.literal("Top Bar"), false);
    }

    /// The bar is on: switched on, and the HUD Style isn't FOE-R (whose profile, pet and location boxes take its place).
    public static boolean shown() {
        return Configs.hudConfig.showTopBar.get() && !FoeRBoxes.on();
    }

    /// Height of the bar in GUI pixels, or 0 when it isn't shown. Top-anchored panels move below it.
    public static int barHeight() {
        if (!shown() || !LoadingHandler.instance().isLoadingDone()) return 0;
        Font font = Minecraft.getInstance().font;
        if (font == null) return 0;
        return Math.round((PADDING * 2 + font.lineHeight) * dannypx.foe.utils.HudScale.crisp(Configs.hudConfig.topBarScale.get()));
    }

    @Override
    public void render(GuiGraphicsExtractor guiGraphics) {
        if (!shown() || !LoadingHandler.instance().isLoadingDone()) return;

        Minecraft mc = Minecraft.getInstance();
        Font font = mc.font;
        float scale = dannypx.foe.utils.HudScale.crisp(Configs.hudConfig.topBarScale.get());
        int screenWidth = Math.round(mc.getWindow().getGuiScaledWidth() / scale);

        int alpha = Math.round(Configs.hudConfig.topBarOpacity.get() / 100f * 255f) << 24;

        guiGraphics.pose().pushMatrix();
        guiGraphics.pose().scale(scale, scale);
        drawBar(guiGraphics, font, screenWidth, alpha, step -> side(order().get(0), step, false),
                step -> side(order().get(1), step, false), step -> side(order().get(2), step, false), communityText());
        guiGraphics.pose().popMatrix();
    }

    /// The bar as it is with your pieces, at the top of the screen over a menu that's `factor` times the game's GUI scale,
    /// for the Top Bar page. Pieces with nothing to show now show what they look like.
    public static List<Spot> preview(GuiGraphicsExtractor g, float factor) {
        Minecraft mc = Minecraft.getInstance();
        float scale = dannypx.foe.utils.HudScale.crisp(Configs.hudConfig.topBarScale.get());
        int width = Math.round(mc.getWindow().getGuiScaledWidth() / scale);
        g.pose().pushMatrix();
        g.pose().scale(scale / factor, scale / factor);
        g.fill(0, 0, width, PADDING * 2 + mc.font.lineHeight, 0xFF1B2A3A);
        drawBar(g, mc.font, width, Math.round(Configs.hudConfig.topBarOpacity.get() / 100f * 255f) << 24, step -> side(order().get(0), step, true),
                step -> side(order().get(1), step, true), step -> side(order().get(2), step, true), communityText());
        g.pose().popMatrix();
        List<Spot> out = new ArrayList<>();
        float k = scale / factor;
        for (int s = 0; s < 3; s++) {
            int n = s;
            side(order().get(s), stepNow, true, (p, in) -> {
                float from = (startNow[n] + mc.font.width(in[0])) * k, to = from + mc.font.width(in[1]) * k;
                // (a side that had to be cut: what's left of it)
                float end = endNow[n] * k;
                if (from < end - 2) out.add(new Spot(p, n, from, Math.min(to, end)));
            });
        }
        return out;
    }

    /// Where a piece is on the bar as it was drawn there, from and to, in the menu's own pixels.
    public record Spot(Piece piece, int side, float from, float to) {}

    /// The step down the bar was last drawn at, and where its left, middle and right start and end.
    private static int stepNow = 0;
    private static int[] endNow = {0, 0, 0};
    private static int[] startNow = {0, 0, 0};

    /// How high that is, in the menu's own pixels.
    public static int previewHeight(float factor) {
        return (int) Math.ceil((PADDING * 2 + Minecraft.getInstance().font.lineHeight) * dannypx.foe.utils.HudScale.crisp(Configs.hudConfig.topBarScale.get()) / factor);
    }

    /// Lays the bar out across `screenWidth` and draws it. Each side is built for a step down (see [#GIVE]); the shorter
    /// ones are only built when the fuller ones don't fit.
    public static void drawBar(GuiGraphicsExtractor guiGraphics, Font font, int screenWidth, int alpha,
                               java.util.function.IntFunction<Component> lefts,
                               java.util.function.IntFunction<Component> middles,
                               java.util.function.IntFunction<Component> rights, Component community0) {
        // On a narrow screen (a laptop, a big GUI scale) things give way one at a time, the least
        // missed first, until the middle fits between the sides. If even that doesn't fit, it's cut
        // short with "…". Nothing ever draws over anything else.
        Component left = null, right = null, middle = null;
        int leftEnd = 0, rightStart = 0;
        int step = 0;
        for (; step < GIVE.size(); step++) {
            left = lefts.apply(step);
            right = rights.apply(step);
            leftEnd = PADDING + font.width(left);
            rightStart = screenWidth - PADDING - font.width(right);
            Component m = middles.apply(step);
            if (font.width(m) <= rightStart - leftEnd - SIDE_GAP * 2) { middle = m; break; }
        }
        stepNow = Math.min(step, GIVE.size() - 1);
        noRoom = gone(stepNow);
        if (middle == null) {
            // (the sides don't even fit by themselves: the longer one is cut)
            int over = leftEnd + SIDE_GAP - rightStart;
            if (over > 0) {
                int lw = font.width(left), rw = font.width(right);
                if (lw >= rw) left = cut(font, left, Math.max(0, lw - over));
                else right = cut(font, right, Math.max(0, rw - over));
                leftEnd = PADDING + font.width(left);
                rightStart = screenWidth - PADDING - font.width(right);
            }
            middle = cut(font, middles.apply(GIVE.size() - 1), Math.max(0, rightStart - leftEnd - SIDE_GAP * 2));
        }
        int middleW = font.width(middle);
        int middleX = screenWidth / 2 - middleW / 2;
        middleX = Math.max(middleX, leftEnd + SIDE_GAP);
        middleX = Math.min(middleX, rightStart - SIDE_GAP - middleW);
        startNow = new int[]{PADDING, middleX, rightStart};
        endNow = new int[]{leftEnd, middleX + middleW, screenWidth - PADDING};
        // The chummer you're in the range of goes between your name and the location (when it fits there).
        dannypx.foe.handler.fetch.ChummerHandler.ChummerInfo chummer = Configs.hudConfig.showChummerPanel.get() && Configs.hudConfig.chummerInTopBar.get()
                ? dannypx.foe.handler.fetch.ChummerHandler.instance().inRange() : null;
        // (in Move HUDs, what one looks like: it's where the chummer goes, so it has no box there)
        if (chummer == null && Configs.hudConfig.showChummerPanel.get() && Configs.hudConfig.chummerInTopBar.get()
                && Minecraft.getInstance().gui.screen() instanceof dannypx.foe.screens.MoveElementScreen) chummer = dannypx.foe.handler.fetch.ChummerHandler.instance().sample();
        chummerRoom = middleX - leftEnd >= chummerWidth(font, dannypx.foe.handler.fetch.ChummerHandler.instance().sample()) + PADDING * 2;
        int chummerX = -1, chummerW = chummer == null ? 0 : chummerWidth(font, chummer);
        if (chummer != null && middleX - leftEnd >= chummerW + PADDING * 2) chummerX = leftEnd + (middleX - leftEnd - chummerW) / 2;
        chummerInBar = chummerX >= 0;
        // The community event goes in the bigger gap: after the level bar or before the balance (only the right one
        // when the chummer's in the left). If neither gap fits it, it's left out, so it never runs into the location
        // in the middle.
        Component community = community0;
        int communityX = -1;
        if (community != null) {
            int gap = PADDING;
            int w = font.width(community);
            int middleLeft = middleX;
            int middleRight = middleX + middleW;
            int leftRoom = chummerInBar ? -1 : middleLeft - leftEnd;
            int rightRoom = rightStart - middleRight;
            if (leftRoom >= rightRoom && leftRoom >= w + gap * 2) communityX = leftEnd + (leftRoom - w) / 2;
            else if (rightRoom >= w + gap * 2) communityX = middleRight + (rightRoom - w) / 2;
        }

        guiGraphics.fill(0, 0, screenWidth, PADDING * 2 + font.lineHeight, alpha);
        guiGraphics.text(font, left, PADDING, PADDING, 0xFFFFFFFF, true);
        guiGraphics.text(font, middle, middleX, PADDING, 0xFFFFFFFF, true);
        guiGraphics.text(font, right, screenWidth - font.width(right) - PADDING, PADDING, 0xFFFFFFFF, true);
        if (communityX >= 0) guiGraphics.text(font, community, communityX, PADDING, 0xFFFFFFFF, true);
        if (chummerX >= 0) drawChummer(guiGraphics, font, chummer, chummerX);
    }

    /// The chummer was drawn in the bar this frame (so its own panel stays hidden).
    static boolean chummerInBar = false;
    /// Whether the bar has room for one, as it is now.
    private static boolean chummerRoom = true;

    /// The chummer goes in the bar: its box isn't used.
    static boolean takesChummer() {
        return Configs.hudConfig.chummerInTopBar.get() && shown() && chummerRoom;
    }

    /// The chummer's picture's size in the bar (bigger with the badge over the time), and the gap before its time.
    private static final int CHUMMER_ICON = 12, CHUMMER_ICON_BIG = 14, CHUMMER_GAP = 2;
    /// The short badge: the server's badge cut to its first letter (its left 8 pixels) and its right edge (2).
    private static final int SHORT_LEFT = 8, SHORT_RIGHT = 2;

    /// The rarity's badge (the server's own box), or "" without a rarity.
    private static Component chummerRarity(dannypx.foe.handler.fetch.ChummerHandler.ChummerInfo c) {
        Component badge = ChummerPanelElement.badge(c.getRarity());
        return badge == null ? Component.empty() : badge;
    }

    private static Component chummerTime(dannypx.foe.handler.fetch.ChummerHandler.ChummerInfo c) {
        long s = (c.remainingMs() + 999) / 1000;
        ChatFormatting color = s > 120 ? ChatFormatting.GREEN : s > 60 ? ChatFormatting.YELLOW : ChatFormatting.RED;
        return Component.literal(String.format(Locale.ROOT, "%d:%02d", s / 60, s % 60)).withStyle(color);
    }

    private static dannypx.foe.type.ChummerStyle chummerStyle() {
        return Configs.hudConfig.chummerBarStyle.get();
    }

    /// The short badge's width (0 without a rarity).
    private static int shortWidth(Font font, Component rarity) {
        int w = font.width(rarity);
        return w <= 0 ? 0 : Math.min(w, SHORT_LEFT + SHORT_RIGHT);
    }

    static int chummerWidth(Font font, dannypx.foe.handler.fetch.ChummerHandler.ChummerInfo c) {
        Component rarity = chummerRarity(c);
        int time = font.width(chummerTime(c));
        return switch (chummerStyle()) {
            case SHORT_BESIDE -> { int b = shortWidth(font, rarity); yield (b > 0 ? b + CHUMMER_GAP : 0) + CHUMMER_ICON + CHUMMER_GAP + time; }
            case SHORT_CORNER -> CHUMMER_ICON_BIG + 3 + time;
            default -> CHUMMER_ICON_BIG + CHUMMER_GAP + Math.max(font.width(rarity), time);
        };
    }

    /// The rarity's badge cut short: its first letter and its right edge, drawn at `x`, its top at `y`.
    private static void drawShortBadge(GuiGraphicsExtractor g, Font font, Component rarity, int x, int y) {
        int w = font.width(rarity);
        if (w <= 0) return;
        if (w <= SHORT_LEFT + SHORT_RIGHT) {
            PanelElement.drawText(g, font, rarity.getVisualOrderText(), x, y);
            return;
        }
        // the badge's left part where it is, then its right edge just after it
        g.enableScissor(x, y - 2, x + SHORT_LEFT, y + font.lineHeight + 2);
        PanelElement.drawText(g, font, rarity.getVisualOrderText(), x, y);
        g.disableScissor();
        g.enableScissor(x + SHORT_LEFT, y - 2, x + SHORT_LEFT + SHORT_RIGHT, y + font.lineHeight + 2);
        PanelElement.drawText(g, font, rarity.getVisualOrderText(), x + SHORT_LEFT + SHORT_RIGHT - w, y);
        g.disableScissor();
    }

    /// The chummer's own model (the item the server shows on it), {@code size} pixels square.
    private static void drawIcon(GuiGraphicsExtractor g, dannypx.foe.handler.fetch.ChummerHandler.ChummerInfo c, int x, int y, int size) {
        g.pose().pushMatrix();
        g.pose().translate(x, y);
        g.pose().scale(size / 16f, size / 16f);
        g.item(dannypx.foe.handler.fetch.ChummerHandler.instance().icon(c), 0, 0);
        g.pose().popMatrix();
    }

    /// The chummer at `x`, in the style picked (see {@link dannypx.foe.type.ChummerStyle}).
    private static void drawChummer(GuiGraphicsExtractor g, Font font, dannypx.foe.handler.fetch.ChummerHandler.ChummerInfo c, int x) {
        Component rarity = chummerRarity(c);
        Component time = chummerTime(c);
        int timeW = font.width(time);
        switch (chummerStyle()) {
            case SHORT_BESIDE -> {
                int b = shortWidth(font, rarity);
                if (b > 0) drawShortBadge(g, font, rarity, x, PADDING);
                int ix = x + (b > 0 ? b + CHUMMER_GAP : 0);
                drawIcon(g, c, ix, PADDING - 2, CHUMMER_ICON);
                g.text(font, time, ix + CHUMMER_ICON + CHUMMER_GAP, PADDING, 0xFFFFFFFF, true);
            }
            case SHORT_CORNER -> {
                drawIcon(g, c, x + 2, PADDING - 3, CHUMMER_ICON_BIG);
                drawShortBadge(g, font, rarity, x, PADDING + 5);
                g.text(font, time, x + CHUMMER_ICON_BIG + 3, PADDING, 0xFFFFFFFF, true);
            }
            default -> {
                int col = Math.max(font.width(rarity), timeW);
                int cx = x + CHUMMER_ICON_BIG + CHUMMER_GAP;
                drawIcon(g, c, x, PADDING - 3, CHUMMER_ICON_BIG);
                PanelElement.drawText(g, font, rarity.getVisualOrderText(), cx + (col - font.width(rarity)) / 2, 3);
                g.text(font, time, cx + (col - timeW) / 2, PADDING + 5, 0xFFFFFFFF, true);
            }
        }
    }

    /// Package-private for tests: whether "(min/max)" reads as a level range: both numbers, the first no higher
    /// (the scoreboard's line can hold something else, like "29/28").
    static boolean rangeMakesSense(String min, String max) {
        try {
            return Integer.parseInt(min.replaceAll("[^0-9]", "")) <= Integer.parseInt(max.replaceAll("[^0-9]", ""));
        } catch (NumberFormatException e) {
            return false;
        }
    }

    /// The spot you're at within the location (Big Bear Dock...), as the middle shows it, or null: for the FOE-R
    /// style's location box.
    static Component spot() {
        BossEventHandler boss = BossEventHandler.instance();
        String spot = boss.getSubLocation().getString().replaceAll("[\\uE000-\\uF8FF]", "").trim();
        String learnedSpot = spot.isEmpty() ? dannypx.foe.handler.logic.SpotHandler.instance().current() : null;
        if (learnedSpot != null) return Component.literal(learnedSpot).withStyle(ChatFormatting.GRAY);
        if (!spot.isEmpty()) return Component.literal(spot).withStyle(boss.getSubLocation().getStyle().getColor() == null
                ? net.minecraft.network.chat.Style.EMPTY.withColor(ChatFormatting.GRAY) : boss.getSubLocation().getStyle());
        if (dannypx.foe.handler.logic.PetLocationHandler.inCypressHub()) return Component.literal("Spawn").withStyle(ChatFormatting.GRAY);
        return null;
    }

    /// The location's climate in its colours ("Subtropical"), or null.
    static Component climate(String location) {
        Climate climate = CLIMATES.get(location.toLowerCase(Locale.ROOT).replaceAll("[^a-z]", ""));
        return climate == null ? null : climate.tag();
    }

    /// "ᴄᴏᴍ 88.9K/100K (352)": the community total, the goal and (in brackets) your contribution,
    /// or null before it's been read (or when turned off).
    private static Component communityText() {
        if (!Configs.hudConfig.topBarShowCommunity.get() || dannypx.foe.handler.logic.CommunityEventHandler.communityInTimers()) return null;
        dannypx.foe.handler.logic.CommunityEventHandler event = dannypx.foe.handler.logic.CommunityEventHandler.instance();
        if (!event.hasData() || event.total().isEmpty()) return null;
        MutableComponent text = Component.empty()
                .append(Component.literal("ᴄᴏᴍ ").withStyle(ChatFormatting.GRAY))
                .append(Component.literal(dannypx.foe.handler.logic.CommunityEventHandler.shortNumber(event.total())).withStyle(ChatFormatting.AQUA));
        if (!event.goal().isEmpty()) {
            text.append(Component.literal("/").withStyle(ChatFormatting.DARK_GRAY))
                    .append(Component.literal(dannypx.foe.handler.logic.CommunityEventHandler.shortNumber(event.goal())).withStyle(ChatFormatting.WHITE));
        }
        if (event.contribution() >= 0) {
            text.append(Component.literal(" (").withStyle(ChatFormatting.DARK_GRAY))
                    .append(Component.literal(dannypx.foe.handler.logic.CommunityEventHandler.shortNumber(String.valueOf(event.contribution()))).withStyle(ChatFormatting.GOLD))
                    .append(Component.literal(")").withStyle(ChatFormatting.DARK_GRAY));
        }
        return text;
    }

    enum Climate {
        SUBTROPICAL("Subtropical", 0x4FB07A, 0x47F7D6),
        SUBARCTIC("Subarctic", 0x53A1C1, 0x98B7CA),
        SEMI_ARID("Semi-Arid", 0xE6902E, 0xE4B76D),
        SAVANNA("Savanna", 0xBAC153, 0xE2DD7E),
        CONTINENTAL("Continental", 0xA4A9AB, 0xE5EBE8),
        RAINFOREST("Rainforest", 0x569579, 0x2ADD8E),
        MEDITERRANEAN("Mediterranean", 0x80C4EF, 0xB0D8F3),
        OCEANIC("Oceanic", 0x397FAC, 0x319CE3),
        MONSOON("Monsoon", 0x6141DF, 0x7B93E2),
        ARID("Arid", 0xFD3535, 0xC12D2D);

        private final String name;
        private final int from;
        private final int to;

        Climate(String name, int from, int to) {
            this.name = name;
            this.from = from;
            this.to = to;
        }

        Component tag() {
            MutableComponent out = Component.empty();
            int n = name.length();
            for (int i = 0; i < n; i++) {
                float t = n == 1 ? 0 : (float) i / (n - 1);
                out.append(Component.literal(String.valueOf(name.charAt(i))).withColor(lerp(from, to, t)));
            }
            return out;
        }

        private static int lerp(int a, int b, float t) {
            int r = Math.round(((a >> 16) & 0xFF) + (((b >> 16) & 0xFF) - ((a >> 16) & 0xFF)) * t);
            int g = Math.round(((a >> 8) & 0xFF) + (((b >> 8) & 0xFF) - ((a >> 8) & 0xFF)) * t);
            int bl = Math.round((a & 0xFF) + ((b & 0xFF) - (a & 0xFF)) * t);
            return (r << 16) | (g << 8) | bl;
        }
    }
}
