package com.pride.workshop;

import net.minecraft.block.Block;
import net.minecraft.block.ITileEntityProvider;
import net.minecraft.block.SoundType;
import net.minecraft.block.material.MapColor;
import net.minecraft.block.material.Material;
import net.minecraft.block.state.IBlockState;
import net.minecraft.client.util.ITooltipFlag;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.init.Blocks;
import net.minecraft.init.SoundEvents;
import net.minecraft.item.Item;
import net.minecraft.item.ItemBlock;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumBlockRenderType;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.NonNullList;
import net.minecraft.util.SoundCategory;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.RayTraceResult;
import net.minecraft.util.text.TextFormatting;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;
import nl.melonstudios.create.event.RegisterStressValuesEvent;

import javax.annotation.Nullable;
import java.util.List;
import java.util.function.Consumer;

/**
 * CNC Mill: a brass gantry over an andesite bed. Put a block in, program an 8 x 8 grid of cut depths (0..3 quarters)
 * in its screen, give it rotation: the spindle walks the cells it has to cut, chips flying, and hands out a Milled
 * Block - the same material, carved. Milled Block: keeps its material and depth map (item NBT), drawn by a renderer.
 */
public final class Cnc {
    private Cnc() { }

    public static final String[] PRESETS = {"Slab", "Stairs", "Groove", "Chamfer", "Bowl", "Cross", "Clear"};
    /** work units per quarter of depth in one cell (rpm/16 per tick: 16 RPM cuts a quarter in a second) */
    static final float PER_DEPTH = 20;

    public static final Block CNC_MILL = Workshop.add(new Mach.MBlock(Material.IRON, MapColor.YELLOW, SoundType.METAL, Mach.BACK, MillTE::new,
            "Mills a block into a carved shape: put a block in,", "right-click with an empty hand to program the 8 x 8",
            "cut depths (presets: slab, stairs, groove...), and", "turn the shaft at the back. Out comes a Milled Block."), "cnc_mill");
    public static final Block MILLED_BLOCK = Workshop.add(new MilledBlock(), "milled_block");

    static Consumer<MillTE> openMill = t -> { };

    static void init() { Workshop.DECOR.add(MILLED_BLOCK); checkPresets(); }

    static void tes() { Sense.te(MillTE.class, "cnc_mill"); Sense.te(MilledTE.class, "milled_block"); }

    static void stress(RegisterStressValuesEvent e) { e.registerStress(CNC_MILL, 6F); }

    /** a preset program (row 0 = back of the block, column 0 = left looking at its front) */
    static byte[] preset(int k) {
        byte[] d = new byte[64];
        for (int r = 0; r < 8; r++) for (int c = 0; c < 8; c++) {
            int v;
            switch (k) {
                case 0: v = 2; break;                                                  // slab: top half off
                case 1: v = r >= 4 ? 2 : 0; break;                                     // stairs: front half down a step
                case 2: v = c == 3 || c == 4 ? 2 : 0; break;                           // groove down the middle
                case 3: v = r == 0 || r == 7 || c == 0 || c == 7 ? 1 : 0; break;       // chamfered edges
                case 4: { double dx = c - 3.5, dz = r - 3.5; v = Math.max(0, 3 - (int) (Math.sqrt(dx * dx + dz * dz) * 0.8)); break; }   // bowl
                case 5: v = r == 3 || r == 4 || c == 3 || c == 4 ? 1 : 0; break;       // cross
                default: v = 0;
            }
            d[r * 8 + c] = (byte) v;
        }
        return d;
    }

    static void checkPresets() {
        byte[] b = preset(4);
        if (b[3 * 8 + 3] != 3 || b[0] != 0) throw new AssertionError("CNC bowl preset");
        if (preset(1)[0] != 0 || preset(1)[63] != 2) throw new AssertionError("CNC stairs preset");
    }

    static int total(byte[] d) { int t = 0; for (byte x : d) t += x; return t; }

    /** a block item that can be milled: a full opaque cube (not our own milled block) */
    static boolean millable(ItemStack st) {
        if (!(st.getItem() instanceof ItemBlock)) return false;
        Block b = ((ItemBlock) st.getItem()).getBlock();
        if (b == MILLED_BLOCK || b instanceof ITileEntityProvider) return false;
        IBlockState s = b.getStateFromMeta(st.getItem().getMetadata(st.getMetadata()));
        return s.isFullCube() && s.isOpaqueCube();
    }

