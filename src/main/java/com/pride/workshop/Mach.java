package com.pride.workshop;

import io.netty.buffer.ByteBuf;
import net.minecraft.block.Block;
import net.minecraft.block.ITileEntityProvider;
import net.minecraft.block.SoundType;
import net.minecraft.block.material.MapColor;
import net.minecraft.block.material.Material;
import net.minecraft.block.properties.PropertyInteger;
import net.minecraft.block.state.BlockStateContainer;
import net.minecraft.block.state.IBlockState;
import net.minecraft.client.util.ITooltipFlag;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.inventory.InventoryHelper;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.text.TextFormatting;
import net.minecraft.world.World;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.fml.common.network.ByteBufUtils;
import net.minecraftforge.fml.common.network.simpleimpl.IMessage;
import net.minecraftforge.fml.common.network.simpleimpl.IMessageHandler;
import net.minecraftforge.fml.common.network.simpleimpl.MessageContext;
import net.minecraftforge.items.CapabilityItemHandler;
import net.minecraftforge.items.IItemHandler;
import net.minecraftforge.items.ItemHandlerHelper;
import net.minecraftforge.items.ItemStackHandler;
import nl.melonstudios.create.tileentity.marker.ITileEntityWithSubInteractions;
import nl.melonstudios.create.util.SubInteractionBox;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.function.Supplier;

/**
 * 0.2 machine framework, shared by the drivetrain parts, workshop machines and sensors:
 * MBlock (horizontal kinetic block, shaft at the back / through the sides / along the front-back axis, goggles and
 * clicks go to the tile), MTE (kinetic tile with an option value box), ProcTE (one recipe at a time: input, second
 * input, output; work = RPM/16 per tick times the engineering efficiency), Part (hidden block whose variants are the
 * moving pieces a renderer draws), Config packet (a Create-style screen sends its settings to the tile).
 */
public final class Mach {
    private Mach() { }

    public static final int BACK = 0, SIDES = 1, THROUGH = 2;

    // ================================================================== block
    public static class MBlock extends Ws.HBlock implements ITileEntityProvider {
        final Supplier<TileEntity> te;
        final int shaft;
        final String[] tip;

        public MBlock(Material m, MapColor c, SoundType s, int shaft, Supplier<TileEntity> te, String... tip) {
            super(m, c);
            this.setHardness(2.5F); this.setSoundType(s);
            this.te = te; this.shaft = shaft; this.tip = tip;
        }

        @Override
        public boolean hasShaftTowards(World w, BlockPos p, IBlockState s, EnumFacing side) {
            EnumFacing f = s.getValue(FACING);
            return this.shaft == BACK ? side == f.getOpposite() : this.shaft == SIDES ? side.getAxis() == f.rotateY().getAxis() : side.getAxis() == f.getAxis();
        }

        @Override public EnumFacing.Axis getRotationAxis(IBlockState s) { return this.shaft == SIDES ? s.getValue(FACING).rotateY().getAxis() : s.getValue(FACING).getAxis(); }
        @Nullable @Override public TileEntity createNewTileEntity(World w, int meta) { return this.te.get(); }

        /** the front faces the player who places it */
        @Override
        public IBlockState getStateForPlacement(World w, BlockPos pos, EnumFacing side, float hx, float hy, float hz, int meta, EntityLivingBase placer, EnumHand hand) {
            EnumFacing f = placer.getHorizontalFacing().getOpposite();
            return this.getDefaultState().withProperty(FACING, placer.isSneaking() ? f.getOpposite() : f);
        }

        @Override
        public boolean onBlockActivated(World w, BlockPos pos, IBlockState s, EntityPlayer p, EnumHand hand, EnumFacing side, float hx, float hy, float hz) {
            TileEntity te = w.getTileEntity(pos);
            if (!(te instanceof MTE)) return false;
            if (SubInteractionBox.handleInteraction(w, pos, p, false, p.isSneaking(), p.getHeldItem(hand), hx, hy, hz)) return true;
            if (Eng.handleTool(w, pos, p, hand)) return true;
            return ((MTE) te).click(p, hand, side);
        }

