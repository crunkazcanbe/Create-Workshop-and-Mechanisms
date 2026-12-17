package com.pride.workshop;

import net.minecraft.block.ITileEntityProvider;
import net.minecraft.block.SoundType;
import net.minecraft.block.material.MapColor;
import net.minecraft.block.material.Material;
import net.minecraft.block.state.IBlockState;
import net.minecraft.client.util.ITooltipFlag;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.init.SoundEvents;
import net.minecraft.inventory.InventoryHelper;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.SoundCategory;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.text.TextFormatting;
import net.minecraft.world.World;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.items.CapabilityItemHandler;
import net.minecraftforge.items.ItemHandlerHelper;
import net.minecraftforge.items.ItemStackHandler;
import nl.melonstudios.create.block.BlockKineticHorizontalBase;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * Mechanical Sieve: an andesite frame with a mesh that a crank on the shaft shakes back and forth. Gravel, sand, red
 * sand, dirt and soul sand dropped (or funnelled) in on top are sifted one at a time; what falls through goes into
 * the inventory below, or drops out. The mesh decides how fine it sifts: String (only the coarse bits), Andesite,
 * Brass (finds the rare ones). Shaft through the frame; faster = quicker.
 */
public final class Sieve {
    private Sieve() { }

    public static final String[] MESHES = {"String Mesh", "Andesite Mesh", "Brass Mesh"};

    /** chances per mesh tier (1..3) for one input item: {output, t1, t2, t3} */
    static final class Drop {
        final ItemStack out; final float[] p;
        Drop(ItemStack out, float a, float b, float c) { this.out = out; this.p = new float[]{a, b, c}; }
    }

    static List<Drop> table(ItemStack in) {
        List<Drop> l = new ArrayList<>();
        Item i = in.getItem();
        Item ing = Workshop.ingredient();
        if (i == Item.getItemFromBlock(Blocks.GRAVEL)) {
            l.add(new Drop(new ItemStack(Items.FLINT), .25F, .3F, .35F));
            l.add(new Drop(new ItemStack(Items.IRON_NUGGET), .1F, .2F, .3F));
            l.add(new Drop(new ItemStack(ing, 1, 19), .08F, .15F, .2F));
            l.add(new Drop(new ItemStack(ing, 1, 20), 0, .1F, .15F));
            l.add(new Drop(new ItemStack(Items.GOLD_NUGGET), 0, .05F, .1F));
            l.add(new Drop(new ItemStack(Items.DIAMOND), 0, 0, .008F));
        } else if (i == Item.getItemFromBlock(Blocks.SAND) && in.getMetadata() == 0) {
            l.add(new Drop(new ItemStack(Items.CLAY_BALL), .3F, .35F, .4F));
            l.add(new Drop(new ItemStack(Items.GOLD_NUGGET), 0, .05F, .1F));
            l.add(new Drop(new ItemStack(Items.DYE, 1, 3), 0, .03F, .05F));
            l.add(new Drop(new ItemStack(Items.PRISMARINE_SHARD), 0, 0, .03F));
        } else if (i == Item.getItemFromBlock(Blocks.SAND)) {
            l.add(new Drop(new ItemStack(Items.GOLD_NUGGET), .15F, .25F, .3F));
            l.add(new Drop(new ItemStack(Items.REDSTONE), 0, .05F, .1F));
            l.add(new Drop(new ItemStack(Blocks.DEADBUSH), .05F, .05F, .05F));
        } else if (i == Item.getItemFromBlock(Blocks.DIRT)) {
            l.add(new Drop(new ItemStack(Items.WHEAT_SEEDS), .2F, .25F, .3F));
            l.add(new Drop(new ItemStack(Items.PUMPKIN_SEEDS), .05F, .07F, .08F));
            l.add(new Drop(new ItemStack(Items.MELON_SEEDS), .05F, .07F, .08F));
            l.add(new Drop(new ItemStack(Items.BEETROOT_SEEDS), .05F, .07F, .08F));
            l.add(new Drop(new ItemStack(Blocks.SAPLING, 1, 0), .03F, .05F, .06F));
            l.add(new Drop(new ItemStack(Items.POTATO), 0, .03F, .05F));
            l.add(new Drop(new ItemStack(Items.CARROT), 0, .03F, .05F));
        } else if (i == Item.getItemFromBlock(Blocks.SOUL_SAND)) {
            l.add(new Drop(new ItemStack(Items.QUARTZ), .2F, .3F, .4F));
            l.add(new Drop(new ItemStack(Items.GLOWSTONE_DUST), 0, .1F, .2F));
            l.add(new Drop(new ItemStack(Items.NETHER_WART), 0, 0, .05F));
            l.add(new Drop(new ItemStack(Items.GHAST_TEAR), 0, 0, .01F));
        }
        return l;
    }

