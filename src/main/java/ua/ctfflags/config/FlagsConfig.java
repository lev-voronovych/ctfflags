package ua.ctfflags.config;

import ua.ctfflags.CtfFlags;
import ua.ctfflags.flag.*;
import ua.ctfflags.team.*;
import ua.ctfflags.alliance.*;
import ua.ctfflags.network.*;


import net.minecraftforge.fml.loading.FMLPaths;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Properties;

/** config/ctfflags.properties, перечитується командою /flags reload. */
public final class FlagsConfig {
    public static int defaultRadius = 8;
    public static int maxRadius = 64;
    public static int zoneHeight = 8;
    public static int captureSeconds = 30;
    public static int decaySeconds = 45;
    public static int maxFlagsPerTeam = 10;
    public static boolean allowOverlap = false;
    public static String dimensions = "minecraft:overworld,minecraft:the_nether,minecraft:the_end";

    private FlagsConfig() {}

    public static void load() {
        Path file = FMLPaths.CONFIGDIR.get().resolve("ctfflags.properties");
        Properties p = new Properties();
        try {
            if (Files.exists(file)) {
                try (Reader r = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
                    p.load(r);
                }
            }
            maxRadius = number(p, "maxRadius", 64, 3, 128);
            defaultRadius = number(p, "defaultRadius", 8, 3, maxRadius);
            zoneHeight = number(p, "zoneHeight", 8, 1, 320);
            captureSeconds = number(p, "captureSeconds", 30, 1, 3600);
            decaySeconds = number(p, "decaySeconds", 45, 1, 3600);
            maxFlagsPerTeam = number(p, "maxFlagsPerTeam", 10, 1, 1000);
            allowOverlap = Boolean.parseBoolean(p.getProperty("allowOverlap", "false").trim());
            dimensions = p.getProperty("dimensions", dimensions).trim();
            p.setProperty("allowOverlap", Boolean.toString(allowOverlap));
            p.setProperty("dimensions", dimensions);
            try (Writer w = Files.newBufferedWriter(file, StandardCharsets.UTF_8)) {
                p.store(w, "CTF Flags");
            }
        } catch (IOException e) {
            System.err.println("[ctfflags] Config error: " + e);
        }
    }

    private static int number(Properties p, String key, int def, int min, int max) {
        int value = def;
        try {
            value = Integer.parseInt(p.getProperty(key, Integer.toString(def)).trim());
        } catch (NumberFormatException ignored) {
        }
        value = Math.max(min, Math.min(max, value));
        p.setProperty(key, Integer.toString(value));
        return value;
    }

    public static boolean dimensionAllowed(String id) {
        return Arrays.stream(dimensions.split(",")).map(String::trim).anyMatch(id::equals);
    }
}