    static ItemStack milled(ItemStack work, byte[] depth, String name) {
        Block b = ((ItemBlock) work.getItem()).getBlock();
        IBlockState s = b.getStateFromMeta(work.getItem().getMetadata(work.getMetadata()));
        ItemStack out = new ItemStack(MILLED_BLOCK);
        NBTTagCompound t = new NBTTagCompound();
        t.setInteger("State", Block.getStateId(s));
        t.setByteArray("Depth", depth.clone());
        if (!name.isEmpty()) t.setString("Program", name);
        out.setTagCompound(t);
        return out;
    }

    // ================================================================== mill
    public static class MillTE extends Mach.ProcTE implements Mach.Configurable {
        public byte[] depth = preset(1);
        public String name = "Stairs";

        @Nullable
        @Override
        Mach.Recipe find(ItemStack a, ItemStack b) {
            if (!millable(a) || total(this.depth) == 0) return null;
            return new Mach.Recipe(1, 0, milled(a, this.depth, this.name), total(this.depth) * PER_DEPTH);
        }

        @Override boolean first(ItemStack st) { return millable(st); }

        /** the cell the spindle is over now (-1 = parked) and how deep it is in it (0..1) */
        public int cell(float progress) {
            float p = progress;
            for (int i = 0; i < 64; i++) {
                float c = this.depth[i] * PER_DEPTH;
                if (c <= 0) continue;
                if (p < c) return i;
                p -= c;
            }
            return -1;
        }

        @Override
        void workFx() {
            if (this.world.rand.nextInt(2) != 0) return;
            ItemStack w = this.inv.getStackInSlot(0);
            int c = this.cell(this.progress);
            if (w.isEmpty() || c < 0) return;
            float[] xz = this.cellPos(c);
            Workshop.proxy.fx(this.world, Fx.DUST, this.pos.getX() + xz[0], this.pos.getY() + 0.7, this.pos.getZ() + xz[1], Item.getIdFromItem(w.getItem()), w.getMetadata(), 0);
            if (this.world.rand.nextInt(6) == 0) this.world.playSound(this.pos.getX() + .5, this.pos.getY() + .5, this.pos.getZ() + .5, SoundEvents.BLOCK_STONE_HIT, SoundCategory.BLOCKS, 0.25F, 1.6F, false);
        }

        /** block-relative x, z of a program cell (the program faces the machine's front) */
        public float[] cellPos(int i) {
            int r = i / 8, c = i % 8;
            float u = (c + 0.5F) / 8F * 10 / 16F + 3 / 16F, v = (r + 0.5F) / 8F * 10 / 16F + 3 / 16F;   // the 10 px bed
            EnumFacing f = this.front();
            // north-authored: column -> +x when looking at the front (front is -z), row 0 at the back (+z)
            float x = 1 - u, z = 1 - v;
            switch (f) {
                case SOUTH: return new float[]{1 - x, 1 - z};
                case EAST: return new float[]{1 - z, x};
                case WEST: return new float[]{z, 1 - x};
                default: return new float[]{x, z};
            }
        }

        @Override void onMade(Mach.Recipe r) { this.world.playSound(null, this.pos, SoundEvents.BLOCK_STONE_PLACE, SoundCategory.BLOCKS, 0.6F, 1.3F); }

        @Override
        boolean click(EntityPlayer p, EnumHand hand, EnumFacing side) {
            if (p.getHeldItem(hand).isEmpty() && !p.isSneaking()) {
                if (this.world.isRemote) openMill.accept(this);
                return true;
            }
            return super.click(p, hand, side);
        }

        @Override
        public void configure(NBTTagCompound t, EntityPlayerMP by) {
            byte[] d = t.getByteArray("Depth");
            if (d.length == 64) { for (int i = 0; i < 64; i++) d[i] = (byte) Math.max(0, Math.min(3, d[i])); this.depth = d; }
            this.name = t.getString("Name");
            if (this.name.length() > 24) this.name = this.name.substring(0, 24);
            this.progress = 0;
            this.sync();
        }

