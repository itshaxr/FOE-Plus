package dannypx.foe.handler.fetch;

import dannypx.foe.handler.Handler;
import dannypx.foe.handler.logic.*;
import dannypx.foe.handler.store.ConstantDataHandler;
import dannypx.foe.handler.store.CustomChatTriggerDataHandler;
import dannypx.foe.handler.store.CustomTrackerDataHandler;
import dannypx.foe.handler.store.ProfileDataHandler;
import dannypx.foe.helper.TextHelper;
import dannypx.foe.type.placeholder.PlaceholderValue;
import dannypx.foe.type.placeholder.ComponentValue;
import dannypx.foe.type.tuple.Pair;

import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;
import java.util.regex.Pattern;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;

public class ChatHandler extends Handler {
    private static ChatHandler INSTANCE = new ChatHandler();

    public static ChatHandler instance() {
        if (INSTANCE == null) {
            INSTANCE = new ChatHandler();
        }
        return INSTANCE;
    }

    //region Fields
    private Map<String, Component> storedChatTriggerComponent = new HashMap<>();

    public Map<String, Component> getStoredChatTriggerComponent() {
        return Collections.unmodifiableMap(storedChatTriggerComponent);
    }

    final List<String> blacklistedMessageFilters = List.of(
            "REACTIONS »"
    );
    //endregion

    //region Methods
    public void init() {
        if(storedChatTriggerComponent.isEmpty()) {
            this.initChatTrigger();
        }
    }

    public void initChatTrigger() {
        storedChatTriggerComponent.clear();
        CustomChatTriggerDataHandler.instance().getCustomChatTriggerData().chatTriggerList.forEach((name, trigger) -> {
            storedChatTriggerComponent.put(name, Component.empty());
        });
    }

    public void onReceiveMessage(Component component) {
        // your own sound triggers (O → Customize → Sounds), on every line
        dannypx.foe.handler.store.NotifySounds.onChat(component);
        // Auto Tip needs REACTIONS lines, which the blacklist below skips.
        dannypx.foe.handler.logic.AutotipHandler.instance().onReceiveMessage(component);
        if(this.inBlackList(component)) return;
        // a player's line: their name's level style is read, nothing else (it's never your pet, quest or event)
        if (dannypx.foe.FishOnMCExtrasClient.said(component)) {
            var player = net.minecraft.client.Minecraft.getInstance().player;
            if (player != null) dannypx.foe.handler.logic.LevelStyleHandler.instance().onChat(component, player.getGameProfile().name());
            this.checkChatTrigger(component);
            return;
        }
        
        this.checkPet(component);
        this.checkQuest(component);
        // FOE-style info panels
        dannypx.foe.handler.logic.ContestTrackerHandler.instance().onReceiveMessage(component);
        dannypx.foe.handler.logic.DailyQuestHandler.instance().onReceiveMessage(component);
        {
            var player = net.minecraft.client.Minecraft.getInstance().player;
            if (player != null) dannypx.foe.handler.logic.LevelStyleHandler.instance().onChat(component, player.getGameProfile().name());
        }
        dannypx.foe.handler.logic.AlertHandler.instance().onReceiveMessage(component);
        dannypx.foe.helper.Safe.run("season event chat", () -> dannypx.foe.handler.logic.SeasonEventHandler.instance().onGameMessage(component));
        if (component.getString().startsWith("QUEST Complete")) {
            dannypx.foe.handler.store.StatsDataHandler.instance().addQuestCompleted();
            // claimed: that quest number can sound again when it's done next time
            int claimed = questNumber(component.getString(), CLAIMED);
            if (claimed >= 0) soundedQuests.remove(questKey(claimed));
        }
        // the moment a quest is done ("QUESTS » Quest #4 has been completed! Type /quests to claim it."), not when
        // it's claimed later; once a quest, however often the server says it again before you claim it
        if (questDone(component.getString())) {
            int n = questNumber(component.getString(), DONE);
            if (n < 0 || soundedQuests.add(questKey(n))) dannypx.foe.handler.store.NotifySounds.play("quest_complete");
        }
        this.checkChatTrigger(component);
    }

    /// The quests whose "has been completed" sound has played and that aren't claimed yet ("CAPE_COD#4").
    private static final java.util.Set<String> soundedQuests = new java.util.HashSet<>();
    static final java.util.regex.Pattern DONE = java.util.regex.Pattern.compile("(?i)\\bQuest #(\\d+) has been completed");
    static final java.util.regex.Pattern CLAIMED = java.util.regex.Pattern.compile("\\[#(\\d+)\\]");

    /// Package-private for tests: the quest's number in a line, or -1.
    static int questNumber(String text, java.util.regex.Pattern p) {
        java.util.regex.Matcher m = p.matcher(text == null ? "" : text);
        if (!m.find()) return -1;
        try { return Integer.parseInt(m.group(1)); } catch (NumberFormatException e) { return -1; }
    }

    /// A quest by its place and number: each place has its own quests #1, #2...
    private static String questKey(int n) {
        var place = dannypx.foe.handler.logic.PetLocationHandler.currentLocation();
        return (place == null ? "?" : place.name()) + "#" + n;
    }

