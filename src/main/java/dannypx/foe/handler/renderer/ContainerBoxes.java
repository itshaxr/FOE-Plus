package dannypx.foe.handler.renderer;

import dannypx.foe.config.Configs;
import dannypx.foe.handler.fetch.GenericContainerScreenHandler;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.ContainerScreen;

/**
 * The boxes FOE+ puts beside a menu: what the fish in a chest or the Personal Vault are worth, what the bait in a menu
 * is worth (a baitbox's Package, a chest or the vault; not the auction house or shops) and what the pets in a chest or
 * the vault are worth on your pet price sheet. Drawn as part of the menu,
 * before its tooltip, so the tooltip goes over them.
 */
public final class ContainerBoxes {
    private ContainerBoxes() {}

    /// Package-private for tests: which boxes a menu titled `title` gets: {fish value, sorters on the right}.
    /// Whether the menu open now is one you move your own things in and out of: a chest, your vault or a trade.
    /// (A pet that comes into your inventory from one is yours already, never a new pet.)
    public static boolean storageOpen() {
        var mc = net.minecraft.client.Minecraft.getInstance();
        if (!(mc.gui.screen() instanceof AbstractContainerScreen<?> screen)) return false;
        String title = screen.getTitle().getString();
        return which(title, screen instanceof ContainerScreen)[1] || TradeValueBox.partner(title) != null;
    }

    static boolean[] which(String title, boolean chestMenu) {
        boolean chest = chestMenu && GenericContainerScreenHandler.STORAGE_SCREEN_CONTAINER.equals(title);
        boolean vault = chestMenu && title.startsWith(GenericContainerScreenHandler.PERSONAL_VAULT_SCREEN_CONTAINER);
        return new boolean[]{chest, chest || vault};
    }

    // The panel's sections, worked out again only when the menu changes (the server's state number for it moves
    // with every change) or a quarter second has passed: reading every slot each frame is too much for a full vault.
    private static net.minecraft.world.inventory.AbstractContainerMenu cachedMenu;
    private static int cachedState = -1;
    private static long cachedAt;
    private static boolean cachedPkg;
    private static java.util.List<ValuePanel.Section> cached = java.util.List.of();

    /// Lets go of the last menu read (it holds on to the world you've left).
    public static void forget() {
        cachedMenu = null;
        cached = java.util.List.of();
    }

    private static java.util.List<ValuePanel.Section> sections(AbstractContainerScreen<?> screen, boolean[] w, boolean pkg) {
        var menu = screen.getMenu();
        long now = System.currentTimeMillis();
        if (menu == cachedMenu && menu.getStateId() == cachedState && pkg == cachedPkg && now - cachedAt < 250) return cached;
        // one Value panel right of the menu: the fish (a chest or the vault), the bait (a baitbox's Package, a chest or
        // the vault; not the auction house, shops or other menus), the shards, amulets, cryptid items and chummers,
        // and the pets (a chest or the vault)
        java.util.List<ValuePanel.Section> sections = new java.util.ArrayList<>();
        if (w[1] && FishValueBox.shown(screen)) sections.add(ValuePanel.fish(FishValueBox.count(screen), w[0] ? "Chest" : "Vault"));
        if (w[1] || pkg) {
            ValuePanel.Section bait = ValuePanel.bait(dannypx.foe.handler.logic.BaitboxHandler.baitIn(menu),
                    dannypx.foe.handler.logic.BaitboxHandler.worthIn(menu));
            if (bait != null) sections.add(bait);
        }
        if (w[1] && Configs.inventoryScreenConfig.showItemValue.get()) {
            ValuePanel.Section items = ValuePanel.items(menu);
            if (items != null) sections.add(items);
        }
        if (w[1] && Configs.inventoryScreenConfig.showPetValue.get()) {
            ValuePanel.Section pets = ValuePanel.pets(ValuePanel.petsIn(menu));
            if (pets != null) sections.add(pets);
        }
        cachedMenu = menu;
        cachedState = menu.getStateId();
        cachedPkg = pkg;
        cachedAt = now;
        cached = sections;
        return sections;
    }

    public static void draw(AbstractContainerScreen<?> screen, GuiGraphicsExtractor g) {
        if (!Configs.mainConfig.enableMod.get()) return;
        if (screen instanceof net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen
                || screen instanceof net.minecraft.client.gui.screens.inventory.InventoryScreen) return;
        TradeValueBox.render(g, screen);
        boolean[] w = which(screen.getTitle().getString(), screen instanceof ContainerScreen);
        boolean pkg = dannypx.foe.handler.logic.BaitboxHandler.instance().packageOpen(screen);
        java.util.List<ValuePanel.Section> sections = sections(screen, w, pkg);
        if (sections.isEmpty()) return;
        var pos = (dannypx.foe.mixin.accessor.ContainerScreenPosAccessor) screen;
        ValuePanel.draw(g, pos.foe$leftPos() + pos.foe$imageWidth() + 4, pos.foe$topPos(),
                net.minecraft.network.chat.Component.literal(pkg ? "Package Value" : "Value"), sections);
    }
}
