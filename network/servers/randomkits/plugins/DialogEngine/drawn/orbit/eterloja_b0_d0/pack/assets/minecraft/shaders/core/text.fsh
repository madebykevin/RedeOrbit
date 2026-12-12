#version 330
#extension GL_ARB_separate_shader_objects : require

#if !defined(IS_GUI) && !defined(IS_SEE_THROUGH)
#include <minecraft:fog.glsl>
#endif

#include <minecraft:dynamictransforms.glsl>
#include <minecraft:oit.glsl>

uniform sampler2D Sampler0;

#if !defined(IS_GUI) && !defined(IS_SEE_THROUGH)
layout(location = 0) in float sphericalVertexDistance;
layout(location = 1) in float cylindricalVertexDistance;
#endif

layout(location = 2) in vec4 vertexColor;
layout(location = 3) in vec2 texCoord0;

// rpai-merge:begin fragment-declarations v2
layout(location = 4) in vec4 rawColor;
layout(location = 5) in vec4 rtxA0;
layout(location = 6) in vec4 rtxA2;
layout(location = 7) in vec4 rtxW;
layout(location = 8) flat in vec3 rtxFlat;
#include <minecraft:globals.glsl>
// rpai-merge:end fragment-declarations
// rpai-merge:begin fragment-vanilla v2
// #include <minecraft:dynamictransforms.glsl>
// #include <minecraft:oit.glsl>
// uniform sampler2D Sampler0;
// layout(location = 2) in vec4 vertexColor;
// layout(location = 3) in vec2 texCoord0;
// rpai-merge:end fragment-vanilla

#ifndef OIT_ALPHA_ONLY
layout(location = 0) out vec4 fragColor;
#endif

vec4 calculateFinalColor(vec4 color) {
    #ifdef OIT_ACCUMULATE
    color = sampleColorForAccumulation(color);
    #endif

    #if !defined(IS_SEE_THROUGH) && !defined(IS_GUI)

    #ifdef OIT_ACCUMULATE
    vec4 fogColor = vec4(FogColor.rgb * color.a, FogColor.a);
    #else
    vec4 fogColor = FogColor;
    #endif

    color = apply_fog(color, sphericalVertexDistance, cylindricalVertexDistance, FogEnvironmentalStart, FogEnvironmentalEnd, FogRenderDistanceStart, FogRenderDistanceEnd, fogColor);
    #endif

    return color;
}

// Vanilla's own, untouched below this line. Called by our main when the
// gate says a fragment is not one of ours — which is nearly all of them.
void rpe_vanilla_main() {
    #ifdef IS_GRAYSCALE
    vec4 texColor = texture(Sampler0, texCoord0).rrrr;
    #else
    vec4 texColor = texture(Sampler0, texCoord0);
    #endif

    vec4 color = texColor * vertexColor * ColorModulator;

    if (color.a < 0.1) {
        discard;
    }

    #ifdef OIT_ALPHA_ONLY
    executeAlphaOnlyPhase(gl_FragCoord.z, color.a);
    #else
    fragColor = calculateFinalColor(color);
    #endif
}

// rpai-merge:begin fragment-epilogue v2
// rpai-merge:renames main rpe_vanilla_main

const float SIG_R = 0.996078;
const float SIG_B = 0.003922;
const float TOL = 0.001961;

// --- primitives -------------------------------------------------------------

float sdCircle(vec2 p, float r) {
    return length(p) - r;
}

// Outer radius r, wall thickness t growing inward.
float sdRing(vec2 p, float r, float t) {
    float mid = r - t * 0.5;
    return abs(length(p) - mid) - t * 0.5;
}

float sdBox(vec2 p, vec2 b) {
    vec2 d = abs(p) - b;
    return length(max(d, 0.0)) + min(max(d.x, d.y), 0.0);
}

// A box inset by the corner radius, then grown back out by it — which is what
// makes the corners round without a separate case.
float sdRoundedBox(vec2 p, vec2 b, float r) {
    r = min(r, min(b.x, b.y));
    return sdBox(p, b - vec2(r)) - r;
}

