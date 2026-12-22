package ua.ctfflags.alliance;

import ua.ctfflags.CtfFlags;
import ua.ctfflags.config.*;
import ua.ctfflags.flag.*;
import ua.ctfflags.team.*;
import ua.ctfflags.network.*;


import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;

import java.util.UUID;

/** Пропозиція -> підтвердження -> союз. */
public final class AllianceManager {
    private AllianceManager() {}

    public static boolean allied(MinecraftServer server, String a, String b) {
        TeamSavedData data = TeamSavedData.get(server);
        Team x = data.byKey(a), y = data.byKey(b);
        return x != null && y != null && x.allies.contains(y.id);
    }

    /** Викликається лише для лідера команди mine. */
    public static String apply(MinecraftServer server, Team mine, Team other, TeamAction action) {
        switch (action) {
            case ALLY_PROPOSE -> {
                if (mine.allies.contains(other.id)) return "already_allied";
                if (mine.allyRequests.contains(other.id)) return apply(server, mine, other, TeamAction.ALLY_ACCEPT);
                other.allyRequests.add(mine.id);
                TeamManager.notifyTeam(server, other, true,
                        Component.translatable("ctfflags.team.ally_offer", mine.name));
            }
            case ALLY_ACCEPT -> {
                if (!mine.allyRequests.remove(other.id)) return "no_request";
                other.allyRequests.remove(mine.id);
                mine.allies.add(other.id);
                other.allies.add(mine.id);
                Component message = Component.translatable("ctfflags.team.ally_active", mine.name, other.name);
                TeamManager.notifyTeam(server, mine, false, message);
                TeamManager.notifyTeam(server, other, false, message);
            }
            case ALLY_DECLINE -> {
                // Відхилити чужу пропозицію або відкликати свою.
                mine.allyRequests.remove(other.id);
                other.allyRequests.remove(mine.id);
            }
            case ALLY_BREAK -> {
                if (!mine.allies.remove(other.id)) return "no_request";
                other.allies.remove(mine.id);
                TeamManager.notifyTeam(server, other, false,
                        Component.translatable("ctfflags.team.ally_broken", mine.name));
            }
            default -> {
                return "unknown";
            }
        }
        return null;
    }

    public static void purge(TeamSavedData data, UUID removed) {
        data.teams.values().forEach(t -> {
            t.allies.remove(removed);
            t.allyRequests.remove(removed);
        });
    }
}
