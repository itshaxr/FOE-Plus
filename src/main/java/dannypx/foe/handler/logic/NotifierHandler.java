package dannypx.foe.handler.logic;

import dannypx.foe.handler.Handler;
import dannypx.foe.handler.store.*;
import dannypx.foe.helper.ItemStackHelper;
import dannypx.foe.helper.TextHelper;
import dannypx.foe.item.FishTagObject;
import dannypx.foe.item.TagObject;
import dannypx.foe.item.PetTagObject;
import dannypx.foe.placeholder.evaluator.PlaceholderResult;
import dannypx.foe.type.tuple.Pair;
import dannypx.foe.config.Configs;
import java.util.*;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.world.item.ItemStack;

public class NotifierHandler extends Handler {
    private static NotifierHandler INSTANCE = new NotifierHandler();

    public static NotifierHandler instance() {
        if (INSTANCE == null) {
            INSTANCE = new NotifierHandler();
        }
        return INSTANCE;
    }

    //region Fields
    private final List<Notification> notifications = new ArrayList<>();
    private final List<UUID> removeQueue = new ArrayList<>();
    private final Map<String, UUID> persistentNotifications = new HashMap<>();
    { dannypx.foe.handler.logic.MemoryGuard.register("popups", () -> notifications.size(), () -> {}); }

    public static final String IMPORT_STATS_KEY = "importStatsKey";
    public static final String IMPORT_CREW_KEY = "importCrewKey";
    public static final String EMPTY_SLOTS_KEY = "emptySlotsKey";

    private final int WIDTH = 200;
    private final int BOX_PADDING = 7;
    private final int CONTENT_WIDTH = WIDTH - BOX_PADDING * 2 - 2;
    private final int ICON_CONTENT_WIDTH = CONTENT_WIDTH - 18;

    public List<Notification> getNotifications() {
        return notifications;
    }
    //endregion

    //region Methods
    public void init() {
        if(needsStats()) {
            this.notifyImportStats();
        }
        importAskIn = 200;
    }

    /// Ticks until someone new is asked about their stats in chat (they may still come over from another install just
    /// after you join), and whether they were: once each time the game is started, not at every instance.
    private int importAskIn = 0;
    private static boolean importAsked = false;

    /// Catches float up and the boxes are off: what a box would have said to someone new goes in chat.
    private static boolean noBox() {
        return !dannypx.foe.handler.store.HudStylePopups.fishBoxes() && !Configs.hudConfig.showNotifierElement.get();
    }

    /// [FOE+] New here? [Import your stats] [No thanks]
    private static void askImportStats() {
        if (importAsked || !noBox() || !needsStats()) return;
        importAsked = true;
        dannypx.foe.helper.FoeChat.send(dannypx.foe.helper.FoeChat.prefix()
                .append(dannypx.foe.helper.FoeChat.text("New here? "))
                .append(chatButton("[Import your stats]", ChatFormatting.GREEN, "foe stats import", "Opens /stats and brings your counts into FOE+"))
                .append(Component.literal(" "))
                .append(chatButton("[No thanks]", ChatFormatting.GRAY, "foe stats cancel", "Don't ask again. /foe stats import does it any time")));
    }

    private static Component chatButton(String text, ChatFormatting color, String command, String hover) {
        return Component.literal(text).withStyle(st -> st.withColor(color)
                .withClickEvent(new net.minecraft.network.chat.ClickEvent.RunCommand(command))
                .withHoverEvent(new net.minecraft.network.chat.HoverEvent.ShowText(Component.literal(hover))));
    }

    /// Fewer fish than this is still someone just starting with FOE+: their stats from before it are worth bringing in.
    private static final int JUST_STARTED = 100;

    /// Whether to ask for /foe stats import: not once you've run it (or cancelled it), nor when FOE+ has your stats
    /// some other way (it counted them itself, or brought them over from FOE or another install).
    private static boolean needsStats() {
        if (ProfileDataHandler.instance().getProfileData().hasImportedStats) return false;
        var stats = dannypx.foe.handler.store.StatsDataHandler.instance().getStatsData();
        return stats.fishTotal < JUST_STARTED && !stats.importedFoeStats
                && (stats.importedFoerFrom == null || stats.importedFoerFrom.isEmpty());
    }

