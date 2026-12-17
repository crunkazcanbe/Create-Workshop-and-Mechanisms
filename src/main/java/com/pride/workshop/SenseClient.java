package com.pride.workshop;

import net.minecraft.block.state.IBlockState;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.GuiTextField;
import net.minecraft.client.renderer.BufferBuilder;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.block.model.IBakedModel;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.renderer.texture.TextureMap;
import net.minecraft.client.renderer.tileentity.TileEntitySpecialRenderer;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3i;
import net.minecraft.util.text.TextFormatting;
import net.minecraftforge.fml.client.registry.ClientRegistry;
import nl.melonstudios.create.block.BlockKineticDirectionalBase;
import nl.melonstudios.create.block.BlockKineticRotatedPillarBase;
import nl.melonstudios.create.gui.style.CreateGui;
import nl.melonstudios.create.gui.style.ScrollInput;
import nl.melonstudios.create.tileentity.marker.ITileEntityWithSubInteractions;
import nl.melonstudios.create.util.SubInteractionBox;
import org.lwjgl.input.Keyboard;
import org.lwjgl.input.Mouse;
import org.lwjgl.opengl.GL11;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** client side of the Sense module: renderers, the sequencer and CNC screens */
final class SenseClient {
    private SenseClient() { }

    static void register() {
        ClientRegistry.bindTileEntitySpecialRenderer(Sense.GaugeTE.class, new GaugeR());
        ClientRegistry.bindTileEntitySpecialRenderer(Sense.TachoTE.class, new TachoR());
        ClientRegistry.bindTileEntitySpecialRenderer(Sense.ProbeTE.class, new ProbeR());
        ClientRegistry.bindTileEntitySpecialRenderer(Sense.PosTE.class, new PosR());
        ClientRegistry.bindTileEntitySpecialRenderer(Sense.LoadTE.class, new LoadR());
        ClientRegistry.bindTileEntitySpecialRenderer(Sense.SeqTE.class, new SeqR());
        ClientRegistry.bindTileEntitySpecialRenderer(Sense.GateTE.class, new GateR());
        ClientRegistry.bindTileEntitySpecialRenderer(Cnc.MillTE.class, new MillR());
        ClientRegistry.bindTileEntitySpecialRenderer(Cnc.MilledTE.class, new MilledR());
        Sense.openSeq = t -> Minecraft.getMinecraft().displayGuiScreen(new SeqScreen(t));
        Cnc.openMill = t -> Minecraft.getMinecraft().displayGuiScreen(new MillScreen(t));
    }

    // ================================================================== helpers
    /** draw one of our moving parts at the current origin (block corner) */
    static void part(int p) {
        IBlockState s = Sense.PARTS.of(p);
        IBakedModel m = WsClient.model(s);
        Minecraft.getMinecraft().getTextureManager().bindTexture(TextureMap.LOCATION_BLOCKS_TEXTURE);
        for (EnumFacing f : EnumFacing.VALUES) quads(m.getQuads(s, f, 0));
        quads(m.getQuads(s, null, 0));
    }

    static void quads(List<BakedQuad> qs) {
        if (qs.isEmpty()) return;
        BufferBuilder b = Tessellator.getInstance().getBuffer();
        b.begin(GL11.GL_QUADS, DefaultVertexFormats.ITEM);
        for (BakedQuad q : qs) {
            b.addVertexData(q.getVertexData());
            b.putColorRGB_F4(1, 1, 1);
            Vec3i n = q.getFace().getDirectionVec();
            b.putNormal(n.getX(), n.getY(), n.getZ());
        }
        Tessellator.getInstance().draw();
    }

