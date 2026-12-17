package com.pride.workshop;

import net.minecraft.block.state.IBlockState;
import net.minecraft.init.Blocks;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import nl.melonstudios.create.init.BlockInit;
import nl.melonstudios.create.ponder.CreatePonderPlanBuilder;
import nl.melonstudios.ponder.PonderRegistrar;
import nl.melonstudios.ponder.scene.IPonderSceneProvider;

import static com.pride.workshop.WsPonder.*;

/** Ponder scenes of Drive (texts copied into the lang file by tools/gen_assets.py) */
final class DrivePonder {
    private DrivePonder() { }

    static final EnumFacing.Axis X = EnumFacing.Axis.X, Y = EnumFacing.Axis.Y, Z = EnumFacing.Axis.Z;

    /** creative motor at x 0 driving east along row z 2, y 1: shafts up to (but not at) x = upTo */
    static void line(CreatePonderPlanBuilder b, int upTo, float rpm) {
        kin(b, p(0, 1, 2), dir(BlockInit.CREATIVE_MOTOR, EnumFacing.EAST));
        for (int x = 1; x < upTo; x++) kin(b, p(x, 1, 2), ax(BlockInit.SHAFT, X));
        for (int x = 0; x < upTo; x++) b.setSpeed(p(x, 1, 2), rpm);
    }

    static void shafts(CreatePonderPlanBuilder b, int from, int to, float rpm) {
        for (int x = from; x <= to; x++) { kin(b, p(x, 1, 2), ax(BlockInit.SHAFT, X)); b.setSpeed(p(x, 1, 2), rpm); }
    }

