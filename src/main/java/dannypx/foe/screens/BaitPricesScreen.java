package dannypx.foe.screens;

import dannypx.foe.config.Configs;
import dannypx.foe.handler.store.BaitPriceOverrides;
import dannypx.foe.helper.WikiBaits;
import me.fzzyhmstrs.fzzy_config.validation.number.ValidatedInt;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Bait Prices: what a bait is worth to you. Each rarity has a price (250 / 500 / 1,000 / 5,000 to start with), and any
 * single bait can have its own (an event making one bait dearer at one place): find it by name or by its group and
 * type its price; leave it empty and it goes by its rarity again. Opening a baitbox adds these up in chat. Bait packs
 * (Standard, Advanced and each location's, one per rarity, with the server's pictures) have no price of their own
 * yet: you type what each is worth to you.
 */
public class BaitPricesScreen extends Screen {
    private static final int ROW = 19, PRICE_W = 70;

    record Rarity(String name, String letter, int color, ValidatedInt price, int start) {}

    private static List<Rarity> rarities() {
        var c = Configs.mainConfig;
        return List.of(new Rarity("Common", "C", dannypx.foe.helper.FoeLocations.rarityColor("common"), c.baitPriceCommon, 250), new Rarity("Rare", "R", dannypx.foe.helper.FoeLocations.rarityColor("rare"), c.baitPriceRare, 500),
                new Rarity("Epic", "E", dannypx.foe.helper.FoeLocations.rarityColor("epic"), c.baitPriceEpic, 1000), new Rarity("Legendary", "L", dannypx.foe.helper.FoeLocations.rarityColor("legendary"), c.baitPriceLegendary, 5000),
                new Rarity("Mythical", "M", dannypx.foe.helper.FoeLocations.rarityColor("mythical"), c.baitPriceMythical, 10000));
    }

    /// The groups down the left, under their headings (BAITS, ITEMS, YOURS).
    enum Group {
        ALL("All baits", "BAITS"), COMMON("Common", null), RARE("Rare", null), EPIC("Epic", null), LEGENDARY("Legendary", null),
        MYTHICAL("Mythical", null), LURES("Lures", null), EVENT("Event", null), PACKS("Bait packs", null), CHUMMERS("Chummers", null),
        SHARDS("Shards", "ITEMS"), VARIANT("Variant shards", null), AMULETS("Amulets", null), CRYPTID("Cryptid items", null),
        MINE("Your prices", "YOURS");
        final String label;
        /// The heading above it, or null.
        final String heading;
        Group(String label, String heading) { this.label = label; this.heading = heading; }
    }

    private final Screen parent;
    private int px, py, pw, ph, sx, sw, mx, mw, bodyTop, bodyBottom, listTop, listBottom, sideRow = 13;
    /// How many in each group (worked out when the screen opens, and again after a price changes).
    private final java.util.Map<Group, Integer> counts = new java.util.EnumMap<>(Group.class);
    private Group group = Group.ALL;
    private String search = "";
    private boolean searchFocused = false;
    private int scroll = 0;
    private List<WikiBaits.Bait> shown = List.of();
    /// The list's own widgets (each bait's price box and × button), swapped on their own when the search or the
    /// scroll changes so the search box keeps your typing.
    private final List<net.minecraft.client.gui.components.AbstractWidget> rowWidgets = new ArrayList<>();
    private final List<EditBox> priceBoxes = new ArrayList<>();
    private EditBox find;
    private final List<EditBox> rarityBoxes = new ArrayList<>();

    public BaitPricesScreen(Screen parent) {
        super(Component.literal("Bait & Item Prices"));
        this.parent = parent;
    }

    /// A bait pack: its name, its rarity, and its picture (the server's own: a baked potato with this model number).
    record Pack(String name, String rarity, int model) {}

    /// Standard packs come Common to Epic; Advanced and the location packs Common to Mythical.
    static final List<Pack> PACKS = packs();

    private static List<Pack> packs() {
        List<Pack> out = new ArrayList<>();
        String[] all = {"Common", "Rare", "Epic", "Legendary", "Mythical"};
        for (int i = 0; i < 3; i++) out.add(new Pack("Standard " + all[i] + " Pack", all[i], 1));
        for (String r : all) out.add(new Pack("Advanced " + r + " Pack", r, 2));
        String[] places = {"Cypress Lake", "Kenai River", "Lake Biwa", "Murray River", "Everglades", "Key West", "Toledo Bend",
                "Great Lakes", "Danube River", "Amazon River", "Mediterranean Sea", "Cape Cod", "Hawaii", "Cairns", "Oil Rig",
                "Lofoten Islands", "Nile River"};
        for (int p = 0; p < places.length; p++)
            for (String r : all) out.add(new Pack(places[p] + " " + r + " Pack", r, 3 + p));
        return List.copyOf(out);
    }