    static boolean siftable(ItemStack st) { return !table(st).isEmpty(); }

    static int tier(ItemStack mesh) {
        for (int t = 0; t < 3; t++) if (mesh.getItem() == Workshop.MESHES[t]) return t + 1;
        return 0;
    }

    public static class SieveBlock extends Ws.HBlock implements ITileEntityProvider {
        public SieveBlock() { super(Material.IRON, MapColor.STONE); this.setHardness(2.5F); this.setSoundType(SoundType.METAL); }
        @Override public boolean hasShaftTowards(World w, BlockPos p, IBlockState s, EnumFacing side) { return side.getAxis() == s.getValue(FACING).getAxis(); }
        @Override public EnumFacing.Axis getRotationAxis(IBlockState s) { return s.getValue(FACING).getAxis(); }
        @Nullable @Override public TileEntity createNewTileEntity(World w, int meta) { return new SieveTE(); }

        @Override
        public IBlockState getStateForPlacement(World w, BlockPos pos, EnumFacing side, float hx, float hy, float hz, int meta, EntityLivingBase placer, EnumHand hand) {
            return this.getDefaultState().withProperty(FACING, placer.getHorizontalFacing().rotateY());
        }

        @Override
        public boolean onBlockActivated(World w, BlockPos pos, IBlockState s, EntityPlayer p, EnumHand hand, EnumFacing side, float hx, float hy, float hz) {
            TileEntity te = w.getTileEntity(pos);
            if (!(te instanceof SieveTE)) return false;
            if (w.isRemote) return true;
            SieveTE t = (SieveTE) te;
            ItemStack held = p.getHeldItem(hand);
            if (tier(held) > 0) {
                ItemStack old = t.mesh.getStackInSlot(0);
                t.mesh.setStackInSlot(0, held.splitStack(1));
                if (!old.isEmpty()) ItemHandlerHelper.giveItemToPlayer(p, old);
                w.playSound(null, pos, SoundEvents.ENTITY_ITEMFRAME_ADD_ITEM, SoundCategory.BLOCKS, 0.6F, 1F);
            } else if (siftable(held)) p.setHeldItem(hand, t.inv.insertItem(0, held, false));
            else if (held.isEmpty() && p.isSneaking()) ItemHandlerHelper.giveItemToPlayer(p, t.mesh.extractItem(0, 1, false));
            else if (held.isEmpty()) ItemHandlerHelper.giveItemToPlayer(p, t.inv.extractItem(0, 64, false));
            return true;
        }

        @Override
        public void breakBlock(World w, BlockPos pos, IBlockState s) {
            TileEntity te = w.getTileEntity(pos);
            if (te instanceof SieveTE) {
                InventoryHelper.spawnItemStack(w, pos.getX(), pos.getY(), pos.getZ(), ((SieveTE) te).inv.getStackInSlot(0));
                InventoryHelper.spawnItemStack(w, pos.getX(), pos.getY(), pos.getZ(), ((SieveTE) te).mesh.getStackInSlot(0));
            }
            super.breakBlock(w, pos, s);
        }

        @Override
        public List<String> getGoggleInfo(World w, BlockPos pos, IBlockState s) {
            List<String> l = new ArrayList<>(super.getGoggleInfo(w, pos, s));
            TileEntity te = w.getTileEntity(pos);
            if (te instanceof SieveTE) {
                SieveTE t = (SieveTE) te;
                ItemStack m = t.mesh.getStackInSlot(0), in = t.inv.getStackInSlot(0);
                l.add(TextFormatting.GRAY + "Mechanical Sieve");
                l.add(TextFormatting.GRAY + " Mesh: " + (m.isEmpty() ? TextFormatting.RED + "none (right-click one in)" : TextFormatting.AQUA + m.getDisplayName()));
                if (!in.isEmpty()) l.add(TextFormatting.GRAY + " Sifting: " + TextFormatting.AQUA + in.getCount() + "x " + in.getDisplayName());
            }
            return l;
        }

