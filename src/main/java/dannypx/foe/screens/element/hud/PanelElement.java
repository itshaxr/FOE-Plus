package dannypx.foe.screens.element.hud;

import dannypx.foe.FishOnMCExtras;
import dannypx.foe.config.Configs;
import dannypx.foe.handler.logic.LoadingHandler;
import dannypx.foe.helper.HudLayout;
import dannypx.foe.screens.element.Element;
import dannypx.foe.type.Alignment;
import dannypx.foe.type.PanelTheme;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.Identifier;

import java.util.ArrayList;
import java.util.List;

/**
 * Text panel drawn in the FishOnMC-Extras-Collab (FOE) style: a translucent box with a themed
 * border and the title set into the top edge. Layout and border pieces ported from FOECollab's
 * QuestHud / Theming (AGPL-3.0).
 * <p>
 * Subclasses supply the title, the lines, and their config values; this class handles anchoring,
 * scaling and drawing, and keeps {@link #width}/{@link #height} current for the Move Elements screen.
 */
public abstract class PanelElement extends Element {
    private static final int PADDING = 8;
    private static final int LINE_SPACING = 2;

    protected PanelElement(float xPos, float yPos, Alignment alignment, Component message, boolean isCopy) {
        super(120, 60, xPos, yPos, alignment, message, isCopy);
        // Give the editor a sensible starting size. The HUD panels are created during client
        // init, before Minecraft has a font, so only measure when one exists (render() keeps the
        // size current afterwards).
        Font font = Minecraft.getInstance().font;
        if (font != null) this.updateSize(this.buildLines(), font);
    }

    /// Where each HUD was last drawn on screen (GUI pixels: x, y, width, height), by its id: for scrolling one with
    /// the mouse while chat is open.
    public static final java.util.Map<String, int[]> DRAWN = new java.util.concurrent.ConcurrentHashMap<>();
    /// When each was drawn, and the same for the preview copies (the HUD mover's): for HUDs set beside another.
    public static final java.util.Map<String, Long> DRAWN_AT = new java.util.concurrent.ConcurrentHashMap<>();
    public static final java.util.Map<String, int[]> COPY_DRAWN = new java.util.concurrent.ConcurrentHashMap<>();
    public static final java.util.Map<String, Long> COPY_DRAWN_AT = new java.util.concurrent.ConcurrentHashMap<>();

    /// While a picture of a whole screen is drawn (Share Setup): a HUD with nothing to show has a few made-up lines, not all.
    public static boolean few = false;

    /// Shown in its own place even when it's inside another HUD (the HUD Editor's preview of it).
    public boolean showAlone = false;

    /// This panel's look from the HUD Editor (spacing, colours, picture, hidden lines).
    public String lookId() {
        return this.getClass().getSimpleName();
    }

    protected dannypx.foe.handler.store.HudLooks.Look look() {
        return dannypx.foe.handler.store.HudLooks.get(lookId());
    }

    /// How tall the panel is with its fuller sample text (or its live text, if longer), at its size: for laying out.
    public int measuredHeight() {
        Font font = Minecraft.getInstance().font;
        List<Component> sample = new ArrayList<>(this.previewLines());
        int lines = Math.max(sample.size(), this.lines().size());
        int room = Math.max(picRoom(sample), picRoom(this.lines()));
        return Math.round(((Math.max(lines, 1) - 1) * lineHeight(font) + PADDING * 5 + pad() * 2 + room) * dannypx.foe.utils.HudScale.crisp(scale()));
    }

    /// The size it's drawn at.
    public float drawnScale() {
        return dannypx.foe.utils.HudScale.crisp(scale());
    }

    /// The empty room round its border, at its size.
    public int frameInset() {
        return Math.round(PADDING * dannypx.foe.utils.HudScale.crisp(scale()));
    }

    /// The panel's own see-through setting (0-100), for the HUD Editor.
    public int defaultOpacity() {
        return opacityPercent();
    }

    /// The panel's title in its own words (for the HUD Editor's list).
    public Component titleText() {
        return this.title();
    }

    /// Package-private for tests: the lines without the ones hidden in the HUD Editor.
    static List<Component> withoutHidden(List<Component> lines, List<String> hidden) {
        if (hidden == null || hidden.isEmpty()) return lines;
        List<Component> out = new ArrayList<>();
        List<String> keys = dannypx.foe.handler.store.HudLooks.keys(lines.stream().map(Component::getString).toList());
        for (int i = 0; i < lines.size(); i++) if (keys.get(i) == null || !hidden.contains(keys.get(i))) out.add(lines.get(i));
        // No two blank lines in a row where something was hidden between them.
        List<Component> tidy = new ArrayList<>();
        for (Component l : out) {
            if (l.getString().isBlank() && !tidy.isEmpty() && tidy.getLast().getString().isBlank()) continue;
            tidy.add(l);
        }
        return tidy;
    }

    /// The lines as they'd show (before hiding), for the HUD Editor's list of lines.
    public List<Component> allLinesForEditor() {
        List<Component> lines = new ArrayList<>(this.lines());
        if (lines.isEmpty()) lines.addAll(this.previewLines());
        return lines;
    }

    //region Subclass hooks
    protected abstract Component title();

    /// The panel's lines; return an empty list to hide the panel.
    protected abstract List<Component> lines();

    /// Shown in the Move Elements screen when there is no live data yet.
    protected abstract List<Component> previewLines();

    protected abstract boolean enabled();

    /// Whether it's there at all: on, and part of the HUD Style you use (FOE-R has its own pet box).
    public boolean turnedOn() {
        return enabled();
    }

    /// Whether it's a box others can be joined to in the HUD Style you use.
    boolean carries() {
        return turnedOn();
    }

    protected abstract float configX();

    protected abstract float configY();

    protected abstract Alignment configAlignment();

    protected abstract float scale();

    protected abstract int opacityPercent();

    /// Right-aligned text when anchored on the right, like FOE.
    protected boolean alignTextToAnchor() {
        return true;
    }

    /// Every line centred in the panel (the warning box uses this).
    protected boolean centerText() {
        return false;
    }

    /// The lines' alignment the player picked (AUTO: the panel's own way).
    protected dannypx.foe.type.TextAlign textAlign() {
        return dannypx.foe.type.TextAlign.AUTO;
    }

    /// The HUDs on screen now, by their look's name: {x, y, width, height}.
    public static java.util.Map<String, int[]> drawnNow() {
        java.util.Map<String, int[]> out = new java.util.HashMap<>();
        long now = System.nanoTime();
        DRAWN.forEach((id, r) -> {
            Long at = DRAWN_AT.get(id);
            if (at != null && now - at < 1_000_000_000L) out.put(id, new int[]{r[0], r[1], r[2], r[3]});
        });
        return out;
    }

    /// Whether its lines are in the middle of its box, as it's drawn now.
    public boolean centred() {
        dannypx.foe.type.TextAlign a = look().textAlign() != dannypx.foe.type.TextAlign.AUTO ? look().textAlign() : textAlign();
        return a == dannypx.foe.type.TextAlign.CENTER || a == dannypx.foe.type.TextAlign.AUTO && centerText();
    }

    /// Package-private for tests: where a line `w` wide starts between `left` and `right`.
    static int lineX(dannypx.foe.type.TextAlign align, boolean center, boolean anchorRight, int left, int right, int w) {
        return switch (align) {
            case LEFT -> left;
            case RIGHT -> right - w;
            case CENTER -> left + (right - left - w) / 2;
            case AUTO -> center ? left + (right - left - w) / 2 : anchorRight ? right - w : left;
        };
    }

    /// An item box drawn beside the text. An empty stack draws an empty box (the "nothing here" state).
    public record PanelIcon(net.minecraft.world.item.ItemStack stack, int borderColor, boolean locked) {
        public PanelIcon(net.minecraft.world.item.ItemStack stack, int borderColor) { this(stack, borderColor, false); }
    }

    /// The bait lock's red padlock in a box's bottom-right corner, inside it.
    static void drawLock(GuiGraphicsExtractor g, int x, int y, int size) {
        int px = Math.max(1, size / 14);
        int w = (dannypx.foe.helper.LockIcon.SIZE + 2) * px;
        dannypx.foe.helper.LockIcon.draw(g, x + size - w, y + size - w, px);
    }

    /// Optional item boxes beside the text, side by side (the pet HUD shows the pet and its held item).
    /// It has pictures (the pet and its item, the bait).
    public boolean hasIcons() {
        return !icons().isEmpty();
    }

    protected List<PanelIcon> icons() {
        return List.of();
    }

    /// Pictures put into lines with {@link #inlineItem}, by their key.
    private static final java.util.Map<String, net.minecraft.world.item.ItemStack> INLINE = new java.util.HashMap<>();
    static { dannypx.foe.handler.logic.MemoryGuard.register("panelPictures", INLINE::size, INLINE::clear); }
    private static final String INLINE_KEY = "foe:item:";
    /// A picture of FOE+'s own (a texture) in a line, in place of an item: "foe:item:tex:<namespace:path>".
    private static final String INLINE_TEX = INLINE_KEY + "tex:";

    /// A player's face (from their skin) in a line: "foe:item:head:<name>".
    private static final String INLINE_HEAD = INLINE_KEY + "head:";

    /// A player's face, the size of the letters, put into a line; null when their skin isn't known here (they aren't on
    /// the server's player list).
    public static Component inlineHead(String name) {
        if (name == null || name.isBlank()) return null;
        var mc = net.minecraft.client.Minecraft.getInstance();
        if (mc.getConnection() == null || mc.getConnection().getPlayerInfo(name) == null) return null;
        return Component.literal("  ").withStyle(s -> s.withInsertion(INLINE_HEAD + name));
    }

    /// FOE+'s own picture (16 × 16 room, any square texture, drawn sharp) put into a line, like {@link #inlineItem}.
    public static Component inlinePicture(net.minecraft.resources.Identifier texture) {
        return Component.literal(INLINE_ROOM).withStyle(s -> s.withInsertion(INLINE_TEX + texture));
    }

    /// A small item picture in a line of text (the bait by its name): room in the line, with the picture drawn
    /// in it, the size of the letters. Nothing for an empty stack.
    public static Component inlineItem(net.minecraft.world.item.ItemStack stack) {
        if (stack == null || stack.isEmpty()) return Component.empty();
        if (INLINE.size() > 256) INLINE.clear();
        String key = INLINE_KEY + System.identityHashCode(stack);
        INLINE.put(key, stack);
        return Component.literal(INLINE_ROOM).withStyle(s -> s.withInsertion(key));
    }

    /// The room a picture takes in a line: four spaces (16 pixels), the picture centred in it.
    static final String INLINE_ROOM = "    ";

    /// Package-private for tests: the picture's size and where it goes in its room {x offset, y offset, size}, for
    /// a room `roomW` pixels wide on a line of letters `letterH` pixels tall.
    static int[] inlinePlace(int roomW, int letterH) {
        // full size (16 pixels) by normal text, its line given a little more room; smaller by tiny text
        int size = letterH >= 8 ? Math.min(16, roomW) : Math.max(4, Math.min(letterH + letterH / 2, roomW - 2));
        return new int[]{(roomW - size) / 2, (letterH - size) / 2, size};
    }

    /// Draws the pictures in a piece of a line drawn at (x, y).
    private void drawInline(GuiGraphicsExtractor g, Font font, Component part, int x, int y) {
        int[] at = {x};
        int letterH = tiny ? 5 : 8;
        part.visit((style, str) -> {
            int w = font.width(Component.literal(str).withStyle(style));
            String ins = style.getInsertion();
            if (ins != null && ins.startsWith(INLINE_HEAD)) {
                var conn = net.minecraft.client.Minecraft.getInstance().getConnection();
                var info = conn == null ? null : conn.getPlayerInfo(ins.substring(INLINE_HEAD.length()));
                if (info != null) {
                    int size = Math.min(w, letterH);
                    net.minecraft.client.gui.components.PlayerFaceExtractor.extractRenderState(g, info.getSkin(), at[0] + (w - size) / 2, y + (letterH - size) / 2, size);
                }
            } else if (ins != null && ins.startsWith(INLINE_TEX)) {
                net.minecraft.resources.Identifier tex = net.minecraft.resources.Identifier.tryParse(ins.substring(INLINE_TEX.length()));
                if (tex != null) {
                    int[] p = inlinePlace(w, letterH);
                    g.blit(net.minecraft.client.renderer.RenderPipelines.GUI_TEXTURED, tex, at[0] + p[0], y + p[1], 0f, 0f, p[2], p[2], p[2], p[2]);
                }
            } else if (ins != null && ins.startsWith(INLINE_KEY)) {
                net.minecraft.world.item.ItemStack stack = INLINE.get(ins);
                if (stack != null && !stack.isEmpty()) {
                    int[] p = inlinePlace(w, letterH);
                    // drawn as it is: no tile behind it
                    g.pose().pushMatrix();
                    g.pose().translate(at[0] + p[0], y + p[1]);
                    g.pose().scale(p[2] / 16f, p[2] / 16f);
                    g.item(stack, 0, 0);
                    g.pose().popMatrix();
                }
            }
            at[0] += w;
            return java.util.Optional.empty();
        }, net.minecraft.network.chat.Style.EMPTY);
    }

