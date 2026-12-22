package ua.ctfflags.team;

import ua.ctfflags.CtfFlags;
import ua.ctfflags.config.*;
import ua.ctfflags.flag.*;
import ua.ctfflags.alliance.*;
import ua.ctfflags.network.*;


import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.scores.PlayerTeam;

import java.util.UUID;

/** Усі зміни команд проходять тут; права перевіряються на сервері. */
public final class TeamManager {
    private TeamManager() {}

    /** Виконує дію та повідомляє гравцю результат. arg: назва, UUID або колір. */
    public static boolean perform(ServerPlayer actor, TeamAction action, String arg) {
        if (action == TeamAction.REFRESH) return true;
        MinecraftServer server = actor.server;
        TeamSavedData data = TeamSavedData.get(server);
        String error = run(server, data, actor, action, arg);
        if (error != null) {
            actor.sendSystemMessage(Component.translatable("ctfflags.team.error." + error));
            return false;
        }
        data.setDirty();
        actor.sendSystemMessage(Component.translatable("ctfflags.team.done"));
        return true;
    }

    /** Повертає null при успіху або код помилки. */
    private static String run(MinecraftServer server, TeamSavedData data, ServerPlayer actor,
                              TeamAction action, String arg) {
        UUID me = actor.getUUID();
        String myName = actor.getGameProfile().getName();
        Team mine = data.teamOf(me);
        Role role = mine == null ? null : mine.members.get(me);
        boolean leader = role == Role.LEADER;
        boolean officer = leader || role == Role.OFFICER;

        switch (action) {
            case CREATE -> {
                if (mine != null) return "has_team";
                String name = arg.replace("§", "").trim();
                if (name.length() < 3 || name.length() > 24) return "name";
                if (data.byName(name) != null) return "taken";
                Team t = new Team(UUID.randomUUID(), name, FlagColor.byId(data.teams.size()));
                t.add(me, myName, Role.LEADER);
                data.teams.put(t.id, t);
                forgetRequests(data, me);
            }
            case IMPORT -> {
                if (!actor.hasPermissions(2)) return "rights";
                importScoreboard(server, data);
            }
            case ACCEPT_INVITE, DECLINE_INVITE, JOIN_REQUEST -> {
                Team t = team(data, arg);
                if (t == null) return "no_team";
                if (action == TeamAction.DECLINE_INVITE) {
                    t.invites.remove(me);
                    return null;
                }
                if (mine != null) return "has_team";
                if (action == TeamAction.ACCEPT_INVITE) {
                    if (!t.invites.contains(me)) return "no_invite";
                    t.add(me, myName, Role.MEMBER);
                    forgetRequests(data, me);
                    notifyTeam(server, t, false, Component.translatable("ctfflags.team.joined", myName));
                } else {
                    t.joinRequests.add(me);
                    t.names.put(me, myName);
                    notifyTeam(server, t, true, Component.translatable("ctfflags.team.join_request", myName));
                }
            }
            default -> {
                if (mine == null) return "no_own_team";
                return runInTeam(server, data, actor, mine, leader, officer, action, arg);
            }
        }
        return null;
    }

