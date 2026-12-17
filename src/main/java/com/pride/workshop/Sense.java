package com.pride.workshop;

import net.minecraft.block.Block;
import net.minecraft.block.BlockDirectional;
import net.minecraft.block.ITileEntityProvider;
import net.minecraft.block.SoundType;
import net.minecraft.block.material.MapColor;
import net.minecraft.block.material.Material;
import net.minecraft.block.properties.PropertyDirection;
import net.minecraft.block.state.BlockStateContainer;
import net.minecraft.block.state.IBlockState;
import net.minecraft.client.util.ITooltipFlag;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.entity.item.EntityMinecart;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Blocks;
import net.minecraft.init.SoundEvents;
import net.minecraft.inventory.IInventory;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.tileentity.TileEntityFurnace;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.SoundCategory;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.RayTraceResult;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.text.TextFormatting;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.items.CapabilityItemHandler;
import net.minecraftforge.items.IItemHandler;
import nl.melonstudios.create.block.BlockBlazeBurner;
import nl.melonstudios.create.block.BlockEncasedShaftBase;
import nl.melonstudios.create.block.BlockKineticDirectionalBase;
import nl.melonstudios.create.block.fluid.BlockAxisPipe;
import nl.melonstudios.create.block.fluid.BlockGlassFluidPipe;
import nl.melonstudios.create.event.RegisterStressValuesEvent;
import nl.melonstudios.create.tileentity.IDisplaySource;
import nl.melonstudios.create.tileentity.TileEntityKinetic;
import nl.melonstudios.create.tileentity.TileEntityKineticGeneratorBase;
import nl.melonstudios.create.tileentity.fluid.TileEntityGlassFluidPipe;
import nl.melonstudios.create.tileentity.marker.ITileEntityWithSubInteractions;
import nl.melonstudios.create.util.SubInteractionBox;
import nl.melonstudios.create.util.interfaces.IGoggleInfo;
import nl.melonstudios.create.util.interfaces.IRotate;

import javax.annotation.Nullable;
import java.util.*;
import java.util.function.Consumer;
import java.util.function.IntConsumer;
import java.util.function.IntSupplier;

/**
 * Sensors and mechanical logic (0.2): Pressure Gauge (pipe), Tachometer (encased shaft, redstone at a set speed),
 * Temperature Probe, Position Sensor (beam), Load Cell (weighing plate), Programmable Sequencer (peg drum, 8 steps),
 * Mechanical Logic Gate (two input shafts, one output). The CNC mill + milled blocks are in Cnc.java.
 * Every sensor is a Display Link source and gives comparator / redstone output.
 */
public final class Sense {
    private Sense() { }

    public static final Mach.Part PARTS = Workshop.part("sense");
    /** render parts */
    public static final int P_NEEDLE = 0, P_DRUM = 1, P_PLATE = 2, P_GANTRY = 3, P_SPINDLE = 4, P_GATE = 5, P_MERCURY = 6;

    public static final Block PRESSURE_GAUGE = Workshop.add(new GaugeBlock(), "pressure_gauge"),
            TACHOMETER = Workshop.add(new TachoBlock(), "tachometer"),
            TEMP_PROBE = Workshop.add(new ProbeBlock(), "temperature_probe"),
            POSITION_SENSOR = Workshop.add(new PosBlock(), "position_sensor"),
            LOAD_CELL = Workshop.add(new LoadBlock(), "load_cell"),
            SEQUENCER = Workshop.add(new SeqBlock(), "programmable_sequencer"),
            LOGIC_GATE = Workshop.add(new GateBlock(), "mechanical_logic_gate");

    /** screens (set by SenseClient; no client classes in common code) */
    static Consumer<SeqTE> openSeq = t -> { };

    static void init() { checkLogic(); Cnc.init(); }

    static void tes() {
        te(GaugeTE.class, "pressure_gauge"); te(TachoTE.class, "tachometer"); te(ProbeTE.class, "temperature_probe");
        te(PosTE.class, "position_sensor"); te(LoadTE.class, "load_cell"); te(SeqTE.class, "programmable_sequencer"); te(GateTE.class, "mechanical_logic_gate");
        Cnc.tes();
    }

    static void te(Class<? extends TileEntity> c, String n) { net.minecraftforge.fml.common.registry.GameRegistry.registerTileEntity(c, new net.minecraft.util.ResourceLocation(Workshop.MODID, n)); }

    static void stress(RegisterStressValuesEvent e) {
        e.registerStress(TACHOMETER, 0F);
        e.registerStress(SEQUENCER, 1F);
        e.registerStress(LOGIC_GATE, 0F);
        Cnc.stress(e);
    }

    // ================================================================== shared helpers
    /** a number value box for any tile (wrench + scroll, x8 while sprinting) */
    static SubInteractionBox.ScrollInteraction num(TileEntity te, String title, int min, int max, int step, IntSupplier get, IntConsumer set, String unit, Runnable sync) {
        return (p, sneak, held, dir) -> {
            if (!SubInteractionBox.Helper.basicScrollRequirements(held, sneak)) return false;
            set.accept(Math.max(min, Math.min(max, get.getAsInt() + (dir > 0 ? step : -step) * (p != null && p.isSprinting() ? 8 : 1))));
            if (!te.getWorld().isRemote) { Ws.say(te.getWorld(), te.getPos(), title + ": " + get.getAsInt() + unit); sync.run(); }
            return true;
        };
    }

    static List<SubInteractionBox> sideBoxes(SubInteractionBox.ScrollInteraction s, EnumFacing... faces) {
        List<SubInteractionBox> l = new ArrayList<>();
        for (EnumFacing f : faces) l.add(SubInteractionBox.Helper.createCenteredSide(f, 0.25F, s));
        return l;
    }

    static String g(String label, String value) { return TextFormatting.GRAY + label + TextFormatting.AQUA + value; }

    static void wake(World w, BlockPos pos) { w.notifyNeighborsOfStateChange(pos, w.getBlockState(pos).getBlock(), false); }

    /** a non-kinetic sensor block: redstone, comparator and goggles from its tile */
    public interface Sensor { int power(EnumFacing towards); void goggle(List<String> l); }

