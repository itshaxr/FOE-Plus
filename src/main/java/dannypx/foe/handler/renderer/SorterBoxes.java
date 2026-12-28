package dannypx.foe.handler.renderer;

import dannypx.foe.handler.logic.VaultSortHandler;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.network.chat.Component;

import java.util.List;

/**
 * The Sort panel beside a container (the Personal Vault and chests), left of it: Bait / Pets / Armor tabs, and the
 * chosen kind's sort buttons two to a row (the vault adds Save Layout). Shift-click any sort for the reverse order.
 * The tab you picked stays picked for the next chest.
 */
public final class SorterBoxes {
    private SorterBoxes() {}

    /// The panel: as wide as two sort buttons, and as tall as its most buttons (Pets: three rows) so it never jumps.
    static final int W = 118, PAD = 4, TAB_H = 13, BTN_W = 54, BTN_H = 14, STEP = 17;
    private static final String[] TABS = {"Bait", "Pets", "Armor"};

    /// The tab shown (0 Bait, 1 Pets, 2 Armor).
    private static int tab = 0;

    /// Adds the panel for a container {@code rows} rows tall (centred on screen, like vanilla);
    /// {@code what} is how the tooltips call it ("page" for the vault, "chest").
    public static void add(List<AbstractWidget> widgets, int rows, String what) {
        add(widgets, rows, what, 0);
    }

    /// The tackle box's: baits only (nothing else goes in it), so no tabs. Its picture starts 24 above the menu's own
    /// top (the server's font draws it with ascent 37), and the panel lines up with that.
    public static void addTackleBox(List<AbstractWidget> widgets, int rows) {
        add(widgets, rows, BOX, -24);
    }

    private static final String BOX = "tackle box";