    /// Called just before a line is drawn, so a panel can draw something behind it.
    /// The server's rarity and variant badges (COMMON ... MYTHICAL, SPECIAL, ALBINO ... FABLED, CANDY CANE): drawn a pixel
    /// higher than the text around them, where they sit level with it. Package-private for tests.
    static boolean isBadge(int cp) {
        return (cp >= 0xF033 && cp <= 0xF037) || cp == 0xF092 || (cp >= 0xF041 && cp <= 0xF044) || cp == 0xF225;
    }

    /// A line of a panel, its badges a pixel higher (see {@link #isBadge}); every other piece where it was.
    static void drawText(GuiGraphicsExtractor g, Font font, net.minecraft.util.FormattedCharSequence seq, int x, int y) {
        boolean[] any = {false};
        seq.accept((i, style, cp) -> {
            if (isBadge(cp) && !TAGS.equals(style.getFont())) { any[0] = true; return false; }
            return true;
        });
        if (!any[0]) {
            g.text(font, seq, x, y, 0xFFFFFFFF, true);
            return;
        }
        // split into runs of badges and runs of the rest, drawn one after another
        List<net.minecraft.network.chat.Style> styles = new ArrayList<>();
        List<Integer> cps = new ArrayList<>();
        seq.accept((i, style, cp) -> { styles.add(style); cps.add(cp); return true; });
        java.util.function.IntPredicate raised = k -> isBadge(cps.get(k)) && !TAGS.equals(styles.get(k).getFont());
        int cx = x, start = 0;
        for (int k = 1; k <= cps.size(); k++) {
            if (k < cps.size() && raised.test(k) == raised.test(start)) continue;
            final int from = start, to = k;
            net.minecraft.util.FormattedCharSequence part = sink -> {
                for (int j = from; j < to; j++) if (!sink.accept(j - from, styles.get(j), cps.get(j))) return false;
                return true;
            };
            g.text(font, part, cx, raised.test(from) ? y - 1 : y, 0xFFFFFFFF, true);
            cx += font.width(part);
            start = k;
        }
    }

    /// Where the text may reach on the right (before the item boxes), for {@link #beforeLine}.
    protected int lineRightEdge = 0;

    /// A box's frame drawn on the screen's own pixels: the same thickness on all four sides at any panel or GUI
    /// scale (a plain outline at an in-between scale comes out thicker on some sides than others), and thin: half
    /// a panel pixel, never less than one screen pixel.
    /// An item as big as fits in `size` panel units at (x, y), centred there, each of its pixels a whole number of
    /// screen pixels and placed on the screen's own pixels.
    static void crispItem(GuiGraphicsExtractor g, net.minecraft.world.item.ItemStack stack, int x, int y, int size) {
        crispItem(g, stack, x, y, size, false);
    }

    /// `exact`: the picture is drawn at just the size asked for, when whole screen pixels per texture pixel would
    /// make it much smaller (a size picked with a slider shows every step).
    static void crispItem(GuiGraphicsExtractor g, net.minecraft.world.item.ItemStack stack, int x, int y, int size, boolean exact) {
        var pose = g.pose();
        org.joml.Vector2f a = pose.transformPosition(x, y, new org.joml.Vector2f());
        org.joml.Vector2f b = pose.transformPosition(x + size, y + size, new org.joml.Vector2f());
        double gui = net.minecraft.client.Minecraft.getInstance().getWindow().getGuiScale();
        double screenSize = (b.x - a.x) * gui;
        int perTexel = Math.max(1, (int) Math.floor(screenSize / 16.0 + 0.0001));
        float texel = perTexel;
        if (exact && screenSize / 16.0 - perTexel > 0.1) texel = (float) (screenSize / 16.0);
        int drawn = Math.round(texel * 16);
        int sx = (int) Math.round(a.x * gui + (screenSize - drawn) / 2.0);
        int sy = (int) Math.round(a.y * gui + ((b.y - a.y) * gui - drawn) / 2.0);
        pose.pushMatrix();
        pose.identity();
        pose.scale((float) (1.0 / gui), (float) (1.0 / gui));
        pose.translate(sx, sy);
        pose.scale(texel, texel);
        g.item(stack, 0, 0);
        pose.popMatrix();
    }

    static void crispOutline(GuiGraphicsExtractor g, int x, int y, int w, int h, int color) {
        crispOutline(g, x, y, w, h, color, 2);
    }

    /// The same, `thickness` half panel pixels thick (whole screen pixels, at least one).
    static void crispOutline(GuiGraphicsExtractor g, int x, int y, int w, int h, int color, int thickness) {
        var pose = g.pose();
        org.joml.Vector2f a = pose.transformPosition(x, y, new org.joml.Vector2f());
        org.joml.Vector2f b = pose.transformPosition(x + w, y + h, new org.joml.Vector2f());
        double gui = net.minecraft.client.Minecraft.getInstance().getWindow().getGuiScale();
        int ax = (int) Math.round(a.x * gui), ay = (int) Math.round(a.y * gui);
        int bx = (int) Math.round(b.x * gui), by = (int) Math.round(b.y * gui);
        double perPixel = (b.x - a.x) * gui / Math.max(1, w);
        // a whole panel pixel thick (it was half one, and looked thin next to the item)
        int t = Math.max(1, (int) Math.round(perPixel * Math.max(1, thickness) / 2.0));
        pose.pushMatrix();
        pose.identity();
        pose.scale((float) (1.0 / gui), (float) (1.0 / gui));
        g.fill(ax, ay, bx, ay + t, color);
        g.fill(ax, by - t, bx, by, color);
        g.fill(ax, ay + t, ax + t, by - t, color);
        g.fill(bx - t, ay + t, bx, by - t, color);
        pose.popMatrix();
    }

    protected void beforeLine(GuiGraphicsExtractor guiGraphics, Font font, Component line, int x, int y) {
    }

    /// The scale the panel is being drawn at (for where its hover lines are on screen).
    private float drawScale = 1f;

    private static final long LINES_REFRESH_NS = 50_000_000L;
    private List<Component> cachedLines = null;
    private long cachedAtNs = 0L;
    /// Whether the cached lines were built as a column of another HUD's box (see [#columnLines]).
    private boolean cachedAsColumn = false;
    /// Building its lines as a column of another HUD's box: its title on a line across at the top, as a HUD inside
    /// another has, not on the box.
    private boolean asColumn = false;
    /// Drawing as a column of another HUD's box: its lines only, no box, border or title of its own.
    private boolean columnMode = false;
    /// Its box drawn this much wider to the left and right, and at least this tall inside, for the HUDs beside it.
    private int boxGrowLeft = 0, boxGrowRight = 0, boxInnerMin = 0;
    /// With HUDs beside it: the box in pieces, one for each at its own height, so a shorter one leaves no empty box over or
    /// under it (see [#boxParts]). Null: one plain box.
    private List<int[]> boxParts = null;
    /// How far a column beside a HUD reaches back over that HUD's outer margin (their text ends up 12 apart).
    private static final int COLUMN_OVERLAP = PADDING * 2 + 4;
    private int cachedOuterWidth = 0, cachedOuterHeight = 0;

    /// The item boxes' size and the gap between them (the pet panel's are bigger).
    protected int iconSize() { return 18; }

    /// How thick the coloured border round each picture box is, in half panel pixels (2: one pixel).
    protected int iconBorder() { return 2; }

    /// How big the `index`th picture is in its box of `box` (it sits centred in it).
    protected int iconPicture(int index, int box) { return box - 4; }

    /// The pictures drawn at exactly their size (see [#crispItem]).
    protected boolean iconPictureExact() { return false; }
    protected int iconGap() { return 3; }

    /// A short line (the pet's "Max Luck"), or null: just above the item boxes, centred on them, when they're in a row of
    /// their own; after its first line when they're beside its text.
    protected Component iconCaption() { return null; }

    /// Whether its pictures, beside its text, go under its first lines instead of in a column of their own (the pet's,
    /// under its level bar): those lines then have the whole width.
    protected boolean picturesUnder() { return false; }

    /// The last line over its pictures (the pet's level bar), when [#picturesUnder]; none in it: its first line is.
    protected boolean overPictures(Component line) { return false; }

    /// Whether its pictures are in a row at its top (it has HUDs inside it) instead of beside its text.
    private boolean iconsInRow = false;
    /// With HUDs inside it and its pictures beside its text: how many lines are its own (the pictures sit beside
    /// those), else -1.
    private int ownLinesBeside = -1;

    /// With its pictures under its first lines: which line is the last one over them, and how many lines the pictures are
    /// beside (-1 and 0: they're in a column of their own, or in a row).
    private int linesOver = -1, linesBeside = 0;

    private int iconSpace() {
        if (iconsInRow) return 0;
        int n = this.icons().size();
        return n == 0 ? 0 : n * iconSize() + (n - 1) * iconGap() + PADDING;
    }

    /// How tall the text part has to be for the item boxes to fit inside the box.
    private int iconInnerHeight() {
        // the usual 18-pixel boxes always fitted: those panels keep their height
        if (iconsInRow || linesOver >= 0 || this.icons().isEmpty() || iconSize() <= 18) return 0;
        return iconSize() + 4 - PADDING;
    }

    /// Whether the line over them is just the level bar (not letters over them too).
    private boolean barOver = false;

    /// From the top of the line over the pictures: where they can start, clear of the level bar, or of letters.
    private int underFrom() { return (tiny ? 7 : 8) + (barOver ? 0 : 2); }

    /// How far past the top of the last line beside them the pictures can go: to the box's edge, or clear of the title
    /// of the next HUD in the box.
    private int picturesPast(Font font) {
        int lh = lineHeight(font);
        return ownLinesBeside < 0 ? 11 : Math.min(11, lh + lh / 2 - 4);
    }

    /// Whether its title is a line in the box (no border, or FOE-R's).
    private boolean titleInside() {
        return !look().noTitle && (foeR() || theme(look()) == PanelTheme.OFF);
    }

    /// The last line its pictures are beside, when something has to stay clear of them under it (-1: nothing does).
    private int lastBeside() {
        return linesOver >= 0 ? linesOver + linesBeside : ownLinesBeside >= 0 ? ownLinesBeside - 1 + (titleInside() ? 1 : 0) : -1;
    }

    /// The room the pictures take beyond the lines they're beside (0: they fit).
    private int pictureRoom(Font font) {
        int last = lastBeside();
        if (last < 0) return 0;
        int from = linesOver >= 0 ? linesOver * lineHeight(font) + underFrom() : -1;
        return Math.max(0, from + iconSize() - last * lineHeight(font) - picturesPast(font));
    }
    //endregion

    /// This HUD's own lines as it shows them (its hidden ones left out, no blank lines at the ends), without its title:
    /// what it brings to a HUD it's inside.
    List<Component> partLines() {
        List<Component> lines = new ArrayList<>();
        if (isCopy || LoadingHandler.instance().isLoadingDone()) lines.addAll(this.lines());
        if (lines.isEmpty() && isCopy) lines.addAll(this.previewLines());
        lines = new ArrayList<>(withoutHidden(lines, look().hidden));
        while (!lines.isEmpty() && lines.getFirst().getString().isBlank()) lines.removeFirst();
        while (!lines.isEmpty() && lines.getLast().getString().isBlank()) lines.removeLast();
        if (shortBadgesOn()) lines.replaceAll(PanelElement::shortBadges);
        return lines;
    }

    /// Whether this HUD shows rarity badges (so the HUD Editor offers its own Badges setting).
    public boolean usesBadges() {
        return false;
    }

    /// Whether this HUD's rarity badges are short: its own Badges setting (HUD Editor), or Short rarity badges when
    /// that's Default.
    protected boolean shortBadgesOn() {
        String own = badges();
        if ("SHORT".equals(own)) return true;
        if ("FULL".equals(own)) return false;
        // inside another HUD: as that HUD's Badges setting says (it's set on the HUD they're shown in)
        String host = HudCombine.hostOf(lookId());
        if (host != null) {
            String theirs = dannypx.foe.handler.store.HudLooks.get(host).badges;
            if ("SHORT".equals(theirs)) return true;
            if ("FULL".equals(theirs)) return false;
        }
        return dannypx.foe.config.Configs.hudConfig.shortRarityBadges.get();
    }

    /// This HUD's own Badges setting (DEFAULT, SHORT or FULL; null is DEFAULT): its own settings entry when it has one,
    /// else its look (HUD Editor).
    public String badges() {
        var cfg = badgesConfig();
        return cfg != null ? cfg.get().name() : look().badges;
    }

    /// Sets this HUD's own Badges setting (DEFAULT, SHORT or FULL).
    public void setBadges(String value) {
        var cfg = badgesConfig();
        if (cfg != null) {
            cfg.accept(dannypx.foe.type.BadgeLength.valueOf(value));
            dannypx.foe.config.Configs.hudConfig.save();
        } else dannypx.foe.handler.store.HudLooks.edit(lookId()).badges = value;
    }

    /// The HUD's own settings entry for its badges (the Quests panels have one), or null.
    protected me.fzzyhmstrs.fzzy_config.validation.misc.ValidatedEnum<dannypx.foe.type.BadgeLength> badgesConfig() {
        return null;
    }

    /// Whether this HUD, or one inside it, shows rarity badges (so the HUD Editor offers its Badges setting).
    public boolean badgesHere() {
        if (usesBadges()) return true;
        for (String id : HudCombine.members(lookId())) {
            PanelElement m = HudCombine.part(id, true);
            if (m != null && m.usesBadges()) return true;
        }
        return false;
    }

