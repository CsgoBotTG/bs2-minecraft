package dev.bs2mc.client;

/** The moon is fixed relative to the map. A separate layer of clouds crosses it with the wind. */
enum SkyWeather {
    CITY(0xffffc5b6,0xffffc5b6,0,36000),
    COLLEGE(0xffe9f4ff,0xffe9f4ff,0,36000),
    RIPON(0xffe1eaff,0xdac0c9ff,-145,32000),
    TOWERS(0xffffd6fd,0xeccba9ff,-6,42000),
    CLIFF(0xffeadaff,0xffc7b7ef,-6,17000),
    SPORES(0,0xb4eba9ff,0,49000),
    ROSES(0,0xc0ff758f,0,45000),
    TEARS(0,0xedc84862,0,27000),
    NAMELESS(0,0xd792c9bc,0,56000),
    SMOKE(0,0xffff6d37,0,23000),
    KILN(0,0xffff5024,0,17000),
    HARBOUR(0,0xe398c5e0,0,24000),
    RIVER(0,0xceacd6e0,0,37000),
    SHORE(0,0xacc5cee9,0,27000);

    final int sky, clouds;
    final float azimuth;
    final int period;

    SkyWeather(int sky, int clouds, int degrees, int period) {
        this.sky = sky;
        this.clouds = clouds;
        this.azimuth = (float)Math.toRadians(degrees);
        this.period = period;
    }

    static SkyWeather at(Region region) {
        if (region == null) return null;
        return switch (region) {
            case COLLEGE -> COLLEGE;
            case CHURCHYARD -> RIPON;
            case TOWERS -> TOWERS;
            case CLIFF -> CLIFF;
            case SPORES -> SPORES;
            case ROSES -> ROSES;
            case TEARS -> TEARS;
            case NAMELESS -> NAMELESS;
            case SMOKE -> SMOKE;
            case KILN -> KILN;
            case HARBOUR -> HARBOUR;
            case RIVER -> RIVER;
            case SHORE -> SHORE;
            default -> null;
        };
    }

    // Latitude goes from 0 at the zenith to 1 at the horizon. Keep the low glow over the ridge.
    static int sunset(Region region, float latitude) {
        if (latitude > 1) return LightMath.mix(region.rim,region.near,(latitude-1)*8);
        if (latitude > .73F) return LightMath.mix(region.sky,region.rim,(latitude-.73F)/.21F);
        return LightMath.mix(region.zenith,region.sky,(latitude-.22F)/.51F);
    }
}
