package dannypx.foe.config;

import dannypx.foe.FishOnMCExtras;
import me.fzzyhmstrs.fzzy_config.annotations.Version;
import me.fzzyhmstrs.fzzy_config.api.FileType;
import me.fzzyhmstrs.fzzy_config.config.Config;
import me.fzzyhmstrs.fzzy_config.config.ConfigGroup;
import me.fzzyhmstrs.fzzy_config.util.Translatable;
import me.fzzyhmstrs.fzzy_config.validation.misc.ValidatedBoolean;
import me.fzzyhmstrs.fzzy_config.validation.misc.ValidatedString;
import me.fzzyhmstrs.fzzy_config.validation.number.ValidatedFloat;
import me.fzzyhmstrs.fzzy_config.validation.number.ValidatedInt;
import me.fzzyhmstrs.fzzy_config.validation.number.ValidatedNumber;
import net.minecraft.resources.Identifier;
import org.jetbrains.annotations.NotNull;

@Version(version = 8)
@Translatable.Name("Renderer Configuration")
@Translatable.Desc("§7Configure renderer of various things")
public class RendererConfig extends Config {
    public RendererConfig() {
        super(Identifier.fromNamespaceAndPath(FishOnMCExtras.MOD_ID, "renderer_config"));
    }

    @Name("Hat Renderer")
    @Desc("§7This is the hat renderer for server hats")
    public ConfigGroup hatGroup = new ConfigGroup("hat_group");

    @Name("The hat height")
    public ValidatedNumber<Float> hatHeight = new ValidatedFloat(1.00f, 1.50f, 0.50f, ValidatedNumber.WidgetType.SLIDER);

    @ConfigGroup.Pop
    @Name("The hat scale")
    public ValidatedNumber<Float> hatScale = new ValidatedFloat(1.00f, 1.25f, 0.50f, ValidatedNumber.WidgetType.SLIDER);

    @Name("Rod Renderer")
    @Desc("§7This is the rod renderer for server rods")
    public ConfigGroup rodGroup = new ConfigGroup("rod_group");

    @Name("The rod scale")
    public ValidatedNumber<Float> rodScale = new ValidatedFloat(1.00f, 1.50f, 0.50f, ValidatedNumber.WidgetType.SLIDER);

    @Name("The rod x position")
    public ValidatedNumber<Float> rodXPosition = new ValidatedFloat(0.00f, 0.50f, -0.50f, ValidatedNumber.WidgetType.SLIDER);

    @Name("The rod y position")
    public ValidatedNumber<Float> rodYPosition = new ValidatedFloat(0.00f, 0.50f, -0.50f, ValidatedNumber.WidgetType.SLIDER);

    @Name("The rod z position")
    public ValidatedNumber<Float> rodZPosition = new ValidatedFloat(0.00f, 0.50f, -0.50f, ValidatedNumber.WidgetType.SLIDER);

    @Name("The line x position after rod scaling")
    public ValidatedNumber<Float> lineXPosition = new ValidatedFloat(0.00f, 0.50f, -0.50f, ValidatedNumber.WidgetType.SLIDER);

    @Name("The rod y position  after rod scaling")
    public ValidatedNumber<Float> lineYPosition = new ValidatedFloat(0.00f, 0.50f, -0.50f, ValidatedNumber.WidgetType.SLIDER);

    @ConfigGroup.Pop
    @Name("The rod z position  after rod scaling")
    public ValidatedNumber<Float> lineZPosition = new ValidatedFloat(0.00f, 0.50f, -0.50f, ValidatedNumber.WidgetType.SLIDER);

    @Name("Item Markers")
    @Desc("§7The little marks FOE+ draws on items in your inventory, chests and menus: their rarity, pet ratings, max stats")
    public ConfigGroup itemMarkerGroup = new ConfigGroup("item_marker_group");

    @Name("Item icon style")
    @Desc("§7How the markers on items look: FOE+ (the rarity dot and the rating letter) or FOE (the rarity corner and a corner in the rating's colour, for players coming from FOE). The held-item star takes the amulet's colour in both. Also in O → Icons")
    public me.fzzyhmstrs.fzzy_config.validation.misc.ValidatedEnum<dannypx.foe.type.IconStyle> iconStyle =
            new me.fzzyhmstrs.fzzy_config.validation.misc.ValidatedEnum<>(dannypx.foe.type.IconStyle.FOE_PLUS, me.fzzyhmstrs.fzzy_config.validation.misc.ValidatedEnum.WidgetType.CYCLING);

