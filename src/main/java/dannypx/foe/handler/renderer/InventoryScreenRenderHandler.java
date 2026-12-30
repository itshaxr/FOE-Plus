package dannypx.foe.handler.renderer;

import dannypx.foe.handler.ScreenHandler;
import dannypx.foe.handler.logic.LoadingHandler;
import dannypx.foe.handler.store.ConstantDataHandler;
import dannypx.foe.handler.store.CustomButtonDataHandler;
import dannypx.foe.handler.store.StatsDataHandler;
import dannypx.foe.helper.GuiGraphicsHelper;
import dannypx.foe.helper.TextHelper;
import dannypx.foe.screens.PlayerHatEditorScreen;
import dannypx.foe.screens.RodEditorScreen;
import dannypx.foe.screens.widget.SmallButtonBuilder;
import dannypx.foe.type.StringStyle;
import dannypx.foe.type.tuple.Pair;
import dannypx.foe.config.Configs;
import dannypx.foe.screens.CustomButtonMakerScreen;
import dannypx.foe.screens.MainScreen;
import dannypx.foe.screens.element.*;
import dannypx.foe.screens.interfaces.ScreenConstants;
import dannypx.foe.screens.widget.StatListWidget;
import net.fabricmc.fabric.api.client.screen.v1.Screens;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.util.CommonColors;
import java.util.*;

public class InventoryScreenRenderHandler extends ScreenHandler {
    private static InventoryScreenRenderHandler INSTANCE = new InventoryScreenRenderHandler();

    public static InventoryScreenRenderHandler instance() {
        if (INSTANCE == null) {
            INSTANCE = new InventoryScreenRenderHandler();
        }
        return INSTANCE;
    }

    //region Fields
    private final Font font = minecraft.font;

    List<Pair<String, Element>> elements = new ArrayList<>();
    List<AbstractWidget> widgets = new ArrayList<>();

    AbstractWidget buttonMenuToggle;
    dannypx.foe.search.editbox.SearchBarEditBox searchBar;
    AbstractWidget addFriendButton;
    AbstractWidget offlineButton;
    AbstractWidget buttonMenuEditor;
    List<AbstractWidget> buttons = new ArrayList<>();
    Pair<String, Element> buttonBox;
    final int buttonsPerRow = 8;
    int buttonBoxRows = 0;
    int buttonSize = 18;
    int buttonSizeAndPadding = 20;

    private StatListWidget statList;
    private final int STAT_WIDTH = 160;

    private final int INVENTORY_TRANSLATION = 94;
    private final int INVENTORY_TOP = 83;
    private final int INVENTORY_HEIGHT = 166;
    //endregion

    //region Methods
    /// Lets go of the last inventory's buttons (they hold on to it, and to the world you've left). Made anew with the next.
    public void forget() {
        widgets.clear();
        buttons.clear();
        buttonMenuToggle = null;
        buttonMenuEditor = null;
        addFriendButton = null;
        offlineButton = null;
    }

    /// The buttons and boxes need nothing the load scan finds, so they're there from the first time the inventory
    /// opens on the server, not only once loading is done.
    private static boolean ready() {
        return LoadingHandler.instance().isLoadingDone() || dannypx.foe.handler.logic.ConnectionHandler.instance().isOnServer();
    }

    public void init(Screen screen) {
        buttonBoxRows = (CustomButtonDataHandler.instance().getCustomButtonData().buttonList.getOrDefault(CustomButtonDataHandler.CustomButtonDataModel.INVENTORY_SCREEN, Pair.of(new ArrayList<>(), false)).value1().size() + buttonsPerRow - 1) / buttonsPerRow;

        this.initWidgets(screen);
        this.initElements();
    }

