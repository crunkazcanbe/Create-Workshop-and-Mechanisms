package com.pride.workshop;

import com.melonstudios.melonlib.network.TrackedByteBuf;
import io.netty.buffer.ByteBuf;
import net.minecraft.block.Block;
import net.minecraft.block.ITileEntityProvider;
import net.minecraft.block.SoundType;
import net.minecraft.block.material.MapColor;
import net.minecraft.block.material.Material;
import net.minecraft.block.properties.PropertyDirection;
import net.minecraft.block.state.BlockStateContainer;
import net.minecraft.block.state.IBlockState;
import net.minecraft.client.util.ITooltipFlag;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.SoundEvents;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.SoundCategory;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.text.TextFormatting;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;
import net.minecraftforge.fml.common.registry.GameRegistry;
import nl.melonstudios.create.block.BlockChainDrive;
import nl.melonstudios.create.block.BlockEncasedShaftBase;
import nl.melonstudios.create.block.BlockKineticDirectionalBase;
import nl.melonstudios.create.event.RegisterStressValuesEvent;
import nl.melonstudios.create.kinetics.KineticNetwork;
import nl.melonstudios.create.kinetics.KineticPropagator;
import nl.melonstudios.create.tileentity.TileEntityKinetic;
import nl.melonstudios.create.tileentity.TileEntityKineticGeneratorBase;
import nl.melonstudios.create.tileentity.TileEntitySplitShaftBase;
import nl.melonstudios.create.tileentity.marker.ITileEntityWithSubInteractions;
import nl.melonstudios.create.util.SubInteractionBox;
import nl.melonstudios.create.util.interfaces.IGoggleInfo;
import nl.melonstudios.create.util.interfaces.IRotate;

import javax.annotation.Nullable;
import java.io.IOException;
import java.util.*;
import java.util.function.IntConsumer;
import java.util.function.IntSupplier;
import java.util.function.Supplier;

/**
 * Drivetrain parts (0.2): Variable-Speed Gearbox, Industrial Flywheel, Mechanical Accumulator and Mechanical
 * Oscillator are relays (they read the shaft behind them and drive their own network in front, the front's load
 * goes back onto the input as an outside load); Centrifugal Clutch, Overrunning Clutch, Torque Limiter, Brake
 * Assembly and the 4-Way Power Splitter are split shafts (Create's sequenced-gearshift relink when they change);
 * Eccentric Camshaft turns rotation into redstone pulses; Chain Tensioner keeps an encased chain drive run tight.
 */
public final class Drive {
    private Drive() { }

    // render parts (render_part_drive)
    public static final int P_VSG = 0, P_WHEEL = 1, P_SHOES = 2, P_RATCHET = 3, P_DISC = 4, P_LEVER = 5, P_SPROCKET = 6, P_ARM = 7,
            P_CRANK = 8, P_ROCKER = 9, P_LOBE = 10, P_FOLLOWER = 11, P_SPRING = 12, P_PLATES = 13;
    static final Mach.Part PARTS = Workshop.part("drive");

    static final String[] DIRS = {"Passes clockwise", "Passes counter-clockwise"};

    public static final Block VSG = Workshop.add(new RelayBlock(MapColor.YELLOW, VsgTE::new,
                    "Exact output speed: scroll the value box (1-256 RPM).", "Wrench: Fixed or Redstone throttle (signal sets", "the share of it). Shaft in at the back, out the front."), "variable_speed_gearbox"),
            FLYWHEEL = Workshop.add(new RelayBlock(MapColor.STONE, FlyTE::new,
                    "A heavy wheel that stores energy while the shaft", "behind it turns, rides out peaks (+512 SU) and keeps", "the front turning a while after the input stops."), "industrial_flywheel"),
            ACCUMULATOR = Workshop.add(new RelayBlock(MapColor.STONE, AccTE::new,
                    "The shaft behind winds a spring. A redstone pulse", "(or Auto, wrench: when the input stops) lets it", "drive the front at the set speed until it is unwound."), "mechanical_accumulator"),
            OSCILLATOR = Workshop.add(new RelayBlock(MapColor.STONE, OscTE::new,
                    "Turns the front shaft one way, then the other:", "flips every period (value box). A short redstone", "pulse on each flip - back-and-forth pistons, saws."), "mechanical_oscillator"),
            CLUTCH = Workshop.add(new AxisBlock(MapColor.STONE, false, ClutchTE::new,
                    "Engages by itself once the shaft turns at the set", "speed (value box). Wrench: Redstone engage - only", "while powered (the opposite of Create's clutch)."), "centrifugal_clutch"),
            OVERRUN = Workshop.add(new AxisBlock(MapColor.STONE, false, OverrunTE::new,
                    "A freewheel: passes rotation one way only (value", "box). Turning the other way it slips and clicks,", "the output side stands still."), "overrunning_clutch"),
            LIMITER = Workshop.add(new AxisBlock(MapColor.YELLOW, false, LimiterTE::new,
                    "Slips when the load on its far side passes the set", "limit (value box, SU), tries again after 5 s.", "Redstone out while it slips. Protects the drive."), "torque_limiter"),
            BRAKE = Workshop.add(new AxisBlock(MapColor.ADOBE, false, BrakeTE::new,
                    "Redstone 1-14 drags (a load bank: signal/15 of the", "rating, value box), 15 clamps the far side still.", "The disc heats up with what it absorbs."), "brake_assembly"),
            SPLITTER = Workshop.add(new AxisBlock(MapColor.STONE, true, SplitterTE::new,
                    "A gearbox with a lever on each of its four shafts:", "scroll a side's value box to cut that output off", "or put it back."), "power_splitter"),
            CAMSHAFT = Workshop.add(new AxisBlock(MapColor.STONE, false, CamTE::new,
                    "A shaft with cams: every lobe that passes lifts a", "follower and gives a redstone pulse. Value box:", "1-4 lobes. Faster shaft, faster pulses."), "eccentric_camshaft"),
            TENSIONER = Workshop.add(new TensionerBlock(), "chain_tensioner");

    static void init() { }

    static void tes() {
        te(VsgTE.class, "variable_speed_gearbox"); te(FlyTE.class, "industrial_flywheel"); te(AccTE.class, "mechanical_accumulator");
        te(OscTE.class, "mechanical_oscillator"); te(ClutchTE.class, "centrifugal_clutch"); te(OverrunTE.class, "overrunning_clutch");
        te(LimiterTE.class, "torque_limiter"); te(BrakeTE.class, "brake_assembly"); te(SplitterTE.class, "power_splitter");
        te(CamTE.class, "eccentric_camshaft"); te(TensionerTE.class, "chain_tensioner");
    }

