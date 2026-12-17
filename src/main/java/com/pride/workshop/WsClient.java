package com.pride.workshop;

import net.minecraft.block.Block;
import net.minecraft.block.BlockColored;
import net.minecraft.block.BlockHorizontal;
import net.minecraft.block.state.IBlockState;
import net.minecraft.client.Minecraft;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.renderer.BufferBuilder;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.client.renderer.RenderHelper;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.block.model.IBakedModel;
import net.minecraft.client.renderer.block.model.ItemCameraTransforms;
import net.minecraft.client.renderer.block.model.ModelResourceLocation;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.renderer.tileentity.TileEntitySpecialRenderer;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.item.EnumDyeColor;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.EnumParticleTypes;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.world.World;
import net.minecraftforge.client.event.ColorHandlerEvent;
import net.minecraftforge.client.event.ModelRegistryEvent;
import net.minecraftforge.client.model.ModelLoader;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.fml.client.registry.ClientRegistry;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import nl.melonstudios.create.block.BlockKineticDirectionalBase;
import nl.melonstudios.create.block.BlockKineticHorizontalBase;
import nl.melonstudios.create.block.BlockKineticRotatedPillarBase;
import nl.melonstudios.create.init.BlockInit;
import nl.melonstudios.create.tesr.TESRKineticBase;
import nl.melonstudios.create.util.SubInteractionBox;
import org.lwjgl.opengl.GL11;

/** renderers, item models, particles, the punch card screen; Ponder scenes are in WsPonder */
public class WsClient extends Workshop.Proxy {
    @Override
    public void preInit() {
        MinecraftForge.EVENT_BUS.register(this);
        MinecraftForge.EVENT_BUS.register(new WsPonder());
        ClientRegistry.bindTileEntitySpecialRenderer(Gears.DiffTE.class, new DiffR());
        ClientRegistry.bindTileEntitySpecialRenderer(Gears.PlanetTE.class, new PlanetR());
        ClientRegistry.bindTileEntitySpecialRenderer(Bellows.BellowsTE.class, new BellowsR());
        ClientRegistry.bindTileEntitySpecialRenderer(Forge.HammerTE.class, new HammerR());
        ClientRegistry.bindTileEntitySpecialRenderer(Forge.AnvilTE.class, new AnvilR());
        ClientRegistry.bindTileEntitySpecialRenderer(Sieve.SieveTE.class, new SieveR());
        ClientRegistry.bindTileEntitySpecialRenderer(Pottery.WheelTE.class, new WheelR());
        ClientRegistry.bindTileEntitySpecialRenderer(ClockTower.MovementTE.class, new ClockR());
        ClientRegistry.bindTileEntitySpecialRenderer(Sprayer.SprayerTE.class, new SprayerR());
        ClientRegistry.bindTileEntitySpecialRenderer(Loom.LoomTE.class, new LoomR());
        ClientRegistry.bindTileEntitySpecialRenderer(Loom.RugTE.class, new RugR());
        ClientRegistry.bindTileEntitySpecialRenderer(Meters.DynoTE.class, new DynoR());
        ClientRegistry.bindTileEntitySpecialRenderer(Meters.FlowTE.class, new FlowR());
        EngClient.register(); DriveClient.register(); ShopClient.register(); SenseClient.register();
        net.minecraftforge.client.ClientCommandHandler.instance.registerCommand(new WsPonder.Command());
        net.minecraftforge.client.ClientCommandHandler.instance.registerCommand(new WsPonder.Info());
    }

    @Override public void openCard(EnumHand hand) { Minecraft.getMinecraft().displayGuiScreen(new CardScreen(hand)); }
    @Override public void engSync(java.util.List<long[]> rows) { Minecraft mc = Minecraft.getMinecraft(); mc.addScheduledTask(() -> Eng.clientSync(mc.world, rows)); }

    @SubscribeEvent
    public void models(ModelRegistryEvent e) {
        for (Item i : Workshop.ITEMS) {
            if (i == Workshop.GREENWARE) {
                for (int m = 0; m < Pottery.SHAPES.length; m++) ModelLoader.setCustomModelResourceLocation(i, m, new ModelResourceLocation(Workshop.MODID + ":greenware_" + m, "inventory"));
            } else if (i == Item.getItemFromBlock(Workshop.PAINTED_VASE)) {
                for (int m = 0; m < 16; m++) ModelLoader.setCustomModelResourceLocation(i, m, new ModelResourceLocation(i.getRegistryName(), "inventory"));
            } else if (Workshop.META_MODELS.containsKey(i)) {
                String[] ms = Workshop.META_MODELS.get(i);
                for (int m = 0; m < ms.length; m++) ModelLoader.setCustomModelResourceLocation(i, m, new ModelResourceLocation(Workshop.MODID + ":" + ms[m], "inventory"));
            } else ModelLoader.setCustomModelResourceLocation(i, 0, new ModelResourceLocation(i.getRegistryName(), "inventory"));
        }
    }

    @SubscribeEvent
    public void blockColours(ColorHandlerEvent.Block e) {
        e.getBlockColors().registerBlockColorHandler((s, w, p, tint) -> tint == 0 ? s.getValue(BlockColored.COLOR).getColorValue() : -1, Workshop.PAINTED_VASE);
    }

    @SubscribeEvent
    public void itemColours(ColorHandlerEvent.Item e) {
        e.getItemColors().registerItemColorHandler((st, tint) -> tint == 0 ? EnumDyeColor.byMetadata(st.getMetadata()).getColorValue() : -1, Workshop.PAINTED_VASE);
        e.getItemColors().registerItemColorHandler((st, tint) -> Pottery.isDry(st) ? 0xE8DCCB : 0xFFFFFF, Workshop.GREENWARE);
        e.getItemColors().registerItemColorHandler((st, tint) -> st.hasTagCompound() ? EnumDyeColor.byMetadata(st.getTagCompound().getInteger(tint == 0 ? "A" : "B") & 15).getColorValue() : -1, Workshop.RUG);
    }

