package dannypx.foe.handler.renderer;

import dannypx.foe.config.Configs;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.ContainerScreen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.ArrayList;
import java.util.List;

/**
 * FOE+'s wood trade screen, over the server's trade menu ("Trade with InfernalShadow"): each side's fifteen trade
 * slots as a neat grid with its price tag right under it (yours on the left, theirs on the right), and between them the trade's own
 * buttons (your ready status, your money, theirs, cancel) as FOE+ buttons. Every slot and button is the server's:
 * a click on one is the same click on the server's slot, and hovering shows its own tooltip. Your inventory below is
 * left as it is. A trade menu laid out some other way keeps the server's look (with the wood frame and the tags).
 */
public final class TradeScreen {
    private static final TradeScreen INSTANCE = new TradeScreen();

    public static TradeScreen instance() {
        return INSTANCE;
    }

    private TradeScreen() {}

    /// The trade's own buttons, by slot: your money, theirs, your status, theirs, cancel.
    static final int YOUR_MONEY = 3, THEIR_MONEY = 5, YOUR_STATUS = 12, THEIR_STATUS = 14, CANCEL = 22;

    /// The menu's trade slots, each side in order (the server's filler panes and buttons left out).
    record Layout(List<Integer> yours, List<Integer> theirs) {}

    /// Package-private for tests: the slots that are a side's to trade with, or null when the menu isn't laid out as
    /// FOE+ knows (its money where it should be).
    static Layout layout(ChestMenu menu) {
        if (menu.getRowCount() != 6) return null;
        ItemStack money = menu.getSlot(YOUR_MONEY).getItem();
        // still filling in (it's just opened, or back from the money box): the panel stays up, empty for a moment,
        // so the server's menu doesn't flash
        if (money.isEmpty()) return new Layout(List.of(), List.of());
        if (!money.getHoverName().getString().startsWith("Money:")) return null;
        List<Integer> yours = new ArrayList<>(), theirs = new ArrayList<>();
        for (int i = 0; i < 54; i++) {
            int col = i % 9;
            if (col == 4 || i == YOUR_MONEY || i == THEIR_MONEY || i == YOUR_STATUS || i == THEIR_STATUS || i == CANCEL) continue;
            ItemStack st = menu.getSlot(i).getItem();
            if (isFiller(st)) continue;
            (col < 4 ? yours : theirs).add(i);
        }
        return new Layout(yours, theirs);
    }

    /// The server's filler: a nameless glass pane.
    static boolean isFiller(ItemStack st) {
        return !st.isEmpty() && st.getHoverName().getString().isBlank()
                && net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(st.getItem()).getPath().endsWith("stained_glass_pane");
    }

    /// The last trade laid out (its slots, its value tags) and when: while the server sends the trade again (each
    /// countdown second, back from the money box) its slots come in a moment after the menu, and the panel keeps this
    /// shape and these values till they're in, instead of shrinking for a frame (the flashing).
    private Layout lastLayout;
    private TradeValueBox.Side[] lastSides;
    private long lastLayoutAt;
    static final long KEEP_MS = 5_000L;

    private Layout layoutOf(Screen screen) {
        if (!(screen instanceof ContainerScreen chest) || !TradeValueBox.wood(screen)) return null;
        Layout l = layout(chest.getMenu());
        long now = System.currentTimeMillis();
        if (l != null && filling(chest.getMenu())) {
            if (lastLayout != null && now - lastLayoutAt <= KEEP_MS) return lastLayout;
            return l;
        }
        if (l != null) { lastLayout = l; lastLayoutAt = now; }
        return l;
    }

    /// The trade's slots aren't in yet (the menu just opened again).
    private static boolean filling(ChestMenu menu) {
        return menu.getRowCount() == 6 && menu.getSlot(YOUR_MONEY).getItem().isEmpty();
    }

    /// The value tags: the last ones while the slots are still coming in.
    private TradeValueBox.Side[] sidesOf(ContainerScreen screen) {
        if (filling(screen.getMenu()) && lastSides != null && System.currentTimeMillis() - lastLayoutAt <= KEEP_MS) return lastSides;
        TradeValueBox.Side[] s = TradeValueBox.read(screen);
        if (!filling(screen.getMenu())) lastSides = s;
        return s;
    }

