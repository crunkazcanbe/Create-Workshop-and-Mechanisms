package com.pride.workshop;

import net.minecraft.block.Block;
import net.minecraft.block.ITileEntityProvider;
import net.minecraft.block.SoundType;
import net.minecraft.block.material.MapColor;
import net.minecraft.block.material.Material;
import net.minecraft.block.state.IBlockState;
import net.minecraft.client.util.ITooltipFlag;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.text.TextFormatting;
import net.minecraft.world.World;
import nl.melonstudios.create.block.BlockEncasedShaftBase;
import nl.melonstudios.create.block.BlockKineticDirectionalBase;
import nl.melonstudios.create.kinetics.KineticNetwork;
import nl.melonstudios.create.kinetics.KineticPropagator;
import nl.melonstudios.create.tileentity.TileEntityKinetic;
import nl.melonstudios.create.tileentity.TileEntityKineticGeneratorBase;
import nl.melonstudios.create.tileentity.TileEntitySplitShaftBase;
import nl.melonstudios.create.util.interfaces.IRotate;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;

/**
 * Differential: two shafts meet on one axis (A and B), the cage between them turns the third shaft. Sum mode gives
 * A + B, Difference mode A - B (wrench the casing). The two input lines stay separate networks; the output is its
 * own network, and whatever it drives loads A and B in proportion to their speeds (Create Legacy+'s outside-load hook).
 * Planetary Gearset: sun, planets and ring in one casing; the wrench picks which member the band holds: ring
 * (4:1 reduction), sun (4:3) or carrier (2:1 reverse). Redstone locks the set solid: 1:1.
 */
public final class Gears {
    private Gears() { }

    static final int SUM = 0, DIFF = 1;

    /** the two input faces: across the output, on the other horizontal axis (X for an up/down output) */
    static EnumFacing.Axis inAxis(EnumFacing out) {
        return out.getAxis() == EnumFacing.Axis.Y ? EnumFacing.Axis.X : out.rotateY().getAxis();
    }

    public static class DiffBlock extends BlockKineticDirectionalBase implements ITileEntityProvider {
        public DiffBlock() { super(Material.IRON, MapColor.YELLOW); this.setHardness(2.5F); this.setSoundType(SoundType.METAL); }
        @Override public boolean hasShaftTowards(World w, BlockPos p, IBlockState s, EnumFacing side) { return side == s.getValue(FACING); }
        @Override public EnumFacing.Axis getRotationAxis(IBlockState s) { return s.getValue(FACING).getAxis(); }
        @Nullable @Override public TileEntity createNewTileEntity(World w, int meta) { return new DiffTE(); }

        @Override
        public IBlockState getStateForPlacement(World w, BlockPos pos, EnumFacing side, float hx, float hy, float hz, int meta, EntityLivingBase placer, EnumHand hand) {
            return this.getDefaultState().withProperty(FACING, placer.isSneaking() ? side.getOpposite() : side);
        }

        @Override
        public boolean onWrenched(World w, BlockPos pos, IBlockState s, EnumFacing side, float hx, float hy, float hz) {
            TileEntity te = w.getTileEntity(pos);
            if (!(te instanceof DiffTE)) return false;
            if (!w.isRemote) {
                DiffTE d = (DiffTE) te;
                d.mode = 1 - d.mode;
                d.next = 0;
                d.sync();
                Ws.say(w, pos, "Differential: " + (d.mode == SUM ? "Sum (A + B)" : "Difference (A - B)"));
            }
            return true;
        }

        @Override
        public void breakBlock(World w, BlockPos pos, IBlockState s) {
            TileEntity te = w.getTileEntity(pos);
            if (te instanceof DiffTE) ((DiffTE) te).dropLoads();
            super.breakBlock(w, pos, s);
        }

