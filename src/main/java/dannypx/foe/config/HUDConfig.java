package dannypx.foe.config;

import dannypx.foe.FishOnMCExtras;
import dannypx.foe.type.Alignment;
import dannypx.foe.type.PanelTheme;
import dannypx.foe.type.CatchPopupStyle;
import dannypx.foe.type.WarningSound;
import me.fzzyhmstrs.fzzy_config.annotations.Version;
import me.fzzyhmstrs.fzzy_config.api.FileType;
import me.fzzyhmstrs.fzzy_config.config.Config;
import me.fzzyhmstrs.fzzy_config.config.ConfigGroup;
import me.fzzyhmstrs.fzzy_config.util.Translatable;
import me.fzzyhmstrs.fzzy_config.validation.misc.ValidatedBoolean;
import me.fzzyhmstrs.fzzy_config.validation.misc.ValidatedChoice;
import me.fzzyhmstrs.fzzy_config.validation.misc.ValidatedEnum;
import me.fzzyhmstrs.fzzy_config.validation.misc.ValidatedString;
import me.fzzyhmstrs.fzzy_config.validation.number.ValidatedFloat;
import me.fzzyhmstrs.fzzy_config.validation.number.ValidatedInt;
import me.fzzyhmstrs.fzzy_config.validation.number.ValidatedNumber;
import net.minecraft.resources.Identifier;
import org.jetbrains.annotations.NotNull;

@Version(version = 5)
@Translatable.Name("HUD Configuration")
@Translatable.Desc("§7Configure HUD elements")
public class HUDConfig extends Config {
    /// Version 4: the big catch glow got new defaults (45% strength, 2.5 length). Anyone still on the old
    /// defaults (34%, 1) moves to the new ones; a value they changed themselves is left alone.
    @Override
    public void update(int deserializedVersion) {
        if (deserializedVersion < 4) {
            if (bigCatchGlowOpacity.get() == 34) bigCatchGlowOpacity.validateAndSet(45);
            if (bigCatchGlowLength.get() == 1.0f) bigCatchGlowLength.validateAndSet(2.5f);
        }
        // Version 5: updating your stats from /collections is off unless you turn it on
        if (deserializedVersion < 5) statsFromCollections.validateAndSet(false);
    }

    public HUDConfig() {
        super(Identifier.fromNamespaceAndPath(FishOnMCExtras.MOD_ID, "hud_config"));
    }

    @Name("Use FOE+'s XP bars")
    @Desc("§7Off: XP bars look like the game's (a line with the numbers after it, like a pet's tooltip). On: FOE+'s own filled bars")
    public ValidatedBoolean foeXpBars = new ValidatedBoolean(false);

    @Name("Short rarity badges")
    @Desc("§7On: the rarity badges in the HUDs (Quests, All-Time Stats, Session Stats and the rest) are short: the first letter on the rarity's color (C, R, E, L, M, G for gigantic, and A, M, T, F for the variants)")
    public ValidatedBoolean shortRarityBadges = new ValidatedBoolean(false);

    @Name("Short badges in chat")
    @Desc("§7On: the rank, rarity and variant badges in chat are short (the first letter on the badge's color): players' ranks (ANGLER, STAFF...), pets, catches and FOE+'s own lines")
    public ValidatedBoolean chatShortRarityBadges = new ValidatedBoolean(false);

    @Name("Profile Element")
    @Desc("§7Your name, level, balance and face, in a box (only with the FOE-R HUD Style, in place of the top bar)")
    public ConfigGroup profileElementGroup = new ConfigGroup("profile_element_group");

    @Name("Show Profile Element")
    public ValidatedBoolean showProfileElement = new ValidatedBoolean(true);

    @Name("X Position in %")
    public ValidatedInt profileElementXPosition = new ValidatedInt(1, 100, 0, ValidatedNumber.WidgetType.SLIDER);

    @Name("Y Position in %")
    public ValidatedInt profileElementYPosition = new ValidatedInt(2, 100, 0, ValidatedNumber.WidgetType.SLIDER);

    @Name("Anchor point")
    public ValidatedChoice<Alignment> profileElementAlignment = new ValidatedChoice<>(Alignment.TOP_LEFT, Alignment.getTopCorners(), new ValidatedEnum<>(Alignment.class).instanceEntry(), ValidatedChoice.WidgetType.CYCLING);

    @Name("Border color")
    @Desc("§7The color of the box's ring and the nibs on its bars. Click to pick one; Default is gold")
    public ValidatedString profileElementBorderColor = new ValidatedString("");

    @Name("Box color")
    @Desc("§7The color of the box's glass (and its bars). Click to pick one; Default is FOE-R's dark glass")
    public ValidatedString profileElementBoxColor = new ValidatedString("");

    @Name("Box opacity in %")
    public ValidatedInt profileElementOpacity = new ValidatedInt(81, 100, 0, ValidatedNumber.WidgetType.SLIDER);

    @Name("XP bar color")
    @Desc("§7The color of this HUD's XP bar. Click to pick one; Default is the bar's own color")
    public ValidatedString profileElementXpBarColor = new ValidatedString("");

    @ConfigGroup.Pop
    @Name("Scale")
    @Desc("§7This will scale based on the ratio. So 0.5 would be half the size")
    public ValidatedFloat profileElementScale = ValidatedNumber.withIncrement(new ValidatedFloat(1.0f, 2.0f, 0.1f), 0.05f);

    @Name("Location Element")
    @Desc("§7Where you are, the weather, the time and the climate, in a box (only with the FOE-R HUD Style, in place of the top bar)")
    public ConfigGroup locationElementGroup = new ConfigGroup("location_element_group");

    @Name("Show Location Element")
    public ValidatedBoolean showLocationElement = new ValidatedBoolean(true);

    @Name("Show spot")
    @Desc("§7The spot you're at within the place, after its name (Amazon River · Big Bear Dock). Off: just the place")
    public ValidatedBoolean locationElementShowSpot = new ValidatedBoolean(true);

    @Name("X Position in %")
    public ValidatedInt locationElementXPosition = new ValidatedInt(1, 100, 0, ValidatedNumber.WidgetType.SLIDER);

    @Name("Y Position in %")
    public ValidatedInt locationElementYPosition = new ValidatedInt(2, 100, 0, ValidatedNumber.WidgetType.SLIDER);

    @Name("Anchor point")
    public ValidatedChoice<Alignment> locationElementAlignment = new ValidatedChoice<>(Alignment.TOP_RIGHT, Alignment.getTopCorners(), new ValidatedEnum<>(Alignment.class).instanceEntry(), ValidatedChoice.WidgetType.CYCLING);

    @Name("Border color")
    @Desc("§7The color of the box's ring and the nibs on its bars. Click to pick one; Default is the location's own color")
    public ValidatedString locationElementBorderColor = new ValidatedString("");

    @Name("Box color")
    @Desc("§7The color of the box's glass (and its bars). Click to pick one; Default is FOE-R's dark glass")
    public ValidatedString locationElementBoxColor = new ValidatedString("");

    @Name("Box opacity in %")
    public ValidatedInt locationElementOpacity = new ValidatedInt(81, 100, 0, ValidatedNumber.WidgetType.SLIDER);

    @ConfigGroup.Pop
    @Name("Scale")
    @Desc("§7This will scale based on the ratio. So 0.5 would be half the size")
    public ValidatedFloat locationElementScale = ValidatedNumber.withIncrement(new ValidatedFloat(1.0f, 2.0f, 0.1f), 0.05f);

    @Name("Hotbar Element")
    @Desc("§7This the hotbar element")
    public ConfigGroup hotbarElementGroup = new ConfigGroup("hotbar_element_group");

    @Name("Show Hotbar Element")
    public ValidatedBoolean showHotbarElement = new ValidatedBoolean(true);

    @Name("X Position in %")
    public ValidatedInt hotbarElementXPosition = new ValidatedInt(50, 100, 0, ValidatedNumber.WidgetType.SLIDER);

    @Name("Y Position in %")
    public ValidatedInt hotbarElementYPosition = new ValidatedInt(2, 100, 0, ValidatedNumber.WidgetType.SLIDER);

    @Name("Anchor point")
    public ValidatedChoice<Alignment> hotbarElementAlignment = new ValidatedChoice<>(Alignment.BOTTOM, Alignment.getBottom(), new ValidatedEnum<>(Alignment.class).instanceEntry(), ValidatedChoice.WidgetType.CYCLING);

    @Name("Scale")
    @Desc("§7This will scale based on the ratio. So 0.5 would be half the size")
    public ValidatedFloat hotbarElementScale = ValidatedNumber.withIncrement(new ValidatedFloat(1.0f, 2.0f, 0.1f), 0.05f);

    @Name("Hotbar Options")
    @Desc("§7Options for the hotbar")
    public ConfigGroup hotbarOptions = new ConfigGroup("hotbar_options_group");

    @Name("Show Armor")
    public ValidatedBoolean showHotbarArmor = new ValidatedBoolean(true);

    @Name("Show Fishing Parts")
    public ValidatedBoolean showHotbarParts = new ValidatedBoolean(true);

    @Name("Show Active Bait")
    public ValidatedBoolean showHotbarBait = new ValidatedBoolean(true);

    @ConfigGroup.Pop
    @ConfigGroup.Pop
    @Name("Show Tacklebox Lock")
    public ValidatedBoolean showBaitLock = new ValidatedBoolean(true);

    @Name("Pet Element")
    @Desc("§7Your pet, its level and rating, in a box (only with the FOE-R HUD Style)")
    public ConfigGroup petElementGroup = new ConfigGroup("pet_element_group");

    @Name("Show Pet Element")
    public ValidatedBoolean showPetElement = new ValidatedBoolean(true);

    @Name("Pet XP")
    @Desc("§7BAR_AND_NUMBERS: the bar and (251.50K/470.00K)\nBAR: just the bar\nHIDDEN: no XP bar")
    public ValidatedEnum<dannypx.foe.type.PetXpStyle> petElementXp = new ValidatedEnum<>(dannypx.foe.type.PetXpStyle.BAR, ValidatedEnum.WidgetType.CYCLING);

    @Name("XP bar color")
    @Desc("§7The color of this HUD's XP bar. Click to pick one; Default is the bar's own color")
    public ValidatedString petElementXpBarColor = new ValidatedString("");

    @Name("Color around the pet")
    @Desc("§7Rating: the color of the pet's rating (Excellent is aqua), the default. Rarity: the color of its rarity (Legendary is orange)")
    public ValidatedEnum<dannypx.foe.type.PetFrameColor> petElementFrameColor = new ValidatedEnum<>(dannypx.foe.type.PetFrameColor.RATING, ValidatedEnum.WidgetType.CYCLING);

    @Name("Green Max Luck")
    @Desc("§7The ♣ for Max Luck in green. Off: in the Luck color")
    public ValidatedBoolean petElementGreenLuck = new ValidatedBoolean(true);

    @Name("Show the held item bar")
    @Desc("§7The bar under the box with the item the pet holds")
    public ValidatedBoolean petElementHeldItem = new ValidatedBoolean(true);

    @Name("Border color")
    @Desc("§7The color of the box's ring and the nibs on its bars. Click to pick one; Default is the pet's rating (or rarity) color")
    public ValidatedString petElementBorderColor = new ValidatedString("");

    @Name("Box color")
    @Desc("§7The color of the box's glass (and its bars). Click to pick one; Default is FOE-R's dark glass")
    public ValidatedString petElementBoxColor = new ValidatedString("");

    @Name("Box opacity in %")
    public ValidatedInt petElementOpacity = new ValidatedInt(81, 100, 0, ValidatedNumber.WidgetType.SLIDER);

    @Name("X Position in %")
    public ValidatedInt petElementXPosition = new ValidatedInt(1, 100, 0, ValidatedNumber.WidgetType.SLIDER);

    @Name("Y Position in %")
    public ValidatedInt petElementYPosition = new ValidatedInt(15, 100, 0, ValidatedNumber.WidgetType.SLIDER);

    @Name("Anchor point")
    public ValidatedChoice<Alignment> petElementAlignment = new ValidatedChoice<>(Alignment.TOP_LEFT, Alignment.getTopCorners(), new ValidatedEnum<>(Alignment.class).instanceEntry(), ValidatedChoice.WidgetType.CYCLING);

    @ConfigGroup.Pop
    @Name("Scale")
    @Desc("§7This will scale based on the ratio. So 0.5 would be half the size")
    public ValidatedFloat petElementScale = ValidatedNumber.withIncrement(new ValidatedFloat(1.0f, 2.0f, 0.1f), 0.05f);

    @Name("Notifier Element")
    @Desc("§7Options for the notifier")
    public ConfigGroup notifierElementGroup = new ConfigGroup("notifier_element_group");

    @Name("Show Notifier Element")
    public ValidatedBoolean showNotifierElement = new ValidatedBoolean(true);

    @Name("X Position in %")
    public ValidatedInt notifierElementXPosition = new ValidatedInt(1, 100, 0, ValidatedNumber.WidgetType.SLIDER);

    @Name("Y Position in %")
    public ValidatedInt notifierElementYPosition = new ValidatedInt(2, 100, 0, ValidatedNumber.WidgetType.SLIDER);

    @Name("Anchor point")
    public ValidatedChoice<Alignment> notifierElementAlignment = new ValidatedChoice<>(Alignment.BOTTOM_RIGHT, Alignment.getCorners(), new ValidatedEnum<>(Alignment.class).instanceEntry(), ValidatedChoice.WidgetType.CYCLING);

    @Name("Scale")
    @Desc("§7This will scale based on the ratio. So 0.5 would be half the size")
    public ValidatedFloat notifierElementScale = ValidatedNumber.withIncrement(new ValidatedFloat(1.0f, 2.0f, 0.1f), 0.05f);

    @Name("Fish catches")
    @Desc("§7The notification when you catch a fish")
    public ConfigGroup catchingOptions = new ConfigGroup("catching_options_group");

    @Name("Show notification when catching fish")
    public ValidatedBoolean showFishCatchNotification = new ValidatedBoolean(true);

    @Name("Fish catch style")
    @Desc("§7Floating: words in the middle of the screen (move them in Move HUDs)\nBox: the notification box\nBoth: the two together")
    public ValidatedEnum<CatchPopupStyle> fishCatchStyle = new ValidatedEnum<>(CatchPopupStyle.FOE, ValidatedEnum.WidgetType.CYCLING);