    //region Where things are (GUI pixels)
    /// Two columns (a side's grid, its price tag under it) with the buttons between: about as wide as the menu
    /// and your inventory are tall, so it fits any screen and leaves no empty room.
    static final int PAD = 5, HEAD = 12, SLOT = 18, COLS = 5, CENTER = 68, GAP = 5, COL = 100, VERDICT = 14, BTN = 15, BTN_STEP = 18;

    /// {x, y, w, h} of the panel, or null when it doesn't fit the screen (the server's look then).
    static int[] panelAt(Screen screen, Layout l) {
        int w = 2 * PAD + 2 * COL + CENTER + 2 * GAP;
        if (w > screen.width - 4) return null;
        TradeValueBox.Side[] sides = INSTANCE.sidesOf((ContainerScreen) screen);
        int body = bodyH(l, sides);
        int h = PAD + HEAD + GAP + body + GAP + VERDICT + PAD;
        int top = (screen.height - (114 + 6 * 18)) / 2;
        int bottom = top + 6 * 18 + 27;               // just above your inventory
        // at least as tall as the menu's own top part, so none of it shows above
        int y = Math.max(2, Math.min(bottom - h, top - 3));
        return new int[]{(screen.width - w) / 2, y, w, Math.max(h, bottom - y)};
    }

    static int gridW() {
        return COLS * SLOT + 4;
    }

    static int gridH(Layout l) {
        int n = Math.max(l.yours().size(), l.theirs().size());
        return ((n + COLS - 1) / COLS) * SLOT + 4;
    }

    /// A column: its grid, and its tag under it (the taller of the two tags, so both line up); or the buttons.
    static int bodyH(Layout l, TradeValueBox.Side[] sides) {
        int tags = Math.max(TradeValueBox.tagHeight(sides[0]), TradeValueBox.tagHeight(sides[1]));
        return Math.max(gridH(l) + GAP + tags, 2 * BTN_STEP + BTN);
    }

    /// A side's column: {x}, yours on the left.
    static int colX(int[] p, boolean yours) {
        return yours ? p[0] + PAD : p[0] + p[2] - PAD - COL;
    }

    /// Where a side's grid is: {x, y}, at the top of its column.
    static int[] gridAt(int[] p, boolean yours) {
        int y = p[1] + PAD + HEAD + GAP;
        int x = colX(p, yours) + (COL - gridW()) / 2;
        return new int[]{x, y};
    }

    /// The slot drawn at index `k` of a side's grid: {x, y}.
    static int[] cellAt(int[] grid, int k) {
        return new int[]{grid[0] + 2 + (k % COLS) * SLOT + 1, grid[1] + 2 + (k / COLS) * SLOT + 1};
    }

    /// Each side's own buttons sit right beside its grid (its money on top, its ready box under it), and Cancel alone in
    /// the middle under them: {x, y, w, h}, in order your status, your money, their money, their status, cancel.
    static final int SQ = 18;

    static int[][] buttons(int[] p, Layout l) {
        int[] you = gridAt(p, true), them = gridAt(p, false);
        int yx = you[0] + gridW() + 4, tx = them[0] - 4 - SQ, top = you[1] + 2;
        int cw = CENTER - 8, cx = p[0] + (p[2] - cw) / 2;
        int cy = you[1] + gridH(l) + GAP + 2;
        return new int[][]{
                {yx, top + SQ + 3, SQ, SQ},     // your ready box
                {yx, top, SQ, SQ},              // your money
                {tx, top, SQ, SQ},              // their money
                {tx, top + SQ + 3, SQ, SQ},     // their ready box
                {cx, cy, cw, BTN}};             // cancel
    }

    static final int[] BUTTON_SLOTS = {YOUR_STATUS, YOUR_MONEY, THEIR_MONEY, THEIR_STATUS, CANCEL};

    private static boolean in(double mx, double my, int x, int y, int w, int h) {
        return mx >= x && mx < x + w && my >= y && my < y + h;
    }
    //endregion

    //region The look: Wood or Classic, from a small menu by the trade's top right corner
    static final int STYLE_H = 13;
    static final String[] LOOKS = {"Wood", "Classic"};
    private boolean styleMenuOpen;