    /** directional (6 ways) sensor block, front = facing */
    public abstract static class DirBlock extends Block implements ITileEntityProvider, IGoggleInfo {
        public static final PropertyDirection FACING = BlockDirectional.FACING;
        final String[] tip;
        DirBlock(Material m, MapColor c, String... tip) { super(m, c); this.tip = tip; this.setHardness(1.5F); this.setSoundType(SoundType.METAL); }
        @Override protected BlockStateContainer createBlockState() { return new BlockStateContainer(this, FACING); }
        @Override public int getMetaFromState(IBlockState s) { return s.getValue(FACING).getIndex(); }
        @Override public IBlockState getStateFromMeta(int m) { return this.getDefaultState().withProperty(FACING, EnumFacing.getFront(m)); }
        @Override public boolean isOpaqueCube(IBlockState s) { return false; }
        @Override public boolean isFullCube(IBlockState s) { return false; }
        @Override public net.minecraft.util.BlockRenderLayer getBlockLayer() { return net.minecraft.util.BlockRenderLayer.CUTOUT; }
        /** points away from the face it was placed on (front = where it looks) */
        @Override
        public IBlockState getStateForPlacement(World w, BlockPos pos, EnumFacing side, float hx, float hy, float hz, int meta, EntityLivingBase placer, EnumHand hand) {
            return this.getDefaultState().withProperty(FACING, placer.isSneaking() ? side.getOpposite() : side);
        }
        @Override public boolean canProvidePower(IBlockState s) { return true; }
        @Override public int getWeakPower(IBlockState s, IBlockAccess w, BlockPos pos, EnumFacing side) { TileEntity te = w.getTileEntity(pos); return te instanceof Sensor ? ((Sensor) te).power(side.getOpposite()) : 0; }
        @Override public int getStrongPower(IBlockState s, IBlockAccess w, BlockPos pos, EnumFacing side) { return this.getWeakPower(s, w, pos, side); }
        @Override public boolean hasComparatorInputOverride(IBlockState s) { return true; }
        @Override public int getComparatorInputOverride(IBlockState s, World w, BlockPos pos) { TileEntity te = w.getTileEntity(pos); return te instanceof Sensor ? ((Sensor) te).power(null) : 0; }
        @Override
        public boolean onBlockActivated(World w, BlockPos pos, IBlockState s, EntityPlayer p, EnumHand hand, EnumFacing side, float hx, float hy, float hz) {
            return SubInteractionBox.handleInteraction(w, pos, p, false, p.isSneaking(), p.getHeldItem(hand), hx, hy, hz);
        }
        @Override
        public List<String> getGoggleInfo(World w, BlockPos pos, IBlockState s) {
            List<String> l = new ArrayList<>();
            TileEntity te = w.getTileEntity(pos);
            if (te instanceof Sensor) ((Sensor) te).goggle(l);
            return l;
        }
        @Override public void addInformation(ItemStack st, @Nullable World w, List<String> tip, ITooltipFlag f) { for (String t : this.tip) tip.add(TextFormatting.GRAY + t); }
    }

    /** synced non-kinetic sensor tile: reads every 4 ticks, tells neighbours when its output changes */
    public abstract static class SensorTE extends Ws.SyncTE implements Sensor, IDisplaySource, ITileEntityWithSubInteractions {
        protected List<SubInteractionBox> boxes = new ArrayList<>();
        public int out = -1;   // last output 0..15 (-1 = not read yet)
        @Override public Collection<SubInteractionBox> getSubInteractionBoxes() { return this.boxes; }
        EnumFacing facing() { IBlockState s = this.st(); return s.getPropertyKeys().contains(DirBlock.FACING) ? s.getValue(DirBlock.FACING) : EnumFacing.UP; }
        /** read the world (server), return the 0..15 output */
        abstract int read();
        @Override
        public void tick() {
            if (this.world.isRemote || this.world.getTotalWorldTime() % 4 != 0) return;
            int o = this.read();
            if (o != this.out) { this.out = o; this.sync(); wake(this.world, this.pos); }
            else if (this.world.getTotalWorldTime() % 20 == 0) this.sync();
        }
        @Override public int power(EnumFacing towards) { return Math.max(0, this.out); }
    }

    // ================================================================== 1. pressure gauge
    /** what one bar is in pipe flow: 10 mB/t through the pipe reads 1 bar */
    static final float MB_PER_BAR = 10F, MAX_BAR = 16F;

    public static class GaugeBlock extends BlockGlassFluidPipe implements IGoggleInfo {
        public GaugeBlock() { this.setSoundType(SoundType.METAL); this.setHardness(1.5F); }
        @Nullable @Override public TileEntity createNewTileEntity(World w, int meta) { return new GaugeTE(); }
        @Override public void onFluidPassed(World w, BlockPos pos, FluidStack fluid) { TileEntity te = w.getTileEntity(pos); if (te instanceof GaugeTE) ((GaugeTE) te).passed(fluid); }
        @Override public Item getItemDropped(IBlockState s, Random r, int fortune) { return Item.getItemFromBlock(this); }
        @Override public ItemStack getPickBlock(IBlockState s, RayTraceResult t, World w, BlockPos p, EntityPlayer pl) { return new ItemStack(this); }
        /** (the glass pipe's wrench turns it back into a plain pipe: not this one) */
        @Override public boolean onWrenched(World w, BlockPos pos, IBlockState s, EnumFacing side, float hx, float hy, float hz) { return true; }
        @Override public boolean canProvidePower(IBlockState s) { return true; }
        @Override public int getWeakPower(IBlockState s, IBlockAccess w, BlockPos pos, EnumFacing side) { TileEntity te = w.getTileEntity(pos); return te instanceof GaugeTE && ((GaugeTE) te).bar >= ((GaugeTE) te).threshold ? 15 : 0; }
        @Override public int getStrongPower(IBlockState s, IBlockAccess w, BlockPos pos, EnumFacing side) { return this.getWeakPower(s, w, pos, side); }
        @Override public boolean hasComparatorInputOverride(IBlockState s) { return true; }
        @Override public int getComparatorInputOverride(IBlockState s, World w, BlockPos pos) { TileEntity te = w.getTileEntity(pos); return te instanceof GaugeTE ? Math.round(Math.min(MAX_BAR, ((GaugeTE) te).bar) / MAX_BAR * 15) : 0; }
        @Override
        public boolean onBlockActivated(World w, BlockPos pos, IBlockState s, EntityPlayer p, EnumHand hand, EnumFacing side, float hx, float hy, float hz) {
            return SubInteractionBox.handleInteraction(w, pos, p, false, p.isSneaking(), p.getHeldItem(hand), hx, hy, hz);
        }
        @Override
        public List<String> getGoggleInfo(World w, BlockPos pos, IBlockState s) {
            List<String> l = new ArrayList<>();
            TileEntity te = w.getTileEntity(pos);
            if (!(te instanceof GaugeTE)) return l;
            GaugeTE t = (GaugeTE) te;
            l.add(TextFormatting.GRAY + "Pressure Gauge");
            l.add(g(" Pressure: ", String.format("%.1f bar", t.bar)) + (t.fluidName.isEmpty() ? "" : TextFormatting.GRAY + " (" + t.fluidName + ")"));
            l.add(g(" Flow: ", String.format("%.1f mB/t", t.rate)));
            l.add(g(" Redstone above: ", t.threshold + " bar") + (t.bar >= t.threshold ? TextFormatting.RED + " ON" : TextFormatting.DARK_GRAY + " off"));
            return l;
        }
        @Override
        public void addInformation(ItemStack st, @Nullable World w, List<String> tip, ITooltipFlag f) {
            tip.add(TextFormatting.GRAY + "A pipe segment with a pressure dial: what flows");
            tip.add(TextFormatting.GRAY + "through it, or what a pump next to it pushes.");
            tip.add(TextFormatting.GRAY + "Redstone above the set pressure (value box).");
        }
    }