        @Override
        public void breakBlock(World w, BlockPos pos, IBlockState s) {
            TileEntity te = w.getTileEntity(pos);
            if (te instanceof MTE) for (ItemStack st : ((MTE) te).drops()) InventoryHelper.spawnItemStack(w, pos.getX(), pos.getY(), pos.getZ(), st);
            if (te instanceof MTE) ((MTE) te).removed();
            super.breakBlock(w, pos, s);
        }

        @Override public boolean hasComparatorInputOverride(IBlockState s) { return true; }
        @Override
        public int getComparatorInputOverride(IBlockState s, World w, BlockPos pos) {
            TileEntity te = w.getTileEntity(pos);
            return te instanceof MTE ? ((MTE) te).comparator() : 0;
        }

        @Override public boolean canProvidePower(IBlockState s) { return true; }
        @Override
        public int getWeakPower(IBlockState s, net.minecraft.world.IBlockAccess w, BlockPos pos, EnumFacing side) {
            TileEntity te = w.getTileEntity(pos);
            return te instanceof MTE ? ((MTE) te).redstone(side.getOpposite()) : 0;
        }
        @Override public int getStrongPower(IBlockState s, net.minecraft.world.IBlockAccess w, BlockPos pos, EnumFacing side) { return this.getWeakPower(s, w, pos, side); }

        @Override
        public List<String> getGoggleInfo(World w, BlockPos pos, IBlockState s) {
            List<String> l = new ArrayList<>(super.getGoggleInfo(w, pos, s));
            TileEntity te = w.getTileEntity(pos);
            if (te instanceof MTE) ((MTE) te).goggle(l);
            return l;
        }

        @Override
        public void addInformation(ItemStack st, @Nullable World w, List<String> tip, ITooltipFlag f) {
            super.addInformation(st, w, tip, f);
            for (String t : this.tip) tip.add(TextFormatting.GRAY + t);
        }
    }

    // ================================================================== tile
    /** kinetic tile with an option value box (scrolled with a wrench, label drawn by the renderer) */
    public abstract static class MTE extends Ws.KinTE implements ITileEntityWithSubInteractions {
        public int opt;
        public String[] opts = new String[0];
        String optTitle = "";
        protected final List<SubInteractionBox> boxes = new ArrayList<>();

        /** a value box on these faces (null = the front) cycling the options */
        protected void options(String title, String[] options, EnumFacing... faces) {
            this.optTitle = title; this.opts = options;
            SubInteractionBox.ScrollInteraction s = (p, sneak, held, dir) -> {
                if (!SubInteractionBox.Helper.basicScrollRequirements(held, sneak)) return false;
                this.opt = (this.opt + (dir > 0 ? 1 : this.opts.length - 1)) % this.opts.length;
                if (!this.world.isRemote) { Ws.say(this.world, this.pos, this.optTitle + ": " + this.opts[this.opt]); this.optionChanged(); this.sync(); }
                return true;
            };
            for (EnumFacing f : faces.length == 0 ? EnumFacing.HORIZONTALS : faces) this.boxes.add(SubInteractionBox.Helper.createCenteredSide(f, 0.25F, s));
        }

        /** a number value box (Create's scroll value: wrench + scroll, sneak = x10 steps... we use Create's single step and x8 when sprinting) */
        protected void number(String title, int min, int max, int step, java.util.function.IntSupplier get, java.util.function.IntConsumer set, String unit, EnumFacing... faces) {
            SubInteractionBox.ScrollInteraction s = (p, sneak, held, dir) -> {
                if (!SubInteractionBox.Helper.basicScrollRequirements(held, sneak)) return false;
                int v = Math.max(min, Math.min(max, get.getAsInt() + (dir > 0 ? step : -step) * (p != null && p.isSprinting() ? 8 : 1)));
                set.accept(v);
                if (!this.world.isRemote) { Ws.say(this.world, this.pos, title + ": " + v + unit); this.optionChanged(); this.sync(); }
                return true;
            };
            for (EnumFacing f : faces.length == 0 ? EnumFacing.HORIZONTALS : faces) this.boxes.add(SubInteractionBox.Helper.createCenteredSide(f, 0.25F, s));
        }

