package dannypx.foe.compat;

import com.terraformersmc.modmenu.api.ConfigScreenFactory;
import com.terraformersmc.modmenu.api.ModMenuApi;
import dannypx.foe.screens.FoeSettingsScreen;

/** Mod Menu's settings button on FOE+: its settings, as O → Settings opens them. (Only loaded when Mod Menu is there.) */
public final class ModMenu implements ModMenuApi {
    @Override
    public ConfigScreenFactory<?> getModConfigScreenFactory() {
        return parent -> {
            ItemsReady.ensure();
            return new FoeSettingsScreen(parent);
        };
    }
}
