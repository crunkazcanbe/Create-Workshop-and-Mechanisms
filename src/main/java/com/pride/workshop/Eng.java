package com.pride.workshop;

import io.netty.buffer.ByteBuf;
import net.minecraft.block.Block;
import net.minecraft.block.ITileEntityProvider;
import net.minecraft.block.SoundType;
import net.minecraft.block.material.MapColor;
import net.minecraft.block.material.Material;
import net.minecraft.block.properties.PropertyDirection;
import net.minecraft.block.properties.PropertyInteger;
import net.minecraft.block.state.BlockStateContainer;
import net.minecraft.block.state.IBlockState;
import net.minecraft.client.util.ITooltipFlag;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.init.SoundEvents;
import net.minecraft.inventory.InventoryHelper;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.ActionResult;
import net.minecraft.util.EnumActionResult;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.SoundCategory;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.text.TextFormatting;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;
import net.minecraft.world.storage.WorldSavedData;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.common.config.Config;
import net.minecraftforge.common.config.ConfigManager;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.fml.client.event.ConfigChangedEvent;
import net.minecraftforge.fml.common.event.FMLPreInitializationEvent;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import net.minecraftforge.fml.common.network.simpleimpl.IMessage;
import net.minecraftforge.fml.common.network.simpleimpl.IMessageHandler;
import net.minecraftforge.fml.common.network.simpleimpl.MessageContext;
import net.minecraftforge.fml.common.registry.GameRegistry;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.items.CapabilityItemHandler;
import net.minecraftforge.items.ItemHandlerHelper;
import net.minecraftforge.items.ItemStackHandler;
import nl.melonstudios.create.event.RegisterStressValuesEvent;
import nl.melonstudios.create.kinetics.KineticNetwork;
import nl.melonstudios.create.tileentity.TileEntityKinetic;

import javax.annotation.Nullable;
import java.util.*;

/**
 * Mechanical engineering system: every tracked machine (Workshop + Heavy Machinery by default, Create's own machines
 * when the config says so) has a speed rating, a temperature, bearing wear and lubrication. Running fast, loaded or
 * dry heats it and wears its bearings; worn bearings drag (extra stress on the network) and work slower; past the
 * limit it seizes - a dead load that overstresses its whole line - with smoke and sparks until Spare Bearings are
 * fitted. Grease Gun / Auto-Lubricator keep it greased; a Status Lamp on it shows green / amber / red and gives a
 * redstone signal (wire it to a clutch: overload protection). Goggles show all of it (Create Legacy+ hook
 * IGoggleInfo.EXTRA). State lives in a per-world save, not in the machines, so any mod's machine can be tracked.
 */
public final class Eng {
    private Eng() { }

    @Config(modid = Workshop.MODID, name = "createworkshop-engineering", category = "engineering")
    public static final class Cfg {
        @Config.Comment("Master switch for the mechanical engineering system (heat, wear, lubrication, failures)")
        public static boolean enabled = true;
        @Config.Comment("Track Workshop & Mechanisms and Heavy Machinery machines")
        public static boolean addonMachines = true;
        @Config.Comment("Also track Create's own machines (off by default: core Create stays as the original plays)")
        public static boolean coreMachines = false;
        @Config.Comment("Machines can seize when worn out or overheated (otherwise they only slow down)")
        public static boolean failures = true;
        @Config.Comment("Bearing wear speed multiplier")
        @Config.RangeDouble(min = 0, max = 100)
        public static double wearRate = 1;
        @Config.Comment("Heating speed multiplier")
        @Config.RangeDouble(min = 0, max = 100)
        public static double heatRate = 1;
        @Config.Comment("Grease use multiplier")
        @Config.RangeDouble(min = 0, max = 100)
        public static double greaseUse = 1;
        @Config.Comment("Speed ratings: registry id = max RPM (overrides the built-in table)")
        public static String[] ratings = {};
    }

    // ================================================================== blocks / items
    public static Block STATUS_LAMP, LUBRICATOR;
    public static Item GREASE, GREASE_GUN, SPARE_BEARINGS;
    static Mach.Part PARTS;

