package com.pride.workshop;

import net.minecraft.block.Block;
import net.minecraft.block.BlockColored;
import net.minecraft.block.ITileEntityProvider;
import net.minecraft.block.SoundType;
import net.minecraft.block.material.MapColor;
import net.minecraft.block.material.Material;
import net.minecraft.block.properties.PropertyBool;
import net.minecraft.block.properties.PropertyDirection;
import net.minecraft.block.state.BlockStateContainer;
import net.minecraft.block.state.IBlockState;
import net.minecraft.client.util.ITooltipFlag;
import net.minecraft.creativetab.CreativeTabs;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.init.SoundEvents;
import net.minecraft.inventory.InventoryHelper;
import net.minecraft.item.EnumDyeColor;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.NonNullList;
import net.minecraft.util.SoundCategory;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.text.TextFormatting;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.FluidTank;
import net.minecraftforge.fluids.capability.CapabilityFluidHandler;
import net.minecraftforge.items.CapabilityItemHandler;
import net.minecraftforge.items.IItemHandler;
import net.minecraftforge.items.ItemHandlerHelper;
import net.minecraftforge.items.ItemStackHandler;
import nl.melonstudios.create.block.BlockBlazeBurner;
import nl.melonstudios.create.block.BlockKineticBase;
import nl.melonstudios.create.tileentity.marker.ITileEntityWithSubInteractions;
import nl.melonstudios.create.util.SubInteractionBox;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;

/**
 * Potter's Wheel + Kiln. The wheel (shaft from below) throws clay balls into greenware: a flower pot, a vase or a
 * stack of roof tiles - scroll the shape on its side with a wrench. Greenware is wet; dry it with a Drying fan
 * before the kiln, or a quarter of it cracks. The Kiln fires a batch of six: greenware, clay, bricks, glass, stone,
 * glazed terracotta. Heat: a Blaze Burner under it (kindled 1x, seething 2x), or Engine Engineer fuel piped in,
 * or furnace fuel in its firebox; Mechanical Bellows make it hotter.
 */
public final class Pottery {
    private Pottery() { }

    public static final String[] SHAPES = {"Flower Pot", "Vase", "Roof Tiles"};
    static final int[] CLAY = {3, 4, 3};

    public static boolean isDry(ItemStack st) { return st.hasTagCompound() && st.getTagCompound().getBoolean("Dry"); }
    public static ItemStack dry(ItemStack st) { st.setTagInfo("Dry", new net.minecraft.nbt.NBTTagByte((byte) 1)); return st; }

    /** wet greenware of a shape: one item with metas 0..2 */
    public static class Greenware extends Item {
        public Greenware() { this.setHasSubtypes(true); }
        @Override public String getUnlocalizedName(ItemStack st) { return "item." + Workshop.MODID + ".greenware_" + st.getMetadata(); }
        @Override public String getItemStackDisplayName(ItemStack st) { return (isDry(st) ? "Dry " : "Wet ") + net.minecraft.util.text.translation.I18n.translateToLocal(this.getUnlocalizedName(st) + ".name"); }
        @Override
        public void getSubItems(CreativeTabs tab, NonNullList<ItemStack> l) {
            if (!this.isInCreativeTab(tab)) return;
            for (int i = 0; i < SHAPES.length; i++) { l.add(new ItemStack(this, 1, i)); l.add(dry(new ItemStack(this, 1, i))); }
        }
        @Override
        public void addInformation(ItemStack st, @Nullable World w, List<String> tip, ITooltipFlag f) {
            tip.add(TextFormatting.GRAY + (isDry(st) ? "Ready for the Kiln." : "Still wet: dry it with a Drying fan, or a quarter cracks in the Kiln."));
        }
    }

