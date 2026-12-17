package com.pride.workshop;

import net.minecraft.block.Block;
import net.minecraft.block.BlockColored;
import net.minecraft.block.state.IBlockState;
import net.minecraft.client.Minecraft;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.item.EnumDyeColor;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import nl.melonstudios.create.block.BlockBlazeBurner;
import nl.melonstudios.create.block.BlockKineticDirectionalBase;
import nl.melonstudios.create.block.BlockKineticHorizontalBase;
import nl.melonstudios.create.block.BlockKineticRotatedPillarBase;
import nl.melonstudios.create.init.BlockInit;
import nl.melonstudios.create.ponder.CreatePonderPlanBuilder;
import nl.melonstudios.ponder.PonderContainer;
import nl.melonstudios.ponder.PonderRegistrar;
import nl.melonstudios.ponder.event.RegisterPondersEvent;
import nl.melonstudios.ponder.scene.IPonderSceneProvider;

import java.io.IOException;
import java.util.function.Consumer;

/** Ponder scenes (our own texts; tools/gen_assets.py copies them into the lang file) + /wsponder <block> */
public class WsPonder {
    @SubscribeEvent
    public void ponders(RegisterPondersEvent e) {
        try { register(e.getRegistrar()); } catch (IOException x) { throw new RuntimeException("Workshop ponders", x); }
    }

    static final class Command extends net.minecraft.command.CommandBase {
        @Override public String getName() { return "wsponder"; }
        @Override public String getUsage(net.minecraft.command.ICommandSender s) { return "/wsponder <block id, e.g. differential>"; }
        @Override public int getRequiredPermissionLevel() { return 0; }
        @Override
        public void execute(net.minecraft.server.MinecraftServer srv, net.minecraft.command.ICommandSender s, String[] a) {
            Item i = a.length == 0 ? null : Item.getByNameOrId(Workshop.MODID + ":" + a[0]);
            if (i == null) { s.sendMessage(new net.minecraft.util.text.TextComponentString(this.getUsage(s))); return; }
            Minecraft.getMinecraft().addScheduledTask(() -> nl.melonstudios.ponder.scene.GuiPonder.open(new ItemStack(i)));
        }
    }

    /** /wsinfo x y z - the goggle lines of a block, as the client sees them (testing); /wshud - hide / show the HUD for pictures */
    static final class Info extends net.minecraft.command.CommandBase {
        @Override public String getName() { return "wsinfo"; }
        @Override public String getUsage(net.minecraft.command.ICommandSender s) { return "/wsinfo <x> <y> <z>"; }
        @Override public int getRequiredPermissionLevel() { return 0; }
        @Override
        public void execute(net.minecraft.server.MinecraftServer srv, net.minecraft.command.ICommandSender s, String[] a) throws net.minecraft.command.CommandException {
            Minecraft mc = Minecraft.getMinecraft();
            if (a.length == 0) { mc.gameSettings.hideGUI = !mc.gameSettings.hideGUI; return; }
            BlockPos pos = parseBlockPos(s, a, 0, false);
            IBlockState st = mc.world.getBlockState(pos);
            StringBuilder sb = new StringBuilder(st.getBlock().getRegistryName() + ":");
            for (String l : nl.melonstudios.create.util.interfaces.IGoggleInfo.collect(mc.world, pos, st)) sb.append(" | ").append(net.minecraft.util.text.TextFormatting.getTextWithoutFormattingCodes(l));
            net.minecraft.tileentity.TileEntity te = mc.world.getTileEntity(pos);
            if (te instanceof nl.melonstudios.create.tileentity.TileEntityKinetic) sb.append(" | speed ").append(((nl.melonstudios.create.tileentity.TileEntityKinetic) te).getSpeed()).append(" stress ").append(((nl.melonstudios.create.tileentity.TileEntityKinetic) te).stress).append("/").append(((nl.melonstudios.create.tileentity.TileEntityKinetic) te).capacity);
            if (te != null && te.hasCapability(net.minecraftforge.items.CapabilityItemHandler.ITEM_HANDLER_CAPABILITY, null)) {
                net.minecraftforge.items.IItemHandler h = te.getCapability(net.minecraftforge.items.CapabilityItemHandler.ITEM_HANDLER_CAPABILITY, null);
                for (int i = 0; i < h.getSlots(); i++) if (!h.getStackInSlot(i).isEmpty()) sb.append(" | slot ").append(i).append(": ").append(h.getStackInSlot(i).getCount()).append("x ").append(h.getStackInSlot(i).getDisplayName());
            }
            if (te instanceof Meters.DynoTE) { Meters.History h = ((Meters.DynoTE) te).hist; sb.append(" | hist mode ").append(h.mode).append(" board ").append(h.board).append(" n ").append(h.count); }
            if (te instanceof Meters.FlowTE) { Meters.History h = ((Meters.FlowTE) te).hist; sb.append(" | rate ").append(((Meters.FlowTE) te).rate).append(" ").append(((Meters.FlowTE) te).fluidName).append(" mode ").append(h.mode).append(" board ").append(h.board).append(" n ").append(h.count); }
            s.sendMessage(new net.minecraft.util.text.TextComponentString(sb.toString()));
        }
    }