    static void register(PonderRegistrar r, IPonderSceneProvider base) {
        WsPonder.scene(r, base, "createworkshop.variable_speed_gearbox", b -> {   // title: Exact Speeds with a Variable-Speed Gearbox
            line(b, 2, 32);
            kin(b, p(2, 1, 2), dir(Drive.VSG, EnumFacing.EAST));
            shafts(b, 3, 3, 0);
            kin(b, p(4, 1, 2), ax(BlockInit.COG_LARGE, X));
            kin(b, p(4, 2, 3), ax(BlockInit.COG_SMALL, X));
            b.addTooltip(100, 2.5F, 1.5F, 2.5F, "The Variable-Speed Gearbox reads the shaft behind it and drives the shaft in front at an exact speed");
            b.pause(110);
            b.modifyTileEntity(p(2, 1, 2), Drive.VsgTE.class, t -> { t.in = 32; t.out = 96; t.target = 96; });
            b.setSpeed(p(2, 1, 2), 96); b.setSpeed(p(3, 1, 2), 96); b.setSpeed(p(4, 1, 2), 96); b.setSpeed(p(4, 2, 3), -192);
            b.addTooltip(110, 2.5F, 2.5F, 2.5F, "Scroll its value box with a wrench to set the output: 1 to 256 RPM, whatever the input does");
            b.pause(120);
            b.setBlock(p(2, 1, 1), Blocks.LEVER.getDefaultState());
            b.addTooltip(110, 2.5F, 1.5F, 1.5F, "Wrench it for Redstone throttle: the signal strength sets the share of that speed, a lever gives all of it");
            b.pause(120);
            b.addTooltip(100, 4.5F, 1.5F, 2.5F, "The load in front is carried by the input shaft, as with a Differential");
            b.pause(110);
        }, Drive.VSG);

        WsPonder.scene(r, base, "createworkshop.industrial_flywheel", b -> {   // title: Storing Energy in an Industrial Flywheel
            line(b, 2, 64);
            kin(b, p(2, 1, 2), dir(Drive.FLYWHEEL, EnumFacing.EAST));
            shafts(b, 3, 3, 64);
            kin(b, p(4, 1, 2), ax(BlockInit.SHAFT, X));
            b.modifyTileEntity(p(2, 1, 2), Drive.FlyTE.class, t -> { t.in = 64; t.out = 64; t.energy = 100000; });
            b.setSpeed(p(2, 1, 2), 64); b.setSpeed(p(4, 1, 2), 64);
            b.addTooltip(110, 2.5F, 1.5F, 2.5F, "While the shaft behind it turns, the Industrial Flywheel spins up and stores energy");
            b.pause(120);
            b.addTooltip(110, 2.5F, 2.5F, 2.5F, "It rides out peaks: the shaft in front can take up to 512 SU more than the input has spare, while energy lasts");
            b.pause(120);
            for (int x = 0; x < 2; x++) b.setSpeed(p(x, 1, 2), 0);
            b.modifyTileEntity(p(2, 1, 2), Drive.FlyTE.class, t -> t.in = 0);
            b.addTooltip(110, 1.5F, 1.5F, 2.5F, "Stop the input and the front keeps turning, coasting until the stored energy runs out");
            b.pause(120);
        }, Drive.FLYWHEEL);

        WsPonder.scene(r, base, "createworkshop.mechanical_accumulator", b -> {   // title: Winding a Mechanical Accumulator
            line(b, 2, 32);
            kin(b, p(2, 1, 2), dir(Drive.ACCUMULATOR, EnumFacing.EAST));
            shafts(b, 3, 4, 0);
            b.modifyTileEntity(p(2, 1, 2), Drive.AccTE.class, t -> { t.in = 32; t.energy = 30000; });
            b.addTooltip(110, 2.5F, 1.5F, 2.5F, "A Mechanical Accumulator winds its spring from the shaft behind it - that load is felt by the input");
            b.pause(120);
            b.setBlock(p(2, 2, 2), Blocks.STONE_BUTTON.getDefaultState().withProperty(net.minecraft.block.BlockButton.FACING, EnumFacing.UP));
            b.modifyTileEntity(p(2, 1, 2), Drive.AccTE.class, t -> { t.releasing = true; t.out = 64; });
            b.setSpeed(p(3, 1, 2), 64); b.setSpeed(p(4, 1, 2), 64);
            b.addTooltip(110, 2.5F, 2.5F, 2.5F, "A redstone pulse lets it go: the front turns at the speed in its value box until the spring is unwound");
            b.pause(120);
            b.addTooltip(100, 2.5F, 1.5F, 2.5F, "Wrench it for Auto: it lets go by itself as soon as the input stops - a mechanical backup supply");
            b.pause(110);
        }, Drive.ACCUMULATOR);

        WsPonder.scene(r, base, "createworkshop.mechanical_oscillator", b -> {   // title: Back and Forth with a Mechanical Oscillator
            line(b, 2, 32);
            kin(b, p(2, 1, 2), dir(Drive.OSCILLATOR, EnumFacing.EAST));
            shafts(b, 3, 3, 32);
            kin(b, p(4, 1, 2), ax(BlockInit.COG_LARGE, X));
            kin(b, p(4, 2, 1), ax(BlockInit.COG_SMALL, X));
            b.modifyTileEntity(p(2, 1, 2), Drive.OscTE.class, t -> { t.in = 32; t.out = 32; });
            b.setSpeed(p(2, 1, 2), 32); b.setSpeed(p(4, 1, 2), 32); b.setSpeed(p(4, 2, 1), -64);
            b.addTooltip(110, 2.5F, 1.5F, 2.5F, "The Mechanical Oscillator turns the shaft in front one way, then the other");
            b.pause(80);
            b.modifyTileEntity(p(2, 1, 2), Drive.OscTE.class, t -> t.out = -32);
            b.setSpeed(p(2, 1, 2), -32); b.setSpeed(p(3, 1, 2), -32); b.setSpeed(p(4, 1, 2), -32); b.setSpeed(p(4, 2, 1), 64);
            b.addTooltip(110, 2.5F, 2.5F, 2.5F, "Its value box sets how long between flips. Each flip gives a short redstone pulse from its sides");
            b.pause(120);
            b.addTooltip(100, 4.5F, 1.5F, 2.5F, "Pistons, saws and gantries now go back and forth without any redstone timing");
            b.pause(110);
        }, Drive.OSCILLATOR);

        WsPonder.scene(r, base, "createworkshop.centrifugal_clutch", b -> {   // title: Engaging by Speed with a Centrifugal Clutch
            line(b, 2, 16);
            kin(b, p(2, 1, 2), ax(Drive.CLUTCH, X));
            shafts(b, 3, 4, 0);
            b.setSpeed(p(2, 1, 2), 16);
            b.addTooltip(110, 2.5F, 1.5F, 2.5F, "A Centrifugal Clutch stays open while its shaft turns slowly - the far side stands still");
            b.pause(120);
            for (int x = 0; x < 5; x++) b.setSpeed(p(x, 1, 2), 64);
            b.modifyTileEntity(p(2, 1, 2), Drive.ClutchTE.class, t -> t.shoes = t.prevShoes = 1);
            b.addTooltip(110, 2.5F, 2.5F, 2.5F, "Past the speed in its value box the shoes fly out and grip: an engine can start without its load");
            b.pause(120);
            b.addTooltip(100, 2.5F, 1.5F, 2.5F, "Wrench it to engage by redstone instead - only while it is powered");
            b.pause(110);
        }, Drive.CLUTCH);

        WsPonder.scene(r, base, "createworkshop.overrunning_clutch", b -> {   // title: One Way Only: the Overrunning Clutch
            line(b, 2, 32);
            kin(b, p(2, 1, 2), ax(Drive.OVERRUN, X));
            shafts(b, 3, 4, 32);
            b.setSpeed(p(2, 1, 2), 32);
            b.addTooltip(110, 2.5F, 1.5F, 2.5F, "The Overrunning Clutch passes rotation one way: its value box says which");
            b.pause(120);
            for (int x = 0; x < 3; x++) b.setSpeed(p(x, 1, 2), -32);
            for (int x = 3; x < 5; x++) b.setSpeed(p(x, 1, 2), 0);
            b.modifyTileEntity(p(2, 1, 2), Drive.OverrunTE.class, t -> t.applied = 0);
            b.addTooltip(110, 2.5F, 2.5F, 2.5F, "Turned the other way it freewheels with a ratchet click - the far side is left alone");
            b.pause(120);
        }, Drive.OVERRUN);

        WsPonder.scene(r, base, "createworkshop.torque_limiter", b -> {   // title: Protecting a Drive with a Torque Limiter
            line(b, 2, 64);
            kin(b, p(2, 1, 2), ax(Drive.LIMITER, X));
            shafts(b, 3, 3, 64);
            kin(b, p(4, 1, 2), ax(BlockInit.COG_LARGE, X));
            kin(b, p(4, 2, 1), ax(BlockInit.COG_SMALL, X));
            b.setSpeed(p(2, 1, 2), 64); b.setSpeed(p(4, 1, 2), 64); b.setSpeed(p(4, 2, 1), -128);
            b.addTooltip(110, 2.5F, 1.5F, 2.5F, "A Torque Limiter measures the load on its far side. Set the limit in SU with its value box");
            b.pause(120);
            for (int x = 3; x < 5; x++) b.setSpeed(p(x, 1, 2), 0);
            b.setSpeed(p(4, 2, 1), 0);
            b.modifyTileEntity(p(2, 1, 2), Drive.LimiterTE.class, t -> { t.applied = 0; t.trips = 1; t.lastLoad = 2048; });
            b.setBlock(p(2, 2, 2), Blocks.REDSTONE_WIRE.getDefaultState());
            b.addTooltip(120, 2.5F, 2.5F, 2.5F, "Past the limit it slips with sparks instead of overstressing everything, gives a redstone signal, and tries again after 5 seconds");
            b.pause(130);
        }, Drive.LIMITER);

        WsPonder.scene(r, base, "createworkshop.brake_assembly", b -> {   // title: Slowing and Holding with a Brake Assembly
            line(b, 2, 64);
            kin(b, p(2, 1, 2), ax(Drive.BRAKE, X));
            shafts(b, 3, 4, 64);
            b.setSpeed(p(2, 1, 2), 64);
            b.setBlock(p(2, 1, 1), BlockInit.ANALOG_LEVER.getDefaultState());
            b.addTooltip(110, 2.5F, 1.5F, 1.5F, "Redstone puts the Brake Assembly on: signal 1 to 14 drags, taking that share of its rating in SU");
            b.pause(120);
            b.modifyTileEntity(p(2, 1, 2), Drive.BrakeTE.class, t -> { t.signal = 8; t.absorbed = 1092; t.temp = 320; });
            b.addTooltip(110, 2.5F, 2.5F, 2.5F, "As a load bank it shows what an engine can really pull. The disc heats up - mind the smoke");
            b.pause(120);
            for (int x = 3; x < 5; x++) b.setSpeed(p(x, 1, 2), 0);
            b.modifyTileEntity(p(2, 1, 2), Drive.BrakeTE.class, t -> { t.signal = 15; t.applied = 0; });
            b.addTooltip(100, 3.5F, 1.5F, 2.5F, "At full signal it clamps: the far side is held still");
            b.pause(110);
        }, Drive.BRAKE);

        WsPonder.scene(r, base, "createworkshop.power_splitter", b -> {   // title: Sharing Power with a 4-Way Power Splitter
            kin(b, p(2, 1, 0), dir(BlockInit.CREATIVE_MOTOR, EnumFacing.SOUTH));
            kin(b, p(2, 1, 1), ax(BlockInit.SHAFT, Z));
            kin(b, p(2, 1, 2), ax(Drive.SPLITTER, Y));
            kin(b, p(1, 1, 2), ax(BlockInit.SHAFT, X)); kin(b, p(0, 1, 2), ax(BlockInit.SHAFT, X));
            kin(b, p(3, 1, 2), ax(BlockInit.SHAFT, X)); kin(b, p(4, 1, 2), ax(BlockInit.SHAFT, X));
            kin(b, p(2, 1, 3), ax(BlockInit.SHAFT, Z)); kin(b, p(2, 1, 4), ax(BlockInit.SHAFT, Z));
            for (BlockPos q : new BlockPos[]{p(2, 1, 0), p(2, 1, 1), p(2, 1, 2), p(0, 1, 2), p(1, 1, 2), p(3, 1, 2), p(4, 1, 2), p(2, 1, 3), p(2, 1, 4)}) b.setSpeed(q, 32);
            b.addTooltip(110, 2.5F, 1.5F, 2.5F, "The 4-Way Power Splitter is a gearbox with a lever on every shaft");
            b.pause(120);
            b.setSpeed(p(3, 1, 2), 0); b.setSpeed(p(4, 1, 2), 0);
            b.modifyTileEntity(p(2, 1, 2), Drive.SplitterTE.class, t -> t.on[EnumFacing.EAST.getIndex()] = false);
            b.addTooltip(110, 3.5F, 1.5F, 2.5F, "Scroll a side's value box with a wrench to cut that output off - the rest keeps running");
            b.pause(120);
        }, Drive.SPLITTER);

        WsPonder.scene(r, base, "createworkshop.eccentric_camshaft", b -> {   // title: Timing Pulses with an Eccentric Camshaft
            line(b, 2, 32);
            kin(b, p(2, 1, 2), ax(Drive.CAMSHAFT, X));
            shafts(b, 3, 4, 32);
            b.setSpeed(p(2, 1, 2), 32);
            b.setBlock(p(2, 1, 1), Blocks.REDSTONE_WIRE.getDefaultState());
            b.setBlock(p(2, 1, 0), Blocks.REDSTONE_LAMP.getDefaultState());
            b.addTooltip(110, 2.5F, 1.5F, 2.5F, "Every cam lobe that passes lifts a follower and gives a redstone pulse from the camshaft's sides");
            b.pause(120);
            b.addTooltip(110, 2.5F, 2.5F, 2.5F, "Its value box sets 1 to 4 lobes. The faster the shaft, the faster the pulses - in step with the machines");
            b.pause(120);
        }, Drive.CAMSHAFT);

        WsPonder.scene(r, base, "createworkshop.chain_tensioner", b -> {   // title: Keeping a Chain Tight
            line(b, 2, 32);
            IBlockState cd = BlockInit.ENCASED_CHAIN_DRIVE.getDefaultState().withProperty(nl.melonstudios.create.block.BlockChainDrive.AXIS, X);
            for (int z = 2; z < 5; z++) { kin(b, p(2, 1, z), cd); b.setSpeed(p(2, 1, z), 32); }
            kin(b, p(3, 1, 4), ax(BlockInit.SHAFT, X)); b.setSpeed(p(3, 1, 4), 32);
            b.setBlock(p(2, 2, 3), Drive.TENSIONER.getDefaultState().withProperty(Drive.TensionerBlock.FACING, EnumFacing.DOWN));
            b.setTileEntity(p(2, 2, 3), Drive.TensionerTE::new, false);
            b.addTooltip(110, 2.5F, 2.5F, 3.5F, "A Chain Tensioner presses a sprung idler onto an Encased Chain Drive");
            b.pause(120);
            b.addTooltip(110, 2.5F, 1.5F, 3.5F, "One is enough for the whole run. With machine wear on, a slack chain stretches and slips - a tight one does not");
            b.pause(120);
        }, Drive.TENSIONER);
    }
}