        @Override public Collection<SubInteractionBox> getSubInteractionBoxes() { return this.boxes; }
        /** the value box label the renderer shows */
        public String label() { return this.opts.length == 0 ? "" : this.opts[this.opt]; }
        void optionChanged() { }

        public EnumFacing front() {
            IBlockState s = this.getState();
            return s.getPropertyKeys().contains(Ws.HBlock.FACING) ? s.getValue(Ws.HBlock.FACING) : EnumFacing.NORTH;
        }

        void goggle(List<String> l) { }
        List<ItemStack> drops() { return new ArrayList<>(); }
        boolean click(EntityPlayer p, EnumHand hand, EnumFacing side) { return false; }
        void removed() { }
        int comparator() { return 0; }
        /** weak power towards a neighbour on that side of us */
        int redstone(EnumFacing side) { return 0; }
        /** work multiplier from the engineering system (1 when it is off) */
        float eff() { return Eng.eff(this.world, this.pos); }

        @Override void save(NBTTagCompound n) { n.setInteger("Opt", this.opt); }
        @Override void load(NBTTagCompound n) { this.opt = this.opts.length == 0 ? n.getInteger("Opt") : Math.floorMod(n.getInteger("Opt"), this.opts.length); }
    }

    /** one recipe: a x input A (+ b x input B) -> out, in work units (16 per tick at 256 RPM... rpm/16 per tick) */
    public static final class Recipe {
        public final int a, b; public final ItemStack out; public final float work;
        public Recipe(int a, int b, ItemStack out, float work) { this.a = a; this.b = b; this.out = out; this.work = work; }
    }

    /**
     * processing machine: slot 0 input, 1 second input (rivets, mold...), 2 output. Funnels / hoppers put items in
     * (into 0, or 1 when it fits there) and take from 2. Right-click: put the held stack in, or take the output.
     */
    public abstract static class ProcTE extends MTE {
        public final ItemStackHandler inv = new ItemStackHandler(3) {
            @Override protected void onContentsChanged(int s) { ProcTE.this.dirtyInv = true; }
        };
        public float progress, prevProgress, work;
        /** server: last tick something was made (the renderer's cue for a strike / release) */
        public int made;
        boolean dirtyInv;
        private final IItemHandler outside = new IItemHandler() {
            @Override public int getSlots() { return 3; }
            @Override public ItemStack getStackInSlot(int s) { return ProcTE.this.inv.getStackInSlot(s); }
            @Override public ItemStack insertItem(int s, ItemStack st, boolean sim) { return ProcTE.this.insert(st, sim); }
            @Override public ItemStack extractItem(int s, int n, boolean sim) { return s == 2 ? ProcTE.this.inv.extractItem(2, n, sim) : ItemStack.EMPTY; }
            @Override public int getSlotLimit(int s) { return 64; }
        };

        /** recipe for these inputs, or null */
        @Nullable abstract Recipe find(ItemStack a, ItemStack b);
        /** can this go into slot 1 (the second input)? */
        boolean second(ItemStack st) { return false; }
        /** can this go into slot 0? (default: any item some recipe starts with, tested against an empty second slot or the current one) */
        boolean first(ItemStack st) { return this.find(ItemHandlerHelper.copyStackWithSize(st, 64), this.inv.getStackInSlot(1).isEmpty() ? ItemHandlerHelper.copyStackWithSize(st, 64) : this.inv.getStackInSlot(1)) != null || this.find(ItemHandlerHelper.copyStackWithSize(st, 64), ItemStack.EMPTY) != null; }

        ItemStack insert(ItemStack st, boolean sim) {
            if (this.second(st)) return this.inv.insertItem(1, st, sim);
            if (this.first(st)) return this.inv.insertItem(0, st, sim);
            return st;
        }

