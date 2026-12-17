package com.pride.workshop;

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
import net.minecraft.tileentity.TileEntityFurnace;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.SoundCategory;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.text.TextFormatting;
import net.minecraft.world.World;
import nl.melonstudios.create.block.BlockBlazeBurner;
import nl.melonstudios.create.block.BlockKineticHorizontalBase;
import nl.melonstudios.create.tileentity.TileEntityBlazeBurner;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;

/**
 * Mechanical Bellows: a crank in the back pumps a leather bellows; the nozzle blows into the block in front of it
 * (or the one below that, for a burner under a basin / kiln / anvil). Needs 16 RPM; faster = more strokes.
 *  - Blaze Burner, kindled: stoked to seething while it blows, burning its fuel four times as fast.
 *  - Furnace (any furnace TileEntityFurnace): smelts twice as fast, burning fuel twice as fast.
 *  - Kiln / Forging Anvil (this add-on): fire and heat faster (they ask {@link #blowing}).
 */
public final class Bellows {
    private Bellows() { }

    public static final float MIN_RPM = 16;

    public static class BellowsBlock extends Ws.HBlock implements ITileEntityProvider {
        public BellowsBlock() { super(Material.WOOD, MapColor.BROWN); this.setHardness(2F); this.setSoundType(SoundType.WOOD); }
        @Override public boolean hasShaftTowards(World w, BlockPos p, IBlockState s, EnumFacing side) { return side == s.getValue(FACING).getOpposite(); }
        @Override public EnumFacing.Axis getRotationAxis(IBlockState s) { return s.getValue(FACING).getAxis(); }
        @Nullable @Override public TileEntity createNewTileEntity(World w, int meta) { return new BellowsTE(); }

        @Override
        public IBlockState getStateForPlacement(World w, BlockPos pos, EnumFacing side, float hx, float hy, float hz, int meta, EntityLivingBase placer, EnumHand hand) {
            return this.getDefaultState().withProperty(FACING, placer.isSneaking() ? placer.getHorizontalFacing().getOpposite() : placer.getHorizontalFacing());
        }

        @Override
        public void breakBlock(World w, BlockPos pos, IBlockState s) {
            TileEntity te = w.getTileEntity(pos);
            if (te instanceof BellowsTE) ((BellowsTE) te).unstoke();
            super.breakBlock(w, pos, s);
        }

        @Override
        public List<String> getGoggleInfo(World w, BlockPos pos, IBlockState s) {
            List<String> l = new ArrayList<>(super.getGoggleInfo(w, pos, s));
            TileEntity te = w.getTileEntity(pos);
            if (te instanceof BellowsTE) {
                BellowsTE b = (BellowsTE) te;
                l.add(TextFormatting.GRAY + "Mechanical Bellows");
                if (b.rpm() < MIN_RPM) l.add(TextFormatting.GOLD + " Needs " + (int) MIN_RPM + " RPM");
                else l.add(TextFormatting.GRAY + " Strokes: " + TextFormatting.AQUA + String.format("%.1f/s", b.rpm() / 32F));
                l.add(TextFormatting.GRAY + " Blowing into: " + TextFormatting.AQUA + (b.targetName.isEmpty() ? "nothing" : b.targetName));
            }
            return l;
        }

        @Override
        public void addInformation(ItemStack st, @Nullable World w, List<String> tip, ITooltipFlag f) {
            super.addInformation(st, w, tip, f);
            tip.add(TextFormatting.GRAY + "Blows air into what is in front of the nozzle");
            tip.add(TextFormatting.GRAY + "(or the block below that). Stokes kindled Blaze Burners");
            tip.add(TextFormatting.GRAY + "to seething, doubles furnace speed, and makes the Kiln");
            tip.add(TextFormatting.GRAY + "and Forging Anvil hotter. Needs 16 RPM, shaft in the back.");
        }
    }

    /** is a working bellows blowing at this block? (nozzle in front of it, or in front of the block above it) */
    public static boolean blowing(World w, BlockPos target) {
        for (EnumFacing f : EnumFacing.HORIZONTALS) for (int up = 0; up < 2; up++) {
            TileEntity te = w.getTileEntity(target.up(up).offset(f));
            if (te instanceof BellowsTE && ((BellowsTE) te).target != null && ((BellowsTE) te).target.equals(target) && ((BellowsTE) te).rpm() >= MIN_RPM) return true;
        }
        return false;
    }

    public static class BellowsTE extends Ws.KinTE {
        /** client + server: pump phase 0..1 (renderer: board height), stroke count for puffs */
        public float phase, prevPhase;
        @Nullable BlockPos target;
        String targetName = "";
        boolean stoking;
        int stokeFuel;

        EnumFacing f() { IBlockState s = this.getState(); return s.getPropertyKeys().contains(BlockKineticHorizontalBase.FACING) ? s.getValue(BlockKineticHorizontalBase.FACING) : EnumFacing.NORTH; }