    public void tick() {
        if (importAskIn > 0 && --importAskIn == 0) askImportStats();
        // (switched to floating while the inventory's box was up)
        if (persistentNotifications.containsKey(EMPTY_SLOTS_KEY) && !dannypx.foe.handler.store.HudStylePopups.fishBoxes()) removeNotification(EMPTY_SLOTS_KEY);
        // (they can come over from another install a few seconds after you join)
        if (persistentNotifications.containsKey(IMPORT_STATS_KEY) && !needsStats()) removeNotification(IMPORT_STATS_KEY);
        notifications.removeIf(notification -> removeQueue.contains(notification.uuid));
        removeQueue.clear();

        notifications.forEach(notification -> {
            if(System.currentTimeMillis() > notification.startTime + notification.notificationTime * 1000L) {
                this.removeNotification(notification.uuid);
            }
        });
    }

    /// When a fish or pet was last shown as a box.
    private long boxedAt = 0L;

    /// Whether the server's own words for a catch are hidden now: the box says it already (as the floating pop-up hides
    /// them in FOE+). Never the BITE! of your next cast.
    public boolean hidesServerTitle() {
        return System.currentTimeMillis() - boxedAt < 3000L && Configs.hudConfig.showNotifierElement.get()
                && !dannypx.foe.handler.fetch.TitleHandler.instance().getTitle().getString().toLowerCase(java.util.Locale.ROOT).contains("bite");
    }

    public UUID addNotification(Notification notification) {
        notifications.add(notification);
        return notification.uuid;
    }

    public void removeNotification(UUID uuid) {
        removeQueue.add(uuid);
    }

    public void removeNotification(String key) {
        if(persistentNotifications.containsKey(key)) {
            UUID uuid = persistentNotifications.remove(key);
            this.removeNotification(uuid);
        }
    }

    public void notifyFish(
            FishTagObject fish,
            Pair<String, Integer> rarityDrystreak,
            Pair<String, Integer> variantDrystreak,
            Pair<String, Integer> sizeDryStreak
    ) {
        if(!Configs.hudConfig.showFishCatchNotification.get()) {
            return;
        }

        // FOE-style floating catch text (ported from FOECollab)
        if(dannypx.foe.handler.store.HudStylePopups.fishFloats()) {
            if (Configs.hudConfig.showCatchPopup.get()) dannypx.foe.screens.element.hud.CatchPopupElement.show(fish);
            if (!dannypx.foe.handler.store.HudStylePopups.fishBoxes()) return;
        }

        Component tagComponent = !Objects.equals(fish.getVariant(), "normal")
                ? TextHelper.concat(fish.getVariantComponent(), Component.literal(" "), fish.getRarityComponent())
                : TextHelper.concat(fish.getRarityComponent());
        // the badges under the name hold the rarity and, on a variant, its badge (RARE TROPHY): each dry streak
        // line gets only its own badge (RARE 1, TROPHY 6,299)
        Component[] badges = splitVariantBadge(fish.getRarityComponent());
        Component rarityComponent = badges[0];
        Component variantComponent = badges[1].getString().isEmpty() ? fish.getVariantComponent() : badges[1];
        Component sizeComponent = fish.getFishSizeBadge();

        Component lengthComponent = TextHelper.concat(
                Component.literal(TextHelper.floatToString(fish.getLength(), 2)).withStyle(ChatFormatting.GRAY),
                Component.literal("in ").withStyle(ChatFormatting.GRAY)
        );

        Component weightComponent = TextHelper.concat(
                Component.literal(TextHelper.floatToString(fish.getWeight(), 2)).withStyle(ChatFormatting.GRAY),
                Component.literal("lb ").withStyle(ChatFormatting.GRAY)
        );

        List<Component> notificationComponentList = new ArrayList<>(Arrays.asList(
                tagComponent,
                fish.getName(),
                TextHelper.concat(fish.getFishSizeBadge(), Component.literal(" "), lengthComponent, weightComponent),
                Component.empty(),
                Component.literal(" - Drystreaks before catch").withStyle(ChatFormatting.GRAY),
                TextHelper.concat(rarityComponent, Component.literal(" "), TextHelper.literal(rarityDrystreak.value2())),
                TextHelper.concat(sizeComponent, Component.literal(" "), TextHelper.literal(sizeDryStreak.value2()))
        ));

        if(!Objects.equals(fish.getVariant(), "normal")) {
            notificationComponentList.add(TextHelper.concat(variantComponent, Component.literal(" "), TextHelper.literal(variantDrystreak.value2())));
        }

        int rows = !Configs.hudConfig.showFishDrystreakNotification.get() ? 3 : notificationComponentList.size();
        boxedAt = System.currentTimeMillis();

        this.addNotification(
                new NotifierHandler.Notification(fish.getItemStack(),
                        rows, 1,
                        Configs.hudConfig.fishDismissalTime.get(),
                        notificationComponentList
                )
        );
    }