    private static void te(Class<? extends TileEntity> c, String n) { GameRegistry.registerTileEntity(c, new ResourceLocation(Workshop.MODID, n)); }

    static void stress(RegisterStressValuesEvent e) {
        for (Block b : new Block[]{VSG, FLYWHEEL, ACCUMULATOR, OSCILLATOR, CLUTCH, OVERRUN, LIMITER, BRAKE, SPLITTER}) e.registerStress(b, 0F);
        e.registerStress(CAMSHAFT, 1F);
    }

    // ================================================================== shared tile hooks + value boxes
    /** what the blocks ask the tile for */
    interface Hooks extends ITileEntityWithSubInteractions {
        default void goggle(List<String> l) { }
        default boolean wrench() { return false; }
        default int redstone(EnumFacing towards) { return 0; }
        default void broken() { }
        /** value box text the renderer shows */
        default String label() { return ""; }
    }

    static String g(String k, Object v) { return TextFormatting.GRAY + " " + k + ": " + TextFormatting.AQUA + v; }

    /** number value box (wrench + scroll; sprint = x8 steps) on these faces */
    static void num(List<SubInteractionBox> boxes, TileEntityKinetic te, String title, int min, int max, int step, IntSupplier get, IntConsumer set, String unit, EnumFacing... faces) {
        SubInteractionBox.ScrollInteraction s = (p, sneak, held, dir) -> {
            if (!SubInteractionBox.Helper.basicScrollRequirements(held, sneak)) return false;
            set.accept(Math.max(min, Math.min(max, get.getAsInt() + (dir > 0 ? step : -step) * (p != null && p.isSprinting() ? 8 : 1))));
            if (!te.getWorld().isRemote) { Ws.say(te.getWorld(), te.getPos(), title + ": " + get.getAsInt() + unit); te.sync(); }
            return true;
        };
        for (EnumFacing f : faces) boxes.add(SubInteractionBox.Helper.createCenteredSide(f, 0.25F, s));
    }

    static void opt(List<SubInteractionBox> boxes, TileEntityKinetic te, String title, String[] names, IntSupplier get, IntConsumer set, EnumFacing... faces) {
        SubInteractionBox.ScrollInteraction s = (p, sneak, held, dir) -> {
            if (!SubInteractionBox.Helper.basicScrollRequirements(held, sneak)) return false;
            set.accept(Math.floorMod(get.getAsInt() + (dir > 0 ? 1 : -1), names.length));
            if (!te.getWorld().isRemote) { Ws.say(te.getWorld(), te.getPos(), title + ": " + names[get.getAsInt()]); te.sync(); }
            return true;
        };
        for (EnumFacing f : faces) boxes.add(SubInteractionBox.Helper.createCenteredSide(f, 0.25F, s));
    }

    static EnumFacing[] around(EnumFacing.Axis ax) {
        List<EnumFacing> l = new ArrayList<>();
        for (EnumFacing f : EnumFacing.VALUES) if (f.getAxis() != ax) l.add(f);
        return l.toArray(new EnumFacing[0]);
    }

    static int power(World w, BlockPos pos) { return w.isBlockIndirectlyGettingPowered(pos); }

    /** SU of the network members on the far side of te (away from its source) - the Dynamometer's walk */
    static float farLoad(TileEntityKinetic te) {
        if (!te.hasNetwork() || te.source == null) return 0;
        KineticNetwork net = te.getOrCreateNetwork();
        Map<BlockPos, TileEntityKinetic> at = new HashMap<>();
        for (TileEntityKinetic k : net.members.keySet()) at.put(k.getPos(), k);
        BlockPos pos = te.getPos(), far = pos.add(pos.subtract(te.source));
        if (!at.containsKey(far)) return 0;
        Deque<BlockPos> todo = new ArrayDeque<>();
        Set<BlockPos> seen = new HashSet<>(Arrays.asList(pos, te.source, far));
        todo.add(far);
        float su = 0;
        while (!todo.isEmpty() && seen.size() < 4096) {
            BlockPos p = todo.poll();
            TileEntityKinetic k = at.get(p);
            if (k != null) su += k.calculateImpact() * Math.abs(k.getTheoreticalSpeed());
            for (int dx = -1; dx <= 1; dx++) for (int dy = -1; dy <= 1; dy++) for (int dz = -1; dz <= 1; dz++) {
                BlockPos q = p.add(dx, dy, dz);
                if (at.containsKey(q) && seen.add(q)) todo.add(q);
            }
        }
        return su;
    }

    static void notifyPower(TileEntity te) { te.getWorld().notifyNeighborsOfStateChange(te.getPos(), te.getBlockType(), false); }

    // ================================================================== blocks
    /** shared block behaviour: value boxes, grease gun / spare bearings, wrench modes, redstone out, goggles */
    static boolean activated(World w, BlockPos pos, EntityPlayer p, EnumHand hand, float hx, float hy, float hz) {
        if (SubInteractionBox.handleInteraction(w, pos, p, false, p.isSneaking(), p.getHeldItem(hand), hx, hy, hz)) return true;
        return Eng.handleTool(w, pos, p, hand);
    }

    static int weak(IBlockAccess w, BlockPos pos, EnumFacing side) {
        TileEntity te = w.getTileEntity(pos);
        return te instanceof Hooks ? ((Hooks) te).redstone(side.getOpposite()) : 0;
    }