    // ================================================================== potter's wheel
    public static class WheelBlock extends BlockKineticBase implements ITileEntityProvider {
        static final AxisAlignedBB BOX = new AxisAlignedBB(0, 0, 0, 1, 13 / 16D, 1);
        public WheelBlock() { super(Material.WOOD, MapColor.WOOD); this.setHardness(2F); this.setSoundType(SoundType.WOOD); }
        @Override public boolean hasShaftTowards(World w, BlockPos p, IBlockState s, EnumFacing side) { return side == EnumFacing.DOWN; }
        @Override public EnumFacing.Axis getRotationAxis(IBlockState s) { return EnumFacing.Axis.Y; }
        @Nullable @Override public TileEntity createNewTileEntity(World w, int meta) { return new WheelTE(); }
        @Override public AxisAlignedBB getBoundingBox(IBlockState s, IBlockAccess w, BlockPos p) { return BOX; }

        @Override
        public boolean onBlockActivated(World w, BlockPos pos, IBlockState s, EntityPlayer p, EnumHand hand, EnumFacing side, float hx, float hy, float hz) {
            TileEntity te = w.getTileEntity(pos);
            if (!(te instanceof WheelTE)) return false;
            if (SubInteractionBox.handleInteraction(w, pos, p, false, p.isSneaking(), p.getHeldItem(hand), hx, hy, hz)) return true;
            if (w.isRemote) return true;
            WheelTE t = (WheelTE) te;
            ItemStack held = p.getHeldItem(hand);
            if (!t.inv.getStackInSlot(1).isEmpty()) ItemHandlerHelper.giveItemToPlayer(p, t.inv.extractItem(1, 64, false));
            else if (held.getItem() == Items.CLAY_BALL) p.setHeldItem(hand, t.inv.insertItem(0, held, false));
            else ItemHandlerHelper.giveItemToPlayer(p, t.inv.extractItem(0, 64, false));
            return true;
        }

        @Override
        public void breakBlock(World w, BlockPos pos, IBlockState s) {
            TileEntity te = w.getTileEntity(pos);
            if (te instanceof WheelTE) for (int i = 0; i < 2; i++) InventoryHelper.spawnItemStack(w, pos.getX(), pos.getY(), pos.getZ(), ((WheelTE) te).inv.getStackInSlot(i));
            super.breakBlock(w, pos, s);
        }

        @Override
        public List<String> getGoggleInfo(World w, BlockPos pos, IBlockState s) {
            List<String> l = new ArrayList<>(super.getGoggleInfo(w, pos, s));
            TileEntity te = w.getTileEntity(pos);
            if (te instanceof WheelTE) {
                WheelTE t = (WheelTE) te;
                l.add(TextFormatting.GRAY + "Potter's Wheel");
                l.add(TextFormatting.GRAY + " Shape: " + TextFormatting.AQUA + SHAPES[t.shape] + TextFormatting.DARK_GRAY + " (" + CLAY[t.shape] + " clay)");
                l.add(TextFormatting.GRAY + " Clay: " + TextFormatting.AQUA + t.inv.getStackInSlot(0).getCount() + (t.progress > 0 ? TextFormatting.GRAY + "   throwing " + Math.round(t.progress * 100 / WheelTE.WORK) + " %" : ""));
            }
            return l;
        }

        @Override
        public void addInformation(ItemStack st, @Nullable World w, List<String> tip, ITooltipFlag f) {
            super.addInformation(st, w, tip, f);
            tip.add(TextFormatting.GRAY + "Give it clay balls; it throws them into greenware.");
            tip.add(TextFormatting.GRAY + "Scroll the shape on its side with a wrench.");
            tip.add(TextFormatting.GRAY + "Shaft from below.");
        }
    }