    private static void add(List<AbstractWidget> widgets, int rows, String what, int up) {
        boolean box = what.equals(BOX);
        Minecraft mc = Minecraft.getInstance();
        int left = mc.getWindow().getGuiScaledWidth() / 2 - 88;
        int top = mc.getWindow().getGuiScaledHeight() / 2 - (114 + rows * 18) / 2 + up;
        int x = left - 4 - W;
        String these = "this " + what + "'s";
        boolean vault = what.equals("page");
        String hint = box ? "Shift-click a sort for the reverse order. B keeps your saved layout."
                : vault ? "Shift-click a sort for the reverse order. Saved layouts are kept per page."
                : "Shift-click a sort for the reverse order.";
        int tabY = top + dannypx.foe.screens.widget.SortPanelWidget.HEAD + 5;
        int by = box ? tabY : tabY + TAB_H + 5;
        var panel = new dannypx.foe.screens.widget.SortPanelWidget(x, top, W, 40, Component.literal(box ? "SORT BAIT" : "SORT"), hint, 30);
        widgets.add(panel);

        // each kind's buttons, two to a row; only the chosen tab's are shown
        @SuppressWarnings("unchecked")
        List<Button>[] sets = new List[]{new java.util.ArrayList<Button>(), new java.util.ArrayList<Button>(), new java.util.ArrayList<Button>()};
        sets[0].add(bait("⇅ Amount", VaultSortHandler.Mode.AMOUNT,
                "Sort " + these + " baits by amount, most first.\nShift-click: fewest first.\nPets and other items stay put.\nThe bait sorter (B) keeps this order.", 0, 0));
        sets[0].add(bait("⇅ Rarity", VaultSortHandler.Mode.RARITY,
                "Sort " + these + " baits by rarity, rarest first.\nShift-click: most common first.\nPets and other items stay put.\nThe bait sorter (B) keeps this order.", 0, 0));
        sets[0].add(bait("⇅ Name", VaultSortHandler.Mode.NAME,
                "Sort " + these + " baits by name, grouped by kind\n(every Crankbait together), A to Z.\nShift-click: Z to A.\nPets and other items stay put.\nThe bait sorter (B) keeps this order.", 0, 0));
        sets[1].add(pet("⇅ Percent", VaultSortHandler.Mode.PERCENT,
                "Sort " + these + " pets by percent, highest first.\nShift-click: lowest first.\nBaits and other items stay put.", 0, 0));
        sets[1].add(pet("⇅ Luck", VaultSortHandler.Mode.LUCK,
                "Sort " + these + " pets by luck (climate and\nlocation together), highest first.\nShift-click: lowest first.\nBaits and other items stay put.", 0, 0));
        sets[1].add(pet("⇅ Scale", VaultSortHandler.Mode.SCALE,
                "Sort " + these + " pets by scale (climate and\nlocation together), highest first.\nShift-click: lowest first.\nBaits and other items stay put.", 0, 0));
        sets[1].add(pet("⇅ Rarity", VaultSortHandler.Mode.RARITY,
                "Sort " + these + " pets by rarity, rarest first\n(same rarity: highest percent first).\nShift-click: most common first.\nBaits and other items stay put.", 0, 0));
        sets[1].add(pet("⇅ Name", VaultSortHandler.Mode.NAME,
                "Sort " + these + " pets by name, A to Z.\nShift-click: Z to A.\nBaits and other items stay put.", 0, 0));
        sets[2].add(armor("⇅ Percent", VaultSortHandler.Mode.PERCENT,
                "Sort " + these + " armor by quality %, highest first.\nShift-click: lowest first.\nEverything else stays put.", 0, 0));
        sets[2].add(armor("⇅ Rarity", VaultSortHandler.Mode.RARITY,
                "Sort " + these + " armor by rarity, rarest first\n(same rarity: highest quality first).\nShift-click: most common first.\nEverything else stays put.", 0, 0));
        sets[2].add(armor("⇅ Climate", VaultSortHandler.Mode.CLIMATE,
                "Sort " + these + " armor by climate, A to Z\n(same climate: highest quality first).\nShift-click: Z to A.\nEverything else stays put.", 0, 0));
        sets[2].add(armor("⇅ Rolls", VaultSortHandler.Mode.ROLLS,
                "Sort " + these + " armor by its rolled bonuses,\nadded up (+8% and +9.5% count 17.5),\nbest first.\nShift-click: lowest first.\nEverything else stays put.", 0, 0));
        // which way sorted items fill the page: along each row, or down each column (one switch for all three)
        List<Button> flows = new java.util.ArrayList<>();
        for (List<Button> set : sets) {
            var flow = new dannypx.foe.screens.widget.FlatButton(0, 0, BTN_W, BTN_H, flowLabel(), dannypx.foe.screens.widget.FlatButton.Look.SORT, b -> {
                var cfg = dannypx.foe.config.Configs.keyBindConfig;
                cfg.baitSortTopToBottom.accept(!cfg.baitSortTopToBottom.get());
                cfg.save();
                for (Button f : flows) f.setMessage(flowLabel());
            });
            flow.setTooltip(Tooltip.create(Component.literal("Which way sorted items fill the page:\n→ Rows: along each row, left to right\n↓ Columns: down each column, top to bottom\nClick to switch. Used by the sort buttons and the bait sorter (B).")));
            flows.add(flow);
            set.add(flow);
        }
        for (List<Button> set : sets) {
            for (int i = 0; i < set.size(); i++) {
                set.get(i).setRectangle(BTN_W, BTN_H, x + PAD + (i % 2) * (BTN_W + 2), by + (i / 2) * STEP);
            }
        }

        if (box) {
            sets[1].clear();
            sets[2].clear();
        }

        // the tabs: the chosen one green, the others show their kind's buttons
        dannypx.foe.screens.widget.FlatButton[] saveRef = new dannypx.foe.screens.widget.FlatButton[1];
        dannypx.foe.screens.widget.FlatButton[] tabs = new dannypx.foe.screens.widget.FlatButton[TABS.length];
        int tabW = (W - 2 * PAD - 2 * 2) / 3;
        for (int t = 0; t < TABS.length && !box; t++) {
            final int which = t;
            tabs[t] = new dannypx.foe.screens.widget.FlatButton(x + PAD + t * (tabW + 2), tabY, tabW, TAB_H, Component.literal(TABS[t]),
                    dannypx.foe.screens.widget.FlatButton.Look.TAB, b -> {
                tab = which;
                show(tab, tabs, sets, panel, saveRef[0], top, by, hint);
            });
            widgets.add(tabs[t]);
        }
        for (List<Button> set : sets) widgets.addAll(set);

        if (vault || box) {
            var save = new dannypx.foe.screens.widget.FlatButton(x + PAD, by, W - 2 * PAD, BTN_H, Component.literal("Save layout"),
                    dannypx.foe.screens.widget.FlatButton.Look.SAVE,
                    b -> dannypx.foe.handler.logic.VaultLayoutHandler.saveOrForget(Minecraft.getInstance().hasShiftDown()));
            save.setTooltip(Tooltip.create(Component.literal((box ? "Save the tackle box" : "Save this page") + " as it is now: from then on\nthe bait sorter (B) puts every item back in\nthe slot you saved it in, until you use\none of the sort buttons.\nShift-click: forget " + (box ? "its" : "this page's") + " layout.")));
            widgets.add(save);
            saveRef[0] = save;
        }
        show(box ? 0 : tab, tabs, sets, panel, saveRef[0], top, by, hint);
    }

