package com.pride.workshop;

import net.minecraft.block.Block;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import nl.melonstudios.create.block.BlockBlazeBurner;
import nl.melonstudios.create.init.BlockInit;
import nl.melonstudios.create.ponder.CreatePonderPlanBuilder;
import nl.melonstudios.ponder.PonderRegistrar;
import nl.melonstudios.ponder.scene.IPonderSceneProvider;

import static com.pride.workshop.WsPonder.*;

/** Ponder scenes of Shop (texts copied into the lang file by tools/gen_assets.py) */
final class ShopPonder {
    private ShopPonder() { }

    /** motor behind a machine at (2,1,2) facing north: motor (2,1,4) -> shaft (2,1,3) */
    static void drive(CreatePonderPlanBuilder b, Block machine) {
        kin(b, p(2, 1, 4), dir(BlockInit.CREATIVE_MOTOR, EnumFacing.NORTH));
        kin(b, p(2, 1, 3), ax(BlockInit.SHAFT, EnumFacing.Axis.Z));
        kin(b, p(2, 1, 2), hor(machine, EnumFacing.NORTH));
    }

    static void spin(CreatePonderPlanBuilder b, int rpm) { for (int z = 2; z < 5; z++) b.setSpeed(p(2, 1, z), rpm); }

    /** motor at the side of a machine at (2,1,2) whose shaft runs along x: motor (0,1,2) -> shaft (1,1,2) */
    static void driveSide(CreatePonderPlanBuilder b, Block machine) {
        kin(b, p(0, 1, 2), dir(BlockInit.CREATIVE_MOTOR, EnumFacing.EAST));
        kin(b, p(1, 1, 2), ax(BlockInit.SHAFT, EnumFacing.Axis.X));
        kin(b, p(2, 1, 2), hor(machine, EnumFacing.NORTH));
    }

    static void spinSide(CreatePonderPlanBuilder b, int rpm) { for (int x = 0; x < 3; x++) b.setSpeed(p(x, 1, 2), rpm); }

    static <T extends Mach.ProcTE> void load(CreatePonderPlanBuilder b, Class<T> c, ItemStack in, ItemStack second, float work) {
        b.modifyTileEntity(p(2, 1, 2), c, t -> { t.inv.setStackInSlot(0, in); t.inv.setStackInSlot(1, second); t.work = work; });
    }

