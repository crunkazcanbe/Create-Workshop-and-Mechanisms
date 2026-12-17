package com.pride.workshop;

/** particle kinds for Workshop.Proxy#fx (client draws them; Create-style looks, our own particles) */
public final class Fx {
    private Fx() { }
    /** AIR: wisp (mx,my,mz) / SPARK: hot spark with gravity / STEAM: white puff rising / SNOW: snowflake drifting down /
     *  DYE: paint mist (a,b = motion x,y, c = rgb) / HEAT: shimmer rising / CLAY: clay bits / DUST: block dust (a = item id, b = meta) */
    public static final int AIR = 0, SPARK = 1, STEAM = 2, SNOW = 3, DYE = 4, HEAT = 5, CLAY = 6, DUST = 7;
}
