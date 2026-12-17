package com.pride.workshop;

import net.minecraft.block.state.IBlockState;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.client.renderer.texture.TextureMap;
import net.minecraft.client.renderer.tileentity.TileEntitySpecialRenderer;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.MathHelper;
import net.minecraftforge.fml.client.registry.ClientRegistry;
import nl.melonstudios.create.tileentity.TileEntityKinetic;

/** client side of Drive: renderers */
final class DriveClient {
    private DriveClient() { }

    static void register() {
        ClientRegistry.bindTileEntitySpecialRenderer(Drive.VsgTE.class, new RelayR<>(Drive.P_VSG));
        ClientRegistry.bindTileEntitySpecialRenderer(Drive.FlyTE.class, new RelayR<>(Drive.P_WHEEL));
        ClientRegistry.bindTileEntitySpecialRenderer(Drive.AccTE.class, new RelayR<>(Drive.P_SPRING));
        ClientRegistry.bindTileEntitySpecialRenderer(Drive.OscTE.class, new RelayR<>(Drive.P_CRANK));
        ClientRegistry.bindTileEntitySpecialRenderer(Drive.ClutchTE.class, new SwitchR<>(Drive.P_SHOES));
        ClientRegistry.bindTileEntitySpecialRenderer(Drive.OverrunTE.class, new SwitchR<>(Drive.P_RATCHET));
        ClientRegistry.bindTileEntitySpecialRenderer(Drive.LimiterTE.class, new SwitchR<>(Drive.P_PLATES));
        ClientRegistry.bindTileEntitySpecialRenderer(Drive.BrakeTE.class, new SwitchR<>(Drive.P_DISC));
        ClientRegistry.bindTileEntitySpecialRenderer(Drive.SplitterTE.class, new SplitterR());
        ClientRegistry.bindTileEntitySpecialRenderer(Drive.CamTE.class, new CamR());
        ClientRegistry.bindTileEntitySpecialRenderer(Drive.TensionerTE.class, new TensionerR());
    }

    /** turn a part authored along Y onto this axis (about the block centre) */
    static void alongAxis(EnumFacing.Axis ax) {
        GlStateManager.translate(0.5, 0.5, 0.5);
        if (ax == EnumFacing.Axis.X) GlStateManager.rotate(90, 0, 0, 1);
        else if (ax == EnumFacing.Axis.Z) GlStateManager.rotate(90, 1, 0, 0);
        GlStateManager.translate(-0.5, -0.5, -0.5);
    }

    static void spinAbout(float ang, float ax, float ay, float az) {
        GlStateManager.translate(0.5, 0.5, 0.5);
        GlStateManager.rotate(ang, ax, ay, az);
        GlStateManager.translate(-0.5, -0.5, -0.5);
    }

    abstract static class DR<T extends TileEntityKinetic> extends WsClient.KR<T> {
        void dp(int p) { IBlockState s = Drive.PARTS.of(p); this.renderBakedModel(1F, WsClient.model(s), s); }
        void valueBox(T te) {
            if (this.mc.objectMouseOver == null || !te.getPos().equals(this.mc.objectMouseOver.getBlockPos())) return;
            this.boxes(te);
            if (te instanceof Drive.Hooks) WsClient.label(((Drive.Hooks) te).label(), 0.5, 1.35, 0.5);
            this.rebindTex();
        }
    }

    // ------------------------------------------------------------------ relays (authored facing north: output -z, input +z)
    static final class RelayR<T extends Drive.Relay> extends DR<T> {
        final int part;
        RelayR(int part) { this.part = part; }
        @Override
        protected void render(T te, float pt, float alpha) {
            EnumFacing f = te.facing();
            this.spinHalfShaft(te, te.in, f.getOpposite(), pt);
            this.spinHalfShaft(te, te.out, f, pt);
            GlStateManager.pushMatrix();
            WsClient.orient(f);
            float sp = te.out;
            if (te instanceof Drive.AccTE) {
                Drive.AccTE a = (Drive.AccTE) te;
                float k = 1 - 0.35F * a.energy / Drive.AccTE.MAX;   // wound tighter = smaller coil
                sp = a.releasing ? te.out : te.in;
                GlStateManager.translate(0.5, 0.5, 0.5);
                GlStateManager.scale(k, k, 1);
                GlStateManager.translate(-0.5, -0.5, -0.5);
            }
            if (te instanceof Drive.OscTE) sp = te.in;
            float ang = this.calculateAngle(te, f.getAxis(), pt, sp);
            GlStateManager.pushMatrix();
            spinAbout(ang, 0, 0, 1);
            this.dp(this.part);
            GlStateManager.popMatrix();
            if (te instanceof Drive.OscTE) {   // rocker swings with the crank
                GlStateManager.translate(0.5, 11 / 16F, 0.5);
                GlStateManager.rotate(22 * MathHelper.sin(ang * (float) Math.PI / 180), 0, 0, 1);
                GlStateManager.translate(-0.5, -11 / 16F, -0.5);
                this.dp(Drive.P_ROCKER);
            }
            GlStateManager.popMatrix();
            this.valueBox(te);
        }
    }

