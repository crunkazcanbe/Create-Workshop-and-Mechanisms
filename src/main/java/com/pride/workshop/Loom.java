package com.pride.workshop;

import io.netty.buffer.ByteBuf;
import net.minecraft.block.Block;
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
import net.minecraft.inventory.InventoryHelper;
import net.minecraft.item.EnumDyeColor;
import net.minecraft.item.Item;
import net.minecraft.item.ItemBlock;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.ActionResult;
import net.minecraft.util.EnumActionResult;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.SoundCategory;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.RayTraceResult;
import net.minecraft.util.text.TextFormatting;
import net.minecraft.world.IBlockAccess;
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
import nl.melonstudios.create.block.BlockKineticHorizontalBase;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;

/**
 * Kinetic Loom: a shaft in the back works the heddles and throws the shuttle. Warp in the first slot, weft in the
 * second. Plain weaving: 4 string make a bolt of Woven Cloth, 2 wool make 3 carpets. With a Punch Card in it
 * (Jacquard-style: 8 x 8 holes you punch yourself) it weaves two wools into Patterned Rugs that carry the card's
 * pattern in the warp and weft colours.
 */
public final class Loom {
    private Loom() { }

    public static final float WORK = 240;

    static int woolColour(ItemStack st) { return st.getItem() == Item.getItemFromBlock(Blocks.WOOL) ? st.getMetadata() : -1; }

    /** what the loom would make now: {output, warp used, weft used} or null */
    @Nullable
    static Object[] recipe(ItemStack warp, ItemStack weft, ItemStack card) {
        if (!card.isEmpty() && woolColour(warp) >= 0 && woolColour(weft) >= 0) {
            ItemStack rug = new ItemStack(Workshop.RUG, 2);
            NBTTagCompound t = new NBTTagCompound();
            t.setLong("Pattern", Card.pattern(card)); t.setInteger("A", woolColour(warp)); t.setInteger("B", woolColour(weft));
            rug.setTagCompound(t);
            return new Object[]{rug, 1, 1};
        }
        if (warp.getItem() == Items.STRING && warp.getCount() >= 4) return new Object[]{new ItemStack(Workshop.CLOTH), 4, 0};
        if (woolColour(warp) >= 0 && warp.getCount() >= 2 && card.isEmpty()) return new Object[]{new ItemStack(Blocks.CARPET, 3, warp.getMetadata()), 2, 0};
        return null;
    }

    // ================================================================== punch card
    public static class Card extends Item {
        public Card() { this.setMaxStackSize(1); }
        public static long pattern(ItemStack st) { return st.hasTagCompound() ? st.getTagCompound().getLong("Pattern") : 0L; }

        @Override
        public ActionResult<ItemStack> onItemRightClick(World w, EntityPlayer p, EnumHand hand) {
            if (w.isRemote) Workshop.proxy.openCard(hand);
            return new ActionResult<>(EnumActionResult.SUCCESS, p.getHeldItem(hand));
        }

        @Override
        public void addInformation(ItemStack st, @Nullable World w, List<String> tip, ITooltipFlag f) {
            long p = pattern(st);
            if (st.hasTagCompound() && !st.getTagCompound().getString("Name").isEmpty()) tip.add(TextFormatting.GOLD + st.getTagCompound().getString("Name"));
            tip.add(TextFormatting.GRAY + (p == 0 ? "Blank. Right-click to punch a pattern." : Long.bitCount(p) + " holes punched. Right-click to edit."));
            if (p != 0) for (int r = 0; r < 8; r++) {
                StringBuilder sb = new StringBuilder(TextFormatting.DARK_GRAY.toString());
                for (int c = 0; c < 8; c++) sb.append((p >>> (r * 8 + c) & 1) != 0 ? "●" : "·");
                tip.add(sb.toString());
            }
        }
    }

    /** client -> server: the edited card in that hand */
    public static class CardMsg implements IMessage {
        long pattern; String name = ""; int hand;
        public CardMsg() { }
        CardMsg(long p, String n, int h) { this.pattern = p; this.name = n; this.hand = h; }
        @Override public void fromBytes(ByteBuf b) { this.pattern = b.readLong(); this.hand = b.readByte(); this.name = ByteBufUtils.readUTF8String(b); }
        @Override public void toBytes(ByteBuf b) { b.writeLong(this.pattern); b.writeByte(this.hand); ByteBufUtils.writeUTF8String(b, this.name.length() > 32 ? this.name.substring(0, 32) : this.name); }