    @Name("Show Rarity marker")
    @Desc("§7The item's rarity as a dot (FOE+) or a corner (FOE), as Item icon style says")
    public ValidatedBoolean showRarityMarker = new ValidatedBoolean(true);

    // From tacklebox by landofif (MIT), with its permission.
    @Name("Rarity marks behind items")
    @Desc("§7A see-through circle or square in the item's rarity colour behind it, in place of the rarity dot or corner. Circles or squares: Customize → Item Icons")
    public ValidatedBoolean rarityCircles = new ValidatedBoolean(false);

    @Name("Rarity circles: shape")
    @Desc("§7A round circle, or a square filling the item's whole slot box with a stronger edge. Either way the equipped pet's gold ring is left off")
    public me.fzzyhmstrs.fzzy_config.validation.misc.ValidatedEnum<dannypx.foe.type.RarityLook> rarityCircleShape =
            new me.fzzyhmstrs.fzzy_config.validation.misc.ValidatedEnum<>(dannypx.foe.type.RarityLook.CIRCLE, me.fzzyhmstrs.fzzy_config.validation.misc.ValidatedEnum.WidgetType.CYCLING);

    @Name("Rarity marks: strength in %")
    public ValidatedInt rarityCircleOpacity = new ValidatedInt(40, 100, 5, ValidatedNumber.WidgetType.SLIDER);

    @Name("Rarity circles: fade (square)")
    @Desc("§7The square fades in from clear at its top. Square only")
    public ValidatedBoolean rarityCircleGradient = new ValidatedBoolean(false);

    @Name("Show Equipped Pet Item")
    @Desc("§7A star on a pet that's holding an item (an amulet)")
    public ValidatedBoolean showPetEquippedMarker = new ValidatedBoolean(true);

    @Name("Experimental: alternate amulet icons")
    @Desc("§7In place of the star, each amulet's own icon on a pet holding it: a ring for the Moon Amulet, a flask for Bigfoot's Necklace, + for the Prospecting Amulet, an hourglass for Wade's Amulet and Titan's Graceful Necklace, Pet Luck for Bigfoot's Amulet (the rest keep the star). Also in O → Experimental")
    public ValidatedBoolean experimentalAmuletIcons = new ValidatedBoolean(false);

    @Name("Amulet icon colour: Moon Amulet")
    @Desc("§7The Moon Amulet's ring (Experimental: alternate amulet icons). Default is its own green")
    public ValidatedString amuletMoonColor = new ValidatedString("");

    @Name("Amulet icon colour: Bigfoot's Necklace")
    @Desc("§7Bigfoot's Necklace's flask (Experimental: alternate amulet icons). Default is its own teal")
    public ValidatedString amuletFlaskColor = new ValidatedString("");

    @Name("Amulet icon colour: Bigfoot's Amulet")
    @Desc("§7Bigfoot's Amulet's Pet Luck icon (Experimental: alternate amulet icons). Default is its own pink")
    public ValidatedString amuletPetLuckColor = new ValidatedString("");

    @Name("Amulet icon colour: Prospecting Amulet")
    @Desc("§7The Prospecting Amulet's + (Experimental: alternate amulet icons). Default is its own gold")
    public ValidatedString amuletProspectColor = new ValidatedString("");

    @Name("Amulet icon colour: Wade's Amulet")
    @Desc("§7Wade's Amulet's hourglass (Experimental: alternate amulet icons). Default is its own yellow")
    public ValidatedString amuletWaitColor = new ValidatedString("");

    @Name("Amulet icon colour: Titan's Graceful Necklace")
    @Desc("§7Titan's Graceful Necklace's hourglass (Experimental: alternate amulet icons). Default is its own yellow")
    public ValidatedString amuletTitanColor = new ValidatedString("");

    @Name("Equipped pet item star colour")
    @Desc("§7The star on a pet holding an item: Default is the held item's own colour (pink for a Bigfoot Amulet); pick one to use it for every pet")
    public ValidatedString petEquippedMarkerColor = new ValidatedString("");

    @Name("Gold ring on equipped pet")
    public ValidatedBoolean showEquippedPetHighlight = new ValidatedBoolean(true);

    @Name("Equipped pet ring colour")
    @Desc("§7The ring around your equipped pet in menus: Default is gold")
    public ValidatedString equippedPetRingColor = new ValidatedString("");

    @Name("Always show pet rating letter")
    public ValidatedBoolean showPetRatingLetter = new ValidatedBoolean(true);

    @Name("Show max Luck/Scale pet marker")
    public ValidatedBoolean showMaxPetStatsMarker = new ValidatedBoolean(true);

