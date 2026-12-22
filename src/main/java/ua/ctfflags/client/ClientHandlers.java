package ua.ctfflags.client;

import net.minecraft.client.Minecraft;
import ua.ctfflags.Network;

public final class ClientHandlers {
    public static Network.Hud hud = Network.Hud.hidden();

    private ClientHandlers() {}

    public static void openSetup(Network.OpenSetup message) {
        Minecraft.getInstance().setScreen(new FlagScreen(message));
    }

    public static void hud(Network.Hud message) { hud = message; }
}