        public static class Handler implements IMessageHandler<CardMsg, IMessage> {
            @Override
            public IMessage onMessage(CardMsg m, MessageContext ctx) {
                net.minecraft.entity.player.EntityPlayerMP p = ctx.getServerHandler().player;
                p.getServerWorld().addScheduledTask(() -> {
                    ItemStack st = p.getHeldItem(m.hand == 1 ? EnumHand.OFF_HAND : EnumHand.MAIN_HAND);
                    if (st.getItem() != Workshop.PUNCH_CARD) return;
                    st.setTagInfo("Pattern", new net.minecraft.nbt.NBTTagLong(m.pattern));
                    st.setTagInfo("Name", new net.minecraft.nbt.NBTTagString(m.name));
                });
                return null;
            }
        }
    }

    // ================================================================== loom
    public static class LoomBlock extends Ws.HBlock implements ITileEntityProvider {
        public LoomBlock() { super(Material.WOOD, MapColor.WOOD); this.setHardness(2F); this.setSoundType(SoundType.WOOD); }
        @Override public boolean hasShaftTowards(World w, BlockPos p, IBlockState s, EnumFacing side) { return side == s.getValue(FACING).getOpposite(); }
        @Override public EnumFacing.Axis getRotationAxis(IBlockState s) { return s.getValue(FACING).getAxis(); }
        @Nullable @Override public TileEntity createNewTileEntity(World w, int meta) { return new LoomTE(); }

        @Override
        public IBlockState getStateForPlacement(World w, BlockPos pos, EnumFacing side, float hx, float hy, float hz, int meta, EntityLivingBase placer, EnumHand hand) {
            return this.getDefaultState().withProperty(FACING, placer.getHorizontalFacing().getOpposite());
        }

        @Override
        public boolean onBlockActivated(World w, BlockPos pos, IBlockState s, EntityPlayer p, EnumHand hand, EnumFacing side, float hx, float hy, float hz) {
            TileEntity te = w.getTileEntity(pos);
            if (!(te instanceof LoomTE)) return false;
            if (w.isRemote) return true;
            LoomTE t = (LoomTE) te;
            ItemStack held = p.getHeldItem(hand);
            if (held.getItem() == Workshop.PUNCH_CARD) {
                ItemStack old = t.inv.getStackInSlot(2);
                t.inv.setStackInSlot(2, held.splitStack(1));
                if (!old.isEmpty()) ItemHandlerHelper.giveItemToPlayer(p, old);
                return true;
            }
            if (!t.inv.getStackInSlot(3).isEmpty()) { ItemHandlerHelper.giveItemToPlayer(p, t.inv.extractItem(3, 64, false)); return true; }
            if (!held.isEmpty()) { p.setHeldItem(hand, t.outside.insertItem(0, held, false)); return true; }
            for (int i = 2; i >= 0; i--) if (!t.inv.getStackInSlot(i).isEmpty()) { ItemHandlerHelper.giveItemToPlayer(p, t.inv.extractItem(i, 64, false)); return true; }
            return true;
        }

        @Override
        public void breakBlock(World w, BlockPos pos, IBlockState s) {
            TileEntity te = w.getTileEntity(pos);
            if (te instanceof LoomTE) for (int i = 0; i < 4; i++) InventoryHelper.spawnItemStack(w, pos.getX(), pos.getY(), pos.getZ(), ((LoomTE) te).inv.getStackInSlot(i));
            super.breakBlock(w, pos, s);
        }

        @Override
        public List<String> getGoggleInfo(World w, BlockPos pos, IBlockState s) {
            List<String> l = new ArrayList<>(super.getGoggleInfo(w, pos, s));
            TileEntity te = w.getTileEntity(pos);
            if (te instanceof LoomTE) {
                LoomTE t = (LoomTE) te;
                l.add(TextFormatting.GRAY + "Kinetic Loom");
                ItemStack warp = t.inv.getStackInSlot(0), weft = t.inv.getStackInSlot(1), card = t.inv.getStackInSlot(2);
                l.add(TextFormatting.GRAY + " Warp: " + TextFormatting.AQUA + (warp.isEmpty() ? "-" : warp.getCount() + "x " + warp.getDisplayName()));
                l.add(TextFormatting.GRAY + " Weft: " + TextFormatting.AQUA + (weft.isEmpty() ? "-" : weft.getCount() + "x " + weft.getDisplayName()));
                l.add(TextFormatting.GRAY + " Card: " + TextFormatting.AQUA + (card.isEmpty() ? "none (plain weave)" : Long.bitCount(Card.pattern(card)) + " holes"));
                Object[] r = recipe(warp, weft, card);
                if (r != null) l.add(TextFormatting.GRAY + " Weaving: " + TextFormatting.AQUA + ((ItemStack) r[0]).getDisplayName() + TextFormatting.GRAY + " " + Math.round(t.progress * 100 / WORK) + " %");
            }
            return l;
        }