        @Override
        public List<String> getGoggleInfo(World w, BlockPos pos, IBlockState s) {
            List<String> l = new ArrayList<>(super.getGoggleInfo(w, pos, s));
            TileEntity te = w.getTileEntity(pos);
            if (te instanceof DiffTE) {
                DiffTE d = (DiffTE) te;
                l.add(TextFormatting.GRAY + "Differential " + TextFormatting.DARK_GRAY + (d.mode == SUM ? "(Sum)" : "(Difference)"));
                l.add(TextFormatting.GRAY + " Input A: " + TextFormatting.AQUA + Math.round(d.a) + " RPM" + TextFormatting.GRAY + "   B: " + TextFormatting.AQUA + Math.round(d.b) + " RPM");
                l.add(TextFormatting.GRAY + " Output: " + TextFormatting.AQUA + Math.round(d.out) + " RPM");
                if (d.out != 0) l.add(TextFormatting.GRAY + " Can drive: " + TextFormatting.AQUA + (d.cap >= 1e6F ? "any load" : Math.round(d.cap) + " SU"));
            }
            return l;
        }

        @Override
        public void addInformation(ItemStack st, @Nullable World w, List<String> tip, ITooltipFlag f) {
            super.addInformation(st, w, tip, f);
            tip.add(TextFormatting.GRAY + "Two shafts in from the sides (A and B, one axis),");
            tip.add(TextFormatting.GRAY + "one out of the front. Sum: A + B. Wrench: A - B.");
            tip.add(TextFormatting.GRAY + "The load on the output is shared by A and B.");
        }
    }

    public static class DiffTE extends TileEntityKineticGeneratorBase {
        public int mode = SUM;
        public float a, b, out, cap;
        int next;
        private final float[] loads = new float[2];

        EnumFacing out() { IBlockState s = this.getState(); return s.getPropertyKeys().contains(BlockKineticDirectionalBase.FACING) ? s.getValue(BlockKineticDirectionalBase.FACING) : EnumFacing.UP; }
        /** input A (negative end of the input axis) or B (positive end) */
        public EnumFacing inSide(boolean b) { return EnumFacing.getFacingFromAxis(b ? EnumFacing.AxisDirection.POSITIVE : EnumFacing.AxisDirection.NEGATIVE, inAxis(this.out())); }

        @Nullable
        TileEntityKinetic input(boolean b) {
            EnumFacing side = this.inSide(b);
            BlockPos p = this.pos.offset(side);
            TileEntity te = this.world.getTileEntity(p);
            IBlockState s = this.world.getBlockState(p);
            if (!(te instanceof TileEntityKinetic) || !(s.getBlock() instanceof IRotate) || !((IRotate) s.getBlock()).hasShaftTowards(this.world, p, s, side.getOpposite())) return null;
            return (TileEntityKinetic) te;
        }

        @Override public float getGeneratedSpeed() { return this.out; }

        /** SU per RPM the output offers: what A and B have spare, split by their speeds */
        @Override
        public float calculateCapacity() {
            float c = this.out == 0 ? 0 : Math.min(this.cap, 1e6F) / Math.abs(this.out);
            return this.lastCapacityProvided = c;
        }

        @Override public float calculateImpact() { return this.lastStressApplied = 0; }

        @Override
        public void tick() {
            super.tick();
            if (this.world.isRemote) return;
            if (--this.next > 0) return;
            this.next = 10;
            TileEntityKinetic ia = this.input(false), ib = this.input(true);
            float na = ia == null ? 0 : ia.getSpeed(), nb = ib == null ? 0 : ib.getSpeed();
            float o = Math.max(-256, Math.min(256, this.mode == SUM ? na + nb : na - nb));
            // what each input has spare (its own share of our load added back), and the load it takes in proportion to speed
            float sum = Math.abs(na) + Math.abs(nb), c = Float.MAX_VALUE, s = this.out != 0 ? this.stress : 0;
            TileEntityKinetic[] in = {ia, ib};
            float[] v = {na, nb};
            for (int i = 0; i < 2; i++) {
                if (in[i] == null || v[i] == 0) continue;
                float free = in[i].capacity - in[i].stress + this.loads[i];
                c = Math.min(c, Math.max(0, free) * sum / Math.abs(v[i]));
            }
            if (c == Float.MAX_VALUE) c = 0;
            for (int i = 0; i < 2; i++) this.load(in[i], i, sum == 0 ? 0 : s * Math.abs(v[i]) / sum);
            boolean changed = o != this.out || Math.abs(c - this.cap) > 0.5F;
            this.a = na; this.b = nb; this.cap = c;
            if (o != this.out) { this.out = o; this.updateGeneratedRotation(); }
            else if (changed && this.hasNetwork() && this.out != 0) this.notifyStressCapacityChange(this.calculateCapacity());
            if (changed) this.sync();
        }

