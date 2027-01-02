package dannypx.foe.handler.renderer;

import dannypx.foe.FishOnMCExtras;
import dannypx.foe.handler.Handler;
import dannypx.foe.handler.fetch.LocalPlayerHandler;
import dannypx.foe.handler.fetch.ScoreboardHandler;
import dannypx.foe.handler.logic.ConnectionHandler;
import dannypx.foe.handler.logic.LoadingHandler;
import dannypx.foe.handler.logic.LoggerHandler;
import dannypx.foe.handler.fetch.HitResultHandler;
import dannypx.foe.handler.store.CustomHudDataHandler;
import dannypx.foe.handler.store.CustomHudIconDataHandler;
import dannypx.foe.helper.GuiGraphicsHelper;
import dannypx.foe.item.TagObject;
import dannypx.foe.item.ValidateItem;
import dannypx.foe.config.Configs;
import dannypx.foe.screens.element.*;
import dannypx.foe.type.StringStyle;
import dannypx.foe.type.tuple.Pair;
import dannypx.foe.screens.element.hud.*;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipComponent;
import net.minecraft.client.gui.screens.inventory.tooltip.DefaultTooltipPositioner;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Util;
import net.minecraft.world.item.ItemStack;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

public class HudRenderHandler extends Handler {
    private static HudRenderHandler INSTANCE = new HudRenderHandler();

    public static HudRenderHandler instance() {
        if (INSTANCE == null) {
            INSTANCE = new HudRenderHandler();
        }
        return INSTANCE;
    }

    //region Fields
    List<Pair<String, Element>> elements = new ArrayList<>();
    List<Pair<String, Element>> customHudElements = new ArrayList<>();
    //endregion

    //region Methods
    public void initializeHudRenderer() {
        registerElements();
    }

    public void tick() {
        if(CustomHudDataHandler.instance().needsRenderUpdate || CustomHudIconDataHandler.instance().needsRenderUpdate) {
            customHudElements.clear();
            CustomHudDataHandler.instance().getCustomHudData().customHudRawDataList.forEach((key, hud) -> {
                LoggerHandler.info("Register Custom Element: " + key);
                customHudElements.add(Pair.of(key, new CustomHudElement(hud, Component.literal(key))));
            });

            CustomHudIconDataHandler.instance().getCustomHudIconData().customHudIconDataList.forEach((key, icon) -> {
                LoggerHandler.info("Register Custom Icon Element: " + key);
                customHudElements.add(Pair.of(key, new CustomHudIconElement(icon, Component.literal(key))));
            });

            CustomHudDataHandler.instance().needsRenderUpdate = false;
            CustomHudIconDataHandler.instance().needsRenderUpdate = false;
        }
    }

