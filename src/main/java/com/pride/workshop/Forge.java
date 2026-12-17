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
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.items.CapabilityItemHandler;
import net.minecraftforge.items.IItemHandler;
import net.minecraftforge.items.ItemHandlerHelper;
import net.minecraftforge.items.ItemStackHandler;
import nl.melonstudios.create.block.BlockBlazeBurner;
import nl.melonstudios.create.block.BlockKineticHorizontalBase;
import nl.melonstudios.create.tileentity.marker.ITileEntityWithSubInteractions;
import nl.melonstudios.create.util.SubInteractionBox;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;

/**
 * Drop Forge: a Drop Hammer two blocks above a Forging Anvil. The anvil sits on a heat source (kindled / seething
 * Blaze Burner, lava, fire) and brings its workpiece to forging heat (it glows); the hammer, driven by a shaft through
 * its housing, lifts its ram and drops it, a few blows per piece. The anvil's die (scroll the value box with a wrench)
 * picks what the blows make: rods, plates, tool heads, or Engine Engineer parts.
 */
public final class Forge {
    private Forge() { }

    public static final int HOT = 700, MAX_HEAT = 1000;
    public static final String[] DIES = {"Rod", "Plate", "Pickaxe Head", "Axe Head", "Shovel Head", "Sword Blade", "Hoe Head", "Engine Parts", "Gear Blank", "Rivets", "Coins"};
    public static final int ROD = 0, PLATE = 1, ENGINE = 7, GEAR_BLANK = 8, RIVETS = 9, COINS = 10;

    /** {input, output, blows} for a die, or null */
    @Nullable
    static Object[] recipe(int die, ItemStack in) {
        if (in.isEmpty()) return null;
        Item i = in.getItem();
        boolean iron = i == Items.IRON_INGOT, gold = i == Items.GOLD_INGOT;
        switch (die) {
            case ROD: return iron ? new Object[]{1, new ItemStack(Workshop.IRON_ROD, 2), 3} : null;
            case PLATE:
                if (iron) return new Object[]{1, new ItemStack(Workshop.ingredient(), 1, 24), 2};
                if (gold) return new Object[]{1, new ItemStack(Workshop.ingredient(), 1, 25), 2};
                if (i == Workshop.ingredient() && in.getMetadata() == 16) return new Object[]{1, new ItemStack(Workshop.ingredient(), 1, 22), 2};
                if (i == Workshop.ingredient() && in.getMetadata() == 18) return new Object[]{1, new ItemStack(Workshop.ingredient(), 1, 23), 2};
                return null;
            case ENGINE:
                Item piston = Item.getByNameOrId("create:engine_piston"), forged = Item.getByNameOrId("create:forged_piston"), rod = Item.getByNameOrId("create:connecting_rod");
                if (piston != null && forged != null && i == piston) return new Object[]{1, new ItemStack(forged), 4};
                if (rod != null && iron) return new Object[]{1, new ItemStack(rod), 3};
                return null;
            case GEAR_BLANK: return iron ? new Object[]{1, new ItemStack(Shop.GEAR_BLANK), 4} : null;
            case RIVETS: return iron ? new Object[]{1, new ItemStack(Shop.RIVETS, 8), 3} : null;
            case COINS: {   // Create Deco's coins, when it is in the pack
                String metal = iron ? "iron" : gold ? "gold" : i == Workshop.ingredient() && in.getMetadata() == 16 ? "copper" : i == Workshop.ingredient() && in.getMetadata() == 18 ? "brass" : null;
                Item coin = metal == null ? null : Item.getByNameOrId("createdeco:" + metal + "_coin");
                return coin == null ? null : new Object[]{1, new ItemStack(coin, 4), 2};
            }
            default:
                if (!iron && !gold) return null;
                int k = die - 2;   // pick, axe, shovel, sword, hoe
                int[] cost = {3, 3, 1, 2, 2};
                return new Object[]{cost[k], new ItemStack(Workshop.HEADS[gold ? 1 : 0][k]), 3 + cost[k]};
        }
    }

    static boolean forgeable(ItemStack st) {
        for (int d = 0; d < DIES.length; d++) if (recipe(d, st) != null) return true;
        return false;
    }

