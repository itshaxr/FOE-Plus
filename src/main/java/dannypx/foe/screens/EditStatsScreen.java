package dannypx.foe.screens;

import dannypx.foe.handler.logic.RareCatchHandler;
import dannypx.foe.handler.renderer.InventoryStatsTab;
import dannypx.foe.handler.store.ConstantDataHandler;
import dannypx.foe.handler.store.StatsDataHandler;
import dannypx.foe.item.FishTagObject;
import dannypx.foe.item.PetTagObject;
import dannypx.foe.item.TagObject;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import dannypx.foe.compat.GLFW;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.IntConsumer;
import java.util.function.IntSupplier;

/**
 * Edit Stats (O → My stats, and ✎ Edit under the fishing stats beside your inventory): every count and dry streak on one
 * page, laid out like the fishing stats. FISH on the left (the total, each rarity, the variants and Gigantic, then the
 * rest: shards, the rare pulls, quests), PETS on the right (the total, each rarity, each quality). The numbers are plain
 * until you click one: it turns into a box right where it is. Enter or a click elsewhere keeps it, Tab goes on to the
 * next number, Escape leaves it as it was. Undo puts back everything changed since the screen opened.
 * <p>
 * Only one box is ever open and nothing else is made again while you type, so typing is never cut off.
 */
public class EditStatsScreen extends Screen implements MenuScale.Fits {
    static final int LINE = 13, GAP = 4, SUB = 14, HEAD = 14, CAUGHT_W = 56, WELL = 0xFF0F151D;

    private final Screen parent;
    private int px, py, pw, ph, top, bottom, colW, leftX, rightX, scroll = 0;
    private final List<Item> left = new ArrayList<>(), right = new ArrayList<>();
    /// Every number you can click, in Tab order.
    private final List<Cell> cells = new ArrayList<>();
    /// What each changed number was when the screen opened (cell id → value), for Undo.
    private final Map<String, Integer> before = new java.util.LinkedHashMap<>();

    /// The open box, and the number it's for.
    private EditBox box;
    private Cell editing;

    /// One line of a column: a stat (its label, count and dry streak, either may be missing), a gap, or a small heading.
    private record Item(Component label, boolean heading, boolean gap, IntSupplier count, IntConsumer setCount, IntSupplier dry, IntConsumer setDry) {
        static Item spacer() { return new Item(null, false, true, null, null, null, null); }
        static Item heading(String t, int colour) {
            return new Item(Component.literal(t).withColor(colour).withStyle(ChatFormatting.BOLD), true, false, null, null, null, null);
        }
    }

    /// A number on screen you can click: where it is, how to read and set it.
    private record Cell(String id, int x, int y, int w, IntSupplier get, IntConsumer set) {}

    public EditStatsScreen(Screen parent) {
        super(Component.literal("Edit Stats"));
        this.parent = parent;
    }

    private static StatsDataHandler stats() {
        return StatsDataHandler.instance();
    }

    //region The lines
    private static int amount(Map<String, StatsDataHandler.Stat<Integer, Integer>> m, String key) {
        var s = m == null ? null : m.get(key);
        return s == null || s.amount() == null ? 0 : s.amount();
    }

    private static int dry(Map<String, StatsDataHandler.Stat<Integer, Integer>> m, String key) {
        int fish = stats().getStatsData().fishTotal;
        var s = m == null ? null : m.get(key);
        return s == null || s.caughtOn() == null ? fish : Math.max(0, fish - s.caughtOn());
    }

    private static Item fish(Component label, String category, String field) {
        return new Item(label, false, false,
                () -> amount(stats().getStatsData().fishData.get(category), field), v -> stats().setFishCountManually(category, field, v),
                () -> dry(stats().getStatsData().fishData.get(category), field), v -> stats().setStreakManually("fish", category, field, v));
    }

    private static Item pet(Component label, String category, String field) {
        return new Item(label, false, false,
                () -> amount(stats().getStatsData().petData.get(category), field), v -> stats().setPetCountManually(category, field, v),
                () -> dry(stats().getStatsData().petData.get(category), field), v -> stats().setStreakManually("pet", category, field, v));
    }

    private static Component plain(String t) {
        return Component.literal(t).withColor(0xE8EEF5);
    }

