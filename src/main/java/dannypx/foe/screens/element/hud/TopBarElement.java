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
 * FOE's always-on top bar: name, level and level progress on the left; location,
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
        PLACE("Place", 1), SPOT("Spot", 1), CLIMATE("Climate", 1), WEATHER("Weather", 1), TIME("Game time", 1),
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
            List.of(Piece.PLACE, Piece.SPOT, Piece.CLIMATE, Piece.WEATHER, Piece.TIME),
            List.of(Piece.BALANCE, Piece.CREDITS, Piece.CATCHES, Piece.TPS, Piece.FPS, Piece.CLOCK));

    /// Pieces that stand together: the left's, the middle's and the right's (always the first three of an order), or some
    /// you've put in the free room between those, their middle `at` percent of the way across.
    public record Group(float at, List<Piece> pieces) {}

    private static final List<Group> START_ORDER = List.of(new Group(0, START.get(0)), new Group(50, START.get(1)), new Group(100, START.get(2)));

    private static String orderOf = null;
    private static List<Group> order = START_ORDER;

    /// Where the pieces are: on the left, in the middle, on the right and anywhere between, yours or FOE+'s.
    public static List<Group> order() {
        String now = Configs.hudConfig.topBarOrder.get();
        if (!now.equals(orderOf)) {
            order = read(now);
            orderOf = now;
        }
        return order;
    }

    /// Package-private for tests: "NAME,LEVEL|PLACE|CLOCK|30.5:WEATHER,TIME" as its groups. Every piece is in there once:
    /// one that's not written (new since, say) goes where FOE+ has it.
    static List<Group> read(String text) {
        if (text.isBlank()) return START_ORDER;
        List<Group> out = new ArrayList<>(List.of(new Group(0, new ArrayList<>()), new Group(50, new ArrayList<>()), new Group(100, new ArrayList<>())));
        EnumSet<Piece> seen = EnumSet.noneOf(Piece.class);
        String[] groups = text.split("\\|", -1);
        for (int i = 0; i < groups.length; i++) {
            List<Piece> into = i < 3 ? out.get(i).pieces : new ArrayList<>();
            String names = groups[i];
            float at = 0;
            if (i >= 3) {
                int c = names.indexOf(':');
                try {
                    at = Float.parseFloat(names.substring(0, Math.max(0, c)).trim());
                } catch (NumberFormatException e) {
                    continue;
                }
                if (!(at >= 0 && at <= 100)) continue;
                names = names.substring(c + 1);
            }
            for (String n : names.split(",")) for (Piece p : Piece.values())
                if (p.name().equals(n.trim().toUpperCase(Locale.ROOT)) && seen.add(p)) into.add(p);
            if (i >= 3 && !into.isEmpty()) out.add(new Group(at, into));
        }
        for (int i = 0; i < 3; i++) for (Piece p : START.get(i)) if (seen.add(p)) out.get(i).pieces.add(p);
        return out;
    }

    /// Keeps another order (FOE+'s own: kept as nothing).
    public static void order(List<Group> to) {
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < to.size(); i++) {
            Group g = to.get(i);
            if (i >= 3 && g.pieces.isEmpty()) continue;
            if (i > 0) b.append('|');
            if (i >= 3) b.append(String.format(Locale.ROOT, "%.1f:", g.at));
            b.append(String.join(",", g.pieces.stream().map(Piece::name).toList()));
        }
        Configs.hudConfig.topBarOrder.accept(to.equals(START_ORDER) ? "" : b.toString());
        Configs.hudConfig.save();
    }

    /// The pieces in FOE+'s own order, as the page lists them.
    public static List<List<Piece>> start() {
        return START;
    }

    /// Back to FOE+'s own order.
    public static void startOver() {
        order(START_ORDER);
    }

    public static boolean moved() {
        return !order().equals(START_ORDER);
    }

    /// What gives way on a narrow screen, a few at a time, the least missed first (null: the words before the numbers).
    private static final List<EnumSet<Piece>> GIVE = new ArrayList<>();
    static {
        GIVE.add(EnumSet.noneOf(Piece.class));
        GIVE.add(EnumSet.of(Piece.CLIMATE));
        GIVE.add(EnumSet.of(Piece.WEATHER, Piece.TIME));
        GIVE.add(EnumSet.of(Piece.LEVEL_BAR));
        GIVE.add(EnumSet.of(Piece.TPS, Piece.FPS));
        GIVE.add(null);
        GIVE.add(EnumSet.of(Piece.CLOCK));
        GIVE.add(EnumSet.of(Piece.INSTANCE));
        GIVE.add(EnumSet.of(Piece.SPOT));
    }

    /// One group of the bar with what's left at a step down (see GIVE). `sample`: a piece with nothing to show now shows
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
            case CLIMATE -> {
                // the spot takes the climate's place, keeping the bar short
                Component spot = cfg.topBarShowSpot.get() ? spot() : null;
                if (spot != null && !"Spawn".equals(spot.getString())) return null;
                Climate climate = CLIMATES.get(boss.getLocation().getString().toLowerCase(Locale.ROOT).replaceAll("[^a-z]", ""));
                return climate == null ? null : boxed(climate);
            }
            case WEATHER -> { return boss.getTime().getString().isBlank() ? null : some(apart(boss.getWeather())); }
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

    /// The weather's icons with a space between each two: the server (and a storm of our own beside its icons) puts them
    /// right against each other ("⚠☂"). Package-private for tests.
    static Component apart(Component icons) {
        MutableComponent out = Component.empty().withStyle(icons.getStyle());
        int[] was = {' '};
        icons.visit((style, text) -> {
            StringBuilder b = new StringBuilder();
            text.codePoints().forEach(cp -> {
                // the "as a picture" mark belongs to the icon before it, and the server's own spacing stays as it is
                boolean icon = !Character.isWhitespace(cp) && cp != 0xFE0F && !(cp >= 0xE000 && cp <= 0xF8FF);
                if (icon && was[0] != ' ') b.append(' ');
                b.appendCodePoint(cp);
                if (cp != 0xFE0F) was[0] = icon ? cp : ' ';
            });
            out.append(Component.literal(b.toString()).withStyle(style));
            return java.util.Optional.empty();
        }, net.minecraft.network.chat.Style.EMPTY);
        return out;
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
        if (width < dots) return Component.empty();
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
        drawBar(guiGraphics, font, screenWidth, alpha, false, communityText());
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
        List<Spot> drawn = drawBar(g, mc.font, width, Math.round(Configs.hudConfig.topBarOpacity.get() / 100f * 255f) << 24, true, communityText());
        g.pose().popMatrix();
        float k = scale / factor;
        return drawn.stream().map(s -> new Spot(s.piece, s.group, s.from * k, s.to * k)).toList();
    }

    /// Where a piece is on the bar as it was drawn there, from and to, in the menu's own pixels.
    public record Spot(Piece piece, int group, float from, float to) {}

    /// How high that is, in the menu's own pixels.
    public static int previewHeight(float factor) {
        return (int) Math.ceil((PADDING * 2 + Minecraft.getInstance().font.lineHeight) * dannypx.foe.utils.HudScale.crisp(Configs.hudConfig.topBarScale.get()) / factor);
    }

    /// The least room between two groups: what you've put somewhere yourself can stand close to the others.
    public static final int FREE_GAP = 4;

    private static int gap(int a, int b) {
        return a >= 3 || b >= 3 ? FREE_GAP : SIDE_GAP;
    }

    /// How much bigger a pixel of the bar is than one of a menu `factor` times the game's GUI scale.
    public static float previewScale(float factor) {
        return dannypx.foe.utils.HudScale.crisp(Configs.hudConfig.topBarScale.get()) / factor;
    }

    /// Lays the bar out across `screenWidth` and draws it. `sample`: for the page, which is told where each piece is.
    private static List<Spot> drawBar(GuiGraphicsExtractor guiGraphics, Font font, int screenWidth, int alpha, boolean sample, Component community0) {
        // On a narrow screen (a laptop, a big GUI scale) things give way one at a time, the least
        // missed first, until what's between the sides fits there. If even that doesn't fit, it's cut
        // short with "…". Nothing ever draws over anything else.
        List<Group> groups = order();
        int n = groups.size(), step = 0;
        Component[] text = new Component[n];
        int[] x = new int[n], w = new int[n];
        int leftEnd, rightStart;
        // what's between the left and the right, as it comes along the bar
        List<Integer> inner = new ArrayList<>();
        boolean fits;
        for (; ; step++) {
            for (int i = 0; i < n; i++) {
                text[i] = side(groups.get(i).pieces, step, sample);
                w[i] = font.width(text[i]);
                x[i] = i == 1 ? screenWidth / 2 - w[i] / 2 : Math.round(groups.get(i).at / 100f * screenWidth) - w[i] / 2;
            }
            leftEnd = PADDING + w[0];
            rightStart = screenWidth - PADDING - w[2];
            inner.clear();
            int room = rightStart - leftEnd;
            for (int i = 1; i < n; i++) if (i != 2 && w[i] > 0) {
                inner.add(i);
                room -= w[i];
            }
            inner.sort(java.util.Comparator.comparingInt(i -> 2 * x[i] + w[i]));
            if (inner.isEmpty()) room -= SIDE_GAP * 2;
            else for (int k = 0; k <= inner.size(); k++) room -= gap(k == 0 ? 0 : inner.get(k - 1), k == inner.size() ? 2 : inner.get(k));
            fits = room >= 0;
            if (fits || step == GIVE.size() - 1) break;
        }
        noRoom = gone(step);
        x[0] = PADDING;
        List<Spot> spots = new ArrayList<>();
        int[] end = new int[n];
        if (fits) {
            // each where it's been put, moved over only as far as it has to be to stay clear of the others
            int from = leftEnd, last = 0;
            for (int i : inner) {
                x[i] = Math.max(x[i], from + gap(last, i));
                from = x[i] + w[i];
                last = i;
            }
            int to = rightStart;
            last = 2;
            for (int k = inner.size() - 1; k >= 0; k--) {
                int i = inner.get(k);
                x[i] = Math.min(x[i], to - gap(i, last) - w[i]);
                to = x[i];
                last = i;
            }
            for (int i : inner) end[i] = x[i] + w[i];
        } else {
            // (the sides don't even fit by themselves: they're cut)
            int both = Math.max(0, screenWidth - PADDING * 2 - SIDE_GAP);
            if (w[0] + w[2] > both) {
                // (half each, and what the shorter one doesn't need goes to the longer one)
                int half = both / 2, l = w[2] <= half ? both - w[2] : w[0] <= half ? w[0] : half;
                text[0] = cut(font, text[0], Math.min(w[0], l));
                text[2] = cut(font, text[2], Math.min(w[2], both - l));
                w[0] = font.width(text[0]);
                w[2] = font.width(text[2]);
                leftEnd = PADDING + w[0];
                rightStart = screenWidth - PADDING - w[2];
            }
            // and what's between them is one piece, cut to the room there is
            MutableComponent all = Component.empty();
            int[] in = new int[n];
            for (int i : inner) {
                if (font.width(all) > 0) all.append(Component.literal("   "));
                in[i] = font.width(all);
                all.append(text[i]);
            }
            Component one = cut(font, all, Math.max(0, rightStart - leftEnd - SIDE_GAP * 2));
            int oneW = font.width(one), oneX = Math.min(Math.max(screenWidth / 2 - oneW / 2, leftEnd + SIDE_GAP), rightStart - SIDE_GAP - oneW);
            for (int i : inner) {
                x[i] = oneX + in[i];
                end[i] = oneX + oneW;
                text[i] = Component.empty();
            }
            if (!inner.isEmpty()) {
                int first = inner.getFirst();
                text[first] = one;
                w[first] = oneW;
                if (!sample) inner.subList(1, inner.size()).clear();
            }
        }
        x[2] = rightStart;
        end[0] = leftEnd;
        end[2] = screenWidth - PADDING;
        if (sample) for (int i = 0; i < n; i++) {
            int g = i;
            side(groups.get(i).pieces, step, true, (p, before) -> {
                float from = x[g] + font.width(before[0]), to = from + font.width(before[1]);
                // (a group that had to be cut: what's left of it)
                if (from < end[g] - 2) spots.add(new Spot(p, g, from, Math.min(to, end[g])));
            });
        }
        // the free room between the groups, from and to
        List<int[]> gaps = new ArrayList<>();
        int clear = leftEnd;
        for (int i : inner) {
            if (x[i] > clear) gaps.add(new int[]{clear, x[i]});
            clear = Math.max(clear, end[i] > 0 ? end[i] : x[i] + w[i]);
        }
        gaps.add(new int[]{clear, rightStart});
        // The chummer you're in the range of goes between your name and the location (when it fits there).
        dannypx.foe.handler.fetch.ChummerHandler.ChummerInfo chummer = Configs.hudConfig.showChummerPanel.get() && Configs.hudConfig.chummerInTopBar.get()
                ? dannypx.foe.handler.fetch.ChummerHandler.instance().inRange() : null;
        // (in Move HUDs, what one looks like: it's where the chummer goes, so it has no box there)
        if (chummer == null && Configs.hudConfig.showChummerPanel.get() && Configs.hudConfig.chummerInTopBar.get()
                && Minecraft.getInstance().gui.screen() instanceof dannypx.foe.screens.MoveElementScreen) chummer = dannypx.foe.handler.fetch.ChummerHandler.instance().sample();
        // (with something of yours in the free room: in the first gap that's big enough)
        int tries = n > 3 ? gaps.size() : 1, sampleW = chummerWidth(font, dannypx.foe.handler.fetch.ChummerHandler.instance().sample());
        chummerRoom = gaps.subList(0, tries).stream().anyMatch(g -> g[1] - g[0] >= sampleW + PADDING * 2);
        int chummerX = -1, chummerW = chummer == null ? 0 : chummerWidth(font, chummer);
        if (chummer != null) for (int i = 0; i < tries && chummerX < 0; i++) {
            int[] g = gaps.get(i);
            if (g[1] - g[0] < chummerW + PADDING * 2) continue;
            chummerX = g[0] + (g[1] - g[0] - chummerW) / 2;
            gaps.remove(i);
        }
        chummerInBar = chummerX >= 0;
        // The community event goes in the biggest gap that's left. If that doesn't fit it, it's left out, so it never
        // runs into anything.
        int communityX = -1;
        if (community0 != null) {
            int cw = font.width(community0);
            int[] most = null;
            for (int[] g : gaps) if (most == null || g[1] - g[0] > most[1] - most[0]) most = g;
            if (most != null && most[1] - most[0] >= cw + PADDING * 2) communityX = most[0] + (most[1] - most[0] - cw) / 2;
        }

        guiGraphics.fill(0, 0, screenWidth, PADDING * 2 + font.lineHeight, alpha);
        guiGraphics.text(font, text[0], x[0], PADDING, 0xFFFFFFFF, true);
        for (int i : inner) guiGraphics.text(font, text[i], x[i], PADDING, 0xFFFFFFFF, true);
        guiGraphics.text(font, text[2], x[2], PADDING, 0xFFFFFFFF, true);
        if (communityX >= 0) guiGraphics.text(font, community0, communityX, PADDING, 0xFFFFFFFF, true);
        if (chummerX >= 0) drawChummer(guiGraphics, font, chummer, chummerX);
        return spots;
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