    @Name("Show drystreak in notification when catching fish")
    public ValidatedBoolean showFishDrystreakNotification = new ValidatedBoolean(true);

    @ConfigGroup.Pop
    @Name("Fish dismissal time")
    @Desc("§7How long in seconds, before the notification dismisses")
    public ValidatedInt fishDismissalTime = new ValidatedInt(15, 60, 0, ValidatedNumber.WidgetType.SLIDER);

    @Name("Pet catches")
    @Desc("§7The notification when you pull a pet")
    public ConfigGroup petCatchOptions = new ConfigGroup("pet_catch_options_group");

    @Name("Show notification when catching pets")
    public ValidatedBoolean showPetCatchNotification = new ValidatedBoolean(true);

    @Name("Pet catch style")
    @Desc("§7Floating: the pet in the middle of the screen, like a fish (its rating and its four stats; move it in Move HUDs, where it has its own box)\nBox: the notification box\nBoth: the two together")
    public ValidatedEnum<CatchPopupStyle> petCatchStyle = new ValidatedEnum<>(CatchPopupStyle.FOE, ValidatedEnum.WidgetType.CYCLING);

    @Name("Show drystreak in notification when catching pets")
    public ValidatedBoolean showPetsDrystreakNotification = new ValidatedBoolean(true);

    @ConfigGroup.Pop
    @Name("Pet dismissal time")
    @Desc("§7How long in seconds, before the notification dismisses")
    public ValidatedInt petDismissalTime = new ValidatedInt(15, 60, 0, ValidatedNumber.WidgetType.SLIDER);

    @Name("Other items")
    @Desc("§7The notification when you pull something else (shards, capsules...)")
    public ConfigGroup otherItemOptions = new ConfigGroup("other_item_options_group");

    @Name("Show notification when catching other items")
    public ValidatedBoolean showOtherItemCatchNotification = new ValidatedBoolean(true);

    @Name("Show drystreak in notification when catching other items")
    public ValidatedBoolean showOtherItemDrystreakNotification = new ValidatedBoolean(true);

    @ConfigGroup.Pop
    @Name("Other items dismissal time")
    @Desc("§7How long in seconds, before the notification dismisses")
    public ValidatedInt otherDismissalTime = new ValidatedInt(15, 60, 0, ValidatedNumber.WidgetType.SLIDER);

    @Name("Crew")
    @Desc("§7The notification when your crew come online or go offline")
    public ConfigGroup crewOptions = new ConfigGroup("crew_options_group");

    @Name("Show notification when crew join/leave the server (status)")
    public ValidatedBoolean showCrewStatusNotification = new ValidatedBoolean(true);

    @ConfigGroup.Pop
    @Name("Crew status dismissal time")
    @Desc("§7How long in seconds, before the notification dismisses")
    public ValidatedInt crewDismissalTime = new ValidatedInt(10, 60, 0, ValidatedNumber.WidgetType.SLIDER);

    @Name("Quests")
    @Desc("§7The notification when you complete a quest")
    public ConfigGroup questOptions = new ConfigGroup("quest_options_group");

    @Name("Show notification when completing quests")
    public ValidatedBoolean showQuestCompletionNotification = new ValidatedBoolean(true);

    @ConfigGroup.Pop
    @Name("Quest completion dismissal time")
    @Desc("§7How long in seconds, before the notification dismisses")
    public ValidatedInt questDismissalTime = new ValidatedInt(15, 60, 0, ValidatedNumber.WidgetType.SLIDER);

    @Name("Inventory filling up")
    @Desc("§7The notification when your inventory is nearly full")
    public ConfigGroup emptySlotsOptions = new ConfigGroup("empty_slots_options_group");

    @Name("Show notification when nearing full inventory")
    public ValidatedBoolean showEmptySlotsNotification = new ValidatedBoolean(true);

    @ConfigGroup.Pop
    @ConfigGroup.Pop
    @Name("Show notification when empty slots left")
    @Desc("§7How many empty slots before it shows the notification")
    public ValidatedInt showNotificationAtEmptySlots = new ValidatedInt(3, 36, 0, ValidatedNumber.WidgetType.SLIDER);

    @Name("Chat Lines")
    @Desc("§7FOE+'s own lines in chat: pets, variants, Gigantic, shards, capsules, bottles, amulets, crew and friends")
    public ConfigGroup chatLinesGroup = new ConfigGroup("chat_lines_group");

    @Name("Chat message when you pull a pet")
    @Desc("§7Rarity, rating % and dry streak of every pet you catch, in chat")
    public ValidatedBoolean showPetCatchChat = new ValidatedBoolean(true);

    @Name("Chat message when you catch a variant")
    @Desc("§7Albino, Melanistic, Trophy and Fabled catches with the fish and its dry streak, in chat")
    public ValidatedBoolean showVariantCatchChat = new ValidatedBoolean(true);

    @Name("Chat message when you catch a Gigantic")
    @Desc("§7The fish and your Gigantic dry streak, in chat")
    public ValidatedBoolean showGiganticCatchChat = new ValidatedBoolean(true);

    @Name("Chat message when you pull a shard")
    @Desc("§7The shard and your shard dry streak (fish since your last shard of any climate), in chat")
    public ValidatedBoolean showShardChat = new ValidatedBoolean(true);

    @Name("Chat message when you pull an Infusion Capsule")
    @Desc("§7The capsule and your Infusion Capsule dry streak, in chat")
    public ValidatedBoolean showInfusionCapsuleChat = new ValidatedBoolean(true);

    @Name("Chat message when you pull a Lightning in a Bottle")
    @Desc("§7The bottle and your Lightning Bottle dry streak, in chat")
    public ValidatedBoolean showLightningBottleChat = new ValidatedBoolean(true);

    @Name("Chat message when you pull a Prospecting Amulet")
    @Desc("§7The amulet and your Prospecting Amulet dry streak, in chat")
    public ValidatedBoolean showProspectingAmuletChat = new ValidatedBoolean(true);

    @Name("Rare pull lines: smallest dry streak shown")
    @Desc("§7FOE+'s shard, capsule, bottle and amulet lines only show when the dry streak is at least this (below it, the server's own line shows). 0 shows them all")
    public ValidatedInt rarePullChatMinStreak = new ValidatedInt(0, 100000, 0, ValidatedNumber.WidgetType.TEXTBOX);

    @Name("Rare pull lines: your own text")
    @Desc("§7Leave empty for FOE+'s line. Otherwise your text, with & color codes and %item% %count% %streak%. Example: &d%item% &7after &f%streak% &7catches")
    public ValidatedString rarePullChatText = new ValidatedString("");

    @Name("Hide the server's line when FOE+ has its own")
    @Desc("§7The server's \"RARE CATCH!\" line for a shard, capsule, bottle or amulet, and its \"PET DROP!\" line, are hidden while FOE+'s line for it is on. Everything is still counted")
    public ValidatedBoolean hideServerPullLines = new ValidatedBoolean(true);

    @Name("Hide the CRYPTID SIGHTING lines")
    @Desc("§7The server's \"CRYPTID SIGHTING » Your fish was swallowed whole.\" lines are hidden from chat. Their sounds still play and they're still counted")
    public ValidatedBoolean hideCryptidChat = new ValidatedBoolean(false);

    @Name("Teleport button on event lines")
    @Desc("§7Under a chat line about an event at a place (a Fish Frenzy, the Fabled fish, a mini event), a [Teleport] button: it opens /travel and takes you to your favorite spot there (★ on the travel map), or its first spot")
    public ValidatedBoolean eventTeleportButton = new ValidatedBoolean(true);

    @Name("Chat line when a crew member comes online / goes offline")
    @Desc("§7[FOE+] CREW Ewiksen is online")
    public ValidatedBoolean crewStatusChat = new ValidatedBoolean(true);

    @Name("Chat line when a friend comes online / goes offline")
    @Desc("§7Friends you added with /foe friend add <name>")
    public ValidatedBoolean friendStatusChat = new ValidatedBoolean(true);

    @Name("Your stats for each Fish Frenzy")
    @Desc("§7When a Fish Frenzy ends: what you caught at its place while it was on. Only if you fished in it")
    public ValidatedBoolean eventStatsFrenzyChat = new ValidatedBoolean(true);

    @Name("Your stats for each mini event")
    @Desc("§7When a mini event ends: what you caught at its place while it was on. Only if you fished in it")
    public ValidatedBoolean eventStatsMiniChat = new ValidatedBoolean(true);

    @Name("Your stats for the Christmas event")
    @Desc("§7When the Christmas event ends: what you caught while it was on, your Candy Canes and your best pets. Only if you fished in it")
    public ValidatedBoolean eventStatsChristmasChat = new ValidatedBoolean(true);

    @Name("Your stats for each Gold Rush")
    @Desc("§7When a Gold Rush ends: the shards you caught (and your best Gold Rush yet) and your fish, anywhere. Only if you fished in it")
    public ValidatedBoolean eventStatsGoldRushChat = new ValidatedBoolean(true);

    @ConfigGroup.Pop
    @Name("Your last session in chat when you join")
    @Desc("§7The first time you join after starting the game: what you fished, pulled and earned last time, with a button to open its Session Summary card")
    public ValidatedBoolean lastSessionChat = new ValidatedBoolean(true);

    @Name("HUD style")
    @Desc("§7FOE+: FOE+'s panels and the top bar. FOE-R: the look FOE-R's HUDs have (a see-through box between dark bars), with profile, pet and location boxes in place of the top bar. Each HUD can have its own style in the HUD Editor")
    public ValidatedEnum<dannypx.foe.type.HudStyle> hudStyle = new ValidatedEnum<>(dannypx.foe.type.HudStyle.FOE_PLUS, ValidatedEnum.WidgetType.CYCLING);

    // FOE-style info panels (ported from FOECollab)
    @Name("Info panel border style")
    @Desc("§7Border style of the Contest, Quests, Daily Quests and All-Time Stats panels")
    public ValidatedEnum<PanelTheme> panelTheme = new ValidatedEnum<>(PanelTheme.CLEAN_ROUNDED, ValidatedEnum.WidgetType.CYCLING);

    @Name("Contest Panel")
    @Desc("§7Contest timer, type, location and top 3")
    public ConfigGroup contestPanelGroup = new ConfigGroup("contestPanel_group");

    @Name("Show Contest Panel")
    public ValidatedBoolean showContestPanel = new ValidatedBoolean(true);

    @Name("Refresh every minute")
    @Desc("§7Quietly run /contest once a minute during a contest (the chat output is hidden)")
    public ValidatedBoolean contestAutoRefresh = new ValidatedBoolean(true);

    @Name("Refresh on a new personal best")
    @Desc("§7Run /contest when you catch a bigger qualifying fish at the contest location")
    public ValidatedBoolean contestRefreshOnBest = new ValidatedBoolean(true);

    @Name("Show best bait")
    @Desc("§7Look up the best bait for the current contest in the bait sheet")
    public ValidatedBoolean showContestBestBait = new ValidatedBoolean(true);

    @Name("Best bait as pictures")
    @Desc("§7Show the best baits as their pictures in a row, instead of by name (one or the other, never both)")
    public ValidatedBoolean contestBaitPictures = new ValidatedBoolean(false);

    @Name("Show every best bait")
    @Desc("§7List every best bait in the box. Off: only the best one, with the rest when you hover it (chat open)")
    public ValidatedBoolean contestAllBaits = new ValidatedBoolean(false);

    @Name("Bait sheet link")
    @Desc("§7Google Sheets link (shared 'anyone with the link'). Columns: Location, Family, Fish, Rarity, Habitat, Bait Strategy")
    public ValidatedString contestBaitSheetUrl = new ValidatedString.Builder("https://docs.google.com/spreadsheets/d/1CJDgpV0FFdlJ4RuuZIHJEoZ02FJiCWRG/edit?usp=sharing").withCorrector().build();

    // (until 1.1.17 this was experimentalContestHeads, off to start with: the new name turns it on for everyone once)
    @Name("Player heads in the Contest HUD")
    @Desc("§7Each of the top three's head beside their medal in the Contest HUD (from their skin, when they're on your server's player list). Also in O → HUDs")
    public ValidatedBoolean contestHeads = new ValidatedBoolean(true);

    @Name("X Position in %")
    public ValidatedInt contestPanelXPosition = new ValidatedInt(1, 100, 0, ValidatedNumber.WidgetType.SLIDER);

    @Name("Y Position in %")
    public ValidatedInt contestPanelYPosition = new ValidatedInt(2, 100, 0, ValidatedNumber.WidgetType.SLIDER);

    @Name("Anchor point")
    public ValidatedChoice<Alignment> contestPanelAlignment = new ValidatedChoice<>(Alignment.TOP_LEFT, Alignment.getCornersAndCenters(), new ValidatedEnum<>(Alignment.class).instanceEntry(), ValidatedChoice.WidgetType.CYCLING);

    @Name("Background opacity in %")
    public ValidatedInt contestPanelOpacity = new ValidatedInt(40, 100, 0, ValidatedNumber.WidgetType.SLIDER);

    @ConfigGroup.Pop
    @Name("Scale")
    @Desc("§7This will scale based on the ratio. So 0.5 would be half the size")
    public ValidatedFloat contestPanelScale = ValidatedNumber.withIncrement(new ValidatedFloat(1.0f, 2.0f, 0.1f), 0.05f);

    @Name("Daily Quests Panel")
    @Desc("§7Your unfinished daily missions")
    public ConfigGroup dailyQuestPanelGroup = new ConfigGroup("dailyQuestPanel_group");

    @Name("Show Daily Quests Panel")
    public ValidatedBoolean showDailyQuestPanel = new ValidatedBoolean(true);

    @Name("Number each mission")
    @Desc("§7#1, #2... before each mission in the Daily Quests panel")
    public ValidatedBoolean dailyQuestNumbers = new ValidatedBoolean(false);

    @Name("Short rarity badges")
    @Desc("§7Short: the rarity badges in this panel are the first letter on the rarity's color. Full: the server's badges. Default: as Short rarity badges says for every HUD")
    public ValidatedEnum<dannypx.foe.type.BadgeLength> dailyQuestBadges = new ValidatedEnum<>(dannypx.foe.type.BadgeLength.DEFAULT, ValidatedEnum.WidgetType.CYCLING);

    @Name("Place names in the middle")
    @Desc("§7Each place's name (Hawaii, Anywhere) centered over its quests, whatever the panel's text alignment")
    public ValidatedBoolean dailyQuestCenterPlaces = new ValidatedBoolean(true);