    /// A trade menu (either look).
    static boolean trade(Screen screen) {
        return screen instanceof ContainerScreen && Configs.mainConfig.enableMod.get()
                && TradeValueBox.partner(screen.getTitle().getString()) != null;
    }

    static boolean woodOn() {
        return Configs.inventoryScreenConfig.woodTradeScreen.get();
    }

    static int lookW(Font font) {
        int w = 0;
        for (String l : LOOKS) w = Math.max(w, font.width(l));
        return w + 18;
    }

    /// The Look button {x, y, w, up}: on FOE+'s panel, its bottom left corner beside what you gain or lose (its
    /// menu opening upward); on the server's menu, just above its top right corner (inside it when there's no room).
    int[] lookAt(Screen screen, Font font) {
        int w = lookW(font);
        Layout l = layoutOf(screen);
        int[] p = l == null ? null : panelAt(screen, l);
        if (p != null) return new int[]{p[0] + PAD, p[1] + p[3] - PAD - STYLE_H, w, 1};
        var pos = (dannypx.foe.mixin.accessor.ContainerScreenPosAccessor) screen;
        int right = pos.foe$leftPos() + pos.foe$imageWidth(), top = pos.foe$topPos();
        int y = top - STYLE_H - 2;
        if (y < 2) return new int[]{right - w - 3, top + 3, w, 0};
        return new int[]{right - w, y, w, 0};
    }

    /// Where the open menu's option `o` is (its top): under the button, or over it when it opens upward.
    static int optionY(int[] lk, int o) {
        return lk[3] == 1 ? lk[1] - (LOOKS.length - o) * STYLE_H : lk[1] + STYLE_H + o * STYLE_H;
    }

    /// Which option of the open Look menu is at (x, y), or -1.
    static int lookOption(int[] lk, double x, double y) {
        if (x < lk[0] || x >= lk[0] + lk[2]) return -1;
        for (int o = 0; o < LOOKS.length; o++) if (y >= optionY(lk, o) && y < optionY(lk, o) + STYLE_H) return o;
        return -1;
    }

    private void drawLook(GuiGraphicsExtractor g, Font font, int[] lk, int mouseX, int mouseY) {
        boolean over = in(mouseX, mouseY, lk[0], lk[1], lk[2], STYLE_H) || styleMenuOpen;
        g.fill(lk[0], lk[1], lk[0] + lk[2], lk[1] + STYLE_H, over ? 0xFF9A7236 : 0xFF5A3E2B);
        g.fill(lk[0] + 1, lk[1] + 1, lk[0] + lk[2] - 1, lk[1] + STYLE_H - 1, over ? 0xFF3A281A : 0xFF22160E);
        int tc = over ? 0xFFFFF4D6 : 0xFFD8C8A8;
        g.text(font, LOOKS[woodOn() ? 0 : 1], lk[0] + 5, lk[1] + 3, tc, false);
        int ax = lk[0] + lk[2] - 9, ay = lk[1] + 5;
        if (lk[3] == 1) { g.fill(ax + 2, ay, ax + 3, ay + 1, tc); g.fill(ax + 1, ay + 1, ax + 4, ay + 2, tc); g.fill(ax, ay + 2, ax + 5, ay + 3, tc); }
        else { g.fill(ax, ay, ax + 5, ay + 1, tc); g.fill(ax + 1, ay + 1, ax + 4, ay + 2, tc); g.fill(ax + 2, ay + 2, ax + 3, ay + 3, tc); }
        if (!styleMenuOpen) return;
        int hot = lookOption(lk, mouseX, mouseY);
        int my0 = optionY(lk, 0);
        g.fill(lk[0] - 1, my0 - (lk[3] == 1 ? 1 : 0), lk[0] + lk[2] + 1, my0 + LOOKS.length * STYLE_H + (lk[3] == 1 ? 0 : 1), 0xFF0D0805);
        for (int o = 0; o < LOOKS.length; o++) {
            int oy = optionY(lk, o);
            boolean chosen = (o == 0) == woodOn();
            g.fill(lk[0], oy, lk[0] + lk[2], oy + STYLE_H, o == hot ? 0xFF5C4129 : chosen ? 0xFF3F2B14 : 0xFF2B1D12);
            if (chosen) g.fill(lk[0], oy, lk[0] + 2, oy + STYLE_H, 0xFFE0A630);
            g.text(font, LOOKS[o], lk[0] + 5, oy + 3, chosen ? 0xFFFFD873 : o == hot ? 0xFFFFF4D6 : 0xFFE8D8B8, false);
        }
    }