    /// FOE+'s own font of little badges (its short rarity badges among them).
    static final net.minecraft.network.chat.FontDescription TAGS = new net.minecraft.network.chat.FontDescription.Resource(
            net.minecraft.resources.Identifier.fromNamespaceAndPath(dannypx.foe.FishOnMCExtras.MOD_ID, "tags"));

    /// Package-private for tests: the line with its rarity badges short (the server's COMMON ... MYTHICAL as FOE+'s
    /// C ... M, the variants as A, M, T and F, the same characters in FOE+'s font, and GIGANTIC as G); the rest as it was.
    /// The server's rarity (COMMON ... MYTHICAL) and variant (ALBINO, MELANISTIC, TROPHY, FABLED) badges: FOE+'s
    /// font has a short one for each, under the same character.
    static boolean isBadgeGlyph(char c) {
        return (c >= '\uF033' && c <= '\uF037') || (c >= '\uF041' && c <= '\uF044');
    }

    public static Component shortBadges(Component line) {
        boolean[] any = {false};
        line.visit((st, str) -> {
            for (int i = 0; i < str.length(); i++) {
                char c = str.charAt(i);
                if ((isBadgeGlyph(c) && !TAGS.equals(st.getFont())) || (c == '\uE910' && TAGS.equals(st.getFont()))) any[0] = true;
            }
            return java.util.Optional.empty();
        }, net.minecraft.network.chat.Style.EMPTY);
        if (!any[0]) return line;
        MutableComponent out = Component.empty().withStyle(line.getStyle());
        line.visit((st, str) -> {
            StringBuilder run = new StringBuilder();
            for (int i = 0; i < str.length(); i++) {
                char c = str.charAt(i);
                boolean rarity = isBadgeGlyph(c) && !TAGS.equals(st.getFont());
                boolean gigantic = c == '\uE910' && TAGS.equals(st.getFont());
                if (!rarity && !gigantic) {
                    run.append(c);
                    continue;
                }
                if (!run.isEmpty()) { out.append(Component.literal(run.toString()).withStyle(st)); run.setLength(0); }
                out.append(Component.literal(String.valueOf(gigantic ? '\uE911' : c)).withStyle(st.withFont(TAGS)));
            }
            if (!run.isEmpty()) out.append(Component.literal(run.toString()).withStyle(st));
            return java.util.Optional.empty();
        }, net.minecraft.network.chat.Style.EMPTY);
        return out;
    }

    /// The HUD each line inside this one came from (the HUDs combined into it), so it draws its own bars.
    private final java.util.Map<Component, PanelElement> lineOwners = new java.util.IdentityHashMap<>();

    private static final String PAIR_KEY = "foe:pair";
    /// The room between the two columns of a HUD split in two.
    static final int PAIR_GAP = 10;

    /// Whether this line is two lines side by side (a HUD in two columns): never cut into name and number columns.
    static boolean isPair(Component line) {
        return PAIR_KEY.equals(line.getStyle().getInsertion());
    }

    /// Package-private for tests: the lines in two columns, the first half on the left and the rest on the right, the
    /// right ones all starting at the same place. Left as they are when there are too few, or when one is a line
    /// across, has its own right-hand part or a picture (those are drawn by where they are in the line).
    static List<Component> twoColumns(List<Component> lines, java.util.function.ToIntFunction<Component> width) {
        if (lines.size() < 3) return lines;
        for (Component l : lines) if (isRule(l) || l.getString().indexOf('\t') >= 0 || hasInline(l)) return lines;
        int half = (lines.size() + 1) / 2;
        int leftMax = 0;
        for (int i = 0; i < half; i++) leftMax = Math.max(leftMax, width.applyAsInt(lines.get(i)));
        List<Component> out = new ArrayList<>(half);
        for (int i = 0; i < half; i++) {
            Component left = lines.get(i);
            if (i + half >= lines.size()) { out.add(left); continue; }
            int pad = leftMax - width.applyAsInt(left) + PAIR_GAP;
            out.add(Component.empty().withStyle(st -> st.withInsertion(PAIR_KEY)).append(left)
                    .append(Component.literal("".repeat(Math.max(1, pad))).withStyle(st -> st.withFont(PAIR_SPACE)))
                    .append(lines.get(i + half)));
        }
        return out;
    }

    /// Whether the line is lined up with FOE+'s one-pixel spaces (two columns, a table): never cut into name and
    /// number columns.
    static boolean hasGaps(Component line) {
        return line.visit((style, str) -> PAIR_SPACE.equals(style.getFont()) ? java.util.Optional.of(Boolean.TRUE) : java.util.Optional.empty(),
                net.minecraft.network.chat.Style.EMPTY).isPresent();
    }

    /// FOE+'s one-pixel space (font fishonmcextras:gap_one), to line the right column up to the pixel.
    private static final net.minecraft.network.chat.FontDescription PAIR_SPACE = new net.minecraft.network.chat.FontDescription.Resource(
            net.minecraft.resources.Identifier.fromNamespaceAndPath(dannypx.foe.FishOnMCExtras.MOD_ID, "gap_one"));

    /// A HUD's lines as it brings them here: in two columns when it's set to (not at the tiny size, whose letters
    /// are narrower than the spaces lining them up).
    private List<Component> laidOut(PanelElement part, List<Component> lines) {
        Font font = Minecraft.getInstance().font;
        if (!tiny && part.look().twoColumns) lines = twoColumns(lines, font::width);
        // a HUD whose lines start together (the quests' badges): made one width, so they stay lined up however the
        // HUD they're shown in places its lines (centred, or to the right)
        if (!tiny && part.linesStartTogether()) lines = sameWidth(lines, font::width);
        return lines;
    }

    /// A HUD whose lines start together (the quests' badges, one under the other): they keep lined up when the text
    /// is centred or to the right. Every other HUD's lines are each placed on their own.
    protected boolean linesStartTogether() {
        return false;
    }

    /// A line kept as it is by [#sameWidth] (a heading over the lines, centred on its own).
    public static final String OWN_LINE_KEY = "foe:own_line";

    /// Package-private for tests: every line padded at its end (one-pixel spaces) to the widest one's width, but a line
    /// across, one with its own right-hand part or a picture, and a heading ([#OWN_LINE_KEY]), which are left alone.
    static List<Component> sameWidth(List<Component> lines, java.util.function.ToIntFunction<Component> width) {
        int max = 0;
        for (Component l : lines) if (padded(l)) max = Math.max(max, width.applyAsInt(l));
        List<Component> out = new ArrayList<>(lines.size());
        for (Component l : lines) {
            int pad = padded(l) ? max - width.applyAsInt(l) : 0;
            if (pad <= 0) { out.add(l); continue; }
            MutableComponent wrapped = Component.empty().withStyle(l.getStyle()).append(l.copy().withStyle(st -> st.withInsertion(null)))
                    .append(Component.literal("\uE001".repeat(pad)).withStyle(st -> st.withFont(PAIR_SPACE)));
            out.add(wrapped);
        }
        return out;
    }

    private static boolean padded(Component l) {
        return !isRule(l) && l.getString().indexOf('\t') < 0 && !hasInline(l) && !OWN_LINE_KEY.equals(l.getStyle().getInsertion());
    }

    /// Where each HUD inside this one is in it, as last drawn (screen units): its id and the line with its title
    /// ({x, y, w, h}), for the HUD mover's buttons. The first is this HUD's own (its title at the top).
    public final List<Section> sections = new ArrayList<>();
    public record Section(String id, int x, int y, int w, int h) {}
    /// The HUD each titled line across is the start of.
    private final java.util.Map<Component, String> ruleIds = new java.util.IdentityHashMap<>();

    /// Where a line was drawn (GUI pixels), and the HUD it's from: noted for the HUD Editor, so a line can be clicked.
    public record Spot(Component line, String owner, int x, int y, int w, int h) {}
    public boolean noteSpots = false;
    public final List<Spot> spots = new ArrayList<>();

    private void noteSpot(Component line, String owner, int x, int y, int w, int h) {
        if (noteSpots) spots.add(new Spot(line, owner, Math.round(x * drawScale), Math.round(y * drawScale), Math.round(w * drawScale), Math.round(h * drawScale)));
    }

    private void noteSection(String id, int x, int y, int w, int h) {
        sections.add(new Section(id, Math.round(x * drawScale), Math.round(y * drawScale), Math.round(w * drawScale), Math.round(h * drawScale)));
    }

    /// The HUD inside this one each titled line starts.
    private final java.util.Map<Component, PanelElement> ruleOwners = new java.util.IdentityHashMap<>();

    /// A HUD inside this one, drawn with its own look where it has one: its own box colour (or opacity) behind its
    /// part, its own border colour on its title's plate, its own title colour, its own text alignment. Package-private
    /// for tests: whether `member` has a box colour or opacity picked that differs from `host`'s (one never picked
    /// isn't its own: it's in the box's).
    static boolean ownBox(dannypx.foe.handler.store.HudLooks.Look member, dannypx.foe.handler.store.HudLooks.Look host) {
        return (member.boxColor & 0xFFFFFF) != 0 && (member.boxColor & 0xFFFFFF) != (host.boxColor & 0xFFFFFF)
                || member.opacity >= 0 && member.opacity != host.opacity;
    }

    /// The parts of the box with a background of their own: {top, bottom, colour}, one under the other.
    private List<int[]> ownBands(List<Component> lines, dannypx.foe.handler.store.HudLooks.Look look, int opacity, int from, int bottom, int lineHeight, Font font) {
        List<int[]> out = new ArrayList<>();
        int y = from - (lineHeight - font.lineHeight) / 2 - 1, n = 0, pictured = lastBeside();
        for (Component line : lines) {
            if (pictured >= 0 && n++ == pictured + 1) y += pictureRoom(font);
            // (a titled line of its own, like the Christmas Event's missions, is the HUD's too)
            PanelElement of = isRule(line) ? ruleOwners.getOrDefault(line, lineOwners.get(line)) : isIconRow(line) ? iconRows.get(line) : lineOwners.get(line);
            int rowH = isRule(line) ? (ruleTitle(line).isEmpty() ? lineHeight : lineHeight + RULE_TITLE_ROOM)
                    : isIconRow(line) ? lineHeight + iconRowRoom(line)
                    : lineHeight + (!tiny && hasInline(line) ? PIC_ROOM : 0);
            if (of != null && of != this && ownBox(of.look(), look)) {
                var pl = of.look();
                int rgb = (pl.boxColor & 0xFFFFFF) != 0 ? pl.boxColor & 0xFFFFFF : look.boxColor & 0xFFFFFF;
                int color = Math.round((pl.opacity >= 0 ? pl.opacity : opacity) / 100f * 255f) << 24 | rgb;
                int[] last = out.isEmpty() ? null : out.getLast();
                if (last != null && last[1] == y && last[2] == color) last[1] = y + rowH;
                else out.add(new int[]{y, y + rowH, color});
            }
            y += rowH;
        }
        // the last line's goes on to the box's bottom (no strip of the other colour under it)
        if (!out.isEmpty() && out.getLast()[1] >= y) out.getLast()[1] = Math.max(y, bottom);
        return out;
    }

    /// A background from `y0` to `y1`: `color`, with `bands` in theirs. Never one over another (twice as dark).
    private static void background(GuiGraphicsExtractor g, int l, int r, int y0, int y1, int color, List<int[]> bands) {
        int y = y0;
        for (int[] b : bands) {
            int a = Math.max(y, Math.min(y1, b[0])), z = Math.max(a, Math.min(y1, b[1]));
            if (a > y) g.fill(l, y, r, a, color);
            if (z > a) g.fill(l, a, r, z, b[2]);
            y = z;
        }
        if (y1 > y) g.fill(l, y, r, y1, color);
    }

