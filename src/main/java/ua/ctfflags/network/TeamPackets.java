package ua.ctfflags.network;

import ua.ctfflags.CtfFlags;
import ua.ctfflags.config.*;
import ua.ctfflags.flag.*;
import ua.ctfflags.team.*;
import ua.ctfflags.alliance.*;
import ua.ctfflags.client.*;


import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.simple.SimpleChannel;

import java.util.Optional;
import java.util.UUID;

public final class TeamPackets {
    private TeamPackets() {}

    /** Клієнт -> сервер. */
    public record Action(int action, String arg) {}
    /** Сервер -> клієнт: знімок стану для меню. */
    public record View(CompoundTag data) {}

    static void register(SimpleChannel channel) {
        channel.registerMessage(4, Action.class, (m, b) -> {
            b.writeVarInt(m.action);
            b.writeUtf(m.arg, 64);
        }, b -> new Action(b.readVarInt(), b.readUtf(64)), (m, ctx) -> {
            ctx.get().enqueueWork(() -> {
                ServerPlayer player = ctx.get().getSender();
                if (player == null || m.action < 0 || m.action >= TeamAction.values().length) return;
                TeamAction action = TeamAction.values()[m.action];
                TeamManager.perform(player, action, m.arg);
                sendView(player, action == TeamAction.REFRESH);
            });
            ctx.get().setPacketHandled(true);
        }, Optional.of(NetworkDirection.PLAY_TO_SERVER));

        channel.registerMessage(5, View.class, (m, b) -> b.writeNbt(m.data), b -> new View(b.readNbt()),
                (m, ctx) -> {
                    ctx.get().enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
                            () -> () -> ClientHandlers.teamView(m.data)));
                    ctx.get().setPacketHandled(true);
                }, Optional.of(NetworkDirection.PLAY_TO_CLIENT));
    }

    public static void sendView(ServerPlayer player, boolean open) {
        TeamSavedData data = TeamSavedData.get(player.server);
        UUID me = player.getUUID();
        Team mine = data.teamOf(me);
        CompoundTag view = new CompoundTag();
        view.putBoolean("open", open);
        view.putString("myTeam", mine == null ? "" : mine.key());
        view.putInt("role", mine == null ? -1 : mine.members.get(me).ordinal());

        ListTag teams = new ListTag();
        for (Team t : data.teams.values()) {
            CompoundTag e = entry(t.key(), t.name);
            e.putInt("color", t.color.ordinal());
            e.putInt("count", t.members.size());
            int relation = 0;
            if (mine != null && mine.allies.contains(t.id)) relation = 1;
            else if (mine != null && mine.allyRequests.contains(t.id)) relation = 2;
            else if (mine != null && t.allyRequests.contains(mine.id)) relation = 3;
            e.putInt("relation", relation);
            e.putBoolean("invitedMe", t.invites.contains(me));
            e.putBoolean("requested", t.joinRequests.contains(me));
            teams.add(e);
        }
        view.put("teams", teams);

        ListTag members = new ListTag();
        ListTag requests = new ListTag();
        ListTag players = new ListTag();
        if (mine != null) {
            mine.members.forEach((id, role) -> {
                CompoundTag e = entry(id.toString(), mine.names.getOrDefault(id, "?"));
                e.putInt("role", role.ordinal());
                e.putBoolean("online", player.server.getPlayerList().getPlayer(id) != null);
                e.putBoolean("self", id.equals(me));
                members.add(e);
            });
            mine.joinRequests.forEach(id -> requests.add(entry(id.toString(), mine.names.getOrDefault(id, "?"))));
            for (ServerPlayer p : player.server.getPlayerList().getPlayers()) {
                if (data.teamOf(p.getUUID()) != null) continue;
                CompoundTag e = entry(p.getUUID().toString(), p.getGameProfile().getName());
                e.putBoolean("invited", mine.invites.contains(p.getUUID()));
                players.add(e);
            }
        }
        view.put("members", members);
        view.put("requests", requests);
        view.put("players", players);
        Network.send(player, new View(view));
    }

    private static CompoundTag entry(String id, String name) {
        CompoundTag t = new CompoundTag();
        t.putString("id", id);
        t.putString("name", name);
        return t;
    }
}
