package dannypx.foe.handler.io;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import dannypx.foe.FishOnMCExtras;
import dannypx.foe.handler.Handler;
import dannypx.foe.handler.logic.LoadingHandler;
import dannypx.foe.handler.logic.LoggerHandler;
import dannypx.foe.handler.logic.UpdateHandler;
import dannypx.foe.handler.store.*;
import dannypx.foe.placeholder.registry.PlaceholderRegistry;
import dannypx.foe.type.custom_value.TrackerValue;
import dannypx.foe.type.tuple.Pair;
import dannypx.foe.type.type_adapter.*;
import dannypx.foe.type.version.Version;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.world.item.ItemStack;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.UUID;
import java.util.regex.Pattern;

public class DataFileHandler extends Handler {
    private static DataFileHandler INSTANCE = new DataFileHandler();

    public static DataFileHandler instance() {
        if (INSTANCE == null) {
            INSTANCE = new DataFileHandler();
        }
        return INSTANCE;
    }

    //region Fields
    private final Path DATA_FOLDER = Path.of("data");
    private boolean isDataLoaded = false;

    public boolean isDataLoaded() {
        return isDataLoaded;
    }
    //endregion

    //region Methods
    public void tick() {
        ProfileDataHandler.instance().tick();
        StatsDataHandler.instance().tick();
        ConstantDataHandler.instance().tick();
        QuestDataHandler.instance().tick();
        CrewDataHandler.instance().tick();
        CustomHudDataHandler.instance().tick();
        CustomHudIconDataHandler.instance().tick();
        CustomButtonDataHandler.instance().tick();
        CustomNotificationDataHandler.instance().tick();
        CustomChatNotificationDataHandler.instance().tick();
        CustomChatTriggerDataHandler.instance().tick();
        CustomEventTriggerDataHandler.instance().tick();
        CustomTimerDataHandler.instance().tick();
        CustomTrackerDataHandler.instance().tick();
        CustomSnippetDataHandler.instance().tick();
    }

    /// The player whose files are in memory (null: none read yet).
    private java.util.UUID loadedFor = null;

    /// Joining reads your files in, once per player. Joining again as the same player (an instance switch, a crew
    /// island trip, the server sending you on) keeps what's in memory: the files are only written every half minute,
    /// so reading them again then threw away the catches (and everything else) of up to the last 30 seconds.
    public void init() {
        net.minecraft.client.Minecraft mc = net.minecraft.client.Minecraft.getInstance();
        java.util.UUID me = mc.player == null ? null : mc.player.getUUID();
        if (me != null && me.equals(loadedFor) && isDataLoaded) {
            LoggerHandler.info("Joined again: your FOE+ data stays as it is in memory (not read back from the files)");
            UpdateHandler.checkUpdate();
            return;
        }
        for (DataModels.DataModelType value : DataModels.DataModelType.values()) {
            try {
                this.loadDataToMemory(value);
            } catch (RuntimeException e) {
                // one broken file never stops the rest from loading (that left every panel empty and menus crashing)
                dannypx.foe.FishOnMCExtras.LOGGER.error("[FOE+] Couldn't read " + value.FILENAME + ".json", e);
                unreadable(value);
            }
        }
        loadedFor = me;
        UpdateHandler.checkUpdate();
    }

    private boolean loadDataToMemory(DataModels.DataModelType dataModelType) {
        DataModels.DataModel data = this.getData(dataModelType);
        try {
            Path configDir = getUserConfigDir(data.uuid);
            Files.createDirectories(configDir);
            Path filePath = configDir.resolve(dataModelType.FILENAME + ".json");
            if(!checkIfFileExist(filePath)) {
                Files.createFile(filePath);
                this.isDataLoaded = true;
                return this.writeNow(dataModelType);
            }
            String jsonFromFile = Files.readString(filePath);
            setData(dataModelType, jsonFromFile);
            this.isDataLoaded = true;

        } catch (IOException e) {
            LoggerHandler.error(e);
            LoadingHandler.instance().setError(true);
        }
        return false;
    }

