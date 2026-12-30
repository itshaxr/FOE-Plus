package dannypx.foe.screens;

import dannypx.foe.handler.logic.SessionSummary;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;

/** What the Session Summary page shows beside a session's own counts: the last 24 hours and all time, and its words, colours and badges. */
final class SessionBook {
    private SessionBook() {}

    /// FishOnMC's pet qualities, best first, in the server's words and colours.
    static final String[] QUALITY_WORDS = {"ᴘᴇʀꜰᴇᴄᴛ", "ᴀᴍᴀᴢɪɴɢ", "ᴇxᴄᴇʟʟᴇɴᴛ", "ɢʀᴇᴀᴛ", "ɢᴏᴏᴅ", "ᴀᴠᴇʀᴀɢᴇ", "ʙᴇʟᴏᴡ ᴀᴠᴇʀᴀɢᴇ", "ʙᴀᴅ", "sɪᴄᴋʟʏ"};
    static final int[] QUALITY_COLOURS = {0xAA00AA, 0xFF55FF, 0x55FFFF, 0x00AA00, 0x55FF55, 0xFFAA00, 0xFFFF55, 0xFF5555, 0x733F3A};
    /// A bar part's colour that's drawn as a candy cane: red and white slanted stripes.
    static final int CANDY_STRIPES = 0x01E8202A;
    private static final net.minecraft.resources.Identifier MAX_LUCK_ICON = net.minecraft.resources.Identifier.fromNamespaceAndPath(dannypx.foe.FishOnMCExtras.MOD_ID, "icons/max_luck");
    private static final net.minecraft.resources.Identifier MAX_SCALE_ICON = net.minecraft.resources.Identifier.fromNamespaceAndPath(dannypx.foe.FishOnMCExtras.MOD_ID, "icons/max_scale");

    /// The last 24 hours, as a card: its fishing from the rolling count, its pets, events and contests from the history.
    static SessionSummary.Snapshot daySnapshot() {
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

    /// Everything in the all-time history, as a "session": every pet (with how you got it), every event.
    static SessionSummary.Snapshot allTimeSnapshot() {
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

    /// The contests shown: all of them, or the last 24 hours'.
    static List<dannypx.foe.handler.store.History.Contest> contestsShown(boolean day) {
        List<dannypx.foe.handler.store.History.Contest> all = dannypx.foe.handler.store.History.contests();
        if (!day) return all;
        long cut = System.currentTimeMillis() - 24L * 3_600_000L;
        List<dannypx.foe.handler.store.History.Contest> out = new ArrayList<>();
        for (var c : all) if (c.at >= cut) out.add(c);
        return out;
    }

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

    static int sourceColour(String source) {
        return switch (source == null ? "" : source) {
            case "Pulled" -> 0xFF8FD3FF;
            case "Contest" -> 0xFFFFD34F;
            case "Event" -> 0xFFFF77FF;
            case "Quest" -> 0xFF5DD39E;
            case "Daily" -> 0xFFB8E986;
            default -> 0xFF8EA6BD;
        };
    }

    /// Red and white stripes, slanted like a candy cane's, filling x0..x1 by y0..y1.
    static void candyStripes(GuiGraphicsExtractor g, int x0, int y0, int x1, int y1) {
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

    /// The server's badge for a rarity or variant ("legendary", "albino"), or empty when there's none.
    static Component badge(String key) {
        if (key == null || key.isEmpty()) return Component.empty();
        // (its glyph is never learnt from a catch)
        if (key.equals("candycane")) return kindBadge(key);
        try {
            Component c = dannypx.foe.handler.store.ConstantDataHandler.instance().getConstantFishComponent(key);
            return c == null ? Component.empty() : c;
        } catch (RuntimeException e) {
            return Component.empty();
        }
    }

    /// A size's or variant's badge on the card.
    static Component kindBadge(String kind) {
        return kind.equals("gigantic") ? dannypx.foe.handler.logic.EventStats.sizeBadge(kind) : dannypx.foe.handler.logic.EventStats.variantBadge(kind);
    }

    static void drawMaxIcons(GuiGraphicsExtractor g, dannypx.foe.handler.logic.SessionStatsHandler.PetPull p, int ix, int ty) {
        if (p.luckMaxed()) {
            g.blitSprite(net.minecraft.client.renderer.RenderPipelines.GUI_TEXTURED, MAX_LUCK_ICON, ix, ty, 7, 7);
            ix += 8;
        }
        if (p.scaleMaxed()) g.blitSprite(net.minecraft.client.renderer.RenderPipelines.GUI_TEXTURED, MAX_SCALE_ICON, ix, ty, 7, 7);
    }
}