    public static class GaugeTE extends TileEntityGlassFluidPipe implements IDisplaySource, ITileEntityWithSubInteractions {
        int second; public float rate, bar, needle, prevNeedle; public int threshold = 8; public String fluidName = "";
        private boolean was;
        private final List<SubInteractionBox> boxes = new ArrayList<>();

        public GaugeTE() {
            SubInteractionBox.ScrollInteraction s = num(this, "Redstone above", 1, 16, 1, () -> this.threshold, v -> this.threshold = v, " bar", this::syncToClient);
            for (EnumFacing f : EnumFacing.HORIZONTALS) this.boxes.add(SubInteractionBox.Helper.createCenteredSide(f, 0.2F, s));
        }
        @Override public Collection<SubInteractionBox> getSubInteractionBoxes() { return this.boxes; }

        void passed(FluidStack fs) {
            this.second += fs.amount;
            this.show(fs);
            String n = fs.getLocalizedName();
            if (!n.equals(this.fluidName)) { this.fluidName = n; this.syncToClient(); }
        }

        @Override
        public void update() {
            super.update();
            this.prevNeedle = this.needle;
            this.needle += (Math.min(MAX_BAR, this.bar) / MAX_BAR - this.needle) * 0.12F;
            if (this.world.isRemote || this.world.getTotalWorldTime() % 20 != 0) return;
            float r = this.second / 20F;
            this.second = 0;
            float b = r / MB_PER_BAR;
            for (EnumFacing f : EnumFacing.VALUES) { TileEntity n = this.world.getTileEntity(this.pos.offset(f)); if (n instanceof Mach.Pressure) b = Math.max(b, ((Mach.Pressure) n).pressure()); }
            if (r != this.rate || Math.abs(b - this.bar) > 0.01F) { this.rate = r; this.bar = b; this.syncToClient(); }
            boolean on = this.bar >= this.threshold;
            if (on != this.was) { this.was = on; wake(this.world, this.pos); }
            this.world.updateComparatorOutputLevel(this.pos, this.getBlockType());
        }

        @Override public String displayText() { return "PRESSURE|" + String.format("%.1f", this.bar) + " BAR"; }
        @Override protected void writeData(NBTTagCompound tag) { super.writeData(tag); tag.setFloat("Rate", this.rate); tag.setFloat("Bar", this.bar); tag.setInteger("Threshold", this.threshold); tag.setString("FluidName", this.fluidName); }
        @Override protected void readData(NBTTagCompound tag) { super.readData(tag); this.rate = tag.getFloat("Rate"); this.bar = tag.getFloat("Bar"); this.threshold = tag.hasKey("Threshold") ? tag.getInteger("Threshold") : 8; this.fluidName = tag.getString("FluidName"); }
    }

    // ================================================================== 2. tachometer
    static final String[] TACHO_MODES = {"At or above", "Below", "Analog"};

    public static class TachoBlock extends BlockEncasedShaftBase implements ITileEntityProvider {
        public TachoBlock() { super(MapColor.YELLOW, SoundType.METAL); this.setHardness(2F); }
        @Nullable @Override public TileEntity createNewTileEntity(World w, int meta) { return new TachoTE(); }
        @Override public boolean canProvidePower(IBlockState s) { return true; }
        @Override
        public int getWeakPower(IBlockState s, IBlockAccess w, BlockPos pos, EnumFacing side) {
            TileEntity te = w.getTileEntity(pos);
            return te instanceof TachoTE && side.getAxis() != s.getValue(AXIS) ? ((TachoTE) te).out : 0;
        }
        @Override public int getStrongPower(IBlockState s, IBlockAccess w, BlockPos pos, EnumFacing side) { return this.getWeakPower(s, w, pos, side); }
        @Override
        public boolean onWrenched(World w, BlockPos pos, IBlockState s, EnumFacing side, float hx, float hy, float hz) {
            TileEntity te = w.getTileEntity(pos);
            if (!(te instanceof TachoTE) || side.getAxis() == s.getValue(AXIS)) return super.onWrenched(w, pos, s, side, hx, hy, hz);
            if (!w.isRemote) { TachoTE t = (TachoTE) te; t.mode = (t.mode + 1) % TACHO_MODES.length; t.sync(); Ws.say(w, pos, "Tachometer: " + TACHO_MODES[t.mode]); }
            return true;
        }
        @Override
        public List<String> getGoggleInfo(World w, BlockPos pos, IBlockState s) {
            List<String> l = new ArrayList<>(super.getGoggleInfo(w, pos, s));
            TileEntity te = w.getTileEntity(pos);
            if (te instanceof TachoTE) {
                TachoTE t = (TachoTE) te;
                l.add(TextFormatting.GRAY + "Tachometer");
                l.add(g(" Speed: ", Math.round(t.rpm()) + " RPM"));
                l.add(g(" Mode: ", TACHO_MODES[t.mode] + (t.mode == 2 ? "" : " " + t.set + " RPM")) + TextFormatting.DARK_GRAY + " (wrench)");
                l.add(g(" Redstone: ", String.valueOf(t.out)));
            }
            return l;
        }
        @Override
        public void addInformation(ItemStack st, @Nullable World w, List<String> tip, ITooltipFlag f) {
            super.addInformation(st, w, tip, f);
            tip.add(TextFormatting.GRAY + "An inline shaft with a speed dial. Gives redstone at");
            tip.add(TextFormatting.GRAY + "or above the set RPM (value box); wrench: below /");
            tip.add(TextFormatting.GRAY + "analog. A Display Link on it shows the speed.");
        }
    }

