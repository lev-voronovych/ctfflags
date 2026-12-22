package ua.ctfflags.flag;

import ua.ctfflags.CtfFlags;
import ua.ctfflags.config.*;
import ua.ctfflags.team.*;
import ua.ctfflags.alliance.*;
import ua.ctfflags.network.*;


import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;

/** Серверний стан одного прапора. */
public class Flag {
    public final GlobalPos pos;
    public String name = "Прапор";
    /** Власник вибрав колір окремо від кольору команди. */
    public boolean customColor;
    public FlagColor color = FlagColor.WHITE;
    public String owner = "";
    public int radius;
    public boolean configured;
    /** Чи прапор хоч раз захопили: лише тоді його можна зламати. */
    public boolean captured;
    public String capturer = "";
    public float progress;

    public Flag(GlobalPos pos) {
        this.pos = pos;
        this.radius = FlagsConfig.defaultRadius;
    }

    public CompoundTag save() {
        CompoundTag t = new CompoundTag();
        t.putString("dim", pos.dimension().location().toString());
        t.putLong("pos", pos.pos().asLong());
        t.putString("name", name);
        t.putInt("color", color.ordinal());
        t.putString("owner", owner);
        t.putBoolean("customColor", customColor);
        t.putInt("radius", radius);
        t.putBoolean("configured", configured);
        t.putBoolean("captured", captured);
        t.putString("capturer", capturer);
        t.putFloat("progress", progress);
        return t;
    }

    public static Flag load(CompoundTag t) {
        Flag f = new Flag(GlobalPos.of(
                ResourceKey.create(Registries.DIMENSION, new ResourceLocation(t.getString("dim"))),
                BlockPos.of(t.getLong("pos"))));
        f.name = t.getString("name");
        f.color = FlagColor.byId(t.getInt("color"));
        f.owner = t.getString("owner");
        f.customColor = t.getBoolean("customColor");
        f.radius = t.getInt("radius");
        f.configured = t.getBoolean("configured");
        f.captured = t.getBoolean("captured");
        f.capturer = t.getString("capturer");
        f.progress = t.getFloat("progress");
        return f;
    }
}
