package dannypx.foe.handler.fetch;

import dannypx.foe.handler.Handler;
import dannypx.foe.handler.logic.CodeExecuterHandler;
import dannypx.foe.handler.logic.EventHandler;
import dannypx.foe.handler.logic.InventoryHandler;
import dannypx.foe.handler.renderer.InventoryScreenRenderHandler;
import dannypx.foe.type.tuple.Pair;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenMouseEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.ContainerScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;

import java.util.Map;

public class ScreenHander extends Handler {
    private static ScreenHander INSTANCE = new ScreenHander();

    public static ScreenHander instance() {
        if (INSTANCE == null) {
            INSTANCE = new ScreenHander();
        }
        return INSTANCE;
    }

    //region Fields
    private Component lastScreen = Component.empty();

    public Component getLastScreen() {
        return lastScreen;
    }
    //endregion

    //region Methods
    public void onAfterInitScreen(Minecraft minecraft, Screen screen, int scaledWidth, int scaledHeight) {
        // the HUD's hover tooltips (the contest's other baits), over chat and any screen the HUD shows under
        ScreenEvents.afterExtract(screen).register(dannypx.foe.helper.SafeScreen.render("ScreenHander:41", (s, g, mx, my, d) -> dannypx.foe.screens.element.hud.HudHover.render(g, mx, my)));
        // the Social HUD's names scroll under the mouse wheel while chat is open
        if (screen instanceof net.minecraft.client.gui.screens.ChatScreen chat) {
            ScreenMouseEvents.allowMouseScroll(chat).register((s, mx, my, h, v) -> {
                try {
                    if (dannypx.foe.screens.element.hud.HudHover.onScroll(mx, my, v)) return false;
                    return !dannypx.foe.screens.element.hud.CrewPanelElement.onScroll(mx, my, v);
                } catch (Throwable t) {
                    return true;
                }
            });
        }
        if(screen instanceof InventoryScreen inventoryScreen) {
            InventoryScreenRenderHandler.instance().init(inventoryScreen);
            ScreenMouseEvents.afterMouseScroll(inventoryScreen).register(dannypx.foe.helper.SafeScreen.scroll("ScreenHander:44", InventoryScreenRenderHandler.instance()::onMouseScrolled));
            ScreenMouseEvents.afterMouseClick(inventoryScreen).register(dannypx.foe.helper.SafeScreen.click("ScreenHander:45", InventoryScreenRenderHandler.instance()::onMouseClicked));
            ScreenMouseEvents.allowMouseClick(inventoryScreen).register(dannypx.foe.helper.SafeScreen.allowClick("ScreenHander:calc click", InventoryScreenRenderHandler.instance()::allowClick));
            net.fabricmc.fabric.api.client.screen.v1.ScreenKeyboardEvents.allowKeyPress(inventoryScreen).register((s, event) ->
                    dannypx.foe.helper.Safe.get("ScreenHander:calc key", () -> InventoryScreenRenderHandler.instance().allowKey(s, event), true));
            ScreenEvents.remove(inventoryScreen).register(dannypx.foe.helper.SafeScreen.remove("ScreenHander:46", InventoryScreenRenderHandler.instance()::onClose));
        } else if(screen instanceof ContainerScreen genericContainerScreen) {
            GenericContainerScreenHandler.instance().init(genericContainerScreen);
            ScreenEvents.afterExtract(screen).register(dannypx.foe.helper.SafeScreen.render("ScreenHander:49", (s, g, mx, my, d) -> {
                long _p = dannypx.foe.handler.logic.FoeProfiler.mark();
                GenericContainerScreenHandler.instance().render(s, g, mx, my, d);
                dannypx.foe.handler.logic.FoeProfiler.end("screen menu boxes", _p);
            }));
            // FOE+'s travel map over the Locations menu (/tt)
            var travelMap = dannypx.foe.handler.renderer.TravelMapHandler.instance();
            ScreenEvents.afterExtract(screen).register(dannypx.foe.helper.SafeScreen.render("ScreenHander:56", travelMap::render));
            // the mouse wheel zooms the travel map
            ScreenMouseEvents.allowMouseScroll(screen).register((s, mx, my, h, v) ->
                    dannypx.foe.helper.Safe.get("travel map scroll", () -> travelMap.allowScroll(s, mx, my, v), true));
            ScreenEvents.afterExtract(screen).register(dannypx.foe.helper.SafeScreen.render("ScreenHander:57", (s, g, mx, my, d) -> {
                long _p = dannypx.foe.handler.logic.FoeProfiler.mark();
                MenuDumpHandler.instance().look(s);
                dannypx.foe.helper.Safe.run("comp page", () -> dannypx.foe.handler.logic.CompSyncHandler.instance().look(s));
                dannypx.foe.handler.logic.FoeProfiler.end("screen menu dump", _p);
            }));
            // right-click an empty quest slot: start the same kind of quest
            // the Restart panel beside the quest menu (drawn before the tooltip; its click before the quest click)
            ScreenMouseEvents.allowMouseClick(screen).register(dannypx.foe.helper.SafeScreen.allowClick("ScreenHander:quest panel click", dannypx.foe.handler.renderer.QuestRestartPanel::allowClick));
            ScreenMouseEvents.allowMouseClick(screen).register(dannypx.foe.helper.SafeScreen.allowClick("ScreenHander:quest start", dannypx.foe.handler.logic.QuestQuickStart::allowClick));
            // FOE+'s presets panel over the Fishing Presets menu
            var presetsPanel = dannypx.foe.handler.renderer.PresetsPanelHandler.instance();
            ScreenEvents.afterExtract(screen).register(dannypx.foe.helper.SafeScreen.render("ScreenHander:64", presetsPanel::render));
            ScreenMouseEvents.allowMouseClick(screen).register(dannypx.foe.helper.SafeScreen.allowClick("ScreenHander:65", presetsPanel::allowClick));
            ScreenMouseEvents.allowMouseRelease(screen).register(dannypx.foe.helper.SafeScreen.allowRelease("ScreenHander:66", (s, event) -> presetsPanel.allowOther(s, event.x(), event.y())));
            ScreenMouseEvents.allowMouseDrag(screen).register(dannypx.foe.helper.SafeScreen.allowDrag("ScreenHander:67", (s, event, dx, dy) -> presetsPanel.allowOther(s, event.x(), event.y())));
            // FOE+'s trade screen over the trade menu
            var trade = dannypx.foe.handler.renderer.TradeScreen.instance();
            ScreenEvents.afterExtract(screen).register(dannypx.foe.helper.SafeScreen.render("ScreenHander:trade", trade::render));
            ScreenEvents.afterExtract(screen).register(dannypx.foe.helper.SafeScreen.render("ScreenHander:trade look", trade::renderLook));
            ScreenMouseEvents.allowMouseClick(screen).register(dannypx.foe.helper.SafeScreen.allowClick("ScreenHander:trade click", trade::allowClick));
            ScreenMouseEvents.allowMouseRelease(screen).register(dannypx.foe.helper.SafeScreen.allowRelease("ScreenHander:trade release", (s, event) -> trade.allowOther(s, event.x(), event.y())));
            ScreenMouseEvents.allowMouseDrag(screen).register(dannypx.foe.helper.SafeScreen.allowDrag("ScreenHander:trade drag", (s, event, dx, dy) -> trade.allowOther(s, event.x(), event.y())));
            ScreenMouseEvents.allowMouseClick(screen).register(dannypx.foe.helper.SafeScreen.allowClick("ScreenHander:68", travelMap::allowClick));
            ScreenMouseEvents.allowMouseRelease(screen).register(dannypx.foe.helper.SafeScreen.allowRelease("ScreenHander:69", (s, event) -> travelMap.allowRelease(s)));
            ScreenMouseEvents.allowMouseDrag(screen).register(dannypx.foe.helper.SafeScreen.allowDrag("ScreenHander:70", (s, event, dx, dy) -> travelMap.allowDrag(s, dx, dy)));
        } else if (screen instanceof net.minecraft.client.gui.screens.inventory.AnvilScreen) {
            // FOE+'s money box over the trade's "Your offer:" anvil
            var offer = dannypx.foe.handler.renderer.MoneyOfferScreen.instance();
            dannypx.foe.helper.Safe.run("ScreenHander:offer init", () -> offer.init(screen));
            ScreenEvents.afterExtract(screen).register(dannypx.foe.helper.SafeScreen.render("ScreenHander:offer", offer::render));
            ScreenMouseEvents.allowMouseClick(screen).register(dannypx.foe.helper.SafeScreen.allowClick("ScreenHander:offer click", offer::allowClick));
            ScreenMouseEvents.allowMouseRelease(screen).register(dannypx.foe.helper.SafeScreen.allowRelease("ScreenHander:offer release", (s, event) -> offer.allowOther(s)));
            ScreenMouseEvents.allowMouseDrag(screen).register(dannypx.foe.helper.SafeScreen.allowDrag("ScreenHander:offer drag", (s, event, dx, dy) -> offer.allowOther(s)));
            net.fabricmc.fabric.api.client.screen.v1.ScreenKeyboardEvents.allowKeyPress(screen).register((s, event) ->
                    dannypx.foe.helper.Safe.get("ScreenHander:offer key", () -> offer.allowKey(s, event), true));
        }

        this.dispatchLastScreen(screen.getTitle());
        ScreenEvents.remove(screen).register(dannypx.foe.helper.SafeScreen.remove("ScreenHander:74", this::onRemoveScreen));
    }

    public void dispatchLastScreen(Component lastScreen) {
        CodeExecuterHandler.runLater(3, () -> {
            this.lastScreen = lastScreen;
            EventHandler.instance().onScreenOpen();
        });
    }

    private void onRemoveScreen(Screen screen) {
        InventoryHandler.instance().trackFishOffSide();
        EventHandler.instance().onScreenClose();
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
