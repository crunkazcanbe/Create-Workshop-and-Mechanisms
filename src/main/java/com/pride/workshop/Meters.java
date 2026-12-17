package com.pride.workshop;

import com.melonstudios.melonlib.network.TrackedByteBuf;
import io.netty.buffer.ByteBuf;
import net.minecraft.block.ITileEntityProvider;
import net.minecraft.block.SoundType;
import net.minecraft.block.material.MapColor;
import net.minecraft.block.state.IBlockState;
import net.minecraft.client.util.ITooltipFlag;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.ITickable;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.RayTraceResult;
import net.minecraft.util.text.TextFormatting;
import net.minecraft.world.World;
import net.minecraftforge.fluids.FluidStack;
import nl.melonstudios.create.block.BlockDisplayLink;
import nl.melonstudios.create.block.BlockEncasedShaftBase;
import nl.melonstudios.create.block.fluid.BlockGlassFluidPipe;
import nl.melonstudios.create.kinetics.KineticNetwork;
import nl.melonstudios.create.tileentity.IDisplaySource;
import nl.melonstudios.create.tileentity.TileEntityDisplayLink;
import nl.melonstudios.create.tileentity.TileEntityKinetic;
import nl.melonstudios.create.tileentity.fluid.TileEntityGlassFluidPipe;
import nl.melonstudios.create.tileentity.marker.ITileEntityWithSubInteractions;
import nl.melonstudios.create.util.SubInteractionBox;

import javax.annotation.Nullable;
import java.io.IOException;
import java.util.*;

/**
 * Dynamometer: an inline shaft in a brass case with a dial. It measures the load that flows through it (the SU of
 * everything on its far side), the speed, and keeps a history (64 samples; scroll the period: 1 s .. 1 min per
 * sample). Flow Meter: a pipe segment with a counter that measures what pumps move through it (mB/t).
 * Both are Display Link sources: text (value + unit) or, after a wrench, a history graph drawn across the display board.
 */
public final class Meters {
    private Meters() { }

    public static final int SAMPLES = 64;
    public static final int[] PERIODS = {20, 100, 300, 1200};
    static final String[] PERIOD_NAMES = {"1 s", "5 s", "15 s", "1 min"};

    /** shared: history ring, period, text/graph mode, the display board it feeds (found through a Display Link) */
    public static final class History {
        public final float[] v = new float[SAMPLES];
        public int head, count, period, mode;   // mode 0 text, 1 graph
        @Nullable public BlockPos board;
        float acc; int n;

        void add(float x) { this.acc += x; this.n++; }
        /** true when a sample was taken */
        boolean tick(long time) {
            if (time % PERIODS[this.period] != 0 || this.n == 0) return false;
            this.v[this.head] = this.acc / this.n; this.head = (this.head + 1) % SAMPLES; this.count = Math.min(SAMPLES, this.count + 1);
            this.acc = 0; this.n = 0;
            return true;
        }
        public float get(int i) { return this.v[((this.head - this.count + i) % SAMPLES + SAMPLES) % SAMPLES]; }   // 0 = oldest
        public float max() { float m = 0; for (int i = 0; i < this.count; i++) m = Math.max(m, this.get(i)); return m; }
        public float last() { return this.count == 0 ? 0 : this.get(this.count - 1); }

        void save(NBTTagCompound t) {
            int[] a = new int[SAMPLES]; for (int i = 0; i < SAMPLES; i++) a[i] = Float.floatToIntBits(this.v[i]);
            t.setIntArray("Hist", a); t.setInteger("Head", this.head); t.setInteger("Count", this.count); t.setInteger("Period", this.period); t.setInteger("Mode", this.mode);
            if (this.board != null) t.setLong("Board", this.board.toLong());
        }
        void load(NBTTagCompound t) {
            int[] a = t.getIntArray("Hist"); for (int i = 0; i < Math.min(SAMPLES, a.length); i++) this.v[i] = Float.intBitsToFloat(a[i]);
            this.head = t.getInteger("Head") % SAMPLES; this.count = Math.min(SAMPLES, t.getInteger("Count")); this.period = t.getInteger("Period") % PERIODS.length; this.mode = t.getInteger("Mode") & 1;
            this.board = t.hasKey("Board") ? BlockPos.fromLong(t.getLong("Board")) : null;
        }