    private void buildLines() {
        left.clear();
        right.clear();
        var constants = ConstantDataHandler.instance().getConstantData();
        var data = stats().getStatsData();

        left.add(new Item(plain("Total"), false, false, () -> stats().getStatsData().fishTotal, v -> stats().setTotalManually("fish", v), null, null));
        for (String r : InventoryStatsTab.RARITIES) left.add(fish(InventoryStatsTab.badge(constants.fishData, TagObject.RARITY, r), TagObject.RARITY, r));
        left.add(Item.spacer());
        for (String v : InventoryStatsTab.VARIANTS) left.add(fish(InventoryStatsTab.badge(constants.fishData, FishTagObject.VARIANT, v), FishTagObject.VARIANT, v));
        left.add(fish(dannypx.foe.screens.element.hud.StatsPanelElement.GIGANTIC_BADGE, FishTagObject.FISH_SIZE, "gigantic"));
        left.add(Item.spacer());
        left.add(Item.heading("OTHER", 0xFFAA00));
        left.add(new Item(plain("Shards"), false, false, () -> stats().shardTotal(), v -> stats().setTotalManually("shards", v),
                () -> stats().shardDryStreak(), v -> stats().setStreakManually("item", "shard", "shard", v)));
        for (String key : RareCatchHandler.EVENT_PULLS) {
            left.add(new Item(plain(InventoryStatsTab.pretty(key)), false, false, () -> stats().rareCatchAmount(key), v -> stats().setTotalManually(key, v),
                    () -> Math.max(0, stats().rareCatchStreak(key)), v -> stats().setStreakManually("rare", key, key, v)));
        }
        left.add(new Item(plain("Quests done"), false, false, () -> stats().getStatsData().questsCompleted, v -> stats().setTotalManually("quests", v), null, null));

        right.add(new Item(plain("Total"), false, false, () -> stats().getStatsData().petTotal, v -> stats().setTotalManually("pets", v),
                () -> stats().petDryStreak(), v -> stats().setStreakManually("pet", "any", "any", v)));
        for (String r : InventoryStatsTab.RARITIES) right.add(pet(InventoryStatsTab.badge(constants.fishData, TagObject.RARITY, r), TagObject.RARITY, r));
        right.add(Item.spacer());
        right.add(Item.heading("QUALITY", 0x55FFFF));
        // every quality (the known ones always, so one you haven't pulled since can be filled in), best first
        java.util.Set<String> keys = new java.util.HashSet<>(InventoryStatsTab.QUALITIES);
        keys.addAll(data.petData.getOrDefault(PetTagObject.RATING, Map.of()).keySet());
        Map<String, Component> looks = constants.petData == null ? Map.of() : constants.petData.getOrDefault(PetTagObject.RATING, Map.of());
        for (String key : InventoryStatsTab.ratingOrder(keys)) {
            right.add(pet(InventoryStatsTab.qualityLook(looks, key), PetTagObject.RATING, key));
        }
    }

    private static int height(Item it) {
        return it.gap() ? GAP : it.heading() ? SUB : LINE;
    }

    private int columnHeight(List<Item> items) {
        int h = HEAD;
        for (Item it : items) h += height(it);
        return h;
    }

    private int contentHeight() {
        return Math.max(columnHeight(left), columnHeight(right));
    }
    //endregion

    @Override
    protected void init() {
        // what was being typed survives the screen being made again (a resize)
        String typing = box != null ? box.getValue() : null;
        String typingId = editing != null ? editing.id() : null;
        box = null;
        editing = null;

        pw = Math.min(width - 12, 470);
        ph = Math.min(height - 12, 300);
        px = (width - pw) / 2;
        py = (height - ph) / 2;
        top = py + 44;
        bottom = py + ph - 24;
        colW = (pw - 24 - 16) / 2;
        leftX = px + 12;
        rightX = leftX + colW + 16;
        buildLines();
        scroll = Math.max(0, Math.min(scroll, Math.max(0, contentHeight() - (bottom - top))));
        layoutCells();

        int dw = SoundsScreen.fit("Done"), uw = SoundsScreen.fit("Undo");
        addRenderableWidget(new SoundsScreen.Flat(px + pw - 10 - dw, py + 10, dw, 18, Component.literal("Done"), true, b -> onClose()));
        addRenderableWidget(new SoundsScreen.Flat(px + pw - 10 - dw - 4 - uw, py + 10, uw, 18, Component.literal("Undo"), false, b -> undo())
                .tip("Puts back every number you changed since opening this"));

        if (typingId != null) for (Cell c : cells) if (c.id().equals(typingId)) { open(c); if (typing != null) box.setValue(typing); break; }
    }

    /// Where each number is now (after a scroll or a resize).
    private void layoutCells() {
        cells.clear();
        place(left, leftX, "L");
        place(right, rightX, "R");
    }

    private void place(List<Item> items, int x, String side) {
        int y = top + HEAD - scroll;
        for (int i = 0; i < items.size(); i++) {
            Item it = items.get(i);
            if (!it.gap() && !it.heading()) {
                if (it.count() != null) cells.add(new Cell(side + i + "c", x + colW - 110, y, CAUGHT_W, it.count(), it.setCount()));
                if (it.dry() != null) cells.add(new Cell(side + i + "d", x + colW - 50, y, 50, it.dry(), it.setDry()));
            }
            y += height(it);
        }
    }

