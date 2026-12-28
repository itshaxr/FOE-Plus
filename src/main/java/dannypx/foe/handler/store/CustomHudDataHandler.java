package dannypx.foe.handler.store;

import dannypx.foe.handler.Handler;
import dannypx.foe.handler.io.DataFileHandler;
import dannypx.foe.handler.io.DataModels;
import dannypx.foe.handler.logic.UpdateHandler;
import dannypx.foe.helper.TextHelper;
import dannypx.foe.type.Alignment;
import dannypx.foe.type.tuple.Pair;
import dannypx.foe.type.tuple.Triplet;
import java.util.*;

import dannypx.foe.type.version.Version;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;

public class CustomHudDataHandler extends Handler {
    private static CustomHudDataHandler INSTANCE = new CustomHudDataHandler();

    public static CustomHudDataHandler instance() {
        if (INSTANCE == null) {
            INSTANCE = new CustomHudDataHandler();
        }
        return INSTANCE;
    }

    //region Fields
    private CustomHudDataModel customHudData = new CustomHudDataModel();

    private boolean needsUpdate = false;
    public boolean needsRenderUpdate = false;

    public CustomHudDataModel getCustomHudData() {
        return customHudData;
    }

    public void setCustomHudData(CustomHudDataModel customHudData) {
        this.customHudData = customHudData;
        this.needsRenderUpdate = true;
        this.updateCustomHudData();
    }

    private void updateCustomHudData() {
        if(needsUpdate) {
            needsRenderUpdate = true;
            DataFileHandler.instance().saveToFile(DataModels.DataModelType.CUSTOM_HUD_DATA);
        }
        this.needsUpdate = false;
    }
    //endregion

    //region Methods
    public void tick() {
        if(customHudData.uuid == null && minecraft.player != null) {
            customHudData.uuid = minecraft.player.getUUID();
        } else if(customHudData.uuid != null && this.needsUpdate) {
            this.updateCustomHudData();
        } else if(customHudData.uuid != null && !CustomHudDataModel.CUSTOM_HUD_DATA_MODEL_VERSION.equals(customHudData.version)) {
            // Older data (FOE-R's, or FOE+ from before 0.6): every HUD in it is left behind, once, for everyone,
            // so no FOE-R HUD (its examples or ones carried over) shows up. A copy of what was there is kept next
            // to the data file (custom_hud.removed.json). Only HUDs made from now on are kept.
            if (!customHudData.customHudRawDataList.isEmpty()) {
                dannypx.foe.handler.logic.LoggerHandler.info("Custom HUDs: removing " + customHudData.customHudRawDataList.size() + " HUD(s) left from FOE-R / older FOE+ (copy kept)");
                dannypx.foe.handler.io.DataFileHandler.instance().saveCopy(dannypx.foe.handler.io.DataModels.DataModelType.CUSTOM_HUD_DATA, "removed");
            }
            customHudData.customHudRawDataList = new HashMap<>();
            customHudData.version = CustomHudDataModel.CUSTOM_HUD_DATA_MODEL_VERSION;
            needsUpdate = true;
            needsRenderUpdate = true;
        }
    }

    public void init() {
        if(minecraft.player != null) {
            this.setUUID(minecraft.player.getUUID());
            needsRenderUpdate = true;
        }
    }

    private void setUUID(UUID uuid) {
        this.customHudData.uuid = uuid;
    }

    public void createNewCustomHud(String id) {
        customHudData.customHudRawDataList.put(id, new CustomHud());
        needsUpdate = true;
    }

    public void createNewCustomHud(String id, CustomHud customHud) {
        customHudData.customHudRawDataList.put(id, customHud);
        needsUpdate = true;
    }

    public CustomHud deleteCustomHud(String id) {
        needsUpdate = true;
        return customHudData.customHudRawDataList.remove(id);
    }

    public void updateHud(String currentSelectedHud, String newName, float scale, boolean showBackground, boolean showBars, boolean showElement, List<Triplet<String, Boolean, Boolean>> list) {
        CustomHud newHud = customHudData.customHudRawDataList.get(currentSelectedHud);

        if(!Objects.equals(currentSelectedHud, newName)) {
            newHud = deleteCustomHud(currentSelectedHud);
            currentSelectedHud = newName;
        }

        newHud.stringLines = list;
        newHud.scale = scale;
        newHud.showBackground = showBackground;
        newHud.showBars = showBars;
        newHud.showElement = showElement;

        customHudData.customHudRawDataList.put(currentSelectedHud, newHud);
        needsUpdate = true;
    }

    /// Where it was dropped (0-1 of the screen), and the corner or side it stays put by.
    public void move(String id, float x, float y, Alignment by) {
        CustomHud hud = customHudData.customHudRawDataList.get(id);
        if (hud == null) return;
        hud.place(x, y, by);
        needsUpdate = true;
    }

    public void size(String id, float scale) {
        CustomHud hud = customHudData.customHudRawDataList.get(id);
        if (hud == null) return;
        hud.scale = scale;
        needsUpdate = true;
    }

    public void show(String id, boolean shown) {
        CustomHud hud = customHudData.customHudRawDataList.get(id);
        if (hud == null) return;
        hud.showElement = shown;
        needsUpdate = true;
    }