    /// The chummers, one per rarity: like packs, no set price, yours to fill in (shown when you hover a chummer).
    static final List<String> CHUMMER_RARITIES = List.of("Common", "Rare", "Epic", "Legendary", "Mythical");

    /// Event baits: the server's own lures for an event (its picture: cooked cod with this model number). No set price:
    /// yours to fill in, like packs.
    record EventBait(String name, int model) {}
    static final List<EventBait> EVENT_BAITS = List.of(new EventBait("Peppermint Roostertail", 125));

    static EventBait eventOf(WikiBaits.Bait b) {
        if (!b.texture().equals("event")) return null;
        for (EventBait e : EVENT_BAITS) if (e.name().equals(b.name())) return e;
        return null;
    }

    private static ItemStack eventPicture(EventBait e) {
        ItemStack s = new ItemStack(net.minecraft.world.item.Items.COOKED_COD);
        s.set(net.minecraft.core.component.DataComponents.CUSTOM_MODEL_DATA,
                new net.minecraft.world.item.component.CustomModelData(List.of((float) e.model()), List.of(), List.of(), List.of()));
        return s;
    }

    static boolean isChummer(WikiBaits.Bait b) {
        return b.texture().equals("chummer");
    }

    static Pack packOf(WikiBaits.Bait b) {
        if (!b.texture().equals("pack")) return null;
        for (Pack p : PACKS) if (p.name().equals(b.name())) return p;
        return null;
    }

    /// A bait package's picture by the name it's given under ("Standard Bait Package", "Advanced Bait Package",
    /// "Kenai River Bait Package"), or null when it isn't one.
    public static ItemStack packageNamed(String name) {
        if (name == null) return null;
        String n = name.toLowerCase(java.util.Locale.ROOT);
        if (!n.contains("package") && !n.endsWith(" pack")) return null;
        for (Pack p : PACKS) {
            if (p.model() < 3) continue;
            String place = p.name().substring(0, p.name().length() - p.rarity().length() - " Pack".length() - 1).toLowerCase(java.util.Locale.ROOT);
            if (n.contains(place)) return packPicture(p);
        }
        if (n.contains("advanced")) return packPicture(new Pack("", "", 2));
        if (n.contains("standard") || n.contains("bait")) return packPicture(new Pack("", "", 1));
        return null;
    }

    /// A pack's picture: the server pack draws it from the model number (a plain baked potato without the pack).
    private static ItemStack packPicture(Pack p) {
        ItemStack s = new ItemStack(net.minecraft.world.item.Items.BAKED_POTATO);
        s.set(net.minecraft.core.component.DataComponents.CUSTOM_MODEL_DATA,
                new net.minecraft.world.item.component.CustomModelData(List.of((float) p.model()), List.of(), List.of(), List.of()));
        return s;
    }

    /// A shard, an amulet or a cryptid item (no set price, like packs: yours to fill in).
    static dannypx.foe.handler.store.ItemPrices.Item itemOf(WikiBaits.Bait b) {
        return b.texture().equals("item") ? dannypx.foe.handler.store.ItemPrices.of(b.name()) : null;
    }

    private static List<WikiBaits.Bait> items(dannypx.foe.handler.store.ItemPrices.Kind kind) {
        List<WikiBaits.Bait> out = new ArrayList<>();
        for (var i : dannypx.foe.handler.store.ItemPrices.ALL) if (kind == null || i.kind() == kind) out.add(new WikiBaits.Bait(i.name(), "", "item"));
        return out;
    }

    static boolean isLure(WikiBaits.Bait b) {
        return b.texture().startsWith("lure_");
    }

