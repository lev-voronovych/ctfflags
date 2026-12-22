package ua.ctfflags;

import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkEvent;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.network.simple.SimpleChannel;
import ua.ctfflags.client.ClientHandlers;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.Supplier;

public final class Network {
    private static final String VERSION = "1";
    public static final SimpleChannel CHANNEL = NetworkRegistry.newSimpleChannel(
            new ResourceLocation(CtfFlags.ID, "main"), () -> VERSION, VERSION::equals, VERSION::equals);

    private Network() {}

    public record Entry(String key, String name, boolean declared, boolean declaredBack) {}
    public record OpenSetup(BlockPos pos, String name, int color, int radius, boolean initial, List<Entry> entries) {}
    public record SaveSetup(BlockPos pos, String name, int color, List<String> added, List<String> removed) {}
    public record CancelSetup(BlockPos pos) {}
    public record Hud(boolean visible, String name, String owner, int percent, int color, String state) {
        public static Hud hidden() { return new Hud(false, "", "", 0, 0, "held"); }
    }

    public static void register() {
        CHANNEL.registerMessage(0, OpenSetup.class, (m, b) -> {
            b.writeBlockPos(m.pos);
            b.writeUtf(m.name);
            b.writeVarInt(m.color);
            b.writeVarInt(m.radius);
            b.writeBoolean(m.initial);
            b.writeCollection(m.entries, (buf, e) -> {
                buf.writeUtf(e.key);
                buf.writeUtf(e.name);
                buf.writeBoolean(e.declared);
                buf.writeBoolean(e.declaredBack);
            });
        }, b -> new OpenSetup(b.readBlockPos(), b.readUtf(), b.readVarInt(), b.readVarInt(), b.readBoolean(),
                b.readList(buf -> new Entry(buf.readUtf(), buf.readUtf(), buf.readBoolean(), buf.readBoolean()))),
                (m, ctx) -> {
                    ctx.get().enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
                            () -> () -> ClientHandlers.openSetup(m)));
                    ctx.get().setPacketHandled(true);
                }, Optional.of(NetworkDirection.PLAY_TO_CLIENT));

        CHANNEL.registerMessage(1, SaveSetup.class, (m, b) -> {
            b.writeBlockPos(m.pos);
            b.writeUtf(m.name, 64);
            b.writeVarInt(m.color);
            b.writeCollection(m.added, FriendlyByteBuf::writeUtf);
            b.writeCollection(m.removed, FriendlyByteBuf::writeUtf);
        }, b -> new SaveSetup(b.readBlockPos(), b.readUtf(64), b.readVarInt(),
                b.readList(FriendlyByteBuf::readUtf), b.readList(FriendlyByteBuf::readUtf)),
                Network::handleSave, Optional.of(NetworkDirection.PLAY_TO_SERVER));

        CHANNEL.registerMessage(2, CancelSetup.class, (m, b) -> b.writeBlockPos(m.pos),
                b -> new CancelSetup(b.readBlockPos()),
                Network::handleCancel, Optional.of(NetworkDirection.PLAY_TO_SERVER));

        CHANNEL.registerMessage(3, Hud.class, (m, b) -> {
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

    public static void send(ServerPlayer player, Object message) {
        CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), message);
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
            if (flag == null) return;
            String name = m.name.replace("§", "").trim();
            if (!name.isEmpty()) flag.name = name.length() > 32 ? name.substring(0, 32) : name;
            flag.color = FlagColor.byId(m.color);
            flag.configured = true;
            FlagSavedData data = FlagSavedData.get(player.server);
            List<String> known = new ArrayList<>();
            Teams.get().all(player.server).forEach(t -> known.add(t.key()));
            m.added.stream().filter(known::contains).forEach(k -> data.declare(flag.owner, k, true));
            m.removed.forEach(k -> data.declare(flag.owner, k, false));
            data.setDirty();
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
            player.serverLevel().removeBlock(m.pos, false);
            if (!player.isCreative()) {
                ItemStack stack = new ItemStack(CtfFlags.FLAG_ITEM.get());
                if (!player.getInventory().add(stack)) player.drop(stack, false);
            }
        });
        ctx.get().setPacketHandled(true);
    }
}