        private void load(@Nullable TileEntityKinetic te, int i, float su) {
            if (te == null || !te.hasNetwork()) { this.loads[i] = 0; return; }
            this.loads[i] = su;
            te.getOrCreateNetwork().setExternalLoad(this.pos.toLong(), su, this.world.getTotalWorldTime());
        }

        void dropLoads() {
            if (this.world == null || this.world.isRemote) return;
            for (int i = 0; i < 2; i++) { TileEntityKinetic te = this.input(i == 1); if (te != null && te.hasNetwork()) te.getOrCreateNetwork().setExternalLoad(this.pos.toLong(), 0, 0); }
        }

        @Override
        public NBTTagCompound writeToNBT(NBTTagCompound n) {
            super.writeToNBT(n);
            n.setInteger("Mode", this.mode); n.setFloat("A", this.a); n.setFloat("B", this.b); n.setFloat("Out", this.out); n.setFloat("Cap", this.cap);
            return n;
        }

        @Override
        public void readFromNBT(NBTTagCompound n) {
            super.readFromNBT(n);
            this.mode = n.getInteger("Mode"); this.a = n.getFloat("A"); this.b = n.getFloat("B"); this.out = n.getFloat("Out"); this.cap = n.getFloat("Cap");
        }

        @Override
        public void writePacket(com.melonstudios.melonlib.network.TrackedByteBuf buf) throws java.io.IOException {
            super.writePacket(buf);
            buf.writeByte(this.mode); buf.writeFloat(this.a); buf.writeFloat(this.b); buf.writeFloat(this.out); buf.writeFloat(this.cap);
        }

        @Override
        public void readPacket(io.netty.buffer.ByteBuf buf) throws java.io.IOException {
            super.readPacket(buf);
            this.mode = buf.readByte(); this.a = buf.readFloat(); this.b = buf.readFloat(); this.out = buf.readFloat(); this.cap = buf.readFloat();
        }
    }

    // ================================================================== planetary gearset
    /** ratio by held member: ring (sun in, carrier out), sun (ring in, carrier out), carrier (sun in, ring out, reversed). Dyadic on purpose (see Heavy Machinery's CVT notes) */
    static final float[] RATIO = {0.25F, 0.75F, -0.5F};
    static final String[] HELD = {"Ring held: 4:1 reduction", "Sun held: 4:3 reduction", "Carrier held: 2:1 reverse"};

    public static class PlanetBlock extends BlockEncasedShaftBase implements ITileEntityProvider {
        public PlanetBlock() { super(MapColor.STONE, SoundType.METAL); this.setHardness(2F); }
        @Nullable @Override public TileEntity createNewTileEntity(World w, int meta) { return new PlanetTE(); }

        @Override
        public void neighborChanged(IBlockState s, World w, BlockPos pos, Block b, BlockPos from) {
            TileEntity te = w.getTileEntity(pos);
            if (!w.isRemote && te instanceof PlanetTE) ((PlanetTE) te).locked = w.isBlockPowered(pos);
        }