    // ================================================================== anvil
    public static class AnvilBlock extends Block implements ITileEntityProvider {
        static final AxisAlignedBB BOX = new AxisAlignedBB(0, 0, 0, 1, 12 / 16D, 1);
        public AnvilBlock() { super(Material.ANVIL, MapColor.IRON); this.setHardness(5F); this.setResistance(1200F); this.setSoundType(SoundType.ANVIL); }
        @Nullable @Override public TileEntity createNewTileEntity(World w, int meta) { return new AnvilTE(); }
        @Override public boolean isOpaqueCube(IBlockState s) { return false; }
        @Override public boolean isFullCube(IBlockState s) { return false; }
        @Override public AxisAlignedBB getBoundingBox(IBlockState s, IBlockAccess w, BlockPos p) { return BOX; }
        @Override public net.minecraft.util.BlockRenderLayer getBlockLayer() { return net.minecraft.util.BlockRenderLayer.CUTOUT; }

        @Override
        public boolean onBlockActivated(World w, BlockPos pos, IBlockState s, EntityPlayer p, EnumHand hand, EnumFacing side, float hx, float hy, float hz) {
            TileEntity te = w.getTileEntity(pos);
            if (!(te instanceof AnvilTE)) return false;
            if (SubInteractionBox.handleInteraction(w, pos, p, false, p.isSneaking(), p.getHeldItem(hand), hx, hy, hz)) return true;
            AnvilTE a = (AnvilTE) te;
            ItemStack held = p.getHeldItem(hand);
            if (w.isRemote) return true;
            if (!a.inv.getStackInSlot(1).isEmpty()) { ItemHandlerHelper.giveItemToPlayer(p, a.inv.extractItem(1, 64, false)); return true; }
            if (!held.isEmpty()) { p.setHeldItem(hand, a.inv.insertItem(0, held, false)); return true; }
            ItemHandlerHelper.giveItemToPlayer(p, a.inv.extractItem(0, 64, false));
            return true;
        }

        @Override
        public void breakBlock(World w, BlockPos pos, IBlockState s) {
            TileEntity te = w.getTileEntity(pos);
            if (te instanceof AnvilTE) for (int i = 0; i < 2; i++) InventoryHelper.spawnItemStack(w, pos.getX(), pos.getY(), pos.getZ(), ((AnvilTE) te).inv.getStackInSlot(i));
            super.breakBlock(w, pos, s);
        }

        @Override
        public void addInformation(ItemStack st, @Nullable World w, List<String> tip, ITooltipFlag f) {
            tip.add(TextFormatting.GRAY + "Put it on a kindled Blaze Burner (or lava) and give it");
            tip.add(TextFormatting.GRAY + "metal: it heats the piece until it glows. A Drop Hammer");
            tip.add(TextFormatting.GRAY + "two blocks above forges it. Scroll the die with a wrench.");
        }
    }

    public static class AnvilTE extends Ws.SyncTE implements ITileEntityWithSubInteractions {
        /** 0 = workpiece, 1 = forged output */
        public final ItemStackHandler inv = new ItemStackHandler(2) {
            @Override public boolean isItemValid(int slot, ItemStack st) { return slot == 0 && forgeable(st); }
            @Override public ItemStack insertItem(int slot, ItemStack st, boolean sim) { return slot == 0 && this.isItemValid(0, st) ? super.insertItem(slot, st, sim) : st; }
            @Override protected void onContentsChanged(int slot) { AnvilTE.this.blows = slot == 0 ? AnvilTE.this.blows : 0; AnvilTE.this.sync(); }
        };
        private final IItemHandler outside = new IItemHandler() {   // funnels: put metal in, take forged pieces out
            @Override public int getSlots() { return 2; }
            @Override public ItemStack getStackInSlot(int s) { return AnvilTE.this.inv.getStackInSlot(s); }
            @Override public ItemStack insertItem(int s, ItemStack st, boolean sim) { return AnvilTE.this.inv.insertItem(0, st, sim); }
            @Override public ItemStack extractItem(int s, int n, boolean sim) { return s == 1 ? AnvilTE.this.inv.extractItem(1, n, sim) : ItemStack.EMPTY; }
            @Override public int getSlotLimit(int s) { return 64; }
        };
        public int die = ROD, blows;
        public float heat, prevHeat;
        private final List<SubInteractionBox> boxes = new ArrayList<>();

        public AnvilTE() {
            SubInteractionBox.ScrollInteraction scroll = (p, sneak, held, dir) -> {
                if (!SubInteractionBox.Helper.basicScrollRequirements(held, sneak)) return false;
                this.die = (this.die + (dir > 0 ? 1 : DIES.length - 1)) % DIES.length;
                this.blows = 0;
                if (!this.world.isRemote) { Ws.say(this.world, this.pos, "Die: " + DIES[this.die]); this.sync(); }
                return true;
            };
            for (EnumFacing f : EnumFacing.HORIZONTALS) this.boxes.add(SubInteractionBox.Helper.createCenteredSide(f, 0.25F, scroll));
        }

