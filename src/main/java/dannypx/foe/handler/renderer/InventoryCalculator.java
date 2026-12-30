package dannypx.foe.handler.renderer;

import dannypx.foe.screens.element.hud.FoeRBoxes;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import dannypx.foe.compat.GLFW;

import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;
import java.util.Locale;

/**
 * The inventory's calculator: a small tab under the Stats tab on the inventory's right edge. Click it and a
 * calculator opens beside the inventory (in place of the stats, if they were open). Buttons or the keyboard: digits,
 * + - × ÷, brackets, and K / M / B for thousands, millions and billions ("2.5m + 300k"), so money adds up quickly.
 * The answer shows as you type; = (or Enter) keeps it to go on from.
 */
public final class InventoryCalculator {
    private InventoryCalculator() {}

    static final int TAB_W = InventoryStatsTab.TAB_W, TAB_H = InventoryStatsTab.TAB_H;
    static final int BTN_W = 20, BTN_H = 14, GAP = 2, PAD = 5, DISPLAY_H = 24, COLS = 4;
    static final String[][] KEYS = {
            {"C", "←", "(", ")"},
            {"7", "8", "9", "÷"},
            {"4", "5", "6", "×"},
            {"1", "2", "3", "−"},
            {"0", ".", "K", "+"},
            {"M", "B", "%", "="}};

    private static boolean open = false;
    private static String expr = "";
    /// The answer last worked out with =, shown until the next key.
    private static boolean shownAnswer = false;

    public static boolean isOpen() {
        return open;
    }

    //region Where it goes
    /// The tab, just under the Stats tab.
    static int[] tab(int invRight, int invTop) {
        int[] s = InventoryStatsTab.tab(invRight, invTop);
        return new int[]{invRight, s[1] + s[3] + 2, TAB_W, TAB_H};
    }

    static int panelW() {
        return 2 * PAD + COLS * BTN_W + (COLS - 1) * GAP;
    }

    static int panelH() {
        return 2 * PAD + DISPLAY_H + GAP + KEYS.length * BTN_H + (KEYS.length - 1) * GAP;
    }

    /// The calculator's box: right of the tabs, at the inventory's top (null: no room on the screen).
    static int[] panel(int invRight, int invTop, int screenW) {
        int x = invRight + TAB_W + 4;
        if (x + panelW() > screenW - 2) return null;
        return new int[]{x, invTop, panelW(), panelH()};
    }

    static int[] key(int[] p, int row, int col) {
        return new int[]{p[0] + PAD + col * (BTN_W + GAP), p[1] + PAD + DISPLAY_H + GAP + row * (BTN_H + GAP), BTN_W, BTN_H};
    }
    //endregion

