package ua.ctfflags.network;

import ua.ctfflags.CtfFlags;
import ua.ctfflags.config.*;
import ua.ctfflags.flag.*;
import ua.ctfflags.team.*;
import ua.ctfflags.alliance.*;
import ua.ctfflags.client.*;


import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkEvent;
import net.minecraftforge.network.simple.SimpleChannel;

import java.util.Optional;
import java.util.function.Supplier;

public final class FlagPackets {
    private FlagPackets() {}

    public record OpenSetup(BlockPos pos, String name, int color, int radius, boolean initial) {}
    public record SaveSetup(BlockPos pos, String name, int color) {}
    public record CancelSetup(BlockPos pos) {}
    public record Hud(boolean visible, String name, String owner, int percent, int color, String state) {
        public static Hud hidden() { return new Hud(false, "", "", 0, 0, "held"); }
    }

    static void register(SimpleChannel channel) {
        channel.registerMessage(0, OpenSetup.class, (m, b) -> {
            b.writeBlockPos(m.pos);
            b.writeUtf(m.name);
            b.writeVarInt(m.color);
            b.writeVarInt(m.radius);
            b.writeBoolean(m.initial);
        }, b -> new OpenSetup(b.readBlockPos(), b.readUtf(), b.readVarInt(), b.readVarInt(), b.readBoolean()),
                (m, ctx) -> {
                    ctx.get().enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
                            () -> () -> ClientHandlers.openSetup(m)));
                    ctx.get().setPacketHandled(true);
                }, Optional.of(NetworkDirection.PLAY_TO_CLIENT));

        channel.registerMessage(1, SaveSetup.class, (m, b) -> {
            b.writeBlockPos(m.pos);
            b.writeUtf(m.name, 64);
            b.writeVarInt(m.color);
        }, b -> new SaveSetup(b.readBlockPos(), b.readUtf(64), b.readVarInt()),
                FlagPackets::handleSave, Optional.of(NetworkDirection.PLAY_TO_SERVER));

        channel.registerMessage(2, CancelSetup.class, (m, b) -> b.writeBlockPos(m.pos),
                b -> new CancelSetup(b.readBlockPos()),
                FlagPackets::handleCancel, Optional.of(NetworkDirection.PLAY_TO_SERVER));

        channel.registerMessage(3, Hud.class, (m, b) -> {
            b.writeBoolean(m.visible);
            b.writeUtf(m.name);
            b.writeUtf(m.owner);
            b.writeVarInt(m.percent);
            b.writeVarInt(m.color);
            b.writeUtf(m.state);
        }, b -> new Hud(b.readBoolean(), b.readUtf(), b.readUtf(), b.readVarInt(), b.readVarInt(), b.readUtf()),
                (m, ctx) -> {
                    ctx.get().enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
                            () -> () -> ClientHandlers.hud(m)));
                    ctx.get().setPacketHandled(true);
                }, Optional.of(NetworkDirection.PLAY_TO_CLIENT));
    }

    /** Сервер не довіряє клієнту: перевіряє відстань і права. */
    private static Flag validate(ServerPlayer player, BlockPos pos) {
        if (player == null || player.distanceToSqr(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5) > 100) return null;
        Flag flag = FlagSavedData.get(player.server).flags.get(GlobalPos.of(player.level().dimension(), pos));
        return flag != null && FlagManager.canManage(player, flag) ? flag : null;
    }

    private static void handleSave(SaveSetup m, Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() -> {
            ServerPlayer player = ctx.get().getSender();
            Flag flag = validate(player, m.pos);
            if (flag == null || m.color < 0 || m.color >= FlagColor.values().length) return;
            String name = m.name.replace("§", "").trim();
            if (!name.isEmpty()) flag.name = name.length() > 32 ? name.substring(0, 32) : name;
            flag.color = FlagColor.byId(m.color);
            TeamProvider.TeamInfo owner = Teams.get().byKey(player.server, flag.owner);
            flag.customColor = owner == null || owner.color() != flag.color;
            flag.configured = true;
            FlagSavedData.get(player.server).setDirty();
            FlagManager.sync(player.serverLevel(), flag);
        });
        ctx.get().setPacketHandled(true);
    }

    /** Скасування першого налаштування знімає прапор і повертає предмет. */
    private static void handleCancel(CancelSetup m, Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() -> {
            ServerPlayer player = ctx.get().getSender();
            Flag flag = validate(player, m.pos);
            if (flag == null || flag.configured || flag.progress > 0) return;
            FlagSavedData data = FlagSavedData.get(player.server);
            data.flags.remove(flag.pos);
            data.setDirty();
            player.serverLevel().removeBlock(m.pos, false);
            if (!player.isCreative()) {
                ItemStack stack = new ItemStack(CtfFlags.FLAG_ITEM.get());
                if (!player.getInventory().add(stack)) player.drop(stack, false);
            }
        });
        ctx.get().setPacketHandled(true);
    }
}
