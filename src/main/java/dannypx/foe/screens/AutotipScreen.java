package dannypx.foe.screens;

import dannypx.foe.config.Configs;
import dannypx.foe.handler.logic.AutotipHandler;
import dannypx.foe.helper.FoeLocations;
import me.fzzyhmstrs.fzzy_config.validation.misc.ValidatedBoolean;
import me.fzzyhmstrs.fzzy_config.validation.number.ValidatedInt;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Auto Tip (M or O → Auto Tip): on top, what you've tipped this session and in all, and your session limit (with how
 * much of it is used). Then a card for each kind of tip (a reaction win, a chummer of each rarity): its own switch and
 * how much. Under them your last tips, and the rest: whether FOE+ says so in chat, who's never tipped, and a reset for
 * the lifetime count. Changes save straight away.
 */
public class AutotipScreen extends Screen {
    static final int WELL = 0xFF0F151D;

    private final Screen parent;
    private int px, py, pw, ph, gridTop, cw, bottomTop;
    private final List<EditBox> wells = new ArrayList<>();

    /// One kind of tip: its name, colour, letter (null for a reaction), switch and amount.
    private record Kind(String name, int color, String letter, ValidatedBoolean on, ValidatedInt amount) {}

    public AutotipScreen(Screen parent) {
        super(Component.literal("Auto Tip"));
        this.parent = parent;
    }

    private static List<Kind> kinds() {
        var c = Configs.autotipConfig;
        return List.of(
                new Kind("Reaction win", 0xFFC857, null, c.tipReactions, c.reactionAmount),
                new Kind("Common chummer", rarity("common", 0xE8EEF5), "C", c.tipCommonChummer, c.commonChummerAmount),
                new Kind("Rare chummer", rarity("rare", 0x55AAFF), "R", c.tipRareChummer, c.rareChummerAmount),
                new Kind("Epic chummer", rarity("epic", 0x55FF55), "E", c.tipEpicChummer, c.epicChummerAmount),
                new Kind("Legendary chummer", rarity("legendary", 0xFFAA00), "L", c.tipLegendaryChummer, c.legendaryChummerAmount),
                new Kind("Mythical chummer", rarity("mythical", 0xFF55FF), "M", c.tipMythicalChummer, c.mythicalChummerAmount));
    }

    private static int rarity(String r, int fallback) {
        int c = FoeLocations.rarityColor(r);
        return c >= 0 ? c : fallback;
    }

    private static void save() {
        Configs.autotipConfig.save();
    }

