package dannypx.foe.screens.widget;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import dannypx.foe.compat.GLFW;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;

/**
 * A picker for a button's icon, over the screen it's opened on: a symbol (one character, as the inventory buttons
 * use) or any item. Search by name; click one to use it. Typing your own still works: this only fills the box.
 */
public final class IconPicker {
    /// Symbols that read well on a small button (the game's font has them all).
    static final String SYMBOLS =
            "ⒾⓉⒸⓈⓆⓋⒶⒷⒻⓅⓇⓌⒽⓂⒺⒹⓁⓄⓃⓀⒿⒼⓊⓍⓎⓏ"
            + "★☆✦✧✪✯❤♥♦♣♠♛⚡⚓⚑⚐⚔⚒⛏⌛⏳☀☁☂☃❄☄✈⚙⚛☢☣☠♻⚠✔✘✚✿❀☘♪♫☎✉✂✎✏"
            + "⬆⬇⬅➡↑↓←→↻↺⇄⌂⌚$€£¥∞☺✌☯☮⚖⚗✪⚜⚝♨⛃⛀⛂⛁⛵⛺⛲⛳⛩⛰⛪";

    /// Coloured pictures (Twemoji, CC-BY 4.0), drawn by FOE+'s own font for everyone with FOE+.
    static final String EMOJI = "\uD83C\uDF0D\uD83C\uDF0E\uD83C\uDF0F\uD83D\uDDFA\uD83E\uDDED\uD83C\uDFDD\uD83C\uDFD6\uD83C\uDF0A\uD83C\uDF0B\uD83C\uDFD4\uD83C\uDFD5\uD83C\uDFE0\uD83C\uDFE1\uD83C\uDFF0\uD83C\uDFEF\uD83C\uDFDB\uD83D\uDED6\uD83C\uDFEA\uD83C\uDFE6\uD83C\uDFE7\uD83D\uDE80\uD83D\uDEA2\uD83D\uDEF6\uD83D\uDEA4\uD83D\uDEF8\uD83C\uDFA3\uD83D\uDC1F\uD83D\uDC20\uD83D\uDC21\uD83E\uDD88\uD83D\uDC19\uD83E\uDD80\uD83E\uDD91\uD83D\uDC33\uD83D\uDC0B\uD83D\uDC2C\uD83E\uDD9E\uD83E\uDD90\uD83D\uDC22\uD83D\uDC38\uD83D\uDC0A\uD83E\uDD8E\uD83D\uDC0D\uD83E\uDD96\uD83D\uDC09\uD83D\uDC32\uD83E\uDD84\uD83D\uDC3A\uD83E\uDD8A\uD83D\uDC3B\uD83D\uDC3C\uD83D\uDC31\uD83D\uDC36\uD83E\uDD89\uD83E\uDD85\uD83D\uDC1D\uD83E\uDD8B\uD83D\uDC1E\uD83D\uDC0C\uD83D\uDC1B\uD83E\uDD86\uD83E\uDDA2\uD83E\uDDA9\uD83D\uDC27\uD83D\uDC3E\uD83D\uDCB0\uD83D\uDCB5\uD83D\uDCB8\uD83D\uDC8E\uD83E\uDE99\uD83D\uDCB3\uD83E\uDDFE\uD83D\uDCC8\uD83D\uDCC9\uD83D\uDCCA\uD83C\uDFC6\uD83E\uDD47\uD83E\uDD48\uD83E\uDD49\uD83C\uDF96\uD83C\uDFC5\uD83C\uDF1F\uD83D\uDCAB\uD83D\uDD25\uD83C\uDF08\uD83C\uDF19\uD83C\uDF15\uD83C\uDF11\uD83C\uDF27\uD83C\uDF2A\uD83C\uDF40\uD83C\uDF38\uD83C\uDF3A\uD83C\uDF3B\uD83C\uDF32\uD83C\uDF34\uD83C\uDF44\uD83C\uDF35\uD83C\uDF3F\uD83C\uDF41\uD83C\uDF42\uD83C\uDF92\uD83E\uDDF0\uD83D\uDD27\uD83D\uDD28\uD83E\uDE93\uD83D\uDDE1\uD83D\uDEE1\uD83C\uDFF9\uD83D\uDD2E\uD83D\uDCE6\uD83C\uDF81\uD83D\uDDDD\uD83D\uDD11\uD83D\uDD12\uD83D\uDD13\uD83D\uDCDC\uD83D\uDCD6\uD83D\uDCDA\uD83D\uDCD5\uD83D\uDCDD\uD83D\uDCCC\uD83D\uDCCD\uD83D\uDDD3\uD83D\uDCC5\uD83D\uDD14\uD83D\uDCE3\uD83D\uDCAC\uD83D\uDCAD\uD83D\uDD0D\uD83E\uDDF2\uD83C\uDFAF\uD83C\uDFB2\uD83C\uDFAE\uD83C\uDCCF\uD83C\uDFA8\uD83C\uDFB5\uD83C\uDFB6\uD83D\uDC51\uD83D\uDC80\uD83D\uDC7B\uD83C\uDF83\uD83E\uDD16\uD83D\uDC7D\uD83E\uDDD9\uD83E\uDDDC\uD83C\uDF5E\uD83C\uDF56\uD83C\uDF57\uD83E\uDD69\uD83E\uDDC0\uD83C\uDF4E\uD83C\uDF49\uD83C\uDF52\uD83C\uDF53\uD83E\uDD55\uD83C\uDF3D\uD83C\uDF6F\uD83C\uDF7A\uD83C\uDF77\uD83C\uDF55\uD83C\uDF54\uD83C\uDF69\uD83C\uDF6A\uD83C\uDF82\uD83E\uDD5A\uD83D\uDED2\uD83D\uDCA1\uD83D\uDD0B\uD83E\uDDE8\uD83C\uDF89\uD83C\uDF8A\uD83C\uDF88\uD83D\uDCAF\uD83D\uDCA4\uD83D\uDCA5\uD83D\uDCA2\uD83D\uDCA6\uD83D\uDCA7\uD83D\uDFE2\uD83D\uDFE1\uD83D\uDD34\uD83D\uDD35\uD83D\uDFE3\uD83D\uDFE0\uD83D\uDFE4\uD83D\uDFE5\uD83D\uDFE9\uD83D\uDFE6\uD83D\uDFE8\uD83D\uDFEA\uD83D\uDFE7";