    //region Drawing
    public static void render(GuiGraphicsExtractor g, Font font, int invRight, int invTop, int screenW, int mouseX, int mouseY) {
        boolean foeR = FoeRBoxes.on();
        int[] t = tab(invRight, invTop);
        g.fill(t[0] - 1, t[1], t[0] + t[2] + 1, t[1] + t[3], 0xFF000000);
        int fill = foeR ? (open ? 0xFF8A6440 : 0xFF6B4A2B) : (open ? 0xFF2A4E6E : 0xFF1B3450);
        g.fill(t[0] - 1, t[1] + 1, t[0] + t[2], t[1] + t[3] - 1, fill);
        icon(g, t[0] + 3, t[1] + 4, open ? 0xFFFFFF55 : 0xFFFFFFFF);
        if (in(mouseX, mouseY, t)) g.setTooltipForNextFrame(font, Component.literal(open ? "Close the calculator" : "Calculator"), mouseX, mouseY);
        if (!open) return;
        int[] p = panel(invRight, invTop, screenW);
        if (p == null) return;
        int x = p[0], y = p[1], w = p[2], h = p[3];
        int edge = foeR ? 0xFF6B4A2B : 0xFFE6E6E6, body = foeR ? 0xE0101418 : 0xC0000000;
        g.fill(x, y, x + w, y + h, edge);
        g.fill(x + 1, y + 1, x + w - 1, y + h - 1, body);
        // the display: what you typed above, the answer below
        int dx = x + PAD, dy = y + PAD, dw = w - 2 * PAD;
        g.fill(dx, dy, dx + dw, dy + DISPLAY_H, 0xFF0A0E10);
        g.fill(dx, dy, dx + dw, dy + 1, 0xFF000000);
        String top = shownAnswer ? "" : expr;
        String shownTop = top;
        while (font.width(shownTop) > dw - 6 && shownTop.length() > 1) shownTop = shownTop.substring(1);
        g.text(font, shownTop, dx + dw - 3 - font.width(shownTop), dy + 3, 0xFF8A9AAA, false);
        BigDecimal v = evaluate(expr);
        String answer = expr.isEmpty() ? "0" : v == null ? (shownAnswer ? "Error" : "") : format(v);
        String shownAns = answer;
        if (font.width(shownAns) > dw - 6) shownAns = v == null ? answer : shortMoney(v);
        g.text(font, shownAns, dx + dw - 3 - font.width(shownAns), dy + 13, v == null && shownAnswer ? 0xFFFF5555 : 0xFFFFFFFF, false);
        // the keys
        for (int r = 0; r < KEYS.length; r++) for (int c = 0; c < COLS; c++) {
            String k = KEYS[r][c];
            int[] b = key(p, r, c);
            boolean over = in(mouseX, mouseY, b);
            int kb = k.equals("=") ? 0xFF2E7A22 : k.equals("C") || k.equals("←") ? 0xFF6A2420
                    : "÷×−+%()".contains(k) ? (foeR ? 0xFF5A4028 : 0xFF2A4560) : "KMB".contains(k) ? 0xFF5A4A16 : 0xFF2C2C2C;
            if (over) kb = lighter(kb);
            g.fill(b[0], b[1], b[0] + b[2], b[1] + b[3], 0xFF000000);
            g.fill(b[0] + 1, b[1] + 1, b[0] + b[2] - 1, b[1] + b[3] - 1, kb);
            g.fill(b[0] + 1, b[1] + 1, b[0] + b[2] - 1, b[1] + 2, lighter(kb));
            int tc = "KMB".contains(k) ? 0xFFFFE08A : 0xFFFFFFFF;
            g.text(font, k, b[0] + (b[2] - font.width(k) + 1) / 2, b[1] + (b[3] - 8) / 2 + 1, tc, true);
        }
    }

    /// A tiny calculator, 8 x 10 pixels.
    private static void icon(GuiGraphicsExtractor g, int x, int y, int c) {
        g.fill(x, y, x + 8, y + 10, c);
        g.fill(x + 1, y + 1, x + 7, y + 9, 0xFF1B2530);
        g.fill(x + 2, y + 2, x + 6, y + 4, c);
        for (int r = 0; r < 2; r++) for (int k = 0; k < 2; k++) g.fill(x + 2 + k * 3, y + 5 + r * 2, x + 3 + k * 3, y + 6 + r * 2, c);
    }

    private static int lighter(int argb) {
        int r = Math.min(255, (argb >> 16 & 255) + 28), gg = Math.min(255, (argb >> 8 & 255) + 28), b = Math.min(255, (argb & 255) + 28);
        return 0xFF000000 | r << 16 | gg << 8 | b;
    }
    //endregion

    //region Input
    /// A click on the tab or a key: true when it was the calculator's (nothing under it gets the click then).
    public static boolean click(double mx, double my, int invRight, int invTop, int screenW) {
        if (in(mx, my, tab(invRight, invTop))) {
            open = !open;
            // one panel beside the inventory at a time: the stats close while the calculator is open
            if (open && dannypx.foe.config.Configs.inventoryScreenConfig.showFishingStatsList.get()) {
                dannypx.foe.config.Configs.inventoryScreenConfig.showFishingStatsList.accept(false);
                dannypx.foe.config.Configs.inventoryScreenConfig.save();
            }
            sound();
            return true;
        }
        if (!open) return false;
        int[] p = panel(invRight, invTop, screenW);
        if (p == null || !in(mx, my, p)) return false;
        for (int r = 0; r < KEYS.length; r++) for (int c = 0; c < COLS; c++) {
            if (in(mx, my, key(p, r, c))) {
                press(KEYS[r][c]);
                sound();
                return true;
            }
        }
        return true;      // on the calculator, between its keys
    }

    /// The Stats tab was opened: the calculator makes room.
    public static void close() {
        open = false;
    }

