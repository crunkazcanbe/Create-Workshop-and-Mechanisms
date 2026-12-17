package com.pride.workshop;

import net.minecraft.block.Block;
import net.minecraft.block.BlockLever;
import net.minecraft.block.state.IBlockState;
import net.minecraft.init.Blocks;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import nl.melonstudios.create.block.BlockBlazeBurner;
import nl.melonstudios.create.init.BlockInit;
import nl.melonstudios.create.ponder.CreatePonderPlanBuilder;
import nl.melonstudios.ponder.PonderRegistrar;
import nl.melonstudios.ponder.scene.IPonderSceneProvider;

import static com.pride.workshop.WsPonder.*;

/** Ponder scenes of the Sense module (texts copied into the lang file by tools/gen_assets.py) */
final class SensePonder {
    private SensePonder() { }

    static IBlockState face(Block b, EnumFacing f) { return b.getDefaultState().withProperty(Sense.DirBlock.FACING, f); }
    static IBlockState lamp(boolean on) { return (on ? Blocks.LIT_REDSTONE_LAMP : Blocks.REDSTONE_LAMP).getDefaultState(); }

    /** motor -> shaft -> large cog meshing a small cog -> shaft line along x at y 2 (the speed step shown in the scenes) */
    static void drive(CreatePonderPlanBuilder b, int z) {
        kin(b, p(0, 1, z), dir(BlockInit.CREATIVE_MOTOR, EnumFacing.EAST));
        kin(b, p(1, 1, z), ax(BlockInit.COG_LARGE, EnumFacing.Axis.X));
        kin(b, p(1, 2, z + 1), ax(BlockInit.COG_SMALL, EnumFacing.Axis.X));
    }