    @Name("Update after every catch")
    @Desc("§7Quietly reads Daily Missions from /menu after each catch (the menu never shows), so progress is exact")
    public ValidatedBoolean dailyQuestAutoRefresh = new ValidatedBoolean(true);

    @Name("Warn before an Anywhere daily quest is done")
    @Desc("§7\"You are about to complete daily quest\" in big red letters at the top of the screen for 5 seconds, when the last Anywhere mission left is one away")
    public ValidatedBoolean questWarningAnywhere = new ValidatedBoolean(true);

    @Name("Warn before a location's daily quest is done")
    @Desc("§7\"You are about to complete Everglades daily quest\" in big red letters at the top of the screen for 5 seconds, when the last mission left for a place is one away")
    public ValidatedBoolean questWarningLocation = new ValidatedBoolean(true);

    @Name("X Position in %")
    public ValidatedInt dailyQuestPanelXPosition = new ValidatedInt(1, 100, 0, ValidatedNumber.WidgetType.SLIDER);

    @Name("Y Position in %")
    public ValidatedInt dailyQuestPanelYPosition = new ValidatedInt(18, 100, 0, ValidatedNumber.WidgetType.SLIDER);

    @Name("Anchor point")
    public ValidatedChoice<Alignment> dailyQuestPanelAlignment = new ValidatedChoice<>(Alignment.TOP_LEFT, Alignment.getCornersAndCenters(), new ValidatedEnum<>(Alignment.class).instanceEntry(), ValidatedChoice.WidgetType.CYCLING);

    @Name("Background opacity in %")
    public ValidatedInt dailyQuestPanelOpacity = new ValidatedInt(40, 100, 0, ValidatedNumber.WidgetType.SLIDER);

    @ConfigGroup.Pop
    @Name("Scale")
    @Desc("§7This will scale based on the ratio. So 0.5 would be half the size")
    public ValidatedFloat dailyQuestPanelScale = ValidatedNumber.withIncrement(new ValidatedFloat(1.0f, 2.0f, 0.1f), 0.05f);

    @Name("All-Time Stats Panel")
    @Desc("§7Fish caught, fish/hour, rarities and variants")
    public ConfigGroup statsPanelGroup = new ConfigGroup("statsPanel_group");

    @Name("Show All-Time Stats Panel")
    public ValidatedBoolean showStatsPanel = new ValidatedBoolean(true);

    @Name("Update from /collections")
    @Desc("§7Off: opening /collections changes nothing. On: opening it puts the server's own counts in: fish caught, each rarity, Gigantic and the variants (Albino, Melanistic, Trophy, Fabled). Dry streaks stay. A copy is kept first (O → My stats → Restore a Backup)")
    public ValidatedBoolean statsFromCollections = new ValidatedBoolean(false);

    @Name("Text alignment")
    @Desc("§7Follow corner (right when the panel is on the right), or always left, centered or right")
    public ValidatedEnum<dannypx.foe.type.TextAlign> statsPanelTextAlign = new ValidatedEnum<>(dannypx.foe.type.TextAlign.AUTO, ValidatedEnum.WidgetType.CYCLING);

    @Name("Show catch rate")
    @Desc("§7The catch rate after Caught (\"Caught 12345 87.2%\"), in the All-Time Stats and Session Stats HUDs")
    public ValidatedBoolean statsPanelShowCatchRate = new ValidatedBoolean(true);

    @Name("Show percentages")
    @Desc("§7The % after each count, in the All-Time Stats and Session Stats HUDs. Off: only the counts and dry streaks (the catch rate after Caught has its own setting)")
    public ValidatedBoolean statsPanelShowPercent = new ValidatedBoolean(true);

    @Name("Dry streaks: regular fish")
    @Desc("§7Fish caught since your last of each rarity (\"Mythical 57547 (312)\"), in the All-Time Stats and Session Stats HUDs")
    public ValidatedBoolean statsPanelShowRarityDry = new ValidatedBoolean(true);

    @Name("Dry streaks: variants")
    @Desc("§7Fish caught since your last Albino, Melanistic, Trophy, Fabled, Candy Cane and Gigantic (\"Albino 21 (5185)\"), in the All-Time Stats and Session Stats HUDs")
    public ValidatedBoolean statsPanelShowVariantDry = new ValidatedBoolean(true);

    @Name("Show gigantic fish")
    public ValidatedBoolean statsPanelShowGigantic = new ValidatedBoolean(true);

    @Name("Show Infusion Capsules")
    @Desc("§7How many you've pulled, and the dry streak (Blood Moon catches since the last one)")
    public ValidatedBoolean statsPanelShowCapsules = new ValidatedBoolean(true);

    @Name("Show Lightning Bottles")
    @Desc("§7How many you've pulled, and the dry streak (catches in a thunderstorm or supercell since the last one)")
    public ValidatedBoolean statsPanelShowBottles = new ValidatedBoolean(true);

    @Name("Show fish value and XP")
    @Desc("§7At the bottom: what your caught fish were worth and the XP they gave, in total and per hour of fish time")
    public ValidatedBoolean statsPanelShowValueXp = new ValidatedBoolean(false);

    @Name("Show pet rarities")
    @Desc("§7Under Pets: how many pets of each rarity you've pulled, their share of your pets, and each one's dry streak")
    public ValidatedBoolean statsPanelShowPetRarities = new ValidatedBoolean(false);

    @Name("Count reward pets")
    @Desc("§7Pets from contests, quests, events and daily missions are added to the Pets total (All-Time and Session Stats)")
    public ValidatedBoolean statsCountRewardPets = new ValidatedBoolean(false);

    @Name("Count reward shards")
    @Desc("§7Shards from contests, quests, events, daily missions and strongboxes are added to the Shards total (All-Time and Session Stats)")
    public ValidatedBoolean statsCountRewardShards = new ValidatedBoolean(false);

    @Name("X Position in %")
    public ValidatedInt statsPanelXPosition = new ValidatedInt(1, 100, 0, ValidatedNumber.WidgetType.SLIDER);

    @Name("Y Position in %")
    public ValidatedInt statsPanelYPosition = new ValidatedInt(18, 100, 0, ValidatedNumber.WidgetType.SLIDER);

    @Name("Anchor point")
    public ValidatedChoice<Alignment> statsPanelAlignment = new ValidatedChoice<>(Alignment.TOP_RIGHT, Alignment.getCornersAndCenters(), new ValidatedEnum<>(Alignment.class).instanceEntry(), ValidatedChoice.WidgetType.CYCLING);

    @Name("Background opacity in %")
    public ValidatedInt statsPanelOpacity = new ValidatedInt(40, 100, 0, ValidatedNumber.WidgetType.SLIDER);

    @ConfigGroup.Pop
    @Name("Scale")
    @Desc("§7This will scale based on the ratio. So 0.5 would be half the size")
    public ValidatedFloat statsPanelScale = ValidatedNumber.withIncrement(new ValidatedFloat(1.0f, 2.0f, 0.1f), 0.05f);

    @Name("Session Stats Panel")
    @Desc("§7Everything All-Time Stats shows, for this session only (until you close the game). Gigantic, capsules and bottles follow the All-Time Stats settings")
    public ConfigGroup sessionStatsPanelGroup = new ConfigGroup("sessionStatsPanel_group");

    @Name("Show Session Stats Panel")
    public ValidatedBoolean showSessionStatsPanel = new ValidatedBoolean(true);

    @Name("Keep my session when I disconnect")
    @Desc("§7On: a session lasts until you close the game, so a time out or a relog doesn't start it over. Off: a new one each time you disconnect")
    public ValidatedBoolean sessionKept = new ValidatedBoolean(true);

    @Name("X Position in %")
    public ValidatedInt sessionStatsPanelXPosition = new ValidatedInt(26, 100, 0, ValidatedNumber.WidgetType.SLIDER);

    @Name("Y Position in %")
    public ValidatedInt sessionStatsPanelYPosition = new ValidatedInt(18, 100, 0, ValidatedNumber.WidgetType.SLIDER);

    @Name("Anchor point")
    public ValidatedChoice<Alignment> sessionStatsPanelAlignment = new ValidatedChoice<>(Alignment.TOP_RIGHT, Alignment.getCornersAndCenters(), new ValidatedEnum<>(Alignment.class).instanceEntry(), ValidatedChoice.WidgetType.CYCLING);

    @Name("Background opacity in %")
    public ValidatedInt sessionStatsPanelOpacity = new ValidatedInt(40, 100, 0, ValidatedNumber.WidgetType.SLIDER);

    @ConfigGroup.Pop
    @Name("Scale")
    public ValidatedFloat sessionStatsPanelScale = ValidatedNumber.withIncrement(new ValidatedFloat(1.0f, 2.0f, 0.1f), 0.05f);

    @Name("Quests Panel")
    @Desc("§7Quests for your current location")
    public ConfigGroup questPanelGroup = new ConfigGroup("questPanel_group");

    @Name("Show Quests Panel")
    public ValidatedBoolean showQuestPanel = new ValidatedBoolean(true);

    @Name("Show location name")
    @Desc("§7The location's name at the top of the panel")
    public ValidatedBoolean questPanelShowLocation = new ValidatedBoolean(false);

    @Name("Short rarity badges")
    @Desc("§7Short: the rarity badges in this panel are the first letter on the rarity's color. Full: the server's badges. Default: as Short rarity badges says for every HUD")
    public ValidatedEnum<dannypx.foe.type.BadgeLength> questPanelBadges = new ValidatedEnum<>(dannypx.foe.type.BadgeLength.DEFAULT, ValidatedEnum.WidgetType.CYCLING);

    @Name("X Position in %")
    public ValidatedInt questPanelXPosition = new ValidatedInt(1, 100, 0, ValidatedNumber.WidgetType.SLIDER);

    @Name("Y Position in %")
    public ValidatedInt questPanelYPosition = new ValidatedInt(2, 100, 0, ValidatedNumber.WidgetType.SLIDER);

    @Name("Anchor point")
    public ValidatedChoice<Alignment> questPanelAlignment = new ValidatedChoice<>(Alignment.BOTTOM_RIGHT, Alignment.getCornersAndCenters(), new ValidatedEnum<>(Alignment.class).instanceEntry(), ValidatedChoice.WidgetType.CYCLING);

    @Name("Background opacity in %")
    public ValidatedInt questPanelOpacity = new ValidatedInt(40, 100, 0, ValidatedNumber.WidgetType.SLIDER);

    @ConfigGroup.Pop
    @Name("Scale")
    @Desc("§7This will scale based on the ratio. So 0.5 would be half the size")
    public ValidatedFloat questPanelScale = ValidatedNumber.withIncrement(new ValidatedFloat(1.0f, 2.0f, 0.1f), 0.05f);

    @Name("Pet Panel")
    @Desc("§7FOE's pet panel: the pet and its item, name, level, XP and rating, and Max Luck / Max Scale / Perfect above the pet (replaces the older pet element while on)")
    public ConfigGroup petPanelGroup = new ConfigGroup("pet_panel_group");

    @Name("Show Pet Panel")
    public ValidatedBoolean showPetPanel = new ValidatedBoolean(true);

    @Name("Pet XP")
    @Desc("§7BAR_AND_NUMBERS: the bar and (251.50K/470.00K)\nBAR: just the bar\nHIDDEN: no XP, the level goes after the name")
    public ValidatedEnum<dannypx.foe.type.PetXpStyle> petPanelXp = new ValidatedEnum<>(dannypx.foe.type.PetXpStyle.BAR, ValidatedEnum.WidgetType.CYCLING);

    @Name("XP bar color")
    @Desc("§7The color of this HUD's XP bar. Click to pick one; Default is the bar's own color")
    public ValidatedString petPanelXpBarColor = new ValidatedString("");

    @Name("Color around the pet")
    @Desc("§7Rating: the color of the pet's rating (Excellent is aqua), the default. Rarity: the color of its rarity (Legendary is orange)")
    public ValidatedEnum<dannypx.foe.type.PetFrameColor> petPanelFrameColor = new ValidatedEnum<>(dannypx.foe.type.PetFrameColor.RATING, ValidatedEnum.WidgetType.CYCLING);

    @Name("Show the item box")
    @Desc("§7The box beside the pet with the item it holds")
    public ValidatedBoolean petPanelItemBox = new ValidatedBoolean(true);

    @Name("Item box in its rarity's color")
    @Desc("§7The box round the item the pet holds in the color of the item's rarity (a Rare Prospecting Amulet: blue). Off: gold")
    public ValidatedBoolean petPanelItemRarityColor = new ValidatedBoolean(false);

    @Name("Box size")
    @Desc("§7How big the boxes with the pet and the item it holds are, in pixels")
    public ValidatedInt petPanelBoxSize = new ValidatedInt(22, 40, 16, ValidatedNumber.WidgetType.SLIDER);

    @Name("Pet picture size")
    @Desc("§7How big the pet is in its box, in pixels (it can't be bigger than the box)")
    public ValidatedInt petPanelPetPictureSize = new ValidatedInt(16, 40, 8, ValidatedNumber.WidgetType.SLIDER);

    @Name("Held item picture size")
    @Desc("§7How big the item it holds is in its box, in pixels (it can't be bigger than the box)")
    public ValidatedInt petPanelItemPictureSize = new ValidatedInt(16, 40, 8, ValidatedNumber.WidgetType.SLIDER);

    @Name("Colored border thickness")
    @Desc("§7How thick the colored border round the boxes is, in half pixels: 2 is the old thin border, 3 a little thicker")
    public ValidatedInt petPanelBorderWidth = new ValidatedInt(3, 8, 1, ValidatedNumber.WidgetType.SLIDER);

    @Name("Show the item line")
    @Desc("§7The line with the name of the item the pet holds")
    public ValidatedBoolean petPanelItemLine = new ValidatedBoolean(true);

    @Name("Max Luck / Scale: just the symbol")
    @Desc("§7Only the ♣ / ⚓ for a pet whose rolls are as good as they get. Off: the symbol and the words (\"♣ Max Luck\")")
    public ValidatedBoolean petPanelMaxIconsOnly = new ValidatedBoolean(false);

    // a new name, so it's back on (green) for everyone
    @Name("Green Max Luck")
    @Desc("§7\"Max Luck\" above the pet in green, with a green ♣. Off: the clover and text in the Luck color")
    public ValidatedBoolean petPanelGreenLuck = new ValidatedBoolean(true);