    @Override
    protected void init() {
        pw = Math.min(width - 12, 480);
        ph = Math.min(height - 12, 300);
        px = (width - pw) / 2;
        py = (height - ph) / 2;
        gridTop = py + 100;
        cw = (pw - 20 - 8) / 3;
        bottomTop = gridTop + 2 * (42 + 4) + 6;
        wells.clear();
        var cfg = Configs.autotipConfig;

        // top right: the master switch, Done
        int dw = SoundsScreen.fit("Done");
        addRenderableWidget(new SoundsScreen.Flat(px + pw - 10 - dw, py + 10, dw, 18, Component.literal("Done"), true, b -> onClose()));
        int mw = font.width("Auto Tip") + SoundsScreen.TOGGLE_W + 18;
        addRenderableWidget(new SoundsScreen.SwitchRow(px + pw - 10 - dw - 6 - mw, py + 10, mw, "Auto Tip", cfg.enabled::get, b -> {
            cfg.enabled.accept(!cfg.enabled.get());
            save();
        }).tipped("Auto Tip on or off"));

        // the session limit, in its tile
        int tw = (pw - 20 - 8) / 3, lx = px + 10 + 2 * (tw + 4);
        EditBox limit = money(lx + tw - 62, py + 44 + 2, 56, cfg.sessionLimit.get() == 0 ? "" : String.valueOf(cfg.sessionLimit.get()), "none", v -> {
            try {
                cfg.sessionLimit.accept(v.isEmpty() ? 0 : Integer.parseInt(v));
                save();
            } catch (NumberFormatException ignored) {}
        });
        limit.setTooltip(Tooltip.create(Component.literal("The most it tips in one session (empty: no limit)")));

        // a card for each kind of tip
        List<Kind> ks = kinds();
        for (int i = 0; i < ks.size(); i++) {
            Kind k = ks.get(i);
            int x = px + 10 + (i % 3) * (cw + 4), y = gridTop + (i / 3) * (42 + 4);
            addRenderableWidget(new CardSwitch(x + cw - 30, y + 4, k.on()::get, b -> { k.on().accept(!k.on().get()); save(); rebuildWidgets(); }))
                    .setTooltip(Tooltip.create(Component.literal("Tip for a " + k.name().toLowerCase(Locale.ROOT))));
            EditBox amount = money(x + 6, y + 21, cw - 12, String.valueOf(k.amount().get()), "100", v -> {
                if (v.isEmpty()) return;
                try {
                    k.amount().accept(Math.max(100, Integer.parseInt(v)));
                    save();
                } catch (NumberFormatException ignored) {}
            });
            amount.setTooltip(Tooltip.create(Component.literal("How much for each (at least $100)")));
            if (!k.on().get()) amount.setTextColor(SoundsScreen.FAINT);
        }

        // the rest, bottom right
        int sx = px + 10 + 252 + 10, sw = px + pw - 10 - sx;
        if (pw < 440) { sx = px + 10 + (pw - 20) * 55 / 100 + 10; sw = px + pw - 10 - sx; }
        addRenderableWidget(new SoundsScreen.SwitchRow(sx, bottomTop + 12, sw, "Show tips in chat", cfg.announceTips::get, b -> {
            cfg.announceTips.accept(!cfg.announceTips.get());
            save();
        }).tipped("FOE+'s own AUTO TIP line in chat for each tip (in place of the server's PAY line)"));
        EditBox never = new EditBox(font, sx + 5, bottomTop + 49, sw - 8, 10, Component.literal("Never tip"));
        never.setBordered(false);
        never.setMaxLength(200);
        never.setValue(cfg.ignoredPlayers.get());
        never.setHint(Component.literal("name, name...").withColor(SoundsScreen.FAINT & 0xFFFFFF));
        never.setResponder(v -> { cfg.ignoredPlayers.accept(v); save(); });
        never.setTooltip(Tooltip.create(Component.literal("Players never to tip, by name, with commas between")));
        addRenderableWidget(never);
        wells.add(never);
        int rw = SoundsScreen.fit("Reset lifetime");
        addRenderableWidget(new SoundsScreen.Flat(sx, bottomTop + 66, rw, 14, Component.literal("Reset lifetime"), SoundsScreen.Look.DANGER,
                b -> minecraft.setScreen(new net.minecraft.client.gui.screens.ConfirmScreen(yes -> {
                    if (yes) AutotipHandler.instance().resetLifetime();
                    minecraft.setScreen(this);
                }, Component.literal("Reset your lifetime tips?"), Component.literal("The lifetime total and count start again from $0. It can't be undone."),
                        Component.literal("Reset").withStyle(ChatFormatting.RED), Component.literal("Cancel")))));
    }

    /// A dollar box in a well (the well and its "$" are drawn under it).
    private EditBox money(int x, int y, int w, String value, String hint, java.util.function.Consumer<String> changed) {
        EditBox box = new EditBox(font, x + 12, y + 4, w - 16 - (w > 80 ? font.width("each") + 4 : 0), 10, Component.literal("Amount"));
        box.setBordered(false);
        box.setMaxLength(10);
        box.setFilter(t -> t.matches("\\d*"));
        box.setValue(value);
        box.setHint(Component.literal(hint).withColor(SoundsScreen.FAINT & 0xFFFFFF));
        box.setResponder(changed);
        addRenderableWidget(box);
        wells.add(box);
        return box;
    }

    /// Just the switch (on a card): it slides when flipped.
    static final class CardSwitch extends SoundsScreen.Flat {
        final java.util.function.BooleanSupplier on;

        CardSwitch(int x, int y, java.util.function.BooleanSupplier on, OnPress press) {
            super(x, y, SoundsScreen.TOGGLE_W + 4, SoundsScreen.TOGGLE_H + 4, Component.empty(), SoundsScreen.Look.NORMAL, press);
            this.on = on;
        }

        @Override
        protected void renderContents(GuiGraphics g, int mouseX, int mouseY, float delta) {
            SoundsScreen.toggle(g, getX() + 2, getY() + 2, on.getAsBoolean(), "tipcard@" + getX() + ":" + getY());
        }
    }

    private static String money(long v) {
        return String.format(Locale.ROOT, "$%,d", v);
    }