    /// Package-private for tests: the baits in a group whose name has every word of the search in it.
    static List<WikiBaits.Bait> filter(List<WikiBaits.Bait> all, Group group, String search, java.util.function.Predicate<String> yours) {
        String[] words = search == null ? new String[0] : search.toLowerCase(Locale.ROOT).trim().split("\\s+");
        List<WikiBaits.Bait> out = new ArrayList<>();
        if (group == Group.PACKS) {
            all = new ArrayList<>();
            for (Pack p : PACKS) all.add(new WikiBaits.Bait(p.name(), p.rarity(), "pack"));
        } else if (group == Group.CHUMMERS) {
            all = new ArrayList<>();
            for (String r : CHUMMER_RARITIES) all.add(new WikiBaits.Bait(r + " Chummer", r, "chummer"));
        } else if (group == Group.EVENT) {
            all = new ArrayList<>();
            for (EventBait e : EVENT_BAITS) all.add(new WikiBaits.Bait(e.name(), "", "event"));
        } else if (group == Group.SHARDS) all = items(dannypx.foe.handler.store.ItemPrices.Kind.SHARD);
        else if (group == Group.VARIANT) all = items(dannypx.foe.handler.store.ItemPrices.Kind.VARIANT_SHARD);
        else if (group == Group.AMULETS) all = items(dannypx.foe.handler.store.ItemPrices.Kind.AMULET);
        else if (group == Group.CRYPTID) all = items(dannypx.foe.handler.store.ItemPrices.Kind.CRYPTID);
        else if (group == Group.MINE) {
            // yours: every bait, pack, chummer and item you've priced
            all = new ArrayList<>(all);
            for (Pack p : PACKS) all.add(new WikiBaits.Bait(p.name(), p.rarity(), "pack"));
            for (String r : CHUMMER_RARITIES) all.add(new WikiBaits.Bait(r + " Chummer", r, "chummer"));
            for (EventBait e : EVENT_BAITS) all.add(new WikiBaits.Bait(e.name(), "", "event"));
            all.addAll(items(null));
        }
        for (WikiBaits.Bait b : all) {
            boolean in = switch (group) {
                case ALL, PACKS, CHUMMERS, EVENT, SHARDS, VARIANT, AMULETS, CRYPTID -> true;
                case LURES -> isLure(b);
                case MINE -> yours.test(b.name());
                // lures too: a mythical lure is listed under Mythical (and under Lures)
                default -> !b.rarity().isEmpty() && b.rarity().toLowerCase(Locale.ROOT).startsWith(group.label.toLowerCase(Locale.ROOT));
            };
            if (!in) continue;
            String name = b.name().toLowerCase(Locale.ROOT);
            boolean match = true;
            for (String w : words) if (!w.isEmpty() && !name.contains(w)) { match = false; break; }
            if (match) out.add(b);
        }
        return out;
    }

    private static Rarity rarityOf(WikiBaits.Bait b) {
        for (Rarity r : rarities()) if (r.name().equalsIgnoreCase(b.rarity())) return r;
        return null;
    }

    /// Every bait and lure for the list: the wiki's, with the rarity FOE+ has seen on yours where the
    /// wiki has none (most lures), and the ones you've had that the wiki doesn't list (mythical baits).
    static List<WikiBaits.Bait> everything() {
        List<WikiBaits.Bait> out = new ArrayList<>();
        java.util.Set<String> known = new java.util.HashSet<>();
        for (WikiBaits.Bait b : WikiBaits.all()) {
            String rarity = b.rarity();
            String seen = dannypx.foe.handler.store.BaitPictures.rarityFor(b.name());
            if (seen != null && !seen.isEmpty()) rarity = seen;
            out.add(new WikiBaits.Bait(b.name(), rarity, b.texture()));
            known.add(b.name().toLowerCase(Locale.ROOT));
        }
        for (String[] s : dannypx.foe.handler.store.BaitPictures.seen()) {
            if (known.contains(s[0].toLowerCase(Locale.ROOT)) || WikiBaits.find(s[0]) != null) continue;
            out.add(new WikiBaits.Bait(s[0], s[1], (s[2].equals("lure") ? "lure_" : "bait_") + "seen"));
            known.add(s[0].toLowerCase(Locale.ROOT));
        }
        return out;
    }

    private int rowsFit() {
        return Math.max(1, (listBottom - listTop) / ROW);
    }

    /// What the list shows: the group's (or, while you search, everything whose name has the words).
    private List<WikiBaits.Bait> list() {
        java.util.function.Predicate<String> yours = n -> BaitPriceOverrides.get(n) != null;
        if (search.isBlank()) return filter(everything(), group, "", yours);
        List<WikiBaits.Bait> out = new ArrayList<>(filter(everything(), Group.ALL, search, yours));
        for (Group g : new Group[]{Group.PACKS, Group.CHUMMERS, Group.SHARDS, Group.VARIANT, Group.AMULETS, Group.CRYPTID})
            out.addAll(filter(everything(), g, search, yours));
        return out;
    }

    private void count() {
        counts.clear();
        List<WikiBaits.Bait> all = everything();
        for (Group g : Group.values()) counts.put(g, filter(all, g, "", n -> BaitPriceOverrides.get(n) != null).size());
    }

    private int[] sideRect(int i) {
        int y = bodyTop + 21;
        Group[] gs = Group.values();
        for (int k = 0; k < i; k++) y += (gs[k].heading != null ? 11 : 0) + sideRow;
        if (gs[i].heading != null) y += 11;
        return new int[]{sx, y, sw, sideRow - 1};
    }

