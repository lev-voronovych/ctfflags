package ua.ctfflags;

import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

import java.util.List;

/**
 * Точка інтеграції з модами команд/фракцій. Інший мод реалізує цей інтерфейс
 * і викликає Teams.setProvider(...). Ключ команди має бути сталим між перезапусками.
 */
public interface TeamProvider {
    record TeamInfo(String key, String name, FlagColor color) {}

    /** Команда гравця (ніколи не null). */
    TeamInfo teamOf(ServerPlayer player);

    /** Усі команди та гравці без команд, яких можна додати в союзники. */
    List<TeamInfo> all(MinecraftServer server);

    /** Команда за ключем; null, якщо її більше не існує. */
    TeamInfo byKey(MinecraftServer server, String key);
}