    private List<Component> buildLines() {
        ruleIds.clear();
        ruleOwners.clear();
        iconRows.clear();
        List<Component> lines = new ArrayList<>(laidOut(this, partLines()));
        int ownCount = lines.size();
        // the HUDs inside this one, each under a line with its title
        List<PanelElement> owners = new ArrayList<>(java.util.Collections.nCopies(lines.size(), (PanelElement) null));
        boolean hasMembers = false;
        for (String id : HudCombine.members(lookId())) {
            PanelElement part = HudCombine.part(id, isCopy);
            if (part == null || !part.enabled()) continue;
            List<Component> more = laidOut(part, part.partLines());
            if (more.isEmpty()) continue;
            HudCombine.drawn(id);
            Component rule = titledRule(part.look().noTitle ? "" : part.shownTitle().getString());
            ruleIds.put(rule, id);
            ruleOwners.put(rule, part);
            lines.add(rule);
            owners.add(null);
            // its pictures (the pet and its item, the bait), in a row of their own under its title
            if (!part.icons().isEmpty()) {
                lines.add(iconRow(part));
                owners.add(part);
            }
            lines.addAll(more);
            for (int i = 0; i < more.size(); i++) owners.add(part);
            hasMembers = true;
        }
        // with HUDs inside it, its own pictures go in a row at its top too (beside the text they ran down the
        // whole box, over the HUDs inside it); on its own, when it's set to be narrow
        iconsInRow = !lines.isEmpty() && !this.icons().isEmpty() && dannypx.foe.handler.store.HudLooks.narrow(lookId(), hasMembers);
        boolean beside = !lines.isEmpty() && !iconsInRow && !this.icons().isEmpty();
        ownLinesBeside = hasMembers && beside ? ownCount : -1;
        // (after its first line, its caption's own row over the pictures made the box wider)
        Component caption = beside && ownCount > 0 ? iconCaption() : null;
        if (caption != null) lines.set(0, join(lines.getFirst(), Component.literal(" "), caption));
        // the pictures under its first lines, if there are any more of its own for them to be beside
        linesOver = -1;
        linesBeside = 0;
        if (beside && picturesUnder() && ownCount > 1 && !look().twoColumns && !look().columns) {
            int over = 0;
            for (int i = 0; i < ownCount; i++) if (overPictures(lines.get(i))) over = i;
            if (over < ownCount - 1) {
                linesOver = over;
                linesBeside = ownCount - 1 - over;
                barOver = overPictures(lines.get(over)) && lines.get(over).getString().endsWith("  ");
            }
        }
        if (iconsInRow) {
            lines.addFirst(iconRow(this));
            owners.addFirst(this);
        }
        if (tiny) lines.replaceAll(l -> isRule(l) || isIconRow(l) ? l : tinyText(l));
        lineOwners.clear();
        for (int i = 0; i < lines.size(); i++) if (owners.get(i) != null) lineOwners.put(lines.get(i), owners.get(i));
        if (look().noTitle) {
            // no title: nothing on top
        } else if (!lines.isEmpty() && foeR()) {
            lines.addFirst(foeRTitle(shownTitle(), titleColor()));
        } else if (!lines.isEmpty() && theme(look()) == PanelTheme.OFF) {
            lines.addFirst(titleColor() < 0 ? shownTitle().copy().withStyle(ChatFormatting.GRAY) : shownTitle());
        }
        // (a title inside the box is a line over them too)
        if (linesOver >= 0 && titleInside()) linesOver++;
        return lines;
    }

    private int lineHeight(Font font) {
        return (tiny ? 6 : font.lineHeight) + Math.max(0, Math.min(12, look().lineSpacing));
    }

    /// Set well under one screen pixel per text pixel: drawn at the smallest crisp size with FOE+'s tiny pixel
    /// font, so it shrinks further without letters losing pixels.
    private boolean tiny = false;
    static final net.minecraft.network.chat.FontDescription TINY = new net.minecraft.network.chat.FontDescription.Resource(
            Identifier.fromNamespaceAndPath(FishOnMCExtras.MOD_ID, "tiny"));

    /// Package-private for tests: the text in the tiny font, where it was in the game's own font (icons and the
    /// server's badges keep theirs).
    static Component tinyText(Component line) {
        net.minecraft.network.chat.MutableComponent out = Component.empty();
        line.visit((style, str) -> {
            net.minecraft.network.chat.Style st = style.getFont() == null || style.getFont().equals(net.minecraft.network.chat.FontDescription.DEFAULT)
                    ? style.withFont(TINY).withBold(false) : style;
            out.append(Component.literal(str).withStyle(st));
            return java.util.Optional.empty();
        }, net.minecraft.network.chat.Style.EMPTY);
        return out;
    }

    private int pad() {
        return Math.max(0, Math.min(16, look().padding));
    }

    /// Whether the picture picked for its title can show: on its own title, on the border or in FOE-R's heading.
    public boolean titlePicture() {
        String host = HudCombine.hostOf(lookId());
        return (foeR() || theme(look()) != PanelTheme.OFF && !"OFF".equals(look().frameMode())) && (host == null || !HudCombine.on(host));
    }

    /// The colour of its title (-1: its usual one): the one picked for it, or that of the box it's in, so a colour
    /// picked for a box is on every title in it.
    int titleColor() {
        String id = lookId();
        for (int i = 0; i < 4 && id != null; i++) {
            int c = dannypx.foe.handler.store.HudLooks.get(id).titleColor;
            if (c >= 0) return c;
            String host = HudCombine.hostOf(id);
            if (host == null) host = HudCombine.besideHost(id);
            id = host != null && HudCombine.onIfMade(host) ? host : null;
        }
        return -1;
    }

    /// The title, in the colour picked in the HUD Editor.
    private Component shownTitle() {
        dannypx.foe.handler.store.HudLooks.Look l = look();
        Component t = this.title();
        if (l.title != null && !l.title.isBlank()) {
            net.minecraft.network.chat.Style st = t.getStyle();
            if (st.isEmpty() && !t.getSiblings().isEmpty()) st = t.getSiblings().getFirst().getStyle();
            // in small capitals like FOE+'s own titles, so a name sits in the middle of its plate, clear of its edges
            t = Component.literal(dannypx.foe.helper.TextHelper.smallLetter(l.title)).withStyle(st);
        }
        int color = titleColor();
        t = color < 0 ? t : t.copy().withColor(color);
        return tiny ? tinyText(t) : t;
    }

    /// A line drawn as a panel draws it (the rarity badges raised a pixel), for FOE+'s other boxes.
    public static void drawLine(GuiGraphicsExtractor g, Font font, Component line, int x, int y) {
        drawText(g, font, line.getVisualOrderText(), x, y);
    }

    /// Put between two parts of a line, it puts the second part at the panel's right edge
    /// ("Lofoten Islands ⇥ 17:57").
    public static final Component TAB = Component.literal("\t");

    /// Package-private for tests: a two-part line as one ("Lofoten Islands  17:57"), or just the first part when the
    /// second is empty.
    public static Component joinTab(Component[] parts) {
        if (parts[1].getString().isBlank()) return parts[0];
        if (parts[0].getString().isBlank()) return parts[1];
        return Component.empty().append(parts[0]).append(Component.literal("  ")).append(parts[1]);
    }

    /// The parts of a line on either side of its TAB, or null when it has none.
    public static Component[] tabParts(Component line) {
        String t = line.getString();
        int i = t.indexOf('\t');
        return i < 0 ? null : new Component[]{slice(line, 0, i), slice(line, i + 1, t.length())};
    }

    private static int lineWidth(Component line, Font font) {
        Component[] parts = tabParts(line);
        return parts == null ? font.width(line) : font.width(parts[0]) + 12 + font.width(parts[1]);
    }

    /// A line cut into its name, its number(s), and what's in brackets after ("Total Shards ◆ ", "24128", "(43)"),
    /// for the column layout; null for a line with no number (a heading), which keeps the whole width.
    record Cols(Component label, Component value, Component extra) {}

    /// Package-private for tests.
    static Cols split(Component line) {
        String t = line.getString();
        int start = -1;
        for (int i = 0; i < t.length(); i++) {
            char c = t.charAt(i);
            if (Character.isDigit(c) || ((c == '$' || c == '+' || c == '-') && i + 1 < t.length() && Character.isDigit(t.charAt(i + 1)))) { start = i; break; }
        }
        if (start < 0) return null;
        int bracket = t.indexOf(" (", start);
        int end = bracket < 0 ? t.length() : bracket;
        return new Cols(slice(line, 0, start), slice(line, start, end), bracket < 0 ? Component.empty() : slice(line, bracket + 1, t.length()));
    }

    /// The characters from..to of a line, keeping their colours.
    public static Component slice(Component line, int from, int to) {
        net.minecraft.network.chat.MutableComponent out = Component.empty();
        int[] at = {0};
        line.visit((style, str) -> {
            int a = at[0], b = a + str.length();
            int s0 = Math.max(a, from), s1 = Math.min(b, to);
            if (s0 < s1) out.append(Component.literal(str.substring(s0 - a, s1 - a)).withStyle(style));
            at[0] = b;
            return java.util.Optional.empty();
        }, net.minecraft.network.chat.Style.EMPTY);
        return out;
    }

    /// The widest name, number and bracket among the lines, for the column layout.
    private static int[] colWidths(List<Component> lines, Font font) {
        int la = 0, va = 0, ea = 0;
        for (Component l : lines) {
            Cols c = split(l);
            if (c == null) continue;
            la = Math.max(la, font.width(c.label()));
            va = Math.max(va, font.width(c.value()));
            ea = Math.max(ea, font.width(c.extra()));
        }
        return new int[]{la, va, ea};
    }

    private static int colsWidth(int[] w) {
        return w[0] + 10 + w[1] + (w[2] > 0 ? 6 + w[2] : 0);
    }

    /// The picture picked for the title, or empty.
    private net.minecraft.world.item.ItemStack picture() {
        String id = look().picture;
        if (id == null || id.isEmpty()) return net.minecraft.world.item.ItemStack.EMPTY;
        Identifier key = Identifier.tryParse(id);
        if (key == null) return net.minecraft.world.item.ItemStack.EMPTY;
        return net.minecraft.core.registries.BuiltInRegistries.ITEM.getOptional(key)
                .map(net.minecraft.world.item.ItemStack::new).orElse(net.minecraft.world.item.ItemStack.EMPTY);
    }

    /// Outer size of the panel including the border, before scaling.
    private int outerWidth(List<Component> lines, Font font) {
        int max = look().columns
                ? Math.max(colsWidth(colWidths(lines, font)), lines.stream().filter(l -> split(l) == null).mapToInt(l -> lineWidth(l, font)).max().orElse(0))
                : lines.stream().mapToInt(l -> lineWidth(l, font)).max().orElse(0);
        int pic = picture().isEmpty() ? 0 : 11;
        if (linesOver >= 0) {
            // its pictures under its first lines: only the lines beside them need the room
            for (int i = linesOver + 1; i <= linesOver + linesBeside && i < lines.size(); i++)
                max = Math.max(max, lineWidth(lines.get(i), font) + iconSpace());
        } else {
            max += iconSpace();
        }
        if (!look().noTitle) max = Math.max(max, font.width(shownTitle()) + 8 + pic);
        return max + PADDING * 4 + pad() * 2;
    }

    /// A panel's width only grows straight away; it shrinks once it has been narrower for a few
    /// seconds. Countdowns ("2:10 left" → "59 left") change the width every second, which made
    /// centred or right-anchored panels jump sideways.
    private static final long SHRINK_AFTER_MS = 4_000L;
    /// Narrower by this little, the box keeps its width (clocks and counters change width as their digits change).
    static final int SMALL_SHRINK = 12;

    /// Package-private for tests: a box `shown` wide wanting to be `wanted` stays as it is.
    static boolean ignorable(int shown, int wanted) {
        return wanted < shown && shown - wanted <= SMALL_SHRINK;
    }
    private int shownWidth = -1;
    private long narrowerSince = -1L;
    /// Your changes to the HUDs its lines and its width were last worked out with.
    private int linesOf = -1, widthOf = -1;

    /// What a HUD shows has changed for good (another bait, its lock on or off), not just a number counting: its box
    /// fits it at once, on its own or in another HUD's.
    private String shows = null;
    private static long changedAt = 0L;
    static final long FIT_MS = 1_000L;

    protected final void shows(String what) {
        if (what.equals(shows)) return;
        if (shows != null) changedAt = System.currentTimeMillis();
        shows = what;
    }

    /// Package-private for tests.
    int steadyWidth(int wanted, long nowMs) {
        if (nowMs - changedAt < FIT_MS && nowMs >= changedAt) shownWidth = -1;
        // you changed it yourself (narrow, a line hidden, a HUD taken out): its new width at once
        int changes = dannypx.foe.handler.store.HudLooks.changes();
        if (widthOf != changes) {
            widthOf = changes;
            shownWidth = -1;
        }
        if (shownWidth < 0 || wanted >= shownWidth) {
            shownWidth = wanted;
            narrowerSince = -1L;
        } else if (ignorable(shownWidth, wanted)) {
            // a digit narrower ("1:10" after "0:59", "1m" after "59s"): never worth moving the box for
            narrowerSince = -1L;
        } else if (narrowerSince < 0) {
            narrowerSince = nowMs;
        } else if (nowMs - narrowerSince >= SHRINK_AFTER_MS) {
            shownWidth = wanted;
            narrowerSince = -1L;
        }
        return shownWidth;
    }

    private int outerHeight(List<Component> lines, Font font) {
        int inner = (Math.max(lines.size(), 1) - 1) * lineHeight(font) + pad() * 2 + picRoom(lines);
        return Math.max(inner, iconInnerHeight()) + PADDING * 5;
    }

    /// A line with a picture gets this many more pixels (half above, half below), so its full-size picture
    /// doesn't run into the lines next to it.
    static final int PIC_ROOM = 4;

    private int picRoom(Component line) {
        return !tiny && hasInline(line) ? PIC_ROOM : 0;
    }

    /// The extra room the lines need: their pictures, and titled rules' badges.
    private int picRoom(List<Component> lines) {
        int n = pictureRoom(Minecraft.getInstance().font);
        for (Component l : lines) n += isRule(l) ? (ruleTitle(l).isEmpty() ? 0 : RULE_TITLE_ROOM) : isIconRow(l) ? iconRowRoom(l) : picRoom(l);
        return n;
    }

    //region A combined HUD's pictures in a row of their own
    private static final String ICON_ROW_KEY = "foe:icons";
    /// The HUD each row of pictures belongs to.
    private final java.util.Map<Component, PanelElement> iconRows = new java.util.IdentityHashMap<>();

    /// A row as wide as `part`'s pictures (and their caption), for its pictures to be drawn in.
    private Component iconRow(PanelElement part) {
        Font font = Minecraft.getInstance().font;
        int n = part.icons().size();
        int w = n * part.iconSize() + (n - 1) * part.iconGap();
        Component caption = part.iconCaption();
        if (caption != null) w = Math.max(w, font.width(caption));
        int spaces = Math.max(1, (w + font.width(" ") - 1) / Math.max(1, font.width(" ")));
        Component row = Component.literal(" ".repeat(spaces)).withStyle(st -> st.withInsertion(ICON_ROW_KEY));
        iconRows.put(row, part);
        return row;
    }