    private static String ago(long at) {
        long s = Math.max(0, (System.currentTimeMillis() - at) / 1000);
        if (s < 60) return s + "s ago";
        if (s < 3600) return (s / 60) + "m ago";
        return (s / 3600) + "h ago";
    }

    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float delta) {
        super.renderBackground(g, mouseX, mouseY, delta);
        var cfg = Configs.autotipConfig;
        var h = AutotipHandler.instance();
        g.fill(0, 0, width, height, 0x60000000);
        SoundsScreen.card(g, px, py, pw, ph, SoundsScreen.BG);
        SoundsScreen.outline(g, px, py, pw, ph, SoundsScreen.LINE);
        g.fill(px + 12, py + 10, px + 15, py + 26, 0xFFFFAA00);
        g.drawString(font, Component.literal("Auto Tip").withStyle(ChatFormatting.BOLD), px + 20, py + 10, SoundsScreen.TXT, false);
        g.drawString(font, "Tips players for you, automatically", px + 20, py + 21, SoundsScreen.DIM, false);
        g.fill(px + 10, py + 34, px + pw - 10, py + 35, SoundsScreen.LINE);

        // the three tiles
        int tw = (pw - 20 - 8) / 3, ty = py + 44;
        tile(g, px + 10, ty, tw, "THIS SESSION", money(h.getSessionTotal()), 0xFF3DDC84, h.getSessionCount() + (h.getSessionCount() == 1 ? " tip" : " tips"));
        tile(g, px + 10 + tw + 4, ty, tw, "LIFETIME", money(h.getLifetimeTotal()), 0xFFFFC857, h.getLifetimeCount() + (h.getLifetimeCount() == 1 ? " tip" : " tips"));
        int lx = px + 10 + 2 * (tw + 4);
        SoundsScreen.card(g, lx, ty, tw, 36, SoundsScreen.CARD);
        g.drawString(font, "SESSION LIMIT", lx + 7, ty + 5, SoundsScreen.FAINT, false);
        well(g, lx + tw - 62, ty + 2, 56);
        int limit = cfg.sessionLimit.get();
        String used = limit > 0 ? money(h.getSessionTotal()) + " of " + money(limit) : "No limit";
        g.drawString(font, font.plainSubstrByWidth(used, tw - 14), lx + 7, ty + 16, SoundsScreen.DIM, false);
        SoundsScreen.card(g, lx + 7, ty + 27, tw - 14, 4, SoundsScreen.LINE);
        if (limit > 0) {
            float f = Math.min(1f, h.getSessionTotal() / (float) limit);
            if (f > 0) SoundsScreen.card(g, lx + 7, ty + 27, Math.max(2, Math.round((tw - 14) * f)), 4, f >= 1f ? 0xFFE06464 : 0xFF3DDC84);
        }

        // the cards
        g.drawString(font, "WHEN TO TIP", px + 10, gridTop - 11, SoundsScreen.FAINT, false);
        List<Kind> ks = kinds();
        for (int i = 0; i < ks.size(); i++) {
            Kind k = ks.get(i);
            boolean on = k.on().get();
            int x = px + 10 + (i % 3) * (cw + 4), y = gridTop + (i / 3) * (42 + 4);
            SoundsScreen.card(g, x, y, cw, 42, on ? SoundsScreen.CARD : 0xFF141A22);
            g.fill(x + 1, y, x + cw - 1, y + 2, 0xFF000000 | (on ? k.color() : 0x3A4553));
            int nx = k.letter() == null ? x + 7 : x + 22;
            String name = font.plainSubstrByWidth(k.name(), x + cw - 34 - nx);
            g.drawString(font, name, nx, y + 8, on ? 0xFF000000 | k.color() : SoundsScreen.FAINT, false);
            well(g, x + 6, y + 21, cw - 12);
            if (cw - 12 > 80) g.drawString(font, "each", x + cw - 10 - font.width("each"), y + 25, SoundsScreen.FAINT, false);
        }

        // recent tips
        int lw = (pw < 440 ? (pw - 20) * 55 / 100 : 252);
        g.fill(px + 10, bottomTop - 3, px + pw - 10, bottomTop - 2, SoundsScreen.LINE);
        g.drawString(font, "RECENT TIPS", px + 10, bottomTop + 2, SoundsScreen.FAINT, false);
        List<AutotipHandler.Tip> log = h.getLog();
        int rows = Math.max(1, (py + ph - 10 - (bottomTop + 12)) / 16);
        if (log.isEmpty()) g.drawString(font, cfg.enabled.get() ? "No tips yet this session" : "Auto Tip is off", px + 10, bottomTop + 16, SoundsScreen.FAINT, false);
        for (int i = 0; i < Math.min(rows, log.size()); i++) {
            AutotipHandler.Tip t = log.get(i);
            int y = bottomTop + 12 + i * 16;
            int x = px + 10;
            SoundsScreen.card(g, x, y, lw, 15, SoundsScreen.CARD);
            int nameW = Math.min(84, lw / 3);
            g.drawString(font, font.plainSubstrByWidth(t.player(), nameW), x + 6, y + 4, i == 0 ? SoundsScreen.TXT : 0xFFC3CCD8, false);
            int c = reasonColor(t.reason());
            SoundsScreen.card(g, x + 6 + nameW + 4, y + 3, 9, 9, 0xFF000000 | c);
            String why = reasonName(t.reason());
            g.drawString(font, why, x + 6 + nameW + 16, y + 4, SoundsScreen.DIM, false);
            String when = ago(t.time());
            g.drawString(font, when, x + lw - 6 - font.width(when), y + 4, SoundsScreen.FAINT, false);
            String amt = money(t.amount());
            g.drawString(font, amt, x + lw - 6 - font.width("00m ago") - 6 - font.width(amt), y + 4, 0xFF3DDC84, false);
        }

        // settings
        int sx = px + 10 + lw + 10, sw = px + pw - 10 - sx;
        g.drawString(font, "SETTINGS", sx, bottomTop + 2, SoundsScreen.FAINT, false);
        g.drawString(font, "Never tip", sx, bottomTop + 34, SoundsScreen.DIM, false);
        well(g, sx, bottomTop + 45, sw);
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float delta) {
        super.render(g, mouseX, mouseY, delta);
        // each chummer card's picture, before its name
        List<Kind> ks = kinds();
        for (int i = 0; i < ks.size(); i++) {
            if (ks.get(i).letter() == null) continue;
            int x = px + 10 + (i % 3) * (cw + 4), y = gridTop + (i / 3) * (42 + 4);
            g.pose().pushMatrix();
            g.pose().translate(x + 6, y + 5);
            g.pose().scale(0.875f, 0.875f);
            chummer(g);
            g.pose().popMatrix();
        }
    }

    /// The chummer's picture (the server's own once you've had one), at 0, 0.
    private static void chummer(GuiGraphics g) {
        try {
            net.minecraft.world.item.ItemStack pic = dannypx.foe.handler.store.ItemPrices.chummerPicture();
            if (!pic.isEmpty()) g.renderItem(pic, 0, 0);
            else if (dannypx.foe.handler.fetch.ChummerHandler.instance().seenModel()) g.renderItem(dannypx.foe.handler.fetch.ChummerHandler.instance().lastIcon(), 0, 0);
            else g.blit(net.minecraft.client.renderer.RenderPipelines.GUI_TEXTURED, dannypx.foe.screens.element.hud.ChummerPanelElement.BUCKET, 0, 0, 0f, 0f, 16, 16, 16, 16);
        } catch (RuntimeException ignored) {}
    }

    private void tile(GuiGraphics g, int x, int y, int w, String label, String value, int color, String sub) {
        SoundsScreen.card(g, x, y, w, 36, SoundsScreen.CARD);
        g.drawString(font, label, x + 7, y + 5, SoundsScreen.FAINT, false);
        g.drawString(font, Component.literal(value).withStyle(ChatFormatting.BOLD), x + 7, y + 19, color, false);
        g.drawString(font, sub, x + w - 7 - font.width(sub), y + 19, SoundsScreen.DIM, false);
    }

    private void well(GuiGraphics g, int x, int y, int w) {
        boolean focus = false;
        for (EditBox b : wells) if (b.isFocused() && b.getY() == y + 4 && b.getX() >= x && b.getX() < x + w) focus = true;
        SoundsScreen.card(g, x, y, w, 16, WELL);
        SoundsScreen.outline(g, x, y, w, 16, focus ? SoundsScreen.ACC : SoundsScreen.LINE);
        boolean money = false;
        for (EditBox b : wells) if (b.getY() == y + 4 && b.getX() == x + 12) money = true;
        if (money) g.drawString(font, "$", x + 5, y + 4, SoundsScreen.FAINT, false);
    }

    private static String reasonName(String reason) {
        String r = reason.toLowerCase(Locale.ROOT);
        if (r.endsWith(" chummer")) {
            String n = r.substring(0, r.length() - " chummer".length()).trim();
            return n.isEmpty() ? "Chummer" : Character.toUpperCase(n.charAt(0)) + n.substring(1);
        }
        return r.isEmpty() ? "" : Character.toUpperCase(r.charAt(0)) + r.substring(1);
    }

    private static int reasonColor(String reason) {
        String r = reason.toLowerCase(Locale.ROOT);
        for (String k : new String[]{"common", "rare", "epic", "legendary", "mythical"}) if (r.startsWith(k)) return rarity(k, 0x8592A3);
        return 0xFFC857;
    }

    @Override
    public boolean mouseClicked(net.minecraft.client.input.MouseButtonEvent event, boolean doubleClick) {
        if (super.mouseClicked(event, doubleClick)) return true;
        if (getFocused() instanceof EditBox box) { box.setFocused(false); setFocused(null); }
        return false;
    }

    @Override
    public void onClose() {
        save();
        if (minecraft != null) minecraft.setScreen(parent);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