    static void init() {
        STATUS_LAMP = Workshop.add(new LampBlock(), "machine_status_lamp");
        LUBRICATOR = Workshop.add(new Mach.MBlock(Material.IRON, MapColor.ADOBE, SoundType.METAL, Mach.BACK, LubeTE::new,
                "Keeps the machines around it greased: fill it with", "Grease, give it rotation (a little pump). Every 5 s it",
                "tops up every machine within 4 blocks that runs low."), "auto_lubricator");
        GREASE = Workshop.item(new Item(), "grease");
        GREASE_GUN = Workshop.item(new GunItem(), "grease_gun");
        SPARE_BEARINGS = Workshop.item(new Item() {
            @Override public void addInformation(ItemStack st, @Nullable World w, List<String> tip, ITooltipFlag f) {
                tip.add(TextFormatting.GRAY + "Right-click a worn or seized machine to fit");
                tip.add(TextFormatting.GRAY + "new bearings: wear back to 0, ready to run.");
            }
        }, "spare_bearings");
        PARTS = Workshop.part("eng");
    }

    static void preInit(FMLPreInitializationEvent e) {
        MinecraftForge.EVENT_BUS.register(new Events());
        Workshop.NET.registerMessage(SyncMsg.Handler.class, SyncMsg.class, 2, Side.CLIENT);
        loadRatings();
    }

    static void tes() {
        GameRegistry.registerTileEntity(LampTE.class, new net.minecraft.util.ResourceLocation(Workshop.MODID, "machine_status_lamp"));
        GameRegistry.registerTileEntity(LubeTE.class, new net.minecraft.util.ResourceLocation(Workshop.MODID, "auto_lubricator"));
    }

    static void stress(RegisterStressValuesEvent e) { e.registerStress(LUBRICATOR, 1F); }

    // ================================================================== ratings
    /** max RPM by block id (heavy machines lower); add-on default 192, Create 256 */
    static final Map<String, Integer> RATING = new HashMap<>();

    static void loadRatings() {
        RATING.clear();
        for (String s : new String[]{"drop_hammer", "hydraulic_press", "rolling_mill", "riveting_machine", "gear_cutter", "automated_foundry", "cnc_mill", "reciprocating_pump"})
            RATING.put(Workshop.MODID + ":" + s, 128);
        for (String s : new String[]{"differential", "planetary_gearset", "variable_speed_gearbox", "industrial_flywheel", "centrifugal_clutch", "overrunning_clutch",
                "torque_limiter", "brake_assembly", "power_splitter", "mechanical_oscillator", "eccentric_camshaft", "mechanical_accumulator", "dynamometer",
                "tachometer", "mechanical_logic_gate", "clock_movement", "chain_tensioner"})
            RATING.put(Workshop.MODID + ":" + s, 256);
        for (String s : Cfg.ratings) {
            int i = s.indexOf('=');
            if (i > 0) try { RATING.put(s.substring(0, i).trim(), Integer.parseInt(s.substring(i + 1).trim())); } catch (NumberFormatException ignored) { }
        }
    }

    static int rating(Block b) {
        String id = String.valueOf(b.getRegistryName());
        Integer r = RATING.get(id);
        if (r != null) return r;
        if (id.startsWith(Workshop.MODID + ":")) return 192;
        if (id.startsWith("createheavymachinery:")) return 160;
        return 256;
    }

    /** is this kinetic tile one the system looks after? */
    static boolean tracked(TileEntityKinetic te) {
        if (!Cfg.enabled) return false;
        Block b = te.getBlockType();
        if (b == null || b.getRegistryName() == null) return false;
        String ns = b.getRegistryName().getResourceDomain();
        if (ns.equals(Workshop.MODID) || ns.equals("createheavymachinery")) return Cfg.addonMachines && !(b instanceof Mach.Part);
        if (ns.equals("create")) return Cfg.coreMachines && (te.calculateImpact() > 0 || b instanceof nl.melonstudios.create.block.BlockChainDrive);   // Create's machines, not its shafts and cogs
        return false;
    }

    // ================================================================== state
    public static final class St {
        public float wear, heat, grease = 1, load;
        public boolean failed, over;
        public int rating = 256, rpm;
        long seen;
        int fx;   // server: ticks of failure smoke left to broadcast

        void read(NBTTagCompound t) { this.wear = t.getFloat("W"); this.heat = t.getFloat("H"); this.grease = t.getFloat("G"); this.failed = t.getBoolean("F"); }
        NBTTagCompound write() { NBTTagCompound t = new NBTTagCompound(); t.setFloat("W", this.wear); t.setFloat("H", this.heat); t.setFloat("G", this.grease); t.setBoolean("F", this.failed); return t; }

        public float eff() { return this.failed ? 0 : (1 - 0.5F * Math.max(0, this.wear - 0.2F) / 0.8F) * (this.heat > 0.8F ? 0.75F : 1); }
        public float tempC() { return 20 + this.heat * 180; }
        /** 0 ok, 1 warning, 2 failed */
        public int level() { return this.failed ? 2 : this.heat > 0.7F || this.wear > 0.7F || this.grease <= 0 || this.over ? 1 : 0; }
    }

