package ua.ctfflags;

import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.block.state.BlockState;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** Уся ігрова логіка виконується тільки тут, на сервері. */
public final class FlagManager {
    public static final int INTERVAL = 5;
    private static final Set<UUID> hudShown = new HashSet<>();

    private FlagManager() {}

    public static void reset() { hudShown.clear(); }

    public static boolean canManage(ServerPlayer player, Flag flag) {
        return player.hasPermissions(2) || Teams.get().teamOf(player).key().equals(flag.owner);
    }

    public static void info(ServerPlayer player, Flag flag) {
        player.displayClientMessage(Component.translatable("ctfflags.info", flag.name,
                Teams.name(player.server, flag.owner), (int) flag.progress), true);
    }

    /** Переносить стан прапора в блок і block entity, щоб клієнти його побачили. */
    public static void sync(ServerLevel level, Flag flag) {
        BlockPos pos = flag.pos.pos();
        BlockState state = level.getBlockState(pos);
        if (!state.is(CtfFlags.FLAG.get())) return;
        BlockState colored = state.setValue(FlagBlock.COLOR, flag.color);
        if (colored != state) level.setBlock(pos, colored, 3);
        if (level.getBlockEntity(pos) instanceof FlagBlockEntity be) {
            be.name = flag.name;
            be.ownerName = Teams.name(level.getServer(), flag.owner);
            be.color = flag.color;
            be.radius = flag.radius;
            be.zoneCache = null;
            be.setChanged();
            level.sendBlockUpdated(pos, colored, colored, 3);
        }
    }

    public static void openSetup(ServerPlayer player, Flag flag) {
        FlagSavedData data = FlagSavedData.get(player.server);
        List<Network.Entry> entries = new ArrayList<>();
        for (TeamProvider.TeamInfo t : Teams.get().all(player.server)) {
            if (t.key().equals(flag.owner)) continue;
            entries.add(new Network.Entry(t.key(), t.name(),
                    data.declares(flag.owner, t.key()), data.declares(t.key(), flag.owner)));
        }
        Network.send(player, new Network.OpenSetup(flag.pos.pos(), flag.name, flag.color.ordinal(),
                flag.radius, !flag.configured, entries));
    }

    public static void tick(MinecraftServer server) {
        FlagSavedData data = FlagSavedData.get(server);
        Map<UUID, Network.Hud> huds = new HashMap<>();
        for (Flag flag : new ArrayList<>(data.flags.values())) {
            ServerLevel level = server.getLevel(flag.pos.dimension());
            if (level == null || !level.hasChunkAt(flag.pos.pos())) continue;
            if (!level.getBlockState(flag.pos.pos()).is(CtfFlags.FLAG.get())) {
                data.flags.remove(flag.pos);
                data.setDirty();
                continue;
            }
            tickFlag(server, level, data, flag, huds);
        }
        for (ServerPlayer p : server.getPlayerList().getPlayers()) {
            Network.Hud hud = huds.get(p.getUUID());
            if (hud != null) {
                Network.send(p, hud);
                hudShown.add(p.getUUID());
            } else if (hudShown.remove(p.getUUID())) {
                Network.send(p, Network.Hud.hidden());
            }
        }
    }

    private static void tickFlag(MinecraftServer server, ServerLevel level, FlagSavedData data,
                                 Flag flag, Map<UUID, Network.Hud> huds) {
        BlockPos pos = flag.pos.pos();
        List<ServerPlayer> inside = new ArrayList<>();
        Set<String> attackers = new HashSet<>();
        boolean defended = false;
        for (ServerPlayer p : level.players()) {
            if (p.isSpectator() || !p.isAlive()) continue;
            double dx = p.getX() - (pos.getX() + 0.5);
            double dz = p.getZ() - (pos.getZ() + 0.5);
            if (dx * dx + dz * dz > (double) flag.radius * flag.radius) continue;
            if (Math.abs(p.getY() - pos.getY()) > FlagsConfig.zoneHeight) continue;
            inside.add(p);
            String team = Teams.get().teamOf(p).key();
            if (team.equals(flag.owner) || data.allied(team, flag.owner)) defended = true;
            else attackers.add(team);
        }

        boolean hostile = false;
        for (String a : attackers) {
            for (String b : attackers) {
                if (!a.equals(b) && !data.allied(a, b)) hostile = true;
            }
        }
        boolean blocked = !attackers.isEmpty() && (defended || hostile);
        float before = flag.progress;
        float decay = 100F * INTERVAL / (FlagsConfig.decaySeconds * 20F);

        if (!blocked && !attackers.isEmpty()) {
            boolean sameSide = attackers.contains(flag.capturer)
                    || attackers.stream().anyMatch(a -> data.allied(a, flag.capturer));
            if (!sameSide && flag.progress > 0) {
                flag.progress = Math.max(0, flag.progress - decay * 2);
            } else {
                if (!sameSide) flag.capturer = attackers.iterator().next();
                flag.progress = Math.min(100, flag.progress + 100F * INTERVAL / (FlagsConfig.captureSeconds * 20F));
                if (level.getGameTime() % 20 < INTERVAL) {
                    level.playSound(null, pos, SoundEvents.NOTE_BLOCK_PLING.value(), SoundSource.BLOCKS,
                            1F, 0.6F + flag.progress / 100F);
                }
            }
        } else if (!blocked) {
            flag.progress = Math.max(0, flag.progress - decay);
        }

        if (flag.progress >= 99.999F) capture(server, level, flag);
        if (flag.progress != before) data.setDirty();

        if (inside.isEmpty()) return;
        String state = blocked ? "blocked" : !attackers.isEmpty() ? "capturing"
                : flag.progress > 0 ? "decaying" : "held";
        Network.Hud hud = new Network.Hud(true, flag.name, Teams.name(server, flag.owner),
                (int) flag.progress, flag.color.ordinal(), state);
        inside.forEach(p -> huds.put(p.getUUID(), hud));
    }

    private static void capture(MinecraftServer server, ServerLevel level, Flag flag) {
        TeamProvider.TeamInfo team = Teams.get().byKey(server, flag.capturer);
        flag.progress = 0;
        if (team == null) return;
        flag.owner = team.key();
        if (team.color() != null) flag.color = team.color();
        flag.capturer = "";
        flag.configured = true;
        sync(level, flag);
        server.getPlayerList().broadcastSystemMessage(Component.translatable("ctfflags.captured",
                team.name(), flag.name).withStyle(flag.color.chat), false);
        level.playSound(null, flag.pos.pos(), SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, SoundSource.BLOCKS, 2F, 1F);
    }
}