    /// A key typed while it's open: true when it was the calculator's.
    public static boolean key(int key, int modifiers) {
        if (!open) return false;
        boolean shift = (modifiers & GLFW.GLFW_MOD_SHIFT) != 0;
        String k = switch (key) {
            case GLFW.GLFW_KEY_KP_0, GLFW.GLFW_KEY_KP_1, GLFW.GLFW_KEY_KP_2, GLFW.GLFW_KEY_KP_3, GLFW.GLFW_KEY_KP_4,
                 GLFW.GLFW_KEY_KP_5, GLFW.GLFW_KEY_KP_6, GLFW.GLFW_KEY_KP_7, GLFW.GLFW_KEY_KP_8, GLFW.GLFW_KEY_KP_9 ->
                    String.valueOf(key == GLFW.GLFW_KEY_KP_0 ? 0 : key - GLFW.GLFW_KEY_KP_1 + 1);
            case GLFW.GLFW_KEY_KP_DECIMAL, GLFW.GLFW_KEY_PERIOD -> ".";
            case GLFW.GLFW_KEY_KP_DIVIDE, GLFW.GLFW_KEY_SLASH -> "÷";
            case GLFW.GLFW_KEY_KP_MULTIPLY -> "×";
            case GLFW.GLFW_KEY_KP_SUBTRACT, GLFW.GLFW_KEY_MINUS -> "−";
            case GLFW.GLFW_KEY_KP_ADD -> "+";
            case GLFW.GLFW_KEY_EQUAL -> shift ? "+" : "=";
            case GLFW.GLFW_KEY_KP_ENTER, GLFW.GLFW_KEY_ENTER, GLFW.GLFW_KEY_KP_EQUAL -> "=";
            case GLFW.GLFW_KEY_BACKSPACE -> "←";
            case GLFW.GLFW_KEY_DELETE, GLFW.GLFW_KEY_C -> "C";
            case GLFW.GLFW_KEY_K -> "K";
            case GLFW.GLFW_KEY_M -> "M";
            case GLFW.GLFW_KEY_B -> "B";
            case GLFW.GLFW_KEY_8 -> shift ? "×" : "8";
            case GLFW.GLFW_KEY_9 -> shift ? "(" : "9";
            case GLFW.GLFW_KEY_0 -> shift ? ")" : "0";
            case GLFW.GLFW_KEY_5 -> shift ? "%" : "5";
            case GLFW.GLFW_KEY_1, GLFW.GLFW_KEY_2, GLFW.GLFW_KEY_3, GLFW.GLFW_KEY_4, GLFW.GLFW_KEY_6, GLFW.GLFW_KEY_7 ->
                    shift ? null : String.valueOf(key - GLFW.GLFW_KEY_1 + 1);
            default -> null;
        };
        if (k == null) return false;
        press(k);
        return true;
    }

    /// Package-private for tests: one key of the calculator.
    static void press(String k) {
        switch (k) {
            case "C" -> { expr = ""; shownAnswer = false; }
            case "←" -> {
                if (shownAnswer) { shownAnswer = false; return; }
                if (!expr.isEmpty()) expr = expr.substring(0, expr.length() - 1);
            }
            case "=" -> {
                BigDecimal v = evaluate(expr);
                if (v != null) expr = plain(v);
                shownAnswer = true;
            }
            default -> {
                boolean digit = Character.isDigit(k.charAt(0)) || k.equals(".") || k.equals("(");
                // a fresh number after an answer starts over; an operator goes on from the answer
                if (shownAnswer && digit) expr = "";
                shownAnswer = false;
                if (expr.length() < 64) expr += k;
            }
        }
    }

    static String expr() {
        return expr;
    }

    static void reset() {
        expr = "";
        shownAnswer = false;
    }

    private static void sound() {
        Minecraft.getInstance().getSoundManager().play(
                net.minecraft.client.resources.sounds.SimpleSoundInstance.forUI(net.minecraft.sounds.SoundEvents.UI_BUTTON_CLICK, 1f));
    }
    //endregion

    //region Working it out
    private static final MathContext MC = new MathContext(30, RoundingMode.HALF_UP);

    /// Package-private for tests: the value of what was typed ("2.5M + 300K", "(4+6)×3", "50%"), or null when it
    /// isn't a whole sum yet.
    static BigDecimal evaluate(String s) {
        if (s == null || s.isBlank()) return null;
        try {
            Parser p = new Parser(s.replace(" ", ""));
            BigDecimal v = p.sum();
            return p.at == p.s.length() ? v : null;
        } catch (RuntimeException e) {
            return null;
        }
    }