    @Override
    protected void init() {
        pw = Math.min(width - 12, 480);
        ph = Math.min(height - 12, 310);
        px = (width - pw) / 2;
        py = (height - ph) / 2;
        bodyTop = py + 42;
        bodyBottom = py + ph - 10;
        sx = px + 10;
        sw = 118;
        mx = sx + sw + 14;
        mw = px + pw - 10 - mx;
        listTop = bodyTop + 58;
        listBottom = bodyBottom - 26;
        sideRow = Math.max(10, Math.min(13, (bodyBottom - bodyTop - 21 - 33) / Group.values().length));
        count();
        groupIcons();

        // top right: Reset all, Done
        int dw = SoundsScreen.fit("Done"), rw = SoundsScreen.fit("Reset all");
        addRenderableWidget(new SoundsScreen.Flat(px + pw - 10 - dw, py + 10, dw, 18, Component.literal("Done"), true, b -> onClose()));
        addRenderableWidget(new SoundsScreen.Flat(px + pw - 10 - dw - 4 - rw, py + 10, rw, 18, Component.literal("Reset all"), SoundsScreen.Look.DANGER,
                b -> ConfirmReset.restore(this, "every price here (the rarities, each bait, and your bait pack, chummer, shard, amulet and cryptid item prices)", () -> {
                    for (Rarity r : rarities()) r.price().accept(r.start());
                    Configs.mainConfig.save();
                    BaitPriceOverrides.clear();
                })).tip("Rarities back to 250 / 500 / 1,000 / 5,000 / 10,000, every bait back to its rarity, your own prices cleared"));

        // the search, over everything
        boolean focused = find != null && find.isFocused();
        find = new EditBox(font, sx + 5, bodyTop + 4, sw - 8, 10, Component.literal("Search"));
        find.setBordered(false);
        find.setMaxLength(40);
        int total = 0;
        for (Group g : new Group[]{Group.ALL, Group.PACKS, Group.CHUMMERS, Group.SHARDS, Group.VARIANT, Group.AMULETS, Group.CRYPTID}) total += counts.getOrDefault(g, 0);
        find.setHint(Component.literal("Search " + total + " items...").withColor(SoundsScreen.FAINT & 0xFFFFFF));
        find.setValue(search);
        find.setResponder(t -> {
            if (t.equals(search)) return;
            search = t;
            scroll = 0;
            buildRows();
        });
        addRenderableWidget(find);
        if (focused || searchFocused) { setFocused(find); find.setFocused(true); find.moveCursorToEnd(false); }

        // the rarities' prices, side by side
        rarityBoxes.clear();
        List<Rarity> rs = rarities();
        int cw = (mw - 12 - 4 * 4) / 5;
        for (int i = 0; i < rs.size(); i++) {
            Rarity r = rs.get(i);
            int cx = mx + 6 + i * (cw + 4);
            EditBox box = new EditBox(font, cx + 22, bodyTop + 20, cw - 26, 10, Component.literal(r.name()));
            box.setBordered(false);
            box.setMaxLength(9);
            box.setFilter(t -> t.matches("\\d*"));
            box.setValue(String.valueOf(r.price().get()));
            box.setTooltip(Tooltip.create(Component.literal("What one " + r.name() + " bait is worth, unless it has its own price")));
            box.setResponder(t -> {
                if (t.isEmpty()) return;
                try {
                    r.price().accept(Integer.parseInt(t));
                    Configs.mainConfig.save();
                } catch (NumberFormatException ignored) {}
            });
            addRenderableWidget(box);
            rarityBoxes.add(box);
        }

        // the switches along the bottom
        int fy = bodyBottom - 18, hw = (mw - 4) / 2;
        addRenderableWidget(new SoundsScreen.SwitchRow(mx, fy, hw, "Total in chat", () -> Configs.mainConfig.baitboxValueChat.get(), b -> {
            Configs.mainConfig.baitboxValueChat.accept(!Configs.mainConfig.baitboxValueChat.get());
            Configs.mainConfig.save();
        }).tipped("Opening a baitbox adds up what's inside, in chat"));
        addRenderableWidget(new SoundsScreen.SwitchRow(mx + hw + 4, fy, mw - hw - 4, "Value in tooltips", () -> Configs.mainConfig.baitTooltipValue.get(), b -> {
            Configs.mainConfig.baitTooltipValue.accept(!Configs.mainConfig.baitTooltipValue.get());
            Configs.mainConfig.save();
        }).tipped("Hovering a bait or item shows what the stack is worth, and each"));

        rowWidgets.clear();
        priceBoxes.clear();
        buildRows();
    }

