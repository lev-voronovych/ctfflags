package ua.ctfflags.team;

import ua.ctfflags.CtfFlags;
import ua.ctfflags.config.*;
import ua.ctfflags.flag.*;
import ua.ctfflags.alliance.*;
import ua.ctfflags.network.*;


import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

import java.util.Arrays;
import java.util.UUID;
import java.util.stream.Stream;

/** /ctfteam: назва відрізняється від ванільної /team, щоб не конфліктувати. */
public final class TeamCommands {
    private TeamCommands() {}

    public static void register(CommandDispatcher<CommandSourceStack> d) {
        d.register(Commands.literal("ctfteam")
                .executes(c -> {
                    TeamPackets.sendView(c.getSource().getPlayerOrException(), true);
                    return 1;
                })
                .then(plain("leave", TeamAction.LEAVE))
                .then(plain("disband", TeamAction.DISBAND))
                .then(plain("import", TeamAction.IMPORT).requires(s -> s.hasPermission(2)))
                .then(named("create", TeamAction.CREATE))
                .then(named("invite", TeamAction.INVITE))
                .then(named("accept", TeamAction.ACCEPT_INVITE))
                .then(named("decline", TeamAction.DECLINE_INVITE))
                .then(named("join", TeamAction.JOIN_REQUEST))
                .then(named("kick", TeamAction.KICK))
                .then(named("promote", TeamAction.PROMOTE))
                .then(named("demote", TeamAction.DEMOTE))
                .then(named("transfer", TeamAction.TRANSFER))
                .then(named("color", TeamAction.COLOR))
                .then(Commands.literal("request")
                        .then(named("accept", TeamAction.ACCEPT_JOIN))
                        .then(named("deny", TeamAction.DENY_JOIN)))
                .then(Commands.literal("ally")
                        .then(named("propose", TeamAction.ALLY_PROPOSE))
                        .then(named("accept", TeamAction.ALLY_ACCEPT))
                        .then(named("decline", TeamAction.ALLY_DECLINE))
                        .then(named("break", TeamAction.ALLY_BREAK)))
                .then(Commands.literal("list").executes(c -> {
                    for (Team t : TeamSavedData.get(c.getSource().getServer()).teams.values()) say(c, t);
                    return 1;
                }))
                .then(Commands.literal("info").executes(c -> {
                    ServerPlayer p = c.getSource().getPlayerOrException();
                    Team t = TeamSavedData.get(p.server).teamOf(p.getUUID());
                    if (t == null) {
                        c.getSource().sendFailure(Component.translatable("ctfflags.team.error.no_own_team"));
                        return 0;
                    }
                    say(c, t);
                    t.members.forEach((id, role) -> c.getSource().sendSuccess(
                            () -> Component.literal("  " + t.names.get(id) + " [" + role + "]"), false));
                    return 1;
                })));
    }

    private static void say(CommandContext<CommandSourceStack> c, Team t) {
        c.getSource().sendSuccess(() -> Component.literal(t.name + " (" + t.members.size() + ")")
                .withStyle(t.color.chat), false);
    }

    private static LiteralArgumentBuilder<CommandSourceStack> plain(String word, TeamAction action) {
        return Commands.literal(word).executes(c -> run(c, action, ""));
    }

    private static LiteralArgumentBuilder<CommandSourceStack> named(String word, TeamAction action) {
        return Commands.literal(word).then(Commands.argument("name", StringArgumentType.greedyString())
                .suggests((c, b) -> SharedSuggestionProvider.suggest(suggestions(c.getSource(), action), b))
                .executes(c -> run(c, action, StringArgumentType.getString(c, "name"))));
    }

    private static Stream<String> suggestions(CommandSourceStack source, TeamAction action) {
        return switch (action) {
            case COLOR -> Arrays.stream(FlagColor.values()).map(FlagColor::getSerializedName);
            case INVITE, KICK, PROMOTE, DEMOTE, TRANSFER, ACCEPT_JOIN, DENY_JOIN ->
                    source.getServer().getPlayerList().getPlayers().stream().map(p -> p.getGameProfile().getName());
            case CREATE -> Stream.empty();
            default -> TeamSavedData.get(source.getServer()).teams.values().stream().map(t -> t.name);
        };
    }

    private static int run(CommandContext<CommandSourceStack> c, TeamAction action, String arg)
            throws CommandSyntaxException {
        ServerPlayer player = c.getSource().getPlayerOrException();
        String value = arg;
        // Дії над учасниками очікують UUID: знаходимо його за іменем (працює і для офлайн).
        if (action == TeamAction.KICK || action == TeamAction.PROMOTE || action == TeamAction.DEMOTE
                || action == TeamAction.TRANSFER || action == TeamAction.ACCEPT_JOIN || action == TeamAction.DENY_JOIN) {
            Team t = TeamSavedData.get(player.server).teamOf(player.getUUID());
            if (t != null) {
                for (var e : t.names.entrySet()) {
                    UUID id = e.getKey();
                    if (e.getValue().equalsIgnoreCase(arg)) value = id.toString();
                }
            }
        }
        return TeamManager.perform(player, action, value) ? 1 : 0;
    }
}
