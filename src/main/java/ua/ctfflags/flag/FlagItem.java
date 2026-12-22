package ua.ctfflags.flag;

import ua.ctfflags.CtfFlags;
import ua.ctfflags.config.*;
import ua.ctfflags.team.*;
import ua.ctfflags.alliance.*;
import ua.ctfflags.network.*;


import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.block.Block;

public class FlagItem extends BlockItem {
    public FlagItem(Block block, Properties properties) { super(block, properties); }

    @Override
    public InteractionResult place(BlockPlaceContext context) {
        if (context.getPlayer() instanceof ServerPlayer player) {
            String error = check(player, context.getClickedPos());
            if (error != null) {
                player.displayClientMessage(Component.translatable(error), true);
                player.inventoryMenu.sendAllDataToRemote();
                return InteractionResult.FAIL;
            }
        }
        return super.place(context);
    }

    private static String check(ServerPlayer player, BlockPos pos) {
        String dim = player.level().dimension().location().toString();
        if (!FlagsConfig.dimensionAllowed(dim)) return "ctfflags.error.dimension";
        FlagSavedData data = FlagSavedData.get(player.server);
        TeamProvider.TeamInfo team = Teams.get().teamOf(player);
        if (team == null) return "ctfflags.error.no_team";
        if (data.countOwnedBy(team.key()) >= FlagsConfig.maxFlagsPerTeam) return "ctfflags.error.limit";
        if (!FlagsConfig.allowOverlap) {
            GlobalPos here = GlobalPos.of(player.level().dimension(), pos);
            for (Flag f : data.flags.values()) {
                if (!f.pos.dimension().equals(here.dimension())) continue;
                double dx = f.pos.pos().getX() - pos.getX();
                double dz = f.pos.pos().getZ() - pos.getZ();
                double min = f.radius + FlagsConfig.defaultRadius;
                if (dx * dx + dz * dz < min * min) return "ctfflags.error.overlap";
            }
        }
        return null;
    }
}