    @Name("100 on perfect pets")
    @Desc("§7A pet at Max Luck and Max Scale gets a small 💯 in its bottom left corner, in place of the purple clover and anchor")
    public ValidatedBoolean perfectPetHundred = new ValidatedBoolean(false);

    @Name("Green clover for Max Luck on pets")
    @Desc("§7The Max Luck clover on a pet in your inventory in green. Off: in the max purple, like the Max Scale anchor and maxed rod parts")
    public ValidatedBoolean maxLuckGreenClub = new ValidatedBoolean(false);

    @Name("Show max stat rod part marker")
    @Desc("§7A purple dot in the top-right corner of rod parts rolled at the highest their rarity can roll, and on rods with two different max stats (only with the calibration icons off: those turn purple instead)")
    public ValidatedBoolean showMaxRodPartMarker = new ValidatedBoolean(true);

    @Name("Show rod part calibration icon")
    @Desc("§7A small icon in the bottom-right of a rod part (and of a rod, for its parts) for what it's calibrated for: XP, money, luck, scale, prospect, albino, melanistic, trophy or bite/reel speed. All purple when rolled at its max")
    public ValidatedBoolean showRodPartRollIcon = new ValidatedBoolean(true);

    @Name("Skin-coloured pet tooltips")
    @Desc("§7A pet wearing a skin: its tooltip framed in the skin's colours")
    public ValidatedBoolean skinTooltipFrames = new ValidatedBoolean(true);

    @ConfigGroup.Pop
    @Name("Items without rarity markers")
    @Desc("§7Item types that never get a rarity marker or circle, separated by commas.\n\nIf you don't know what item type certain items are, check in the Debug Screen.\n\n1. Turn on Debug mode in Debug Configurations\n2. Hold an item\n3. Go to the Debug Screen\n4. Scroll to InventoryHandler\n5. You can read the item type in Current Held Item")
    public ValidatedString blackListItems = new ValidatedString.Builder("")
            .withCorrector().build();

    @Name("FOE+ Players")
    @Desc("§7How players who use FOE+ show up: the + and icon by their name, and your own + colour")
    public ConfigGroup foePlusPlayersGroup = new ConfigGroup("foe_plus_players_group");

    @Name("+ above FOE+ users' heads")
    @Desc("§7Players near you who use this mod get a + after their name above their head")
    public ValidatedBoolean showFoePlusMarker = new ValidatedBoolean(true);

    @Name("FOE+ icon above FOE+ users' heads")
    @Desc("§7The FOE+ icon before the name above the head of players who use this mod")
    public ValidatedBoolean showFoePlusIcon = new ValidatedBoolean(true);

    @Name("+ in the tab list")
    @Desc("§7Players who use this mod get their + after their name in the tab list (Tab)")
    public ValidatedBoolean showFoePlusTabMarker = new ValidatedBoolean(true);

    /// Your + in a colour of your own from the colour wheel ("#FF77CC"; "" for one from the list). Picked in the O
    /// menu, so it has no line of its own in the settings.
    public ValidatedString foePlusCustomColor = new ValidatedString("");

    @ConfigGroup.Pop
    @Name("Your + colour")
    @Desc("§7The colour of the + after your name, for everyone with FOE+ (pick it in the O menu). -1 = default")
    public ValidatedInt foePlusColor = new ValidatedInt(-1, 16, -1);


    @Name("Pets, Players & Bobbers")
    @Desc("§7Pets following you, name plates, your fishing line, hook and bobber, and the server's floating text")
    public ConfigGroup entityModelGroup = new ConfigGroup("entity_model_renderer_group");

    @Name("Show pet")
    public ValidatedBoolean showPet = new ValidatedBoolean(true);

    @Name("Show pet names")
    public ValidatedBoolean showPetName = new ValidatedBoolean(true);

    @Name("Show nameplate on players")
    public ValidatedBoolean showPlayerNamePlate = new ValidatedBoolean(true);

    @Name("Hide your own nameplate")
    @Desc("§7Hides everything above your own head (your name, level, badges and the rest) in third person. Other players still see it")
    public ValidatedBoolean hideOwnNamePlate = new ValidatedBoolean(false);

    @Name("Floating text backgrounds")
    @Desc("§7The dark box behind server text like FISH MERCHANT. Some shaders (Photon) draw it solid black. AUTO hides it only while a shader pack is on")
    public me.fzzyhmstrs.fzzy_config.validation.misc.ValidatedEnum<dannypx.foe.type.TextBackgroundMode> textDisplayBackground =
            new me.fzzyhmstrs.fzzy_config.validation.misc.ValidatedEnum<>(dannypx.foe.type.TextBackgroundMode.AUTO, me.fzzyhmstrs.fzzy_config.validation.misc.ValidatedEnum.WidgetType.CYCLING);

