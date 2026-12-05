package dannypx.foe.config;

import dannypx.foe.FishOnMCExtras;
import me.fzzyhmstrs.fzzy_config.annotations.Version;
import me.fzzyhmstrs.fzzy_config.api.FileType;
import me.fzzyhmstrs.fzzy_config.config.Config;
import me.fzzyhmstrs.fzzy_config.config.ConfigGroup;
import me.fzzyhmstrs.fzzy_config.util.Translatable;
import me.fzzyhmstrs.fzzy_config.validation.misc.ValidatedBoolean;
import net.minecraft.resources.Identifier;
import org.jetbrains.annotations.NotNull;

@Version(version = 1)
@Translatable.Name("Inventory Configuration")
@Translatable.Desc("§7Configure Inventory elements")
public class InventoryScreenConfig extends Config {
    public InventoryScreenConfig() {
        super(Identifier.fromNamespaceAndPath(FishOnMCExtras.MOD_ID, "inventory_config"));
    }

    @Name("Around Your Inventory")
    @Desc("§7What FOE+ adds beside your inventory: the stats tab and the search bar")
    public ConfigGroup aroundInventoryGroup = new ConfigGroup("around_inventory_group");

    /// Off in FOE+: All-Time Stats already shows the same numbers. (Renamed from
    /// showStatsElement, so it's off for everyone once, even if it was saved as on.)
    @Name("Stats tab open")
    @Desc("§7The fishing stats beside your inventory: opened and closed with the S tab on its right edge")
    public ValidatedBoolean showFishingStatsList = new ValidatedBoolean(false);

    @Name("Fishing stats: count reward pets")
    @Desc("§7Pets from contests, quests, events and daily missions are added to the Pets section of the fishing stats (the total, each rarity and each quality). Dry streaks stay your fished pets'")
    public ValidatedBoolean fishingStatsCountRewardPets = new ValidatedBoolean(false);

    @ConfigGroup.Pop
    @Name("Show the search bar")
    @Desc("§7Above your inventory, like the Personal Vault's: matching items get a red outline")
    public ValidatedBoolean showSearchBar = new ValidatedBoolean(true);

    @Name("Timers & Crew Box")
    @Desc("§7Left of your inventory: moon, Tackle Shop, Cosmetic Store and vote timers, then your crew and friends")
    public ConfigGroup timersCrewGroup = new ConfigGroup("timers_crew_group");

    @Name("Show Timers & Crew box")
    @Desc("§7Left of your inventory: moon, Tackle Shop, Cosmetic Store and vote timers, then your crew and friends")
    public ValidatedBoolean showMoonTimer = new ValidatedBoolean(true);

    @Name("Show the moon timer")
    public ValidatedBoolean timersMoon = new ValidatedBoolean(true);

    @Name("Show the Tackle Shop timer")
    @Desc("§7Restocks every 4 hours; re-synced whenever the restock message shows in chat. ✔ once you've opened it since")
    public ValidatedBoolean timersTackleShop = new ValidatedBoolean(true);

    @Name("Tackle Shop: not visited warning")
    @Desc("§7In chat 5 minutes before the Tackle Shop restocks, if you haven't opened it since it last restocked")
    public ValidatedBoolean tackleShopUnvisitedWarning = new ValidatedBoolean(true);

    @Name("Tackle Shop: resets in 5m")
    @Desc("§7In chat 5 minutes before the Tackle Shop restocks")
    public ValidatedBoolean tackleShopResetWarning = new ValidatedBoolean(true);

    @Name("Show the Cosmetic Store timer")
    @Desc("§7Resets every day at midnight UTC (7pm EST); re-synced from /events")
    public ValidatedBoolean timersCosmeticStore = new ValidatedBoolean(true);

    @Name("Show your votes")
    @Desc("§7How many of the 7 sites you've voted on in the last 24 hours, and when the first can be voted again")
    public ValidatedBoolean timersVote = new ValidatedBoolean(true);

    @Name("Show your crew and friends")
    public ValidatedBoolean timersCrew = new ValidatedBoolean(true);

    @Name("Show offline crew members and friends")
    public ValidatedBoolean timersOffline = new ValidatedBoolean(true);

    @ConfigGroup.Pop
    @Name("Show which instance each is on")
    @Desc("§7\"InfernalShadow (Instance 5)\": FOE+ runs /find quietly for each of them (all at once when you join, then every so often) and hides the answers")
    public ValidatedBoolean timersInstances = new ValidatedBoolean(true);

    @Name("Chests & Vault")
    @Desc("§7What FOE+ adds to chests and your Personal Vault")
    public ConfigGroup chestsGroup = new ConfigGroup("chests_vault_group");

    @Name("Show what your fish are worth beside chests and your vault")
    @Desc("§7The Value panel at the right: the fish in the chest or vault and in your inventory, and their total")
    public ValidatedBoolean showFishValue = new ValidatedBoolean(true);

    @Name("Show what your shards and items are worth beside chests and your vault")
    @Desc("§7The Value panel at the right: shards, amulets, cryptid items and chummers in the chest or vault, at your Bait & Item Prices")
    public ValidatedBoolean showItemValue = new ValidatedBoolean(true);

    @ConfigGroup.Pop
    @Name("Show what your pets are worth beside chests and your vault")
    @Desc("§7The Value panel at the right: the pets in the chest or vault by rarity, priced from your Pet Prices sheet")
    public ValidatedBoolean showPetValue = new ValidatedBoolean(true);

    @Name("Quests")
    @Desc("§7The server's quest menu (/quests)")
    public ConfigGroup questsGroup = new ConfigGroup("quests_menu_group");

    @Name("Right-click to start the same quest")
    @Desc("§7Right-click an empty quest slot: FOE+ starts a quest of the same kind as the last one you started in this location (\"Hard Epic\"), picking the difficulty and kind in the server's menus for you. Each location remembers its own, so Amazon can stay on Legendary while Cape Cod stays on Epic. Before you've started one there, the kind most of your quests there are")
    public ValidatedBoolean questRightClickStart = new ValidatedBoolean(true);

    @ConfigGroup.Pop
    @Name("Restart panel beside the quest menu")
    @Desc("§7A panel beside the quest menu to pick the difficulty and rarity a right-click starts in this location. Default on both: the last quest you started there, as without the panel")
    public ValidatedBoolean questRestartPanel = new ValidatedBoolean(true);

    @Name("Trades")
    @Desc("§7The trade menu (/trade)")
    public ConfigGroup tradesGroup = new ConfigGroup("trades_group");

    @Name("FOE+ trade screen")
    @Desc("§7FOE+'s trade screen: your box on the left and theirs on the right with each name over it, each side's own $ and ready buttons beside its box, and Cancel in the middle. Off: the server's own menu. Also switched with the Wood / Classic button in the trade's corner")
    public ValidatedBoolean woodTradeScreen = new ValidatedBoolean(true);

    @Name("Glow on $ when money is in")
    @Desc("§7A side's $ button glows green while money is in it, so it's easy to see at a glance")
    public ValidatedBoolean tradeMoneyGlow = new ValidatedBoolean(true);

    @ConfigGroup.Pop
    @Name("Trade value")
    @Desc("§7What each side puts in is worth (fish, bait, pets, money) at your prices, and what you gain or lose")
    public ValidatedBoolean showTradeValue = new ValidatedBoolean(true);

    @Override
    public @NotNull FileType fileType() {
        return FileType.JSON;
    }
}