    public void render(Screen screen, GuiGraphicsExtractor guiGraphics, int mouseX, int mouseY, float tickDelta) {
        if(ready()
                && Configs.mainConfig.enableMod.get()
        ) {
            this.renderButtonHelp(guiGraphics, true, false);

            elements.forEach(element -> element.value2().render(guiGraphics));
            // the Stats tab on the inventory's right edge, and its stats when open
            InventoryStatsTab.render(guiGraphics, font, invRight(), invTop(), INVENTORY_HEIGHT,
                    minecraft.getWindow().getGuiScaledWidth(), mouseX, mouseY);
            // the calculator's tab under it, and the calculator when open
            InventoryCalculator.render(guiGraphics, font, invRight(), invTop(), minecraft.getWindow().getGuiScaledWidth(), mouseX, mouseY);
            this.renderButtonBoxString(guiGraphics);
            if(Configs.inventoryScreenConfig.showMoonTimer.get()) this.renderMoonTimer(guiGraphics);
            // No help box here (unlike the Personal Vault): it's too big to fit anywhere around
            // the inventory without covering it.
        }
    }

    /// Clicking the search bar focuses it; clicking anywhere else lets go of it.
    private int invRight() {
        return minecraft.getWindow().getGuiScaledWidth() / 2 + 88;
    }

    private int invTop() {
        return minecraft.getWindow().getGuiScaledHeight() / 2 - INVENTORY_TOP;
    }

    /// The calculator's tab and keys take their clicks before the inventory does (none reaches a slot or drops an item).
    public boolean allowClick(Screen screen, net.minecraft.client.input.MouseButtonEvent context) {
        if (!ready() || !Configs.mainConfig.enableMod.get()) return true;
        return !InventoryCalculator.click(context.x(), context.y(), invRight(), invTop(), minecraft.getWindow().getGuiScaledWidth());
    }

    /// While the calculator is open, the keys it knows are typed into it (not the search bar's, while that's in use).
    public boolean allowKey(Screen screen, net.minecraft.client.input.KeyEvent event) {
        if (!ready() || !Configs.mainConfig.enableMod.get() || dannypx.foe.handler.logic.SearchHandler.instance().isFocused()) return true;
        return !InventoryCalculator.key(event.key(), event.modifiers());
    }

    public boolean onMouseClicked(Screen screen, net.minecraft.client.input.MouseButtonEvent context, boolean consumed) {
        if (ready() && Configs.mainConfig.enableMod.get() && InventoryStatsTab.click(context.x(), context.y(), invRight(), invTop())) return true;
        boolean over = searchBar != null && searchBar.isMouseOver(context.x(), context.y());
        if(searchBar != null) searchBar.setFocused(over);
        // while it has focus, keys are for typing (E, number keys and the like don't act on the inventory)
        dannypx.foe.handler.logic.SearchHandler.instance().setFocused(over);
        return consumed;
    }

    public void onClose(Screen screen) {
        if(searchBar == null) return;
        Screens.getWidgets(screen).remove(searchBar);
        dannypx.foe.handler.logic.SearchHandler.instance().setFocused(false);
        dannypx.foe.handler.logic.SearchHandler.instance().setOnScreen(false);
        searchBar = null;
    }

    /// The Timers & Crew box left of the inventory (moon timer from FOECollab's MoonTimerWidget).
    private void renderMoonTimer(GuiGraphicsExtractor guiGraphics) {
        int right = minecraft.getWindow().getGuiScaledWidth() / 2 - 88 - 4;
        int top = minecraft.getWindow().getGuiScaledHeight() / 2 - INVENTORY_TOP;
        int maxBottom = minecraft.getWindow().getGuiScaledHeight() / 2 + INVENTORY_TOP + 2;
        TimersCrewBox.render(guiGraphics, font, right, top, maxBottom, addFriendButton, offlineButton);
    }

    private void renderButtonBoxString(GuiGraphicsExtractor guiGraphics) {
        if(CustomButtonDataHandler.instance().getCustomButtonData().buttonList.getOrDefault(CustomButtonDataHandler.CustomButtonDataModel.INVENTORY_SCREEN, Pair.of(new ArrayList<>(), false)).value2()
                && buttonBoxRows == 0
        ) {
            guiGraphics.centeredText(font, Component.literal("You have no custom buttons").withStyle(ChatFormatting.ITALIC, ChatFormatting.GRAY),
                    minecraft.getWindow().getGuiScaledWidth() / 2,
                    minecraft.getWindow().getGuiScaledHeight() / 2 + INVENTORY_HEIGHT / 2 + 8 - font.lineHeight / 2,
                    CommonColors.WHITE);
        }
    }

