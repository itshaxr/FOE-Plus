package dannypx.foe.config;

import dannypx.foe.FishOnMCExtras;
import dannypx.foe.type.baitsorter.BaitSortOrder;
import dannypx.foe.type.keybind.KeyBindMode;
import me.fzzyhmstrs.fzzy_config.annotations.Version;
import me.fzzyhmstrs.fzzy_config.api.FileType;
import me.fzzyhmstrs.fzzy_config.config.Config;
import me.fzzyhmstrs.fzzy_config.config.ConfigGroup;
import me.fzzyhmstrs.fzzy_config.screen.context.ContextInput;
import me.fzzyhmstrs.fzzy_config.util.Translatable;
import me.fzzyhmstrs.fzzy_config.validation.misc.ValidatedBoolean;
import me.fzzyhmstrs.fzzy_config.validation.misc.ValidatedEnum;
import me.fzzyhmstrs.fzzy_config.validation.misc.ValidatedKeybind;
import me.fzzyhmstrs.fzzy_config.validation.number.ValidatedInt;
import me.fzzyhmstrs.fzzy_config.validation.number.ValidatedNumber;
import net.minecraft.resources.Identifier;
import org.jetbrains.annotations.NotNull;
import dannypx.foe.compat.GLFW;

@Version(version = 4)
@Translatable.Name("Controls")
public class KeyBindConfig extends Config {
    public KeyBindConfig() {
        super(Identifier.fromNamespaceAndPath(FishOnMCExtras.MOD_ID, "keybinding_config"));
    }

    @Name("Open FOE+ Menu")
    public ValidatedKeybind openMainKeybind = new ValidatedKeybind(GLFW.GLFW_KEY_O, ContextInput.KEYBOARD, false, false, false);

    @Name("Open Auto Tip menu")
    public ValidatedKeybind openAutotipKeybind = new ValidatedKeybind(GLFW.GLFW_KEY_M, ContextInput.KEYBOARD, false, false, false);

    @Name("Open Pet Prices menu")
    public ValidatedKeybind openPetPricesKeybind = new ValidatedKeybind(GLFW.GLFW_KEY_U, ContextInput.KEYBOARD, false, false, false);

    @Name("Open Session Summary")
    @Desc("§7This session at a glance: fish, pets, shards, money earned and tipped, your best catch. Not set by default: pick a key")
    public ValidatedKeybind openSessionSummaryKeybind = new ValidatedKeybind();

    @Name("Open Bait Abuse")
    @Desc("§7The best baits at each place. Not set by default: pick a key")
    public ValidatedKeybind openBaitAbuseKeybind = new ValidatedKeybind();

    @Name("Open Bait & Item Prices")
    @Desc("§7What your baits, shards, amulets and cryptid items are worth. Not set by default: pick a key")
    public ValidatedKeybind openBaitPricesKeybind = new ValidatedKeybind();

    @Name("Next HUD preset")
    @Desc("§7Switch to your next HUD preset (O → HUDs → HUD Presets). Not set by default: pick a key")
    public ValidatedKeybind nextHudPresetKeybind = new ValidatedKeybind();

    @Name("Open Trade History")
    @Desc("§7Every trade you've finished. Not set by default: pick a key")
    public ValidatedKeybind openTradeHistoryKeybind = new ValidatedKeybind();

    @Name("Open Sounds")
    @Desc("§7Every FOE+ sound, and your own. Not set by default: pick a key")
    public ValidatedKeybind openSoundsKeybind = new ValidatedKeybind();

    @Name("Open Variant Tracker")
    @Desc("§7Each variant you've caught (Albino, Melanistic, Trophy, Fabled, Candy Cane), species by species, at every location. Not set by default: pick a key")
    public ValidatedKeybind openVariantTrackerKeybind = new ValidatedKeybind();

    @Name("Open Social")
    @Desc("§7Your friends and crew. Not set by default: pick a key")
    public ValidatedKeybind openSocialKeybind = new ValidatedKeybind();

    @Name("Open Move HUDs")
    @Desc("§7Drag, anchor and resize your panels. Not set by default: pick a key")
    public ValidatedKeybind openMoveHudKeybind = new ValidatedKeybind();

    @Name("Open HUD Editor")
    @Desc("§7Spacing, colors, pictures and lines of each HUD. Not set by default: pick a key")
    public ValidatedKeybind openHudEditorKeybind = new ValidatedKeybind();

    @Name("Open Share Setup")
    @Desc("§7Share your HUDs and sounds as a code, or use someone else's. Not set by default: pick a key")
    public ValidatedKeybind openShareSetupKeybind = new ValidatedKeybind();

    @Name("Open Wiki")
    @Desc("§7The FishOnMC wiki, in game. Not set by default: pick a key")
    public ValidatedKeybind openWikiKeybind = new ValidatedKeybind();