    private static final class Parser {
        final String s;
        int at = 0;

        Parser(String s) { this.s = s; }

        char peek() { return at < s.length() ? s.charAt(at) : '\0'; }

        BigDecimal sum() {
            BigDecimal v = product();
            while (peek() == '+' || peek() == '−' || peek() == '-') {
                char op = s.charAt(at++);
                BigDecimal r = product();
                v = op == '+' ? v.add(r, MC) : v.subtract(r, MC);
            }
            return v;
        }

        BigDecimal product() {
            BigDecimal v = unary();
            while (peek() == '×' || peek() == '*' || peek() == '÷' || peek() == '/') {
                char op = s.charAt(at++);
                BigDecimal r = unary();
                if (op == '×' || op == '*') v = v.multiply(r, MC);
                else {
                    if (r.signum() == 0) throw new ArithmeticException();
                    v = v.divide(r, MC);
                }
            }
            return v;
        }

        BigDecimal unary() {
            if (peek() == '−' || peek() == '-') { at++; return unary().negate(); }
            if (peek() == '+') { at++; return unary(); }
            BigDecimal v = atom();
            // K, M, B after a number or a bracket; % makes it a hundredth
            while (true) {
                char c = Character.toUpperCase(peek());
                if (c == 'K') { at++; v = v.multiply(BigDecimal.valueOf(1_000L)); }
                else if (c == 'M') { at++; v = v.multiply(BigDecimal.valueOf(1_000_000L)); }
                else if (c == 'B') { at++; v = v.multiply(BigDecimal.valueOf(1_000_000_000L)); }
                else if (c == '%') { at++; v = v.divide(BigDecimal.valueOf(100), MC); }
                else break;
            }
            return v;
        }

        BigDecimal atom() {
            if (peek() == '(') {
                at++;
                BigDecimal v = sum();
                if (peek() == ')') at++;
                else if (at < s.length()) throw new IllegalStateException();
                return v;
            }
            int start = at;
            while (Character.isDigit(peek()) || peek() == '.' || peek() == ',') at++;
            if (start == at) throw new IllegalStateException();
            return new BigDecimal(s.substring(start, at).replace(",", ""));
        }
    }

    /// "1,234,567.89": commas, and at most four decimals.
    static String format(BigDecimal v) {
        BigDecimal r = v.setScale(4, RoundingMode.HALF_UP).stripTrailingZeros();
        if (r.scale() < 0) r = r.setScale(0);
        String plain = r.toPlainString();
        boolean neg = plain.startsWith("-");
        if (neg) plain = plain.substring(1);
        int dot = plain.indexOf('.');
        String whole = dot < 0 ? plain : plain.substring(0, dot), frac = dot < 0 ? "" : plain.substring(dot);
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < whole.length(); i++) {
            if (i > 0 && (whole.length() - i) % 3 == 0) b.append(',');
            b.append(whole.charAt(i));
        }
        return (neg ? "-" : "") + b + frac;
    }

    /// The answer as it goes on in the sum (no commas).
    private static String plain(BigDecimal v) {
        BigDecimal r = v.setScale(4, RoundingMode.HALF_UP).stripTrailingZeros();
        if (r.scale() < 0) r = r.setScale(0);
        return r.toPlainString().replace("-", "−");
    }

    /// "2.5M": a number too long for the display.
    static String shortMoney(BigDecimal v) {
        double d = v.doubleValue(), a = Math.abs(d);
        String[] units = {"", "K", "M", "B", "T"};
        int u = 0;
        // (999.9 rounds up to the next unit: 1.00B, never 1000M)
        while ((a >= 1000 || a >= 999.5 && u > 0) && u < units.length - 1) { a /= 1000; d /= 1000; u++; }
        return String.format(Locale.ROOT, a >= 100 ? "%.0f%s" : a >= 10 ? "%.1f%s" : "%.2f%s", d, units[u]);
    }
    //endregion

    private static boolean in(double mx, double my, int[] r) {
        return mx >= r[0] && mx < r[0] + r[2] && my >= r[1] && my < r[1] + r[3];
    }
}