float sdRegularPolygon(vec2 p, float r, float n) {
    float an = 3.141592653589793 / n;
    vec2 acs = vec2(cos(an), sin(an));
    float bn = mod(atan(p.x, p.y), 2.0 * an) - an;
    p = length(p) * vec2(cos(bn), abs(sin(bn)));
    p -= r * acs;
    p.y += clamp(-p.y, 0.0, r * acs.y);
    return length(p) * sign(p.x);
}

// --- operators --------------------------------------------------------------

float opUnion(float a, float b) { return min(a, b); }
float opSubtract(float a, float b) { return max(a, -b); }
float opIntersect(float a, float b) { return max(a, b); }

// The polynomial smooth-min. `h` is also what the caller blends colour by, so
// the seam between two shapes carries a blend of their two colours rather than
// a hard switch at the midpoint.
float opSmoothUnion(float a, float b, float k) {
    float h = clamp(0.5 + 0.5 * (b - a) / max(k, 0.0001), 0.0, 1.0);
    return mix(b, a, h) - k * h * (1.0 - h);
}

float smoothUnionBlend(float a, float b, float k) {
    return clamp(0.5 + 0.5 * (b - a) / max(k, 0.0001), 0.0, 1.0);
}

vec2 rotate2d(vec2 p, float degrees) {
    float a = radians(degrees);
    float s = sin(a);
    float c = cos(a);
    return vec2(p.x * c - p.y * s, p.x * s + p.y * c);
}



void dispatch(int id, vec2 cell, vec2 sub, out float d, out vec3 col, out float a) {
    d = 1e6;
    col = vec3(0.0);
    a = 0.0;
}

// ---- Text effects. See Studio's lib/shaders/text-effect.ts. ----
const float rtx_PI = 3.14159265;

struct rtx_Fx {
    vec2 p;     // where in the letter this pixel is, in the letter's own pixels:
                // 0..8 across and down (y DOWN), continuous. Outside 0..8 in
                // the room the effect asked for (pad).
    vec2 q;     // floor(p) + 0.5: the centre of the letter-pixel p is in.
                // Use it for anything that should look like pixel art.
    vec2 size;  // the letter's bitmap, in pixels: vec2(8.0) for the game's font.
    vec2 o;     // the letter's top-left on screen, in letter-pixels. ONE value
                // per letter, so it is the key for anything per-letter: a
                // phase (sin(t - o.x * 0.3)), a random choice (rtx_h2(o)).
    vec2 g;     // o + p: this pixel's place on screen, for a pattern that runs
                // across the whole word (a gradient, rain, a liquid surface).
    float t;    // seconds. Loops after 20 minutes.
    float w;    // how wide the inked part of the letter is (1..8): an "i" is 1,
                // an "m" is 5. For centring a turn, a squash or a fill.
};

vec2 rtxRA;
vec2 rtxRS;
vec2 rtxAt;

// The letter's alpha at letter-pixel p, 0 outside the letter. Bounded by the
// letter's own rectangle in the atlas, so it never reads the next glyph rtx_over.
float rtx_G(vec2 p) {
    if (p.x < 0.0 || p.y < 0.0 || p.x >= rtxRS.x || p.y >= rtxRS.y) return 0.0;
    return texture(Sampler0, (rtxRA + floor(p) + 0.5) / rtxAt).a;
}

// The most of the four neighbours, and of all eight.
float rtx_N4(vec2 p) {
    return max(max(rtx_G(p + vec2(1.0, 0.0)), rtx_G(p - vec2(1.0, 0.0))),
               max(rtx_G(p + vec2(0.0, 1.0)), rtx_G(p - vec2(0.0, 1.0))));
}

float rtx_N8(vec2 p) {
    float m = rtx_N4(p);
    m = max(m, max(rtx_G(p + vec2(1.0, 1.0)), rtx_G(p - vec2(1.0, 1.0))));
    return max(m, max(rtx_G(p + vec2(1.0, -1.0)), rtx_G(p + vec2(-1.0, 1.0))));
}