    public static final class Data extends WorldSavedData {
        static final String NAME = "createworkshop_engineering";
        final Map<Long, St> map = new HashMap<>();
        public Data() { super(NAME); }
        public Data(String n) { super(n); }
        @Override public void readFromNBT(NBTTagCompound n) {
            NBTTagList l = n.getTagList("M", 10);
            for (int i = 0; i < l.tagCount(); i++) { NBTTagCompound t = l.getCompoundTagAt(i); St s = new St(); s.read(t); this.map.put(t.getLong("P"), s); }
        }
        @Override public NBTTagCompound writeToNBT(NBTTagCompound n) {
            NBTTagList l = new NBTTagList();
            for (Map.Entry<Long, St> e : this.map.entrySet()) { NBTTagCompound t = e.getValue().write(); t.setLong("P", e.getKey()); l.appendTag(t); }
            n.setTag("M", l);
            return n;
        }
        static Data of(World w) {
            Data d = (Data) w.getPerWorldStorage().getOrLoadData(Data.class, NAME);
            if (d == null) { d = new Data(); w.getPerWorldStorage().setData(NAME, d); }
            return d;
        }
    }

    @Nullable
    static St state(World w, BlockPos pos) {
        if (w == null || !Cfg.enabled) return null;
        if (w.isRemote) { St s = CLIENT.get(pos.toLong()); return s != null && w.getTotalWorldTime() - s.seen < 80 ? s : null; }
        return Data.of(w).map.get(pos.toLong());
    }

    /** what the client last heard (goggles, lamps' looks, smoke) */
    public static final Map<Long, St> CLIENT = new java.util.concurrent.ConcurrentHashMap<>();

    static void clientSync(World w, List<long[]> rows) {
        long now = w == null ? 0 : w.getTotalWorldTime();
        for (long[] r : rows) {
            St s = CLIENT.computeIfAbsent(r[0], k -> new St());
            s.rating = (int) r[1]; s.rpm = (int) r[2]; s.wear = r[3] / 255F; s.heat = r[4] / 255F; s.grease = r[5] / 255F; s.load = r[6] / 255F * 2;
            s.failed = (r[7] & 1) != 0; s.over = (r[7] & 2) != 0; s.fx = (r[7] & 4) != 0 ? 1 : 0; s.seen = now;
        }
        CLIENT.values().removeIf(s -> now - s.seen > 100);
    }

    public static float eff(World w, BlockPos pos) { St s = state(w, pos); return s == null ? 1F : s.eff(); }
    public static boolean failed(World w, BlockPos pos) { St s = state(w, pos); return s != null && s.failed; }
    public static float tempC(World w, BlockPos pos) { St s = state(w, pos); return s == null ? Float.NaN : s.tempC(); }

    /** outside-load owner key for a machine (salted so it never meets a block's own key) */
    static long key(BlockPos pos) { return pos.toLong() * 31 + 7; }