    @Name("X Position in %")
    public ValidatedInt petPanelXPosition = new ValidatedInt(1, 100, 0, ValidatedNumber.WidgetType.SLIDER);

    @Name("Y Position in %")
    public ValidatedInt petPanelYPosition = new ValidatedInt(2, 100, 0, ValidatedNumber.WidgetType.SLIDER);

    @Name("Anchor point")
    public ValidatedChoice<Alignment> petPanelAlignment = new ValidatedChoice<>(Alignment.TOP_RIGHT, Alignment.getCornersAndCenters(), new ValidatedEnum<>(Alignment.class).instanceEntry(), ValidatedChoice.WidgetType.CYCLING);

    @Name("Background opacity in %")
    public ValidatedInt petPanelOpacity = new ValidatedInt(40, 100, 0, ValidatedNumber.WidgetType.SLIDER);

    @ConfigGroup.Pop
    @Name("Scale")
    public ValidatedFloat petPanelScale = ValidatedNumber.withIncrement(new ValidatedFloat(1.0f, 2.0f, 0.1f), 0.05f);

    @Name("Bait Panel")
    @Desc("§7The bait or lure on your rod and how many are left")
    public ConfigGroup baitPanelGroup = new ConfigGroup("bait_panel_group");

    @Name("Show Bait Panel")
    public ValidatedBoolean showBaitPanel = new ValidatedBoolean(true);

    @Name("X Position in %")
    public ValidatedInt baitPanelXPosition = new ValidatedInt(1, 100, 0, ValidatedNumber.WidgetType.SLIDER);

    @Name("Y Position in %")
    public ValidatedInt baitPanelYPosition = new ValidatedInt(2, 100, 0, ValidatedNumber.WidgetType.SLIDER);

    @Name("Anchor point")
    public ValidatedChoice<Alignment> baitPanelAlignment = new ValidatedChoice<>(Alignment.BOTTOM_LEFT, Alignment.getCornersAndCenters(), new ValidatedEnum<>(Alignment.class).instanceEntry(), ValidatedChoice.WidgetType.CYCLING);

    @Name("Background opacity in %")
    public ValidatedInt baitPanelOpacity = new ValidatedInt(40, 100, 0, ValidatedNumber.WidgetType.SLIDER);

    @ConfigGroup.Pop
    @Name("Scale")
    public ValidatedFloat baitPanelScale = ValidatedNumber.withIncrement(new ValidatedFloat(1.0f, 2.0f, 0.1f), 0.05f);

    @Name("Alerts Panel")
    @Desc("§7Witching Hour and cryptid windows (Titanoboa, Rougarou, Garaboncias, Bessie) with how long they have left")
    public ConfigGroup alertPanelGroup = new ConfigGroup("alert_panel_group");

    @Name("Show Alerts Panel")
    public ValidatedBoolean showAlertPanel = new ValidatedBoolean(true);

    @Name("Witching Hour (Cypress Lake, 12-3 AM)")
    public ValidatedBoolean alertWitchingHour = new ValidatedBoolean(true);

    @Name("Titanoboa (Amazon, 2-4 AM)")
    public ValidatedBoolean alertTitanoboa = new ValidatedBoolean(true);

    @Name("Rougarou (Toledo Bend, 10 PM-12 AM and Full Moons)")
    public ValidatedBoolean alertRougarou = new ValidatedBoolean(true);

    @Name("Garaboncias (Danube, Rainbows)")
    public ValidatedBoolean alertGaraboncias = new ValidatedBoolean(true);

    @Name("Bessie (Great Lakes, 4-6 AM and Blue Moons)")
    public ValidatedBoolean alertBessie = new ValidatedBoolean(true);

    @Name("Fabled events (any location)")
    public ValidatedBoolean alertFabled = new ValidatedBoolean(true);

    @Name("Only alerts for the location you're at")
    public ValidatedBoolean alertsOnlyHere = new ValidatedBoolean(false);

    @Name("During a moon: hide Witching Hour")
    @Desc("§7While a moon is up you're at the moon's cryptids: these ones stay out of the alerts and the Events panel until it sets")
    public ValidatedBoolean alertHideInMoonWitchingHour = new ValidatedBoolean(false);

    @Name("During a moon: hide Titanoboa")
    public ValidatedBoolean alertHideInMoonTitanoboa = new ValidatedBoolean(false);

    @Name("During a moon: hide Bessie at night")
    @Desc("§7Bessie's 4-6 AM window (Bessie in the moon still shows)")
    public ValidatedBoolean alertHideInMoonBessie = new ValidatedBoolean(false);

    @Name("During a moon: hide the Rougarou at night")
    @Desc("§7The Rougarou's 10 PM-12 AM window (the Rougarou in a Full Moon still shows)")
    public ValidatedBoolean alertHideInMoonRougarou = new ValidatedBoolean(false);

    @Name("During a moon: hide Garaboncias")
    public ValidatedBoolean alertHideInMoonGaraboncias = new ValidatedBoolean(false);

    @Name("Show what starts soon (seconds ahead, 0 = off)")
    @Desc("§7How long before a cryptid or the Fabled fish starts it shows as next, in seconds: 90 is 1:30, 180 is 3:00 (up to 15 minutes)")
    public ValidatedInt alertUpcomingSeconds = new ValidatedInt(180, 900, 0, ValidatedNumber.WidgetType.SLIDER);

    @Name("Chat message when an alert starts")
    public ValidatedBoolean alertChat = new ValidatedBoolean(true);

    @Name("Chat message: Witching Hour")
    @Desc("§7FOE+'s line (with its [Teleport] button) when Witching Hour starts. Off: no line for it")
    public ValidatedBoolean alertChatWitchingHour = new ValidatedBoolean(true);

    @Name("Chat message: Titanoboa")
    @Desc("§7FOE+'s line (with its [Teleport] button) when Titanoboa starts. Off: no line for it")
    public ValidatedBoolean alertChatTitanoboa = new ValidatedBoolean(true);

    @Name("Chat message: Bessie")
    @Desc("§7FOE+'s line (with its [Teleport] button) when Bessie comes out (4-6 AM or a Blue Moon). Off: no line for it")
    public ValidatedBoolean alertChatBessie = new ValidatedBoolean(true);

    @Name("Chat message: Rougarou")
    @Desc("§7FOE+'s line (with its [Teleport] button) when the Rougarou comes out (10 PM-12 AM or a Full Moon). Off: no line for it")
    public ValidatedBoolean alertChatRougarou = new ValidatedBoolean(true);

    @Name("Chat message: Garaboncias")
    @Desc("§7FOE+'s line (with its [Teleport] button) when Garaboncias comes out. Off: no line for it")
    public ValidatedBoolean alertChatGaraboncias = new ValidatedBoolean(true);

    @Name("Chat message: Fabled Fish")
    @Desc("§7FOE+'s line (with its [Teleport] button) when a Fabled fish event starts. Off: no line for it")
    public ValidatedBoolean alertChatFabled = new ValidatedBoolean(true);

    @Name("Teleport button in these lines")
    @Desc("§7The [Teleport] button at the end of FOE+'s cryptid and Fabled lines. Off: the lines stay, without the button")
    public ValidatedBoolean alertChatTeleport = new ValidatedBoolean(true);

    @Desc("§7Moved to O → Settings → Sounds, where each alert has its own sound (this only set what they started as)")
    @Name("Sound when an alert starts")
    public ValidatedBoolean alertSound = new ValidatedBoolean(true);

    @Desc("§7Moved to O → Settings → Sounds, where each alert has its own sound (this only set what they started as)")
    @Name("Alert sound")
    public ValidatedEnum<WarningSound> alertSoundType = new ValidatedEnum<>(WarningSound.DIDGERIDOO, ValidatedEnum.WidgetType.CYCLING);

    @Name("X Position in %")
    public ValidatedInt alertPanelXPosition = new ValidatedInt(50, 100, 0, ValidatedNumber.WidgetType.SLIDER);

    @Name("Y Position in %")
    public ValidatedInt alertPanelYPosition = new ValidatedInt(12, 100, 0, ValidatedNumber.WidgetType.SLIDER);

    @Name("Anchor point")
    public ValidatedChoice<Alignment> alertPanelAlignment = new ValidatedChoice<>(Alignment.TOP, Alignment.getCornersAndCenters(), new ValidatedEnum<>(Alignment.class).instanceEntry(), ValidatedChoice.WidgetType.CYCLING);

    @Name("Background opacity in %")
    public ValidatedInt alertPanelOpacity = new ValidatedInt(40, 100, 0, ValidatedNumber.WidgetType.SLIDER);

    @ConfigGroup.Pop
    @Name("Scale")
    public ValidatedFloat alertPanelScale = ValidatedNumber.withIncrement(new ValidatedFloat(1.0f, 2.0f, 0.1f), 0.05f);

    @Name("Events Panel")
    @Desc("§7A Fish Frenzy (where and how long is left of its hour), a Blooming Oasis, a Gold Rush, an active Fabled event (until it's caught), and global Money / XP boosters with their time left")
    public ConfigGroup eventsPanelGroup = new ConfigGroup("events_panel_group");

    @Name("Show Events Panel")
    public ValidatedBoolean showEventsPanel = new ValidatedBoolean(true);

    @Name("Show event descriptions")
    @Desc("§7What an event does, next to its name: \"Shards 1 in 25\" for a Gold Rush, \"+100% Pet Luck\" for a Blooming Oasis")
    public ValidatedBoolean eventsDescriptions = new ValidatedBoolean(false);

    @Name("Show where events are")
    @Desc("§7The place after an event: \"Witching Hour at Cypress Lake\". Off: just \"Witching Hour · 0:36\" (the HUD only; chat still says where)")
    public ValidatedBoolean eventsShowPlaces = new ValidatedBoolean(true);

    @Name("Short place names")
    @Desc("§7The place's short name: \"Toledo\" for Toledo Bend Reservoir, \"GL\" for Great Lakes, \"KW\" for Key West, \"Med\" for Mediterranean Sea (with Show where events are on)")
    public ValidatedBoolean eventsShortPlaces = new ValidatedBoolean(false);

    @Name("Short booster names")
    @Desc("§7\"$ Booster 2x · 59:12\" in place of \"$ Money Booster 2x · 59:12\": the picture says which booster it is")
    public ValidatedBoolean eventsShortBoosters = new ValidatedBoolean(false);

    @Name("Show weather events")
    @Desc("§7Rain showers, thunderstorms, supercells and moons, with how long they have left once FOE+ has seen one end")
    public ValidatedBoolean eventsShowWeather = new ValidatedBoolean(true);

    @Name("Events: Fish Frenzy")
    public ValidatedBoolean eventsShowFrenzy = new ValidatedBoolean(true);

    @Name("Events: Blooming Oasis")
    public ValidatedBoolean eventsShowOasis = new ValidatedBoolean(true);

    @Name("Events: Gold Rush")
    public ValidatedBoolean eventsShowGoldRush = new ValidatedBoolean(true);

    @Name("Events: Rain Shower")
    public ValidatedBoolean eventsShowRain = new ValidatedBoolean(true);

    @Name("Events: Thunderstorm")
    public ValidatedBoolean eventsShowThunderstorm = new ValidatedBoolean(true);

    @Name("Events: Supercell")
    public ValidatedBoolean eventsShowSupercell = new ValidatedBoolean(true);

    @Name("Events: Rainbow")
    @Desc("§7A rainbow (after a storm, +500 Luck): in place of the storm it follows")
    public ValidatedBoolean eventsShowRainbow = new ValidatedBoolean(true);

    @Name("Events: Moons")
    public ValidatedBoolean eventsShowMoon = new ValidatedBoolean(true);

    @Name("Events: Boosters")
    @Desc("§7Money, XP, Luck and Scale boosters that are on")
    public ValidatedBoolean eventsShowBoosters = new ValidatedBoolean(true);

    @Name("Events: Cryptids")
    @Desc("§7Each cryptid has its own switch with the alerts (Witching Hour, Titanoboa, Bessie, Rougarou, Garaboncias)")
    public ValidatedBoolean eventsShowCryptids = new ValidatedBoolean(true);

    @Name("Events: Moon and its cryptids on one line")
    @Desc("§7The moon and the cryptids that come with it (Bessie in a Blue Moon, the Rougarou in a Full Moon) as one line: \"○ Full Moon 🌙 · 1:04\"")
    public ValidatedBoolean eventsCombineMoon = new ValidatedBoolean(false);

    @Name("Events: Fabled Fish")
    public ValidatedBoolean eventsShowFabled = new ValidatedBoolean(true);

    @Name("Check /events quietly now and then")
    @Desc("§7/events and /active, after you join and every 15 minutes, never while a menu is open; their answers are hidden. Syncs the frenzy, the Tackle Shop / Cosmetic Store timers and the booster timers")
    public ValidatedBoolean eventsAutoRefresh = new ValidatedBoolean(true);

    @Name("X Position in %")
    public ValidatedInt eventsPanelXPosition = new ValidatedInt(22, 100, 0, ValidatedNumber.WidgetType.SLIDER);

    @Name("Y Position in %")
    public ValidatedInt eventsPanelYPosition = new ValidatedInt(2, 100, 0, ValidatedNumber.WidgetType.SLIDER);

    @Name("Anchor point")
    public ValidatedChoice<Alignment> eventsPanelAlignment = new ValidatedChoice<>(Alignment.TOP_LEFT, Alignment.getCornersAndCenters(), new ValidatedEnum<>(Alignment.class).instanceEntry(), ValidatedChoice.WidgetType.CYCLING);

    @Name("Background opacity in %")
    public ValidatedInt eventsPanelOpacity = new ValidatedInt(40, 100, 0, ValidatedNumber.WidgetType.SLIDER);

    @ConfigGroup.Pop
    @Name("Scale")
    public ValidatedFloat eventsPanelScale = ValidatedNumber.withIncrement(new ValidatedFloat(1.0f, 2.0f, 0.1f), 0.05f);

    @Name("Mini Event Panel")
    @Desc("§7The mini event from /minievent: when it ends, when daily missions reroll, and every mission's progress")
    public ConfigGroup miniEventPanelGroup = new ConfigGroup("mini_event_panel_group");

    @Name("Show Mini Event Panel")
    public ValidatedBoolean showMiniEventPanel = new ValidatedBoolean(true);