        /** a Display Link sitting on this block: the board it targets */
        @Nullable
        static BlockPos findBoard(World w, BlockPos pos) {
            for (EnumFacing f : EnumFacing.VALUES) {
                BlockPos p = pos.offset(f);
                IBlockState s = w.getBlockState(p);
                if (!(s.getBlock() instanceof BlockDisplayLink) || s.getValue(BlockDisplayLink.FACING) != f) continue;
                TileEntity te = w.getTileEntity(p);
                if (te instanceof TileEntityDisplayLink && ((TileEntityDisplayLink) te).target != null) return ((TileEntityDisplayLink) te).target;
            }
            return null;
        }

        SubInteractionBox.ScrollInteraction scroll(TileEntity te, String what) {
            return (p, sneak, held, dir) -> {
                if (!SubInteractionBox.Helper.basicScrollRequirements(held, sneak)) return false;
                this.period = (this.period + (dir > 0 ? 1 : PERIODS.length - 1)) % PERIODS.length;
                if (!te.getWorld().isRemote) Ws.say(te.getWorld(), te.getPos(), what + " history: one sample every " + PERIOD_NAMES[this.period] + " (" + span(this.period) + " shown)");
                return true;
            };
        }

        static String span(int period) { int s = PERIODS[period] * SAMPLES / 20; return s >= 60 ? s / 60 + " min" : s + " s"; }
    }

    static String si(float x) { return x >= 10000 ? String.format("%.1fK", x / 1000) : String.valueOf(Math.round(x)); }

    // ================================================================== dynamometer
    public static class DynoBlock extends BlockEncasedShaftBase implements ITileEntityProvider {
        public DynoBlock() { super(MapColor.YELLOW, SoundType.METAL); this.setHardness(2F); }
        @Nullable @Override public TileEntity createNewTileEntity(World w, int meta) { return new DynoTE(); }

        @Override
        public boolean onWrenched(World w, BlockPos pos, IBlockState s, EnumFacing side, float hx, float hy, float hz) {
            TileEntity te = w.getTileEntity(pos);
            if (!(te instanceof DynoTE) || side.getAxis() == s.getValue(AXIS)) return super.onWrenched(w, pos, s, side, hx, hy, hz);
            if (!w.isRemote) { History h = ((DynoTE) te).hist; h.mode ^= 1; ((DynoTE) te).sync(); Ws.say(w, pos, "Display boards show: " + (h.mode == 0 ? "numbers" : "history graph")); }
            return true;
        }

        @Override
        public List<String> getGoggleInfo(World w, BlockPos pos, IBlockState s) {
            List<String> l = new ArrayList<>(super.getGoggleInfo(w, pos, s));
            TileEntity te = w.getTileEntity(pos);
            if (te instanceof DynoTE) {
                DynoTE d = (DynoTE) te;
                l.add(TextFormatting.GRAY + "Dynamometer");
                l.add(TextFormatting.GRAY + " Load through it: " + TextFormatting.AQUA + si(d.load) + " SU" + TextFormatting.GRAY + " at " + TextFormatting.AQUA + Math.round(d.rpm()) + " RPM");
                l.add(TextFormatting.GRAY + " Network: " + TextFormatting.AQUA + si(d.stress) + " / " + si(d.capacity) + " SU");
                l.add(TextFormatting.GRAY + " Peak (last " + History.span(d.hist.period) + "): " + TextFormatting.AQUA + si(d.hist.max()) + " SU");
                l.add(TextFormatting.GRAY + " Display: " + TextFormatting.AQUA + (d.hist.mode == 0 ? "numbers" : "history graph") + TextFormatting.DARK_GRAY + " (wrench)");
            }
            return l;
        }

        @Override
        public void addInformation(ItemStack st, @Nullable World w, List<String> tip, ITooltipFlag f) {
            super.addInformation(st, w, tip, f);
            tip.add(TextFormatting.GRAY + "Measures the stress flowing through it (everything on");
            tip.add(TextFormatting.GRAY + "its far side) and keeps a history. A Display Link on it");
            tip.add(TextFormatting.GRAY + "shows numbers, or a graph (wrench). Scroll the period.");
        }
    }

    public static class DynoTE extends TileEntityKinetic implements IDisplaySource, ITileEntityWithSubInteractions {
        public final History hist = new History();
        public float load, needle, prevNeedle;
        private final List<SubInteractionBox> boxes = new ArrayList<>();

        public DynoTE() {
            SubInteractionBox.ScrollInteraction s = this.hist.scroll(this, "Dynamometer");
            for (EnumFacing f : EnumFacing.HORIZONTALS) this.boxes.add(SubInteractionBox.Helper.createCenteredSide(f, 0.2F, s));
        }

        @Override public Collection<SubInteractionBox> getSubInteractionBoxes() { return this.boxes; }

