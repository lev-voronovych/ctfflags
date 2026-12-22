package ua.ctfflags.client;

import ua.ctfflags.CtfFlags;
import ua.ctfflags.config.*;
import ua.ctfflags.flag.*;
import ua.ctfflags.team.*;
import ua.ctfflags.alliance.*;
import ua.ctfflags.network.*;


import net.minecraft.client.Minecraft;
import net.minecraft.nbt.CompoundTag;

public final class ClientHandlers {
    public static FlagPackets.Hud hud = FlagPackets.Hud.hidden();

    private ClientHandlers() {}

    public static void openSetup(FlagPackets.OpenSetup message) {
        Minecraft.getInstance().setScreen(new FlagScreen(message));
    }

    public static void hud(FlagPackets.Hud message) { hud = message; }

    public static void teamView(CompoundTag view) {
        if (Minecraft.getInstance().screen instanceof TeamScreen screen) screen.update(view);
        else if (view.getBoolean("open")) Minecraft.getInstance().setScreen(new TeamScreen(view));
    }
}