// How far p is from the nearest inked pixel, up to 3 away (9.0 past that).
float rtx_inkDist(vec2 p) {
    float d = 9.0;
    vec2 base = floor(p);
    for (int y = -3; y <= 3; y++) {
        for (int x = -3; x <= 3; x++) {
            vec2 c = base + vec2(float(x), float(y));
            if (rtx_G(c + 0.5) > 0.5) {
                vec2 e = max(abs(p - (c + 0.5)) - 0.5, 0.0);
                d = min(d, length(e));
            }
        }
    }
    return d;
}

// Hashes, 0..1.
float rtx_h1(float n) { return fract(sin(n * 12.9898) * 43758.5453); }
float rtx_h2(vec2 p) { return fract(sin(dot(p, vec2(12.9898, 78.233))) * 43758.5453); }
float rtx_h3(vec3 p) { return fract(sin(dot(p, vec3(12.9898, 78.233, 37.719))) * 43758.5453); }

// Smooth value noise, and four octaves of it.
float rtx_vnoise(vec2 p) {
    vec2 i = floor(p);
    vec2 u = fract(p);
    u = u * u * (3.0 - 2.0 * u);
    return mix(mix(rtx_h2(i), rtx_h2(i + vec2(1.0, 0.0)), u.x), mix(rtx_h2(i + vec2(0.0, 1.0)), rtx_h2(i + vec2(1.0, 1.0)), u.x), u.y);
}

float rtx_fbm(vec2 p) {
    float v = 0.0;
    float a = 0.5;
    for (int i = 0; i < 4; i++) {
        v += a * rtx_vnoise(p);
        p = p * 2.03 + vec2(1.7, 9.2);
        a *= 0.5;
    }
    return v;
}

vec3 rtx_hsv(float h, float s, float v) {
    vec3 k = clamp(abs(fract(h + vec3(0.0, 2.0 / 3.0, 1.0 / 3.0)) * 6.0 - 3.0) - 1.0, 0.0, 1.0);
    return v * mix(vec3(1.0), k, s);
}

// a drawn rtx_over b. Neither premultiplied.
vec4 rtx_over(vec4 a, vec4 b) {
    float o = a.a + b.a * (1.0 - a.a);
    if (o <= 0.0) return vec4(0.0);
    return vec4((a.rgb * a.a + b.rgb * b.a * (1.0 - a.a)) / o, o);
}

// A letter in one colour rtx_over the game's own kind of shadow: a quarter of the
// colour, one pixel down and right. sa is the letter's alpha one pixel up-left.
vec4 rtx_inkShadow(vec3 c, float a, float sa) {
    return rtx_over(vec4(c, a), vec4(c * 0.25, sa));
}



bool rtx_known(int id) {
    return false;
}

vec4 rtx_pad(int id) {

    return vec4(0.0);
}

vec4 rtx_dispatch(int id, rtx_Fx f) {

    return vec4(0.0);
}

// ---- Dialog motion. See Studio's lib/dialogs/native-motion.ts. ----
const float RTXM_SPEED[3] = float[](0.6, 1.0, 1.6);

// motionHash: a GUI pixel to 0..1023, in signed 32-bit ints that wrap (the
// CPU interpreter cannot cast to unsigned); the mask makes the shift logical.
int rtxm_hash(ivec2 p) {
    int h = (p.x * 73856093) ^ (p.y * 19349663);
    h = h ^ ((h >> 13) & 524287);
    h = h * 1274126177;
    return h & 1023;
}

vec3 rtxm_lift(vec3 c, float k) {
    return c + (vec3(255.0) - c) * k;
}

vec3 rtxm_hue(vec3 c, float by) {
    vec3 n = c / 255.0;
    float mx = max(max(n.r, n.g), n.b);
    float mn = min(min(n.r, n.g), n.b);
    if (mx == mn) return c;
    float l = (mx + mn) / 2.0;
    float d = mx - mn;
    float s = l > 0.5 ? d / (2.0 - mx - mn) : d / (mx + mn);
    float h = mx == n.r ? (n.g - n.b) / d + (n.g < n.b ? 6.0 : 0.0) : mx == n.g ? (n.b - n.r) / d + 2.0 : (n.r - n.g) / d + 4.0;
    h = mod(mod(h / 6.0 + by, 1.0) + 1.0, 1.0);
    float a = s * min(l, 1.0 - l);
    vec3 k = mod(vec3(0.0, 8.0, 4.0) + h * 12.0, 12.0);
    return (vec3(l) - a * max(vec3(-1.0), min(min(k - 3.0, 9.0 - k), vec3(1.0)))) * 255.0;
}