        @Override public Collection<SubInteractionBox> getSubInteractionBoxes() { return this.boxes; }

        @Nullable Object[] current() { return recipe(this.die, this.inv.getStackInSlot(0)); }

        /** heat per tick from what is under the anvil (0 = none): kindled burner 4, seething 9, lava 3, fire 2 */
        float heatSource() {
            BlockPos d = this.pos.down();
            IBlockState s = this.world.getBlockState(d);
            float h = 0;
            if (s.getBlock() instanceof BlockBlazeBurner) {
                BlockBlazeBurner.Variant v = s.getValue(BlockBlazeBurner.VARIANT);
                h = v == BlockBlazeBurner.Variant.SUPERHEATED ? 9 : v == BlockBlazeBurner.Variant.HEATED ? 4 : v == BlockBlazeBurner.Variant.LIT ? 1.5F : 0;
            } else if (s.getMaterial() == Material.LAVA) h = 3;
            else if (s.getBlock() == Blocks.FIRE || s.getBlock() == Blocks.MAGMA) h = 2;
            if (h > 0 && (Bellows.blowing(this.world, this.pos) || Bellows.blowing(this.world, d))) h *= 1.6F;
            return h;
        }

        @Override
        public void tick() {
            this.prevHeat = this.heat;
            if (this.world.isRemote) {
                if (this.heat > HOT && this.world.rand.nextInt(10) == 0 && !this.inv.getStackInSlot(0).isEmpty())
                    Workshop.proxy.fx(this.world, Fx.HEAT, this.pos.getX() + 0.5, this.pos.getY() + 0.85, this.pos.getZ() + 0.5, 0, 0.02, 0);
                return;
            }
            float h = this.heatSource();
            boolean work = !this.inv.getStackInSlot(0).isEmpty();
            float before = this.heat;
            if (h > 0 && work) this.heat = Math.min(MAX_HEAT, this.heat + h);
            else this.heat = Math.max(0, this.heat - (work ? 3 : 8));
            if ((before >= HOT) != (this.heat >= HOT) || this.world.getTotalWorldTime() % 20 == 0 && before != this.heat) this.sync();
        }

        public boolean hot() { return this.heat >= HOT && this.current() != null && this.canOutput(); }

        boolean canOutput() {
            Object[] r = this.current();
            if (r == null) return false;
            ItemStack out = this.inv.getStackInSlot(1), res = (ItemStack) r[1];
            return out.isEmpty() || ItemHandlerHelper.canItemStacksStack(out, res) && out.getCount() + res.getCount() <= out.getMaxStackSize();
        }

        /** the ram came down (server) */
        void strike() {
            Object[] r = this.current();
            if (r == null || this.heat < HOT) return;
            this.world.playSound(null, this.pos, SoundEvents.BLOCK_ANVIL_LAND, SoundCategory.BLOCKS, 0.35F, 0.7F + this.world.rand.nextFloat() * 0.15F);
            if (++this.blows < (Integer) r[2]) { this.sync(); return; }
            int need = (Integer) r[0];
            if (this.inv.getStackInSlot(0).getCount() < need || !this.canOutput()) { this.sync(); return; }
            this.inv.extractItem(0, need, false);
            ItemStack res = ((ItemStack) r[1]).copy();
            ItemStack out = this.inv.getStackInSlot(1);
            if (out.isEmpty()) this.inv.setStackInSlot(1, res); else out.grow(res.getCount());
            this.blows = 0;
            this.world.playSound(null, this.pos, SoundEvents.BLOCK_FIRE_EXTINGUISH, SoundCategory.BLOCKS, 0.4F, 1.6F);
            this.sync();
        }

        @Override public boolean hasCapability(Capability<?> c, @Nullable EnumFacing f) { return c == CapabilityItemHandler.ITEM_HANDLER_CAPABILITY || super.hasCapability(c, f); }
        @SuppressWarnings("unchecked")
        @Override public <T> T getCapability(Capability<T> c, @Nullable EnumFacing f) { return c == CapabilityItemHandler.ITEM_HANDLER_CAPABILITY ? (T) this.outside : super.getCapability(c, f); }

        @Override void save(NBTTagCompound n) { n.setTag("Inv", this.inv.serializeNBT()); n.setInteger("Die", this.die); n.setInteger("Blows", this.blows); n.setFloat("Heat", this.heat); }
        @Override void load(NBTTagCompound n) { this.inv.deserializeNBT(n.getCompoundTag("Inv")); this.die = n.getInteger("Die") % DIES.length; this.blows = n.getInteger("Blows"); this.heat = n.getFloat("Heat"); }
    }