    // ================================================================== particles
    @Override
    public void fx(World w, int kind, double x, double y, double z, double a, double b, double c) {
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.gameSettings.particleSetting == 2) return;
        java.util.Random r = w.rand;
        switch (kind) {
            case Fx.AIR: for (int i = 0; i < 3; i++) add(new P(w, x, y, z, a + (r.nextFloat() - .5) * .03, b + (r.nextFloat() - .5) * .03, c + (r.nextFloat() - .5) * .03, 0xF2F2F2, .35F, 4 + r.nextInt(4), 14, 0, .6F)); break;
            case Fx.SPARK: { P p = new P(w, x, y, z, a, b, c, r.nextBoolean() ? 0xFFD27A : 0xFF9A30, 1F, -1, 10 + r.nextInt(8), .9F, .35F); p.glow = true; add(p); break; }
            case Fx.STEAM: for (int i = 0; i < 3; i++) add(new P(w, x + (r.nextFloat() - .5) * .4, y, z + (r.nextFloat() - .5) * .4, (r.nextFloat() - .5) * .04, b + r.nextFloat() * .03, (r.nextFloat() - .5) * .04, 0xFFFFFF, .7F, 0, 30 + r.nextInt(10), -.02F, 2.2F)); break;
            case Fx.SNOW: add(new P(w, x, y, z, a, b, c, 0xFFFFFF, .95F, 7, 30 + r.nextInt(20), .05F, .4F)); w.spawnParticle(EnumParticleTypes.SNOW_SHOVEL, x, y, z, a, b, c); break;
            case Fx.DYE: { int rgb = (int) c; for (int i = 0; i < 2; i++) add(new P(w, x, y, z, a + (r.nextFloat() - .5) * .06, b + (r.nextFloat() - .5) * .06, (r.nextFloat() - .5) * .06, rgb, .8F, 2 + r.nextInt(3), 16 + r.nextInt(8), .15F, .7F)); break; }
            case Fx.HEAT: add(new P(w, x, y, z, a, b, c, 0xFFE2B0, .22F, 3 + r.nextInt(3), 24, -.03F, .9F)); break;
            case Fx.CLAY: w.spawnParticle(EnumParticleTypes.ITEM_CRACK, x + (r.nextFloat() - .5) * .4, y, z + (r.nextFloat() - .5) * .4, (r.nextFloat() - .5) * .15, .05, (r.nextFloat() - .5) * .15, Item.getIdFromItem(Items.CLAY_BALL)); break;
            case Fx.DUST: {
                Block bl = Block.getBlockFromItem(Item.getItemById((int) a));
                if (bl != Blocks.AIR) w.spawnParticle(EnumParticleTypes.BLOCK_DUST, x + (r.nextFloat() - .5) * .6, y, z + (r.nextFloat() - .5) * .6, 0, -.05, 0, Block.getStateId(bl.getStateFromMeta((int) b)));
                break;
            }
            default:
        }
    }

    static void add(Particle p) { Minecraft.getMinecraft().effectRenderer.addEffect(p); }

    /** one configurable particle on the vanilla sheet: sprite -1 = firework spark, 0..7 = generic puffs (7 smallest) */
    static final class P extends Particle {
        boolean glow;
        final float grow;
        final int baseSprite;
        P(World w, double x, double y, double z, double mx, double my, double mz, int rgb, float alpha, int sprite, int life, float gravity, float scale) {
            super(w, x, y, z, 0, 0, 0);
            this.motionX = mx; this.motionY = my; this.motionZ = mz;
            this.setRBGColorF((rgb >> 16 & 255) / 255F, (rgb >> 8 & 255) / 255F, (rgb & 255) / 255F);
            this.setAlphaF(alpha);
            this.particleMaxAge = life;
            this.particleGravity = gravity;
            this.particleScale *= scale;
            this.grow = sprite == 0 ? 1.03F : 1F;
            this.baseSprite = sprite;
            this.setParticleTextureIndex(sprite < 0 ? 160 : 7 - MathHelper.clamp(sprite, 0, 7));
            this.canCollide = sprite != 0;
        }
        @Override
        public void onUpdate() {
            super.onUpdate();
            this.particleScale *= this.grow;
            if (this.baseSprite < 0) this.setParticleTextureIndex(160 + Math.min(7, this.particleAge * 8 / Math.max(1, this.particleMaxAge)));
            if (this.baseSprite == 0) this.setAlphaF(Math.max(0, this.particleAlpha - 0.02F));
            this.motionX *= 0.92; this.motionZ *= 0.92;
        }
        @Override public int getBrightnessForRender(float pt) { return this.glow ? 0xF000F0 : super.getBrightnessForRender(pt); }
    }

    // ================================================================== helpers
    static IBakedModel model(IBlockState s) { return Minecraft.getMinecraft().getBlockRendererDispatcher().getModelForState(s); }

    /** rotate a north-authored model (front = -z) to face f, about the block centre (call with origin at the block corner) */
    static void orient(EnumFacing f) {
        GlStateManager.translate(0.5, 0.5, 0.5);
        if (f == EnumFacing.UP) GlStateManager.rotate(90, 1, 0, 0);
        else if (f == EnumFacing.DOWN) GlStateManager.rotate(-90, 1, 0, 0);
        else GlStateManager.rotate(-f.getHorizontalAngle() + 180, 0, 1, 0);
        GlStateManager.translate(-0.5, -0.5, -0.5);
    }

    static void item(ItemStack st, float scale) {
        GlStateManager.pushMatrix();
        GlStateManager.scale(scale, scale, scale);
        RenderHelper.enableStandardItemLighting();
        Minecraft.getMinecraft().getRenderItem().renderItem(st, ItemCameraTransforms.TransformType.FIXED);
        RenderHelper.disableStandardItemLighting();
        GlStateManager.popMatrix();
    }

    static EnumFacing facing(IBlockState s, net.minecraft.block.properties.PropertyDirection p, EnumFacing def) { return s.getPropertyKeys().contains(p) ? s.getValue(p) : def; }

    /** kinetic renderer with a RenderPart drawer */
    abstract static class KR<T extends nl.melonstudios.create.tileentity.TileEntityKinetic> extends TESRKineticBase<T> {
        void part(int p) { IBlockState s = Workshop.RenderPart.of(p); this.renderBakedModel(1F, model(s), s); }
        float time(float pt) { return this.getAdjustedTime(pt); }
        void boxes(T te) {
            if (te instanceof nl.melonstudios.create.tileentity.marker.ITileEntityWithSubInteractions && this.mc.objectMouseOver != null)
                SubInteractionBox.renderPotentialInteractionBoxes(this.mc.objectMouseOver, (nl.melonstudios.create.tileentity.TileEntityKinetic & nl.melonstudios.create.tileentity.marker.ITileEntityWithSubInteractions) te);
        }
    }

    // ================================================================== gears
    static final class DiffR extends KR<Gears.DiffTE> {
        @Override
        protected void render(Gears.DiffTE te, float pt, float alpha) {
            EnumFacing out = facing(te.getState(), BlockKineticDirectionalBase.FACING, EnumFacing.UP);
            this.spinHalfShaft(te, te.getSpeed(), out, pt);
            EnumFacing a = te.inSide(false), b = te.inSide(true);
            this.spinHalfShaft(te, te.a, a, pt);
            this.spinHalfShaft(te, te.b, b, pt);
            // the cage turns with the output; its side gears (models: spider + side gears, authored with the output up)
            GlStateManager.pushMatrix();
            GlStateManager.translate(0.5, 0.5, 0.5);
            if (out == EnumFacing.DOWN) GlStateManager.rotate(180, 1, 0, 0);
            else if (out != EnumFacing.UP) { GlStateManager.rotate(-out.getHorizontalAngle() + 180, 0, 1, 0); GlStateManager.rotate(-90, 1, 0, 0); }
            float ang = this.calculateAngle(te, out.getAxis(), pt, te.getSpeed() * (out.getAxisDirection() == EnumFacing.AxisDirection.POSITIVE ? 1 : -1));
            GlStateManager.rotate(ang, 0, 1, 0);
            GlStateManager.translate(-0.5, -0.5, -0.5);
            this.part(Workshop.RenderPart.DIFF_CAGE);
            GlStateManager.popMatrix();
        }
    }

    static final class PlanetR extends KR<Gears.PlanetTE> {
        @Override
        protected void render(Gears.PlanetTE te, float pt, float alpha) {
            IBlockState s = te.getState();
            if (!s.getPropertyKeys().contains(BlockKineticRotatedPillarBase.AXIS)) return;
            EnumFacing.Axis ax = s.getValue(BlockKineticRotatedPillarBase.AXIS);
            for (EnumFacing.AxisDirection ad : EnumFacing.AxisDirection.values()) {
                EnumFacing f = EnumFacing.getFacingFromAxis(ad, ax);
                float m = te.hasSource() && te.getSourceFacing() != null && f != te.getSourceFacing() ? te.getRotationSpeedModifier(f) : 1;
                this.spinHalfShaft(te, te.getSpeed() * m, f, pt);
            }
            // planet carrier in the window, turning at the carrier speed
            GlStateManager.pushMatrix();
            GlStateManager.translate(0.5, 0.5, 0.5);
            if (ax == EnumFacing.Axis.X) GlStateManager.rotate(90, 0, 0, 1);
            else if (ax == EnumFacing.Axis.Z) GlStateManager.rotate(90, 1, 0, 0);
            float carrier = te.applied == 1 ? 1 : te.held == 2 ? 0 : te.applied;
            GlStateManager.rotate(this.calculateAngle(te, ax, pt, te.getSpeed() * carrier), 0, 1, 0);
            GlStateManager.translate(-0.5, -0.5, -0.5);
            this.part(Workshop.RenderPart.PLANETS);
            GlStateManager.popMatrix();
        }
    }

    // ================================================================== bellows
    static final class BellowsR extends KR<Bellows.BellowsTE> {
        @Override
        protected void render(Bellows.BellowsTE te, float pt, float alpha) {
            EnumFacing f = facing(te.getState(), BlockKineticHorizontalBase.FACING, EnumFacing.NORTH);
            this.spinHalfShaft(te, te.getSpeed(), f.getOpposite(), pt);
            float ph = te.prevPhase + (te.phase - te.prevPhase) * pt;
            float open = 0.5F + 0.5F * MathHelper.cos(ph * (float) Math.PI * 2);   // 1 = full of air, 0 = squeezed
            GlStateManager.pushMatrix();
            orient(f);
            // leather folds: hinged at the nozzle end (z = 3/16), squashed in height
            GlStateManager.pushMatrix();
            GlStateManager.translate(0, 4 / 16F, 0);
            GlStateManager.scale(1, 0.25F + 0.75F * open, 1);
            GlStateManager.translate(0, -4 / 16F, 0);
            this.part(Workshop.RenderPart.BELLOWS_LEATHER);
            GlStateManager.popMatrix();
            // top board pivots at the nozzle end
            GlStateManager.translate(0, 5 / 16F, 3 / 16F);
            GlStateManager.rotate(-14 * (1 - open), 1, 0, 0);
            GlStateManager.translate(0, -5 / 16F, -3 / 16F);
            GlStateManager.translate(0, 6 / 16F * open, 0);
            this.part(Workshop.RenderPart.BELLOWS_BOARD);
            GlStateManager.popMatrix();
        }
    }

    // ================================================================== drop forge
    /** ram drop from the housing to the anvil top (anvil 2 below, 12/16 high; the ram's bottom sits at 2/16 when raised) */
    static final float DROP = 2 / 16F + 1 + 4 / 16F;

    static float ramOffset(float r) {
        if (r < 0.55F) return 0;
        if (r < Forge.HammerTE.STRIKE) { float t = (r - 0.55F) / (Forge.HammerTE.STRIKE - 0.55F); return -DROP * t * t; }   // falling, accelerating
        float t = (r - Forge.HammerTE.STRIKE) / (1 - Forge.HammerTE.STRIKE);
        return -DROP * (1 - t);                                                                                             // lifted back up
    }

    static final class HammerR extends KR<Forge.HammerTE> {
        @Override public boolean isGlobalRenderer(Forge.HammerTE te) { return true; }
        @Override
        protected void render(Forge.HammerTE te, float pt, float alpha) {
            EnumFacing f = facing(te.getState(), BlockKineticHorizontalBase.FACING, EnumFacing.NORTH);
            this.spinShaft(te, pt, f.getAxis());
            float r = te.ram < te.prevRam ? te.ram : te.prevRam + (te.ram - te.prevRam) * pt;
            if (r == 0 && te.ram == 0) r = 0;
            GlStateManager.pushMatrix();
            GlStateManager.translate(0, ramOffset(r), 0);
            orient(f);
            this.part(Workshop.RenderPart.RAM);
            GlStateManager.popMatrix();
        }
        void glRotateAxis(float ang, EnumFacing f) {
            GlStateManager.translate(0.5, 0.5, 0.5);
            GlStateManager.rotate(ang, f.getAxis() == EnumFacing.Axis.X ? 1 : 0, 0, f.getAxis() == EnumFacing.Axis.Z ? 1 : 0);
            GlStateManager.translate(-0.5, -0.5, -0.5);
        }
    }

    static final class AnvilR extends TileEntitySpecialRenderer<Forge.AnvilTE> {
        @Override
        public void render(Forge.AnvilTE te, double x, double y, double z, float pt, int ds, float alpha) {
            ItemStack work = te.inv.getStackInSlot(0), out = te.inv.getStackInSlot(1);
            float heat = te.prevHeat + (te.heat - te.prevHeat) * pt;
            GlStateManager.pushMatrix();
            GlStateManager.translate(x + 0.5, y + 12 / 16F + 0.03, z + 0.5);
            if (!work.isEmpty()) {
                GlStateManager.pushMatrix();
                GlStateManager.rotate(90, 1, 0, 0);
                float glow = MathHelper.clamp((heat - 300) / 700F, 0, 1);
                if (glow > 0) OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit, 240, 240);
                for (int i = 0; i < Math.min(3, work.getCount()); i++) {
                    GlStateManager.pushMatrix();
                    GlStateManager.translate(0, (i - 1) * 0.08, -i * 0.03);
                    GlStateManager.color(1, 1 - glow * 0.45F, 1 - glow * 0.8F, 1);
                    item(work, 0.45F);
                    GlStateManager.popMatrix();
                }
                GlStateManager.color(1, 1, 1, 1);
                GlStateManager.popMatrix();
            }
            if (!out.isEmpty()) {
                GlStateManager.translate(0.28, 0, 0.28);
                GlStateManager.rotate(90, 1, 0, 0);
                GlStateManager.rotate(35, 0, 0, 1);
                item(out, 0.35F);
            }
            GlStateManager.popMatrix();
            if (Minecraft.getMinecraft().objectMouseOver != null && te.getPos().equals(Minecraft.getMinecraft().objectMouseOver.getBlockPos())) {
                GlStateManager.pushMatrix();
                GlStateManager.translate(x, y, z);
                SubInteractionBox.renderPotentialInteractionBoxes(Minecraft.getMinecraft().objectMouseOver, te);
                label(Forge.DIES[te.die], 0.5, 1.15, 0.5);
                GlStateManager.popMatrix();
            }
        }
    }

    /** a small floating label (value box text, like Create's) */
    static void label(String s, double x, double y, double z) {
        if (!SubInteractionBox.Helper.basicScrollRequirements(Minecraft.getMinecraft().player.getHeldItemMainhand(), Minecraft.getMinecraft().player.isSneaking())) return;
        Minecraft mc = Minecraft.getMinecraft();
        GlStateManager.pushMatrix();
        GlStateManager.translate(x, y, z);
        GlStateManager.rotate(-mc.getRenderManager().playerViewY, 0, 1, 0);
        GlStateManager.rotate(mc.getRenderManager().playerViewX, 1, 0, 0);
        GlStateManager.scale(-0.02F, -0.02F, 0.02F);
        GlStateManager.disableLighting();
        OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit, 240, 240);
        int w = mc.fontRenderer.getStringWidth(s);
        net.minecraft.client.gui.Gui.drawRect(-w / 2 - 3, -2, w / 2 + 3, 10, 0xC0201A18);
        mc.fontRenderer.drawString(s, -w / 2, 0, 0xF0D9A0);
        GlStateManager.enableLighting();
        GlStateManager.popMatrix();
    }

    // ================================================================== sieve
    static final class SieveR extends KR<Sieve.SieveTE> {
        @Override
        protected void render(Sieve.SieveTE te, float pt, float alpha) {
            EnumFacing f = facing(te.getState(), BlockKineticHorizontalBase.FACING, EnumFacing.NORTH);
            this.spinShaft(te, pt, f.getAxis());
            boolean busy = te.getSpeed() != 0 && !te.inv.getStackInSlot(0).isEmpty() && !te.mesh.getStackInSlot(0).isEmpty();
            float shake = busy ? MathHelper.sin(this.time(pt) * 0.02F * Math.min(256, Math.abs(te.getSpeed()))) * 1.2F / 16F : 0;
            EnumFacing side = f.rotateY();
            GlStateManager.pushMatrix();
            GlStateManager.translate(side.getFrontOffsetX() * shake, 0, side.getFrontOffsetZ() * shake);
            if (!te.mesh.getStackInSlot(0).isEmpty()) { GlStateManager.pushMatrix(); orient(f); this.part(Workshop.RenderPart.MESH); GlStateManager.popMatrix(); }
            ItemStack in = te.inv.getStackInSlot(0);
            if (!in.isEmpty()) {
                GlStateManager.translate(0.5, 11.5 / 16F, 0.5);
                GlStateManager.rotate(90, 1, 0, 0);
                for (int i = 0; i < Math.min(4, (in.getCount() + 15) / 16); i++) {
                    GlStateManager.pushMatrix();
                    GlStateManager.translate((i % 2 - .5) * .3, (i / 2 - .5) * .3, -i * 0.02);
                    item(in, 0.4F);
                    GlStateManager.popMatrix();
                }
                this.rebindTex();
            }
            GlStateManager.popMatrix();
        }
    }

    // ================================================================== potter's wheel
    static final class WheelR extends KR<Pottery.WheelTE> {
        @Override
        protected void render(Pottery.WheelTE te, float pt, float alpha) {
            float ang = this.calculateAngle(te, EnumFacing.Axis.Y, pt, te.getSpeed());
            GlStateManager.pushMatrix();
            GlStateManager.translate(0.5, 0, 0.5);
            GlStateManager.rotate(ang, 0, 1, 0);
            GlStateManager.translate(-0.5, 0, -0.5);
            this.part(Workshop.RenderPart.WHEEL_DISC);
            GlStateManager.popMatrix();
            ItemStack clay = te.inv.getStackInSlot(0);
            float p = te.prevProgress + (te.progress - te.prevProgress) * pt;
            if (!clay.isEmpty() && clay.getCount() >= Pottery.CLAY[te.shape]) {
                GlStateManager.pushMatrix();
                GlStateManager.translate(0.5, 13 / 16F, 0.5);
                GlStateManager.rotate(ang, 0, 1, 0);
                float k = p / Pottery.WheelTE.WORK;
                if (k > 0.05F) { GlStateManager.translate(0, 0.18F + k * 0.05F, 0); GlStateManager.scale(0.7F + 0.3F * k, 0.4F + 0.6F * k, 0.7F + 0.3F * k); item(te.product(), 0.55F); }
                else { GlStateManager.translate(0, 0.1, 0); item(new ItemStack(Items.CLAY_BALL), 0.5F); }
                GlStateManager.popMatrix();
            }
            ItemStack out = te.inv.getStackInSlot(1);
            if (!out.isEmpty()) {
                GlStateManager.pushMatrix();
                GlStateManager.translate(0.2, 13 / 16F + 0.15, 0.2);
                item(out, 0.35F);
                GlStateManager.popMatrix();
            }
            this.rebindTex();
            if (this.mc.objectMouseOver != null && te.getPos().equals(this.mc.objectMouseOver.getBlockPos())) {
                this.boxes(te);
                label(Pottery.SHAPES[te.shape], 0.5, 1.35, 0.5);
                this.rebindTex();
            }
        }
    }

    // ================================================================== clock
    static TextureAtlasSprite sprite(String name) { return Minecraft.getMinecraft().getTextureMapBlocks().getAtlasSprite(name); }

    /** textured box in the current frame, flat-shaded per face */
    static void box(BufferBuilder b, TextureAtlasSprite t, double x0, double y0, double z0, double x1, double y1, double z1, float shade) {
        double u0 = t.getMinU(), v0 = t.getMinV(), u1 = t.getInterpolatedU(8), v1 = t.getInterpolatedV(8);
        float[] sh = {shade, shade * 0.8F, shade * 0.6F};
        quad(b, t, x0, y0, z0, x1, y0, z0, x1, y1, z0, x0, y1, z0, u0, v0, u1, v1, sh[0]);   // -z (front)
        quad(b, t, x1, y0, z1, x0, y0, z1, x0, y1, z1, x1, y1, z1, u0, v0, u1, v1, sh[2]);   // +z
        quad(b, t, x0, y1, z0, x1, y1, z0, x1, y1, z1, x0, y1, z1, u0, v0, u1, v1, sh[1]);   // top
        quad(b, t, x0, y0, z1, x1, y0, z1, x1, y0, z0, x0, y0, z0, u0, v0, u1, v1, sh[2]);   // bottom
        quad(b, t, x0, y0, z1, x0, y0, z0, x0, y1, z0, x0, y1, z1, u0, v0, u1, v1, sh[1]);   // -x
        quad(b, t, x1, y0, z0, x1, y0, z1, x1, y1, z1, x1, y1, z0, u0, v0, u1, v1, sh[1]);   // +x
    }

    static void quad(BufferBuilder b, TextureAtlasSprite t, double ax, double ay, double az, double bx, double by, double bz, double cx, double cy, double cz, double dx, double dy, double dz,
                     double u0, double v0, double u1, double v1, float s) {
        b.pos(ax, ay, az).tex(u0, v1).color(s, s, s, 1F).endVertex();
        b.pos(bx, by, bz).tex(u1, v1).color(s, s, s, 1F).endVertex();
        b.pos(cx, cy, cz).tex(u1, v0).color(s, s, s, 1F).endVertex();
        b.pos(dx, dy, dz).tex(u0, v0).color(s, s, s, 1F).endVertex();
    }

    static final class ClockR extends KR<ClockTower.MovementTE> {
        @Override public boolean isGlobalRenderer(ClockTower.MovementTE te) { return true; }
        @Override
        protected void render(ClockTower.MovementTE te, float pt, float alpha) {
            EnumFacing f = facing(te.getState(), BlockKineticHorizontalBase.FACING, EnumFacing.NORTH);
            this.spinHalfShaft(te, te.getSpeed(), f.getOpposite(), pt);
            int n = te.size;
            if (n == 0) return;
            float h = te.prevShown + ClockTower.MovementTE.diff(te.shown, te.prevShown) * pt;
            if (ClockTower.MovementTE.diff(te.shown, te.prevShown) > 12) h = te.shown;
            float R = n / 2F - 0.12F;
            TextureAtlasSprite brass = sprite("create:block/brass_block"), iron = sprite("minecraft:blocks/iron_block"), dark = sprite("create:block/andesite_casing");
            int light = te.getWorld().getCombinedLight(te.centre().offset(f), 0);
            GlStateManager.pushMatrix();
            GlStateManager.translate(f.getFrontOffsetX(), 0, f.getFrontOffsetZ());
            orient(f);
            GlStateManager.translate(0.5, 0.5, -0.003);            // dial centre on the front face (north-authored: front = -z)
            OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit, light & 0xFFFF, light >> 16);
            GlStateManager.disableLighting();
            GlStateManager.disableCull();
            Tessellator tess = Tessellator.getInstance();
            BufferBuilder b = tess.getBuffer();
            b.begin(GL11.GL_QUADS, DefaultVertexFormats.POSITION_TEX_COLOR);
            // brass rim (ring of short boxes) and the hour marks
            int seg = 12 * Math.max(2, n);
            for (int i = 0; i < seg; i++) {
                double a0 = i * Math.PI * 2 / seg, a1 = (i + 1) * Math.PI * 2 / seg, am = (a0 + a1) / 2, len = R * (a1 - a0) / 2 + 0.01;
                GlStateManager.pushMatrix();
                rimSeg(b, brass, am, R, len, 0.06 + 0.02 * n);
                GlStateManager.popMatrix();
            }
            for (int i = 0; i < 12; i++) {
                double a = i * Math.PI / 6, w = (i % 3 == 0 ? 0.05 : 0.025) * Math.max(1, n * 0.6), l0 = R * (i % 3 == 0 ? 0.72 : 0.8), l1 = R * 0.9;
                hand(b, i % 3 == 0 ? brass : iron, a, l0, l1, w, 0.012);
            }
            // hands: hour (short, wide, iron), minute (long, slim, iron), brass cap
            double hourA = (h % 12) / 12 * Math.PI * 2, minA = (h - (int) h) * Math.PI * 2;
            hand(b, dark, hourA, -R * 0.12, R * 0.55, 0.07 * Math.max(1, n * 0.55), 0.03);
            hand(b, dark, minA, -R * 0.15, R * 0.86, 0.045 * Math.max(1, n * 0.55), 0.045);
            box(b, brass, -0.06 * n - 0.04, -0.06 * n - 0.04, -0.06, 0.06 * n + 0.04, 0.06 * n + 0.04, 0, 1F);
            tess.draw();
            GlStateManager.enableCull();
            GlStateManager.enableLighting();
            GlStateManager.popMatrix();
            this.rebindTex();
        }

        /** a box along the angle a (clockwise from 12 as the viewer sees it: right = -x in the north-authored frame) */
        static void hand(BufferBuilder b, TextureAtlasSprite t, double a, double from, double to, double w, double depth) {
            double dx = -Math.sin(a), dy = Math.cos(a), px = -dy, py = dx;
            double[][] c = {{dx * from + px * w, dy * from + py * w}, {dx * to + px * w * 0.6, dy * to + py * w * 0.6}, {dx * to - px * w * 0.6, dy * to - py * w * 0.6}, {dx * from - px * w, dy * from - py * w}};
            double z0 = -depth, u0 = t.getMinU(), v0 = t.getMinV(), u1 = t.getInterpolatedU(6), v1 = t.getInterpolatedV(6);
            // front, then the four edges
            quad(b, t, c[0][0], c[0][1], z0, c[3][0], c[3][1], z0, c[2][0], c[2][1], z0, c[1][0], c[1][1], z0, u0, v0, u1, v1, 1F);
            for (int i = 0; i < 4; i++) {
                double[] p = c[i], q = c[(i + 1) % 4];
                quad(b, t, p[0], p[1], 0, q[0], q[1], 0, q[0], q[1], z0, p[0], p[1], z0, u0, v0, u1, v1, 0.65F);
            }
        }

        static void rimSeg(BufferBuilder b, TextureAtlasSprite t, double a, double R, double halfLen, double thick) {
            double dx = -Math.sin(a), dy = Math.cos(a), px = -dy, py = dx;
            double r0 = R - thick, r1 = R;
            double[][] c = {{dx * r0 + px * halfLen, dy * r0 + py * halfLen}, {dx * r1 + px * halfLen, dy * r1 + py * halfLen}, {dx * r1 - px * halfLen, dy * r1 - py * halfLen}, {dx * r0 - px * halfLen, dy * r0 - py * halfLen}};
            double z0 = -0.05, u0 = t.getMinU(), v0 = t.getMinV(), u1 = t.getInterpolatedU(4), v1 = t.getInterpolatedV(4);
            quad(b, t, c[0][0], c[0][1], z0, c[3][0], c[3][1], z0, c[2][0], c[2][1], z0, c[1][0], c[1][1], z0, u0, v0, u1, v1, 1F);
            quad(b, t, c[1][0], c[1][1], 0, c[2][0], c[2][1], 0, c[2][0], c[2][1], z0, c[1][0], c[1][1], z0, u0, v0, u1, v1, 0.7F);
        }
    }

    // ================================================================== sprayer
    static final class SprayerR extends KR<Sprayer.SprayerTE> {
        @Override
        protected void render(Sprayer.SprayerTE te, float pt, float alpha) {
            EnumFacing f = facing(te.getState(), BlockKineticDirectionalBase.FACING, EnumFacing.DOWN);
            this.spinHalfShaft(te, te.getSpeed(), f.getOpposite(), pt);
            // compressor piston pumping beside the canister
            float k = te.getSpeed() == 0 ? 0 : MathHelper.sin(this.time(pt) * 0.03F * Math.min(256, Math.abs(te.getSpeed()))) * 1.5F / 16F;
            GlStateManager.pushMatrix();
            orient(f);
            GlStateManager.translate(0, 0, -k);
            this.part(Workshop.RenderPart.ROD);
            GlStateManager.popMatrix();
        }
    }

    // ================================================================== loom
    static final class LoomR extends KR<Loom.LoomTE> {
        @Override
        protected void render(Loom.LoomTE te, float pt, float alpha) {
            EnumFacing f = facing(te.getState(), BlockKineticHorizontalBase.FACING, EnumFacing.NORTH);
            this.spinHalfShaft(te, te.getSpeed(), f.getOpposite(), pt);
            boolean on = te.getSpeed() != 0 && te.current() != null;
            float p = te.prevProgress + (te.progress - te.prevProgress) * pt;
            float beat = on ? (p % 20) / 20F : 0;             // one pick per 20 work
            float shed = MathHelper.sin(beat * (float) Math.PI * 2) * 1.5F / 16F;
            float shuttle = on ? MathHelper.sin(beat * (float) Math.PI) * 5 / 16F * ((int) (p / 20) % 2 == 0 ? 1 : -1) : 0;
            GlStateManager.pushMatrix();
            orient(f);
            GlStateManager.pushMatrix(); GlStateManager.translate(0, shed, 0); this.part(Workshop.RenderPart.HEDDLE); GlStateManager.popMatrix();
            GlStateManager.pushMatrix(); GlStateManager.translate(0, -shed, 0); GlStateManager.translate(0, 0, 2 / 16F); this.part(Workshop.RenderPart.HEDDLE); GlStateManager.popMatrix();
            GlStateManager.pushMatrix(); GlStateManager.translate(shuttle, 0, 0); this.part(Workshop.RenderPart.SHUTTLE); GlStateManager.popMatrix();
            // cloth beam at the front rolls up the cloth
            GlStateManager.pushMatrix();
            GlStateManager.translate(0.5, 9 / 16F, 2 / 16F);
            GlStateManager.rotate(on ? -p * 3 : 0, 1, 0, 0);
            GlStateManager.translate(-0.5, -9 / 16F, -2 / 16F);
            this.part(Workshop.RenderPart.BEAM);
            GlStateManager.popMatrix();
            GlStateManager.popMatrix();
            // the cloth on the breast beam, woven so far, in the card's pattern
            ItemStack warp = te.inv.getStackInSlot(0), weft = te.inv.getStackInSlot(1), card = te.inv.getStackInSlot(2);
            if (!on) return;
            int ca = Loom.woolColour(warp), cb = Loom.woolColour(weft);
            int rgbA = ca >= 0 ? EnumDyeColor.byMetadata(ca).getColorValue() : 0xF0EDE4, rgbB = cb >= 0 ? EnumDyeColor.byMetadata(cb).getColorValue() : rgbA;
            long pat = card.isEmpty() ? 0x55AA55AA55AA55AAL : Loom.Card.pattern(card);
            int rows = Math.max(1, Math.min(8, (int) (p / Loom.WORK * 8) + 1));
            GlStateManager.pushMatrix();
            orient(f);
            TextureAtlasSprite wool = sprite("minecraft:blocks/wool_colored_white");
            Tessellator tess = Tessellator.getInstance();
            BufferBuilder b = tess.getBuffer();
            GlStateManager.disableLighting();
            b.begin(GL11.GL_QUADS, DefaultVertexFormats.POSITION_TEX_COLOR);
            double x0 = 3 / 16D, w = 10 / 16D / 8, y = 9.6 / 16D, z0 = 3 / 16D, d = 5 / 16D / 8;
            for (int r = 0; r < rows; r++) for (int c = 0; c < 8; c++) {
                int rgb = (pat >>> (r * 8 + c) & 1) != 0 ? rgbB : rgbA;
                float R = (rgb >> 16 & 255) / 255F, G = (rgb >> 8 & 255) / 255F, B = (rgb & 255) / 255F;
                double xa = x0 + c * w, za = z0 + r * d;
                b.pos(xa, y, za).tex(wool.getInterpolatedU(c * 2), wool.getInterpolatedV(r * 2)).color(R, G, B, 1F).endVertex();
                b.pos(xa, y, za + d).tex(wool.getInterpolatedU(c * 2), wool.getInterpolatedV(r * 2 + 2)).color(R, G, B, 1F).endVertex();
                b.pos(xa + w, y, za + d).tex(wool.getInterpolatedU(c * 2 + 2), wool.getInterpolatedV(r * 2 + 2)).color(R, G, B, 1F).endVertex();
                b.pos(xa + w, y, za).tex(wool.getInterpolatedU(c * 2 + 2), wool.getInterpolatedV(r * 2)).color(R, G, B, 1F).endVertex();
            }
            tess.draw();
            GlStateManager.enableLighting();
            GlStateManager.popMatrix();
        }
    }

    /** patterned rug: 8 x 8 cells of the two wools, wool texture */
    static final class RugR extends TileEntitySpecialRenderer<Loom.RugTE> {
        @Override
        public void render(Loom.RugTE te, double x, double y, double z, float pt, int ds, float alpha) {
            TextureAtlasSprite wool = sprite("minecraft:blocks/wool_colored_white");
            this.bindTexture(net.minecraft.client.renderer.texture.TextureMap.LOCATION_BLOCKS_TEXTURE);
            int light = te.getWorld().getCombinedLight(te.getPos(), 0);
            OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit, light & 0xFFFF, light >> 16);
            GlStateManager.pushMatrix();
            GlStateManager.translate(x, y, z);
            GlStateManager.disableLighting();
            Tessellator tess = Tessellator.getInstance();
            BufferBuilder b = tess.getBuffer();
            b.begin(GL11.GL_QUADS, DefaultVertexFormats.POSITION_TEX_COLOR);
            int ra = EnumDyeColor.byMetadata(te.a).getColorValue(), rb = EnumDyeColor.byMetadata(te.b).getColorValue();
            double yy = 1 / 16D + 0.002;
            for (int r = 0; r < 8; r++) for (int c = 0; c < 8; c++) {
                int rgb = (te.pattern >>> (r * 8 + c) & 1) != 0 ? rb : ra;
                float R = (rgb >> 16 & 255) / 255F * 0.95F, G = (rgb >> 8 & 255) / 255F * 0.95F, B = (rgb & 255) / 255F * 0.95F;
                double x0 = c / 8D, z0 = r / 8D;
                b.pos(x0, yy, z0).tex(wool.getInterpolatedU(c * 2), wool.getInterpolatedV(r * 2)).color(R, G, B, 1F).endVertex();
                b.pos(x0, yy, z0 + .125).tex(wool.getInterpolatedU(c * 2), wool.getInterpolatedV(r * 2 + 2)).color(R, G, B, 1F).endVertex();
                b.pos(x0 + .125, yy, z0 + .125).tex(wool.getInterpolatedU(c * 2 + 2), wool.getInterpolatedV(r * 2 + 2)).color(R, G, B, 1F).endVertex();
                b.pos(x0 + .125, yy, z0).tex(wool.getInterpolatedU(c * 2 + 2), wool.getInterpolatedV(r * 2)).color(R, G, B, 1F).endVertex();
            }
            tess.draw();
            GlStateManager.enableLighting();
            GlStateManager.popMatrix();
        }
    }

    // ================================================================== meters
    static final class DynoR extends KR<Meters.DynoTE> {
        @Override public boolean isGlobalRenderer(Meters.DynoTE te) { return true; }
        @Override
        protected void render(Meters.DynoTE te, float pt, float alpha) {
            IBlockState s = te.getState();
            if (!s.getPropertyKeys().contains(BlockKineticRotatedPillarBase.AXIS)) return;
            EnumFacing.Axis ax = s.getValue(BlockKineticRotatedPillarBase.AXIS);
            this.spinShaft(te, pt, ax);
            float nd = te.prevNeedle + (te.needle - te.prevNeedle) * pt;
            // a needle on each dial face (the faces around the shaft)
            for (EnumFacing f : EnumFacing.VALUES) {
                if (f.getAxis() == ax || f.getAxis() == EnumFacing.Axis.Y && ax != EnumFacing.Axis.Y) continue;
                GlStateManager.pushMatrix();
                orient(f);
                GlStateManager.translate(0.5, 0.5 - 2 / 16F, 0);
                GlStateManager.rotate(90 - nd * 180, 0, 0, 1);
                GlStateManager.translate(-0.5, -0.5, 0);
                this.part(Workshop.RenderPart.NEEDLE);
                GlStateManager.popMatrix();
            }
            this.boxes(te);
            graph(te.hist, te.getPos(), "LOAD SU", te.getWorld());
            this.rebindTex();
        }
    }

    static final class FlowR extends TileEntitySpecialRenderer<Meters.FlowTE> {
        @Override public boolean isGlobalRenderer(Meters.FlowTE te) { return true; }
        @Override
        public void render(Meters.FlowTE te, double x, double y, double z, float pt, int ds, float alpha) {
            Minecraft mc = Minecraft.getMinecraft();
            IBlockState s = te.getWorld().getBlockState(te.getPos());
            if (!(s.getBlock() instanceof Meters.FlowBlock)) return;
            EnumFacing.Axis ax = s.getValue(nl.melonstudios.create.block.fluid.BlockAxisPipe.AXIS);
            GlStateManager.pushMatrix();
            GlStateManager.translate(x, y, z);
            // counter window on both sides across the pipe: the rate
            String v = te.rate == 0 ? "0.0" : String.format("%.1f", te.rate);
            for (EnumFacing f : EnumFacing.HORIZONTALS) {
                if (f.getAxis() == ax) continue;
                GlStateManager.pushMatrix();
                orient(f);
                GlStateManager.translate(0.5, 0.5 + 2.2 / 16F, -0.005 - 3 / 16F);
                GlStateManager.scale(-0.011F, -0.011F, 0.011F);
                GlStateManager.disableLighting();
                OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit, 240, 240);
                mc.fontRenderer.drawString(v, -mc.fontRenderer.getStringWidth(v) / 2, -4, te.rate > 0 ? 0xFFB040 : 0x704810);
                GlStateManager.enableLighting();
                GlStateManager.popMatrix();
            }
            this.bindTexture(net.minecraft.client.renderer.texture.TextureMap.LOCATION_BLOCKS_TEXTURE);
            graph(te.hist, te.getPos(), "FLOW MB/T", te.getWorld());
            GlStateManager.popMatrix();
        }
    }

    /**
     * History graph over the display board a meter's Display Link targets: across the whole row (and the board rows
     * below it), Create display-board colours. Drawn from the meter's renderer (origin = meter block corner).
     */
    static void graph(Meters.History h, BlockPos meter, String title, World w) {
        if (h.mode != 1 || h.board == null) return;
        IBlockState s = w.getBlockState(h.board);
        if (s.getBlock() != BlockInit.DISPLAY_BOARD) return;
        EnumFacing facing = s.getValue(BlockHorizontal.FACING), right = facing.getOpposite().rotateY();
        BlockPos left = h.board;
        for (int i = 0; i < 32 && same(w, left.offset(right.getOpposite()), facing); i++) left = left.offset(right.getOpposite());
        int len = 0; while (len < 32 && same(w, left.offset(right, len), facing)) len++;
        int rows = 1; while (rows < 4 && same(w, left.down(rows), facing)) rows++;
        final float U = 96;
        float W = len * U, H = rows * U;
        GlStateManager.pushMatrix();
        GlStateManager.translate(left.getX() - meter.getX(), left.getY() - meter.getY(), left.getZ() - meter.getZ());
        // the board renderer's frame: x along the reading direction, y down, z towards the viewer
        GlStateManager.translate(0.5, 0.5, 0.5);
        GlStateManager.rotate(-facing.getHorizontalAngle() + 180, 0, 1, 0);
        GlStateManager.translate(-0.5, 0.5, -0.5 + 3 / 16.0 - 0.006);
        GlStateManager.scale(1 / U, -1 / U, 1 / U);
        GlStateManager.rotate(180, 0, 1, 0);
        GlStateManager.translate(-U, 0, 0);
        GlStateManager.disableLighting();
        GlStateManager.disableCull();
        GlStateManager.disableTexture2D();
        OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit, 240, 240);
        Tessellator tess = Tessellator.getInstance();
        BufferBuilder b = tess.getBuffer();
        b.begin(GL11.GL_QUADS, DefaultVertexFormats.POSITION_COLOR);
        rect(b, 2, 2, W - 2, H - 2, 0.3F, 0x1C1A18);
        float top = 16, bottom = H - 8, l = 8, r = W - 8;
        for (int g = 1; g < 4; g++) { float gy = bottom - (bottom - top) * g / 4; rect(b, l, gy - 0.5F, r, gy + 0.5F, 0.32F, 0x3A332B); }
        float max = Math.max(1, h.max()) * 1.1F;
        float bw = (r - l) / Meters.SAMPLES;
        for (int i = 0; i < h.count; i++) {
            float v = h.get(i), x0 = r - (h.count - i) * bw;
            float y0 = bottom - (bottom - top) * Math.min(1, v / max);
            boolean last = i == h.count - 1;
            rect(b, x0 + 0.3F, y0, x0 + bw - 0.3F, bottom, 0.34F, last ? 0xFFD27A : 0xE8A33C);
        }
        rect(b, l, bottom, r, bottom + 1, 0.35F, 0xD3C6BA);
        tess.draw();
        GlStateManager.enableTexture2D();
        net.minecraft.client.gui.FontRenderer font = Minecraft.getMinecraft().fontRenderer;
        GlStateManager.pushMatrix();
        GlStateManager.translate(l, 5, 0.4F);
        GlStateManager.scale(0.9F, 0.9F, 1);
        font.drawString(title + "  " + Meters.si(h.last()) + "   PEAK " + Meters.si(h.max()) + "   " + Meters.History.span(h.period), 0, 0, 0xD3C6BA, false);
        GlStateManager.popMatrix();
        GlStateManager.enableCull();
        GlStateManager.enableLighting();
        GlStateManager.popMatrix();
    }

    static boolean same(World w, BlockPos p, EnumFacing f) {
        IBlockState s = w.getBlockState(p);
        return s.getBlock() == BlockInit.DISPLAY_BOARD && s.getValue(BlockHorizontal.FACING) == f;
    }

    static void rect(BufferBuilder b, float x0, float y0, float x1, float y1, float z, int rgb) {
        int r = rgb >> 16 & 255, g = rgb >> 8 & 255, bl = rgb & 255;
        b.pos(x0, y0, z).color(r, g, bl, 255).endVertex();
        b.pos(x0, y1, z).color(r, g, bl, 255).endVertex();
        b.pos(x1, y1, z).color(r, g, bl, 255).endVertex();
        b.pos(x1, y0, z).color(r, g, bl, 255).endVertex();
    }
}
