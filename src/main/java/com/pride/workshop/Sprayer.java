package com.pride.workshop;

import net.minecraft.block.Block;
import net.minecraft.block.BlockColored;
import net.minecraft.block.ITileEntityProvider;
import net.minecraft.block.SoundType;
import net.minecraft.block.material.MapColor;
import net.minecraft.block.material.Material;
import net.minecraft.block.state.IBlockState;
import net.minecraft.client.util.ITooltipFlag;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.init.SoundEvents;
import net.minecraft.item.EnumDyeColor;
import net.minecraft.item.Item;
import net.minecraft.item.ItemArmor;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.SoundCategory;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.text.TextFormatting;
import net.minecraft.world.World;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.items.CapabilityItemHandler;
import net.minecraftforge.items.IItemHandler;
import net.minecraftforge.oredict.OreDictionary;
import nl.melonstudios.create.block.BlockKineticDirectionalBase;
import nl.melonstudios.create.kinetics.contraption.accessor.IContraptionAccessor;
import nl.melonstudios.create.kinetics.contraption.IContraptionActor;
import nl.melonstudios.create.tileentity.marker.IDepot;
import nl.melonstudios.create.tileentity.marker.IHaltBeltContents;
import org.joml.Vector3fc;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;

/**
 * Paint Sprayer: a compressor (shaft in the back) and a dye canister feeding a nozzle. Fill it with dye (any one
 * colour; each dye = 8 coats). Nozzle down two blocks above a belt or depot (like a press) it stops items and
 * sprays them; pointed at a block it repaints the block in front - wool, carpet, glass and panes, terracotta,
 * concrete, vases. On a moving contraption it paints every block it passes in front of its nozzle.
 */
public final class Sprayer {
    private Sprayer() { }

    public static final int PER_DYE = 8, MAX = 64;

    static int dyeColour(ItemStack st) {
        if (st.isEmpty()) return -1;
        if (st.getItem() == Items.DYE) return EnumDyeColor.byDyeDamage(st.getMetadata()).getMetadata();
        String[] names = {"White", "Orange", "Magenta", "LightBlue", "Yellow", "Lime", "Pink", "Gray", "LightGray", "Cyan", "Purple", "Blue", "Brown", "Green", "Red", "Black"};
        for (int id : OreDictionary.getOreIDs(st)) { String n = OreDictionary.getOreName(id); for (int c = 0; c < 16; c++) if (n.equals("dye" + names[c])) return c; }
        return -1;
    }

    static final Block[] COLOURED = {Blocks.WOOL, Blocks.CARPET, Blocks.STAINED_GLASS, Blocks.STAINED_GLASS_PANE, Blocks.STAINED_HARDENED_CLAY, Blocks.CONCRETE, Blocks.CONCRETE_POWDER};

    /** the stack painted (count kept), or EMPTY if it cannot be / already is that colour */
    public static ItemStack paint(ItemStack in, int c) {
        Item i = in.getItem();
        Block b = Block.getBlockFromItem(i);
        ItemStack out = ItemStack.EMPTY;
        for (Block k : COLOURED) if (b == k && in.getMetadata() != c) out = new ItemStack(k, in.getCount(), c);
        if (b == Blocks.GLASS) out = new ItemStack(Blocks.STAINED_GLASS, in.getCount(), c);
        if (b == Blocks.GLASS_PANE) out = new ItemStack(Blocks.STAINED_GLASS_PANE, in.getCount(), c);
        if (b == Blocks.HARDENED_CLAY) out = new ItemStack(Blocks.STAINED_HARDENED_CLAY, in.getCount(), c);
        if (b == Workshop.VASE) out = new ItemStack(Workshop.PAINTED_VASE, in.getCount(), c);
        if (b == Workshop.PAINTED_VASE && in.getMetadata() != c) out = new ItemStack(Workshop.PAINTED_VASE, in.getCount(), c);
        if (i instanceof ItemArmor && ((ItemArmor) i).getArmorMaterial() == ItemArmor.ArmorMaterial.LEATHER) {
            out = in.copy();
            ((ItemArmor) i).setColor(out, EnumDyeColor.byMetadata(c).getColorValue());
        }
        return out;
    }

    /** the block state painted, or null */
    @Nullable
    static IBlockState paint(IBlockState s, int c) {
        Block b = s.getBlock();
        EnumDyeColor col = EnumDyeColor.byMetadata(c);
        for (Block k : COLOURED) if (b == k) return s.getValue(BlockColored.COLOR) == col ? null : s.withProperty(BlockColored.COLOR, col);
        if (b == Blocks.GLASS) return Blocks.STAINED_GLASS.getDefaultState().withProperty(BlockColored.COLOR, col);
        if (b == Blocks.HARDENED_CLAY) return Blocks.STAINED_HARDENED_CLAY.getDefaultState().withProperty(BlockColored.COLOR, col);
        if (b == Workshop.VASE || b == Workshop.PAINTED_VASE && Workshop.PAINTED_VASE.getMetaFromState(s) != c) return Workshop.PAINTED_VASE.getStateFromMeta(c);
        return null;
    }