    @Name("Only show at the event's location")
    @Desc("§7Show the panel only while you're at the mini event's location (Kenai River for the Kenai mini event)")
    public ValidatedBoolean miniEventOnlyAtLocation = new ValidatedBoolean(false);

    @Name("Check /minievent quietly now and then")
    @Desc("§7Every 10 minutes and a few seconds after a catch (at most once a minute), never while a menu is open; its answer is hidden")
    public ValidatedBoolean miniEventAutoRefresh = new ValidatedBoolean(true);

    @Name("X Position in %")
    public ValidatedInt miniEventPanelXPosition = new ValidatedInt(99, 100, 0, ValidatedNumber.WidgetType.SLIDER);

    @Name("Y Position in %")
    public ValidatedInt miniEventPanelYPosition = new ValidatedInt(30, 100, 0, ValidatedNumber.WidgetType.SLIDER);

    @Name("Anchor point")
    public ValidatedChoice<Alignment> miniEventPanelAlignment = new ValidatedChoice<>(Alignment.TOP_RIGHT, Alignment.getCornersAndCenters(), new ValidatedEnum<>(Alignment.class).instanceEntry(), ValidatedChoice.WidgetType.CYCLING);

    @Name("Background opacity in %")
    public ValidatedInt miniEventPanelOpacity = new ValidatedInt(40, 100, 0, ValidatedNumber.WidgetType.SLIDER);

    @ConfigGroup.Pop
    @Name("Scale")
    public ValidatedFloat miniEventPanelScale = ValidatedNumber.withIncrement(new ValidatedFloat(1.0f, 2.0f, 0.1f), 0.05f);

    @Name("Event Panel")
    @Desc("§7The server's seasonal event from /event (Christmas): your points, the reward tier you're on and every mission's progress")
    public ConfigGroup seasonEventPanelGroup = new ConfigGroup("season_event_panel_group");

    @Name("Show Event Panel")
    public ValidatedBoolean showSeasonEventPanel = new ValidatedBoolean(true);

    @Name("Check /event quietly now and then")
    @Desc("§7A few minutes after catches (every 15 minutes otherwise), never while a menu is open; the menu stays hidden")
    public ValidatedBoolean seasonEventAutoRefresh = new ValidatedBoolean(true);

    @Name("Hide finished one-time missions")
    public ValidatedBoolean seasonEventHideDone = new ValidatedBoolean(true);

    @Name("Show your Candy Canes")
    @Desc("§7How many Candy Canes you've caught in the event (the /event menu's count, kept up by your catches)")
    public ValidatedBoolean seasonEventCandy = new ValidatedBoolean(true);

    @Name("Candy Canes in their own panel")
    @Desc("§7Moves the Candy Canes line out of the Event panel into a small panel of its own (Candy Canes Panel below)")
    public ValidatedBoolean seasonEventCandyOwnPanel = new ValidatedBoolean(false);

    @Name("Tier bar")
    @Desc("§7A bar under the tier filling toward the next one")
    public ValidatedBoolean seasonEventTierBar = new ValidatedBoolean(true);

    @Name("Mission sections")
    @Desc("§7The missions in groups (Missions, Rarity, Candy Cane, Big Catches), each with a titled line above it. Off: one list")
    public ValidatedBoolean seasonEventSections = new ValidatedBoolean(true);

    @Name("X Position in %")
    public ValidatedInt seasonEventPanelXPosition = new ValidatedInt(99, 100, 0, ValidatedNumber.WidgetType.SLIDER);

    @Name("Y Position in %")
    public ValidatedInt seasonEventPanelYPosition = new ValidatedInt(55, 100, 0, ValidatedNumber.WidgetType.SLIDER);

    @Name("Anchor point")
    public ValidatedChoice<Alignment> seasonEventPanelAlignment = new ValidatedChoice<>(Alignment.TOP_RIGHT, Alignment.getCornersAndCenters(), new ValidatedEnum<>(Alignment.class).instanceEntry(), ValidatedChoice.WidgetType.CYCLING);

    @Name("Background opacity in %")
    public ValidatedInt seasonEventPanelOpacity = new ValidatedInt(40, 100, 0, ValidatedNumber.WidgetType.SLIDER);

    @ConfigGroup.Pop
    @Name("Scale")
    public ValidatedFloat seasonEventPanelScale = ValidatedNumber.withIncrement(new ValidatedFloat(1.0f, 2.0f, 0.1f), 0.05f);

    @Name("Candy Canes Panel")
    @Desc("§7Your Candy Canes on their own, when \"Candy Canes in their own panel\" is on in the Event Panel settings")
    public ConfigGroup candyCanePanelGroup = new ConfigGroup("candy_cane_panel_group");

    @Name("X Position in %")
    public ValidatedInt candyCanePanelXPosition = new ValidatedInt(99, 100, 0, ValidatedNumber.WidgetType.SLIDER);

    @Name("Y Position in %")
    public ValidatedInt candyCanePanelYPosition = new ValidatedInt(50, 100, 0, ValidatedNumber.WidgetType.SLIDER);

    @Name("Anchor point")
    public ValidatedChoice<Alignment> candyCanePanelAlignment = new ValidatedChoice<>(Alignment.TOP_RIGHT, Alignment.getCornersAndCenters(), new ValidatedEnum<>(Alignment.class).instanceEntry(), ValidatedChoice.WidgetType.CYCLING);

    @Name("Background opacity in %")
    public ValidatedInt candyCanePanelOpacity = new ValidatedInt(40, 100, 0, ValidatedNumber.WidgetType.SLIDER);

    @ConfigGroup.Pop
    @Name("Scale")
    public ValidatedFloat candyCanePanelScale = ValidatedNumber.withIncrement(new ValidatedFloat(1.0f, 2.0f, 0.1f), 0.05f);

    @Name("Timers Panel")
    @Desc("§7The Moon, Tackle Shop, Cosmetic Store and Vote timers (what it shows is set in the inventory settings). Your crew and friends have their own panel")
    public ConfigGroup timersPanelGroup = new ConfigGroup("timers_panel_group");

    @Name("Show Timers Panel")
    public ValidatedBoolean showTimersPanel = new ValidatedBoolean(true);

    /// Old: whether the Timers showed the community catches (now its own HUD, inside the Timers to start with).
    public ValidatedBoolean timersShowCommunity = new ValidatedBoolean(true);

    @Name("Timers: Last Blooming Oasis, Gold Rush and Fish Frenzy")
    @Desc("§7How long ago each one last started, from what everyone on FOE+ sees. /foe last says it in chat")
    public ValidatedBoolean timersLastEvents = new ValidatedBoolean(false);

    @Name("Share when events start")
    @Desc("§7Tells FOE+'s service when a Blooming Oasis, Gold Rush or Fish Frenzy starts: which one, when, and where the frenzy is. No names and no chat")
    public ValidatedBoolean eventsShareTimes = new ValidatedBoolean(true);

    @Name("X Position in %")
    public ValidatedInt timersPanelXPosition = new ValidatedInt(1, 100, 0, ValidatedNumber.WidgetType.SLIDER);

    @Name("Y Position in %")
    public ValidatedInt timersPanelYPosition = new ValidatedInt(42, 100, 0, ValidatedNumber.WidgetType.SLIDER);

    @Name("Anchor point")
    public ValidatedChoice<Alignment> timersPanelAlignment = new ValidatedChoice<>(Alignment.TOP_LEFT, Alignment.getCornersAndCenters(), new ValidatedEnum<>(Alignment.class).instanceEntry(), ValidatedChoice.WidgetType.CYCLING);

    @Name("Background opacity in %")
    public ValidatedInt timersPanelOpacity = new ValidatedInt(40, 100, 0, ValidatedNumber.WidgetType.SLIDER);

    @ConfigGroup.Pop
    @Name("Scale")
    public ValidatedFloat timersPanelScale = ValidatedNumber.withIncrement(new ValidatedFloat(1.0f, 2.0f, 0.1f), 0.05f);

    @Name("Community Catches Panel")
    @Desc("§7The community goal: how far along it is, catches per hour, when it'll be reached, what you helped. Inside the Timers to start with (split it off in the HUD Editor's Combine tab)")
    public ConfigGroup communityPanelGroup = new ConfigGroup("community_panel_group");

    @Name("Show Community Catches")
    public ValidatedBoolean showCommunityPanel = new ValidatedBoolean(true);

    @Name("XP bar color")
    @Desc("§7The color of this HUD's XP bar. Click to pick one; Default is the bar's own color")
    public ValidatedString communityPanelXpBarColor = new ValidatedString("");

    @Name("X Position in %")
    public ValidatedInt communityPanelXPosition = new ValidatedInt(1, 100, 0, ValidatedNumber.WidgetType.SLIDER);

    @Name("Y Position in %")
    public ValidatedInt communityPanelYPosition = new ValidatedInt(62, 100, 0, ValidatedNumber.WidgetType.SLIDER);

    @Name("Anchor point")
    public ValidatedChoice<Alignment> communityPanelAlignment = new ValidatedChoice<>(Alignment.TOP_LEFT, Alignment.getCornersAndCenters(), new ValidatedEnum<>(Alignment.class).instanceEntry(), ValidatedChoice.WidgetType.CYCLING);

    @Name("Background opacity in %")
    public ValidatedInt communityPanelOpacity = new ValidatedInt(40, 100, 0, ValidatedNumber.WidgetType.SLIDER);

    @ConfigGroup.Pop
    @Name("Scale")
    public ValidatedFloat communityPanelScale = ValidatedNumber.withIncrement(new ValidatedFloat(1.0f, 2.0f, 0.1f), 0.05f);

    @Name("FPS Panel")
    @Desc("§7Your frames per second")
    public ConfigGroup fpsPanelGroup = new ConfigGroup("fps_panel_group");

    @Name("Show FPS")
    public ValidatedBoolean showFpsPanel = new ValidatedBoolean(false);

    @Name("Color by speed")
    @Desc("§7Green at 60 FPS and up, yellow from 30, red below")
    public ValidatedBoolean fpsPanelColour = new ValidatedBoolean(true);

    @Name("X Position in %")
    public ValidatedInt fpsPanelXPosition = new ValidatedInt(1, 100, 0, ValidatedNumber.WidgetType.SLIDER);

    @Name("Y Position in %")
    public ValidatedInt fpsPanelYPosition = new ValidatedInt(1, 100, 0, ValidatedNumber.WidgetType.SLIDER);

    @Name("Anchor point")
    public ValidatedChoice<Alignment> fpsPanelAlignment = new ValidatedChoice<>(Alignment.TOP_RIGHT, Alignment.getCornersAndCenters(), new ValidatedEnum<>(Alignment.class).instanceEntry(), ValidatedChoice.WidgetType.CYCLING);

    @Name("Background opacity in %")
    public ValidatedInt fpsPanelOpacity = new ValidatedInt(40, 100, 0, ValidatedNumber.WidgetType.SLIDER);

    @ConfigGroup.Pop
    @Name("Scale")
    public ValidatedFloat fpsPanelScale = ValidatedNumber.withIncrement(new ValidatedFloat(1.0f, 2.0f, 0.1f), 0.05f);

    @Name("Instance Panel")
    @Desc("§7The instance you're on (\"Instance 5\"), from the tab list")
    public ConfigGroup instancePanelGroup = new ConfigGroup("instance_panel_group");

    @Name("Show Instance")
    public ValidatedBoolean showInstancePanel = new ValidatedBoolean(false);

    @Name("X Position in %")
    public ValidatedInt instancePanelXPosition = new ValidatedInt(1, 100, 0, ValidatedNumber.WidgetType.SLIDER);

    @Name("Y Position in %")
    public ValidatedInt instancePanelYPosition = new ValidatedInt(6, 100, 0, ValidatedNumber.WidgetType.SLIDER);

    @Name("Anchor point")
    public ValidatedChoice<Alignment> instancePanelAlignment = new ValidatedChoice<>(Alignment.TOP_RIGHT, Alignment.getCornersAndCenters(), new ValidatedEnum<>(Alignment.class).instanceEntry(), ValidatedChoice.WidgetType.CYCLING);

    @Name("Background opacity in %")
    public ValidatedInt instancePanelOpacity = new ValidatedInt(40, 100, 0, ValidatedNumber.WidgetType.SLIDER);

    @ConfigGroup.Pop
    @Name("Scale")
    public ValidatedFloat instancePanelScale = ValidatedNumber.withIncrement(new ValidatedFloat(1.0f, 2.0f, 0.1f), 0.05f);

    @Name("Last Caught Panel")
    @Desc("§7The last fish you caught: its rarity and variant, name, size, fish group and nature")
    public ConfigGroup lastCaughtPanelGroup = new ConfigGroup("last_caught_panel_group");

    @Name("Show Last Caught")
    public ValidatedBoolean showLastCaughtPanel = new ValidatedBoolean(false);

    @Name("Show rarity and variant tags")
    public ValidatedBoolean lastCaughtPanelShowTags = new ValidatedBoolean(true);

    @Name("Show size")
    @Desc("§7Its size (Adult, Gigantic...), weight and length")
    public ValidatedBoolean lastCaughtPanelShowSize = new ValidatedBoolean(true);

    @Name("Show fish group")
    public ValidatedBoolean lastCaughtPanelShowGroup = new ValidatedBoolean(true);

    @Name("Show nature")
    @Desc("§7The fish's nature (Calm, Hardy, Jolly...), which changes how its fight goes")
    public ValidatedBoolean lastCaughtPanelShowNature = new ValidatedBoolean(true);

    @Name("X Position in %")
    public ValidatedInt lastCaughtPanelXPosition = new ValidatedInt(1, 100, 0, ValidatedNumber.WidgetType.SLIDER);

    @Name("Y Position in %")
    public ValidatedInt lastCaughtPanelYPosition = new ValidatedInt(30, 100, 0, ValidatedNumber.WidgetType.SLIDER);

    @Name("Anchor point")
    public ValidatedChoice<Alignment> lastCaughtPanelAlignment = new ValidatedChoice<>(Alignment.TOP_RIGHT, Alignment.getCornersAndCenters(), new ValidatedEnum<>(Alignment.class).instanceEntry(), ValidatedChoice.WidgetType.CYCLING);

    @Name("Background opacity in %")
    public ValidatedInt lastCaughtPanelOpacity = new ValidatedInt(40, 100, 0, ValidatedNumber.WidgetType.SLIDER);

    @ConfigGroup.Pop
    @Name("Scale")
    public ValidatedFloat lastCaughtPanelScale = ValidatedNumber.withIncrement(new ValidatedFloat(1.0f, 2.0f, 0.1f), 0.05f);