    static void register(PonderRegistrar r, IPonderSceneProvider base) {
        WsPonder.scene(r, base, "createworkshop.hydraulic_press", b -> {   // title: Pressing with a Hydraulic Press
            drive(b, Shop.HYDRAULIC_PRESS);
            b.addTooltip(100, 2.5F, 1.5F, 2.5F, "The Hydraulic Press drives its ram with water. Fill it from a bucket or a pipe");
            b.pause(110);
            b.modifyTileEntity(p(2, 1, 2), Shop.PressTE.class, t -> t.tank.fill(new net.minecraftforge.fluids.FluidStack(net.minecraftforge.fluids.FluidRegistry.WATER, 4000), true));
            load(b, Shop.PressTE.class, new ItemStack(Blocks.IRON_BLOCK, 4), ItemStack.EMPTY, 240);
            spin(b, 64);
            b.addTooltip(120, 2.5F, 1.8F, 2.5F, "Give it a block of iron, gold, copper or brass: one stroke makes nine sheets. Each stroke uses 10 mB of water");
            b.pause(130);
            b.addTooltip(110, 2.5F, 1.5F, 2.5F, "It also packs nuggets into ingots, sand into sandstone, snow into ice and sugar cane into paper");
            b.pause(120);
        }, Shop.HYDRAULIC_PRESS);

        WsPonder.scene(r, base, "createworkshop.rolling_mill", b -> {   // title: Rolling Sheets
            driveSide(b, Shop.ROLLING_MILL);
            b.addTooltip(100, 2.5F, 1.5F, 2.5F, "The Rolling Mill takes its shaft through the sides; its two rollers turn towards each other");
            b.pause(110);
            load(b, Shop.MillTE.class, new ItemStack(Items.IRON_INGOT, 16), ItemStack.EMPTY, 60);
            spinSide(b, 64);
            b.addTooltip(120, 2.5F, 1.8F, 2.5F, "Iron, gold, copper and brass ingots go through as sheets, one each and quicker than a press. Iron rods become wire");
            b.pause(130);
        }, Shop.ROLLING_MILL);

        WsPonder.scene(r, base, "createworkshop.wire_drawing_machine", b -> {   // title: Drawing Wire
            drive(b, Shop.WIRE_DRAWER);
            b.addTooltip(100, 2.5F, 1.5F, 2.5F, "The Wire Drawing Machine pulls metal through a die and winds it on a spool");
            b.pause(110);
            load(b, Shop.WireTE.class, new ItemStack(Workshop.IRON_ROD, 16), ItemStack.EMPTY, 100);
            spin(b, 32);
            b.addTooltip(120, 2.5F, 1.8F, 2.5F, "An Iron Rod makes 3 Iron Wire; a copper or gold ingot makes 4 wire. Funnel the wire out of the front or below");
            b.pause(130);
        }, Shop.WIRE_DRAWER);

        WsPonder.scene(r, base, "createworkshop.stamping_dies", b -> {   // title: Stamping Dies for the Drop Hammer
            b.setBlock(p(2, 1, 2), burner(BlockBlazeBurner.Variant.HEATED));
            b.setBlock(p(2, 2, 2), Workshop.FORGING_ANVIL.getDefaultState());
            kin(b, p(2, 4, 2), hor(Workshop.DROP_HAMMER, EnumFacing.EAST));
            for (int x = 0; x < 2; x++) kin(b, p(x, 4, 2), ax(BlockInit.SHAFT, EnumFacing.Axis.X));
            b.addTooltip(110, 2.5F, 2.5F, 2.5F, "The Forging Anvil has three more dies: scroll its value box with a wrench to pick one");
            b.pause(120);
            b.modifyTileEntity(p(2, 2, 2), Forge.AnvilTE.class, t -> { t.die = Forge.GEAR_BLANK; t.inv.setStackInSlot(0, new ItemStack(Items.IRON_INGOT, 8)); t.heat = 900; });
            for (int x = 0; x < 3; x++) b.setSpeed(p(x, 4, 2), 64);
            b.addTooltip(120, 2.5F, 2.8F, 2.5F, "Gear Blank: one hot iron ingot becomes a blank for the Gear Cutter. Rivets: one ingot makes eight, for the Riveting Machine");
            b.pause(130);
            b.addTooltip(110, 2.5F, 2.8F, 2.5F, "Coins: with Create Deco in the pack, iron, gold, copper and brass ingots strike four coins");
            b.pause(120);
        }, Workshop.FORGING_ANVIL);

        WsPonder.scene(r, base, "createworkshop.gear_cutter", b -> {   // title: Cutting Gears
            drive(b, Shop.GEAR_CUTTER);
            b.addTooltip(100, 2.5F, 1.5F, 2.5F, "The Gear Cutter's hob spins fast while the blank turns slowly under it");
            b.pause(110);
            load(b, Shop.CutterTE.class, new ItemStack(Shop.GEAR_BLANK, 8), ItemStack.EMPTY, 160);
            spin(b, 64);
            b.addTooltip(120, 2.5F, 1.8F, 2.5F, "Gear Blanks become Machined Gears. Planks become two small cogwheels, logs a large cogwheel");
            b.pause(130);
        }, Shop.GEAR_CUTTER);

        WsPonder.scene(r, base, "createworkshop.riveting_machine", b -> {   // title: Riveting Panels
            drive(b, Shop.RIVETER);
            b.setBlock(p(0, 1, 1), Shop.PANEL_IRON.getDefaultState());
            b.setBlock(p(4, 1, 1), Shop.PANEL_COPPER.getDefaultState());
            b.setBlock(p(4, 2, 1), Shop.PANEL_BRASS.getDefaultState());
            b.addTooltip(100, 2.5F, 1.5F, 2.5F, "The Riveting Machine needs a sheet and rivets. Rivets always go into its second slot");
            b.pause(110);
            load(b, Shop.RivetTE.class, Shop.ing(24, 8), new ItemStack(Shop.RIVETS, 32), 120);
            spin(b, 32);
            b.addTooltip(120, 2.5F, 1.8F, 2.5F, "A sheet and 4 rivets make two Riveted Panels in iron, copper or brass. Andesite alloy and 2 rivets make an Andesite Casing");
            b.pause(130);
        }, Shop.RIVETER, Shop.PANEL_IRON, Shop.PANEL_COPPER, Shop.PANEL_BRASS);

        WsPonder.scene(r, base, "createworkshop.screw_machine", b -> {   // title: Turning Bolts
            drive(b, Shop.SCREW_MACHINE);
            b.addTooltip(100, 2.5F, 1.5F, 2.5F, "The Screw Machine is a small lathe: the chuck turns with the shaft");
            b.pause(110);
            load(b, Shop.ScrewTE.class, new ItemStack(Workshop.IRON_ROD, 8), ItemStack.EMPTY, 80);
            spin(b, 64);
            b.addTooltip(120, 2.5F, 1.8F, 2.5F, "An Iron Rod turns into 4 Bolts, an iron ingot into 6");
            b.pause(130);
        }, Shop.SCREW_MACHINE);

        WsPonder.scene(r, base, "createworkshop.polishing_drum", b -> {   // title: Tumbling in a Polishing Drum
            driveSide(b, Shop.POLISHING_DRUM);
            b.addTooltip(100, 2.5F, 1.5F, 2.5F, "The Polishing Drum turns a barrel full of grit, slower than its shaft");
            b.pause(110);
            load(b, Shop.DrumTE.class, new ItemStack(Blocks.STONE, 16, 1), ItemStack.EMPTY, 120);
            spinSide(b, 64);
            b.addTooltip(120, 2.5F, 1.8F, 2.5F, "Granite, diorite and andesite come out polished, rose quartz polished, gravel as flint");
            b.pause(130);
        }, Shop.POLISHING_DRUM);

        WsPonder.scene(r, base, "createworkshop.sorting_carousel", b -> {   // title: Sorting with a Carousel
            kin(b, p(2, 1, 2), dir(BlockInit.CREATIVE_MOTOR, EnumFacing.UP));
            kin(b, p(2, 2, 2), hor(Shop.CAROUSEL, EnumFacing.NORTH));
            b.setBlock(p(1, 2, 2), Blocks.CHEST.getDefaultState());
            b.setBlock(p(3, 2, 2), Blocks.CHEST.getDefaultState());
            b.setBlock(p(2, 2, 1), Blocks.CHEST.getDefaultState());
            b.addTooltip(100, 2.5F, 2.5F, 2.5F, "The Sorting Carousel turns on a shaft from below. Items put in on top ride its turntable");
            b.pause(110);
            b.modifyTileEntity(p(2, 2, 2), Shop.CarouselTE.class, t -> { t.filters[EnumFacing.WEST.getHorizontalIndex()] = new ItemStack(Items.IRON_INGOT); t.filters[EnumFacing.EAST.getHorizontalIndex()] = new ItemStack(Items.GOLD_INGOT); });
            b.setSpeed(p(2, 1, 2), 32); b.setSpeed(p(2, 2, 2), 32);
            b.addTooltip(120, 2.5F, 2.8F, 2.5F, "Right-click a side with an item to give it a filter. Matching items leave through that side, the rest through the front");
            b.pause(130);
            b.addTooltip(100, 2.5F, 2.5F, 2.5F, "They go into the inventory or belt there, or drop out. Sneak-click a side with an empty hand to clear its filter");
            b.pause(110);
        }, Shop.CAROUSEL);

        WsPonder.scene(r, base, "createworkshop.reciprocating_pump", b -> {   // title: Pumping with a Reciprocating Pump
            kin(b, p(0, 1, 2), dir(BlockInit.CREATIVE_MOTOR, EnumFacing.EAST));
            kin(b, p(1, 1, 2), ax(BlockInit.COG_LARGE, EnumFacing.Axis.X));
            kin(b, p(1, 2, 3), ax(BlockInit.COG_SMALL, EnumFacing.Axis.X));
            kin(b, p(2, 2, 3), hor(Shop.RECIP_PUMP, EnumFacing.NORTH));
            b.setBlock(p(2, 1, 3), BlockInit.CASING.getDefaultState());
            b.setBlock(p(2, 2, 4), Blocks.WATER.getDefaultState());
            b.setBlock(p(2, 1, 4), Blocks.STONE.getDefaultState());
            b.setBlock(p(2, 2, 2), BlockInit.FLUID_TANK.getDefaultState());
            b.setBlock(p(2, 1, 2), BlockInit.CASING.getDefaultState());
            b.addTooltip(100, 2.5F, 2.5F, 3.5F, "The Reciprocating Pump turns its crank on a shaft through the sides - here geared up by a large and a small cogwheel");
            b.pause(110);
            b.setSpeed(p(0, 1, 2), 32); b.setSpeed(p(1, 1, 2), 32); b.setSpeed(p(1, 2, 3), -64); b.setSpeed(p(2, 2, 3), -64);
            b.addTooltip(120, 2.5F, 2.5F, 3.5F, "Each stroke draws from behind - a tank, or a source block: water never runs out - and forces it into the tank in front");
            b.pause(130);
            b.modifyTileEntity(p(2, 2, 3), Shop.PumpTE.class, t -> t.pressure = 8);
            b.addTooltip(110, 2.5F, 2.5F, 3.5F, "When the front can't take any more, pressure builds up. A Pressure Gauge next to it reads it");
            b.pause(120);
        }, Shop.RECIP_PUMP);

        WsPonder.scene(r, base, "createworkshop.automated_foundry", b -> {   // title: Casting in an Automated Foundry
            b.setBlock(p(2, 1, 2), burner(BlockBlazeBurner.Variant.HEATED));
            kin(b, p(2, 2, 2), hor(Shop.FOUNDRY, EnumFacing.NORTH));
            kin(b, p(2, 2, 3), ax(BlockInit.SHAFT, EnumFacing.Axis.Z));
            kin(b, p(2, 2, 4), dir(BlockInit.CREATIVE_MOTOR, EnumFacing.NORTH));
            b.setBlock(p(2, 1, 3), BlockInit.CASING.getDefaultState()); b.setBlock(p(2, 1, 4), BlockInit.CASING.getDefaultState());
            b.setBlock(p(2, 2, 1), Blocks.CHEST.getDefaultState());
            b.setBlock(p(2, 1, 1), BlockInit.CASING.getDefaultState());
            b.addTooltip(100, 2.5F, 2.5F, 2.5F, "The Automated Foundry melts metal over a kindled or seething Blaze Burner, or lava. Hotter melts faster");
            b.pause(110);
            b.modifyTileEntity(p(2, 2, 2), Shop.FoundryTE.class, t -> { t.inv.setStackInSlot(0, new ItemStack(Items.IRON_INGOT, 16)); t.molten[0] = 576; });
            for (int z = 2; z < 5; z++) b.setSpeed(p(2, 2, z), 32);
            b.addTooltip(120, 2.5F, 2.8F, 2.5F, "Pick the mold with a wrench: ingot, nugget, block, sheet, rod or gear blank. The crucible tips and pours when there is enough metal");
            b.pause(130);
            b.modifyTileEntity(p(2, 2, 2), Shop.FoundryTE.class, t -> { t.stage = 2; t.metal = 0; t.inv.setStackInSlot(1, new ItemStack(Items.IRON_INGOT)); });
            b.addTooltip(110, 2.5F, 2.5F, 2.5F, "The cast cools - water next to the foundry cools it twice as fast - and goes into the inventory or belt in front");
            b.pause(120);
        }, Shop.FOUNDRY);
    }
}