    static void scene(PonderRegistrar r, IPonderSceneProvider base, String name, Consumer<CreatePonderPlanBuilder> plan, Block... subjects) {
        for (Block s : subjects)
            r.register(Item.getItemFromBlock(s), new PonderContainer(CreatePonderPlanBuilder.builder(name, b -> {
                b.setInitialScene("main");
                b.setInitialSubject(name);
                b.setInitialOffset(-2, -1, -3);
                for (int x = 0; x < 5; x++) for (int y = 1; y < 10; y++) for (int z = 0; z < 5; z++) b.setBlock(new BlockPos(x, y, z), Blocks.AIR.getDefaultState());
                plan.accept(b);
            })).addSceneProvider("main", base));
    }

    static IBlockState ax(Block b, EnumFacing.Axis a) { return b.getDefaultState().withProperty(BlockKineticRotatedPillarBase.AXIS, a); }
    static IBlockState dir(Block b, EnumFacing f) { return b.getDefaultState().withProperty(BlockKineticDirectionalBase.FACING, f); }
    static IBlockState hor(Block b, EnumFacing f) { return b.getDefaultState().withProperty(BlockKineticHorizontalBase.FACING, f); }
    static BlockPos p(int x, int y, int z) { return new BlockPos(x, y, z); }

    static void kin(CreatePonderPlanBuilder b, BlockPos pos, IBlockState st) {
        b.setBlock(pos, st);
        b.setTileEntity(pos, () -> st.getBlock().createTileEntity(null, st), false);
    }

    static IBlockState burner(BlockBlazeBurner.Variant v) { return BlockInit.BLAZE_BURNER.getDefaultState().withProperty(BlockBlazeBurner.VARIANT, v); }

