package com.pride.workshop;

import net.minecraft.block.Block;
import net.minecraft.block.SoundType;
import net.minecraft.block.material.MapColor;
import net.minecraft.block.material.Material;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.init.SoundEvents;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.SoundCategory;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.text.TextFormatting;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.FluidRegistry;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.FluidTank;
import net.minecraftforge.fluids.FluidUtil;
import net.minecraftforge.fluids.capability.CapabilityFluidHandler;
import net.minecraftforge.fluids.capability.IFluidHandler;
import net.minecraftforge.fml.common.registry.GameRegistry;
import net.minecraftforge.items.CapabilityItemHandler;
import net.minecraftforge.items.IItemHandler;
import net.minecraftforge.items.ItemHandlerHelper;
import net.minecraftforge.items.ItemStackHandler;
import nl.melonstudios.create.block.BlockBlazeBurner;
import nl.melonstudios.create.event.RegisterStressValuesEvent;
import nl.melonstudios.create.init.BlockInit;
import nl.melonstudios.create.init.SoundInit;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;

/**
 * Workshop machines (0.2): Hydraulic Press, Rolling Mill, Wire Drawing Machine, Gear Cutter, Riveting Machine, Screw
 * Machine, Polishing Drum (one recipe at a time, Mach.ProcTE), Sorting Carousel, Reciprocating Pump, Automated
 * Foundry; parts: wires, gear blanks, machined gears, rivets, bolts, riveted panels. The Drop Hammer's new dies (gear
 * blank, rivets, coins) are in Forge.
 */
public final class Shop {
    private Shop() { }

    static void init() { }

    // part ids in render_part_shop
    public static final int RAM = 0, ROLLER = 1, SPOOL = 2, HOB = 3, RIVET_RAM = 5, CHUCK = 6, DRUM = 7, TABLE = 8, PISTON = 9, CRANK = 10, CRUCIBLE = 11;

    public static final Item IRON_WIRE = Workshop.item(new Item(), "iron_wire"), COPPER_WIRE = Workshop.item(new Item(), "copper_wire"),
            GOLD_WIRE = Workshop.item(new Item(), "gold_wire"), GEAR_BLANK = Workshop.item(new Item(), "gear_blank"),
            MACHINED_GEAR = Workshop.item(new Item(), "machined_gear"), RIVETS = Workshop.item(new Item(), "rivets"), BOLTS = Workshop.item(new Item(), "bolts");

    public static final Block PANEL_IRON = deco("riveted_iron_panel", MapColor.IRON), PANEL_COPPER = deco("riveted_copper_panel", MapColor.ADOBE),
            PANEL_BRASS = deco("riveted_brass_panel", MapColor.YELLOW);

    public static final Block HYDRAULIC_PRESS = Workshop.add(new Mach.MBlock(Material.IRON, MapColor.ADOBE, SoundType.METAL, Mach.BACK, PressTE::new,
                    "A heavy press with a water-filled cylinder. Fill it", "with water (bucket or pipe), give it a block or", "ingots: blocks to 9 sheets, nuggets to an ingot..."), "hydraulic_press"),
            ROLLING_MILL = Workshop.add(new Mach.MBlock(Material.IRON, MapColor.IRON, SoundType.METAL, Mach.SIDES, MillTE::new,
                    "Two rollers squeeze ingots flat: iron, gold, copper", "and brass ingots into sheets, quicker than a press.", "Shaft through the sides."), "rolling_mill"),
            WIRE_DRAWER = Workshop.add(new Mach.MBlock(Material.IRON, MapColor.STONE, SoundType.METAL, Mach.BACK, WireTE::new,
                    "Pulls rods and ingots through a die onto a spool:", "iron rod -> 3 iron wire, copper or gold ingot -> 4 wire."), "wire_drawing_machine"),
            GEAR_CUTTER = Workshop.add(new Mach.MBlock(Material.IRON, MapColor.YELLOW, SoundType.METAL, Mach.BACK, CutterTE::new,
                    "A spinning hob cuts teeth: gear blanks -> Machined", "Gears, planks -> small cogwheels, logs -> large ones."), "gear_cutter"),
            RIVETER = Workshop.add(new Mach.MBlock(Material.IRON, MapColor.ADOBE, SoundType.METAL, Mach.BACK, RivetTE::new,
                    "Sheets + rivets -> riveted panels; andesite alloy", "+ rivets -> andesite casing. Rivets go in the second slot."), "riveting_machine"),
            SCREW_MACHINE = Workshop.add(new Mach.MBlock(Material.IRON, MapColor.STONE, SoundType.METAL, Mach.BACK, ScrewTE::new,
                    "A small lathe: turns iron rods and ingots into bolts."), "screw_machine"),
            POLISHING_DRUM = Workshop.add(new Mach.MBlock(Material.IRON, MapColor.STONE, SoundType.METAL, Mach.SIDES, DrumTE::new,
                    "A tumbler full of grit: polishes granite, diorite,", "andesite and rose quartz. Shaft through the sides."), "polishing_drum"),
            CAROUSEL = Workshop.add(new CarouselBlock(), "sorting_carousel"),
            RECIP_PUMP = Workshop.add(new Mach.MBlock(Material.IRON, MapColor.ADOBE, SoundType.METAL, Mach.SIDES, PumpTE::new,
                    "A crank-driven piston pump: draws fluid from behind", "(a tank or a source block) and forces it into the tank", "in front, whatever the head. Builds pressure when blocked."), "reciprocating_pump"),
            FOUNDRY = Workshop.add(new Mach.MBlock(Material.IRON, MapColor.YELLOW, SoundType.METAL, Mach.BACK, FoundryTE::new,
                    "Melts metal over a Blaze Burner (or lava), pours it", "into the mold you pick (wrench + scroll), cools the", "cast (water next to it helps) and puts it out in front."), "automated_foundry");