        @Override
        public void tick() {
            super.tick();
            this.prevPhase = this.phase;
            float r = this.rpm();
            boolean on = r >= MIN_RPM;
            if (on) {
                this.phase += r / 32F / 20F;          // one stroke per 32 RPM per second
                if (this.phase >= 1) { this.phase -= 1; this.prevPhase -= 1; }
            }
            EnumFacing f = this.f();
            if (this.world.isRemote) {
                if (on && this.prevPhase < 0.5F && this.phase >= 0.5F) Workshop.proxy.fx(this.world, Fx.AIR, this.pos.getX() + 0.5 + f.getFrontOffsetX() * 0.7, this.pos.getY() + 0.35, this.pos.getZ() + 0.5 + f.getFrontOffsetZ() * 0.7, f.getFrontOffsetX() * 0.12, 0, f.getFrontOffsetZ() * 0.12);
                return;
            }
            if (on && this.prevPhase < 0.5F && this.phase >= 0.5F)
                this.world.playSound(null, this.pos, SoundEvents.ENTITY_PLAYER_BREATH, SoundCategory.BLOCKS, 0.25F, 0.5F + this.world.rand.nextFloat() * 0.1F);
            if (this.world.getTotalWorldTime() % 10 == 0) this.findTarget();
            if (!on || this.target == null) { this.unstoke(); return; }
            TileEntity te = this.world.getTileEntity(this.target);
            if (te instanceof TileEntityBlazeBurner) this.stoke((TileEntityBlazeBurner) te);
            else this.unstoke();
            if (te instanceof TileEntityFurnace) {
                TileEntityFurnace fu = (TileEntityFurnace) te;
                int burn = fu.getField(0), cook = fu.getField(2), total = fu.getField(3);
                if (burn > 1 && cook > 0 && cook < total - 1) { fu.setField(2, cook + 1); fu.setField(0, burn - 1); }
            }
        }

        void findTarget() {
            EnumFacing f = this.f();
            BlockPos front = this.pos.offset(f);
            BlockPos t = null;
            for (BlockPos p : new BlockPos[]{front, front.down()}) {
                TileEntity te = this.world.getTileEntity(p);
                if (te instanceof TileEntityBlazeBurner || te instanceof TileEntityFurnace || te instanceof Pottery.KilnTE || te instanceof Forge.AnvilTE) { t = p; break; }
            }
            String n = t == null ? "" : this.world.getBlockState(t).getBlock().getLocalizedName();
            if (t == null ? this.target != null : !t.equals(this.target)) { this.unstoke(); this.target = t; }
            if (!n.equals(this.targetName)) { this.targetName = n; this.sync(); }
        }

        /** a kindled burner blown on runs seething: we keep its real fuel aside and burn it 4x as fast */
        void stoke(TileEntityBlazeBurner b) {
            if (b.creative > 0) return;
            int ft = b.fuelTicks;
            if (this.stoking && ft > 7990 && ft <= 8030) this.stokeFuel -= 3;                 // +1 the burner burns itself = 4x
            else if (ft > 0 && ft <= 8000) { this.stokeFuel = ft; this.stoking = true; }
            else { this.stoking = false; return; }                                             // empty, or a real blaze cake
            if (this.stokeFuel <= 0) { b.fuelTicks = 0; this.stoking = false; b.sync(); return; }
            boolean was = ft > 8000;
            b.fuelTicks = 8020;
            if (!was) b.sync();
            if (this.world.rand.nextInt(6) == 0) this.world.playSound(null, this.target, SoundEvents.BLOCK_FIRE_AMBIENT, SoundCategory.BLOCKS, 0.6F, 1.4F);
        }

        void unstoke() {
            if (!this.stoking || this.world == null || this.world.isRemote || this.target == null) { this.stoking = false; return; }
            TileEntity te = this.world.getTileEntity(this.target);
            if (te instanceof TileEntityBlazeBurner && ((TileEntityBlazeBurner) te).fuelTicks > 8000 && ((TileEntityBlazeBurner) te).fuelTicks <= 8030) {
                ((TileEntityBlazeBurner) te).fuelTicks = Math.max(0, Math.min(this.stokeFuel, 8000));
                te.markDirty();
            }
            this.stoking = false;
        }

        boolean stokingBurner() { return this.stoking; }

        @Override
        void save(NBTTagCompound n) {
            n.setBoolean("Stoking", this.stoking); n.setInteger("StokeFuel", this.stokeFuel); n.setString("TargetName", this.targetName);
            if (this.target != null) n.setLong("Target", this.target.toLong());
        }

        @Override
        void load(NBTTagCompound n) {
            this.stoking = n.getBoolean("Stoking"); this.stokeFuel = n.getInteger("StokeFuel"); this.targetName = n.getString("TargetName");
            this.target = n.hasKey("Target") ? BlockPos.fromLong(n.getLong("Target")) : null;
        }
    }

    /** the burner's variant from its fuel (the burner's own tick does this; we only read it for the ponder) */
    static boolean seething(IBlockState s) { return s.getBlock() instanceof BlockBlazeBurner && s.getValue(BlockBlazeBurner.VARIANT) == BlockBlazeBurner.Variant.SUPERHEATED; }
}