        float rpm() { return Math.abs(this.getSpeed()); }

        /** the graph is drawn over a board that may be off-screen from the meter */
        @Override protected net.minecraft.util.math.AxisAlignedBB createRenderBoundingBox() { return INFINITE_EXTENT_AABB; }

        /** SU of the network members on the far side of us (away from where our rotation comes from) */
        float measure() {
            if (!this.hasNetwork() || this.source == null) return 0;
            KineticNetwork net = this.getOrCreateNetwork();
            Map<BlockPos, TileEntityKinetic> at = new HashMap<>();
            for (TileEntityKinetic te : net.members.keySet()) at.put(te.getPos(), te);
            Deque<BlockPos> todo = new ArrayDeque<>();
            Set<BlockPos> seen = new HashSet<>();
            seen.add(this.pos); seen.add(this.source);
            BlockPos far = this.pos.add(this.pos.subtract(this.source));
            if (!at.containsKey(far)) return 0;
            todo.add(far); seen.add(far);
            float su = 0;
            while (!todo.isEmpty() && seen.size() < 4096) {
                BlockPos p = todo.poll();
                TileEntityKinetic te = at.get(p);
                if (te != null) su += te.calculateImpact() * Math.abs(te.getTheoreticalSpeed());   // the block's own impact (the network's cache can be stale after a reload)
                for (int dx = -1; dx <= 1; dx++) for (int dy = -1; dy <= 1; dy++) for (int dz = -1; dz <= 1; dz++) {
                    BlockPos q = p.add(dx, dy, dz);
                    if (at.containsKey(q) && seen.add(q)) todo.add(q);
                }
            }
            return su;
        }

        @Override
        public void tick() {
            super.tick();
            this.prevNeedle = this.needle;
            float target = this.capacity > 0 ? Math.min(1, this.load / Math.max(1, this.capacity)) : 0;
            this.needle += (target - this.needle) * 0.15F;
            if (this.world.isRemote) return;
            long t = this.world.getTotalWorldTime();
            if (t % 20 == 0) {
                float l = this.rpm() == 0 ? 0 : this.measure();
                if (l != this.load) { this.load = l; this.sync(); }
                BlockPos b = History.findBoard(this.world, this.pos);
                if (!Objects.equals(b, this.hist.board)) { this.hist.board = b; this.sync(); }
            }
            this.hist.add(this.load);
            if (this.hist.tick(t)) this.sync();
        }

        @Override
        public String displayText() {
            if (this.hist.mode == 1) return "|";   // the graph is drawn over the board (client renderer)
            return "LOAD " + si(this.load) + " SU|" + Math.round(this.rpm()) + " RPM";
        }

        @Override public NBTTagCompound writeToNBT(NBTTagCompound n) { super.writeToNBT(n); this.hist.save(n); n.setFloat("Load", this.load); return n; }
        @Override public void readFromNBT(NBTTagCompound n) { super.readFromNBT(n); this.hist.load(n); this.load = n.getFloat("Load"); }
        @Override public void writePacket(TrackedByteBuf buf) throws IOException { super.writePacket(buf); NBTTagCompound n = new NBTTagCompound(); this.hist.save(n); n.setFloat("Load", this.load); Ws.putTag(buf, n); }
        @Override public void readPacket(ByteBuf buf) throws IOException { super.readPacket(buf); NBTTagCompound n = Ws.getTag(buf); BlockPos was = this.hist.board; this.hist.load(n); this.load = n.getFloat("Load"); if (!Objects.equals(was, this.hist.board)) this.invalidateRenderBoundingBox(); }
    }

    // ================================================================== flow meter
    public static class FlowBlock extends BlockGlassFluidPipe implements nl.melonstudios.create.util.interfaces.IGoggleInfo {
        public FlowBlock() { this.setSoundType(SoundType.METAL); this.setHardness(1.5F); }
        @Nullable @Override public TileEntity createNewTileEntity(World w, int meta) { return new FlowTE(); }

        @Override
        public void onFluidPassed(World w, BlockPos pos, FluidStack fluid) {
            TileEntity te = w.getTileEntity(pos);
            if (te instanceof FlowTE) ((FlowTE) te).passed(fluid);
        }

        @Override
        public boolean onWrenched(World w, BlockPos pos, IBlockState s, EnumFacing side, float hx, float hy, float hz) {
            TileEntity te = w.getTileEntity(pos);
            if (!w.isRemote && te instanceof FlowTE) { History h = ((FlowTE) te).hist; h.mode ^= 1; ((FlowTE) te).syncToClient(); Ws.say(w, pos, "Display boards show: " + (h.mode == 0 ? "numbers" : "history graph")); }
            return true;
        }

