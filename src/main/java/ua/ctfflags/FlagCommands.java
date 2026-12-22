package ua.ctfflags;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.commands.arguments.coordinates.BlockPosArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;

import java.util.Comparator;

public final class FlagCommands {
    private FlagCommands() {}

    public static void register(CommandDispatcher<CommandSourceStack> d) {
        d.register(Commands.literal("flags")
                .executes(c -> list(c, false))
                .then(Commands.literal("list").requires(s -> s.hasPermission(2))
                        .executes(c -> list(c, true)))
                .then(Commands.literal("remove").requires(s -> s.hasPermission(2))
                        .then(Commands.argument("pos", BlockPosArgument.blockPos()).executes(FlagCommands::remove)))
                .then(Commands.literal("give").requires(s -> s.hasPermission(2))
                        .then(Commands.argument("player", EntityArgument.player())
                                .executes(c -> give(c, 1))
                                .then(Commands.argument("count", IntegerArgumentType.integer(1, 64))
                                        .executes(c -> give(c, IntegerArgumentType.getInteger(c, "count"))))))
                .then(Commands.literal("radius").requires(s -> s.hasPermission(2))
                        .then(Commands.argument("pos", BlockPosArgument.blockPos())
                                .then(Commands.argument("radius", IntegerArgumentType.integer(3, 128))
                                        .executes(FlagCommands::radius))))
                .then(Commands.literal("reload").requires(s -> s.hasPermission(2))
                        .executes(c -> {
                            FlagsConfig.load();
                            c.getSource().sendSuccess(() -> Component.translatable("ctfflags.cmd.reloaded"), true);
                            return 1;
                        }))
                // Доступно всім гравцям: потрібно, щоб підтвердити союз без власного прапора.
                .then(Commands.literal("ally")
                        .then(ally("add", true))
                        .then(ally("remove", false))));
    }

    private static com.mojang.brigadier.builder.LiteralArgumentBuilder<CommandSourceStack> ally(String word, boolean add) {
        return Commands.literal(word).then(Commands.argument("name", StringArgumentType.greedyString())
                .suggests((c, b) -> SharedSuggestionProvider.suggest(
                        Teams.get().all(c.getSource().getServer()).stream().map(TeamProvider.TeamInfo::name), b))
                .executes(c -> setAlly(c, add)));
    }

    private static int setAlly(CommandContext<CommandSourceStack> c, boolean add) throws CommandSyntaxException {
        ServerPlayer player = c.getSource().getPlayerOrException();
        String wanted = StringArgumentType.getString(c, "name");
        String mine = Teams.get().teamOf(player).key();
        for (TeamProvider.TeamInfo t : Teams.get().all(player.server)) {
            if (!t.name().equalsIgnoreCase(wanted) || t.key().equals(mine)) continue;
            FlagSavedData data = FlagSavedData.get(player.server);
            data.declare(mine, t.key(), add);
            String key = !add ? "ctfflags.cmd.ally_removed"
                    : data.allied(mine, t.key()) ? "ctfflags.cmd.ally_active" : "ctfflags.cmd.ally_pending";
            c.getSource().sendSuccess(() -> Component.translatable(key, t.name()), false);
            return 1;
        }
        c.getSource().sendFailure(Component.translatable("ctfflags.cmd.no_team", wanted));
        return 0;
    }

    private static int list(CommandContext<CommandSourceStack> c, boolean byOwner) {
        CommandSourceStack source = c.getSource();
        var flags = FlagSavedData.get(source.getServer()).flags.values().stream();
        if (byOwner) flags = flags.sorted(Comparator.comparing((Flag f) -> f.owner));
        var list = flags.toList();
        if (list.isEmpty()) {
            source.sendSuccess(() -> Component.translatable("ctfflags.cmd.empty"), false);
            return 0;
        }
        for (Flag f : list) {
            BlockPos p = f.pos.pos();
            String owner = Teams.name(source.getServer(), f.owner);
            String where = p.getX() + " " + p.getY() + " " + p.getZ() + " (" + f.pos.dimension().location() + ")";
            String line = byOwner
                    ? owner + " → " + f.name + " [r=" + f.radius + "] " + where
                    : f.name + " | " + owner + " | " + where + " | " + (int) f.progress + "%";
            source.sendSuccess(() -> Component.literal(line).withStyle(f.color.chat), false);
        }
        return list.size();
    }

    private static Flag find(CommandContext<CommandSourceStack> c) {
        BlockPos pos = BlockPosArgument.getBlockPos(c, "pos");
        Flag flag = FlagSavedData.get(c.getSource().getServer()).flags
                .get(GlobalPos.of(c.getSource().getLevel().dimension(), pos));
        if (flag == null) c.getSource().sendFailure(Component.translatable("ctfflags.cmd.not_found"));
        return flag;
    }

    private static int remove(CommandContext<CommandSourceStack> c) {
        Flag flag = find(c);
        if (flag == null) return 0;
        FlagSavedData data = FlagSavedData.get(c.getSource().getServer());
        c.getSource().getLevel().removeBlock(flag.pos.pos(), false);
        data.flags.remove(flag.pos);
        data.setDirty();
        c.getSource().sendSuccess(() -> Component.translatable("ctfflags.cmd.removed", flag.name), true);
        return 1;
    }

    private static int radius(CommandContext<CommandSourceStack> c) {
        Flag flag = find(c);
        if (flag == null) return 0;
        flag.radius = Math.min(FlagsConfig.maxRadius, IntegerArgumentType.getInteger(c, "radius"));
        FlagSavedData.get(c.getSource().getServer()).setDirty();
        FlagManager.sync(c.getSource().getLevel(), flag);
        c.getSource().sendSuccess(() -> Component.translatable("ctfflags.cmd.radius", flag.name, flag.radius), true);
        return 1;
    }

    private static int give(CommandContext<CommandSourceStack> c, int count) throws CommandSyntaxException {
        ServerPlayer player = EntityArgument.getPlayer(c, "player");
        ItemStack stack = new ItemStack(CtfFlags.FLAG_ITEM.get(), count);
        if (!player.getInventory().add(stack)) player.drop(stack, false);
        c.getSource().sendSuccess(() -> Component.translatable("ctfflags.cmd.given",
                count, player.getDisplayName()), true);
        return count;
    }
}