    private void registerElements() {
        if(elements.isEmpty()) {
            // FOE top bar first so everything else draws over it
            elements.add(Pair.of("top_bar", new TopBarElement()));
            // the FOE-R HUD Style's profile, pet and location boxes (in place of the top bar; drawn only with that style)
            elements.add(Pair.of("profile_box", new dannypx.foe.screens.element.hud.ProfileElement()));
            elements.add(Pair.of("pet_box", new dannypx.foe.screens.element.hud.PetElement()));
            elements.add(Pair.of("location_box", new dannypx.foe.screens.element.hud.LocationElement()));
            elements.add(Pair.of("notifier_hud", new NotifierElement()));
            // The wrong-gear warning claims its spot first: it always stays exactly where you put
            // it, whatever its size, and the other panels make room while it is showing.
            elements.add(Pair.of("gear_warning", new GearWarningPanelElement()));
            elements.add(Pair.of("inventory_warning", new dannypx.foe.screens.element.hud.InventoryWarningPanelElement()));
            // Event / cryptid alerts also keep their spot.
            elements.add(Pair.of("alert_panel", new AlertPanelElement()));
            // FOE-style info panels (ported from FOECollab)
            elements.add(Pair.of("contest_panel", new ContestPanelElement()));
            elements.add(Pair.of("daily_quest_panel", new DailyQuestPanelElement()));
            elements.add(Pair.of("stats_panel", new StatsPanelElement()));
            elements.add(Pair.of("quest_panel", new QuestPanelElement()));
            elements.add(Pair.of("catch_popup", new CatchPopupElement()));
            elements.add(Pair.of("pet_popup", new dannypx.foe.screens.element.hud.PetPopupElement()));
            elements.add(Pair.of("pet_panel", new PetPanelElement()));
            elements.add(Pair.of("bait_panel", new BaitPanelElement()));
            elements.add(Pair.of("luck_scale_panel", new LuckScalePanelElement()));
            elements.add(Pair.of("power_panel", new dannypx.foe.screens.element.hud.PowerPanelElement()));
            elements.add(Pair.of("timers_panel", new dannypx.foe.screens.element.hud.TimersPanelElement()));
            elements.add(Pair.of("community_panel", new dannypx.foe.screens.element.hud.CommunityPanelElement()));
            elements.add(Pair.of("crew_panel", new dannypx.foe.screens.element.hud.CrewPanelElement()));
            elements.add(Pair.of("events_panel", new dannypx.foe.screens.element.hud.EventsPanelElement()));
            elements.add(Pair.of("mini_event_panel", new dannypx.foe.screens.element.hud.MiniEventPanelElement()));
            elements.add(Pair.of("season_event_panel", new dannypx.foe.screens.element.hud.SeasonEventPanelElement()));
            elements.add(Pair.of("candy_cane_panel", new dannypx.foe.screens.element.hud.CandyCanePanelElement()));
            elements.add(Pair.of("session_stats_panel", new dannypx.foe.screens.element.hud.SessionStatsPanelElement()));
            elements.add(Pair.of("chummer_panel", new dannypx.foe.screens.element.hud.ChummerPanelElement()));
            elements.add(Pair.of("fps_panel", new dannypx.foe.screens.element.hud.FpsPanelElement()));
            elements.add(Pair.of("instance_panel", new dannypx.foe.screens.element.hud.InstancePanelElement()));
            elements.add(Pair.of("last_caught_panel", new dannypx.foe.screens.element.hud.LastCaughtPanelElement()));
            elements.add(Pair.of("equipment_bar", new EquipmentBarElement()));
            elements.add(Pair.of("debug_field_hud", new _DebugField()));
        }


        LoggerHandler.info("Register Elements");
        HudElementRegistry.attachElementAfter(VanillaHudElements.CROSSHAIR, Identifier.fromNamespaceAndPath(FishOnMCExtras.MOD_ID, "foer_hud_foreground"), (guiGraphics, deltaTracker) -> {
            dannypx.foe.handler.logic.FoeProfiler.frame();
            dannypx.foe.screens.element.hud.HudHover.newFrame();
            // each HUD on its own layer (no part of one under another and part over), the last one clicked in the
            // mover on top
            List<Pair<String, Element>> order = new ArrayList<>(elements);
            order.sort(java.util.Comparator.comparingLong(e -> dannypx.foe.screens.widget.MovableBoxWidget.raisedOf(e.value2())));
            // the HUD mover and editor show the HUDs themselves: not a second time under them
            boolean editing = editing();
            order.forEach(element -> {
                if (!Configs.mainConfig.enableMod.get() || editing && (!"top_bar".equals(element.value1()) || looking())) return;
                long p = dannypx.foe.handler.logic.FoeProfiler.mark();
                guiGraphics.nextStratum();
                dannypx.foe.helper.Safe.draw("hud " + element.value1(), guiGraphics, () -> element.value2().render(guiGraphics));
                dannypx.foe.handler.logic.FoeProfiler.end("hud " + element.value1(), p);
            });

            long p = dannypx.foe.handler.logic.FoeProfiler.mark();
            if (Configs.mainConfig.enableMod.get() && !editing) this.render(guiGraphics);
            dannypx.foe.handler.logic.FoeProfiler.end("hud custom HUDs", p);
            p = dannypx.foe.handler.logic.FoeProfiler.mark();
            if (Configs.mainConfig.enableMod.get() && dannypx.foe.handler.logic.ConnectionHandler.instance().isOnServer())
                dannypx.foe.helper.Safe.draw("hud catch ring", guiGraphics, () -> CatchRing.render(guiGraphics));
            if (Configs.mainConfig.enableMod.get())
                dannypx.foe.helper.Safe.draw("hud big catch", guiGraphics, () -> BigCatchMoment.render(guiGraphics));
            if (Configs.mainConfig.enableMod.get())
                dannypx.foe.helper.Safe.draw("hud variant pulse", guiGraphics, () -> VariantPulse.render(guiGraphics));
            if (Configs.mainConfig.enableMod.get() && dannypx.foe.handler.logic.ConnectionHandler.instance().isOnServer())
                dannypx.foe.helper.Safe.draw("hud quest warning", guiGraphics, () -> QuestWarning.render(guiGraphics));
            // FOE+'s travel map, should the server close its menu for a moment while it zooms back out.
            if (Configs.mainConfig.enableMod.get()) dannypx.foe.helper.Safe.draw("hud travel map", guiGraphics, () -> TravelMapHandler.instance().renderHud(guiGraphics));
            dannypx.foe.helper.Safe.draw("hud map scan", guiGraphics, () -> dannypx.foe.handler.logic.MapScanHandler.instance().renderHud(guiGraphics));
            dannypx.foe.handler.logic.FoeProfiler.end("hud catch ring, maps", p);
        });

        // no crosshair in the middle of the HUD being edited
        HudElementRegistry.replaceElement(VanillaHudElements.CROSSHAIR, vanilla -> (guiGraphics, deltaTracker) -> {
            if (!editing() && !(net.minecraft.client.Minecraft.getInstance().gui.screen() instanceof dannypx.foe.screens.HudPresetsScreen)) vanilla.extractRenderState(guiGraphics, deltaTracker);
        });

        // the FOE-R HUD Style's bottom bar, in place of the game's hotbar
        HudElementRegistry.replaceElement(VanillaHudElements.HOTBAR, vanilla -> (guiGraphics, deltaTracker) -> {
            if (dannypx.foe.screens.MoveElementScreen.showsHotbar()) return;
            boolean ours = false;
            try {
                ours = dannypx.foe.screens.element.hud.FoeRHotbar.active();
            } catch (RuntimeException e) {
                // the game's own then
            }
            if (ours) dannypx.foe.helper.Safe.draw("hud foe-r bottom bar", guiGraphics, () -> dannypx.foe.screens.element.hud.FoeRHotbar.render(guiGraphics));
            // the foe+ style: the game's hotbar, moved and sized when you've done that
            else if (Configs.mainConfig.enableMod.get() && dannypx.foe.screens.element.hud.GameHotbar.changed())
                dannypx.foe.screens.element.hud.GameHotbar.around(guiGraphics, () -> vanilla.extractRenderState(guiGraphics, deltaTracker));
            else vanilla.extractRenderState(guiGraphics, deltaTracker);
        });

        LoggerHandler.info("Register Priority Elements");
        HudElementRegistry.attachElementAfter(VanillaHudElements.EXPERIENCE_LEVEL, Identifier.fromNamespaceAndPath(FishOnMCExtras.MOD_ID, "foer_hud_priority"), (guiGraphics, deltaTracker) -> {
            long p = dannypx.foe.handler.logic.FoeProfiler.mark();
            if (Configs.mainConfig.enableMod.get()) dannypx.foe.helper.Safe.draw("hud tooltip, loading", guiGraphics, () -> this.renderAfterSubtitles(guiGraphics));
            dannypx.foe.handler.logic.FoeProfiler.end("hud tooltip, loading", p);
        });
    }

