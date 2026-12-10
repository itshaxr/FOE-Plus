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
    static final int CW = 440, CH = 330;
    /// The card's own colour: solid, so a screenshot of it has nothing behind.
    private static final int CARD_BG = 0xFF0B0F15;
    private static final String[] SHORT = {"Com", "Rare", "Epic", "Leg", "Myth"};

    private final Screen parent;
    private boolean showLast;
    /// Showing the Events tab (every event you fished in) instead of the summary.
    /// Which tab: 0 the summary, 1 your pets, 2 your events.
    private int view;
    private boolean eventsTab;
    private int petScroll;
    /// The Pets tab's search ("capybara", "90%", "90+", "amazing", "epic", "contest"...), and its box.
    private String petQuery = "";
    private net.minecraft.client.gui.components.EditBox petFind;
    private List<dannypx.foe.handler.logic.SessionStatsHandler.PetPull> filtered, filteredFrom;
    private String filteredFor;
    /// Where the Pets tab's list starts (its "ALL N PETS" line), below the best pet, qualities and rarities.
    private int petListY() { return y + 134; }
    /// The event whose page is open on the Events tab (null: the list).
    private SessionSummary.EventLine openEvent;
    /// Showing everything you've got, kept for good (pets, events and contests), instead of one session.
    private boolean allTime;
    private int contestScroll;
    private SessionSummary.Snapshot allTimeShot;
    private long allTimeAt;
    /// How far the Events list is scrolled (rows).
    private int eventScroll;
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
        if (allTime) {
            long t = System.currentTimeMillis();
            if (allTimeShot == null || t - allTimeAt > 1000L) { allTimeShot = allTimeSnapshot(); allTimeAt = t; }
            return allTimeShot;
        }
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

    /// Everything in the all-time history, as a "session": every pet (with how you got it), every event.
    private static SessionSummary.Snapshot allTimeSnapshot() {
        SessionSummary.Snapshot s = new SessionSummary.Snapshot();
        var mc = net.minecraft.client.Minecraft.getInstance();
        s.player = mc.player != null ? mc.player.getGameProfile().name() : mc.getUser().getName();
        s.petPulls = dannypx.foe.handler.store.History.pets();
        s.events = dannypx.foe.handler.store.History.events();
        s.pets = s.petPulls.size();
        long first = System.currentTimeMillis();
        for (var p : s.petPulls) {
            first = Math.min(first, p.at());
            int i = dannypx.foe.handler.store.PetPrices.rarityIndex(p.rarity());
            if (i >= 0 && i < s.petRarities.length) s.petRarities[i]++;
        }
        for (var e : s.events) if (e.at() > 0) first = Math.min(first, e.at());
        for (var c : dannypx.foe.handler.store.History.contests()) first = Math.min(first, c.at);
        s.startedAt = first;
        return s;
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
                !showLast && !allTime ? SoundsScreen.Look.MAIN : SoundsScreen.Look.NORMAL, b -> { showLast = false; allTime = false; openEvent = null; if (view == 3) view = 0; rebuildWidgets(); }));
        SoundsScreen.Flat last = new SoundsScreen.Flat(x + tw1 + 4, y - 20, tw2, 16, Component.literal("Last session"),
                showLast && !allTime ? SoundsScreen.Look.MAIN : SoundsScreen.Look.NORMAL, b -> { if (SessionSummary.last() != null) { showLast = true; allTime = false; openEvent = null; if (view == 3) view = 0; rebuildWidgets(); } });
        last.active = hasLast;
        last.tip(hasLast ? "The session you last logged out of" : "None yet: it's kept when you log out");
        addRenderableWidget(last);
        int tw3 = SoundsScreen.fit("All time");
        SoundsScreen.Flat all = new SoundsScreen.Flat(x + tw1 + tw2 + 8, y - 20, tw3, 16, Component.literal("All time"),
                allTime ? SoundsScreen.Look.MAIN : SoundsScreen.Look.NORMAL, b -> {
            allTime = true; openEvent = null; allTimeShot = null; if (view == 0) view = 1; rebuildWidgets(); });
        all.tip("Every pet (and how you got it), event and contest, kept for good");
        addRenderableWidget(all);

        // Summary / Pets / Events tabs, on the right above the card
        eventsTab = view == 2;
        String[] names = allTime ? new String[]{"Pets", "Events", "Contests"} : new String[]{"Summary", "Pets", "Events"};
        int[] views = allTime ? new int[]{1, 2, 3} : new int[]{0, 1, 2};
        String[] tips = allTime
                ? new String[]{"Every pet you've got, and how you got it", "Every event you fished in", "Every contest that paid you"}
                : new String[]{null, "Every pet you got this session: the best one, their qualities and rarities",
                "Every Fish Frenzy, mini event and Gold Rush you fished in"};
        int tx = x + CW;
        for (int i = names.length - 1; i >= 0; i--) {
            int w = SoundsScreen.fit(names[i]);
            tx -= w;
            final int which = views[i];
            SoundsScreen.Flat t = new SoundsScreen.Flat(tx, y - 20, w, 16, Component.literal(names[i]),
                    view == which ? SoundsScreen.Look.MAIN : SoundsScreen.Look.NORMAL, b -> { view = which; eventScroll = 0; petScroll = 0; contestScroll = 0; openEvent = null; rebuildWidgets(); });
            if (tips[i] != null) t.tip(tips[i]);
            addRenderableWidget(t);
            tx -= 4;
        }

        // the Pets tab's search, on its list's line
        boolean findFocused = petFind != null && petFind.isFocused();
        petFind = null;
        if (view == 1) {
            int fw = 176, fx = x + CW - 8 - fw, fy = petListY() - 3;
            petFind = new net.minecraft.client.gui.components.EditBox(font, fx + 14, fy + 3, fw - 20, 9, Component.literal("Search pets"));
            petFind.setBordered(false);
            petFind.setMaxLength(48);
            petFind.setHint(Component.literal("capybara, 90+, amazing...").withColor(SoundsScreen.FAINT & 0xFFFFFF));
            petFind.setValue(petQuery);
            petFind.setResponder(v -> {
                petQuery = v; petScroll = 0;
                // the rest of the word you're typing, greyed (Tab or → fills it in)
                var shot = snapshot();
                petFind.setSuggestion(PetSearch.suggestion(v, shot.petPulls));
            });
            petFind.setSuggestion(PetSearch.suggestion(petQuery, snapshot().petPulls));
            addRenderableWidget(petFind);
            if (findFocused) { setFocused(petFind); petFind.setFocused(true); }
        }
        if (view == 2 && openEvent != null) {
            int bw = SoundsScreen.fit("‹ All events");
            addRenderableWidget(new SoundsScreen.Flat(x + 8, y + CH - 22, bw, 16, Component.literal("‹ All events"), false,
                    b -> { openEvent = null; rebuildWidgets(); }));
        }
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
        this.mouseX = mouseX;
        this.mouseY = mouseY;
        if (shooting) shotFrames++;
        // the card, then its buttons over it
        drawCard(g, snapshot());
        super.render(g, mouseX, mouseY, delta);
    }

    private void drawCard(GuiGraphics g, SessionSummary.Snapshot s) {
        SoundsScreen.card(g, x, y, CW, CH, CARD_BG);
        SoundsScreen.outline(g, x, y, CW, CH, SoundsScreen.LINE);
        g.fill(x + 10, y + 9, x + 13, y + 25, SoundsScreen.GOLD);
        g.drawString(font, Component.literal(allTime ? "All Time" : showLast ? "Last Session" : "Session Summary").withStyle(ChatFormatting.BOLD), x + 18, y + 9, SoundsScreen.TXT, false);
        String when = showLast && s.endedAt > 0 ? SessionSummary.date(s.endedAt) : SessionSummary.date(System.currentTimeMillis());
        String sub = allTime
                ? s.player + "  ·  since " + SessionSummary.date(s.startedAt) + "  ·  " + s.pets + " pets · " + s.events.size() + " events · "
                  + dannypx.foe.handler.store.History.contests().size() + " contests"
                : s.player + "  ·  " + when + "  ·  " + SessionSummary.duration(s.fishMs) + " fished";
        g.drawString(font, font.plainSubstrByWidth(sub, CW - 28), x + 18, y + 20, SoundsScreen.DIM, false);
        g.fill(x + 8, y + 32, x + CW - 8, y + 33, SoundsScreen.LINE);

        if (view == 3) drawContests(g);
        else if (view == 2 && openEvent != null) drawEvent(g, openEvent);
        else if (view == 2) drawEvents(g, s);
        else if (view == 1) drawPets(g, s);
        else drawSummary(g, s);

        g.fill(x + 8, y + CH - 28, x + CW - 8, y + CH - 27, SoundsScreen.LINE);
        if (!(view == 2 && openEvent != null))
            g.drawString(font, Component.literal("FOE+").withStyle(ChatFormatting.BOLD), x + 8, y + CH - 18, SoundsScreen.FAINT, false);
    }

    private static final int EVENT_ROW = 26;

    /// How many event rows fit on the card.
    private int eventRows() {
        return (CH - 38 - 46) / EVENT_ROW;   // clear of the hint and the buttons under it
    }

    /// The Events tab: every event you fished in, the latest first, each with its place, how long, and what you got.
    private void drawEvents(GuiGraphics g, SessionSummary.Snapshot s) {
        List<SessionSummary.EventLine> all = s.events == null ? List.of() : s.events;
        int top = y + 38;
        if (all.isEmpty()) {
            g.drawString(font, "No events you fished in yet", x + 8, top + 2, SoundsScreen.FAINT, false);
            g.drawString(font, "Fish in a Fish Frenzy, a mini event or a Gold Rush", x + 8, top + 14, SoundsScreen.FAINT, false);
            g.drawString(font, "and it shows here.", x + 8, top + 24, SoundsScreen.FAINT, false);
            return;
        }
        int rows = eventRows();
        eventScroll = Math.max(0, Math.min(eventScroll, all.size() - rows));
        for (int i = 0; i < rows && eventScroll + i < all.size(); i++) {
            SessionSummary.EventLine e = all.get(all.size() - 1 - eventScroll - i);   // latest first
            int ry = top + i * EVENT_ROW;
            boolean hot = mouseX >= x + 8 && mouseX < x + CW - 8 && mouseY >= ry && mouseY < ry + EVENT_ROW - 3;
            SoundsScreen.card(g, x + 8, ry, CW - 16, EVENT_ROW - 3, hot ? SoundsScreen.mix(SoundsScreen.CARD2, 0xFFFFFFFF, 0.06f) : SoundsScreen.CARD2);
            if (hot) g.drawString(font, "›", x + CW - 14, ry + 13, SoundsScreen.ACC, false);
            int colour = switch (e.what()) {
                case "Fish Frenzy" -> 0xFF55FFFF;
                case "Gold Rush" -> 0xFFFFAA00;
                default -> 0xFFFF77FF;
            };
            g.fill(x + 8, ry, x + 10, ry + EVENT_ROW - 3, colour);
            int lx = x + 14;
            g.drawString(font, e.what(), lx, ry + 3, colour, false);
            lx += font.width(e.what());
            if (e.place() != null && !e.place().isEmpty()) {
                Component pl = Component.literal(" · ").withStyle(ChatFormatting.DARK_GRAY).append(dannypx.foe.helper.FoeLocations.styledName(e.place()));
                g.drawString(font, pl, lx, ry + 3, 0xFFFFFFFF, false);
            }
            String tag = e.on() ? "on now" : e.best() ? "best!" : "";
            String when = (e.at() > 0 ? new java.text.SimpleDateFormat(allTime ? "MMM d, h:mm a" : "h:mm a").format(new java.util.Date(e.at())) : "")
                    + (e.ms() > 0 ? " · " + SessionSummary.duration(e.ms()) : "");
            int rx = x + CW - 13;
            g.drawString(font, when, rx - font.width(when), ry + 3, SoundsScreen.DIM, false);
            if (!tag.isEmpty()) {
                rx -= font.width(when) + 6;
                g.drawString(font, tag, rx - font.width(tag), ry + 3, e.on() ? SoundsScreen.GREEN : SoundsScreen.GOLD, false);
            }
            String counts = e.fish() + " fish" + (e.shards() > 0 ? " · " + e.shards() + " shards" : "")
                    + (e.pets() > 0 ? " · " + e.pets() + " pet" + (e.pets() == 1 ? "" : "s") : "")
                    + (e.variants() > 0 ? " · " + e.variants() + " variant" + (e.variants() == 1 ? "" : "s") : "");
            g.drawString(font, counts, x + 14, ry + 13, SoundsScreen.TXT, false);
        }
        if (all.size() > rows) {
            String more = (eventScroll + 1) + "–" + Math.min(all.size(), eventScroll + rows) + " of " + all.size() + " · scroll · click one for its page";
            g.drawString(font, more, x + CW / 2 - font.width(more) / 2, y + CH - 40, SoundsScreen.FAINT, false);
        }
    }

    private int mouseX, mouseY;

    @Override
    public boolean mouseClicked(net.minecraft.client.input.MouseButtonEvent event, boolean doubleClick) {
        if (super.mouseClicked(event, doubleClick)) return true;
        if (view == 2 && openEvent == null) {
            SessionSummary.Snapshot s = snapshot();
            List<SessionSummary.EventLine> all = s == null || s.events == null ? List.of() : s.events;
            int top = y + 38, rows = eventRows();
            for (int i = 0; i < rows && eventScroll + i < all.size(); i++) {
                int ry = top + i * EVENT_ROW;
                if (event.x() >= x + 8 && event.x() < x + CW - 8 && event.y() >= ry && event.y() < ry + EVENT_ROW - 3) {
                    openEvent = all.get(all.size() - 1 - eventScroll - i);
                    rebuildWidgets();
                    return true;
                }
            }
        }
        return false;
    }

    /// One event's page: what you got in it, in full.
    private void drawEvent(GuiGraphics g, SessionSummary.EventLine e) {
        int colour = switch (e.what()) {
            case "Fish Frenzy" -> 0xFF55FFFF;
            case "Gold Rush" -> 0xFFFFAA00;
            default -> 0xFFFF77FF;
        };
        int top = y + 38;
        g.fill(x + 8, top, x + 10, top + 10, colour);
        Component head = Component.literal(e.what()).withColor(colour & 0xFFFFFF);
        if (e.place() != null && !e.place().isEmpty())
            head = head.copy().append(Component.literal(" · ").withStyle(ChatFormatting.DARK_GRAY)).append(dannypx.foe.helper.FoeLocations.styledName(e.place()));
        g.drawString(font, head, x + 14, top + 1, 0xFFFFFFFF, false);
        String when = (e.on() ? "on now · " : "") + (e.at() > 0 ? new java.text.SimpleDateFormat("h:mm a").format(new java.util.Date(e.at())) : "")
                + (e.ms() > 0 ? " · " + SessionSummary.duration(e.ms()) + " fishing it" : "");
        g.drawString(font, when, x + CW - 8 - font.width(when), top + 1, e.on() ? SoundsScreen.GREEN : SoundsScreen.DIM, false);

        SessionSummary.EventDetail d = e.detail();
        int tw = (CW - 16 - 12) / 4, ty = top + 14;
        String perHour = e.ms() > 60_000L ? Math.round(e.fish() * 3_600_000.0 / e.ms()) + "/h" : "";
        tileAt(g, x + 8, ty, tw, "FISH", String.valueOf(e.fish()), SoundsScreen.TXT, perHour);
        tileAt(g, x + 8 + (tw + 4), ty, tw, "MONEY", d == null ? "—" : SessionSummary.money(d.value()), SoundsScreen.GOLD, "");
        tileAt(g, x + 8 + 2 * (tw + 4), ty, tw, "PETS", String.valueOf(e.pets()), 0xFFFF77FF, "");
        tileAt(g, x + 8 + 3 * (tw + 4), ty, tw, "SHARDS", String.valueOf(e.shards()), 0xFF55FFFF, "");
        int ly = ty + 36;
        if (d == null) {
            g.drawString(font, "This event was before FOE+ kept each event's details.", x + 8, ly, SoundsScreen.FAINT, false);
            return;
        }
        // best fish, best pet
        ly = bestRow(g, ly, "BEST FISH", d.bestFish(), d.bestFishRarity(), null, 0, d.bestFishValue() > 0 ? SessionSummary.money(d.bestFishValue()) : "");
        ly = bestRow(g, ly, "BEST PET", d.bestPet(), d.bestPetRarity(), d.bestPetRating(), d.bestPetRatingColor(),
                d.bestPet() == null ? "" : String.format(java.util.Locale.ROOT, "%.0f%%", petPct(d.bestPetPercent())));
        // fish by rarity
        g.drawString(font, "FISH BY RARITY", x + 8, ly + 2, SoundsScreen.FAINT, false);
        if (d.rarities() != null) legend(g, ly + 13, SessionSummary.RARITIES, d.rarities());
        ly += 28;
        // variants by name, gigantic, cryptid items; pet qualities
        List<Component> extras = new ArrayList<>();
        if (d.variantNames() != null) for (var v : d.variantNames().entrySet())
            extras.add(Component.literal(v.getKey() + " ").withColor(0xE8EEF5).append(Component.literal(String.valueOf(v.getValue())).withColor(0xFFD34F)));
        if (d.gigantic() > 0) extras.add(Component.literal("Gigantic ").withColor(0xE8EEF5).append(Component.literal(String.valueOf(d.gigantic())).withColor(0xFFD34F)));
        if (d.cryptids() > 0) extras.add(Component.literal("Cryptid items ").withColor(0xE8EEF5).append(Component.literal(String.valueOf(d.cryptids())).withColor(0xFFD34F)));
        ly = chips(g, ly, "VARIANTS & MORE", extras, "None");
        List<Component> q = new ArrayList<>();
        if (d.petQualities() != null) for (var v : d.petQualities().entrySet())
            q.add(Component.literal(v.getKey() + " ").withColor(0xE8EEF5).append(Component.literal(String.valueOf(v.getValue())).withColor(0xFFD34F)));
        chips(g, ly, "PET QUALITIES", q, e.pets() > 0 ? "—" : "No pets in it");
    }

    /// The colour for how a pet was got.
    /// FishOnMC's pet qualities, best first, in the server's words and colours.
    static final String[] QUALITY_WORDS = {"ᴘᴇʀꜰᴇᴄᴛ", "ᴀᴍᴀᴢɪɴɢ", "ᴇxᴄᴇʟʟᴇɴᴛ", "ɢʀᴇᴀᴛ", "ɢᴏᴏᴅ", "ᴀᴠᴇʀᴀɢᴇ", "ʙᴇʟᴏᴡ ᴀᴠᴇʀᴀɢᴇ", "ʙᴀᴅ", "sɪᴄᴋʟʏ"};
    static final int[] QUALITY_COLOURS = {0xFFAA00, 0xFF55FF, 0x55FFFF, 0x00AA00, 0x55FF55, 0xFFAA00, 0xFFFF55, 0xFF5555, 0xAA0000};

    /// A quality's place, best first (Perfect 0 ... Sickly 8; one not known last).
    static int qualityRank(String rating) {
        String w = PetSearch.plain(rating);
        int i = PetSearch.QUALITIES.indexOf(w);
        return i < 0 ? 99 : i;
    }

    /// A place's name short enough for the pets table ("Toledo Bend Reservoir" → "Toledo Bend").
    static String shortPlace(String place) {
        if (place == null) return "";
        return place.trim().replace("Toledo Bend Reservoir", "Toledo Bend").replace("Mediterranean Sea", "Mediterranean")
                .replace("Lofoten Islands", "Lofoten");
    }

    private static int sourceColour(String source) {
        return switch (source == null ? "" : source) {
            case "Pulled" -> 0xFF8FD3FF;
            case "Contest" -> 0xFFFFD34F;
            case "Event" -> 0xFFFF77FF;
            case "Quest" -> 0xFF5DD39E;
            case "Daily" -> 0xFFB8E986;
            default -> SoundsScreen.DIM;
        };
    }

    /// The Contests tab (all time): every contest that paid you, the latest first: what and where, when, your place,
    /// and what it paid.
    private void drawContests(GuiGraphics g) {
        List<dannypx.foe.handler.store.History.Contest> all = dannypx.foe.handler.store.History.contests();
        int top = y + 38;
        if (all.isEmpty()) {
            g.drawString(font, "No contests yet", x + 8, top + 2, SoundsScreen.FAINT, false);
            g.drawString(font, "Each contest that pays you is kept here, with your place and its prizes.", x + 8, top + 14, SoundsScreen.FAINT, false);
            return;
        }
        int rows = eventRows();
        contestScroll = Math.max(0, Math.min(contestScroll, all.size() - rows));
        java.text.SimpleDateFormat df = new java.text.SimpleDateFormat("MMM d, h:mm a");
        for (int i = 0; i < rows && contestScroll + i < all.size(); i++) {
            var c = all.get(all.size() - 1 - contestScroll - i);
            int ry = top + i * EVENT_ROW;
            SoundsScreen.card(g, x + 8, ry, CW - 16, EVENT_ROW - 3, SoundsScreen.CARD2);
            g.fill(x + 8, ry, x + 10, ry + EVENT_ROW - 3, 0xFFFFD34F);
            String when = df.format(new java.util.Date(c.at));
            int rx = x + CW - 13;
            g.drawString(font, when, rx - font.width(when), ry + 3, SoundsScreen.DIM, false);
            String what = (c.type == null || c.type.isEmpty() ? "Contest" : c.type) + (c.location == null || c.location.isEmpty() ? "" : " · " + c.location);
            g.drawString(font, font.plainSubstrByWidth(what, rx - font.width(when) - 8 - (x + 14)), x + 14, ry + 3, 0xFFFFD34F, false);
            List<String> got = new ArrayList<>();
            if (c.rank > 0) got.add("#" + c.rank + (c.outOf > 0 ? " of " + c.outOf : ""));
            if (c.money > 0) got.add("+" + SessionSummary.money(c.money));
            if (c.xp > 0) got.add(SessionSummary.money(c.xp).substring(1) + " lxp");
            if (c.shards > 0) got.add(c.shards + " shards");
            if (c.items != null) for (var e : c.items.entrySet()) got.add((e.getValue() > 1 ? e.getValue() + "x " : "") + e.getKey());
            g.drawString(font, font.plainSubstrByWidth(String.join("  ·  ", got), CW - 28), x + 14, ry + 13, SoundsScreen.TXT, false);
        }
        if (all.size() > rows) {
            String more = (contestScroll + 1) + "–" + Math.min(all.size(), contestScroll + rows) + " of " + all.size() + " · scroll";
            g.drawString(font, more, x + CW / 2 - font.width(more) / 2, y + CH - 40, SoundsScreen.FAINT, false);
        }
    }

    /// A pet's rating % (20-100), from pets saved before it was kept as a % too (0-1).
    private static float petPct(float v) {
        return v > 0f && v <= 1f ? v * 100f : v;
    }

    private void tileAt(GuiGraphics g, int tx, int ty, int tw, String label, String value, int color, String sub) {
        SoundsScreen.card(g, tx, ty, tw, 30, SoundsScreen.CARD);
        g.drawString(font, label, tx + 6, ty + 4, SoundsScreen.FAINT, false);
        if (!sub.isEmpty() && font.width(label) + font.width(sub) + 16 <= tw)
            g.drawString(font, sub, tx + tw - 6 - font.width(sub), ty + 4, SoundsScreen.DIM, false);
        g.drawString(font, Component.literal(font.plainSubstrByWidth(value, tw - 12)).withStyle(ChatFormatting.BOLD), tx + 6, ty + 16, color, false);
    }

    /// A "best" row: its label, the name in its rarity's colour, its quality (pets), and its number on the right.
    private int bestRow(GuiGraphics g, int ly, String label, String name, String rarity, String rating, int ratingColor, String right) {
        SoundsScreen.card(g, x + 8, ly, CW - 16, 14, SoundsScreen.CARD2);
        g.drawString(font, label, x + 13, ly + 3, SoundsScreen.FAINT, false);
        int nx = x + 13 + 62, rx = x + CW - 13;
        if (!right.isEmpty()) {
            g.drawString(font, right, rx - font.width(right), ly + 3, SoundsScreen.GOLD, false);
            rx -= font.width(right) + 6;
        }
        if (rating != null && !rating.isEmpty()) {
            g.drawString(font, rating, rx - font.width(rating), ly + 3, 0xFF000000 | ratingColor, false);
            rx -= font.width(rating) + 6;
        }
        if (name == null || name.isEmpty()) g.drawString(font, "—", nx, ly + 3, SoundsScreen.FAINT, false);
        else g.drawString(font, font.plainSubstrByWidth(name, rx - nx), nx, ly + 3, 0xFF000000 | SessionSummary.rarityColor(rarity), false);
        return ly + 17;
    }

    /// A label, then its items in a row (as many as fit), or `none`.
    private int chips(GuiGraphics g, int ly, String label, List<Component> items, String none) {
        g.drawString(font, label, x + 8, ly + 2, SoundsScreen.FAINT, false);
        int cx = x + 8, cy = ly + 13;
        if (items.isEmpty()) g.drawString(font, none, cx, cy, SoundsScreen.FAINT, false);
        for (Component c : items) {
            int w = font.width(c);
            if (cx + w > x + CW - 8) break;
            g.drawString(font, c, cx, cy, 0xFFFFFFFF, false);
            cx += w + 10;
        }
        return ly + 26;
    }

    @Override
    public boolean keyPressed(net.minecraft.client.input.KeyEvent event) {
        // Tab (or → at the end) fills in the greyed rest of the word in the pet search
        if (petFind != null && petFind.isFocused()) {
            int k = event.key();
            boolean atEnd = petFind.getCursorPosition() == petFind.getValue().length();
            if (k == org.lwjgl.glfw.GLFW.GLFW_KEY_TAB || (k == org.lwjgl.glfw.GLFW.GLFW_KEY_RIGHT && atEnd)) {
                String rest = PetSearch.suggestion(petFind.getValue(), snapshot().petPulls);
                if (!rest.isEmpty()) {
                    petFind.setValue(petFind.getValue() + rest + " ");
                    petFind.moveCursorToEnd(false);
                    return true;
                }
                if (k == org.lwjgl.glfw.GLFW.GLFW_KEY_TAB) return true;   // stay in the box
            }
        }
        return super.keyPressed(event);
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double sx, double sy) {
        if (view == 2 && sy != 0) {
            eventScroll += sy < 0 ? 1 : -1;
            return true;
        }
        if (view == 1 && sy != 0) {
            petScroll += sy < 0 ? 1 : -1;
            return true;
        }
        if (view == 3 && sy != 0) {
            contestScroll += sy < 0 ? 1 : -1;
            return true;
        }
        return super.mouseScrolled(mx, my, sx, sy);
    }

    /// The Pets tab: your best pet, how many of each quality and rarity, then every pet, the latest first.
    private void drawPets(GuiGraphics g, SessionSummary.Snapshot s) {
        List<dannypx.foe.handler.logic.SessionStatsHandler.PetPull> every = s.petPulls == null ? List.of() : s.petPulls;
        int top = y + 38;
        // the search box's frame (the box itself is a widget, drawn over it)
        if (petFind != null) {
            int fw = 176, fx = x + CW - 8 - fw, fy = petListY() - 3;
            SoundsScreen.card(g, fx, fy, fw, 15, SoundsScreen.CARD2);
            SoundsScreen.outline(g, fx, fy, fw, 15, petFind.isFocused() ? SoundsScreen.mix(SoundsScreen.LINE, SoundsScreen.GOLD, 0.6f) : SoundsScreen.LINE);
            g.drawString(font, "⌕", fx + 4, fy + 4, SoundsScreen.FAINT, false);
        }
        String q = petQuery == null ? "" : petQuery.trim();
        List<dannypx.foe.handler.logic.SessionStatsHandler.PetPull> all;
        if (q.isEmpty()) all = every;
        else if (filteredFrom == every && q.equals(filteredFor) && filtered != null) all = filtered;
        else {
            all = every.stream().filter(PetSearch.matcher(q)).toList();   // made again only when the search or the pets change
            filtered = all; filteredFrom = every; filteredFor = q;
        }
        if (all.isEmpty() && !every.isEmpty()) {
            g.drawString(font, "No pets match \"" + q + "\"", x + 8, top + 2, SoundsScreen.FAINT, false);
            g.drawString(font, "Try a pet (capybara), a % (90%, 90+, 50-60), a quality (amazing),", x + 8, top + 14, SoundsScreen.FAINT, false);
            g.drawString(font, "a rarity (epic), how you got it (contest, daily) or a place.", x + 8, top + 24, SoundsScreen.FAINT, false);
            return;
        }
        if (all.isEmpty()) {
            g.drawString(font, s.pets > 0 ? s.pets + " pet" + (s.pets == 1 ? "" : "s") + " this session (from before FOE+ kept each one)"
                    : "No pets pulled yet", x + 8, top + 2, SoundsScreen.FAINT, false);
            g.drawString(font, "Each pet you pull shows here, with its quality and %.", x + 8, top + 14, SoundsScreen.FAINT, false);
            return;
        }
        // the best: the highest %
        var best = all.getFirst();
        for (var p : all) if (p.percent() > best.percent()) best = p;
        boolean bestKnown = best.percent() > 0f;
        int rc = SessionSummary.rarityColor(best.rarity());
        SoundsScreen.card(g, x + 8, top, CW - 16, 26, SoundsScreen.CARD2);
        SoundsScreen.outline(g, x + 8, top, CW - 16, 26, SoundsScreen.mix(SoundsScreen.LINE, 0xFF000000 | rc, 0.45f));
        g.drawString(font, q.isEmpty() ? "BEST PET" : "BEST MATCH", x + 14, top + 4, SoundsScreen.FAINT, false);
        String pct = bestKnown ? String.format(java.util.Locale.ROOT, "%.0f%%", petPct(best.percent())) : "?%";
        int right = x + CW - 14;
        g.drawString(font, pct, right - font.width(pct), top + 14, SoundsScreen.GOLD, false);
        right -= font.width(pct) + 6;
        if (!best.rating().isEmpty()) {
            g.drawString(font, best.rating(), right - font.width(best.rating()), top + 14, 0xFF000000 | best.ratingColor(), false);
            right -= font.width(best.rating()) + 6;
        }
        g.drawString(font, font.plainSubstrByWidth(best.name(), right - x - 14), x + 14, top + 14, 0xFF000000 | rc, false);

        // how many of each quality, in the order first seen (the server's own words and colours)
        int qy = top + 32;
        g.drawString(font, "BY QUALITY", x + 8, qy, SoundsScreen.FAINT, false);
        // every quality, best first, with how many (none dimmed), so you can see you have no Perfect yet
        int[] qCount = new int[QUALITY_WORDS.length];
        for (var p : all) {
            int r = qualityRank(p.rating());
            if (r >= 0 && r < qCount.length) qCount[r]++;
        }
        java.util.List<java.util.Map.Entry<String, int[]>> qs = new java.util.ArrayList<>();
        for (int i = 0; i < QUALITY_WORDS.length; i++)
            qs.add(java.util.Map.entry(QUALITY_WORDS[i], new int[]{qCount[i], qCount[i] > 0 ? QUALITY_COLOURS[i] : 0x5A5F6B}));
        // on up to two lines, so every quality shows
        int lx = x + 8, qline = qy + 11;
        for (var e : qs) {
            String label = e.getKey(), count = " " + e.getValue()[0];
            int w = font.width(label) + font.width(count);
            if (lx + w > x + CW - 8) {
                if (qline > qy + 11) break;
                lx = x + 8; qline += 10;
            }
            g.drawString(font, label, lx, qline, 0xFF000000 | e.getValue()[1], false);
            g.drawString(font, count, lx + font.width(label), qline, e.getValue()[0] > 0 ? SoundsScreen.TXT : SoundsScreen.FAINT, false);
            lx += w + 12;
        }
        int ry = qy + 36;
        g.drawString(font, "BY RARITY", x + 8, ry, SoundsScreen.FAINT, false);
        int[] rarities = s.petRarities;
        if (!q.isEmpty() || rarities == null) {
            rarities = new int[SessionSummary.RARITIES.length];
            for (var p : all) {
                int i = dannypx.foe.handler.store.PetPrices.rarityIndex(p.rarity());
                if (i >= 0 && i < rarities.length) rarities[i]++;
            }
        }
        legend(g, ry + 11, SessionSummary.RARITIES, rarities);

        // every pet, the latest first
        int ly = ry + 28;
        g.drawString(font, (q.isEmpty() ? "ALL " : "") + all.size() + " PET" + (all.size() == 1 ? "" : "S") + (q.isEmpty() ? "" : " MATCH"), x + 8, ly, SoundsScreen.FAINT, false);
        // a table: every column lined up, under its heading
        final int ROW = 11, GAP = 8;
        java.text.SimpleDateFormat hm = new java.text.SimpleDateFormat(allTime ? "MMM d  h:mma" : "h:mma", java.util.Locale.ENGLISH);
        int left = x + 8, tRight = x + CW - 8;
        int srcW = font.width("Contest"), qualW = font.width("ʙᴇʟᴏᴡ ᴀᴠᴇʀᴀɢᴇ"), pctW = font.width("100%");
        int whenW = font.width(allTime ? "Dec 30  12:00pm" : "12:00pm"), placeW = font.width("Toledo Bend") + 2;
        int placeX = tRight - placeW, whenX = placeX - GAP - whenW, pctR = whenX - GAP, qualX = pctR - pctW - GAP - qualW,
                srcX = qualX - GAP - srcW, nameW = srcX - GAP - left;
        int hy = ly + 16;
        g.drawString(font, "PET", left, hy, SoundsScreen.FAINT, false);
        g.drawString(font, "FROM", srcX, hy, SoundsScreen.FAINT, false);
        g.drawString(font, "QUALITY", qualX, hy, SoundsScreen.FAINT, false);
        g.drawString(font, "%", pctR - font.width("%"), hy, SoundsScreen.FAINT, false);
        g.drawString(font, "WHEN", whenX, hy, SoundsScreen.FAINT, false);
        g.drawString(font, "WHERE", placeX, hy, SoundsScreen.FAINT, false);
        g.fill(left, hy + 10, tRight, hy + 11, SoundsScreen.LINE);
        int top0 = hy + 13;
        int rows = Math.max(1, (y + CH - 44 - top0) / ROW);
        petScroll = Math.max(0, Math.min(petScroll, all.size() - rows));
        for (int i = 0; i < rows && petScroll + i < all.size(); i++) {
            var p = all.get(all.size() - 1 - petScroll - i);
            int ry2 = top0 + i * ROW, ty = ry2 + 2;
            if (i % 2 == 1) g.fill(left - 2, ry2, tRight + 2, ry2 + ROW, 0x14FFFFFF);
            // the pet, in its rarity's colour ("Pet" left off: the column says it)
            String nm = p.name() == null ? "" : p.name().replaceFirst("\\s+Pet$", "");
            if (font.width(nm) > nameW) nm = font.plainSubstrByWidth(nm, nameW - font.width("…")) + "…";
            g.drawString(font, nm, left, ty, 0xFF000000 | SessionSummary.rarityColor(p.rarity()), false);
            if (p.source() != null && !p.source().isEmpty())
                g.drawString(font, p.source(), srcX, ty, sourceColour(p.source()), false);
            if (!p.rating().isEmpty()) g.drawString(font, p.rating(), qualX, ty, 0xFF000000 | p.ratingColor(), false);
            else g.drawString(font, "—", qualX, ty, SoundsScreen.FAINT, false);
            String pc = p.percent() > 0f ? String.format(java.util.Locale.ROOT, "%.0f%%", petPct(p.percent())) : "?";
            g.drawString(font, pc, pctR - font.width(pc), ty, p.percent() > 0f ? SoundsScreen.TXT : SoundsScreen.FAINT, false);
            g.drawString(font, hm.format(new java.util.Date(p.at())).replace("AM", "am").replace("PM", "pm"), whenX, ty, SoundsScreen.DIM, false);
            String place = shortPlace(p.place());
            if (!place.isEmpty()) {
                if (font.width(place) > placeW) place = font.plainSubstrByWidth(place, placeW - font.width("…")) + "…";
                g.drawString(font, dannypx.foe.helper.FoeLocations.styledName(place), placeX, ty, 0xFFFFFFFF, false);
            } else g.drawString(font, "—", placeX, ty, SoundsScreen.FAINT, false);
        }
        if (all.size() > rows) {
            String more = (petScroll + 1) + "–" + Math.min(all.size(), petScroll + rows) + " of " + all.size() + " · scroll";
            g.drawString(font, more, x + CW / 2 - font.width(more) / 2, y + CH - 40, SoundsScreen.FAINT, false);
        }
    }

    private void drawSummary(GuiGraphics g, SessionSummary.Snapshot s) {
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

        // contests that paid you: how many, your best place, and what they paid
        int cy = y + 233;
        g.drawString(font, "CONTESTS", x + 8, cy, SoundsScreen.FAINT, false);
        if (s.contests <= 0) g.drawString(font, "None placed yet", x + 8, cy + 11, SoundsScreen.FAINT, false);
        else {
            List<Component> parts = new ArrayList<>();
            parts.add(Component.literal(s.contests + " placed").withColor(0xE8EEF5));
            if (s.contestBestRank > 0) parts.add(Component.literal("best #" + s.contestBestRank).withColor(0xFFD34F));
            if (s.contestMoney > 0) parts.add(Component.literal("+" + SessionSummary.money(s.contestMoney)).withColor(0x5DD39E));
            if (s.contestXp > 0) parts.add(Component.literal(SessionSummary.money(s.contestXp).substring(1) + " lxp").withColor(0x55FFFF));
            if (s.contestShards > 0) parts.add(Component.literal(s.contestShards + " shards").withColor(0x55FFFF));
            if (s.contestItems != null) for (var e : s.contestItems.entrySet())
                parts.add(Component.literal((e.getValue() > 1 ? e.getValue() + "x " : "") + e.getKey()).withColor(e.getKey().endsWith("Pet") ? 0xFF77FF : 0xE8EEF5));
            int lx = x + 8, ly = cy + 11;
            for (Component c : parts) {
                int w = font.width(c);
                if (lx + w > x + CW - 8) { lx = x + 8; ly += 10; if (ly > cy + 21) break; }
                g.drawString(font, c, lx, ly, 0xFFFFFFFF, false);
                lx += w + 8;
            }
        }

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
