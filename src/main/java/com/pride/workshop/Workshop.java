package com.pride.workshop;

import net.minecraft.block.Block;
import net.minecraft.block.SoundType;
import net.minecraft.block.material.MapColor;
import net.minecraft.block.material.Material;
import net.minecraft.creativetab.CreativeTabs;
import net.minecraft.item.Item;
import net.minecraft.item.ItemBlock;
import net.minecraft.item.ItemCloth;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumHand;
import net.minecraft.util.ResourceLocation;
import net.minecraft.world.World;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.RegistryEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.SidedProxy;
import net.minecraftforge.fml.common.event.FMLPreInitializationEvent;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.network.NetworkRegistry;
import net.minecraftforge.fml.common.network.simpleimpl.SimpleNetworkWrapper;
import net.minecraftforge.fml.common.registry.GameRegistry;
import net.minecraftforge.fml.relauncher.Side;
import nl.melonstudios.create.event.RegisterStressValuesEvent;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;

/**
 * Create: Workshop & Mechanisms - our own Create add-on for Create Legacy+ (1.12.2): differential + planetary gearset,
 * mechanical bellows, drop forge, freezing + drying fan processing, mechanical sieve, potter's wheel + kiln, clock
 * tower, paint sprayer, kinetic loom with punch cards, dynamometer + flow meter. Our own design, code and art in
 * Create's look (casings, shafts, goggles, wrench, value boxes, Ponder). Notes: ~/mc-mods/research/create-workshop.md
 */
@Mod(modid = Workshop.MODID, name = "Create: Workshop & Mechanisms", version = "0.2.0",
        dependencies = "required-after:create;required-after:melonlib", acceptedMinecraftVersions = "1.12.2")
public class Workshop {
    public static final String MODID = "createworkshop";

    @SidedProxy(clientSide = "com.pride.workshop.WsClient", serverSide = "com.pride.workshop.Workshop$Proxy")
    public static Proxy proxy;
    public static final SimpleNetworkWrapper NET = NetworkRegistry.INSTANCE.newSimpleChannel(MODID);

    public static class Proxy {
        public void preInit() { }
        public void fx(World w, int kind, double x, double y, double z, double a, double b, double c) { }
        public void openCard(EnumHand hand) { }
        public void engSync(List<long[]> rows) { }
    }

    public static final List<Block> BLOCKS = new ArrayList<>();
    public static final List<Item> ITEMS = new ArrayList<>();
    /** decorative blocks (no wrench pickup) */
    static final List<Block> DECOR = new ArrayList<>();
    /** items with one model per meta (item model names) */
    static final java.util.Map<Item, String[]> META_MODELS = new java.util.HashMap<>();
    public static final CreativeTabs TAB = new CreativeTabs(MODID) {
        @Override public ItemStack getTabIconItem() { return new ItemStack(DIFFERENTIAL); }
    };

    public static final Block DIFFERENTIAL = add(new Gears.DiffBlock(), "differential"), PLANETARY = add(new Gears.PlanetBlock(), "planetary_gearset"),
            BELLOWS = add(new Bellows.BellowsBlock(), "mechanical_bellows"),
            DROP_HAMMER = add(new Forge.HammerBlock(), "drop_hammer"), FORGING_ANVIL = add(new Forge.AnvilBlock(), "forging_anvil"),
            SIEVE = add(new Sieve.SieveBlock(), "mechanical_sieve"),
            POTTERS_WHEEL = add(new Pottery.WheelBlock(), "potters_wheel"), KILN = add(new Pottery.KilnBlock(), "kiln"),
            VASE = add(new Pottery.VaseBlock(), "terracotta_vase"), PAINTED_VASE = add(new Pottery.PaintedVase(), "painted_vase", ItemCloth::new),
            ROOF_TILES = add(new Block(Material.ROCK, MapColor.ADOBE) { { this.setSoundType(SoundType.STONE); } }.setHardness(1.5F).setResistance(6F), "roof_tiles"),
            CLOCK_MOVEMENT = add(new ClockTower.MovementBlock(), "clock_movement"), CLOCK_FACE = add(new ClockTower.FaceBlock(), "clock_face"),
            PAINT_SPRAYER = add(new Sprayer.SprayerBlock(), "paint_sprayer"),
            LOOM = add(new Loom.LoomBlock(), "kinetic_loom"), RUG = add(new Loom.RugBlock(), "patterned_rug", Loom.RugItem::new),
            DYNAMOMETER = add(new Meters.DynoBlock(), "dynamometer"), FLOW_METER = add(new Meters.FlowBlock(), "flow_meter"),
            RENDER_PART = part();

    public static final Item IRON_ROD = item(new Item(), "iron_rod"), GREENWARE = item(new Pottery.Greenware(), "greenware"),
            CLOTH = item(new Item(), "woven_cloth"), PUNCH_CARD = item(new Loom.Card(), "punch_card");
    public static final Item[] MESHES = {item(new Item().setMaxStackSize(16), "string_mesh"), item(new Item().setMaxStackSize(16), "andesite_mesh"), item(new Item().setMaxStackSize(16), "brass_mesh")};
    public static final String[] HEAD_KINDS = {"pickaxe_head", "axe_head", "shovel_head", "sword_blade", "hoe_head"};
    public static final Item[][] HEADS = new Item[2][5];

    static {
        for (int m = 0; m < 2; m++) for (int k = 0; k < 5; k++) HEADS[m][k] = item(new Item(), (m == 0 ? "iron_" : "gold_") + HEAD_KINDS[k]);
    }

    static Item ingredient() { return Item.getByNameOrId("create:ingredient"); }