    public static class TachoTE extends Mach.MTE implements IDisplaySource {
        public int set = 64, mode, out;
        public float needle, prevNeedle;

        public TachoTE() { this.number("Redstone at", 0, 256, 1, () -> this.set, v -> this.set = v, " RPM", EnumFacing.HORIZONTALS); }

        @Override public String label() { return this.mode == 2 ? "Analog" : this.set + " RPM"; }

        @Override
        public void tick() {
            super.tick();
            this.prevNeedle = this.needle;
            this.needle += (Math.min(256, this.rpm()) / 256F - this.needle) * 0.2F;
            if (this.world.isRemote) return;
            float r = this.rpm();
            int o = this.mode == 2 ? Math.round(Math.min(256, r) / 256F * 15) : (this.mode == 0 ? r >= this.set : r < this.set) ? 15 : 0;
            if (o != this.out) { this.out = o; this.sync(); wake(this.world, this.pos); }
        }

        @Override public String displayText() { return "SPEED|" + Math.round(this.rpm()) + " RPM"; }
        @Override void save(NBTTagCompound n) { super.save(n); n.setInteger("Set", this.set); n.setInteger("Mode", this.mode); n.setInteger("Out", this.out); }
        @Override void load(NBTTagCompound n) { super.load(n); this.set = n.hasKey("Set") ? n.getInteger("Set") : 64; this.mode = n.getInteger("Mode") % 3; this.out = n.getInteger("Out"); }
    }

    // ================================================================== 3. temperature probe
    public static class ProbeBlock extends DirBlock {
        static final AxisAlignedBB[] BOX = new AxisAlignedBB[6];
        static {
            for (EnumFacing f : EnumFacing.VALUES) {
                // probe stem along the facing, back plate on the far side
                double x0 = .3, y0 = .3, z0 = .3, x1 = .7, y1 = .7, z1 = .7;
                switch (f) {
                    case NORTH: z0 = 0; z1 = 1; break; case SOUTH: z0 = 0; z1 = 1; break;
                    case EAST: x0 = 0; x1 = 1; break; case WEST: x0 = 0; x1 = 1; break;
                    default: y0 = 0; y1 = 1;
                }
                BOX[f.getIndex()] = new AxisAlignedBB(x0, y0, z0, x1, y1, z1);
            }
        }
        public ProbeBlock() { super(Material.IRON, MapColor.ADOBE, "Reads the temperature of the block in front of it:", "burners, lava, kilns, forging anvils, machines.", "Redstone 0-15 up to the full-scale value (value box)."); }
        @Nullable @Override public TileEntity createNewTileEntity(World w, int meta) { return new ProbeTE(); }
        @Override public AxisAlignedBB getBoundingBox(IBlockState s, IBlockAccess w, BlockPos p) { return BOX[s.getValue(FACING).getIndex()]; }
    }

    public static class ProbeTE extends SensorTE {
        public float temp = 20, shown = 20, prevShown = 20; public int full = 1000; public String what = "";

        public ProbeTE() { this.boxes = sideBoxes(num(this, "Full scale", 50, 2000, 50, () -> this.full, v -> this.full = v, " C", this::sync), EnumFacing.VALUES); }

        @Override
        public void tick() {
            this.prevShown = this.shown;
            this.shown += (this.temp - this.shown) * 0.1F;
            super.tick();
        }

        @Override
        int read() {
            BlockPos at = this.pos.offset(this.facing());
            this.temp = tempAt(this.world, at);
            this.what = this.world.getBlockState(at).getBlock().getLocalizedName();
            return Math.max(0, Math.min(15, Math.round(15 * this.temp / this.full)));
        }

        @Override
        public void goggle(List<String> l) {
            l.add(TextFormatting.GRAY + "Temperature Probe");
            l.add(g(" Reading: ", Math.round(this.temp) + " °C") + TextFormatting.GRAY + " (" + this.what + ")");
            l.add(g(" Full scale: ", this.full + " °C") + TextFormatting.GRAY + "  redstone " + TextFormatting.AQUA + Math.max(0, this.out));
        }

        @Override public String displayText() { return "TEMP|" + Math.round(this.temp) + " C"; }
        @Override void save(NBTTagCompound n) { n.setFloat("Temp", this.temp); n.setInteger("Full", this.full); n.setInteger("Out", this.out); n.setString("What", this.what); }
        @Override void load(NBTTagCompound n) { this.temp = n.getFloat("Temp"); this.full = n.hasKey("Full") ? n.getInteger("Full") : 1000; this.out = n.getInteger("Out"); this.what = n.getString("What"); }
    }

    /** degrees C of what is at pos */
    static float tempAt(World w, BlockPos at) {
        float eng = Eng.tempC(w, at);
        if (!Float.isNaN(eng)) return eng;
        IBlockState s = w.getBlockState(at);
        Block b = s.getBlock();
        TileEntity te = w.getTileEntity(at);
        if (te instanceof Forge.AnvilTE) return Math.max(ambient(w, at), ((Forge.AnvilTE) te).heat);
        if (te instanceof Pottery.KilnTE) return Math.max(ambient(w, at), ((Pottery.KilnTE) te).heat);
        if (te instanceof TileEntityFurnace && ((TileEntityFurnace) te).isBurning()) return 400;
        if (b instanceof BlockBlazeBurner) {
            switch (s.getValue(BlockBlazeBurner.VARIANT)) {
                case PASSIVE: return 120;
                case LIT: case SOUL_LIT: return 350;
                case HEATED: return 850;
                case SUPERHEATED: return 1400;
                default: return ambient(w, at);
            }
        }
        if (s.getMaterial() == Material.LAVA) return 1150;
        if (b == Blocks.FIRE) return 600;
        if (b == Blocks.MAGMA) return 700;
        if (b == Blocks.LIT_FURNACE || b == Blocks.TORCH) return 400;
        if (b == Blocks.PACKED_ICE) return -15;
        if (b == Blocks.ICE || b == Blocks.FROSTED_ICE) return -5;
        if (b == Blocks.SNOW || b == Blocks.SNOW_LAYER) return -2;
        if (s.getMaterial() == Material.WATER) return Math.max(2, ambient(w, at) - 6);
        return ambient(w, at);
    }

