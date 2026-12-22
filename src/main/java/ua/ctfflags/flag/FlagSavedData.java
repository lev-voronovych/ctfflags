package ua.ctfflags.flag;

import ua.ctfflags.CtfFlags;
import ua.ctfflags.config.*;
import ua.ctfflags.team.*;
import ua.ctfflags.alliance.*;
import ua.ctfflags.network.*;


import net.minecraft.core.GlobalPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;

import java.util.LinkedHashMap;
import java.util.Map;

/** world/data/ctfflags.dat: прапори. */
public class FlagSavedData extends SavedData {
    public final Map<GlobalPos, Flag> flags = new LinkedHashMap<>();
    public static FlagSavedData get(MinecraftServer server) {
        return server.overworld().getDataStorage()
                .computeIfAbsent(FlagSavedData::load, FlagSavedData::new, CtfFlags.ID);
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
        return data;
    }

    @Override
    public CompoundTag save(CompoundTag tag) {
        ListTag list = new ListTag();
        flags.values().forEach(f -> list.add(f.save()));
        tag.put("flags", list);
        return tag;
    }
}