    private boolean visible(Cell c) {
        return c.y() >= top + HEAD - 1 && c.y() + LINE <= bottom + 1;
    }

    //region Typing
    /// Turns a number into a box, right where it is.
    private void open(Cell c) {
        close(true);
        // scrolled so it's in view
        if (!visible(c)) {
            int want = c.y() + scroll - (top + HEAD) - (bottom - top - HEAD) / 2;
            scroll = Math.max(0, Math.min(want, Math.max(0, contentHeight() - (bottom - top))));
            layoutCells();
            for (Cell n : cells) if (n.id().equals(c.id())) { c = n; break; }
        }
        editing = c;
        box = new EditBox(font, c.x() + 4, c.y() + 2, c.w() - 8, 10, Component.literal("Number"));
        box.setBordered(false);
        box.setMaxLength(11);
        dannypx.foe.compat.Edit.filter(box, t -> t.matches("[\\d,]*"));
        box.setValue(String.valueOf(c.get().getAsInt()));
        box.setTextColor(SoundsScreen.TXT);
        addRenderableWidget(box);
        setFocused(box);
        box.setFocused(true);
        box.moveCursorToEnd(false);
        box.setHighlightPos(0);   // all of it selected: typing replaces it
    }

    /// Closes the box, keeping what's typed (`keep`) or leaving the number as it was.
    private void close(boolean keep) {
        if (box == null || editing == null) return;
        if (keep) {
            String t = box.getValue().replace(",", "").trim();
            if (!t.isEmpty()) {
                try {
                    int v = (int) Math.min(Integer.MAX_VALUE, Long.parseLong(t));
                    int old = editing.get().getAsInt();
                    if (v != old) {
                        before.putIfAbsent(editing.id(), old);
                        editing.set().accept(v);
                    }
                } catch (NumberFormatException ignored) {}
            }
        }
        if (getFocused() == box) setFocused(null);
        removeWidget(box);
        box = null;
        editing = null;
    }

    private void undo() {
        close(false);
        // in the reverse order they were changed (a total first changed, then a rarity: the rarity goes back first)
        List<Map.Entry<String, Integer>> list = new ArrayList<>(before.entrySet());
        java.util.Collections.reverse(list);
        for (var e : list) for (Cell c : cells) if (c.id().equals(e.getKey())) { c.set().accept(e.getValue()); break; }
        before.clear();
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (box != null) {
            int k = event.key();
            if (k == GLFW.GLFW_KEY_ESCAPE) { close(false); return true; }
            if (k == GLFW.GLFW_KEY_ENTER || k == GLFW.GLFW_KEY_KP_ENTER) { close(true); return true; }
            if (k == GLFW.GLFW_KEY_TAB) {
                Cell from = editing;
                close(true);
                int i = -1;
                for (int n = 0; n < cells.size(); n++) if (cells.get(n).id().equals(from.id())) i = n;
                boolean back = (event.modifiers() & GLFW.GLFW_MOD_SHIFT) != 0;
                int next = Math.floorMod(i + (back ? -1 : 1), cells.size());
                open(cells.get(next));
                return true;
            }
        }
        return super.keyPressed(event);
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        double x = event.x(), y = event.y();
        // a click in the open box: the box's own (placing the cursor)
        if (box != null && x >= editing.x() && x < editing.x() + editing.w() && y >= editing.y() - 1 && y < editing.y() + LINE)
            return super.mouseClicked(event, doubleClick);
        if (super.mouseClicked(event, doubleClick)) return true;
        for (Cell c : cells) {
            if (!visible(c)) continue;
            if (x >= c.x() - 2 && x < c.x() + c.w() && y >= c.y() - 1 && y < c.y() + LINE) {
                minecraft.getSoundManager().play(net.minecraft.client.resources.sounds.SimpleSoundInstance.forUI(net.minecraft.sounds.SoundEvents.UI_BUTTON_CLICK, 1f));
                open(c);
                return true;
            }
        }
        // anywhere else: the number typed is kept
        close(true);
        return false;
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double h, double v) {
        int max = Math.max(0, contentHeight() - (bottom - top));
        if (v != 0 && max > 0) {
            close(true);
            scroll = Math.max(0, Math.min(max, scroll + (v > 0 ? -LINE * 2 : LINE * 2)));
            layoutCells();
            return true;
        }
        return super.mouseScrolled(mx, my, h, v);
    }
    //endregion