    public static class WheelTE extends Ws.KinTE implements ITileEntityWithSubInteractions {
        static final float WORK = 160;
        public final ItemStackHandler inv = new ItemStackHandler(2) {
            @Override public int getSlotLimit(int s) { return s == 0 ? 16 : 64; }
            @Override public ItemStack insertItem(int s, ItemStack st, boolean sim) { return s == 0 && st.getItem() == Items.CLAY_BALL ? super.insertItem(s, st, sim) : st; }
            @Override public ItemStack extractItem(int s, int n, boolean sim) { return super.extractItem(s, n, sim); }
            @Override protected void onContentsChanged(int s) { WheelTE.this.sync(); }
        };
        private final IItemHandler outside = new IItemHandler() {
            @Override public int getSlots() { return 2; }
            @Override public ItemStack getStackInSlot(int s) { return WheelTE.this.inv.getStackInSlot(s); }
            @Override public ItemStack insertItem(int s, ItemStack st, boolean sim) { return WheelTE.this.inv.insertItem(0, st, sim); }
            @Override public ItemStack extractItem(int s, int n, boolean sim) { return s == 1 ? WheelTE.this.inv.extractItem(1, n, sim) : ItemStack.EMPTY; }
            @Override public int getSlotLimit(int s) { return 64; }
        };
        public int shape;
        public float progress, prevProgress;
        private final List<SubInteractionBox> boxes = new ArrayList<>();

        public WheelTE() {
            SubInteractionBox.ScrollInteraction scroll = (p, sneak, held, dir) -> {
                if (!SubInteractionBox.Helper.basicScrollRequirements(held, sneak)) return false;
                this.shape = (this.shape + (dir > 0 ? 1 : SHAPES.length - 1)) % SHAPES.length;
                this.progress = 0;
                if (!this.world.isRemote) { Ws.say(this.world, this.pos, "Shape: " + SHAPES[this.shape]); this.sync(); }
                return true;
            };
            for (EnumFacing f : EnumFacing.HORIZONTALS) this.boxes.add(new SubInteractionBox(0.5F + f.getFrontOffsetX() * 0.47F - 0.125F, 0.25F, 0.5F + f.getFrontOffsetZ() * 0.47F - 0.125F, 0.25F, scroll));
        }

        @Override public Collection<SubInteractionBox> getSubInteractionBoxes() { return this.boxes; }

        public ItemStack product() { return new ItemStack(Workshop.GREENWARE, 1, this.shape); }

        boolean canWork() {
            ItemStack out = this.inv.getStackInSlot(1);
            return this.inv.getStackInSlot(0).getCount() >= CLAY[this.shape] && (out.isEmpty() || ItemHandlerHelper.canItemStacksStack(out, this.product()) && out.getCount() < 64);
        }

        @Override
        public void tick() {
            super.tick();
            this.prevProgress = this.progress;
            if (this.rpm() == 0 || !this.canWork()) { if (this.progress > 0 && !this.world.isRemote && !this.canWork()) { this.progress = 0; this.sync(); } return; }
            this.progress += Math.min(this.rpm(), 128) / 16F;
            if (this.world.isRemote) {
                if (this.world.rand.nextInt(6) == 0) Workshop.proxy.fx(this.world, Fx.CLAY, this.pos.getX() + 0.5, this.pos.getY() + 1.0, this.pos.getZ() + 0.5, 0, 0, 0);
                return;
            }
            if (this.world.getTotalWorldTime() % 16 == 0) this.world.playSound(null, this.pos, SoundEvents.BLOCK_SLIME_STEP, SoundCategory.BLOCKS, 0.2F, 0.6F);
            if (this.progress < WORK) return;
            this.progress = 0; this.prevProgress = 0;
            this.inv.extractItem(0, CLAY[this.shape], false);
            ItemStack out = this.inv.getStackInSlot(1);
            if (out.isEmpty()) this.inv.setStackInSlot(1, this.product()); else out.grow(1);
            this.world.playSound(null, this.pos, SoundEvents.BLOCK_GRAVEL_PLACE, SoundCategory.BLOCKS, 0.4F, 1.4F);
            this.sync();
        }

