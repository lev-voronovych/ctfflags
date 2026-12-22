package ua.ctfflags;

import net.minecraft.core.GlobalPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.level.BlockEvent;
import net.minecraftforge.event.server.ServerStartingEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;

public final class ServerEvents {
    private static int ticks;

    private ServerEvents() {}

    @SubscribeEvent
    public static void onStart(ServerStartingEvent event) {
        FlagsConfig.load();
        FlagManager.reset();
    }

    @SubscribeEvent
    public static void onTick(TickEvent.ServerTickEvent event) {
        if (event.phase == TickEvent.Phase.END && ++ticks % FlagManager.INTERVAL == 0) {
            FlagManager.tick(event.getServer());
        }
    }

    @SubscribeEvent
    public static void onCommands(RegisterCommandsEvent event) {
        FlagCommands.register(event.getDispatcher());
    }

    /** Ворог не може зламати прапор замість захоплення. */
    @SubscribeEvent
    public static void onBreak(BlockEvent.BreakEvent event) {
        if (!event.getState().is(CtfFlags.FLAG.get())) return;
        if (!(event.getLevel() instanceof ServerLevel level) || !(event.getPlayer() instanceof ServerPlayer player)) return;
        Flag flag = FlagSavedData.get(level.getServer()).flags.get(GlobalPos.of(level.dimension(), event.getPos()));
        if (flag == null || player.hasPermissions(2)) return;
        if (!FlagManager.canManage(player, flag) || flag.progress > 0) {
            event.setCanceled(true);
            player.displayClientMessage(Component.translatable("ctfflags.error.break"), true);
        }
    }
}
