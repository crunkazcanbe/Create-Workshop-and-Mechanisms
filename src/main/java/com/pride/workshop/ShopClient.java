package com.pride.workshop;

import net.minecraft.block.state.IBlockState;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.MathHelper;
import net.minecraftforge.fml.client.registry.ClientRegistry;

/** client side of Shop: renderers for the workshop machines' moving parts and the work pieces */
final class ShopClient {
    private ShopClient() { }

    static void register() {
        ClientRegistry.bindTileEntitySpecialRenderer(Shop.PressTE.class, new PressR());
        ClientRegistry.bindTileEntitySpecialRenderer(Shop.MillTE.class, new MillR());
        ClientRegistry.bindTileEntitySpecialRenderer(Shop.WireTE.class, new WireR());
        ClientRegistry.bindTileEntitySpecialRenderer(Shop.CutterTE.class, new CutterR());
        ClientRegistry.bindTileEntitySpecialRenderer(Shop.RivetTE.class, new RivetR());
        ClientRegistry.bindTileEntitySpecialRenderer(Shop.ScrewTE.class, new ScrewR());
        ClientRegistry.bindTileEntitySpecialRenderer(Shop.DrumTE.class, new DrumR());
        ClientRegistry.bindTileEntitySpecialRenderer(Shop.CarouselTE.class, new CarouselR());
        ClientRegistry.bindTileEntitySpecialRenderer(Shop.PumpTE.class, new PumpR());
        ClientRegistry.bindTileEntitySpecialRenderer(Shop.FoundryTE.class, new FoundryR());
    }

    abstract static class SR<T extends Mach.MTE> extends WsClient.KR<T> {
        void sp(int p) { IBlockState s = Shop.PARTS.of(p); this.renderBakedModel(1F, WsClient.model(s), s); }

        /** a part turned by ang degrees about the local axis through the block centre, after moving it (px) */
        void spinAt(int part, float ang, char axis, float ox, float oy, float oz) {
            GlStateManager.pushMatrix();
            GlStateManager.translate(ox / 16F + 0.5F, oy / 16F + 0.5F, oz / 16F + 0.5F);
            GlStateManager.rotate(ang, axis == 'x' ? 1 : 0, axis == 'y' ? 1 : 0, axis == 'z' ? 1 : 0);
            GlStateManager.translate(-0.5F, -0.5F, -0.5F);
            this.sp(part);
            GlStateManager.popMatrix();
        }

        /** an item lying flat at (x, y, z) px in the oriented frame */
        void flat(ItemStack st, float x, float y, float z, float scale, float turn) {
            if (st.isEmpty()) return;
            GlStateManager.pushMatrix();
            GlStateManager.translate(x / 16F, y / 16F, z / 16F);
            GlStateManager.rotate(turn, 0, 1, 0);
            GlStateManager.rotate(90, 1, 0, 0);
            WsClient.item(st, scale);
            GlStateManager.popMatrix();
        }

        /** the shaft into the back face */
        void back(T te, float pt) { this.spinHalfShaft(te, te.getSpeed(), te.front().getOpposite(), pt); }

        /** degrees the shaft has turned (for parts on it) */
        float ang(T te, float pt, EnumFacing.Axis ax) { return this.calculateAngle(te, ax, pt, te.getSpeed()); }

        void hover(T te, double y) {
            if (this.mc.objectMouseOver == null || !te.getPos().equals(this.mc.objectMouseOver.getBlockPos())) return;
            this.boxes(te);
            if (!te.label().isEmpty()) WsClient.label(te.label(), 0.5, y, 0.5);
            this.rebindTex();
        }
    }

    // press: the ram comes down in the last fifth of the work and springs back
    static final class PressR extends SR<Shop.PressTE> {
        @Override
        protected void render(Shop.PressTE te, float pt, float alpha) {
            this.back(te, pt);
            float p = te.busy() ? te.phase(pt) : 0;
            float off = p < 0.8F ? -p / 0.8F * 1.5F : -1.5F - (p - 0.8F) / 0.2F * 4.5F;
            GlStateManager.pushMatrix();
            WsClient.orient(te.front());
            GlStateManager.translate(0, off / 16F, 0);
            this.sp(Shop.RAM);
            GlStateManager.popMatrix();
            GlStateManager.pushMatrix();
            WsClient.orient(te.front());
            this.flat(te.inv.getStackInSlot(0), 8, 3.3F, 8, 0.45F, 0);
            this.flat(te.inv.getStackInSlot(2), 12, 3.2F, 4, 0.3F, 30);
            GlStateManager.popMatrix();
            this.rebindTex();
        }
    }