    public static final Mach.Part PARTS = Workshop.part("shop");

    private static Block deco(String name, MapColor c) {
        Block b = Workshop.add(new Block(Material.IRON, c) { { this.setSoundType(SoundType.METAL); } }.setHardness(3F).setResistance(10F), name);
        Workshop.DECOR.add(b);
        return b;
    }

    static void tes() {
        for (Object[] t : new Object[][]{{PressTE.class, "hydraulic_press"}, {MillTE.class, "rolling_mill"}, {WireTE.class, "wire_drawing_machine"}, {CutterTE.class, "gear_cutter"},
                {RivetTE.class, "riveting_machine"}, {ScrewTE.class, "screw_machine"}, {DrumTE.class, "polishing_drum"}, {CarouselTE.class, "sorting_carousel"},
                {PumpTE.class, "reciprocating_pump"}, {FoundryTE.class, "automated_foundry"}}) {
            @SuppressWarnings("unchecked") Class<? extends TileEntity> c = (Class<? extends TileEntity>) t[0];
            GameRegistry.registerTileEntity(c, new ResourceLocation(Workshop.MODID, (String) t[1]));
        }
    }

    static void stress(RegisterStressValuesEvent e) {
        e.registerStress(HYDRAULIC_PRESS, 8F); e.registerStress(ROLLING_MILL, 6F); e.registerStress(WIRE_DRAWER, 4F); e.registerStress(GEAR_CUTTER, 4F);
        e.registerStress(RIVETER, 6F); e.registerStress(SCREW_MACHINE, 3F); e.registerStress(POLISHING_DRUM, 4F); e.registerStress(CAROUSEL, 2F);
        e.registerStress(RECIP_PUMP, 6F); e.registerStress(FOUNDRY, 4F);
    }

    // ================================================================== helpers
    static ItemStack ing(int meta, int n) { return new ItemStack(Workshop.ingredient(), n, meta); }
    static boolean is(ItemStack st, Item i) { return st.getItem() == i; }
    static boolean ing(ItemStack st, int meta) { return st.getItem() == Workshop.ingredient() && st.getMetadata() == meta; }
    static boolean blk(ItemStack st, Block b) { return st.getItem() == Item.getItemFromBlock(b); }
    static boolean blk(ItemStack st, Block b, int meta) { return blk(st, b) && st.getMetadata() == meta; }
    static Mach.Recipe r(int a, ItemStack out, float work) { return new Mach.Recipe(a, 0, out, work); }
    static void fx(TileEntity te, int kind, double y, double a, double b, double c) { Workshop.proxy.fx(te.getWorld(), kind, te.getPos().getX() + 0.5, te.getPos().getY() + y, te.getPos().getZ() + 0.5, a, b, c); }
    static void sound(TileEntity te, net.minecraft.util.SoundEvent s, float vol, float pitch) { te.getWorld().playSound(null, te.getPos(), s, SoundCategory.BLOCKS, vol, pitch); }

    /** ingot -> sheet (press / mill / foundry): iron, gold, Create copper, brass */
    @Nullable
    static ItemStack sheetOf(ItemStack in) {
        if (is(in, Items.IRON_INGOT)) return ing(24, 1);
        if (is(in, Items.GOLD_INGOT)) return ing(25, 1);
        if (ing(in, 16)) return ing(22, 1);
        if (ing(in, 18)) return ing(23, 1);
        return null;
    }

    abstract static class Proc extends Mach.ProcTE {
        final String name;
        Proc(String name) { this.name = name; }
        @Override void goggle(List<String> l) { l.add(TextFormatting.GRAY + this.name); this.gogglesInv(l); }
        /** progress 0..1 (client, smooth) */
        public float phase(float pt) { return this.work <= 0 ? 0 : Math.min(1, (this.prevProgress + (this.progress - this.prevProgress) * pt) / this.work); }
    }

    // ================================================================== hydraulic press
    public static class PressTE extends Proc {
        public final FluidTank tank = new FluidTank(4000) {
            @Override public boolean canFillFluidType(FluidStack f) { return f != null && f.getFluid() == FluidRegistry.WATER; }
            @Override protected void onContentsChanged() { PressTE.this.dirtyInv = true; }
        };
        public PressTE() { super("Hydraulic Press"); this.tank.setTileEntity(this); }

        @Nullable @Override
        Mach.Recipe find(ItemStack a, ItemStack b) {
            if (blk(a, Blocks.IRON_BLOCK)) return r(1, ing(24, 9), 240);
            if (blk(a, Blocks.GOLD_BLOCK)) return r(1, ing(25, 9), 240);
            if (blk(a, BlockInit.METAL, 1)) return r(1, ing(22, 9), 240);
            if (blk(a, BlockInit.METAL, 3)) return r(1, ing(23, 9), 240);
            if (is(a, Items.IRON_NUGGET)) return r(9, new ItemStack(Items.IRON_INGOT), 120);
            if (blk(a, Blocks.SAND, 0)) return r(4, new ItemStack(Blocks.SANDSTONE), 120);
            if (blk(a, Blocks.SNOW)) return r(1, new ItemStack(Blocks.ICE), 100);
            if (blk(a, Blocks.ICE)) return r(1, new ItemStack(Blocks.PACKED_ICE), 160);
            if (is(a, Items.REEDS)) return r(3, new ItemStack(Items.PAPER, 3), 100);
            return null;
        }

        @Override boolean ready() { return this.tank.getFluidAmount() >= 10; }

        @Override
        void onMade(Mach.Recipe r) {
            this.tank.drain(10, true);
            sound(this, SoundInit.block_press_activate, 0.6F, 0.6F);
            sound(this, SoundEvents.BLOCK_PISTON_EXTEND, 0.3F, 0.5F);
        }