    static boolean isIconRow(Component line) {
        String ins = line.getStyle().getInsertion();
        return ins != null && ins.equals(ICON_ROW_KEY);
    }

    /// The room a row of pictures takes beyond a line's: the boxes, a little gap, and the caption above them.
    private int iconRowRoom(Component row) {
        PanelElement part = iconRows.get(row);
        if (part == null) return 0;
        Font font = Minecraft.getInstance().font;
        int captionH = part.iconCaption() == null ? 0 : font.lineHeight + 2;
        return Math.max(0, captionH + part.iconSize() + 4 - lineHeight(font));
    }

    /// Draws `part`'s caption and picture boxes centred between `left` and `right`, from `y` down.
    private static void drawIconRow(GuiGraphicsExtractor g, Font font, PanelElement part, int left, int right, int y) {
        List<PanelIcon> icons = part.icons();
        int size = part.iconSize(), gap = part.iconGap();
        Component caption = part.iconCaption();
        int boxesW = icons.size() * size + (icons.size() - 1) * gap;
        if (caption != null) {
            g.text(font, caption, left + (right - left - font.width(caption)) / 2, y, 0xFFFFFFFF, true);
            y += font.lineHeight + 2;
        }
        int x = left + (right - left - boxesW) / 2;
        y += 1;
        List<int[]> frames = new ArrayList<>();
        int bt = part.iconBorder(), n = 0;
        for (PanelIcon icon : icons) {
            crispOutline(g, x, y, size, size, icon.borderColor(), bt);
            if (icon.stack() == null || icon.stack().isEmpty()) {
                g.fill(x + 1, y + 1, x + size - 1, y + size - 1, 0x55000000);
                g.text(font, "-", x + (size - font.width("-")) / 2, y + (size - font.lineHeight) / 2 + 1, 0xFF777777, false);
            } else {
                int pic = part.iconPicture(n, size);
                crispItem(g, icon.stack(), x + (size - pic) / 2, y + (size - pic) / 2, pic, part.iconPictureExact());
            }
            n++;
            frames.add(new int[]{x, y, icon.borderColor(), icon.locked() ? 1 : 0});
            x += size + gap;
        }
        if (!frames.isEmpty()) {
            g.nextStratum();
            for (int[] f : frames) {
                crispOutline(g, f[0], f[1], size, size, f[2], bt);
                if (f[3] == 1) drawLock(g, f[0], f[1], size);
            }
        }
    }
    //endregion

    private void updateSize(List<Component> lines, Font font) {
        this.width = Math.round(outerWidth(lines, font) * dannypx.foe.utils.HudScale.crisp(scale()));
        this.height = Math.round(outerHeight(lines, font) * dannypx.foe.utils.HudScale.crisp(scale()));
    }

    private void refreshLines(Font font, float scale) {
        // The text is rebuilt 20 times a second (as often as the game updates), not every frame:
        // at high frame rates building and measuring every panel's lines each frame cost a lot.
        // (only a little too small: the game's own letters at their smallest whole size)
        boolean nowTiny = scale() < scale * 0.88f;
        if (nowTiny != tiny) { tiny = nowTiny; cachedLines = null; }
        int changes = dannypx.foe.handler.store.HudLooks.changes();
        if (linesOf != changes) { linesOf = changes; cachedLines = null; }
        long nowNs = System.nanoTime();
        if (cachedAsColumn) { cachedLines = null; cachedAsColumn = false; }
        if (cachedLines == null || nowNs - cachedAtNs >= LINES_REFRESH_NS) {
            long p = dannypx.foe.handler.logic.FoeProfiler.mark();
            List<Component> built = this.buildLines();
            dannypx.foe.handler.logic.FoeProfiler.end("panel text: " + lookId(), p);
            p = dannypx.foe.handler.logic.FoeProfiler.mark();
            cachedLines = built;
            prepared.clear();
            preparedCols = null;
            preparedPicRoom = -1;
            cachedOuterWidth = outerWidth(cachedLines, font);
            cachedOuterHeight = outerHeight(cachedLines, font);
            cachedAtNs = nowNs;
            dannypx.foe.handler.logic.FoeProfiler.end("panel measure: " + lookId(), p);
        }
    }

    /// Its size on screen with the HUDs set beside it, before it's first drawn (Move HUDs takes hold of all of it).
    public void measureWhole() {
        Font font = Minecraft.getInstance().font;
        if (font == null || !enabled()) return;
        float scale = dannypx.foe.utils.HudScale.crisp(scale());
        refreshLines(font, scale);
        if (cachedLines.isEmpty()) return;
        int w = steadyWidth(cachedOuterWidth, System.currentTimeMillis()), h = cachedOuterHeight;
        List<Column> columns = showAlone ? List.of() : columns(font);
        w += grow(columns, true) + grow(columns, false);
        for (Column c : columns) h = Math.max(h, c.dy() + c.h());
        this.width = Math.round(w * scale);
        this.height = Math.round(h * scale);
    }

    @Override
    public void render(GuiGraphicsExtractor guiGraphics) {
        // (the HUD Editor shows one that's off too)
        if (!enabled() && !showAlone) return;
        // inside another HUD (that's showing): it shows there, not in its own place (but in the HUD Editor's preview)
        if (!showAlone && (HudCombine.shownInHost(lookId()) || HudCombine.shownBeside(lookId()))) {
            this.width = 0;
            this.height = 0;
            return;
        }

        Minecraft minecraft = Minecraft.getInstance();
        Font font = minecraft.font;

        if (!isCopy) {
            xPos = configX();
            yPos = configY();
            alignment = configAlignment();
        }

        float scale = dannypx.foe.utils.HudScale.crisp(scale());
        refreshLines(font, scale);
        List<Component> lines = cachedLines;
        int steadyWidth = steadyWidth(cachedOuterWidth, System.currentTimeMillis());
        this.width = Math.round(steadyWidth * scale);
        this.height = Math.round(cachedOuterHeight * scale);
        if (lines.isEmpty()) {
            // nothing to show, so no box for the HUDs joined to it: they show in their own places at once
            if (!isCopy) HudCombine.boxGone(lookId());
            return;
        }

        int screenWidth = (int) (minecraft.getWindow().getGuiScaledWidth() / scale);
        int screenHeight = (int) (minecraft.getWindow().getGuiScaledHeight() / scale);
        int outerWidth = steadyWidth;
        int outerHeight = cachedOuterHeight;

        boolean right = alignment == Alignment.TOP_RIGHT || alignment == Alignment.BOTTOM_RIGHT || alignment == Alignment.RIGHT;
        boolean bottom = alignment == Alignment.BOTTOM_LEFT || alignment == Alignment.BOTTOM_RIGHT || alignment == Alignment.BOTTOM;

        // the HUDs beside this one: columns of its box, to its left and right, all in the one box
        List<Column> columns = showAlone ? List.of() : columns(font);
        int leftW = grow(columns, true), rightW = grow(columns, false), unionH = outerHeight;
        for (Column c : columns) unionH = Math.max(unionH, c.dy() + c.h());
        int unionW = outerWidth + leftW + rightW;
        this.width = Math.round(unionW * scale);
        this.height = Math.round(unionH * scale);

        int anchorX = right ? screenWidth - Math.round(screenWidth * xPos) : Math.round(screenWidth * xPos);
        int anchorY = bottom ? screenHeight - Math.round(screenHeight * yPos) : Math.round(screenHeight * yPos);
        // Top/bottom-centre anchors keep the box centred on its spot, so it grows evenly both ways.
        boolean centered = alignment == Alignment.TOP || alignment == Alignment.BOTTOM || alignment == Alignment.CENTER;
        int outerX = centered ? anchorX - unionW / 2 : right ? anchorX - unionW : anchorX;
        int outerY = bottom ? anchorY - unionH : anchorY;

        // The panel stays exactly where you put it (only kept on screen). Panels don't push each
        // other around any more: they may overlap if that's how you place them.
        HudLayout.Rect wanted = new HudLayout.Rect(Math.round(outerX * scale), Math.round(outerY * scale),
                Math.round(unionW * scale), Math.round(unionH * scale));
        HudLayout.Rect placed = HudLayout.clamp(wanted, minecraft.getWindow().getGuiScaledWidth(), minecraft.getWindow().getGuiScaledHeight());
        outerX = Math.round(placed.x() / scale) + leftW;
        outerY = Math.round(placed.y() / scale);
        if (!isCopy) {
            DRAWN.put(lookId(), new int[]{placed.x(), placed.y(), placed.w(), placed.h(), bottom ? 1 : 0});
            DRAWN_AT.put(lookId(), System.nanoTime());
        } else {
            COPY_DRAWN.put(lookId(), new int[]{placed.x(), placed.y(), placed.w(), placed.h(), bottom ? 1 : 0});
            COPY_DRAWN_AT.put(lookId(), System.nanoTime());
        }

        guiGraphics.pose().pushMatrix();
        guiGraphics.pose().scale(scale, scale);
        drawScale = scale;
        long dp = dannypx.foe.handler.logic.FoeProfiler.mark();
        boxGrowLeft = leftW;
        boxGrowRight = rightW;
        boxInnerMin = unionH - PADDING * 5;
        int[][] places = columns.isEmpty() ? new int[0][] : placeColumns(columns, outerX, outerWidth);
        boxParts = columns.isEmpty() ? null : boxParts(columns, places, outerX, outerWidth, outerHeight - PADDING * 5);
        try {
            this.drawPanel(guiGraphics, font, lines, outerX, outerY, outerWidth, look().onRight(right));
        } finally {
            boxGrowLeft = boxGrowRight = boxInnerMin = 0;
            boxParts = null;
        }
        if (!columns.isEmpty()) drawColumns(guiGraphics, font, columns, places, outerY, outerHeight - PADDING * 5, look().onRight(right), scale);
        dannypx.foe.handler.logic.FoeProfiler.end("panel draw: " + lookId(), dp);
        guiGraphics.pose().popMatrix();
    }

    /// A HUD beside this one, as a column of its box: its lines and its size (panel units).
    /// `dy`: how far down it sits (where you dropped it, off the others at that side).
    private record Column(PanelElement part, List<Component> lines, int w, int h, boolean left, int dy) {}

    /// The HUDs set beside this one that have something to show, as columns.
    private List<Column> columns(Font font) {
        List<String> ids = HudCombine.besideOf(lookId());
        if (ids.isEmpty()) return List.of();
        List<Column> out = new ArrayList<>(ids.size());
        for (String id : ids) {
            PanelElement part = HudCombine.part(id, isCopy);
            if (part == null || part == this || !part.enabled()) continue;
            List<Component> lines = part.columnLines(tiny);
            if (lines.isEmpty()) continue;
            int h = part.cachedOuterHeight;
            int room = Math.max(0, cachedOuterHeight - h);
            out.add(new Column(part, lines, part.steadyWidth(part.cachedOuterWidth, System.currentTimeMillis()),
                    h, HudCombine.besideLeft(id), Math.round(room * HudCombine.besideDown(id))));
        }
        if (out.size() < 2) return out;
        // several at a side: from the top down, none over another
        List<Column> settled = new ArrayList<>(out.size());
        for (boolean left : new boolean[]{true, false}) {
            List<Column> side = new ArrayList<>(out);
            side.removeIf(c -> c.left() != left);
            side.sort(java.util.Comparator.comparingInt((Column c) -> c.dy() * 2 + c.h()));   // (by their middles)
            int[] at = HudCombine.settle(side.stream().mapToInt(Column::dy).toArray(), side.stream().mapToInt(Column::h).toArray(), SIDE_GAP, cachedOuterHeight);
            for (int i = 0; i < at.length; i++) {
                Column c = side.get(i);
                settled.add(new Column(c.part(), c.lines(), c.w(), c.h(), left, at[i]));
            }
        }
        return settled;
    }

    /// Between two at the same side, one over the other (their boxes end up PADDING * 2 further apart than this).
    private static final int SIDE_GAP = -4;

    /// How much wider the ones at its left (or right) make the box: as wide as the widest of them.
    private static int grow(List<Column> columns, boolean left) {
        int w = 0;
        for (Column c : columns) if (c.left() == left) w = Math.max(w, c.w() - COLUMN_OVERLAP);
        return w;
    }

    /// How tall it is without the ones beside it, on a HUD `on`'s scale (screen units).
    public int ownHeight(PanelElement on) {
        return Math.round(cachedOuterHeight * on.drawScale);
    }

    /// How tall it was drawn as a column of another HUD's box (screen units).
    public int columnHeight() {
        return Math.round(cachedOuterHeight * drawScale);
    }

    /// Its lines as a column of another HUD's box (its title on the box's top edge over its column, as on its own).
    List<Component> columnLines(boolean hostTiny) {
        if (tiny != hostTiny || !cachedAsColumn) { tiny = hostTiny; cachedLines = null; }
        int changes = dannypx.foe.handler.store.HudLooks.changes();
        if (linesOf != changes) { linesOf = changes; cachedLines = null; }
        long now = System.nanoTime();
        if (cachedLines == null || now - cachedAtNs >= LINES_REFRESH_NS) {
            asColumn = true;
            try {
                cachedLines = buildLines();
            } finally {
                asColumn = false;
            }
            cachedAsColumn = true;
            prepared.clear();
            preparedCols = null;
            preparedPicRoom = -1;
            Font font = Minecraft.getInstance().font;
            cachedOuterWidth = outerWidth(cachedLines, font);
            cachedOuterHeight = outerHeight(cachedLines, font);
            cachedAtNs = now;
        }
        return cachedLines;
    }