    /** value boxes + label when looking at the block (wrench in hand) */
    static <T extends TileEntity & ITileEntityWithSubInteractions> void valueBoxes(T te, String label, double ly) {
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.objectMouseOver == null || !te.getPos().equals(mc.objectMouseOver.getBlockPos())) return;
        SubInteractionBox.renderPotentialInteractionBoxes(mc.objectMouseOver, te);
        if (!label.isEmpty()) WsClient.label(label, 0.5, ly, 0.5);
        mc.getTextureManager().bindTexture(TextureMap.LOCATION_BLOCKS_TEXTURE);
    }

    /** a needle on a dial: pivot at (0.5, cy) on the face plane z (north-authored frame), value 0..1 sweeps 180 degrees */
    static void needle(float v, float cy, float z) {
        GlStateManager.pushMatrix();
        GlStateManager.translate(0.5, cy, z);
        GlStateManager.rotate(90 - v * 180, 0, 0, 1);
        GlStateManager.translate(-0.5, -0.5, 0);
        part(Sense.P_NEEDLE);
        GlStateManager.popMatrix();
    }

    static float lerp(float a, float b, float pt) { return a + (b - a) * pt; }

    // ================================================================== renderers
    static final class GaugeR extends TileEntitySpecialRenderer<Sense.GaugeTE> {
        @Override
        public void render(Sense.GaugeTE te, double x, double y, double z, float pt, int ds, float alpha) {
            IBlockState s = te.getWorld().getBlockState(te.getPos());
            if (!(s.getBlock() instanceof Sense.GaugeBlock)) return;
            EnumFacing.Axis ax = s.getValue(nl.melonstudios.create.block.fluid.BlockAxisPipe.AXIS);
            GlStateManager.pushMatrix();
            GlStateManager.translate(x, y, z);
            float v = lerp(te.prevNeedle, te.needle, pt);
            for (EnumFacing f : EnumFacing.HORIZONTALS) {
                if (f.getAxis() == ax) continue;
                GlStateManager.pushMatrix();
                WsClient.orient(f);
                needle(v, 7.5F / 16F, 3 / 16F);
                GlStateManager.popMatrix();
            }
            valueBoxes(te, "Above " + te.threshold + " bar", 1.2);
            GlStateManager.popMatrix();
        }
    }

    static final class TachoR extends WsClient.KR<Sense.TachoTE> {
        @Override
        protected void render(Sense.TachoTE te, float pt, float alpha) {
            IBlockState s = te.getState();
            if (!s.getPropertyKeys().contains(BlockKineticRotatedPillarBase.AXIS)) return;
            EnumFacing.Axis ax = s.getValue(BlockKineticRotatedPillarBase.AXIS);
            this.spinShaft(te, pt, ax);
            float v = lerp(te.prevNeedle, te.needle, pt);
            for (EnumFacing f : EnumFacing.VALUES) {
                if (f.getAxis() == ax || f.getAxis() == EnumFacing.Axis.Y && ax != EnumFacing.Axis.Y) continue;
                GlStateManager.pushMatrix();
                WsClient.orient(f);
                needle(v, 6F / 16F, 0);
                GlStateManager.popMatrix();
            }
            this.rebindTex();
            valueBoxes(te, te.label(), 1.2);
        }
    }

    static final class ProbeR extends TileEntitySpecialRenderer<Sense.ProbeTE> {
        @Override
        public void render(Sense.ProbeTE te, double x, double y, double z, float pt, int ds, float alpha) {
            GlStateManager.pushMatrix();
            GlStateManager.translate(x, y, z);
            GlStateManager.pushMatrix();
            WsClient.orient(te.facing());
            // the mercury column in the glass tube on top of the stem: 0..1 of the full scale
            float k = MathHelper.clamp(lerp(te.prevShown, te.shown, pt) / te.full, 0.03F, 1);
            GlStateManager.translate(0, 10 / 16F, 0);
            GlStateManager.scale(1, k, 1);
            GlStateManager.translate(0, -10 / 16F, 0);
            part(Sense.P_MERCURY);
            GlStateManager.popMatrix();
            valueBoxes(te, te.full + " °C full", 1.2);
            GlStateManager.popMatrix();
        }
    }

    static final class PosR extends TileEntitySpecialRenderer<Sense.PosTE> {
        @Override public boolean isGlobalRenderer(Sense.PosTE te) { return true; }
        @Override
        public void render(Sense.PosTE te, double x, double y, double z, float pt, int ds, float alpha) {
            GlStateManager.pushMatrix();
            GlStateManager.translate(x, y, z);
            // the beam: a thin red bar from the lens to what it sees (dim to full range when nothing is there)
            EnumFacing f = te.facing();
            float len = te.dist < 0 ? te.range : te.dist;
            GlStateManager.pushMatrix();
            WsClient.orient(f);
            GlStateManager.disableTexture2D();
            GlStateManager.disableLighting();
            GlStateManager.enableBlend();
            GlStateManager.blendFunc(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE);
            GlStateManager.depthMask(false);
            OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit, 240, 240);
            BufferBuilder b = Tessellator.getInstance().getBuffer();
            b.begin(GL11.GL_QUADS, DefaultVertexFormats.POSITION_COLOR);
            float a = te.dist < 0 ? 0.12F : 0.45F, w = 0.6F / 16F;
            double z0 = 0, z1 = -len;
            for (int i = 0; i < 2; i++) {
                double dx = i == 0 ? w : 0, dy = i == 0 ? 0 : w;
                b.pos(0.5 - dx, 0.5 - dy, z0).color(1F, 0.15F, 0.1F, a).endVertex();
                b.pos(0.5 + dx, 0.5 + dy, z0).color(1F, 0.15F, 0.1F, a).endVertex();
                b.pos(0.5 + dx, 0.5 + dy, z1).color(1F, 0.15F, 0.1F, a * 0.6F).endVertex();
                b.pos(0.5 - dx, 0.5 - dy, z1).color(1F, 0.15F, 0.1F, a * 0.6F).endVertex();
            }
            GlStateManager.disableCull();
            Tessellator.getInstance().draw();
            GlStateManager.enableCull();
            GlStateManager.depthMask(true);
            GlStateManager.disableBlend();
            GlStateManager.enableLighting();
            GlStateManager.enableTexture2D();
            GlStateManager.popMatrix();
            valueBoxes(te, te.range + " blocks", 1.2);
            GlStateManager.popMatrix();
        }
    }

    static final class LoadR extends TileEntitySpecialRenderer<Sense.LoadTE> {
        @Override
        public void render(Sense.LoadTE te, double x, double y, double z, float pt, int ds, float alpha) {
            GlStateManager.pushMatrix();
            GlStateManager.translate(x, y - lerp(te.prevPress, te.press, pt) * 1.5F / 16F, z);
            part(Sense.P_PLATE);
            GlStateManager.translate(0, lerp(te.prevPress, te.press, pt) * 1.5F / 16F, 0);
            valueBoxes(te, te.capacity + " kg", 0.8);
            GlStateManager.popMatrix();
        }
    }

    static final class SeqR extends WsClient.KR<Sense.SeqTE> {
        @Override
        protected void render(Sense.SeqTE te, float pt, float alpha) {
            this.spinHalfShaft(te, te.getSpeed(), EnumFacing.DOWN, pt);
            GlStateManager.pushMatrix();
            WsClient.orient(te.front());
            // peg drum across the window, turning while it counts
            GlStateManager.translate(0, 8 / 16F, 7 / 16F);
            GlStateManager.rotate(lerp(te.prevDrum, te.drum, pt), 1, 0, 0);
            GlStateManager.translate(0, -8 / 16F, -7 / 16F);
            this.renderBakedModel(1F, WsClient.model(Sense.PARTS.of(Sense.P_DRUM)), Sense.PARTS.of(Sense.P_DRUM));
            GlStateManager.popMatrix();
            String l = te.step < 0 ? "Idle" : "Step " + (te.step + 1) + "/" + te.count;
            valueBoxes(te, l, 1.25);
        }
    }

    static final class GateR extends WsClient.KR<Sense.GateTE> {
        @Override
        protected void render(Sense.GateTE te, float pt, float alpha) {
            EnumFacing out = WsClient.facing(te.getState(), BlockKineticDirectionalBase.FACING, EnumFacing.UP);
            this.spinHalfShaft(te, te.getSpeed(), out, pt);
            this.spinHalfShaft(te, te.a, te.inSide(false), pt);
            this.spinHalfShaft(te, te.b, te.inSide(true), pt);
            // the output gear set turns with the output (authored with the output up, like the differential cage)
            GlStateManager.pushMatrix();
            GlStateManager.translate(0.5, 0.5, 0.5);
            if (out == EnumFacing.DOWN) GlStateManager.rotate(180, 1, 0, 0);
            else if (out != EnumFacing.UP) { GlStateManager.rotate(-out.getHorizontalAngle() + 180, 0, 1, 0); GlStateManager.rotate(-90, 1, 0, 0); }
            GlStateManager.rotate(this.calculateAngle(te, out.getAxis(), pt, te.getSpeed() * (out.getAxisDirection() == EnumFacing.AxisDirection.POSITIVE ? 1 : -1)), 0, 1, 0);
            GlStateManager.translate(-0.5, -0.5, -0.5);
            this.renderBakedModel(1F, WsClient.model(Sense.PARTS.of(Sense.P_GATE)), Sense.PARTS.of(Sense.P_GATE));
            GlStateManager.popMatrix();
            Minecraft mc = Minecraft.getMinecraft();
            if (mc.objectMouseOver != null && te.getPos().equals(mc.objectMouseOver.getBlockPos())) WsClient.label(Sense.GATES[te.mode], 0.5, 1.25, 0.5);
            this.rebindTex();
        }
    }

    static final class MillR extends WsClient.KR<Cnc.MillTE> {
        @Override
        protected void render(Cnc.MillTE te, float pt, float alpha) {
            EnumFacing f = te.front();
            this.spinHalfShaft(te, te.getSpeed(), f.getOpposite(), pt);
            ItemStack work = te.inv.getStackInSlot(0);
            float prog = te.busy() ? lerp(te.prevProgress, te.progress, pt) : 0;
            int cell = te.busy() ? te.cell(prog) : -1;
            // gantry position over the bed (north-authored: x across, z along), parked at the back when idle
            float u = 0.5F, v = 13 / 16F, cut = 0;
            if (cell >= 0) {
                int r = cell / 8, c = cell % 8;
                u = 1 - ((c + 0.5F) / 8F * 10 / 16F + 3 / 16F);
                v = 1 - ((r + 0.5F) / 8F * 10 / 16F + 3 / 16F);
                cut = te.depth[cell] / 16F;
            }
            GlStateManager.pushMatrix();
            WsClient.orient(f);
            if (!work.isEmpty()) {
                GlStateManager.pushMatrix();
                GlStateManager.translate(0.5, 4 / 16F + 0.15, 0.5);
                WsClient.item(work, 0.55F);
                GlStateManager.popMatrix();
                this.rebindTex();
            }
            GlStateManager.pushMatrix();
            GlStateManager.translate(0, 0, v - 0.5F);
            this.part(Sense.P_GANTRY);
            GlStateManager.translate(u - 0.5F, -cut - (cell >= 0 ? 0.05F * (1 + MathHelper.sin(this.time(pt) * 0.4F)) / 2 : 0), 0);
            GlStateManager.translate(0.5, 0, 0.5);
            GlStateManager.rotate(this.calculateAngle(te, EnumFacing.Axis.Y, pt, Math.abs(te.getSpeed()) * 4), 0, 1, 0);
            GlStateManager.translate(-0.5, 0, -0.5);
            this.part(Sense.P_SPINDLE);
            GlStateManager.popMatrix();
            GlStateManager.popMatrix();
        }
        void part(int p) { IBlockState s = Sense.PARTS.of(p); this.renderBakedModel(1F, WsClient.model(s), s); }
    }

    /** milled block: 8 x 8 columns of the material, each cut down by its depth (a quarter block per step) */
    static final class MilledR extends TileEntitySpecialRenderer<Cnc.MilledTE> {
        @Override
        public void render(Cnc.MilledTE te, double x, double y, double z, float pt, int ds, float alpha) {
            Minecraft mc = Minecraft.getMinecraft();
            TextureAtlasSprite t = mc.getBlockRendererDispatcher().getBlockModelShapes().getTexture(te.material());
            this.bindTexture(TextureMap.LOCATION_BLOCKS_TEXTURE);
            int light = te.getWorld().getCombinedLight(te.getPos(), 0);
            OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit, light & 0xFFFF, light >> 16);
            GlStateManager.pushMatrix();
            GlStateManager.translate(x, y, z);
            GlStateManager.disableLighting();
            BufferBuilder b = Tessellator.getInstance().getBuffer();
            b.begin(GL11.GL_QUADS, DefaultVertexFormats.POSITION_TEX_COLOR);
            carve(b, t, te.depth);
            Tessellator.getInstance().draw();
            GlStateManager.enableLighting();
            GlStateManager.popMatrix();
        }
    }

    static int h(byte[] d, int r, int c) { return r < 0 || r > 7 || c < 0 || c > 7 ? -1 : 16 - d[r * 8 + c] * 4; }

    /** the carved geometry: tops, and the side walls where a column stands above its neighbour (row 0 = north, col 0 = west) */
    static void carve(BufferBuilder b, TextureAtlasSprite t, byte[] d) {
        for (int r = 0; r < 8; r++) for (int c = 0; c < 8; c++) {
            int top = h(d, r, c);
            double x0 = c / 8D, x1 = (c + 1) / 8D, z0 = r / 8D, z1 = (r + 1) / 8D, y1 = top / 16D;
            double u0 = t.getInterpolatedU(c * 2), u1 = t.getInterpolatedU(c * 2 + 2), v0 = t.getInterpolatedV(r * 2), v1 = t.getInterpolatedV(r * 2 + 2);
            v(b, x0, y1, z0, u0, v0, 1); v(b, x0, y1, z1, u0, v1, 1); v(b, x1, y1, z1, u1, v1, 1); v(b, x1, y1, z0, u1, v0, 1);   // top
            v(b, x0, 0, z1, u0, v1, .5F); v(b, x0, 0, z0, u0, v0, .5F); v(b, x1, 0, z0, u1, v0, .5F); v(b, x1, 0, z1, u1, v1, .5F); // bottom
            // walls towards each side, from the neighbour's top (or 0 at the block edge) up to ours
            int[][] nb = {{r - 1, c, 0}, {r + 1, c, 1}, {r, c - 1, 2}, {r, c + 1, 3}};
            for (int[] n : nb) {
                int lo = Math.max(0, h(d, n[0], n[1]));
                if (lo >= top) continue;
                double ylo = lo / 16D;
                double vt = t.getInterpolatedV(16 - top), vb = t.getInterpolatedV(16 - lo);
                switch (n[2]) {
                    case 0: v(b, x1, ylo, z0, u1, vb, .8F); v(b, x0, ylo, z0, u0, vb, .8F); v(b, x0, y1, z0, u0, vt, .8F); v(b, x1, y1, z0, u1, vt, .8F); break;
                    case 1: v(b, x0, ylo, z1, u0, vb, .8F); v(b, x1, ylo, z1, u1, vb, .8F); v(b, x1, y1, z1, u1, vt, .8F); v(b, x0, y1, z1, u0, vt, .8F); break;
                    case 2: { double a0 = t.getInterpolatedU(r * 2), a1 = t.getInterpolatedU(r * 2 + 2);
                        v(b, x0, ylo, z0, a0, vb, .6F); v(b, x0, ylo, z1, a1, vb, .6F); v(b, x0, y1, z1, a1, vt, .6F); v(b, x0, y1, z0, a0, vt, .6F); break; }
                    default: { double a0 = t.getInterpolatedU(r * 2), a1 = t.getInterpolatedU(r * 2 + 2);
                        v(b, x1, ylo, z1, a1, vb, .6F); v(b, x1, ylo, z0, a0, vb, .6F); v(b, x1, y1, z0, a0, vt, .6F); v(b, x1, y1, z1, a1, vt, .6F); }
                }
            }
        }
    }

    static void v(BufferBuilder b, double x, double y, double z, double u, double v, float s) { b.pos(x, y, z).tex(u, v).color(s, s, s, 1F).endVertex(); }

    // ================================================================== screens
    static void click() { Minecraft.getMinecraft().getSoundHandler().playSound(net.minecraft.client.audio.PositionedSoundRecord.getMasterRecord(net.minecraft.init.SoundEvents.UI_BUTTON_CLICK, 1.6F)); }

    static boolean in(int mx, int my, int x, int y, int w, int h) { return mx >= x && my >= y && mx < x + w && my < y + h; }

    /** Create icon button (grey, blue on hover) with a tooltip */
    static boolean iconButton(GuiScreen s, int icon, int x, int y, int mx, int my, String tip) {
        boolean hov = in(mx, my, x, y, 18, 18);
        CreateGui.button(hov ? (Mouse.isButtonDown(0) ? 2 : 1) : 0, x, y);
        CreateGui.icon(icon, x + 1, y + 1);
        return hov;
    }

    static String ticks(int t) { return t < 20 ? t + "t" : (t % 20 == 0 ? t / 20 + "s" : String.format("%.1fs", t / 20F)); }

    /**
     * Programmable Sequencer screen, Create style: a brass-framed program sheet with 8 step rows; per row the step
     * number, four lamps (Front, Left, Right, Top - click to toggle) and a duration scroll input; below: number of
     * steps, loop / one-run mode, confirm. The block is drawn big beside the window like Create's screens.
     */
    static final class SeqScreen extends GuiScreen {
        static final ResourceLocation BG = new ResourceLocation(Workshop.MODID, "textures/gui/sequencer_program.png");
        static final int W = 200, H = 200, ROW = 17, TOP = 26;
        final Sense.SeqTE te;
        final int[] mask = new int[Sense.STEPS], ticks = new int[Sense.STEPS];
        int count; boolean loop;
        final List<ScrollInput> inputs = new ArrayList<>();
        int left, top;
        boolean sent;

        SeqScreen(Sense.SeqTE te) {
            this.te = te;
            System.arraycopy(te.mask, 0, this.mask, 0, Sense.STEPS);
            System.arraycopy(te.ticks, 0, this.ticks, 0, Sense.STEPS);
            this.count = te.count; this.loop = te.loop;
        }

        @Override
        public void initGui() {
            this.left = (this.width - W) / 2 - 20; this.top = (this.height - H) / 2;
            this.inputs.clear();
            for (int r = 0; r < Sense.STEPS; r++) {
                final int row = r;
                this.inputs.add(new ScrollInput(this.left + 120, this.top + TOP + r * ROW, 44, 15).range(2, 1200).titled("Duration (at 16 RPM)").shiftStep(20)
                        .stepFunction(sgn -> { int v = this.ticks[row] - (sgn < 0 ? 1 : 0); boolean big = Math.abs(sgn) > 1; return v < 20 ? (big ? 10 : 2) : v < 100 ? (big ? 20 : 5) : (big ? 100 : 20); })
                        .setState(this.ticks[r]).calling(v -> this.ticks[row] = v));
            }
            this.inputs.add(new ScrollInput(this.left + 52, this.top + H - 30, 26, 18).range(1, Sense.STEPS).titled("Steps in use").setState(this.count).calling(v -> this.count = v));
        }

        @Override public boolean doesGuiPauseGame() { return false; }
        @Override public void onGuiClosed() { this.send(); }

        void send() {
            if (this.sent) return;
            this.sent = true;
            NBTTagCompound t = new NBTTagCompound();
            t.setIntArray("Mask", this.mask); t.setIntArray("Ticks", this.ticks); t.setInteger("Count", this.count); t.setBoolean("Loop", this.loop);
            Workshop.NET.sendToServer(new Mach.ConfigMsg(this.te.getPos(), t));
        }

        @Override
        public void drawScreen(int mx, int my, float pt) {
            this.drawDefaultBackground();
            int x = this.left, y = this.top;
            CreateGui.blit(BG, x, y, 0, 0, W, H);
            String title = "Programmable Sequencer";
            this.fontRenderer.drawString(title, x + W / 2 - this.fontRenderer.getStringWidth(title) / 2, y + 6, CreateGui.TITLE);
            for (int i = 0; i < 4; i++) this.fontRenderer.drawString(Sense.CHANNELS[i].substring(0, 1), x + 40 + i * 18, y + TOP - 9, CreateGui.TITLE_GREY);
            this.fontRenderer.drawString("Time", x + 130, y + TOP - 9, CreateGui.TITLE_GREY);
            int playing = this.te.step;
            for (int r = 0; r < Sense.STEPS; r++) {
                int ry = y + TOP + r * ROW;
                boolean used = r < this.count;
                if (r == playing) drawRect(x + 8, ry - 1, x + W - 8, ry + 15, 0x40FFD27A);
                this.fontRenderer.drawString(String.valueOf(r + 1), x + 16, ry + 4, used ? 0x3A2A18 : 0xA89878);
                for (int i = 0; i < 4; i++) {
                    boolean on = (this.mask[r] >> i & 1) != 0;
                    CreateGui.blit(BG, x + 38 + i * 18, ry + 1, on ? 214 : 200, 0, 13, 13);
                }
                ScrollInput in = this.inputs.get(r);
                CreateGui.blit(BG, in.x, in.y, 200, 16, 44, 15);
                String t = ticks(this.ticks[r]);
                this.fontRenderer.drawStringWithShadow(t, in.x + 22 - this.fontRenderer.getStringWidth(t) / 2, in.y + 4, used ? CreateGui.LABEL : 0x9A9A9A);
            }
            ScrollInput cnt = this.inputs.get(Sense.STEPS);
            CreateGui.blit(BG, cnt.x, cnt.y, 200, 32, 26, 18);
            this.fontRenderer.drawStringWithShadow(String.valueOf(this.count), cnt.x + 13 - this.fontRenderer.getStringWidth(String.valueOf(this.count)) / 2, cnt.y + 5, CreateGui.LABEL);
            this.fontRenderer.drawString("Steps", x + 16, y + H - 25, CreateGui.TITLE_GREY);
            int mbx = x + 92, by = y + H - 30, cbx = x + W - 30;
            boolean hm = iconButton(this, this.loop ? CreateGui.I_CYCLE : CreateGui.I_PLAY, mbx, by, mx, my, "");
            this.fontRenderer.drawString(this.loop ? "Loop" : "Run per pulse", mbx + 22, by + 5, CreateGui.TITLE_GREY);
            boolean hc = iconButton(this, CreateGui.I_CONFIRM, cbx, by, mx, my, "Confirm");
            CreateGui.bigItem(new ItemStack(Sense.SEQUENCER), x + W + 6, y + H - 70, 4F);
            for (ScrollInput in : this.inputs) if (in.isHovered(mx, my)) { drawRect(in.x, in.y, in.x + in.w, in.y + 1, 0x60FFFFFF); CreateGui.tooltip(this, in.tooltip(), mx, my); }
            for (int r = 0; r < Sense.STEPS; r++) for (int i = 0; i < 4; i++)
                if (in(mx, my, x + 38 + i * 18, y + TOP + r * ROW + 1, 13, 13)) CreateGui.tooltip(this, Collections.singletonList("Step " + (r + 1) + ": " + Sense.CHANNELS[i] + " face"), mx, my);
            if (hm) CreateGui.tooltip(this, java.util.Arrays.asList("Mode", this.loop ? "Loops while it turns" : "One run per redstone pulse at the back"), mx, my);
            if (hc) CreateGui.tooltip(this, Collections.singletonList("Confirm"), mx, my);
            super.drawScreen(mx, my, pt);
        }

        @Override
        protected void mouseClicked(int mx, int my, int button) throws IOException {
            super.mouseClicked(mx, my, button);
            int x = this.left, y = this.top;
            for (int r = 0; r < Sense.STEPS; r++) for (int i = 0; i < 4; i++)
                if (in(mx, my, x + 38 + i * 18, y + TOP + r * ROW + 1, 13, 13)) { this.mask[r] ^= 1 << i; click(); return; }
            if (in(mx, my, x + 92, y + H - 30, 18, 18)) { this.loop = !this.loop; click(); }
            if (in(mx, my, x + W - 30, y + H - 30, 18, 18)) { click(); this.mc.displayGuiScreen(null); }
        }

        @Override
        public void handleMouseInput() throws IOException {
            super.handleMouseInput();
            int wheel = Mouse.getEventDWheel();
            if (wheel == 0) return;
            int mx = Mouse.getEventX() * this.width / this.mc.displayWidth, my = this.height - Mouse.getEventY() * this.height / this.mc.displayHeight - 1;
            for (ScrollInput in : this.inputs) if (in.scroll(mx, my, wheel, isShiftKeyDown())) return;
        }
    }

    /**
     * CNC Mill program screen: the 8 x 8 cut grid (left click deepens, right click raises, drag paints), shaded by depth
     * like a machinist's drawing; presets down the side, the program name, a side view of the result, confirm.
     */
    static final class MillScreen extends GuiScreen {
        static final ResourceLocation BG = new ResourceLocation(Workshop.MODID, "textures/gui/cnc_program.png");
        static final int W = 212, H = 176, CELL = 13, GX = 16, GY = 32;
        static final int[] SHADE = {0xFFEDE3CC, 0xFFC9B48C, 0xFF9C8460, 0xFF5E4C36};
        final Cnc.MillTE te;
        final byte[] depth;
        GuiTextField name;
        int left, top, paint = -1;
        boolean sent;

        MillScreen(Cnc.MillTE te) { this.te = te; this.depth = te.depth.clone(); }

        @Override
        public void initGui() {
            this.left = (this.width - W) / 2 - 20; this.top = (this.height - H) / 2;
            Keyboard.enableRepeatEvents(true);
            this.name = new GuiTextField(0, this.fontRenderer, this.left + 20, this.top + 15, 100, 10);
            this.name.setEnableBackgroundDrawing(false);
            this.name.setMaxStringLength(24);
            this.name.setTextColor(0xFFFFEE);
            this.name.setText(this.te.name);
        }

        @Override public boolean doesGuiPauseGame() { return false; }
        @Override public void onGuiClosed() { Keyboard.enableRepeatEvents(false); this.send(); }

        void send() {
            if (this.sent) return;
            this.sent = true;
            NBTTagCompound t = new NBTTagCompound();
            t.setByteArray("Depth", this.depth); t.setString("Name", this.name.getText());
            Workshop.NET.sendToServer(new Mach.ConfigMsg(this.te.getPos(), t));
        }

        int cell(int mx, int my) {
            if (mx < this.left + GX || my < this.top + GY) return -1;
            int c = (mx - this.left - GX) / CELL, r = (my - this.top - GY) / CELL;
            return c > 7 || r > 7 ? -1 : r * 8 + c;
        }

        @Override
        public void drawScreen(int mx, int my, float pt) {
            this.drawDefaultBackground();
            int x = this.left, y = this.top;
            CreateGui.blit(BG, x, y, 0, 0, W, H);
            for (int i = 0; i < 64; i++) {
                int cx = x + GX + (i % 8) * CELL, cy = y + GY + (i / 8) * CELL;
                drawRect(cx + 1, cy + 1, cx + CELL, cy + CELL, SHADE[this.depth[i]]);
                if (this.depth[i] > 0) this.fontRenderer.drawString(String.valueOf(this.depth[i]), cx + 4, cy + 3, this.depth[i] > 1 ? 0xEDE3CC : 0x5E4C36);
            }
            this.fontRenderer.drawString("front", x + GX + 4 * CELL - this.fontRenderer.getStringWidth("front") / 2, y + GY + 8 * CELL + 2, CreateGui.TITLE_GREY);
            this.name.drawTextBox();
            // presets
            List<String> tip = null;
            for (int p = 0; p < Cnc.PRESETS.length; p++) {
                int bx = x + 132, by = y + 30 + p * 15;
                boolean hov = in(mx, my, bx, by, 62, 13);
                CreateGui.blit(BG, bx, by, 0, hov ? 190 : 176, 62, 13);
                this.fontRenderer.drawString(Cnc.PRESETS[p], bx + 31 - this.fontRenderer.getStringWidth(Cnc.PRESETS[p]) / 2, by + 3, hov ? 0xFFFFEE : CreateGui.LABEL);
                if (hov) tip = Collections.singletonList("Load the " + Cnc.PRESETS[p] + " program");
            }
            this.fontRenderer.drawString(Cnc.total(this.depth) + " cuts", x + 136, y + H - 22, CreateGui.TITLE_GREY);
            boolean hc = iconButton(this, CreateGui.I_CONFIRM, x + W - 28, y + H - 26, mx, my, "");
            ItemStack w = this.te.inv.getStackInSlot(0);
            CreateGui.bigItem(w.isEmpty() ? new ItemStack(Cnc.CNC_MILL) : w, x + W + 6, y + H - 70, 4F);
            int c = this.cell(mx, my);
            if (c >= 0) tip = java.util.Arrays.asList("Cell " + (c % 8 + 1) + ", " + (c / 8 + 1) + ": cut " + this.depth[c] + " / 3", TextFormatting.GRAY + "Left click: deeper, right click: shallower");
            if (hc) tip = Collections.singletonList("Confirm");
            if (tip != null) CreateGui.tooltip(this, tip, mx, my);
            super.drawScreen(mx, my, pt);
        }

        @Override
        protected void mouseClicked(int mx, int my, int button) throws IOException {
            super.mouseClicked(mx, my, button);
            this.name.mouseClicked(mx, my, button);
            int c = this.cell(mx, my);
            if (c >= 0) {
                this.depth[c] = (byte) Math.max(0, Math.min(3, this.depth[c] + (button == 1 ? -1 : 1)));
                this.paint = this.depth[c];
                click();
                return;
            }
            for (int p = 0; p < Cnc.PRESETS.length; p++)
                if (in(mx, my, this.left + 132, this.top + 30 + p * 15, 62, 13)) {
                    System.arraycopy(Cnc.preset(p), 0, this.depth, 0, 64);
                    if (p < Cnc.PRESETS.length - 1) this.name.setText(Cnc.PRESETS[p]);
                    click();
                    return;
                }
            if (in(mx, my, this.left + W - 28, this.top + H - 26, 18, 18)) { click(); this.mc.displayGuiScreen(null); }
        }

        @Override
        protected void mouseClickMove(int mx, int my, int button, long t) {
            int c = this.cell(mx, my);
            if (c >= 0 && this.paint >= 0 && this.depth[c] != this.paint) { this.depth[c] = (byte) this.paint; click(); }
        }

        @Override protected void mouseReleased(int mx, int my, int state) { this.paint = -1; }

        @Override
        protected void keyTyped(char ch, int key) throws IOException {
            if (this.name.textboxKeyTyped(ch, key)) return;
            super.keyTyped(ch, key);
        }
    }

}