    private static final int BG = 0xF0101820, CARD = 0xFF1B2733, LINE = 0xFF34506A, HOT = 0x604FC3F7, TXT = 0xFFE8EEF5, DIM = 0xFF8A9AAA;
    private static final int CELL = 22;
    /// The tabs: label, which tab, left edge from the picker's left (set in the constructor), width.
    private static final String[] TAB_LABELS = {"Colored", "Symbols", "Items"};
    private static final int[] TAB_IDS = {1, 0, 2};
    private final int[] tabX = new int[3], tabW = new int[3];

    private final Consumer<String> onPick;
    private final Runnable onClose;
    private final EditBox search;
    private int tab = 1;   // 0 symbols, 1 coloured, 2 items
    private int scroll = 0;
    private int x, y, w, h;
    private List<Item> allItems;

    public IconPicker(int screenW, int screenH, Consumer<String> onPick, Runnable onClose) {
        this.onPick = onPick;
        this.onClose = onClose;
        Font font = Minecraft.getInstance().font;
        w = Math.min(420, screenW - 20);
        h = Math.min(300, screenH - 20);
        int tx = 8;
        for (int i = 0; i < 3; i++) {
            tabW[i] = font.width(TAB_LABELS[i]) + 16;
            tabX[i] = tx;
            tx += tabW[i] + 4;
        }
        x = (screenW - w) / 2;
        y = (screenH - h) / 2;
        search = new EditBox(font, x + 8, y + 26, w - 16, 14, Component.literal("Search"));
        search.setHint(Component.literal("Search items (sword, cod, book…)").withColor(DIM));
        search.setResponder(s -> scroll = 0);
        search.setFocused(true);
    }