        /** a cycle finished on the server: particles / sound go here */
        void onMade(Recipe r) { }
        /** client particles while working */
        void workFx() { }
        /** extra conditions (heat, fluid...) */
        boolean ready() { return true; }
        float speed() { return Math.min(this.rpm(), 256) / 16F * this.eff(); }

        @Nullable Recipe current() {
            ItemStack a = this.inv.getStackInSlot(0);
            return a.isEmpty() ? null : this.find(a, this.inv.getStackInSlot(1));
        }

        boolean fits(ItemStack res) {
            ItemStack out = this.inv.getStackInSlot(2);
            return out.isEmpty() || ItemHandlerHelper.canItemStacksStack(out, res) && out.getCount() + res.getCount() <= out.getMaxStackSize();
        }

        public boolean busy() { return this.work > 0 && this.rpm() > 0; }

        @Override
        public void tick() {
            super.tick();
            this.prevProgress = this.progress;
            if (this.world.isRemote) {
                if (this.busy()) { this.progress += this.speed(); if (this.progress >= this.work) this.progress = this.prevProgress = 0; this.workFx(); }
                return;
            }
            Recipe r = this.current();
            boolean can = r != null && this.rpm() > 0 && this.inv.getStackInSlot(0).getCount() >= r.a && this.inv.getStackInSlot(1).getCount() >= r.b && this.fits(r.out) && this.ready();
            float w = can ? r.work : 0;
            if (w != this.work) { this.work = w; this.progress = 0; this.sync(); }
            if (can) {
                this.progress += this.speed();
                if (this.progress >= r.work) {
                    this.progress = 0;
                    this.inv.extractItem(0, r.a, false);
                    if (r.b > 0) this.inv.extractItem(1, r.b, false);
                    ItemStack out = this.inv.getStackInSlot(2);
                    if (out.isEmpty()) this.inv.setStackInSlot(2, r.out.copy()); else out.grow(r.out.getCount());
                    this.made++;
                    this.onMade(r);
                    this.dirtyInv = true;
                }
            }
            if (this.dirtyInv && this.world.getTotalWorldTime() % 4 == 0) { this.dirtyInv = false; this.sync(); }
            if (this.world.getTotalWorldTime() % 10 == 0) this.eject();
        }

        /** push finished pieces into an inventory / belt in front, or below */
        void eject() {
            ItemStack out = this.inv.getStackInSlot(2);
            if (out.isEmpty()) return;
            for (EnumFacing f : new EnumFacing[]{this.front(), EnumFacing.DOWN}) {
                TileEntity te = this.world.getTileEntity(this.pos.offset(f));
                if (te == null || !te.hasCapability(CapabilityItemHandler.ITEM_HANDLER_CAPABILITY, f.getOpposite())) continue;
                IItemHandler h = te.getCapability(CapabilityItemHandler.ITEM_HANDLER_CAPABILITY, f.getOpposite());
                if (h == null) continue;
                ItemStack rest = ItemHandlerHelper.insertItemStacked(h, out.copy(), false);
                if (rest.getCount() != out.getCount()) { this.inv.setStackInSlot(2, rest); return; }
            }
        }

        @Override
        boolean click(EntityPlayer p, EnumHand hand, EnumFacing side) {
            if (this.world.isRemote) return true;
            ItemStack held = p.getHeldItem(hand);
            if (!held.isEmpty()) {
                ItemStack rest = this.insert(held, false);
                if (rest.getCount() != held.getCount()) { p.setHeldItem(hand, rest); return true; }
            }
            for (int s : new int[]{2, 0, 1}) if (!this.inv.getStackInSlot(s).isEmpty()) { ItemHandlerHelper.giveItemToPlayer(p, this.inv.extractItem(s, 64, false)); return true; }
            return true;
        }

        @Override List<ItemStack> drops() { List<ItemStack> l = new ArrayList<>(); for (int i = 0; i < 3; i++) l.add(this.inv.getStackInSlot(i)); return l; }
        @Override int comparator() { return ItemHandlerHelper.calcRedstoneFromInventory(this.inv); }

