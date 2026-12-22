package ua.ctfflags.team;

import ua.ctfflags.CtfFlags;
import ua.ctfflags.config.*;
import ua.ctfflags.flag.*;
import ua.ctfflags.alliance.*;
import ua.ctfflags.network.*;


import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;

import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

public class Team {
    public final UUID id;
    public String name;
    public FlagColor color;
    public final Map<UUID, Role> members = new LinkedHashMap<>();
    public final Map<UUID, String> names = new LinkedHashMap<>();
    /** Запрошені гравці. */
    public final Set<UUID> invites = new LinkedHashSet<>();
    /** Гравці, які просяться в команду. */
    public final Set<UUID> joinRequests = new LinkedHashSet<>();
    public final Set<UUID> allies = new LinkedHashSet<>();
    /** Команди, які запропонували нам союз. */
    public final Set<UUID> allyRequests = new LinkedHashSet<>();

    public Team(UUID id, String name, FlagColor color) {
        this.id = id;
        this.name = name;
        this.color = color;
    }

    public String key() { return id.toString(); }

    public void add(UUID player, String playerName, Role role) {
        members.put(player, role);
        names.put(player, playerName);
    }

    public CompoundTag save() {
        CompoundTag t = new CompoundTag();
        t.putUUID("id", id);
        t.putString("name", name);
        t.putInt("color", color.ordinal());
        ListTag list = new ListTag();
        members.forEach((player, role) -> {
            CompoundTag m = new CompoundTag();
            m.putUUID("id", player);
            m.putString("name", names.getOrDefault(player, "?"));
            m.putInt("role", role.ordinal());
            list.add(m);
        });
        t.put("members", list);
        t.put("invites", uuids(invites));
        t.put("joinRequests", uuids(joinRequests));
        t.put("allies", uuids(allies));
        t.put("allyRequests", uuids(allyRequests));
        // Імена тих, хто подав запит на вступ.
        CompoundTag requestNames = new CompoundTag();
        joinRequests.forEach(u -> requestNames.putString(u.toString(), names.getOrDefault(u, "?")));
        t.put("requestNames", requestNames);
        return t;
    }

    public static Team load(CompoundTag t) {
        Team team = new Team(t.getUUID("id"), t.getString("name"), FlagColor.byId(t.getInt("color")));
        for (Tag raw : t.getList("members", Tag.TAG_COMPOUND)) {
            CompoundTag m = (CompoundTag) raw;
            team.add(m.getUUID("id"), m.getString("name"), Role.values()[Math.floorMod(m.getInt("role"), 3)]);
        }
        read(t, "invites", team.invites);
        read(t, "joinRequests", team.joinRequests);
        read(t, "allies", team.allies);
        read(t, "allyRequests", team.allyRequests);
        CompoundTag requestNames = t.getCompound("requestNames");
        requestNames.getAllKeys().forEach(k -> team.names.put(UUID.fromString(k), requestNames.getString(k)));
        return team;
    }

    private static ListTag uuids(Set<UUID> set) {
        ListTag list = new ListTag();
        set.forEach(u -> list.add(StringTag.valueOf(u.toString())));
        return list;
    }

    private static void read(CompoundTag t, String key, Set<UUID> into) {
        for (Tag raw : t.getList(key, Tag.TAG_STRING)) into.add(UUID.fromString(raw.getAsString()));
    }
}