    // ================================================================== the simulation
    static void tick(WorldServer w) {
        long now = w.getTotalWorldTime();
        Data d = Data.of(w);
        boolean dirty = false;
        Set<Long> live = new HashSet<>();
        for (TileEntity t : new ArrayList<>(w.loadedTileEntityList)) {
            if (!(t instanceof TileEntityKinetic) || t.isInvalid()) continue;
            TileEntityKinetic te = (TileEntityKinetic) t;
            if (!tracked(te)) continue;
            long k = te.getPos().toLong();
            live.add(k);
            St s = d.map.get(k);
            if (s == null) { s = new St(); d.map.put(k, s); }
            s.seen = now;
            s.rating = rating(te.getBlockType());
            float rpm = Math.abs(te.getTheoreticalSpeed());
            s.rpm = Math.round(rpm);
            s.load = te.capacity > 0 ? te.stress / te.capacity : 0;
            float sf = rpm / s.rating;
            s.over = sf > 1;
            boolean running = rpm > 0 && !te.overstressed;
            float before = s.wear + s.heat + s.grease;
            if (s.failed) {
                s.heat = Math.max(0, s.heat - 0.01F);
                if (s.fx > 0) s.fx--;
            } else if (running) {
                float wear = 0.0002F * (rpm / 256) * (0.5F + Math.min(1.5F, s.load)) * (s.grease > 0 ? 1 : 6) * (s.heat > 0.6F ? 2 : 1) * (s.over ? 5 : 1)
                        * (te.getBlockType() instanceof nl.melonstudios.create.block.BlockChainDrive && !Drive.tensioned(w, te.getPos()) ? 3 : 1);   // a slack chain stretches
                s.wear = Math.min(1, s.wear + wear * (float) Cfg.wearRate);
                float target = 0.25F * Math.min(1, sf) + 0.35F * Math.min(1.5F, s.load) + (s.grease <= 0 ? 0.2F : 0) + s.wear * 0.3F + (s.over ? (sf - 1) * 1.5F : 0) - (water(w, te.getPos()) ? 0.15F : 0);
                s.heat = target > s.heat ? Math.min(1, s.heat + 0.05F * (float) Cfg.heatRate * Math.min(1, (target - s.heat) * 4)) : Math.max(0, s.heat - 0.03F);
                s.grease = Math.max(0, s.grease - 0.0004F * (rpm / 256) * (s.heat > 0.6F ? 2 : 1) * (float) Cfg.greaseUse);
                if (Cfg.failures && (s.wear >= 1 || s.heat >= 1)) fail(w, te, s);
            } else s.heat = Math.max(0, s.heat - 0.03F);
            // worn bearings drag; a seized machine is a dead load that stops its whole line
            if (te.hasNetwork()) {
                KineticNetwork net = te.getOrCreateNetwork();
                float drag = s.failed ? Math.max(4096, te.capacity * 4) : te.calculateImpact() > 0 && s.wear > 0.2F ? te.calculateImpact() * rpm * (s.wear - 0.2F) * 0.5F : 0;
                net.setExternalLoad(key(te.getPos()), drag, now);
            }
            if (Math.abs(before - s.wear - s.heat - s.grease) > 1e-4) dirty = true;
        }
        if (now % 200 == 0) {   // forget machines that are gone (their chunk is loaded but the machine is not)
            for (Iterator<Map.Entry<Long, St>> it = d.map.entrySet().iterator(); it.hasNext(); ) {
                Map.Entry<Long, St> e = it.next();
                BlockPos p = BlockPos.fromLong(e.getKey());
                if (!live.contains(e.getKey()) && w.isBlockLoaded(p)) { it.remove(); dirty = true; }
            }
        }
        if (dirty) d.markDirty();
        // players nearby get the states for goggles + smoke / sparks / vibration
        for (EntityPlayer p : w.playerEntities) {
            List<long[]> l = new ArrayList<>();
            for (Map.Entry<Long, St> e : d.map.entrySet()) {
                if (!live.contains(e.getKey())) continue;
                BlockPos q = BlockPos.fromLong(e.getKey());
                if (p.getDistanceSq(q) > 48 * 48) continue;
                St s = e.getValue();
                l.add(new long[]{e.getKey(), s.rating, s.rpm, b(s.wear), b(s.heat), b(s.grease), b(Math.min(2, s.load) / 2), (s.failed ? 1 : 0) | (s.over ? 2 : 0) | (s.fx > 0 ? 4 : 0)});
                if (l.size() >= 2000) break;
            }
            Workshop.NET.sendTo(new SyncMsg(l), (EntityPlayerMP) p);
        }
    }

    static int b(float f) { return Math.round(Math.max(0, Math.min(1, f)) * 255); }

    static boolean water(World w, BlockPos p) {
        for (EnumFacing f : EnumFacing.VALUES) if (w.getBlockState(p.offset(f)).getMaterial() == Material.WATER) return true;
        return false;
    }

    static void fail(World w, TileEntityKinetic te, St s) {
        s.failed = true; s.fx = 6;
        BlockPos p = te.getPos();
        w.playSound(null, p, SoundEvents.ENTITY_ITEM_BREAK, SoundCategory.BLOCKS, 1.2F, 0.6F);
        w.playSound(null, p, SoundEvents.BLOCK_ANVIL_LAND, SoundCategory.BLOCKS, 0.6F, 0.5F);
        w.playSound(null, p, SoundEvents.BLOCK_FIRE_EXTINGUISH, SoundCategory.BLOCKS, 0.8F, 0.7F);
        Ws.say(w, p, te.getBlockType().getLocalizedName() + " seized! " + (s.heat >= 1 ? "It overheated." : "Its bearings are worn out.") + " Fit Spare Bearings.");
    }