        @Override
        void workFx() {
            if (this.progress >= this.work * 0.92F && this.prevProgress < this.work * 0.92F) fx(this, Fx.STEAM, 0.45, 0, 0.04, 0);
        }

        @Override
        boolean click(EntityPlayer p, EnumHand hand, EnumFacing side) {
            if (FluidUtil.interactWithFluidHandler(p, hand, this.tank)) return true;
            return super.click(p, hand, side);
        }

        @Override
        void goggle(List<String> l) {
            super.goggle(l);
            l.add(TextFormatting.GRAY + " Water: " + (this.tank.getFluidAmount() < 10 ? TextFormatting.RED : TextFormatting.AQUA) + this.tank.getFluidAmount() + " / 4000 mB");
        }

        @Override public boolean hasCapability(Capability<?> c, @Nullable EnumFacing f) { return c == CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY || super.hasCapability(c, f); }
        @SuppressWarnings("unchecked")
        @Override public <T> T getCapability(Capability<T> c, @Nullable EnumFacing f) { return c == CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY ? (T) this.tank : super.getCapability(c, f); }
        @Override void save(NBTTagCompound n) { super.save(n); n.setTag("Tank", this.tank.writeToNBT(new NBTTagCompound())); }
        @Override void load(NBTTagCompound n) { super.load(n); this.tank.readFromNBT(n.getCompoundTag("Tank")); }
    }

    // ================================================================== rolling mill
    public static class MillTE extends Proc {
        public MillTE() { super("Rolling Mill"); }
        @Nullable @Override
        Mach.Recipe find(ItemStack a, ItemStack b) {
            ItemStack s = sheetOf(a);
            if (s != null) return r(1, s, 60);
            if (is(a, Workshop.IRON_ROD)) return r(1, new ItemStack(IRON_WIRE, 2), 60);
            return null;
        }
        @Override void onMade(Mach.Recipe r) { sound(this, SoundEvents.BLOCK_IRON_TRAPDOOR_CLOSE, 0.4F, 0.6F); }
        @Override void workFx() { if (this.world.rand.nextInt(6) == 0) fx(this, Fx.SPARK, 0.6, (this.world.rand.nextDouble() - .5) * .1, 0.12, (this.world.rand.nextDouble() - .5) * .1); }
    }

    // ================================================================== wire drawing
    public static class WireTE extends Proc {
        public WireTE() { super("Wire Drawing Machine"); }
        @Nullable @Override
        Mach.Recipe find(ItemStack a, ItemStack b) {
            if (is(a, Workshop.IRON_ROD)) return r(1, new ItemStack(IRON_WIRE, 3), 100);
            if (ing(a, 16)) return r(1, new ItemStack(COPPER_WIRE, 4), 100);
            if (is(a, Items.GOLD_INGOT)) return r(1, new ItemStack(GOLD_WIRE, 4), 100);
            return null;
        }
        @Override void onMade(Mach.Recipe r) { sound(this, SoundEvents.ENTITY_LEASHKNOT_PLACE, 0.6F, 1.4F); }
    }

    // ================================================================== gear cutter
    public static class CutterTE extends Proc {
        public CutterTE() { super("Gear Cutter"); }
        @Nullable @Override
        Mach.Recipe find(ItemStack a, ItemStack b) {
            if (is(a, GEAR_BLANK)) return r(1, new ItemStack(MACHINED_GEAR), 160);
            if (blk(a, Blocks.PLANKS)) return r(1, new ItemStack(BlockInit.COG_SMALL, 2), 80);
            if (blk(a, Blocks.LOG) || blk(a, Blocks.LOG2)) return r(1, new ItemStack(BlockInit.COG_LARGE), 120);
            return null;
        }
        @Override void onMade(Mach.Recipe r) { sound(this, SoundInit.item_sandpaper_used, 0.6F, 0.7F); }
        @Override
        void workFx() {
            if (this.world.rand.nextInt(3) != 0) return;
            ItemStack in = this.inv.getStackInSlot(0);
            if (is(in, GEAR_BLANK)) fx(this, Fx.SPARK, 0.75, (this.world.rand.nextDouble() - .5) * .15, 0.08, (this.world.rand.nextDouble() - .5) * .15);
            else fx(this, Fx.DUST, 0.75, Item.getIdFromItem(in.getItem()), in.getMetadata(), 0);
        }
    }

    // ================================================================== riveting machine
    public static class RivetTE extends Proc {
        public RivetTE() { super("Riveting Machine"); }
        @Override boolean second(ItemStack st) { return is(st, RIVETS); }
        @Override boolean first(ItemStack st) { return ing(st, 22) || ing(st, 23) || ing(st, 24) || ing(st, 15); }
        @Nullable @Override
        Mach.Recipe find(ItemStack a, ItemStack b) {
            if (!is(b, RIVETS)) return null;
            if (ing(a, 24)) return new Mach.Recipe(1, 4, new ItemStack(PANEL_IRON, 2), 120);
            if (ing(a, 22)) return new Mach.Recipe(1, 4, new ItemStack(PANEL_COPPER, 2), 120);
            if (ing(a, 23)) return new Mach.Recipe(1, 4, new ItemStack(PANEL_BRASS, 2), 120);
            if (ing(a, 15)) return new Mach.Recipe(1, 2, new ItemStack(BlockInit.CASING, 1, 0), 100);
            return null;
        }
        @Override void onMade(Mach.Recipe r) { sound(this, SoundEvents.BLOCK_ANVIL_PLACE, 0.25F, 1.8F); }
        @Override void workFx() {
            // a rivet set every quarter of the work
            float q = this.work / 4;
            if ((int) (this.progress / q) != (int) (this.prevProgress / q)) for (int i = 0; i < 4; i++) fx(this, Fx.SPARK, 0.55, (this.world.rand.nextDouble() - .5) * .2, 0.1, (this.world.rand.nextDouble() - .5) * .2);
        }
    }