    private void renderStatBoxHeaderString(GuiGraphicsExtractor guiGraphics) {
        Component headerText = Component.literal("Fishing Statistics").withStyle(ChatFormatting.BOLD);
        int headerWidth = font.width(
                Component.literal(TextHelper.smallCaps(headerText.getString())).setStyle(headerText.getStyle())
        );

        GuiGraphicsHelper.drawString(guiGraphics, font, headerText,
                minecraft.getWindow().getGuiScaledWidth() / 2 + INVENTORY_TRANSLATION
                        + (STAT_WIDTH - ((STAT_WIDTH / 4) / 3)) / 2 - headerWidth / 2,
                minecraft.getWindow().getGuiScaledHeight() / 2
                        - INVENTORY_TOP - 10 + 4 - font.lineHeight / 2,
                StringStyle.SHADOW, StringStyle.MIDDLE, StringStyle.HAS_CUSTOM_FONT, StringStyle.SMALL_CAPS
        );
    }

    private void initWidgets(Screen screen) {
        if(ready()
                && Configs.mainConfig.enableMod.get()
        ) {
            widgets.clear();
            buttons.clear();


            // The Personal Vault's search bar, above the inventory (same search, same last input).
            searchBar = null;
            if(Configs.inventoryScreenConfig.showSearchBar.get()) {
                searchBar = dannypx.foe.handler.logic.SearchHandler.getSearchBar(
                        minecraft.getWindow().getGuiScaledWidth() / 2 - 80,
                        minecraft.getWindow().getGuiScaledHeight() / 2 - INVENTORY_TOP - 22,
                        160, 18);
                dannypx.foe.handler.logic.SearchHandler.instance().setFocused(false);
                dannypx.foe.handler.logic.SearchHandler.instance().setOnScreen(true);
                widgets.add(searchBar);
            }

            // The + next to "Online" in the Timers & Crew box: starts /foe friend add in chat.
            addFriendButton = new SmallButtonBuilder(0, 0, 10, 10,
                    button -> minecraft.gui.setScreen(new net.minecraft.client.gui.screens.ChatScreen("/foe friend add ", false)))
                    .icon("+")
                    .tooltip(Tooltip.create(Component.literal("Add a friend (they must be online)")))
                    .build();
            addFriendButton.visible = false;
            if(Configs.inventoryScreenConfig.showMoonTimer.get()) widgets.add(addFriendButton);
            // Beside it: show or hide the offline names (they come back as soon as they're online)
            offlineButton = new SmallButtonBuilder(0, 0, 10, 10,
                    button -> {
                        Configs.inventoryScreenConfig.timersOffline.accept(!Configs.inventoryScreenConfig.timersOffline.get());
                        Configs.inventoryScreenConfig.save();
                    })
                    .icon("\u25D0")
                    .tooltip(Tooltip.create(Component.literal("Hide offline names")))
                    .build();
            offlineButton.visible = false;
            if(Configs.inventoryScreenConfig.showMoonTimer.get()) widgets.add(offlineButton);

            widgets.add(new SmallButtonBuilder(
                    minecraft.getWindow().getGuiScaledWidth() / 2 + 66,
                    minecraft.getWindow().getGuiScaledHeight() / 2 - 23,
                    14, 14,
                    button -> minecraft.gui.setScreen(new MainScreen(minecraft.gui.screen())))
                    .icon("F")
                    .tooltip(Tooltip.create(Component.literal("Open FOE+ Menu")))
                    .build());

            widgets.add(new SmallButtonBuilder(
                    minecraft.getWindow().getGuiScaledWidth() / 2 - 88,
                    minecraft.getWindow().getGuiScaledHeight() / 2 - 74,
                    7, 13,
                    button -> minecraft.gui.setScreen(new PlayerHatEditorScreen(minecraft.gui.screen())))
                    .icon("⏴")
                    .tooltip(Tooltip.create(Component.literal("Edit Hat Position")))
                    .build());

            widgets.add(new SmallButtonBuilder(
                    minecraft.getWindow().getGuiScaledWidth() / 2 - 88,
                    minecraft.getWindow().getGuiScaledHeight() / 2 + 61,
                    7, 13,
                    button -> minecraft.gui.setScreen(new RodEditorScreen(minecraft.gui.screen())))
                    .icon("⏴")
                    .tooltip(Tooltip.create(Component.literal("Edit Rod Position")))
                    .build());

            for (int i = 0; i < CustomButtonDataHandler.instance().getCustomButtonData().buttonList.getOrDefault(CustomButtonDataHandler.CustomButtonDataModel.INVENTORY_SCREEN, Pair.of(new ArrayList<>(), false)).value1().size(); i++) {
                CustomButtonDataHandler.CustomButton button = CustomButtonDataHandler.instance().getCustomButtonData().buttonList.getOrDefault(CustomButtonDataHandler.CustomButtonDataModel.INVENTORY_SCREEN, Pair.of(new ArrayList<>(), false)).value1().get(i);
                if(button.showButton) {
                    int row = i / buttonsPerRow;
                    int column = i % buttonsPerRow;

                    MutableComponent buttonDrawerTooltip = TextHelper.parseLegacyWithStyle(button.name.replace("&", "§")).value1();

                    if(!button.description.isBlank()) {
                        buttonDrawerTooltip.append(Component.literal("\n\n")).append(TextHelper.parseLegacyWithStyle(button.description.replace("&", "§")).value1());
                    }

                    buttons.add(new SmallButtonBuilder(
                            minecraft.getWindow().getGuiScaledWidth() / 2 - 84 + 5 + (column * 20) + 1,
                            minecraft.getWindow().getGuiScaledHeight() / 2 + INVENTORY_HEIGHT / 2 + (row * 20) + 1,
                            buttonSize, buttonSize,
                            (buttonWidget) -> {
                                if(minecraft.player != null) {
                                    minecraft.player.connection.sendCommand(button.action.substring(1));
                                }
                            })
                            .icon(button.icon)
                            .tooltip( Tooltip.create(buttonDrawerTooltip))
                            .build());
                }
            }


            buttonMenuEditor = getButtonMenuEditorButton(screen);

            if(CustomButtonDataHandler.instance().getCustomButtonData().buttonList.getOrDefault(CustomButtonDataHandler.CustomButtonDataModel.INVENTORY_SCREEN, Pair.of(new ArrayList<>(), false)).value2()) {
                buttonMenuToggle = getCloseButtonMenuButton(screen);
                widgets.add(buttonMenuEditor);
                widgets.addAll(buttons);
            } else {
                buttonMenuToggle = getOpenButtonMenuButton(screen);
            }
            widgets.add(buttonMenuToggle);

            widgets.forEach(Screens.getWidgets(screen)::add);
        }
    }

