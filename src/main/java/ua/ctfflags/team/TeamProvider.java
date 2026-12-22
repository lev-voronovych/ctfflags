package ua.ctfflags.team;

import ua.ctfflags.CtfFlags;
import ua.ctfflags.config.*;
import ua.ctfflags.flag.*;
import ua.ctfflags.alliance.*;
import ua.ctfflags.network.*;


import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

import java.util.List;

/** Точка інтеграції з іншими модами команд. Ключ команди має бути сталим. */
public interface TeamProvider {
    record TeamInfo(String key, String name, FlagColor color) {}

    /** Команда гравця або null, якщо він без команди. */
    TeamInfo teamOf(ServerPlayer player);

    List<TeamInfo> all(MinecraftServer server);

    /** null, якщо команди з таким ключем немає. */
    TeamInfo byKey(MinecraftServer server, String key);
}