    /** relay: output shaft at FACING, input shaft behind it (read, not joined) */
    public static class RelayBlock extends BlockKineticDirectionalBase implements ITileEntityProvider {
        final Supplier<TileEntity> te; final String[] tip;
        public RelayBlock(MapColor c, Supplier<TileEntity> te, String... tip) {
            super(Material.IRON, c); this.setHardness(2.5F); this.setSoundType(SoundType.METAL); this.te = te; this.tip = tip;
        }
        @Override public boolean hasShaftTowards(World w, BlockPos p, IBlockState s, EnumFacing side) { return side == s.getValue(FACING); }
        @Override public EnumFacing.Axis getRotationAxis(IBlockState s) { return s.getValue(FACING).getAxis(); }
        @Nullable @Override public TileEntity createNewTileEntity(World w, int meta) { return this.te.get(); }
        /** placed against the input shaft: the output points away from it (sneak: towards) */
        @Override
        public IBlockState getStateForPlacement(World w, BlockPos pos, EnumFacing side, float hx, float hy, float hz, int meta, EntityLivingBase placer, EnumHand hand) {
            return this.getDefaultState().withProperty(FACING, placer.isSneaking() ? side.getOpposite() : side);
        }
        @Override public boolean onBlockActivated(World w, BlockPos pos, IBlockState s, EntityPlayer p, EnumHand hand, EnumFacing side, float hx, float hy, float hz) { return activated(w, pos, p, hand, hx, hy, hz); }
        @Override
        public boolean onWrenched(World w, BlockPos pos, IBlockState s, EnumFacing side, float hx, float hy, float hz) {
            TileEntity t = w.getTileEntity(pos);
            return t instanceof Hooks && ((Hooks) t).wrench() || super.onWrenched(w, pos, s, side, hx, hy, hz);
        }
        @Override public void breakBlock(World w, BlockPos pos, IBlockState s) { TileEntity t = w.getTileEntity(pos); if (t instanceof Hooks) ((Hooks) t).broken(); super.breakBlock(w, pos, s); }
        @Override public boolean canProvidePower(IBlockState s) { return true; }
        @Override public int getWeakPower(IBlockState s, IBlockAccess w, BlockPos pos, EnumFacing side) { return weak(w, pos, side); }
        @Override public int getStrongPower(IBlockState s, IBlockAccess w, BlockPos pos, EnumFacing side) { return this.getWeakPower(s, w, pos, side); }
        @Override
        public List<String> getGoggleInfo(World w, BlockPos pos, IBlockState s) {
            List<String> l = new ArrayList<>(super.getGoggleInfo(w, pos, s));
            TileEntity t = w.getTileEntity(pos);
            if (t instanceof Hooks) ((Hooks) t).goggle(l);
            return l;
        }
        @Override
        public void addInformation(ItemStack st, @Nullable World w, List<String> tip, ITooltipFlag f) {
            super.addInformation(st, w, tip, f);
            for (String t : this.tip) tip.add(TextFormatting.GRAY + t);
        }
    }

    /** encased shaft block: shaft through along AXIS (around = shafts on the 4 faces around the axis, like a gearbox) */
    public static class AxisBlock extends BlockEncasedShaftBase implements ITileEntityProvider {
        final Supplier<TileEntity> te; final String[] tip; final boolean around;
        public AxisBlock(MapColor c, boolean around, Supplier<TileEntity> te, String... tip) {
            super(c, SoundType.METAL); this.setHardness(2F); this.te = te; this.tip = tip; this.around = around;
        }
        @Override public boolean hasShaftTowards(World w, BlockPos p, IBlockState s, EnumFacing side) { return this.around != (side.getAxis() == s.getValue(AXIS)); }
        @Nullable @Override public TileEntity createNewTileEntity(World w, int meta) { return this.te.get(); }
        @Override public boolean onBlockActivated(World w, BlockPos pos, IBlockState s, EntityPlayer p, EnumHand hand, EnumFacing side, float hx, float hy, float hz) { return activated(w, pos, p, hand, hx, hy, hz); }
        @Override
        public boolean onWrenched(World w, BlockPos pos, IBlockState s, EnumFacing side, float hx, float hy, float hz) {
            TileEntity t = w.getTileEntity(pos);
            if (side.getAxis() != s.getValue(AXIS) && t instanceof Hooks && ((Hooks) t).wrench()) return true;
            return super.onWrenched(w, pos, s, side, hx, hy, hz);
        }
        @Override public void breakBlock(World w, BlockPos pos, IBlockState s) { TileEntity t = w.getTileEntity(pos); if (t instanceof Hooks) ((Hooks) t).broken(); super.breakBlock(w, pos, s); }
        @Override public boolean canProvidePower(IBlockState s) { return true; }
        @Override public int getWeakPower(IBlockState s, IBlockAccess w, BlockPos pos, EnumFacing side) { return weak(w, pos, side); }
        @Override public int getStrongPower(IBlockState s, IBlockAccess w, BlockPos pos, EnumFacing side) { return this.getWeakPower(s, w, pos, side); }
        @Override public boolean shouldCheckWeakPower(IBlockState s, IBlockAccess w, BlockPos pos, EnumFacing side) { return true; }
        @Override
        public List<String> getGoggleInfo(World w, BlockPos pos, IBlockState s) {
            List<String> l = new ArrayList<>(super.getGoggleInfo(w, pos, s));
            TileEntity t = w.getTileEntity(pos);
            if (t instanceof Hooks) ((Hooks) t).goggle(l);
            return l;
        }
        @Override
        public void addInformation(ItemStack st, @Nullable World w, List<String> tip, ITooltipFlag f) {
            super.addInformation(st, w, tip, f);
            for (String t : this.tip) tip.add(TextFormatting.GRAY + t);
        }
    }

    // ================================================================== relay (generator) base
    /** reads the shaft behind, drives its own network in front; the front's stress (+ charging) loads the input */
    public abstract static class Relay extends TileEntityKineticGeneratorBase implements Hooks {
        public float in, out, cap;
        /** extra SU drawn from the input (charging), extra SU offered at the output (stored energy) */
        float extraLoad, extraCap;
        float inLoad;
        int t;
        protected final List<SubInteractionBox> boxes = new ArrayList<>();

        @Override public Collection<SubInteractionBox> getSubInteractionBoxes() { return this.boxes; }

        public EnumFacing facing() {
            IBlockState s = this.getState();
            return s.getPropertyKeys().contains(BlockKineticDirectionalBase.FACING) ? s.getValue(BlockKineticDirectionalBase.FACING) : EnumFacing.NORTH;
        }

        @Nullable
        TileEntityKinetic input() {
            EnumFacing side = this.facing().getOpposite();
            BlockPos p = this.pos.offset(side);
            TileEntity te = this.world.getTileEntity(p);
            IBlockState s = this.world.getBlockState(p);
            if (!(te instanceof TileEntityKinetic) || !(s.getBlock() instanceof IRotate) || !((IRotate) s.getBlock()).hasShaftTowards(this.world, p, s, side.getOpposite())) return null;
            return (TileEntityKinetic) te;
        }

        /** output speed for this input speed (server, every 5 ticks); may set extraLoad / extraCap */
        abstract float compute(float in, float spare);
        void clientTick() { }

        @Override public float getGeneratedSpeed() { return this.out; }
        @Override public float calculateCapacity() { return this.lastCapacityProvided = this.out == 0 ? 0 : Math.min(this.cap, 1e6F) / Math.abs(this.out); }
        @Override public float calculateImpact() { return this.lastStressApplied = 0; }

        float outStress() { return this.out != 0 ? this.stress : 0; }