        /** goggles: what it holds and how far the piece is */
        void gogglesInv(List<String> l) {
            for (int s = 0; s < 3; s++) {
                ItemStack st = this.inv.getStackInSlot(s);
                if (!st.isEmpty()) l.add(TextFormatting.GRAY + (s == 2 ? " Done: " : s == 1 ? " Also: " : " Input: ") + TextFormatting.AQUA + st.getCount() + "x " + st.getDisplayName());
            }
            if (this.work > 0) l.add(TextFormatting.GRAY + " Progress: " + TextFormatting.AQUA + Math.round(100 * this.progress / this.work) + "%");
            else if (this.rpm() == 0) l.add(TextFormatting.DARK_GRAY + " Needs rotation");
        }

        @Override public boolean hasCapability(Capability<?> c, @Nullable EnumFacing f) { return c == CapabilityItemHandler.ITEM_HANDLER_CAPABILITY || super.hasCapability(c, f); }
        @SuppressWarnings("unchecked")
        @Override public <T> T getCapability(Capability<T> c, @Nullable EnumFacing f) { return c == CapabilityItemHandler.ITEM_HANDLER_CAPABILITY ? (T) this.outside : super.getCapability(c, f); }

        @Override void save(NBTTagCompound n) { super.save(n); n.setTag("Inv", this.inv.serializeNBT()); n.setFloat("Progress", this.progress); n.setFloat("Work", this.work); n.setInteger("Made", this.made); }
        @Override void load(NBTTagCompound n) { super.load(n); this.inv.deserializeNBT(Ws.noSize(n.getCompoundTag("Inv"))); this.progress = n.getFloat("Progress"); this.work = n.getFloat("Work"); this.made = n.getInteger("Made"); }
    }

    // ================================================================== moving parts
    /** hidden block whose 16 variants are moving pieces drawn by renderers (one per module: drive / shop / sense / eng) */
    public static class Part extends Block {
        public static final PropertyInteger PART = PropertyInteger.create("part", 0, 15);
        public Part() { super(Material.IRON); }
        @Override protected BlockStateContainer createBlockState() { return new BlockStateContainer(this, PART); }
        @Override public int getMetaFromState(IBlockState s) { return s.getValue(PART); }
        @Override public IBlockState getStateFromMeta(int m) { return this.getDefaultState().withProperty(PART, m & 15); }
        public IBlockState of(int part) { return this.getDefaultState().withProperty(PART, part); }
    }

    /** a tile with a fluid pressure (bar) a Pressure Gauge next to it reads (the reciprocating pump) */
    public interface Pressure { float pressure(); }

    // ================================================================== screens -> tile
    /** a tile a Create-style screen configures */
    public interface Configurable { void configure(NBTTagCompound tag, EntityPlayerMP by); }

    /** client -> server: settings from a screen for the tile at pos */
    public static class ConfigMsg implements IMessage {
        BlockPos pos; NBTTagCompound tag;
        public ConfigMsg() { }
        public ConfigMsg(BlockPos pos, NBTTagCompound tag) { this.pos = pos; this.tag = tag; }
        @Override public void fromBytes(ByteBuf b) { this.pos = BlockPos.fromLong(b.readLong()); this.tag = ByteBufUtils.readTag(b); }
        @Override public void toBytes(ByteBuf b) { b.writeLong(this.pos.toLong()); ByteBufUtils.writeTag(b, this.tag); }

        public static class Handler implements IMessageHandler<ConfigMsg, IMessage> {
            @Override
            public IMessage onMessage(ConfigMsg m, MessageContext ctx) {
                EntityPlayerMP p = ctx.getServerHandler().player;
                p.getServerWorld().addScheduledTask(() -> {
                    if (m.tag == null || p.getDistanceSq(m.pos) > 64) return;
                    TileEntity te = p.world.getTileEntity(m.pos);
                    if (te instanceof Configurable) ((Configurable) te).configure(m.tag, p);
                });
                return null;
            }
        }
    }
}