    @Name("Social Panel")
    @Desc("§7Who of your crew and friends is on, and the instance they're on; whether a crew member is in range")
    public ConfigGroup crewPanelGroup = new ConfigGroup("crew_panel_group");

    @Name("Show Social Panel")
    public ValidatedBoolean showCrewPanel = new ValidatedBoolean(true);

    @Name("Names shown at once")
    @Desc("§7How many people the Social HUD lists at a time; with more, scroll it (open chat and use the mouse wheel over it)")
    public ValidatedInt crewPanelMaxNames = new ValidatedInt(4, 30, 1, ValidatedNumber.WidgetType.SLIDER);

    @Name("Don't show friends")
    @Desc("§7On: the Social HUD lists only your crew (a friend who's in your crew still shows)")
    public ValidatedBoolean crewPanelHideFriends = new ValidatedBoolean(false);

    @Name("Don't show crew")
    @Desc("§7On: the Social HUD lists only your friends, without \"Member in Range\" (a crew member who's your friend still shows)")
    public ValidatedBoolean crewPanelHideCrew = new ValidatedBoolean(false);

    @Name("X Position in %")
    public ValidatedInt crewPanelXPosition = new ValidatedInt(1, 100, 0, ValidatedNumber.WidgetType.SLIDER);

    @Name("Y Position in %")
    public ValidatedInt crewPanelYPosition = new ValidatedInt(62, 100, 0, ValidatedNumber.WidgetType.SLIDER);

    @Name("Anchor point")
    public ValidatedChoice<Alignment> crewPanelAlignment = new ValidatedChoice<>(Alignment.TOP_LEFT, Alignment.getCornersAndCenters(), new ValidatedEnum<>(Alignment.class).instanceEntry(), ValidatedChoice.WidgetType.CYCLING);

    @Name("Background opacity in %")
    public ValidatedInt crewPanelOpacity = new ValidatedInt(40, 100, 0, ValidatedNumber.WidgetType.SLIDER);

    @ConfigGroup.Pop
    @Name("Scale")
    public ValidatedFloat crewPanelScale = ValidatedNumber.withIncrement(new ValidatedFloat(1.0f, 2.0f, 0.1f), 0.05f);

    @Name("Luck & Scale Panel")
    @Desc("§7Your current Luck and Scale as shown on your profile in /menu (boosters included)")
    public ConfigGroup luckScalePanelGroup = new ConfigGroup("luck_scale_panel_group");

    @Name("Show Luck & Scale Panel")
    public ValidatedBoolean showLuckScalePanel = new ValidatedBoolean(true);

    @Name("Update automatically on every location change")
    @Desc("§7Quietly reads your profile from /menu a few seconds after you arrive somewhere (the menu never shows)")
    public ValidatedBoolean luckScaleAutoRefresh = new ValidatedBoolean(true);

    @Name("Show when the numbers were read from /menu")
    @Desc("§7The line at the bottom: \"Updated 43m ago via /menu\". Off: no line")
    public ValidatedBoolean luckScalePanelBreakdown = new ValidatedBoolean(true);

    @Name("Just \"Updated 43m\"")
    @Desc("§7That line shorter: only \"Updated\" and the time, without \"ago via /menu\", at the box's top right (beside Luck)")
    public ValidatedBoolean luckScaleUpdatedShort = new ValidatedBoolean(false);

    // a new name, so it's on (green, like the pet panel's) for everyone
    @Name("Green clover for Luck")
    @Desc("§7The Luck line with the game's ♣ in green, in green (as on the pet panel). Off: the ♣ and Luck in the Luck color")
    public ValidatedBoolean luckScaleGreenLuck = new ValidatedBoolean(true);

    @Name("X Position in %")
    public ValidatedInt luckScalePanelXPosition = new ValidatedInt(1, 100, 0, ValidatedNumber.WidgetType.SLIDER);

    @Name("Y Position in %")
    public ValidatedInt luckScalePanelYPosition = new ValidatedInt(20, 100, 0, ValidatedNumber.WidgetType.SLIDER);

    @Name("Anchor point")
    public ValidatedChoice<Alignment> luckScalePanelAlignment = new ValidatedChoice<>(Alignment.BOTTOM_LEFT, Alignment.getCornersAndCenters(), new ValidatedEnum<>(Alignment.class).instanceEntry(), ValidatedChoice.WidgetType.CYCLING);

    @Name("Background opacity in %")
    public ValidatedInt luckScalePanelOpacity = new ValidatedInt(40, 100, 0, ValidatedNumber.WidgetType.SLIDER);

    @ConfigGroup.Pop
    @Name("Scale")
    public ValidatedFloat luckScalePanelScale = ValidatedNumber.withIncrement(new ValidatedFloat(1.0f, 2.0f, 0.1f), 0.05f);

    @Name("Power Panel")
    @Desc("§7Your Power as shown on your profile in /menu, and what you've gained this session")
    public ConfigGroup powerPanelGroup = new ConfigGroup("power_panel_group");

    @Name("Show Power Panel")
    @Desc("§7While it's on, FOE+ quietly reads /menu every few minutes (between casts) to keep it up to date")
    public ValidatedBoolean showPowerPanel = new ValidatedBoolean(false);

    @Name("Update every (minutes)")
    @Desc("§7How often the quiet /menu read runs while the panel is on. Opening /menu yourself, or a tier-up, updates it at once too")
    public ValidatedInt powerRefreshMinutes = new ValidatedInt(5, 30, 1, ValidatedNumber.WidgetType.SLIDER);

    @Name("X Position in %")
    public ValidatedInt powerPanelXPosition = new ValidatedInt(1, 100, 0, ValidatedNumber.WidgetType.SLIDER);

    @Name("Y Position in %")
    public ValidatedInt powerPanelYPosition = new ValidatedInt(30, 100, 0, ValidatedNumber.WidgetType.SLIDER);

    @Name("Anchor point")
    public ValidatedChoice<Alignment> powerPanelAlignment = new ValidatedChoice<>(Alignment.BOTTOM_LEFT, Alignment.getCornersAndCenters(), new ValidatedEnum<>(Alignment.class).instanceEntry(), ValidatedChoice.WidgetType.CYCLING);

    @Name("Background opacity in %")
    public ValidatedInt powerPanelOpacity = new ValidatedInt(40, 100, 0, ValidatedNumber.WidgetType.SLIDER);

    @ConfigGroup.Pop
    @Name("Scale")
    public ValidatedFloat powerPanelScale = ValidatedNumber.withIncrement(new ValidatedFloat(1.0f, 2.0f, 0.1f), 0.05f);

    @Name("Equipment Bar")
    @Desc("§7FOE's armor and rod-part boxes above the hotbar, underlined in their rarity color")
    public ConfigGroup equipmentBarGroup = new ConfigGroup("equipment_bar_group");

    @Name("Show Equipment Bar")
    public ValidatedBoolean showEquipmentBar = new ValidatedBoolean(true);

    @Name("Distance from bottom")
    public ValidatedInt equipmentBarOffsetFromBottom = new ValidatedInt(28, 300, 0, ValidatedNumber.WidgetType.SLIDER);

    @Name("Background opacity in %")
    public ValidatedInt equipmentBarOpacity = new ValidatedInt(40, 100, 0, ValidatedNumber.WidgetType.SLIDER);

    @ConfigGroup.Pop
    @Name("Scale")
    @Desc("§7How big it is (also in Move HUDs: drag it anywhere, scroll over it to size it)")
    public ValidatedFloat equipmentBarScale = ValidatedNumber.withIncrement(new ValidatedFloat(0.8f, 2.0f, 0.1f), 0.05f);

    /// Where the equipment bar is (its top-left, % of the screen); -1: in the middle above the bottom, as it starts.
    /// Moved in Move HUDs.
    public ValidatedFloat equipmentBarX = new ValidatedFloat(-1f, 100f, -1f);
    public ValidatedFloat equipmentBarY = new ValidatedFloat(-1f, 100f, -1f);

    @Name("Wrong Gear Warning")
    @Desc("§7Warns while your pet or armor doesn't fit the location you're fishing in")
    public ConfigGroup gearWarningGroup = new ConfigGroup("gear_warning_group");

    @Name("Show Wrong Gear Warning")
    public ValidatedBoolean showGearWarning = new ValidatedBoolean(true);

    /// (Before 1.1.11 the dismiss key hid the box everywhere: that's cleared once, as it's now for each location.)
    public ValidatedBoolean gearWarningDismissed = new ValidatedBoolean(false);

    @Name("Warning box hidden at")
    @Desc("§7The locations where you pressed the dismiss key (default -) on the warning box: it stays hidden there, and only there, until you press the key there again. Empty: shown everywhere")
    public ValidatedString gearWarningHiddenAt = new ValidatedString("");

    @Name("Say which key hides it")
    @Desc("§7A last line in the warning box saying which key hides it")
    public ValidatedBoolean gearWarningDismissHint = new ValidatedBoolean(true);

    @Name("Hide it by itself after a while")
    @Desc("§7The warning box goes away on its own after the seconds below, until something new is wrong (other gear, another place). Off: it stays until you fix it or press the dismiss key")
    public ValidatedBoolean gearWarningAutoHide = new ValidatedBoolean(false);

    @Name("Seconds before it hides")
    public ValidatedInt gearWarningAutoHideSeconds = new ValidatedInt(10, 120, 1, ValidatedNumber.WidgetType.SLIDER);

    @Name("Warn about the wrong rod")
    @Desc("§7A saltwater rod (line, pole, reel or bait) at a freshwater place, or the other way round")
    public ValidatedBoolean showWrongRodWarning = new ValidatedBoolean(true);

    @Desc("§7Moved to O → Settings → Sounds (this only set what it started as)")
    @Name("Warning sound")
    public ValidatedEnum<WarningSound> inventoryWarningSoundType = new ValidatedEnum<>(WarningSound.DIDGERIDOO, ValidatedEnum.WidgetType.CYCLING);

    @Name("X Position in %")
    public ValidatedInt gearWarningXPosition = new ValidatedInt(50, 100, 0, ValidatedNumber.WidgetType.SLIDER);

    @Name("Y Position in %")
    public ValidatedInt gearWarningYPosition = new ValidatedInt(35, 100, 0, ValidatedNumber.WidgetType.SLIDER);

    @Name("Anchor point")
    public ValidatedChoice<Alignment> gearWarningAlignment = new ValidatedChoice<>(Alignment.TOP, Alignment.getCornersAndCenters(), new ValidatedEnum<>(Alignment.class).instanceEntry(), ValidatedChoice.WidgetType.CYCLING);

    @Name("Background opacity in %")
    public ValidatedInt gearWarningOpacity = new ValidatedInt(40, 100, 0, ValidatedNumber.WidgetType.SLIDER);

    @ConfigGroup.Pop
    @Name("Scale")
    public ValidatedFloat gearWarningScale = ValidatedNumber.withIncrement(new ValidatedFloat(1.0f, 2.0f, 0.1f), 0.05f);

    @Name("Inventory Warning")
    @Desc("§7The inventory almost full warning: when it shows, how (a line in the Wrong Gear box, its own box, or big red text at the top) and its sound")
    public ConfigGroup inventoryWarningGroup = new ConfigGroup("inventory_warning_group");

    @Name("Show inventory almost full warning")
    public ValidatedBoolean showInventoryWarning = new ValidatedBoolean(true);

    @Name("Big inventory warning at the top of the screen")
    @Desc("§7Off (default): the usual line in the Wrong Gear box while it's low. On: like the daily quest warning, big red text at the top for 5 seconds when you get to the warning, and again each time a slot fills")
    public ValidatedBoolean inventoryWarningBig = new ValidatedBoolean(false);

    @Name("Warn at this many free slots or fewer")
    public ValidatedInt inventoryWarningThreshold = new ValidatedInt(3, 35, 1, ValidatedNumber.WidgetType.SLIDER);

    @Desc("§7Off: no sound for the inventory warning at all. Which sound it is: O → Settings → Sounds")
    @Name("Play a warning sound")
    public ValidatedBoolean inventoryWarningSound = new ValidatedBoolean(true);

    @Name("Play it again on each catch while it's full")
    @Desc("§7On: the sound plays when you get to the warning, then again each time you catch something (or a slot fills) while it's that full. Off: only when you get to it. It never repeats on a timer")
    public ValidatedBoolean inventoryWarningRepeat = new ValidatedBoolean(true);

    @Name("Show it in its own box")
    @Desc("§7Off (default): a line in the Wrong Gear box. On: its own box (and never in the Wrong Gear box), that you can move anywhere in Move HUDs, placed with the settings below")
    public ValidatedBoolean showInventoryWarningPanel = new ValidatedBoolean(false);

    @Name("X Position in %")
    public ValidatedInt inventoryWarningPanelXPosition = new ValidatedInt(50, 100, 0, ValidatedNumber.WidgetType.SLIDER);

    @Name("Y Position in %")
    public ValidatedInt inventoryWarningPanelYPosition = new ValidatedInt(25, 100, 0, ValidatedNumber.WidgetType.SLIDER);

    @Name("Anchor point")
    public ValidatedChoice<Alignment> inventoryWarningPanelAlignment = new ValidatedChoice<>(Alignment.TOP, Alignment.getCornersAndCenters(), new ValidatedEnum<>(Alignment.class).instanceEntry(), ValidatedChoice.WidgetType.CYCLING);

    @Name("Background opacity in %")
    public ValidatedInt inventoryWarningPanelOpacity = new ValidatedInt(40, 100, 0, ValidatedNumber.WidgetType.SLIDER);

    @ConfigGroup.Pop
    @Name("Scale")
    public ValidatedFloat inventoryWarningPanelScale = ValidatedNumber.withIncrement(new ValidatedFloat(1.0f, 2.0f, 0.1f), 0.05f);

    @Name("Hotbar (FOE+ style)")
    public ConfigGroup gameHotbarGroup = new ConfigGroup("game_hotbar_group");

    @Name("Size")
    @Desc("§7The game's hotbar in the FOE+ HUD Style. Drag it in Move HUDs; scroll over it there to size it too")
    public ValidatedFloat gameHotbarScale = ValidatedNumber.withIncrement(new ValidatedFloat(1.0f, 2.0f, 0.5f), 0.05f);