        @Override
        public boolean onBlockActivated(World w, BlockPos pos, IBlockState s, EntityPlayer p, net.minecraft.util.EnumHand hand, EnumFacing side, float hx, float hy, float hz) {
            TileEntity te = w.getTileEntity(pos);
            if (!(te instanceof FlowTE) || !p.getHeldItem(hand).isEmpty()) return false;
            if (!w.isRemote) { History h = ((FlowTE) te).hist; h.period = (h.period + 1) % PERIODS.length; ((FlowTE) te).syncToClient(); Ws.say(w, pos, "Flow Meter history: one sample every " + PERIOD_NAMES[h.period] + " (" + History.span(h.period) + " shown)"); }
            return true;
        }

        @Override
        public List<String> getGoggleInfo(World w, BlockPos pos, IBlockState s) {
            List<String> l = new ArrayList<>();
            TileEntity te = w.getTileEntity(pos);
            if (!(te instanceof FlowTE)) return l;
            FlowTE f = (FlowTE) te;
            l.add(TextFormatting.GRAY + "Flow Meter");
            l.add(TextFormatting.GRAY + " Flow: " + TextFormatting.AQUA + String.format("%.1f mB/t", f.rate) + (f.rate > 0 ? TextFormatting.GRAY + " of " + f.fluidName : ""));
            l.add(TextFormatting.GRAY + " Peak (last " + History.span(f.hist.period) + "): " + TextFormatting.AQUA + String.format("%.1f mB/t", f.hist.max()));
            l.add(TextFormatting.GRAY + " Display: " + TextFormatting.AQUA + (f.hist.mode == 0 ? "numbers" : "history graph") + TextFormatting.DARK_GRAY + " (wrench)");
            return l;
        }

        @Override public Item getItemDropped(IBlockState s, Random r, int fortune) { return Item.getItemFromBlock(this); }
        @Override public ItemStack getPickBlock(IBlockState s, RayTraceResult t, World w, BlockPos p, EntityPlayer pl) { return new ItemStack(this); }

        @Override
        public void addInformation(ItemStack st, @Nullable World w, List<String> tip, ITooltipFlag f) {
            tip.add(TextFormatting.GRAY + "A pipe segment that counts what pumps move through it");
            tip.add(TextFormatting.GRAY + "(mB per tick) and keeps a history. Right-click: period.");
            tip.add(TextFormatting.GRAY + "A Display Link on it shows numbers, or a graph (wrench).");
        }
    }

    public static class FlowTE extends TileEntityGlassFluidPipe implements IDisplaySource {
        public final History hist = new History();
        /** mB moved in the current second, and the last full second's rate in mB/t */
        int second; public float rate; public String fluidName = "";
        @Nullable public FluidStack last;

        void passed(FluidStack fs) {
            this.second += fs.amount;
            this.show(fs);
            String n = fs.getLocalizedName();
            if (!n.equals(this.fluidName)) { this.fluidName = n; this.syncToClient(); }
        }

        @Override
        public void update() {
            super.update();
            if (this.world.isRemote) return;
            long t = this.world.getTotalWorldTime();
            if (t % 20 == 0) {
                float r = this.second / 20F;
                this.second = 0;
                if (r != this.rate) { this.rate = r; this.syncToClient(); }
                BlockPos b = History.findBoard(this.world, this.pos);
                if (!Objects.equals(b, this.hist.board)) { this.hist.board = b; this.syncToClient(); }
            }
            this.hist.add(this.rate);
            if (this.hist.tick(t)) this.syncToClient();
        }

        @Override
        public String displayText() {
            if (this.hist.mode == 1) return "|";
            return (this.rate == 0 ? "NO FLOW" : this.fluidName) + "|" + (this.rate == 0 ? "0" : String.format("%.1f", this.rate)) + " MB/T";
        }

        @Override public net.minecraft.util.math.AxisAlignedBB getRenderBoundingBox() { return INFINITE_EXTENT_AABB; }

        @Override protected void writeData(NBTTagCompound tag) { super.writeData(tag); this.hist.save(tag); tag.setFloat("Rate", this.rate); tag.setString("FluidName", this.fluidName); }
        @Override protected void readData(NBTTagCompound tag) { super.readData(tag); this.hist.load(tag); this.rate = tag.getFloat("Rate"); this.fluidName = tag.getString("FluidName"); }
    }
}