        @Override public boolean hasCapability(Capability<?> c, @Nullable EnumFacing f) { return c == CapabilityItemHandler.ITEM_HANDLER_CAPABILITY && f != EnumFacing.DOWN || super.hasCapability(c, f); }
        @SuppressWarnings("unchecked")
        @Override public <T> T getCapability(Capability<T> c, @Nullable EnumFacing f) { return c == CapabilityItemHandler.ITEM_HANDLER_CAPABILITY && f != EnumFacing.DOWN ? (T) this.outside : super.getCapability(c, f); }

        @Override void save(NBTTagCompound n) { n.setTag("Inv", this.inv.serializeNBT()); n.setInteger("Shape", this.shape); n.setFloat("Progress", this.progress); }
        @Override void load(NBTTagCompound n) { this.inv.deserializeNBT(n.getCompoundTag("Inv")); this.shape = n.getInteger("Shape") % SHAPES.length; this.progress = n.getFloat("Progress"); }
    }

    // ================================================================== kiln
    /** what the kiln makes of a stack (one item); wet greenware may crack (handled by the kiln) */
    public static ItemStack fired(ItemStack in) {
        Item i = in.getItem();
        if (i == Workshop.GREENWARE) {
            switch (in.getMetadata()) {
                case 0: return new ItemStack(Items.FLOWER_POT);
                case 1: return new ItemStack(Workshop.VASE);
                default: return new ItemStack(Workshop.ROOF_TILES, 2);
            }
        }
        if (i == Items.CLAY_BALL) return new ItemStack(Items.BRICK);
        if (i == Item.getItemFromBlock(Blocks.CLAY)) return new ItemStack(Blocks.HARDENED_CLAY);
        if (i == Item.getItemFromBlock(Blocks.STAINED_HARDENED_CLAY)) return new ItemStack(GLAZED[in.getMetadata() & 15]);
        if (i == Item.getItemFromBlock(Blocks.NETHERRACK)) return new ItemStack(Items.NETHERBRICK);
        if (i == Item.getItemFromBlock(Blocks.SAND)) return new ItemStack(Blocks.GLASS);
        if (i == Item.getItemFromBlock(Blocks.COBBLESTONE)) return new ItemStack(Blocks.STONE);
        if (i == Item.getItemFromBlock(Blocks.STONEBRICK) && in.getMetadata() == 0) return new ItemStack(Blocks.STONEBRICK, 1, 2);
        return ItemStack.EMPTY;
    }

    static final Block[] GLAZED = {Blocks.WHITE_GLAZED_TERRACOTTA, Blocks.ORANGE_GLAZED_TERRACOTTA, Blocks.MAGENTA_GLAZED_TERRACOTTA, Blocks.LIGHT_BLUE_GLAZED_TERRACOTTA,
            Blocks.YELLOW_GLAZED_TERRACOTTA, Blocks.LIME_GLAZED_TERRACOTTA, Blocks.PINK_GLAZED_TERRACOTTA, Blocks.GRAY_GLAZED_TERRACOTTA, Blocks.SILVER_GLAZED_TERRACOTTA,
            Blocks.CYAN_GLAZED_TERRACOTTA, Blocks.PURPLE_GLAZED_TERRACOTTA, Blocks.BLUE_GLAZED_TERRACOTTA, Blocks.BROWN_GLAZED_TERRACOTTA, Blocks.GREEN_GLAZED_TERRACOTTA,
            Blocks.RED_GLAZED_TERRACOTTA, Blocks.BLACK_GLAZED_TERRACOTTA};

