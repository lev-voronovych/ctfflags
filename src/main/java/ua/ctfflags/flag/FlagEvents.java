package ua.ctfflags.flag;

import ua.ctfflags.CtfFlags;
import ua.ctfflags.config.*;
import ua.ctfflags.team.*;
import ua.ctfflags.alliance.*;
import ua.ctfflags.network.*;


import net.minecraft.core.GlobalPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.level.BlockEvent;
import net.minecraftforge.event.server.ServerStartingEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;

public final class FlagEvents {
    private static int ticks;

    private FlagEvents() {}

    @SubscribeEvent
    public static void onStart(ServerStartingEvent event) {
        FlagsConfig.load();
        CaptureLogic.reset();
    }

    @SubscribeEvent
    public static void onTick(TickEvent.ServerTickEvent event) {
        if (event.phase == TickEvent.Phase.END && ++ticks % CaptureLogic.INTERVAL == 0) {
            CaptureLogic.tick(event.getServer());
        }
    }

    @SubscribeEvent
    public static void onCommands(RegisterCommandsEvent event) {
        FlagCommands.register(event.getDispatcher());
        TeamCommands.register(event.getDispatcher());
    }

    /**
     * Зламати можна лише захоплений прапор і лише його новим власникам.
     * LOWEST: якщо інший мод уже заборонив, нічого не робимо.
     */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onBreak(BlockEvent.BreakEvent event) {
        if (!event.getState().is(CtfFlags.FLAG.get())) return;
        if (!(event.getLevel() instanceof ServerLevel level) || !(event.getPlayer() instanceof ServerPlayer player)) return;
        FlagSavedData data = FlagSavedData.get(level.getServer());
        GlobalPos key = GlobalPos.of(level.dimension(), event.getPos());
        Flag flag = data.flags.get(key);
        if (flag == null) return;
        TeamProvider.TeamInfo team = Teams.get().teamOf(player);
        if (team == null || !team.key().equals(flag.owner) || !FlagManager.breakable(flag)) {
            event.setCanceled(true);
            player.displayClientMessage(Component.translatable("ctfflags.error.break"), true);
            return;
        }
        data.flags.remove(key);
        data.setDirty();
        if (!player.isCreative()) {
            Block.popResource(level, event.getPos(), new ItemStack(CtfFlags.FLAG_ITEM.get()));
        }
    }
}