    private static String runInTeam(MinecraftServer server, TeamSavedData data, ServerPlayer actor, Team mine,
                                    boolean leader, boolean officer, TeamAction action, String arg) {
        UUID me = actor.getUUID();
        switch (action) {
            case LEAVE -> {
                if (leader && mine.members.size() > 1) return "transfer_first";
                mine.members.remove(me);
                if (mine.members.isEmpty()) disband(server, data, mine);
            }
            case DISBAND -> {
                if (!leader) return "rights";
                disband(server, data, mine);
            }
            case INVITE -> {
                if (!officer) return "rights";
                ServerPlayer target = online(server, arg);
                if (target == null) return "offline";
                if (data.teamOf(target.getUUID()) != null) return "target_has_team";
                mine.invites.add(target.getUUID());
                target.sendSystemMessage(Component.translatable("ctfflags.team.invited", mine.name));
            }
            case ACCEPT_JOIN, DENY_JOIN -> {
                if (!officer) return "rights";
                UUID target = uuid(arg);
                if (target == null || !mine.joinRequests.contains(target)) return "no_request";
                if (action == TeamAction.ACCEPT_JOIN) {
                    if (data.teamOf(target) != null) return "target_has_team";
                    mine.add(target, mine.names.getOrDefault(target, "?"), Role.MEMBER);
                    forgetRequests(data, target);
                    ServerPlayer p = server.getPlayerList().getPlayer(target);
                    if (p != null) p.sendSystemMessage(Component.translatable("ctfflags.team.accepted", mine.name));
                }
                mine.joinRequests.remove(target);
            }
            case KICK, PROMOTE, DEMOTE, TRANSFER -> {
                UUID target = uuid(arg);
                Role their = target == null ? null : mine.members.get(target);
                if (their == null || target.equals(me)) return "no_member";
                if (action == TeamAction.KICK) {
                    if (!officer || (!leader && their != Role.MEMBER)) return "rights";
                    mine.members.remove(target);
                } else {
                    if (!leader) return "rights";
                    if (action == TeamAction.PROMOTE) mine.members.put(target, Role.OFFICER);
                    if (action == TeamAction.DEMOTE) mine.members.put(target, Role.MEMBER);
                    if (action == TeamAction.TRANSFER) {
                        mine.members.put(target, Role.LEADER);
                        mine.members.put(me, Role.OFFICER);
                    }
                }
            }
            case COLOR -> {
                if (!leader) return "rights";
                for (FlagColor c : FlagColor.values()) {
                    if (c.getSerializedName().equals(arg)) {
                        mine.color = c;
                        FlagManager.refreshTeam(server, mine.key());
                        return null;
                    }
                }
                return "color";
            }
            case ALLY_PROPOSE, ALLY_ACCEPT, ALLY_DECLINE, ALLY_BREAK -> {
                if (!leader) return "rights";
                Team other = team(data, arg);
                if (other == null || other == mine) return "no_team";
                return AllianceManager.apply(server, mine, other, action);
            }
            default -> {
                return "unknown";
            }
        }
        return null;
    }

    private static void disband(MinecraftServer server, TeamSavedData data, Team team) {
        data.teams.remove(team.id);
        AllianceManager.purge(data, team.id);
        FlagManager.neutralize(server, team.key());
    }

    private static void forgetRequests(TeamSavedData data, UUID player) {
        data.teams.values().forEach(t -> {
            t.joinRequests.remove(player);
            t.invites.remove(player);
        });
    }

    /** Переносить ванільні команди /team (лише гравців, які онлайн) і їхні прапори. */
    private static void importScoreboard(MinecraftServer server, TeamSavedData data) {
        for (PlayerTeam old : server.getScoreboard().getPlayerTeams()) {
            if (data.byName(old.getName()) != null) continue;
            FlagColor color = FlagColor.fromChat(old.getColor());
            Team t = new Team(UUID.randomUUID(), old.getName(), color == null ? FlagColor.WHITE : color);
            for (ServerPlayer p : server.getPlayerList().getPlayers()) {
                if (p.getTeam() == old && data.teamOf(p.getUUID()) == null) {
                    t.add(p.getUUID(), p.getGameProfile().getName(),
                            t.members.isEmpty() ? Role.LEADER : Role.MEMBER);
                }
            }
            if (t.members.isEmpty()) continue;
            data.teams.put(t.id, t);
            FlagManager.reassign(server, "team:" + old.getName(), t.key());
        }
    }

    /** officersOnly: лише лідер і заступники. */
    public static void notifyTeam(MinecraftServer server, Team team, boolean officersOnly, Component message) {
        team.members.forEach((id, role) -> {
            if (officersOnly && role == Role.MEMBER) return;
            ServerPlayer p = server.getPlayerList().getPlayer(id);
            if (p != null) p.sendSystemMessage(message);
        });
    }

    private static Team team(TeamSavedData data, String arg) {
        Team byId = data.byKey(arg);
        return byId != null ? byId : data.byName(arg);
    }

    private static ServerPlayer online(MinecraftServer server, String arg) {
        UUID id = uuid(arg);
        return id != null ? server.getPlayerList().getPlayer(id) : server.getPlayerList().getPlayerByName(arg);
    }

    private static UUID uuid(String s) {
        try {
            return UUID.fromString(s);
        } catch (IllegalArgumentException e) {
            return null;
        }
    }
}