    /// A pet from a contest, an event or your missions, as a box (it isn't in your dry streaks).
    private void boxPet(PetTagObject pet) {
        this.addNotification(new Notification(pet.getItemStack(), 2, 1, Configs.hudConfig.petDismissalTime.get(), new ArrayList<>(Arrays.asList(
                TextHelper.concat(pet.getRarityComponent(), Component.literal(" "), pet.getName()), pet.getRatingComponent()))));
    }

    /// What the notification box looks like, for Move HUDs and the settings.
    public static Notification sample() {
        boolean streak = Configs.hudConfig.showFishDrystreakNotification.get();
        List<Component> lines = new ArrayList<>(Arrays.asList(
                Component.literal("\uF034").withStyle(ChatFormatting.WHITE),
                Component.literal("Largemouth Bass").withStyle(ChatFormatting.GREEN),
                Component.literal("Adult ").withStyle(ChatFormatting.AQUA).append(Component.literal("14.2in 3.1lb").withStyle(ChatFormatting.GRAY)),
                Component.empty(),
                Component.literal(" - Drystreaks before catch").withStyle(ChatFormatting.GRAY),
                Component.empty().append(Component.literal("\uF034").withStyle(ChatFormatting.WHITE)).append(Component.literal(" 12").withStyle(ChatFormatting.WHITE)),
                Component.literal("Adult ").withStyle(ChatFormatting.AQUA).append(Component.literal("4").withStyle(ChatFormatting.WHITE))));
        return new Notification(new ItemStack(net.minecraft.world.item.Items.COD), streak ? lines.size() : 3, 1, lines);
    }

    public void notifyPet(PetTagObject pet, Pair<String, Integer> rarityDrystreak, Pair<String, Integer> ratingDrystreak) {
        if(!Configs.hudConfig.showPetCatchNotification.get()) {
            return;
        }

        // FOE-style floating text, like a fish
        if(dannypx.foe.handler.store.HudStylePopups.petFloats()) {
            if (Configs.hudConfig.showPetPopup.get()) dannypx.foe.screens.element.hud.CatchPopupElement.showPet(pet);
            if (!dannypx.foe.handler.store.HudStylePopups.petBoxes()) return;
        }

        Component petComponent = TextHelper.concat(pet.getRarityComponent(), Component.literal(" ") , pet.getName());

        List<Component> notificationComponentList =  new ArrayList<>(Arrays.asList(
                petComponent,
                pet.getRatingComponent(),
                Component.empty(),
                Component.literal(" - Drystreaks before catch").withStyle(ChatFormatting.GRAY),
                TextHelper.concat(pet.getRarityComponent(), Component.literal(" "), TextHelper.literal(rarityDrystreak.value2())),
                TextHelper.concat(pet.getRatingComponent(), Component.literal(" "), TextHelper.literal(ratingDrystreak.value2()))
        ));

        int rows = !Configs.hudConfig.showPetsDrystreakNotification.get() ? 2 : notificationComponentList.size();
        boxedAt = System.currentTimeMillis();

        this.addNotification(
                new Notification(pet.getItemStack(),
                        rows, 1,
                        Configs.hudConfig.petDismissalTime.get(),
                        notificationComponentList
                )
        );
    }