    /// Where each one beside it goes: its left edge and the line between it and this HUD (panel units). The line is the same
    /// for all at a side.
    private int[][] placeColumns(List<Column> columns, int outerX, int outerWidth) {
        int leftLine = Integer.MAX_VALUE, rightLine = Integer.MIN_VALUE;
        for (Column c : columns) {
            // half way between this HUD's text and theirs
            if (c.left()) leftLine = Math.min(leftLine, outerX + (COLUMN_OVERLAP - c.part().pad() + pad()) / 2);
            else rightLine = Math.max(rightLine, outerX + outerWidth - (COLUMN_OVERLAP - c.part().pad() + pad()) / 2);
        }
        int[][] out = new int[columns.size()][];
        for (int i = 0; i < out.length; i++) {
            Column c = columns.get(i);
            out[i] = c.left() ? new int[]{outerX - (c.w() - COLUMN_OVERLAP), leftLine} : new int[]{outerX + outerWidth - COLUMN_OVERLAP, rightLine};
        }
        return out;
    }

    /// Ends this near each other are drawn level.
    private static final int NEARLY_LEVEL = 8;

    /// The box in pieces, this HUD's own first and then one for each beside it, at its own height and width: {left, right,
    /// inside height, how far down its top is, which side (-1 left, 0 its own, 1 right)}. Where two meet, the line between
    /// them.
    private List<int[]> boxParts(List<Column> columns, int[][] places, int outerX, int outerWidth, int ownInner) {
        int[] own = {outerX + PADDING, outerX + outerWidth - PADDING, ownInner, 0, 0};
        List<int[]> out = new ArrayList<>();
        out.add(own);
        for (int i = 0; i < columns.size(); i++) {
            Column c = columns.get(i);
            int cx = places[i][0], line = places[i][1], inner = c.h() - PADDING * 5;
            out.add(c.left() ? new int[]{cx + PADDING, line, inner, c.dy(), -1} : new int[]{line, cx + c.w() - PADDING, inner, c.dy(), 1});
            own[c.left() ? 0 : 1] = line;
        }
        // more at a side than there's room for next to this HUD: they share one piece, down past its bottom (the last
        // was a box on its own, off this one's corner)
        for (int side : new int[]{-1, 1}) {
            List<int[]> there = new ArrayList<>(out);
            there.removeIf(p -> p[4] != side);
            if (there.size() < 2) continue;
            int[] first = there.getFirst(), last = there.getLast();
            int end = last[3] + last[2];
            if (end <= ownInner + NEARLY_LEVEL) continue;
            for (int[] p : there) { first[0] = Math.min(first[0], p[0]); first[1] = Math.max(first[1], p[1]); }
            first[2] = end - first[3];
            out.removeAll(there.subList(1, there.size()));
        }
        // ones that end nearly level end level (a step of a few pixels looked like a mistake)
        int low = 0;
        for (int[] p : out) low = Math.max(low, p[2] + p[3]);
        for (int[] p : out) if (low - p[2] - p[3] <= NEARLY_LEVEL) p[2] = low - p[3];
        return out;
    }

    /// The HUDs beside this one, each in its place in this one's box (drawn already), with a thin line between.
    private void drawColumns(GuiGraphicsExtractor g, Font font, List<Column> columns, int[][] places, int outerY, int ownInner,
                             boolean right, float scale) {
        int innerTop = outerY + PADDING * 2;
        for (int i = 0; i < columns.size(); i++) {
            Column c = columns.get(i);
            PanelElement p = c.part();
            int line = places[i][1];
            // the line between the two runs as far down as the shorter of them
            int lineTop = innerTop + c.dy(), lineBottom = outerY + PADDING * 3 + Math.min(c.h() + c.dy() - PADDING * 5, ownInner) - 2;
            if (lineBottom > lineTop) g.fill(line, lineTop, line + 1, lineBottom, 0x66FFFFFF);
            p.drawScale = scale;
            p.columnMode = true;
            try {
                p.drawPanel(g, font, c.lines(), places[i][0], outerY + c.dy(), c.w(), right);
            } finally {
                p.columnMode = false;
            }
            HudCombine.drawn(p.lookId());
        }
    }

    /// A line laid out once (its parts, widths and the glyph sequences the font draws), reused every frame until the
    /// panel's text is rebuilt (20 times a second at most): drawing it afresh each frame made a lot of garbage.
    private static final class Prep {
        Component[] tab;
        Component joined;
        boolean inline, hover;
        Cols cols;
        int width, tab0W, tab1W, labelW, valueW, extraW;
        net.minecraft.util.FormattedCharSequence seq, tab0, tab1, label, value, extra;
    }

    private final java.util.IdentityHashMap<Component, Prep> prepared = new java.util.IdentityHashMap<>();
    private int[] preparedCols = null;
    private int preparedPicRoom = -1;

    private Prep prep(Component line, Font font, boolean columns, boolean autoAlign) {
        Prep p = prepared.get(line);
        if (p != null) return p;
        p = new Prep();
        p.tab = tabParts(line);
        Component shown = line;
        if (p.tab != null && !autoAlign) {
            p.joined = joinTab(p.tab);
            shown = p.joined;
            p.tab = null;
        }
        p.inline = hasInline(shown);
        p.hover = HudHover.hasHover(shown);
        if (p.tab != null) {
            p.tab0 = p.tab[0].getVisualOrderText();
            p.tab1 = p.tab[1].getVisualOrderText();
            p.tab0W = font.width(p.tab0);
            p.tab1W = font.width(p.tab1);
        } else {
            p.cols = columns && !p.inline && !isPair(shown) && !hasGaps(shown) ? split(shown) : null;
            if (p.cols != null) {
                p.label = p.cols.label().getVisualOrderText();
                p.value = p.cols.value().getVisualOrderText();
                p.extra = p.cols.extra().getVisualOrderText();
                p.labelW = font.width(p.label);
                p.valueW = font.width(p.value);
                p.extraW = font.width(p.extra);
            }
            p.seq = shown.getVisualOrderText();
            p.width = font.width(p.seq);
        }
        if (prepared.size() > 256) prepared.clear();
        prepared.put(line, p);
        return p;
    }

    /// Whether from `from` to `to` a piece of the box has none of the ones that touch it there (`by`) beside it.
    private static boolean past(int[] part, List<int[]> by, int from, int to, int top) {
        for (int[] o : by) if (!(o[3] > part[3] && to <= top + o[3] || o[3] + o[2] < part[3] + part[2] && from >= top + o[3] + o[2] + PADDING * 3)) return false;
        return !by.isEmpty();
    }