        @Override
        public void addInformation(ItemStack st, @Nullable World w, List<String> tip, ITooltipFlag f) {
            super.addInformation(st, w, tip, f);
            tip.add(TextFormatting.GRAY + "String weaves Woven Cloth, wool weaves carpets. Click a");
            tip.add(TextFormatting.GRAY + "Punch Card in and give it two wools: Patterned Rugs in the");
            tip.add(TextFormatting.GRAY + "card's pattern. Shaft in the back.");
        }
    }

    public static class LoomTE extends Ws.KinTE {
        /** 0 warp, 1 weft, 2 card, 3 output */
        public final ItemStackHandler inv = new ItemStackHandler(4) { @Override protected void onContentsChanged(int s) { LoomTE.this.sync(); } };
        final IItemHandler outside = new IItemHandler() {
            @Override public int getSlots() { return 4; }
            @Override public ItemStack getStackInSlot(int s) { return LoomTE.this.inv.getStackInSlot(s); }
            @Override
            public ItemStack insertItem(int s, ItemStack st, boolean sim) {
                if (st.getItem() != Items.STRING && woolColour(st) < 0) return st;
                ItemStack warp = LoomTE.this.inv.getStackInSlot(0), weft = LoomTE.this.inv.getStackInSlot(1);
                if (warp.isEmpty() || ItemHandlerHelper.canItemStacksStack(warp, st)) return LoomTE.this.inv.insertItem(0, st, sim);
                if (woolColour(st) >= 0 && (weft.isEmpty() || ItemHandlerHelper.canItemStacksStack(weft, st))) return LoomTE.this.inv.insertItem(1, st, sim);
                return st;
            }
            @Override public ItemStack extractItem(int s, int n, boolean sim) { return s == 3 ? LoomTE.this.inv.extractItem(3, n, sim) : ItemStack.EMPTY; }
            @Override public int getSlotLimit(int s) { return 64; }
        };
        public float progress, prevProgress;

        @Nullable Object[] current() { return recipe(this.inv.getStackInSlot(0), this.inv.getStackInSlot(1), this.inv.getStackInSlot(2)); }

        @Override
        public void tick() {
            super.tick();
            this.prevProgress = this.progress;
            Object[] r = this.current();
            if (this.rpm() == 0 || r == null) return;
            ItemStack out = this.inv.getStackInSlot(3), res = (ItemStack) r[0];
            if (!out.isEmpty() && (!ItemHandlerHelper.canItemStacksStack(out, res) || out.getCount() + res.getCount() > out.getMaxStackSize())) return;
            this.progress += Math.min(this.rpm(), 128) / 16F;
            if (this.world.isRemote) return;
            float beat = this.progress % 20;
            if (beat < Math.min(this.rpm(), 128) / 16F) this.world.playSound(null, this.pos, SoundEvents.BLOCK_WOOD_BUTTON_CLICK_ON, SoundCategory.BLOCKS, 0.35F, 0.6F);
            if (this.progress < WORK) return;
            this.progress = 0; this.prevProgress = 0;
            this.inv.extractItem(0, (Integer) r[1], false);
            if ((Integer) r[2] > 0) this.inv.extractItem(1, (Integer) r[2], false);
            if (out.isEmpty()) this.inv.setStackInSlot(3, res.copy()); else out.grow(res.getCount());
            this.world.playSound(null, this.pos, SoundEvents.BLOCK_CLOTH_PLACE, SoundCategory.BLOCKS, 0.6F, 1F);
            this.sync();
        }

        @Override public boolean hasCapability(Capability<?> c, @Nullable EnumFacing f) { return c == CapabilityItemHandler.ITEM_HANDLER_CAPABILITY || super.hasCapability(c, f); }
        @SuppressWarnings("unchecked")
        @Override public <T> T getCapability(Capability<T> c, @Nullable EnumFacing f) { return c == CapabilityItemHandler.ITEM_HANDLER_CAPABILITY ? (T) this.outside : super.getCapability(c, f); }