    /// Someone's setup is being looked at over the game: it has a top bar of its own.
    private static boolean looking() {
        return net.minecraft.client.Minecraft.getInstance().gui.screen() instanceof dannypx.foe.screens.SetupLookScreen;
    }

    private static boolean editing() {
        Screen open = net.minecraft.client.Minecraft.getInstance().gui.screen();
        return open instanceof dannypx.foe.screens.MoveElementScreen || open instanceof dannypx.foe.screens.HudEditorScreen
                || open instanceof dannypx.foe.screens.SetupLookScreen;
    }

    private void render(GuiGraphicsExtractor guiGraphics) {
        customHudElements.forEach(element -> dannypx.foe.helper.Safe.draw("custom hud " + element.value1(), guiGraphics, () -> element.value2().render(guiGraphics)));
    }

    private void renderAfterSubtitles(GuiGraphicsExtractor guiGraphics) {
        this.renderTooltip(guiGraphics);

        if((!LoadingHandler.instance().isLoadingDone()
                || ScoreboardHandler.instance().isNoScoreboard()
                || !ScoreboardHandler.instance().getLevel().getString().trim().equals(String.valueOf(LocalPlayerHandler.instance().getExperienceLevel()))) &&
                ConnectionHandler.instance().isOnServer()
        ) this.renderLoading(guiGraphics);

//        if(LoadingHandler.instance().isLoadingDone()) {
//            int posX = minecraft.getWindow().getGuiScaledWidth() / 2 - 200;
//            int posY = minecraft.getWindow().getGuiScaledHeight() / 2;
//
//            GuiGraphicsHelper.drawString(guiGraphics, minecraft.font, Component.literal("Test"), posX, posY, StringStyle.SHADOW);
//
//            List<PlaceholderResult> results = List.of(
//                    PlaceholderHandlerV2.instance().resolve("%test.segment_first% %test.segment_first%"),
//                    PlaceholderHandlerV2.instance().resolve("&7fps&8: &e%player.fps%"),
//                    PlaceholderHandlerV2.instance().resolve("&7x&8: &e%player.pos.x% &8/ &7y&8: &e%player.pos.y% &8/ &7z&8: &e%player.pos.z%"),
//                    PlaceholderHandlerV2.instance().resolve("%boss_bar.location% | %boss_bar.sub_location%"),
//                    PlaceholderHandlerV2.instance().resolve("%expression.(<expression.(<player.fps>*10)>*10)%")
//            );
//
//            AtomicInteger line = new AtomicInteger(0);
//            for (PlaceholderResult result : results) {
//                GuiGraphicsHelper.drawString(guiGraphics, minecraft.font,
//                        Component.empty().append(result.success() + " " + result.errors().size() + ": ").append(result.text()),
//                        posX, posY + (minecraft.font.lineHeight + 2) * line.incrementAndGet(), StringStyle.SHADOW
//                );
//            }
//        }
    }

