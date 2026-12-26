package dev.bs2mc.client;

/** Outdoor locations only. A shared tileset does not necessarily mean a shared sky. */
enum Region {
    SPORES(0x17142A,0x563C70,0xB086B3,0x503857,0x30223F,0x644E77,84),
    NAMELESS(0x0B111B,0x203946,0x73999A,0x253F42,0x101F27,0x31464C,57),
    SMOKE(0x1D1422,0x613337,0xEC9651,0x693738,0x311D2A,0x754133,76),
    CHURCHYARD(0x101525,0x374057,0x96939C,0x424453,0x242439,0x444459,107),
    ROSES(0x241527,0x69344C,0xDC847A,0x693546,0x372033,0x713E50,98),
    TEARS(0x190F22,0x462337,0xA34152,0x512139,0x23152A,0x54283A,75),
    TOWERS(0x11112B,0x343568,0xC68BA5,0x584466,0x28213C,0x50456B,107),
    TEA(0x040411,0x1B223B,0x776080,0x342B44,0x181A2A,0x38344B,112),
    COLLEGE(0x0B1020,0x29304D,0x79849D,0x323751,0x151626,0x323855,112),
    HARBOUR(0x0A111C,0x213749,0x709195,0x263E4B,0x152637,0x314552,84),
    SHORE(0x101925,0x42566F,0xBAA3A0,0x576073,0x273446,0x535A6C,115),
    RIVER(0x13182A,0x344256,0x789794,0x304350,0x172733,0x3B4D58,92),
    CASTLETOWN(0x151932,0x444F72,0xD6B6A9,0x635F77,0x272944,0x8688A3,105),
    CLOCK(0x090A1B,0x19152E,0x554257,0x342538,0x161225,0x372944,103),
    KILN(0x100C12,0x3E191B,0xD35021,0x6B261D,0x210F12,0x57201D,74),
    GARDEN(0x111627,0x414E6D,0xACA9BD,0x49506A,0x1D2838,0x475975,67),
    SNOW(0x182338,0x71879A,0xC6D9E1,0x8498A9,0x38485A,0xA8BFCD,82),
    RIDGES(0x151B36,0x647898,0xC8BBD3,0x6A7B91,0x253753,0x95A7BA,118),
    OYSTERS(0x264C48,0x1B3B40,0x163138,0x122831,0x091A21,0x153439,57),
    ABYSS(0x16416C,0x09233E,0x0C2032,0x071932,0x030C19,0x0F2B47,66),
    CLIFF(0x111326,0x373853,0x8B79A1,0x41385C,0x201D34,0x454161,123);

    final int zenith, sky, rim, far, near, fog, range;
    Region(int zenith, int sky, int rim, int far, int near, int fog, int range) {
        this.zenith = zenith | 0xFF000000;
        this.sky = sky | 0xFF000000;
        this.rim = rim | 0xFF000000;
        this.far = far | 0xFF000000;
        this.near = near | 0xFF000000;
        this.fog = fog;
        this.range = range;
    }

    static Region at(int map) {
        return switch (map) {
            case 38,39,40,41,71,72,73,74,87,88,89,90 -> SPORES;
            case 44,161,162 -> NAMELESS;
            case 47,126,127,128,133,182,311 -> SMOKE;
            case 33 -> CHURCHYARD;
            case 35,36,104,134 -> ROSES;
            case 37,64,65 -> TEARS;
            case 46,57,177,260,275 -> TOWERS;
            case 9 -> COLLEGE;
            case 156 -> TEA;
            case 11,13,25,86,93 -> HARBOUR;
            case 26,201 -> SHORE;
            case 31,32,107,108,109,146,180 -> RIVER;
            case 345,346,347,349,350,352,409,410 -> CASTLETOWN;
            case 157,158,160 -> CLOCK;
            case 96,103 -> KILN;
            case 304 -> GARDEN;
            case 331,333,334,335,336,337 -> SNOW;
            case 338,340,342,344,339 -> RIDGES;
            case 28,117,118,120,122,123,140 -> OYSTERS;
            case 139,141 -> ABYSS;
            case 164 -> CLIFF;
            default -> null;
        };
    }
}