    // ================================================================== screw machine
    public static class ScrewTE extends Proc {
        public ScrewTE() { super("Screw Machine"); }
        @Nullable @Override
        Mach.Recipe find(ItemStack a, ItemStack b) {
            if (is(a, Workshop.IRON_ROD)) return r(1, new ItemStack(BOLTS, 4), 80);
            if (is(a, Items.IRON_INGOT)) return r(1, new ItemStack(BOLTS, 6), 140);
            return null;
        }
        @Override void onMade(Mach.Recipe r) { sound(this, SoundEvents.BLOCK_METAL_HIT, 0.5F, 1.6F); }
        @Override void workFx() {
            if (this.world.rand.nextInt(4) == 0) fx(this, Fx.SPARK, 0.55, (this.world.rand.nextDouble() - .5) * .08, 0.05, (this.world.rand.nextDouble() - .5) * .08);
        }
    }

    // ================================================================== polishing drum
    public static class DrumTE extends Proc {
        public DrumTE() { super("Polishing Drum"); }
        @Nullable @Override
        Mach.Recipe find(ItemStack a, ItemStack b) {
            for (int m : new int[]{1, 3, 5}) if (blk(a, Blocks.STONE, m)) return r(1, new ItemStack(Blocks.STONE, 1, m + 1), 120);
            if (ing(a, 3)) return r(1, ing(4, 1), 200);
            if (blk(a, Blocks.GRAVEL)) return r(1, new ItemStack(Items.FLINT), 160);
            return null;
        }
        @Override void onMade(Mach.Recipe r) { sound(this, SoundInit.item_sandpaper_used, 0.5F, 1.1F); }
        @Override void workFx() {
            if (this.world.getTotalWorldTime() % 10 == 0) this.world.playSound(this.pos.getX() + .5, this.pos.getY() + .5, this.pos.getZ() + .5, SoundEvents.BLOCK_GRAVEL_STEP, SoundCategory.BLOCKS, 0.25F, 1.4F, false);
        }
    }

    // ================================================================== sorting carousel
    /** shaft from below; the turntable turns with it */
    public static class CarouselBlock extends Mach.MBlock {
        CarouselBlock() {
            super(Material.IRON, MapColor.STONE, SoundType.METAL, Mach.BACK, CarouselTE::new,
                    "Items put in on top ride the turntable and leave", "at the side whose filter matches (right-click a side", "with an item; sneak empty-handed clears), else the front.");
        }
        @Override public boolean hasShaftTowards(net.minecraft.world.World w, BlockPos p, IBlockState s, EnumFacing side) { return side == EnumFacing.DOWN; }
        @Override public EnumFacing.Axis getRotationAxis(IBlockState s) { return EnumFacing.Axis.Y; }
    }

    public static class CarouselTE extends Mach.MTE {
        public static final int MAX = 8;
        /** filters by horizontal index (S, W, N, E) */
        public final ItemStack[] filters = {ItemStack.EMPTY, ItemStack.EMPTY, ItemStack.EMPTY, ItemStack.EMPTY};
        /** riders: stack, start angle (deg, 0 = south, +90 per horizontal index), distance to go, travelled */
        public final List<Rider> riders = new ArrayList<>();
        public float spin, prevSpin;

        public static final class Rider {
            public ItemStack st; public float start, dist, done; int side;
            Rider(ItemStack st, float start, float dist, int side) { this.st = st; this.start = start; this.dist = dist; this.side = side; }
        }

        private final IItemHandler input = new IItemHandler() {
            @Override public int getSlots() { return 1; }
            @Override public ItemStack getStackInSlot(int s) { return ItemStack.EMPTY; }
            @Override public ItemStack insertItem(int s, ItemStack st, boolean sim) { return CarouselTE.this.accept(st, sim); }
            @Override public ItemStack extractItem(int s, int n, boolean sim) { return ItemStack.EMPTY; }
            @Override public int getSlotLimit(int s) { return 64; }
        };

        static boolean matches(ItemStack filter, ItemStack st) {
            return !filter.isEmpty() && filter.getItem() == st.getItem() && (!filter.getHasSubtypes() || filter.getMetadata() == st.getMetadata());
        }

        /** degrees per tick at this speed (one turn per 4 s at 16 RPM... RPM * 0.3) */
        float rate() { return Math.min(this.rpm(), 256) * 0.3F * Math.signum(this.getSpeed() == 0 ? 1 : this.getSpeed()); }

        ItemStack accept(ItemStack st, boolean sim) {
            if (st.isEmpty() || this.riders.size() >= MAX) return st;
            if (sim) return ItemStack.EMPTY;
            EnumFacing back = this.front().getOpposite();
            int target = this.front().getHorizontalIndex();
            for (int i = 0; i < 4; i++) if (matches(this.filters[i], st)) { target = i; break; }
            float start = back.getHorizontalIndex() * 90F;
            float dist = Math.floorMod(target - back.getHorizontalIndex(), 4) * 90F;
            if (dist == 0) dist = 360;
            this.riders.add(new Rider(st.copy(), start, dist, target));
            this.sync();
            return ItemStack.EMPTY;
        }

        @Override
        public void tick() {
            super.tick();
            this.prevSpin = this.spin;
            float step = Math.abs(this.rate());
            if (step == 0) return;
            this.spin += step;
            for (Rider r : this.riders) r.done = Math.min(r.dist, r.done + step);
            if (this.world.isRemote) return;
            boolean changed = false;
            for (java.util.Iterator<Rider> it = this.riders.iterator(); it.hasNext(); ) {
                Rider r = it.next();
                if (r.done < r.dist) continue;
                EnumFacing f = EnumFacing.getHorizontal(r.side);
                Ws.output(this.world, this.pos.offset(f), f.getOpposite(), r.st);
                it.remove(); changed = true;
                this.world.playSound(null, this.pos, SoundEvents.ENTITY_ITEMFRAME_REMOVE_ITEM, SoundCategory.BLOCKS, 0.3F, 1.2F);
            }
            if (this.world.getTotalWorldTime() % 10 == 0) this.suck();
            if (changed) this.sync();
        }

