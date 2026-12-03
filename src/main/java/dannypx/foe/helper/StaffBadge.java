package dannypx.foe.helper;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.PlayerInfo;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

/**
 * Who has a staff badge in front of their name (the server's Owner, Admin, Manager, Staff and Helper badges, as its
 * resource pack names them): their joins and leaves, which come again and again while they vanish or test, are never
 * announced. A player seen with one this session is remembered, so they're still known when they leave (gone from the
 * player list by then).
 */
public final class StaffBadge {
    private StaffBadge() {}

    private static final Set<UUID> STAFF = new HashSet<>();

    /// FishOnMC's staff, known from the start (so even a join while vanished, before any badge is seen, is quiet).
    static final Set<UUID> KNOWN = Set.of(
            UUID.fromString("9f341a2a-8ec2-4fae-977d-b1e4f2f3ce69"),
            UUID.fromString("e1a87411-4357-4099-8a00-4e059c6ce371"),
            UUID.fromString("aea79ce0-c9a6-46d5-bdc9-6ecea21c6a8b"),
            UUID.fromString("c118efff-de7d-42ac-bc8b-4012f8871770"),
            UUID.fromString("2ec73f99-8e46-49ca-993a-618df38d6171"),
            UUID.fromString("eda347e9-8dd2-443b-a809-09987428404f"),
            UUID.fromString("f0ad633e-c54c-4af6-8ade-bd49286116b1"),
            UUID.fromString("02c52fad-442d-4ecc-a79e-90e070a75bb0"),
            UUID.fromString("b1232dd4-845e-45d0-bb86-b3bfdca0c543"));
    private static int ticks = 0;

    /// The server's staff badges: Owner , Admin , Manager , Staff (mod) , Helper .
    static boolean staffChar(char c) {
        return c >= '' && c <= '';
    }

    /// Package-private for tests: a tab list name with a staff badge in it.
    static boolean hasStaffBadge(String name) {
        if (name == null) return false;
        for (int i = 0; i < name.length(); i++) if (staffChar(name.charAt(i))) return true;
        return false;
    }

    /// This player has (or was seen this session with) a staff badge.
    public static boolean isStaff(UUID id) {
        if (id == null) return false;
        if (KNOWN.contains(id)) return true;
        look(id);
        return STAFF.contains(id);
    }

    private static void look(UUID id) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.getConnection() == null) return;
        PlayerInfo info = mc.getConnection().getPlayerInfo(id);
        if (info != null && badged(info)) STAFF.add(id);
    }

    /// The player's name on the list (or their team's prefix) has a staff badge.
    private static boolean badged(PlayerInfo info) {
        if (info.getTabListDisplayName() != null && hasStaffBadge(info.getTabListDisplayName().getString())) return true;
        var team = info.getTeam();
        return team != null && hasStaffBadge(team.getPlayerPrefix().getString());
    }

    /// Every second: everyone on the player list with a staff badge is remembered.
    public static void tick() {
        if (++ticks % 20 != 0) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.getConnection() == null) return;
        for (PlayerInfo info : mc.getConnection().getOnlinePlayers()) {
            if (badged(info)) STAFF.add(info.getProfile().id());
        }
    }
}