    public static class SprayerBlock extends BlockKineticDirectionalBase implements ITileEntityProvider {
        public SprayerBlock() { super(Material.IRON, MapColor.ADOBE); this.setHardness(2.5F); this.setSoundType(SoundType.METAL); }
        @Override public boolean hasShaftTowards(World w, BlockPos p, IBlockState s, EnumFacing side) { return side == s.getValue(FACING).getOpposite(); }
        @Override public EnumFacing.Axis getRotationAxis(IBlockState s) { return s.getValue(FACING).getAxis(); }
        @Nullable @Override public TileEntity createNewTileEntity(World w, int meta) { return new SprayerTE(); }

        @Override
        public IBlockState getStateForPlacement(World w, BlockPos pos, EnumFacing side, float hx, float hy, float hz, int meta, EntityLivingBase placer, EnumHand hand) {
            return this.getDefaultState().withProperty(FACING, placer.isSneaking() ? side : side.getOpposite());
        }

        @Override
        public boolean onBlockActivated(World w, BlockPos pos, IBlockState s, EntityPlayer p, EnumHand hand, EnumFacing side, float hx, float hy, float hz) {
            TileEntity te = w.getTileEntity(pos);
            if (!(te instanceof SprayerTE)) return false;
            ItemStack held = p.getHeldItem(hand);
            if (dyeColour(held) < 0) return false;
            if (!w.isRemote) p.setHeldItem(hand, ((SprayerTE) te).fill(held, false));
            return true;
        }

        @Override
        public List<String> getGoggleInfo(World w, BlockPos pos, IBlockState s) {
            List<String> l = new ArrayList<>(super.getGoggleInfo(w, pos, s));
            TileEntity te = w.getTileEntity(pos);
            if (te instanceof SprayerTE) {
                SprayerTE t = (SprayerTE) te;
                l.add(TextFormatting.GRAY + "Paint Sprayer");
                l.add(TextFormatting.GRAY + " Paint: " + (t.amount == 0 ? TextFormatting.RED + "empty (right-click dye in)" : "" + TextFormatting.AQUA + t.amount + " coats of " + new ItemStack(Items.DYE, 1, EnumDyeColor.byMetadata(t.colour).getDyeDamage()).getDisplayName()));
            }
            return l;
        }

        @Override
        public void addInformation(ItemStack st, @Nullable World w, List<String> tip, ITooltipFlag f) {
            super.addInformation(st, w, tip, f);
            tip.add(TextFormatting.GRAY + "Fill it with dye (one colour, 8 coats per dye). Two blocks");
            tip.add(TextFormatting.GRAY + "above a belt or depot it paints the items passing under;");
            tip.add(TextFormatting.GRAY + "pointed at a block it repaints it. Works on contraptions.");
        }
    }

    public static class SprayerTE extends Ws.KinTE implements IHaltBeltContents, IContraptionActor {
        public int colour = -1, amount;
        public float spray, prevSpray;   // 0..1 per coat
        boolean onContraption;
        @Nullable private BlockPos lastPainted;

        private final IItemHandler dyeIn = new IItemHandler() {
            @Override public int getSlots() { return 1; }
            @Override public ItemStack getStackInSlot(int s) { return ItemStack.EMPTY; }
            @Override public ItemStack insertItem(int s, ItemStack st, boolean sim) { return SprayerTE.this.fill(st, sim); }
            @Override public ItemStack extractItem(int s, int n, boolean sim) { return ItemStack.EMPTY; }
            @Override public int getSlotLimit(int s) { return 64; }
        };

        ItemStack fill(ItemStack st, boolean sim) {
            int c = dyeColour(st);
            if (c < 0 || this.amount > 0 && c != this.colour) return st;
            int n = Math.min(st.getCount(), (MAX - this.amount) / PER_DYE);
            if (n <= 0) return st;
            if (!sim) { this.colour = c; this.amount += n * PER_DYE; this.sync(); }
            ItemStack rest = st.copy(); rest.shrink(n);
            return rest;
        }

        /** nozzle direction; on a contraption the one saved before it was picked up (linear contraptions keep it) */
        EnumFacing cached = EnumFacing.DOWN;
        EnumFacing f() {
            if (this.onContraption) return this.cached;
            IBlockState s = this.getState();
            if (s.getPropertyKeys().contains(BlockKineticDirectionalBase.FACING)) this.cached = s.getValue(BlockKineticDirectionalBase.FACING);
            return this.cached;
        }

