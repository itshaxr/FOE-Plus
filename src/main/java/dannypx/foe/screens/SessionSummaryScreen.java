package dannypx.foe.screens;

import dannypx.foe.handler.logic.SessionSummary;
import dannypx.foe.helper.FoeChat;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;

/**
 * The Session Summary card (O → Stats, its key, or a last session's [Open card] in chat): one session at a glance.
 * Fish (and per hour), pets, shards, money earned (fish sold and rewards) and tipped, quests, your most valuable catch,
 * your fish by rarity and where you fished. "This session" counts on as you play; "Last session" is the one you
 * logged out of. Copy puts it on the clipboard as text; Screenshot saves just the card to your screenshots folder.
 */
public class SessionSummaryScreen extends Screen {
    static final int CW = 300, CH = 258;
    /// The card's own colour: solid, so a screenshot of it has nothing behind.
    private static final int CARD_BG = 0xFF0B0F15;
    private static final String[] SHORT = {"Com", "Rare", "Epic", "Leg", "Myth"};

    private final Screen parent;
    private boolean showLast;
    private int x, y;
    private final List<AbstractWidget> buttons = new ArrayList<>();
    /// Taking a screenshot: the buttons are hidden, and after a couple of frames the card is saved.
    private boolean shooting;
    private int shotFrames;

    public SessionSummaryScreen(Screen parent, boolean last) {
        super(Component.literal("Session Summary"));
        this.parent = parent;
        this.showLast = last && SessionSummary.last() != null;
    }

    /// This session, worked out a few times a second (not every frame).
    private SessionSummary.Snapshot now;
    private long nowAt;

    private SessionSummary.Snapshot snapshot() {
        if (showLast) {
            SessionSummary.Snapshot s = SessionSummary.last();
            if (s != null) return s;
            showLast = false;
        }
        long t = System.currentTimeMillis();
        if (now == null || t - nowAt > 250) {
            now = SessionSummary.current();
            nowAt = t;
        }
        return now;
    }

    @Override
    protected void init() {
        buttons.clear();
        x = (width - CW) / 2;
        y = Math.max(22, (height - CH) / 2 + 8);

        // which session, above the card (so it isn't in the screenshot)
        boolean hasLast = SessionSummary.last() != null;
        int tw1 = SoundsScreen.fit("This session"), tw2 = SoundsScreen.fit("Last session");
        addRenderableWidget(new SoundsScreen.Flat(x, y - 20, tw1, 16, Component.literal("This session"),
                showLast ? SoundsScreen.Look.NORMAL : SoundsScreen.Look.MAIN, b -> { showLast = false; rebuildWidgets(); }));
        SoundsScreen.Flat last = new SoundsScreen.Flat(x + tw1 + 4, y - 20, tw2, 16, Component.literal("Last session"),
                showLast ? SoundsScreen.Look.MAIN : SoundsScreen.Look.NORMAL, b -> { if (SessionSummary.last() != null) { showLast = true; rebuildWidgets(); } });
        last.active = hasLast;
        last.tip(hasLast ? "The session you last logged out of" : "None yet: it's kept when you log out");
        addRenderableWidget(last);

        int closeW = SoundsScreen.fit("Close"), shotW = SoundsScreen.fit("Screenshot"), copyW = SoundsScreen.fit("Copy");
        int by = y + CH - 22, bx = x + CW - 8 - closeW;
        buttons.add(addRenderableWidget(new SoundsScreen.Flat(bx, by, closeW, 16, Component.literal("Close"), false, b -> onClose())));
        bx -= 4 + shotW;
        buttons.add(addRenderableWidget(new SoundsScreen.Flat(bx, by, shotW, 16, Component.literal("Screenshot"), true, b -> startShot(),
                "Save just this card to your screenshots folder")));
        bx -= 4 + copyW;
        buttons.add(addRenderableWidget(new SoundsScreen.Flat(bx, by, copyW, 16, Component.literal("Copy"), false, b -> copy(),
                "Copy the summary as text, to paste anywhere")));
    }

    private void copy() {
        minecraft.keyboardHandler.setClipboard(SessionSummary.plain(snapshot(), showLast));
        FoeChat.info("Session Summary copied", FoeChat.GREEN);
    }