    // where it's been dragged to (its top-left, % of the screen); -1 until it's moved: the middle of the bottom
    @ConfigGroup.Pop
    public ValidatedFloat gameHotbarX = new ValidatedFloat(-1f, 100f, -1f);
    public ValidatedFloat gameHotbarY = new ValidatedFloat(-1f, 100f, -1f);

    @Name("FOE-R Bottom Bar")
    @Desc("§7Only with the FOE-R HUD Style: the hotbar in FOE-R's frame, with your rod parts and armor above it (in place of the game's hotbar and the equipment bar)")
    public ConfigGroup foeRHotbarGroup = new ConfigGroup("foer_hotbar_group");

    @Name("Show FOE-R Bottom Bar")
    public ValidatedBoolean showFoeRHotbar = new ValidatedBoolean(true);

    @Name("Show rod parts above it")
    public ValidatedBoolean foeRHotbarParts = new ValidatedBoolean(true);

    @Name("Show armor above it")
    public ValidatedBoolean foeRHotbarArmor = new ValidatedBoolean(true);

    @Name("Size")
    @Desc("§7How big the bottom bar is (also in Move HUDs: drag it anywhere, scroll over it to size it)")
    public ValidatedFloat foeRHotbarScale = ValidatedNumber.withIncrement(new ValidatedFloat(1.0f, 2.0f, 0.5f), 0.05f);

    /// Where the bottom bar is (its top-left, % of the screen); -1: the middle of the bottom, as it starts. Moved in
    /// Move HUDs.
    public ValidatedFloat foeRHotbarX = new ValidatedFloat(-1f, 100f, -1f);
    public ValidatedFloat foeRHotbarY = new ValidatedFloat(-1f, 100f, -1f);

    /// Where the rod parts' and armour's bars are (their top-left, % of the screen) and how big; -1: above the bar's
    /// ends, as they start. Moved and sized in Move HUDs.
    public ValidatedFloat foeRHotbarPartsX = new ValidatedFloat(-1f, 100f, -1f);
    public ValidatedFloat foeRHotbarPartsY = new ValidatedFloat(-1f, 100f, -1f);
    public ValidatedFloat foeRHotbarPartsScale = ValidatedNumber.withIncrement(new ValidatedFloat(1.0f, 2.0f, 0.5f), 0.05f);
    public ValidatedFloat foeRHotbarArmorX = new ValidatedFloat(-1f, 100f, -1f);
    public ValidatedFloat foeRHotbarArmorY = new ValidatedFloat(-1f, 100f, -1f);
    public ValidatedFloat foeRHotbarArmorScale = ValidatedNumber.withIncrement(new ValidatedFloat(1.0f, 2.0f, 0.5f), 0.05f);

    @Name("Border color")
    @Desc("§7The color of the box's ring and the nibs on its bars. Click to pick one; Default is FOE-R's brown")
    public ValidatedString foeRHotbarBorderColor = new ValidatedString("");

    @Name("Box color")
    @Desc("§7The color of the box's glass (and its bars). Click to pick one; Default is FOE-R's dark glass")
    public ValidatedString foeRHotbarBoxColor = new ValidatedString("");

    @ConfigGroup.Pop
    @Name("Box opacity in %")
    public ValidatedInt foeRHotbarOpacity = new ValidatedInt(81, 100, 0, ValidatedNumber.WidgetType.SLIDER);

    @Name("Chummer Panel")
    @Desc("§7While you stand in a chummer's range: its picture, rarity and the time it has left. With the top bar on, it sits in the bar between your name and the location instead")
    public ConfigGroup chummerPanelGroup = new ConfigGroup("chummer_panel_group");

    @Name("Show Chummer Panel")
    public ValidatedBoolean showChummerPanel = new ValidatedBoolean(true);

    @Name("In the top bar (FOE+ style)")
    @Desc("§7On: the chummer shows in the top bar, between your name and the location, and has no box of its own. Off: always in its own box, which you can move")
    public ValidatedBoolean chummerInTopBar = new ValidatedBoolean(true);

    @Name("How it looks in the top bar")
    @Desc("§7How the chummer sits in the top bar: the rarity's badge over the time, or a short badge (its first letter) beside the picture or on its corner")
    public ValidatedEnum<dannypx.foe.type.ChummerStyle> chummerBarStyle = new ValidatedEnum<>(dannypx.foe.type.ChummerStyle.BADGE_OVER_TIME, ValidatedEnum.WidgetType.CYCLING);

    @Name("Chummer circle in its rarity's color")
    @Desc("§7The sparkles a chummer draws around it on the ground take its rarity's color: Common white, Rare blue, Epic light green, Legendary gold, Mythical red. Off: the server's green")
    public ValidatedBoolean chummerCircleRarityColour = new ValidatedBoolean(true);

    @Name("X Position in %")
    public ValidatedInt chummerPanelXPosition = new ValidatedInt(50, 100, 0, ValidatedNumber.WidgetType.SLIDER);

    @Name("Y Position in %")
    public ValidatedInt chummerPanelYPosition = new ValidatedInt(22, 100, 0, ValidatedNumber.WidgetType.SLIDER);

    @Name("Anchor point")
    public ValidatedChoice<Alignment> chummerPanelAlignment = new ValidatedChoice<>(Alignment.TOP, Alignment.getCornersAndCenters(), new ValidatedEnum<>(Alignment.class).instanceEntry(), ValidatedChoice.WidgetType.CYCLING);

    @Name("Background opacity in %")
    public ValidatedInt chummerPanelOpacity = new ValidatedInt(40, 100, 0, ValidatedNumber.WidgetType.SLIDER);

    @ConfigGroup.Pop
    @Name("Scale")
    public ValidatedFloat chummerPanelScale = ValidatedNumber.withIncrement(new ValidatedFloat(0.75f, 2.0f, 0.1f), 0.05f);

    @Name("Top Bar")
    @Desc("§7FOE's bar across the top: name, level, location, weather, time, balance, catches. Off while the HUD Style is FOE-R")
    public ConfigGroup topBarGroup = new ConfigGroup("top_bar_group");

    @Name("Show Top Bar")
    public ValidatedBoolean showTopBar = new ValidatedBoolean(true);

    @Name("Show your name")
    public ValidatedBoolean topBarShowName = new ValidatedBoolean(true);

    @Name("Show your level")
    public ValidatedBoolean topBarShowLevel = new ValidatedBoolean(true);

    @Name("Show the level progress bar")
    public ValidatedBoolean topBarShowLevelBar = new ValidatedBoolean(true);

    @Name("XP bar color")
    @Desc("§7The color of this HUD's XP bar. Click to pick one; Default is the bar's own color")
    public ValidatedString topBarXpBarColor = new ValidatedString("");

    @Name("Show location")
    @Desc("§7The place you're in (Cypress Lake, Cairns...)")
    public ValidatedBoolean topBarShowLocation = new ValidatedBoolean(true);

    @Name("Show spot")
    @Desc("§7The spot you're at within the place (Big Bear Lake, Spawn...)")
    public ValidatedBoolean topBarShowSpot = new ValidatedBoolean(true);

    @Name("Show climate")
    public ValidatedBoolean topBarShowClimate = new ValidatedBoolean(true);

    @Name("Show weather")
    public ValidatedBoolean topBarShowWeather = new ValidatedBoolean(true);

    @Name("Show time")
    public ValidatedBoolean topBarShowTime = new ValidatedBoolean(true);

    @Name("Show balance")
    public ValidatedBoolean topBarShowBalance = new ValidatedBoolean(true);

    @Name("Show credits")
    public ValidatedBoolean topBarShowCredits = new ValidatedBoolean(true);

    @Name("Show catches")
    @Desc("§7Your catches and catch rate, on the right of the bar")
    public ValidatedBoolean topBarShowCatches = new ValidatedBoolean(true);

    @Name("Show TPS & ping")
    @Desc("§7The server's TPS and your ping, on the right of the bar")
    public ValidatedBoolean topBarShowTpsPing = new ValidatedBoolean(true);

    @Name("Show FPS")
    @Desc("§7Your frames per second, on the right of the bar")
    public ValidatedBoolean topBarShowFps = new ValidatedBoolean(false);

    @Name("Show instance")
    @Desc("§7The instance you're on, like the Instance panel")
    public ValidatedBoolean topBarShowInstance = new ValidatedBoolean(false);

    @Name("Show real time")
    @Desc("§7The real time on the bar. The game's own time is Show time")
    public ValidatedBoolean topBarShowClock = new ValidatedBoolean(false);

    @Name("Which real time")
    @Desc("§7Yours, the server's (Eastern time, as its events go by), or both")
    public ValidatedEnum<dannypx.foe.type.TopBarClock> topBarClock = new ValidatedEnum<>(dannypx.foe.type.TopBarClock.MINE, ValidatedEnum.WidgetType.CYCLING);

    @Name("24-hour real time")
    @Desc("§7The real time as 13:30 instead of 1:30 PM")
    public ValidatedBoolean topBarClock24 = new ValidatedBoolean(false);

    @Name("Snap on the Top Bar page")
    @Desc("§7On: what you drag lines up beside the others, in the very middle or halfway between two. Off: it stays just where you let go. Shift does the other one while you drag")
    public ValidatedBoolean topBarSnap = new ValidatedBoolean(true);

    @Name("Order of the top bar")
    @Desc("§7Where each piece of the top bar sits. Changed by dragging them on the Top Bar page")
    public ValidatedString topBarOrder = new ValidatedString("");

    @Name("Show community event")
    @Desc("§7The community event total and your contribution (only while the Timers panel doesn't show it)")
    public ValidatedBoolean topBarShowCommunity = new ValidatedBoolean(true);

    @Name("Check the community event in the background")
    @Desc("§7Quietly runs /communityevent every 10 minutes (never while a menu is open) to keep your contribution current")
    public ValidatedBoolean communityAutoRefresh = new ValidatedBoolean(true);

    @Name("Background opacity in %")
    public ValidatedInt topBarOpacity = new ValidatedInt(40, 100, 0, ValidatedNumber.WidgetType.SLIDER);

    @ConfigGroup.Pop
    @Name("Scale")
    public ValidatedFloat topBarScale = ValidatedNumber.withIncrement(new ValidatedFloat(1.0f, 2.0f, 0.5f), 0.05f);

    @Name("Catch Ring")
    @Desc("§7A ring by the crosshair: it fills in blue as a fish swims to your bobber, then in green as you reel it in (both colors yours to pick). Move and size it in Move HUDs")
    public ConfigGroup catchRingGroup = new ConfigGroup("catch_ring_group");

    @Name("Show the catch ring")
    public ValidatedBoolean catchRingOn = new ValidatedBoolean(true);

    /// (1.1.11: the ring became on for everyone, with only its blue part: set once, then yours to change.)
    public ValidatedBoolean catchRingDefaults2 = new ValidatedBoolean(false);

    @Name("Center it on the crosshair")
    @Desc("§7The ring sits exactly around the crosshair, the same gap on every side (the X and Y below are then not used)")
    public ValidatedBoolean catchRingOnCrosshair = new ValidatedBoolean(false);

    @Name("X Position in % (its center)")
    public ValidatedFloat catchRingX = new ValidatedFloat(45f, 100f, 0f);

    @Name("Y Position in % (its center)")
    public ValidatedFloat catchRingY = new ValidatedFloat(50f, 100f, 0f);

    @Name("Show the fish coming (blue part)")
    @Desc("§7Before a bite, the ring fills in blue as the fish swims to your bobber (from its trail in the water), so you see the bite coming")
    public ValidatedBoolean catchRingApproach = new ValidatedBoolean(true);

    @Name("Show reeling in (green part)")
    @Desc("§7The ring fills green as you reel the fish in. Turn this off to keep only the blue part")
    public ValidatedBoolean catchRingReel = new ValidatedBoolean(false);

    @Name("Color while the fish comes")
    @Desc("§7The ring's color as a fish swims to your bobber. Click to pick one; Default is blue")
    public ValidatedString catchRingComingColor = new ValidatedString("");

    @Name("Color while reeling in")
    @Desc("§7The ring's color as you reel the fish in. Click to pick one; Default is green")
    public ValidatedString catchRingReelColor = new ValidatedString("");

    @Name("Hide other players' fish trails")
    @Desc("§7Only your own fish's trail is drawn in the water: the ones swimming to other players' bobbers are hidden")
    public ValidatedBoolean hideOtherFishTrails = new ValidatedBoolean(true);

    @Name("Hide other players' bobber splashes")
    @Desc("§7The splashes and bubbles at other players' bobbers (their casts, bites and catches) aren't drawn, and never count as a fish coming to yours")
    public ValidatedBoolean hideOtherBobberParticles = new ValidatedBoolean(true);

    @Name("Accuracy log (for testing)")
    @Desc("§7Writes each cast to your game log (logs/latest.log): when the ring saw your fish coming, what it expected, when BITE! really came, rings with no bite and bites with no ring, with totals every 10 casts. Nothing shows in game")
    public ValidatedBoolean catchRingAccuracyLog = new ValidatedBoolean(false);

    @ConfigGroup.Pop
    @Name("Size")
    public ValidatedFloat catchRingScale = ValidatedNumber.withIncrement(new ValidatedFloat(1.0f, 3.0f, 0.5f), 0.05f);

    // From tacklebox by landofif (MIT), with its permission.
    @Name("Big Catch Moment")
    @Desc("§7When you catch a big one, a soft glow in its color fades in and out at the edges of your screen. Nothing moves or shakes. Its sounds are in Sounds → Catches. Albino, melanistic, trophy and fabled follow their Variant Pulse colors unless you pick their own here")
    public ConfigGroup bigCatchGroup = new ConfigGroup("big_catch_group");

    @Name("Big catch moment")
    public ValidatedBoolean bigCatchOn = new ValidatedBoolean(true);

    @Name("Fabled")
    public ValidatedBoolean bigCatchFabled = new ValidatedBoolean(true);

    @Name("Fabled color")
    @Desc("§7Click to pick one; Default follows Variant Pulse's fabled color")
    public ValidatedString bigCatchFabledColor = new ValidatedString("");

    @Name("Candy Cane")
    @Desc("§7The Christmas event's variant: the same as its Variant Pulse (red and white)")
    public ValidatedBoolean bigCatchCandyCane = new ValidatedBoolean(true);

    @Name("Trophy")
    public ValidatedBoolean bigCatchTrophy = new ValidatedBoolean(true);