    public static class KilnBlock extends Block implements ITileEntityProvider, nl.melonstudios.create.util.interfaces.IGoggleInfo {
        public static final PropertyDirection FACING = net.minecraft.block.BlockHorizontal.FACING;
        public static final PropertyBool LIT = PropertyBool.create("lit");
        public KilnBlock() { super(Material.ROCK, MapColor.RED); this.setHardness(3F); this.setSoundType(SoundType.STONE); this.setDefaultState(this.getDefaultState().withProperty(LIT, false)); }
        @Override protected BlockStateContainer createBlockState() { return new BlockStateContainer(this, FACING, LIT); }
        @Override public int getMetaFromState(IBlockState s) { return s.getValue(FACING).getHorizontalIndex() | (s.getValue(LIT) ? 4 : 0); }
        @Override public IBlockState getStateFromMeta(int m) { return this.getDefaultState().withProperty(FACING, EnumFacing.getHorizontal(m & 3)).withProperty(LIT, (m & 4) != 0); }
        @Override public int getLightValue(IBlockState s, IBlockAccess w, BlockPos p) { return s.getBlock() == this && s.getValue(LIT) ? 11 : 0; }
        @Nullable @Override public TileEntity createNewTileEntity(World w, int meta) { return new KilnTE(); }
        @Override public boolean isOpaqueCube(IBlockState s) { return false; }
        @Override public boolean isFullCube(IBlockState s) { return false; }

        @Override
        public IBlockState getStateForPlacement(World w, BlockPos pos, EnumFacing side, float hx, float hy, float hz, int meta, EntityLivingBase placer, EnumHand hand) {
            return this.getDefaultState().withProperty(FACING, placer.getHorizontalFacing().getOpposite());
        }

        @Override
        public boolean onBlockActivated(World w, BlockPos pos, IBlockState s, EntityPlayer p, EnumHand hand, EnumFacing side, float hx, float hy, float hz) {
            TileEntity te = w.getTileEntity(pos);
            if (!(te instanceof KilnTE)) return false;
            if (w.isRemote) return true;
            KilnTE k = (KilnTE) te;
            ItemStack held = p.getHeldItem(hand);
            if (!held.isEmpty() && net.minecraftforge.fluids.FluidUtil.interactWithFluidHandler(p, hand, w, pos, side)) return true;
            if (!held.isEmpty() && net.minecraft.tileentity.TileEntityFurnace.isItemFuel(held) && fired(held).isEmpty()) { p.setHeldItem(hand, k.fuel.insertItem(0, held, false)); return true; }
            if (!held.isEmpty()) { p.setHeldItem(hand, ItemHandlerHelper.insertItem(k.in, held, false)); return true; }
            for (int i = 0; i < 6; i++) if (!k.out.getStackInSlot(i).isEmpty()) { ItemHandlerHelper.giveItemToPlayer(p, k.out.extractItem(i, 64, false)); return true; }
            for (int i = 5; i >= 0; i--) if (!k.in.getStackInSlot(i).isEmpty()) { ItemHandlerHelper.giveItemToPlayer(p, k.in.extractItem(i, 64, false)); return true; }
            return true;
        }

        @Override
        public void breakBlock(World w, BlockPos pos, IBlockState s) {
            TileEntity te = w.getTileEntity(pos);
            if (te instanceof KilnTE) {
                KilnTE k = (KilnTE) te;
                for (ItemStackHandler h : new ItemStackHandler[]{k.in, k.out, k.fuel})
                    for (int i = 0; i < h.getSlots(); i++) InventoryHelper.spawnItemStack(w, pos.getX(), pos.getY(), pos.getZ(), h.getStackInSlot(i));
            }
            super.breakBlock(w, pos, s);
        }

        @Override
        public void randomDisplayTick(IBlockState s, World w, BlockPos pos, java.util.Random r) {
            if (!s.getValue(LIT)) return;
            EnumFacing f = s.getValue(FACING);
            w.spawnParticle(net.minecraft.util.EnumParticleTypes.SMOKE_LARGE, pos.getX() + 0.5, pos.getY() + 1.05, pos.getZ() + 0.5, 0, 0.04, 0);
            w.spawnParticle(net.minecraft.util.EnumParticleTypes.FLAME, pos.getX() + 0.5 + f.getFrontOffsetX() * 0.52, pos.getY() + 0.3, pos.getZ() + 0.5 + f.getFrontOffsetZ() * 0.52, 0, 0, 0);
            if (r.nextInt(6) == 0) w.playSound(pos.getX() + .5, pos.getY() + .5, pos.getZ() + .5, SoundEvents.BLOCK_FURNACE_FIRE_CRACKLE, SoundCategory.BLOCKS, 0.8F, 0.8F, false);
        }

