package com.pride.workshop;

import net.minecraft.block.material.Material;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.init.MobEffects;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.potion.PotionEffect;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import nl.melonstudios.create.tileentity.actor.TileEntityEncasedFan;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * Two new fan processing types (Create Legacy+'s fan type hook):
 *  Freezing - the air passes ice, packed ice or snow: water buckets freeze, lava sets to obsidian, magma cools.
 *  Drying - the air passes over a magma block or a lit furnace (hot, dry air): sponges, greenware, hides dry out.
 */
public final class FanTypes {
    private FanTypes() { }

    static void register() {
        TileEntityEncasedFan.EXTRA.add(new Freezing());
        TileEntityEncasedFan.EXTRA.add(new Drying());
    }

    static List<ItemStack> one(boolean check, ItemStack in, ItemStack out, ItemStack... extra) {
        List<ItemStack> l = new ArrayList<>();
        if (out.isEmpty()) return l;
        ItemStack o = out.copy();
        if (!check) o.setCount(out.getCount() * in.getCount());
        l.add(o);
        if (!check) for (ItemStack e : extra) { ItemStack x = e.copy(); x.setCount(e.getCount() * in.getCount()); l.add(x); }
        return l;
    }

    static ItemStack is(Item i) { return new ItemStack(i); }
    static ItemStack is(net.minecraft.block.Block b) { return new ItemStack(b); }

    /** freezing recipes (public: JEI-less players read them in the ponder; the processing ponder shows the first ones) */
    public static ItemStack frozen(ItemStack in) {
        Item i = in.getItem();
        if (i == Items.WATER_BUCKET) return is(Blocks.ICE);
        if (i == Items.LAVA_BUCKET) return is(Blocks.OBSIDIAN);
        if (i == Item.getItemFromBlock(Blocks.ICE)) return is(Blocks.PACKED_ICE);
        if (i == Item.getItemFromBlock(Blocks.MAGMA)) return is(Blocks.NETHERRACK);
        if (i == Items.MAGMA_CREAM) return is(Items.SLIME_BALL);
        if (i == Item.getItemFromBlock(Blocks.SNOW_LAYER)) return is(Blocks.SNOW);
        if (i == Items.POTIONITEM && net.minecraft.potion.PotionUtils.getPotionFromItem(in) == net.minecraft.init.PotionTypes.WATER) return new ItemStack(Items.SNOWBALL, 2);
        return ItemStack.EMPTY;
    }

    public static ItemStack dried(ItemStack in) {
        Item i = in.getItem();
        if (i == Item.getItemFromBlock(Blocks.SPONGE) && in.getMetadata() == 1) return new ItemStack(Blocks.SPONGE, 1, 0);
        if (i == Items.ROTTEN_FLESH) return is(Items.LEATHER);
        if (i == Item.getItemFromBlock(Blocks.TALLGRASS)) return is(Blocks.DEADBUSH);
        if (i == Workshop.GREENWARE && !Pottery.isDry(in)) return Pottery.dry(in.copy());
        if (i == Workshop.ingredient() && in.getMetadata() == 12) return new ItemStack(Workshop.ingredient(), 1, 13);   // pulp -> cardboard
        if (i == Items.WATER_BUCKET) return ItemStack.EMPTY;
        return ItemStack.EMPTY;
    }

    static class Freezing implements TileEntityEncasedFan.ExtraType {
        @Override
        public boolean isCatalyst(World w, BlockPos p, IBlockState s) {
            return s.getBlock() == Blocks.ICE || s.getBlock() == Blocks.PACKED_ICE || s.getBlock() == Blocks.FROSTED_ICE || s.getBlock() == Blocks.SNOW || s.getBlock() == Blocks.SNOW_LAYER;
        }

        @Override
        public List<ItemStack> results(ItemStack in, Random r, boolean check) {
            ItemStack o = frozen(in);
            Item i = in.getItem();
            boolean bucket = i == Items.WATER_BUCKET || i == Items.LAVA_BUCKET;
            boolean bottle = i == Items.POTIONITEM;
            return bucket ? one(check, in, o, new ItemStack(Items.BUCKET)) : bottle ? one(check, in, o, new ItemStack(Items.GLASS_BOTTLE)) : one(check, in, o);
        }

        @Override
        public void affect(EntityLivingBase e) {
            if (e.isBurning()) e.extinguish();
            if (!(e instanceof net.minecraft.entity.monster.EntitySnowman)) e.addPotionEffect(new PotionEffect(MobEffects.SLOWNESS, 30, 1, false, false));
            if (e instanceof net.minecraft.entity.monster.EntityBlaze || e instanceof net.minecraft.entity.monster.EntityMagmaCube) e.attackEntityFrom(net.minecraft.util.DamageSource.GENERIC, 2);
        }

        @Override
        public void processingParticles(World w, double x, double y, double z) {
            Workshop.proxy.fx(w, Fx.SNOW, x + (w.rand.nextFloat() - .5) * .5, y + .5, z + (w.rand.nextFloat() - .5) * .5, 0, -0.02, 0);
        }

        @Override public int[] flowColours() { return new int[]{0xE6F6FF, 0x9AD4FF}; }

        @Override
        public void flowExtra(World w, double x, double y, double z, double mx, double my, double mz, Random r) {
            if (r.nextFloat() < 1 / 24F) Workshop.proxy.fx(w, Fx.SNOW, x, y, z, mx * 4, my * 4 - 0.01, mz * 4);
        }
    }

    static class Drying implements TileEntityEncasedFan.ExtraType {
        @Override
        public boolean isCatalyst(World w, BlockPos p, IBlockState s) {
            if (s.getMaterial() != Material.AIR) return false;
            IBlockState d = w.getBlockState(p.down());
            return d.getBlock() == Blocks.MAGMA || d.getBlock() == Blocks.LIT_FURNACE || d.getBlock() instanceof Pottery.KilnBlock && d.getValue(Pottery.KilnBlock.LIT);
        }

        @Override
        public List<ItemStack> results(ItemStack in, Random r, boolean check) { return one(check, in, dried(in)); }

        @Override
        public void affect(EntityLivingBase e) {
            if (e.isWet()) e.addPotionEffect(new PotionEffect(MobEffects.HASTE, 40, 0, false, false));
        }

        @Override
        public void processingParticles(World w, double x, double y, double z) {
            Workshop.proxy.fx(w, Fx.HEAT, x + (w.rand.nextFloat() - .5) * .4, y + .3, z + (w.rand.nextFloat() - .5) * .4, 0, 0.03, 0);
        }

        @Override public int[] flowColours() { return new int[]{0xFFF1C8, 0xF2C98A}; }

        @Override
        public void flowExtra(World w, double x, double y, double z, double mx, double my, double mz, Random r) {
            if (r.nextFloat() < 1 / 28F) Workshop.proxy.fx(w, Fx.HEAT, x, y, z, mx * 2, 0.02, mz * 2);
        }
    }
}