    static void register(PonderRegistrar r) throws IOException {
        IPonderSceneProvider base = IPonderSceneProvider.of(r.getClassNBT("assets/create/ponders/test.nbt"));

        scene(r, base, "createworkshop.differential", b -> {   // title: Adding and Subtracting Rotation
            kin(b, p(2, 1, 2), dir(Workshop.DIFFERENTIAL, EnumFacing.UP));
            for (int x : new int[]{0, 1, 3, 4}) kin(b, p(x, 1, 2), ax(BlockInit.SHAFT, EnumFacing.Axis.X));
            kin(b, p(2, 2, 2), ax(BlockInit.SHAFT, EnumFacing.Axis.Y));
            kin(b, p(2, 3, 2), ax(BlockInit.COG_LARGE, EnumFacing.Axis.Y));
            b.addTooltip(100, 2.5F, 1.5F, 2.5F, "A Differential takes two shafts on one axis, A and B, and turns the shaft in front of it");
            b.pause(110);
            for (int x = 0; x < 2; x++) b.setSpeed(p(x, 1, 2), 32);
            for (int x = 3; x < 5; x++) b.setSpeed(p(x, 1, 2), 16);
            b.modifyTileEntity(p(2, 1, 2), Gears.DiffTE.class, t -> { t.a = 32; t.b = 16; });
            b.setSpeed(p(2, 1, 2), 48); b.setSpeed(p(2, 2, 2), 48); b.setSpeed(p(2, 3, 2), 48);
            b.addTooltip(110, 2.5F, 3.5F, 2.5F, "In Sum mode the output turns at A + B: 32 and 16 RPM make 48. Change either input and the output follows");
            b.pause(120);
            b.modifyTileEntity(p(2, 1, 2), Gears.DiffTE.class, t -> t.mode = Gears.DIFF);
            b.setSpeed(p(2, 1, 2), 16); b.setSpeed(p(2, 2, 2), 16); b.setSpeed(p(2, 3, 2), 16);
            b.addTooltip(110, 2.5F, 1.5F, 2.5F, "Wrench it for Difference mode: A - B. Equal inputs hold the output still - fine speed control from two motors");
            b.pause(120);
            b.addTooltip(110, 0.5F, 1.5F, 2.5F, "The inputs stay separate networks. Whatever the output drives loads A and B, each by its share of the speed");
            b.pause(120);
        }, Workshop.DIFFERENTIAL);

        scene(r, base, "createworkshop.planetary_gearset", b -> {   // title: Gearing Down with a Planetary Gearset
            for (int x = 0; x < 5; x++) kin(b, p(x, 1, 2), ax(x == 2 ? Workshop.PLANETARY : BlockInit.SHAFT, EnumFacing.Axis.X));
            b.addTooltip(100, 2.5F, 1.5F, 2.5F, "A Planetary Gearset holds a sun gear, planets and a ring in one casing");
            b.pause(110);
            for (int x = 0; x < 3; x++) b.setSpeed(p(x, 1, 2), 64);
            for (int x = 3; x < 5; x++) b.setSpeed(p(x, 1, 2), 16);
            b.addTooltip(110, 3.5F, 1.5F, 2.5F, "With the ring held it gears down 4:1. Wrench its side to hold the sun (4:3) or the carrier (2:1, reversed)");
            b.pause(120);
            b.setBlock(p(2, 2, 2), Blocks.REDSTONE_BLOCK.getDefaultState());
            for (int x = 3; x < 5; x++) b.setSpeed(p(x, 1, 2), 64);
            b.addTooltip(100, 2.5F, 2.5F, 2.5F, "Redstone locks the whole set: it turns straight through, 1:1 - a two-speed gearbox");
            b.pause(110);
        }, Workshop.PLANETARY);

        scene(r, base, "createworkshop.mechanical_bellows", b -> {   // title: Stoking with Mechanical Bellows
            b.setBlock(p(3, 1, 2), burner(BlockBlazeBurner.Variant.HEATED));
            b.setBlock(p(3, 2, 2), BlockInit.BASIN.getDefaultState());
            kin(b, p(2, 1, 2), hor(Workshop.BELLOWS, EnumFacing.EAST));
            kin(b, p(1, 1, 2), ax(BlockInit.SHAFT, EnumFacing.Axis.X));
            kin(b, p(0, 1, 2), dir(BlockInit.CREATIVE_MOTOR, EnumFacing.EAST));
            b.addTooltip(100, 2.5F, 1.5F, 2.5F, "Mechanical Bellows blow air out of their nozzle. The crank in the back needs 16 RPM");
            b.pause(110);
            for (int x = 0; x < 3; x++) b.setSpeed(p(x, 1, 2), 48);
            b.setBlock(p(3, 1, 2), burner(BlockBlazeBurner.Variant.SUPERHEATED));
            b.addTooltip(110, 3.5F, 1.5F, 2.5F, "Blowing into a kindled Blaze Burner stokes it to seething, burning its fuel four times as fast");
            b.pause(120);
            b.addTooltip(110, 3.5F, 2.5F, 2.5F, "A furnace smelts twice as fast. The Kiln and the Forging Anvil get hotter too. The nozzle reaches the block in front, or the one below it");
            b.pause(120);
        }, Workshop.BELLOWS);

        scene(r, base, "createworkshop.drop_forge", b -> {   // title: Forging with a Drop Hammer
            b.setBlock(p(2, 1, 2), burner(BlockBlazeBurner.Variant.HEATED));
            b.setBlock(p(2, 2, 2), Workshop.FORGING_ANVIL.getDefaultState());
            b.setTileEntity(p(2, 2, 2), Forge.AnvilTE::new, false);
            kin(b, p(2, 4, 2), hor(Workshop.DROP_HAMMER, EnumFacing.EAST));
            for (int x = 0; x < 2; x++) kin(b, p(x, 4, 2), ax(BlockInit.SHAFT, EnumFacing.Axis.X));
            for (int y = 1; y < 4; y++) b.setBlock(p(0, y, 2), BlockInit.CASING.getDefaultState());
            b.addTooltip(110, 2.5F, 2.5F, 2.5F, "The Forging Anvil sits on a heat source: a kindled or seething Blaze Burner, or lava. Give it metal and it heats up");
            b.pause(120);
            b.modifyTileEntity(p(2, 2, 2), Forge.AnvilTE.class, t -> { t.inv.setStackInSlot(0, new ItemStack(Items.IRON_INGOT, 3)); t.die = 2; t.heat = t.prevHeat = 900; });
            b.addTooltip(110, 2.5F, 4.5F, 2.5F, "A Drop Hammer two blocks above lifts its ram on the shaft and drops it on the glowing piece");
            for (int x = 0; x < 3; x++) b.setSpeed(p(x, 4, 2), 64);
            for (int k = 0; k < 120; k++) {
                final float rr = (k % 40) / 40F;
                b.modifyTileEntity(p(2, 4, 2), Forge.HammerTE.class, t -> { t.prevRam = t.ram; t.ram = rr; });
                b.pause(1);
            }
            b.modifyTileEntity(p(2, 2, 2), Forge.AnvilTE.class, t -> { t.inv.setStackInSlot(0, ItemStack.EMPTY); t.inv.setStackInSlot(1, new ItemStack(Workshop.HEADS[0][0])); });
            b.addTooltip(120, 2.5F, 2.5F, 2.5F, "Scroll the anvil's die with a wrench: rods, plates, pickaxe / axe / shovel / hoe heads, sword blades - or Engine Engineer pistons and rods");
            b.pause(130);
            b.addTooltip(100, 2.5F, 2.5F, 2.5F, "A forged head and a stick make the tool, already Unbreaking. Funnels put metal in and take the pieces out");
            b.pause(110);
        }, Workshop.DROP_HAMMER, Workshop.FORGING_ANVIL);

        scene(r, base, "createworkshop.fan_processing", b -> {   // title: Freezing and Drying with Fans
            kin(b, p(0, 1, 2), dir(BlockInit.ENCASED_FAN, EnumFacing.EAST));
            b.setBlock(p(1, 1, 2), Blocks.PACKED_ICE.getDefaultState());
            b.setBlock(p(3, 1, 2), BlockInit.DEPOT.getDefaultState());
            b.setTileEntity(p(3, 1, 2), () -> BlockInit.DEPOT.createTileEntity(null, BlockInit.DEPOT.getDefaultState()), false);
            b.modifyTileEntity(p(3, 1, 2), nl.melonstudios.create.tileentity.TileEntityDepot.class, d -> d.setPresentedItem(new ItemStack(Items.WATER_BUCKET)));
            b.addTooltip(110, 1.5F, 1.5F, 2.5F, "Air blown through ice, packed ice or snow freezes what it carries: Freezing");
            b.setSpeed(p(0, 1, 2), 64);
            b.pause(120);
            b.modifyTileEntity(p(3, 1, 2), nl.melonstudios.create.tileentity.TileEntityDepot.class, d -> d.setPresentedItem(new ItemStack(Blocks.ICE)));
            b.addTooltip(110, 3.5F, 1.5F, 2.5F, "Water buckets turn to ice, lava to obsidian, ice to packed ice, magma blocks and cream cool down");
            b.pause(120);
            b.setBlock(p(1, 1, 2), Blocks.AIR.getDefaultState());
            b.setBlock(p(1, 0, 2), Blocks.MAGMA.getDefaultState());
            b.modifyTileEntity(p(3, 1, 2), nl.melonstudios.create.tileentity.TileEntityDepot.class, d -> d.setPresentedItem(new ItemStack(Workshop.GREENWARE, 1, 1)));
            b.addTooltip(110, 1.5F, 1.5F, 2.5F, "Air passing over a magma block or a lit furnace is hot and dry: Drying");
            b.pause(120);
            b.modifyTileEntity(p(3, 1, 2), nl.melonstudios.create.tileentity.TileEntityDepot.class, d -> d.setPresentedItem(Pottery.dry(new ItemStack(Workshop.GREENWARE, 1, 1))));
            b.addTooltip(110, 3.5F, 1.5F, 2.5F, "It dries greenware for the Kiln, wet sponges, rotten flesh into leather, pulp into cardboard");
            b.pause(120);
        }, Blocks.PACKED_ICE, Blocks.MAGMA);   // the catalysts carry the scene (the fan's own scene is Create's)

        scene(r, base, "createworkshop.mechanical_sieve", b -> {   // title: Sifting with a Mechanical Sieve
            kin(b, p(2, 2, 2), hor(Workshop.SIEVE, EnumFacing.EAST));
            for (int x = 0; x < 2; x++) kin(b, p(x, 2, 2), ax(BlockInit.SHAFT, EnumFacing.Axis.X));
            b.setBlock(p(2, 1, 2), Blocks.CHEST.getDefaultState());
            for (int y = 1; y < 2; y++) b.setBlock(p(0, y, 2), BlockInit.CASING.getDefaultState());
            b.addTooltip(100, 2.5F, 2.5F, 2.5F, "The Mechanical Sieve shakes a mesh on its shaft. Right-click a mesh into it first");
            b.pause(110);
            b.modifyTileEntity(p(2, 2, 2), Sieve.SieveTE.class, t -> { t.mesh.setStackInSlot(0, new ItemStack(Workshop.MESHES[1])); t.inv.setStackInSlot(0, new ItemStack(Blocks.GRAVEL, 32)); });
            for (int x = 0; x < 3; x++) b.setSpeed(p(x, 2, 2), 64);
            b.addTooltip(110, 2.5F, 3F, 2.5F, "Drop gravel, sand, red sand, dirt or soul sand on top, or funnel it in. What it finds falls into the inventory below");
            b.pause(120);
            b.addTooltip(110, 2.5F, 2.5F, 2.5F, "String, Andesite and Brass meshes sift finer and finer: the rare finds need the brass one");
            b.pause(120);
        }, Workshop.SIEVE);

        scene(r, base, "createworkshop.pottery", b -> {   // title: Throwing and Firing Pottery
            kin(b, p(1, 1, 2), dir(BlockInit.CREATIVE_MOTOR, EnumFacing.UP));
            kin(b, p(1, 2, 2), Workshop.POTTERS_WHEEL.getDefaultState());
            b.addTooltip(100, 1.5F, 2.5F, 2.5F, "The Potter's Wheel takes its rotation from below. Give it clay balls");
            b.pause(110);
            b.modifyTileEntity(p(1, 2, 2), Pottery.WheelTE.class, t -> { t.inv.setStackInSlot(0, new ItemStack(Items.CLAY_BALL, 8)); t.shape = 1; });
            b.setSpeed(p(1, 1, 2), 32); b.setSpeed(p(1, 2, 2), 32);
            for (int k = 0; k < 80; k++) { final float pr = k * 2; b.modifyTileEntity(p(1, 2, 2), Pottery.WheelTE.class, t -> { t.prevProgress = t.progress; t.progress = pr; }); b.pause(1); }
            b.addTooltip(110, 1.5F, 3F, 2.5F, "It throws them into greenware: a flower pot, a vase or roof tiles. Scroll the shape on its side with a wrench");
            b.pause(120);
            b.setBlock(p(3, 1, 2), burner(BlockBlazeBurner.Variant.HEATED));
            b.setBlock(p(3, 2, 2), Workshop.KILN.getDefaultState().withProperty(Pottery.KilnBlock.LIT, true).withProperty(Pottery.KilnBlock.FACING, EnumFacing.SOUTH));
            b.addTooltip(110, 3.5F, 2.5F, 2.5F, "The Kiln fires six pieces at a time over a kindled or seething Blaze Burner, piped engine fuel, or fuel in its firebox");
            b.pause(120);
            b.addTooltip(110, 3.5F, 2.5F, 2.5F, "Dry greenware with a Drying fan first: wet pieces crack a quarter of the time. It fires clay, bricks, sand, stone and glazed terracotta too");
            b.pause(120);
        }, Workshop.POTTERS_WHEEL, Workshop.KILN);

        scene(r, base, "createworkshop.clock_tower", b -> {   // title: Building a Clock Tower
            for (int x = 1; x < 4; x++) for (int y = 2; y < 5; y++) b.setBlock(p(x, y, 1), Workshop.CLOCK_FACE.getDefaultState());
            for (int y = 1; y < 6; y++) for (int x = 0; x < 5; x += 4) b.setBlock(p(x, y, 2), Blocks.STONEBRICK.getDefaultState());
            kin(b, p(2, 3, 2), hor(Workshop.CLOCK_MOVEMENT, EnumFacing.NORTH));
            kin(b, p(2, 3, 3), ax(BlockInit.SHAFT, EnumFacing.Axis.Z));
            kin(b, p(2, 3, 4), dir(BlockInit.CREATIVE_MOTOR, EnumFacing.NORTH));
            b.addTooltip(110, 2.5F, 3.5F, 1.5F, "Build a square of Clock Faces - 1, 3, 5 or 7 wide - and put a Clock Movement behind the middle one");
            b.pause(120);
            b.modifyTileEntity(p(2, 3, 2), ClockTower.MovementTE.class, t -> { t.size = 3; t.shown = t.prevShown = 7; });
            b.setSpeed(p(2, 3, 2), 64); b.setSpeed(p(2, 3, 3), 64); b.setSpeed(p(2, 3, 4), 64);
            for (int k = 0; k < 60; k++) { final float h = 7 + k * 0.1F; b.modifyTileEntity(p(2, 3, 2), ClockTower.MovementTE.class, t -> { t.prevShown = t.shown; t.shown = h; }); b.pause(1); }
            b.addTooltip(110, 2.5F, 3.5F, 1.5F, "Turning, the movement drives the hands to the time. After a stop they sweep round to catch up");
            b.pause(120);
            b.addTooltip(120, 2.5F, 4.5F, 1.5F, "On the hour it chimes the Westminster quarters and strikes the hours, and gives a redstone pulse. Wrench it for hours only, or silence");
            b.pause(130);
        }, Workshop.CLOCK_MOVEMENT, Workshop.CLOCK_FACE);

        scene(r, base, "createworkshop.paint_sprayer", b -> {   // title: Painting with a Paint Sprayer
            b.setBlock(p(2, 1, 2), BlockInit.DEPOT.getDefaultState());
            b.setTileEntity(p(2, 1, 2), () -> BlockInit.DEPOT.createTileEntity(null, BlockInit.DEPOT.getDefaultState()), false);
            b.modifyTileEntity(p(2, 1, 2), nl.melonstudios.create.tileentity.TileEntityDepot.class, d -> d.setPresentedItem(new ItemStack(Blocks.WOOL, 8)));
            kin(b, p(2, 3, 2), dir(Workshop.PAINT_SPRAYER, EnumFacing.DOWN));
            kin(b, p(2, 4, 2), ax(BlockInit.SHAFT, EnumFacing.Axis.Y));
            kin(b, p(2, 5, 2), ax(BlockInit.COG_LARGE, EnumFacing.Axis.Y));
            b.addTooltip(110, 2.5F, 3.5F, 2.5F, "Fill the Paint Sprayer with dye - one colour at a time, 8 coats per dye. The compressor runs on the shaft in its back");
            b.pause(120);
            for (int y = 3; y < 6; y++) b.setSpeed(p(2, y, 2), 32);
            b.modifyTileEntity(p(2, 3, 2), Sprayer.SprayerTE.class, t -> { t.colour = EnumDyeColor.MAGENTA.getMetadata(); t.amount = 40; });
            b.pause(40);
            b.modifyTileEntity(p(2, 1, 2), nl.melonstudios.create.tileentity.TileEntityDepot.class, d -> d.setPresentedItem(new ItemStack(Blocks.WOOL, 8, EnumDyeColor.MAGENTA.getMetadata())));
            b.addTooltip(110, 2.5F, 1.5F, 2.5F, "Two blocks above a belt or depot it stops items and paints them: wool, carpet, glass, terracotta, concrete, vases, leather");
            b.pause(120);
            b.setBlock(p(4, 1, 2), Blocks.WOOL.getDefaultState());
            b.addTooltip(110, 3.5F, 1.5F, 2.5F, "Pointed at a block it repaints the block. Carried on a contraption it paints everything it passes");
            b.setBlock(p(4, 1, 2), Blocks.WOOL.getDefaultState().withProperty(BlockColored.COLOR, EnumDyeColor.MAGENTA));
            b.pause(120);
        }, Workshop.PAINT_SPRAYER);

        scene(r, base, "createworkshop.kinetic_loom", b -> {   // title: Weaving on a Kinetic Loom
            kin(b, p(2, 1, 2), hor(Workshop.LOOM, EnumFacing.SOUTH));
            for (int z = 3; z < 5; z++) kin(b, p(2, 1, z), ax(BlockInit.SHAFT, EnumFacing.Axis.Z));
            b.addTooltip(100, 2.5F, 1.5F, 2.5F, "The Kinetic Loom works heddles and shuttle on the shaft in its back");
            b.pause(110);
            ItemStack card = new ItemStack(Workshop.PUNCH_CARD);
            card.setTagInfo("Pattern", new net.minecraft.nbt.NBTTagLong(0x8142241818244281L));
            b.modifyTileEntity(p(2, 1, 2), Loom.LoomTE.class, t -> { t.inv.setStackInSlot(0, new ItemStack(Blocks.WOOL, 8, 14)); t.inv.setStackInSlot(1, new ItemStack(Blocks.WOOL, 8, 0)); t.inv.setStackInSlot(2, card.copy()); });
            for (int z = 1; z < 5; z++) b.setSpeed(p(2, 1, z), 32);
            for (int k = 0; k < 120; k++) { final float pr = k * 2; b.modifyTileEntity(p(2, 1, 2), Loom.LoomTE.class, t -> { t.prevProgress = t.progress; t.progress = pr; }); b.pause(1); }
            b.addTooltip(110, 2.5F, 1.5F, 2.5F, "Plain weaving: 4 string make Woven Cloth, 2 wool make 3 carpets");
            b.pause(120);
            b.setBlock(p(2, 1, 0), Workshop.RUG.getDefaultState());
            b.setTileEntity(p(2, 1, 0), () -> { Loom.RugTE t = new Loom.RugTE(); t.pattern = 0x8142241818244281L; t.a = 14; t.b = 0; return t; }, false);
            b.addTooltip(120, 2.5F, 1.2F, 0.5F, "Click a Punch Card into it and give it two wools: it weaves Patterned Rugs in the card's pattern. Right-click a card to punch your own");
            b.pause(130);
        }, Workshop.LOOM, Workshop.RUG);

        scene(r, base, "createworkshop.meters", b -> {   // title: Measuring with Dynamometers and Flow Meters
            kin(b, p(0, 1, 2), dir(BlockInit.CREATIVE_MOTOR, EnumFacing.EAST));
            kin(b, p(1, 1, 2), ax(BlockInit.SHAFT, EnumFacing.Axis.X));
            kin(b, p(2, 1, 2), ax(Workshop.DYNAMOMETER, EnumFacing.Axis.X));
            kin(b, p(3, 1, 2), ax(BlockInit.SHAFT, EnumFacing.Axis.X));
            b.setBlock(p(4, 1, 2), BlockInit.CASING.getDefaultState());
            b.addTooltip(100, 2.5F, 1.5F, 2.5F, "A Dynamometer measures the stress flowing through it - everything on its far side - and the speed");
            for (int x = 0; x < 4; x++) b.setSpeed(p(x, 1, 2), 64);
            b.modifyTileEntity(p(2, 1, 2), Meters.DynoTE.class, t -> { t.load = 1024; t.capacity = 2048; t.needle = t.prevNeedle = 0.5F; });
            b.pause(110);
            b.setBlock(p(2, 2, 2), BlockInit.DISPLAY_LINK.getDefaultState());
            for (int x = 1; x < 4; x++) b.setBlock(p(x, 3, 1), BlockInit.DISPLAY_BOARD.getDefaultState().withProperty(net.minecraft.block.BlockHorizontal.FACING, EnumFacing.SOUTH));
            b.addTooltip(120, 2.5F, 3.5F, 1.5F, "Put a Display Link on it: boards show the load and speed, or - wrench it - a history graph. Scroll its value box to pick the period, 1 s to 1 min per sample");
            b.pause(130);
            b.addTooltip(110, 2.5F, 1.5F, 2.5F, "The Flow Meter does the same for pipes: it counts what pumps move through it, in mB per tick");
            b.pause(120);
        }, Workshop.DYNAMOMETER, Workshop.FLOW_METER);

        EngPonder.register(r, base); DrivePonder.register(r, base); ShopPonder.register(r, base); SensePonder.register(r, base);
    }
}