    /// A pet from a contest, an event or your daily missions: its own chat line ("CONTEST PET!" / "EVENT PET!" / "QUEST PET!"), no dry streak, as it
    /// isn't counted in your stats (only pets you fish up are).
    public void notifyRewardPet(PetTagObject pet, PetSourceHandler.Source source) {
        // each kind its own sound (O → Settings → Sounds)
        dannypx.foe.handler.store.NotifySounds.play(switch (source) {
            case CONTEST -> "reward_pet_contest";
            case EVENT -> "reward_pet_event";
            default -> "reward_pet_quest";
        });
        // its own dry streak: contest, event and quest pets each counted apart (and never with pets you fish up)
        // quest and event pets (both from quests): the quests done since the last one of that kind; contest pets: the
        // contests entered since the last one
        String kindName = source.name().toLowerCase(java.util.Locale.ROOT);
        boolean counted = source == PetSourceHandler.Source.QUEST || source == PetSourceHandler.Source.EVENT || source == PetSourceHandler.Source.CONTEST;
        // (a daily missions pet has none: they come as fast or as slow as you do your missions)
        int dry = counted ? dannypx.foe.handler.store.StatsDataHandler.instance().rewardPetCount(kindName)
                : source == PetSourceHandler.Source.DAILY ? -1
                : dannypx.foe.handler.store.StatsDataHandler.instance().rewardPet(kindName);
        // and the pet popup, as for a pet you fish up
        if (dannypx.foe.handler.store.HudStylePopups.petBoxes() && Configs.hudConfig.showPetCatchNotification.get()) boxPet(pet);
        if (dannypx.foe.handler.store.HudStylePopups.petFloats() && Configs.hudConfig.showPetPopup.get()) dannypx.foe.screens.element.hud.CatchPopupElement.showPet(pet);
        if (Configs.hudConfig.showPetCatchChat.get() && minecraft.player != null) {
            String badge = switch (source) {
                case CONTEST -> "CONTEST PET!";
                case QUEST -> "QUEST PET!";
                case DAILY -> "DAILY PET!";
                default -> "EVENT PET!";
            };
            int badgeColor = switch (source) {
                case CONTEST -> 0xFFAA00;
                case QUEST, DAILY -> 0x55FF55;
                default -> 0xFF55FF;
            };
            MutableComponent line = dannypx.foe.helper.FoeChat.badgeLine(badge, badgeColor)
                    .append(rarityBadge(pet))
                    .append(Component.literal(" "))
                    .append(dannypx.foe.helper.FoeChat.petName(pet.getName()))
                    .append(Component.literal(" (").withStyle(ChatFormatting.DARK_GRAY))
                    .append(Component.literal(String.format(java.util.Locale.ROOT, "%.1f%%", pet.getTotalPercent() * 100f)).withStyle(ChatFormatting.WHITE));
            Component rating = pet.getRatingComponent();
            if (!rating.getString().isBlank()) line.append(Component.literal(" ")).append(dannypx.foe.helper.FoeChat.ratingLetter(rating));
            line.append(Component.literal(")").withStyle(ChatFormatting.DARK_GRAY));
            appendMax(line, pet);
            // (an event pet's line has no streak: it doesn't fit an event)
            if (dry >= 0 && source != PetSourceHandler.Source.EVENT) line.append(!counted ? dannypx.foe.helper.FoeChat.dryStreak(dry)
                    : source == PetSourceHandler.Source.CONTEST ? dannypx.foe.helper.FoeChat.countStreak(dry, "contest drystreak", "contest drystreak")
                    : dannypx.foe.helper.FoeChat.countStreak(dry, "quest drystreak", "quest drystreak"));
            dannypx.foe.helper.FoeChat.send(line);
        }
    }

    private static final java.util.Map<String, Integer> VARIANT_COLORS = java.util.Map.of(
            "albino", 0xF2F2F2, "melanistic", 0x5A5A6E, "trophy", 0xFFC93C, "fabled", 0xFC3E35, "candycane", 0xE8202A);

    /// Chat line for every variant fish (albino, melanistic, trophy, fabled, candy cane): the fish, its
    /// variant and the dry streak (fish caught since your last of that variant, before this one: as the HUD shows).
    public void chatVariant(FishTagObject fish, int dryStreak) {
        String variant = fish.getVariant().toLowerCase(java.util.Locale.ROOT);
        if (!Configs.hudConfig.showVariantCatchChat.get() || minecraft.player == null || !VARIANT_COLORS.containsKey(variant)) return;
        // [FOE+] You caught <variant badge> <fish picture> Largemouth Bass · Dry streak 1,234
        dannypx.foe.helper.FoeChat.send(dannypx.foe.helper.FoeChat.prefix()
                .append(dannypx.foe.helper.FoeChat.text("You caught "))
                .append(variantBadge(variant, fish))
                .append(Component.literal(" "))
                .append(dannypx.foe.helper.FoeChat.itemIcon(fish.getItemStack()))
                .append(fish.getName())
                .append(dannypx.foe.helper.FoeChat.dryStreak(dryStreak)));
    }