    //region Screenshot
    private void startShot() {
        shooting = true;
        shotFrames = 0;
        for (AbstractWidget b : buttons) b.visible = false;
    }

    @Override
    public void tick() {
        super.tick();
        if (!shooting || shotFrames < 2) return;
        shooting = false;
        int sx = x, sy = y, sw = CW, sh = CH, guiW = width;
        net.minecraft.client.Screenshot.takeScreenshot(minecraft.getMainRenderTarget(), image -> {
            try {
                double scale = image.getWidth() / (double) guiW;
                int ix = (int) Math.round(sx * scale), iy = (int) Math.round(sy * scale);
                int iw = Math.min((int) Math.round(sw * scale), image.getWidth() - ix);
                int ih = Math.min((int) Math.round(sh * scale), image.getHeight() - iy);
                if (ix < 0 || iy < 0 || iw <= 0 || ih <= 0) throw new IllegalStateException("card off screen");
                java.io.File dir = new java.io.File(minecraft.gameDirectory, net.minecraft.client.Screenshot.SCREENSHOT_DIR);
                dir.mkdirs();
                String name = "foe-session-" + new java.text.SimpleDateFormat("yyyy-MM-dd_HH.mm.ss").format(new java.util.Date()) + ".png";
                java.io.File out = new java.io.File(dir, name);
                com.mojang.blaze3d.platform.NativeImage card = new com.mojang.blaze3d.platform.NativeImage(iw, ih, false);
                image.copyRect(card, ix, iy, 0, 0, iw, ih, false, false);
                image.close();
                net.minecraft.util.Util.ioPool().execute(() -> {
                    try {
                        card.writeToFile(out);
                        minecraft.execute(() -> FoeChat.send(FoeChat.line("SCREENSHOT", FoeChat.AQUA)
                                .append(FoeChat.text("Your Session Summary is saved as "))
                                .append(Component.literal(name).withStyle(st -> st.withColor(ChatFormatting.WHITE).withUnderlined(true)
                                        .withClickEvent(new ClickEvent.OpenFile(out.getAbsoluteFile()))
                                        .withHoverEvent(new HoverEvent.ShowText(Component.literal("Open it")))))));
                    } catch (Exception e) {
                        minecraft.execute(() -> FoeChat.info("Couldn't save the screenshot", FoeChat.RED));
                    } finally {
                        card.close();
                    }
                });
            } catch (Exception e) {
                image.close();
                minecraft.execute(() -> FoeChat.info("Couldn't save the screenshot", FoeChat.RED));
            } finally {
                minecraft.execute(() -> { for (AbstractWidget b : buttons) b.visible = true; });
            }
        });
    }
    //endregion

    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float delta) {
        super.renderBackground(g, mouseX, mouseY, delta);
        g.fill(0, 0, width, height, 0x60000000);
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float delta) {
        if (shooting) shotFrames++;
        // the card, then its buttons over it
        drawCard(g, snapshot());
        super.render(g, mouseX, mouseY, delta);
    }

    private void drawCard(GuiGraphics g, SessionSummary.Snapshot s) {
        SoundsScreen.card(g, x, y, CW, CH, CARD_BG);
        SoundsScreen.outline(g, x, y, CW, CH, SoundsScreen.LINE);
        g.fill(x + 10, y + 9, x + 13, y + 25, SoundsScreen.GOLD);
        g.drawString(font, Component.literal(showLast ? "Last Session" : "Session Summary").withStyle(ChatFormatting.BOLD), x + 18, y + 9, SoundsScreen.TXT, false);
        String when = showLast && s.endedAt > 0 ? SessionSummary.date(s.endedAt) : SessionSummary.date(System.currentTimeMillis());
        String sub = s.player + "  ·  " + when + "  ·  " + SessionSummary.duration(s.fishMs) + " fished";
        g.drawString(font, font.plainSubstrByWidth(sub, CW - 28), x + 18, y + 20, SoundsScreen.DIM, false);
        g.fill(x + 8, y + 32, x + CW - 8, y + 33, SoundsScreen.LINE);

        // the eight tiles, four to a row
        int tw = (CW - 16 - 12) / 4;
        double hours = s.fishMs / 3_600_000.0;
        tile(g, 0, tw, "FISH", num(s.fish), SoundsScreen.TXT, Math.round(s.perHour) + "/h");
        tile(g, 1, tw, "VARIANTS", num(s.variants), SoundsScreen.TXT, "");
        tile(g, 2, tw, "PETS", num(s.pets), SoundsScreen.TXT, topPets(s.petRarities));
        tile(g, 3, tw, "SHARDS", num(s.shards), SoundsScreen.TXT, hours > 0.05 ? trim1(s.shards / hours) + "/h" : "");
        tile(g, 4, tw, "CRYPTID", num(s.cryptids), SoundsScreen.TXT, "items");
        tile(g, 5, tw, "EARNED", "+" + SessionSummary.money(s.earned()), SoundsScreen.GREEN, "");
        tile(g, 6, tw, "TIPPED", SessionSummary.money(s.tipped), SoundsScreen.GOLD, s.tips > 0 ? s.tips + (s.tips == 1 ? " tip" : " tips") : "");
        tile(g, 7, tw, "QUESTS", num(s.quests), SoundsScreen.TXT, "");

        // the best catch
        int by = y + 111;
        if (s.bestName != null) {
            int rc = SessionSummary.rarityColor(s.bestRarity);
            SoundsScreen.card(g, x + 8, by, CW - 16, 26, SoundsScreen.CARD2);
            SoundsScreen.outline(g, x + 8, by, CW - 16, 26, SoundsScreen.mix(SoundsScreen.LINE, 0xFF000000 | rc, 0.45f));
            ItemStack pic = s.icon();
            int tx = x + 14;
            if (pic != null && !pic.isEmpty()) {
                g.renderItem(pic, x + 12, by + 5);
                tx = x + 31;
            }
            g.drawString(font, "BEST CATCH", tx, by + 4, SoundsScreen.FAINT, false);
            Component badge = badge(s.bestRarity);
            String worth = s.bestValue > 0 ? SessionSummary.money(s.bestValue) : "";
            int right = x + CW - 14;
            if (!worth.isEmpty()) {
                g.drawString(font, worth, right - font.width(worth), by + 14, SoundsScreen.GOLD, false);
                right -= font.width(worth) + 6;
            }
            if (!badge.getString().isEmpty()) {
                g.drawString(font, badge, right - font.width(badge), by + 13, 0xFFFFFFFF, true);
                right -= font.width(badge) + 6;
            }
            g.drawString(font, font.plainSubstrByWidth(s.bestName, right - tx), tx, by + 14, 0xFF000000 | rc, false);
        } else {
            SoundsScreen.card(g, x + 8, by, CW - 16, 26, SoundsScreen.CARD);
            g.drawString(font, "BEST CATCH", x + 14, by + 4, SoundsScreen.FAINT, false);
            g.drawString(font, "No catches yet", x + 14, by + 14, SoundsScreen.FAINT, false);
        }

        // fish by rarity: a bar, then each rarity's badge and count
        int ry = y + 145;
        g.drawString(font, "BY RARITY", x + 8, ry, SoundsScreen.FAINT, false);
        int bx = x + 8, bl = CW - 16, total = 0;
        for (int n : s.fishRarities) total += n;
        if (total == 0) SoundsScreen.card(g, bx, ry + 11, bl, 5, SoundsScreen.LINE);
        else {
            int at = bx, used = 0, left = 0;
            for (int i = 0; i < 5; i++) if (s.fishRarities[i] > 0) left++;
            for (int i = 0; i < 5; i++) {
                if (s.fishRarities[i] == 0) continue;
                left--;
                int w = left == 0 ? bl - used : Math.max(2, (int) Math.round(bl * (double) s.fishRarities[i] / total));
                w = Math.min(w, bl - used);
                if (w <= 0) continue;
                g.fill(at, ry + 11, at + w - (left == 0 ? 0 : 1), ry + 16, 0xFF000000 | SessionSummary.rarityColor(SessionSummary.RARITIES[i]));
                at += w;
                used += w;
            }
        }
        legend(g, ry + 20, SessionSummary.RARITIES, s.fishRarities);

        // fish by variant: each variant's badge and count
        int vy = y + 181;
        g.drawString(font, "VARIANTS", x + 8, vy, SoundsScreen.FAINT, false);
        legend(g, vy + 11, SessionSummary.VARIANTS, s.variantCounts);

        // where
        int wy = y + 207;
        g.drawString(font, "WHERE", x + 8, wy, SoundsScreen.FAINT, false);
        if (s.places == null || s.places.isEmpty()) g.drawString(font, "Nowhere yet", x + 8, wy + 11, SoundsScreen.FAINT, false);
        else {
            int px = x + 8, room = x + CW - 8;
            for (int i = 0; i < Math.min(3, s.places.size()); i++) {
                SessionSummary.Place p = s.places.get(i);
                Component name = dannypx.foe.helper.FoeLocations.styledName(p.name());
                String time = " " + SessionSummary.duration(p.ms());
                int w = font.width(name) + font.width(time);
                if (px + w > room) break;
                g.drawString(font, name, px, wy + 11, 0xFFFFFFFF, false);
                g.drawString(font, time, px + font.width(name), wy + 11, SoundsScreen.DIM, false);
                px += w + 12;
            }
        }

        g.fill(x + 8, y + CH - 28, x + CW - 8, y + CH - 27, SoundsScreen.LINE);
        g.drawString(font, Component.literal("FOE+").withStyle(ChatFormatting.BOLD), x + 8, y + CH - 18, SoundsScreen.FAINT, false);
    }

    /// The server's badge for each rarity or variant (as the stats panels show them), with its count beside it.
    private void legend(GuiGraphics g, int ly, String[] keys, int[] counts) {
        int lx = x + 8, room = x + CW - 8;
        for (int i = 0; i < keys.length; i++) {
            Component badge = badge(keys[i]);
            String n = num(counts == null || i >= counts.length ? 0 : counts[i]);
            boolean has = !badge.getString().isEmpty();
            int w = (has ? font.width(badge) + 3 : font.width(SessionSummary.rarityName(keys[i])) + 4) + font.width(n);
            if (lx + w > room) break;
            if (has) {
                g.drawString(font, badge, lx, ly, 0xFFFFFFFF, true);
                lx += font.width(badge) + 3;
            } else {
                String word = SessionSummary.rarityName(keys[i]);
                g.drawString(font, word, lx, ly + 1, 0xFF000000 | SessionSummary.rarityColor(keys[i]), false);
                lx += font.width(word) + 4;
            }
            g.drawString(font, n, lx, ly + 1, SoundsScreen.TXT, false);
            lx += font.width(n) + 10;
        }
    }

    /// The server's badge for a rarity or variant ("legendary", "albino"), or empty when there's none.
    private static Component badge(String key) {
        if (key == null || key.isEmpty()) return Component.empty();
        try {
            Component c = dannypx.foe.handler.store.ConstantDataHandler.instance().getConstantFishComponent(key);
            return c == null ? Component.empty() : c;
        } catch (RuntimeException e) {
            return Component.empty();
        }
    }

    private static String num(int n) {
        return String.format(java.util.Locale.ROOT, "%,d", n);
    }

    private void tile(GuiGraphics g, int i, int tw, String label, String value, int color, String sub) {
        int tx = x + 8 + (i % 4) * (tw + 4), ty = y + 39 + (i / 4) * 34;
        SoundsScreen.card(g, tx, ty, tw, 30, SoundsScreen.CARD);
        g.drawString(font, label, tx + 6, ty + 4, SoundsScreen.FAINT, false);
        // its extra (per hour, how many tips) on the label's line, at the right
        if (!sub.isEmpty() && font.width(label) + font.width(sub) + 16 <= tw)
            g.drawString(font, sub, tx + tw - 6 - font.width(sub), ty + 4, SoundsScreen.DIM, false);
        Component v = Component.literal(font.plainSubstrByWidth(value, tw - 12)).withStyle(ChatFormatting.BOLD);
        g.drawString(font, v, tx + 6, ty + 16, color, false);
    }

    /// The best rarity of pet pulled, with how many: "1 Leg".
    private static String topPets(int[] r) {
        if (r == null) return "";
        for (int i = Math.min(r.length, 5) - 1; i >= 0; i--) if (r[i] > 0) return r[i] + " " + SHORT[i];
        return "";
    }

    private static String trim1(double v) {
        return String.format(java.util.Locale.ROOT, "%.1f", v).replaceAll("\\.0$", "");
    }

    @Override
    public void onClose() {
        if (minecraft != null) minecraft.setScreen(parent);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
