package com.pride.workshop;

import net.minecraft.block.Block;
import net.minecraft.block.ITileEntityProvider;
import net.minecraft.block.SoundType;
import net.minecraft.block.material.MapColor;
import net.minecraft.block.material.Material;
import net.minecraft.block.state.IBlockState;
import net.minecraft.client.util.ITooltipFlag;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.init.SoundEvents;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.SoundCategory;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.text.TextFormatting;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;
import nl.melonstudios.create.block.BlockKineticHorizontalBase;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;

/**
 * Clock Tower: a Clock Movement behind a square of Clock Face blocks (1x1, 3x3, 5x5 or 7x7, the movement behind the
 * middle one). Turned by a shaft in its back, the movement drives the hands to the real (world) time - after a stop
 * they sweep round to catch up - and, on the hour, the chimes play the Westminster quarters and strike the hours.
 * Wrench: chimes Westminster / hours only / silent. Redstone: a pulse on every hour; comparator = the hour (1-12).
 */
public final class ClockTower {
    private ClockTower() { }

    public static final String[] CHIMES = {"Westminster quarters + hours", "Hours only", "Silent"};
    /** Westminster quarters in E major (relative to E), the five changes */
    static final float E = 1F, FS = 1.1225F, GS = 1.2599F, B = 0.7492F;
    static final float[][] CHANGES = {{GS, FS, E, B}, {E, GS, FS, B}, {E, FS, GS, E}, {GS, E, FS, B}, {B, FS, GS, E}};
    /** changes played at quarter 1..4 (4 = the hour) */
    static final int[][] QUARTERS = {{0}, {1, 2}, {3, 4, 0}, {1, 2, 3, 4}};

    public static class FaceBlock extends Block {
        public FaceBlock() { super(Material.ROCK, MapColor.SAND); this.setHardness(1.5F); this.setSoundType(SoundType.STONE); }
    }

    public static class MovementBlock extends Ws.HBlock implements ITileEntityProvider {
        public MovementBlock() { super(Material.IRON, MapColor.YELLOW); this.setHardness(2.5F); this.setSoundType(SoundType.METAL); }
        @Override public boolean hasShaftTowards(World w, BlockPos p, IBlockState s, EnumFacing side) { return side == s.getValue(FACING).getOpposite(); }
        @Override public EnumFacing.Axis getRotationAxis(IBlockState s) { return s.getValue(FACING).getAxis(); }
        @Nullable @Override public TileEntity createNewTileEntity(World w, int meta) { return new MovementTE(); }

        /** the dial faces where you clicked from: place it against the back of the face */
        @Override
        public IBlockState getStateForPlacement(World w, BlockPos pos, EnumFacing side, float hx, float hy, float hz, int meta, EntityLivingBase placer, EnumHand hand) {
            EnumFacing f = side.getAxis().isHorizontal() ? side.getOpposite() : placer.getHorizontalFacing();
            return this.getDefaultState().withProperty(FACING, placer.isSneaking() ? f.getOpposite() : f);
        }

        @Override
        public boolean onWrenched(World w, BlockPos pos, IBlockState s, EnumFacing side, float hx, float hy, float hz) {
            TileEntity te = w.getTileEntity(pos);
            if (!(te instanceof MovementTE)) return false;
            if (!w.isRemote) { MovementTE m = (MovementTE) te; m.chime = (m.chime + 1) % CHIMES.length; m.sync(); Ws.say(w, pos, "Chimes: " + CHIMES[m.chime]); }
            return true;
        }

        @Override public boolean canProvidePower(IBlockState s) { return true; }
        @Override public int getWeakPower(IBlockState s, IBlockAccess w, BlockPos pos, EnumFacing side) { TileEntity te = w.getTileEntity(pos); return te instanceof MovementTE && ((MovementTE) te).pulse > 0 ? 15 : 0; }
        @Override public boolean hasComparatorInputOverride(IBlockState s) { return true; }
        @Override public int getComparatorInputOverride(IBlockState s, World w, BlockPos pos) { TileEntity te = w.getTileEntity(pos); return te instanceof MovementTE ? ((MovementTE) te).hour12() : 0; }

        @Override
        public List<String> getGoggleInfo(World w, BlockPos pos, IBlockState s) {
            List<String> l = new ArrayList<>(super.getGoggleInfo(w, pos, s));
            TileEntity te = w.getTileEntity(pos);
            if (te instanceof MovementTE) {
                MovementTE m = (MovementTE) te;
                l.add(TextFormatting.GRAY + "Clock Movement");
                l.add(TextFormatting.GRAY + " Dial: " + (m.size == 0 ? TextFormatting.RED + "no Clock Face in front" : TextFormatting.AQUA + (m.size + "x" + m.size)));
                l.add(TextFormatting.GRAY + " Shows: " + TextFormatting.AQUA + MovementTE.text(m.shown) + (m.rpm() == 0 ? TextFormatting.GOLD + " (stopped)" : m.synced() ? "" : TextFormatting.GOLD + " (catching up)"));
                l.add(TextFormatting.GRAY + " Chimes: " + TextFormatting.AQUA + CHIMES[m.chime]);
            }
            return l;
        }

        @Override
        public void addInformation(ItemStack st, @Nullable World w, List<String> tip, ITooltipFlag f) {
            super.addInformation(st, w, tip, f);
            tip.add(TextFormatting.GRAY + "Put it behind the middle of a square of Clock Faces");
            tip.add(TextFormatting.GRAY + "(1, 3, 5 or 7 wide). Turning, it keeps the hands on the");
            tip.add(TextFormatting.GRAY + "time and chimes the hours. Wrench: chimes. Shaft in the back.");
        }
    }