        void suck() {
            for (EntityItem e : this.world.getEntitiesWithinAABB(EntityItem.class, new AxisAlignedBB(this.pos.up()).grow(0, 0.2, 0).offset(0, -0.3, 0))) {
                if (this.riders.size() >= MAX) return;
                this.accept(e.getItem(), false); e.setDead();
            }
        }

        @Override
        boolean click(EntityPlayer p, EnumHand hand, EnumFacing side) {
            if (this.world.isRemote) return true;
            ItemStack held = p.getHeldItem(hand);
            if (side.getAxis().isHorizontal()) {
                if (held.isEmpty() && !p.isSneaking()) return true;
                this.filters[side.getHorizontalIndex()] = held.isEmpty() ? ItemStack.EMPTY : ItemHandlerHelper.copyStackWithSize(held, 1);
                Ws.say(this.world, this.pos, "Carousel " + side.getName() + " side: " + (held.isEmpty() ? "no filter" : held.getDisplayName()));
                this.sync();
                return true;
            }
            if (!held.isEmpty()) p.setHeldItem(hand, this.accept(held, false));
            return true;
        }

        @Override
        void goggle(List<String> l) {
            l.add(TextFormatting.GRAY + "Sorting Carousel");
            l.add(TextFormatting.GRAY + " Riding: " + TextFormatting.AQUA + this.riders.size() + " / " + MAX);
            for (int i = 0; i < 4; i++) if (!this.filters[i].isEmpty())
                l.add(TextFormatting.GRAY + " " + EnumFacing.getHorizontal(i).getName() + ": " + TextFormatting.AQUA + this.filters[i].getDisplayName());
            if (this.rpm() == 0) l.add(TextFormatting.DARK_GRAY + " Needs rotation (shaft from below)");
        }

        @Override List<ItemStack> drops() { List<ItemStack> l = new ArrayList<>(); for (Rider r : this.riders) l.add(r.st); return l; }
        @Override int comparator() { return this.riders.size() * 15 / MAX; }

        @Override public boolean hasCapability(Capability<?> c, @Nullable EnumFacing f) { return c == CapabilityItemHandler.ITEM_HANDLER_CAPABILITY || super.hasCapability(c, f); }
        @SuppressWarnings("unchecked")
        @Override public <T> T getCapability(Capability<T> c, @Nullable EnumFacing f) { return c == CapabilityItemHandler.ITEM_HANDLER_CAPABILITY ? (T) this.input : super.getCapability(c, f); }

        @Override
        void save(NBTTagCompound n) {
            super.save(n);
            for (int i = 0; i < 4; i++) n.setTag("F" + i, this.filters[i].writeToNBT(new NBTTagCompound()));
            NBTTagList l = new NBTTagList();
            for (Rider r : this.riders) { NBTTagCompound t = r.st.writeToNBT(new NBTTagCompound()); t.setFloat("Start", r.start); t.setFloat("Dist", r.dist); t.setFloat("Done", r.done); t.setInteger("Side", r.side); l.appendTag(t); }
            n.setTag("Riders", l);
        }

        @Override
        void load(NBTTagCompound n) {
            super.load(n);
            for (int i = 0; i < 4; i++) this.filters[i] = new ItemStack(n.getCompoundTag("F" + i));
            this.riders.clear();
            NBTTagList l = n.getTagList("Riders", 10);
            for (int i = 0; i < l.tagCount(); i++) { NBTTagCompound t = l.getCompoundTagAt(i); Rider r = new Rider(new ItemStack(t), t.getFloat("Start"), t.getFloat("Dist"), t.getInteger("Side")); r.done = t.getFloat("Done"); this.riders.add(r); }
        }
    }

    // ================================================================== reciprocating pump
    public static class PumpTE extends Mach.MTE implements Mach.Pressure {
        public static final int BUF = 1000;
        public final FluidTank buf = new FluidTank(BUF);
        public float pressure, rate, crank, prevCrank;
        private int moved;

        @Override public float pressure() { return this.pressure; }

        @Nullable IFluidHandler handler(EnumFacing f) {
            TileEntity te = this.world.getTileEntity(this.pos.offset(f));
            return te != null && te.hasCapability(CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY, f.getOpposite()) ? te.getCapability(CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY, f.getOpposite()) : null;
        }

