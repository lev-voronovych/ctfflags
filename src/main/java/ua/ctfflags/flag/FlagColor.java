package ua.ctfflags.flag;

import ua.ctfflags.CtfFlags;
import ua.ctfflags.config.*;
import ua.ctfflags.team.*;
import ua.ctfflags.alliance.*;
import ua.ctfflags.network.*;


import net.minecraft.ChatFormatting;
import net.minecraft.util.StringRepresentable;

public enum FlagColor implements StringRepresentable {
    RED("red", 0xD32F2F, ChatFormatting.RED),
    BLUE("blue", 0x1E5BD8, ChatFormatting.BLUE),
    GREEN("green", 0x2E9E3E, ChatFormatting.GREEN),
    YELLOW("yellow", 0xF4D13D, ChatFormatting.YELLOW),
    ORANGE("orange", 0xF57C00, ChatFormatting.GOLD),
    PURPLE("purple", 0x8E3BC2, ChatFormatting.DARK_PURPLE),
    WHITE("white", 0xF2F2F2, ChatFormatting.WHITE),
    BLACK("black", 0x222222, ChatFormatting.DARK_GRAY);

    public final int rgb;
    public final ChatFormatting chat;
    private final String id;

    FlagColor(String id, int rgb, ChatFormatting chat) {
        this.id = id;
        this.rgb = rgb;
        this.chat = chat;
    }

    @Override
    public String getSerializedName() { return id; }

    public static FlagColor byId(int i) {
        return values()[Math.floorMod(i, values().length)];
    }

    /** Колір команди ванільного scoreboard -> колір прапора; null, якщо колір не задано. */
    public static FlagColor fromChat(ChatFormatting f) {
        if (f == null) return null;
        return switch (f) {
            case RED, DARK_RED -> RED;
            case BLUE, DARK_BLUE, AQUA, DARK_AQUA -> BLUE;
            case GREEN, DARK_GREEN -> GREEN;
            case YELLOW -> YELLOW;
            case GOLD -> ORANGE;
            case LIGHT_PURPLE, DARK_PURPLE -> PURPLE;
            case WHITE, GRAY -> WHITE;
            case BLACK, DARK_GRAY -> BLACK;
            default -> null;
        };
    }
}
