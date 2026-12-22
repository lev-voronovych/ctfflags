package ua.ctfflags.flag;

import ua.ctfflags.CtfFlags;
import ua.ctfflags.config.*;
import ua.ctfflags.team.*;
import ua.ctfflags.alliance.*;
import ua.ctfflags.network.*;


import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.state.BlockState;

/** Стан прапорів: права, синхронізація з блоком, зміна власників. */
public final class FlagManager {
    private FlagManager() {}

    public static boolean canManage(ServerPlayer player, Flag flag) {
        TeamProvider.TeamInfo team = Teams.get().teamOf(player);
        return player.hasPermissions(2) || (team != null && team.key().equals(flag.owner));
    }

    public static void info(ServerPlayer player, Flag flag) {
        player.displayClientMessage(Component.translatable("ctfflags.info", flag.name,
                Teams.name(player.server, flag.owner), (int) flag.progress), true);
    }

    public static boolean breakable(Flag flag) {
        return flag.captured && flag.progress <= 0;
    }

    /** Переносить стан прапора в блок і block entity. Відновлює блок, якщо його знесли. */
    public static void sync(ServerLevel level, Flag flag) {
        BlockPos pos = flag.pos.pos();
        BlockState state = level.getBlockState(pos);
        boolean missing = !state.is(CtfFlags.FLAG.get());
        BlockState wanted = (missing ? CtfFlags.FLAG.get().defaultBlockState() : state)
                .setValue(FlagBlock.COLOR, flag.color)
                .setValue(FlagBlock.BREAKABLE, breakable(flag));
        if (wanted != state) level.setBlock(pos, wanted, 3);
        if (level.getBlockEntity(pos) instanceof FlagBlockEntity be) {
            be.name = flag.name;
            be.ownerName = Teams.name(level.getServer(), flag.owner);
            be.color = flag.color;
            be.radius = flag.radius;
            be.zoneCache = null;
            be.setChanged();
            level.sendBlockUpdated(pos, wanted, wanted, 3);
        }
    }

    public static void openSetup(ServerPlayer player, Flag flag) {
        Network.send(player, new FlagPackets.OpenSetup(flag.pos.pos(), flag.name, flag.color.ordinal(),
                flag.radius, !flag.configured));
    }

    /** Колір команди змінився: оновити прапори без власного кольору. */
    public static void refreshTeam(MinecraftServer server, String team) {
        TeamProvider.TeamInfo info = Teams.get().byKey(server, team);
        if (info == null) return;
        forEachOwned(server, team, flag -> {
            if (!flag.customColor) flag.color = info.color();
        });
    }

    public static void neutralize(MinecraftServer server, String team) {
        forEachOwned(server, team, flag -> {
            flag.owner = "";
            flag.color = FlagColor.WHITE;
            flag.customColor = false;
            flag.progress = 0;
            flag.captured = false;
        });
    }

    public static void reassign(MinecraftServer server, String from, String to) {
        forEachOwned(server, from, flag -> flag.owner = to);
        refreshTeam(server, to);
    }

    private static void forEachOwned(MinecraftServer server, String team, java.util.function.Consumer<Flag> change) {
        FlagSavedData data = FlagSavedData.get(server);
        for (Flag flag : data.flags.values()) {
            if (!flag.owner.equals(team)) continue;
            change.accept(flag);
            data.setDirty();
            ServerLevel level = server.getLevel(flag.pos.dimension());
            if (level != null && level.hasChunkAt(flag.pos.pos())) sync(level, flag);
        }
    }
}
