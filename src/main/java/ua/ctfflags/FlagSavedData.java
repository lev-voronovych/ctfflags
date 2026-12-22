package ua.ctfflags;

import net.minecraft.core.GlobalPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;

import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;

/** world/data/ctfflags.dat: прапори та союзи. */
public class FlagSavedData extends SavedData {
    public final Map<GlobalPos, Flag> flags = new LinkedHashMap<>();
    /** Кого кожна команда оголосила союзником. */
    private final Map<String, Set<String>> declared = new HashMap<>();

    public static FlagSavedData get(MinecraftServer server) {
        return server.overworld().getDataStorage()
                .computeIfAbsent(FlagSavedData::load, FlagSavedData::new, CtfFlags.ID);
    }

    /** Союз діє лише тоді, коли обидві сторони додали одна одну. */
    public boolean allied(String a, String b) {
        return declares(a, b) && declares(b, a);
    }

    public boolean declares(String from, String to) {
        return declared.getOrDefault(from, Set.of()).contains(to);
    }

    public void declare(String from, String to, boolean add) {
        if (from.equals(to)) return;
        if (add) declared.computeIfAbsent(from, k -> new HashSet<>()).add(to);
        else if (declared.containsKey(from)) declared.get(from).remove(to);
        setDirty();
    }

    public long countOwnedBy(String team) {
        return flags.values().stream().filter(f -> f.owner.equals(team)).count();
    }

    public static FlagSavedData load(CompoundTag tag) {
        FlagSavedData data = new FlagSavedData();
        for (Tag t : tag.getList("flags", Tag.TAG_COMPOUND)) {
            Flag f = Flag.load((CompoundTag) t);
            data.flags.put(f.pos, f);
        }
        CompoundTag allies = tag.getCompound("allies");
        for (String key : allies.getAllKeys()) {
            Set<String> set = new HashSet<>();
            for (Tag t : allies.getList(key, Tag.TAG_STRING)) set.add(t.getAsString());
            data.declared.put(key, set);
        }
        return data;
    }

    @Override
    public CompoundTag save(CompoundTag tag) {
        ListTag list = new ListTag();
        flags.values().forEach(f -> list.add(f.save()));
        tag.put("flags", list);
        CompoundTag allies = new CompoundTag();
        declared.forEach((key, set) -> {
            ListTag l = new ListTag();
            set.forEach(s -> l.add(StringTag.valueOf(s)));
            allies.put(key, l);
        });
        tag.put("allies", allies);
        return tag;
    }
}