        @Nullable IDepot depot() { return this.f() == EnumFacing.DOWN ? IDepot.get(this.world, this.pos.down(2)) : null; }

        @Override
        public boolean shouldHaltItem(ItemStack st) { return this.amount > 0 && this.rpm() > 0 && !paint(st, this.colour).isEmpty(); }

        @Override
        public void tick() {
            super.tick();
            this.prevSpray = this.spray;
            if (this.rpm() == 0 || this.amount <= 0) { this.spray = 0; return; }
            IDepot d = this.depot();
            boolean item = d != null && !paint(d.getPresentedItem(), this.colour).isEmpty();
            BlockPos front = this.pos.offset(this.f());
            boolean block = !item && d == null && paint(this.world.getBlockState(front), this.colour) != null;
            if (!item && !block) { this.spray = 0; return; }
            this.spray += Math.min(this.rpm(), 256) / 32F / 20F;   // a coat a second at 32 RPM
            EnumFacing f = this.f();
            double dist = item ? 1.6 : 0.9;
            if (this.world.isRemote) {
                for (int i = 0; i < 2; i++) Workshop.proxy.fx(this.world, Fx.DYE, this.pos.getX() + 0.5 + f.getFrontOffsetX() * 0.6, this.pos.getY() + 0.5 + f.getFrontOffsetY() * 0.6, this.pos.getZ() + 0.5 + f.getFrontOffsetZ() * 0.6,
                        f.getFrontOffsetX() * dist * 0.08, f.getFrontOffsetY() * dist * 0.08, EnumDyeColor.byMetadata(this.colour).getColorValue());
                return;
            }
            if (this.world.getTotalWorldTime() % 6 == 0) this.world.playSound(null, this.pos, SoundEvents.BLOCK_FIRE_EXTINGUISH, SoundCategory.BLOCKS, 0.12F, 1.9F);
            if (this.spray < 1) return;
            this.spray = 0;
            if (item) {
                ItemStack in = d.getPresentedItem();
                ItemStack out = paint(in, this.colour);
                int coats = Math.max(1, (in.getCount() + 7) / 8);   // a coat per 8 items
                d.setPresentedItem(out);
                this.amount = Math.max(0, this.amount - coats);
            } else {
                this.world.setBlockState(front, paint(this.world.getBlockState(front), this.colour), 3);
                this.amount--;
            }
            this.sync();
        }

        // contraption actor: paint what passes in front of the nozzle
        @Override public void setOnContraption(boolean on) { this.onContraption = on; }
        @Override public boolean isOnContraption() { return this.onContraption; }

        @Override
        public void contraptionTick(IContraptionAccessor c, World w, Vector3fc position, BlockPos at, boolean moved, Vector3fc movement) {
            if (this.amount <= 0 || this.colour < 0) return;
            BlockPos front = at.offset(this.f());
            if (w.isRemote) {
                if (w.rand.nextBoolean()) Workshop.proxy.fx(w, Fx.DYE, at.getX() + 0.5, at.getY() + 0.5, at.getZ() + 0.5, this.f().getFrontOffsetX() * 0.08, this.f().getFrontOffsetY() * 0.08, EnumDyeColor.byMetadata(this.colour).getColorValue());
                return;
            }
            if (front.equals(this.lastPainted)) return;
            IBlockState p = paint(w.getBlockState(front), this.colour);
            if (p == null) return;
            w.setBlockState(front, p, 3);
            this.lastPainted = front;
            this.amount--;
        }

        @Override public boolean hasCapability(Capability<?> c, @Nullable EnumFacing f) { return c == CapabilityItemHandler.ITEM_HANDLER_CAPABILITY || super.hasCapability(c, f); }
        @SuppressWarnings("unchecked")
        @Override public <T> T getCapability(Capability<T> c, @Nullable EnumFacing f) { return c == CapabilityItemHandler.ITEM_HANDLER_CAPABILITY ? (T) this.dyeIn : super.getCapability(c, f); }

        @Override void save(NBTTagCompound n) { n.setInteger("Colour", this.colour); n.setInteger("Amount", this.amount); if (this.world != null && !this.onContraption) this.f(); n.setInteger("Facing", this.cached.getIndex()); }
        @Override void load(NBTTagCompound n) { this.colour = n.hasKey("Colour") ? n.getInteger("Colour") : -1; this.amount = n.getInteger("Amount"); if (n.hasKey("Facing")) this.cached = EnumFacing.getFront(n.getInteger("Facing")); }
    }
}
