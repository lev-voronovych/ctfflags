package ua.ctfflags;

import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.scores.PlayerTeam;
import net.minecraft.world.scores.Team;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

public final class Teams {
    private static TeamProvider provider = new Vanilla();

    private Teams() {}

    public static void setProvider(TeamProvider p) { provider = p; }
    public static TeamProvider get() { return provider; }

    public static String name(MinecraftServer server, String key) {
        TeamProvider.TeamInfo info = provider.byKey(server, key);
        return info == null ? "?" : info.name();
    }

    /** Команди /team. Гравець без команди є окремою "командою" з одного. */
    private static final class Vanilla implements TeamProvider {
        @Override
        public TeamInfo teamOf(ServerPlayer player) {
            Team team = player.getTeam();
            if (team instanceof PlayerTeam pt) return of(pt);
            return new TeamInfo("player:" + player.getUUID(), player.getGameProfile().getName(), null);
        }

        @Override
        public List<TeamInfo> all(MinecraftServer server) {
            List<TeamInfo> list = new ArrayList<>();
            for (PlayerTeam t : server.getScoreboard().getPlayerTeams()) list.add(of(t));
            for (ServerPlayer p : server.getPlayerList().getPlayers()) {
                if (p.getTeam() == null) list.add(teamOf(p));
            }
            return list;
        }

        @Override
        public TeamInfo byKey(MinecraftServer server, String key) {
            if (key.startsWith("team:")) {
                PlayerTeam t = server.getScoreboard().getPlayerTeam(key.substring(5));
                return t == null ? null : of(t);
            }
            if (key.startsWith("player:")) {
                UUID id = UUID.fromString(key.substring(7));
                String name = server.getProfileCache() == null ? null
                        : server.getProfileCache().get(id).map(g -> g.getName()).orElse(null);
                return new TeamInfo(key, name == null ? id.toString().substring(0, 8) : name, null);
            }
            return null;
        }

        private static TeamInfo of(PlayerTeam t) {
            return new TeamInfo("team:" + t.getName(), t.getDisplayName().getString(),
                    FlagColor.fromChat(t.getColor()));
        }
    }
}