        @Override
        public List<String> getGoggleInfo(World w, BlockPos pos, IBlockState s) {
            List<String> l = new ArrayList<>();
            TileEntity te = w.getTileEntity(pos);
            if (!(te instanceof KilnTE)) return l;
            KilnTE k = (KilnTE) te;
            l.add(TextFormatting.GRAY + "Kiln");
            l.add(TextFormatting.GRAY + " Heat: " + (k.heat > 0 ? TextFormatting.GOLD + String.format("%.1fx", k.heat) + TextFormatting.GRAY + " (" + k.source + ")" : TextFormatting.RED + "cold"));
            int n = 0; for (int i = 0; i < 6; i++) n += k.in.getStackInSlot(i).isEmpty() ? 0 : 1;
            l.add(TextFormatting.GRAY + " Firing: " + TextFormatting.AQUA + n + " / 6" + TextFormatting.GRAY + (n > 0 ? "  " + Math.round(k.batchProgress() * 100) + " %" : ""));
            if (k.tank.getFluidAmount() > 0) l.add(TextFormatting.GRAY + " Fuel: " + TextFormatting.AQUA + k.tank.getFluidAmount() + " mB " + k.tank.getFluid().getLocalizedName());
            return l;
        }

        @Override
        public void addInformation(ItemStack st, @Nullable World w, List<String> tip, ITooltipFlag f) {
            tip.add(TextFormatting.GRAY + "Fires six items at once: greenware, clay, bricks, glass,");
            tip.add(TextFormatting.GRAY + "stone, glazed terracotta. Heat from a Blaze Burner below");
            tip.add(TextFormatting.GRAY + "(kindled 1x, seething 2x), piped engine fuel, or furnace");
            tip.add(TextFormatting.GRAY + "fuel. Bellows make it 1.5x hotter.");
        }
    }

    public static class KilnTE extends Ws.SyncTE {
        static final int FIRE = 300;
        public final ItemStackHandler in = new ItemStackHandler(6) {
            @Override public int getSlotLimit(int s) { return 1; }
            @Override public boolean isItemValid(int s, ItemStack st) { return !fired(st).isEmpty(); }
            @Override public ItemStack insertItem(int s, ItemStack st, boolean sim) { return this.isItemValid(s, st) ? super.insertItem(s, st, sim) : st; }
            @Override protected void onContentsChanged(int s) { if (this.getStackInSlot(s).isEmpty()) KilnTE.this.progress[s] = 0; KilnTE.this.sync(); }
        };
        public final ItemStackHandler out = new ItemStackHandler(6) { @Override protected void onContentsChanged(int s) { KilnTE.this.markDirty(); } };
        public final ItemStackHandler fuel = new ItemStackHandler(1) {
            @Override public ItemStack insertItem(int s, ItemStack st, boolean sim) { return net.minecraft.tileentity.TileEntityFurnace.isItemFuel(st) && fired(st).isEmpty() ? super.insertItem(s, st, sim) : st; }
        };
        public final FluidTank tank = new FluidTank(4000) {
            @Override public boolean canFillFluidType(FluidStack fs) { return nl.melonstudios.create.engines.Engines.fuel(fs) != null; }
            @Override protected void onContentsChanged() { KilnTE.this.markDirty(); }
        };
        private final IItemHandler outside = new IItemHandler() {   // funnels / hoppers: fill the batch, take the fired pieces
            @Override public int getSlots() { return 13; }
            @Override public ItemStack getStackInSlot(int s) { return s < 6 ? KilnTE.this.in.getStackInSlot(s) : s < 12 ? KilnTE.this.out.getStackInSlot(s - 6) : KilnTE.this.fuel.getStackInSlot(0); }
            @Override public ItemStack insertItem(int s, ItemStack st, boolean sim) {
                if (s < 6) return KilnTE.this.in.insertItem(s, st, sim);
                return s == 12 ? KilnTE.this.fuel.insertItem(0, st, sim) : st;
            }
            @Override public ItemStack extractItem(int s, int n, boolean sim) { return s >= 6 && s < 12 ? KilnTE.this.out.extractItem(s - 6, n, sim) : ItemStack.EMPTY; }
            @Override public int getSlotLimit(int s) { return s < 6 ? 1 : 64; }
        };
        public final int[] progress = new int[6];
        public float heat;
        String source = "";
        int burn;

