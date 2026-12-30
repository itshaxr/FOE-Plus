package com.terraformersmc.modmenu.api;

/** The part of Mod Menu's API that FOE+ uses, to build against. It isn't put in the jar: Mod Menu brings its own. */
public interface ModMenuApi {
    default ConfigScreenFactory<?> getModConfigScreenFactory() {
        return screen -> null;
    }
}