    /// Package-private for tests: the server's line for a quest just finished (before it's claimed).
    static boolean questDone(String text) {
        String t = net.minecraft.ChatFormatting.stripFormatting(text == null ? "" : text);
        // a player's chat ("Name: ...") never counts; the tag before it may be the server's own picture, so it isn't needed
        return t != null && !t.contains(": ")
                && java.util.regex.Pattern.compile("\\bQuest #\\d+ has been completed\\b", java.util.regex.Pattern.CASE_INSENSITIVE).matcher(t).find();
    }

    private boolean inBlackList(Component component) {
        return blacklistedMessageFilters.stream().anyMatch(filter -> component.getString().startsWith(filter));
    }

    private void checkPet(Component component) {
        if(component.getString().startsWith("PETS » Equipped your")) {
            ProfileDataHandler.instance().updatePet(true);
            EventHandler.instance().onPetEquip();
            // Your pet changes Luck & Scale: read /menu again in a few seconds.
            dannypx.foe.handler.logic.SilentMenuHandler.instance().requestForPetChange();
        } else if (component.getString().startsWith("PETS » Pet unequipped!")) {
            ProfileDataHandler.instance().updatePet(false);
            EventHandler.instance().onPetUnequip();
            dannypx.foe.handler.logic.SilentMenuHandler.instance().requestForPetChange();
        } else if(component.getString().startsWith("CREWS » Crew Chat has been enabled")) {
            ProfileDataHandler.instance().updateCrewChat(true);
        } else if(component.getString().startsWith("CREWS » Crew Chat has been disabled")) {
            ProfileDataHandler.instance().updateCrewChat(false);
        } else if(component.getString().startsWith("TOURNAMENT You have ENABLED tournament contributions")) {
            ProfileDataHandler.instance().updateTournamentContribution(true);
        } else if(component.getString().startsWith("TOURNAMENT You have DISABLED tournament contributions")) {
            ProfileDataHandler.instance().updateTournamentContribution(false);
        }
    }

    private void checkQuest(Component component) {
        if(component.getString().startsWith("QUEST Complete")) {
            QuestHandler.instance().initScan();
        }
    }

    private void checkChatTrigger(Component component) {
        CustomChatTriggerDataHandler.instance().getCustomChatTriggerData().chatTriggerList.forEach((name, trigger) -> {
            if(!trigger.getRegex().isBlank()
                    && trigger.getPattern().matcher(component.getString()).matches()
            ) {
                storedChatTriggerComponent.put(name, component);
                if(trigger.getNotificationToTrigger() != null
                        && !trigger.getNotificationToTrigger().isBlank()
                        && trigger.isUseChatTrigger()
                ) {
                    CodeExecuterHandler.runLater(1, () -> {
                        String[] notificationIds = trigger.getNotificationToTrigger().split(",");
                        NotifierHandler.instance().notifyOnTrigger(notificationIds);
                    });
                }

                if(trigger.getChatNotificationToTrigger() != null
                        && !trigger.getChatNotificationToTrigger().isBlank()
                        && trigger.isUseChatTrigger()
                ) {
                    CodeExecuterHandler.runLater(1, () -> {
                        String [] chatNotificationIds = trigger.getChatNotificationToTrigger().split(",");
                        ChatNotifierHandler.instance().notifyChatOnTrigger(chatNotificationIds);
                    });
                }

                if(trigger.getTrackerToTrigger() != null
                        && !trigger.getTrackerToTrigger().isBlank()
                        && trigger.isUseChatTrigger()
                ) {
                    CodeExecuterHandler.runLater(1, () -> {
                        String[] trackerIds = trigger.getTrackerToTrigger().split(",");
                        CustomTrackerDataHandler.instance().updateTracker(trackerIds);
                    });
                }
            }
        });
    }

    public String onModifyChatMessage(String text) {
        if(ConnectionHandler.instance().isOnServer()) {
            AtomicReference<String> modified = new AtomicReference<>(text);
            ConstantDataHandler.instance().getConstantData().fishData.forEach((category, fieldMap) -> {
                fieldMap.forEach((stringField, textField) -> {
                    String glyph = textField == null ? "" : textField.getString().trim();
                    // a variant with no glyph yet (Candy Cane, before the server's pack had one) has empty text: replacing ""
                    // put its name between every letter you typed ("CandycanehCandycanei")
                    if (glyph.isEmpty()) return;
                    if(modified.get().contains(glyph)) {
                        modified.set(modified.get().replace(glyph, TextHelper.capitalize(stringField)));
                    }
                });
            });

            modified.set(modified.get().replace("FoER » ", "").replace("[FOE+] ", ""));

            return modified.get();
        }
        return text;
    }

    public void cleanChatTriggerStore(String[] chatTriggers) {
        for (String chatTrigger : chatTriggers) {
            if(storedChatTriggerComponent.containsKey(chatTrigger.trim())) {
                CodeExecuterHandler.runLater(2, () -> {
                    storedChatTriggerComponent.put(chatTrigger.trim(), Component.empty());
                });
            }
        }
    }
    //endregion

    //region Dev
    /// Field, Pair<Value, Tooltip>
    protected Map<String, Pair<MutableComponent, MutableComponent>> _getFields() {
        return Map.of(
        );
    }
    //endregion
}