    // rolling mill: two rollers turning towards each other
    static final class MillR extends SR<Shop.MillTE> {
        @Override
        protected void render(Shop.MillTE te, float pt, float alpha) {
            EnumFacing.Axis ax = te.front().rotateY().getAxis();
            this.spinShaft(te, pt, ax);
            float a = this.ang(te, pt, ax);
            GlStateManager.pushMatrix();
            WsClient.orient(te.front());
            this.spinAt(Shop.ROLLER, a, 'x', 0, 2.6F, 0);
            this.spinAt(Shop.ROLLER, -a, 'x', 0, -2.6F, 0);
            this.flat(te.inv.getStackInSlot(0), 8, 6.3F, 2.5F, 0.35F, 0);
            this.flat(te.inv.getStackInSlot(2), 8, 3.2F, 13.5F, 0.35F, 0);
            GlStateManager.popMatrix();
            this.rebindTex();
        }
    }

    // wire drawing: the spool winds while it works
    static final class WireR extends SR<Shop.WireTE> {
        @Override
        protected void render(Shop.WireTE te, float pt, float alpha) {
            this.back(te, pt);
            float a = te.busy() ? this.ang(te, pt, EnumFacing.Axis.X) * 0.5F : 0;
            GlStateManager.pushMatrix();
            WsClient.orient(te.front());
            this.spinAt(Shop.SPOOL, a, 'x', 0, 0, 0);
            this.flat(te.inv.getStackInSlot(0), 8, 10.3F, 2.5F, 0.3F, 0);
            this.flat(te.inv.getStackInSlot(2), 4, 4.3F, 3, 0.3F, 20);
            GlStateManager.popMatrix();
            this.rebindTex();
        }
    }

    // gear cutter: the hob turns fast, the blank turns slowly under it
    static final class CutterR extends SR<Shop.CutterTE> {
        @Override
        protected void render(Shop.CutterTE te, float pt, float alpha) {
            this.back(te, pt);
            float a = this.ang(te, pt, EnumFacing.Axis.X);
            GlStateManager.pushMatrix();
            WsClient.orient(te.front());
            this.spinAt(Shop.HOB, a * 2, 'x', 0, 3, -1);
            float turn = te.busy() ? te.phase(pt) * 360 : 0;
            this.flat(te.inv.getStackInSlot(0), 8, 5.3F, 7, 0.45F, turn);
            this.flat(te.inv.getStackInSlot(2), 3, 5.2F, 3, 0.3F, 0);
            GlStateManager.popMatrix();
            this.rebindTex();
        }
    }

    // riveting machine: four quick strokes per piece
    static final class RivetR extends SR<Shop.RivetTE> {
        @Override
        protected void render(Shop.RivetTE te, float pt, float alpha) {
            this.back(te, pt);
            float q = te.busy() ? te.phase(pt) * 4 % 1 : 0;
            float off = q > 0.7F ? -(1 - Math.abs(q - 0.85F) / 0.15F) * 2.5F : 0;
            GlStateManager.pushMatrix();
            WsClient.orient(te.front());
            GlStateManager.pushMatrix();
            GlStateManager.translate(0, off / 16F, 0);
            this.sp(Shop.RIVET_RAM);
            GlStateManager.popMatrix();
            this.flat(te.inv.getStackInSlot(0), 8, 7.3F, 7, 0.4F, 0);
            this.flat(te.inv.getStackInSlot(1), 3, 4.3F, 3, 0.25F, 10);
            this.flat(te.inv.getStackInSlot(2), 13, 4.3F, 3, 0.3F, 0);
            GlStateManager.popMatrix();
            this.rebindTex();
        }
    }

    // screw machine: the chuck turns with the shaft and spins the rod
    static final class ScrewR extends SR<Shop.ScrewTE> {
        @Override
        protected void render(Shop.ScrewTE te, float pt, float alpha) {
            this.back(te, pt);
            EnumFacing.Axis ax = te.front().getAxis();
            float a = this.ang(te, pt, ax);
            GlStateManager.pushMatrix();
            WsClient.orient(te.front());
            this.spinAt(Shop.CHUCK, a, 'z', 0, 0, 0);
            ItemStack in = te.inv.getStackInSlot(0);
            if (!in.isEmpty()) {
                GlStateManager.pushMatrix();
                GlStateManager.translate(0.5, 0.5, 5 / 16F);
                GlStateManager.rotate(a, 0, 0, 1);
                GlStateManager.rotate(45, 0, 0, 1);
                WsClient.item(in, 0.35F);
                GlStateManager.popMatrix();
            }
            this.flat(te.inv.getStackInSlot(2), 4, 5.3F, 4, 0.3F, 0);
            GlStateManager.popMatrix();
            this.rebindTex();
        }
    }

    // polishing drum: the whole drum turns (slower than the shaft, geared down)
    static final class DrumR extends SR<Shop.DrumTE> {
        @Override
        protected void render(Shop.DrumTE te, float pt, float alpha) {
            EnumFacing.Axis ax = te.front().rotateY().getAxis();
            float a = this.ang(te, pt, ax);
            this.spinHalfShaft(te, te.getSpeed(), te.front().rotateY(), pt);
            this.spinHalfShaft(te, te.getSpeed(), te.front().rotateYCCW(), pt);
            GlStateManager.pushMatrix();
            WsClient.orient(te.front());
            this.spinAt(Shop.DRUM, a * 0.5F, 'x', 0, 0, 0);
            this.flat(te.inv.getStackInSlot(2), 8, 2.3F, 2.5F, 0.3F, 0);
            GlStateManager.popMatrix();
            this.rebindTex();
        }
    }