    @Name("Fishing line colour")
    @Desc("§7Your own fishing line in your colour (only on your screen). Default is the game's own")
    public ValidatedString fishingLineColor = new ValidatedString("");

    @Name("Use the 3D fishing hook texture")
    public ValidatedBoolean showNewFishingHook = new ValidatedBoolean(true);

    @Name("3D bobber style")
    @Desc("§7The colours of your 3D bobber. Also in O → Bobber")
    public me.fzzyhmstrs.fzzy_config.validation.misc.ValidatedEnum<dannypx.foe.type.BobberStyle> bobberStyle =
            new me.fzzyhmstrs.fzzy_config.validation.misc.ValidatedEnum<>(dannypx.foe.type.BobberStyle.CLASSIC, me.fzzyhmstrs.fzzy_config.validation.misc.ValidatedEnum.WidgetType.CYCLING);

    @Name("Custom bobber colour")
    @Desc("§7The Custom bobber's body colour (#RRGGBB). Neon colours are toned down. Also in O → Bobber → Custom")
    public ValidatedString bobberCustomBody = new ValidatedString("");

    @Name("Custom bobber stripe")
    @Desc("§7The Custom bobber's stripe colour (#RRGGBB). Neon colours are toned down. Also in O → Bobber → Custom")
    public ValidatedString bobberCustomStripe = new ValidatedString("");

    @Name("Bobber recolours")
    @Desc("§7Your recoloured presets (PRESET:RRGGBB:RRGGBB;...). Set in O → Bobber → Recolour")
    public ValidatedString bobberRecolours = new ValidatedString("");

    @Name("3D bobber shape")
    @Desc("§7Classic (the block bobber) or Round (a round float, like a real one). Every colour preset works on both. Also in O → Bobber")
    public me.fzzyhmstrs.fzzy_config.validation.misc.ValidatedEnum<dannypx.foe.type.BobberShape> bobberShape =
            new me.fzzyhmstrs.fzzy_config.validation.misc.ValidatedEnum<>(dannypx.foe.type.BobberShape.CLASSIC, me.fzzyhmstrs.fzzy_config.validation.misc.ValidatedEnum.WidgetType.CYCLING);

    @Name("Bobber size")
    @Desc("§7How big your own bobber is drawn (only you see it; other bobbers stay their size)")
    public ValidatedNumber<Float> bobberScale = new ValidatedFloat(1.00f, 50.00f, 0.50f, ValidatedNumber.WidgetType.SLIDER);

    @Name("Show other FOE+ users' bobber styles")
    @Desc("§7Other FOE+ users' bobbers show the preset they picked. Off, or for players without FOE+: Classic")
    public ValidatedBoolean showOtherBobberStyles = new ValidatedBoolean(true);

    @Name("Bobber timer")
    @Desc("§7How long your bobber has been out, in seconds, over your own bobber (hidden once a fish is on)")
    public ValidatedBoolean showBobberTimer = new ValidatedBoolean(true);

    @Name("Bobber timer: show \"s\" after the time")
    public ValidatedBoolean bobberTimerSecondsSuffix = new ValidatedBoolean(true);

    @Name("Use custom hat positions")
    public ValidatedBoolean showHatPositions = new ValidatedBoolean(true);

    @Name("Use custom fishing rod positions")
    public ValidatedBoolean showFishingRodPositions = new ValidatedBoolean(true);

    @Name("Fish Holding")
    public ConfigGroup fishHolding = new ConfigGroup("fish_holding_group");

    @Name("Hold fish in both hands in third person")
    public ValidatedBoolean useBothHandsHoldingFishThirdPerson = new ValidatedBoolean(true);

    @Name("Hold fish in both hands in first person")
    public ValidatedBoolean useBothHandsHoldingFishFirstPerson = new ValidatedBoolean(true);

    public ValidatedFloat firstPersonMinimumScaleInUnits = new ValidatedFloat(256, 2048, 16);

    public ValidatedFloat firstPersonMaximumScaleInUnits = new ValidatedFloat(1400, 2048, 16);

    public ValidatedFloat firstPersonRateScaleInUnits = new ValidatedFloat(1.00F, 10.00F, 0.01F, ValidatedNumber.WidgetType.SLIDER);

    public ValidatedFloat thirdPersonMinimumScaleInUnits = new ValidatedFloat(16, 2048, 16);

    public ValidatedFloat thirdPersonMaximumScaleInUnits = new ValidatedFloat(50, 2048, 16);