    /// The rows the list shows now: their price boxes and reset buttons (the old ones taken away first).
    private void buildRows() {
        for (var w : rowWidgets) {
            if (getFocused() == w) setFocused(null);
            removeWidget(w);
        }
        rowWidgets.clear();
        priceBoxes.clear();
        shown = list();
        scroll = Math.max(0, Math.min(scroll, shown.size() - rowsFit()));
        int y = listTop;
        int right = mx + mw - 6;
        for (int i = scroll; i < Math.min(shown.size(), scroll + rowsFit()); i++) {
            WikiBaits.Bait bait = shown.get(i);
            Rarity r = rarityOf(bait);
            int bx = right - 20 - PRICE_W;
            EditBox price = new EditBox(font, bx + 12, y + 5, PRICE_W - 15, 10, Component.literal(bait.name()));
            price.setBordered(false);
            price.setMaxLength(9);
            price.setFilter(t -> t.matches("\\d*"));
            Long own = BaitPriceOverrides.get(bait.name());
            price.setValue(own == null ? "" : String.valueOf(own));
            price.setTextColor(0xFFFFC857);
            Pack pack = packOf(bait);
            boolean chummer = isChummer(bait) || itemOf(bait) != null;
            price.setHint(Component.literal(hintFor(bait, r)).withColor(SoundsScreen.FAINT & 0xFFFFFF));
            price.setTooltip(Tooltip.create(pack != null ? packTooltip(pack)
                    : itemOf(bait) != null ? Component.literal("Your price for one " + bait.name() + ". It has no set price: fill it in yourself. It shows when you hover one (the stack's worth, and each).")
                    : chummer ? Component.literal("Your price for one " + bait.name() + ". Chummers have no set price: fill it in yourself. It shows when you hover a chummer.")
                    : Component.literal("Your price for one " + bait.name() + ". Empty: its rarity's price.")));
            price.setResponder(t -> {
                try {
                    boolean had = BaitPriceOverrides.get(bait.name()) != null;
                    BaitPriceOverrides.set(bait.name(), t.isEmpty() ? null : Long.parseLong(t));
                    // its "yours" tag and reset button come or go: the rows are made again, and you keep typing in this box
                    if (had != (BaitPriceOverrides.get(bait.name()) != null)) { count(); minecraft.execute(() -> refocus(bait.name())); }
                } catch (NumberFormatException ignored) {}
            });
            rowWidgets.add(addRenderableWidget(price));
            priceBoxes.add(price);
            if (own != null) {
                rowWidgets.add(addRenderableWidget(new SoundsScreen.Flat(right - 16, y + 1, 16, 16, Component.literal("×"), false, btn -> {
                    BaitPriceOverrides.set(bait.name(), null);
                    setFocused(null);
                    count();
                    buildRows();
                }, pack != null || chummer ? "Clear your price" : "Back to its rarity's price")));
            }
            y += ROW;
        }
    }

    /// The rows made again with the typing still in `name`'s price box (the cursor where it was).
    private void refocus(String name) {
        // in Your prices, a price emptied while you retype it stays in the list till you're done
        if (group == Group.MINE && search.isBlank()) return;
        int cursor = 0;
        if (getFocused() instanceof EditBox b) cursor = b.getCursorPosition();
        buildRows();
        for (int i = 0; i < priceBoxes.size(); i++) {
            int at = scroll + i;
            if (at < shown.size() && shown.get(at).name().equals(name)) {
                EditBox box = priceBoxes.get(i);
                setFocused(box);
                box.setFocused(true);
                box.setCursorPosition(Math.min(cursor, box.getValue().length()));
                box.setHighlightPos(box.getCursorPosition());
                return;
            }
        }
    }

    /// The grey hint in an empty price box: a bait's rarity price, or "price?" for a pack (no price until you set one).
    private static String hintFor(WikiBaits.Bait bait, Rarity r) {
        if (itemOf(bait) != null) {
            Long start = dannypx.foe.handler.store.ItemPrices.startPrice(itemOf(bait));
            return start == null ? "price?" : String.format(Locale.ROOT, "%,d", start);
        }
        if (packOf(bait) != null || isChummer(bait) || eventOf(bait) != null) return "price?";
        return r == null ? "by rarity" : String.format(Locale.ROOT, "%,d", r.price().get());
    }

    /// A pack's box tooltip.
    private static Component packTooltip(Pack p) {
        return Component.literal("Your price for one " + p.name() + ". Packs have no set price: fill it in yourself.");
    }

    @Override
    public boolean mouseClicked(net.minecraft.client.input.MouseButtonEvent event, boolean doubleClick) {
        if (super.mouseClicked(event, doubleClick)) return true;
        if (getFocused() instanceof EditBox box) { box.setFocused(false); setFocused(null); }
        Group[] gs = Group.values();
        for (int i = 0; i < gs.length; i++) {
            int[] r = sideRect(i);
            if (event.x() >= r[0] && event.x() < r[0] + r[2] && event.y() >= r[1] && event.y() < r[1] + r[3] + 1) {
                group = gs[i];
                scroll = 0;
                search = "";
                find.setValue("");
                net.minecraft.client.Minecraft.getInstance().getSoundManager().play(net.minecraft.client.resources.sounds.SimpleSoundInstance.forUI(net.minecraft.sounds.SoundEvents.UI_BUTTON_CLICK, 1f));
                buildRows();
                return true;
            }
        }
        return false;
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double horizontal, double vertical) {
        if (mouseY >= listTop && mouseY < listBottom && mouseX >= mx && mouseX < mx + mw && vertical != 0) {
            int next = Math.max(0, Math.min(scroll - (int) Math.signum(vertical) * 2, shown.size() - rowsFit()));
            if (next != scroll) {
                scroll = next;
                buildRows();
            }
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, horizontal, vertical);
    }