    /// {the badges without a variant's, the variant's badge}: "RARE TROPHY" → {RARE, TROPHY}, each in its own style.
    static Component[] splitVariantBadge(Component badges) {
        MutableComponent rest = Component.empty(), variant = Component.empty();
        badges.visit((style, text) -> {
            StringBuilder a = new StringBuilder(), b = new StringBuilder();
            text.codePoints().forEach(cp -> (VARIANT_BADGES.containsValue(new String(Character.toChars(cp))) ? b : a).appendCodePoint(cp));
            if (!a.isEmpty()) rest.append(Component.literal(a.toString()).withStyle(style));
            if (!b.isEmpty()) variant.append(Component.literal(b.toString()).withStyle(style));
            return java.util.Optional.empty();
        }, net.minecraft.network.chat.Style.EMPTY);
        return new Component[]{rest, variant};
    }

    /// The server's badge box for a variant (the same glyphs it uses on items), so the line always
    /// shows the box, never the word. Falls back to the badge from the fish's own lore.
    private static final java.util.Map<String, String> VARIANT_BADGES = java.util.Map.of(
            "albino", "\uF041", "melanistic", "\uF042", "trophy", "\uF043", "fabled", "\uF044", "candycane", "\uF225");

    private static Component variantBadge(String variant, FishTagObject fish) {
        Component word = dannypx.foe.helper.FoeChat.variantWord(variant);
        if (word != null) return word;
        String glyph = VARIANT_BADGES.get(variant);
        if (glyph != null) return Component.literal(glyph).withStyle(ChatFormatting.WHITE);
        return fish.getVariantComponent();
    }

    /// [FOE+] You caught <GIGANTIC badge> <fish picture> Largemouth Bass · Dry streak 1,234
    public void chatGigantic(FishTagObject fish, int dryStreak) {
        if (!Configs.hudConfig.showGiganticCatchChat.get() || minecraft.player == null) return;
        dannypx.foe.helper.FoeChat.send(dannypx.foe.helper.FoeChat.prefix()
                .append(dannypx.foe.helper.FoeChat.text("You caught "))
                .append(dannypx.foe.helper.FoeChat.GIGANTIC_WORD) // copies as "GIGANTIC"
                .append(dannypx.foe.helper.FoeChat.itemIcon(fish.getItemStack()))
                .append(fish.getName())
                .append(dannypx.foe.helper.FoeChat.dryStreak(dryStreak)));
    }

    /// A pet rated Perfect (its rating word, or every stat at its max).
    static boolean isPerfect(PetTagObject pet) {
        try {
            String rating = pet.getRatingComponent().getString();
            StringBuilder plain = new StringBuilder();
            for (char c : rating.toCharArray()) plain.append(Character.toLowerCase(TextHelper.normalLetter(c)));
            return plain.toString().contains("perfect") || pet.getTotalPercent() >= 0.9995f;
        } catch (RuntimeException e) {
            return false;
        }
    }

    /// [FOE+] PET PULLED! <rarity badge> Eagle Pet (87.0% A) · Dry streak 164
    public void chatPet(PetTagObject pet, int petDryStreak, int rarityDryStreak) {
        // a perfect one gets its own sound (on by default), else the usual one
        dannypx.foe.handler.store.NotifySounds.play(isPerfect(pet) ? "perfect_pet" : "pet_pulled");
        if (!Configs.hudConfig.showPetCatchChat.get() || minecraft.player == null) return;
        MutableComponent line = dannypx.foe.helper.FoeChat.badgeLine("PET PULLED!", dannypx.foe.helper.FoeChat.PURPLE)
                .append(rarityBadge(pet))
                .append(Component.literal(" "))
                .append(dannypx.foe.helper.FoeChat.petName(pet.getName()))
                .append(Component.literal(" (").withStyle(ChatFormatting.DARK_GRAY))
                .append(Component.literal(String.format(java.util.Locale.ROOT, "%.1f%%", pet.getTotalPercent() * 100f)).withStyle(ChatFormatting.WHITE));
        Component rating = pet.getRatingComponent();
        if (!rating.getString().isBlank()) line.append(Component.literal(" ")).append(dannypx.foe.helper.FoeChat.ratingLetter(rating));
        line.append(Component.literal(")").withStyle(ChatFormatting.DARK_GRAY));
        appendMax(line, pet);
        line.append(dannypx.foe.helper.FoeChat.dryStreak(petDryStreak));
        dannypx.foe.helper.FoeChat.send(line);
    }