    //region Drawing
    private static String num(int v) {
        return String.format(Locale.ROOT, "%,d", v);
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
        super.extractBackground(g, mouseX, mouseY, delta);
        g.fill(0, 0, width, height, 0x60000000);
        SoundsScreen.card(g, px, py, pw, ph, SoundsScreen.BG);
        SoundsScreen.outline(g, px, py, pw, ph, SoundsScreen.LINE);
        g.fill(px + 12, py + 10, px + 15, py + 26, 0xFFFFAA00);
        g.text(font, Component.literal("Edit Stats").withStyle(ChatFormatting.BOLD), px + 20, py + 10, SoundsScreen.TXT, false);
        g.text(font, "Click any number to change it", px + 20, py + 21, SoundsScreen.DIM, false);
        g.fill(px + 10, py + 34, px + pw - 10, py + 35, SoundsScreen.LINE);

        g.enableScissor(px + 2, top, px + pw - 2, bottom);
        column(g, left, leftX, "FISH", mouseX, mouseY);
        column(g, right, rightX, "PETS", mouseX, mouseY);
        g.disableScissor();
        g.fill(rightX - 8, top, rightX - 7, bottom, SoundsScreen.LINE);

        int total = contentHeight(), view = bottom - top;
        if (total > view) {
            int barH = Math.max(10, view * view / total);
            int barY = top + (view - barH) * scroll / Math.max(1, total - view);
            g.fill(px + pw - 6, top, px + pw - 4, bottom, 0xFF1A222D);
            SoundsScreen.card(g, px + pw - 6, barY, 2, barH, 0xFF4A5868);
        }
        String foot = before.isEmpty() ? "Changed numbers save straight away · Undo puts back this visit's changes"
                : before.size() + (before.size() == 1 ? " number" : " numbers") + " changed · Undo puts them back";
        g.text(font, font.plainSubstrByWidth(foot, pw - 24), px + 12, py + ph - 18, before.isEmpty() ? SoundsScreen.FAINT : 0xFFFFC857, false);
    }

    private void column(GuiGraphicsExtractor g, List<Item> items, int x, String title, int mouseX, int mouseY) {
        int y = top - scroll;
        g.text(font, Component.literal(title).withStyle(ChatFormatting.BOLD), x, y, 0xFFFFAA00, false);
        g.text(font, "CAUGHT", x + colW - 104, y, SoundsScreen.FAINT, false);
        g.text(font, "DRY", x + colW - 36, y, SoundsScreen.FAINT, false);
        g.fill(x, y + 10, x + colW, y + 11, SoundsScreen.LINE);
        y += HEAD;
        String side = title.equals("FISH") ? "L" : "R";
        for (int i = 0; i < items.size(); i++) {
            Item it = items.get(i);
            if (it.gap()) { y += GAP; continue; }
            if (it.heading()) {
                g.text(font, it.label(), x, y + 3, 0xFFFFFFFF, false);
                g.fill(x + font.width(it.label()) + 6, y + 7, x + colW, y + 8, SoundsScreen.LINE);
                y += SUB;
                continue;
            }
            boolean rowHot = mouseX >= x - 3 && mouseX < x + colW + 3 && mouseY >= y - 1 && mouseY < y + LINE - 1 && mouseY >= top && mouseY < bottom;
            boolean open = editing != null && editing.id().startsWith(side + i);
            if (rowHot || open) SoundsScreen.card(g, x - 3, y - 1, colW + 6, LINE, 0xFF1B2430);
            dannypx.foe.screens.element.hud.PanelElement.drawLine(g, font, it.label(), x, y + 1);
            if (it.count() != null) number(g, x + colW - 110, y, CAUGHT_W, side + i + "c", num(it.count().getAsInt()), 0xFFE8EEF5, mouseX, mouseY);
            if (it.dry() != null) number(g, x + colW - 50, y, 50, side + i + "d", num(it.dry().getAsInt()), 0xFFFF6B6B, mouseX, mouseY);
            y += LINE;
        }
    }

    /// A number, right-aligned in its place: the open box's well instead while it's being typed in; a faint underline
    /// when pointed at (it can be clicked); a gold dot when changed this visit.
    private void number(GuiGraphicsExtractor g, int x, int y, int w, String id, String text, int colour, int mouseX, int mouseY) {
        if (editing != null && editing.id().equals(id)) {
            SoundsScreen.card(g, x, y - 1, w, 12, WELL);
            SoundsScreen.outline(g, x, y - 1, w, 12, SoundsScreen.ACC);
            return;
        }
        int tx = x + w - 2 - font.width(text);
        g.text(font, text, tx, y + 1, colour, false);
        boolean hot = mouseX >= x - 2 && mouseX < x + w && mouseY >= y - 1 && mouseY < y + LINE - 1 && mouseY >= top && mouseY < bottom;
        if (hot) g.fill(tx, y + 10, x + w - 2, y + 11, SoundsScreen.ACC);
        if (before.containsKey(id)) SoundsScreen.card(g, tx - 6, y + 3, 3, 3, 0xFFFFC857);
    }
    //endregion

    @Override
    public void onClose() {
        if (box != null) { close(true); }
        if (minecraft != null) minecraft.gui.setScreen(parent);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