    /** grease gun / spare bearings on any tracked machine (also called from Workshop machines' own click) */
    static boolean handleTool(World w, BlockPos pos, EntityPlayer p, EnumHand hand) {
        ItemStack held = p.getHeldItem(hand);
        if (held.getItem() != GREASE_GUN && held.getItem() != SPARE_BEARINGS) return false;
        TileEntity te = w.getTileEntity(pos);
        if (!(te instanceof TileEntityKinetic) || !tracked((TileEntityKinetic) te)) return false;
        if (w.isRemote) return true;
        St s = Data.of(w).map.computeIfAbsent(pos.toLong(), k -> new St());
        if (held.getItem() == GREASE_GUN) {
            if (held.getItemDamage() >= held.getMaxDamage()) { Ws.say(w, pos, "Grease Gun empty: sneak-use it with Grease in your inventory to refill"); return true; }
            if (s.grease >= 0.99F) { Ws.say(w, pos, "Already greased (" + Math.round(s.grease * 100) + "%)"); return true; }
            s.grease = Math.min(1, s.grease + 0.5F);
            if (!p.capabilities.isCreativeMode) held.setItemDamage(held.getItemDamage() + 1);
            w.playSound(null, pos, SoundEvents.ENTITY_SLIME_SQUISH, SoundCategory.BLOCKS, 0.7F, 1.4F);
            Ws.say(w, pos, "Greased: lubrication " + Math.round(s.grease * 100) + "%");
        } else {
            if (s.wear < 0.05F && !s.failed) { Ws.say(w, pos, "The bearings are still good (" + Math.round(s.wear * 100) + "% worn)"); return true; }
            s.wear = 0; s.heat = Math.min(s.heat, 0.3F); s.failed = false; s.grease = Math.max(s.grease, 0.5F); s.fx = 0;
            ((TileEntityKinetic) te).getOrCreateNetwork().setExternalLoad(key(pos), 0, w.getTotalWorldTime());
            if (!p.capabilities.isCreativeMode) held.shrink(1);
            w.playSound(null, pos, SoundEvents.BLOCK_ANVIL_USE, SoundCategory.BLOCKS, 0.5F, 1.3F);
            w.playSound(null, pos, nl.melonstudios.create.init.SoundInit.item_wrench_used_rotate, SoundCategory.BLOCKS, 1F, 1F);
            Ws.say(w, pos, "New bearings fitted: ready to run");
        }
        Data.of(w).markDirty();
        return true;
    }

    public static final class Events {
        @SubscribeEvent
        public void tick(TickEvent.WorldTickEvent e) {
            if (e.phase != TickEvent.Phase.END || e.world.isRemote || !Cfg.enabled || e.world.getTotalWorldTime() % 20 != 0) return;
            Eng.tick((WorldServer) e.world);
        }

        /** tools work on any tracked machine, whatever mod it is from */
        @SubscribeEvent
        public void click(PlayerInteractEvent.RightClickBlock e) {
            if (handleTool(e.getWorld(), e.getPos(), e.getEntityPlayer(), e.getHand())) { e.setCanceled(true); e.setCancellationResult(EnumActionResult.SUCCESS); }
        }

        @SubscribeEvent
        public void config(ConfigChangedEvent.OnConfigChangedEvent e) {
            if (!e.getModID().equals(Workshop.MODID)) return;
            ConfigManager.sync(Workshop.MODID, Config.Type.INSTANCE);
            loadRatings();
        }
    }

    // ================================================================== sync
    public static class SyncMsg implements IMessage {
        List<long[]> rows = new ArrayList<>();
        public SyncMsg() { }
        SyncMsg(List<long[]> rows) { this.rows = rows; }
        @Override public void toBytes(ByteBuf b) {
            b.writeShort(this.rows.size());
            for (long[] r : this.rows) { b.writeLong(r[0]); b.writeShort((int) r[1]); b.writeShort((int) r[2]); for (int i = 3; i < 7; i++) b.writeByte((int) r[i]); b.writeByte((int) r[7]); }
        }
        @Override public void fromBytes(ByteBuf b) {
            int n = b.readUnsignedShort();
            for (int i = 0; i < n; i++) {
                long[] r = new long[8];
                r[0] = b.readLong(); r[1] = b.readShort(); r[2] = b.readShort();
                for (int j = 3; j < 7; j++) r[j] = b.readUnsignedByte();
                r[7] = b.readUnsignedByte();
                this.rows.add(r);
            }
        }
        public static class Handler implements IMessageHandler<SyncMsg, IMessage> {
            @Override public IMessage onMessage(SyncMsg m, MessageContext ctx) { Workshop.proxy.engSync(m.rows); return null; }
        }
    }