        @Override
        public void tick() {
            super.tick();
            if (this.world.isRemote) { this.clientTick(); return; }
            if (++this.t % 5 != 0) return;
            TileEntityKinetic ti = this.input();
            float na = ti == null ? 0 : ti.getSpeed();
            float spare = ti == null || na == 0 ? 0 : Math.max(0, ti.capacity - ti.stress + this.inLoad);
            this.extraLoad = 0; this.extraCap = 0;
            float o = Math.max(-256, Math.min(256, this.compute(na, spare)));
            float c = Math.max(0, spare - this.extraLoad) + this.extraCap;
            float l = (na == 0 ? 0 : Math.min(this.outStress(), spare)) + this.extraLoad;
            if (ti != null && ti.hasNetwork()) { this.inLoad = l; ti.getOrCreateNetwork().setExternalLoad(this.pos.toLong(), l, this.world.getTotalWorldTime()); }
            else this.inLoad = 0;
            boolean changed = o != this.out || Math.abs(c - this.cap) > 0.5F || na != this.in;
            this.in = na; this.cap = c;
            if (o != this.out) { this.out = o; this.updateGeneratedRotation(); }
            else if (changed && this.hasNetwork() && this.out != 0) this.notifyStressCapacityChange(this.calculateCapacity());
            if (changed || this.t % 20 == 0) this.sync();
        }

        @Override
        public void broken() {
            if (this.world == null || this.world.isRemote) return;
            TileEntityKinetic ti = this.input();
            if (ti != null && ti.hasNetwork()) ti.getOrCreateNetwork().setExternalLoad(this.pos.toLong(), 0, 0);
        }

        void base(List<String> l) {
            l.add(g("Input", Math.round(this.in) + " RPM") + TextFormatting.GRAY + "   Output: " + TextFormatting.AQUA + Math.round(this.out) + " RPM");
            if (this.out != 0) l.add(g("Can drive", Math.round(this.cap) + " SU"));
        }

        abstract void save(NBTTagCompound n);
        abstract void load(NBTTagCompound n);
        NBTTagCompound tag() { NBTTagCompound n = new NBTTagCompound(); n.setFloat("In", this.in); n.setFloat("Out", this.out); n.setFloat("Cap", this.cap); this.save(n); return n; }
        void untag(NBTTagCompound n) { this.in = n.getFloat("In"); this.out = n.getFloat("Out"); this.cap = n.getFloat("Cap"); this.load(n); }
        @Override public NBTTagCompound writeToNBT(NBTTagCompound n) { super.writeToNBT(n); n.setTag("Drive", this.tag()); return n; }
        @Override public void readFromNBT(NBTTagCompound n) { super.readFromNBT(n); this.untag(n.getCompoundTag("Drive")); }
        @Override public void writePacket(TrackedByteBuf buf) throws IOException { super.writePacket(buf); Ws.putTag(buf, this.tag()); }
        @Override public void readPacket(ByteBuf buf) throws IOException { super.readPacket(buf); this.untag(Ws.getTag(buf)); }
    }

    // ------------------------------------------------------------------ variable-speed gearbox
    public static class VsgTE extends Relay {
        public int target = 64, mode;   // 0 fixed, 1 redstone throttle
        public int signal;
        public VsgTE() { num(this.boxes, this, "Output speed", 1, 256, 1, () -> this.target, v -> this.target = v, " RPM", EnumFacing.HORIZONTALS); }
        @Override
        float compute(float in, float spare) {
            this.signal = power(this.world, this.pos);
            if (in == 0) return 0;
            float t = this.mode == 0 ? this.target : Math.round(this.target * this.signal / 15F);
            return Math.signum(in) * t;
        }
        @Override public boolean wrench() { if (!this.world.isRemote) { this.mode ^= 1; this.sync(); Ws.say(this.world, this.pos, "Variable-Speed Gearbox: " + (this.mode == 0 ? "Fixed speed" : "Redstone throttle")); } return true; }
        @Override public String label() { return this.target + " RPM"; }
        @Override
        public void goggle(List<String> l) {
            l.add(TextFormatting.GRAY + "Variable-Speed Gearbox " + TextFormatting.DARK_GRAY + (this.mode == 0 ? "(Fixed)" : "(Redstone throttle)"));
            l.add(g("Set", this.target + " RPM") + (this.mode == 1 ? TextFormatting.GRAY + "  x " + this.signal + "/15" : ""));
            this.base(l);
        }
        @Override void save(NBTTagCompound n) { n.setInteger("Target", this.target); n.setInteger("Mode", this.mode); n.setInteger("Signal", this.signal); }
        @Override void load(NBTTagCompound n) { this.target = n.hasKey("Target") ? n.getInteger("Target") : 64; this.mode = n.getInteger("Mode"); this.signal = n.getInteger("Signal"); }
    }

    // ------------------------------------------------------------------ industrial flywheel
    public static class FlyTE extends Relay {
        public static final float MAX = 200000;
        public float energy, last;
        @Override
        float compute(float in, float spare) {
            float s = this.outStress();
            if (in != 0) {
                this.last = in;
                if (this.energy < MAX) { this.extraLoad = Math.min(256, Math.max(0, spare - s)); this.energy = Math.min(MAX, this.energy + this.extraLoad * 0.25F); }
                if (this.energy > 0) { this.extraCap = 512; float over = Math.max(0, s - spare); this.energy = Math.max(0, this.energy - over * 0.25F); }
                return in;
            }
            if (this.energy <= 0 || this.last == 0) { this.last = 0; return 0; }
            this.energy = Math.max(0, this.energy - Math.max(16, s) * 0.25F);   // 5 ticks = 1/4 s
            this.extraCap = 512 + 512;
            return this.last;
        }
        @Override
        public void goggle(List<String> l) {
            l.add(TextFormatting.GRAY + "Industrial Flywheel");
            l.add(g("Stored", Math.round(100 * this.energy / MAX) + "%") + (this.in == 0 && this.out != 0 ? TextFormatting.GOLD + "  coasting" : ""));
            this.base(l);
        }
        @Override void save(NBTTagCompound n) { n.setFloat("Energy", this.energy); n.setFloat("Last", this.last); }
        @Override void load(NBTTagCompound n) { this.energy = n.getFloat("Energy"); this.last = n.getFloat("Last"); }
    }