    /// What's held now for this file, as the text saved to disk.
    public String json(DataModels.DataModelType dataModelType) {
        return dataModelToJson(this.getData(dataModelType));
    }

    /// Takes this text in as what's held for the file (read the same way as the file itself), and writes it.
    public void load(DataModels.DataModelType dataModelType, String json) {
        setData(dataModelType, json);
        writeNow(dataModelType);
    }

    /// The player's own data folder (config/fishonmcextras/data/<uuid>), or null before the player is known.
    public Path userDir(UUID uuid) {
        return uuid == null ? null : getUserConfigDir(uuid);
    }

    /// A copy of what's held now, as "<file>.<tag>.json" next to the file; never overwrites an earlier copy.
    public void saveCopy(DataModels.DataModelType dataModelType, String tag) {
        DataModels.DataModel data = this.getData(dataModelType);
        try {
            Path configDir = getUserConfigDir(data.uuid);
            Files.createDirectories(configDir);
            Path filePath = configDir.resolve(dataModelType.FILENAME + "." + tag + ".json");
            if (checkIfFileExist(filePath)) return;
            dannypx.foe.helper.WholeFile.write(filePath, dataModelToJson(data));
        } catch (IOException e) {
            LoggerHandler.error(e);
        }
    }

    /// Files with changes not yet written. A change no longer writes its whole file straight away (the stats file was
    /// turned into text and written after every catch, on the game's own thread): changes are gathered and written
    /// together every half minute, in the background, and always when you leave a server or close the game.
    private final java.util.EnumSet<DataModels.DataModelType> pending = java.util.EnumSet.noneOf(DataModels.DataModelType.class);
    private long lastFlushAt = System.currentTimeMillis();
    static final long FLUSH_EVERY_MS = 30_000L;
    private final java.util.concurrent.ExecutorService writer = java.util.concurrent.Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "FOE+ data writer");
        t.setDaemon(true);
        return t;
    });

    public boolean saveToFile(DataModels.DataModelType dataModelType) {
        synchronized (pending) { pending.add(dataModelType); }
        return true;
    }

    /// Writes waiting changes when it's been a while (called every tick).
    public void flushIfDue() {
        if (System.currentTimeMillis() - lastFlushAt < FLUSH_EVERY_MS) return;
        flush(false);
    }

    /// Writes every waiting change: in the background, or (leaving, closing the game) right now.
    public void flush(boolean now) {
        lastFlushAt = System.currentTimeMillis();
        java.util.List<DataModels.DataModelType> types;
        synchronized (pending) {
            if (pending.isEmpty()) return;
            types = new java.util.ArrayList<>(pending);
            pending.clear();
        }
        for (DataModels.DataModelType type : types) {
            // turned into text here, on the game's thread, so it's a consistent picture; written elsewhere
            DataModels.DataModel data = this.getData(type);
            String json;
            Path filePath;
            try {
                Path configDir = getUserConfigDir(data.uuid);
                filePath = configDir.resolve(type.FILENAME + ".json");
                json = dataModelToJson(data);
            } catch (RuntimeException e) {
                LoggerHandler.error(e);
                continue;
            }
            Runnable write = () -> {
                try {
                    Files.createDirectories(filePath.getParent());
                    dannypx.foe.helper.WholeFile.write(filePath, json);
                } catch (IOException e) {
                    LoggerHandler.error(e);
                }
            };
            if (now) inTurn(write); else writer.execute(write);
        }
    }

    /// Writes now, after whatever the background is still writing: beside it, an older picture could land last and win.
    private void inTurn(Runnable write) {
        try {
            writer.submit(write).get(10, java.util.concurrent.TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            write.run();
        } catch (Exception e) {
            write.run();
        }
    }

    private boolean writeNow(DataModels.DataModelType dataModelType) {
        DataModels.DataModel data = this.getData(dataModelType);
        try {
            Path configDir = getUserConfigDir(data.uuid);
            Files.createDirectories(configDir);
            Path filePath = configDir.resolve(dataModelType.FILENAME + ".json");
            String resultJson = dataModelToJson(data);
            IOException[] failed = new IOException[1];
            inTurn(() -> {
                try {
                    dannypx.foe.helper.WholeFile.write(filePath, resultJson);
                } catch (IOException e) {
                    failed[0] = e;
                }
            });
            if (failed[0] != null) throw failed[0];

            LoggerHandler._debug("Updating file: " + dataModelType.FILENAME + ".json");
        } catch (IOException e) {
            LoggerHandler.error(e);
            LoadingHandler.instance().setError(true);
        }
        return true;
    }

    public boolean saveSchemaToFile() {
        try {
            Path exportDir = getExportDevConfigDir();
            Files.createDirectories(exportDir);
            Path listPath = exportDir.resolve("placeholder-list-" + Version.of(FishOnMCExtras.VERSION).get() +  ".json");
            Path schemaPath = exportDir.resolve("placeholder-schema-" + Version.of(FishOnMCExtras.VERSION).get() +  ".json");
            Files.writeString(listPath, PlaceholderRegistry.toJsonPathListString());
            Files.writeString(schemaPath, PlaceholderRegistry.toJsonSchemaString());

            LoggerHandler._debug("Exported placeholder schema and list");
        } catch (IOException e) {
            LoggerHandler.error(e);
            LoadingHandler.instance().setError(true);
        }
        return true;
    }

    public boolean saveChangelogToFile(String json) {
        try {
            Path exportDir = getExportDevConfigDir();
            Files.createDirectories(exportDir);
            Path changelogPath = exportDir.resolve("changelog.json");
            Files.writeString(changelogPath, json);
        } catch (IOException e) {
            LoggerHandler.error(e);
        }
        return false;
    }

    public String getChangelogFile() {
        try {
            Path exportDir = getExportDevConfigDir();
            Files.createDirectories(exportDir);
            Path changelogPath = exportDir.resolve("changelog.json");
            if(!checkIfFileExist(changelogPath)) {
                return null;
            }
            return Files.readString(changelogPath);

        } catch (IOException e) {
            LoggerHandler.error(e);
        }
        return null;
    }

    private Path getUserConfigDir(UUID uuid) {
        return getConfigDir()
                .resolve(DATA_FOLDER)
                .resolve(uuid.toString());
    }

    private Path getExportDevConfigDir() {
        return getConfigDir()
                .resolve("export");
    }

    private Path getConfigDir() {
        return FabricLoader
                .getInstance()
                .getConfigDir()
                .resolve(FishOnMCExtras.MOD_ID);
    }

    private boolean checkIfFileExist(Path filePath) {
        return Files.exists(filePath);
    }

    private Gson writeGson = null;

    private String dataModelToJson(DataModels.DataModel dataModel) {
        if (writeGson == null) writeGson = new GsonBuilder()
                .setPrettyPrinting()
                .serializeNulls()
                .registerTypeAdapter(ItemStack.class, new ItemStackAdapter())
                .registerTypeAdapter(Component.class, new ComponentAdapter())
                .registerTypeAdapter(Pattern.class, new PatternAdapter())
                .registerTypeAdapter(CustomTimerDataHandler.CustomTimer.class, new CustomTimerAdapter())
                .registerTypeAdapter(TrackerValue.class, new TrackerValueAdapter())
                .create();
        return writeGson.toJson(dataModel);
    }

    private DataModels.DataModel getData(DataModels.DataModelType dataModelType) {
        return switch (dataModelType) {
            case PROFILE_DATA -> ProfileDataHandler.instance().getProfileData();
            case STATS_DATA -> StatsDataHandler.instance().getStatsData();
            case CONSTANT_DATA -> ConstantDataHandler.instance().getConstantData();
            case QUEST_DATA -> QuestDataHandler.instance().getQuestData();
            case CREW_DATA -> CrewDataHandler.instance().getCrewData();
            case CUSTOM_HUD_DATA -> CustomHudDataHandler.instance().getCustomHudData();
            case CUSTOM_HUD_ICON_DATA -> CustomHudIconDataHandler.instance().getCustomHudIconData();
            case CUSTOM_BUTTON_DATA -> CustomButtonDataHandler.instance().getCustomButtonData();
            case CUSTOM_NOTIFICATION_DATA -> CustomNotificationDataHandler.instance().getCustomNotificationData();
            case CUSTOM_CHAT_TRIGGER_DATA -> CustomChatTriggerDataHandler.instance().getCustomChatTriggerData();
            case CUSTOM_TIMER_DATA -> CustomTimerDataHandler.instance().getCustomTimerData();
            case CUSTOM_CHAT_NOTIFICATION_DATA -> CustomChatNotificationDataHandler.instance().getCustomChatNotificationData();
            case CUSTOM_EVENT_TRIGGER_DATA -> CustomEventTriggerDataHandler.instance().getCustomEventTriggerData();
            case CUSTOM_TRACKER_DATA -> CustomTrackerDataHandler.instance().getCustomTrackerData();
            case CUSTOM_SNIPPET_DATA -> CustomSnippetDataHandler.instance().getCustomSnippetData();
        };
    }

    /// A file with nothing usable in it (empty, or just "null", e.g. after a crash mid-write): what's in memory stays (a
    /// fresh start for it), and the file is kept aside as "<file>.unreadable.json".
    private void unreadable(DataModels.DataModelType dataModelType) {
        LoggerHandler.error("FOE+ data file " + dataModelType.FILENAME + ".json had nothing in it: starting it fresh");
        try {
            DataModels.DataModel data = this.getData(dataModelType);
            Path f = getUserConfigDir(data.uuid).resolve(dataModelType.FILENAME + ".json");
            if (Files.exists(f)) Files.copy(f, f.resolveSibling(dataModelType.FILENAME + ".unreadable.json"), java.nio.file.StandardCopyOption.REPLACE_EXISTING);
        } catch (Exception ignored) {
            // the copy is only a courtesy
        }
    }

    private void setData(DataModels.DataModelType dataModelType, String json) {
        Gson gson = new GsonBuilder()
                .registerTypeAdapter(ItemStack.class, new ItemStackAdapter())
                .registerTypeAdapter(Component.class, new ComponentAdapter())
                .registerTypeAdapter(Pattern.class, new PatternAdapter())
                .registerTypeAdapter(CustomTimerDataHandler.CustomTimer.class, new CustomTimerAdapter())
                .registerTypeAdapter(TrackerValue.class, new TrackerValueAdapter())
                .create();

        LoggerHandler._debug("Setting data from: " + dataModelType.FILENAME + ".json");

        switch (dataModelType) {
            case PROFILE_DATA -> {
                ProfileDataHandler.ProfileDataModel d = gson.fromJson(json, ProfileDataHandler.ProfileDataModel.class);
                if (d != null) ProfileDataHandler.instance().setProfileData(d); else unreadable(dataModelType);
            }
            case STATS_DATA -> {
                StatsDataHandler.StatsDataModel d = gson.fromJson(json, StatsDataHandler.StatsDataModel.class);
                if (d != null) StatsDataHandler.instance().setStatsData(d); else unreadable(dataModelType);
            }
            case CONSTANT_DATA -> {
                ConstantDataHandler.ConstantDataModel d = gson.fromJson(json, ConstantDataHandler.ConstantDataModel.class);
                if (d != null) ConstantDataHandler.instance().setConstantData(d); else unreadable(dataModelType);
            }
            case QUEST_DATA -> {
                QuestDataHandler.QuestDataModel d = gson.fromJson(json, QuestDataHandler.QuestDataModel.class);
                if (d != null) QuestDataHandler.instance().setQuestData(d); else unreadable(dataModelType);
            }
            case CREW_DATA -> {
                CrewDataHandler.CrewDataModel d = gson.fromJson(json, CrewDataHandler.CrewDataModel.class);
                if (d != null) CrewDataHandler.instance().setCrewData(d); else unreadable(dataModelType);
            }
            case CUSTOM_HUD_DATA -> {
                CustomHudDataHandler.CustomHudDataModel d = gson.fromJson(json, CustomHudDataHandler.CustomHudDataModel.class);
                if (d != null) CustomHudDataHandler.instance().setCustomHudData(d); else unreadable(dataModelType);
            }
            case CUSTOM_HUD_ICON_DATA -> {
                CustomHudIconDataHandler.CustomHudIconDataModel d = gson.fromJson(json, CustomHudIconDataHandler.CustomHudIconDataModel.class);
                if (d != null) CustomHudIconDataHandler.instance().setCustomHudIconData(d); else unreadable(dataModelType);
            }
            case CUSTOM_BUTTON_DATA -> {
                CustomButtonDataHandler.CustomButtonDataModel d = gson.fromJson(json, CustomButtonDataHandler.CustomButtonDataModel.class);
                if (d != null) CustomButtonDataHandler.instance().setCustomButtonData(d); else unreadable(dataModelType);
            }
            case CUSTOM_NOTIFICATION_DATA -> {
                CustomNotificationDataHandler.CustomNotificationDataModel d = gson.fromJson(json, CustomNotificationDataHandler.CustomNotificationDataModel.class);
                if (d != null) CustomNotificationDataHandler.instance().setCustomNotificationData(d); else unreadable(dataModelType);
            }
            case CUSTOM_CHAT_TRIGGER_DATA -> {
                CustomChatTriggerDataHandler.CustomChatTriggerDataModel d = gson.fromJson(json, CustomChatTriggerDataHandler.CustomChatTriggerDataModel.class);
                if (d != null) CustomChatTriggerDataHandler.instance().setCustomChatTriggerData(d); else unreadable(dataModelType);
            }
            case CUSTOM_TIMER_DATA -> {
                CustomTimerDataHandler.CustomTimerDataModel d = gson.fromJson(json, CustomTimerDataHandler.CustomTimerDataModel.class);
                if (d != null) CustomTimerDataHandler.instance().setCustomTimerData(d); else unreadable(dataModelType);
            }
            case CUSTOM_CHAT_NOTIFICATION_DATA -> {
                CustomChatNotificationDataHandler.CustomChatNotificationDataModel d = gson.fromJson(json, CustomChatNotificationDataHandler.CustomChatNotificationDataModel.class);
                if (d != null) CustomChatNotificationDataHandler.instance().setCustomChatNotificationData(d); else unreadable(dataModelType);
            }
            case CUSTOM_EVENT_TRIGGER_DATA -> {
                CustomEventTriggerDataHandler.CustomEventTriggerDataModel d = gson.fromJson(json, CustomEventTriggerDataHandler.CustomEventTriggerDataModel.class);
                if (d != null) CustomEventTriggerDataHandler.instance().setCustomEventTriggerData(d); else unreadable(dataModelType);
            }
            case CUSTOM_TRACKER_DATA -> {
                CustomTrackerDataHandler.CustomTrackerDataModel d = gson.fromJson(json, CustomTrackerDataHandler.CustomTrackerDataModel.class);
                if (d != null) CustomTrackerDataHandler.instance().setCustomTrackerData(d); else unreadable(dataModelType);
            }
            case CUSTOM_SNIPPET_DATA -> {
                CustomSnippetDataHandler.CustomSnippetDataModel d = gson.fromJson(json, CustomSnippetDataHandler.CustomSnippetDataModel.class);
                if (d != null) CustomSnippetDataHandler.instance().setCustomSnippetData(d); else unreadable(dataModelType);
            }
        }
    }
    //endregion

    //region Dev
    /// Field, Pair<Value, Tooltip>
    protected Map<String, Pair<MutableComponent, MutableComponent>> _getFields() {
        return Map.of(
                "isDataLoaded", Pair.of(Component.literal(Boolean.toString(isDataLoaded())), Component.empty())
        );
    }
    //endregion
}
