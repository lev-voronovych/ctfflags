package ua.ctfflags.flag;

import ua.ctfflags.CtfFlags;
import ua.ctfflags.config.*;
import ua.ctfflags.team.*;
import ua.ctfflags.alliance.*;
import ua.ctfflags.network.*;


import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;

import java.util.List;

/** Лише те, що потрібно клієнту для малювання. Джерело істини — FlagSavedData. */
public class FlagBlockEntity extends BlockEntity {
    public String name = "";
    public String ownerName = "";
    public FlagColor color = FlagColor.WHITE;
    public int radius = 8;

    /** Клієнтський кеш клітинок зони: {dx, dy, dz, край(0/1)}. */
    public List<float[]> zoneCache;
    public long zoneCacheTime;

    public FlagBlockEntity(BlockPos pos, BlockState state) {
        super(CtfFlags.FLAG_ENTITY.get(), pos, state);
    }

    @Override
    protected void saveAdditional(CompoundTag tag) {
        super.saveAdditional(tag);
        tag.putString("name", name);
        tag.putString("ownerName", ownerName);
        tag.putInt("color", color.ordinal());
        tag.putInt("radius", radius);
    }

    @Override
    public void load(CompoundTag tag) {
        super.load(tag);
        name = tag.getString("name");
        ownerName = tag.getString("ownerName");
        color = FlagColor.byId(tag.getInt("color"));
        radius = tag.getInt("radius");
        zoneCache = null;
    }

    @Override
    public CompoundTag getUpdateTag() { return saveWithoutMetadata(); }

    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }

    @Override
    public AABB getRenderBoundingBox() { return INFINITE_EXTENT_AABB; }
}