    private List<Item> items() {
        if (allItems == null) {
            allItems = new ArrayList<>();
            for (Item it : BuiltInRegistries.ITEM) if (it != Items.AIR) allItems.add(it);
        }
        String q = search.getValue().trim().toLowerCase(Locale.ROOT);
        if (q.isEmpty()) return allItems;
        List<Item> out = new ArrayList<>();
        for (Item it : allItems) {
            String id = BuiltInRegistries.ITEM.getKey(it).getPath();
            if (id.contains(q.replace(' ', '_')) || it.getName(it.getDefaultInstance()).getString().toLowerCase(Locale.ROOT).contains(q)) out.add(it);
        }
        return out;
    }

    private int cols() {
        return Math.max(1, (w - 16 - 8) / CELL);   // room on the right for the scrollbar
    }

    /// The grid's left edge: centred in the room left of the scrollbar.
    private int gridLeft() {
        return x + 8 + ((w - 16 - 8) - cols() * CELL) / 2;
    }

    private int maxScroll() {
        return Math.max(0, (int) Math.ceil(count() / (double) cols()) - gridRows());
    }

    private int gridTop() {
        return tab == 2 ? y + 46 : y + 28;
    }

    private int gridRows() {
        return Math.max(1, (y + h - 22 - gridTop()) / CELL);
    }

    private int count() {
        return tab == 2 ? items().size() : chars().codePointCount(0, chars().length());
    }

    private String chars() {
        return tab == 1 ? EMOJI : SYMBOLS;
    }

    private String symbol(int i) {
        String all = chars();
        int at = all.offsetByCodePoints(0, i);
        return new String(Character.toChars(all.codePointAt(at)));
    }

    public void render(GuiGraphicsExtractor g, int mx, int my) {
        Font font = Minecraft.getInstance().font;
        g.fill(0, 0, g.guiWidth(), g.guiHeight(), 0x88000000);
        g.fill(x, y, x + w, y + h, BG);
        g.outline(x, y, w, h, LINE);
        // tabs
        for (int i = 0; i < 3; i++) tab(g, font, x + tabX[i], y + 6, tabW[i], TAB_LABELS[i], tab == TAB_IDS[i], mx, my);
        g.text(font, "Esc to close", x + w - 8 - font.width("Esc to close"), y + 9, DIM, false);
        if (tab == 2) search.extractRenderState(g, mx, my, 0);

        int cols = cols(), rows = gridRows(), top = gridTop(), n = count();
        scroll = Math.min(scroll, maxScroll());
        int first = scroll * cols, left = gridLeft();
        List<Item> list = tab == 2 ? items() : null;
        String hover = null;
        for (int i = first; i < Math.min(n, first + cols * rows); i++) {
            int k = i - first;
            int cx = left + (k % cols) * CELL, cy = top + (k / cols) * CELL;
            boolean hot = mx >= cx && mx < cx + CELL && my >= cy && my < cy + CELL;
            g.fill(cx + 1, cy + 1, cx + CELL - 1, cy + CELL - 1, hot ? HOT : CARD);
            if (tab == 2) {
                g.item(new ItemStack(list.get(i)), cx + (CELL - 16) / 2, cy + (CELL - 16) / 2);
                if (hot) hover = list.get(i).getName(list.get(i).getDefaultInstance()).getString() + "  (minecraft:" + BuiltInRegistries.ITEM.getKey(list.get(i)).getPath() + ")";
            } else {
                String s = symbol(i);
                dannypx.foe.helper.GuiGraphicsHelper.drawCentredIcon(g, font, Component.literal(s), cx + CELL / 2f, cy + CELL / 2f, TXT);
            }
        }
        // the scrollbar (when there's more than fits), and which rows you're on
        int totalRows = (int) Math.ceil(n / (double) cols);
        int barX = x + w - 12, barTop = top, barH = rows * CELL;
        if (totalRows > rows) {
            g.fill(barX, barTop, barX + 4, barTop + barH, 0xFF1B2733);
            int thumb = Math.max(14, barH * rows / totalRows);
            int ty = barTop + (barH - thumb) * scroll / Math.max(1, maxScroll());
            g.fill(barX, ty, barX + 4, ty + thumb, mx >= barX - 2 && mx < barX + 6 && my >= barTop && my < barTop + barH ? 0xFF8FB8DA : 0xFF4F6F8C);
        }
        String what = tab == 2 ? n + " items" : tab == 1 ? n + " colored, for everyone with FOE+" : n + " symbols";
        String where = totalRows > rows ? "  ·  rows " + (scroll + 1) + "–" + Math.min(totalRows, scroll + rows) + " of " + totalRows + "  ·  scroll for more" : "";
        g.text(font, what + where, x + 8, y + h - 15, DIM, false);
        if (hover != null) g.setTooltipForNextFrame(font, Component.literal(hover), mx, my);
    }

