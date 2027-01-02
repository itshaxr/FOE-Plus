package dannypx.foe.handler.logic;

import dannypx.foe.config.Configs;
import dannypx.foe.handler.Handler;
import dannypx.foe.helper.KeyBindHelper;
import dannypx.foe.type.tuple.Pair;
import dannypx.foe.type.placeholder.PlaceholderValue;
import dannypx.foe.type.placeholder.StringValue;
import dannypx.foe.screens.MainScreen;
import java.util.Map;
import java.util.regex.Pattern;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;

public class KeyBindHandler extends Handler {
    private static KeyBindHandler INSTANCE = new KeyBindHandler();

    public static KeyBindHandler instance() {
        if (INSTANCE == null) {
            INSTANCE = new KeyBindHandler();
        }
        return INSTANCE;
    }

    //region Fields
    private boolean isPressingInspect = false;
    private boolean wasInspectKeyDown = false;
    private boolean wasDismissKeyDown = false;

    /// Inspect info is shown for everything: the key is held (or toggled on), or it's Always On.
    public boolean isPressingInspect() {
        return isInspecting(dannypx.foe.type.InspectAlways.Kind.OTHER);
    }

    /// Inspect info is shown for this kind of item: the key is held, or the setting covers it
    /// (Always On, or Pets Only / Armor Only for that kind).
    public boolean isInspecting(dannypx.foe.type.InspectAlways.Kind kind) {
        return isPressingInspect || alwaysFor(kind);
    }

    /// Whether inspect info shows for this kind of item without the key: the setting covers it, or that kind's own
    /// "Always show" switch is on (fish size letters, pet numbers, armor rolls).
    public static boolean alwaysFor(dannypx.foe.type.InspectAlways.Kind kind) {
        var cfg = Configs.keyBindConfig;
        if (inspectAlways().covers(kind)) return true;
        return switch (kind) {
            case FISH -> cfg.inspectAlwaysFish.get();
            case PET -> cfg.inspectAlwaysPets.get();
            case ARMOR -> cfg.inspectAlwaysArmor.get();
            case OTHER -> false;
        };
    }

    public static dannypx.foe.type.InspectAlways inspectAlways() {
        var cfg = Configs.keyBindConfig;
        if (cfg.inspectAlwaysOn.get()) {
            // Carry the old on/off setting over once.
            cfg.inspectAlwaysOn.accept(false);
            cfg.inspectAlways.accept(dannypx.foe.type.InspectAlways.ALWAYS);
            cfg.save();
        }
        return cfg.inspectAlways.get();
    }

    /// The O menu button: Hold key → Always On → Pets Only → Armor Only, and saves it.
    public static void cycleInspectAlways() {
        Configs.keyBindConfig.inspectAlways.accept(inspectAlways().next());
        Configs.keyBindConfig.save();
    }
    //endregion

    private boolean wasHudPresetKeyDown = false;
    private boolean wasPresetsKeyDown = false;
    private boolean wasQuestsKeyDown = false;