    private void drawPanel(GuiGraphicsExtractor guiGraphics, Font font, List<Component> lines, int outerX, int outerY, int outerWidth, boolean right) {
        int lineHeight = lineHeight(font);
        dannypx.foe.handler.store.HudLooks.Look look = look();
        int pad = pad();
        int contentWidth = outerWidth - PADDING * 4 - pad * 2;

        // Same geometry as FOE: the border pieces sit PADDING outside the filled box.
        int top = outerY + PADDING;
        int contentLeft = outerX + PADDING * 2;
        int contentRight = contentLeft + contentWidth;
        int boxLeft = contentLeft - PADDING;
        int boxRight = contentRight + PADDING + pad * 2;
        contentLeft += pad;
        contentRight += pad;
        if (preparedPicRoom < 0) preparedPicRoom = picRoom(lines);
        sections.clear();
        spots.clear();
        // its title: on the border, or the box's first line where the look has it inside (FOE-R, no border)
        boolean titleInside = titleInside();
        noteSection(lookId(), contentLeft - pad, titleInside ? top + PADDING + pad - 3 : top - PADDING - 4, contentRight - contentLeft + pad * 2, titleInside ? lineHeight + 3 : 12);
        int innerHeight = Math.max((lines.size() - 1) * lineHeight + pad * 2 + preparedPicRoom, iconInnerHeight());
        // the whole box (with the HUDs beside this one in it): wider, and as tall as the tallest of them
        final int frameLeft = boxLeft - boxGrowLeft, frameRight = boxRight + boxGrowRight;
        final int frameInner = Math.max(innerHeight, boxInnerMin);

        int opacity = look.opacity >= 0 ? look.opacity : opacityPercent();
        int bgAlpha = (Math.round(opacity / 100f * 255f) << 24) | (look.boxColor & 0xFFFFFF);
        boolean foeR = foeR();
        boolean border = !"OFF".equals(look.frameMode());
        PanelTheme theme = theme(look);
        final int frameWhite = 0xFF000000 | (look.borderColor & 0xFFFFFF);
        boolean sprites = !foeR && border && theme != PanelTheme.OFF;
        // The frame is drawn on the screen's own pixels: at a size like 0.8 its one-pixel lines
        // fell between screen pixels, so some edges came out twice as thick as others and the
        // pieces didn't meet. Each frame pixel is now a whole number of screen pixels (the
        // nearest to the panel's size), and every piece's position is rounded to that grid.
        double gui = net.minecraft.client.Minecraft.getInstance().getWindow().getGuiScale();
        int pxPer = Math.max(1, Math.round((float) (drawScale * gui)));   // screen pixels per frame pixel
        float unit = (float) (pxPer / gui);                               // GUI units per frame pixel
        // below one screen pixel per frame pixel (a HUD made very small) it shrinks with the panel, unsnapped
        final float frameF = drawScale * gui < 1.0 ? 1f : drawScale / unit;    // panel units -> frame pixels

        if (!columnMode) {
            // with HUDs beside it, the box goes round each of them at its own height (no empty box under or over a
            // shorter one): drawn once for each, kept to its own piece, then this HUD's side where there's none beside it
            boolean many = boxParts != null && boxParts.size() > 1;
            List<int[]> parts = many ? boxParts : List.of(new int[]{frameLeft, frameRight, frameInner, 0, 0});
            int[] own = parts.getFirst();
            List<int[]> lefts = new ArrayList<>(), rights = new ArrayList<>();
            for (int[] p : parts) if (p[4] != 0) (p[4] < 0 ? lefts : rights).add(p);
            final int BIG = 100_000;
            for (int[] part : parts) {
                // the HUDs inside this one with a background of their own (in its own piece)
                int bh = part[2] + PADDING * 3;
                List<int[]> bands = part == own ? ownBands(lines, look, opacity, top + PADDING + pad, top + part[3] + bh, lineHeight, font) : List.of();
                if (!many) {
                    int in = foeR && border ? 5 : 0;
                    background(guiGraphics, frameLeft + in, frameRight - in, top + part[3] + (in > 0 ? 1 : 0), top + part[3] + bh - (in > 0 ? 3 : 0), bgAlpha, bands);
                    boxShape(guiGraphics, look, foeR, border, sprites, theme, frameWhite, frameF, frameLeft, frameRight, top + part[3], part[2], 0, true);
                    continue;
                }
                // what it touches at its left and right (nothing: that's an end of the box)
                List<int[]> before = part == own ? lefts : part[4] > 0 ? List.of(own) : List.of(), after = part == own ? rights : part[4] < 0 ? List.of(own) : List.of();
                boolean first = before.isEmpty(), last = after.isEmpty();
                // the background exactly to the line between the pieces (a scissor's edge is rounded to whole screen
                // pixels: two meeting at a line that isn't on one left a see-through gap between them)
                int y0 = top + part[3];
                boolean foeFill = foeR && border;
                int fl = part[0] + (first && foeFill ? 5 : 0), fr = part[1] - (last && foeFill ? 5 : 0);
                background(guiGraphics, fl, fr, y0 + (foeFill ? 1 : 0), y0 + bh - (foeFill ? 3 : 0), bgAlpha, bands);
                // the border: each piece's own stretch of it, reaching a little past the line so they always meet
                // (but where it goes past the one next to it, its corner there is drawn below: not this under it too,
                // whose straight edge stuck out of the corner)
                java.util.TreeSet<Integer> cuts = new java.util.TreeSet<>(List.of(-BIG, BIG));
                for (List<int[]> by : List.of(before, after)) for (int[] o : by) {
                    if (o[3] > part[3]) cuts.add(top + o[3]);
                    if (o[3] + o[2] < part[3] + part[2]) cuts.add(top + o[3] + o[2] + PADDING * 3);
                }
                int sl = first ? part[0] : frameLeft, sr = last ? part[1] : frameRight;
                Integer from = null;
                for (int cut : cuts) {
                    if (from != null) {
                        guiGraphics.enableScissor(first ? -BIG : past(part, before, from, cut, top) ? part[0] + PADDING - 1 : part[0] - 1, from == -BIG ? from : from - 1,
                                last ? BIG : past(part, after, from, cut, top) ? part[1] - PADDING + 1 : part[1] + 1, cut == BIG ? cut : cut + 1);
                        boxShape(guiGraphics, look, foeR, border, sprites, theme, frameWhite, frameF, sl, sr, y0, part[2], 0, true);
                        guiGraphics.disableScissor();
                    }
                    from = cut;
                }
            }
            int ownBottom = top + own[2] + PADDING * 3;
            for (List<int[]> side : List.of(lefts, rights)) {
                if (side.isEmpty()) continue;
                boolean left = side == lefts;
                int x = left ? own[0] : own[1];
                // this HUD's side: over the first one there, between them, and under the last
                int open = -BIG;
                for (int k = 0; k <= side.size(); k++) {
                    int[] next = k < side.size() ? side.get(k) : null;
                    int to = next == null ? BIG : top + next[3];
                    // (none where that one starts level with it, or ends level or lower)
                    if ((open != -BIG || to > top) && (to != BIG || open < ownBottom) && Math.min(to, ownBottom) > Math.max(open, top)) {
                        guiGraphics.enableScissor(x - PADDING, open == -BIG ? open : open - 1, x + PADDING, to == BIG ? to : to + 1);
                        boxShape(guiGraphics, look, foeR, border, sprites, theme, frameWhite, frameF, left ? x : frameLeft, left ? frameRight : x, top, own[2], 0, false);
                        guiGraphics.disableScissor();
                    }
                    if (next != null) open = top + next[3] + next[2] + PADDING * 3;
                }
                // and the side of one that goes further down than this HUD, under it
                for (int[] p : side) {
                    if (top + p[3] + p[2] + PADDING * 3 <= ownBottom) continue;
                    guiGraphics.enableScissor(x - PADDING, ownBottom - 1, x + PADDING, BIG);
                    boxShape(guiGraphics, look, foeR, border, sprites, theme, frameWhite, frameF, left ? p[0] : x, left ? x : p[1], top + p[3], p[2], 0, false);
                    guiGraphics.disableScissor();
                }
            }
        }

        if (sprites) {
            Component title = shownTitle();
            net.minecraft.world.item.ItemStack pic = picture();
            int picW = pic.isEmpty() ? 0 : 11;
            int titleWidth = font.width(title) + picW;
            // over its own part of the box (a HUD beside another has its own title over its own column)
            int titleX = boxLeft + (boxRight - boxLeft - titleWidth) / 2;
            // the title's plate stays with its text, at the panel's own size (snapped, the two
            // could end up a pixel apart and the text ran off the plate); none with no title
            if (!look.noTitle) {
            guiGraphics.blitSprite(RenderPipelines.GUI_TEXTURED, sprite(theme, "text_left"), titleX - 16, top - PADDING, 16, 16, frameWhite);
            guiGraphics.blitSprite(RenderPipelines.GUI_TEXTURED, sprite(theme, "text_middle"), titleX, top - PADDING, titleWidth, 16, frameWhite);
            guiGraphics.blitSprite(RenderPipelines.GUI_TEXTURED, sprite(theme, "text_right"), titleX + titleWidth, top - PADDING, 16, 16, frameWhite);
            if (picW > 0) {
                guiGraphics.pose().pushMatrix();
                guiGraphics.pose().translate(titleX, top - font.lineHeight / 2f - 1.5f);
                guiGraphics.pose().scale(0.625f, 0.625f);
                guiGraphics.item(pic, 0, 0);
                guiGraphics.pose().popMatrix();
            }
            guiGraphics.text(font, title, titleX + picW, top - font.lineHeight / 2 - 1, 0xFFFFFFFF, false);
            }
        }

        // Icon boxes on the anchored side, text beside them.
        List<PanelIcon> icons = iconsInRow ? List.of() : this.icons();
        int iconSpace = iconSpace();
        final int ICON_SIZE = iconSize(), ICON_GAP = iconGap();
        int textLeft = contentLeft;
        int textRightEdge = contentRight;
        boolean iconsRight = right;
        if (iconSpace > 0) {
            int iconsWidth = iconSpace - PADDING, iconBoxY;
            if (linesOver >= 0) {
                // under the level bar, in the middle of the room beside the lines under it
                int room = linesBeside * lineHeight + picturesPast(font) - underFrom() + pictureRoom(font);
                iconBoxY = top + PADDING + pad + linesOver * lineHeight + underFrom() + (room - ICON_SIZE) / 2;
            } else {
                // in the middle of the box's height; beside its own lines only when it has HUDs inside it (its title and
                // own lines, not theirs)
                int besideH = ownLinesBeside < 0 ? innerHeight
                        : Math.min(innerHeight, (ownLinesBeside + (look().noTitle ? 0 : 1) - 1) * lineHeight);
                iconBoxY = top + PADDING - 1 + (besideH + lineHeight - ICON_SIZE) / 2 - 2;
                // clear of the title of the HUD under it
                if (ownLinesBeside >= 0) iconBoxY = Math.max(top + PADDING + pad - 1, Math.min(iconBoxY,
                        top + PADDING + pad + lastBeside() * lineHeight + picturesPast(font) + pictureRoom(font) - ICON_SIZE));
            }
            // (under its first lines: across from the text)
            iconsRight = linesOver >= 0 ? look.textAlign() != dannypx.foe.type.TextAlign.RIGHT : right;
            int x = iconsRight ? contentRight - iconsWidth : contentLeft;
            // The frames are drawn again over the items afterwards: a big item model (some pets)
            // can otherwise cover the frame's edge.
            List<int[]> frames = new java.util.ArrayList<>();
            int bt = iconBorder(), n = 0;
            for (PanelIcon icon : icons) {
                crispOutline(guiGraphics, x, iconBoxY, ICON_SIZE, ICON_SIZE, icon.borderColor(), bt);
                if (icon.stack() == null || icon.stack().isEmpty()) {
                    // Empty state: darker inside and a dash.
                    guiGraphics.fill(x + 1, iconBoxY + 1, x + ICON_SIZE - 1, iconBoxY + ICON_SIZE - 1, 0x55000000);
                    guiGraphics.text(font, "-", x + (ICON_SIZE - font.width("-")) / 2, iconBoxY + (ICON_SIZE - font.lineHeight) / 2 + 1, 0xFF777777, false);
                } else {
                    // inside the frame with a pixel clear all round, every pixel of the item a whole number
                    // of screen pixels (at an in-between size it came out uneven and blurry)
                    int pic = iconPicture(n, ICON_SIZE);
                    crispItem(guiGraphics, icon.stack(), x + (ICON_SIZE - pic) / 2, iconBoxY + (ICON_SIZE - pic) / 2, pic, iconPictureExact());
                }
                n++;
                frames.add(new int[]{x, iconBoxY, icon.borderColor(), icon.locked() ? 1 : 0});
                x += ICON_SIZE + ICON_GAP;
            }
            if (!frames.isEmpty()) {
                guiGraphics.nextStratum();
                for (int[] f : frames) {
                    crispOutline(guiGraphics, f[0], f[1], ICON_SIZE, ICON_SIZE, f[2], bt);
                    if (f[3] == 1) drawLock(guiGraphics, f[0], f[1], ICON_SIZE);
                }
            }
            if (iconsRight) textRightEdge -= iconSpace;
            else textLeft += iconSpace;
        }
        // with HUDs inside it and its pictures beside its text, the pictures are beside its own lines only: the HUDs
        // inside it (their titled lines and their lines) use the box's whole width, out to its edge
        final int ownLeft = textLeft, ownRight = textRightEdge, fullLeft = contentLeft, fullRight = contentRight;

        boolean textRight = right && alignTextToAnchor();
        int y = top + PADDING + pad;
        boolean first = true;
        int n = -1, lastBeside = lastBeside();
        dannypx.foe.type.TextAlign align = look.textAlign() != dannypx.foe.type.TextAlign.AUTO ? look.textAlign() : textAlign();
        for (Component line : lines) {
            n++;
            if (lastBeside >= 0 && n == lastBeside + 1) y += pictureRoom(font);
            // (a titled line of its own, like the Christmas Event's missions, is the HUD's too)
            PanelElement sectionOf = isRule(line) ? ruleOwners.getOrDefault(line, lineOwners.get(line)) : isIconRow(line) ? iconRows.get(line) : lineOwners.get(line);
            boolean memberLine = ownLinesBeside >= 0 && sectionOf != null && sectionOf != this || linesOver >= 0 && n <= linesOver;
            textLeft = memberLine ? fullLeft : ownLeft;
            textRightEdge = memberLine ? fullRight : ownRight;
            if (isRule(line)) {
                // a line across the box between two parts of a panel, with the second part's title in the middle,
                // in a badge like the panel's own title (the timers, then the community catches)
                String ruleTitle = ruleTitle(line);
                // a titled line sits a little lower, with room above its badge
                int ry = y + lineHeight / 2 - 1 + (ruleTitle.isEmpty() ? 0 : RULE_TITLE_ABOVE);
                String partId = ruleIds.get(line);
                if (partId != null) noteSection(partId, textLeft, ry - 6, textRightEdge - textLeft, 13);
                if (ruleTitle.isEmpty()) {
                    guiGraphics.fill(textLeft, ry, textRightEdge, ry + 1, 0x66FFFFFF);
                } else {
                    PanelElement owner = ruleOwners.get(line);
                    var ol = owner == null ? look : owner.look();
                    // its own title colour, and its own border colour on the plate (else the HUD's)
                    Component t = Component.literal(ruleTitle).withStyle(ChatFormatting.BOLD);
                    // (a section of a HUD's own, like the Christmas Event's missions, in that HUD's)
                    int titled = (owner != null ? owner : lineOwners.getOrDefault(line, this)).titleColor();
                    if (titled >= 0) t = t.copy().withColor(titled);
                    int tw = font.width(t);
                    int tx = boxLeft + (boxRight - boxLeft - tw) / 2;
                    if (!foeR && border && theme != PanelTheme.OFF) {
                        int plate = owner != null && (ol.borderColor & 0xFFFFFF) != 0xFFFFFF ? ol.borderColor : look.borderColor;
                        int white = 0xFF000000 | (plate & 0xFFFFFF);
                        guiGraphics.fill(textLeft, ry, tx - 10, ry + 1, 0x66FFFFFF);
                        guiGraphics.fill(tx + tw + 10, ry, textRightEdge, ry + 1, 0x66FFFFFF);
                        guiGraphics.blitSprite(RenderPipelines.GUI_TEXTURED, sprite(theme, "text_left"), tx - 16, ry - 7, 16, 16, white);
                        guiGraphics.blitSprite(RenderPipelines.GUI_TEXTURED, sprite(theme, "text_middle"), tx, ry - 7, tw, 16, white);
                        guiGraphics.blitSprite(RenderPipelines.GUI_TEXTURED, sprite(theme, "text_right"), tx + tw, ry - 7, 16, 16, white);
                        // the same 3 pixels below the plate's top as the HUD's own title (4 sat it low in its plate)
                        guiGraphics.text(font, t, tx, ry - font.lineHeight / 2, 0xFFFFFFFF, false);
                    } else {
                        guiGraphics.fill(textLeft, ry, tx - 4, ry + 1, 0x66FFFFFF);
                        guiGraphics.fill(tx + tw + 4, ry, textRightEdge, ry + 1, 0x66FFFFFF);
                        guiGraphics.text(font, t, tx, ry + 1 - font.lineHeight / 2, 0xFFAAAAAA, true);
                    }
                }
                first = false;
                y += ruleTitle.isEmpty() ? lineHeight : lineHeight + RULE_TITLE_ROOM;
                continue;
            }
            if (isIconRow(line)) {
                PanelElement part = iconRows.get(line);
                if (part != null) drawIconRow(guiGraphics, font, part, textLeft, textRightEdge, y - 1);
                first = false;
                y += lineHeight + iconRowRoom(line);
                continue;
            }
            if (foeR && first && !look.noTitle) {
                // FOE-R's heading: "- Title -", bold small caps, centred over the panel
                int w = dannypx.foe.helper.TextHelper.getWidth(font, line, true);
                net.minecraft.world.item.ItemStack pic = picture();
                int picW = pic.isEmpty() ? 0 : 12, hx = boxLeft + (boxRight - boxLeft - w - picW) / 2;
                if (picW > 0) {
                    guiGraphics.pose().pushMatrix();
                    guiGraphics.pose().translate(hx, y - 1.5f);
                    guiGraphics.pose().scale(0.625f, 0.625f);
                    guiGraphics.item(pic, 0, 0);
                    guiGraphics.pose().popMatrix();
                }
                dannypx.foe.helper.GuiGraphicsHelper.drawString(guiGraphics, font, line, hx + picW, y,
                        dannypx.foe.type.StringStyle.SHADOW, dannypx.foe.type.StringStyle.SMALL_CAPS);
                first = false;
                y += lineHeight;
                continue;
            }
            first = false;
            PanelElement owner = lineOwners.getOrDefault(line, this);
            // a line with a part on the right ("Luck 124 ⇥ Updated 19s") keeps it at the right edge when its own HUD
            // follows the corner, inside another HUD too
            var alignOf = owner != this ? owner.look() : look;
            Prep pr = prep(line, font, look.columns, alignOf.textAlign() == dannypx.foe.type.TextAlign.AUTO);
            if (pr.joined != null) line = pr.joined;
            int room = !tiny && pr.inline ? PIC_ROOM : 0;
            if (!line.getString().isBlank()) noteSpot(line, owner.lookId(), textLeft, y - 1, textRightEdge - textLeft, lineHeight + room);
            y += room / 2;
            if (pr.tab != null) {
                if (pr.inline) {
                    drawInline(guiGraphics, font, pr.tab[0], textLeft, y);
                    drawInline(guiGraphics, font, pr.tab[1], textRightEdge - pr.tab1W, y);
                }
                drawText(guiGraphics, font, pr.tab0, textLeft, y);
                drawText(guiGraphics, font, pr.tab1, textRightEdge - pr.tab1W, y);
                y += lineHeight + room - room / 2;
                continue;
            }
            if (pr.cols != null) {
                // Columns: the name on the left, the numbers lined up on the right, brackets after them.
                if (preparedCols == null) preparedCols = colWidths(lines, font);
                int[] cw = preparedCols;
                int extraRight = textRightEdge;
                int valueRight = cw[2] > 0 ? extraRight - cw[2] - 6 : extraRight;
                drawText(guiGraphics, font, pr.label, textLeft, y);
                drawText(guiGraphics, font, pr.value, valueRight - pr.valueW, y);
                if (cw[2] > 0) drawText(guiGraphics, font, pr.extra, extraRight - pr.extraW, y);
                y += lineHeight;
                continue;
            }
            // a HUD inside this one with its own text alignment keeps it
            dannypx.foe.type.TextAlign lineAlign = owner != this && owner.look().textAlign() != dannypx.foe.type.TextAlign.AUTO
                    ? owner.look().textAlign() : align;
            int x = owner.centeredLine(line) ? textLeft + (textRightEdge - textLeft - pr.width) / 2
                    : lineX(lineAlign, owner.centerText(), textRight, textLeft, textRightEdge, pr.width);
            this.lineRightEdge = textRightEdge;
            owner.lineRightEdge = textRightEdge;
            owner.beforeLine(guiGraphics, font, line, x, y);
            if (pr.inline) drawInline(guiGraphics, font, line, x, y);
            drawText(guiGraphics, font, pr.seq, x, y);
            if (pr.hover) HudHover.note(x, y, pr.width, lineHeight, drawScale, line);
            y += lineHeight + room - room / 2;
        }
        if (!columnMode && look.imageInFront) {
            guiGraphics.nextStratum();
            drawImage(guiGraphics, look, frameLeft, top, frameRight - frameLeft, frameInner + PADDING * 3);
        }
    }