    private void renderLoading(GuiGraphicsExtractor guiGraphics) {
        long time = System.currentTimeMillis();
        int dotCount = (int)((time / 1000) % 4);

        Component loadingComponent = Component.literal("Loading FOE+" + ".".repeat(dotCount));

        GuiGraphicsHelper.drawString(guiGraphics, minecraft.font, loadingComponent,
                minecraft.getWindow().getGuiScaledWidth() - minecraft.font.width(loadingComponent) - 8,
                minecraft.getWindow().getGuiScaledHeight() - minecraft.font.lineHeight - 8,
                StringStyle.SHADOW, StringStyle.MIDDLE, StringStyle.SMALL_CAPS
        );
    }

    private void renderTooltip(GuiGraphicsExtractor guiGraphics) {
        if (Configs.mainConfig.enableMod.get()
                && LoadingHandler.instance().isLoadingDone()
                && HitResultHandler.instance().getItemFrameItem() != ItemStack.EMPTY) {
            Pair<Boolean, TagObject> validatedItem = ValidateItem.isServerItem(HitResultHandler.instance().getItemFrameItem(), true);
            if (validatedItem.value1()) {
                int itemX = Minecraft.getInstance().getWindow().getGuiScaledWidth() / 2;
                int itemY = Minecraft.getInstance().getWindow().getGuiScaledHeight() / 2;
                ItemStack itemStack = validatedItem.value2().getItemStack();

                List<Component> tooltipComponents = Screen.getTooltipFromItem(minecraft, itemStack);
                List<ClientTooltipComponent> clientTooltipComponents = tooltipComponents.stream()
                        .map(Component::getVisualOrderText)
                        .map(ClientTooltipComponent::create)
                        .collect(Util.toMutableList());
                itemStack.getTooltipImage()
                        .ifPresent(tooltipComponent ->
                                clientTooltipComponents.add(clientTooltipComponents.isEmpty() ? 0 : 1, ClientTooltipComponent.create(tooltipComponent))
                        );

                guiGraphics.tooltip(minecraft.font, clientTooltipComponents, itemX, itemY, DefaultTooltipPositioner.INSTANCE, itemStack.get(DataComponents.TOOLTIP_STYLE), true);
            }
        }
    }
    //endregion

    //region Dev
    /// Field, Pair<Value, Tooltip>
    @Override
    protected Map<String, Pair<MutableComponent, MutableComponent>> _getFields() {
        return Map.of(

        );
    }
    //endregion
}