    // carousel: the turntable turns; riders sit on it; filters show on the sides like Create's filter slots
    static final class CarouselR extends SR<Shop.CarouselTE> {
        @Override
        protected void render(Shop.CarouselTE te, float pt, float alpha) {
            this.spinHalfShaft(te, te.getSpeed(), EnumFacing.DOWN, pt);
            float spin = te.prevSpin + (te.spin - te.prevSpin) * pt;
            float step = te.spin - te.prevSpin;
            this.spinAt(Shop.TABLE, -spin, 'y', 0, 0, 0);
            for (Shop.CarouselTE.Rider r : te.riders) {
                float d = Math.min(r.dist, r.done + step * pt);
                double th = Math.toRadians(r.start + d);
                GlStateManager.pushMatrix();
                GlStateManager.translate(0.5 - Math.sin(th) * 0.32, 9.3 / 16, 0.5 + Math.cos(th) * 0.32);
                GlStateManager.rotate((float) -Math.toDegrees(th), 0, 1, 0);
                GlStateManager.rotate(90, 1, 0, 0);
                WsClient.item(r.st, 0.3F);
                GlStateManager.popMatrix();
            }
            for (int i = 0; i < 4; i++) {
                ItemStack f = te.filters[i];
                if (f.isEmpty()) continue;
                EnumFacing side = EnumFacing.getHorizontal(i);
                GlStateManager.pushMatrix();
                GlStateManager.translate(0.5 + side.getFrontOffsetX() * 0.505, 5 / 16F, 0.5 + side.getFrontOffsetZ() * 0.505);
                GlStateManager.rotate(-side.getHorizontalAngle() + 180, 0, 1, 0);
                WsClient.item(f, 0.3F);
                GlStateManager.popMatrix();
            }
            this.rebindTex();
        }
    }

    // pump: crank turns, piston goes in and out
    static final class PumpR extends SR<Shop.PumpTE> {
        @Override
        protected void render(Shop.PumpTE te, float pt, float alpha) {
            EnumFacing.Axis ax = te.front().rotateY().getAxis();
            this.spinHalfShaft(te, te.getSpeed(), te.front().rotateY(), pt);
            this.spinHalfShaft(te, te.getSpeed(), te.front().rotateYCCW(), pt);
            GlStateManager.pushMatrix();
            WsClient.orient(te.front());
            float crank = te.prevCrank + (te.crank - te.prevCrank) * pt;
            this.spinAt(Shop.CRANK, crank, 'x', 0, 0, 4.5F);
            GlStateManager.translate(0, 0, (te.stroke(pt) - 0.5F) * 3 / 16F);
            this.sp(Shop.PISTON);
            GlStateManager.popMatrix();
        }
    }

    // foundry: crucible tips to pour; the cast glows in the mold and cools
    static final class FoundryR extends SR<Shop.FoundryTE> {
        @Override
        protected void render(Shop.FoundryTE te, float pt, float alpha) {
            this.back(te, pt);
            float tilt = te.prevTilt + (te.tilt - te.prevTilt) * pt;
            GlStateManager.pushMatrix();
            WsClient.orient(te.front());
            GlStateManager.translate(0.5, 12 / 16F, 6 / 16F);
            GlStateManager.rotate(-tilt * 55, 1, 0, 0);
            GlStateManager.translate(-0.5, -12 / 16F, -6 / 16F);
            this.sp(Shop.CRUCIBLE);
            GlStateManager.popMatrix();
            GlStateManager.pushMatrix();
            WsClient.orient(te.front());
            ItemStack cast = te.inv.getStackInSlot(1);
            if (!cast.isEmpty()) {
                float g = te.glow();
                if (g > 0) OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit, 240, 240);
                GlStateManager.color(1, 1 - g * 0.45F, 1 - g * 0.85F, 1);
                this.flat(cast, 8, 5.3F, 5, 0.4F, 0);
                GlStateManager.color(1, 1, 1, 1);
            }
            this.flat(te.inv.getStackInSlot(2), 13, 4.3F, 3, 0.3F, 0);
            this.flat(te.inv.getStackInSlot(0), 8, 15.5F, 10, 0.3F, 0);
            GlStateManager.popMatrix();
            this.rebindTex();
            if (MathHelper.abs(tilt) > 0.3F && this.mc.world.rand.nextInt(8) == 0) {
                // the stream of metal
                EnumFacing f = te.front();
                Workshop.proxy.fx(te.getWorld(), Fx.SPARK, te.getPos().getX() + 0.5 + f.getFrontOffsetX() * 0.2, te.getPos().getY() + 0.75, te.getPos().getZ() + 0.5 + f.getFrontOffsetZ() * 0.2, 0, -0.08, 0);
            }
            this.hover(te, 1.2);
        }
    }
}