    /** goggle lines for a machine state (client) */
    static void goggle(St s, List<String> l) {
        String G = TextFormatting.GRAY.toString(), A = TextFormatting.AQUA.toString();
        l.add(G + "Mechanical Condition:");
        l.add(G + " Speed: " + (s.over ? TextFormatting.RED : TextFormatting.AQUA) + s.rpm + G + " / " + A + s.rating + " RPM rated" + (s.over ? TextFormatting.RED + " OVERSPEED" : ""));
        l.add(G + " Load: " + A + Math.round(s.load * 100) + "%");
        TextFormatting hc = s.heat > 0.85F ? TextFormatting.RED : s.heat > 0.6F ? TextFormatting.GOLD : TextFormatting.AQUA;
        l.add(G + " Temperature: " + hc + Math.round(s.tempC()) + "°C");
        l.add(G + " Bearing wear: " + (s.wear > 0.7F ? TextFormatting.RED : TextFormatting.AQUA) + Math.round(s.wear * 100) + "%");
        l.add(G + " Lubrication: " + (s.grease <= 0 ? TextFormatting.RED + "DRY - use a Grease Gun" : (s.grease < 0.25F ? TextFormatting.GOLD : TextFormatting.AQUA) + "" + Math.round(s.grease * 100) + "%"));
        if (!s.failed) l.add(G + " Efficiency: " + A + Math.round(s.eff() * 100) + "%");
        if (s.failed) l.add(TextFormatting.RED + " SEIZED - fit Spare Bearings");
        else if (s.level() == 1) l.add(TextFormatting.GOLD + " Warning: " + (s.over ? "overspeed" : s.heat > 0.7F ? "overheating" : s.grease <= 0 ? "running dry" : "bearings worn"));
        else l.add(TextFormatting.GREEN + " Running well");
    }

    // ================================================================== grease gun
    public static class GunItem extends Item {
        GunItem() { this.setMaxStackSize(1); this.setMaxDamage(16); }

        @Override
        public ActionResult<ItemStack> onItemRightClick(World w, EntityPlayer p, EnumHand hand) {
            ItemStack st = p.getHeldItem(hand);
            if (!p.isSneaking() || st.getItemDamage() == 0) return new ActionResult<>(EnumActionResult.PASS, st);
            for (int i = 0; i < p.inventory.getSizeInventory(); i++) {
                ItemStack g = p.inventory.getStackInSlot(i);
                if (g.getItem() != GREASE) continue;
                if (!w.isRemote) { g.shrink(1); st.setItemDamage(Math.max(0, st.getItemDamage() - 8)); w.playSound(null, p.getPosition(), SoundEvents.ENTITY_SLIME_SQUISH, SoundCategory.PLAYERS, 0.8F, 0.8F); }
                return new ActionResult<>(EnumActionResult.SUCCESS, st);
            }
            return new ActionResult<>(EnumActionResult.FAIL, st);
        }

        @Override
        public void addInformation(ItemStack st, @Nullable World w, List<String> tip, ITooltipFlag f) {
            tip.add(TextFormatting.GRAY + "Right-click a machine to grease its bearings.");
            tip.add(TextFormatting.GRAY + "Sneak-use with Grease in your inventory to refill.");
            tip.add(TextFormatting.GRAY + "Shots: " + TextFormatting.AQUA + (st.getMaxDamage() - st.getItemDamage()) + " / " + st.getMaxDamage());
        }
    }

    // ================================================================== status lamp
    public static final PropertyInteger STATUS = PropertyInteger.create("status", 0, 3);   // 0 no machine, 1 green, 2 amber, 3 red

    public static class LampBlock extends Block implements ITileEntityProvider {
        public static final PropertyDirection FACING = PropertyDirection.create("facing");
        public LampBlock() { super(Material.IRON, MapColor.YELLOW); this.setHardness(1F); this.setSoundType(SoundType.METAL); this.setLightOpacity(0); }
        @Override protected BlockStateContainer createBlockState() { return new BlockStateContainer(this, FACING, STATUS); }
        @Override public int getMetaFromState(IBlockState s) { return s.getValue(FACING).getIndex(); }
        @Override public IBlockState getStateFromMeta(int m) { return this.getDefaultState().withProperty(FACING, EnumFacing.getFront(m & 7)); }
        @Override public IBlockState getActualState(IBlockState s, IBlockAccess w, BlockPos pos) {
            TileEntity te = w.getTileEntity(pos);
            return s.withProperty(STATUS, te instanceof LampTE ? ((LampTE) te).status : 0);
        }
        @Nullable @Override public TileEntity createNewTileEntity(World w, int meta) { return new LampTE(); }
        @Override public boolean isOpaqueCube(IBlockState s) { return false; }
        @Override public boolean isFullCube(IBlockState s) { return false; }
        @Override public net.minecraft.util.BlockRenderLayer getBlockLayer() { return net.minecraft.util.BlockRenderLayer.CUTOUT; }
        @Override public int getLightValue(IBlockState s, IBlockAccess w, BlockPos pos) {
            TileEntity te = w.getTileEntity(pos);
            return te instanceof LampTE && ((LampTE) te).status > 0 ? 9 : 0;
        }