    /// Adds any missing example HUD (hidden). Never changes or removes your own HUDs.
    public void updateDefault() {
        CustomHudDataModel.defaultHuds().forEach((key, hud) -> {
            customHudData.customHudRawDataList.putIfAbsent(key, hud);
        });
    }

    /**
     * Older versions turned the example HUDs on for everyone. Once (data version 0.5), an example
     * HUD that is still exactly as shipped (never edited or moved) is switched off, so it stops
     * showing up uninvited. It stays in the Custom HUDs list to turn back on. HUDs you edited,
     * moved or made yourself are left exactly as they are.
     */
    void hideUntouchedDefaults() {
        CustomHudDataModel.defaultHuds().forEach((key, shipped) -> {
            CustomHud mine = customHudData.customHudRawDataList.get(key);
            if (mine != null && mine.showElement && isAsShipped(mine, shipped)) mine.showElement = false;
        });
    }

    static boolean isAsShipped(CustomHud mine, CustomHud shipped) {
        return mine.getStringLines().equals(shipped.getStringLines())
                && mine.getAlignment() == shipped.getAlignment()
                && mine.xPos == shipped.xPos
                && mine.yPos == shipped.yPos
                && mine.scale == shipped.scale
                && mine.showBackground == shipped.showBackground
                && mine.showBars == shipped.showBars;
    }

    public void fixDefault() {
        // Restores missing example HUDs (hidden) without overwriting yours.
        this.updateDefault();
        needsUpdate = true;
    }

    /// Nothing but the example HUDs (a fresh install).
    public boolean onlyExamples() {
        return CustomHudDataModel.defaultHuds().keySet().containsAll(customHudData.customHudRawDataList.keySet());
    }

    public void resetHuds() {
        customHudData.customHudRawDataList = new HashMap<>(CustomHudDataModel.defaultHuds());

        needsUpdate = true;
    }
    //endregion

    //region Model
    public static class CustomHudDataModel extends DataModels.DataModel {
        private static final String CUSTOM_HUD_DATA_MODEL_VERSION = "0.6";

        /// No HUDs come with FOE+: FOE-R's examples are gone for good. Custom HUDs are only ever the ones you make.
        static Map<String, CustomHud> defaultHuds() {
            return Map.of();
        }

        // ID of the HUD
        public Map<String, CustomHud> customHudRawDataList = new HashMap<>(defaultHuds());

        public CustomHudDataModel() {
            super(CUSTOM_HUD_DATA_MODEL_VERSION, null);
        }
    }
    //endregion

    //region Hud Object
    public static class CustomHud {
        // String, isCentre, isSmall
        private List<Triplet<String, Boolean, Boolean>> stringLines;
        private Alignment alignment;
        private int xPos;
        private int yPos;
        /// Just where it is (0-1 of the screen), beside the whole percents above; null for one from before these.
        private Float xExact;
        private Float yExact;
        private float scale;
        private boolean showBackground;
        private boolean showBars;
        private boolean showElement;

        public List<Triplet<String, Boolean, Boolean>> getStringLines() {
            return stringLines != null ? stringLines : new ArrayList<>();
        }

        public Alignment getAlignment() {
            return alignment != null ? alignment : Alignment.TOP_LEFT;
        }

        public int getxPos() {
            return xPos;
        }

        public int getyPos() {
            return yPos;
        }

        /// Where it is across and down (0-1 of the screen), to the pixel.
        public float xAt() { return exact(xExact, xPos); }
        public float yAt() { return exact(yExact, yPos); }

        /// (a percent that no longer goes with it was changed by something that only knows percents)
        private static float exact(Float at, int percent) {
            return at != null && Float.isFinite(at) && Math.round(at * 100f) == percent ? at : percent / 100f;
        }

        void place(float x, float y, Alignment by) {
            xPos = Math.round(x * 100f);
            yPos = Math.round(y * 100f);
            xExact = x;
            yExact = y;
            alignment = by;
        }

        public float getScale() {
            return scale;
        }

        public boolean isShowBackground() {
            return showBackground;
        }

        public boolean isShowBars() {
            return showBars;
        }

        public boolean isShowElement() {
            return showElement;
        }

        public CustomHud(
                List<Triplet<String, Boolean, Boolean>> stringLines,
                Alignment alignment,
                int xPos,
                int yPos,
                float scale,
                boolean showBackground,
                boolean showBars,
                boolean showElement
        ) {
            this.stringLines = stringLines;
            this.alignment = alignment;
            this.xPos = xPos;
            this.yPos = yPos;
            this.scale = scale;
            this.showBackground = showBackground;
            this.showBars = showBars;
            this.showElement = showElement;
        }

        public CustomHud() {
            this.stringLines = new ArrayList<>(List.of(
                    Triplet.of("Example text", false, false)
            ));
            this.alignment = Alignment.TOP_LEFT;
            this.xPos = 30;
            this.yPos = 30;
            this.scale = 1.0f;
            this.showBackground = true;
            this.showBars = true;
            this.showElement = true;
        }
    }
    //endregion

    //region Dev
    /// Field, Pair<Value, Tooltip>
    protected Map<String, Pair<MutableComponent, MutableComponent>> _getFields() {
        return Map.of(
                "customHudData", Pair.of(Component.literal("[customHudData]"), TextHelper.literal(getCustomHudData()))
        );
    }
    //endregion
}