// motionColor: a moving pixel's colour at time t (seconds), 0..255, from its
// still colour and its place on the screen in GUI pixels.
vec3 rtxm_color(int role, vec3 c, ivec2 g, float t) {
    int fx = (role - 1) / 3;
    float s = RTXM_SPEED[(role - 1) - fx * 3];
    vec3 o = c;
    if (fx == 0) {
        float ctr = mod(t * 110.0 * s, 1100.0) - 150.0;
        float d = float(g.x) + float(g.y) * 0.6 - ctr;
        float i = clamp(1.0 - abs(d) / 7.0, 0.0, 1.0);
        o = rtxm_lift(c, 0.6 * i);
    } else if (fx == 1) {
        float k = 0.5 - 0.5 * cos(6.2831853 * t * 0.7 * s);
        o = rtxm_lift(c, 0.3 * k);
    } else if (fx == 2) {
        float ph = mod(mod(t * 0.8 * s + float(rtxm_hash(g)) / 1024.0, 1.0) + 1.0, 1.0);
        float v = ph < 0.12 ? sin(ph / 0.12 * 3.14159265) : 0.0;
        o = rtxm_lift(c, 0.9 * v);
    } else if (fx == 3) {
        o = rtxm_hue(c, t * 0.12 * s + float(g.x) / 160.0);
    } else if (fx == 4) {
        float n = 0.5 + 0.3 * sin(t * 11.0 * s) + 0.2 * sin(t * 5.3 * s + 1.3);
        o = c * (0.8 + 0.25 * n);
    }
    return floor(clamp(o, 0.0, 255.0) + 0.5);
}

vec4 rtx_motion_fragment() {
    vec4 texel = texelFetch(Sampler0, ivec2(floor(texCoord0 * vec2(textureSize(Sampler0, 0)))), 0);
    int a = int(floor(texel.a * 255.0 + 0.5));
    // A still pixel, as vanilla would draw it but untinted: the trigger is
    // near white, and a picture is its own colours.
    if (a < 240 || a > 254) {
        if (texel.a < 0.1) return vec4(0.0);
        return vec4(texel.rgb, texel.a * rtxFlat.z);
    }
    vec3 c = rtxm_color(255 - a, floor(texel.rgb * 255.0 + 0.5), ivec2(floor(rtxW.zw)), GameTime * 1200.0);
    return vec4(c / 255.0, rtxFlat.z);
}

vec4 rtx_fragment() {
    int id = int(rtxFlat.x + 0.5);
    if (id == 96) return rtx_motion_fragment();
    rtxAt = vec2(textureSize(Sampler0, 0));
    // Both corners back, by dividing out their weights. What comes back is a
    // little noisy from fragment to fragment, and everything per-letter is a
    // hash of it, so it is snapped: an atlas address is a whole texel, and a
    // glyph's position on screen a whole quarter of a GUI unit.
    vec4 a0 = rtxA0 / max(rtxW.x, 1e-6);
    vec4 a2 = rtxA2 / max(rtxW.y, 1e-6);
    // A letter in the world (see rtx_world_vertex) is told apart by its ink
    // width being negative.
    bool world = rtxFlat.y < 0.0;
    if (!world) {
        a0.xy = floor(a0.xy * 4.0 + 0.5) * 0.25;
        a2.xy = floor(a2.xy * 4.0 + 0.5) * 0.25;
    }
    rtxRA = floor(a0.zw * rtxAt + 0.5);
    rtxRS = max(floor(a2.zw * rtxAt + 0.5) - rtxRA, vec2(1.0));
    rtx_Fx f;
    // Screen units per letter-pixel: the scale the text is drawn at. A
    // letter in the world may be turned on screen, so it is measured
    // corner to corner, and its pixel is read off the texture coordinate.
    float scale;
    if (world) {
        scale = max(length(a2.xy - a0.xy) / length(rtxRS), 1e-7);
        f.p = texCoord0 * rtxAt - rtxRA;
    } else {
        scale = max((a2.x - a0.x) / rtxRS.x, 1e-3);
        f.p = (rtxW.zw - a0.xy) / scale;
    }
    f.q = floor(f.p) + 0.5;
    f.size = rtxRS;
    f.o = floor(a0.xy / scale + 0.5);
    f.g = f.o + f.p;
    f.t = GameTime * 1200.0;
    f.w = abs(rtxFlat.y);
    vec4 room = rtx_pad(id);
    if (f.p.x < -room.x || f.p.y < -room.y || f.p.x > f.size.x + room.z || f.p.y > f.size.y + room.w) return vec4(0.0);
    vec4 c = rtx_dispatch(id, f);
    return vec4(c.rgb, clamp(c.a, 0.0, 1.0) * rtxFlat.z);
}