    //region Methods
    public void tick() {
        if(minecraft.gui.screen() == null
                && KeyBindHelper.isPressed(Configs.keyBindConfig.openMainKeybind)
        ) {
            minecraft.gui.setScreen(new dannypx.foe.screens.FoeMainScreen(minecraft.gui.screen()));
        }

        if(minecraft.gui.screen() == null
                && KeyBindHelper.isPressed(Configs.keyBindConfig.openAutotipKeybind)
        ) {
            minecraft.gui.setScreen(dannypx.foe.screens.FoeMainScreen.atTips(minecraft.gui.screen()));
        }

        if(minecraft.gui.screen() == null
                && KeyBindHelper.isPressed(Configs.keyBindConfig.openPetPricesKeybind)
        ) {
            minecraft.gui.setScreen(dannypx.foe.screens.FoeMainScreen.atPets(minecraft.gui.screen()));
        }

        if(minecraft.gui.screen() == null
                && minecraft.player != null
                && KeyBindHelper.isPressed(Configs.keyBindConfig.openSessionSummaryKeybind)
        ) {
            minecraft.gui.setScreen(dannypx.foe.screens.FoeMainScreen.atSession(null, false));
        }

        // the O menu's own screens, each on its own key (none set until you pick one)
        if (minecraft.gui.screen() == null) {
            var k = Configs.keyBindConfig;
            java.util.function.Supplier<net.minecraft.client.gui.screens.Screen> open = null;
            if (KeyBindHelper.isPressed(k.openBaitAbuseKeybind)) open = () -> dannypx.foe.screens.FoeMainScreen.atBaits(null);
            else if (KeyBindHelper.isPressed(k.openBaitPricesKeybind)) open = () -> dannypx.foe.screens.FoeMainScreen.atPrices(null);
            else if (KeyBindHelper.isPressed(k.openTradeHistoryKeybind)) open = () -> dannypx.foe.screens.FoeMainScreen.atTrades(null);
            else if (KeyBindHelper.isPressed(k.openSoundsKeybind)) open = () -> new dannypx.foe.screens.SoundsScreen(null);
            else if (KeyBindHelper.isPressed(k.openSocialKeybind)) open = () -> dannypx.foe.screens.FoeMainScreen.atFriends(null);
            else if (KeyBindHelper.isPressed(k.openVariantTrackerKeybind)) open = () -> dannypx.foe.screens.FoeMainScreen.atTracker(null);
            else if (KeyBindHelper.isPressed(k.openMoveHudKeybind)) open = () -> new dannypx.foe.screens.MoveElementScreen(null);
            else if (KeyBindHelper.isPressed(k.openHudEditorKeybind)) open = () -> new dannypx.foe.screens.HudEditorScreen(null);
            else if (KeyBindHelper.isPressed(k.openShareSetupKeybind)) open = () -> dannypx.foe.screens.FoeMainScreen.atShare(null, null);
            else if (KeyBindHelper.isPressed(k.openWikiKeybind)) open = () -> new dannypx.foe.screens.WikiScreen(null);
            if (open != null) minecraft.gui.setScreen(open.get());
        }

        // The next HUD preset: once per press
        boolean hudPresetDown = minecraft.gui.screen() == null && KeyBindHelper.isPressed(Configs.keyBindConfig.nextHudPresetKeybind);
        if (hudPresetDown && !wasHudPresetKeyDown) dannypx.foe.helper.Safe.run("next HUD preset", dannypx.foe.handler.store.HudPresets::next);
        wasHudPresetKeyDown = hudPresetDown;

        // The presets menu: once per press (the menu takes a moment to arrive), only when nothing is open.
        boolean presetsDown = minecraft.gui.screen() == null && KeyBindHelper.isPressed(Configs.keyBindConfig.openPresetsKeybind);
        if (presetsDown && !wasPresetsKeyDown && minecraft.getConnection() != null
                && dannypx.foe.handler.fetch.TabOverlayHandler.instance().isInInstance()) {
            minecraft.getConnection().sendCommand("presets");
        }
        wasPresetsKeyDown = presetsDown;

        // The quests menu, the same way.
        boolean questsDown = minecraft.gui.screen() == null && KeyBindHelper.isPressed(Configs.keyBindConfig.openQuestsKeybind);
        if (questsDown && !wasQuestsKeyDown && minecraft.getConnection() != null
                && dannypx.foe.handler.fetch.TabOverlayHandler.instance().isInInstance()) {
            minecraft.getConnection().sendCommand("quests");
        }
        wasQuestsKeyDown = questsDown;

        // Hide/show the warning box until you move to another location.
        boolean dismissDown = minecraft.gui.screen() == null && KeyBindHelper.isPressed(Configs.keyBindConfig.dismissWarningKeybind);
        if (dismissDown && !wasDismissKeyDown) WarningDismissHandler.instance().toggle();
        wasDismissKeyDown = dismissDown;

        switch (Configs.keyBindConfig.inspectMode.get()) {
            case HOLD -> isPressingInspect = KeyBindHelper.isPressed(Configs.keyBindConfig.inspectKeybind);
            case TOGGLE -> {
                boolean isKeyDown = KeyBindHelper.isPressed(Configs.keyBindConfig.inspectKeybind);
                if (isKeyDown && !wasInspectKeyDown) isPressingInspect = !isPressingInspect;
                wasInspectKeyDown = isKeyDown;
            }
        }
    }
    //endregion

    //region Dev
    /// Field, Pair<Value, Tooltip>
    protected Map<String, Pair<MutableComponent, MutableComponent>> _getFields() {
        return Map.of(
                "openMainKeybind", Pair.of(Component.literal(KeyBindHelper.getKeyString(Configs.keyBindConfig.openMainKeybind)), Component.empty()),
                "inspectKeybind", Pair.of(Component.literal(KeyBindHelper.getKeyString(Configs.keyBindConfig.inspectKeybind)), Component.empty())
        );
    }
    //endregion
}