        @Override
        public IBlockState getStateForPlacement(World w, BlockPos pos, EnumFacing side, float hx, float hy, float hz, int meta, EntityLivingBase placer, EnumHand hand) {
            return this.getDefaultState().withProperty(FACING, side);
        }

        static final AxisAlignedBB[] BOX = new AxisAlignedBB[6];
        static {
            for (EnumFacing f : EnumFacing.VALUES) {
                double x0 = 5 / 16D, x1 = 11 / 16D, d = 6 / 16D;
                switch (f) {
                    case UP: BOX[f.getIndex()] = new AxisAlignedBB(x0, 0, x0, x1, d, x1); break;
                    case DOWN: BOX[f.getIndex()] = new AxisAlignedBB(x0, 1 - d, x0, x1, 1, x1); break;
                    case NORTH: BOX[f.getIndex()] = new AxisAlignedBB(x0, x0, 1 - d, x1, x1, 1); break;
                    case SOUTH: BOX[f.getIndex()] = new AxisAlignedBB(x0, x0, 0, x1, x1, d); break;
                    case WEST: BOX[f.getIndex()] = new AxisAlignedBB(1 - d, x0, x0, 1, x1, x1); break;
                    default: BOX[f.getIndex()] = new AxisAlignedBB(0, x0, x0, d, x1, x1);
                }
            }
        }
        @Override public AxisAlignedBB getBoundingBox(IBlockState s, IBlockAccess w, BlockPos p) { return BOX[s.getValue(FACING).getIndex()]; }

        @Override public boolean canProvidePower(IBlockState s) { return true; }
        @Override public int getWeakPower(IBlockState s, IBlockAccess w, BlockPos pos, EnumFacing side) {
            TileEntity te = w.getTileEntity(pos);
            if (!(te instanceof LampTE)) return 0;
            LampTE l = (LampTE) te;
            return l.status == 3 || l.status == 2 && l.mode == 0 ? 15 : 0;
        }

        @Override
        public boolean onBlockActivated(World w, BlockPos pos, IBlockState s, EntityPlayer p, EnumHand hand, EnumFacing side, float hx, float hy, float hz) {
            if (!(p.getHeldItem(hand).getItem() instanceof nl.melonstudios.create.item.ItemWrench)) return false;
            TileEntity te = w.getTileEntity(pos);
            if (!w.isRemote && te instanceof LampTE) {
                LampTE l = (LampTE) te; l.mode ^= 1; l.sync();
                Ws.say(w, pos, "Status Lamp signals on: " + (l.mode == 0 ? "warning or failure" : "failure only"));
                w.notifyNeighborsOfStateChange(pos, this, false);
            }
            return true;
        }

        @Override
        public void addInformation(ItemStack st, @Nullable World w, List<String> tip, ITooltipFlag f) {
            tip.add(TextFormatting.GRAY + "Put it on a machine: green running well, amber");
            tip.add(TextFormatting.GRAY + "warning (hot, worn, dry, overspeed), flashing red");
            tip.add(TextFormatting.GRAY + "seized. Redstone on warning - wire it to a clutch.");
        }
    }

    public static class LampTE extends Ws.SyncTE {
        public int status, mode;

        @Override
        public void tick() {
            if (this.world.isRemote || this.world.getTotalWorldTime() % 10 != 0) return;
            IBlockState me = this.world.getBlockState(this.pos);
            if (!(me.getBlock() instanceof LampBlock)) return;
            BlockPos m = this.pos.offset(me.getValue(LampBlock.FACING).getOpposite());
            St s = state(this.world, m);
            int st = s == null ? 0 : 1 + s.level();
            if (st != this.status) {
                this.status = st;
                this.sync();
                this.world.notifyNeighborsOfStateChange(this.pos, me.getBlock(), false);
                if (st == 3) this.world.playSound(null, this.pos, SoundEvents.BLOCK_NOTE_BELL, SoundCategory.BLOCKS, 0.8F, 0.5F);
            }
        }