    // ------------------------------------------------------------------ mechanical accumulator
    public static class AccTE extends Relay {
        public static final float MAX = 61440;
        public float energy, dir = 1;
        public int rpmSet = 64, mode;   // 0 pulse, 1 auto
        public boolean releasing, wasPowered;
        public AccTE() { num(this.boxes, this, "Release speed", 16, 256, 8, () -> this.rpmSet, v -> this.rpmSet = v, " RPM", EnumFacing.HORIZONTALS); }
        @Override
        float compute(float in, float spare) {
            boolean p = power(this.world, this.pos) > 0;
            if (p && !this.wasPowered && this.energy > 0) this.releasing = !this.releasing;
            this.wasPowered = p;
            if (this.mode == 1) this.releasing = in == 0 && this.energy > 0;
            if (in != 0) this.dir = Math.signum(in);
            if (this.releasing) {
                this.energy = Math.max(0, this.energy - Math.max(16, this.outStress()) * 0.25F);
                if (this.energy <= 0) { this.releasing = false; return 0; }
                this.extraCap = 256;
                return this.dir * this.rpmSet;
            }
            if (in != 0 && this.energy < MAX) { this.extraLoad = Math.min(256, spare); this.energy = Math.min(MAX, this.energy + this.extraLoad * 0.25F); }
            return 0;
        }
        @Override public boolean wrench() { if (!this.world.isRemote) { this.mode ^= 1; this.sync(); Ws.say(this.world, this.pos, "Accumulator: " + (this.mode == 0 ? "release on a redstone pulse" : "Auto - release when the input stops")); } return true; }
        @Override public String label() { return this.rpmSet + " RPM"; }
        @Override
        public void goggle(List<String> l) {
            l.add(TextFormatting.GRAY + "Mechanical Accumulator " + TextFormatting.DARK_GRAY + (this.mode == 0 ? "(redstone release)" : "(Auto)"));
            l.add(g("Wound", Math.round(100 * this.energy / MAX) + "%") + (this.releasing ? TextFormatting.GOLD + "  releasing" : this.extraLoad > 0 ? TextFormatting.GRAY + "  winding" : ""));
            this.base(l);
        }
        @Override void save(NBTTagCompound n) { n.setFloat("Energy", this.energy); n.setFloat("Dir", this.dir); n.setInteger("Rpm", this.rpmSet); n.setInteger("Mode", this.mode); n.setBoolean("Rel", this.releasing); n.setBoolean("WasP", this.wasPowered); }
        @Override void load(NBTTagCompound n) { this.energy = n.getFloat("Energy"); this.dir = n.getFloat("Dir") == 0 ? 1 : n.getFloat("Dir"); this.rpmSet = n.hasKey("Rpm") ? n.getInteger("Rpm") : 64; this.mode = n.getInteger("Mode"); this.releasing = n.getBoolean("Rel"); this.wasPowered = n.getBoolean("WasP"); }
    }

    // ------------------------------------------------------------------ mechanical oscillator
    public static class OscTE extends Relay {
        public int period = 40, timer, pulse;
        public float sign = 1;
        public OscTE() { num(this.boxes, this, "Flip every", 10, 200, 5, () -> this.period, v -> this.period = v, " ticks", EnumFacing.HORIZONTALS); }
        @Override
        float compute(float in, float spare) {
            if (in == 0) return 0;
            this.timer += 5;
            if (this.timer >= this.period) { this.timer = 0; this.sign = -this.sign; this.pulse = 2; notifyPower(this); this.world.playSound(null, this.pos, SoundEvents.BLOCK_IRON_TRAPDOOR_CLOSE, SoundCategory.BLOCKS, 0.4F, 1.4F); }
            return in * this.sign;
        }
        @Override
        public void tick() {
            super.tick();
            if (!this.world.isRemote && this.pulse > 0 && --this.pulse == 0) notifyPower(this);
        }
        @Override public int redstone(EnumFacing towards) { return this.pulse > 0 && towards.getAxis() != this.facing().getAxis() ? 15 : 0; }
        @Override public String label() { return this.period + " ticks"; }
        @Override
        public void goggle(List<String> l) {
            l.add(TextFormatting.GRAY + "Mechanical Oscillator");
            l.add(g("Flips every", this.period + " ticks (" + String.format("%.1f", this.period / 20F) + " s)"));
            this.base(l);
        }
        @Override void save(NBTTagCompound n) { n.setInteger("Period", this.period); n.setInteger("Timer", this.timer); n.setFloat("Sign", this.sign); }
        @Override void load(NBTTagCompound n) { this.period = n.hasKey("Period") ? n.getInteger("Period") : 40; this.timer = n.getInteger("Timer"); this.sign = n.getFloat("Sign") == 0 ? 1 : n.getFloat("Sign"); }
    }

    // ================================================================== switch (split shaft) base
    /** split shaft whose far side turns at applied x the near side; relinks (Create's sequenced-gearshift order) when it changes */
    public abstract static class Switch extends TileEntitySplitShaftBase implements Hooks {
        public float applied = 1;
        int t;
        private boolean reattach;
        protected final List<SubInteractionBox> boxes = new ArrayList<>();

        @Override public Collection<SubInteractionBox> getSubInteractionBoxes() { return this.boxes; }

        /** wanted modifier for the far side (server, every 10 ticks) */
        abstract float want();
        void clientTick() { }

        public EnumFacing.Axis axis() { IBlockState s = this.getState(); return s.getPropertyKeys().contains(BlockEncasedShaftBase.AXIS) ? s.getValue(BlockEncasedShaftBase.AXIS) : EnumFacing.Axis.Y; }

        @Override
        public float getRotationSpeedModifier(EnumFacing side) {
            if (!this.hasSource() || side == this.getSourceFacing()) return 1;
            return this.applied;
        }

        /** speed of the far side (for renderers) */
        public float far() { return this.getSpeed() * this.applied; }

        @Override
        public void tick() {
            super.tick();
            if (this.world.isRemote) { this.clientTick(); return; }
            if (this.reattach) { this.reattach = false; KineticPropagator.handleAdded(this.world, this.pos, this); }
            if (++this.t % 10 != 0) return;
            float w = this.want();
            if (w == this.applied) return;
            this.applied = w;
            KineticPropagator.handleRemoved(this.world, this.pos, this);
            this.reattach = true;
            this.sync();
        }

        abstract void save(NBTTagCompound n);
        abstract void load(NBTTagCompound n);
        NBTTagCompound tag() { NBTTagCompound n = new NBTTagCompound(); n.setFloat("Applied", this.applied); this.save(n); return n; }
        void untag(NBTTagCompound n) { this.applied = n.hasKey("Applied") ? n.getFloat("Applied") : this.applied; this.load(n); }
        @Override public NBTTagCompound writeToNBT(NBTTagCompound n) { super.writeToNBT(n); n.setTag("Drive", this.tag()); return n; }
        @Override public void readFromNBT(NBTTagCompound n) { super.readFromNBT(n); this.untag(n.getCompoundTag("Drive")); }
        @Override public void writePacket(TrackedByteBuf buf) throws IOException { super.writePacket(buf); Ws.putTag(buf, this.tag()); }
        @Override public void readPacket(ByteBuf buf) throws IOException { super.readPacket(buf); this.untag(Ws.getTag(buf)); }
    }