    @Name("Trophy color")
    @Desc("§7Click to pick one; Default follows Variant Pulse's trophy color")
    public ValidatedString bigCatchTrophyColor = new ValidatedString("");

    @Name("Mythical")
    public ValidatedBoolean bigCatchMythical = new ValidatedBoolean(false);

    @Name("Mythical color")
    @Desc("§7Click to pick one; Default is the server's mythical red")
    public ValidatedString bigCatchMythicalColor = new ValidatedString("");

    @Name("Gigantic")
    public ValidatedBoolean bigCatchGigantic = new ValidatedBoolean(true);

    @Name("Gigantic color")
    @Desc("§7Click to pick one; Default is the server's gigantic red")
    public ValidatedString bigCatchGiganticColor = new ValidatedString("");

    @Name("Albino")
    public ValidatedBoolean bigCatchAlbino = new ValidatedBoolean(true);

    @Name("Albino color")
    @Desc("§7Click to pick one; Default follows Variant Pulse's albino color")
    public ValidatedString bigCatchAlbinoColor = new ValidatedString("");

    @Name("Melanistic")
    public ValidatedBoolean bigCatchMelanistic = new ValidatedBoolean(true);

    @Name("Melanistic color")
    @Desc("§7Click to pick one; Default follows Variant Pulse's melanistic color")
    public ValidatedString bigCatchMelanisticColor = new ValidatedString("");

    @Name("Legendary")
    public ValidatedBoolean bigCatchLegendary = new ValidatedBoolean(false);

    @Name("Legendary color")
    @Desc("§7Click to pick one; Default is the server's legendary orange")
    public ValidatedString bigCatchLegendaryColor = new ValidatedString("");

    @Name("Screen edge glow")
    public ValidatedBoolean bigCatchGlow = new ValidatedBoolean(true);

    @Name("Glow strength in %")
    public ValidatedInt bigCatchGlowOpacity = new ValidatedInt(45, 100, 5, ValidatedNumber.WidgetType.SLIDER);

    @Name("Glow length")
    @Desc("§71 is the normal length (0.6 seconds); 3 lasts three times as long")
    @ConfigGroup.Pop
    public ValidatedFloat bigCatchGlowLength = ValidatedNumber.withIncrement(new ValidatedFloat(2.5f, 5.0f, 0.5f), 0.25f);

    @Name("Variant Pulse")
    @Desc("§7The moment an albino, melanistic, trophy or fabled fish bites YOUR line (the server shows its badge at your bobber), the edges of your screen pulse in its color while you reel it in. Other players' fish never set it off")
    public ConfigGroup variantPulseGroup = new ConfigGroup("variant_pulse_group");

    @Name("Variant pulse")
    public ValidatedBoolean variantPulseOn = new ValidatedBoolean(true);

    @Name("Albino")
    public ValidatedBoolean variantPulseAlbino = new ValidatedBoolean(true);

    @Name("Albino color")
    @Desc("§7Click to pick one; Default is white (the variant pulse and the big catch moment both use it)")
    public ValidatedString variantAlbinoColor = new ValidatedString("");

    @Name("Albino strength in %")
    @Desc("§7How strong this variant's pulse is. 0: the same as Pulse strength below")
    public ValidatedInt variantPulseAlbinoStrength = new ValidatedInt(0, 100, 0, ValidatedNumber.WidgetType.SLIDER);

    @Name("Melanistic")
    public ValidatedBoolean variantPulseMelanistic = new ValidatedBoolean(true);

    @Name("Melanistic color")
    @Desc("§7Click to pick one; Default is violet (the variant pulse and the big catch moment both use it)")
    public ValidatedString variantMelanisticColor = new ValidatedString("");

    @Name("Melanistic strength in %")
    @Desc("§7How strong this variant's pulse is. 0: the same as Pulse strength below")
    public ValidatedInt variantPulseMelanisticStrength = new ValidatedInt(0, 100, 0, ValidatedNumber.WidgetType.SLIDER);

    @Name("Trophy")
    public ValidatedBoolean variantPulseTrophy = new ValidatedBoolean(true);

    @Name("Trophy color")
    @Desc("§7Click to pick one; Default is gold (the variant pulse and the big catch moment both use it)")
    public ValidatedString variantTrophyColor = new ValidatedString("");

    @Name("Trophy strength in %")
    @Desc("§7How strong this variant's pulse is. 0: the same as Pulse strength below")
    public ValidatedInt variantPulseTrophyStrength = new ValidatedInt(0, 100, 0, ValidatedNumber.WidgetType.SLIDER);

    @Name("Fabled")
    public ValidatedBoolean variantPulseFabled = new ValidatedBoolean(true);

    @Name("Fabled color")
    @Desc("§7Click to pick one; Default is red (the variant pulse and the big catch moment both use it)")
    public ValidatedString variantFabledColor = new ValidatedString("");

    @Name("Fabled strength in %")
    @Desc("§7How strong this variant's pulse is. 0: the same as Pulse strength below")
    public ValidatedInt variantPulseFabledStrength = new ValidatedInt(0, 100, 0, ValidatedNumber.WidgetType.SLIDER);

    @Name("Candy Cane")
    @Desc("§7The Christmas event's variant")
    public ValidatedBoolean variantPulseCandyCane = new ValidatedBoolean(true);

    @Name("Candy Cane strength in %")
    @Desc("§7How strong this variant's pulse is. 0: the same as Pulse strength below")
    public ValidatedInt variantPulseCandyCaneStrength = new ValidatedInt(0, 100, 0, ValidatedNumber.WidgetType.SLIDER);

    @Name("Pulse style")
    @Desc("§7Heartbeat: a glow from every edge beating like a heart, with a fine line at the very edge. Chasing light: two streaks of light racing round the edge, over a soft glow")
    public me.fzzyhmstrs.fzzy_config.validation.misc.ValidatedEnum<dannypx.foe.type.PulseStyle> variantPulseStyle =
            new me.fzzyhmstrs.fzzy_config.validation.misc.ValidatedEnum<>(dannypx.foe.type.PulseStyle.HEARTBEAT, me.fzzyhmstrs.fzzy_config.validation.misc.ValidatedEnum.WidgetType.CYCLING);

    @Name("Pulse strength in %")
    @Desc("§7For every variant whose own strength is 0")
    public ValidatedInt variantPulseOpacity = new ValidatedInt(40, 100, 5, ValidatedNumber.WidgetType.SLIDER);

    @ConfigGroup.Pop
    @Name("Keep pulsing until it's caught")
    @Desc("§7Off: one pulse when it bites")
    public ValidatedBoolean variantPulseKeep = new ValidatedBoolean(true);


    @Name("New variant message")
    @Desc("§7A line in chat when you catch an Albino, Melanistic, Trophy or Fabled of a fish you didn't have in it at that location yet (\"[FOE+] New ALBINO Largemouth Bass 4/15 Everglades!\"), as /comp counts them. Duplicates say nothing")
    public ValidatedBoolean newOtherVariantMessage = new ValidatedBoolean(true);

    @Name("New Candy Cane message")
    @Desc("§7A line in chat when you catch a Candy Cane of a fish you didn't have at that location yet (\"[FOE+] New CANDYCANE! Ruddy Bowfin 1/15 Everglades!\"). Duplicates say nothing")
    public ValidatedBoolean newVariantMessage = new ValidatedBoolean(true);

    @Name("New gigantic message")
    @Desc("§7A line in chat when you catch a gigantic of a fish you didn't have one of at that location yet (\"[FOE+] New GIGANTIC Blue Marlin 16/27 Hawaii!\"), as /comp counts them")
    public ValidatedBoolean newGiganticMessage = new ValidatedBoolean(true);

    @Name("Personal best message")
    @Desc("§7A line in chat when a fish beats your best weight or length for it, and by how much (\"[FOE+] PB! King Mackerel 88.08lb (+3.11lb) 71.04in (+0.39in)\"). Your bests are read from /comp")
    public ValidatedBoolean personalBestMessage = new ValidatedBoolean(true);

    @Name("Snapped fish message")
    @Desc("§7A line in chat when a fish snaps your line, with the fish it was. Its sound: O → Settings → Sounds")
    public ValidatedBoolean snappedFishMessage = new ValidatedBoolean(true);

    @Name("Location complete message")
    @Desc("§7A line in chat when you've caught every fish at a location in a variant, or gigantic (\"[FOE+] All Candy Cane at Hawaii caught!\")")
    public ValidatedBoolean newVariantLocationDone = new ValidatedBoolean(true);

    @Name("FOE Catch Popup")
    @Desc("§7The floating text for a fish you catch, when the Fish catch style is Floating or Both. Its lines can be turned on and off here or in the HUD Editor (Popups)")
    public ConfigGroup catchPopupGroup = new ConfigGroup("catch_popup_group");

    @Name("Show the catch popup")
    public ValidatedBoolean showCatchPopup = new ValidatedBoolean(true);


    @Name("Show the catch icon")
    @Desc("§7The server's big catch picture above the name")
    public ValidatedBoolean catchPopupShowIcon = new ValidatedBoolean(true);

    @Name("Show the name")
    public ValidatedBoolean catchPopupShowName = new ValidatedBoolean(true);

    @Name("Show the size")
    @Desc("§7Baby, Juvenile, Adult, Large or Gigantic")
    public ValidatedBoolean catchPopupShowSize = new ValidatedBoolean(true);

    @Name("Show weight")
    public ValidatedBoolean catchPopupShowWeight = new ValidatedBoolean(true);

    @Name("Show length")
    public ValidatedBoolean catchPopupShowLength = new ValidatedBoolean(true);

    @Name("Units")
    @Desc("§7Weight and length in pounds and inches, kilograms and centimeters, or both")
    public ValidatedEnum<dannypx.foe.type.PopupUnits> catchPopupUnits = new ValidatedEnum<>(dannypx.foe.type.PopupUnits.BOTH, ValidatedEnum.WidgetType.CYCLING);

    @Name("Show size bonus")
    @Desc("§7Your size bonus when you caught it: the size bonuses on your lure or bait, rod and armor added up (one under \"While fishing ...\" only counts there)")
    public ValidatedBoolean catchPopupShowSizeBonus = new ValidatedBoolean(true);

    @Name("Size bonus only during contests")
    @Desc("§7Only while a contest is on where you're fishing")
    public ValidatedBoolean catchPopupSizeBonusContestOnly = new ValidatedBoolean(false);

    @Name("Show \"Inventory Full!\"")
    public ValidatedBoolean catchPopupShowInventoryFull = new ValidatedBoolean(true);

    @Name("X Position in %")
    public ValidatedInt catchPopupXPosition = new ValidatedInt(50, 100, 0, ValidatedNumber.WidgetType.SLIDER);

    @Name("Y Position in %")
    public ValidatedInt catchPopupYPosition = new ValidatedInt(30, 100, 0, ValidatedNumber.WidgetType.SLIDER);

    @Name("Border color")
    @Desc("§7A box behind the catch popup with a border in this color. Click to pick one; Default is no box, just the words")
    public ValidatedString catchPopupBorderColor = new ValidatedString("");

    @Name("Display time in seconds")
    public ValidatedInt catchPopupTime = new ValidatedInt(5, 30, 1, ValidatedNumber.WidgetType.SLIDER);

    @Name("Fade away")
    @Desc("§7The popup fades out over its last second (and in over its first few moments) instead of vanishing")
    public ValidatedBoolean catchPopupFade = new ValidatedBoolean(false);

    @ConfigGroup.Pop
    @Name("Scale")
    @Desc("§7This will scale based on the ratio. So 0.5 would be half the size")
    public ValidatedFloat catchPopupScale = ValidatedNumber.withIncrement(new ValidatedFloat(1.0f, 2.0f, 0.5f), 0.05f);


    @Name("FOE Pet Popup")
    @Desc("§7The floating text for a pet you fish up, when the Pet catch style is Floating or Both. Its lines can be turned on and off here or in the HUD Editor (Popups)")
    public ConfigGroup petPopupGroup = new ConfigGroup("pet_popup_group");

    @Name("Show the pet popup")
    public ValidatedBoolean showPetPopup = new ValidatedBoolean(true);

    @Name("Show the name")
    public ValidatedBoolean petPopupName = new ValidatedBoolean(true);

    @Name("Show the rarity")
    public ValidatedBoolean petPopupRarity = new ValidatedBoolean(true);

    @Name("Show the level")
    @Desc("§7Its level (\"Lv. 0\": a pet you just fished up is always level 0)")
    public ValidatedBoolean petPopupLevel = new ValidatedBoolean(false);

    @Name("Show the rating")
    public ValidatedBoolean petPopupRating = new ValidatedBoolean(true);

    @Name("Show the stats")
    @Desc("§7Its four stats: climate luck and scale, location luck and scale")
    public ValidatedBoolean petPopupStats = new ValidatedBoolean(true);

    @Name("Show the stat names")
    @Desc("§7The line under the stats saying which is which")
    public ValidatedBoolean petPopupStatNames = new ValidatedBoolean(true);

    @Name("Show \"Inventory Full!\"")
    public ValidatedBoolean petPopupShowInventoryFull = new ValidatedBoolean(true);

    @Name("X Position in %")
    @Desc("§7Where the pet popup shows: move it in Move HUDs")
    public ValidatedInt petPopupXPosition = new ValidatedInt(50, 100, 0, ValidatedNumber.WidgetType.SLIDER);

    @Name("Y Position in %")
    public ValidatedInt petPopupYPosition = new ValidatedInt(30, 100, 0, ValidatedNumber.WidgetType.SLIDER);

    @Name("Border color")
    @Desc("§7A box behind the pet popup with a border in this color. Click to pick one; Default is no box, just the words")
    public ValidatedString petPopupBorderColor = new ValidatedString("");

    @Name("Display time in seconds")
    public ValidatedInt petPopupTime = new ValidatedInt(5, 30, 1, ValidatedNumber.WidgetType.SLIDER);

    @Name("Fade away")
    @Desc("§7The popup fades out over its last second (and in over its first few moments) instead of vanishing")
    public ValidatedBoolean petPopupFade = new ValidatedBoolean(false);

    @ConfigGroup.Pop
    @Name("Pet popup scale")
    @Desc("§7The pet popup's size: 0.5 is half the size")
    public ValidatedFloat petPopupScale = ValidatedNumber.withIncrement(new ValidatedFloat(1.0f, 2.0f, 0.5f), 0.05f);

    @Override
    public @NotNull FileType fileType() {
        return FileType.JSON;
    }
}