    private static void tab(GuiGraphicsExtractor g, Font font, int tx, int ty, int tw, String label, boolean on, int mx, int my) {
        boolean hot = mx >= tx && mx < tx + tw && my >= ty && my < ty + 14;
        g.fill(tx, ty, tx + tw, ty + 14, on ? 0xFF2D6A9A : hot ? 0xFF24384C : 0xFF1B2733);
        g.text(font, label, tx + (tw - font.width(label)) / 2, ty + 3, on ? 0xFFFFFFFF : 0xFFB0C0D0, false);
    }

    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        double mx = event.x(), my = event.y();
        if (mx < x || mx >= x + w || my < y || my >= y + h) { onClose.run(); return true; }
        if (my >= y + 6 && my < y + 20) {
            for (int i = 0; i < 3; i++) {
                if (mx >= x + tabX[i] && mx < x + tabX[i] + tabW[i]) {
                    tab = TAB_IDS[i];
                    scroll = 0;
                    if (tab == 2) search.setFocused(true);
                    return true;
                }
            }
        }
        if (tab == 2 && search.mouseClicked(event, doubleClick)) return true;
        int cols = cols(), rows = gridRows(), top = gridTop();
        // the scrollbar: clicking it jumps there
        if (mx >= x + w - 14 && mx < x + w - 6 && my >= top && my < top + rows * CELL && maxScroll() > 0) {
            scroll = (int) Math.round((my - top) / (rows * CELL) * maxScroll());
            return true;
        }
        int col = (int) Math.floor((mx - gridLeft()) / CELL), row = (int) ((my - top) / CELL);
        if (mx >= gridLeft() && col < cols && my >= top && row < rows) {
            int i = scroll * cols + row * cols + col;
            if (i < count()) {
                onPick.accept(tab == 2 ? "minecraft:" + BuiltInRegistries.ITEM.getKey(items().get(i)).getPath() : symbol(i));
                onClose.run();
            }
        }
        return true;
    }

    public boolean mouseScrolled(double mx, double my, double h, double v) {
        scroll = Math.max(0, Math.min(maxScroll(), scroll - (int) Math.signum(v)));
        return true;
    }

    public boolean keyPressed(KeyEvent event) {
        if (event.key() == GLFW.GLFW_KEY_ESCAPE) { onClose.run(); return true; }
        if (tab == 2) search.keyPressed(event);
        return true;
    }

    public boolean charTyped(CharacterEvent event) {
        if (tab == 2) search.charTyped(event);
        return true;
    }
}
