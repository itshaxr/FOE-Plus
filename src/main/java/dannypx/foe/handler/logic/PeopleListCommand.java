package dannypx.foe.handler.logic;

import dannypx.foe.helper.FoeChat;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.MutableComponent;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * /fl (/friendlist) and /cl (/crewlist): your friends or your crew in chat, a page at a time so it never floods it.
 * Online people first (with the instance they're on, when FOE+ knows it), then everyone offline. The arrows at the
 * bottom turn the page; clicking a name runs /find for them.
 */
public final class PeopleListCommand {
    private PeopleListCommand() {}

    static final int PER_PAGE = 8;

    record Person(String name, boolean online, String instance) {}

    public static void friends(int page) {
        List<Person> people = new ArrayList<>();
        for (Map.Entry<UUID, String> e : FriendsHandler.instance().all().entrySet()) {
            boolean on = FriendsHandler.isOnline(e.getKey());
            people.add(new Person(e.getValue(), on, on ? FindHandler.instance().instanceOf(e.getValue()) : null));
        }
        show("FRIENDS", 0x55FFFF, "fl", people, page, "No friends added yet: /friends to add some");
    }

    public static void crew(int page) {
        List<Person> people = new ArrayList<>();
        UUID me = net.minecraft.client.Minecraft.getInstance().player == null ? null
                : net.minecraft.client.Minecraft.getInstance().player.getUUID();
        for (var m : CrewHandler.instance().getOnlineMembers())
            if (!m.value1().equals(me)) people.add(new Person(m.value2(), true, FindHandler.instance().instanceOf(m.value2())));
        for (var m : CrewHandler.instance().getOfflineMembers())
            if (!m.value1().equals(me)) people.add(new Person(m.value2(), false, null));
        show("CREW", 0x55FF55, "cl", people, page, "No crew found (join a crew, or open /crew once)");
    }

    /// Package-private for tests: online first, then offline, each A to Z.
    static List<Person> sorted(List<Person> people) {
        List<Person> out = new ArrayList<>(people);
        out.sort(Comparator.comparing((Person p) -> !p.online()).thenComparing(p -> p.name().toLowerCase(java.util.Locale.ROOT)));
        return out;
    }

    /// Package-private for tests: the number of pages (at least 1).
    static int pages(int count) {
        return Math.max(1, (count + PER_PAGE - 1) / PER_PAGE);
    }

    private static void show(String tag, int colour, String command, List<Person> all, int page, String empty) {
        List<Person> people = sorted(all);
        if (people.isEmpty()) {
            FoeChat.send(FoeChat.line(tag, colour).append(Component.literal(empty).withStyle(ChatFormatting.GRAY)));
            return;
        }
        int pages = pages(people.size());
        page = Math.max(1, Math.min(page, pages));
        long online = people.stream().filter(Person::online).count();
        FoeChat.send(FoeChat.line(tag, colour)
                .append(Component.literal(online + " online").withColor(FoeChat.GREEN))
                .append(FoeChat.sep())
                .append(Component.literal(people.size() + " in all").withStyle(ChatFormatting.GRAY))
                .append(pages > 1 ? Component.literal("  (page " + page + "/" + pages + ")").withStyle(ChatFormatting.DARK_GRAY) : Component.empty()));
        for (int i = (page - 1) * PER_PAGE; i < Math.min(people.size(), page * PER_PAGE); i++) {
            Person p = people.get(i);
            MutableComponent name = Component.literal(p.name()).withColor(p.online() ? FoeChat.GREEN : 0x8A8A8A)
                    .withStyle(st -> st.withClickEvent(new ClickEvent.RunCommand("/find " + p.name()))
                            .withHoverEvent(new HoverEvent.ShowText(Component.literal("Click to /find " + p.name()).withStyle(ChatFormatting.GRAY))));
            MutableComponent line = Component.literal("  ").append(p.online() ? Component.literal("● ").withColor(FoeChat.GREEN)
                    : Component.literal("○ ").withColor(0x5A5A5A)).append(name);
            if (p.online()) {
                line.append(FoeChat.sep()).append(p.instance() != null ? FoeChat.place(p.instance())
                        : Component.literal("online").withStyle(ChatFormatting.GRAY));
            } else {
                line.append(FoeChat.sep()).append(Component.literal("offline").withStyle(ChatFormatting.DARK_GRAY));
            }
            FoeChat.send(line);
        }
        if (pages > 1) {
            MutableComponent nav = Component.literal("  ");
            nav.append(arrow("« Prev", page > 1 ? "/" + command + " " + (page - 1) : null));
            nav.append(Component.literal("   " + page + "/" + pages + "   ").withStyle(ChatFormatting.DARK_GRAY));
            nav.append(arrow("Next »", page < pages ? "/" + command + " " + (page + 1) : null));
            FoeChat.send(nav);
        }
    }

    private static Component arrow(String text, String run) {
        if (run == null) return Component.literal(text).withStyle(ChatFormatting.DARK_GRAY);
        return Component.literal(text).withColor(FoeChat.AQUA).withStyle(st -> st
                .withClickEvent(new ClickEvent.RunCommand(run))
                .withHoverEvent(new HoverEvent.ShowText(Component.literal(run).withStyle(ChatFormatting.GRAY))));
    }
}