        @Override
        public void tick() {
            super.tick();
            this.prevCrank = this.crank;
            this.crank += this.getSpeed() * 0.3F;   // degrees per tick
            if (this.world.isRemote || this.rpm() == 0) { if (!this.world.isRemote && this.pressure > 0) this.decay(); return; }
            int amount = Math.round(Math.min(this.rpm(), 256) / 16F * 25 * this.eff());
            EnumFacing back = this.front().getOpposite();
            // draw from behind: a fluid handler, or a source block (water is endless, lava is used up)
            int room = BUF - this.buf.getFluidAmount();
            if (room > 0) {
                IFluidHandler in = this.handler(back);
                FluidStack want = this.buf.getFluid() == null ? null : new FluidStack(this.buf.getFluid(), Math.min(room, amount));
                FluidStack got = in == null ? null : want != null ? in.drain(want, true) : in.drain(Math.min(room, amount), true);
                if (got == null) {
                    BlockPos bp = this.pos.offset(back);
                    IBlockState s = this.world.getBlockState(bp);
                    Fluid f = s.getMaterial() == Material.WATER ? FluidRegistry.WATER : s.getMaterial() == Material.LAVA ? FluidRegistry.LAVA : null;
                    if (f != null && s.getBlock().getMetaFromState(s) == 0 && (this.buf.getFluid() == null || this.buf.getFluid().getFluid() == f)) {
                        if (f == FluidRegistry.WATER) got = new FluidStack(f, Math.min(room, amount));
                        else if (room >= 1000) { got = new FluidStack(f, 1000); this.world.setBlockToAir(bp); }
                    }
                }
                if (got != null) this.buf.fill(got, true);
            }
            // push to the front
            IFluidHandler out = this.handler(this.front());
            int pushed = 0;
            if (out != null && this.buf.getFluid() != null) {
                pushed = out.fill(new FluidStack(this.buf.getFluid(), Math.min(this.buf.getFluidAmount(), amount)), true);
                if (pushed > 0) this.buf.drain(pushed, true);
            }
            this.moved += pushed;
            // pressure: what the piston can't get rid of builds up, up to 10 bar at full speed
            float target = 1 + 9 * this.buf.getFluidAmount() / (float) BUF * Math.min(1, this.rpm() / 128F);
            this.pressure += (target - this.pressure) * 0.1F;
            if (this.world.getTotalWorldTime() % 20 == 0) {
                this.rate = this.moved / 20F; this.moved = 0;
                if (pushed > 0) sound(this, SoundEvents.BLOCK_PISTON_CONTRACT, 0.15F, 1.5F);
                this.sync();
            }
        }

        void decay() { this.pressure = Math.max(0, this.pressure - 0.05F); this.rate = 0; if (this.world.getTotalWorldTime() % 20 == 0) this.sync(); }

        /** piston stroke 0..1 */
        public float stroke(float pt) { return 0.5F + 0.5F * (float) Math.sin(Math.toRadians(this.prevCrank + (this.crank - this.prevCrank) * pt)); }

        @Override
        void goggle(List<String> l) {
            l.add(TextFormatting.GRAY + "Reciprocating Pump");
            FluidStack f = this.buf.getFluid();
            l.add(TextFormatting.GRAY + " Pumping: " + TextFormatting.AQUA + String.format("%.1f mB/t", this.rate) + (f != null ? TextFormatting.GRAY + " of " + f.getLocalizedName() : ""));
            l.add(TextFormatting.GRAY + " Pressure: " + (this.pressure > 7 ? TextFormatting.GOLD : TextFormatting.AQUA) + String.format("%.1f bar", this.pressure));
            l.add(TextFormatting.GRAY + " Chamber: " + TextFormatting.AQUA + this.buf.getFluidAmount() + " / " + BUF + " mB");
        }

        @Override int comparator() { return Math.min(15, Math.round(this.pressure * 1.5F)); }
        @Override public boolean hasCapability(Capability<?> c, @Nullable EnumFacing f) { return c == CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY || super.hasCapability(c, f); }
        @SuppressWarnings("unchecked")
        @Override public <T> T getCapability(Capability<T> c, @Nullable EnumFacing f) { return c == CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY ? (T) this.buf : super.getCapability(c, f); }
        @Override void save(NBTTagCompound n) { super.save(n); n.setTag("Buf", this.buf.writeToNBT(new NBTTagCompound())); n.setFloat("Pressure", this.pressure); n.setFloat("Rate", this.rate); }
        @Override void load(NBTTagCompound n) { super.load(n); this.buf.readFromNBT(n.getCompoundTag("Buf")); this.pressure = n.getFloat("Pressure"); this.rate = n.getFloat("Rate"); }
    }

    // ================================================================== automated foundry
    public static final String[] METALS = {"iron", "gold", "copper", "zinc", "brass"};
    public static final String[] MOLDS = {"Ingot", "Nugget", "Block", "Sheet", "Rod", "Gear Blank"};
    static final int[] MOLD_MB = {144, 16, 1296, 144, 72, 288};
    public static final int POUR = 40, COOL = 160;

    /** {metal index, mB} for a meltable item, or null */
    @Nullable
    static int[] melt(ItemStack st) {
        Item i = st.getItem();
        if (i == Items.IRON_INGOT) return new int[]{0, 144};
        if (i == Items.GOLD_INGOT) return new int[]{1, 144};
        if (i == Items.IRON_NUGGET) return new int[]{0, 16};
        if (i == Items.GOLD_NUGGET) return new int[]{1, 16};
        if (blk(st, Blocks.IRON_ORE)) return new int[]{0, 288};
        if (blk(st, Blocks.GOLD_ORE)) return new int[]{1, 288};
        if (blk(st, Blocks.IRON_BLOCK)) return new int[]{0, 1296};
        if (blk(st, Blocks.GOLD_BLOCK)) return new int[]{1, 1296};
        if (i == Workshop.ingredient()) {
            switch (st.getMetadata()) {
                case 16: return new int[]{2, 144}; case 17: return new int[]{3, 144}; case 18: return new int[]{4, 144};
                case 19: return new int[]{2, 16}; case 20: return new int[]{3, 16}; case 21: return new int[]{4, 16};
                case 26: return new int[]{0, 144}; case 27: return new int[]{1, 144}; case 28: return new int[]{2, 144}; case 29: return new int[]{3, 144};
                default: return null;
            }
        }
        if (blk(st, BlockInit.METAL) && st.getMetadata() >= 1) return new int[]{st.getMetadata() + 1, 1296};   // copper 1, zinc 2, brass 3
        Block ore = Block.getBlockFromItem(i);
        if (ore != Blocks.AIR && "ore".equals(ore.getRegistryName().getResourcePath()) && "create".equals(ore.getRegistryName().getResourceDomain())) return new int[]{2 + (st.getMetadata() & 1), 288};
        return null;
    }

