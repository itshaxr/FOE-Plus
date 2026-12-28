package dannypx.foe.screens;

import dannypx.foe.config.Configs;
import me.fzzyhmstrs.fzzy_config.validation.misc.ValidatedBoolean;

import java.util.List;

/// What the catch popup and the pet popup show, each on or off (the HUD Editor's last two; also in Settings).
final class PopupLines {
    private PopupLines() {}

    record Toggle(String label, ValidatedBoolean entry) {}

    static List<Toggle> fish() {
        var c = Configs.hudConfig;
        return List.of(new Toggle("Popup", c.showCatchPopup), new Toggle("Catch icon", c.catchPopupShowIcon),
                new Toggle("Name", c.catchPopupShowName), new Toggle("Size", c.catchPopupShowSize),
                new Toggle("Weight", c.catchPopupShowWeight), new Toggle("Length", c.catchPopupShowLength),
                new Toggle("Size bonus", c.catchPopupShowSizeBonus), new Toggle("Size bonus: contests only", c.catchPopupSizeBonusContestOnly),
                new Toggle("Inventory Full!", c.catchPopupShowInventoryFull), new Toggle("Fade away", c.catchPopupFade));
    }

    static List<Toggle> pet() {
        var c = Configs.hudConfig;
        return List.of(new Toggle("Popup", c.showPetPopup), new Toggle("Name", c.petPopupName),
                new Toggle("Rarity", c.petPopupRarity), new Toggle("Level", c.petPopupLevel),
                new Toggle("Rating", c.petPopupRating), new Toggle("Stats", c.petPopupStats),
                new Toggle("Stat names", c.petPopupStatNames), new Toggle("Inventory Full!", c.petPopupShowInventoryFull),
                new Toggle("Fade away", c.petPopupFade));
    }
}
