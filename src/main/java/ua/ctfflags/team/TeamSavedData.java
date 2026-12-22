package ua.ctfflags.team;

import ua.ctfflags.CtfFlags;
import ua.ctfflags.config.*;
import ua.ctfflags.flag.*;
import ua.ctfflags.alliance.*;
import ua.ctfflags.network.*;


import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

/** world/data/ctfflags_teams.dat */
public class TeamSavedData extends SavedData {
    public final Map<UUID, Team> teams = new LinkedHashMap<>();

    public static TeamSavedData get(MinecraftServer server) {
        return server.overworld().getDataStorage()
                .computeIfAbsent(TeamSavedData::load, TeamSavedData::new, "ctfflags_teams");
    }

    public Team teamOf(UUID player) {
        for (Team t : teams.values()) {
            if (t.members.containsKey(player)) return t;
        }
        return null;
    }

    public Team byKey(String key) {
        for (Team t : teams.values()) {
            if (t.key().equals(key)) return t;
        }
        return null;
    }

    public Team byName(String name) {
        for (Team t : teams.values()) {
            if (t.name.equalsIgnoreCase(name)) return t;
        }
        return null;
    }

    public static TeamSavedData load(CompoundTag tag) {
        TeamSavedData data = new TeamSavedData();
        for (Tag raw : tag.getList("teams", Tag.TAG_COMPOUND)) {
            Team t = Team.load((CompoundTag) raw);
            data.teams.put(t.id, t);
        }
        return data;
    }

    @Override
    public CompoundTag save(CompoundTag tag) {
        ListTag list = new ListTag();
        teams.values().forEach(t -> list.add(t.save()));
        tag.put("teams", list);
        return tag;
    }
}