    @Name("Open Presets menu")
    @Desc("§7Runs /presets, which opens in FOE+'s presets panel. Not set by default: pick a key")
    public ValidatedKeybind openPresetsKeybind = new ValidatedKeybind();

    @Name("Open Quests menu")
    @Desc("§7Runs /quests. Not set by default: pick a key")
    public ValidatedKeybind openQuestsKeybind = new ValidatedKeybind();

    @Name("Hide/show the warning box at this location")
    public ValidatedKeybind dismissWarningKeybind = new ValidatedKeybind(GLFW.GLFW_KEY_MINUS, ContextInput.KEYBOARD, false, false, false);

    @Name("Inspect")
    public ConfigGroup inspectGroup = new ConfigGroup("inspect_group");

    @Name("Inspect Key")
    public ValidatedKeybind inspectKeybind = new ValidatedKeybind(GLFW.GLFW_KEY_LEFT_SHIFT, ContextInput.KEYBOARD, false, false, false);

    @Name("Button mode")
    public ValidatedEnum<KeyBindMode> inspectMode = new ValidatedEnum<>(KeyBindMode.HOLD, ValidatedEnum.WidgetType.CYCLING);

    @Name("Show inspect info without the key")
    @Desc("§7Hold key: only while you hold it. Always On: always. Pets Only / Armor Only: always for pets / armor, the key for the rest")
    public ValidatedEnum<dannypx.foe.type.InspectAlways> inspectAlways = new ValidatedEnum<>(dannypx.foe.type.InspectAlways.OFF, ValidatedEnum.WidgetType.CYCLING);

    @Name("Always show fish size letters")
    @Desc("§7The size letter on fish items without holding the key, whatever the setting above says")
    public ValidatedBoolean inspectAlwaysFish = new ValidatedBoolean(false);

    @Name("Always show pet numbers")
    @Desc("§7The pet's % on pet items without holding the key, whatever the setting above says")
    public ValidatedBoolean inspectAlwaysPets = new ValidatedBoolean(false);

    @ConfigGroup.Pop
    @Name("Always show armor rolls")
    @Desc("§7Armor quality on armor items, and each roll with its cost in the armor's tooltip, without holding the key, whatever the setting above says")
    public ValidatedBoolean inspectAlwaysArmor = new ValidatedBoolean(false);

    /// Older versions' on/off setting; carried over to "Always On" once, then left off.
    public ValidatedBoolean inspectAlwaysOn = new ValidatedBoolean(false);

    @Name("Enable page scrolling with scroll wheel")
    public ValidatedBoolean scrollWheelScrolling = new ValidatedBoolean(true);


    // Bait sorter by landofif (dofi) (ported from FOECollab)
    @Name("Bait Sorter")
    public ConfigGroup baitSorterGroup = new ConfigGroup("bait_sorter_group");

    @Name("Sort Baits Key")
    public ValidatedKeybind sortBaitsKeybind = new ValidatedKeybind(GLFW.GLFW_KEY_B, ContextInput.KEYBOARD, false, false, false);

    @Name("Sort order")
    @Desc("§7By rarity, amount or name, or Saved layout (set by the vault's Save Layout button: B puts the page back the way you saved it). The vault's sort buttons change this too, so B keeps the order you picked last")
    public ValidatedEnum<BaitSortOrder> baitSortOrder = new ValidatedEnum<>(BaitSortOrder.COMMON_TO_LEGENDARY, ValidatedEnum.WidgetType.CYCLING);

    @Name("Top to bottom")
    @Desc("§7Off: sorted items (the Sort Baits key and the vault's sort buttons) fill each row left to right. On: each column top to bottom, then the next column")
    public ValidatedBoolean baitSortTopToBottom = new ValidatedBoolean(false);

    @ConfigGroup.Pop
    @Name("Click speed (1 = safest, 8 = fastest)")
    public ValidatedInt baitSortClickSpeed = new ValidatedInt(1, 8, 1, ValidatedNumber.WidgetType.SLIDER);

    @Name("Locked Slots")
    public ConfigGroup slotLockGroup = new ConfigGroup("slot_lock_group");

    @Name("Lock slots in your inventory")
    @Desc("§7Press the key with the mouse on a slot of yours (armor too): nothing you click or press moves what's in it until you press it again")
    public ValidatedBoolean lockSlots = new ValidatedBoolean(true);

    @Name("Lock Slot Key")
    public ValidatedKeybind lockSlotKeybind = new ValidatedKeybind(GLFW.GLFW_KEY_L, ContextInput.KEYBOARD, false, false, false);

    @ConfigGroup.Pop
    @Name("Locked outside the inventory too")
    @Desc("§7Q and F do nothing while a locked slot is in your hand, and right-clicking armor doesn't swap a locked piece")
    public ValidatedBoolean lockSlotsOutside = new ValidatedBoolean(true);

    @Override
    public @NotNull FileType fileType() {
        return FileType.JSON;
    }
}
