package com.pride.workshop;

import com.melonstudios.melonlib.network.TrackedByteBuf;
import io.netty.buffer.ByteBuf;
import net.minecraft.block.Block;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.CompressedStreamTools;
import net.minecraft.nbt.NBTSizeTracker;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.text.TextComponentString;
import net.minecraft.util.text.TextFormatting;
import net.minecraft.world.World;
import net.minecraftforge.items.CapabilityItemHandler;
import net.minecraftforge.items.IItemHandler;
import net.minecraftforge.items.ItemHandlerHelper;
import nl.melonstudios.create.tileentity.TileEntityKinetic;
import nl.melonstudios.create.tileentity.TileEntityOptimizedBase;

import java.io.*;

/** shared bits: synced tile entities (one NBT tag over the wire), messages, item hand-off */
public final class Ws {
    private Ws() { }

    static void putTag(TrackedByteBuf b, NBTTagCompound n) throws IOException {
        ByteArrayOutputStream o = new ByteArrayOutputStream();
        CompressedStreamTools.write(n, new DataOutputStream(o));
        byte[] a = o.toByteArray();
        b.writeInt(a.length);
        b.writeBytes(a);
    }

    static NBTTagCompound getTag(ByteBuf b) throws IOException {
        byte[] a = new byte[b.readInt()];
        b.readBytes(a);
        return CompressedStreamTools.read(new DataInputStream(new ByteArrayInputStream(a)), NBTSizeTracker.INFINITE);
    }

    /** status-bar message to the nearest player (wrench / scroll feedback, like Create's) */
    static void say(World w, BlockPos pos, String text) {
        if (w.isRemote) return;
        EntityPlayer p = w.getClosestPlayer(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, 8, false);
        if (p != null) p.sendStatusMessage(new TextComponentString(TextFormatting.GOLD + text), true);
    }

    /** into the inventory on that side, else dropped there; returns nothing (what does not fit is spilled) */
    static void output(World w, BlockPos at, EnumFacing from, ItemStack st) {
        if (st.isEmpty()) return;
        TileEntity te = w.getTileEntity(at);
        if (te != null && te.hasCapability(CapabilityItemHandler.ITEM_HANDLER_CAPABILITY, from)) {
            IItemHandler h = te.getCapability(CapabilityItemHandler.ITEM_HANDLER_CAPABILITY, from);
            if (h != null) st = ItemHandlerHelper.insertItemStacked(h, st, false);
        }
        if (st.isEmpty()) return;
        EntityItem e = new EntityItem(w, at.getX() + 0.5, at.getY() + 0.6, at.getZ() + 0.5, st);
        e.motionX = e.motionY = e.motionZ = 0;
        w.spawnEntity(e);
    }

    /** an inventory tag without its saved size (the handler keeps its own slot count) */
    static NBTTagCompound noSize(NBTTagCompound t) { t.removeTag("Size"); return t; }

    static boolean is(World w, BlockPos p, Block b) { return w.getBlockState(p).getBlock() == b; }

    /** horizontal kinetic block with meta (Create Legacy+'s base leaves it to subclasses) */
    public abstract static class HBlock extends nl.melonstudios.create.block.BlockKineticHorizontalBase {
        public HBlock(net.minecraft.block.material.Material m, net.minecraft.block.material.MapColor c) { super(m, c); }
        @Override public int getMetaFromState(IBlockState s) { return s.getValue(FACING).getHorizontalIndex(); }
        @Override public IBlockState getStateFromMeta(int m) { return this.getDefaultState().withProperty(FACING, EnumFacing.getHorizontal(m & 3)); }
    }

    /** non-kinetic synced tile: save() / load() go to disk and to the client */
    public abstract static class SyncTE extends TileEntityOptimizedBase {
        abstract void save(NBTTagCompound n);
        abstract void load(NBTTagCompound n);
        @Override public void tickLazy() { }
        @Override public NBTTagCompound writeToNBT(NBTTagCompound n) { super.writeToNBT(n); this.save(n); return n; }
        @Override public void readFromNBT(NBTTagCompound n) { super.readFromNBT(n); this.load(n); }
        @Override public void writePacket(TrackedByteBuf buf) throws IOException { NBTTagCompound n = new NBTTagCompound(); this.save(n); putTag(buf, n); }
        @Override public void readPacket(ByteBuf buf) throws IOException { this.load(getTag(buf)); }
        IBlockState st() { return this.world == null ? this.getState() : this.world.getBlockState(this.pos); }
    }

    /** kinetic tile with extra synced state */
    public abstract static class KinTE extends TileEntityKinetic {
        abstract void save(NBTTagCompound n);
        abstract void load(NBTTagCompound n);
        @Override public NBTTagCompound writeToNBT(NBTTagCompound n) { super.writeToNBT(n); this.save(n); return n; }
        @Override public void readFromNBT(NBTTagCompound n) { super.readFromNBT(n); this.load(n); }
        @Override public void writePacket(TrackedByteBuf buf) throws IOException { super.writePacket(buf); NBTTagCompound n = new NBTTagCompound(); this.save(n); putTag(buf, n); }
        @Override public void readPacket(ByteBuf buf) throws IOException { super.readPacket(buf); this.load(getTag(buf)); }
        float rpm() { return Math.abs(this.getSpeed()); }
    }
}