    // ------------------------------------------------------------------ centrifugal clutch
    public static class ClutchTE extends Switch {
        public int threshold = 32, mode;   // 0 speed, 1 redstone
        /** client: shoes out 0..1 */
        public float shoes, prevShoes;
        public ClutchTE() { num(this.boxes, this, "Engages at", 1, 256, 1, () -> this.threshold, v -> this.threshold = v, " RPM", EnumFacing.VALUES); }
        @Override
        float want() {
            boolean on = this.mode == 0 ? Math.abs(this.getSpeed()) >= this.threshold : power(this.world, this.pos) > 0;
            if (on != (this.applied == 1) && on) this.world.playSound(null, this.pos, SoundEvents.BLOCK_PISTON_EXTEND, SoundCategory.BLOCKS, 0.3F, 1.6F);
            return on ? 1 : 0;
        }
        @Override void clientTick() { this.prevShoes = this.shoes; this.shoes += ((this.applied == 1 ? 1 : 0) - this.shoes) * 0.25F; }
        @Override public boolean wrench() { if (!this.world.isRemote) { this.mode ^= 1; this.sync(); Ws.say(this.world, this.pos, "Clutch: " + (this.mode == 0 ? "engages at speed" : "engages while powered")); } return true; }
        @Override public String label() { return this.mode == 0 ? this.threshold + " RPM" : "Redstone"; }
        @Override
        public void goggle(List<String> l) {
            l.add(TextFormatting.GRAY + "Centrifugal Clutch " + TextFormatting.DARK_GRAY + (this.mode == 0 ? "(speed)" : "(redstone)"));
            l.add(TextFormatting.GRAY + " " + (this.applied == 1 ? TextFormatting.AQUA + "Engaged" : TextFormatting.GOLD + "Disengaged") + (this.mode == 0 ? TextFormatting.GRAY + " (at " + this.threshold + " RPM)" : ""));
        }
        @Override void save(NBTTagCompound n) { n.setInteger("Threshold", this.threshold); n.setInteger("Mode", this.mode); }
        @Override void load(NBTTagCompound n) { this.threshold = n.hasKey("Threshold") ? n.getInteger("Threshold") : 32; this.mode = n.getInteger("Mode"); }
    }

    // ------------------------------------------------------------------ overrunning clutch
    public static class OverrunTE extends Switch {
        public int dir;   // 0: positive speed passes, 1: negative
        public OverrunTE() { opt(this.boxes, this, "Overrunning Clutch", DIRS, () -> this.dir, v -> this.dir = v, EnumFacing.VALUES); }
        @Override
        float want() {
            float s = this.getSpeed();
            boolean pass = s != 0 && (s > 0) == (this.dir == 0);
            if (!pass && s != 0) this.world.playSound(null, this.pos, SoundEvents.BLOCK_WOOD_BUTTON_CLICK_ON, SoundCategory.BLOCKS, 0.25F, 1.8F);
            return pass ? 1 : 0;
        }
        @Override public String label() { return DIRS[this.dir]; }
        @Override
        public void goggle(List<String> l) {
            l.add(TextFormatting.GRAY + "Overrunning Clutch");
            l.add(g("Drives", this.dir == 0 ? "clockwise only" : "counter-clockwise only"));
            l.add(TextFormatting.GRAY + " " + (this.applied == 1 ? TextFormatting.AQUA + "Driving" : TextFormatting.GOLD + "Freewheeling"));
        }
        @Override void save(NBTTagCompound n) { n.setInteger("Dir", this.dir); }
        @Override void load(NBTTagCompound n) { this.dir = n.getInteger("Dir") & 1; }
    }

    // ------------------------------------------------------------------ torque limiter
    public static class LimiterTE extends Switch {
        public int limit = 1024, slip, trips;
        public float lastLoad;
        public LimiterTE() { num(this.boxes, this, "Slips above", 64, 16384, 64, () -> this.limit, v -> this.limit = v, " SU", EnumFacing.VALUES); }
        @Override
        float want() {
            if (this.slip > 0) {
                this.slip -= 10;
                if (this.slip > 0) {
                    this.world.playSound(null, this.pos, nl.melonstudios.create.init.SoundInit.item_sandpaper_used, SoundCategory.BLOCKS, 0.15F, 1.5F);
                    return 0;
                }
                notifyPower(this);
                return 1;
            }
            if (this.applied == 1 && this.getSpeed() != 0) {
                this.lastLoad = farLoad(this);
                if (this.lastLoad > this.limit) {
                    this.slip = 100; this.trips++;
                    this.world.playSound(null, this.pos, SoundEvents.ENTITY_ITEM_BREAK, SoundCategory.BLOCKS, 0.6F, 0.6F);
                    notifyPower(this);
                    this.sync();
                    return 0;
                }
            }
            return 1;
        }
        @Override
        void clientTick() {
            if (this.applied == 0 && this.getSpeed() != 0 && this.world.rand.nextInt(3) == 0)
                Workshop.proxy.fx(this.world, Fx.SPARK, this.pos.getX() + 0.5, this.pos.getY() + 0.5, this.pos.getZ() + 0.5, (this.world.rand.nextFloat() - .5) * .2, .1, (this.world.rand.nextFloat() - .5) * .2);
        }
        @Override public int redstone(EnumFacing towards) { return this.applied == 0 ? 15 : 0; }
        @Override public String label() { return this.limit + " SU"; }
        @Override
        public void goggle(List<String> l) {
            l.add(TextFormatting.GRAY + "Torque Limiter");
            l.add(g("Limit", this.limit + " SU") + TextFormatting.GRAY + "   Load: " + TextFormatting.AQUA + Math.round(this.lastLoad) + " SU");
            l.add(TextFormatting.GRAY + " " + (this.applied == 1 ? TextFormatting.AQUA + "Gripping" : TextFormatting.RED + "Slipping") + TextFormatting.GRAY + "   Trips: " + TextFormatting.AQUA + this.trips);
        }
        @Override void save(NBTTagCompound n) { n.setInteger("Limit", this.limit); n.setInteger("Slip", this.slip); n.setInteger("Trips", this.trips); n.setFloat("LastLoad", this.lastLoad); }
        @Override void load(NBTTagCompound n) { this.limit = n.hasKey("Limit") ? n.getInteger("Limit") : 1024; this.slip = n.getInteger("Slip"); this.trips = n.getInteger("Trips"); this.lastLoad = n.getFloat("LastLoad"); }
    }