    // ------------------------------------------------------------------ split shafts (parts authored along Y)
    static final class SwitchR<T extends Drive.Switch> extends DR<T> {
        final int part;
        SwitchR(int part) { this.part = part; }
        @Override
        protected void render(T te, float pt, float alpha) {
            EnumFacing.Axis ax = te.axis();
            EnumFacing src = te.hasSource() && te.source != null ? te.getSourceFacing() : null;
            for (EnumFacing.AxisDirection ad : EnumFacing.AxisDirection.values()) {
                EnumFacing f = EnumFacing.getFacingFromAxis(ad, ax);
                this.spinHalfShaft(te, src == null || f == src ? te.getSpeed() : te.far(), f, pt);
            }
            GlStateManager.pushMatrix();
            alongAxis(ax);
            float sp = te instanceof Drive.OverrunTE ? te.far() : te.getSpeed();
            boolean hot = false;
            if (te instanceof Drive.ClutchTE) {
                Drive.ClutchTE c = (Drive.ClutchTE) te;
                float k = 0.78F + 0.22F * (c.prevShoes + (c.shoes - c.prevShoes) * pt);
                GlStateManager.translate(0.5, 0.5, 0.5); GlStateManager.scale(k, 1, k); GlStateManager.translate(-0.5, -0.5, -0.5);
            }
            if (te instanceof Drive.BrakeTE && ((Drive.BrakeTE) te).temp > 250) {
                hot = true;
                float g = MathHelper.clamp((((Drive.BrakeTE) te).temp - 250) / 400F, 0, 1);
                OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit, 240, 240);
                GlStateManager.color(1, 1 - g * 0.5F, 1 - g * 0.8F, 1);
            }
            spinAbout(this.calculateAngle(te, ax, pt, sp), 0, 1, 0);
            this.dp(this.part);
            if (hot) GlStateManager.color(1, 1, 1, 1);
            GlStateManager.popMatrix();
            this.valueBox(te);
        }
    }

    static final class SplitterR extends DR<Drive.SplitterTE> {
        @Override
        protected void render(Drive.SplitterTE te, float pt, float alpha) {
            for (EnumFacing f : Drive.around(te.axis())) this.spinHalfShaft(te, te.getSpeed() * te.ratio(f), f, pt);
            if (this.mc.objectMouseOver == null || !te.getPos().equals(this.mc.objectMouseOver.getBlockPos())) return;
            this.boxes(te);
            EnumFacing hit = this.mc.objectMouseOver.sideHit;
            if (hit != null && hit.getAxis() != te.axis()) WsClient.label(hit.getName() + ": " + (te.on[hit.getIndex()] ? "on" : "off"), 0.5, 1.35, 0.5);
            this.rebindTex();
        }
    }

    // ------------------------------------------------------------------ camshaft: lobes turn, followers ride on top
    static final class CamR extends DR<Drive.CamTE> {
        @Override
        protected void render(Drive.CamTE te, float pt, float alpha) {
            IBlockState s = te.getState();
            EnumFacing.Axis ax = s.getPropertyKeys().contains(nl.melonstudios.create.block.BlockEncasedShaftBase.AXIS) ? s.getValue(nl.melonstudios.create.block.BlockEncasedShaftBase.AXIS) : EnumFacing.Axis.Y;
            this.spinShaft(te, pt, ax);
            float a = te.prevAngle + (te.angle - te.prevAngle) * pt;
            GlStateManager.pushMatrix();
            alongAxis(ax);
            for (int i = 0; i < te.lobes; i++) {
                GlStateManager.pushMatrix();
                spinAbout(a + i * 360F / te.lobes, 0, 1, 0);
                this.dp(Drive.P_LOBE);
                GlStateManager.popMatrix();
            }
            GlStateManager.popMatrix();
            // follower: a rod on top (on the +x side for an upright shaft), lifted by the lobe under it
            GlStateManager.pushMatrix();
            if (ax == EnumFacing.Axis.Y) spinAbout(-90, 0, 0, 1);
            GlStateManager.translate(0, Drive.CamTE.lift(a, te.lobes) * 3 / 16F, 0);
            this.dp(Drive.P_FOLLOWER);
            GlStateManager.popMatrix();
            this.valueBox(te);
        }
    }

    // ------------------------------------------------------------------ chain tensioner: idler sprocket at the chain drive's speed
    static final class TensionerR extends TileEntitySpecialRenderer<Drive.TensionerTE> {
        @Override
        public void render(Drive.TensionerTE te, double x, double y, double z, float pt, int ds, float alpha) {
            TileEntityKinetic d = te.drive();
            IBlockState s = te.getWorld().getBlockState(te.getPos());
            if (s.getBlock() != Drive.TENSIONER) return;
            EnumFacing f = s.getValue(Drive.TensionerBlock.FACING);
            EnumFacing.Axis ax = d != null && d.getState().getPropertyKeys().contains(nl.melonstudios.create.block.BlockEncasedShaftBase.AXIS)
                    ? d.getState().getValue(nl.melonstudios.create.block.BlockEncasedShaftBase.AXIS) : (f.getAxis() == EnumFacing.Axis.Y ? EnumFacing.Axis.X : EnumFacing.Axis.Y);
            float speed = d == null ? 0 : d.getSpeed();
            float ang = ((te.getWorld().getTotalWorldTime() + pt) * 0.3F * speed * 1.5F) % 360;
            this.bindTexture(TextureMap.LOCATION_BLOCKS_TEXTURE);
            GlStateManager.pushMatrix();
            GlStateManager.translate(x + f.getFrontOffsetX() * 5 / 16D, y + f.getFrontOffsetY() * 5 / 16D, z + f.getFrontOffsetZ() * 5 / 16D);
            alongAxis(ax);
            spinAbout(ang, 0, 1, 0);
            IBlockState p = Drive.PARTS.of(Drive.P_SPROCKET);
            net.minecraft.client.renderer.RenderHelper.disableStandardItemLighting();
            Minecraft.getMinecraft().getBlockRendererDispatcher().getBlockModelRenderer().renderModelBrightness(WsClient.model(p), p, 1F, true);
            net.minecraft.client.renderer.RenderHelper.enableStandardItemLighting();
            GlStateManager.popMatrix();
        }
    }
}