    /// " ♣ Max Luck" / " ⚓ Max Scale" / " ♣⚓ Perfect" after a pet's line when its rolls are as good as they get.
    private static void appendMax(MutableComponent line, PetTagObject pet) {
        Component max = dannypx.foe.screens.element.hud.PetPanelElement.maxTag(pet);
        if (max != null) line.append(Component.literal(" ")).append(max);
    }

    /// The server's rarity badge for the pet (the same glyphs as on items and in chat).
    public static Component rarityBadge(PetTagObject pet) {
        String glyph = switch (pet.getRarity().toLowerCase(java.util.Locale.ROOT)) {
            case "common" -> "\uF033";
            case "rare" -> "\uF034";
            case "epic" -> "\uF035";
            case "legendary" -> "\uF036";
            case "mythical", "mythic" -> "\uF037";
            case "special" -> "\uF092";
            default -> null;
        };
        return glyph != null ? Component.literal(glyph).withStyle(ChatFormatting.WHITE) : pet.getRarityComponent();
    }

    public void notifyItem(TagObject item, int count, Pair<String, Integer> itemDrystreak) {
        // (with catches floating up there are no boxes: not for shards and the like, which have their chat line, nor for
        // quests, contests, your crew and your inventory below)
        if(!Configs.hudConfig.showOtherItemCatchNotification.get() || !dannypx.foe.handler.store.HudStylePopups.fishBoxes()) {
            return;
        }

        Component itemComponent = TextHelper.concat(item.getName(), Component.literal(" "), TextHelper.literal(count), Component.literal("x").withStyle(ChatFormatting.GRAY));
        Component typeComponent = Component.literal(TextHelper.convertField(itemDrystreak.value1()));


        List<Component> notificationComponentList =  new ArrayList<>(Arrays.asList(
                itemComponent,
                Component.empty(),
                Component.literal(" - Drystreak before catch").withStyle(ChatFormatting.GRAY),
                TextHelper.concat(typeComponent, Component.literal(" ") , TextHelper.literal(itemDrystreak.value2()))
        ));

        int rows = !Configs.hudConfig.showOtherItemDrystreakNotification.get() ? 1 : notificationComponentList.size();

        this.addNotification(
                new Notification(item.getItemStack(),
                        rows, 1,
                        Configs.hudConfig.otherDismissalTime.get(),
                        notificationComponentList
                )
        );
    }

    public void notifyQuest(QuestDataHandler.Quest quest) {
        if(!Configs.hudConfig.showQuestCompletionNotification.get() || !dannypx.foe.handler.store.HudStylePopups.fishBoxes()) {
            return;
        }

        Component completionComponent = Component.literal("Completed quest").withStyle(ChatFormatting.GREEN);
        Component goalComponent = TextHelper.concat(
                ConstantDataHandler.instance().getConstantFishComponent(quest.goal),
                Component.literal(" "),
                TextHelper.literal(quest.current).withStyle(ChatFormatting.YELLOW),
                Component.literal("/").withStyle(ChatFormatting.GRAY),
                TextHelper.literal(quest.max).withStyle(ChatFormatting.WHITE)
        );

        this.addNotification(
                new Notification(
                        2, 1,
                        Configs.hudConfig.questDismissalTime.get(),
                        new ArrayList<>(Arrays.asList(completionComponent, goalComponent))
                )
        );
    }

