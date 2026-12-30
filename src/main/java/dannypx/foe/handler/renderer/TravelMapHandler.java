package dannypx.foe.handler.renderer;

import dannypx.foe.FishOnMCExtras;
import dannypx.foe.config.Configs;
import dannypx.foe.handler.fetch.BossEventHandler;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.ContainerScreen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemLore;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * FOE+'s travel map: the server's Locations menu (/tt) shown as a world map. Each place on the
 * map is the menu's own item for it, so hovering shows the server's tooltip and clicking is the
 * same click on that item (left: teleport, right: view species). Places the map doesn't know are
 * listed under it, and the plain menu is one click away.
 */
public final class TravelMapHandler {
    private static TravelMapHandler INSTANCE;

    public static TravelMapHandler instance() {
        if (INSTANCE == null) INSTANCE = new TravelMapHandler();
        return INSTANCE;
    }

    private static final Identifier MAP = Identifier.fromNamespaceAndPath(FishOnMCExtras.MOD_ID, "textures/gui/travel_map.png");
    /// The first painted map, for the Fantasy view.
    private static final Identifier MAP_FANTASY = Identifier.fromNamespaceAndPath(FishOnMCExtras.MOD_ID, "textures/gui/travel_map_fantasy.png");
    private static final int TEX_W = 2560, TEX_H = 1760;
    /// The map and the panel round it, in the panel's own units (scaled up to fit the window).
    static final int MAP_W = 320, MAP_H = 220, PAD = 6, TITLE_H = 14, FOOT_H = 22;
    static final int PANEL_W = MAP_W + PAD * 2, PANEL_H = TITLE_H + MAP_H + FOOT_H + PAD;

    /// A place on the map: the start of the menu item's name (lower case), the name shown on the map
    /// (the start of the full name, cut short where its plate would run into a neighbour's), and where it sits (0-1).
    record Spot(String key, String label, float x, float y) {}

    /// Your favourite spot at a place (the travel map's ★), or null.
    public static String favouriteAt(dannypx.foe.helper.FoeLocations.Location place) {
        for (Spot s : SPOTS) if (dannypx.foe.helper.FoeLocations.fromName(s.label()) == place)
            return dannypx.foe.handler.logic.TravelFavouritesHandler.instance().get(s.key());
        return null;
    }

    static final List<Spot> SPOTS = List.of(
            new Spot("kenai river", "Kenai River", 0.363f, 0.104f), new Spot("lofoten islands", "Lofoten Islands", 0.672f, 0.326f),
            new Spot("great lakes", "Great Lakes", 0.492f, 0.279f), new Spot("cape cod", "Cape Cod", 0.686f, 0.447f),
            new Spot("lake biwa", "Lake Biwa", 0.836f, 0.614f), new Spot("toledo bend", "Toledo Bend", 0.319f, 0.253f),
            new Spot("danube river", "Danube River", 0.603f, 0.558f), new Spot("hawaii", "Hawaii", 0.181f, 0.267f),
            new Spot("cypress lake", "Cypress Lake", 0.380f, 0.427f), new Spot("mediterranean sea", "Mediterranean", 0.681f, 0.719f),
            new Spot("cairns", "Cairns", 0.790f, 0.814f), new Spot("amazon river", "Amazon River", 0.170f, 0.371f),
            new Spot("everglades", "Everglades", 0.246f, 0.520f), new Spot("nile river", "Nile River", 0.446f, 0.665f),
            new Spot("murray river", "Murray River", 0.566f, 0.867f), new Spot("key west", "Key West", 0.063f, 0.449f),
            new Spot("oil rig", "Oil Rig", 0.239f, 0.653f));

    /// Where the places sit on the Fantasy view's painted map.
    static final List<Spot> FANTASY_SPOTS = List.of(
            new Spot("kenai river", "Kenai River", 0.12f, 0.20f), new Spot("lofoten islands", "Lofoten Islands", 0.50f, 0.10f),
            new Spot("great lakes", "Great Lakes", 0.335f, 0.24f), new Spot("cape cod", "Cape Cod", 0.60f, 0.215f),
            new Spot("lake biwa", "Lake Biwa", 0.835f, 0.24f), new Spot("toledo bend", "Toledo Bend", 0.19f, 0.395f),
            new Spot("danube river", "Danube River", 0.62f, 0.42f), new Spot("hawaii", "Hawaii", 0.10f, 0.555f),
            new Spot("cypress lake", "Cypress Lake", 0.365f, 0.52f), new Spot("mediterranean sea", "Mediterranean", 0.795f, 0.51f),
            new Spot("cairns", "Cairns", 0.935f, 0.50f), new Spot("amazon river", "Amazon River", 0.17f, 0.68f),
            new Spot("everglades", "Everglades", 0.335f, 0.76f), new Spot("nile river", "Nile River", 0.585f, 0.70f),
            new Spot("murray river", "Murray River", 0.82f, 0.79f), new Spot("key west", "Key West", 0.15f, 0.915f),
            new Spot("oil rig", "Oil Rig", 0.425f, 0.905f));

    /// One of the menu's location items: its slot, the item, its name, and its place (null = not on the map).
    record Entry(int slot, ItemStack stack, String name, Spot spot) {}

    /// The view picked with "Change view" (saved; Realistic until changed).
    private static dannypx.foe.type.MapView view() {
        try {
            return Configs.mainConfig.travelMapView.get();
        } catch (Throwable t) {
            return dannypx.foe.type.MapView.REALISTIC;
        }
    }

    /// The server's plain menu instead of a map.
    private boolean classic() {
        style = view() == dannypx.foe.type.MapView.FANTASY ? FANTASY : REALISTIC;
        return view() == dannypx.foe.type.MapView.CLASSIC;
    }

    private void setView(dannypx.foe.type.MapView v) {
        if (v == view()) return;
        Configs.mainConfig.travelMapView.accept(v);
        Configs.mainConfig.save();
        style = v == dannypx.foe.type.MapView.FANTASY ? FANTASY : REALISTIC;
        // On a place's spots, the new map zooms in on it afresh.
        zoomStartAt = System.currentTimeMillis();
        cached = List.of();
    }
    private List<Entry> cached = List.of();
    private int cachedFor = -1;
    private long cachedAt = 0L;

    private TravelMapHandler() {}

    //region What the open menu is

    /// Package-private for tests: the place for a menu item's name ("Amazon River *FRENZY!*").
    static Spot spotFor(String name) {
        String n = name == null ? "" : name.toLowerCase(Locale.ROOT).trim();
        for (Spot s : SPOTS) if (n.startsWith(s.key())) return s;
        return null;
    }

    /// Package-private for tests: the name without what the server adds after it (" *FRENZY!*").
    static String cleanName(String name) {
        String n = name == null ? "" : name.trim();
        int star = n.indexOf('*');
        if (star > 0) n = n.substring(0, star).trim();
        return n;
    }

    /// Package-private for tests: the map's label for a place, in the colours the server gives that
    /// place's name in its own menu (colour only: no bold, no special font). Plain white when the
    /// item's name doesn't start with the label.
    static Component colouredLabel(Component itemName, String label) {
        if (itemName == null) return Component.literal(label);
        String raw = itemName.getString();
        int lead = 0;
        while (lead < raw.length() && Character.isWhitespace(raw.charAt(lead))) lead++;
        if (!raw.regionMatches(true, lead, label, 0, label.length())) return Component.literal(label);
        net.minecraft.network.chat.MutableComponent out = Component.empty();
        int[] at = {0};
        final int from = lead, to = lead + label.length();
        itemName.visit((style, text) -> {
            int start = at[0], end = start + text.length();
            at[0] = end;
            int a = Math.max(start, from), b = Math.min(end, to);
            if (a < b) {
                net.minecraft.network.chat.TextColor colour = style.getColor();
                net.minecraft.network.chat.MutableComponent part = Component.literal(label.substring(a - from, b - from));
                out.append(colour == null ? part : part.withStyle(st -> st.withColor(colour)));
            }
            return java.util.Optional.empty();
        }, net.minecraft.network.chat.Style.EMPTY);
        return out;
    }

    /// A location item says its climate in its tooltip ("Climate: Subarctic").
    private static boolean isLocationItem(ItemStack stack) {
        if (stack.isEmpty()) return false;
        ItemLore lore = stack.get(DataComponents.LORE);
        if (lore == null) return false;
        for (Component line : lore.lines()) {
            if (line.getString().contains("Climate:")) return true;
        }
        return false;
    }

    private List<Entry> entries(ContainerScreen screen) {
        ChestMenu menu = screen.getMenu();
        long now = System.currentTimeMillis();
        // Only a found list is kept for a moment: an empty one is looked at again at once, so the map
        // comes up the very frame the server's items arrive.
        if (menu.containerId == cachedFor && now - cachedAt < 200L && !cached.isEmpty()) return cached;
        List<Entry> out = new ArrayList<>();
        int size = menu.getRowCount() * 9;
        for (int i = 0; i < size && i < menu.slots.size(); i++) {
            ItemStack stack = menu.getSlot(i).getItem();
            if (!isLocationItem(stack)) continue;
            String name = stack.getHoverName().getString();
            out.add(new Entry(i, stack, cleanName(name), spotFor(name)));
        }
        cached = out;
        cachedFor = menu.containerId;
        cachedAt = now;
        return out;
    }

    private boolean isLocationsMenu(Screen screen) {
        if (!(screen instanceof ContainerScreen chest)) return false;
        if (!Configs.mainConfig.enableMod.get() || !Configs.mainConfig.travelMap.get()) return false;
        if (!dannypx.foe.handler.logic.ConnectionHandler.instance().isOnServer()) return false;
        long now = System.currentTimeMillis();
        int id = chest.getMenu().containerId;
        if (id != openFor) { openFor = id; openAt = now; viewMenuOpen = false; }
        String title = chest.getTitle().getString();
        if (isLocationList(entries(chest).stream().map(Entry::name).toList())) {
            locationsTitle = title;
            return true;
        }
        return coverWhileLoading(title, locationsTitle, menuIsEmpty(chest.getMenu()), now - openAt);
    }

    /// The Locations menu's title (the server draws it with its own font; from a real /foe menu dump).
    /// Kept up to date from the menu itself, should the server ever change it.
    static final String LOCATIONS_TITLE = "\uEEE4\uD501";
    private String locationsTitle = LOCATIONS_TITLE;
    private int openFor = -1;
    private long openAt;

    private static boolean menuIsEmpty(ChestMenu menu) {
        int size = menu.getRowCount() * 9;
        for (int i = 0; i < size && i < menu.slots.size(); i++) if (!menu.getSlot(i).getItem().isEmpty()) return false;
        return true;
    }

    /// Package-private for tests: a menu opens a moment before the server fills it. A menu with the
    /// Locations title that is still empty is covered by the map already (for a second at most), so
    /// the plain menu never flashes up first.
    static boolean coverWhileLoading(String title, String knownTitle, boolean empty, long sinceOpenMs) {
        return knownTitle != null && knownTitle.equals(title) && empty && sinceOpenMs >= 0 && sinceOpenMs < 1000L;
    }

    /// Package-private for tests: true when these item names are the Locations menu's. Other menus
    /// have items with a climate line too (armor in the Presets menu), so the names must be places
    /// the map knows: at least five different ones, and most of the list.
    static boolean isLocationList(List<String> names) {
        java.util.Set<String> places = new java.util.HashSet<>();
        for (String n : names) {
            Spot s = spotFor(n);
            if (s != null) places.add(s.key());
        }
        return places.size() >= 5 && places.size() * 2 >= names.size();
    }

    /// True while the map is drawn over this screen (the menu under it is then out of reach).
    public boolean covers(Screen screen) {
        return !classic() && (zoomingOut(screen) || isLocationsMenu(screen) || isSpotsMenu(screen));
    }
    //endregion

    //region Layout
    private float scale, left, top;
    /// Screen pixels per panel unit: a whole number, so the map is as big as fits and stays crisp
    /// (and looks the same) at every GUI scale.
    private int pixels = 1;

    private void layout(Screen screen) { layout(screen.width, screen.height); }

    private void layout(int width, int height) {
        double gui = Math.max(1.0, Minecraft.getInstance().getWindow().getGuiScale());
        pixels = pixelsPerUnit(width * gui, height * gui);
        scale = (float) (pixels / gui);
        left = (float) (Math.round((width * gui - PANEL_W * pixels) / 2.0) / gui);
        top = (float) (Math.round((height * gui - PANEL_H * pixels) / 2.0) / gui);
    }

    /// Package-private for tests: the biggest whole number of screen pixels per unit that fits.
    static int pixelsPerUnit(double screenW, double screenH) {
        return (int) Math.max(1, Math.floor(Math.min((screenW - 16) / PANEL_W, (screenH - 16) / PANEL_H)));
    }

    /// The mouse in the panel's units.
    private double px(double mouseX) { return (mouseX - left) / scale; }
    private double py(double mouseY) { return (mouseY - top) / scale; }

    static int spotX(Spot s) { return PAD + Math.round((placed(s).x() - freeCorner[0]) * freeZ * MAP_W); }
    static int spotY(Spot s) { return TITLE_H + Math.round((placed(s).y() - freeCorner[1]) * freeZ * MAP_H); }

    /// The help line under the map, longest first: the first that fits before the Change view button is shown.
    static final String[] HINTS = {
            "Left-click: travel   Right-click: species   ★: your favorite spot   Scroll: zoom   Drag: move",
            "Left-click: travel   Right-click: species   ★: favorite   Scroll: zoom   Drag: move",
            "Click: travel   Right-click: species   ★: favorite   Scroll: zoom   Drag: move",
            "Click: travel  Right: species  ★: favorite  Scroll: zoom  Drag: move",
            "Click: travel  ★: favorite  Scroll: zoom"};

    //region Scroll zoom on the whole map: the picture zooms round the mouse, the places keep their size
    /// How far in the whole map is scrolled (1: all of it), and the top-left corner (0-1) of the part shown.
    static float freeZ = 1f;
    static float[] freeCorner = {0f, 0f};
    /// The menu screen the scroll zoom belongs to: a new map (each time it opens) starts at the whole map.
    private Screen freeScreen;

    /// Whether a place's marker (its box) is inside the map's frame at the scroll zoom (off it, it isn't drawn).
    static boolean onMap(int cx, int cy) {
        return cx - BOX - 2 >= PAD && cx + BOX + 2 <= PAD + MAP_W && cy - BOX - 2 >= TITLE_H && cy + BOX + 2 <= TITLE_H + MAP_H;
    }

    /// Package-private for tests: the new corner (0-1) after zooming from `z` to `nz` with the point at `at` (0-1 of
    /// the frame, from its left or top) staying under the mouse, kept inside the map.
    static float zoomedCorner(float corner, float z, float nz, float at) {
        float under = corner + at / z;
        return Math.max(0f, Math.min(1f - 1f / nz, under - at / nz));
    }

    /// The mouse wheel over the map. Scrolling in over a place opens it as a click does (the map zooms in on it and its
    /// spots come up); anywhere else it zooms the whole map in or out round the mouse. On a place's spots, scrolling
    /// out goes back to the whole map. False: the scroll was the map's.
    public boolean allowScroll(Screen screen, double mouseX, double mouseY, double amount) {
        if (amount == 0 || classic()) return true;
        if (zoomingOut(screen)) return false;
        Minecraft mc = Minecraft.getInstance();
        if (isSpotsMenu(screen)) {
            if (amount < 0 && zoomProgress(System.currentTimeMillis() - zoomStartAt) > 0.85f) goBack((ContainerScreen) screen, mc);
            return false;
        }
        if (!isLocationsMenu(screen)) return true;
        layout(screen);
        double mx = px(mouseX), my = py(mouseY);
        if (mx < PAD || mx > PAD + MAP_W || my < TITLE_H || my > TITLE_H + MAP_H) return false;
        ContainerScreen chest = (ContainerScreen) screen;
        Entry hit = entryAt(entries(chest), mx, my);
        if (amount > 0 && hit != null && hit.spot() != null && mc.gameMode != null && mc.player != null) {
            // as a left click on it: into the place, its spots shown
            mc.gameMode.handleContainerInput(chest.getMenu().containerId, hit.slot(), 0, ContainerInput.PICKUP, mc.player);
            zoomSpot = hit.spot(); zoomChosenAt = System.currentTimeMillis(); zoomMenu = -1; autoSpot = null; autoClicked = false;
            noteTrip(hit.spot(), null);
            click(mc);
            return false;
        }
        float nz = Math.max(1f, Math.min(style.maxZoom(), freeZ * (amount > 0 ? 1.25f : 0.8f)));
        if (nz < 1.02f) nz = 1f;
        float ax = (float) ((mx - PAD) / MAP_W), ay = (float) ((my - TITLE_H) / MAP_H);
        freeCorner = new float[]{zoomedCorner(freeCorner[0], freeZ, nz, ax), zoomedCorner(freeCorner[1], freeZ, nz, ay)};
        freeZ = nz;
        return false;
    }
    //endregion

    //region All the way in, the places open up: each place's own spots show where they really are, in its place
    /// What the star on a spot shown this way goes for: the spot whose name holds this key word.
    static final String POI = "\u0001poi:";
    /// A spot shown on the whole map at full zoom: its place's item in the menu, its key word, name and picture.
    record PoiView(Entry entry, String key, String name, ItemStack stack, boolean known, boolean ownStack, int x, int y) {}
    /// The spots' names as their places' menus last showed them, by place then key word (kept in
    /// config/fishonmcextras/travel_spots.json), and their pictures (this session).
    private final Map<String, Map<String, String>> spotNames = new java.util.HashMap<>();
    private final Map<String, Map<String, ItemStack>> spotStacks = new java.util.HashMap<>();
    /// The spots' items as saved (the server's own item for each, picture, name and tooltip), by place then key word:
    /// FOE+'s built-in ones first, then any your game has seen since.
    private final Map<String, Map<String, com.google.gson.JsonElement>> spotIcons = new java.util.HashMap<>();