        @Override
        public void addInformation(ItemStack st, @Nullable World w, List<String> tip, ITooltipFlag f) {
            super.addInformation(st, w, tip, f);
            tip.add(TextFormatting.GRAY + "Right-click a mesh in, then drop gravel, sand, dirt or");
            tip.add(TextFormatting.GRAY + "soul sand on top (or funnel it in). Finds fall into the");
            tip.add(TextFormatting.GRAY + "inventory below. Finer meshes find rarer things.");
        }
    }

    public static class SieveTE extends Ws.KinTE {
        static final float WORK = 200;
        public final ItemStackHandler inv = new ItemStackHandler(1) {
            @Override public ItemStack insertItem(int s, ItemStack st, boolean sim) { return siftable(st) ? super.insertItem(s, st, sim) : st; }
            @Override protected void onContentsChanged(int s) { SieveTE.this.sync(); }
        };
        public final ItemStackHandler mesh = new ItemStackHandler(1) { @Override protected void onContentsChanged(int s) { SieveTE.this.sync(); } };
        public float progress;

        @Override
        public void tick() {
            super.tick();
            ItemStack in = this.inv.getStackInSlot(0);
            int tier = tier(this.mesh.getStackInSlot(0));
            if (!this.world.isRemote && this.world.getTotalWorldTime() % 10 == 0 && in.getCount() < 64) this.suck();
            if (this.rpm() == 0 || tier == 0 || in.isEmpty()) return;
            this.progress += Math.min(this.rpm(), 256) / 16F;
            if (this.world.isRemote) {
                if (this.world.rand.nextInt(3) == 0 && in.getItem() instanceof net.minecraft.item.ItemBlock)
                    Workshop.proxy.fx(this.world, Fx.DUST, this.pos.getX() + 0.5, this.pos.getY() + 0.3, this.pos.getZ() + 0.5, Item.getIdFromItem(in.getItem()), in.getMetadata(), 0);
                return;
            }
            if (this.world.getTotalWorldTime() % 8 == 0) this.world.playSound(null, this.pos, SoundEvents.BLOCK_SAND_STEP, SoundCategory.BLOCKS, 0.3F, 0.8F);
            if (this.progress < WORK) return;
            this.progress = 0;
            ItemStack one = this.inv.extractItem(0, 1, false);
            Random r = this.world.rand;
            for (Drop d : table(one)) if (r.nextFloat() < d.p[tier - 1]) Ws.output(this.world, this.pos.down(), EnumFacing.UP, d.out.copy());
            this.sync();
        }

        void suck() {
            for (EntityItem e : this.world.getEntitiesWithinAABB(EntityItem.class, new AxisAlignedBB(this.pos.up()).grow(0, 0.2, 0).offset(0, -0.3, 0))) {
                ItemStack rest = this.inv.insertItem(0, e.getItem(), false);
                if (rest.isEmpty()) e.setDead(); else e.setItem(rest);
            }
        }

        @Override public boolean hasCapability(Capability<?> c, @Nullable EnumFacing f) { return c == CapabilityItemHandler.ITEM_HANDLER_CAPABILITY && f != EnumFacing.DOWN || super.hasCapability(c, f); }
        @SuppressWarnings("unchecked")
        @Override public <T> T getCapability(Capability<T> c, @Nullable EnumFacing f) { return c == CapabilityItemHandler.ITEM_HANDLER_CAPABILITY && f != EnumFacing.DOWN ? (T) this.inv : super.getCapability(c, f); }

        @Override void save(NBTTagCompound n) { n.setTag("Inv", this.inv.serializeNBT()); n.setTag("Mesh", this.mesh.serializeNBT()); n.setFloat("Progress", this.progress); }
        @Override void load(NBTTagCompound n) { this.inv.deserializeNBT(n.getCompoundTag("Inv")); this.mesh.deserializeNBT(n.getCompoundTag("Mesh")); this.progress = n.getFloat("Progress"); }
    }
}