    /** what a mold makes from a metal, or empty */
    static ItemStack cast(int metal, int mold) {
        switch (mold) {
            case 0: return metal == 0 ? new ItemStack(Items.IRON_INGOT) : metal == 1 ? new ItemStack(Items.GOLD_INGOT) : ing(14 + metal, 1);
            case 1: return metal == 0 ? new ItemStack(Items.IRON_NUGGET) : metal == 1 ? new ItemStack(Items.GOLD_NUGGET) : ing(17 + metal, 1);
            case 2: return metal == 0 ? new ItemStack(Blocks.IRON_BLOCK) : metal == 1 ? new ItemStack(Blocks.GOLD_BLOCK) : new ItemStack(BlockInit.METAL, 1, metal - 1);
            case 3: return metal == 0 ? ing(24, 1) : metal == 1 ? ing(25, 1) : metal == 2 ? ing(22, 1) : metal == 4 ? ing(23, 1) : ItemStack.EMPTY;
            case 4: return metal == 0 ? new ItemStack(Workshop.IRON_ROD) : ItemStack.EMPTY;
            default: return metal == 0 ? new ItemStack(GEAR_BLANK) : ItemStack.EMPTY;
        }
    }

    public static class FoundryTE extends Mach.MTE {
        /** 0 = feed, 1 = cast (in the mold), 2 = finished */
        public final ItemStackHandler inv = new ItemStackHandler(3) { @Override protected void onContentsChanged(int s) { FoundryTE.this.dirty = true; } };
        public final int[] molten = new int[METALS.length];
        /** 0 idle, 1 pouring, 2 cooling */
        public int stage, timer, metal = -1;
        public float meltWork, tilt, prevTilt;
        boolean dirty;
        private final IItemHandler outside = new IItemHandler() {
            @Override public int getSlots() { return 3; }
            @Override public ItemStack getStackInSlot(int s) { return FoundryTE.this.inv.getStackInSlot(s); }
            @Override public ItemStack insertItem(int s, ItemStack st, boolean sim) { return melt(st) != null ? FoundryTE.this.inv.insertItem(0, st, sim) : st; }
            @Override public ItemStack extractItem(int s, int n, boolean sim) { return s == 2 ? FoundryTE.this.inv.extractItem(2, n, sim) : ItemStack.EMPTY; }
            @Override public int getSlotLimit(int s) { return 64; }
        };

        public FoundryTE() { this.options("Mold", MOLDS); }

        /** heat level from below: 0 none, 1 lava, 2 kindled burner, 4 seething */
        int heat() {
            IBlockState s = this.world.getBlockState(this.pos.down());
            if (s.getBlock() instanceof BlockBlazeBurner) {
                BlockBlazeBurner.Variant v = s.getValue(BlockBlazeBurner.VARIANT);
                return v == BlockBlazeBurner.Variant.SUPERHEATED ? 4 : v == BlockBlazeBurner.Variant.HEATED ? 2 : 0;
            }
            return s.getMaterial() == Material.LAVA ? 1 : 0;
        }

        public int tempC() { int h = this.heat(); return h == 4 ? 1650 : h == 2 ? 1250 : h == 1 ? 1100 : 25; }
        boolean watered() { for (EnumFacing f : EnumFacing.HORIZONTALS) if (this.world.getBlockState(this.pos.offset(f)).getMaterial() == Material.WATER) return true; return false; }

        @Override
        public void tick() {
            super.tick();
            this.prevTilt = this.tilt;
            this.tilt += ((this.stage == 1 ? 1 : 0) - this.tilt) * 0.15F;
            if (this.world.isRemote) {
                if (this.stage == 2 && this.timer > COOL / 2 && this.watered() && this.world.rand.nextInt(4) == 0) Shop.fx(this, Fx.STEAM, 0.7, 0, 0.04, 0);
                if (this.heat() > 0 && this.world.rand.nextInt(12) == 0) Shop.fx(this, Fx.HEAT, 0.95, 0, 0.02, 0);
                return;
            }
            int h = this.heat();
            // melting: only with heat
            ItemStack feed = this.inv.getStackInSlot(0);
            int[] m = feed.isEmpty() ? null : melt(feed);
            if (h > 0 && m != null && this.total() + m[1] <= 4 * 1296) {
                this.meltWork += 4 * h * this.eff();
                if (this.meltWork >= m[1]) { this.meltWork = 0; this.inv.extractItem(0, 1, false); this.molten[m[0]] += m[1]; this.dirty = true;
                    sound(this, SoundEvents.BLOCK_LAVA_POP, 0.4F, 1.2F); }
            } else this.meltWork = 0;
            // pour / cool / eject: the mold line runs on rotation
            if (this.rpm() > 0) {
                float spd = Math.min(this.rpm(), 256) / 32F * this.eff();
                if (this.stage == 0 && this.inv.getStackInSlot(1).isEmpty()) {
                    int best = -1;
                    for (int i = 0; i < METALS.length; i++) if (this.molten[i] >= MOLD_MB[this.opt] && !cast(i, this.opt).isEmpty() && (best < 0 || this.molten[i] > this.molten[best])) best = i;
                    if (best >= 0) { this.metal = best; this.molten[best] -= MOLD_MB[this.opt]; this.stage = 1; this.timer = 0; this.inv.setStackInSlot(1, cast(best, this.opt)); sound(this, SoundEvents.ITEM_BUCKET_EMPTY_LAVA, 0.5F, 1.1F); }
                } else if (this.stage == 1) {
                    if ((this.timer += Math.max(1, Math.round(spd))) >= POUR) { this.stage = 2; this.timer = 0; this.dirty = true; }
                } else if (this.stage == 2) {
                    this.timer += Math.max(1, Math.round(spd * (this.watered() ? 2 : 1)));
                    if (this.timer >= COOL && this.fits(this.inv.getStackInSlot(1))) {
                        ItemStack c = this.inv.getStackInSlot(1);
                        ItemStack out = this.inv.getStackInSlot(2);
                        if (out.isEmpty()) this.inv.setStackInSlot(2, c.copy()); else out.grow(c.getCount());
                        this.inv.setStackInSlot(1, ItemStack.EMPTY);
                        this.stage = 0; this.timer = 0; this.metal = -1;
                        sound(this, SoundEvents.BLOCK_FIRE_EXTINGUISH, 0.4F, 1.5F);
                    }
                }
            }
            if (this.world.getTotalWorldTime() % 10 == 0) this.eject();
            if (this.dirty || this.world.getTotalWorldTime() % 20 == 0) { this.dirty = false; this.sync(); }
        }