    public AbstractWidget getOpenButtonMenuButton(Screen screen) {
        return new SmallButtonBuilder(
                minecraft.getWindow().getGuiScaledWidth() / 2 - 20,
                minecraft.getWindow().getGuiScaledHeight() / 2 + INVENTORY_HEIGHT / 2 - 3,
                40, 12,
                (button) -> {
                    Screens.getWidgets(screen).remove(buttonMenuToggle);
                    buttonMenuToggle = getCloseButtonMenuButton(screen);
                    Screens.getWidgets(screen).add(buttonMenuToggle);

                    Screens.getWidgets(screen).add(buttonMenuEditor);

                    elements.add(buttonBox);
                    Screens.getWidgets(screen).addAll(buttons);

                    CustomButtonDataHandler.instance().updateButton(CustomButtonDataHandler.CustomButtonDataModel.INVENTORY_SCREEN, true);
                })
                .icon("⏷")
                .tooltip(Tooltip.create(Component.literal("Open Button Menu")))
                .build();
    }

    public AbstractWidget getCloseButtonMenuButton(Screen screen) {
        return new SmallButtonBuilder(
                minecraft.getWindow().getGuiScaledWidth() / 2 - 20,
                buttonBoxRows != 0 ? minecraft.getWindow().getGuiScaledHeight() / 2 + INVENTORY_HEIGHT / 2 + (buttonBoxRows * 20) + 1
                        : minecraft.getWindow().getGuiScaledHeight() / 2 + INVENTORY_HEIGHT / 2 + 17,
                40, 12,
                (button) -> {
                    Screens.getWidgets(screen).remove(buttonMenuToggle);
                    buttonMenuToggle = getOpenButtonMenuButton(screen);
                    Screens.getWidgets(screen).add(buttonMenuToggle);

                    Screens.getWidgets(screen).remove(buttonMenuEditor);

                    elements.remove(buttonBox);
                    Screens.getWidgets(screen).removeAll(buttons);

                    CustomButtonDataHandler.instance().updateButton(CustomButtonDataHandler.CustomButtonDataModel.INVENTORY_SCREEN, false);
                })
                .icon("⏶")
                .tooltip(Tooltip.create(Component.literal("Close Button Menu")))
                .build();
    }