    private static int nameColor(WikiBaits.Bait bait, Rarity r) {
        var it = itemOf(bait);
        return it != null ? it.color() : r == null ? 0xBBBBBB : r.color();
    }

    /// A bait's or item's picture as an item (empty when FOE+ has none for it yet).
    private static ItemStack stackFor(WikiBaits.Bait bait) {
        try {
            Pack pack = packOf(bait);
            var item = itemOf(bait);
            if (item != null) return dannypx.foe.handler.store.ItemPrices.picture(item);
            if (isChummer(bait)) {
                ItemStack c = dannypx.foe.handler.store.ItemPrices.chummerPicture();
                if (!c.isEmpty()) return c;
                return dannypx.foe.handler.fetch.ChummerHandler.instance().seenModel() ? dannypx.foe.handler.fetch.ChummerHandler.instance().lastIcon() : ItemStack.EMPTY;
            }
            if (eventOf(bait) != null) return eventPicture(eventOf(bait));
            ItemStack pic = pack != null ? packPicture(pack) : dannypx.foe.handler.store.BaitPictures.pictureFor(bait.name());
            return pic == null ? ItemStack.EMPTY : pic;
        } catch (RuntimeException e) {
            return ItemStack.EMPTY;
        }
    }

    /// Each group's little picture on the left (the first of its own that has one).
    private final java.util.Map<Group, ItemStack> groupIcons = new java.util.EnumMap<>(Group.class);

    private void groupIcons() {
        groupIcons.clear();
        List<WikiBaits.Bait> all = everything();
        for (Group g : new Group[]{Group.ALL, Group.LURES, Group.EVENT, Group.PACKS, Group.CHUMMERS, Group.SHARDS, Group.VARIANT, Group.AMULETS, Group.CRYPTID}) {
            for (WikiBaits.Bait b : filter(all, g, "", n -> false)) {
                ItemStack st = stackFor(b);
                if (!st.isEmpty()) { groupIcons.put(g, st); break; }
            }
        }
    }

