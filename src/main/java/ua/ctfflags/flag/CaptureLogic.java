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
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.UUID;

/** Захоплення та HUD. Виконується лише на сервері. */
public final class CaptureLogic {
    public static final int INTERVAL = 5;
    private static final Set<UUID> hudShown = new HashSet<>();

    private CaptureLogic() {}

    public static void reset() { hudShown.clear(); }

    /** HUD найближчого прапора для гравця. */
    private record Shown(double distance, FlagPackets.Hud hud) {}

    public static void tick(MinecraftServer server) {
        FlagSavedData data = FlagSavedData.get(server);
        Map<UUID, Shown> huds = new HashMap<>();
        for (Flag flag : new ArrayList<>(data.flags.values())) {
            ServerLevel level = server.getLevel(flag.pos.dimension());
            if (level == null || !level.hasChunkAt(flag.pos.pos())) continue;
            // Блок міг знести інший мод (зброя, вибух) — повертаємо його.
            if (!level.getBlockState(flag.pos.pos()).is(CtfFlags.FLAG.get())) FlagManager.sync(level, flag);
            tickFlag(server, level, data, flag, huds);
        }
        for (ServerPlayer p : server.getPlayerList().getPlayers()) {
            Shown shown = huds.get(p.getUUID());
            if (shown != null) {
                Network.send(p, shown.hud());
                hudShown.add(p.getUUID());
            } else if (hudShown.remove(p.getUUID())) {
                Network.send(p, FlagPackets.Hud.hidden());
            }
        }
    }

    private static void tickFlag(MinecraftServer server, ServerLevel level, FlagSavedData data,
                                 Flag flag, Map<UUID, Shown> huds) {
        BlockPos pos = flag.pos.pos();
        Map<ServerPlayer, Double> inside = new HashMap<>();
        // TreeMap дає сталий порядок команд.
        Map<String, Integer> attackers = new TreeMap<>();
        boolean defended = false;
        for (ServerPlayer p : level.players()) {
            if (p.isSpectator() || !p.isAlive()) continue;
            double dx = p.getX() - (pos.getX() + 0.5);
            double dz = p.getZ() - (pos.getZ() + 0.5);
            double distance = dx * dx + dz * dz;
            if (distance > (double) flag.radius * flag.radius) continue;
            if (Math.abs(p.getY() - pos.getY()) > FlagsConfig.zoneHeight) continue;
            inside.put(p, distance);
            TeamProvider.TeamInfo team = Teams.get().teamOf(p);
            if (team == null) continue;
            if (team.key().equals(flag.owner) || AllianceManager.allied(server, team.key(), flag.owner)) {
                defended = true;
            } else {
                attackers.merge(team.key(), 1, Integer::sum);
            }
        }

        boolean hostile = attackers.keySet().stream().anyMatch(a -> attackers.keySet().stream()
                .anyMatch(b -> !a.equals(b) && !AllianceManager.allied(server, a, b)));
        boolean blocked = !attackers.isEmpty() && (defended || hostile);
        float before = flag.progress;
        boolean wasBreakable = FlagManager.breakable(flag);
        float decay = 100F * INTERVAL / (FlagsConfig.decaySeconds * 20F);

        // Команду-захоплювача розпустили: прогрес згорає.
        if (!flag.capturer.isEmpty() && Teams.get().byKey(server, flag.capturer) == null) {
            flag.capturer = "";
            flag.progress = 0;
        }

        if (!blocked && !attackers.isEmpty()) {
            boolean sameSide = attackers.containsKey(flag.capturer)
                    || attackers.keySet().stream().anyMatch(a -> AllianceManager.allied(server, a, flag.capturer));
            if (!sameSide && flag.progress > 0) {
                flag.progress = Math.max(0, flag.progress - decay * 2);
            } else {
                if (!sameSide) flag.capturer = strongest(attackers);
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
        if (wasBreakable != FlagManager.breakable(flag)) FlagManager.sync(level, flag);

        if (inside.isEmpty()) return;
        String state = blocked ? "blocked" : !attackers.isEmpty() ? "capturing"
                : flag.progress > 0 ? "decaying" : "held";
        FlagPackets.Hud hud = new FlagPackets.Hud(true, flag.name, Teams.name(server, flag.owner),
                (int) flag.progress, flag.color.ordinal(), state);
        inside.forEach((p, distance) -> {
            Shown old = huds.get(p.getUUID());
            if (old == null || distance < old.distance()) huds.put(p.getUUID(), new Shown(distance, hud));
        });
    }

    /** Найбільше гравців у зоні; за рівності — перша за ключем. */
    private static String strongest(Map<String, Integer> attackers) {
        String best = "";
        int count = 0;
        for (var e : attackers.entrySet()) {
            if (e.getValue() > count) {
                best = e.getKey();
                count = e.getValue();
            }
        }
        return best;
    }

    private static void capture(MinecraftServer server, ServerLevel level, Flag flag) {
        TeamProvider.TeamInfo team = Teams.get().byKey(server, flag.capturer);
        flag.progress = 0;
        if (team == null) return;
        flag.owner = team.key();
        flag.color = team.color();
        flag.customColor = false;
        flag.capturer = "";
        flag.configured = true;
        flag.captured = true;
        FlagManager.sync(level, flag);
        server.getPlayerList().broadcastSystemMessage(Component.translatable("ctfflags.captured",
                team.name(), flag.name).withStyle(flag.color.chat), false);
        level.playSound(null, flag.pos.pos(), SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, SoundSource.BLOCKS, 2F, 1F);
    }
}