    /// The Look button and its menu, over either look.
    /// The button is drawn under tooltips (in the wood look just before its tooltip, in the server's look just before
    /// the menu's: {@link #drawLookUnderTooltip}); here, over everything, only while its menu is open.
    public void renderLook(Screen screen, GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
        if (!trade(screen) || !styleMenuOpen) return;
        Font font = Minecraft.getInstance().font;
        g.nextStratum();
        drawLook(g, font, lookAt(screen, font), mouseX, mouseY);
    }

    /// In the server's look: the Look button, drawn just before the menu's tooltip so the tooltip goes over it.
    public void drawLookUnderTooltip(Screen screen, GuiGraphicsExtractor g, int mouseX, int mouseY) {
        if (!trade(screen) || active(screen)) return;
        Font font = Minecraft.getInstance().font;
        drawLook(g, font, lookAt(screen, font), mouseX, mouseY);
    }

    /// A click on the Look button or its menu: true when it was one (then the menu under it gets none).
    private boolean lookClick(Screen screen, double x, double y) {
        if (!trade(screen)) return false;
        int[] lk = lookAt(screen, Minecraft.getInstance().font);
        if (styleMenuOpen) {
            int o = lookOption(lk, x, y);
            styleMenuOpen = false;
            if (o >= 0) {
                if ((o == 0) != woodOn()) {
                    Configs.inventoryScreenConfig.woodTradeScreen.accept(o == 0);
                    Configs.inventoryScreenConfig.save();
                }
                uiClick();
                return true;
            }
            if (in(x, y, lk[0], lk[1], lk[2], STYLE_H)) { uiClick(); return true; }
            return false;
        }
        if (in(x, y, lk[0], lk[1], lk[2], STYLE_H)) { styleMenuOpen = true; uiClick(); return true; }
        return false;
    }

    /// The point is on the Look button or its open menu.
    boolean onLook(Screen screen, double x, double y) {
        if (!trade(screen)) return false;
        int[] lk = lookAt(screen, Minecraft.getInstance().font);
        return in(x, y, lk[0], lk[1], lk[2], STYLE_H) || (styleMenuOpen && lookOption(lk, x, y) >= 0);
    }

    private static void uiClick() {
        Minecraft.getInstance().getSoundManager().play(net.minecraft.client.resources.sounds.SimpleSoundInstance.forUI(net.minecraft.sounds.SoundEvents.UI_BUTTON_CLICK, 1.0f));
    }
    //endregion

    /// The panel is up over this menu.
    public boolean active(Screen screen) {
        Layout l = layoutOf(screen);
        return l != null && panelAt(screen, l) != null;
    }

    public boolean covers(Screen screen, double mx, double my) {
        if (onLook(screen, mx, my)) return true;
        Layout l = layoutOf(screen);
        if (l == null) return false;
        int[] p = panelAt(screen, l);
        return p != null && in(mx, my, p[0], p[1], p[2], p[3]);
    }