    public static class MovementTE extends Ws.KinTE {
        /** hours 0..24 the hands show (client interpolates) */
        public float shown = 12, prevShown = 12;
        public int size, chime, pulse;
        /** chime queue: ticks to next note, index into the melody */
        private final List<float[]> notes = new ArrayList<>();
        private int noteDelay;

        static float worldHour(World w) { return ((w.getWorldTime() + 6000) % 24000) / 1000F; }
        static String text(float h) { int hh = (int) h % 24, mm = (int) ((h - (int) h) * 60); return String.format("%02d:%02d", hh, mm); }
        int hour12() { int h = (int) this.shown % 12; return h == 0 ? 12 : h; }
        boolean synced() { return Math.abs(diff(worldHour(this.world), this.shown)) < 0.02F; }
        static float diff(float target, float now) { float d = (target - now) % 24; if (d < 0) d += 24; return d; }   // forwards only, like a real movement

        EnumFacing f() { IBlockState s = this.getState(); return s.getPropertyKeys().contains(BlockKineticHorizontalBase.FACING) ? s.getValue(BlockKineticHorizontalBase.FACING) : EnumFacing.NORTH; }

        /** the dial's middle block (in front of the movement) */
        public BlockPos centre() { return this.pos.offset(this.f()); }

        int detect() {
            EnumFacing f = this.f(), r = f.rotateY();
            for (int n = 7; n >= 1; n -= 2) {
                boolean ok = true;
                for (int a = -n / 2; a <= n / 2 && ok; a++) for (int b = -n / 2; b <= n / 2 && ok; b++)
                    ok = this.world.getBlockState(this.centre().offset(r, a).up(b)).getBlock() == Workshop.CLOCK_FACE;
                if (ok) return n;
            }
            return 0;
        }

        @Override
        public void tick() {
            super.tick();
            this.prevShown = this.shown;
            if (this.world.getTotalWorldTime() % 20 == 0 || this.size < 0) { int n = this.detect(); if (n != this.size) { this.size = n; if (!this.world.isRemote) this.sync(); } }
            if (this.pulse > 0 && --this.pulse == 0 && !this.world.isRemote) this.world.notifyNeighborsOfStateChange(this.pos, this.getBlockType(), false);
            this.playNotes();
            if (this.rpm() == 0) return;
            float target = worldHour(this.world), d = diff(target, this.shown);
            float before = this.shown;
            if (d > 12) d = 0;                                       // world time went back (sleep / /time): jump, the hands catch up next
            float step = d < 0.02F ? d : Math.min(d, Math.max(0.02F, this.rpm() / 256F * 0.25F));
            this.shown = (this.shown + step) % 24;
            if (this.world.isRemote) { if (d > 12) this.prevShown = this.shown; return; }
            if (d > 12 || Math.abs(diff(target, this.shown)) > 12) { this.shown = target; this.sync(); return; }
            // quarter boundaries crossed
            int q0 = (int) Math.floor(before * 4), q1 = (int) Math.floor((before + step) * 4);
            if (q1 != q0 && d < 0.02F) this.quarter(((q1 % 4) + 4) % 4);
            if (this.world.getTotalWorldTime() % 100 == 0) this.sync();
        }

        /** q = 0 on the hour, 1..3 the quarters past */
        void quarter(int q) {
            if (this.chime == 2 || this.size == 0) return;
            this.notes.clear();
            if (this.chime == 0) for (int c : QUARTERS[q == 0 ? 3 : q - 1]) { for (float p : CHANGES[c]) this.notes.add(new float[]{p, 10, 0}); this.notes.add(new float[]{0, 14, 0}); }
            if (q == 0) {
                for (int i = 0; i < this.hour12(); i++) this.notes.add(new float[]{0.5F, 34, 1});
                this.pulse = 10;
                this.world.notifyNeighborsOfStateChange(this.pos, this.getBlockType(), false);
            }
            this.noteDelay = 0;
        }

        void playNotes() {
            if (this.world.isRemote || this.notes.isEmpty() || --this.noteDelay > 0) return;
            float[] n = this.notes.remove(0);
            this.noteDelay = (int) n[1];
            if (n[0] == 0) return;
            float vol = 1.5F + this.size * 0.5F;
            BlockPos c = this.centre();
            if (n[2] == 1) {   // the hour bell: low, two layers
                this.world.playSound(null, c, SoundEvents.BLOCK_NOTE_BELL, SoundCategory.BLOCKS, vol, 0.5F);
                this.world.playSound(null, c, SoundEvents.BLOCK_ANVIL_LAND, SoundCategory.BLOCKS, 0.08F, 0.5F);
            } else this.world.playSound(null, c, SoundEvents.BLOCK_NOTE_BELL, SoundCategory.BLOCKS, vol * 0.8F, n[0] * 0.75F);
        }

        @Override protected AxisAlignedBB createRenderBoundingBox() { return new AxisAlignedBB(this.pos).grow(4); }

        @Override void save(NBTTagCompound n) { n.setFloat("Shown", this.shown); n.setInteger("Size", this.size); n.setInteger("Chime", this.chime); }
        @Override void load(NBTTagCompound n) { this.shown = n.getFloat("Shown"); this.size = n.getInteger("Size"); this.chime = n.getInteger("Chime") % CHIMES.length; }
    }
}