    private static final String RULE_KEY = "foe:rule";
    /// A thin line across the panel between two parts of it; takes a line's room, no width.
    protected static final Component RULE = Component.literal("").withStyle(st -> st.withInsertion(RULE_KEY));

    static boolean isRule(Component line) {
        String ins = line.getStyle().getInsertion();
        return ins != null && ins.startsWith(RULE_KEY) && line.getString().isEmpty();
    }

    /// A line across the panel with a title in the middle of it ("ᴄᴏᴍᴍᴜɴɪᴛʏ ᴄᴀᴛᴄʜᴇѕ"), in a badge like the panel's.
    protected static Component titledRule(String title) {
        return Component.literal("").withStyle(st -> st.withInsertion(RULE_KEY + ":" + title));
    }

    /// Package-private for tests: the title on a rule line, "" for a plain one.
    static String ruleTitle(Component line) {
        String ins = line.getStyle().getInsertion();
        return ins != null && ins.startsWith(RULE_KEY + ":") ? ins.substring(RULE_KEY.length() + 1) : "";
    }

    /// The titled line is given this much more room, so its badge clears the lines above and below.
    static final int RULE_TITLE_ROOM = 7, RULE_TITLE_ABOVE = 3;

    /// A line always centred, whatever the text alignment (the daily quests' place names).
    protected boolean centeredLine(Component line) {
        return false;
    }

    /// The FOE+ border this HUD is drawn with (OFF: none): Info panel border style for every HUD, unless this HUD's
    /// own Border is On (then that style, or Clean rounded when it's Off) or Off.
    static PanelTheme theme(dannypx.foe.handler.store.HudLooks.Look look) {
        PanelTheme all = Configs.hudConfig.panelTheme.get();
        return switch (look.frameMode()) {
            case "OFF" -> PanelTheme.OFF;
            case "ON" -> all == PanelTheme.OFF ? PanelTheme.CLEAN_ROUNDED : all;
            default -> all;
        };
    }

    /// This HUD has the FOE-R look: its own style from the HUD Editor, or else the one for every HUD (Customize →
    /// HUD Style).
    boolean foeR() {
        return style(look().style) == dannypx.foe.type.HudStyle.FOE_R;
    }

    /// Package-private for tests: the style a HUD set to `own` ("DEFAULT", "FOE_PLUS", "FOE_R") is drawn in.
    static dannypx.foe.type.HudStyle style(String own) {
        if ("FOE_R".equals(own)) return dannypx.foe.type.HudStyle.FOE_R;
        if ("FOE_PLUS".equals(own)) return dannypx.foe.type.HudStyle.FOE_PLUS;
        return Configs.hudConfig.hudStyle.get();
    }

    /// Package-private for tests: the line holds a picture (kept out of the columns layout, which would split it).
    static boolean hasInline(Component line) {
        return line.visit((style, str) -> style.getInsertion() != null && style.getInsertion().startsWith(INLINE_KEY)
                ? java.util.Optional.of(Boolean.TRUE) : java.util.Optional.empty(), net.minecraft.network.chat.Style.EMPTY).isPresent();
    }

    /// Your own picture in the box (HUD Editor → Image), kept inside the box.
    private static void drawImage(GuiGraphicsExtractor g, dannypx.foe.handler.store.HudLooks.Look look, int x, int y, int w, int h) {
        if (look.image == null || look.image.isEmpty()) return;
        dannypx.foe.handler.store.HudImages.Loaded img = dannypx.foe.handler.store.HudImages.get(look.image);
        if (img == null) return;
        int[] at = dannypx.foe.handler.store.HudImages.place(x, y, w, h, img.width(), img.height(), look.imageSize, look.imageX, look.imageY, look.imageFill);
        int alpha = Math.round(255 * Math.max(0, Math.min(100, look.imageOpacity)) / 100f);
        // no clipping: the picture is placed inside the box already, and clipping a box drawn at a size between whole
        // pixels rounded its edge inwards, leaving the last column on the right empty
        g.blit(RenderPipelines.GUI_TEXTURED, img.frameAt(System.currentTimeMillis()), at[0], at[1], 0f, 0f, at[2], at[3],
                img.width(), img.height(), img.width(), img.height(), alpha << 24 | 0xFFFFFF);
    }

    /// FOE-R's heading line: "- Title -" (grey dashes, white title, both bold).
    static Component foeRTitle(Component title) {
        return foeRTitle(title, -1);
    }

    /// The same, the title in `color` (the HUD Editor's title colour; -1: white).
    static Component foeRTitle(Component title, int color) {
        return Component.empty()
                .append(Component.literal("- ").withStyle(ChatFormatting.GRAY, ChatFormatting.BOLD))
                .append(Component.literal(title.getString()).withStyle(st -> st.withColor(color < 0 ? 0xFFFFFF : color & 0xFFFFFF).withBold(true)))
                .append(Component.literal(" -").withStyle(ChatFormatting.GRAY, ChatFormatting.BOLD));
    }

    private static final Identifier FOE_R_BARS = Identifier.fromNamespaceAndPath(FishOnMCExtras.MOD_ID, "textures/gui/sprites/elements/sidebar_atlas.png");

    /// FOE-R's box, as its custom HUDs draw it: the see-through middle, and a dark bar (with its little nibs)
    /// along the top and bottom.
    /// FOE-R's bars in grey, to take the border colour picked in the HUD Editor (with their shading).
    private static final Identifier FOE_R_BARS_TINT = Identifier.fromNamespaceAndPath(FishOnMCExtras.MOD_ID, "textures/gui/sprites/elements/sidebar_atlas_tint.png");

    /// `border`: the HUD Editor's border colour (white, the start: FOE-R's own brown bars).
    /// The box from `l` to `r` (panel units), `inner` high inside: its background (with `fill`), its picture, its
    /// frame and its corner decorations. Drawn once per part of a box with HUDs beside it (each kept to its part).
    private void boxShape(GuiGraphicsExtractor g, dannypx.foe.handler.store.HudLooks.Look look, boolean foeR, boolean border, boolean sprites, PanelTheme theme,
                          int white, float f, int l0, int r0, int top, int inner, int bgAlpha, boolean fill) {
        int h = inner + PADDING * 3;
        if (foeR && border) drawFoeRBox(g, l0, top, r0 - l0, h, fill ? bgAlpha : 0, look.borderColor);
        else if (fill) g.fill(l0, top, r0, top + h, bgAlpha);
        if (fill && !look.imageInFront) drawImage(g, look, l0, top, r0 - l0, h);
        if (sprites) {
            int bottomY = top + PADDING * 2 + inner;
            // each piece placed so its middle (where FOE's frame lines run, PADDING in) lands on the
            // box's edge, as it did unrounded
            int l = Math.round(l0 * f) - PADDING, r = Math.round(r0 * f) - PADDING;
            int t = Math.round(top * f) - PADDING, b = Math.round((bottomY + PADDING) * f) - PADDING;
            g.pose().pushMatrix();
            g.pose().scale(1f / f, 1f / f);
            g.blitSprite(RenderPipelines.GUI_TEXTURED, sprite(theme, "top_left"), l, t, 16, 16, white);
            g.blitSprite(RenderPipelines.GUI_TEXTURED, sprite(theme, "top_right"), r, t, 16, 16, white);
            g.blitSprite(RenderPipelines.GUI_TEXTURED, sprite(theme, "bottom_left"), l, b, 16, 16, white);
            g.blitSprite(RenderPipelines.GUI_TEXTURED, sprite(theme, "bottom_right"), r, b, 16, 16, white);
            if (b - t - 16 > 0) {
                g.blitSprite(RenderPipelines.GUI_TEXTURED, sprite(theme, "left"), l, t + 16, 16, b - t - 16, white);
                g.blitSprite(RenderPipelines.GUI_TEXTURED, sprite(theme, "right"), r, t + 16, 16, b - t - 16, white);
            }
            if (r - l - 16 > 0) {
                g.blitSprite(RenderPipelines.GUI_TEXTURED, sprite(theme, "top"), l + 16, t, r - l - 16, 16, white);
                g.blitSprite(RenderPipelines.GUI_TEXTURED, sprite(theme, "bottom"), l + 16, b, r - l - 16, 16, white);
            }
            g.pose().popMatrix();
        }
        // the decorations on its corners (the border's outer corners, PADDING round the box, as FOECollab's)
        if (fill && look.hasFlair()) {
            HudFlair.draw(g, look.flairTopLeft, look.flairTopRight, look.flairBottomLeft, look.flairBottomRight,
                    l0 - PADDING, top - PADDING, r0 + PADDING, top + PADDING * 3 + inner + PADDING);
        }
    }

    private static void drawFoeRBox(GuiGraphicsExtractor g, int x, int y, int w, int h, int bgAlpha, int border) {
        final int TW = 17, TH = 11, CORNER = 8, BAR_W = 1, BAR_H = 5, NIB = 3, PAD = 5;
        g.fill(x + PAD, y + 1, x + w - PAD, y + h - 3, bgAlpha);
        boolean own = (border & 0xFFFFFF) == 0xFFFFFF;
        Identifier bars = own ? FOE_R_BARS : FOE_R_BARS_TINT;
        int tint = own ? 0xFFFFFFFF : 0xFF000000 | border;
        g.blit(RenderPipelines.GUI_TEXTURED, bars, x, y, 0, NIB, CORNER, CORNER, CORNER, CORNER, TW, TH, tint);
        g.blit(RenderPipelines.GUI_TEXTURED, bars, x + CORNER, y, CORNER, NIB, w - CORNER * 2, BAR_H, BAR_W, BAR_H, TW, TH, tint);
        g.blit(RenderPipelines.GUI_TEXTURED, bars, x + w - CORNER, y, CORNER + BAR_W, NIB, CORNER, CORNER, CORNER, CORNER, TW, TH, tint);
        g.blit(RenderPipelines.GUI_TEXTURED, bars, x, y + h - CORNER, 0, 0, CORNER, CORNER, CORNER, CORNER, TW, TH, tint);
        g.blit(RenderPipelines.GUI_TEXTURED, bars, x + CORNER, y + h - CORNER + NIB, CORNER, NIB, w - CORNER * 2, BAR_H, BAR_W, BAR_H, TW, TH, tint);
        g.blit(RenderPipelines.GUI_TEXTURED, bars, x + w - CORNER, y + h - CORNER, CORNER + BAR_W, 0, CORNER, CORNER, CORNER, CORNER, TW, TH, tint);
    }

    private static Identifier sprite(PanelTheme theme, String piece) {
        return Identifier.fromNamespaceAndPath(FishOnMCExtras.MOD_ID, "themes/" + theme.id + "/container/" + piece);
    }

    //region Shared text helpers
    protected static Component label(String smallCapsLabel) {
        return Component.literal(smallCapsLabel).withStyle(ChatFormatting.GRAY);
    }

    protected static Component join(Component... parts) {
        net.minecraft.network.chat.MutableComponent out = Component.empty();
        for (Component part : parts) out.append(part);
        return out;
    }

    protected static String formatTime(long ms) {
        long totalSeconds = ms / 1000L;
        return String.format("%02d:%02d:%02d", totalSeconds / 3600, (totalSeconds / 60) % 60, totalSeconds % 60);
    }

    protected static String formatMinSec(long ms) {
        long totalSeconds = ms / 1000L;
        return String.format("%02d:%02d", (totalSeconds / 60) % 60, totalSeconds % 60);
    }
    //endregion
}