    public AbstractWidget getButtonMenuEditorButton(Screen screen) {
        return new SmallButtonBuilder(
                minecraft.getWindow().getGuiScaledWidth() / 2 - 20 - 12 - PADDING_QUART,
                buttonBoxRows != 0 ? minecraft.getWindow().getGuiScaledHeight() / 2 + INVENTORY_HEIGHT / 2 + (buttonBoxRows * 20) + 1
                        : minecraft.getWindow().getGuiScaledHeight() / 2 + INVENTORY_HEIGHT / 2 + 17,
                12, 12,
                button -> minecraft.gui.setScreen(new CustomButtonMakerScreen(minecraft.gui.screen(), CustomButtonDataHandler.CustomButtonDataModel.INVENTORY_SCREEN)))
                .icon("B")
                .tooltip(Tooltip.create(Component.literal("Edit Inventory Buttons")))
                .build();
    }

    public boolean onMouseScrolled(Screen screen, double mouseX, double mouseY, double horizontalAmount, double verticalAmount, boolean consumed) {
        if(Configs.inventoryScreenConfig.showMoonTimer.get()) TimersCrewBox.mouseScrolled(mouseX, mouseY, verticalAmount);
        InventoryStatsTab.scroll(mouseX, mouseY, verticalAmount, invRight(), invTop(), INVENTORY_HEIGHT,
                minecraft.getWindow().getGuiScaledWidth());

        return false;
    }