    // ------------------------------------------------------------------ brake assembly
    public static class BrakeTE extends Switch {
        public int rating = 2048, signal;
        public float absorbed, temp = 20;
        public BrakeTE() { num(this.boxes, this, "Brake rating", 256, 16384, 256, () -> this.rating, v -> this.rating = v, " SU", EnumFacing.VALUES); }
        @Override
        float want() {
            this.signal = power(this.world, this.pos);
            float a = this.signal == 0 || this.speed == 0 ? 0 : this.signal / 15F * this.rating;
            if (this.hasNetwork()) this.getOrCreateNetwork().setExternalLoad(this.pos.toLong(), a, this.world.getTotalWorldTime());
            this.temp += a / 40F;                    // per 10 ticks
            this.temp -= (this.temp - 20) * 0.1F;
            if (a != this.absorbed || this.t % 40 == 0) { this.absorbed = a; this.sync(); }
            if (a > 0 && this.t % 40 == 0) this.world.playSound(null, this.pos, SoundEvents.BLOCK_ANVIL_PLACE, SoundCategory.BLOCKS, 0.08F + 0.1F * this.signal / 15F, 1.9F);
            return this.signal >= 15 ? 0 : 1;
        }
        @Override
        void clientTick() {
            java.util.Random r = this.world.rand;
            double x = this.pos.getX() + 0.5, y = this.pos.getY() + 0.9, z = this.pos.getZ() + 0.5;
            if (this.temp > 250 && r.nextInt(6) == 0) this.world.spawnParticle(net.minecraft.util.EnumParticleTypes.SMOKE_NORMAL, x, y, z, 0, 0.03, 0);
            if (this.absorbed > 0 && this.speed != 0 && r.nextInt(5) == 0) Workshop.proxy.fx(this.world, Fx.SPARK, x, this.pos.getY() + 0.3, z, (r.nextFloat() - .5) * .2, .08, (r.nextFloat() - .5) * .2);
        }
        @Override public void broken() { if (this.world != null && !this.world.isRemote && this.hasNetwork()) this.getOrCreateNetwork().setExternalLoad(this.pos.toLong(), 0, 0); }
        @Override public String label() { return this.rating + " SU"; }
        @Override
        public void goggle(List<String> l) {
            l.add(TextFormatting.GRAY + "Mechanical Brake Assembly");
            l.add(g("Force", this.signal == 0 ? "released" : this.signal >= 15 ? "clamped" : Math.round(100 * this.signal / 15F) + "%") + TextFormatting.GRAY + "  (rating " + this.rating + " SU)");
            l.add(g("Absorbing", Math.round(this.absorbed) + " SU"));
            l.add(TextFormatting.GRAY + " Disc temperature: " + (this.temp > 400 ? TextFormatting.RED : this.temp > 200 ? TextFormatting.GOLD : TextFormatting.AQUA) + Math.round(this.temp) + " C");
        }
        @Override void save(NBTTagCompound n) { n.setInteger("Rating", this.rating); n.setInteger("Signal", this.signal); n.setFloat("Absorbed", this.absorbed); n.setFloat("Temp", this.temp); }
        @Override void load(NBTTagCompound n) { this.rating = n.hasKey("Rating") ? n.getInteger("Rating") : 2048; this.signal = n.getInteger("Signal"); this.absorbed = n.getFloat("Absorbed"); this.temp = n.hasKey("Temp") ? n.getFloat("Temp") : 20; }
    }

    // ------------------------------------------------------------------ 4-way power splitter
    public static class SplitterTE extends Switch {
        /** per face (EnumFacing index): output on */
        public final boolean[] on = {true, true, true, true, true, true};
        public SplitterTE() {
            this.applied = 63;
            for (EnumFacing f : EnumFacing.VALUES) {
                SubInteractionBox.ScrollInteraction s = (p, sneak, held, dir) -> {
                    if (!SubInteractionBox.Helper.basicScrollRequirements(held, sneak)) return false;
                    this.on[f.getIndex()] = !this.on[f.getIndex()];
                    if (!this.world.isRemote) { Ws.say(this.world, this.pos, "Splitter " + f.getName() + " output: " + (this.on[f.getIndex()] ? "on" : "off")); this.sync(); }
                    return true;
                };
                this.boxes.add(SubInteractionBox.Helper.createCenteredSide(f, 0.25F, s));
            }
        }
        @Override
        float want() { int m = 0; for (int i = 0; i < 6; i++) if (this.on[i]) m |= 1 << i; return m; }
        /** Create's gearbox ratio (towards a face, from the source face) times the lever */
        public float ratio(EnumFacing side) {
            if (!this.hasSource()) return this.on[side.getIndex()] ? 1 : 0;
            EnumFacing src = this.getSourceFacing();
            if (side == src) return 1;
            float m = side.getAxis() == src.getAxis() ? -1 : side.getAxisDirection() == src.getAxisDirection() ? -1 : 1;
            return ((int) this.applied >> side.getIndex() & 1) != 0 ? m : 0;
        }
        @Override public float getRotationSpeedModifier(EnumFacing side) { return this.ratio(side); }
        @Override
        public void goggle(List<String> l) {
            l.add(TextFormatting.GRAY + "4-Way Power Splitter");
            StringBuilder sb = new StringBuilder();
            for (EnumFacing f : around(this.axis())) if (!this.hasSource() || f != this.getSourceFacing()) sb.append(f.getName().substring(0, 1).toUpperCase()).append(this.on[f.getIndex()] ? TextFormatting.AQUA + " on  " : TextFormatting.GOLD + " off  ").append(TextFormatting.GRAY);
            l.add(TextFormatting.GRAY + " Outputs: " + sb);
        }
        @Override void save(NBTTagCompound n) { int m = 0; for (int i = 0; i < 6; i++) if (this.on[i]) m |= 1 << i; n.setInteger("On", m); }
        @Override void load(NBTTagCompound n) { int m = n.hasKey("On") ? n.getInteger("On") : 63; for (int i = 0; i < 6; i++) this.on[i] = (m >> i & 1) != 0; }
    }

    // ================================================================== eccentric camshaft
    public static class CamTE extends Ws.KinTE implements Hooks {
        public int lobes = 2;
        public float angle, prevAngle;
        public boolean high;
        private final List<SubInteractionBox> boxes = new ArrayList<>();
        public CamTE() { num(this.boxes, this, "Lobes", 1, 4, 1, () -> this.lobes, v -> this.lobes = v, "", EnumFacing.VALUES); }
        @Override public Collection<SubInteractionBox> getSubInteractionBoxes() { return this.boxes; }

        /** follower lift 0..1 of a lobe set at this angle (degrees) */
        public static float lift(float angle, int lobes) {
            float ph = ((angle % 360 + 360) % 360) / (360F / lobes) % 1F;
            return ph < 0.3F ? (float) Math.sin(ph / 0.3F * Math.PI) : 0;
        }