    public void notifyImportStats() {
        UUID importStatsUUID = this.addNotification(
                new Notification(11, 1,
                        new ArrayList<>(Arrays.asList(
                                Component.literal("You have yet to import your stats").withStyle(ChatFormatting.GOLD),
                                Component.empty(),
                                TextHelper.concat(
                                        Component.literal("Do "),
                                        Component.literal("/foe stats import ").withStyle(ChatFormatting.GREEN),
                                        Component.literal("to import")
                                ),
                                Component.literal("your stats"),
                                Component.literal("This will open the stats screen").withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC),
                                Component.literal("and import your stats").withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC),
                                Component.empty(),
                                TextHelper.concat(
                                        Component.literal("Do "),
                                        Component.literal("/foe stats cancel ").withStyle(ChatFormatting.GREEN),
                                        Component.literal("to cancel")
                                ),
                                Component.literal("this notification"),
                                TextHelper.concat(
                                        Component.literal("You can still do ").withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC),
                                        Component.literal("/foe stats ").withStyle(ChatFormatting.GREEN, ChatFormatting.ITALIC)
                                ),
                                TextHelper.concat(
                                        Component.literal("import ").withStyle(ChatFormatting.GREEN, ChatFormatting.ITALIC),
                                        Component.literal("to import at a later time").withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC)
                                )
                        ))
                )
        );

        this.persistentNotifications.put(IMPORT_STATS_KEY, importStatsUUID);
    }

    public void notifyImportCrew() {
        UUID importCrewUUID = this.addNotification(
                new Notification(12, 1,
                        new ArrayList<>(Arrays.asList(
                                Component.literal("You have yet to import ").withStyle(ChatFormatting.GOLD),
                                Component.literal("your crew info").withStyle(ChatFormatting.GOLD),
                                Component.empty(),
                                TextHelper.concat(
                                        Component.literal("Do "),
                                        Component.literal("/foe crew import ").withStyle(ChatFormatting.GREEN),
                                        Component.literal("to import")
                                ),
                                Component.literal("crew info"),
                                Component.literal("This will open the crew screen").withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC),
                                Component.literal("and import your crew info").withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC),
                                Component.empty(),
                                TextHelper.concat(
                                        Component.literal("Do "),
                                        Component.literal("/foe crew cancel ").withStyle(ChatFormatting.GREEN),
                                        Component.literal("to cancel")
                                ),
                                Component.literal("this notification"),
                                TextHelper.concat(
                                        Component.literal("You can still do ").withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC),
                                        Component.literal("/foe crew ").withStyle(ChatFormatting.GREEN, ChatFormatting.ITALIC)
                                ),
                                TextHelper.concat(
                                        Component.literal("import ").withStyle(ChatFormatting.GREEN, ChatFormatting.ITALIC),
                                        Component.literal("to import at a later time").withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC)
                                )
                        ))
                )
        );

        this.persistentNotifications.put(IMPORT_CREW_KEY, importCrewUUID);
    }

    public void notifyImportStatsCompleted() {
        if (noBox()) {
            dannypx.foe.helper.FoeChat.info("Your stats are in", dannypx.foe.helper.FoeChat.GREEN);
            return;
        }
        this.addNotification(
                new Notification(1, 1,
                        10,
                        Collections.singletonList(
                                Component.literal("✔ Stats imported successfully").withStyle(ChatFormatting.GREEN)
                        )
                )
        );
    }

    public void notifyImportCrewCompleted() {
        this.addNotification(
                new Notification(1, 1,
                        10,
                        Collections.singletonList(
                                Component.literal("✔ Crew imported successfully").withStyle(ChatFormatting.GREEN)
                        )
                )
        );
    }

    public void notifyEmptySlots(int currentEmptySlots) {
        this.removeNotification(EMPTY_SLOTS_KEY);

        if(!Configs.hudConfig.showEmptySlotsNotification.get()
                || !dannypx.foe.handler.store.HudStylePopups.fishBoxes()
                || Configs.hudConfig.showInventoryWarning.get()) { // FOE's warning replaces this one
            return;
        }

        if(currentEmptySlots <= Configs.hudConfig.showNotificationAtEmptySlots.get()) {
            Component notificationComponent = currentEmptySlots == 0
                    ? Component.literal("You have a full inventory!").withStyle(ChatFormatting.DARK_RED)
                    : Component.literal("You nearly have a full inventory").withStyle(ChatFormatting.RED);

            UUID emptySlotsUUID = this.addNotification(new Notification(
                2, 1,
                    new ArrayList<>(Arrays.asList(
                            notificationComponent,
                            TextHelper.concat(
                                    Component.literal("Slots left: ").withStyle(ChatFormatting.GRAY),
                                    TextHelper.literal(currentEmptySlots)
                            )
                    ))
            ));

            this.persistentNotifications.put(EMPTY_SLOTS_KEY, emptySlotsUUID);
        }
    }

    public void notifyPlayerStatus(boolean isJoin, Pair<String, ItemStack> player) {
        if(!Configs.hudConfig.showCrewStatusNotification.get() || !dannypx.foe.handler.store.HudStylePopups.fishBoxes()) {
            return;
        }

        Component icon = isJoin
                ? Component.literal("+ ").withStyle(ChatFormatting.BOLD, ChatFormatting.DARK_GREEN)
                : Component.literal("- ").withStyle(ChatFormatting.BOLD, ChatFormatting.DARK_RED);

        Component status = isJoin
                ? Component.literal(" has joined").withStyle(ChatFormatting.GREEN)
                : Component.literal(" has left").withStyle(ChatFormatting.RED);

        this.addNotification(
                new Notification(
                        player.value2(), 1, 1, Configs.hudConfig.crewDismissalTime.get(),
                        List.of(TextHelper.concat(
                                icon,
                                Component.literal(player.value1()).withStyle(ChatFormatting.YELLOW),
                                status
                        ))
                )
        );
    }

    public void notifyOnTrigger(String[] notificationIds) {
        for (String notificationId : notificationIds) {
            CustomNotificationDataHandler.CustomNotification notification = CustomNotificationDataHandler.instance().getCustomNotificationData().notificationList.getOrDefault(notificationId.trim(), null);

            // (with catches floating up, a contest starting or ending has no box either: only ones you made or edited)
            if(notification != null && !dannypx.foe.handler.store.HudStylePopups.fishBoxes()
                    && CustomNotificationDataHandler.instance().isBuiltIn(notificationId.trim())) continue;

            if(notification != null && minecraft.player != null) {
                ItemStack itemStack = ItemStack.EMPTY;

                if(!notification.getIcon().isBlank()) {
                    itemStack = ItemStackHelper.valueOf(notification.getIcon());
                }

                List<MutableComponent> lines = notification.getStringLines().stream()
                        .map(line -> PlaceholderHandler.instance().resolve(line, false))
                        .filter(result -> (result.success()[0] || !result.errors().isEmpty()) && !result.success()[1])
                        .map(PlaceholderResult::text).toList();
                List<Component> newLines = new ArrayList<>();

                lines.forEach(line -> newLines.addAll(TextHelper.wrapStyledComponent(line, notification.getIcon().isBlank() ? CONTENT_WIDTH : ICON_CONTENT_WIDTH, true, minecraft.font)));

                if(itemStack == ItemStack.EMPTY) {
                    this.addNotification(
                            new Notification(
                                    newLines.size(), 1, 10,
                                    newLines
                            )
                    );
                } else {
                    this.addNotification(
                            new Notification(
                                    itemStack,
                                    newLines.size(), 1, 10,
                                    newLines
                            )
                    );
                }
            }
        }
    }
    //endregion

    //region Notification Object
    public static class Notification {
        public final ItemStack item;
        public final int rows;
        public final int columns;
        public final List<Component> componentList;
        protected final long startTime;
        protected final int notificationTime;
        protected final UUID uuid;

        public Notification(
                ItemStack item,
                int rows,
                int columns,
                int notificationTime,
                List<Component> componentList
        ) {
            this.item = item;
            this.rows = rows;
            this.columns = columns;
            this.startTime = System.currentTimeMillis();
            this.notificationTime = notificationTime;
            this.componentList = componentList;
            this.uuid = UUID.randomUUID();
        }

        public Notification(
                int rows,
                int columns,
                int notificationTime,
                List<Component> componentList
        ) {
            this.item = ItemStack.EMPTY;
            this.rows = rows;
            this.columns = columns;
            this.startTime = System.currentTimeMillis();
            this.notificationTime = notificationTime;
            this.componentList = componentList;
            this.uuid = UUID.randomUUID();
        }

        public Notification(
                ItemStack item,
                int rows,
                int columns,
                List<Component> componentList
        ) {
            this.item = item;
            this.rows = rows;
            this.columns = columns;
            this.startTime = System.currentTimeMillis();
            this.notificationTime = Integer.MAX_VALUE;
            this.componentList = componentList;
            this.uuid = UUID.randomUUID();
        }

        public Notification(
                int rows,
                int columns,
                List<Component> componentList
        ) {
            this.item = ItemStack.EMPTY;
            this.rows = rows;
            this.columns = columns;
            this.startTime = System.currentTimeMillis();
            this.notificationTime = Integer.MAX_VALUE;
            this.componentList = componentList;
            this.uuid = UUID.randomUUID();
        }
    }
    //endregion

    //region Dev
    /// Field, Pair<Value, Tooltip>
    protected Map<String, Pair<MutableComponent, MutableComponent>> _getFields() {
        return Map.of(
                "notifications", Pair.of(Component.literal("[notifications]]"), TextHelper.literal(getNotifications()))
        );
    }
    //endregion
}
