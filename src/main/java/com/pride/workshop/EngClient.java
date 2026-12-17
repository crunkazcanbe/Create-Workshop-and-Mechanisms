package com.pride.workshop;

import net.minecraft.block.state.IBlockState;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.init.SoundEvents;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumParticleTypes;
import net.minecraft.util.SoundCategory;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.world.World;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.fml.client.registry.ClientRegistry;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import nl.melonstudios.create.block.BlockKineticHorizontalBase;
import nl.melonstudios.create.util.interfaces.IGoggleInfo;

import java.util.HashSet;
import java.util.Map;
import java.util.Random;
import java.util.Set;

/** client side of the engineering system: goggle lines, smoke / sparks / vibration, the lubricator's pump */
final class EngClient {
    private EngClient() { }

    static void register() {
        IGoggleInfo.EXTRA.add((w, pos, st, l) -> { Eng.St s = Eng.state(w, pos); if (s != null) Eng.goggle(s, l); });
        MinecraftForge.EVENT_BUS.register(new EngClient());
        ClientRegistry.bindTileEntitySpecialRenderer(Eng.LubeTE.class, new LubeR());
    }

    /** machines whose failure burst was already shown */
    private final Set<Long> burst = new HashSet<>();

    @SubscribeEvent
    public void tick(TickEvent.ClientTickEvent e) {
        Minecraft mc = Minecraft.getMinecraft();
        if (e.phase != TickEvent.Phase.END || mc.world == null || mc.player == null || mc.isGamePaused()) return;
        World w = mc.world;
        Random r = w.rand;
        long t = w.getTotalWorldTime();
        for (Map.Entry<Long, Eng.St> en : Eng.CLIENT.entrySet()) {
            Eng.St s = en.getValue();
            if (t - s.seen > 80) continue;
            BlockPos p = BlockPos.fromLong(en.getKey());
            if (mc.player.getDistanceSq(p) > 32 * 32) continue;
            double x = p.getX() + 0.5, y = p.getY() + 0.5, z = p.getZ() + 0.5;
            if (s.failed) {
                if (this.burst.add(en.getKey())) {   // the moment it seized: a shower of sparks and a puff
                    for (int i = 0; i < 24; i++) Workshop.proxy.fx(w, Fx.SPARK, x, y + 0.3, z, (r.nextFloat() - .5) * .5, r.nextFloat() * .4, (r.nextFloat() - .5) * .5);
                    w.spawnParticle(EnumParticleTypes.EXPLOSION_NORMAL, x, y + 0.5, z, 0, 0.05, 0);
                }
                if (r.nextInt(2) == 0) w.spawnParticle(EnumParticleTypes.SMOKE_LARGE, x + (r.nextFloat() - .5) * .6, y + 0.55, z + (r.nextFloat() - .5) * .6, 0, 0.04, 0);
                if (r.nextInt(12) == 0) Workshop.proxy.fx(w, Fx.SPARK, x + (r.nextFloat() - .5) * .8, y + 0.2, z + (r.nextFloat() - .5) * .8, (r.nextFloat() - .5) * .25, r.nextFloat() * .25, (r.nextFloat() - .5) * .25);
                continue;
            }
            this.burst.remove(en.getKey());
            if (s.rpm == 0) continue;
            if (s.heat > 0.6F && r.nextFloat() < s.heat * 0.35F) Workshop.proxy.fx(w, Fx.HEAT, x + (r.nextFloat() - .5) * .7, y + 0.5, z + (r.nextFloat() - .5) * .7, 0, 0.03, 0);
            if (s.heat > 0.85F && r.nextInt(3) == 0) w.spawnParticle(EnumParticleTypes.SMOKE_NORMAL, x + (r.nextFloat() - .5) * .6, y + 0.55, z + (r.nextFloat() - .5) * .6, 0, 0.03, 0);
            boolean shake = s.wear > 0.6F || s.over;
            if (shake && r.nextInt(3) == 0) {   // vibration: dust shaken off the casing
                IBlockState st = w.getBlockState(p);
                EnumFacing f = EnumFacing.HORIZONTALS[r.nextInt(4)];
                w.spawnParticle(EnumParticleTypes.BLOCK_DUST, x + f.getFrontOffsetX() * .52, y + (r.nextFloat() - .5) * .8, z + f.getFrontOffsetZ() * .52, f.getFrontOffsetX() * .05, 0, f.getFrontOffsetZ() * .05, net.minecraft.block.Block.getStateId(st));
            }
            if (shake && t % 23 == 0) w.playSound(x, y, z, nl.melonstudios.create.init.SoundInit.block_cog_ambient, SoundCategory.BLOCKS, 0.5F, 0.55F + r.nextFloat() * .1F, false);
            if (s.grease <= 0 && t % 37 == 0) w.playSound(x, y, z, SoundEvents.BLOCK_PISTON_CONTRACT, SoundCategory.BLOCKS, 0.12F, 1.9F, false);   // dry bearings squeal
        }
    }

    /** the lubricator: half shaft at the back, plunger stroking, grease level in the glass */
    static final class LubeR extends WsClient.KR<Eng.LubeTE> {
        @Override
        protected void render(Eng.LubeTE te, float pt, float alpha) {
            EnumFacing f = WsClient.facing(te.getState(), BlockKineticHorizontalBase.FACING, EnumFacing.NORTH);
            this.spinHalfShaft(te, te.getSpeed(), f.getOpposite(), pt);
            float stroke = te.getSpeed() == 0 ? 0 : (MathHelper.sin(this.time(pt) * 0.004F * Math.min(256, Math.abs(te.getSpeed()))) * 0.5F + 0.5F) * 3 / 16F;
            GlStateManager.pushMatrix();
            WsClient.orient(f);
            GlStateManager.translate(0, stroke, 0);
            IBlockState s = Eng.PARTS.of(0);
            this.renderBakedModel(1F, WsClient.model(s), s);
            GlStateManager.popMatrix();
            // grease in the glass: a level from 0..6 px
            float lvl = (te.inv.getStackInSlot(0).getCount() + te.units / 2) / 16F;
            if (lvl > 0) {
                TextureAtlasSprite g = WsClient.sprite(Workshop.MODID + ":block/grease_fill");
                GlStateManager.pushMatrix();
                WsClient.orient(f);
                this.bindTexture(net.minecraft.client.renderer.texture.TextureMap.LOCATION_BLOCKS_TEXTURE);
                net.minecraft.client.renderer.Tessellator tes = net.minecraft.client.renderer.Tessellator.getInstance();
                net.minecraft.client.renderer.BufferBuilder b = tes.getBuffer();
                b.begin(org.lwjgl.opengl.GL11.GL_QUADS, net.minecraft.client.renderer.vertex.DefaultVertexFormats.POSITION_TEX_COLOR);
                WsClient.box(b, g, 5.2 / 16, 9 / 16D, 5.2 / 16, 10.8 / 16, (9 + 5.8 * Math.min(1, lvl)) / 16, 10.8 / 16, 1F);
                tes.draw();
                GlStateManager.popMatrix();
            }
            this.rebindTex();
        }
    }
}