        @Override
        public void tick() {
            super.tick();
            this.prevAngle = this.angle;
            this.angle = (this.angle + Math.abs(this.getSpeed()) * 0.3F) % 36000;
            if (this.world.isRemote) return;
            boolean h = this.getSpeed() != 0 && lift(this.angle, this.lobes) > 0.2F;
            if (h != this.high) {
                this.high = h; notifyPower(this);
                if (h) this.world.playSound(null, this.pos, SoundEvents.BLOCK_WOOD_BUTTON_CLICK_ON, SoundCategory.BLOCKS, 0.2F, 0.8F);
            }
        }
        @Override public int redstone(EnumFacing towards) {
            IBlockState s = this.getState();
            EnumFacing.Axis ax = s.getPropertyKeys().contains(BlockEncasedShaftBase.AXIS) ? s.getValue(BlockEncasedShaftBase.AXIS) : EnumFacing.Axis.Y;
            return this.high && towards.getAxis() != ax ? 15 : 0;
        }
        @Override public String label() { return this.lobes + (this.lobes == 1 ? " lobe" : " lobes"); }
        @Override
        public void goggle(List<String> l) {
            l.add(TextFormatting.GRAY + "Eccentric Camshaft");
            l.add(g("Lobes", this.lobes) + TextFormatting.GRAY + "   Pulses: " + TextFormatting.AQUA + String.format("%.1f/s", Math.abs(this.getSpeed()) / 60F * this.lobes));
        }
        @Override void save(NBTTagCompound n) { n.setInteger("Lobes", this.lobes); n.setBoolean("High", this.high); }
        @Override void load(NBTTagCompound n) { this.lobes = n.hasKey("Lobes") ? Math.max(1, Math.min(4, n.getInteger("Lobes"))) : 2; this.high = n.getBoolean("High"); }
    }

    // ================================================================== chain tensioner
    public static class TensionerBlock extends Block implements ITileEntityProvider, IGoggleInfo {
        /** points at the chain drive it presses on */
        public static final PropertyDirection FACING = PropertyDirection.create("facing");
        public TensionerBlock() { super(Material.IRON, MapColor.STONE); this.setHardness(1.5F); this.setSoundType(SoundType.METAL); }
        @Override protected BlockStateContainer createBlockState() { return new BlockStateContainer(this, FACING); }
        @Override public int getMetaFromState(IBlockState s) { return s.getValue(FACING).getIndex(); }
        @Override public IBlockState getStateFromMeta(int m) { return this.getDefaultState().withProperty(FACING, EnumFacing.getFront(m & 7)); }
        @Override public boolean isOpaqueCube(IBlockState s) { return false; }
        @Override public boolean isFullCube(IBlockState s) { return false; }
        @Override public net.minecraft.util.BlockRenderLayer getBlockLayer() { return net.minecraft.util.BlockRenderLayer.CUTOUT; }
        @Nullable @Override public TileEntity createNewTileEntity(World w, int meta) { return new TensionerTE(); }
        @Override
        public IBlockState getStateForPlacement(World w, BlockPos pos, EnumFacing side, float hx, float hy, float hz, int meta, EntityLivingBase placer, EnumHand hand) {
            return this.getDefaultState().withProperty(FACING, side.getOpposite());
        }
        @Override
        public AxisAlignedBB getBoundingBox(IBlockState s, IBlockAccess w, BlockPos p) {
            switch (s.getValue(FACING)) {
                case DOWN: return new AxisAlignedBB(0.125, 0, 0.125, 0.875, 0.75, 0.875);
                case UP: return new AxisAlignedBB(0.125, 0.25, 0.125, 0.875, 1, 0.875);
                case NORTH: return new AxisAlignedBB(0.125, 0.125, 0, 0.875, 0.875, 0.75);
                case SOUTH: return new AxisAlignedBB(0.125, 0.125, 0.25, 0.875, 0.875, 1);
                case WEST: return new AxisAlignedBB(0, 0.125, 0.125, 0.75, 0.875, 0.875);
                default: return new AxisAlignedBB(0.25, 0.125, 0.125, 1, 0.875, 0.875);
            }
        }
        @Override
        public List<String> getGoggleInfo(World w, BlockPos pos, IBlockState s) {
            List<String> l = new ArrayList<>();
            l.add(TextFormatting.GRAY + "Chain Tensioner");
            BlockPos d = pos.offset(s.getValue(FACING));
            if (!(w.getBlockState(d).getBlock() instanceof BlockChainDrive)) { l.add(TextFormatting.RED + " Not on an Encased Chain Drive"); return l; }
            l.add(g("Chain run", run(w, d).size() + " drives") + TextFormatting.GRAY + "   Tension: " + TextFormatting.AQUA + "OK");
            return l;
        }
        @Override
        public void addInformation(ItemStack st, @Nullable World w, List<String> tip, ITooltipFlag f) {
            tip.add(TextFormatting.GRAY + "Place it against an Encased Chain Drive: a sprung");
            tip.add(TextFormatting.GRAY + "idler keeps the whole chain run tight, so it does not");
            tip.add(TextFormatting.GRAY + "stretch and slip (engineering: chain wear).");
        }
    }

    public static class TensionerTE extends Ws.SyncTE {
        @Override public void tick() { }
        @Override void save(NBTTagCompound n) { }
        @Override void load(NBTTagCompound n) { }
        /** the chain drive pressed on, or null */
        @Nullable public TileEntityKinetic drive() {
            IBlockState s = this.st();
            if (s.getBlock() != TENSIONER) return null;
            TileEntity te = this.world.getTileEntity(this.pos.offset(s.getValue(TensionerBlock.FACING)));
            return te instanceof TileEntityKinetic ? (TileEntityKinetic) te : null;
        }
    }

    /** the chain drives in one run with this one (same axis, side by side) */
    static Set<BlockPos> run(World w, BlockPos start) {
        Set<BlockPos> seen = new HashSet<>();
        IBlockState s0 = w.getBlockState(start);
        if (!(s0.getBlock() instanceof BlockChainDrive)) return seen;
        EnumFacing.Axis ax = s0.getValue(BlockChainDrive.AXIS);
        Deque<BlockPos> todo = new ArrayDeque<>();
        todo.add(start); seen.add(start);
        while (!todo.isEmpty() && seen.size() < 64) {
            BlockPos p = todo.poll();
            for (EnumFacing f : EnumFacing.VALUES) {
                if (f.getAxis() == ax) continue;
                BlockPos q = p.offset(f);
                IBlockState s = w.getBlockState(q);
                if (s.getBlock() instanceof BlockChainDrive && s.getValue(BlockChainDrive.AXIS) == ax && seen.add(q)) todo.add(q);
            }
        }
        return seen;
    }

    /** engineering system: is the chain run through this encased chain drive held tight by a Chain Tensioner? */
    public static boolean tensioned(World w, BlockPos chainDrive) {
        for (BlockPos p : run(w, chainDrive))
            for (EnumFacing f : EnumFacing.VALUES) {
                IBlockState s = w.getBlockState(p.offset(f));
                if (s.getBlock() == TENSIONER && s.getValue(TensionerBlock.FACING) == f.getOpposite()) return true;
            }
        return false;
    }
}
