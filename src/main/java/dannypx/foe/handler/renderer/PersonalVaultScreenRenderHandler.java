package dannypx.foe.handler.renderer;

import dannypx.foe.handler.ScreenHandler;
import dannypx.foe.handler.logic.LoadingHandler;
import dannypx.foe.handler.logic.SearchHandler;
import dannypx.foe.handler.logic.VaultSortHandler;
import dannypx.foe.search.editbox.SearchBarEditBox;
import dannypx.foe.type.tuple.Pair;
import dannypx.foe.config.Configs;
import net.fabricmc.fabric.api.client.screen.v1.Screens;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.ContainerScreen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.item.Items;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

public class PersonalVaultScreenRenderHandler extends ScreenHandler {
    private static PersonalVaultScreenRenderHandler INSTANCE = new PersonalVaultScreenRenderHandler();

    public static PersonalVaultScreenRenderHandler instance() {
        if (INSTANCE == null) {
            INSTANCE = new PersonalVaultScreenRenderHandler();
        }
        return INSTANCE;
    }

    //region Fields
    SearchBarEditBox searchBarWidget;
    //endregion

    //region Methods
    public void init(Screen screen) {
        SearchHandler.instance().setFocused(false);
        SearchHandler.instance().setOnScreen(true);
        this.initWidgets(screen);
    }

    private void initWidgets(Screen screen) {
        if(LoadingHandler.instance().isLoadingDone()
                && Configs.mainConfig.enableMod.get()
        ) {
            List<AbstractWidget> widgets = new ArrayList<>();
            if (Configs.inventoryScreenConfig.showSearchBar.get()) {
                searchBarWidget = SearchHandler.getSearchBar(
                        minecraft.getWindow().getGuiScaledWidth() / 2 - 88,
                        minecraft.getWindow().getGuiScaledHeight() / 2 - 133,
                        176,
                        20
                );
                widgets.add(searchBarWidget);
            }

            // Page buttons 1-7 under the vault, ported from FOECollab's PersonalVaultScreenHandler.
            int currentPage = getCurrentPage(screen);
            int buttonSize = 22 + 1;
            for (int i = 1; i <= 7; i++) {
                final int page = i;
                boolean isCurrent = page == currentPage;
                Component label = isCurrent
                        ? Component.literal("" + page).withStyle(ChatFormatting.BOLD, ChatFormatting.GOLD)
                        : Component.literal("" + page).withStyle(ChatFormatting.BOLD);
                Button button = Button.builder(label, b -> {
                            if (minecraft.player != null) minecraft.player.connection.sendCommand("pv " + page);
                        })
                        .bounds(minecraft.getWindow().getGuiScaledWidth() / 2 - 22 / 2 - buttonSize * 4 + buttonSize * page,
                                minecraft.getWindow().getGuiScaledHeight() / 2 + 111,
                                22, 20)
                        .tooltip(Tooltip.create(pageTooltip(page)))
                        .build();
                button.active = !isCurrent;
                widgets.add(button);
            }

            // Bait Sorter (left of the vault) and Pet Sorter (right), each in a small titled box (FOE+).
            SorterBoxes.add(widgets, 6, "page");

            widgets.forEach(Screens.getWidgets(screen)::add);
        }
    }

    private static int getCurrentPage(Screen screen) {
        String title = screen.getTitle().getString();
        try {
            return Integer.parseInt(title.substring(title.lastIndexOf('#') + 1).trim());
        } catch (NumberFormatException | IndexOutOfBoundsException e) {
            return -1;
        }
    }

    private static Component pageTooltip(int page) {
        // The server's rank badges (resource pack glyphs), the same ones shown in chat and tab.
        String[] rankBadges = {"", "", "\uF032", "\uF031", "\uF030", "\uF029", "\uF028", "\uF028"}; // angler, sailor, mariner, captain, admiral
        MutableComponent tooltip = Component.literal("Page " + page).withStyle(ChatFormatting.BOLD, ChatFormatting.WHITE);
        if (page > 1) {
            tooltip.append(Component.literal("\n\nRequires at least ").withStyle(ChatFormatting.WHITE, ChatFormatting.ITALIC))
                    .append(Component.literal(rankBadges[page]).withStyle(Style.EMPTY.withColor(ChatFormatting.WHITE).withBold(false).withItalic(false)));
        }
        return tooltip;
    }

    @Override
    public void render(Screen screen, GuiGraphicsExtractor guiGraphics, int mouseX, int mouseY, float tickDelta) {
        super.render(screen, guiGraphics, mouseX, mouseY, tickDelta);

        if(searchBarWidget != null) searchBarWidget.renderHelp(guiGraphics, mouseX, mouseY, tickDelta);
    }

    public boolean checkMouseScroll(Screen screen, double mouseX, double mouseY, double horizontalAmount, double verticalAmount, boolean consumed) {
        if(screen instanceof ContainerScreen containerScreen && Configs.keyBindConfig.scrollWheelScrolling.get()) {
            int syncId = containerScreen.getMenu().containerId;
            int moveSlot = -1;

            if(verticalAmount > 0) moveSlot = 46;
            else if (verticalAmount < 0) moveSlot = 52;

            if(moveSlot != -1
                    && !containerScreen.getMenu().getSlot(moveSlot).getItem().isEmpty()
                    && containerScreen.getMenu().getSlot(moveSlot).getItem().getItem() == Items.GUNPOWDER
                    && minecraft.gameMode != null
            ) {
                minecraft.gameMode.handleContainerInput(
                        syncId,
                        moveSlot,
                        0,
                        ContainerInput.PICKUP,
                        minecraft.player
                );
            }
        }
        return false;
    }

    public boolean checkMouseClick(Screen screen, MouseButtonEvent context, boolean consumed) {
        boolean over = searchBarWidget != null && searchBarWidget.isMouseOver(context.x(), context.y());
        if (searchBarWidget != null) searchBarWidget.setFocused(over);
        SearchHandler.instance().setFocused(over);

        return consumed;
    }

    public void onClose(Screen screen) {
        screen.setFocused(null);
        Screens.getWidgets(screen).remove(searchBarWidget);
        SearchHandler.instance().setFocused(false);
        SearchHandler.instance().setOnScreen(false);
        searchBarWidget = null;
    }
    //endregion

    //region Dev
    /// Field, Pair<Value, Tooltip>
    @Override
    protected Map<String, Pair<MutableComponent, MutableComponent>> _getFields() {
        return Map.of(
                "key", Pair.of(Component.literal("value"), Component.empty())
        );
    }
    //endregion
}