    // ================================================================== hammer
    public static class HammerBlock extends Ws.HBlock implements ITileEntityProvider {
        public HammerBlock() { super(Material.IRON, MapColor.ADOBE); this.setHardness(3F); this.setSoundType(SoundType.METAL); }
        @Override public boolean hasShaftTowards(World w, BlockPos p, IBlockState s, EnumFacing side) { return side.getAxis() == s.getValue(FACING).getAxis(); }
        @Override public EnumFacing.Axis getRotationAxis(IBlockState s) { return s.getValue(FACING).getAxis(); }
        @Nullable @Override public TileEntity createNewTileEntity(World w, int meta) { return new HammerTE(); }

        @Override
        public IBlockState getStateForPlacement(World w, BlockPos pos, EnumFacing side, float hx, float hy, float hz, int meta, EntityLivingBase placer, EnumHand hand) {
            return this.getDefaultState().withProperty(FACING, placer.getHorizontalFacing().rotateY());
        }

        @Override
        public List<String> getGoggleInfo(World w, BlockPos pos, IBlockState s) {
            List<String> l = new ArrayList<>(super.getGoggleInfo(w, pos, s));
            TileEntity te = w.getTileEntity(pos.down(2));
            l.add(TextFormatting.GRAY + "Drop Hammer");
            if (!(te instanceof AnvilTE)) { l.add(TextFormatting.GOLD + " No Forging Anvil two blocks below"); return l; }
            AnvilTE a = (AnvilTE) te;
            l.add(TextFormatting.GRAY + " Die: " + TextFormatting.AQUA + DIES[a.die]);
            l.add(TextFormatting.GRAY + " Heat: " + (a.heat >= HOT ? TextFormatting.GOLD : TextFormatting.AQUA) + Math.round(a.heat / 10) + " %" + (a.heat >= HOT ? " (forging heat)" : a.heatSource() <= 0 ? TextFormatting.RED + " (no heat under the anvil)" : ""));
            Object[] r = a.current();
            if (r != null) l.add(TextFormatting.GRAY + " Blows: " + TextFormatting.AQUA + a.blows + " / " + r[2] + TextFormatting.GRAY + " -> " + ((ItemStack) r[1]).getDisplayName());
            return l;
        }

        @Override
        public void addInformation(ItemStack st, @Nullable World w, List<String> tip, ITooltipFlag f) {
            super.addInformation(st, w, tip, f);
            tip.add(TextFormatting.GRAY + "Place it two blocks above a Forging Anvil. While the");
            tip.add(TextFormatting.GRAY + "anvil's piece glows, the ram drops on it, a few blows");
            tip.add(TextFormatting.GRAY + "per piece. Shaft through the housing; faster = more blows.");
        }
    }

    public static class HammerTE extends Ws.KinTE {
        /** 0..1 per blow: held up until 0.55, falls until STRIKE, lifts back; client and server both run it */
        public static final float STRIKE = 0.7F;
        public float ram, prevRam;

        @Override
        public void tick() {
            super.tick();
            this.prevRam = this.ram;
            TileEntity te = this.world.getTileEntity(this.pos.down(2));
            AnvilTE a = te instanceof AnvilTE ? (AnvilTE) te : null;
            boolean go = this.rpm() > 0 && a != null && (this.world.isRemote ? a.heat >= HOT && a.current() != null : a.hot());
            if (!go && this.ram == 0) return;
            float before = this.ram;
            this.ram += Math.max(0.01F, this.rpm() / 64F / 20F);
            if (this.ram >= 1) { this.ram = 0; this.prevRam = 0; }
            if (!(before < STRIKE && this.ram >= STRIKE) || a == null) return;   // the ram hits the anvil
            if (this.world.isRemote) {
                for (int i = 0; i < 10; i++) Workshop.proxy.fx(this.world, Fx.SPARK, this.pos.getX() + 0.5, this.pos.getY() - 1.2, this.pos.getZ() + 0.5, (this.world.rand.nextDouble() - .5) * .35, this.world.rand.nextDouble() * .25, (this.world.rand.nextDouble() - .5) * .35);
                Workshop.proxy.fx(this.world, Fx.STEAM, this.pos.getX() + 0.5, this.pos.getY() - 1.1, this.pos.getZ() + 0.5, 0, 0.05, 0);
            } else a.strike();
        }

        @Override void save(NBTTagCompound n) { }
        @Override void load(NBTTagCompound n) { }
    }
}