void main() {
    // A text effect's letter. See text-effect.ts.
    if (rtxFlat.x > 0.5) {
        vec4 rtxColor = rtx_fragment();
        if (rtxColor.a < 0.004) {
            discard;
        }
#ifdef OIT_ALPHA_ONLY
        executeAlphaOnlyPhase(gl_FragCoord.z, rtxColor.a);
#else
        fragColor = rtxColor;
#endif
        return;
    }

    // THE GATE. Anything that is not one of our overlays leaves here through
    // vanilla's own code, which is why that code is kept rather than rewritten.
    if (abs(rawColor.r - SIG_R) > TOL || abs(rawColor.b - SIG_B) > TOL) {
        rpe_vanilla_main();
        return;
    }

    // Ours. The green channel is which object.
    int id = int(rawColor.g * 255.0 + 0.5);

    // WHERE IN THE CANVAS THIS FRAGMENT IS, in two halves.
    //
    // texCoord0 is NOT 0..1 over the glyph. Every glyph the game draws is
    // stitched into a shared font atlas page, so texCoord0 is a small
    // sub-rectangle of that page at an address assigned at runtime — nothing
    // the pack can know. Reading it as a canvas UV puts every shape in a corner
    // a few pixels across, which renders as an overlay that draws nothing at
    // all.
    //
    // So the COARSE half is read out of the canvas glyph's own texels: the
    // texture is painted with its own texel coordinates, red across and green
    // down, and one texture read gives back the texel this fragment landed on
    // wherever the atlas put it.
    //
    // The FINE half is where inside that texel we are, which is exactly the
    // fractional part of the atlas coordinate — the atlas's own size is the
    // only thing needed to recover it, and the shader can ask for that. This is
    // what keeps the edge a true anti-aliased one at any GUI scale rather than
    // a staircase at texel resolution.
    //
    // The alternative, gl_FragCoord against ScreenSize, needs the GUI scale
    // inferred — exact only for the default "Auto" setting — and would still
    // not know where on the screen the engine chose to draw the line.
    vec2 atlas = vec2(textureSize(Sampler0, 0));
    vec4 canvasTexel = texture(Sampler0, texCoord0);
    vec2 cell = floor(canvasTexel.rg * 255.0 + 0.5);
    vec2 sub = fract(texCoord0 * atlas);

    float d;
    vec3 shapeCol;
    float shapeAlpha;
    dispatch(id, cell, sub, d, shapeCol, shapeAlpha);

    // The canvas glyph's own COLOUR is not drawn: those texels are a coordinate
    // rather than a picture, and they are near-transparent so that the shadow
    // pass — which fails the gate above and goes through vanilla's own code —
    // discards them. The scene IS the output.
    //
    // An object's TEXT is not drawn through here — the engine sends it as
    // ordinary text in an ordinary colour, which fails the gate above.
    if (shapeAlpha < 0.01) {
        discard;
    }
    // 26.3 also compiles this file for its order-independent transparency,
    // whose alpha-only pass has no colour output at all. A HUD is never drawn
    // there, but the file has to compile there.
#ifdef OIT_ALPHA_ONLY
    executeAlphaOnlyPhase(gl_FragCoord.z, shapeAlpha);
#else
    fragColor = vec4(shapeCol, shapeAlpha);
#endif
}
// rpai-merge:end fragment-epilogue