        int total() { int t = 0; for (int x : this.molten) t += x; return t; }

        boolean fits(ItemStack res) {
            ItemStack out = this.inv.getStackInSlot(2);
            return out.isEmpty() || ItemHandlerHelper.canItemStacksStack(out, res) && out.getCount() + res.getCount() <= out.getMaxStackSize();
        }

        void eject() {
            ItemStack out = this.inv.getStackInSlot(2);
            if (out.isEmpty()) return;
            EnumFacing f = this.front();
            TileEntity te = this.world.getTileEntity(this.pos.offset(f));
            if (te == null || !te.hasCapability(CapabilityItemHandler.ITEM_HANDLER_CAPABILITY, f.getOpposite())) return;
            IItemHandler h = te.getCapability(CapabilityItemHandler.ITEM_HANDLER_CAPABILITY, f.getOpposite());
            if (h != null) this.inv.setStackInSlot(2, ItemHandlerHelper.insertItemStacked(h, out.copy(), false));
        }

        /** 0..1 how hot the cast still is (client) */
        public float glow() { return this.stage == 1 ? 1 : this.stage == 2 ? Math.max(0, 1 - this.timer / (float) COOL) : 0; }

        @Override
        boolean click(EntityPlayer p, EnumHand hand, EnumFacing side) {
            if (this.world.isRemote) return true;
            ItemStack held = p.getHeldItem(hand);
            if (!held.isEmpty() && melt(held) != null) { p.setHeldItem(hand, this.inv.insertItem(0, held, false)); return true; }
            for (int s : new int[]{2, 0}) if (!this.inv.getStackInSlot(s).isEmpty()) { ItemHandlerHelper.giveItemToPlayer(p, this.inv.extractItem(s, 64, false)); return true; }
            return true;
        }

        @Override
        void goggle(List<String> l) {
            l.add(TextFormatting.GRAY + "Automated Foundry");
            int h = this.heat();
            l.add(TextFormatting.GRAY + " Temperature: " + (h == 0 ? TextFormatting.RED + "cold (needs a kindled Blaze Burner or lava below)" : TextFormatting.GOLD + "" + this.tempC() + " C"));
            for (int i = 0; i < METALS.length; i++) if (this.molten[i] > 0) l.add(TextFormatting.GRAY + " Molten " + METALS[i] + ": " + TextFormatting.AQUA + this.molten[i] + " mB");
            l.add(TextFormatting.GRAY + " Mold: " + TextFormatting.AQUA + MOLDS[this.opt] + " (" + MOLD_MB[this.opt] + " mB)");
            String st = this.stage == 1 ? "pouring" : this.stage == 2 ? "cooling " + Math.min(100, this.timer * 100 / COOL) + "%" + (this.watered() ? " (water-cooled)" : "") : this.rpm() == 0 ? "needs rotation" : "waiting for metal";
            l.add(TextFormatting.GRAY + " Stage: " + TextFormatting.AQUA + st);
            ItemStack in = this.inv.getStackInSlot(0), out = this.inv.getStackInSlot(2);
            if (!in.isEmpty()) l.add(TextFormatting.GRAY + " Melting: " + TextFormatting.AQUA + in.getCount() + "x " + in.getDisplayName());
            if (!out.isEmpty()) l.add(TextFormatting.GRAY + " Done: " + TextFormatting.AQUA + out.getCount() + "x " + out.getDisplayName());
        }

        @Override List<ItemStack> drops() { List<ItemStack> l = new ArrayList<>(); for (int i = 0; i < 3; i++) l.add(this.inv.getStackInSlot(i)); return l; }
        @Override int comparator() { return Math.min(15, this.total() * 15 / (4 * 1296)); }

        @Override public boolean hasCapability(Capability<?> c, @Nullable EnumFacing f) { return c == CapabilityItemHandler.ITEM_HANDLER_CAPABILITY || super.hasCapability(c, f); }
        @SuppressWarnings("unchecked")
        @Override public <T> T getCapability(Capability<T> c, @Nullable EnumFacing f) { return c == CapabilityItemHandler.ITEM_HANDLER_CAPABILITY ? (T) this.outside : super.getCapability(c, f); }

        @Override
        void save(NBTTagCompound n) {
            super.save(n);
            n.setTag("Inv", this.inv.serializeNBT()); n.setIntArray("Molten", this.molten);
            n.setInteger("Stage", this.stage); n.setInteger("Timer", this.timer); n.setInteger("Metal", this.metal); n.setFloat("MeltWork", this.meltWork);
        }

        @Override
        void load(NBTTagCompound n) {
            super.load(n);
            this.inv.deserializeNBT(Ws.noSize(n.getCompoundTag("Inv")));
            int[] m = n.getIntArray("Molten"); for (int i = 0; i < Math.min(m.length, this.molten.length); i++) this.molten[i] = m[i];
            this.stage = n.getInteger("Stage"); this.timer = n.getInteger("Timer"); this.metal = n.hasKey("Metal") ? n.getInteger("Metal") : -1; this.meltWork = n.getFloat("MeltWork");
        }
    }
}