        @Override
        void goggle(List<String> l) {
            l.add(TextFormatting.GRAY + "CNC Mill");
            l.add(Sense.g(" Program: ", (this.name.isEmpty() ? "unnamed" : this.name)) + TextFormatting.GRAY + " (" + total(this.depth) + " cuts)");
            this.gogglesInv(l);
        }

        @Override void save(NBTTagCompound n) { super.save(n); n.setByteArray("Depth", this.depth); n.setString("Name", this.name); }
        @Override void load(NBTTagCompound n) { super.load(n); if (n.getByteArray("Depth").length == 64) this.depth = n.getByteArray("Depth"); this.name = n.getString("Name"); }
    }

    // ================================================================== milled block
    public static class MilledBlock extends Block implements ITileEntityProvider {
        public MilledBlock() { super(Material.ROCK, MapColor.STONE); this.setHardness(1.5F); this.setResistance(6F); this.setSoundType(SoundType.STONE); }
        @Nullable @Override public TileEntity createNewTileEntity(World w, int meta) { return new MilledTE(); }
        @Override public boolean isOpaqueCube(IBlockState s) { return false; }
        @Override public boolean isFullCube(IBlockState s) { return false; }
        @Override public EnumBlockRenderType getRenderType(IBlockState s) { return EnumBlockRenderType.ENTITYBLOCK_ANIMATED; }

        @Override
        public void onBlockPlacedBy(World w, BlockPos pos, IBlockState s, EntityLivingBase placer, ItemStack st) {
            TileEntity te = w.getTileEntity(pos);
            if (te instanceof MilledTE && st.hasTagCompound()) { ((MilledTE) te).load(st.getTagCompound()); ((MilledTE) te).sync(); }
        }

        ItemStack stack(IBlockAccess w, BlockPos pos) {
            ItemStack st = new ItemStack(this);
            TileEntity te = w.getTileEntity(pos);
            if (te instanceof MilledTE) { NBTTagCompound t = new NBTTagCompound(); ((MilledTE) te).save(t); st.setTagCompound(t); }
            return st;
        }

        // keep the tile until the drops are made (the usual NBT-drop dance)
        @Override public boolean removedByPlayer(IBlockState s, World w, BlockPos pos, EntityPlayer p, boolean willHarvest) { return willHarvest || super.removedByPlayer(s, w, pos, p, false); }
        @Override public void harvestBlock(World w, EntityPlayer p, BlockPos pos, IBlockState s, @Nullable TileEntity te, ItemStack tool) { super.harvestBlock(w, p, pos, s, te, tool); w.setBlockToAir(pos); }
        @Override public void getDrops(NonNullList<ItemStack> drops, IBlockAccess w, BlockPos pos, IBlockState s, int fortune) { drops.add(this.stack(w, pos)); }
        @Override public ItemStack getPickBlock(IBlockState s, RayTraceResult t, World w, BlockPos pos, EntityPlayer p) { return this.stack(w, pos); }

        @Override
        public void addInformation(ItemStack st, @Nullable World w, List<String> tip, ITooltipFlag f) {
            if (!st.hasTagCompound()) { tip.add(TextFormatting.GRAY + "Made by a CNC Mill."); return; }
            IBlockState s = Block.getStateById(st.getTagCompound().getInteger("State"));
            tip.add(TextFormatting.GRAY + "Material: " + TextFormatting.AQUA + new ItemStack(s.getBlock(), 1, s.getBlock().damageDropped(s)).getDisplayName());
            if (st.getTagCompound().hasKey("Program")) tip.add(TextFormatting.GRAY + "Program: " + TextFormatting.AQUA + st.getTagCompound().getString("Program"));
        }
    }

    public static class MilledTE extends Ws.SyncTE {
        public int state = Block.getStateId(Blocks.STONE.getDefaultState());
        public byte[] depth = new byte[64];
        public String program = "";
        public IBlockState material() { return Block.getStateById(this.state); }
        @Override public void tick() { }
        @Override void save(NBTTagCompound n) { n.setInteger("State", this.state); n.setByteArray("Depth", this.depth); if (!this.program.isEmpty()) n.setString("Program", this.program); }
        @Override void load(NBTTagCompound n) { this.state = n.getInteger("State"); if (n.getByteArray("Depth").length == 64) this.depth = n.getByteArray("Depth"); this.program = n.getString("Program"); }
    }
}