        @Override
        public boolean onWrenched(World w, BlockPos pos, IBlockState s, EnumFacing side, float hx, float hy, float hz) {
            TileEntity te = w.getTileEntity(pos);
            if (!(te instanceof PlanetTE) || side.getAxis() == s.getValue(AXIS)) return super.onWrenched(w, pos, s, side, hx, hy, hz);
            if (!w.isRemote) {
                PlanetTE t = (PlanetTE) te;
                t.held = (t.held + 1) % RATIO.length;
                Ws.say(w, pos, "Planetary Gearset: " + HELD[t.held]);
            }
            return true;
        }

        @Override
        public List<String> getGoggleInfo(World w, BlockPos pos, IBlockState s) {
            List<String> l = new ArrayList<>(super.getGoggleInfo(w, pos, s));
            TileEntity te = w.getTileEntity(pos);
            if (te instanceof PlanetTE) {
                PlanetTE t = (PlanetTE) te;
                l.add(TextFormatting.GRAY + "Planetary Gearset");
                l.add(TextFormatting.GRAY + " " + (t.applied == 1 ? TextFormatting.GOLD + "Locked solid (redstone): 1:1" : TextFormatting.AQUA + HELD[t.held]));
                l.add(TextFormatting.GRAY + " Output: " + TextFormatting.AQUA + Math.round(Math.abs(t.getSpeed() * t.applied)) + " RPM" + (t.applied < 0 ? " reversed" : ""));
            }
            return l;
        }

        @Override
        public void addInformation(ItemStack st, @Nullable World w, List<String> tip, ITooltipFlag f) {
            super.addInformation(st, w, tip, f);
            tip.add(TextFormatting.GRAY + "Sun, planets and ring in one casing. Wrench the side");
            tip.add(TextFormatting.GRAY + "to choose the held member: 4:1, 4:3, or 2:1 reverse.");
            tip.add(TextFormatting.GRAY + "Redstone locks the set: straight through, 1:1.");
        }
    }

    public static class PlanetTE extends TileEntitySplitShaftBase {
        public int held;
        public boolean locked;
        /** ratio in use right now (changed at most every 15 ticks, Create's sequenced-gearshift relink) */
        public float applied = RATIO[0];
        private int t;
        private boolean reattach;

        @Override
        public float getRotationSpeedModifier(EnumFacing side) {
            if (!this.hasSource() || side == this.getSourceFacing()) return 1;
            return this.applied;
        }

        @Override
        public void tick() {
            super.tick();
            if (this.world.isRemote) return;
            if (this.reattach) { this.reattach = false; KineticPropagator.handleAdded(this.world, this.pos, this); }
            if (++this.t % 15 != 0) return;
            this.locked = this.world.isBlockPowered(this.pos);
            float want = this.locked ? 1 : RATIO[this.held];
            if (want == this.applied) return;
            this.applied = want;
            KineticPropagator.handleRemoved(this.world, this.pos, this);
            this.reattach = true;
            this.sync();
        }

        @Override
        public NBTTagCompound writeToNBT(NBTTagCompound n) { super.writeToNBT(n); n.setInteger("Held", this.held); n.setBoolean("Locked", this.locked); n.setFloat("Applied", this.applied); return n; }
        @Override
        public void readFromNBT(NBTTagCompound n) { super.readFromNBT(n); this.held = n.getInteger("Held") % RATIO.length; this.locked = n.getBoolean("Locked"); this.applied = n.hasKey("Applied") ? n.getFloat("Applied") : RATIO[0]; }
        @Override
        public void writePacket(com.melonstudios.melonlib.network.TrackedByteBuf buf) throws java.io.IOException { super.writePacket(buf); buf.writeByte(this.held); buf.writeBoolean(this.locked); buf.writeFloat(this.applied); }
        @Override
        public void readPacket(io.netty.buffer.ByteBuf buf) throws java.io.IOException { super.readPacket(buf); this.held = buf.readByte(); this.locked = buf.readBoolean(); this.applied = buf.readFloat(); }
    }
}
