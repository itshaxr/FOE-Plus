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

    @ConfigGroup.Pop
    @Name("Show what your fish are worth beside chests and your vault")
    @Desc("§7The Value panel at the right: your fish and bait, what each rarity is worth, and the total")
    public ValidatedBoolean showFishValue = new ValidatedBoolean(true);

    @Name("Quests")
    @Desc("§7The server's quest menu (/quests)")
    public ConfigGroup questsGroup = new ConfigGroup("quests_menu_group");

    @ConfigGroup.Pop
    @Name("Right-click to start the same quest")
    @Desc("§7Right-click an empty quest slot: FOE+ starts a quest of the same kind as the last one you started in this location (\"Hard Epic\"), picking the difficulty and kind in the server's menus for you. Each location remembers its own, so Amazon can stay on Legendary while Cape Cod stays on Epic. Before you've started one there, the kind most of your quests there are")
    public ValidatedBoolean questRightClickStart = new ValidatedBoolean(true);

    @Name("Trades")
    @Desc("§7The trade menu (/trade)")
    public ConfigGroup tradesGroup = new ConfigGroup("trades_group");

    @Name("FOE+ trade screen")
    @Desc("§7FOE+'s trade screen: your box on the left and theirs on the right with each name over it, each side's own $ and ready buttons beside its box, and Cancel in the middle. Off: the server's own menu. Also switched with the Wood / Classic button in the trade's corner")
    public ValidatedBoolean woodTradeScreen = new ValidatedBoolean(true);

    @ConfigGroup.Pop
    @Name("Trade value")
    @Desc("§7What each side puts in is worth (fish, bait, pets, money) at your prices, and what you gain or lose")
    public ValidatedBoolean showTradeValue = new ValidatedBoolean(true);

    @Override
    public @NotNull FileType fileType() {
        return FileType.JSON;
    }
}