    /** the biome's air temperature in C (plains about 21, desert 45, snowy 5) */
    static float ambient(World w, BlockPos at) { return 5 + 20 * w.getBiome(at).getTemperature(at); }

    // ================================================================== 4. position sensor
    static final String[] POS_MODES = {"Distance", "Presence"};

    public static class PosBlock extends DirBlock implements nl.melonstudios.create.kinetics.contraption.IWrenchable {
        public PosBlock() { super(Material.IRON, MapColor.ADOBE, "Shines a beam forward and measures how far the first", "block or entity (contraptions too) is. Closer = stronger;", "wrench: presence only. Scroll the range."); }
        @Nullable @Override public TileEntity createNewTileEntity(World w, int meta) { return new PosTE(); }
        @Override
        public boolean onWrenched(World w, BlockPos pos, IBlockState s, EnumFacing side, float hx, float hy, float hz) {
            TileEntity te = w.getTileEntity(pos);
            if (!(te instanceof PosTE)) return false;
            if (!w.isRemote) { PosTE t = (PosTE) te; t.mode ^= 1; t.sync(); Ws.say(w, pos, "Position Sensor: " + POS_MODES[t.mode]); }
            return true;
        }
        @Override public boolean isOpaqueCube(IBlockState s) { return true; }
        @Override public boolean isFullCube(IBlockState s) { return true; }
        @Override public net.minecraft.util.BlockRenderLayer getBlockLayer() { return net.minecraft.util.BlockRenderLayer.SOLID; }
    }

    public static class PosTE extends SensorTE {
        public int range = 8, mode;
        /** distance to the hit in blocks, -1 = nothing in range */
        public float dist = -1;
        public String what = "";

        public PosTE() { this.boxes = sideBoxes(num(this, "Range", 1, 16, 1, () -> this.range, v -> this.range = v, " blocks", this::sync), EnumFacing.VALUES); }

        @Override
        int read() {
            EnumFacing f = this.facing();
            Vec3d o = new Vec3d(this.pos).addVector(.5, .5, .5).add(new Vec3d(f.getDirectionVec()).scale(.501));
            Vec3d end = o.add(new Vec3d(f.getDirectionVec()).scale(this.range));
            RayTraceResult hit = this.world.rayTraceBlocks(o, end, false, true, false);
            double best = hit == null ? Double.MAX_VALUE : hit.hitVec.distanceTo(o);
            String name = hit == null ? "" : this.world.getBlockState(hit.getBlockPos()).getBlock().getLocalizedName();
            for (Entity e : this.world.getEntitiesWithinAABB(Entity.class, new AxisAlignedBB(o, end).grow(0.01))) {
                RayTraceResult r = e.getEntityBoundingBox().calculateIntercept(o, end);
                if (r == null) continue;
                double d = r.hitVec.distanceTo(o);
                if (d < best) { best = d; name = e.getName(); }
            }
            this.dist = best == Double.MAX_VALUE ? -1 : (float) best;
            this.what = name;
            if (this.dist < 0) return 0;
            return this.mode == 1 ? 15 : Math.max(1, 15 - Math.round(this.dist * 15F / this.range));
        }

        @Override
        public void goggle(List<String> l) {
            l.add(TextFormatting.GRAY + "Position Sensor " + TextFormatting.DARK_GRAY + "(" + POS_MODES[this.mode] + ", wrench)");
            l.add(this.dist < 0 ? TextFormatting.GRAY + " Nothing within " + TextFormatting.AQUA + this.range + " blocks" : g(" Distance: ", String.format("%.2f m", this.dist)) + TextFormatting.GRAY + " (" + this.what + ")");
            l.add(g(" Redstone: ", String.valueOf(Math.max(0, this.out))));
        }

        @Override public String displayText() { return "DISTANCE|" + (this.dist < 0 ? "---" : String.format("%.2f", this.dist)) + " M"; }
        @Override public net.minecraft.util.math.AxisAlignedBB getRenderBoundingBox() { return new AxisAlignedBB(this.pos).grow(17); }
        @Override void save(NBTTagCompound n) { n.setInteger("Range", this.range); n.setInteger("Mode", this.mode); n.setFloat("Dist", this.dist); n.setInteger("Out", this.out); n.setString("What", this.what); }
        @Override void load(NBTTagCompound n) { this.range = n.hasKey("Range") ? n.getInteger("Range") : 8; this.mode = n.getInteger("Mode") & 1; this.dist = n.hasKey("Dist") ? n.getFloat("Dist") : -1; this.out = n.getInteger("Out"); this.what = n.getString("What"); }
    }

    // ================================================================== 5. load cell
    public static class LoadBlock extends DirBlock {
        static final AxisAlignedBB BOX = new AxisAlignedBB(0, 0, 0, 1, 4 / 16D, 1);
        public LoadBlock() { super(Material.IRON, MapColor.IRON, "A weighing plate: players, mobs, items, minecarts", "and the inventory right above it. Redstone 0-15", "up to the capacity (value box). Display Link: kg."); }
        @Nullable @Override public TileEntity createNewTileEntity(World w, int meta) { return new LoadTE(); }
        @Override public AxisAlignedBB getBoundingBox(IBlockState s, IBlockAccess w, BlockPos p) { return BOX; }
        @Override public IBlockState getStateForPlacement(World w, BlockPos pos, EnumFacing side, float hx, float hy, float hz, int meta, EntityLivingBase placer, EnumHand hand) { return this.getDefaultState().withProperty(FACING, EnumFacing.UP); }
        @Override public boolean isSideSolid(IBlockState s, IBlockAccess w, BlockPos p, EnumFacing side) { return side == EnumFacing.DOWN; }
    }

    public static class LoadTE extends SensorTE {
        public int capacity = 1000;
        public float kg, press, prevPress;

        public LoadTE() { this.boxes = sideBoxes(num(this, "Capacity", 100, 10000, 100, () -> this.capacity, v -> this.capacity = v, " kg", this::sync), EnumFacing.HORIZONTALS); }

        @Override
        public void tick() {
            this.prevPress = this.press;
            this.press += (Math.min(1, this.kg / this.capacity) - this.press) * 0.25F;
            super.tick();
        }