        /** the LIT state changes with the fire: keep this tile (modded tiles refresh on any state change by default) */
        @Override public boolean shouldRefresh(World w, BlockPos p, IBlockState o, IBlockState n) { return o.getBlock() != n.getBlock(); }

        float batchProgress() { int m = 0; for (int p : this.progress) m = Math.max(m, p); return m / (float) FIRE; }

        boolean hasWork() { for (int i = 0; i < 6; i++) if (!this.in.getStackInSlot(i).isEmpty()) return true; return false; }

        /** heat multiplier available right now (consumes fuel only while firing) */
        float heatNow(boolean work) {
            IBlockState d = this.world.getBlockState(this.pos.down());
            float h = 0;
            if (d.getBlock() instanceof BlockBlazeBurner) {
                BlockBlazeBurner.Variant v = d.getValue(BlockBlazeBurner.VARIANT);
                h = v == BlockBlazeBurner.Variant.SUPERHEATED ? 2 : v == BlockBlazeBurner.Variant.HEATED ? 1 : 0;
                this.source = v == BlockBlazeBurner.Variant.SUPERHEATED ? "seething burner" : "kindled burner";
            }
            if (h == 0 && this.tank.getFluidAmount() >= 2) { h = 1.25F; this.source = "engine fuel"; if (work) this.tank.drain(2, true); }
            if (h == 0 && (this.burn > 0 || work && !this.fuel.getStackInSlot(0).isEmpty())) {
                if (this.burn <= 0) { this.burn = net.minecraft.tileentity.TileEntityFurnace.getItemBurnTime(this.fuel.getStackInSlot(0)); ItemStack f = this.fuel.extractItem(0, 1, false); if (f.getItem().hasContainerItem(f)) this.fuel.setStackInSlot(0, f.getItem().getContainerItem(f)); }
                if (work) this.burn--;
                h = 1; this.source = "firebox";
            }
            if (h > 0 && Bellows.blowing(this.world, this.pos)) { h *= 1.5F; this.source += " + bellows"; }
            return h;
        }

        @Override
        public void tick() {
            if (this.world.isRemote) return;
            boolean work = this.hasWork();
            float h = this.heatNow(work);
            boolean lit = work && h > 0;
            IBlockState s = this.world.getBlockState(this.pos);
            if (s.getBlock() instanceof KilnBlock && s.getValue(KilnBlock.LIT) != lit) this.world.setBlockState(this.pos, s.withProperty(KilnBlock.LIT, lit), 3);
            if (h != this.heat) { this.heat = h; this.sync(); }
            if (!lit) return;
            for (int i = 0; i < 6; i++) {
                ItemStack st = this.in.getStackInSlot(i);
                if (st.isEmpty()) continue;
                this.progress[i] += Math.round(h * 2);
                if (this.progress[i] < FIRE * 2) continue;
                ItemStack res = fired(st);
                if (st.getItem() == Workshop.GREENWARE && !isDry(st) && this.world.rand.nextInt(4) == 0) {
                    res = new ItemStack(Items.BRICK);   // cracked: one brick's worth saved
                    this.world.playSound(null, this.pos, SoundEvents.BLOCK_GLASS_BREAK, SoundCategory.BLOCKS, 0.5F, 0.6F);
                }
                if (!ItemHandlerHelper.insertItem(this.out, res, true).isEmpty()) { this.progress[i] = FIRE * 2; continue; }   // full: waits
                ItemHandlerHelper.insertItem(this.out, res, false);
                this.in.setStackInSlot(i, ItemStack.EMPTY);
                this.progress[i] = 0;
                this.world.playSound(null, this.pos, SoundEvents.BLOCK_FIRE_EXTINGUISH, SoundCategory.BLOCKS, 0.3F, 1.2F);
            }
            if (this.world.getTotalWorldTime() % 20 == 0) this.sync();
        }

