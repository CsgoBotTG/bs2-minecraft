#version 330

#moj_import <minecraft:globals.glsl>
#moj_import <minecraft:fog.glsl>

in vec3 toSurface;
in vec2 water;
in vec3 shore; // depth, exposure, off-map continuation
flat in int kind;
out vec4 fragColor;

const int BEACH = 1, RIVER = 2, HARBOUR = 3, TEARS = 4, MARKET = 5, BANK = 6, TIDAL = 7;

// Lattice noise with a long axis. Crossing two independent swells breaks the
// reflections into short strokes like those on the original Water1/2/3.
float hash(vec2 p) {
    vec3 v = fract(p.xyx * vec3(0.1031, 0.11369, 0.13787));
    v += dot(v, v.yzx + 19.19);
    return fract((v.x + v.y) * v.z);
}

float ripple(vec2 p) {
    vec2 k = floor(p);
    vec2 f = fract(p);
    f = f*f*(3.0-2.0*f);
    vec2 a = mix(vec2(hash(k), hash(k+vec2(0,1))),
                 vec2(hash(k+vec2(1,0)), hash(k+1.0)), f.x);
    return mix(a.x,a.y,f.y);
}

void main() {
    float distance3 = length(toSurface);
    vec3 ray = toSurface / max(distance3, 0.01);
    float fog = total_fog_value(distance3, fog_cylindrical_distance(toSurface),
            FogEnvironmentalStart, FogEnvironmentalEnd, FogRenderDistanceStart, FogRenderDistanceEnd);
    bool breakers = kind == BEACH;
    bool beach = breakers || kind == TIDAL;
    bool tears = kind == TEARS;
    bool river = kind == RIVER || kind == BANK;
    float depth = shore.x;
    float light = shore.y;
    float exposure = mix(0.52, 1.0, light);
    float grazing = 1.0 - abs(ray.y);
    float sky = grazing*grazing*grazing;
    // A pixel in the original maps is 1/16 block. Suppress subpixel glitter
    // as the projected area of a wave shrinks near the horizon.
    float footprint = max(length(dFdx(water)),length(dFdy(water)));
    float detail = 1.0 - smoothstep(0.075,0.65,footprint);
    vec2 p = mix(water, (floor(water*16.0)+0.5)/16.0,detail*0.8);
    if (breakers) p = p.yx;
    float t = GameTime * 6.2831853;
    vec2 tide = vec2(sin(t*37.0),cos(t*37.0));
    vec2 swell = vec2(sin(t*151.0),cos(t*151.0));
    float broad = ripple(p*vec2(0.105,0.18) + tide*0.62);
    float roll = sin(p.y*2.9 + p.x*0.42 + broad*7.0 - t*(tears ? 131.0 : 254.0));
    // Short, oblique eddies on the river. Reserve the long, parallel
    // combs for breakers coming ashore from the west on the beach.
    float crossWind = 0.5;
    float flecks = 0.5;
    if (detail > 0.0) {
        vec2 chop = breakers ? p*vec2(0.69,2.4) : mat2(1.45,-0.65,0.42,1.12)*p;
        vec2 fine = breakers ? p*vec2(1.7,8.5) : mat2(4.5,2.4,-3.3,3.8)*p;
        crossWind = ripple(chop + vec2(broad*2.0,0.39*roll) + tide);
        flecks = ripple(fine + vec2(0.36*roll,crossWind*1.7) + swell*0.28);
    }
    float crest = 0.48*crossWind + 0.34*flecks + 0.18*(0.5+0.5*roll);
    float fleck = smoothstep(0.66,0.84,crest)*detail;
    float wave = (crest-0.5)*detail + (broad-0.5)*0.46;
    float body = mix(0.62,1.0,smoothstep(0.0,0.32,depth));
    vec3 low = beach ? vec3(0.074,0.216,0.285)
             : river ? vec3(0.094,0.123,0.164)
             : tears ? vec3(0.24,0.022,0.069) : vec3(0.047,0.115,0.166);
    vec3 high = beach ? vec3(0.225,0.543,0.541)
              : river ? vec3(0.183,0.271,0.284)
              : tears ? vec3(0.58,0.056,0.112) : vec3(0.17,0.31,0.33);
    vec3 glint = tears ? vec3(1.0,0.46,0.36) : vec3(0.76,0.89,0.98);
    float shallows = (1.0 - depth) * (1.0 - depth);
    vec3 colour = mix(low,high,0.10+0.86*shallows+wave*0.75);
    if (!beach) colour *= body;
    vec3 reflection = beach ? vec3(0.55,0.56,0.61)
                    : tears ? vec3(0.61,0.18,0.22) : vec3(0.34,0.45,0.5);
    colour = mix(colour,reflection,clamp(0.04+sky*0.70+wave*0.45,0.0,1.0));
    float stripe = max(0.0, dot(ray.xz, normalize(vec2(-1.0,-0.27))));
    float glimmer = pow(stripe,24.0);
    float shine = (breakers ? 0.32 + 1.5*glimmer + broad*0.55
                         : 0.13 + 0.44*glimmer + broad*0.38)*fleck;
    float alpha = 1.0;
    if (beach) {
        // Leave the sand and painted lip of the A1 tile visible. A second,
        // broken line of foam washes up the shallows behind that lip.
        float wash = depth*16.0 + crossWind*0.35 + broad*1.1;
        float foam = 1.0-smoothstep(0.035,0.26,abs(wash-2.1-0.62*swell.y));
        shine += foam*detail*smoothstep(0.15,0.76,flecks)*(0.41+0.29*crossWind);
        alpha = smoothstep(0.024,0.112,depth);
    } else if (kind == RIVER || kind == HARBOUR) {
        // A broken rim laps against the shaded feet of piles and hulls.
        float rim = abs(light-0.72+wave*0.22+roll*0.08);
        shine += (1.0-smoothstep(0.01,0.09,rim))*detail*flecks*0.35;
    } else if (tears) {
        alpha = 0.51;
    } else if (kind == MARKET) {
        alpha = 0.20 + 0.10*sky;
    } else if (kind == BANK) {
        alpha = 0.80;
    }
    alpha = max(alpha,shore.z);
    colour = mix(colour,glint,min(0.92,shine))*exposure;
    fragColor = vec4(mix(colour,FogColor.rgb,fog*FogColor.a),alpha);
}