    private AbstractWidget getStatList() {
        statList = new StatListWidget(
                minecraft,
                STAT_WIDTH,
                INVENTORY_HEIGHT - 16 * 2,
                minecraft.getWindow().getGuiScaledWidth() / 2 + INVENTORY_TRANSLATION + ScreenConstants.PADDING_HALF,
                minecraft.getWindow().getGuiScaledHeight() / 2 - INVENTORY_TOP + 16 * 1,
                16
        );

        // Fish Data
        statList.addEntry(new StatListWidget.StatEntry(Component.literal("-- Fishes --").withStyle(style -> style.withBold(true)), true));
        statList.addEntry(new StatListWidget.StatEntry(Component.literal(""), Component.literal("Caught").withStyle(ChatFormatting.GRAY), Component.empty(), Component.literal("Dryst.").withStyle(ChatFormatting.GRAY), List.of(), false));
        statList.addEntry(new StatListWidget.StatEntry(
                Component.literal(""),
                Component.literal("Total"),
                TextHelper.literal(StatsDataHandler.instance().getStatsData().fishTotal),
                Component.literal(""),
                List.of(),
                false));
        statList.addEntry(new StatListWidget.StatEntry(Component.literal(""), true));
        StatsDataHandler.instance().getStatsData().fishData.forEach((category, fieldStats) -> {
            fieldStats.forEach((field, stat) -> {
                if(Objects.equals(field, "normal")) return;
                statList.addEntry(new StatListWidget.StatEntry(Component.literal(category),
                        ConstantDataHandler.instance().getConstantData().fishData.getOrDefault(category, new HashMap<>()).getOrDefault(field, Component.literal(field)),
                        TextHelper.literal(stat.amount()),
                        TextHelper.literal(StatsDataHandler.instance().getStatsData().fishTotal - stat.caughtOn()),
                        List.of(),
                        false
                ));
            });
            statList.addEntry(new StatListWidget.StatEntry(Component.literal(""), true));
        });

        statList.addEntry(new StatListWidget.StatEntry(Component.literal(""), true));
        statList.addEntry(new StatListWidget.StatEntry(Component.literal("-- Pets --").withStyle(style -> style.withBold(true)), true));
        statList.addEntry(new StatListWidget.StatEntry(Component.literal(""), Component.literal("Caught").withStyle(ChatFormatting.GRAY), Component.empty(), Component.literal("Dryst.").withStyle(ChatFormatting.GRAY), List.of(), false));
        statList.addEntry(new StatListWidget.StatEntry(
                Component.literal(""),
                Component.literal("Total"),
                TextHelper.literal(StatsDataHandler.instance().getStatsData().petTotal),
                Component.literal(""),
                List.of(),
                false));
        statList.addEntry(new StatListWidget.StatEntry(Component.literal(""), true));
        StatsDataHandler.instance().getStatsData().petData.forEach((category, fieldStats) -> {
            fieldStats.forEach((field, stat) -> statList.addEntry(new StatListWidget.StatEntry(Component.literal(category),
                    ConstantDataHandler.instance().getConstantData().petData.getOrDefault(category, new HashMap<>()).getOrDefault(field, Component.literal(field)),
                    TextHelper.literal(stat.amount()),
                    TextHelper.literal(StatsDataHandler.instance().getStatsData().fishTotal - stat.caughtOn()),
                    List.of(),
                    false
            )));
            statList.addEntry(new StatListWidget.StatEntry(Component.literal("").withStyle(ChatFormatting.GRAY), true));
        });

        statList.addEntry(new StatListWidget.StatEntry(Component.literal("").withStyle(ChatFormatting.GRAY), true));
        statList.addEntry(new StatListWidget.StatEntry(Component.literal("-- Other Items --").withStyle(style -> style.withBold(true)), true));
        statList.addEntry(new StatListWidget.StatEntry(Component.literal(""), Component.literal("Caught").withStyle(ChatFormatting.GRAY), Component.empty(), Component.literal("Dryst.").withStyle(ChatFormatting.GRAY), List.of(), false));
        StatsDataHandler.instance().getStatsData().itemData.forEach((category, stat) -> statList.addEntry(new StatListWidget.StatEntry(Component.literal(category),
                Component.literal(category),
                TextHelper.literal(stat.amount()),
                TextHelper.literal(StatsDataHandler.instance().getStatsData().fishTotal - stat.caughtOn()),
                ConstantDataHandler.instance().getConstantData().itemData.getOrDefault(category, List.of()),
                false
        )));

        statList.setScrollAmount(16);
        return statList;
    }

    private void initElements() {
        elements.clear();

        if(false) {
            elements.add(Pair.of("header_box", new BoxElement(minecraft.getWindow().getGuiScaledWidth() / 2 + INVENTORY_TRANSLATION + (STAT_WIDTH - ((STAT_WIDTH / 4) / 3)) / 2 - 65,
                    minecraft.getWindow().getGuiScaledHeight() / 2 - INVENTORY_TOP - 20 + 4,
                    130, 20, true, false)));

            elements.add(Pair.of("stat_box", new BoxElement(minecraft.getWindow().getGuiScaledWidth() / 2 + INVENTORY_TRANSLATION,
                    minecraft.getWindow().getGuiScaledHeight() / 2 - INVENTORY_TOP,
                    STAT_WIDTH - ((STAT_WIDTH / 4) / 3), INVENTORY_HEIGHT, false, false)));
        }

        buttonBox = Pair.of("button_box", new BoxElement(minecraft.getWindow().getGuiScaledWidth() / 2 - 84,
                minecraft.getWindow().getGuiScaledHeight() / 2 + INVENTORY_HEIGHT / 2 - 5,
                0,
                170, Math.max(11 + buttonBoxRows * buttonSizeAndPadding, 11 + 16), false, false, false, true, true, true));
        if(CustomButtonDataHandler.instance().getCustomButtonData().buttonList.getOrDefault(CustomButtonDataHandler.CustomButtonDataModel.INVENTORY_SCREEN, Pair.of(new ArrayList<>(), false)).value2()) {
            elements.add(buttonBox);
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