    /** hidden moving-part block for a module (render_part_<name>) */
    static Mach.Part part(String name) {
        Mach.Part b = new Mach.Part();
        b.setRegistryName(MODID, "render_part_" + name).setUnlocalizedName(MODID + ".render_part");
        BLOCKS.add(b);
        return b;
    }

    // 0.2 modules: their blocks / items register when the class loads (after the lists above exist)
    static {
        Eng.init(); Drive.init(); Shop.init(); Sense.init();
    }

    private static Block part() {
        Block b = new RenderPart().setRegistryName(MODID, "render_part").setUnlocalizedName(MODID + ".render_part");
        BLOCKS.add(b);
        return b;
    }

    static Block add(Block b, String name) { return add(b, name, ItemBlock::new); }

    static Block add(Block b, String name, Function<Block, ItemBlock> item) {
        b.setRegistryName(MODID, name).setUnlocalizedName(MODID + "." + name).setCreativeTab(TAB);
        BLOCKS.add(b);
        ITEMS.add(item.apply(b).setRegistryName(MODID, name));
        return b;
    }

    static Item item(Item i, String name) {
        i.setRegistryName(MODID, name).setUnlocalizedName(MODID + "." + name).setCreativeTab(TAB);
        ITEMS.add(i);
        return i;
    }

    @Mod.EventHandler
    public void preInit(FMLPreInitializationEvent e) {
        MinecraftForge.EVENT_BUS.register(this);
        NET.registerMessage(Loom.CardMsg.Handler.class, Loom.CardMsg.class, 0, Side.SERVER);
        NET.registerMessage(Mach.ConfigMsg.Handler.class, Mach.ConfigMsg.class, 1, Side.SERVER);
        Eng.preInit(e);
        FanTypes.register();
        proxy.preInit();
    }

    @SubscribeEvent
    public void blocks(RegistryEvent.Register<Block> e) {
        for (Block b : BLOCKS) e.getRegistry().register(b);
        te(Gears.DiffTE.class, "differential");
        te(Gears.PlanetTE.class, "planetary_gearset");
        te(Bellows.BellowsTE.class, "mechanical_bellows");
        te(Forge.HammerTE.class, "drop_hammer");
        te(Forge.AnvilTE.class, "forging_anvil");
        te(Sieve.SieveTE.class, "mechanical_sieve");
        te(Pottery.WheelTE.class, "potters_wheel");
        te(Pottery.KilnTE.class, "kiln");
        te(ClockTower.MovementTE.class, "clock_movement");
        te(Sprayer.SprayerTE.class, "paint_sprayer");
        te(Loom.LoomTE.class, "kinetic_loom");
        te(Loom.RugTE.class, "patterned_rug");
        te(Meters.DynoTE.class, "dynamometer");
        te(Meters.FlowTE.class, "flow_meter");
        Eng.tes(); Drive.tes(); Shop.tes(); Sense.tes();
    }

    private static void te(Class<? extends TileEntity> c, String n) { GameRegistry.registerTileEntity(c, new ResourceLocation(MODID, n)); }

    @SubscribeEvent
    public void items(RegistryEvent.Register<Item> e) {
        for (Item i : ITEMS) e.getRegistry().register(i);
        java.util.Set<Block> decor = new java.util.HashSet<>(java.util.Arrays.asList(RENDER_PART, VASE, PAINTED_VASE, ROOF_TILES, CLOCK_FACE, RUG));
        decor.addAll(DECOR);
        for (Block b : BLOCKS) if (!(b instanceof Mach.Part) && !decor.contains(b))
            com.melonstudios.melonlib.blockdict.BlockDictionary.registerOre("create:wrenchPickup", b, true);
    }

    /** Create's stress table: impact in SU per RPM */
    @SubscribeEvent
    public void stress(RegisterStressValuesEvent e) {
        e.registerStress(DIFFERENTIAL, 0F);
        e.registerStress(PLANETARY, 0F);
        e.registerStress(BELLOWS, 2F);
        e.registerStress(DROP_HAMMER, 8F);
        e.registerStress(SIEVE, 4F);
        e.registerStress(POTTERS_WHEEL, 2F);
        e.registerStress(CLOCK_MOVEMENT, 1F);
        e.registerStress(PAINT_SPRAYER, 4F);
        e.registerStress(LOOM, 4F);
        e.registerStress(DYNAMOMETER, 0F);
        Eng.stress(e); Drive.stress(e); Shop.stress(e); Sense.stress(e);
    }

    /** hidden block whose variants are the moving pieces the renderers draw */
    public static class RenderPart extends Block {
        public static final net.minecraft.block.properties.PropertyInteger PART = net.minecraft.block.properties.PropertyInteger.create("part", 0, 15);
        public static final int DIFF_CAGE = 0, PLANETS = 1, BELLOWS_BOARD = 2, BELLOWS_LEATHER = 3, RAM = 4, MESH = 5, WHEEL_DISC = 6, HEDDLE = 7, SHUTTLE = 8, BEAM = 9, NEEDLE = 10, CRANK = 11, ROD = 12;
        public RenderPart() { super(Material.IRON); }
        @Override protected net.minecraft.block.state.BlockStateContainer createBlockState() { return new net.minecraft.block.state.BlockStateContainer(this, PART); }
        @Override public int getMetaFromState(net.minecraft.block.state.IBlockState s) { return s.getValue(PART); }
        @Override public net.minecraft.block.state.IBlockState getStateFromMeta(int m) { return this.getDefaultState().withProperty(PART, m & 15); }
        public static net.minecraft.block.state.IBlockState of(int part) { return RENDER_PART.getDefaultState().withProperty(PART, part); }
    }
}