    private void picture(GuiGraphics g, WikiBaits.Bait bait, int x, int y) {
        try {
            Pack pack = packOf(bait);
            var item = itemOf(bait);
            if (item != null) {
                ItemStack pic = dannypx.foe.handler.store.ItemPrices.picture(item);
                if (!pic.isEmpty()) g.renderItem(pic, x, y);
                else g.drawString(font, "?", x + 6, y + 4, SoundsScreen.FAINT, false);
            } else if (isChummer(bait) && !dannypx.foe.handler.store.ItemPrices.chummerPicture().isEmpty()) {
                g.renderItem(dannypx.foe.handler.store.ItemPrices.chummerPicture(), x, y);
            } else if (isChummer(bait) && dannypx.foe.handler.fetch.ChummerHandler.instance().seenModel()) {
                g.renderItem(dannypx.foe.handler.fetch.ChummerHandler.instance().lastIcon(), x, y);
            } else if (isChummer(bait)) {
                g.blit(net.minecraft.client.renderer.RenderPipelines.GUI_TEXTURED, dannypx.foe.screens.element.hud.ChummerPanelElement.BUCKET,
                        x, y, 0f, 0f, 16, 16, 16, 16);
            } else if (eventOf(bait) != null) {
                g.renderItem(eventPicture(eventOf(bait)), x, y);
            } else {
                ItemStack pic = pack != null ? packPicture(pack) : dannypx.foe.handler.store.BaitPictures.pictureFor(bait.name());
                if (pic != null && !pic.isEmpty()) g.renderItem(pic, x, y);
            }
        } catch (RuntimeException ignored) {}
    }

    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float delta) {
        super.renderBackground(g, mouseX, mouseY, delta);
        g.fill(0, 0, width, height, 0x60000000);
        SoundsScreen.card(g, px, py, pw, ph, SoundsScreen.BG);
        SoundsScreen.outline(g, px, py, pw, ph, SoundsScreen.LINE);
        // heading
        g.fill(px + 12, py + 10, px + 15, py + 26, 0xFFFFAA00);
        g.drawString(font, Component.literal("Bait & Item Prices").withStyle(ChatFormatting.BOLD), px + 20, py + 10, SoundsScreen.TXT, false);
        g.drawString(font, "What your baits and items are worth, each", px + 20, py + 21, SoundsScreen.DIM, false);
        g.fill(px + 10, py + 34, px + pw - 10, py + 35, SoundsScreen.LINE);

        // the left: search, groups
        well(g, sx, bodyTop, sw, find != null && find.isFocused());
        boolean searching = !search.isBlank();
        Group[] gs = Group.values();
        for (int i = 0; i < gs.length; i++) {
            Group gr = gs[i];
            int[] r = sideRect(i);
            if (gr.heading != null) g.drawString(font, gr.heading, sx, r[1] - 10, SoundsScreen.FAINT, false);
            boolean sel = gr == group && !searching, hot = mouseX >= r[0] && mouseX < r[0] + r[2] && mouseY >= r[1] && mouseY < r[1] + r[3] + 1;
            if (sel || hot) SoundsScreen.card(g, r[0], r[1], r[2], r[3], sel ? SoundsScreen.CARD2 : 0x60263241);
            if (sel) g.fill(r[0], r[1], r[0] + 2, r[1] + r[3], SoundsScreen.ACC);
            int ty = r[1] + (r[3] - 8) / 2 + 1;
            int tx = r[0] + 6;
            int dot = dot(gr);
            if (dot >= 0) SoundsScreen.card(g, tx + 1, ty + 1, 5, 5, 0xFF000000 | dot);
            else if (gr == Group.MINE) g.drawString(font, "$", tx + 1, ty, 0xFFFFC857, false);
            tx += 11;
            g.drawString(font, gr.label, tx, ty, sel ? SoundsScreen.TXT : 0xFFC3CCD8, false);
            String n = String.valueOf(counts.getOrDefault(gr, 0));
            g.drawString(font, n, r[0] + r[2] - 5 - font.width(n), ty, sel ? SoundsScreen.ACC : SoundsScreen.FAINT, false);
        }
        g.fill(mx - 7, bodyTop, mx - 6, bodyBottom, SoundsScreen.LINE);

        // the rarities' prices
        SoundsScreen.card(g, mx, bodyTop, mw, 36, SoundsScreen.CARD);
        g.drawString(font, "Default price by rarity", mx + 6, bodyTop + 4, SoundsScreen.TXT, false);
        String note = "for baits without their own";
        g.drawString(font, note, mx + mw - 6 - font.width(note), bodyTop + 4, SoundsScreen.FAINT, false);
        List<Rarity> rs = rarities();
        int cw = (mw - 12 - 4 * 4) / 5;
        for (int i = 0; i < rs.size(); i++) {
            Rarity r = rs.get(i);
            int cx = mx + 6 + i * (cw + 4);
            boolean focus = i < rarityBoxes.size() && rarityBoxes.get(i).isFocused();
            SoundsScreen.card(g, cx, bodyTop + 16, cw, 16, WELL);
            SoundsScreen.outline(g, cx, bodyTop + 16, cw, 16, focus ? SoundsScreen.ACC : SoundsScreen.LINE);
            SoundsScreen.card(g, cx + 2, bodyTop + 18, 10, 12, 0xFF000000 | darker(r.color()));
            SoundsScreen.centered(g, font, r.letter(), cx + 7, bodyTop + 20, 0xFFFFFFFF);
            g.drawString(font, "$", cx + 15, bodyTop + 20, SoundsScreen.FAINT, false);
        }

        // the list's heading
        String title = searching ? "Results" : group == Group.ALL ? "All baits" : group == Group.MINE ? "Your prices"
                : group.ordinal() <= Group.MYTHICAL.ordinal() ? group.label + " baits" : group.label;
        g.drawString(font, Component.literal(title).withStyle(ChatFormatting.BOLD), mx, listTop - 13, SoundsScreen.TXT, false);
        g.drawString(font, String.valueOf(shown.size()), mx + font.width(Component.literal(title).withStyle(ChatFormatting.BOLD)) + 6, listTop - 13, SoundsScreen.DIM, false);
        int right = mx + mw - 6;
        g.drawString(font, "PRICE EACH", right - 20 - PRICE_W, listTop - 13, SoundsScreen.FAINT, false);

        // the rows
        int y = listTop;
        for (int i = scroll; i < Math.min(shown.size(), scroll + rowsFit()); i++) {
            WikiBaits.Bait bait = shown.get(i);
            boolean hot = mouseX >= mx && mouseX < right && mouseY >= y && mouseY < y + ROW - 1;
            SoundsScreen.card(g, mx, y, right - mx, ROW - 1, hot ? 0xFF1B2430 : SoundsScreen.CARD);
            int bx = right - 20 - PRICE_W;
            int k = i - scroll;
            boolean own = BaitPriceOverrides.get(bait.name()) != null;
            boolean focus = k < priceBoxes.size() && priceBoxes.get(k).isFocused();
            SoundsScreen.card(g, bx, y + 1, PRICE_W, 16, WELL);
            SoundsScreen.outline(g, bx, y + 1, PRICE_W, 16, focus ? SoundsScreen.ACC : own ? 0xFF6B5A2A : SoundsScreen.LINE);
            g.drawString(font, "$", bx + 5, y + 5, SoundsScreen.FAINT, false);
            if (own) {
                String tag = "yours";
                int tw = font.width(tag) + 6;
                SoundsScreen.card(g, bx - 6 - tw, y + 4, tw, 10, 0xFF2A2516);
                g.drawString(font, tag, bx - 3 - tw, y + 5, 0xFFFFC857, false);
            }
            y += ROW;
        }
        // scrollbar
        int fit = rowsFit();
        if (shown.size() > fit) {
            int trackH = listBottom - listTop;
            int barH = Math.max(10, trackH * fit / shown.size());
            int barY = listTop + (trackH - barH) * scroll / Math.max(1, shown.size() - fit);
            g.fill(right + 3, listTop, right + 5, listBottom, 0xFF1A222D);
            SoundsScreen.card(g, right + 3, barY, 2, barH, 0xFF4A5868);
        }
        g.fill(mx, bodyBottom - 22, mx + mw, bodyBottom - 21, SoundsScreen.LINE);
    }

    static final int WELL = 0xFF0F151D;

    private static int rarityColor(String r) {
        return dannypx.foe.helper.FoeLocations.rarityColor(r);
    }

    /// A rarity group's dot colour (Common's white when the game has none for it), or -1.
    private static int dot(Group gr) {
        String r = switch (gr) {
            case COMMON -> "common"; case RARE -> "rare"; case EPIC -> "epic"; case LEGENDARY -> "legendary"; case MYTHICAL -> "mythical";
            default -> null;
        };
        if (r == null) return -1;
        // Common's own colour is pure white, which a 5-pixel dot drawn in it doesn't show as: the screen's off-white
        if (r.equals("common")) return 0xE8EEF5;
        int c = rarityColor(r);
        return c >= 0 && (c & 0xFFFFFF) != 0 ? c : 0xAAAAAA;
    }

    private static int darker(int c) {
        int r = (c >> 16) & 0xFF, gg = (c >> 8) & 0xFF, b = c & 0xFF;
        return (r * 55 / 100) << 16 | (gg * 55 / 100) << 8 | (b * 55 / 100);
    }

    private void well(GuiGraphics g, int x, int y, int w, boolean focus) {
        SoundsScreen.card(g, x, y, w, 16, WELL);
        SoundsScreen.outline(g, x, y, w, 16, focus ? SoundsScreen.ACC : SoundsScreen.LINE);
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float delta) {
        super.render(g, mouseX, mouseY, delta);
        // each group's little picture
        Group[] gs = Group.values();
        for (int i = 0; i < gs.length; i++) {
            ItemStack icon = groupIcons.get(gs[i]);
            if (icon == null) continue;
            int[] r = sideRect(i);
            int ty = r[1] + (r[3] - 8) / 2 + 1;
            g.pose().pushMatrix();
            g.pose().translate(r[0] + 4, ty - 1);
            g.pose().scale(0.5625f, 0.5625f);
            try { g.renderItem(icon, 0, 0); } catch (RuntimeException ignored) {}
            g.pose().popMatrix();
        }
        int y = listTop;
        int right = mx + mw - 6;
        int bx = right - 20 - PRICE_W;
        for (int i = scroll; i < Math.min(shown.size(), scroll + rowsFit()); i++) {
            WikiBaits.Bait bait = shown.get(i);
            Rarity r = rarityOf(bait);
            picture(g, bait, mx + 3, y + 1);
            boolean own = BaitPriceOverrides.get(bait.name()) != null;
            int room = bx - (mx + 23) - (own ? font.width("yours") + 14 : 6);
            String text = bait.name();
            if (font.width(text) > room) text = font.plainSubstrByWidth(text, room - font.width("…")) + "…";
            g.drawString(font, Component.literal(text).withColor(nameColor(bait, r)), mx + 23, y + 5, 0xFFFFFFFF, false);
            y += ROW;
        }
        if (shown.isEmpty()) SoundsScreen.centered(g, font, search.isBlank() ? "Nothing here yet" : "Nothing matches", mx + mw / 2, listTop + 10, SoundsScreen.FAINT);
    }

    @Override
    public void onClose() {
        Configs.mainConfig.save();
        if (minecraft != null) minecraft.setScreen(parent);
    }

    static String money(long v) {
        return String.format(Locale.ROOT, "$%,d", v);
    }
}
