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
    static final int CW = 524, CH = 362;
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
    private int petListY() { return y + 187; }
    /// The event whose page is open on the Events tab (null: the list).
    private SessionSummary.EventLine openEvent;
    /// The contest whose page is open on the Contests tab (null: the list).
    private dannypx.foe.handler.store.History.Contest openContest;
    /// Showing everything you've got, kept for good (pets, events and contests), instead of one session.
    private boolean allTime;
    /// The last 24 hours: everything on All time from the last day, and the Summary from the rolling 24-hour count.
    private boolean day;
    private SessionSummary.Snapshot dayShot;
    private long dayAt;

    /// All time or the last 24 hours: dates on the rows, the history's pets, events and contests.
    private boolean history() {
        return allTime || day;
    }

    /// The contests shown: all of them, or the last 24 hours'.
    private static List<dannypx.foe.handler.store.History.Contest> contestsShown(boolean day) {
        List<dannypx.foe.handler.store.History.Contest> all = dannypx.foe.handler.store.History.contests();
        if (!day) return all;
        long cut = System.currentTimeMillis() - 24L * 3_600_000L;
        List<dannypx.foe.handler.store.History.Contest> out = new ArrayList<>();
        for (var c : all) if (c.at >= cut) out.add(c);
        return out;
    }

    /// The last 24 hours, as a card: its fishing from the rolling count, its pets, events and contests from the history.
    private static SessionSummary.Snapshot daySnapshot() {
        SessionSummary.Snapshot s = new SessionSummary.Snapshot();
        var mc = net.minecraft.client.Minecraft.getInstance();
        s.player = mc.player != null ? mc.player.getGameProfile().name() : mc.getUser().getName();
        long now = System.currentTimeMillis(), cut = now - 24L * 3_600_000L;
        dannypx.foe.helper.Safe.run("last 24h", () -> dannypx.foe.handler.logic.Last24h.fill(s));
        for (var p : dannypx.foe.handler.store.History.pets()) {
            if (p.at() < cut) continue;
            s.petPulls.add(p);
            int i = dannypx.foe.handler.store.PetPrices.rarityIndex(p.rarity());
            if (i >= 0 && i < s.petRarities.length) s.petRarities[i]++;
        }
        s.pets = s.petPulls.size();
        s.events = new ArrayList<>();
        for (var e : dannypx.foe.handler.store.History.events()) if (e.at() >= cut) s.events.add(e);
        SessionSummary.EventLine weekend = dannypx.foe.helper.Safe.get("mini weekend now", dannypx.foe.handler.logic.MiniWeekend::current, null);
        if (weekend != null) s.events.add(weekend);
        SessionSummary.EventLine christmas = dannypx.foe.helper.Safe.get("christmas event now", dannypx.foe.handler.logic.ChristmasEvent::current, null);
        if (christmas != null) s.events.add(christmas);
        s.startedAt = Math.max(cut, dannypx.foe.handler.logic.Last24h.since());
        s.endedAt = now;
        return s;
    }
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

    /// Opens on All time's Events tab, at this event's own page (the mini event weekend's [Open card]).
    public SessionSummaryScreen onEventPage(SessionSummary.EventLine e) {
        allTime = true;
        view = 2;
        openEvent = e;
        return this;
    }

    /// Opens on the Events tab.
    public SessionSummaryScreen onEvents() {
        view = 2;
        return this;
    }

    public SessionSummaryScreen(Screen parent, boolean last) {
        super(Component.literal("Session Summary"));
        this.parent = parent;
        this.showLast = last && SessionSummary.last() != null;
    }

    /// This session, worked out a few times a second (not every frame).
    private SessionSummary.Snapshot now;
    private long nowAt;

    private SessionSummary.Snapshot snapshot() {
        if (day) {
            long t = System.currentTimeMillis();
            if (dayShot == null || t - dayAt > 1000L) { dayShot = daySnapshot(); dayAt = t; }
            return dayShot;
        }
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
        // the mini event weekend, while it's on: at the top (the list shows the last one first)
        SessionSummary.EventLine weekend = dannypx.foe.helper.Safe.get("mini weekend now", dannypx.foe.handler.logic.MiniWeekend::current, null);
        SessionSummary.EventLine christmas = dannypx.foe.helper.Safe.get("christmas event now", dannypx.foe.handler.logic.ChristmasEvent::current, null);
        if (weekend != null || christmas != null) {
            s.events = new ArrayList<>(s.events);
            if (weekend != null) s.events.add(weekend);
            // the Christmas event on top (the list shows the last one first)
            if (christmas != null) s.events.add(christmas);
        }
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
        // a small window or a big GUI scale: the whole card (and its buttons) is drawn smaller so none of it is cut off
        scale = Math.min(1f, Math.min((width - 8f) / CW, (height - 6f) / (CH + 24f)));
        int vw = Math.round(width / scale), vh = Math.round(height / scale);
        x = (vw - CW) / 2;
        y = Math.max(22, (vh - CH) / 2 + 8);

        // which session, above the card (so it isn't in the screenshot)
        boolean hasLast = SessionSummary.last() != null;
        int tw1 = SoundsScreen.fit("This session"), tw2 = SoundsScreen.fit("Last session");
        addRenderableWidget(new SoundsScreen.Flat(x, y - 20, tw1, 16, Component.literal("This session"),
                !showLast && !allTime && !day ? SoundsScreen.Look.MAIN : SoundsScreen.Look.NORMAL, b -> { showLast = false; allTime = false; day = false; openEvent = null; openContest = null; if (view == 3) view = 0; rebuildWidgets(); }));
        SoundsScreen.Flat last = new SoundsScreen.Flat(x + tw1 + 4, y - 20, tw2, 16, Component.literal("Last session"),
                showLast && !allTime && !day ? SoundsScreen.Look.MAIN : SoundsScreen.Look.NORMAL, b -> { if (SessionSummary.last() != null) { showLast = true; allTime = false; day = false; openEvent = null; openContest = null; if (view == 3) view = 0; rebuildWidgets(); } });
        last.active = hasLast;
        last.tip(hasLast ? "The session you last logged out of" : "None yet: it's kept when you log out");
        addRenderableWidget(last);
        int tw3 = SoundsScreen.fit("All time");
        SoundsScreen.Flat all = new SoundsScreen.Flat(x + tw1 + tw2 + 8, y - 20, tw3, 16, Component.literal("All time"),
                allTime ? SoundsScreen.Look.MAIN : SoundsScreen.Look.NORMAL, b -> {
            allTime = true; day = false; openEvent = null; openContest = null; allTimeShot = null; if (view == 0) view = 1; rebuildWidgets(); });
        all.tip("Every pet (and how you got it), event and contest, kept for good");
        addRenderableWidget(all);
        int tw4 = SoundsScreen.fit("Last 24h");
        SoundsScreen.Flat dayBtn = new SoundsScreen.Flat(x + tw1 + tw2 + tw3 + 12, y - 20, tw4, 16, Component.literal("Last 24h"),
                day ? SoundsScreen.Look.MAIN : SoundsScreen.Look.NORMAL, b -> {
            day = true; allTime = false; showLast = false; openEvent = null; openContest = null; dayShot = null; rebuildWidgets(); });
        dayBtn.tip("Everything from the last 24 hours: your fishing, pets, events and contests (it moves along as time does)");
        addRenderableWidget(dayBtn);

        // Summary / Pets / Events tabs, on the right above the card
        eventsTab = view == 2;
        String[] names = day ? new String[]{"Summary", "Pets", "Events", "Contests"}
                : allTime ? new String[]{"Pets", "Events", "Contests"} : new String[]{"Summary", "Pets", "Events"};
        int[] views = day ? new int[]{0, 1, 2, 3} : allTime ? new int[]{1, 2, 3} : new int[]{0, 1, 2};
        String[] tips = day
                ? new String[]{null, "Every pet you got in the last 24 hours", "Every event you fished in in the last 24 hours", "Every contest that paid you in the last 24 hours"}
                : allTime
                ? new String[]{"Every pet you've got, and how you got it", "Every event you fished in", "Every contest that paid you"}
                : new String[]{null, "Every pet you got this session: the best one, their qualities and rarities",
                "Every Fish Frenzy, mini event and Gold Rush you fished in"};
        int tx = x + CW;
        for (int i = names.length - 1; i >= 0; i--) {
            int w = SoundsScreen.fit(names[i]);
            tx -= w;
            final int which = views[i];
            SoundsScreen.Flat t = new SoundsScreen.Flat(tx, y - 20, w, 16, Component.literal(names[i]),
                    view == which ? SoundsScreen.Look.MAIN : SoundsScreen.Look.NORMAL, b -> { view = which; eventScroll = 0; petScroll = 0; contestScroll = 0; openEvent = null; openContest = null; rebuildWidgets(); });
            if (tips[i] != null) t.tip(tips[i]);
            addRenderableWidget(t);
            tx -= 4;
        }

        // the Pets tab's search, on its list's line
        boolean findFocused = petFind != null && petFind.isFocused();
        petFind = null;
        dannypx.foe.helper.Safe.run("pet name colours", dannypx.foe.handler.store.PetNameColours::learnFromInventory);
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
        if (view == 3 && openContest != null) {
            int bw = SoundsScreen.fit("‹ All contests");
            addRenderableWidget(new SoundsScreen.Flat(x + 8, y + CH - 22, bw, 16, Component.literal("‹ All contests"), false,
                    b -> { openContest = null; rebuildWidgets(); }));
        }
        if (view == 2 && openEvent != null) {
            int bw = SoundsScreen.fit("‹ All events");
            addRenderableWidget(new SoundsScreen.Flat(x + 8, y + CH - 22, bw, 16, Component.literal("‹ All events"), false,
                    b -> { openEvent = null; openContest = null; rebuildWidgets(); }));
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
        int sx = Math.round(x * scale), sy = Math.round(y * scale), sw = Math.round(CW * scale), sh = Math.round(CH * scale), guiW = width;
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
        boolean small = scale < 1f;
        if (small) {
            mouseX = (int) Math.floor(mouseX / scale);
            mouseY = (int) Math.floor(mouseY / scale);
            g.pose().pushMatrix();
            g.pose().scale(scale, scale);
        }
        this.mouseX = mouseX;
        this.mouseY = mouseY;
        if (shooting) shotFrames++;
        // the card, then its buttons over it
        drawCard(g, snapshot());
        super.render(g, mouseX, mouseY, delta);
        if (small) {
            g.renderDeferredElements();   // the tooltips too, so they sit by the cursor
            g.pose().popMatrix();
        }
    }

    /// How much smaller the card is drawn (1 when it fits).
    private float scale = 1f;

    private net.minecraft.client.input.MouseButtonEvent scaled(net.minecraft.client.input.MouseButtonEvent e) {
        return scale < 1f ? new net.minecraft.client.input.MouseButtonEvent(e.x() / scale, e.y() / scale, e.buttonInfo()) : e;
    }

    @Override
    public boolean mouseReleased(net.minecraft.client.input.MouseButtonEvent event) {
        return super.mouseReleased(scaled(event));
    }

    @Override
    public boolean mouseDragged(net.minecraft.client.input.MouseButtonEvent event, double dx, double dy) {
        return super.mouseDragged(scaled(event), dx / scale, dy / scale);
    }

    @Override
    public void mouseMoved(double mx, double my) {
        super.mouseMoved(mx / scale, my / scale);
    }

    private void drawCard(GuiGraphics g, SessionSummary.Snapshot s) {
        SoundsScreen.card(g, x, y, CW, CH, CARD_BG);
        SoundsScreen.outline(g, x, y, CW, CH, SoundsScreen.LINE);
        g.fill(x + 10, y + 9, x + 13, y + 25, SoundsScreen.GOLD);
        g.drawString(font, Component.literal(day ? "Last 24 Hours" : allTime ? "All Time" : showLast ? "Last Session" : "Session Summary").withStyle(ChatFormatting.BOLD), x + 18, y + 9, SoundsScreen.TXT, false);
        String when = showLast && s.endedAt > 0 ? SessionSummary.date(s.endedAt) : SessionSummary.date(System.currentTimeMillis());
        long cut = System.currentTimeMillis() - 24L * 3_600_000L;
        java.text.SimpleDateFormat dayFmt = new java.text.SimpleDateFormat("EEE h:mm a", java.util.Locale.ENGLISH);
        String sub = day
                ? s.player + "  ·  " + (s.startedAt > cut + 60_000L ? "counting since " + dayFmt.format(new java.util.Date(s.startedAt))
                        : "since " + dayFmt.format(new java.util.Date(cut)))
                  + "  ·  " + SessionSummary.duration(s.fishMs) + " fished  ·  " + s.pets + " pets · " + s.events.size() + " events · " + contestsShown(true).size() + " contests"
                : allTime
                ? s.player + "  ·  since " + SessionSummary.date(s.startedAt) + "  ·  " + s.pets + " pets · " + s.events.size() + " events · "
                  + dannypx.foe.handler.store.History.contests().size() + " contests"
                : s.player + "  ·  " + when + "  ·  " + SessionSummary.duration(s.fishMs) + " fished";
        g.drawString(font, font.plainSubstrByWidth(sub, CW - 28), x + 18, y + 20, SoundsScreen.DIM, false);
        g.fill(x + 8, y + 32, x + CW - 8, y + 33, SoundsScreen.LINE);

        if (view == 3 && openContest != null) drawContest(g, openContest);
        else if (view == 3) drawContests(g);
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
                case "Christmas Event" -> 0xFFFF5555;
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
            String when = (e.at() > 0 ? new java.text.SimpleDateFormat(history() ? "MMM d, h:mm a" : "h:mm a").format(new java.util.Date(e.at())) : "")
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
        event = scaled(event);
        if (super.mouseClicked(event, doubleClick)) return true;
        if (view == 3 && openContest == null) {
            List<dannypx.foe.handler.store.History.Contest> all = contestsShown(day);
            int top = y + 38, rows = eventRows();
            for (int i = 0; i < rows && contestScroll + i < all.size(); i++) {
                int ry = top + i * EVENT_ROW;
                if (event.x() >= x + 8 && event.x() < x + CW - 8 && event.y() >= ry && event.y() < ry + EVENT_ROW - 3) {
                    openContest = all.get(all.size() - 1 - contestScroll - i);
                    rebuildWidgets();
                    return true;
                }
            }
        }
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
            case "Christmas Event" -> 0xFFFF5555;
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
        boolean christmas = "Christmas Event".equals(e.what());
        int tiles = christmas ? 6 : 4;
        int tw = (CW - 16 - 4 * (tiles - 1)) / tiles, ty = top + 14;
        String perHour = e.ms() > 60_000L ? Math.round(e.fish() * 3_600_000.0 / e.ms()) + "/h" : "";
        tileAt(g, x + 8, ty, tw, "FISH", String.valueOf(e.fish()), SoundsScreen.TXT, perHour);
        tileAt(g, x + 8 + (tw + 4), ty, tw, "MONEY", d == null ? "—" : SessionSummary.money(d.value()), SoundsScreen.GOLD, "");
        tileAt(g, x + 8 + 2 * (tw + 4), ty, tw, "PETS", String.valueOf(e.pets()), 0xFFFF77FF, "");
        tileAt(g, x + 8 + 3 * (tw + 4), ty, tw, "SHARDS", String.valueOf(e.shards()), 0xFF55FFFF, "");
        if (christmas && d != null) {
            // your Candy Canes: in all, and the different ones (of the server's)
            tileAt(g, x + 8 + 4 * (tw + 4), ty, tw, "CANDY CANES", String.valueOf(d.candyTotal()), 0xFFFF5555, "");
            tileAt(g, x + 8 + 5 * (tw + 4), ty, tw, "UNIQUE", d.candyUnique() + (d.candyUniqueOf() > 0 ? "/" + d.candyUniqueOf() : ""), 0xFFFF5555, "");
        }
        int ly = ty + 36;
        if (d == null) {
            g.drawString(font, "This event was before FOE+ kept each event's details.", x + 8, ly, SoundsScreen.FAINT, false);
            return;
        }
        // best fish, best pet
        ItemStack fishPic = d.bestFishIcon() == null ? null : dannypx.foe.helper.Safe.get("event fish icon", () -> dannypx.foe.helper.ItemIcons.decode(d.bestFishIcon()), null);
        ly = bestRow(g, ly, "BEST FISH", d.bestFish(), d.bestFishRarity(), null, 0, d.bestFishValue() > 0 ? SessionSummary.money(d.bestFishValue()) : "", null,
                fishPic, d.bestFishColor());
        // the last variant (or Gigantic) caught in it: its picture, name, variant badge, and when
        if (SessionSummary.LastVariant.shown(d.lastVariant()) == null) ly = bestRow(g, ly, "LAST VARIANT", null, null, null, 0, "", null, null, 0);
        else {
            var lv = d.lastVariant();
            ItemStack vPic = lv.icon() == null ? null : dannypx.foe.helper.Safe.get("variant icon", () -> dannypx.foe.helper.ItemIcons.decode(lv.icon()), null);
            String vWhen = new java.text.SimpleDateFormat(e.on() ? "EEE h:mm a" : "h:mm a", java.util.Locale.ENGLISH).format(new java.util.Date(lv.at()));
            Component vb = "gigantic".equals(lv.kind()) ? dannypx.foe.handler.logic.EventStats.sizeBadge("gigantic")
                    : dannypx.foe.handler.logic.EventStats.variantBadge(lv.kind());
            ly = bestRow(g, ly, "LAST VARIANT", lv.fish(), lv.rarity(), null, 0, vWhen, null, vPic, lv.color(), null, vb);
        }
        // the mini event weekend: its best pulled, event and quest pet, each in its own row
        boolean weekend = d.bestPulled() != null || d.bestEventPet() != null || d.bestQuestPet() != null || d.questShards() > 0 || d.missionShards() > 0;
        if (christmas) {
            // the last Candy Cane caught (no event pet in the Christmas event)
            var lc = d.lastCandy();
            if (lc == null) ly = bestRow(g, ly, "LAST CANDY", null, null, null, 0, "", null, null, 0);
            else {
                ItemStack cPic = lc.icon() == null ? null : dannypx.foe.helper.Safe.get("candy icon", () -> dannypx.foe.helper.ItemIcons.decode(lc.icon()), null);
                String cWhen = new java.text.SimpleDateFormat("EEE h:mm a", java.util.Locale.ENGLISH).format(new java.util.Date(lc.at()));
                ly = bestRow(g, ly, "LAST CANDY", lc.fish(), lc.rarity(), null, 0, cWhen, null, cPic, lc.color(), null,
                        dannypx.foe.handler.logic.EventStats.variantBadge("candycane"));
            }
            ly = petRow(g, ly, "BEST PULLED", d.bestPulled());
            ly = petRow(g, ly, "QUEST PET", d.bestQuestPet());
        } else if (weekend) {
            ly = petRow(g, ly, "BEST PULLED", d.bestPulled());
            ly = petRow(g, ly, "EVENT PET", d.bestEventPet());
            ly = petRow(g, ly, "QUEST PET", d.bestQuestPet());
        } else
        ly = bestRow(g, ly, "BEST PET", d.bestPet(), d.bestPetRarity(), d.bestPetRating(), d.bestPetRatingColor(),
                d.bestPet() == null ? "" : String.format(java.util.Locale.ROOT, "%.0f%%", petPct(d.bestPetPercent())), d.bestPet() == null ? null : d.bestPetSource(),
                d.bestPet() == null ? null : dannypx.foe.handler.store.PetNameColours.head(d.bestPet()),
                d.bestPet() == null ? 0 : dannypx.foe.handler.store.PetNameColours.get(d.bestPet(), null));
        // fish by rarity
        g.drawString(font, "FISH BY RARITY", x + 8, ly + 2, SoundsScreen.FAINT, false);
        int[] rar = d.rarities() != null ? d.rarities() : new int[SessionSummary.RARITIES.length];
        int[] rarColours = new int[SessionSummary.RARITIES.length];
        for (int i = 0; i < rarColours.length; i++) rarColours[i] = SessionSummary.rarityColor(SessionSummary.RARITIES[i]);
        splitBar(g, ly + 13, rar, rarColours);
        legend(g, ly + 22, SessionSummary.RARITIES, rar);
        ly += 37;
        // variants: every one's badge with how many (Gigantic first), over a bar of them; cryptid items beside
        String[] vKeys = christmas ? new String[]{"gigantic", "albino", "melanistic", "trophy", "fabled", "candycane"}
                : new String[]{"gigantic", "albino", "melanistic", "trophy", "fabled"};
        int[] vCount = new int[vKeys.length];
        vCount[0] = d.gigantic();
        if (d.variantNames() != null) for (var v : d.variantNames().entrySet())
            for (int k = 1; k < vKeys.length; k++) if (vKeys[k].equalsIgnoreCase(v.getKey().replace(" ", ""))) vCount[k] += v.getValue();
        int[] vColours = christmas ? new int[]{0xAF3333, VARIANT_COLOURS[0], VARIANT_COLOURS[1], VARIANT_COLOURS[2], VARIANT_COLOURS[3], CANDY_STRIPES}
                : new int[]{0xAF3333, VARIANT_COLOURS[0], VARIANT_COLOURS[1], VARIANT_COLOURS[2], VARIANT_COLOURS[3]};
        // the mini event's: the four variants only (Gigantic is a size)
        int vFrom = "Mini Event".equals(e.what()) ? 1 : 0;
        if (vFrom > 0) {
            vCount = java.util.Arrays.copyOfRange(vCount, 1, vCount.length);
            vColours = java.util.Arrays.copyOfRange(vColours, 1, vColours.length);
        }
        g.drawString(font, "VARIANTS", x + 8, ly + 2, SoundsScreen.FAINT, false);
        if (d.cryptids() > 0) {
            String ci = "Cryptid items " + d.cryptids();
            g.drawString(font, ci, x + CW - 8 - font.width(ci), ly + 2, 0xFFFFD34F, false);
        }
        splitBar(g, ly + 13, vCount, vColours);
        int vx = x + 8;
        for (int k = vFrom; k < vKeys.length; k++) {
            Component b = k == 0 ? dannypx.foe.handler.logic.EventStats.sizeBadge("gigantic") : dannypx.foe.handler.logic.EventStats.variantBadge(vKeys[k]);
            g.drawString(font, b, vx, ly + 22, 0xFFFFFFFF, true);
            vx += font.width(b) + 3;
            String n = num(vCount[k - vFrom]);
            g.drawString(font, n, vx, ly + 23, SoundsScreen.TXT, false);
            vx += font.width(n) + 10;
        }
        ly += 37;
        // pet qualities: every one, as on the Pets tab
        g.drawString(font, "PET QUALITIES", x + 8, ly + 2, SoundsScreen.FAINT, false);
        int[] qc = new int[QUALITY_WORDS.length];
        if (d.petQualities() != null) for (var v : d.petQualities().entrySet()) {
            int r = qualityRank(v.getKey());
            if (r >= 0 && r < qc.length) qc[r] += v.getValue();
        }
        qualityGrid(g, ly + 14, qc);
    }

    /// The colour for how a pet was got.
    /// FishOnMC's pet qualities, best first, in the server's words and colours.
    static final String[] QUALITY_WORDS = {"ᴘᴇʀꜰᴇᴄᴛ", "ᴀᴍᴀᴢɪɴɢ", "ᴇxᴄᴇʟʟᴇɴᴛ", "ɢʀᴇᴀᴛ", "ɢᴏᴏᴅ", "ᴀᴠᴇʀᴀɢᴇ", "ʙᴇʟᴏᴡ ᴀᴠᴇʀᴀɢᴇ", "ʙᴀᴅ", "sɪᴄᴋʟʏ"};
    static final int[] QUALITY_COLOURS = {0xAA00AA, 0xFF55FF, 0x55FFFF, 0x00AA00, 0x55FF55, 0xFFAA00, 0xFFFF55, 0xFF5555, 0x733F3A};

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
        List<dannypx.foe.handler.store.History.Contest> all = contestsShown(day);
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
            boolean hot = mouseX >= x + 8 && mouseX < x + CW - 8 && mouseY >= ry && mouseY < ry + EVENT_ROW - 3;
            SoundsScreen.card(g, x + 8, ry, CW - 16, EVENT_ROW - 3, hot ? SoundsScreen.mix(SoundsScreen.CARD2, 0xFFFFFFFF, 0.06f) : SoundsScreen.CARD2);
            if (hot) g.drawString(font, "›", x + CW - 14, ry + 13, SoundsScreen.ACC, false);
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
            String line = String.join("  ·  ", got);
            if (font.width(line) > CW - 34) line = font.plainSubstrByWidth(line, CW - 34 - font.width("…")) + "…";   // the rest on its page
            g.drawString(font, line, x + 14, ry + 13, SoundsScreen.TXT, false);
        }
        if (all.size() > rows) {
            String more = (contestScroll + 1) + "–" + Math.min(all.size(), contestScroll + rows) + " of " + all.size() + " · scroll";
            g.drawString(font, more, x + CW / 2 - font.width(more) / 2, y + CH - 40, SoundsScreen.FAINT, false);
        }
    }

    /// One contest's page: what it was, where, when, your place, and every reward.
    private void drawContest(GuiGraphics g, dannypx.foe.handler.store.History.Contest c) {
        int top = y + 38;
        String type = c.type == null || c.type.isEmpty() ? "Contest" : c.type;
        g.fill(x + 8, top, x + 10, top + 10, 0xFFFFD34F);
        Component head = Component.literal(type).withColor(0xFFD34F);
        if (c.location != null && !c.location.isEmpty())
            head = Component.empty().append(head).append(Component.literal("  ·  ").withStyle(ChatFormatting.DARK_GRAY))
                    .append(dannypx.foe.helper.FoeLocations.styledName(c.location));
        g.drawString(font, head, x + 14, top + 1, 0xFFFFFFFF, false);
        String when = new java.text.SimpleDateFormat("EEE, MMM d · h:mm a", java.util.Locale.ENGLISH).format(new java.util.Date(c.at));
        g.drawString(font, when, x + CW - 8 - font.width(when), top + 1, SoundsScreen.DIM, false);
        // your place and the prizes, as tiles
        int tw = (CW - 16 - 12) / 4, ty = top + 16;
        String place = c.rank > 0 ? "#" + c.rank : "—";
        int placeColour = c.rank == 1 ? 0xFFFFD34F : c.rank == 2 ? 0xFFD8D8E0 : c.rank == 3 ? 0xFFD9915A : SoundsScreen.TXT;
        tileAt(g, x + 8, ty, tw, "PLACE", place, placeColour, c.outOf > 0 ? "of " + c.outOf : "");
        tileAt(g, x + 8 + (tw + 4), ty, tw, "MONEY", c.money > 0 ? "+" + SessionSummary.money(c.money) : "—", SoundsScreen.GREEN, "");
        tileAt(g, x + 8 + 2 * (tw + 4), ty, tw, "LEVEL XP", c.xp > 0 ? SessionSummary.money(c.xp).substring(1) : "—", 0xFF55FF55, "");
        tileAt(g, x + 8 + 3 * (tw + 4), ty, tw, "SHARDS", c.shards > 0 ? String.valueOf(c.shards) : "—", 0xFF55FFFF, "");
        // every other reward, one to a line
        int ly = ty + 38;
        g.drawString(font, "REWARDS", x + 8, ly, SoundsScreen.FAINT, false);
        ly += 12;
        if (c.items == null || c.items.isEmpty()) {
            g.drawString(font, "No items, just the prizes above", x + 8, ly, SoundsScreen.FAINT, false);
            return;
        }
        // every reward as a chip, two to a row, each with its picture: a pet you won shows its head, name, quality and %
        // (and clover/scale), the rest their count and name
        List<dannypx.foe.handler.logic.SessionStatsHandler.PetPull> pets = dannypx.foe.handler.store.History.pets();
        java.util.Set<dannypx.foe.handler.logic.SessionStatsHandler.PetPull> used = new java.util.HashSet<>();
        List<Object[]> chips = new ArrayList<>();   // {name, count, PetPull or null}
        for (var e : c.items.entrySet()) {
            if (!e.getKey().endsWith(" Pet")) continue;
            for (int k = 0; k < Math.max(1, e.getValue()); k++) {
                dannypx.foe.handler.logic.SessionStatsHandler.PetPull won = null;
                long bestGap = 15L * 60_000L;
                for (var p : pets) {
                    if (used.contains(p) || !e.getKey().equals(p.name()) || !"Contest".equals(p.source())) continue;
                    long gap = Math.abs(p.at() - c.at);
                    if (gap < bestGap) { bestGap = gap; won = p; }
                }
                if (won != null) used.add(won);
                chips.add(new Object[]{e.getKey(), 1, won});
            }
        }
        for (var e : c.items.entrySet()) if (!e.getKey().endsWith(" Pet")) chips.add(new Object[]{e.getKey(), e.getValue(), null});
        int colW = (CW - 16 - 6) / 2;
        for (int i = 0; i < chips.size(); i++) {
            int cx = x + 8 + (i % 2) * (colW + 6), cy = ly + (i / 2) * 18;
            if (cy + 16 > y + CH - 28) break;
            SoundsScreen.card(g, cx, cy, colW, 16, SoundsScreen.CARD2);
            String name = (String) chips.get(i)[0];
            int count = (int) chips.get(i)[1];
            var won = (dannypx.foe.handler.logic.SessionStatsHandler.PetPull) chips.get(i)[2];
            boolean pet = name.endsWith(" Pet");
            int nx = cx + 4;
            // its picture
            if (pet) drawHead(g, name, nx, cy + 3, 10);
            else {
                ItemStack pic = dannypx.foe.handler.store.RewardIcons.picture(name);
                if (pic != null) {
                    g.pose().pushMatrix();
                    g.pose().translate(nx - 1, cy + 1);
                    g.pose().scale(14 / 16f, 14 / 16f);
                    g.renderItem(pic, 0, 0);
                    g.pose().popMatrix();
                }
            }
            nx += 15;
            int rx = cx + colW - 5;
            if (pet && won != null) {
                String pc = won.percent() > 0f ? String.format(java.util.Locale.ROOT, "%.0f%%", petPct(won.percent())) : "?%";
                g.drawString(font, pc, rx - font.width(pc), cy + 4, SoundsScreen.GOLD, false);
                rx -= font.width(pc) + 5;
                if (!won.rating().isEmpty()) {
                    g.drawString(font, won.rating(), rx - font.width(won.rating()), cy + 4, 0xFF000000 | won.ratingColor(), false);
                    rx -= font.width(won.rating()) + 5;
                }
            }
            if (count > 1) {
                String n = count + "×";
                g.drawString(font, n, nx, cy + 4, SoundsScreen.GOLD, false);
                nx += font.width(n) + 4;
            }
            int colour = pet ? 0xFF000000 | (won != null ? won.shownColor()
                    : (dannypx.foe.handler.store.PetNameColours.get(name, null) != 0 ? dannypx.foe.handler.store.PetNameColours.get(name, null) & 0xFFFFFF : 0xFFFFFF))
                    : SoundsScreen.TXT;
            int iw = won != null ? maxIconsWidth(won) : 0;
            String shown = font.width(name) + iw > rx - nx ? font.plainSubstrByWidth(name, rx - nx - iw - font.width("…")) + "…" : name;
            g.drawString(font, shown, nx, cy + 4, colour, false);
            if (won != null) drawMaxIcons(g, won, nx + font.width(shown) + 2, cy + 4);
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
    /// `how`: how a pet was got (Quest, Event, Contest, Daily), shown as a small tag; null or "Pulled" for none.
    /// `icon`: its picture (the fish, the pet's head), null for none; `nameColour`: its name's own colour (0: its
    /// rarity's). Its rarity badge sits on the right, before its quality and number.
    private int bestRow(GuiGraphics g, int ly, String label, String name, String rarity, String rating, int ratingColor, String right, String how,
                        ItemStack icon, int nameColour) {
        return bestRow(g, ly, label, name, rarity, rating, ratingColor, right, how, icon, nameColour, null, null);
    }

    /// A pet's row: its head, name in its colour, badge, quality, % and clover/scale.
    private int petRow(GuiGraphics g, int ly, String label, dannypx.foe.handler.logic.SessionStatsHandler.PetPull p) {
        if (p == null) return bestRow(g, ly, label, null, null, null, 0, "", null, null, 0, null, null);
        return bestRow(g, ly, label, p.name(), p.rarity(), p.rating(), p.ratingColor(),
                p.percent() > 0f ? String.format(java.util.Locale.ROOT, "%.0f%%", petPct(p.percent())) : "?%", null,
                dannypx.foe.handler.store.PetNameColours.head(p.name()), p.shownColor(), p, null);
    }

    private int bestRow(GuiGraphics g, int ly, String label, String name, String rarity, String rating, int ratingColor, String right, String how,
                        ItemStack icon, int nameColour, dannypx.foe.handler.logic.SessionStatsHandler.PetPull pet, Component extraBadge) {
        SoundsScreen.card(g, x + 8, ly, CW - 16, 18, SoundsScreen.CARD2);
        g.drawString(font, label, x + 13, ly + 5, SoundsScreen.FAINT, false);
        // the names start past the widest label ("BEST PULLED"), so a picture never runs into one
        int nx = x + 13 + Math.max(font.width("LAST VARIANT"), Math.max(font.width("BEST PULLED"), font.width(label))) + 8, rx = x + CW - 13;
        if (!right.isEmpty()) {
            g.drawString(font, right, rx - font.width(right), ly + 5, SoundsScreen.GOLD, false);
            rx -= font.width(right) + 6;
        }
        if (rating != null && !rating.isEmpty()) {
            g.drawString(font, rating, rx - font.width(rating), ly + 5, 0xFF000000 | ratingColor, false);
            rx -= font.width(rating) + 6;
        }
        if (name != null && !name.isEmpty()) {
            Component rb = badge(rarity);
            if (!rb.getString().isEmpty()) {
                g.drawString(font, rb, rx - font.width(rb), ly + 4, 0xFFFFFFFF, true);
                rx -= font.width(rb) + 6;
            }
            if (extraBadge != null) {          // a variant's badge, left of its rarity's
                g.drawString(font, extraBadge, rx - font.width(extraBadge), ly + 4, 0xFFFFFFFF, true);
                rx -= font.width(extraBadge) + 6;
            }
        }
        if (icon != null && !icon.isEmpty() && name != null && !name.isEmpty()) {
            g.pose().pushMatrix();
            g.pose().translate(nx, ly + 2);
            g.pose().scale(14 / 16f, 14 / 16f);
            g.renderItem(icon, 0, 0);
            g.pose().popMatrix();
            nx += 17;
        }
        if (how != null && !how.isEmpty() && !how.equals("Pulled")) {
            String tag = how.toUpperCase(java.util.Locale.ROOT) + " PET";
            int tc = sourceColour(how);
            int tw = font.width(tag);
            SoundsScreen.outline(g, rx - tw - 4, ly + 3, tw + 4, 11, tc);
            g.drawString(font, tag, rx - tw - 2, ly + 5, tc, false);
            rx -= tw + 10;
        }
        int nc = nameColour != 0 ? nameColour & 0xFFFFFF : SessionSummary.rarityColor(rarity);
        if (name == null || name.isEmpty()) g.drawString(font, "—", nx, ly + 5, SoundsScreen.FAINT, false);
        else {
            String shown = font.plainSubstrByWidth(name, rx - nx - (pet == null ? 0 : maxIconsWidth(pet)));
            g.drawString(font, shown, nx, ly + 5, 0xFF000000 | nc, false);
            if (pet != null) drawMaxIcons(g, pet, nx + font.width(shown) + 2, ly + 5);
        }
        return ly + 21;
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
        return super.mouseScrolled(mx / scale, my / scale, sx, sy);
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
        // the best you pulled: the highest % (the others have their own boxes below)
        dannypx.foe.handler.logic.SessionStatsHandler.PetPull best = null;
        for (var p : all) if ("Pulled".equals(p.source()) && (best == null || p.percent() > best.percent())) best = p;
        if (best == null) {
            SoundsScreen.card(g, x + 8, top, CW - 16, 26, SoundsScreen.CARD2);
            SoundsScreen.outline(g, x + 8, top, CW - 16, 26, SoundsScreen.LINE);
            g.drawString(font, q.isEmpty() ? "BEST PET PULLED" : "BEST PULLED MATCH", x + 14, top + 4, SoundsScreen.FAINT, false);
            g.drawString(font, "—", x + 14, top + 14, SoundsScreen.FAINT, false);
        } else {
        boolean bestKnown = best.percent() > 0f;
        int rc = SessionSummary.rarityColor(best.rarity());
        SoundsScreen.card(g, x + 8, top, CW - 16, 26, SoundsScreen.CARD2);
        SoundsScreen.outline(g, x + 8, top, CW - 16, 26, SoundsScreen.mix(SoundsScreen.LINE, 0xFF000000 | rc, 0.45f));
        g.drawString(font, q.isEmpty() ? "BEST PET PULLED" : "BEST PULLED MATCH", x + 14, top + 4, SoundsScreen.FAINT, false);
        String pct = bestKnown ? String.format(java.util.Locale.ROOT, "%.0f%%", petPct(best.percent())) : "?%";
        int right = x + CW - 14;
        g.drawString(font, pct, right - font.width(pct), top + 14, SoundsScreen.GOLD, false);
        right -= font.width(pct) + 6;
        if (!best.rating().isEmpty()) {
            g.drawString(font, best.rating(), right - font.width(best.rating()), top + 14, 0xFF000000 | best.ratingColor(), false);
            right -= font.width(best.rating()) + 6;
        }
        Component bb = badge(best.rarity());
        if (!bb.getString().isEmpty()) {
            g.drawString(font, bb, right - font.width(bb), top + 13, 0xFFFFFFFF, true);
            right -= font.width(bb) + 6;
        }
        String bn = font.plainSubstrByWidth(best.name(), right - x - 26 - maxIconsWidth(best));
        drawHead(g, best.name(), x + 13, top + 13, 10);
        g.drawString(font, bn, x + 26, top + 14, 0xFF000000 | best.shownColor(), false);
        drawMaxIcons(g, best, x + 26 + font.width(bn) + 2, top + 14);
        }

        // the best of each way you get one: contest, quest, daily, event (two by two)
        String[] ways = {"Contest", "Quest", "Daily", "Event"};
        int gw = (CW - 16 - 4) / 2;
        for (int i = 0; i < ways.length; i++) {
            dannypx.foe.handler.logic.SessionStatsHandler.PetPull b = null;
            for (var p : all) if (ways[i].equals(p.source()) && (b == null || p.percent() > b.percent())) b = p;
            petBox(g, x + 8 + (i % 2) * (gw + 4), top + 29 + (i / 2) * 24, gw, "BEST " + ways[i].toUpperCase(java.util.Locale.ROOT) + " PET", sourceColour(ways[i]), b);
        }

        // how many of each quality, in the order first seen (the server's own words and colours)
        int qy = top + 79;
        g.drawString(font, "BY QUALITY", x + 8, qy, SoundsScreen.FAINT, false);
        // every quality, best first, with how many (none dimmed), so you can see you have no Perfect yet
        int[] qCount = new int[QUALITY_WORDS.length];
        for (var p : all) {
            int r = qualityRank(p.rating());
            if (r >= 0 && r < qCount.length) qCount[r]++;
        }
        java.util.List<java.util.Map.Entry<String, int[]>> qs = new java.util.ArrayList<>();
        for (int i = 0; i < QUALITY_WORDS.length; i++)
            qs.add(java.util.Map.entry(QUALITY_WORDS[i], new int[]{qCount[i], QUALITY_COLOURS[i]}));
        // on up to two lines, so every quality shows
        qualityGrid(g, qy + 12, qCount);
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
        splitBar(g, ry + 11, rarities, RARITY_COLOURS());
        legend(g, ry + 20, SessionSummary.RARITIES, rarities);

        // every pet, the latest first
        int ly = ry + 34;
        g.drawString(font, (q.isEmpty() ? "ALL " : "") + all.size() + " PET" + (all.size() == 1 ? "" : "S") + (q.isEmpty() ? "" : " MATCH"), x + 8, ly, SoundsScreen.FAINT, false);
        // a table: every column lined up, under its heading
        final int ROW = 11, GAP = 6;
        java.text.SimpleDateFormat hm = new java.text.SimpleDateFormat(history() ? "MMM d h:mma" : "h:mma", java.util.Locale.ENGLISH);
        int left = x + 8, tRight = x + CW - 8;
        int srcW = font.width("Contest"), qualW = Math.max(font.width("ᴇxᴄᴇʟʟᴇɴᴛ"), font.width("ʙᴇʟᴏᴡ ᴀᴠɢ.")), pctW = font.width("100%");
        int whenW = font.width(history() ? "Dec 30 12:00pm" : "12:00pm"), placeW = font.width("Toledo Bend") + 2;
        int rarW = font.width("RARITY");
        for (String k : SessionSummary.RARITIES) rarW = Math.max(rarW, font.width(badge(k)));
        int placeX = tRight - placeW, whenX = placeX - GAP - whenW, pctR = whenX - GAP, qualX = pctR - pctW - GAP - qualW,
                srcX = qualX - GAP - srcW, rarX = srcX - GAP - rarW, nameW = rarX - GAP - left;
        int hy = ly + 16;
        g.drawString(font, "PET", left, hy, SoundsScreen.FAINT, false);
        g.drawString(font, "RARITY", rarX, hy, SoundsScreen.FAINT, false);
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
            // the pet, in its own colour ("Pet" left off: the column says it), then its rarity's badge
            String nm = p.name() == null ? "" : p.name().replaceFirst("\\s+Pet$", "");
            if (font.width(nm) > nameW) nm = font.plainSubstrByWidth(nm, nameW - font.width("…")) + "…";
            int iconW = maxIconsWidth(p) + 11;
            if (font.width(nm) + iconW > nameW) nm = font.plainSubstrByWidth(nm, nameW - iconW - font.width("…")) + "…";
            drawHead(g, p.name(), left, ry2 + 1, 9);
            g.drawString(font, nm, left + 11, ty, 0xFF000000 | p.shownColor(), false);
            drawMaxIcons(g, p, left + 11 + font.width(nm) + 2, ty);
            Component rb = badge(p.rarity());
            if (!rb.getString().isEmpty()) g.drawString(font, rb, rarX, ty - 1, 0xFFFFFFFF, true);
            else if (p.rarity() != null && !p.rarity().isEmpty())
                g.drawString(font, SessionSummary.rarityName(p.rarity()), rarX, ty, 0xFF000000 | SessionSummary.rarityColor(p.rarity()), false);
            if (p.source() != null && !p.source().isEmpty())
                g.drawString(font, p.source(), srcX, ty, sourceColour(p.source()), false);
            // "ʙᴇʟᴏᴡ ᴀᴠɢ." in the table, so the pet's name has room
            if (!p.rating().isEmpty()) g.drawString(font, p.rating().replace("ʙᴇʟᴏᴡ ᴀᴠᴇʀᴀɢᴇ", "ʙᴇʟᴏᴡ ᴀᴠɢ."), qualX, ty, 0xFF000000 | p.ratingColor(), false);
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

    private static final net.minecraft.resources.Identifier MAX_LUCK_ICON = net.minecraft.resources.Identifier.fromNamespaceAndPath(dannypx.foe.FishOnMCExtras.MOD_ID, "icons/max_luck");
    private static final net.minecraft.resources.Identifier MAX_SCALE_ICON = net.minecraft.resources.Identifier.fromNamespaceAndPath(dannypx.foe.FishOnMCExtras.MOD_ID, "icons/max_scale");

    /// The room the clover (Max Luck) and scale (Max Scale) after a pet's name take (a Perfect gets both).
    private static int maxIconsWidth(dannypx.foe.handler.logic.SessionStatsHandler.PetPull p) {
        int n = (p.luckMaxed() ? 1 : 0) + (p.scaleMaxed() ? 1 : 0);
        return n == 0 ? 0 : 2 + n * 8;
    }

    /// A pet kind's head, `size` pixels (as seen on your pets; nothing until FOE+ has seen one of that kind).
    private static void drawHead(GuiGraphics g, String petName, int hx, int hy, int size) {
        ItemStack head = dannypx.foe.handler.store.PetNameColours.head(petName);
        if (head == null) return;
        g.pose().pushMatrix();
        g.pose().translate(hx, hy);
        g.pose().scale(size / 16f, size / 16f);
        g.renderItem(head, 0, 0);
        g.pose().popMatrix();
    }

    private static void drawMaxIcons(GuiGraphics g, dannypx.foe.handler.logic.SessionStatsHandler.PetPull p, int ix, int ty) {
        if (p.luckMaxed()) {
            g.blitSprite(net.minecraft.client.renderer.RenderPipelines.GUI_TEXTURED, MAX_LUCK_ICON, ix, ty, 7, 7);
            ix += 8;
        }
        if (p.scaleMaxed()) g.blitSprite(net.minecraft.client.renderer.RenderPipelines.GUI_TEXTURED, MAX_SCALE_ICON, ix, ty, 7, 7);
    }

    /// One "BEST QUEST PET" box: its label, then the pet (its colour), rarity badge, quality and %, or "—".
    private void petBox(GuiGraphics g, int bx, int by, int bw, String label, int labelColour,
                        dannypx.foe.handler.logic.SessionStatsHandler.PetPull p) {
        int line = p == null ? SoundsScreen.LINE : SoundsScreen.mix(SoundsScreen.LINE, 0xFF000000 | SessionSummary.rarityColor(p.rarity()), 0.45f);
        SoundsScreen.card(g, bx, by, bw, 21, SoundsScreen.CARD2);
        SoundsScreen.outline(g, bx, by, bw, 21, line);
        g.drawString(font, label, bx + 5, by + 2, SoundsScreen.mix(SoundsScreen.FAINT, labelColour, 0.5f), false);
        int ty = by + 11;
        if (p == null) {
            g.drawString(font, "—", bx + 5, ty, SoundsScreen.FAINT, false);
            return;
        }
        int right = bx + bw - 5;
        String pct = p.percent() > 0f ? String.format(java.util.Locale.ROOT, "%.0f%%", petPct(p.percent())) : "?%";
        g.drawString(font, pct, right - font.width(pct), ty, SoundsScreen.GOLD, false);
        right -= font.width(pct) + 5;
        Component rb = badge(p.rarity());
        if (!rb.getString().isEmpty()) {
            g.drawString(font, rb, right - font.width(rb), ty - 1, 0xFFFFFFFF, true);
            right -= font.width(rb) + 5;
        }
        String nm = p.name() == null ? "" : p.name().replaceFirst("\\s+Pet$", "");
        // its quality when there's room for it and the name
        if (!p.rating().isEmpty() && right - font.width(p.rating()) - 5 - (bx + 5) >= Math.min(font.width(nm), 50)) {
            g.drawString(font, p.rating(), right - font.width(p.rating()), ty, 0xFF000000 | p.ratingColor(), false);
            right -= font.width(p.rating()) + 5;
        }
        int iw = maxIconsWidth(p);
        if (font.width(nm) + iw + 10 > right - bx - 5) nm = font.plainSubstrByWidth(nm, right - bx - 5 - iw - 10 - font.width("…")) + "…";
        drawHead(g, p.name(), bx + 4, ty - 1, 9);
        g.drawString(font, nm, bx + 15, ty, 0xFF000000 | p.shownColor(), false);
        drawMaxIcons(g, p, bx + 15 + font.width(nm) + 2, ty);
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
            // its variant and size as the server's badges (left of the rarity), the words off the name
            String shown = s.bestName;
            java.util.List<Component> extra = new java.util.ArrayList<>();
            for (boolean again = true; again; ) {
                again = false;
                String lower = shown.toLowerCase(java.util.Locale.ROOT);
                for (String v : new String[]{"gigantic", "albino", "melanistic", "trophy", "fabled"}) {
                    if (!lower.startsWith(v + " ")) continue;
                    extra.add(v.equals("gigantic") ? dannypx.foe.handler.logic.EventStats.sizeBadge(v) : dannypx.foe.handler.logic.EventStats.variantBadge(v));
                    shown = shown.substring(v.length() + 1).trim();
                    again = true;
                    break;
                }
            }
            for (int i = extra.size() - 1; i >= 0; i--) {
                Component vb = extra.get(i);
                g.drawString(font, vb, right - font.width(vb), by + 13, 0xFFFFFFFF, true);
                right -= font.width(vb) + 4;
            }
            if (!extra.isEmpty()) right -= 2;
            g.drawString(font, font.plainSubstrByWidth(shown, right - tx), tx, by + 14, 0xFF000000 | rc, false);
        } else {
            SoundsScreen.card(g, x + 8, by, CW - 16, 26, SoundsScreen.CARD);
            g.drawString(font, "BEST CATCH", x + 14, by + 4, SoundsScreen.FAINT, false);
            g.drawString(font, "No catches yet", x + 14, by + 14, SoundsScreen.FAINT, false);
        }

        // the last true variant caught: its picture, name, badge and when
        SessionSummary.LastVariant lv = SessionSummary.LastVariant.shown(s.lastVariant);
        if (lv == null) bestRow(g, y + 141, "LAST VARIANT", null, null, null, 0, "", null, null, 0);
        else {
            ItemStack vPic = lv.icon() == null ? null : dannypx.foe.helper.Safe.get("variant icon", () -> dannypx.foe.helper.ItemIcons.decode(lv.icon()), null);
            boolean today = !day && !showLast;
            String vWhen = new java.text.SimpleDateFormat(today ? "h:mm a" : "EEE h:mm a", java.util.Locale.ENGLISH).format(new java.util.Date(lv.at()));
            bestRow(g, y + 141, "LAST VARIANT", lv.fish(), lv.rarity(), null, 0, vWhen, null, vPic, lv.color(), null,
                    dannypx.foe.handler.logic.EventStats.variantBadge(lv.kind()));
        }

        // fish by rarity: a bar, then each rarity's badge and count
        int ry = y + 167;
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
        int vy = y + 203;
        g.drawString(font, "VARIANTS", x + 8, vy, SoundsScreen.FAINT, false);
        splitBar(g, vy + 11, s.variantCounts, VARIANT_COLOURS);
        legend(g, vy + 20, SessionSummary.VARIANTS, s.variantCounts);

        // contests that paid you: how many, your best place, and what they paid
        int cy = y + 263;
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
        int wy = y + 237;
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

    /// Every quality, best first, five to a row: its name in its colour on the left of its cell, its count lined up on
    /// the right, a faint dotted line between (the same however many: none is never dimmed). Two rows tall (22).
    private void qualityGrid(GuiGraphics g, int top, int[] qCount) {
        int cols = 5, cellGap = 10, cellW = (CW - 16 - (cols - 1) * cellGap) / cols;
        for (int i = 0; i < QUALITY_WORDS.length; i++) {
            String label = QUALITY_WORDS[i].replace("ʙᴇʟᴏᴡ ᴀᴠᴇʀᴀɢᴇ", "ʙᴇʟᴏᴡ ᴀᴠɢ."), count = String.valueOf(i < qCount.length ? qCount[i] : 0);
            int colour = 0xFF000000 | QUALITY_COLOURS[i];
            int cx = x + 8 + (i % cols) * (cellW + cellGap), cy = top + (i / cols) * 11;
            g.drawString(font, label, cx, cy, colour, false);
            int nx = cx + cellW - font.width(count);
            g.drawString(font, count, nx, cy, SoundsScreen.TXT, false);
            for (int dx = cx + font.width(label) + 3; dx < nx - 3; dx += 3) g.fill(dx, cy + 6, dx + 1, cy + 7, SoundsScreen.LINE);
        }
    }

    /// Each rarity's colour (common ... mythical), for the bars.
    private static int[] RARITY_COLOURS() {
        int[] c = new int[SessionSummary.RARITIES.length];
        for (int i = 0; i < c.length; i++) c[i] = SessionSummary.rarityColor(SessionSummary.RARITIES[i]);
        return c;
    }

    /// Albino, Melanistic, Trophy, Fabled: their badges' colours, for the bars.
    static final int[] VARIANT_COLOURS = {0xF2F2F2, 0x3A3A3A, 0xE8B23A, 0xC77DFF};

    /// A bar split by how many of each (left to right, in order), each part in its colour; empty when there are none.
    /// A bar part's colour that's drawn as a candy cane: red and white slanted stripes.
    static final int CANDY_STRIPES = 0x01E8202A;

    /// Red and white stripes, slanted like a candy cane's, filling x0..x1 by y0..y1.
    static void candyStripes(GuiGraphics g, int x0, int y0, int x1, int y1) {
        final int band = 3;
        for (int y = y0; y < y1; y++) {
            int shift = y - y0;
            for (int x = x0; x < x1; ) {
                int phase = Math.floorMod(x - x0 + shift, band * 2);
                int run = Math.min(x1 - x, band - phase % band);
                g.fill(x, y, x + run, y + 1, phase < band ? 0xFFD4202A : 0xFFF4F0EC);
                x += run;
            }
        }
    }

    private void splitBar(GuiGraphics g, int by, int[] counts, int[] colours) {
        int bx = x + 8, bl = CW - 16, total = 0;
        for (int n : counts) total += n;
        if (total == 0) { SoundsScreen.card(g, bx, by, bl, 5, SoundsScreen.LINE); return; }
        int at = bx, used = 0, left = 0;
        for (int n : counts) if (n > 0) left++;
        for (int i = 0; i < counts.length; i++) {
            if (counts[i] == 0) continue;
            left--;
            int w = left == 0 ? bl - used : Math.max(2, (int) Math.round(bl * (double) counts[i] / total));
            w = Math.min(w, bl - used);
            if (w <= 0) continue;
            int end = at + w - (left == 0 ? 0 : 1);
            if (colours[i] == CANDY_STRIPES) candyStripes(g, at, by, end, by + 5);
            else g.fill(at, by, end, by + 5, 0xFF000000 | colours[i]);
            at += w;
            used += w;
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