        @Override
        int read() {
            float w = 0;
            for (Entity e : this.world.getEntitiesWithinAABB(Entity.class, new AxisAlignedBB(this.pos.getX(), this.pos.getY() + 0.15, this.pos.getZ(), this.pos.getX() + 1, this.pos.getY() + 1.2, this.pos.getZ() + 1))) w += weight(e);
            TileEntity up = this.world.getTileEntity(this.pos.up());
            if (up != null && up.hasCapability(CapabilityItemHandler.ITEM_HANDLER_CAPABILITY, EnumFacing.DOWN)) {
                IItemHandler h = up.getCapability(CapabilityItemHandler.ITEM_HANDLER_CAPABILITY, EnumFacing.DOWN);
                w += 20;   // the container itself
                if (h != null) for (int i = 0; i < h.getSlots(); i++) w += h.getStackInSlot(i).getCount();
            }
            this.kg = w;
            return w <= 0 ? 0 : Math.max(1, Math.min(15, (int) Math.ceil(15 * w / this.capacity)));
        }

        static float weight(Entity e) {
            if (e instanceof EntityPlayer) return 75;
            if (e instanceof EntityItem) return ((EntityItem) e).getItem().getCount();
            if (e instanceof EntityMinecart) {
                float w = 200;
                if (e instanceof IInventory) { IInventory inv = (IInventory) e; for (int i = 0; i < inv.getSizeInventory(); i++) w += inv.getStackInSlot(i).getCount(); }
                for (Entity p : e.getPassengers()) w += weight(p);
                return w;
            }
            if (e instanceof EntityLivingBase) return e.width * e.width * e.height * 400;
            AxisAlignedBB b = e.getEntityBoundingBox();
            return (float) ((b.maxX - b.minX) * (b.maxY - b.minY) * (b.maxZ - b.minZ) * 200);   // contraptions etc: by volume
        }

        @Override
        public void goggle(List<String> l) {
            l.add(TextFormatting.GRAY + "Load Cell");
            l.add(g(" Weight: ", Math.round(this.kg) + " kg") + TextFormatting.GRAY + " of " + TextFormatting.AQUA + this.capacity + " kg");
            l.add(g(" Redstone: ", String.valueOf(Math.max(0, this.out))));
        }

        @Override public String displayText() { return "LOAD|" + Math.round(this.kg) + " KG"; }
        @Override void save(NBTTagCompound n) { n.setInteger("Capacity", this.capacity); n.setFloat("Kg", this.kg); n.setInteger("Out", this.out); }
        @Override void load(NBTTagCompound n) { this.capacity = n.hasKey("Capacity") ? n.getInteger("Capacity") : 1000; this.kg = n.getFloat("Kg"); this.out = n.getInteger("Out"); }
    }

    // ================================================================== 6. programmable sequencer
    public static final int STEPS = 8;
    /** output channels: front, left, right, top (the back is the start input) */
    public static final String[] CHANNELS = {"Front", "Left", "Right", "Top"};

    /** shaft from below; outputs on four faces, the back starts a one-shot run */
    public static class SeqBlock extends Mach.MBlock {
        public SeqBlock() {
            super(Material.IRON, MapColor.STONE, SoundType.METAL, Mach.BACK, SeqTE::new,
                    "A peg drum turned by a shaft from below steps through", "up to 8 steps, each lighting its chosen faces for a",
                    "time. Right-click: program. Loop, or one run per pulse", "into the back.");
        }
        @Override public boolean hasShaftTowards(World w, BlockPos p, IBlockState s, EnumFacing side) { return side == EnumFacing.DOWN; }
        @Override public EnumFacing.Axis getRotationAxis(IBlockState s) { return EnumFacing.Axis.Y; }
        @Override
        public boolean onWrenched(World w, BlockPos pos, IBlockState s, EnumFacing side, float hx, float hy, float hz) {
            TileEntity te = w.getTileEntity(pos);
            if (!(te instanceof SeqTE)) return super.onWrenched(w, pos, s, side, hx, hy, hz);
            if (!w.isRemote) { SeqTE t = (SeqTE) te; t.loop = !t.loop; t.step = t.loop ? 0 : -1; t.progress = 0; t.sync(); wake(w, pos); Ws.say(w, pos, "Sequencer: " + (t.loop ? "loop" : "one run per pulse")); }
            return true;
        }
        @Override
        public void neighborChanged(IBlockState s, World w, BlockPos pos, Block b, BlockPos from) {
            super.neighborChanged(s, w, pos, b, from);
            TileEntity te = w.getTileEntity(pos);
            if (!w.isRemote && te instanceof SeqTE) ((SeqTE) te).pulse();
        }
    }

    public static class SeqTE extends Mach.MTE implements Mach.Configurable, IDisplaySource {
        /** per step: bit i = channel i on */
        public final int[] mask = {1, 2, 4, 8, 0, 0, 0, 0};
        /** per step: ticks at 16 RPM */
        public final int[] ticks = {20, 20, 20, 20, 20, 20, 20, 20};
        public int count = 4, step = 0;
        public boolean loop = true;
        public float progress, drum, prevDrum;
        private boolean wasPowered;

        EnumFacing channel(int i) { EnumFacing f = this.front(); return i == 0 ? f : i == 1 ? f.rotateYCCW() : i == 2 ? f.rotateY() : EnumFacing.UP; }

        @Override
        int redstone(EnumFacing side) {
            if (this.step < 0 || this.step >= this.count) return 0;
            for (int i = 0; i < 4; i++) if ((this.mask[this.step] >> i & 1) != 0 && this.channel(i) == side) return 15;
            return 0;
        }

        void pulse() {
            EnumFacing back = this.front().getOpposite();
            boolean p = this.world.getRedstonePower(this.pos.offset(back), back) > 0;
            if (p && !this.wasPowered && !this.loop && this.step < 0) { this.step = 0; this.progress = 0; this.sync(); wake(this.world, this.pos); this.world.playSound(null, this.pos, SoundEvents.BLOCK_DISPENSER_DISPENSE, SoundCategory.BLOCKS, 0.4F, 1.6F); }
            this.wasPowered = p;
        }

        @Override
        public void tick() {
            super.tick();
            this.prevDrum = this.drum;
            boolean running = this.rpm() > 0 && this.step >= 0;
            if (running) this.drum += Math.min(256, this.rpm()) / 16F * 360F / 160F;   // the drum turns while it counts
            if (this.world.isRemote || !running) return;
            this.progress += Math.min(256, this.rpm()) / 16F;
            if (this.progress < this.ticks[Math.min(this.step, STEPS - 1)]) return;
            this.progress = 0;
            this.step++;
            if (this.step >= this.count) this.step = this.loop ? 0 : -1;
            this.world.playSound(null, this.pos, SoundEvents.BLOCK_NOTE_HAT, SoundCategory.BLOCKS, 0.35F, 1.8F);
            this.sync();
            wake(this.world, this.pos);
        }