        @Override void save(NBTTagCompound n) { n.setInteger("Status", this.status); n.setInteger("Mode", this.mode); }
        @Override void load(NBTTagCompound n) {
            int was = this.status; this.status = n.getInteger("Status"); this.mode = n.getInteger("Mode");
            if (this.world != null && this.world.isRemote && was != this.status) this.world.markBlockRangeForRenderUpdate(this.pos, this.pos);
        }
        @Override public boolean shouldRefresh(World w, BlockPos p, IBlockState a, IBlockState b) { return a.getBlock() != b.getBlock(); }
    }

    // ================================================================== auto-lubricator
    public static class LubeTE extends Mach.MTE {
        public final ItemStackHandler inv = new ItemStackHandler(1) {
            @Override public ItemStack insertItem(int s, ItemStack st, boolean sim) { return st.getItem() == GREASE ? super.insertItem(s, st, sim) : st; }
            @Override public int getSlotLimit(int s) { return 16; }
            @Override protected void onContentsChanged(int s) { LubeTE.this.sync(); }
        };
        /** grease units in the pump (1 Grease = 2 units = four machines from dry to half) */
        public float units;
        public int served, pumps;

        @Override
        public void tick() {
            super.tick();
            if (this.world.isRemote || this.rpm() == 0 || this.world.getTotalWorldTime() % 100 != 0) return;
            Data d = Data.of(this.world);
            int n = 0;
            for (Map.Entry<Long, St> e : d.map.entrySet()) {
                BlockPos p = BlockPos.fromLong(e.getKey());
                if (p.distanceSq(this.pos) > 4.5 * 4.5) continue;
                St s = e.getValue();
                if (s.grease >= 0.6F || s.failed) continue;
                if (this.units < 0.25F) {
                    if (this.inv.getStackInSlot(0).isEmpty()) break;
                    this.inv.extractItem(0, 1, false); this.units += 2;
                }
                float add = Math.min(1 - s.grease, this.units);
                s.grease += add; this.units -= add; n++;
            }
            if (n > 0) { this.served = n; this.pumps++; d.markDirty(); this.world.playSound(null, this.pos, SoundEvents.ENTITY_SLIME_SQUISH, SoundCategory.BLOCKS, 0.4F, 1.6F); this.sync(); }
        }

        @Override
        boolean click(EntityPlayer p, EnumHand hand, EnumFacing side) {
            if (this.world.isRemote) return true;
            ItemStack held = p.getHeldItem(hand);
            if (held.getItem() == GREASE) p.setHeldItem(hand, this.inv.insertItem(0, held, false));
            else if (held.isEmpty()) ItemHandlerHelper.giveItemToPlayer(p, this.inv.extractItem(0, 64, false));
            return true;
        }

        @Override void goggle(List<String> l) {
            l.add(TextFormatting.GRAY + "Auto-Lubricator");
            l.add(TextFormatting.GRAY + " Grease: " + TextFormatting.AQUA + this.inv.getStackInSlot(0).getCount() + " / 16" + TextFormatting.GRAY + " (+" + Math.round(this.units * 50) + "% in the pump)");
            l.add(TextFormatting.GRAY + " Last round: " + TextFormatting.AQUA + this.served + " machines greased");
            if (this.rpm() == 0) l.add(TextFormatting.DARK_GRAY + " Needs rotation to pump");
        }
        @Override List<ItemStack> drops() { return Collections.singletonList(this.inv.getStackInSlot(0)); }
        @Override int comparator() { return ItemHandlerHelper.calcRedstoneFromInventory(this.inv); }
        @Override public boolean hasCapability(Capability<?> c, @Nullable EnumFacing f) { return c == CapabilityItemHandler.ITEM_HANDLER_CAPABILITY || super.hasCapability(c, f); }
        @SuppressWarnings("unchecked")
        @Override public <T> T getCapability(Capability<T> c, @Nullable EnumFacing f) { return c == CapabilityItemHandler.ITEM_HANDLER_CAPABILITY ? (T) this.inv : super.getCapability(c, f); }
        @Override void save(NBTTagCompound n) { super.save(n); n.setTag("Inv", this.inv.serializeNBT()); n.setFloat("Units", this.units); n.setInteger("Served", this.served); n.setInteger("Pumps", this.pumps); }
        @Override void load(NBTTagCompound n) { super.load(n); this.inv.deserializeNBT(Ws.noSize(n.getCompoundTag("Inv"))); this.units = n.getFloat("Units"); this.served = n.getInteger("Served"); this.pumps = n.getInteger("Pumps"); }
    }
}