    static void register(PonderRegistrar r, IPonderSceneProvider base) {
        WsPonder.scene(r, base, "createworkshop.pressure_gauge", b -> {   // title: Reading Pipe Pressure
            kin(b, p(0, 1, 2), dir(BlockInit.CREATIVE_MOTOR, EnumFacing.UP));
            b.setBlock(p(0, 2, 2), BlockInit.MECHANICAL_PUMP.getDefaultState());
            b.setBlock(p(1, 1, 2), BlockInit.FLUID_PIPE.getDefaultState());
            b.setBlock(p(2, 1, 2), ax(Sense.PRESSURE_GAUGE, EnumFacing.Axis.X));
            b.setTileEntity(p(2, 1, 2), Sense.GaugeTE::new, false);
            b.setBlock(p(3, 1, 2), BlockInit.FLUID_PIPE.getDefaultState());
            b.setBlock(p(4, 1, 2), BlockInit.FLUID_TANK.getDefaultState());
            b.addTooltip(100, 2.5F, 1.5F, 2.5F, "A Pressure Gauge is a pipe segment with a dial");
            b.pause(110);
            b.modifyTileEntity(p(2, 1, 2), Sense.GaugeTE.class, t -> { t.rate = 64; t.bar = 6.4F; t.needle = t.prevNeedle = 0.4F; });
            b.addTooltip(110, 2.5F, 1.5F, 2.5F, "It reads what flows through it - 10 mB per tick makes one bar - or what a pump right next to it is pushing");
            b.pause(120);
            b.setBlock(p(2, 2, 2), Blocks.REDSTONE_WIRE.getDefaultState());
            b.addTooltip(110, 2.5F, 2.5F, 2.5F, "Scroll its value box with a wrench: above that pressure it gives a redstone signal. Comparators read the dial");
            b.pause(120);
        }, Sense.PRESSURE_GAUGE);

        WsPonder.scene(r, base, "createworkshop.tachometer", b -> {   // title: Switching on Speed with a Tachometer
            drive(b, 1);
            kin(b, p(2, 2, 2), ax(Sense.TACHOMETER, EnumFacing.Axis.X));
            kin(b, p(3, 2, 2), ax(BlockInit.SHAFT, EnumFacing.Axis.X));
            b.setBlock(p(2, 2, 3), lamp(false));
            b.addTooltip(100, 2.5F, 2.5F, 2.5F, "A Tachometer is an inline shaft with a speed dial");
            b.pause(110);
            for (BlockPos q : new BlockPos[]{p(0, 1, 1), p(1, 1, 1)}) b.setSpeed(q, 32);
            for (BlockPos q : new BlockPos[]{p(1, 2, 2), p(2, 2, 2), p(3, 2, 2)}) b.setSpeed(q, -64);
            b.modifyTileEntity(p(2, 2, 2), Sense.TachoTE.class, t -> { t.out = 15; t.needle = t.prevNeedle = 0.25F; });
            b.setBlock(p(2, 2, 3), lamp(true));
            b.addTooltip(110, 2.5F, 2.5F, 2.5F, "At or above the set speed it powers the blocks beside it. The large cog doubles 32 to 64 RPM: the lamp lights");
            b.pause(120);
            b.addTooltip(110, 2.5F, 2.5F, 2.5F, "Wrench a side for Below mode, or Analog: 0 to 15 for 0 to 256 RPM. Display Links show the speed");
            b.pause(120);
        }, Sense.TACHOMETER);

        WsPonder.scene(r, base, "createworkshop.temperature_probe", b -> {   // title: Measuring Heat with a Temperature Probe
            b.setBlock(p(2, 1, 2), burner(BlockBlazeBurner.Variant.HEATED));
            b.setBlock(p(3, 1, 2), face(Sense.TEMP_PROBE, EnumFacing.WEST));
            b.setTileEntity(p(3, 1, 2), Sense.ProbeTE::new, false);
            b.setBlock(p(4, 1, 2), Blocks.REDSTONE_WIRE.getDefaultState());
            b.addTooltip(100, 3.5F, 1.5F, 2.5F, "A Temperature Probe reads the block it points at");
            b.pause(110);
            b.modifyTileEntity(p(3, 1, 2), Sense.ProbeTE.class, t -> { t.temp = t.shown = t.prevShown = 850; t.out = 13; });
            b.addTooltip(120, 2.5F, 1.5F, 2.5F, "Blaze Burners, lava, kilns and forging anvils, even a running machine's bearings: a kindled burner is about 850 degrees");
            b.pause(130);
            b.addTooltip(110, 3.5F, 1.5F, 2.5F, "Its signal climbs from 0 to 15 up to the full-scale temperature, set on the value box");
            b.pause(120);
        }, Sense.TEMP_PROBE);

        WsPonder.scene(r, base, "createworkshop.position_sensor", b -> {   // title: Finding Things with a Position Sensor
            b.setBlock(p(0, 1, 2), face(Sense.POSITION_SENSOR, EnumFacing.EAST));
            b.setTileEntity(p(0, 1, 2), Sense.PosTE::new, false);
            b.modifyTileEntity(p(0, 1, 2), Sense.PosTE.class, t -> { t.range = 4; t.dist = -1; });
            b.addTooltip(100, 0.5F, 1.5F, 2.5F, "A Position Sensor shines a beam ahead and measures the distance to the first block or entity it hits");
            b.pause(110);
            b.setBlock(p(3, 1, 2), BlockInit.CASING.getDefaultState());
            b.modifyTileEntity(p(0, 1, 2), Sense.PosTE.class, t -> { t.dist = 2.5F; t.out = 6; });
            b.addTooltip(110, 3.5F, 1.5F, 2.5F, "The closer it is, the stronger the signal - moving contraptions too, so pistons and gantries can be stopped on a mark");
            b.pause(120);
            b.addTooltip(110, 0.5F, 1.5F, 2.5F, "Scroll the range, 1 to 16 blocks. Wrench it for Presence: just on or off");
            b.pause(120);
        }, Sense.POSITION_SENSOR);

        WsPonder.scene(r, base, "createworkshop.load_cell", b -> {   // title: Weighing with a Load Cell
            b.setBlock(p(2, 1, 2), face(Sense.LOAD_CELL, EnumFacing.UP));
            b.setTileEntity(p(2, 1, 2), Sense.LoadTE::new, false);
            b.setBlock(p(3, 1, 2), Blocks.REDSTONE_WIRE.getDefaultState());
            b.addTooltip(100, 2.5F, 1.5F, 2.5F, "A Load Cell weighs whatever rests on it: players, mobs, items, minecarts");
            b.pause(110);
            b.setBlock(p(2, 2, 2), BlockInit.ITEM_VAULT.getDefaultState());
            b.modifyTileEntity(p(2, 1, 2), Sense.LoadTE.class, t -> { t.kg = 520; t.press = t.prevPress = 0.52F; t.out = 8; });
            b.addTooltip(110, 2.5F, 2.5F, 2.5F, "An inventory right above it counts too, with everything inside it");
            b.pause(120);
            b.addTooltip(110, 3.5F, 1.5F, 2.5F, "The signal goes from 1 to 15 up to the capacity on its value box. Display Links show the kilograms");
            b.pause(120);
        }, Sense.LOAD_CELL);

        WsPonder.scene(r, base, "createworkshop.programmable_sequencer", b -> {   // title: Timing with a Programmable Sequencer
            kin(b, p(2, 1, 2), ax(BlockInit.SHAFT, EnumFacing.Axis.Y));
            kin(b, p(2, 2, 2), hor(Sense.SEQUENCER, EnumFacing.SOUTH));
            b.setBlock(p(2, 2, 3), lamp(false)); b.setBlock(p(1, 2, 2), lamp(false)); b.setBlock(p(3, 2, 2), lamp(false)); b.setBlock(p(2, 3, 2), lamp(false));
            b.addTooltip(110, 2.5F, 2.5F, 2.5F, "A Programmable Sequencer counts through up to 8 steps on a peg drum, turned by a shaft from below");
            b.pause(120);
            b.setSpeed(p(2, 1, 2), 16); b.setSpeed(p(2, 2, 2), 16);
            BlockPos[] lamps = {p(2, 2, 3), p(3, 2, 2), p(1, 2, 2), p(2, 3, 2)};
            for (int k = 0; k < 4; k++) {
                final int step = k;
                for (int i = 0; i < 4; i++) b.setBlock(lamps[i], lamp(i == k));
                for (int t = 0; t < 20; t++) { final float d = (step * 20 + t) * 2.25F; b.modifyTileEntity(p(2, 2, 2), Sense.SeqTE.class, s -> { s.step = step; s.prevDrum = s.drum; s.drum = d; }); b.pause(1); }
            }
            b.addTooltip(120, 2.5F, 2.5F, 2.5F, "Each step lights the faces you chose - front, left, right, top - for its time. At 16 RPM the times are as set; faster turns them quicker");
            b.pause(130);
            b.addTooltip(110, 2.5F, 2.5F, 2.5F, "Right-click it to program the steps. Wrench: loop, or one run for every redstone pulse into its back");
            b.pause(120);
        }, Sense.SEQUENCER);

        WsPonder.scene(r, base, "createworkshop.mechanical_logic_gate", b -> {   // title: Logic with Shafts
            kin(b, p(2, 1, 2), dir(Sense.LOGIC_GATE, EnumFacing.UP));
            kin(b, p(0, 1, 2), dir(BlockInit.CREATIVE_MOTOR, EnumFacing.EAST));
            kin(b, p(1, 1, 2), ax(BlockInit.SHAFT, EnumFacing.Axis.X));
            kin(b, p(4, 1, 2), dir(BlockInit.CREATIVE_MOTOR, EnumFacing.WEST));
            kin(b, p(3, 1, 2), ax(BlockInit.SHAFT, EnumFacing.Axis.X));
            kin(b, p(2, 2, 2), ax(BlockInit.SHAFT, EnumFacing.Axis.Y));
            kin(b, p(2, 3, 2), ax(BlockInit.COG_LARGE, EnumFacing.Axis.Y));
            kin(b, p(3, 3, 3), ax(BlockInit.COG_SMALL, EnumFacing.Axis.Y));
            b.addTooltip(110, 2.5F, 1.5F, 2.5F, "A Mechanical Logic Gate takes two shafts from its sides, A and B, and decides whether its output turns");
            b.pause(120);
            for (int x = 0; x < 2; x++) b.setSpeed(p(x, 1, 2), 32);
            b.modifyTileEntity(p(2, 1, 2), Sense.GateTE.class, t -> { t.a = 32; t.b = 0; t.mode = Sense.AND; });
            b.addTooltip(100, 2.5F, 2.5F, 2.5F, "AND: only when both turn. A alone is not enough");
            b.pause(110);
            for (int x = 3; x < 5; x++) b.setSpeed(p(x, 1, 2), 32);
            b.modifyTileEntity(p(2, 1, 2), Sense.GateTE.class, t -> { t.a = 32; t.b = 32; });
            b.setSpeed(p(2, 1, 2), 32); b.setSpeed(p(2, 2, 2), 32); b.setSpeed(p(2, 3, 2), 32); b.setSpeed(p(3, 3, 3), -64);
            b.addTooltip(110, 2.5F, 3.5F, 2.5F, "Both turning: the output runs and drives the cogs above, its load shared by A and B");
            b.pause(120);
            b.addTooltip(120, 2.5F, 1.5F, 2.5F, "Wrench it for OR, XOR, NOT (output turns while A stands still, B supplies the power) or FASTER (the quicker input passes)");
            b.pause(130);
        }, Sense.LOGIC_GATE);

        WsPonder.scene(r, base, "createworkshop.cnc_mill", b -> {   // title: Carving Blocks on a CNC Mill
            kin(b, p(2, 1, 2), hor(Cnc.CNC_MILL, EnumFacing.SOUTH));
            kin(b, p(2, 1, 1), ax(BlockInit.SHAFT, EnumFacing.Axis.Z));
            kin(b, p(2, 1, 0), ax(BlockInit.COG_LARGE, EnumFacing.Axis.Z));
            kin(b, p(3, 2, 0), ax(BlockInit.COG_SMALL, EnumFacing.Axis.Z));
            b.addTooltip(100, 2.5F, 1.5F, 2.5F, "A CNC Mill carves a block on its bed with a spindle on a gantry");
            b.pause(110);
            b.modifyTileEntity(p(2, 1, 2), Cnc.MillTE.class, t -> t.inv.setStackInSlot(0, new ItemStack(Blocks.STONEBRICK)));
            b.addTooltip(120, 2.5F, 1.5F, 2.5F, "Put a block in, right-click with an empty hand and program the cuts: an 8 by 8 grid, each cell 0 to 3 quarters deep, or a preset");
            b.pause(130);
            for (int x : new int[]{2}) for (int z = 0; z < 3; z++) b.setSpeed(p(x, 1, z), 32);
            b.setSpeed(p(3, 2, 0), -64);
            for (int k = 0; k < 60; k++) { final float pr = k * 8; b.modifyTileEntity(p(2, 1, 2), Cnc.MillTE.class, t -> { t.work = 640; t.prevProgress = t.progress; t.progress = pr; }); b.pause(1); }
            b.modifyTileEntity(p(2, 1, 2), Cnc.MillTE.class, t -> { t.work = 0; t.progress = 0; t.inv.setStackInSlot(0, ItemStack.EMPTY); });
            b.setBlock(p(3, 1, 3), Cnc.MILLED_BLOCK.getDefaultState());
            b.setTileEntity(p(3, 1, 3), Cnc.MilledTE::new, false);
            b.modifyTileEntity(p(3, 1, 3), Cnc.MilledTE.class, t -> { t.state = Block.getStateId(Blocks.STONEBRICK.getDefaultState()); t.depth = Cnc.preset(1); });
            b.addTooltip(120, 3.5F, 1.5F, 3.5F, "With rotation it mills cell by cell - deeper cuts take longer - and hands out a Milled Block of the same material");
            b.pause(130);
        }, Cnc.CNC_MILL, Cnc.MILLED_BLOCK);
    }
}