        @Override
        boolean click(EntityPlayer p, EnumHand hand, EnumFacing side) {
            if (!p.getHeldItem(hand).isEmpty()) return false;
            if (this.world.isRemote) openSeq.accept(this);
            return true;
        }

        @Override
        public void configure(NBTTagCompound t, net.minecraft.entity.player.EntityPlayerMP by) {
            int[] m = t.getIntArray("Mask"), k = t.getIntArray("Ticks");
            for (int i = 0; i < STEPS; i++) {
                if (i < m.length) this.mask[i] = m[i] & 15;
                if (i < k.length) this.ticks[i] = Math.max(2, Math.min(1200, k[i]));
            }
            this.count = Math.max(1, Math.min(STEPS, t.getInteger("Count")));
            this.loop = t.getBoolean("Loop");
            this.step = this.loop ? 0 : -1;
            this.progress = 0;
            this.sync();
            wake(this.world, this.pos);
        }

        NBTTagCompound program() {
            NBTTagCompound t = new NBTTagCompound();
            t.setIntArray("Mask", this.mask); t.setIntArray("Ticks", this.ticks); t.setInteger("Count", this.count); t.setBoolean("Loop", this.loop);
            return t;
        }

        @Override
        void goggle(List<String> l) {
            l.add(TextFormatting.GRAY + "Programmable Sequencer " + TextFormatting.DARK_GRAY + "(" + (this.loop ? "loop" : "one run per pulse") + ")");
            if (this.step < 0) l.add(TextFormatting.GRAY + " Waiting for a pulse at the back");
            else {
                StringBuilder on = new StringBuilder();
                for (int i = 0; i < 4; i++) if ((this.mask[this.step] >> i & 1) != 0) on.append(on.length() == 0 ? "" : ", ").append(CHANNELS[i]);
                l.add(g(" Step: ", (this.step + 1) + " / " + this.count) + TextFormatting.GRAY + "  on: " + TextFormatting.AQUA + (on.length() == 0 ? "none" : on));
            }
            if (this.rpm() == 0) l.add(TextFormatting.DARK_GRAY + " Needs rotation (16 RPM = steps as set)");
        }

        @Override int comparator() { return this.step < 0 ? 0 : this.step + 1; }
        @Override public String displayText() { return "STEP|" + (this.step < 0 ? "IDLE" : (this.step + 1) + " OF " + this.count); }

        @Override
        void save(NBTTagCompound n) {
            super.save(n);
            n.merge(this.program());
            n.setInteger("Step", this.step); n.setFloat("Progress", this.progress); n.setBoolean("WasPowered", this.wasPowered);
        }
        @Override
        void load(NBTTagCompound n) {
            super.load(n);
            if (n.hasKey("Mask")) {
                int[] m = n.getIntArray("Mask"), k = n.getIntArray("Ticks");
                for (int i = 0; i < STEPS && i < m.length && i < k.length; i++) { this.mask[i] = m[i]; this.ticks[i] = k[i]; }
                this.count = Math.max(1, Math.min(STEPS, n.getInteger("Count"))); this.loop = n.getBoolean("Loop");
                this.step = n.getInteger("Step"); this.progress = n.getFloat("Progress"); this.wasPowered = n.getBoolean("WasPowered");
            }
        }
    }

    // ================================================================== 7. mechanical logic gate
    public static final String[] GATES = {"AND", "OR", "XOR", "NOT A (B supplies)", "FASTER"};
    public static final int AND = 0, OR = 1, XOR = 2, NOT = 3, FASTER = 4;

    public static class GateBlock extends BlockKineticDirectionalBase implements ITileEntityProvider {
        public GateBlock() { super(Material.IRON, MapColor.STONE); this.setHardness(2.5F); this.setSoundType(SoundType.METAL); }
        @Override public boolean hasShaftTowards(World w, BlockPos p, IBlockState s, EnumFacing side) { return side == s.getValue(FACING); }
        @Override public EnumFacing.Axis getRotationAxis(IBlockState s) { return s.getValue(FACING).getAxis(); }
        @Nullable @Override public TileEntity createNewTileEntity(World w, int meta) { return new GateTE(); }
        @Override
        public IBlockState getStateForPlacement(World w, BlockPos pos, EnumFacing side, float hx, float hy, float hz, int meta, EntityLivingBase placer, EnumHand hand) {
            return this.getDefaultState().withProperty(FACING, placer.isSneaking() ? side.getOpposite() : side);
        }
        @Override
        public boolean onWrenched(World w, BlockPos pos, IBlockState s, EnumFacing side, float hx, float hy, float hz) {
            TileEntity te = w.getTileEntity(pos);
            if (!(te instanceof GateTE)) return false;
            if (!w.isRemote) { GateTE g = (GateTE) te; g.mode = (g.mode + 1) % GATES.length; g.next = 0; g.sync(); Ws.say(w, pos, "Logic Gate: " + GATES[g.mode]); }
            return true;
        }
        @Override
        public void breakBlock(World w, BlockPos pos, IBlockState s) {
            TileEntity te = w.getTileEntity(pos);
            if (te instanceof GateTE) ((GateTE) te).dropLoads();
            super.breakBlock(w, pos, s);
        }
        @Override
        public List<String> getGoggleInfo(World w, BlockPos pos, IBlockState s) {
            List<String> l = new ArrayList<>(super.getGoggleInfo(w, pos, s));
            TileEntity te = w.getTileEntity(pos);
            if (te instanceof GateTE) {
                GateTE t = (GateTE) te;
                l.add(TextFormatting.GRAY + "Mechanical Logic Gate " + TextFormatting.DARK_GRAY + "(" + GATES[t.mode] + ", wrench)");
                l.add(g(" Input A: ", Math.round(t.a) + " RPM") + TextFormatting.GRAY + "   B: " + TextFormatting.AQUA + Math.round(t.b) + " RPM");
                l.add(g(" Output: ", Math.round(t.out) + " RPM"));
                if (t.out != 0) l.add(g(" Can drive: ", Math.round(t.cap) + " SU"));
            }
            return l;
        }
        @Override
        public void addInformation(ItemStack st, @Nullable World w, List<String> tip, ITooltipFlag f) {
            super.addInformation(st, w, tip, f);
            tip.add(TextFormatting.GRAY + "Two shafts in from the sides (A and B), one out of the");
            tip.add(TextFormatting.GRAY + "front. Wrench: AND, OR, XOR, NOT A (B supplies the");
            tip.add(TextFormatting.GRAY + "power), FASTER. Logic you can see turning.");
        }
    }