    /// Shows the chosen tab's buttons, the tab itself green; Save Layout and the hint go right under them.
    private static void show(int tab, dannypx.foe.screens.widget.FlatButton[] tabs, List<Button>[] sets,
                             dannypx.foe.screens.widget.SortPanelWidget panel, Button save, int top, int by, String hint) {
        for (int t = 0; t < tabs.length; t++) {
            boolean on = t == tab;
            if (tabs[t] != null) tabs[t].setLook(on ? dannypx.foe.screens.widget.FlatButton.Look.TAB_ON : dannypx.foe.screens.widget.FlatButton.Look.TAB);
            for (Button b : sets[t]) b.visible = on;
        }
        int rows = (sets[tab].size() + 1) / 2;
        int y = by + rows * STEP;
        if (save != null) { save.setY(y + 1); y += BTN_H + 5; }
        int hintTop = y + 2 - top;
        panel.layout(hintTop, hintTop + dannypx.foe.screens.widget.SortPanelWidget.hintHeight(hint, W));
    }

    private static Component flowLabel() {
        return Component.literal(dannypx.foe.config.Configs.keyBindConfig.baitSortTopToBottom.get() ? "↓ Columns" : "→ Rows");
    }

    private static Button armor(String label, VaultSortHandler.Mode mode, String tooltip, int x, int y) {
        var b = new dannypx.foe.screens.widget.FlatButton(x, y, BTN_W, BTN_H, Component.literal(label), dannypx.foe.screens.widget.FlatButton.Look.SORT,
                btn -> VaultSortHandler.sortArmor(mode, Minecraft.getInstance().hasShiftDown()));
        b.setTooltip(Tooltip.create(Component.literal(tooltip)));
        return b;
    }

    private static Button bait(String label, VaultSortHandler.Mode mode, String tooltip, int x, int y) {
        var b = new dannypx.foe.screens.widget.FlatButton(x, y, BTN_W, BTN_H, Component.literal(label), dannypx.foe.screens.widget.FlatButton.Look.SORT,
                btn -> VaultSortHandler.sort(mode, Minecraft.getInstance().hasShiftDown()));
        b.setTooltip(Tooltip.create(Component.literal(tooltip)));
        return b;
    }

    private static Button pet(String label, VaultSortHandler.Mode mode, String tooltip, int x, int y) {
        var b = new dannypx.foe.screens.widget.FlatButton(x, y, BTN_W, BTN_H, Component.literal(label), dannypx.foe.screens.widget.FlatButton.Look.SORT,
                btn -> VaultSortHandler.sortPets(mode, Minecraft.getInstance().hasShiftDown()));
        b.setTooltip(Tooltip.create(Component.literal(tooltip)));
        return b;
    }
}