    //region Drawing
    public void render(Screen screen, GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
        Layout l = layoutOf(screen);
        if (l == null) return;
        int[] p = panelAt(screen, l);
        if (p == null) return;
        ChestMenu menu = ((ContainerScreen) screen).getMenu();
        Font font = Minecraft.getInstance().font;
        g.nextStratum();
        int x = p[0], y = p[1], w = p[2], h = p[3];
        // the frame
        g.fill(x - 3, y - 3, x + w + 3, y + h + 3, TradeValueBox.EDGE);
        g.fill(x - 2, y - 2, x + w + 2, y + h + 2, TradeValueBox.RIM);
        g.fill(x - 1, y - 1, x + w + 1, y + h + 1, TradeValueBox.BODY);
        g.fill(x + 1, y + 1, x + w - 1, y + h - 1, TradeValueBox.INNER);
        g.fill(x + 2, y + 2, x + w - 2, y + h - 2, TradeValueBox.BODY);
        // the heading: a name tab right over each side's grid (you on the left, them on the right), TRADE between
        String title = screen.getTitle().getString();
        String partner = TradeValueBox.partner(title);
        String countdown = "";
        int dash = partner == null ? -1 : partner.lastIndexOf(" - ");
        if (dash > 0) { countdown = partner.substring(dash + 3).trim(); partner = partner.substring(0, dash).trim(); }
        int hy = y + PAD;
        for (int side = 0; side < 2; side++) {
            boolean yours = side == 0;
            int[] gp = gridAt(p, yours);
            int col = yours ? YOU : THEM;
            g.fill(gp[0], hy, gp[0] + gridW(), hy + HEAD + GAP, col);
            g.fill(gp[0] + 1, hy + 1, gp[0] + gridW() - 1, hy + HEAD + GAP, yours ? YOU_TRAY : THEM_TRAY);
            String name = yours ? "You" : partner == null ? "Them" : partner;
            name = font.plainSubstrByWidth(name, gridW() - 8);
            g.text(font, name, gp[0] + (gridW() - font.width(name)) / 2, hy + 3, col, false);
        }
        Component trade = Component.literal("TRADE").withStyle(st -> st.withColor(0xF2E6C8).withBold(true));
        g.text(font, trade, x + (w - font.width(trade)) / 2, hy + 3, 0xFFFFFFFF, false);
        if (!countdown.isEmpty()) g.text(font, countdown, x + (w - font.width(countdown)) / 2, hy + 3 + 11, 0xFF8CF07A, false);

        // the two price tags, each under its side's grid
        TradeValueBox.Side[] sides = sidesOf((ContainerScreen) screen);
        int ty = y + PAD + HEAD + GAP + gridH(l) + GAP;
        TradeValueBox.drawTag(g, colX(p, true), ty, COL, "YOU GIVE", sides[0]);
        TradeValueBox.drawTag(g, colX(p, false), ty, COL, "THEY GIVE", sides[1]);

        // the two grids
        ItemStack hovered = null;
        boolean carrying = !menu.getCarried().isEmpty();
        for (int side = 0; side < 2; side++) {
            boolean yours = side == 0;
            List<Integer> slots = yours ? l.yours() : l.theirs();
            int[] gp = gridAt(p, yours);
            int gh = gridH(l);
            int col = yours ? YOU : THEM;
            g.fill(gp[0], gp[1], gp[0] + gridW(), gp[1] + gh, col);
            g.fill(gp[0] + 1, gp[1], gp[0] + gridW() - 1, gp[1] + gh - 1, yours ? YOU_TRAY : THEM_TRAY);
            for (int k = 0; k < slots.size(); k++) {
                int[] c = cellAt(gp, k);
                g.fill(c[0], c[1], c[0] + 16, c[1] + 16, yours ? YOU_SLOT : THEM_SLOT);
                g.fill(c[0], c[1], c[0] + 16, c[1] + 1, yours ? YOU_SLOT_TOP : THEM_SLOT_TOP);
                ItemStack st = menu.getSlot(slots.get(k)).getItem();
                if (!st.isEmpty()) {
                    g.item(st, c[0], c[1]);
                    g.itemDecorations(font, st, c[0], c[1]);
                }
                if (in(mouseX, mouseY, c[0] - 1, c[1] - 1, SLOT, SLOT)) {
                    g.fill(c[0], c[1], c[0] + 16, c[1] + 16, 0x80FFFFFF);
                    if (!st.isEmpty()) hovered = st;
                }
            }
        }

        // the middle: your status, the money each side puts in, their status, cancel
        int[][] b = buttons(p, l);
        for (int i = 0; i < b.length; i++) {
            ItemStack st = menu.getSlot(BUTTON_SLOTS[i]).getItem();
            boolean over = in(mouseX, mouseY, b[i][0], b[i][1], b[i][2], b[i][3]);
            if (over && !st.isEmpty()) hovered = st;
            button(g, font, b[i], BUTTON_SLOTS[i], st, over);
        }

        // what you come out with
        if (!(sides[0].empty() && sides[1].empty())) TradeValueBox.verdictAt(g, sides[1], sides[0], x + w / 2, y + h - PAD - VERDICT);
        else {
            // in the room between the Look button (bottom left) and the same gap on the right, so they never touch
            int room = w - 2 * (PAD + lookW(font) + 4);
            String none = font.plainSubstrByWidth("Add items to see their worth", room);
            g.text(font, none, x + (w - font.width(none)) / 2, y + h - PAD - VERDICT + 4, 0xFFA8957A, false);
        }

        // the Look button, before the tooltip so the tooltip goes over it
        drawLook(g, font, lookAt(screen, font), mouseX, mouseY);

        // the item on your mouse goes over the screen; else the hovered slot's own tooltip
        if (carrying && System.currentTimeMillis() - buttonClickAt < BUTTON_PICKUP_MS) {
            // a button's own item, for a moment on the mouse after clicking it: not shown
        } else if (carrying) {
            g.nextStratum();
            ItemStack c = menu.getCarried();
            g.item(c, mouseX - 8, mouseY - 8);
            g.itemDecorations(font, c, mouseX - 8, mouseY - 8);
        } else if (hovered != null) {
            dannypx.foe.helper.GuiGraphicsHelper.itemTooltipNow(g, font, hovered, mouseX, mouseY);
        }
    }