    @ConfigGroup.Pop
    public ValidatedFloat thirdPersonRateScaleInUnits = new ValidatedFloat(0.60F, 10.00F, 0.01F, ValidatedNumber.WidgetType.SLIDER);

    @Name("Fishing Hook Light")
    @Desc("§7This is the light that emits from the fishing hook")
    public ConfigGroup fishingHookLightGroup = new ConfigGroup("fishing_hook_light_renderer_group");

    @Name("Emit light from fishing hook")
    public ValidatedBoolean showLightFishingHook = new ValidatedBoolean(true);

    @Name("Light Radius")
    public ValidatedInt lightRadiusFishingHook = new ValidatedInt(5, 15, 0, ValidatedNumber.WidgetType.SLIDER);

    @ConfigGroup.Pop
    @Name("Max Light Level")
    public ValidatedInt maxLightLevelFishingHook = new ValidatedInt(10, 15, 0, ValidatedNumber.WidgetType.SLIDER);

    @ConfigGroup.Pop
    @Name("Show bait on fishing hook")
    public ValidatedBoolean showBaitOnFishingHook = new ValidatedBoolean(true);

    @Name("Show ripple on bite")
    public ValidatedBoolean showRippleOnBite = new ValidatedBoolean(true);

    // From tacklebox by landofif (MIT), with its permission.
    @Name("Water Rings")
    @Desc("§7Flat rings on the water at your bobber: they come quicker as a fish swims in, a bigger one on the bite, a wake behind your fish, and one in the fish's rarity colour when you catch it")
    public ConfigGroup waterRingsGroup = new ConfigGroup("water_rings_group");

    @Name("Water rings")
    public ValidatedBoolean waterRingsOn = new ValidatedBoolean(true);

    @Name("Rings at the bobber as a fish comes")
    @Desc("§7They come quicker as the fish nears, and one bigger ring on the bite")
    public ValidatedBoolean waterRingsBite = new ValidatedBoolean(false);

    @Name("Wake behind your fish")
    @Desc("§7Small rings along your fish's trail as it swims in")
    public ValidatedBoolean waterRingsWake = new ValidatedBoolean(false);

    @Name("Ring when you catch a fish")
    @Desc("§7One big ring where your bobber was, in the fish's rarity colour")
    public ValidatedBoolean waterRingsCatch = new ValidatedBoolean(true);

    @Name("Sparkles on a legendary, mythical or special catch")
    public ValidatedBoolean waterRingsSparkles = new ValidatedBoolean(true);

    @Name("Strength in %")
    public ValidatedInt waterRingsOpacity = new ValidatedInt(60, 100, 5, ValidatedNumber.WidgetType.SLIDER);

    @Name("Size")
    public ValidatedFloat waterRingsSize = ValidatedNumber.withIncrement(new ValidatedFloat(0.95f, 2.5f, 0.5f), 0.05f);

    @ConfigGroup.Pop
    @Name("Thickness")
    public ValidatedFloat waterRingsWidth = ValidatedNumber.withIncrement(new ValidatedFloat(1.0f, 3.0f, 0.5f), 0.05f);

    @Name("Hide armor on players")
    public ValidatedBoolean hideArmor = new ValidatedBoolean(false);

    @Name("Small Stack Count Number")
    public ConfigGroup smallStackCountGroup = new ConfigGroup("small_stack_count_group");

    @Name("Use small stack count number")
    public ValidatedBoolean useSmallStackCountNumber = new ValidatedBoolean(true);

    @ConfigGroup.Pop
    @Name("Show stack count on bait")
    public ValidatedBoolean showStackCountOnBait = new ValidatedBoolean(true);

    @Name("Tab List")
    @Desc("§7The player list you see while holding Tab")
    public ConfigGroup tabRendererGroup = new ConfigGroup("tab_renderer_group");

    @Name("Clean tab list tags")
    @Desc("§7Show rank tags in the tab list as FOE's compact lettered squares")
    public ValidatedBoolean cleanTabListTags = new ValidatedBoolean(true);

    @ConfigGroup.Pop
    @Name("Show online crew members")
    public ValidatedBoolean showOnlineCrewMembers = new ValidatedBoolean(true);

    @Name("Chat")
    @Desc("§7Marks FOE+ adds to chat")
    public ConfigGroup chatRendererGroup = new ConfigGroup("chat_renderer_group");

    @ConfigGroup.Pop
    @Name("Show crew chat marker")
    public ValidatedBoolean showCrewChatMarker = new ValidatedBoolean(true);

    @Override
    public @NotNull FileType fileType() {
        return FileType.JSON;
    }
}