        @Override void save(NBTTagCompound n) { n.setTag("Inv", this.inv.serializeNBT()); n.setFloat("Progress", this.progress); }
        @Override void load(NBTTagCompound n) { this.inv.deserializeNBT(n.getCompoundTag("Inv")); this.progress = n.getFloat("Progress"); }
    }

    // ================================================================== patterned rug
    public static class RugBlock extends Block implements ITileEntityProvider {
        static final AxisAlignedBB BOX = new AxisAlignedBB(0, 0, 0, 1, 1 / 16D, 1);
        public RugBlock() { super(Material.CARPET, MapColor.CLOTH); this.setHardness(0.1F); this.setSoundType(SoundType.CLOTH); }
        @Nullable @Override public TileEntity createNewTileEntity(World w, int meta) { return new RugTE(); }
        @Override public boolean isOpaqueCube(IBlockState s) { return false; }
        @Override public boolean isFullCube(IBlockState s) { return false; }
        @Override public AxisAlignedBB getBoundingBox(IBlockState s, IBlockAccess w, BlockPos p) { return BOX; }
        @Override public net.minecraft.block.state.BlockFaceShape getBlockFaceShape(IBlockAccess w, IBlockState s, BlockPos p, EnumFacing f) { return f == EnumFacing.DOWN ? net.minecraft.block.state.BlockFaceShape.SOLID : net.minecraft.block.state.BlockFaceShape.UNDEFINED; }
        @Override public boolean canPlaceBlockAt(World w, BlockPos p) { return super.canPlaceBlockAt(w, p) && !w.isAirBlock(p.down()); }

        @Override
        public void onBlockPlacedBy(World w, BlockPos pos, IBlockState s, EntityLivingBase placer, ItemStack st) {
            TileEntity te = w.getTileEntity(pos);
            if (te instanceof RugTE && st.hasTagCompound()) { ((RugTE) te).load(st.getTagCompound()); ((RugTE) te).sync(); }
        }

        ItemStack drop(IBlockAccess w, BlockPos pos) {
            ItemStack st = new ItemStack(this);
            TileEntity te = w.getTileEntity(pos);
            if (te instanceof RugTE) { NBTTagCompound n = new NBTTagCompound(); ((RugTE) te).save(n); st.setTagCompound(n); }
            return st;
        }

        @Override public void getDrops(net.minecraft.util.NonNullList<ItemStack> drops, IBlockAccess w, BlockPos pos, IBlockState s, int fortune) { drops.add(this.drop(w, pos)); }
        @Override public boolean removedByPlayer(IBlockState s, World w, BlockPos pos, EntityPlayer p, boolean harvest) { return harvest || super.removedByPlayer(s, w, pos, p, false); }
        @Override public void harvestBlock(World w, EntityPlayer p, BlockPos pos, IBlockState s, @Nullable TileEntity te, ItemStack tool) { super.harvestBlock(w, p, pos, s, te, tool); w.setBlockToAir(pos); }
        @Override public ItemStack getPickBlock(IBlockState s, RayTraceResult t, World w, BlockPos pos, EntityPlayer p) { return this.drop(w, pos); }
    }

    public static class RugItem extends ItemBlock {
        public RugItem(Block b) { super(b); }
        @Override
        public void addInformation(ItemStack st, @Nullable World w, List<String> tip, ITooltipFlag f) {
            if (!st.hasTagCompound()) return;
            NBTTagCompound t = st.getTagCompound();
            tip.add(TextFormatting.GRAY + EnumDyeColor.byMetadata(t.getInteger("A")).getName().replace('_', ' ') + " on " + EnumDyeColor.byMetadata(t.getInteger("B")).getName().replace('_', ' '));
        }
    }

    public static class RugTE extends Ws.SyncTE {
        public long pattern;
        public int a, b = 15;
        @Override public void tick() { }
        @Override void save(NBTTagCompound n) { n.setLong("Pattern", this.pattern); n.setInteger("A", this.a); n.setInteger("B", this.b); }
        @Override void load(NBTTagCompound n) { this.pattern = n.getLong("Pattern"); this.a = n.getInteger("A") & 15; this.b = n.getInteger("B") & 15; }
    }
}