        @Override
        public boolean hasCapability(Capability<?> c, @Nullable EnumFacing f) {
            return c == CapabilityItemHandler.ITEM_HANDLER_CAPABILITY || c == CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY || super.hasCapability(c, f);
        }

        @SuppressWarnings("unchecked")
        @Override
        public <T> T getCapability(Capability<T> c, @Nullable EnumFacing f) {
            if (c == CapabilityItemHandler.ITEM_HANDLER_CAPABILITY) return (T) this.outside;
            if (c == CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY) return (T) this.tank;
            return super.getCapability(c, f);
        }

        @Override
        void save(NBTTagCompound n) {
            n.setTag("In", this.in.serializeNBT()); n.setTag("Out", this.out.serializeNBT()); n.setTag("Fuel", this.fuel.serializeNBT());
            n.setTag("Tank", this.tank.writeToNBT(new NBTTagCompound())); n.setIntArray("Progress", this.progress); n.setFloat("Heat", this.heat);
            n.setInteger("Burn", this.burn); n.setString("Source", this.source);
        }

        @Override
        void load(NBTTagCompound n) {
            this.in.deserializeNBT(n.getCompoundTag("In")); this.out.deserializeNBT(n.getCompoundTag("Out")); this.fuel.deserializeNBT(n.getCompoundTag("Fuel"));
            this.tank.readFromNBT(n.getCompoundTag("Tank"));
            int[] p = n.getIntArray("Progress"); System.arraycopy(p, 0, this.progress, 0, Math.min(6, p.length));
            this.heat = n.getFloat("Heat"); this.burn = n.getInteger("Burn"); this.source = n.getString("Source");
        }
    }

    // ================================================================== fired pieces
    /** Terracotta Vase (plain); PaintedVase: 16 colours (the Paint Sprayer makes them) */
    public static class VaseBlock extends Block {
        static final AxisAlignedBB BOX = new AxisAlignedBB(3 / 16D, 0, 3 / 16D, 13 / 16D, 15 / 16D, 13 / 16D);
        public VaseBlock() { super(Material.ROCK, MapColor.ADOBE); this.setHardness(0.6F); this.setSoundType(SoundType.STONE); }
        @Override public boolean isOpaqueCube(IBlockState s) { return false; }
        @Override public boolean isFullCube(IBlockState s) { return false; }
        @Override public AxisAlignedBB getBoundingBox(IBlockState s, IBlockAccess w, BlockPos p) { return BOX; }
        @Override public net.minecraft.block.state.BlockFaceShape getBlockFaceShape(IBlockAccess w, IBlockState s, BlockPos p, EnumFacing f) { return net.minecraft.block.state.BlockFaceShape.UNDEFINED; }
    }

    public static class PaintedVase extends VaseBlock {
        @Override protected BlockStateContainer createBlockState() { return new BlockStateContainer(this, BlockColored.COLOR); }
        @Override public int getMetaFromState(IBlockState s) { return s.getValue(BlockColored.COLOR).getMetadata(); }
        @Override public IBlockState getStateFromMeta(int m) { return this.getDefaultState().withProperty(BlockColored.COLOR, EnumDyeColor.byMetadata(m)); }
        @Override public int damageDropped(IBlockState s) { return this.getMetaFromState(s); }
        @Override public void getSubBlocks(CreativeTabs tab, NonNullList<ItemStack> l) { for (int i = 0; i < 16; i++) l.add(new ItemStack(this, 1, i)); }
    }
}