    private static net.minecraft.core.HolderLookup.Provider registries() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level != null) return mc.level.registryAccess();
        return mc.getConnection() != null ? mc.getConnection().registryAccess() : null;
    }

    private static com.google.gson.JsonElement encode(ItemStack stack) {
        var regs = registries();
        if (regs == null || stack.isEmpty()) return null;
        try {
            return ItemStack.CODEC.encodeStart(net.minecraft.resources.RegistryOps.create(com.mojang.serialization.JsonOps.INSTANCE, regs), stack).result().orElse(null);
        } catch (RuntimeException e) {
            return null;
        }
    }

    private static ItemStack decode(com.google.gson.JsonElement json) {
        var regs = registries();
        if (regs == null || json == null) return null;
        try {
            ItemStack s = ItemStack.CODEC.parse(net.minecraft.resources.RegistryOps.create(com.mojang.serialization.JsonOps.INSTANCE, regs), json).result().orElse(null);
            return s == null || s.isEmpty() ? null : s;
        } catch (RuntimeException e) {
            return null;
        }
    }
    private boolean namesLoaded;
    /// Every spot's real name, by place then key word, as the places' menus show them: known from the start, so
    /// the full zoom never needs a place opened first. (A spot the server renames is learned when its place is
    /// opened, and that name is used instead.)
    static final Map<String, Map<String, String>> SPOT_NAMES = Map.ofEntries(
            Map.entry("everglades", Map.of("redfish", "Camp Redfish", "lodge", "Medford's Lodge", "visitor", "Old Visitor Center")),
            Map.entry("oil rig", Map.of("upper deck", "Rig Upper Deck", "vessel", "Fishing Vessel", "platform", "Rig Platform")),
            Map.entry("toledo bend", Map.of("spillway", "Toledo Bend Spillway", "marina", "Buffalo Bay Marina", "lodge", "Bullfrog Lodge")),
            Map.entry("amazon river", Map.of("porto", "Porto de Paima", "camp", "Camp Baleine", "vila", "Vila de Paima")),
            Map.entry("hawaii", Map.of("lava", "Hanauma Lava Rock Formation", "tiki", "Floating Tiki Bar", "beach", "Hanauma Beach")),
            Map.entry("great lakes", Map.of("copperpoint dock", "Copperpoint Dock", "superior lighthouse", "Superior Lighthouse", "heron harbor", "Heron Harbor")),
            Map.entry("danube river", Map.of("main dock", "Main Dock", "northside dock", "Northside Dock", "bridge", "M\u00E1ria Val\u00E9ria Bridge")),
            Map.entry("cypress lake", Map.of("spawn", "Town Square (Spawn)", "thunderwood marina", "Thunderwood Marina", "big bear dock", "Big Bear Dock")),
            Map.entry("murray river", Map.of("riverwalk", "Echuca Riverwalk", "red gum", "Red Gum Forest", "winery", "Overland's Winery")),
            Map.entry("lofoten islands", Map.of("harbor", "Svolv\u00E6r Harbor", "coastguard station", "Coastguard Station", "skrei inlet", "Skrei Inlet")),
            Map.entry("kenai river", Map.of("port", "Port Moosehorn", "landing", "Four Hoof Landing", "bluffs", "Kenai River Bluffs")),
            Map.entry("cape cod", Map.of("beach", "Provincetown Beach", "island", "Bournefield Island", "boardwalk", "Cape Cod Boardwalk")),
            Map.entry("nile river", Map.of("aswan dock", "Aswan Dock", "archaeologist", "Archaeologist's Camp", "egyptian ruins", "Egyptian Ruins")),
            Map.entry("lake biwa", Map.of("beach", "Biwa Beach", "temple", "Biwa Temple", "wharf", "Biwa Wharf")),
            Map.entry("key west", Map.of("hot rod key", "Hot Rod Key", "305 marina", "305 Marina", "key west pier", "Key West Pier")),
            Map.entry("cairns", Map.of("beach", "Cairns Beach", "vessel", "Offshore Vessel", "tip", "Tip of Cairns")));

    /// A spot's name before its place has been opened: the one known for it, else its key word capitalised
    /// ("winery" → "Winery").
    static String knownName(String place, String key) {
        String known = SPOT_NAMES.getOrDefault(place, Map.of()).get(key);
        return known != null ? known : fallbackName(key);
    }

    /// Whether a spot's real name is known (built in, or learned from its place's menu).
    static boolean nameKnown(String place, String key) {
        return SPOT_NAMES.getOrDefault(place, Map.of()).containsKey(key);
    }

    /// Package-private for tests: whether the whole map is in as far as it goes (and this map knows its spots).
    static boolean fullZoom() {
        return !style.pois().isEmpty() && freeZ >= style.maxZoom() - 0.001f;
    }

    /// Whether a place shows its spots instead of itself right now.
    static boolean opened(Entry e) {
        return e.spot() != null && fullZoom() && style.pois().containsKey(e.spot().key()) && style.insets().containsKey(e.spot().key());
    }

    /// Package-private for tests: a key word's name when its place's menu hasn't been seen: "red gum" → "Red Gum".
    static String fallbackName(String key) {
        StringBuilder b = new StringBuilder();
        for (String w : key.split(" ")) {
            if (w.isEmpty()) continue;
            if (b.length() > 0) b.append(' ');
            b.append(Character.toUpperCase(w.charAt(0))).append(w.substring(1));
        }
        return b.toString();
    }

    /// Package-private for tests: the key word of `place`'s spots a spot's name holds (the longest), or null.
    static String poiKey(Spot place, String name) {
        Map<String, float[]> pois = style.pois().get(place.key());
        if (pois == null || name == null) return null;
        String n = name.toLowerCase(Locale.ROOT);
        String best = null;
        for (String k : pois.keySet()) if (n.contains(k) && (best == null || k.length() > best.length())) best = k;
        return best;
    }

    private int lastNotedMenu = -1;

    /// Any location's spot menu that's open (the server's own too, with FOE+'s map off): the order of its spots is
    /// remembered, the location told by the spots' names (each location's are its own).
    private void noteSpotOrder(Minecraft mc) {
        if (!(mc.gui.screen() instanceof ContainerScreen chest)) { lastNotedMenu = -1; return; }
        ChestMenu menu = chest.getMenu();
        List<Item> its = items(menu);
        List<Integer> slots = spotSlots(its);
        if (slots == null) return;
        String sig = menu.containerId + ":" + slots;
        if (sig.hashCode() == lastNotedMenu) return;
        loadNames();
        Spot match = null;
        // the realistic map's spots (every location's), whichever map style is picked
        for (Spot place : REALISTIC.spots()) {
            Map<String, float[]> keys = REALISTIC.pois().get(place.key());
            if (keys == null) continue;
            boolean all = true;
            for (int sl : slots) {
                String n = spotName(menu.getSlot(sl).getItem());
                n = n == null ? "" : n.toLowerCase(Locale.ROOT);
                boolean hit = false;
                for (String k : keys.keySet()) if (n.contains(k)) { hit = true; break; }
                if (!hit) { all = false; break; }
            }
            if (!all) continue;
            if (match != null) return;      // two locations fit: never guessed
            match = place;
        }
        if (match == null) return;
        lastNotedMenu = sig.hashCode();
        List<SpotView> views = new ArrayList<>();
        for (int sl : slots) views.add(new SpotView(sl, menu.getSlot(sl).getItem(), 0, 0));
        learnSpots(match, views);
    }

    /// A place's spots as its menu shows them: their names and pictures, for the whole map's full zoom.
    private void learnSpots(Spot place, List<SpotView> views) {
        if (place == null || views.isEmpty()) return;
        loadNames();
        boolean changed = false;
        List<String> order = new ArrayList<>();
        Map<String, float[]> allKeys = REALISTIC.pois().getOrDefault(place.key(), Map.of());
        for (SpotView v : views) {
            String n = spotName(v.stack());
            n = n == null ? "" : n.toLowerCase(Locale.ROOT);
            String k0 = null;
            for (String k : allKeys.keySet()) if (n.contains(k) && (k0 == null || k.length() > k0.length())) k0 = k;
            if (k0 != null && !order.contains(k0)) order.add(k0);
        }
        if (!order.isEmpty() && !order.equals(SPOT_ORDER.get(place.key()))) {
            SPOT_ORDER.put(place.key(), order);
            changed = true;
            dannypx.foe.handler.logic.LoggerHandler.info("Travel spots: " + place.key() + " in menu order " + order);
        }
        for (SpotView v : views) {
            String name = spotName(v.stack());
            String k = poiKey(place, name);
            if (k == null || name == null) continue;
            name = name.replaceAll("[\\uE000-\\uF8FF]", "").trim();
            if (name.isEmpty()) continue;
            ItemStack look = v.stack().copyWithCount(1);
            spotStacks.computeIfAbsent(place.key(), x -> new java.util.HashMap<>()).put(k, look);
            String was = spotNames.computeIfAbsent(place.key(), x -> new java.util.HashMap<>()).put(k, name);
            if (!name.equals(was)) changed = true;
            com.google.gson.JsonElement icon = encode(look);
            if (icon != null && !icon.equals(spotIcons.computeIfAbsent(place.key(), x -> new java.util.HashMap<>()).get(k))) {
                spotIcons.get(place.key()).put(k, icon);
                changed = true;
            }
        }
        if (changed) saveNames();
    }

    /// The spots shown on the whole map at full zoom, moved apart a little where they'd overlap.
    List<PoiView> poiViews(List<Entry> entries) {
        if (!fullZoom()) return List.of();
        loadNames();
        List<PoiView> out = new ArrayList<>();
        for (Entry e : entries) {
            if (!opened(e)) continue;
            Spot place = e.spot();
            Inset in = style.insets().get(place.key());
            Map<String, float[]> pois = style.pois().get(place.key());
            List<String> keys = new ArrayList<>(pois.keySet());
            java.util.Collections.sort(keys);
            List<int[]> ats = new ArrayList<>();
            for (String k : keys) {
                float[] f = pois.get(k);
                float mx = in.x() + f[0] * in.w(), my = in.y() + f[1] * in.h() - f[2];
                ats.add(new int[]{PAD + Math.round((mx - freeCorner[0]) * freeZ * MAP_W), TITLE_H + Math.round((my - freeCorner[1]) * freeZ * MAP_H)});
            }
            separate(ats, SPOT_GAP, -100000, 100000, -100000, 100000);
            Map<String, String> names = spotNames.getOrDefault(place.key(), Map.of());
            Map<String, ItemStack> stacks = spotStacks.computeIfAbsent(place.key(), x -> new java.util.HashMap<>());
            for (String k : keys) if (!stacks.containsKey(k)) {
                ItemStack st = decode(spotIcons.getOrDefault(place.key(), Map.of()).get(k));
                if (st != null) stacks.put(k, st);
            }
            for (int i = 0; i < keys.size(); i++) {
                int x = ats.get(i)[0], y = ats.get(i)[1];
                if (!poiOnMap(x, y)) continue;
                String k = keys.get(i);
                String name = names.get(k);
                ItemStack stack = stacks.get(k);
                out.add(new PoiView(e, k, name != null ? name : knownName(place.key(), k), stack != null ? stack : e.stack(),
                        name != null || nameKnown(place.key(), k), stack != null, x, y));
            }
        }
        return out;
    }

    /// Package-private for tests: whether a spot's box (shown at full zoom) is inside the map's frame.
    static boolean poiOnMap(int x, int y) {
        return x - SPOT_BOX - 1 >= PAD && x + SPOT_BOX + 1 <= PAD + MAP_W && y - SPOT_BOX - 1 >= TITLE_H && y + SPOT_BOX + 1 <= TITLE_H + MAP_H;
    }

    /// The spot (shown at full zoom) whose box is under the mouse, if any.
    private static PoiView poiUnder(List<PoiView> pois, double mx, double my) {
        PoiView hit = null;
        for (PoiView p : pois) if (Math.abs(mx - p.x()) <= SPOT_BOX + 1 && Math.abs(my - p.y()) <= SPOT_BOX + 1) hit = p;
        return hit;
    }

    /// The spot (shown at full zoom) whose star is under the mouse: only a spot whose real name is known has one.
    private static PoiView poiStarUnder(List<PoiView> pois, double mx, double my) {
        for (PoiView p : pois) if (p.known() && onStar(p.x(), p.y(), SPOT_BOX, SPOT_STAR, mx, my)) return p;
        return null;
    }

    /// The spots at full zoom, drawn as the place's own menu draws them. Returns the one under the mouse.
    private PoiView drawPois(GuiGraphicsExtractor g, Font font, List<PoiView> pois, double mx, double my, String here) {
        if (pois.isEmpty()) return null;
        PoiView starHot = viewMenuOpen ? null : poiStarUnder(pois, mx, my);
        PoiView hot = viewMenuOpen || starHot != null ? null : poiUnder(pois, mx, my);
        String spotHere = dannypx.foe.handler.logic.SpotHandler.instance().current();
        int k = Math.max(2, Math.round(pixels * 0.45f));
        List<int[]> plates = new ArrayList<>(), blocked = new ArrayList<>();
        for (PoiView p : pois) blocked.add(new int[]{(p.x() - SPOT_BOX - 1) * pixels, (p.y() - SPOT_BOX - 1) * pixels, (SPOT_BOX * 2 + 6) * pixels, (SPOT_BOX * 2 + 6) * pixels});
        for (PoiView p : pois) {
            int w = (font.width(poiLabel(p)) - 1) * k + PLATE_PAD_X * 2, h = 7 * k + PLATE_PAD_Y * 2;
            List<int[]> avoid = new ArrayList<>(plates); avoid.addAll(blocked);
            plates.add(labelSpot(avoid, p.x() * pixels, p.y() * pixels, w, h, (SPOT_BOX + 1) * pixels + 3,
                    (PAD + 1) * pixels, (PAD + MAP_W - 1) * pixels, (TITLE_H + 1) * pixels, (TITLE_H + MAP_H - 1) * pixels));
        }
        int i = 0;
        for (PoiView p : pois) {
            int[] plate = plates.get(i++);
            boolean isHot = p == hot;
            // an event or contest at the place: its colour; where you are: turquoise; otherwise the spots' gold
            List<Integer> colours = new ArrayList<>();
            for (PlaceEvents.Banner b : placeEvents(p.entry())) colours.add(b.color() & 0xFFFFFF);
            if (PlaceEvents.contest(dannypx.foe.helper.FoeLocations.fromName(p.entry().spot().label())) != null) colours.add(CONTEST_GOLD);
            boolean current = !here.isBlank() && here.contains(p.entry().spot().key()) && spotHere != null
                    && poiKey(p.entry().spot(), spotHere) != null && poiKey(p.entry().spot(), spotHere).equals(p.key());
            int frame = isHot ? HOVER : !colours.isEmpty() ? 0xFF000000 | colours.get(0) : current ? HERE : 0xFFF2B33D;
            g.fill(p.x() - SPOT_BOX - 1, p.y() - SPOT_BOX - 1, p.x() + SPOT_BOX + 1, p.y() + SPOT_BOX + 1, frame);
            g.fill(p.x() - SPOT_BOX, p.y() - SPOT_BOX, p.x() + SPOT_BOX, p.y() + SPOT_BOX, isHot ? 0xFF4A3524 : 0xFF2B1D12);
            g.item(p.stack(), p.x() - 8, p.y() - 8);
            g.nextStratum();
            if (p.known()) drawStar(g, p.x(), p.y(), SPOT_BOX, SPOT_STAR,
                    dannypx.foe.handler.logic.TravelFavouritesHandler.instance().isFavourite(p.entry().spot().key(), p.name()), p == starHot);
            int x = plate[0], y = plate[1], w = plate[2], h = plate[3];
            g.pose().pushMatrix();
            g.pose().scale(1f / pixels, 1f / pixels);
            g.fill(x - 1, y - 1, x + w + 1, y + h + 1, frame);
            g.fill(x, y, x + w, y + h, 0xF01A120C);
            g.pose().translate(x + PLATE_PAD_X, y + PLATE_PAD_Y);
            g.pose().scale(k, k);
            g.text(font, poiLabel(p), 0, 0, 0xFFFFFFFF, false);
            g.pose().popMatrix();
        }
        return hot;
    }

    /// A spot's name on its plate: as its own item shows it (in the server's colours) once FOE+ has seen it this
    /// session, else its name in white. (Never the place's item: that would say the place's name.)
    private static Component poiLabel(PoiView p) {
        Component name = p.ownStack() ? p.stack().getHoverName() : Component.literal(p.name()).withStyle(ChatFormatting.WHITE);
        List<String> order = SPOT_ORDER.get(p.entry().spot().key());
        int n = order == null ? -1 : order.indexOf(p.key());
        return n < 0 ? name : numbered(n + 1, name);
    }

    /// "2 · Fishing Vessel": a spot's place in its location's menu (first item 1), before its name.
    static Component numbered(int n, Component name) {
        return Component.empty().append(Component.literal(n + " ").withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD))
                .append(Component.literal("· ").withStyle(ChatFormatting.DARK_GRAY)).append(name);
    }

    /// Each location's spots in the order its menu shows them (key words, first item first): learned when the menu
    /// is opened, kept in travel_spots.json under "_order", so the whole map can number them without opening it.
    static final Map<String, List<String>> SPOT_ORDER = new java.util.HashMap<>();

    /// The spot's star under the mouse at full zoom, for its hint.
    private PoiView poiStarHint(List<PoiView> pois, double mx, double my) {
        return viewMenuOpen ? null : poiStarUnder(pois, mx, my);
    }

    /// A click on a spot shown at full zoom: its star makes it the favourite; the spot itself goes straight there
    /// (into its place, and that spot picked as soon as the place's spots are up), and right-click shows the
    /// place's species. False: the click was a spot's.
    private boolean poiClick(ContainerScreen chest, List<PoiView> pois, double mx, double my, int button, Minecraft mc) {
        if (pois.isEmpty() || mc.gameMode == null || mc.player == null) return true;
        PoiView star = button == 0 ? poiStarUnder(pois, mx, my) : null;
        if (star != null) {
            dannypx.foe.handler.logic.TravelFavouritesHandler.instance().toggle(star.entry().spot().key(), star.name());
            click(mc);
            return false;
        }
        PoiView p = poiUnder(pois, mx, my);
        if (p == null || (button != 0 && button != 1)) return true;
        mc.gameMode.handleContainerInput(chest.getMenu().containerId, p.entry().slot(), button, ContainerInput.PICKUP, mc.player);
        if (button == 0) {
            zoomSpot = p.entry().spot(); zoomChosenAt = System.currentTimeMillis(); zoomMenu = -1;
            autoSpot = POI + p.key();
            autoLabel = p.name();
            autoZ = freeZ;
            autoCorner = freeCorner.clone();
            noteTrip(p.entry().spot(), p.name());
            autoSince = System.currentTimeMillis(); autoClicked = false;
        }
        click(mc);
        return false;
    }

    /// Going to a spot picked at full zoom: its name, and the view to keep showing until the teleport.
    private String autoLabel;
    private float autoZ = 1f;
    private float[] autoCorner = {0f, 0f};

    private static java.nio.file.Path namesFile() {
        return net.fabricmc.loader.api.FabricLoader.getInstance().getConfigDir().resolve(FishOnMCExtras.MOD_ID).resolve("travel_spots.json");
    }

    private void loadNames() {
        if (namesLoaded) return;
        namesLoaded = true;
        // FOE+'s own (every spot's item, as the travel menu shows it), then what your game has seen since
        try (var in = TravelMapHandler.class.getResourceAsStream("/assets/" + FishOnMCExtras.MOD_ID + "/travel_spots.json")) {
            if (in != null) readSpots(com.google.gson.JsonParser.parseString(new String(in.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8)).getAsJsonObject());
        } catch (Exception e) {
            dannypx.foe.handler.logic.LoggerHandler.error(e);
        }
        try {
            java.nio.file.Path f = namesFile();
            if (!java.nio.file.Files.exists(f)) return;
            readSpots(com.google.gson.JsonParser.parseString(java.nio.file.Files.readString(f)).getAsJsonObject());
        } catch (Exception e) {
            dannypx.foe.handler.logic.LoggerHandler.error(e);
        }
    }

    /// Names (place → key word → name) and, under "_icons", items (place → key word → the item).
    private void readSpots(com.google.gson.JsonObject root) {
        for (var place : root.entrySet()) {
            if (place.getKey().equals("_order")) {
                for (var p : place.getValue().getAsJsonObject().entrySet()) {
                    List<String> keys = new ArrayList<>();
                    for (var k : p.getValue().getAsJsonArray()) keys.add(k.getAsString());
                    if (!keys.isEmpty()) SPOT_ORDER.put(p.getKey(), keys);
                }
                continue;
            }
            if (place.getKey().equals("_icons")) {
                for (var p : place.getValue().getAsJsonObject().entrySet())
                    for (var spot : p.getValue().getAsJsonObject().entrySet())
                        spotIcons.computeIfAbsent(p.getKey(), x -> new java.util.HashMap<>()).put(spot.getKey(), spot.getValue());
                continue;
            }
            for (var spot : place.getValue().getAsJsonObject().entrySet())
                spotNames.computeIfAbsent(place.getKey(), x -> new java.util.HashMap<>()).put(spot.getKey(), spot.getValue().getAsString());
        }
    }

    private void saveNames() {
        try {
            com.google.gson.JsonObject root = new com.google.gson.JsonObject();
            spotNames.forEach((place, m) -> {
                com.google.gson.JsonObject o = new com.google.gson.JsonObject();
                m.forEach(o::addProperty);
                root.add(place, o);
            });
            com.google.gson.JsonObject icons = new com.google.gson.JsonObject();
            spotIcons.forEach((place, m) -> {
                com.google.gson.JsonObject o = new com.google.gson.JsonObject();
                m.forEach(o::add);
                icons.add(place, o);
            });
            root.add("_icons", icons);
            com.google.gson.JsonObject order = new com.google.gson.JsonObject();
            SPOT_ORDER.forEach((place, keys) -> {
                com.google.gson.JsonArray a = new com.google.gson.JsonArray();
                keys.forEach(a::add);
                order.add(place, a);
            });
            root.add("_order", order);
            java.nio.file.Path f = namesFile();
            java.nio.file.Files.createDirectories(f.getParent());
            dannypx.foe.helper.WholeFile.write(f, new com.google.gson.GsonBuilder().setPrettyPrinting().create().toJson(root));
        } catch (Exception e) {
            dannypx.foe.handler.logic.LoggerHandler.error(e);
        }
    }
    //endregion

    private static final int CLASSIC_W = 62, CLASSIC_H = 13;
    private static int classicX() { return PANEL_W - PAD - CLASSIC_W; }
    private static int classicY() { return TITLE_H + MAP_H + 5; }

    /// Where the i-th place that isn't on the map sits (a row under the map).
    private static int otherX(int i) { return PAD + 2 + i * 18; }
    private static int otherY() { return TITLE_H + MAP_H + 3; }

    private Entry entryAt(List<Entry> entries, double x, double y) {
        int other = 0;
        Entry hit = null;
        for (Entry e : entries) {
            int cx, cy;
            if (opened(e)) continue;                    // its spots show instead (full zoom)
            if (e.spot() != null) {
                cx = spotX(e.spot());
                cy = spotY(e.spot());
                if (!onMap(cx, cy)) continue;
            } else {
                cx = otherX(other++) + 8;
                cy = otherY() + 8;
            }
            if (Math.abs(x - cx) <= BOX + 1 && Math.abs(y - cy) <= BOX + 1) hit = e;
        }
        return hit;
    }

    private static final int BACK_W = 84, BACK_H = 16;

    private static final int PLATE_PAD_X = 3, PLATE_PAD_Y = 2;

    /// Package-private for tests: a name plate as {x, y, w, h} in screen pixels from the panel's corner.
    /// `fontWidth` is the name's width in font pixels, `k` the screen pixels per font pixel, `pixels`
    /// the screen pixels per panel unit, (cx, cy) the place in panel units.
    static int[] plateRect(int fontWidth, int k, int pixels, int cx, int cy, boolean thickFrame) {
        return plateRect(fontWidth, k, pixels, cx, cy, thickFrame, 0);
    }

    /// The same with `extraW` more screen pixels on the right of the name (room for the place's pet).
    static int[] plateRect(int fontWidth, int k, int pixels, int cx, int cy, boolean thickFrame, int extraW) {
        int w = (fontWidth - 1) * k + PLATE_PAD_X * 2 + extraW; // the last letter's spacing isn't part of the name
        int h = 8 * k + PLATE_PAD_Y * 2 - k;                 // the empty row under the letters isn't needed
        int edge = thickFrame ? 2 : 1;
        int minX = (PAD + 1) * pixels, maxX = (PAD + MAP_W - 1) * pixels - w;
        int x = Math.max(minX, Math.min(maxX, cx * pixels - w / 2));
        int y = (cy - BOX - 1) * pixels - 2 - edge - h;      // 2 pixels clear of the picture's frame
        if (y < (TITLE_H + 1) * pixels) y = (cy + BOX + 1) * pixels + 2 + edge; // no room above: under it
        return new int[]{x, y, w, h};
    }

    /// Package-private for tests: where the "Travel map" button sits on the plain menu, as {x, y}:
    /// centred just above the chest (rows of 9), or at the top of the window when there's no room.
    static int[] backButton(int screenW, int screenH, int rows) {
        int menuTop = (screenH - (114 + rows * 18)) / 2;
        return new int[]{(screenW - BACK_W) / 2, Math.max(2, menuTop - BACK_H - 6)};
    }

    private static int[] backButton(Screen screen) {
        return backButton(screen.width, screen.height, ((ContainerScreen) screen).getMenu().getRowCount());
    }
    /// Half the size of a place's picture box; the picture is drawn at 9 of its 16 pixels.
    static final int BOX = 4;
    /// Where you are (turquoise: no event or contest has it) and a hovered place (light, as before).
    static final int HERE = 0xFF2EE6D6, HOVER = 0xFFFFF4D6;
    private static final float ICON = 0.4375f;
    //endregion

    //region Trips from the crew island: the server lands you at spawn instead, so FOE+ goes on to where you were going
    /// Off since the server's 10 Dec 2026 update: a /travel from your crew island now takes you straight there, so
    /// this only ever got in the way (going to spawn yourself just after a trip took you back to where you'd picked).
    /// Kept, whole, in case the server goes back to landing you at spawn: set true to bring it back.
    static final boolean GO_ON_FROM_SPAWN = false;

    private dannypx.foe.helper.FoeLocations.Location tripPlace, tripFrom;
    private String tripSpot;
    private long tripAt, tripLandedAt;
    private Object tripLevel;

    /// A spot was picked to teleport to.
    private void noteTrip(Spot place, String spot) {
        if (!GO_ON_FROM_SPAWN) return;
        Minecraft mc = Minecraft.getInstance();
        tripPlace = place == null ? null : dannypx.foe.helper.FoeLocations.fromName(place.label());
        tripSpot = spot;
        tripAt = System.currentTimeMillis();
        tripLandedAt = 0L;
        tripLevel = mc.level;
        tripFrom = barPlace();
    }

    /// Where the location bar says you are (null: not read, or not a fishing place: a crew island).
    private static dannypx.foe.helper.FoeLocations.Location barPlace() {
        try {
            return dannypx.foe.helper.FoeLocations.fromName(dannypx.foe.handler.fetch.BossEventHandler.instance().getLocation().getString());
        } catch (RuntimeException e) {
            return null;
        }
    }

    /// Every tick: after a trip moved you to another world, landing at Cypress Lake's spawn when you were going
    /// somewhere else (and didn't start there) means the server dropped where you were going: FOE+ takes you on. Each
    /// world you're moved to in the minute after the trip is looked at (the server can pass you through more than one).
    public void tick() {
        Minecraft mc = Minecraft.getInstance();
        long now = System.currentTimeMillis();
        dannypx.foe.helper.Safe.run("travel spot order", () -> noteSpotOrder(mc));
        checkGoingOn(mc, now);
        crewTick(mc, now);
        islandTick(mc, now);
        if (tripPlace == null) return;
        if (now - tripAt > 60_000L) { tripPlace = null; return; }
        // between worlds (the "Reconfiguring" screen: no player, no world for a moment): still on the way
        if (mc.player == null || mc.level == null) return;
        if (mc.level != tripLevel) {                                    // moved to another world: looked at once settled
            tripLevel = mc.level;
            tripLandedAt = now;
            return;
        }
        if (tripLandedAt == 0L || now - tripLandedAt < 1500L) return;  // its location bar read first
        var here = barPlace();
        if (here == null) return;
        var want = tripPlace;
        if (now - tripLandedAt < 1600L) dannypx.foe.handler.logic.LoggerHandler.info("Travel: landed at " + here + " (going to " + want + ")");
        if (here == want) {
            // there: done, unless the server moves you on to spawn in the next few seconds
            if (now - tripLandedAt > 10_000L) tripPlace = null;
            return;
        }
        if (want == dannypx.foe.helper.FoeLocations.Location.CYPRESS_LAKE
                || here != dannypx.foe.helper.FoeLocations.Location.CYPRESS_LAKE
                || tripFrom == dannypx.foe.helper.FoeLocations.Location.CYPRESS_LAKE) {
            if (now - tripLandedAt > 10_000L) tripPlace = null;
            return;
        }
        String spot = tripSpot;
        tripPlace = null;
        String name = dannypx.foe.helper.FoeLocations.displayName(want);
        dannypx.foe.helper.FoeChat.info("The server sent you to spawn: taking you on to " + name
                + (spot == null || spot.isBlank() || FIRST_SPOT.equals(spot) ? "" : ", " + spot) + "…", 0xAAAAAA);
        dannypx.foe.handler.logic.LoggerHandler.info("Travel: landed at spawn instead of " + name + ", going on there");
        onTrip = want;
        onSpot = spot;
        onTries = 0;
        onSentAt = 0L;
        onMenuAt = 0L;
        // a moment for the server to load you in first (too soon: "Data is still loading in")
        onQueued = true;
        dannypx.foe.handler.logic.CodeExecuterHandler.runLater(50, this::goOn);
    }

    /// The trip FOE+ is taking you on with (after the crew island's spawn), how many times its /travel has been sent,
    /// when it was last sent, when its menu last opened, and whether another try is already on its way.
    private dannypx.foe.helper.FoeLocations.Location onTrip;
    private String onSpot;
    private int onTries;
    private long onSentAt, onMenuAt;
    private boolean onQueued;
    /// How many times FOE+ sends the /travel before giving up.
    static final int ON_TRIES = 8;

    private void goOn() {
        onQueued = false;
        if (onTrip == null) return;
        onTries++;
        onSentAt = System.currentTimeMillis();
        dannypx.foe.handler.logic.LoggerHandler.info("Travel: /travel to go on to " + onTrip + " (try " + onTries + ")");
        travelTo(onTrip, onSpot);
    }

    /// Another try in `ms` (none after the last one: then it says so in chat).
    private void retryOn(long ms, String why) {
        dannypx.foe.handler.logic.LoggerHandler.info("Travel: " + why + ", trying again");
        travelTo = null;
        silentTravel = false;
        if (onTries >= ON_TRIES) {
            dannypx.foe.helper.FoeChat.info("Couldn't take you on to " + dannypx.foe.helper.FoeLocations.displayName(onTrip)
                    + ": the server didn't answer the /travel. Use /travel when it's ready.", 0xAAAAAA);
            onTrip = null;
            return;
        }
        onQueued = true;
        dannypx.foe.handler.logic.CodeExecuterHandler.runLater((int) Math.max(1, ms / 50), this::goOn);
    }

    /// Every tick while FOE+ is taking you on: its /travel sent but no travel menu a few seconds later (the server
    /// let it go by while it was still loading you in, or answered somewhere else) → sent again.
    private void checkGoingOn(Minecraft mc, long now) {
        if (onTrip == null || onQueued || onSentAt == 0L) return;
        if (now - onSentAt > 90_000L) { onTrip = null; return; }
        if (onMenuAt >= onSentAt || now - onSentAt < 5_000L) return;
        if (mc.player == null || mc.level == null || mc.gui.screen() != null) return;   // between worlds, or a menu of yours
        var here = barPlace();
        if (here == onTrip) { onTrip = null; return; }                            // there after all
        retryOn(0, "no travel menu " + (now - onSentAt) + " ms after the /travel");
    }

    /// The server's "Data is still loading in. Please wait a moment before trying again." or "Wait 5 seconds." to that
    /// /travel: hidden, and tried again once it's ready (up to {@link #ON_TRIES} times). True to hide the line.
    public boolean onGameMessage(String text) {
        if (onTrip == null || text == null || onQueued) return false;
        long now = System.currentTimeMillis();
        if (now - onSentAt > 4_000L) return false;
        String plain = net.minecraft.ChatFormatting.stripFormatting(text);
        if (plain == null) return false;
        if (plain.toLowerCase(java.util.Locale.ROOT).contains("still loading")) {
            retryOn(2_000L, "the server is still loading");
            return true;
        }
        java.util.regex.Matcher m = COOLDOWN.matcher(plain);
        if (m.matches()) {
            retryOn(Long.parseLong(m.group(1)) * 1000L + 1_000L, "the server said " + plain.trim());
            return true;
        }
        return false;
    }

    /// The server's command wait ("Wait 5 seconds.").
    private static final java.util.regex.Pattern COOLDOWN = java.util.regex.Pattern.compile("^\\s*Wait (\\d+) seconds?\\.?\\s*$");
    //endregion

    //region Drawing
    public void render(Screen screen, GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
        // the travel menu is up while FOE+ is taking you on: its /travel got through
        if (onTrip != null && (isLocationsMenu(screen) || isSpotsMenu(screen))) onMenuAt = System.currentTimeMillis();
        if (silent(screen)) {
            // a [Teleport] button's trip: the menus are worked through unseen (nothing flashes up)
            Minecraft mc = Minecraft.getInstance();
            if (isLocationsMenu(screen)) travelOnOpen((ContainerScreen) screen, mc);
            else if (autoSpot != null && !autoClicked && zoomSpot != null) {
                float z1 = zoomAt(zoomSpot, 1f);
                autoPick((ContainerScreen) screen, spotViews(((ContainerScreen) screen).getMenu(), z1, cornerAt(zoomSpot, z1)));
            }
            if (autoClicked && System.currentTimeMillis() - autoSince > 6000L) { autoSpot = null; autoClicked = false; }
            return;
        }
        if (zoomingOut(screen)) {
            drawZoomOut(g, screen.width, screen.height, mouseX, mouseY);
            return;
        }
        if (!isLocationsMenu(screen)) {
            if (isSpotsMenu(screen)) renderSpots((ContainerScreen) screen, g, mouseX, mouseY);
            return;
        }
        zoomMenu = -1;
        Minecraft mc = Minecraft.getInstance();
        travelOnOpen((ContainerScreen) screen, mc);
        Font font = mc.font;
        if (classic()) {
            // The plain menu: a small button to change the view back to a map.
            drawClassicButton(g, font, screen, mouseX, mouseY);
            return;
        }
        drawMap(g, screen, entries((ContainerScreen) screen), mouseX, mouseY);
    }

    /// The map itself, for a list of the menu's location items.
    void drawMap(GuiGraphicsExtractor g, Screen screen, List<Entry> entries, int mouseX, int mouseY) {
        Minecraft mc = Minecraft.getInstance();
        Font font = mc.font;
        layout(screen);
        if (screen != freeScreen) { freeScreen = screen; freeZ = 1f; freeCorner = new float[]{0f, 0f}; dragging = false; }
        g.nextStratum();
        g.fill(0, 0, screen.width, screen.height, 0xC0000000);
        g.pose().pushMatrix();
        g.pose().translate(left, top);
        g.pose().scale(scale, scale);

        // The panel: a dark wooden board with the title on it and the map set into it.
        g.fill(-2, -2, PANEL_W + 2, PANEL_H + 2, 0xFF120C08);
        g.fill(-1, -1, PANEL_W + 1, PANEL_H + 1, 0xFF5C4129);
        g.fill(0, 0, PANEL_W, PANEL_H, 0xFF2B1D12);
        g.fill(0, 0, PANEL_W, 1, 0xFF7A583A);
        g.fill(0, TITLE_H - 2, PANEL_W, TITLE_H - 1, 0xFF1A110A);
        g.centeredText(font, Component.literal("TRAVEL MAP").withStyle(ChatFormatting.BOLD), PANEL_W / 2, 3, 0xFFF2E3C2);
        g.fill(PAD - 1, TITLE_H - 1, PAD + MAP_W + 1, TITLE_H + MAP_H + 1, 0xFF120C08);
        drawMap(g, style, freeCorner, freeZ, 0xFFFFFFFF);

        double mx = px(mouseX), my = py(mouseY);
        Entry hovered = entryAt(entries, mx, my);
        if (!viewMenuOpen && favouriteStarAt(entries, mx, my) != null) hovered = null;   // the star's own hint instead
        // on your crew island the server's location bar can still name the place you came from: none of them is
        // where you are then, the crew island is
        String here = onCrewIsland ? "" : BossEventHandler.instance().getLocation().getString().toLowerCase(Locale.ROOT);
        // Labels at a size that lands on whole screen pixels at every GUI scale.
        float labelScale = Math.max(2, Math.round(pixels * 0.45f)) / (float) pixels;

        int other = 0;
        dailiesNow = dannypx.foe.handler.logic.DailyQuestHandler.instance().unfinishedPlaces();
        for (Entry e : entries) {
            boolean hot = e == hovered;
            boolean current = !here.isBlank() && e.spot() != null && here.contains(e.spot().key());
            int cx, cy;
            if (opened(e)) continue;                    // all the way in: its spots show instead
            if (e.spot() != null) {
                cx = spotX(e.spot());
                cy = spotY(e.spot());
                if (!onMap(cx, cy)) continue;            // scrolled off the part of the map shown
            } else {
                cx = otherX(other++) + 8;
                cy = otherY() + 8;
            }
            // Hovered: a light frame. Where you are: a thin turquoise one, as thin as any place's.
            int frame = hot ? HOVER : current ? HERE : 0xFF120C08;
            // Something on there (a Fabled fish, a frenzy, the place's own event): the square in its colour,
            // with a soft glow round it that breathes.
            // In order (a Fabled fish, a frenzy, the place's event, the mini event): two on at once share the
            // square, the first on its left half and the second on its right.
            List<PlaceEvents.Banner> on = placeEvents(e);
            // a contest there: gold, drawn just as an event is (the same soft glow and edge), on the right half
            // beside an event's colour when there's one too
            boolean contest = e.spot() != null && PlaceEvents.contest(dannypx.foe.helper.FoeLocations.fromName(e.spot().label())) != null;
            List<Integer> colours = new ArrayList<>();
            for (PlaceEvents.Banner b : on) colours.add(b.color() & 0xFFFFFF);
            // (two events already share the square: the trophy on its corner still says there's a contest)
            if (contest && colours.size() < 2) colours.add(CONTEST_GOLD);
            if (!colours.isEmpty()) {
                int c = colours.get(0);
                int c2 = colours.size() > 1 ? colours.get(1) : c;
                int glowA = glowAlpha(System.currentTimeMillis());
                // a contest's gold glows and edges just as strongly as an event's colour (dimmer, it didn't show)
                int g1 = glowA << 24, g2 = glowA << 24;
                int e1 = c, e2 = c2;
                g.fill(cx - BOX - 3, cy - BOX - 3, cx, cy + BOX + 3, g1 | c);
                g.fill(cx, cy - BOX - 3, cx + BOX + 3, cy + BOX + 3, g2 | c2);
                g.fill(cx - BOX - 2, cy - BOX - 2, cx, cy + BOX + 2, 0xFF000000 | (hot ? lighten(e1) : e1));
                g.fill(cx, cy - BOX - 2, cx + BOX + 2, cy + BOX + 2, 0xFF000000 | (hot ? lighten(e2) : e2));
            }
            // where you are shows only on a place with nothing on: an event's or contest's colour stays its own
            if (current && !hot && !colours.isEmpty()) frame = 0xFF120C08;
            g.fill(cx - BOX - 1, cy - BOX - 1, cx + BOX + 1, cy + BOX + 1, frame);
            g.fill(cx - BOX, cy - BOX, cx + BOX, cy + BOX, hot ? 0xFF4A3524 : 0xFF2B1D12);
            g.pose().pushMatrix();
            g.pose().translate(cx - 8 * ICON, cy - 8 * ICON);
            g.pose().scale(ICON, ICON);
            g.item(e.stack(), 0, 0);
            g.pose().popMatrix();
            if (e.spot() == null) continue;
            if (dannypx.foe.handler.logic.TravelFavouritesHandler.instance().get(e.spot().key()) != null) {
                drawStar(g, cx, cy, BOX + 1, PLACE_STAR, true, onStar(cx, cy, BOX + 1, PLACE_STAR, mx, my));
            }
            drawPlate(g, font, e, cx, cy, hot, current);
            // a contest there: a little gold trophy on the square's bottom left corner, across from the favourite
            // star (bottom right) and the same size, drawn last so nothing covers it
            if (PlaceEvents.contest(dannypx.foe.helper.FoeLocations.fromName(e.spot().label())) != null) {
                trophies.add(new int[]{cx, cy});
            }

        }
        // all the way in: each place's own spots, where they really are
        List<PoiView> pois = poiViews(entries);
        PoiView poiHot = drawPois(g, font, pois, mx, my, here);
        PoiView poiStar = poiStarHint(pois, mx, my);
        if (poiHot != null || poiStar != null) hovered = null;
        boolean crewHot = false, crewStarHot = false;
        if (crewShown()) {
            int cx = spotX(CREW), cy = spotY(CREW);
            if (onMap(cx, cy)) {
                crewStarHot = !viewMenuOpen && crewStar() && onStar(cx, cy, BOX + 1, PLACE_STAR + 2f, mx, my);
                crewHot = !viewMenuOpen && !crewStarHot && Math.abs(mx - cx) <= BOX + 1 && Math.abs(my - cy) <= BOX + 1;
                drawCrew(g, font, cx, cy, crewHot, crewStarHot);
            }
        }
        // the trophies on a layer of their own over everything else on the map (the places drawn after one, and
        // their pictures, were covering its left side)
        if (!trophies.isEmpty()) {
            g.nextStratum();
            for (int[] t : trophies) drawTrophy(g, t[0], t[1], BOX + 1, PLACE_STAR);
            trophies.clear();
        }

        // Just after zooming back out, the places fade in: the bare map over them, fading away.
        float fade = fadeIn(System.currentTimeMillis() - fadeFrom);
        if (fade < 1f) {
            g.nextStratum();
            int a = Math.round((1f - fade) * 255f);
            drawMap(g, style, freeCorner, freeZ, (a << 24) | 0xFFFFFF);
        }

        // Under the map: what the clicks do, and the way back to the plain menu.
        if (other == 0) {
            g.pose().pushMatrix();
            g.pose().translate(PAD + 2, TITLE_H + MAP_H + 6);
            g.pose().scale(labelScale, labelScale);
            // the longest that fits before the Change view button
            float room = (classicX() - 4 - (PAD + 2)) / labelScale;
            String hint = HINTS[HINTS.length - 1];
            for (String h : HINTS) if (font.width(h) <= room) { hint = h; break; }
            g.text(font, Component.literal(hint).withStyle(ChatFormatting.GRAY), 0, 0, 0xFFAAAAAA, false);
            g.pose().popMatrix();
            drawLegend(g, font, labelScale, TITLE_H + MAP_H + 6 + Math.round(9 * labelScale) + 2, classicX() - 4);
        }
        drawViewButton(g, font, mx, my);
        g.pose().popMatrix();

        Entry starOver = viewMenuOpen ? null : favouriteStarAt(entries, mx, my);
        if (crewStarHot) {
            g.setTooltipForNextFrame(font, Component.literal("\u2605 Go straight to your personal home").withStyle(ChatFormatting.GOLD), mouseX, mouseY);
        } else if (crewHot) {
            g.setTooltipForNextFrame(font, Component.literal("Your crew island").withStyle(ChatFormatting.GOLD), mouseX, mouseY);
        } else if (starOver != null) {
            g.setTooltipForNextFrame(font, Component.literal("\u2605 Go straight to " + dannypx.foe.handler.logic.TravelFavouritesHandler.instance().get(starOver.spot().key())).withStyle(ChatFormatting.GOLD), mouseX, mouseY);
        } else if (poiStar != null) {
            boolean fav = dannypx.foe.handler.logic.TravelFavouritesHandler.instance().isFavourite(poiStar.entry().spot().key(), poiStar.name());
            g.setTooltipForNextFrame(font, Component.literal(fav ? "\u2605 Your favorite here: click to remove" : "\u2606 Make this your favorite spot here").withStyle(ChatFormatting.GOLD), mouseX, mouseY);
        } else if (poiHot != null && !viewMenuOpen) {
            if (poiHot.ownStack()) ItemTooltip.draw(g, font, poiHot.stack(), mouseX, mouseY, placeEventsAndContest(poiHot.entry()));
            else g.setTooltipForNextFrame(font, List.of(Component.literal(poiHot.name()).withStyle(ChatFormatting.WHITE).getVisualOrderText(),
                    Component.literal(poiHot.entry().spot().label()).withStyle(ChatFormatting.GRAY).getVisualOrderText(),
                    Component.literal("Click: teleport here").withStyle(ChatFormatting.YELLOW).getVisualOrderText()), mouseX, mouseY);
        } else if (hovered != null && !viewMenuOpen) ItemTooltip.draw(g, font, hovered.stack(), mouseX, mouseY, placeEventsAndContest(hovered));
    }

    /// The guide under the map: what each edge colour on a place means.
    record Key(String label, int[] colours) {}
    static final List<Key> LEGEND = List.of(
            new Key("You're here", new int[]{HERE & 0xFFFFFF}),
            new Key("Contest", new int[]{TravelMapHandler.CONTEST_GOLD}),
            new Key("Fabled", new int[]{PlaceEvents.FABLED_COLOR}),
            new Key("Frenzy", new int[]{PlaceEvents.FRENZY_COLOR}),
            new Key("Mini event", new int[]{PlaceEvents.MINI_EVENT_COLOR}));

    /// The guide in a row from the map's left edge, as many as fit before `right` (panel units).
    private void drawLegend(GuiGraphicsExtractor g, Font font, float labelScale, int y, int right) {
        int x = PAD + 2, sw = 5;
        for (Key k : LEGEND) {
            int textW = Math.round(font.width(k.label()) * labelScale);
            if (x + sw + 2 + textW > right) break;
            // a little square edged in that colour, as a place's is
            g.fill(x, y, x + sw, y + sw, 0xFF000000 | k.colours()[0]);
            g.fill(x + 1, y + 1, x + sw - 1, y + sw - 1, 0xFF2B1D12);
            g.pose().pushMatrix();
            g.pose().translate(x + sw + 2, y + (sw - 7 * labelScale) / 2f);
            g.pose().scale(labelScale, labelScale);
            g.text(font, k.label(), 0, 0, 0xFFAAAAAA, false);
            g.pose().popMatrix();
            x += sw + 2 + textW + 6;
        }
        // the daily mission mark, as on the map
        int textW = Math.round(font.width("Daily") * labelScale);
        if (x + 5 + 2 + textW <= right) {
            g.pose().pushMatrix();
            g.pose().scale(1f / pixels, 1f / pixels);
            int kk = Math.max(1, Math.round(5f * pixels / 7f));
            drawDailyBadge(g, x * pixels, y * pixels, kk);
            g.pose().popMatrix();
            g.pose().pushMatrix();
            g.pose().translate(x + 5 + 2, y + (5 - 7 * labelScale) / 2f);
            g.pose().scale(labelScale, labelScale);
            g.text(font, "Daily", 0, 0, 0xFFAAAAAA, false);
            g.pose().popMatrix();
        }
    }

    /// What's on at a map item's place right now (nothing for the items that aren't places).
    private static List<PlaceEvents.Banner> placeEvents(Entry e) {
        if (e == null || e.spot() == null) return List.of();
        return PlaceEvents.live(dannypx.foe.helper.FoeLocations.fromName(e.spot().label()), e.stack().getHoverName().getString());
    }

    /// The same, with a contest there too (for its tooltip; the contest is the trophy on the map, not a colour).
    private static List<PlaceEvents.Banner> placeEventsAndContest(Entry e) {
        List<PlaceEvents.Banner> on = placeEvents(e);
        PlaceEvents.Banner contest = e == null || e.spot() == null ? null : PlaceEvents.contest(dannypx.foe.helper.FoeLocations.fromName(e.spot().label()));
        if (contest == null) return on;
        List<PlaceEvents.Banner> all = new java.util.ArrayList<>(on);
        all.add(contest);
        return all;
    }

    /// The contest trophy, on a place's name plate.
    private static final String[] TROPHY = {
            "#######",
            "#.###.#",
            ".#####.",
            "..###..",
            "...#...",
            "..###..",
            ".#####.",
    };

    /// The contest trophy on the square's bottom left corner (centred on (cx - half, cy + half)), as big as the
    /// favourite star across from it and drawn like it: whole pixels, a dark edge so it reads on any ground, gold
    /// lighter on its left.
    private final List<int[]> trophies = new java.util.ArrayList<>();

    private void drawTrophy(GuiGraphicsExtractor g, int cx, int cy, int half, float size) {
        // a touch smaller than the star: it's solid where the star is thin
        int n = Math.max(7, Math.round(size * pixels * 0.8f));
        int c = Math.max(1, Math.round(n / 7f)), w = 7 * c;
        int x0 = Math.round((cx - half) * pixels - w / 2f), y0 = Math.round((cy + half) * pixels - w / 2f);
        boolean[][] m = new boolean[w][w];
        for (int y = 0; y < w; y++) for (int x = 0; x < w; x++) m[y][x] = TROPHY[y / c].charAt(x / c) == '#';
        int edge = Math.max(1, Math.round(pixels / 2f));
        g.pose().pushMatrix();
        g.pose().scale(1f / pixels, 1f / pixels);
        for (int y = -edge; y < w + edge; y++) {
            // (the edge starts left of the shape, at a negative x: "none yet" can't be -1)
            int run = Integer.MIN_VALUE;
            for (int x = -edge; x <= w + edge; x++) {
                boolean o = x < w + edge && near(m, x, y, edge);
                if (o && run == Integer.MIN_VALUE) run = x;
                if (!o && run != Integer.MIN_VALUE) { g.fill(x0 + run, y0 + y, x0 + x, y0 + y + 1, 0xFF22160A); run = Integer.MIN_VALUE; }
            }
        }
        for (int y = 0; y < w; y++) {
            int run = -1, col = 0;
            for (int x = 0; x <= w; x++) {
                boolean in = x < w && m[y][x];
                int colr = in ? (x < w / 2 ? 0xFFFFD84A : 0xFFE09A1C) : 0;
                if (run >= 0 && colr != col) { g.fill(x0 + run, y0 + y, x0 + x, y0 + y + 1, col); run = -1; }
                if (in && run < 0) { run = x; col = colr; }
            }
        }
        g.pose().popMatrix();
    }

    static final int DAILY_GREEN = 0x55FF55;

    /// Package-private for tests: the glow's opacity, breathing between faint and half over 1.6 seconds.
    /// A contest's gold on the map (the trophy's colour).
    static final int CONTEST_GOLD = 0xE8A92A;

    static int glowAlpha(long now) {
        double t = (Math.sin(now / 1600.0 * 2 * Math.PI) + 1) / 2;
        return (int) Math.round(0x30 + t * 0x60);
    }

    /// A colour halfway to white, for the hovered square.
    static int lighten(int rgb) {
        int r = (rgb >> 16) & 255, gg = (rgb >> 8) & 255, b = rgb & 255;
        return ((r + 255) / 2 << 16) | ((gg + 255) / 2 << 8) | ((b + 255) / 2);
    }

    /// The place whose favourite star is under the mouse (map units), if any.
    private Entry favouriteStarAt(List<Entry> entries, double mx, double my) {
        for (Entry e : entries) {
            if (e.spot() == null || opened(e) || dannypx.foe.handler.logic.TravelFavouritesHandler.instance().get(e.spot().key()) == null) continue;
            if (onMap(spotX(e.spot()), spotY(e.spot())) && onStar(spotX(e.spot()), spotY(e.spot()), BOX + 1, PLACE_STAR, mx, my)) return e;
        }
        return null;
    }

    private static void button(GuiGraphicsExtractor g, Font font, int x, int y, int w, int h, String text, boolean hover) {
        g.fill(x - 1, y - 1, x + w + 1, y + h + 1, hover ? 0xFFFFD34A : 0xFF120C08);
        g.fill(x, y, x + w, y + h, hover ? 0xFF5C4129 : 0xFF3A281A);
        g.pose().pushMatrix();
        float s = 0.75f;
        g.pose().translate(x + (w - font.width(text) * s) / 2f, y + (h - 8 * s) / 2f + 0.5f);
        g.pose().scale(s, s);
        g.text(font, text, 0, 0, hover ? 0xFFFFE9A0 : 0xFFE8D8B8, false);
        g.pose().popMatrix();
    }
    //endregion

    //region A place's spots (the menu after clicking a place): the map zoomed in on it

    /// How far the map zooms in on a place, and how long the move takes.
    static final float ZOOM = 2.6f;
    static final long ZOOM_MS = 450L;
    private Spot zoomSpot;

    /// The part of the map a place takes up, (x, y, w, h) as 0-1 of the picture: where the zoom goes.
    record Inset(float x, float y, float w, float h) {}

    static final Map<String, Inset> INSETS = Map.ofEntries(
            Map.entry("cypress lake", new Inset(0.29100f, 0.33700f, 0.19000f, 0.19000f)),
            Map.entry("kenai river", new Inset(0.27549f, 0.01770f, 0.17595f, 0.17403f)),
            Map.entry("lake biwa", new Inset(0.68550f, 0.46438f, 0.30186f, 0.29856f)),
            Map.entry("murray river", new Inset(0.44983f, 0.74885f, 0.23137f, 0.22885f)),
            Map.entry("everglades", new Inset(0.16196f, 0.43853f, 0.16788f, 0.16605f)),
            Map.entry("key west", new Inset(0.0f, 0.34491f, 0.17164f, 0.21501f)),
            Map.entry("toledo bend", new Inset(0.23567f, 0.16974f, 0.16573f, 0.16392f)),
            Map.entry("great lakes", new Inset(0.37665f, 0.16073f, 0.23083f, 0.22831f)),
            Map.entry("danube river", new Inset(0.50202f, 0.45476f, 0.20231f, 0.20011f)),
            Map.entry("oil rig", new Inset(0.15550f, 0.57003f, 0.16680f, 0.16498f)),
            Map.entry("amazon river", new Inset(0.09685f, 0.29924f, 0.14582f, 0.14423f)),
            Map.entry("mediterranean sea", new Inset(0.576f, 0.63f, 0.17f, 0.17f)),
            Map.entry("cape cod", new Inset(0.61501f, 0.37718f, 0.14259f, 0.14103f)),
            Map.entry("nile river", new Inset(0.32822f, 0.54526f, 0.23621f, 0.23364f)),
            Map.entry("hawaii", new Inset(0.10815f, 0.19301f, 0.14582f, 0.14423f)),
            Map.entry("lofoten islands", new Inset(0.59188f, 0.24752f, 0.15927f, 0.15753f)),
            Map.entry("cairns", new Inset(0.68000f, 0.65700f, 0.23000f, 0.23000f))           // the city and its marina, a little wider
    );

    /// Package-private for tests: how far to zoom so a place's inset fills most of the frame.
    static float zoomFor(Inset in) {
        return in == null ? ZOOM : Math.max(1.5f, Math.min(7f, 1.30f / Math.max(in.w(), in.h())));
    }

    /// Where a place's spots really are, from the player's own screenshots: (x, y) as 0-1 of the place's area
    /// on the map, and how high the ground there is drawn (0-1 of the picture), keyed by a word in the spot's name.
    static final Map<String, Map<String, float[]>> POIS = Map.ofEntries(
            Map.entry("oil rig", Map.of("platform", new float[]{0.4451f, 0.4272f, 0f}, "upper deck", new float[]{0.5146f, 0.3752f, 0f}, "vessel", new float[]{0.4199f, 0.6170f, 0f})),
            Map.entry("murray river", Map.of("red gum", new float[]{0.4282f, 0.6097f, 0f}, "winery", new float[]{0.4313f, 0.4332f, 0f}, "riverwalk", new float[]{0.5353f, 0.4703f, 0f})),
            Map.entry("amazon river", Map.of("vila", new float[]{0.7001f, 0.6328f, 0f}, "porto", new float[]{0.6317f, 0.5407f, 0f}, "camp", new float[]{0.3334f, 0.2998f, 0f})),
            Map.entry("everglades", Map.of("lodge", new float[]{0.8185f, 0.5057f, 0f}, "redfish", new float[]{0.4465f, 0.6086f, 0f}, "visitor", new float[]{0.5924f, 0.2905f, 0f})),
            Map.entry("kenai river", Map.of("bluffs", new float[]{0.2608f, 0.6984f, 0f}, "port", new float[]{0.5364f, 0.4239f, 0f}, "landing", new float[]{0.3956f, 0.5634f, 0f})),
            Map.entry("toledo bend", Map.of("marina", new float[]{0.4066f, 0.5915f, 0f}, "spillway", new float[]{0.6402f, 0.7529f, 0f}, "lodge", new float[]{0.5329f, 0.0665f, 0f})),
            Map.entry("hawaii", Map.of("beach", new float[]{0.6172f, 0.3920f, 0f}, "tiki", new float[]{0.2387f, 0.5784f, 0f}, "lava", new float[]{0.6173f, 0.5882f, 0f})),
            Map.entry("key west", Map.of("hot rod key", new float[]{0.3348f, 0.6487f, 0f}, "305 marina", new float[]{0.3566f, 0.4105f, 0f}, "key west pier", new float[]{0.3177f, 0.5274f, 0f})),
            Map.entry("lofoten islands", Map.of("harbor", new float[]{0.4779f, 0.4465f, 0f}, "coastguard station", new float[]{0.5658f, 0.7552f, 0f}, "skrei inlet", new float[]{0.5603f, 0.6332f, 0f})),
            Map.entry("great lakes", Map.of("heron harbor", new float[]{0.4308f, 0.4203f, 0f}, "superior lighthouse", new float[]{0.6616f, 0.4437f, 0f}, "copperpoint dock", new float[]{0.6229f, 0.5528f, 0f})),
            Map.entry("cypress lake", Map.of("big bear dock", new float[]{0.4759f, 0.4390f, 0f}, "thunderwood marina", new float[]{0.4307f, 0.6612f, 0f}, "spawn", new float[]{0.6073f, 0.3479f, 0f})),
            Map.entry("lake biwa", Map.of("wharf", new float[]{0.4482f, 0.3886f, 0f}, "beach", new float[]{0.5160f, 0.6813f, 0f}, "temple", new float[]{0.7119f, 0.4948f, 0f})),
            Map.entry("danube river", Map.of("main dock", new float[]{0.4520f, 0.5498f, 0f}, "bridge", new float[]{0.4447f, 0.4062f, 0f}, "northside dock", new float[]{0.5689f, 0.4641f, 0f})),
            Map.entry("cape cod", Map.of("boardwalk", new float[]{0.5244f, 0.3894f, 0f}, "beach", new float[]{0.5786f, 0.4641f, 0f}, "island", new float[]{0.5817f, 0.6460f, 0f})),
            Map.entry("cairns", Map.of("tip", new float[]{0.5221f, 0.6965f, 0f}, "beach", new float[]{0.6146f, 0.5903f, 0f}, "vessel", new float[]{0.6197f, 0.8142f, 0f})),
            Map.entry("nile river", Map.of("egyptian ruins", new float[]{0.6248f, 0.5008f, 0f}, "aswan dock", new float[]{0.6728f, 0.6195f, 0f}, "archaeologist", new float[]{0.2394f, 0.4617f, 0f}))
    );

    /// A map to show: its picture and size, where the places sit on it, the part each place takes up
    /// (where the zoom goes), and where their spots are. The Fantasy map has no areas or known spots:
    /// a place's spots are spread round it.
    /// `maxZoom`: how far in its picture stays sharp. `minRx`/`minRy`: the least room (panel units) the spots
    /// of a place are spread over, round the middle of its area.
    record Style(Identifier tex, int texW, int texH, List<Spot> spots, Map<String, Inset> insets, Map<String, Map<String, float[]>> pois,
                 float maxZoom, int minRx, int minRy) {}

    /// Each place's own area on the Fantasy map, (x, y, w, h) as 0-1 of the picture: its spots stay inside it.
    static final Map<String, Inset> FANTASY_INSETS = Map.ofEntries(
            Map.entry("kenai river", new Inset(0.05f, 0.11f, 0.20f, 0.21f)),
            Map.entry("lofoten islands", new Inset(0.43f, 0.01f, 0.14f, 0.15f)),
            Map.entry("great lakes", new Inset(0.25f, 0.14f, 0.18f, 0.20f)),
            Map.entry("cape cod", new Inset(0.53f, 0.14f, 0.14f, 0.16f)),
            Map.entry("lake biwa", new Inset(0.74f, 0.06f, 0.19f, 0.27f)),
            Map.entry("toledo bend", new Inset(0.14f, 0.33f, 0.12f, 0.12f)),
            Map.entry("danube river", new Inset(0.55f, 0.31f, 0.16f, 0.16f)),
            Map.entry("hawaii", new Inset(0.03f, 0.40f, 0.11f, 0.17f)),
            Map.entry("cypress lake", new Inset(0.29f, 0.44f, 0.15f, 0.14f)),
            Map.entry("mediterranean sea", new Inset(0.67f, 0.43f, 0.18f, 0.18f)),
            Map.entry("cairns", new Inset(0.87f, 0.38f, 0.12f, 0.22f)),
            Map.entry("amazon river", new Inset(0.11f, 0.57f, 0.18f, 0.20f)),
            Map.entry("everglades", new Inset(0.27f, 0.64f, 0.16f, 0.18f)),
            Map.entry("nile river", new Inset(0.48f, 0.55f, 0.20f, 0.27f)),
            Map.entry("murray river", new Inset(0.72f, 0.62f, 0.24f, 0.30f)),
            Map.entry("key west", new Inset(0.06f, 0.84f, 0.19f, 0.14f)),
            Map.entry("oil rig", new Inset(0.31f, 0.83f, 0.15f, 0.15f))
    );

    static final Style REALISTIC = new Style(MAP, TEX_W, TEX_H, SPOTS, INSETS, POIS, 7f, 40, 30);

    /// Cypress Lake as the server has it for Christmas (snow, snowy trees), drawn over the map's own Cypress from
    /// December to Twelfth Night: where it sits on the realistic map, and its size, in the map's pixels.
    private static final Identifier CYPRESS_WINTER = Identifier.fromNamespaceAndPath(FishOnMCExtras.MOD_ID, "textures/gui/travel_map_cypress_winter.png");
    static final int CYPRESS_WINTER_X = 628, CYPRESS_WINTER_Y = 464, CYPRESS_WINTER_W = 706, CYPRESS_WINTER_H = 537;

    static boolean cypressWinter() {
        java.time.LocalDate d = java.time.LocalDate.now();
        return d.getMonthValue() == 12 || (d.getMonthValue() == 1 && d.getDayOfMonth() <= 6);
    }

    /// The map at its pan and zoom (with the season's Cypress over it on the realistic map), tinted by `color`.
    private static void drawMap(GuiGraphicsExtractor g, Style style, float[] freeCorner, float freeZ, int color) {
        g.blit(RenderPipelines.GUI_TEXTURED, style.tex(), PAD, TITLE_H, freeCorner[0] * style.texW(), freeCorner[1] * style.texH(), MAP_W, MAP_H,
                Math.round(style.texW() / freeZ), Math.round(style.texH() / freeZ), style.texW(), style.texH(), color);
        if (style != REALISTIC || !cypressWinter()) return;
        float sx = freeZ * MAP_W / style.texW(), sy = freeZ * MAP_H / style.texH();
        float x = PAD + (CYPRESS_WINTER_X / (float) style.texW() - freeCorner[0]) * freeZ * MAP_W;
        float y = TITLE_H + (CYPRESS_WINTER_Y / (float) style.texH() - freeCorner[1]) * freeZ * MAP_H;
        if (x > PAD + MAP_W || y > TITLE_H + MAP_H || x + CYPRESS_WINTER_W * sx < PAD || y + CYPRESS_WINTER_H * sy < TITLE_H) return;
        g.enableScissor(PAD, TITLE_H, PAD + MAP_W, TITLE_H + MAP_H);
        g.pose().pushMatrix();
        g.pose().translate(x, y);
        g.pose().scale(sx, sy);
        g.blit(RenderPipelines.GUI_TEXTURED, CYPRESS_WINTER, 0, 0, 0f, 0f, CYPRESS_WINTER_W, CYPRESS_WINTER_H,
                CYPRESS_WINTER_W, CYPRESS_WINTER_H, CYPRESS_WINTER_W, CYPRESS_WINTER_H, color);
        g.pose().popMatrix();
        g.disableScissor();
    }
    static final Style FANTASY = new Style(MAP_FANTASY, 1280, 880, FANTASY_SPOTS, FANTASY_INSETS, Map.of(), 3f, 18, 14);

    /// Package-private for tests: the room the spots of a place with area `in` are spread over at zoom z,
    /// {rx, ry} in panel units: well inside the area.
    static int[] spread(Inset in, float z) {
        if (in == null) return new int[]{74, 46};
        return new int[]{Math.max(style.minRx(), Math.round(in.w() * z * MAP_W * 0.30f)),
                Math.max(style.minRy(), Math.round(in.h() * z * MAP_H * (style == REALISTIC ? 0.28f : 0.22f)))};
    }
    /// The map being shown (Realistic in tests).
    static Style style = REALISTIC;

    /// Package-private for tests: a place as it sits on the map being shown.
    static Spot placed(Spot s) {
        if (style.spots() == SPOTS) return s;
        for (Spot f : style.spots()) if (f.key().equals(s.key())) return f;
        return s;
    }

    /// The least distance between two spots' centres (their boxes, the stars on them and a little room).
    static final int SPOT_GAP = 2 * 8 + 14;          // 2 * SPOT_BOX + 14

    /// Package-private for tests: pushes the points apart (in place) until no two are closer than `gap` on both
    /// axes, each moving as little as it can, and keeps them inside the bounds.
    static void separate(List<int[]> pts, int gap, int left, int right, int top, int bottom) {
        int n = pts.size();
        double[][] p = new double[n][2];
        for (int i = 0; i < n; i++) { p[i][0] = pts.get(i)[0]; p[i][1] = pts.get(i)[1]; }
        for (int it = 0; it < 200; it++) {
            boolean moved = false;
            for (int i = 0; i < n; i++) for (int j = i + 1; j < n; j++) {
                double dx = p[j][0] - p[i][0], dy = p[j][1] - p[i][1];
                double ox = gap - Math.abs(dx), oy = gap - Math.abs(dy);
                if (ox <= 0.01 || oy <= 0.01) continue;
                // apart along the axis that needs the least moving
                if (ox * 1.0 < oy) {
                    double sx = dx == 0 ? (i % 2 == 0 ? -1 : 1) : Math.signum(dx);
                    p[i][0] -= sx * ox / 2; p[j][0] += sx * ox / 2;
                } else {
                    double sy = dy == 0 ? (i % 2 == 0 ? -1 : 1) : Math.signum(dy);
                    p[i][1] -= sy * oy / 2; p[j][1] += sy * oy / 2;
                }
                moved = true;
            }
            for (double[] q : p) { q[0] = Math.max(left, Math.min(right, q[0])); q[1] = Math.max(top, Math.min(bottom, q[1])); }
            if (!moved) break;
        }
        for (int i = 0; i < n; i++) { pts.get(i)[0] = (int) Math.round(p[i][0]); pts.get(i)[1] = (int) Math.round(p[i][1]); }
    }

    /// Package-private for tests: where a spot's name plate goes, as {x, y, w, h} in screen pixels: above its box,
    /// or below it, or further up or down, whichever first keeps clear of the plates already placed; kept inside
    /// the frame (left, right, top, bottom). `gap` is from the box's centre to the plate.
    static int[] labelSpot(List<int[]> placed, int cx, int cy, int w, int h, int gap, int left, int right, int top, int bottom) {
        int x = Math.max(left, Math.min(right - w, cx - w / 2));
        int[][] tries = {{cy - gap - h}, {cy + gap}, {cy - gap - h * 2 - 4}, {cy + gap + h + 4}, {cy - gap - h * 3 - 8}};
        for (int[] t : tries) {
            int y = Math.max(top, Math.min(bottom - h, t[0]));
            boolean clear = true;
            for (int[] p : placed) if (x < p[0] + p[2] + 3 && p[0] < x + w + 3 && y < p[1] + p[3] + 3 && p[1] < y + h + 3) { clear = false; break; }
            if (clear) return new int[]{x, y, w, h};
        }
        return new int[]{x, Math.max(top, cy - gap - h), w, h};
    }

    /// Package-private for tests: the panel position of a spot named `name` at zoom z, or null when its
    /// real place isn't known (it is then spread with the others).
    static int[] poiAt(Spot place, String name, float z, float[] corner) {
        Map<String, float[]> spots = style.pois().get(place.key());
        Inset in = style.insets().get(place.key());
        if (spots == null || in == null || name == null) return null;
        String n = name.toLowerCase(Locale.ROOT);
        for (Map.Entry<String, float[]> e : spots.entrySet()) {
            if (!n.contains(e.getKey())) continue;
            float[] f = e.getValue();
            float mx = in.x() + f[0] * in.w(), my = in.y() + f[1] * in.h() - f[2];
            return new int[]{PAD + Math.round((mx - corner[0]) * z * MAP_W), TITLE_H + Math.round((my - corner[1]) * z * MAP_H)};
        }
        return null;
    }

    /// Package-private for tests: how far in the view is, part way (0 to 1) through the zoom on a place.
    /// Drawing and clicking both use this, so a spot is clicked where it is drawn.
    static float zoomAt(Spot place, float progress) {
        return 1f + (Math.min(style.maxZoom(), zoomFor(style.insets().get(place.key()))) - 1f) * progress;
    }

    /// Package-private for tests: the top-left corner (0-1) of the part of the map shown at zoom z.
    static float[] cornerAt(Spot place, float z) {
        float[] c = zoomCentre(place);
        return zoomCorner(c[0], c[1], z);
    }

    /// The centre the zoom goes to: the inset's middle, or the place itself when it has none.
    private static float[] zoomCentre(Spot place) {
        Inset in = style.insets().get(place.key());
        Spot at = placed(place);
        return in == null ? new float[]{at.x(), at.y()} : new float[]{in.x() + in.w() / 2f, in.y() + in.h() / 2f};
    }
    private long zoomChosenAt, zoomStartAt;
    private int zoomMenu = -1;
    /// The very menu screen the place's click opened. Menu ids come round again, so a later menu (the tackle
    /// box, a vault page) can have the same id; only this screen is the spots menu.
    private Screen zoomScreen;

    /// Lets go of the menus last shown (they hold on to the world you've left).
    public void forgetScreens() {
        freeScreen = null;
        zoomScreen = null;
        zoomMenu = -1;
    }


    /// One thing in a menu, as much as telling a spots menu apart needs.
    record Item(String id, String name) {}

    /// Package-private for tests: the slots of the spots to pick from, when these are the items of a
    /// place's spots menu: a "Return" button (gunpowder), and one to eight spots that are all the
    /// same kind of item, with nothing else but the filler (bread) and other buttons (gunpowder).
    /// Null when it is some other menu.
    static List<Integer> spotSlots(List<Item> items) {
        boolean back = false;
        String kind = null;
        List<Integer> spots = new ArrayList<>();
        for (int i = 0; i < items.size(); i++) {
            Item it = items.get(i);
            if (it == null || it.id().isEmpty() || it.id().equals("bread")) continue;
            if (it.id().equals("gunpowder")) {
                if (it.name().trim().equalsIgnoreCase("Return")) back = true;
                continue;
            }
            if (kind == null) kind = it.id();
            else if (!kind.equals(it.id())) return null;
            spots.add(i);
        }
        return back && !spots.isEmpty() && spots.size() <= 8 ? spots : null;
    }

    /// Package-private for tests: the slot of the menu's "Return" button, or -1.
    static int returnSlot(List<Item> items) {
        for (int i = 0; i < items.size(); i++) {
            Item it = items.get(i);
            if (it != null && it.id().equals("gunpowder") && it.name().trim().equalsIgnoreCase("Return")) return i;
        }
        return -1;
    }

    private static List<Item> items(ChestMenu menu) {
        int size = menu.getRowCount() * 9;
        List<Item> out = new ArrayList<>(size);
        for (int i = 0; i < size && i < menu.slots.size(); i++) {
            ItemStack stack = menu.getSlot(i).getItem();
            out.add(stack.isEmpty() ? new Item("", "") : new Item(net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(stack.getItem()).getPath(), stack.getHoverName().getString()));
        }
        return out;
    }

    /// True for the menu a place's click leads to (or that menu while the server still fills it).
    private boolean isSpotsMenu(Screen screen) {
        if (zoomSpot == null || !(screen instanceof ContainerScreen chest)) return false;
        if (!Configs.mainConfig.enableMod.get() || !Configs.mainConfig.travelMap.get()) return false;
        if (!dannypx.foe.handler.logic.ConnectionHandler.instance().isOnServer()) return false;
        long now = System.currentTimeMillis();
        ChestMenu menu = chest.getMenu();
        int id = menu.containerId;
        if (id == zoomMenu && screen == zoomScreen) return menuIsEmpty(menu) || spotSlots(items(menu)) != null;
        if (now - zoomChosenAt > 8000L) return false;        // not the menu that click led to
        boolean spots = spotSlots(items(menu)) != null;
        // The menu opens a moment before it is filled: the zoom starts over the empty menu already.
        boolean filling = menuIsEmpty(menu) && now - zoomChosenAt < 2000L;
        if (!spots && !filling) return false;
        zoomMenu = id;
        zoomScreen = screen;
        zoomChosenAt = 0L;          // one click, one spots menu: the next menu isn't taken for it
        zoomStartAt = now;
        return true;
    }

    /// Package-private for tests: how far the zoom has got (0 to 1), easing out.
    static float zoomProgress(long sinceStartMs) {
        float t = Math.max(0f, Math.min(1f, sinceStartMs / (float) ZOOM_MS));
        float inv = 1f - t;
        return 1f - inv * inv * inv;
    }

    /// Package-private for tests: the part of the map shown at zoom `z` around a place, as {x0, y0}
    /// (0-1, the top left corner; the part is 1/z wide and high), kept inside the map.
    static float[] zoomCorner(float spotX, float spotY, float z) {
        float w = 1f / z;
        return new float[]{Math.max(0f, Math.min(1f - w, spotX - w / 2f)), Math.max(0f, Math.min(1f - w, spotY - w / 2f))};
    }

    /// Package-private for tests: where the i-th of n spots sits, in panel units, around the place at
    /// (cx, cy): spread on an oval, the first one straight above, all kept inside the map.
    static int[] spotAt(int i, int n, int cx, int cy) {
        return spotAt(i, n, cx, cy, 74, 46);
    }

    static int[] spotAt(int i, int n, int cx, int cy, int rx0, int ry0) {
        double a = -Math.PI / 2 + i * 2 * Math.PI / Math.max(1, n);
        int rx = n == 1 ? 0 : rx0, ry = n == 1 ? 0 : ry0;
        int x = (int) Math.round(cx + Math.cos(a) * rx), y = (int) Math.round(cy + Math.sin(a) * ry) + (n == 1 ? 0 : 8);
        x = Math.max(PAD + 34, Math.min(PAD + MAP_W - 34, x));
        y = Math.max(TITLE_H + 26, Math.min(TITLE_H + MAP_H - 12, y));
        return new int[]{x, y};
    }

    static final int SPOT_BOX = 8, BACK2_W = 34;
    private static int back2X() { return classicX() - BACK2_W - 5; }

    record SpotView(int slot, ItemStack stack, int x, int y) {}

    //region Favourite spots: a star on each spot picks it; a place with one gets a star that goes straight there

    /// The star, 7 x 7, row by row.
    /// How big the star is: on a spot of the zoomed map, and (smaller, to suit the little markers) on a place.
    static final float SPOT_STAR = 7f, PLACE_STAR = 5f;

    /// The name on a plate fitted to it, above the place and kept inside the map. Laid out in whole screen pixels,
    /// so the plate hugs the letters the same way at every size.
    private void drawPlate(GuiGraphicsExtractor g, Font font, Entry e, int cx, int cy, boolean hot, boolean current) {
        String label = e.spot().label();
        int frame = hot ? HOVER : current ? HERE : 0xFF120C08;
        int k = Math.max(2, Math.round(pixels * 0.45f));          // screen pixels per font pixel
        String pet = petOf(e.spot());
        int pet_ = pet == null ? 0 : petSize(plateRect(0, k, pixels, cx, cy, false)[3]);
        int gap = pet == null ? 0 : petGap(k);
        // a daily mission still to do there: a round green "!" after the name
        boolean daily = dailiesNow.contains(dannypx.foe.helper.FoeLocations.fromName(label));
        int dailyW = daily ? DAILY_GAP * k + 7 * k : 0;
        // at full zoom a place with one spot (the Mediterranean) is that spot: numbered 1 like the others' spots
        Component one = fullZoom() && !style.pois().containsKey(e.spot().key()) ? numbered(1, Component.empty()) : null;
        int oneW = one == null ? 0 : font.width(one);
        int[] r = plateRect(font.width(label) + oneW, k, pixels, cx, cy, false, dailyW + gap + pet_);
        g.pose().pushMatrix();
        g.pose().scale(1f / pixels, 1f / pixels);
        int edge = 1;
        g.fill(r[0] - edge, r[1] - edge, r[0] + r[2] + edge, r[1] + r[3] + edge, frame);
        g.fill(r[0], r[1], r[0] + r[2], r[1] + r[3], 0xF01A120C);
        if (pet != null) {
            // the pet on the right, level with the name, the same room round it as the letters have
            int px = r[0] + r[2] - PLATE_PAD_X - pet_, py = r[1] + (r[3] - pet_ + 1) / 2;
            // a thin "|" between the name and the pet, as tall as the letters, in the name's colour but soft
            int lx = px - DIVIDER_ROOM * k - dividerW(k), ly = r[1] + PLATE_PAD_Y;
            g.fill(lx, ly, lx + dividerW(k), ly + 7 * k, 0x80F2B36A);
            g.blit(net.minecraft.client.renderer.RenderPipelines.GUI_TEXTURED,
                    net.minecraft.resources.Identifier.fromNamespaceAndPath(dannypx.foe.FishOnMCExtras.MOD_ID, "textures/gui/pets/" + pet + "_" + pet_ + ".png"),
                    px, py, 0, 0, pet_, pet_, pet_, pet_, pet_, pet_);
        }
        if (daily) drawDailyBadge(g, r[0] + PLATE_PAD_X + (font.width(label) + oneW - 1) * k + DAILY_GAP * k, r[1] + PLATE_PAD_Y, k);
        g.pose().translate(r[0] + PLATE_PAD_X, r[1] + PLATE_PAD_Y);
        g.pose().scale(k, k);
        if (one != null) g.text(font, one, 0, 0, 0xFFFFFFFF, false);
        g.text(font, colouredLabel(e.stack().getHoverName(), label), oneW, 0, 0xFFFFFFFF, false);
        g.pose().popMatrix();
    }

    /// The room between a name and its daily mission badge, in letter pixels.
    static final int DAILY_GAP = 3;
    /// The daily mission badge: a round green "!", as tall as the letters (7 letter pixels).
    private static final String[] DAILY_BADGE = {
            ".#####.",
            "###.###",
            "###.###",
            "###.###",
            "#######",
            "###.###",
            ".#####.",
    };

    /// The badge at (x, y) in screen pixels, `k` screen pixels to a letter pixel.
    private static void drawDailyBadge(GuiGraphicsExtractor g, int x, int y, int k) {
        for (int row = 0; row < 7; row++) {
            String line = DAILY_BADGE[row];
            int run = -1;
            for (int col = 0; col <= 7; col++) {
                boolean in = col < 7 && line.charAt(col) == '#';
                if (in && run < 0) run = col;
                if (!in && run >= 0) { g.fill(x + run * k, y + row * k, x + col * k, y + (row + 1) * k, 0xFF000000 | DAILY_GREEN); run = -1; }
            }
        }
    }

    /// The places with a daily mission still to do, read once a frame.
    private java.util.Set<dannypx.foe.helper.FoeLocations.Location> dailiesNow = java.util.Set.of();

    /// The pet pictures' sizes (each a square this many pixels, the pet filling it), drawn pixel for pixel so
    /// they're sharp at every map size.
    static final int[] PET_SIZES = {12, 14, 16, 18, 20, 22, 24, 26, 28, 32, 36, 40, 48};

    /// Package-private for tests: the pet's size on a name plate `plateH` screen pixels tall: the largest picture
    /// that leaves a pixel above and below it (so a little taller than the letters).
    static int petSize(int plateH) {
        int best = PET_SIZES[0];
        for (int s : PET_SIZES) if (s <= plateH - 2) best = s;
        return best;
    }

    /// The room either side of the dividing line, in letter pixels: more than a space (the most the crowded labels
    /// round Toledo Bend allow), so it reads
    /// "Kenai River  |  bear".
    static final int DIVIDER_ROOM = 5;

    /// Package-private for tests: the room between the name and its pet: the room, the dividing line, the room.
    static int petGap(int k) {
        return 2 * DIVIDER_ROOM * k + dividerW(k);
    }

    /// Package-private for tests: how thick the dividing line is: a thin line, half a letter's stroke.
    static int dividerW(int k) {
        return Math.max(1, k / 2);
    }

    /// The place's own pet's picture name, when Main settings → "Show each place's pet on the travel map" is on.
    static final boolean PETS_OFF = true;

    private static String petOf(Spot spot) {
        // Off for now: the map shows the places as they were before the pets (the labels just the name).
        if (PETS_OFF) return null;
        if (spot == null || !Configs.mainConfig.travelMapPets.get()) return null;
        dannypx.foe.helper.FoeLocations.Location loc = dannypx.foe.helper.FoeLocations.fromName(spot.label());
        return loc == null || loc.petId == null || loc.petId.isEmpty() ? null : loc.petId;
    }

    /// Package-private for tests: the top left corner of a star `size` across, centred on the bottom right
    /// corner of a box centred at (cx, cy), `half` from its centre to its edge.
    static float[] starAt(int cx, int cy, int half, float size) {
        return new float[]{cx + half - size / 2f, cy + half - size / 2f};
    }

    /// The star's area, a pixel wider all round so it's easy to hit.
    static boolean onStar(int cx, int cy, int half, float size, double x, double y) {
        return Math.abs(x - (cx + half)) <= size / 2f + 1f && Math.abs(y - (cy + half)) <= size / 2f + 1f;
    }

    private static final Map<Integer, boolean[][]> STAR_MASKS = new java.util.HashMap<>();
    static { dannypx.foe.handler.logic.MemoryGuard.register("mapStars", STAR_MASKS::size, STAR_MASKS::clear); }

    /// Package-private for tests: a five-pointed star, point up, `n` screen pixels across: which pixels it covers.
    /// Drawn in whole screen pixels at any size, so its points stay sharp.
    static boolean[][] starMask(int n) {
        return STAR_MASKS.computeIfAbsent(n, k -> {
            boolean[][] m = new boolean[k][k];
            // as big as fits: a star is 1.90 R across and 1.81 R high; chunky points (inner radius 0.44 R) so
            // they hold at small sizes
            double R = k / 1.94, r = R * 0.44, c = k / 2.0, cyc = k / 2.0 + (R - R * 0.809) / 2.0;
            double[] px = new double[10], py = new double[10];
            for (int i = 0; i < 10; i++) {
                double a = -Math.PI / 2 + i * Math.PI / 5, rr = i % 2 == 0 ? R : r;
                px[i] = c + Math.cos(a) * rr; py[i] = cyc + Math.sin(a) * rr;
            }
            // each pixel: filled when most of it is inside (sampled 4 x 4)
            for (int y = 0; y < k; y++) for (int x = 0; x < k; x++) {
                int hits = 0;
                for (int sy = 0; sy < 4; sy++) for (int sx = 0; sx < 4; sx++) {
                    double tx = x + (sx + 0.5) / 4, ty = y + (sy + 0.5) / 4;
                    boolean in = false;
                    for (int i = 0, j = 9; i < 10; j = i++)
                        if ((py[i] > ty) != (py[j] > ty) && tx < (px[j] - px[i]) * (ty - py[i]) / (py[j] - py[i]) + px[i]) in = !in;
                    if (in) hits++;
                }
                m[y][x] = hits >= 6;
            }
            return m;
        });
    }

    /// A star: gold and outlined when `on`; otherwise a muted one (brighter under the mouse). Lit from the top left.
    private void drawStar(GuiGraphicsExtractor g, int cx, int cy, int half, float size, boolean on, boolean hot) {
        int n = Math.max(5, Math.round(size * pixels));
        int x0 = Math.round((cx + half) * pixels - n / 2f), y0 = Math.round((cy + half) * pixels - n / 2f);
        boolean[][] m = starMask(n);
        int light = on ? (hot ? 0xFFFFF6C0 : 0xFFFFD84A) : hot ? 0xFFF6EDD6 : 0xFFA89A80;
        int dark = on ? (hot ? 0xFFF2C64A : 0xFFE09A1C) : hot ? 0xFFD8CCB0 : 0xFF7E715A;
        int edge = Math.max(1, Math.round(pixels / 2f));
        g.pose().pushMatrix();
        g.pose().scale(1f / pixels, 1f / pixels);
        // the outline: the star grown by `edge` all round, dark so it reads on any ground
        for (int y = -edge; y < n + edge; y++) {
            // (the edge starts left of the shape, at a negative x: "none yet" can't be -1)
            int run = Integer.MIN_VALUE;
            for (int x = -edge; x <= n + edge; x++) {
                boolean o = x < n + edge && near(m, x, y, edge);
                if (o && run == Integer.MIN_VALUE) run = x;
                if (!o && run != Integer.MIN_VALUE) { g.fill(x0 + run, y0 + y, x0 + x, y0 + y + 1, 0xFF22160A); run = Integer.MIN_VALUE; }
            }
        }
        // the face: light on the upper left, a shade deeper on the lower right
        for (int y = 0; y < n; y++) {
            int run = -1, col = 0;
            for (int x = 0; x <= n; x++) {
                boolean in = x < n && m[y][x];
                int c = in ? ((x + y < n - 1) ? light : dark) : 0;
                if (run >= 0 && c != col) { g.fill(x0 + run, y0 + y, x0 + x, y0 + y + 1, col); run = -1; }
                if (in && run < 0) { run = x; col = c; }
            }
        }
        g.pose().popMatrix();
    }

    private static boolean near(boolean[][] m, int x, int y, int d) {
        int n = m.length;
        for (int dy = -d; dy <= d; dy++) for (int dx = -d; dx <= d; dx++) {
            int xx = x + dx, yy = y + dy;
            if (xx >= 0 && yy >= 0 && xx < n && yy < n && m[yy][xx] && Math.abs(dx) + Math.abs(dy) <= d + (d > 1 ? 1 : 0)) return true;
        }
        return false;
    }

    /// The spot to pick by itself once the place's spots are up (the star on the whole map), and since when.
    private String autoSpot;
    private long autoSince;

    /// "No favourite there": the first spot in the place's list is picked.
    static final String FIRST_SPOT = "\u0000first";
    private dannypx.foe.helper.FoeLocations.Location travelTo;
    private long travelAt;

    /// Teleports to a place (an event's Teleport button in chat): opens /travel, then goes into the place and to your
    /// favourite spot there, or its first spot when you have none, as the star on the map does.
    public void travelTo(dannypx.foe.helper.FoeLocations.Location place) {
        travelTo(place, null);
    }

    /// The same, to `spot` there (null: your favourite, or its first spot).
    public void travelTo(dannypx.foe.helper.FoeLocations.Location place, String spot) {
        Minecraft mc = Minecraft.getInstance();
        if (place == null || mc.getConnection() == null) return;
        travelTo = place;
        travelSpot = spot;
        travelAt = System.currentTimeMillis();
        silentTravel = true;
        mc.getConnection().sendCommand("travel");
    }

    /// The spot a trip started by FOE+ goes to (null: the favourite there, or the first spot).
    private String travelSpot;
    /// The menus of a trip FOE+ started are never drawn (they'd flash up for a moment).
    private boolean silentTravel;

    /// Whether this screen is one of a FOE+ trip's menus, worked through without being shown.
    public boolean silent(Screen screen) {
        if (!silentTravel) return false;
        boolean going = travelTo != null || autoSpot != null;
        if (!going || System.currentTimeMillis() - travelAt > 10_000L) { silentTravel = false; return false; }
        if (classic() || !Configs.mainConfig.enableMod.get() || !Configs.mainConfig.travelMap.get()) return false;
        return isLocationsMenu(screen) || isSpotsMenu(screen);
    }

    /// The locations menu is up and a teleport is waiting: into its place, and to its spot once that list is up.
    private void travelOnOpen(ContainerScreen chest, Minecraft mc) {
        if (travelTo == null) return;
        if (System.currentTimeMillis() - travelAt > 8000L) { travelTo = null; return; }
        if (mc.gameMode == null || mc.player == null) return;
        for (Entry e : entries(chest)) {
            if (e.spot() == null || dannypx.foe.helper.FoeLocations.fromName(e.spot().label()) != travelTo) continue;
            travelTo = null;
            mc.gameMode.handleContainerInput(chest.getMenu().containerId, e.slot(), 0, ContainerInput.PICKUP, mc.player);
            zoomSpot = e.spot(); zoomChosenAt = System.currentTimeMillis(); zoomMenu = -1;
            String fav = dannypx.foe.handler.logic.TravelFavouritesHandler.instance().get(e.spot().key());
            autoSpot = travelSpot != null ? travelSpot : fav == null || fav.isBlank() ? FIRST_SPOT : fav;
            travelSpot = null;
            autoSince = System.currentTimeMillis(); autoClicked = false;
            return;
        }
    }
    /// Its spot has been clicked: waiting for the teleport.
    private boolean autoClicked;

    private static String spotName(ItemStack stack) {
        return net.minecraft.ChatFormatting.stripFormatting(stack.getHoverName().getString());
    }
    //endregion

    private List<SpotView> spotViews(ChestMenu menu, float z, float[] corner) {
        List<Integer> slots = spotSlots(items(menu));
        List<SpotView> out = new ArrayList<>();
        if (slots == null) return out;
        float[] c = zoomCentre(zoomSpot);
        int cx = PAD + Math.round((c[0] - corner[0]) * z * MAP_W), cy = TITLE_H + Math.round((c[1] - corner[1]) * z * MAP_H);
        int[] r = spread(style.insets().get(zoomSpot.key()), z);
        int rx = r[0], ry = r[1];
        List<int[]> ats = new ArrayList<>();
        for (int i = 0; i < slots.size(); i++) {
            ItemStack stack = menu.getSlot(slots.get(i)).getItem();
            int[] at = poiAt(zoomSpot, stack.getHoverName().getString(), z, corner);
            if (at == null) at = spotAt(i, slots.size(), cx, cy, rx, ry);
            ats.add(new int[]{at[0], at[1]});
        }
        // spots close together on the map are nudged apart, so their boxes and stars never overlap
        separate(ats, SPOT_GAP, PAD + SPOT_BOX + 2, PAD + MAP_W - SPOT_BOX - 6, TITLE_H + SPOT_BOX + 14, TITLE_H + MAP_H - SPOT_BOX - 6);
        for (int i = 0; i < slots.size(); i++)
            out.add(new SpotView(slots.get(i), menu.getSlot(slots.get(i)).getItem(), ats.get(i)[0], ats.get(i)[1]));
        learnSpots(zoomSpot, out);
        return out;
    }

    private void renderSpots(ContainerScreen screen, GuiGraphicsExtractor g, int mouseX, int mouseY) {
        Minecraft mc = Minecraft.getInstance();
        Font font = mc.font;
        if (classic()) {
            drawClassicButton(g, font, screen, mouseX, mouseY);
            return;
        }
        if (autoSpot != null) {
            // Going straight to the favourite: no zoom, it's picked as soon as the place's spots are there,
            // and the map stays as it was until the teleport.
            float z1 = zoomAt(zoomSpot, 1f);
            if (!autoClicked) autoPick(screen, spotViews(screen.getMenu(), z1, cornerAt(zoomSpot, z1)));
            if (autoClicked && System.currentTimeMillis() - autoSince > 6000L) { autoSpot = null; autoClicked = false; }
            if (autoSpot != null) {
                zoomStartAt = System.currentTimeMillis();           // if it falls through, the zoom starts from the top
                if (autoSpot.startsWith(POI)) {
                    // a spot picked all the way in: the map stays just as it was
                    drawZoom(g, screen.width, screen.height, zoomSpot, autoZ, autoCorner, List.of(), mouseX, mouseY, false);
                    return;
                }
                float z0 = zoomAt(zoomSpot, 0f);
                drawZoom(g, screen.width, screen.height, zoomSpot, z0, cornerAt(zoomSpot, z0), List.of(), mouseX, mouseY, false);
                return;
            }
        }
        float progress = zoomProgress(System.currentTimeMillis() - zoomStartAt);
        float z = zoomAt(zoomSpot, progress);
        float[] corner = cornerAt(zoomSpot, z);
        // The spots come up once the map has nearly arrived.
        List<SpotView> views = progress > 0.85f ? spotViews(screen.getMenu(), z, corner) : List.of();
        drawZoom(g, screen.width, screen.height, zoomSpot, z, corner, views, mouseX, mouseY, false);
    }

    /// The star on the whole map was used: once the place's spots are up, its favourite is picked. If it isn't
    /// among them (renamed, gone), the spots stay up to pick from by hand.
    private void autoPick(ContainerScreen screen, List<SpotView> views) {
        Minecraft mc = Minecraft.getInstance();
        if (System.currentTimeMillis() - autoSince > 6000L) { autoSpot = null; return; }
        if (views.isEmpty() || mc.gameMode == null || mc.player == null) return;
        for (SpotView v : views) {
            boolean poi = autoSpot != null && autoSpot.startsWith(POI) && autoSpot.substring(POI.length()).equals(poiKey(zoomSpot, spotName(v.stack())));
            if (poi || FIRST_SPOT.equals(autoSpot) || dannypx.foe.handler.logic.TravelFavouritesHandler.clean(spotName(v.stack())).equals(dannypx.foe.handler.logic.TravelFavouritesHandler.clean(autoSpot))) {
                String name = spotName(v.stack());
                mc.gameMode.handleContainerInput(screen.getMenu().containerId, v.slot(), 0, ContainerInput.PICKUP, mc.player);
                dannypx.foe.handler.logic.MapScanHandler.instance().noteSpot(name);
                dannypx.foe.handler.logic.SpotHandler.instance().noteSpot(name);
                noteTrip(zoomSpot, name);
                onTrip = null;
                autoClicked = true;
                return;
            }
        }
        if (spotSlots(items(screen.getMenu())) != null) autoSpot = null;   // the spots are there, but not that one
    }

    /// The zoomed map itself, with the spots to pick from.
    void drawZoom(GuiGraphicsExtractor g, Screen screen, Spot place, float z, float[] corner, float progress, List<SpotView> views, int mouseX, int mouseY) {
        drawZoom(g, screen.width, screen.height, place, z, corner, views, mouseX, mouseY, false);
    }

    /// `out`: on the way back out to the whole map (its title, its line under the map, no Back button).
    void drawZoom(GuiGraphicsExtractor g, int width, int height, Spot place, float z, float[] corner, List<SpotView> views, int mouseX, int mouseY, boolean out) {
        Font font = Minecraft.getInstance().font;
        layout(width, height);

        g.nextStratum();
        g.fill(0, 0, width, height, 0xC0000000);
        g.pose().pushMatrix();
        g.pose().translate(left, top);
        g.pose().scale(scale, scale);
        g.fill(-2, -2, PANEL_W + 2, PANEL_H + 2, 0xFF120C08);
        g.fill(-1, -1, PANEL_W + 1, PANEL_H + 1, 0xFF5C4129);
        g.fill(0, 0, PANEL_W, PANEL_H, 0xFF2B1D12);
        g.fill(0, 0, PANEL_W, 1, 0xFF7A583A);
        g.fill(0, TITLE_H - 2, PANEL_W, TITLE_H - 1, 0xFF1A110A);
        g.centeredText(font, Component.literal(out ? "TRAVEL MAP" : place.label().toUpperCase(Locale.ROOT)).withStyle(ChatFormatting.BOLD), PANEL_W / 2, 3, 0xFFF2E3C2);
        g.fill(PAD - 1, TITLE_H - 1, PAD + MAP_W + 1, TITLE_H + MAP_H + 1, 0xFF120C08);
        // The part of the picture around the place, stretched over the whole frame.
        drawMap(g, style, corner, z, 0xFFFFFFFF);

        double mx = px(mouseX), my = py(mouseY);
        SpotView hovered = null, starHovered = null;
        for (SpotView v : views) {
            if (!out && onStar(v.x(), v.y(), SPOT_BOX, SPOT_STAR, mx, my)) starHovered = v;
            else if (Math.abs(mx - v.x()) <= SPOT_BOX + 1 && Math.abs(my - v.y()) <= SPOT_BOX + 1) hovered = v;
        }
        if (starHovered != null) hovered = null;
        int k = Math.max(2, Math.round(pixels * 0.45f));
        List<int[]> plates = new ArrayList<>(), blocked = new ArrayList<>();
        for (SpotView v : views) blocked.add(new int[]{(v.x() - SPOT_BOX - 1) * pixels, (v.y() - SPOT_BOX - 1) * pixels, (SPOT_BOX * 2 + 6) * pixels, (SPOT_BOX * 2 + 6) * pixels});
        for (int si = 0; si < views.size(); si++) {
            SpotView v = views.get(si);
            Component nm = numbered(si + 1, v.stack().getHoverName());
            int w = (font.width(nm) - 1) * k + PLATE_PAD_X * 2, h = 7 * k + PLATE_PAD_Y * 2;
            List<int[]> avoid = new ArrayList<>(plates); avoid.addAll(blocked);
            plates.add(labelSpot(avoid, v.x() * pixels, v.y() * pixels, w, h, (SPOT_BOX + 1) * pixels + 3,
                    (PAD + 1) * pixels, (PAD + MAP_W - 1) * pixels, (TITLE_H + 1) * pixels, (TITLE_H + MAP_H - 1) * pixels));
        }
        int vi = 0;
        for (SpotView v : views) {
            int[] plate = plates.get(vi++);
            boolean hot = v == hovered;
            int frame = hot ? 0xFFFFF4D6 : 0xFFF2B33D;
            g.fill(v.x() - SPOT_BOX - 1, v.y() - SPOT_BOX - 1, v.x() + SPOT_BOX + 1, v.y() + SPOT_BOX + 1, frame);
            g.fill(v.x() - SPOT_BOX, v.y() - SPOT_BOX, v.x() + SPOT_BOX, v.y() + SPOT_BOX, hot ? 0xFF4A3524 : 0xFF2B1D12);
            g.item(v.stack(), v.x() - 8, v.y() - 8);
            // Its star: gold on the place's favourite spot.
            g.nextStratum();
            drawStar(g, v.x(), v.y(), SPOT_BOX, SPOT_STAR, dannypx.foe.handler.logic.TravelFavouritesHandler.instance().isFavourite(place.key(), spotName(v.stack())),
                    !out && onStar(v.x(), v.y(), SPOT_BOX, SPOT_STAR, mx, my));
            // Its name on a fitted plate above it, in whole screen pixels: numbered as in the menu (first item 1).
            Component name = numbered(vi, v.stack().getHoverName());
            int x = plate[0], y = plate[1], w = plate[2], h = plate[3];
            g.pose().pushMatrix();
            g.pose().scale(1f / pixels, 1f / pixels);
            g.fill(x - 1, y - 1, x + w + 1, y + h + 1, frame);
            g.fill(x, y, x + w, y + h, 0xF01A120C);
            g.pose().translate(x + PLATE_PAD_X, y + PLATE_PAD_Y);
            g.pose().scale(k, k);
            g.text(font, name, 0, 0, 0xFFFFFFFF, false);
            g.pose().popMatrix();
        }

        float labelScale = k / (float) pixels;
        g.pose().pushMatrix();
        g.pose().translate(PAD + 2, TITLE_H + MAP_H + 6);
        g.pose().scale(labelScale, labelScale);
        String foot = out ? "Left-click: teleport   Right-click: view species"
                : autoSpot != null ? (FIRST_SPOT.equals(autoSpot) ? "Going to its first spot" : autoSpot.startsWith(POI) ? "Going to " + autoLabel : "Going to your favorite: " + autoSpot)
                : "Pick a spot to teleport to   ★ on a spot: make it your favorite";
        g.text(font, Component.literal(foot).withStyle(ChatFormatting.GRAY), 0, 0, 0xFFAAAAAA, false);
        g.pose().popMatrix();
        if (!out) {
            boolean overBack = mx >= back2X() && mx < back2X() + BACK2_W && my >= classicY() && my < classicY() + CLASSIC_H;
            button(g, font, back2X(), classicY(), BACK2_W, CLASSIC_H, "Back", overBack);
        }
        drawViewButton(g, font, mx, my);
        g.pose().popMatrix();

        if (hovered != null && !viewMenuOpen) ItemTooltip.draw(g, font, hovered.stack(), mouseX, mouseY);
        if (starHovered != null && !viewMenuOpen) {
            boolean fav = dannypx.foe.handler.logic.TravelFavouritesHandler.instance().isFavourite(place.key(), spotName(starHovered.stack()));
            g.setTooltipForNextFrame(font, Component.literal(fav ? "\u2605 Your favorite here: click to remove" : "\u2606 Make this your favorite spot here").withStyle(ChatFormatting.GOLD), mouseX, mouseY);
        }
    }

    /// False when the click was the zoomed map's.
    /// The spots' "Return": back to the whole map (it zooms back out at once, over this menu and the one the server
    /// opens next).
    private void goBack(ContainerScreen screen, Minecraft mc) {
        if (mc.gameMode == null || mc.player == null) return;
        ChestMenu menu = screen.getMenu();
        int slot = returnSlot(items(menu));
        if (slot >= 0) {
            mc.gameMode.handleContainerInput(menu.containerId, slot, 0, ContainerInput.PICKUP, mc.player);
            outSpot = zoomSpot;
            outAt = System.currentTimeMillis();
            outMenu = menu.containerId;
            zoomSpot = null;
            zoomMenu = -1;
        }
        click(mc);
    }

    private boolean clickSpots(ContainerScreen screen, MouseButtonEvent event) {
        Minecraft mc = Minecraft.getInstance();
        if (classic()) return classicClick(screen, event, mc);
        layout(screen);
        double mx = px(event.x()), my = py(event.y());
        if (viewClick(mx, my, mc)) return false;
        if (mc.gameMode == null || mc.player == null) return false;
        ChestMenu menu = screen.getMenu();
        if (mx >= back2X() && mx < back2X() + BACK2_W && my >= classicY() && my < classicY() + CLASSIC_H) {
            goBack(screen, mc);
            return false;
        }
        float progress = zoomProgress(System.currentTimeMillis() - zoomStartAt);
        if (progress <= 0.85f) return false;
        float z = zoomAt(zoomSpot, progress);
        int button = dannypx.foe.compat.Mouse.old(event.button());
        List<SpotView> spotList = spotViews(menu, z, cornerAt(zoomSpot, z));
        if (button == 0) for (SpotView v : spotList) {
            if (onStar(v.x(), v.y(), SPOT_BOX, SPOT_STAR, mx, my)) {
                // The star: this spot becomes the place's favourite (or stops being it). No teleport.
                dannypx.foe.handler.logic.TravelFavouritesHandler.instance().toggle(zoomSpot.key(), spotName(v.stack()));
                click(mc);
                return false;
            }
        }
        for (SpotView v : spotList) {
            if (Math.abs(mx - v.x()) <= SPOT_BOX + 1 && Math.abs(my - v.y()) <= SPOT_BOX + 1 && (button == 0 || button == 1)) {
                // Test builds: the map scan notes where this spot lands you (its name read before the click, which
                // can empty the slot).
                String spotName = net.minecraft.ChatFormatting.stripFormatting(v.stack().getHoverName().getString());
                mc.gameMode.handleContainerInput(menu.containerId, v.slot(), button, ContainerInput.PICKUP, mc.player);
                dannypx.foe.handler.logic.MapScanHandler.instance().noteSpot(spotName);
                dannypx.foe.handler.logic.SpotHandler.instance().noteSpot(spotName);
                if (button == 0) noteTrip(zoomSpot, spotName);
                click(mc);
                break;
            }
        }
        return false;
    }
    //endregion

    //region Going back: the map zooms out to the whole map again

    /// How long the zoom back out takes, and the places' fade-in after it.
    static final long OUT_MS = 480L, FADE_MS = 220L;
    private Spot outSpot;
    private long outAt, fadeFrom;
    private int outMenu = -1;

    /// Package-private for tests: how far in the view still is (1 = on the place, 0 = the whole map),
    /// `sinceMs` after Back was clicked. Eases in and out, so it leaves and lands gently.
    static float zoomOutLeft(long sinceMs) {
        float t = Math.max(0f, Math.min(1f, sinceMs / (float) OUT_MS));
        float e = t < 0.5f ? 4f * t * t * t : 1f - (float) Math.pow(-2f * t + 2f, 3) / 2f;
        return 1f - e;
    }

    /// Package-private for tests: how far the places have faded in (0 to 1), `sinceMs` after the zoom out ended.
    static float fadeIn(long sinceMs) {
        return Math.max(0f, Math.min(1f, sinceMs / (float) FADE_MS));
    }

    /// Package-private for tests: whether the zoom back out is over and the map can take over: it has had its
    /// time, and the Locations menu is up and filled.
    static boolean zoomOutDone(long sinceMs, boolean locationsFilled) {
        return sinceMs >= OUT_MS && locationsFilled;
    }

    /// True while Back's zoom out is drawn over this screen: the spots menu it was clicked on (until the server
    /// swaps it), then the Locations menu, empty or filled, until the zoom has landed.
    private boolean zoomingOut(Screen screen) {
        if (outSpot == null) return false;
        long since = System.currentTimeMillis() - outAt;
        boolean plain = classic();
        if (plain || since > 3000L || !Configs.mainConfig.enableMod.get() || !Configs.mainConfig.travelMap.get()
                || !(screen instanceof ContainerScreen chest)) {
            if (plain || since > 3000L || screen != null) outSpot = null;
            return false;
        }
        if (chest.getMenu().containerId == outMenu) return true;
        if (!isLocationsMenu(screen)) { outSpot = null; return false; }    // the server opened something else
        if (zoomOutDone(since, !entries(chest).isEmpty())) {
            outSpot = null;
            fadeFrom = System.currentTimeMillis();
            return false;
        }
        return true;
    }

    private void drawZoomOut(GuiGraphicsExtractor g, int width, int height, int mouseX, int mouseY) {
        float left = zoomOutLeft(System.currentTimeMillis() - outAt);
        float z = zoomAt(outSpot, left);
        drawZoom(g, width, height, outSpot, z, cornerAt(outSpot, z), List.of(), mouseX, mouseY, true);
    }

    /// Should the server close the menu for a moment between the two, the zoom goes on over the game.
    public void renderHud(GuiGraphicsExtractor g) {
        Minecraft mc = Minecraft.getInstance();
        if (outSpot == null || mc.gui.screen() != null) return;
        if (System.currentTimeMillis() - outAt > 1500L) { outSpot = null; return; }
        drawZoomOut(g, g.guiWidth(), g.guiHeight(), -1, -1);
    }
    //endregion

    //region Change view: a button with a small menu of the three views

    static final dannypx.foe.type.MapView[] VIEWS = {dannypx.foe.type.MapView.CLASSIC, dannypx.foe.type.MapView.FANTASY, dannypx.foe.type.MapView.REALISTIC};
    private static final int OPTION_H = 12;
    private boolean viewMenuOpen = false;

    /// Package-private for tests: which option of the menu (0-2) is at (x, y), or -1. The menu hangs from a
    /// button at (bx, by), w by h: above it (`up`, on the map) or below it (on the plain menu).
    static int viewOption(int bx, int by, int w, int h, boolean up, double x, double y) {
        if (x < bx || x >= bx + w) return -1;
        for (int i = 0; i < VIEWS.length; i++) {
            int oy = optionY(by, h, up, i);
            if (y >= oy && y < oy + OPTION_H) return i;
        }
        return -1;
    }

    private static int optionY(int by, int h, boolean up, int i) {
        return up ? by - 2 - (VIEWS.length - i) * OPTION_H : by + h + 2 + i * OPTION_H;
    }

    private void drawViewMenu(GuiGraphicsExtractor g, Font font, int bx, int by, int w, int h, boolean up, double mx, double my) {
        g.nextStratum();
        int top = optionY(by, h, up, 0), bottom = optionY(by, h, up, VIEWS.length - 1) + OPTION_H;
        g.fill(bx - 1, top - 1, bx + w + 1, bottom + 1, 0xFF120C08);
        int hot = viewOption(bx, by, w, h, up, mx, my);
        dannypx.foe.type.MapView now = view();
        for (int i = 0; i < VIEWS.length; i++) {
            int oy = optionY(by, h, up, i);
            boolean chosen = VIEWS[i] == now;
            g.fill(bx, oy, bx + w, oy + OPTION_H, i == hot ? 0xFF5C4129 : chosen ? 0xFF3F2B14 : 0xFF2B1D12);
            if (chosen) g.fill(bx, oy, bx + 2, oy + OPTION_H, 0xFFF2B33D);
            g.pose().pushMatrix();
            float s = 0.75f;
            String text = VIEWS[i].displayName();
            g.pose().translate(bx + (w - font.width(text) * s) / 2f, oy + (OPTION_H - 8 * s) / 2f + 0.5f);
            g.pose().scale(s, s);
            g.text(font, text, 0, 0, chosen ? 0xFFFFD873 : i == hot ? 0xFFFFE9A0 : 0xFFE8D8B8, false);
            g.pose().popMatrix();
        }
    }

    /// The "Change view" button under the map (panel units), with its menu above it when open.
    private void drawViewButton(GuiGraphicsExtractor g, Font font, double mx, double my) {
        boolean over = mx >= classicX() && mx < classicX() + CLASSIC_W && my >= classicY() && my < classicY() + CLASSIC_H;
        button(g, font, classicX(), classicY(), CLASSIC_W, CLASSIC_H, "Change view", over || viewMenuOpen);
        if (viewMenuOpen) drawViewMenu(g, font, classicX(), classicY(), CLASSIC_W, CLASSIC_H, true, mx, my);
    }

    /// The "Change view" button over the server's plain menu (screen pixels), its menu below it.
    private void drawClassicButton(GuiGraphicsExtractor g, Font font, Screen screen, int mouseX, int mouseY) {
        int[] b = backButton(screen);
        boolean hover = mouseX >= b[0] && mouseX < b[0] + BACK_W && mouseY >= b[1] && mouseY < b[1] + BACK_H;
        g.nextStratum();
        button(g, font, b[0], b[1], BACK_W, BACK_H, "Change view", hover || viewMenuOpen);
        if (viewMenuOpen) drawViewMenu(g, font, b[0], b[1], BACK_W, BACK_H, false, mouseX, mouseY);
    }

    /// A click on the map's panel (panel units): true when it was the view button's or its menu's.
    /// While the menu is open, any click closes it (picking the view under it, if any).
    private boolean viewClick(double mx, double my, Minecraft mc) {
        if (viewMenuOpen) {
            int pick = viewOption(classicX(), classicY(), CLASSIC_W, CLASSIC_H, true, mx, my);
            viewMenuOpen = false;
            if (pick >= 0) setView(VIEWS[pick]);
            click(mc);
            return true;
        }
        if (mx >= classicX() && mx < classicX() + CLASSIC_W && my >= classicY() && my < classicY() + CLASSIC_H) {
            viewMenuOpen = true;
            click(mc);
            return true;
        }
        return false;
    }

    /// A click on the server's plain menu: false when it was the view button's or its menu's.
    private boolean classicClick(Screen screen, MouseButtonEvent event, Minecraft mc) {
        int[] b = backButton(screen);
        if (viewMenuOpen) {
            int pick = viewOption(b[0], b[1], BACK_W, BACK_H, false, event.x(), event.y());
            viewMenuOpen = false;
            if (pick >= 0) setView(VIEWS[pick]);
            click(mc);
            return false;
        }
        if (event.x() >= b[0] && event.x() < b[0] + BACK_W && event.y() >= b[1] && event.y() < b[1] + BACK_H) {
            viewMenuOpen = true;
            click(mc);
            return false;
        }
        return true;
    }
    //endregion

    //region Clicks

    /// False when the click was the map's (the menu under it must not get it).
    public boolean allowClick(Screen screen, MouseButtonEvent event) {
        if (zoomingOut(screen)) return false;                  // a moment: the map is on its way back out
        if (!isLocationsMenu(screen)) return !isSpotsMenu(screen) || clickSpots((ContainerScreen) screen, event);
        Minecraft mc = Minecraft.getInstance();
        if (classic()) return classicClick(screen, event, mc);
        layout(screen);
        double mx = px(event.x()), my = py(event.y());
        if (viewClick(mx, my, mc)) return false;
        ContainerScreen chest = (ContainerScreen) screen;
        int button = dannypx.foe.compat.Mouse.old(event.button());
        if (button == 0 && mc.player != null && crewShown()) {
            int cx = spotX(CREW), cy = spotY(CREW);
            if (onMap(cx, cy)) {
                // the star sits on the marker's corner: a little more room round it, so a click on its edge isn't
                // taken for the marker (just /crew home)
                boolean star = crewStar() && onStar(cx, cy, BOX + 1, PLACE_STAR + 2f, mx, my);
                if (star || Math.abs(mx - cx) <= BOX + 1 && Math.abs(my - cy) <= BOX + 1) {
                    click(mc);
                    goToCrew(mc, star);
                    return false;
                }
            }
        }
        if (!poiClick(chest, poiViews(entries(chest)), mx, my, button, mc)) return false;
        if (button == 0 && mc.gameMode != null && mc.player != null) {
            Entry e = favouriteStarAt(entries(chest), mx, my);
            if (e != null) {
                // Straight to the favourite: into the place as usual, and its spot picked once it's up.
                mc.gameMode.handleContainerInput(chest.getMenu().containerId, e.slot(), 0, ContainerInput.PICKUP, mc.player);
                zoomSpot = e.spot(); zoomChosenAt = System.currentTimeMillis(); zoomMenu = -1;
                autoSpot = dannypx.foe.handler.logic.TravelFavouritesHandler.instance().get(e.spot().key());
                noteTrip(e.spot(), autoSpot);
                autoSince = System.currentTimeMillis(); autoClicked = false;
                click(mc);
                return false;
            }
        }
        Entry hit = entryAt(entries(chest), mx, my);
        // zoomed in: a press on the map away from the places starts moving it (drag)
        if (hit == null && button == 0 && freeZ > 1f && mx >= PAD && mx <= PAD + MAP_W && my >= TITLE_H && my <= TITLE_H + MAP_H) {
            dragging = true;
            return false;
        }
        if (hit != null && (button == 0 || button == 1) && mc.gameMode != null && mc.player != null) {
            // The very click the menu would make on that item.
            mc.gameMode.handleContainerInput(chest.getMenu().containerId, hit.slot(), button, ContainerInput.PICKUP, mc.player);
            // A left click on a place leads to its list of spots: the map zooms in on it for that.
            if (button == 0 && hit.spot() != null) {
                zoomSpot = hit.spot(); zoomChosenAt = System.currentTimeMillis(); zoomMenu = -1; autoSpot = null; autoClicked = false;
                // where you're going (the spot picked next, if a list of them comes up, takes its place)
                noteTrip(hit.spot(), null);
            }
            click(mc);
        }
        return false;
    }

    /// Releases and drags are the map's too while it's up.
    public boolean allowOther(Screen screen) {
        return !covers(screen);
    }

    /// Moving the zoomed-in map: held down on it, away from the places.
    private boolean dragging = false;

    /// A drag: while moving the map, it follows the mouse (dx, dy in screen units), kept inside the map's edges.
    public boolean allowDrag(Screen screen, double dx, double dy) {
        if (dragging && isLocationsMenu(screen) && !classic() && freeZ > 1f) {
            layout(screen);
            float w = 1f / freeZ;
            freeCorner = new float[]{
                    Math.max(0f, Math.min(1f - w, freeCorner[0] - (float) (dx / scale / MAP_W / freeZ))),
                    Math.max(0f, Math.min(1f - w, freeCorner[1] - (float) (dy / scale / MAP_H / freeZ)))};
            return false;
        }
        return allowOther(screen);
    }

    /// Letting go: the map stops moving.
    public boolean allowRelease(Screen screen) {
        dragging = false;
        return allowOther(screen);
    }

    //region Your crew island: a marker in the sea at the top right; its star goes on to your personal home
    static final Spot CREW = new Spot("crew island", "Crew Island", 0.915f, 0.10f);
    private static final Identifier CREW_ICON = Identifier.fromNamespaceAndPath(FishOnMCExtras.MOD_ID, "textures/gui/crew_island.png");
    static final int CREW_COLOUR = 0xFFE8B54A;

    private static boolean crewShown() { return Configs.mainConfig.travelMapCrew.get(); }
    private static boolean crewStar() { return Configs.mainConfig.travelMapCrewStar.get(); }

    private void drawCrew(GuiGraphicsExtractor g, Font font, int cx, int cy, boolean hot, boolean starHot) {
        int frame = hot ? HOVER : onCrewIsland ? HERE : 0xFF120C08;
        g.fill(cx - BOX - 1, cy - BOX - 1, cx + BOX + 1, cy + BOX + 1, frame);
        g.fill(cx - BOX, cy - BOX, cx + BOX, cy + BOX, hot ? 0xFF4A3524 : 0xFF2B1D12);
        g.pose().pushMatrix();
        g.pose().translate(cx - 8 * ICON, cy - 8 * ICON);
        g.pose().scale(ICON, ICON);
        g.blit(RenderPipelines.GUI_TEXTURED, CREW_ICON, 0, 0, 0, 0, 16, 16, 16, 16);
        g.pose().popMatrix();
        if (crewStar()) drawStar(g, cx, cy, BOX + 1, PLACE_STAR, true, starHot);
        // its name plate, as a place's
        String label = CREW.label();
        int k = Math.max(2, Math.round(pixels * 0.45f));
        int[] r = plateRect(font.width(label), k, pixels, cx, cy, false);
        g.pose().pushMatrix();
        g.pose().scale(1f / pixels, 1f / pixels);
        g.fill(r[0] - 1, r[1] - 1, r[0] + r[2] + 1, r[1] + r[3] + 1, frame);
        g.fill(r[0], r[1], r[0] + r[2], r[1] + r[3], 0xF01A120C);
        g.pose().translate(r[0] + PLATE_PAD_X, r[1] + PLATE_PAD_Y);
        g.pose().scale(k, k);
        g.text(font, Component.literal(label), 0, 0, CREW_COLOUR, false);
        g.pose().popMatrix();
    }

    /// Going on to your personal home: since when, and the world and place you were in when /crew home was sent.
    private long crewSentAt = 0L, crewLandedAt = 0L;
    private Object crewLevel;
    private net.minecraft.world.phys.Vec3 crewFrom;

    /// The marker: /crew home (to your crew island). Its star: the same, then /crew phome once you've landed on
    /// the island, just as you'd do it yourself.
    private void goToCrew(Minecraft mc, boolean personal) {
        if (mc.player == null || mc.getConnection() == null) return;
        mc.player.closeContainer();
        long now = System.currentTimeMillis();
        if (personal && onCrewIsland) {
            // already on a crew island: straight to your personal home
            crewSentAt = now;
            crewLandedAt = now - CREW_PHOME_AFTER_MS;
            crewTries = 0;
            crewPhomeAt = 0L;
            crewLevel = mc.level;
            crewFrom = mc.player.position();
            return;
        }
        mc.getConnection().sendCommand("crew home");
        crewSentAt = personal ? now : 0L;
        crewLandedAt = 0L;
        crewTries = 0;
        crewPhomeAt = 0L;
        crewLevel = mc.level;
        crewFrom = mc.player.position();
    }

    /// Package-private for tests: how long after landing on the island /crew phome is sent (the island's crew data
    /// loaded first: too soon and the server says "You are not in a crew.").
    static final long CREW_PHOME_AFTER_MS = 4_000L;
    /// Sent too soon all the same ("You are not in a crew." just after it): tried again this long after, up to
    /// this many times in all.
    static final long CREW_RETRY_MS = 3_000L;
    static final int CREW_TRIES = 6;
    /// No move seen this long after /crew home, and the location bar shows the island ("Unincorporated Land"): taken
    /// as there (already on it, or the move was too small to tell). Before, 6s with no move at all was taken as
    /// there: a slow trip to the island then had /crew phome sent on the old server ("That crew command does not
    /// exist!"), and it was never sent again.
    static final long CREW_LAND_GUESS_MS = 6_000L;
    private long crewPhomeAt = 0L;
    private int crewTries = 0;

    private void crewTick(Minecraft mc, long now) {
        if (crewSentAt == 0L) return;
        if (now - crewSentAt > 45_000L) { crewSentAt = 0L; return; }   // never got there (no crew?): left at that
        if (mc.player == null || mc.level == null || mc.getConnection() == null) return;   // between worlds
        if (mc.gui.screen() instanceof net.minecraft.client.gui.screens.LevelLoadingScreen) return;
        if (crewLandedAt == 0L) {
            boolean moved = mc.level != crewLevel || crewFrom == null || mc.player.position().distanceToSqr(crewFrom) > 16 * 16;
            if (moved || onCrewIsland && now - crewSentAt > CREW_LAND_GUESS_MS) { crewLandedAt = now; crewTries = 0; crewPhomeAt = 0L; }
            return;
        }
        if (crewPhomeAt != 0L) {
            // sent: waiting a moment for the server's "not in a crew" before calling it done
            if (now - crewPhomeAt > CREW_RETRY_MS + 1_000L) crewSentAt = 0L;
            return;
        }
        if (now - crewLandedAt < CREW_PHOME_AFTER_MS) return;
        crewPhomeAt = now;
        crewTries++;
        mc.getConnection().sendCommand("crew phome");
        dannypx.foe.handler.logic.LoggerHandler.info("Travel: /crew phome sent (try " + crewTries + ")");
    }

    /// Every chat line: "You are not in a crew." just after FOE+'s /crew phome means the island hadn't loaded your
    /// crew yet: it's sent again a little later.
    public void onChat(String raw) {
        if (raw == null) return;
        String plain = net.minecraft.ChatFormatting.stripFormatting(raw);
        // "CREWS » Teleported to your personal home!" (or the crew's): you're on your crew island now
        if (plain != null) {
            String lower = plain.toLowerCase(Locale.ROOT);
            // the server's own line only (no player's chat: "Name: ...")
            if (lower.startsWith("crews") && lower.contains("teleported to") && !plain.contains(": ")) {
                noteIsland(Minecraft.getInstance(), System.currentTimeMillis());
                // FOE+'s /crew home got you there: /crew phome follows after the usual wait
                if (crewSentAt != 0L && crewLandedAt == 0L) { crewLandedAt = System.currentTimeMillis(); crewTries = 0; crewPhomeAt = 0L; }
            }
        }
        if (crewSentAt == 0L || crewPhomeAt == 0L) return;
        String text = plain;
        if (text == null) return;
        String l = text.toLowerCase(Locale.ROOT);
        // sent too soon: the island hadn't loaded your crew, the instance was busy, or you weren't on it yet (the
        // fishing server has no /crew phome: "That crew command does not exist!")
        if (!l.contains("you are not in a crew") && !l.contains("still loading") && !l.startsWith("wait ")
                && !l.contains("crew command does not exist") && !l.contains("try again soon")) return;
        long now = System.currentTimeMillis();
        if (now - crewPhomeAt > CREW_RETRY_MS + 1_000L) return;
        if (crewTries >= CREW_TRIES) { crewSentAt = 0L; return; }
        crewPhomeAt = 0L;
        if (l.contains("crew command does not exist") && !onCrewIsland) {
            // not on the island yet after all: wait for the real landing, then the usual wait
            crewLandedAt = 0L;
            crewLevel = Minecraft.getInstance().level;
            crewFrom = Minecraft.getInstance().player == null ? null : Minecraft.getInstance().player.position();
            return;
        }
        // tried again once this long has passed since landing
        crewLandedAt = now - CREW_PHOME_AFTER_MS + CREW_RETRY_MS;
    }

    /// Whether you're on your crew island: told by the server ("Teleported to your personal home!") or its location
    /// bar ("Unincorporated Land"); over once you're moved to another world.
    private boolean onCrewIsland = false;
    private Object islandLevel;
    private long islandSince;

    public boolean onCrewIsland() { return onCrewIsland; }

    /// The location bar as it was when you got to the island (it can still name where you came from).
    private String islandBar = "";

    /// The map's place the location bar names (by its label, lower case), or null.
    static String placeIn(String bar) {
        if (bar == null) return null;
        for (Spot sp : SPOTS) {
            String l = sp.label().toLowerCase(Locale.ROOT);
            if (!l.isEmpty() && bar.contains(l)) return l;
        }
        return null;
    }

    private void noteIsland(Minecraft mc, long now) {
        onCrewIsland = true;
        islandLevel = mc == null ? null : mc.level;
        islandSince = now;
        islandBar = BossEventHandler.instance().getLocation().getString().toLowerCase(Locale.ROOT);
    }

    private void islandTick(Minecraft mc, long now) {
        if (mc.player == null || mc.level == null) return;              // between worlds
        String bar = BossEventHandler.instance().getLocation().getString().toLowerCase(Locale.ROOT);
        if (bar.contains("unincorporated")) { if (!onCrewIsland || islandLevel != mc.level) noteIsland(mc, now); return; }
        if (!onCrewIsland) return;
        // the bar names a place again, other than the one it showed on arrival: you've gone there
        String nowAt = placeIn(bar);
        if (now - islandSince > 5_000L && nowAt != null && !nowAt.equals(placeIn(islandBar))) { onCrewIsland = false; return; }
        if (mc.level == islandLevel) return;
        // another world: still the trip there (the server's line can come just before it moves you), or you've left
        if (now - islandSince < 15_000L) islandLevel = mc.level;
        else onCrewIsland = false;
    }
    //endregion

    private static void click(Minecraft mc) {
        mc.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0f));
    }
    //endregion
}
