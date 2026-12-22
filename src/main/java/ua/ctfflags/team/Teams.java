package ua.ctfflags.team;

import ua.ctfflags.CtfFlags;
import ua.ctfflags.config.*;
import ua.ctfflags.flag.*;
import ua.ctfflags.alliance.*;
import ua.ctfflags.network.*;


import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

import java.util.List;

public final class Teams {
    private static TeamProvider provider = new Own();

    private Teams() {}

    public static void setProvider(TeamProvider p) { provider = p; }
    public static TeamProvider get() { return provider; }

    /** Порожній або невідомий ключ означає нейтральну територію. */
    public static String name(MinecraftServer server, String key) {
        TeamProvider.TeamInfo info = provider.byKey(server, key);
        return info == null ? "—" : info.name();
    }

    private static final class Own implements TeamProvider {
        @Override
        public TeamInfo teamOf(ServerPlayer player) {
            Team t = TeamSavedData.get(player.server).teamOf(player.getUUID());
            return t == null ? null : of(t);
        }

        @Override
        public List<TeamInfo> all(MinecraftServer server) {
            return TeamSavedData.get(server).teams.values().stream().map(Own::of).toList();
        }

        @Override
        public TeamInfo byKey(MinecraftServer server, String key) {
            Team t = TeamSavedData.get(server).byKey(key);
            return t == null ? null : of(t);
        }

        private static TeamInfo of(Team t) {
            return new TeamInfo(t.key(), t.name, t.color);
        }
    }
}