    public static class GateTE extends TileEntityKineticGeneratorBase {
        public int mode = AND;
        public float a, b, out, cap;
        int next;
        private final float[] loads = new float[2];

        EnumFacing outSide() { IBlockState s = this.getState(); return s.getPropertyKeys().contains(BlockKineticDirectionalBase.FACING) ? s.getValue(BlockKineticDirectionalBase.FACING) : EnumFacing.UP; }
        public EnumFacing inSide(boolean b) { return EnumFacing.getFacingFromAxis(b ? EnumFacing.AxisDirection.POSITIVE : EnumFacing.AxisDirection.NEGATIVE, Gears.inAxis(this.outSide())); }

        @Nullable
        TileEntityKinetic input(boolean b) {
            EnumFacing side = this.inSide(b);
            BlockPos p = this.pos.offset(side);
            TileEntity te = this.world.getTileEntity(p);
            IBlockState s = this.world.getBlockState(p);
            if (!(te instanceof TileEntityKinetic) || !(s.getBlock() instanceof IRotate) || !((IRotate) s.getBlock()).hasShaftTowards(this.world, p, s, side.getOpposite())) return null;
            return (TileEntityKinetic) te;
        }

        /** output speed and which inputs carry it (bit 0 = A, bit 1 = B) */
        static float[] logic(int mode, float a, float b) {
            boolean ta = a != 0, tb = b != 0;
            switch (mode) {
                case AND: return ta && tb ? new float[]{Math.signum(a) * Math.min(Math.abs(a), Math.abs(b)), 3} : new float[]{0, 0};
                case OR: return ta ? new float[]{a, 1} : tb ? new float[]{b, 2} : new float[]{0, 0};
                case XOR: return ta && !tb ? new float[]{a, 1} : tb && !ta ? new float[]{b, 2} : new float[]{0, 0};
                case NOT: return !ta && tb ? new float[]{b, 2} : new float[]{0, 0};
                default: return Math.abs(a) >= Math.abs(b) ? (ta ? new float[]{a, 1} : new float[]{0, 0}) : new float[]{b, 2};
            }
        }

        @Override public float getGeneratedSpeed() { return this.out; }
        @Override public float calculateCapacity() { return this.lastCapacityProvided = this.out == 0 ? 0 : Math.min(this.cap, 1e6F) / Math.abs(this.out); }
        @Override public float calculateImpact() { return this.lastStressApplied = 0; }

        @Override
        public void tick() {
            super.tick();
            if (this.world.isRemote || --this.next > 0) return;
            this.next = 10;
            TileEntityKinetic ia = this.input(false), ib = this.input(true);
            float na = ia == null ? 0 : ia.getSpeed(), nb = ib == null ? 0 : ib.getSpeed();
            float[] r = logic(this.mode, na, nb);
            float o = Math.max(-256, Math.min(256, r[0]));
            int carry = (int) r[1];
            TileEntityKinetic[] in = {ia, ib};
            float[] v = {na, nb};
            float sum = 0, c = Float.MAX_VALUE, s = this.out != 0 ? this.stress : 0;
            for (int i = 0; i < 2; i++) if ((carry >> i & 1) != 0) sum += Math.abs(v[i]);
            for (int i = 0; i < 2; i++) {
                if ((carry >> i & 1) == 0 || in[i] == null || v[i] == 0) continue;
                float free = in[i].capacity - in[i].stress + this.loads[i];
                c = Math.min(c, Math.max(0, free) * sum / Math.abs(v[i]));
            }
            if (c == Float.MAX_VALUE) c = 0;
            for (int i = 0; i < 2; i++) this.load(in[i], i, (carry >> i & 1) == 0 || sum == 0 ? 0 : s * Math.abs(v[i]) / sum);
            boolean changed = o != this.out || Math.abs(c - this.cap) > 0.5F || na != this.a || nb != this.b;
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

        @Override public NBTTagCompound writeToNBT(NBTTagCompound n) { super.writeToNBT(n); n.setInteger("Mode", this.mode); n.setFloat("A", this.a); n.setFloat("B", this.b); n.setFloat("Out", this.out); n.setFloat("Cap", this.cap); return n; }
        @Override public void readFromNBT(NBTTagCompound n) { super.readFromNBT(n); this.mode = n.getInteger("Mode") % GATES.length; this.a = n.getFloat("A"); this.b = n.getFloat("B"); this.out = n.getFloat("Out"); this.cap = n.getFloat("Cap"); }
        @Override public void writePacket(com.melonstudios.melonlib.network.TrackedByteBuf buf) throws java.io.IOException { super.writePacket(buf); buf.writeByte(this.mode); buf.writeFloat(this.a); buf.writeFloat(this.b); buf.writeFloat(this.out); buf.writeFloat(this.cap); }
        @Override public void readPacket(io.netty.buffer.ByteBuf buf) throws java.io.IOException { super.readPacket(buf); this.mode = buf.readByte(); this.a = buf.readFloat(); this.b = buf.readFloat(); this.out = buf.readFloat(); this.cap = buf.readFloat(); }
    }

    /** self-check of the gate table (runs once at load; a wrong table fails loudly) */
    static void checkLogic() {
        float[] r;
        r = GateTE.logic(AND, 32, -16); if (r[0] != 16 || r[1] != 3) throw new AssertionError("AND");
        r = GateTE.logic(AND, 32, 0); if (r[0] != 0) throw new AssertionError("AND off");
        r = GateTE.logic(OR, 0, 24); if (r[0] != 24 || r[1] != 2) throw new AssertionError("OR");
        r = GateTE.logic(XOR, 8, 8); if (r[0] != 0) throw new AssertionError("XOR both");
        r = GateTE.logic(NOT, 0, 64); if (r[0] != 64) throw new AssertionError("NOT");
        r = GateTE.logic(NOT, 1, 64); if (r[0] != 0) throw new AssertionError("NOT on");
        r = GateTE.logic(FASTER, 16, -48); if (r[0] != -48) throw new AssertionError("FASTER");
    }

}