    /// Your side's colour (blue) and theirs (gold): the name tab, the grid's edge and its buttons' edge.
    static final int YOU = 0xFF7EC8F5, THEM = 0xFFE8B96A;
    static final int YOU_TRAY = 0xFF1A2A36, THEM_TRAY = 0xFF33240F, YOU_SLOT = 0xFF2C4557, THEM_SLOT = 0xFF4E391B,
            YOU_SLOT_TOP = 0xFF223747, THEM_SLOT_TOP = 0xFF3F2E15;

    /// One button: a side's money ($) or ready box (a tick once ready), edged in that side's colour; or Cancel.
    private static void button(GuiGraphicsExtractor g, Font font, int[] r, int slot, ItemStack st, boolean over) {
        int x = r[0], y = r[1], w = r[2], h = r[3];
        if (slot == CANCEL) {
            int body = over ? 0xFF9A2A22 : 0xFF7A1F1A;
            g.fill(x, y, x + w, y + h, 0xFF2A0A08);
            g.fill(x + 1, y + 1, x + w - 1, y + h - 1, body);
            g.fill(x + 1, y + 1, x + w - 1, y + 2, lighter(body));
            String c = "Cancel";
            g.text(font, c, x + (w - font.width(c)) / 2, y + (h - 8) / 2, 0xFFFFE6E0, false);
            return;
        }
        boolean yours = slot == YOUR_MONEY || slot == YOUR_STATUS;
        int edge = yours ? YOU : THEM;
        if (slot == YOUR_MONEY || slot == THEIR_MONEY) {
            int body = over ? 0xFF6A5420 : 0xFF4A3A16;
            // money in: a soft green glow pulsing round the box, so it's easy to see at a glance
            boolean in = dannypx.foe.config.Configs.inventoryScreenConfig.tradeMoneyGlow.get()
                    && TradeValueBox.moneyOf(st.getHoverName().getString()) > 0;
            if (in) {
                double pulse = 0.5 + 0.5 * Math.sin(System.currentTimeMillis() / 300.0);
                for (int i = 3; i >= 1; i--) {
                    int a = (int) ((40 + 70 * pulse) / i);
                    ring(g, x - i, y - i, w + 2 * i, h + 2 * i, a << 24 | 0x7CE85A);
                }
                edge = 0xFF000000 | 0x7CE85A;
            }
            g.fill(x, y, x + w, y + h, edge);
            g.fill(x + 1, y + 1, x + w - 1, y + h - 1, body);
            Component d = Component.literal("$").withStyle(st2 -> st2.withColor(0x7CE85A).withBold(true));
            // a bit bigger than the text (1.5x), centred in the box
            float k = 1.5f;
            g.pose().pushMatrix();
            g.pose().translate(x + (w - font.width(d) * k) / 2f + 0.5f, y + (h - 7 * k) / 2f);
            g.pose().scale(k, k);
            g.text(font, d, 0, 0, 0xFFFFFFFF, true);
            g.pose().popMatrix();
            return;
        }
        String name = st.getHoverName().getString();
        boolean ready = st.is(Items.DYED_TERRACOTTA.lime()) || name.endsWith("Ready") && !name.contains("Not");
        int body = ready ? 0xFF2E7A22 : 0xFF2A2420;
        if (over) body = lighter(body);
        g.fill(x, y, x + w, y + h, edge);
        g.fill(x + 1, y + 1, x + w - 1, y + h - 1, body);
        // not ready yet: the tick is there greyed out, so it's clear where to click (brighter under the mouse)
        tick(g, x + 4, y + 5, ready ? 0xFFFFFFFF : over && yours ? 0xFFB8B8B8 : 0xFF6A6460);
    }

