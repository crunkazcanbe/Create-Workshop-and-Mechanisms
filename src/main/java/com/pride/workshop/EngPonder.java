package com.pride.workshop;

import net.minecraft.init.Blocks;
import net.minecraft.item.Item;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import nl.melonstudios.create.init.BlockInit;
import nl.melonstudios.create.ponder.CreatePonderPlanBuilder;
import nl.melonstudios.ponder.PonderContainer;
import nl.melonstudios.ponder.PonderRegistrar;
import nl.melonstudios.ponder.scene.IPonderSceneProvider;

import java.util.function.Consumer;

import static com.pride.workshop.WsPonder.*;

/** Ponder: the mechanical engineering system (status lamp, auto-lubricator, grease gun, spare bearings, grease) */
final class EngPonder {
    private EngPonder() { }

    /** WsPonder.scene for items (the tools have no block) */
    static void scene(PonderRegistrar r, IPonderSceneProvider base, String name, Consumer<CreatePonderPlanBuilder> plan, Item... subjects) {
        for (Item s : subjects)
            r.register(s, new PonderContainer(CreatePonderPlanBuilder.builder(name, b -> {
                b.setInitialScene("main");
                b.setInitialSubject(name);
                b.setInitialOffset(-2, -1, -3);
                for (int x = 0; x < 5; x++) for (int y = 1; y < 10; y++) for (int z = 0; z < 5; z++) b.setBlock(new BlockPos(x, y, z), Blocks.AIR.getDefaultState());
                plan.accept(b);
            })).addSceneProvider("main", base));
    }

    static void register(PonderRegistrar r, IPonderSceneProvider base) {
        scene(r, base, "createworkshop.engineering", b -> {   // title: Keeping Machines in Good Condition
            kin(b, p(0, 1, 2), dir(BlockInit.CREATIVE_MOTOR, EnumFacing.EAST));
            kin(b, p(1, 1, 2), ax(BlockInit.SHAFT, EnumFacing.Axis.X));
            kin(b, p(2, 1, 2), hor(Workshop.SIEVE, EnumFacing.EAST));
            kin(b, p(3, 1, 2), ax(BlockInit.SHAFT, EnumFacing.Axis.X));
            kin(b, p(4, 1, 2), hor(Eng.LUBRICATOR, EnumFacing.EAST));
            for (int x = 0; x < 5; x++) b.setSpeed(p(x, 1, 2), 64);
            b.addTooltip(110, 2.5F, 1.5F, 2.5F, "Workshop and Heavy Machinery machines have a mechanical condition: a speed rating, a temperature, bearing wear and lubrication. Engineer's Goggles show it");
            b.pause(120);
            b.addTooltip(110, 2.5F, 1.5F, 2.5F, "Running past the rated speed, under heavy load or dry heats a machine up and wears its bearings. Worn bearings drag on the network and work slower");
            b.pause(120);
            b.addTooltip(110, 2.5F, 1.5F, 2.5F, "Past the limit it seizes: smoke and sparks, and its dead load overstresses the whole line until it is repaired with Spare Bearings");
            b.pause(120);
            b.setBlock(p(2, 2, 2), Eng.STATUS_LAMP.getDefaultState().withProperty(Eng.LampBlock.FACING, EnumFacing.UP));
            b.addTooltip(110, 2.5F, 2.3F, 2.5F, "A Machine Status Lamp on it shows green, amber or flashing red, and gives a redstone signal on a warning - wire it to a clutch to cut the drive in time");
            b.pause(120);
            b.addTooltip(110, 4.5F, 1.5F, 2.5F, "A Grease Gun greases one machine at a time. An Auto-Lubricator filled with Grease and turning greases every machine within 4 blocks");
            b.pause(120);
        }, Item.getItemFromBlock(Eng.STATUS_LAMP), Item.getItemFromBlock(Eng.LUBRICATOR), Eng.GREASE_GUN, Eng.SPARE_BEARINGS, Eng.GREASE);
    }
}
