package dannypx.foe.handler.renderer;

import dannypx.foe.config.Configs;
import dannypx.foe.handler.ScreenHandler;
import dannypx.foe.handler.logic.LoadingHandler;
import dannypx.foe.handler.logic.SearchHandler;
import dannypx.foe.search.editbox.SearchBarEditBox;
import dannypx.foe.type.tuple.Pair;
import net.fabricmc.fabric.api.client.screen.v1.Screens;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

public class TackleBoxScreenRenderHandler extends ScreenHandler {
    private static TackleBoxScreenRenderHandler INSTANCE = new TackleBoxScreenRenderHandler();

    public static TackleBoxScreenRenderHandler instance() {
        if (INSTANCE == null) {
            INSTANCE = new TackleBoxScreenRenderHandler();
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
                        minecraft.getWindow().getGuiScaledWidth() / 2 - 80,
                        minecraft.getWindow().getGuiScaledHeight() / 2 - 143,
                        160,
                        20
                );
                widgets.add(searchBarWidget);
            }
            // the Sort panel beside it, as on the vault and chests: only the bait sorts, with its own Save layout
            if (screen instanceof net.minecraft.client.gui.screens.inventory.ContainerScreen box) {
                SorterBoxes.addTackleBox(widgets, box.getMenu().getRowCount());
            }

            widgets.forEach(Screens.getWidgets(screen)::add);
        }
    }

    @Override
    public void render(Screen screen, GuiGraphicsExtractor guiGraphics, int mouseX, int mouseY, float tickDelta) {
        super.render(screen, guiGraphics, mouseX, mouseY, tickDelta);

        if(searchBarWidget != null) searchBarWidget.renderHelp(guiGraphics, mouseX, mouseY, tickDelta);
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