    /// A one-pixel outline.
    private static void ring(GuiGraphicsExtractor g, int x, int y, int w, int h, int c) {
        g.fill(x, y, x + w, y + 1, c);
        g.fill(x, y + h - 1, x + w, y + h, c);
        g.fill(x, y + 1, x + 1, y + h - 1, c);
        g.fill(x + w - 1, y + 1, x + w, y + h - 1, c);
    }

    /// A 10x8 pixel tick.
    private static void tick(GuiGraphicsExtractor g, int x, int y, int c) {
        int[][] px = {{0, 4}, {1, 5}, {2, 6}, {3, 5}, {4, 4}, {5, 3}, {6, 2}, {7, 1}, {8, 0}};
        for (int[] q : px) g.fill(x + q[0], y + q[1], x + q[0] + 2, y + q[1] + 2, c);
    }

    private static int lighter(int argb) {
        int rr = Math.min(255, (argb >> 16 & 255) + 30), gg = Math.min(255, (argb >> 8 & 255) + 30), bb = Math.min(255, (argb & 255) + 30);
        return 0xFF000000 | rr << 16 | gg << 8 | bb;
    }
    //endregion

    //region Clicks
    /// False when the click was the panel's: a slot or button there gets the same click on the server's slot.
    public boolean allowClick(Screen screen, MouseButtonEvent event) {
        if (lookClick(screen, event.x(), event.y())) return false;
        Layout l = layoutOf(screen);
        if (l == null) return true;
        int[] p = panelAt(screen, l);
        if (p == null) return true;
        double x = event.x(), y = event.y();
        if (!in(x, y, p[0], p[1], p[2], p[3])) return true;
        Integer slot = null;
        for (int side = 0; side < 2 && slot == null; side++) {
            List<Integer> slots = side == 0 ? l.yours() : l.theirs();
            int[] gp = gridAt(p, side == 0);
            for (int k = 0; k < slots.size(); k++) {
                int[] c = cellAt(gp, k);
                if (in(x, y, c[0] - 1, c[1] - 1, SLOT, SLOT)) { slot = slots.get(k); break; }
            }
        }
        int[][] b = buttons(p, l);
        for (int i = 0; i < b.length && slot == null; i++) if (in(x, y, b[i][0], b[i][1], b[i][2], b[i][3])) slot = BUTTON_SLOTS[i];
        Minecraft mc = Minecraft.getInstance();
        int button = dannypx.foe.compat.Mouse.old(event.button());
        if (slot != null && (button == 0 || button == 1) && mc.gameMode != null && mc.player != null) {
            ChestMenu menu = ((ContainerScreen) screen).getMenu();
            boolean shift = event.hasShiftDown();
            mc.gameMode.handleContainerInput(menu.containerId, slot, button, shift ? ContainerInput.QUICK_MOVE : ContainerInput.PICKUP, mc.player);
            for (int b2 : BUTTON_SLOTS) if (b2 == slot) buttonClickAt = System.currentTimeMillis();
        }
        return false;
    }

    /// When one of the buttons (ready, money, cancel) was last clicked. The click picks the button's item up on this
    /// side for a moment until the server puts it back: it isn't drawn on the mouse then (the red block that flashed).
    private long buttonClickAt = 0L;
    static final long BUTTON_PICKUP_MS = 800L;

    public boolean allowOther(Screen screen, double mx, double my) {
        return !covers(screen, mx, my);
    }
    //endregion
}
