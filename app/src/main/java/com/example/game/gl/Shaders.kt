package com.example.game.gl

import android.opengl.GLES30
import android.util.Log

/**
 * OpenGL ES 3.0 GLSL shaders for Society 7v7.
 * All pow() calls guard against negative bases and all varyings match strictly.
 */
object Shaders {

    private const val TAG = "SocietyShaders"

    /** Set before compiling: 8-bit targets store color as sqrt(c / 4) to keep highlights and avoid banding. */
    var hdrTargets: Boolean = true

    fun compileProgram(vertexSrc: String, fragmentSrc: String): Int {
        val prelude = "#version 300 es\n" + (if (hdrTargets) "#define HDR_TARGET 1\n" else "")
        val vs = compileShader(GLES30.GL_VERTEX_SHADER, vertexSrc)
        val fs = compileShader(GLES30.GL_FRAGMENT_SHADER, fragmentSrc.replaceFirst("#version 300 es\n", prelude))
        val program = GLES30.glCreateProgram()
        GLES30.glAttachShader(program, vs)
        GLES30.glAttachShader(program, fs)
        GLES30.glLinkProgram(program)
        val status = IntArray(1)
        GLES30.glGetProgramiv(program, GLES30.GL_LINK_STATUS, status, 0)
        if (status[0] == 0) {
            val log = GLES30.glGetProgramInfoLog(program)
            Log.e(TAG, "Program link error: $log")
            GLES30.glDeleteProgram(program)
            throw RuntimeException("Shader link error: $log")
        }
        GLES30.glDeleteShader(vs)
        GLES30.glDeleteShader(fs)
        return program
    }

    private fun compileShader(type: Int, src: String): Int {
        val shader = GLES30.glCreateShader(type)
        GLES30.glShaderSource(shader, src)
        GLES30.glCompileShader(shader)
        val status = IntArray(1)
        GLES30.glGetShaderiv(shader, GLES30.GL_COMPILE_STATUS, status, 0)
        if (status[0] == 0) {
            val log = GLES30.glGetShaderInfoLog(shader)
            Log.e(TAG, "Shader compile error ($type): $log")
            GLES30.glDeleteShader(shader)
            throw RuntimeException("Shader compile error: $log")
        }
        return shader
    }

    /** Color encoding shared by every scene and post-processing shader. */
    private const val COLOR_IO = """
vec3 toLinear(vec3 c) { c = max(c, vec3(0.0)); return c * (c * (c * 0.305306 + 0.682171) + 0.012523); }
#ifdef HDR_TARGET
vec3 encodeScene(vec3 c) { return min(c, vec3(48.0)); }
vec3 decodeScene(vec3 c) { return c; }
#else
vec3 encodeScene(vec3 c) { return sqrt(clamp(c * 0.25, 0.0, 1.0)); }
vec3 decodeScene(vec3 c) { return c * c * 4.0; }
#endif
"""

    /** Floodlight rig shared by all lit surfaces: a shadowed key light, a cool back light and a soft fill. */
    private const val LIGHTING = """
uniform highp sampler2DShadow uShadowMap;
uniform mat4 uShadowVP;
uniform float uShadowTexel;

const vec3 KEY_DIR = vec3(-0.4459, 0.7927, 0.4162);
const vec3 BACK_DIR = vec3(0.5388, 0.6466, -0.5400);
const vec3 FILL_DIR = vec3(0.6202, 0.6202, 0.4803);
const vec3 KEY_COL = vec3(3.05, 2.88, 2.55);
const vec3 BACK_COL = vec3(1.15, 1.36, 1.70);
const vec3 FILL_COL = vec3(0.55, 0.60, 0.70);

float keyShadow(vec3 wp, vec3 n) {
    vec3 q = (uShadowVP * vec4(wp + n * 0.035, 1.0)).xyz * 0.5 + 0.5;
    if (q.x < 0.0 || q.x > 1.0 || q.y < 0.0 || q.y > 1.0 || q.z > 1.0) return 1.0;
    float t = uShadowTexel * 1.35;
    float sum = 2.0 * texture(uShadowMap, q);
    sum += texture(uShadowMap, q + vec3( t,  0.0, 0.0));
    sum += texture(uShadowMap, q + vec3(-t,  0.0, 0.0));
    sum += texture(uShadowMap, q + vec3(0.0,  t, 0.0));
    sum += texture(uShadowMap, q + vec3(0.0, -t, 0.0));
    sum += texture(uShadowMap, q + vec3( t,  t, 0.0) * 0.75);
    sum += texture(uShadowMap, q + vec3(-t,  t, 0.0) * 0.75);
    sum += texture(uShadowMap, q + vec3( t, -t, 0.0) * 0.75);
    sum += texture(uShadowMap, q + vec3(-t, -t, 0.0) * 0.75);
    return sum * 0.1;
}

float ggx(vec3 n, vec3 v, vec3 l, float a2, float f0) {
    vec3 h = normalize(l + v);
    float nh = max(dot(n, h), 0.0);
    float lh = max(dot(l, h), 0.05);
    float d = nh * nh * (a2 - 1.0) + 1.0;
    float fres = f0 + (1.0 - f0) * exp2(-8.0 * lh);
    return a2 * fres / (4.0 * d * d * max(lh * lh, 0.1) * (sqrt(a2) * 2.0 + 1.0) * 0.8);
}

vec3 ambientLight(vec3 n) {
    vec3 sky = vec3(0.17, 0.22, 0.33);
    vec3 turf = vec3(0.045, 0.085, 0.03);
    return mix(turf, sky, n.y * 0.5 + 0.5);
}

vec3 litSurface(vec3 n, vec3 v, vec3 albedo, float rough, float f0, float wrap, float sh) {
    float a2 = max(rough * rough * rough * rough, 0.002);
    float k = max((dot(n, KEY_DIR) + wrap) / (1.0 + wrap), 0.0);
    float b = max((dot(n, BACK_DIR) + wrap) / (1.0 + wrap), 0.0);
    float f = max((dot(n, FILL_DIR) + wrap) / (1.0 + wrap), 0.0);
    float ks = max(dot(n, KEY_DIR), 0.0) * sh;
    vec3 diff = albedo * 0.3183 * (KEY_COL * k * sh + BACK_COL * b + FILL_COL * f);
    vec3 spec = KEY_COL * ks * ggx(n, v, KEY_DIR, a2, f0) + BACK_COL * b * ggx(n, v, BACK_DIR, a2, f0);
    float nv = max(dot(n, v), 0.0);
    float edge = f0 + (1.0 - rough) * 0.6 * exp2(-9.0 * nv);
    vec3 r = reflect(-v, n);
    vec3 env = ambientLight(r) * edge * 1.6;
    return diff + albedo * ambientLight(n) + min(spec, vec3(9.0)) + env;
}
"""

    private const val DIGITS = """
float barSdf(vec2 p, vec2 c, vec2 h) {
    vec2 d = abs(p - c) - h;
    return max(d.x, d.y);
}

// Block-style shirt digit built from seven bars. The cell spans x in [-1, 1] and y in [-1.7, 1.7].
float digitSdf(vec2 p, int d) {
    int masks[10] = int[10](63, 6, 91, 79, 102, 109, 125, 7, 127, 111);
    int m = masks[d];
    float t = 0.30;
    float r = 10.0;
    if ((m & 1) != 0) r = min(r, barSdf(p, vec2(0.0, 1.4), vec2(1.0, t)));
    if ((m & 2) != 0) r = min(r, barSdf(p, vec2(0.7, 0.7), vec2(t, 1.0)));
    if ((m & 4) != 0) r = min(r, barSdf(p, vec2(0.7, -0.7), vec2(t, 1.0)));
    if ((m & 8) != 0) r = min(r, barSdf(p, vec2(0.0, -1.4), vec2(1.0, t)));
    if ((m & 16) != 0) r = min(r, barSdf(p, vec2(-0.7, -0.7), vec2(t, 1.0)));
    if ((m & 32) != 0) r = min(r, barSdf(p, vec2(-0.7, 0.7), vec2(t, 1.0)));
    if ((m & 64) != 0) r = min(r, barSdf(p, vec2(0.0, 0.0), vec2(1.0, t)));
    return r;
}
"""

    // =========================================================================
    // 1. STYLIZED SMOOTH 3D CHARACTER SHADER
    // =========================================================================
    const val STANDARD_VS = """#version 300 es
precision highp float;
layout(location = 0) in vec3 aPos;
layout(location = 1) in vec3 aNormal;
layout(location = 2) in vec2 aUv;

uniform mat4 uModel;
uniform mat4 uViewProj;

out vec3 vWorldPos;
out vec3 vWorldNormal;
out vec3 vLocalPos;
out vec2 vUv;

void main() {
    vec4 wp = uModel * vec4(aPos, 1.0);
    vWorldPos = wp.xyz;
    vWorldNormal = normalize(mat3(uModel) * aNormal);
    vLocalPos = aPos;
    vUv = aUv;
    gl_Position = uViewProj * wp;
}
"""

    const val CHARACTER_FS = """#version 300 es
precision highp float;
$COLOR_IO$LIGHTING

in vec3 vWorldPos;
in vec3 vWorldNormal;
in vec3 vLocalPos;
in vec2 vUv;

uniform vec3 uCamPos;
uniform vec3 uBaseColor;
uniform vec3 uAccentColor;
uniform int uPattern;
uniform float uShininess;
uniform float uRimStrength;
uniform float uAlpha;
uniform int uNumber;

out vec4 fragColor;

$DIGITS
float shieldSdf(vec2 p, vec2 size) {
    // Pointed heraldic football crest SDF centered at (0,0)
    vec2 q = vec2(abs(p.x) / size.x, p.y / size.y);
    float topEdge = q.y - 0.85;
    float sideWidth = mix(0.95, 0.08, clamp((-q.y + 0.25) / 1.25, 0.0, 1.0));
    float sideEdge = q.x - sideWidth;
    float bottomEdge = -q.y - 1.0;
    return max(max(topEdge, sideEdge), bottomEdge);
}

void main() {
    vec3 N = normalize(vWorldNormal);
    vec3 V = normalize(uCamPos - vWorldPos);

    if (uPattern == 4) {
        float nv = clamp(1.0 - max(dot(N, V), 0.0), 0.0001, 1.0);
        float fres = pow(nv, 1.6);
        vec3 col = toLinear(mix(uBaseColor, uAccentColor, fres * 0.6)) * 2.2;
        fragColor = vec4(encodeScene(col), uAlpha);
        return;
    }

    vec3 albedo = uBaseColor;
    float roughnessSpec = max(uShininess, 8.0);
    float specBoost = 1.0;
    float sssAmount = 0.0;
    bool isHair = false;

    // -------------------------------------------------------------------------
    // PATTERN 10: EXPRESSIVE PIXAR EYES (Sclera + Brown Radial Iris + Dual Catchlights)
    // -------------------------------------------------------------------------
    if (uPattern == 10) {
        // Mirror local X around each eye center (+/-0.355, -0.025)
        float eyeSign = vLocalPos.x >= 0.0 ? 1.0 : -1.0;
        vec2 ep = vec2((vLocalPos.x - eyeSign * 0.355), (vLocalPos.y + 0.025));
        // Slight inward gaze alignment
        ep.x -= eyeSign * 0.010;
        float r = length(ep);
        float ang = atan(ep.y, ep.x);

        // Soft upper eyelid ambient shadow on porcelain sclera
        float lidShadow = smoothstep(0.06, 0.22, ep.y) * 0.16;
        vec3 col = vec3(0.97, 0.97, 0.98) * (1.0 - lidShadow);

        // Rich warm dark-brown Pixar iris
        float irisOuter = 1.0 - smoothstep(0.132, 0.146, r);
        if (irisOuter > 0.001) {
            float fibers = 0.5 + 0.5 * sin(ang * 26.0 + r * 32.0);
            float limbal = smoothstep(0.105, 0.142, r);
            float lowerGlow = smoothstep(0.04, -0.12, ep.y) * (1.0 - limbal);
            vec3 irisCol = mix(vec3(0.24, 0.12, 0.05), vec3(0.46, 0.24, 0.09), lowerGlow * 0.78 + fibers * 0.16);
            irisCol = mix(irisCol, vec3(0.07, 0.03, 0.02), limbal * 0.85);
            col = mix(col, irisCol, irisOuter);
        }

        // Deep jet-black pupil
        float pupil = 1.0 - smoothstep(0.074, 0.086, r);
        col = mix(col, vec3(0.03, 0.02, 0.02), pupil);

        // Crisp dual Pixar studio catchlights (makes eyes sparkle with life!)
        float g1 = 1.0 - smoothstep(0.026, 0.040, length(ep - vec2(0.048, 0.056)));
        float g2 = 1.0 - smoothstep(0.012, 0.022, length(ep - vec2(-0.046, -0.048)));
        vec3 lit = litSurface(N, V, toLinear(col), 0.16, 0.04, 0.45, mix(keyShadow(vWorldPos, N), 1.0, 0.5));
        vec3 finalEye = lit * 1.15 + vec3(1.7) * clamp(g1 * 0.96 + g2 * 0.40, 0.0, 1.0);
        fragColor = vec4(encodeScene(finalEye), uAlpha);
        return;
    }

    // -------------------------------------------------------------------------
    // PATTERN 11: SILKY LAYERED ANISOTROPIC HAIR
    // -------------------------------------------------------------------------
    if (uPattern == 11) {
        isHair = true;
        float strands = sin(vUv.x * 145.0 + sin(vUv.y * 18.0) * 1.4) * 0.5 + 0.5;
        float fine = sin(vUv.x * 290.0 - vUv.y * 10.0) * 0.5 + 0.5;
        albedo = (uBaseColor * 1.18 + 0.045) * (0.74 + strands * 0.30 + fine * 0.12);
        N = normalize(N + vec3(strands - 0.5, 0.0, fine - 0.5) * 0.16);
        roughnessSpec = 6.0;
        specBoost = 0.75;
    }

    // -------------------------------------------------------------------------
    // PATTERN 12: TAILORED RAGLAN V-NECK JERSEY + LEFT-CHEST CREST & GOLD STAR
    // -------------------------------------------------------------------------
    if (uPattern == 12) {
        // Subtle breathable athletic knit micro-texture
        float knit = sin(vLocalPos.x * 130.0) * sin(vLocalPos.y * 130.0) * 0.016;
        albedo = uBaseColor + vec3(knit);

        // Raglan black shoulders sweeping diagonally from collar down to underarms
        float raglanDiag = vLocalPos.y + abs(vLocalPos.x) * 0.92 - 0.58;
        float raglanMask = smoothstep(-0.015, 0.025, raglanDiag);
        albedo = mix(albedo, uAccentColor, raglanMask);

        // Crisp V-neck dark collar trim on front (+Z) and round back collar (-Z)
        if (vLocalPos.z > -0.02) {
            float vLine = vLocalPos.y - (0.31 + abs(vLocalPos.x) * 0.72);
            float vTrim = smoothstep(-0.012, 0.012, vLine) * (1.0 - smoothstep(0.055, 0.075, vLine));
            float innerCollar = smoothstep(0.045, 0.065, vLine);
            albedo = mix(albedo, uAccentColor * 0.92, max(vTrim, innerCollar));
        } else {
            float backCollar = smoothstep(0.41, 0.44, vLocalPos.y);
            albedo = mix(albedo, uAccentColor, backCollar);

            // Shirt number, contrasting with the kit and outlined for readability.
            if (uNumber > 0 && vLocalPos.z < -0.1) {
                vec2 np = vec2(-vLocalPos.x, vLocalPos.y + 0.03) / 0.135;
                float dn;
                if (uNumber > 9) {
                    dn = min(digitSdf(np - vec2(-1.22, 0.0), uNumber / 10), digitSdf(np - vec2(1.22, 0.0), uNumber % 10));
                } else {
                    dn = digitSdf(np, uNumber);
                }
                float fwN = max(fwidth(dn), 0.03);
                float luma = dot(uBaseColor, vec3(0.30, 0.59, 0.11));
                vec3 ink = luma > 0.52 ? vec3(0.05, 0.06, 0.09) : vec3(0.97, 0.97, 0.95);
                albedo = mix(albedo, vec3(1.0) - ink, (1.0 - smoothstep(0.20 - fwN, 0.20 + fwN, dn)) * 0.55);
                albedo = mix(albedo, ink, 1.0 - smoothstep(-fwN, fwN, dn));
            }
        }

        // Subtle stitched bottom hem seam
        float hemSeam = 1.0 - smoothstep(0.0, 0.014, abs(vLocalPos.y + 0.405));
        albedo *= (1.0 - hemSeam * 0.12);

        // Crisp Left-Chest Club Shield Crest + Gold Star (+X, +Z)
        if (vLocalPos.z > 0.18 && vLocalPos.x > -0.02) {
            vec2 cp = vec2(vLocalPos.x - 0.215, vLocalPos.y - 0.125);
            float dShield = shieldSdf(cp, vec2(0.095, 0.115));
            float fwS = max(fwidth(dShield), 0.02);
            float outerBorder = 1.0 - smoothstep(0.04 - fwS, 0.04 + fwS, dShield);
            float innerField = 1.0 - smoothstep(-0.09 - fwS, -0.09 + fwS, dShield);
            if (outerBorder > 0.01) {
                vec3 crestCol = vec3(0.95, 0.96, 0.98); // crisp white outer trim
                if (innerField > 0.01) {
                    float isHeader = smoothstep(0.025, 0.040, cp.y);
                    float stripes = step(0.0, sin(cp.x * 165.0));
                    vec3 stripeCol = mix(vec3(0.08, 0.09, 0.11), vec3(0.95, 0.96, 0.98), stripes);
                    vec3 headerCol = vec3(0.09, 0.10, 0.13);
                    // Subtle white horizontal lettering bar inside crest header
                    float textBar = (1.0 - smoothstep(0.0, 0.014, abs(cp.y - 0.056))) *
                                    (1.0 - smoothstep(0.048, 0.062, abs(cp.x)));
                    headerCol = mix(headerCol, vec3(0.95, 0.96, 0.98), textBar * 0.85);
                    crestCol = mix(crestCol, mix(stripeCol, headerCol, isHeader), innerField);
                }
                albedo = mix(albedo, crestCol, outerBorder);
            }
            // Bright gold 5-point star directly above the crest!
            vec2 sp = vec2(vLocalPos.x - 0.215, vLocalPos.y - 0.275);
            float sa = atan(sp.y, sp.x) + 1.5708;
            float sr = length(sp);
            float starR = 0.024 + 0.013 * cos(sa * 5.0);
            float starMask = 1.0 - smoothstep(starR - 0.008, starR + 0.008, sr);
            albedo = mix(albedo, vec3(1.0, 0.84, 0.16), starMask);
        }

        roughnessSpec = 16.0;
        specBoost = 0.45;
    }

    // -------------------------------------------------------------------------
    // PATTERN 13 & 17: TAILORED ATHLETIC SHORTS WITH RED HEM TRIM (17 = Left thigh mini-crest!)
    // -------------------------------------------------------------------------
    if (uPattern == 13 || uPattern == 17) {
        float knit = sin(vLocalPos.x * 110.0) * sin(vLocalPos.y * 110.0) * 0.012;
        albedo = uBaseColor + vec3(knit);
        // Signature colored bottom trim band (crimson red on home kit!)
        float hemBand = 1.0 - smoothstep(-0.36, -0.32, vLocalPos.y);
        albedo = mix(albedo, uAccentColor, hemBand);

        if (uPattern == 17 && vLocalPos.z > 0.25) {
            vec2 scp = vec2(vLocalPos.x - 0.14, vLocalPos.y + 0.02);
            float dMini = shieldSdf(scp, vec2(0.11, 0.14));
            float fwM = max(fwidth(dMini), 0.025);
            float mBorder = 1.0 - smoothstep(0.05 - fwM, 0.05 + fwM, dMini);
            float mInner = 1.0 - smoothstep(-0.10 - fwM, -0.10 + fwM, dMini);
            if (mBorder > 0.01) {
                float mStripes = step(0.0, sin(scp.x * 130.0));
                vec3 mCol = mix(vec3(0.95, 0.96, 0.98), mix(vec3(0.08, 0.09, 0.11), vec3(0.95, 0.96, 0.98), mStripes), mInner);
                albedo = mix(albedo, mCol, mBorder);
            }
            vec2 msp = vec2(vLocalPos.x - 0.14, vLocalPos.y - 0.17);
            float mStar = 1.0 - smoothstep(0.032, 0.044, length(msp));
            albedo = mix(albedo, vec3(1.0, 0.84, 0.16), mStar);
        }

        roughnessSpec = 14.0;
        specBoost = 0.35;
    }

    // -------------------------------------------------------------------------
    // PATTERN 14: PRO STRIPED SNEAKER / CLEAT (White Midsole, Toe Cap, Twin Stripes, Red Collar)
    // -------------------------------------------------------------------------
    if (uPattern == 14) {
        albedo = uBaseColor;
        // Off-white rounded rubber toe cap at front (+Z)
        float toeCap = smoothstep(0.50, 0.56, vLocalPos.z - vLocalPos.y * 0.48);
        albedo = mix(albedo, vec3(0.95, 0.94, 0.91), toeCap);

        // Two crisp diagonal white athletic side stripes on both sides of sneaker!
        float sideMask = smoothstep(0.24, 0.32, abs(vLocalPos.x)) *
                         smoothstep(-0.14, -0.06, vLocalPos.y) *
                         (1.0 - smoothstep(0.28, 0.36, vLocalPos.y));
        float diag = vLocalPos.z - vLocalPos.y * 0.62;
        float stripe1 = 1.0 - smoothstep(0.055, 0.075, abs(diag - 0.14));
        float stripe2 = 1.0 - smoothstep(0.055, 0.075, abs(diag + 0.11));
        albedo = mix(albedo, vec3(0.96, 0.96, 0.94), sideMask * max(stripe1, stripe2));

        // Red inner padded ankle collar trim around top heel rim
        float collarTrim = smoothstep(0.32, 0.38, vLocalPos.y) * (1.0 - smoothstep(-0.08, 0.18, vLocalPos.z));
        albedo = mix(albedo, vec3(0.78, 0.12, 0.14), collarTrim);

        // Thick off-white rubber midsole wrapping entire bottom base
        float midsole = 1.0 - smoothstep(-0.18, -0.13, vLocalPos.y);
        float soleSeam = 1.0 - smoothstep(0.0, 0.018, abs(vLocalPos.y + 0.155));
        albedo = mix(albedo, vec3(0.94, 0.93, 0.89), midsole);
        albedo *= (1.0 - soleSeam * 0.18);

        roughnessSpec = 38.0;
        specBoost = 0.85;
    }

    // -------------------------------------------------------------------------
    // PATTERN 15 & 16: SOFT PIXAR SUBSURFACE SKIN (16 = Face with subtle rosy cheeks)
    // -------------------------------------------------------------------------
    if (uPattern == 15 || uPattern == 16) {
        sssAmount = 0.42;
        roughnessSpec = 22.0;
        specBoost = 0.42;
        if (uPattern == 16 && vLocalPos.z > 0.15) {
            // Soft rosy warm cheek blush just like the reference portrait!
            float dCheekL = length((vLocalPos.xy - vec2(0.48, -0.25)) / vec2(0.26, 0.19));
            float dCheekR = length((vLocalPos.xy - vec2(-0.48, -0.25)) / vec2(0.26, 0.19));
            float blush = (exp(-dCheekL * dCheekL) + exp(-dCheekR * dCheekR)) * smoothstep(0.2, 0.65, vLocalPos.z);
            albedo = mix(albedo, vec3(0.92, 0.48, 0.40), blush * 0.24);

            // Subtle warm pinkish nose tip warmth
            float dNose = length((vLocalPos.xy - vec2(0.0, -0.17)) / vec2(0.15, 0.11));
            albedo = mix(albedo, vec3(0.90, 0.52, 0.44), exp(-dNose * dNose) * 0.12);

            // Subtle warm crease shadow under chin/eyelids
            float underChin = smoothstep(-0.68, -0.94, vLocalPos.y) * 0.10;
            albedo *= (1.0 - underChin);
        }
    }

    // Fabric folds: low, wide ripples that only touch cloth.
    if (uPattern == 12 || uPattern == 13 || uPattern == 17) {
        float fold = sin(vLocalPos.y * 13.0 + vLocalPos.x * 9.0) * 0.5 + sin(vLocalPos.y * 21.0 - vLocalPos.x * 15.0 + 1.7) * 0.35;
        N = normalize(N + vec3(fold * 0.10, fold * 0.05, 0.0) * smoothstep(0.1, -0.35, vLocalPos.y));
    }

    vec3 base = toLinear(albedo);
    float rough = clamp(sqrt(2.0 / (roughnessSpec + 2.0)) * 1.35, 0.22, 0.85);
    float sh = keyShadow(vWorldPos, N);
    if (uPattern == 16) sh = mix(sh, 1.0, 0.45); // hair shadow stays soft on the face
    float wrap = sssAmount > 0.01 ? 0.50 : 0.15;
    vec3 lit = litSurface(N, V, base, rough, 0.04 * specBoost, wrap, sh);

    if (sssAmount > 0.01) {
        // Light bleeding through skin turns the shadow edge warm.
        float s = (dot(N, KEY_DIR) + 0.06) * 2.6;
        lit += base * vec3(0.75, 0.22, 0.12) * exp(-s * s) * sssAmount * (0.20 + 0.40 * sh);
    }
    if (isHair) {
        vec3 T = normalize(cross(N, vec3(0.0, 1.0, 0.05)));
        float th = dot(T, normalize(KEY_DIR + V));
        float sinTH = sqrt(max(1.0 - th * th, 0.0001));
        float band = pow(sinTH, 60.0) * max(dot(N, KEY_DIR), 0.0);
        lit += (base * 1.5 + vec3(0.015)) * band * sh;
    }

    // Back-light rim separates players from the pitch.
    float rimBase = clamp(1.0 - max(dot(N, V), 0.0), 0.0, 1.0);
    float rim = rimBase * rimBase * rimBase * uRimStrength * max(dot(N, BACK_DIR) * 0.7 + 0.45, 0.0);
    lit += vec3(0.80, 0.95, 1.20) * rim * 0.55;

    // Ground contact darkening on legs and boots.
    lit *= mix(0.62, 1.0, smoothstep(0.0, 0.55, vWorldPos.y));

    fragColor = vec4(encodeScene(lit), uAlpha);
}
"""

    // =========================================================================
    // 1B. SKINNED PLAYER MODEL (10 bones, kit / skin / hair recolored through a mask)
    // =========================================================================
    private const val SKINNING = """
layout(location = 0) in vec3 aPos;
layout(location = 1) in vec3 aNormal;
layout(location = 2) in vec2 aUv;
layout(location = 3) in vec4 aBone;
layout(location = 4) in vec4 aWeight;
layout(location = 5) in float aHair;
uniform mat4 uBones[10];
uniform mat4 uModel;
uniform mat4 uViewProj;
uniform float uHairVolume;

mat4 skinMatrix() {
    return uBones[int(aBone.x)] * aWeight.x + uBones[int(aBone.y)] * aWeight.y
         + uBones[int(aBone.z)] * aWeight.z + uBones[int(aBone.w)] * aWeight.w;
}
vec3 styledPosition() { return aPos + aNormal * aHair * uHairVolume; }
"""

    const val PLAYER_VS = """#version 300 es
precision highp float;
$SKINNING
out vec3 vWorldPos;
out vec3 vWorldNormal;
out vec3 vLocalPos;
out vec3 vLocalNormal;
out vec2 vUv;
void main() {
    mat4 skin = uModel * skinMatrix();
    vec4 wp = skin * vec4(styledPosition(), 1.0);
    vWorldPos = wp.xyz;
    vWorldNormal = mat3(skin) * aNormal;
    vLocalPos = aPos;
    vLocalNormal = aNormal;
    vUv = aUv;
    gl_Position = uViewProj * wp;
}
"""

    const val PLAYER_SHADOW_VS = """#version 300 es
precision highp float;
$SKINNING
void main() { gl_Position = uViewProj * (uModel * (skinMatrix() * vec4(styledPosition(), 1.0))); }
"""

    const val PLAYER_FS = """#version 300 es
precision highp float;
$COLOR_IO$LIGHTING$DIGITS

in vec3 vWorldPos;
in vec3 vWorldNormal;
in vec3 vLocalPos;
in vec3 vLocalNormal;
in vec2 vUv;

uniform vec3 uCamPos;
uniform sampler2D uSkinTex;
uniform sampler2D uMask;      // r = shirt / shorts trim, g = dark cloth, boots or hair, b = skin
uniform vec3 uColors[8];      // shirt, sleeves, shorts, trim, socks, boots, skin, hair
uniform int uNumber;
uniform float uCrest;         // 1 keeps the crest painted on the original texture
uniform float uGloves;
uniform float uRim;

out vec4 fragColor;

void main() {
    vec3 tex = texture(uSkinTex, vUv).rgb;
    vec3 mask = texture(uMask, vUv).rgb;
    float y = vLocalPos.y;
    float luma = dot(tex, vec3(0.30, 0.59, 0.11));

    // Other clubs do not wear the crests painted on the original shirt and shorts.
    if (uCrest < 0.5 && vLocalPos.z > 0.0) {
        vec2 c = abs(vLocalPos.xy - vec2(0.062, 0.062)) - vec2(0.036, 0.055);
        float k = 1.0 - smoothstep(-0.014, 0.0, max(c.x, c.y));
        mask = mix(mask, vec3(1.0, 0.0, 0.0), k);
        luma = mix(luma, 0.59, k);
        vec2 q = abs(vLocalPos.xy - vec2(0.090, -0.225)) - vec2(0.035, 0.034);
        if (max(q.x, q.y) < 0.0) { mask = vec3(0.0, 1.0, 0.0); luma = 0.05; }
    }

    // Texture detail survives as a brightness factor on top of the chosen color.
    float isTrim = step(y, -0.205);
    vec3 cloth = isTrim > 0.5 ? uColors[3] : uColors[0];
    float clothShade = isTrim > 0.5 ? clamp(luma / 0.20, 0.6, 1.3) : clamp(luma / 0.63, 0.35, 1.25);
    vec3 dark = y > 0.19 ? uColors[7] : y > -0.10 ? uColors[1] : y > -0.297 ? uColors[2] : y > -0.408 ? uColors[4] : uColors[5];
    float darkShade = y > 0.19 ? clamp(0.62 + luma * 3.6, 0.6, 1.9) : clamp(0.86 + luma * 2.2, 0.8, 1.4);

    vec3 albedo = tex;
    albedo = mix(albedo, cloth * clothShade, mask.r);
    albedo = mix(albedo, dark * darkShade, mask.g);
    albedo = mix(albedo, clamp(tex * uColors[6] / vec3(0.93, 0.68, 0.53), 0.0, 1.0), mask.b);

    float isSkin = mask.b;
    float isHair = y > 0.19 ? mask.g : 0.0;
    if (uGloves > 0.5 && y < -0.075 && y > -0.24 && abs(vLocalPos.x) > 0.128) {
        albedo = vec3(0.95, 0.96, 0.97) * clamp(luma / 0.60, 0.7, 1.1);
        isSkin = 0.0;
    }

    // Shirt number on the back.
    if (uNumber > 0 && vLocalNormal.z < -0.25 && y > -0.12 && y < 0.11 && abs(vLocalPos.x) < 0.10) {
        vec2 np = vec2(-vLocalPos.x, y + 0.012) / 0.034;
        float dn = uNumber > 9
            ? min(digitSdf(np - vec2(-1.22, 0.0), uNumber / 10), digitSdf(np - vec2(1.22, 0.0), uNumber % 10))
            : digitSdf(np, uNumber);
        float fw = max(fwidth(dn), 0.03);
        float bright = dot(uColors[0], vec3(0.30, 0.59, 0.11));
        vec3 ink = bright > 0.52 ? vec3(0.05, 0.06, 0.09) : vec3(0.97, 0.97, 0.95);
        albedo = mix(albedo, vec3(1.0) - ink, (1.0 - smoothstep(0.20 - fw, 0.20 + fw, dn)) * 0.55);
        albedo = mix(albedo, ink * clothShade, 1.0 - smoothstep(-fw, fw, dn));
    }

    vec3 N = normalize(vWorldNormal);
    vec3 V = normalize(uCamPos - vWorldPos);
    vec3 base = toLinear(albedo);
    bool eye = mask.b < 0.4 && mask.g < 0.4 && y > 0.225 && y < 0.300 && vLocalPos.z > 0.04;
    float rough = eye ? 0.16 : mix(mix(0.76, 0.54, isSkin), 0.64, isHair);
    if (y < -0.408) rough = 0.42;

    float sh = keyShadow(vWorldPos, N);
    if (y > 0.19) sh = mix(sh, 1.0, 0.40); // the fringe casts a soft shadow on the face
    vec3 lit = litSurface(N, V, base, rough, eye ? 0.05 : 0.035, mix(0.18, 0.50, isSkin), sh);

    // Light bleeding through skin turns the shadow edge warm.
    float s = (dot(N, KEY_DIR) + 0.06) * 2.6;
    lit += base * vec3(0.75, 0.22, 0.12) * exp(-s * s) * isSkin * 0.15;
    lit += base * vec3(0.13, 0.15, 0.18) * isSkin;

    float edge = clamp(1.0 - max(dot(N, V), 0.0), 0.0, 1.0);
    lit += vec3(0.80, 0.95, 1.20) * edge * edge * edge * uRim * max(dot(N, BACK_DIR) * 0.7 + 0.45, 0.0);
    lit *= mix(0.62, 1.0, smoothstep(0.0, 0.55, vWorldPos.y));
    fragColor = vec4(encodeScene(lit), 1.0);
}
"""

    // =========================================================================
    // 2. SINGLE-DRAW-CALL BATCHED STADIUM & CHEERING CROWD SHADER
    // =========================================================================
    const val STATIC_ARENA_VS = """#version 300 es
precision highp float;
layout(location = 0) in vec3 aPos;
layout(location = 1) in vec3 aNormal;
layout(location = 2) in vec3 aColor;  // negative red = club shirt, see StadiumBuilder
layout(location = 3) in vec2 aAnim;   // x = bounce weight, y = phase or negative material id

uniform mat4 uViewProj;
uniform float uTime;
uniform float uCheerAmp;
uniform float uCheerFreq;
uniform vec3 uHomeColor;
uniform vec3 uAwayColor;

out vec3 vWorldPos;
out vec3 vWorldNormal;
out vec3 vColor;
flat out float vMaterial;

void main() {
    vec3 pos = aPos;
    if (aAnim.x > 0.001) {
        // Each fan jumps on their own, while a slow wave travels along the stand.
        float wave = 0.55 + 0.45 * sin(uTime * 1.3 + aPos.x * 0.22 + aPos.z * 0.22);
        pos.y += abs(sin(uTime * uCheerFreq + aAnim.y)) * uCheerAmp * aAnim.x * wave;
        pos.x += sin(uTime * uCheerFreq * 0.5 + aAnim.y * 2.0) * uCheerAmp * 0.18 * aAnim.x;
    }
    vWorldPos = pos;
    vWorldNormal = aNormal;
    vColor = aColor;
    if (aColor.r < -2.0) vColor = uAwayColor * aColor.g;
    else if (aColor.r < 0.0) vColor = uHomeColor * aColor.g;
    vMaterial = aAnim.y;
    gl_Position = uViewProj * vec4(pos, 1.0);
}
"""

    const val STATIC_ARENA_FS = """#version 300 es
precision highp float;
$COLOR_IO$LIGHTING

in vec3 vWorldPos;
in vec3 vWorldNormal;
in vec3 vColor;
flat in float vMaterial;

uniform vec3 uCamPos;
uniform float uTime;

out vec4 fragColor;

float hash(vec2 p) {
    p = fract(p * vec2(123.34, 456.21));
    p += dot(p, p + 45.32);
    return fract(p.x * p.y);
}

void main() {
    vec3 N = normalize(vWorldNormal);
    vec3 toCam = uCamPos - vWorldPos;
    float dist = length(toCam);
    vec3 V = toCam / dist;
    vec3 col;

    if (vMaterial < -1.5) {
        // Buildings: facades with a grid of windows, some of them lit.
        float side = abs(N.x) > 0.5 ? vWorldPos.z : vWorldPos.x;
        vec2 cell = vec2(side / 1.15, vWorldPos.y / 1.45);
        vec2 id = floor(cell);
        vec2 f = fract(cell);
        vec2 fw = fwidth(cell) + 0.001;
        float win = smoothstep(0.16 - fw.x, 0.16 + fw.x, f.x) * (1.0 - smoothstep(0.84 - fw.x, 0.84 + fw.x, f.x))
                  * smoothstep(0.26 - fw.y, 0.26 + fw.y, f.y) * (1.0 - smoothstep(0.80 - fw.y, 0.80 + fw.y, f.y));
        float h = hash(id + floor(vMaterial * 97.0));
        float lit = step(0.63, h);
        vec3 glow = mix(vec3(1.0, 0.62, 0.26), vec3(0.62, 0.80, 1.0), step(0.90, h)) * (0.25 + 0.75 * fract(h * 37.0));
        vec3 wall = toLinear(vColor) * (ambientLight(N) * 1.7 + 0.10);
        col = mix(wall, wall * 0.45 + glow * lit * 0.95, win * (1.0 - abs(N.y)));
    } else if (vMaterial < -0.5) {
        col = vColor * (vColor.r > 0.9 ? 16.0 : 0.95);
    } else {
        float rough = 0.72;
        col = litSurface(N, V, toLinear(vColor), rough, 0.04, 0.15, 1.0);
        // The stands sit outside the main light pools.
        float outside = smoothstep(17.8, 27.0, max(abs(vWorldPos.x) - 9.0, abs(vWorldPos.z)));
        col *= mix(1.0, 0.62, outside);
        // Light from the LED boards spills onto the first rows.
        float spill = exp(-max(vWorldPos.y - 0.6, 0.0) * 0.55) * smoothstep(17.0, 17.6, max(abs(vWorldPos.x) - 9.0, abs(vWorldPos.z)));
        col += toLinear(vColor) * vec3(0.08, 0.13, 0.20) * spill;
    }

    float fog = smoothstep(52.0, 135.0, dist) * 0.62;
    col = mix(col, vec3(0.020, 0.036, 0.075), fog);
    fragColor = vec4(encodeScene(col), 1.0);
}
"""

    /** Depth-only pass: static meshes use an identity model matrix. */
    const val SHADOW_VS = """#version 300 es
precision highp float;
layout(location = 0) in vec3 aPos;
uniform mat4 uModel;
uniform mat4 uViewProj;
void main() { gl_Position = uViewProj * (uModel * vec4(aPos, 1.0)); }
"""

    const val SHADOW_FS = """#version 300 es
precision mediump float;
void main() { }
"""

    const val LED_VS = """#version 300 es
precision highp float;
layout(location = 0) in vec3 aPos;
layout(location = 2) in vec2 aUv;
uniform mat4 uViewProj;
out vec2 vUv;
void main() { vUv = aUv; gl_Position = uViewProj * vec4(aPos, 1.0); }
"""

    const val LED_FS = """#version 300 es
precision highp float;
$COLOR_IO
in vec2 vUv;
uniform sampler2D uText;
uniform float uTime;
uniform float uGoal;
uniform vec3 uHomeColor;
out vec4 fragColor;

void main() {
    const float DOTS = 11.0; // LED rows per board
    float row = uGoal > 0.5 ? 1.0 : 0.0;
    float used = uGoal > 0.5 ? ${SurfaceTextures.LED_GOAL_TEXELS}.0 : ${SurfaceTextures.LED_LOOP_TEXELS}.0;
    vec2 dots = vec2(vUv.x * DOTS + uTime * (uGoal > 0.5 ? 16.0 : 5.0), vUv.y * DOTS);
    vec2 texel = vec2(mod(dots.x, used), dots.y - 2.0);
    float inside = step(0.0, texel.y) * step(texel.y, 7.0);
    float ink = texture(uText, vec2(texel.x / ${SurfaceTextures.LED_WIDTH}.0, (texel.y + row * 8.0) / 16.0)).r * inside;

    // Slow color panels; the whole ring flashes in club colors after a goal.
    float panel = floor((vUv.x + uTime * 0.45) / 8.0);
    float pick = mod(panel, 4.0);
    vec3 bg = pick < 0.5 ? vec3(0.02, 0.10, 0.42) : pick < 1.5 ? vec3(0.01, 0.28, 0.20) : pick < 2.5 ? vec3(0.42, 0.05, 0.08) : vec3(0.10, 0.04, 0.34);
    vec3 fg = pick < 0.5 ? vec3(1.0, 1.0, 1.0) : pick < 1.5 ? vec3(1.0, 0.86, 0.22) : pick < 2.5 ? vec3(1.0, 0.95, 0.90) : vec3(0.35, 0.95, 1.0);
    if (uGoal > 0.5) {
        float flash = 0.5 + 0.5 * sin(uTime * 14.0 + vUv.x * 0.5);
        bg = mix(vec3(0.02), toLinear(uHomeColor) * 1.1 + 0.03, flash);
        fg = vec3(1.0, 0.82, 0.18);
    }
    bg *= 0.75 + 0.45 * sin(vUv.y * 3.14159);
    vec3 col = mix(bg * 1.3, fg * 2.3, smoothstep(0.25, 0.75, ink));

    // The dot grid appears only when a LED covers a few pixels.
    vec2 fw = fwidth(dots);
    vec2 c = fract(dots) - 0.5;
    float led = 1.0 - smoothstep(0.30, 0.48, length(c));
    col *= mix(1.0, 0.25 + 1.35 * led, 1.0 - smoothstep(0.12, 0.45, max(fw.x, fw.y)));
    fragColor = vec4(encodeScene(col), 1.0);
}
"""

    // =========================================================================
    // 3. ANALYTICALLY ANTI-ALIASED LUSH 3D TURF PITCH + SHADOWS + P1 RING
    // =========================================================================
    const val TURF_VS = """#version 300 es
precision highp float;
layout(location = 0) in vec3 aPos;
layout(location = 1) in vec3 aNormal;
layout(location = 2) in vec2 aUv;

uniform mat4 uViewProj;
uniform float uTime;
out vec3 vWorldPos;
out vec3 vNormalIn;
out vec2 vBlade; // x = height along the blade, y = random; plane vertices keep y at 0

void main() {
    vec3 pos = aPos;
    vBlade = vec2(0.0);
    if (aPos.y > 0.0 || abs(aNormal.x) + abs(aNormal.z) > 0.0001) {
        vBlade = vec2(aUv.x, 0.25 + 0.75 * aUv.y);
        pos.x += sin(uTime * 1.7 + aPos.x * 2.0 + aPos.z) * 0.010 * aUv.x;
    }
    vWorldPos = pos;
    vNormalIn = aNormal;
    gl_Position = uViewProj * vec4(pos, 1.0);
}
"""

    /** Pitch layout shared by the flat turf and the close-up blades. */
    private const val PITCH_LAYOUT = """
float aaLine(float d, float halfWidth) {
    float fw = max(fwidth(d), 0.010);
    return 1.0 - smoothstep(halfWidth - fw, halfWidth + fw, abs(d));
}

float pitchLines(vec2 p) {
    float halfLen = 24.0;
    float halfWid = 15.0;
    float ax = abs(p.x);
    float ay = abs(p.y);
    bool inPitch = (ax <= halfLen + 0.14) && (ay <= halfWid + 0.14);
    // Analytically anti-aliased crisp chalk field lines
    float lineMask = 0.0;
    float lw = 0.085;

    if (ax <= halfLen + 0.15) {
        lineMask = max(lineMask, aaLine(ay - halfWid, lw));
    }
    if (ay <= halfWid + 0.15) {
        lineMask = max(lineMask, aaLine(ax - halfLen, lw));
        lineMask = max(lineMask, aaLine(p.x, lw));
    }

    float rCenter = length(p);
    lineMask = max(lineMask, aaLine(rCenter - 4.6, lw));
    float fwSpot = max(fwidth(rCenter), 0.015);
    lineMask = max(lineMask, 1.0 - smoothstep(0.26 - fwSpot, 0.26 + fwSpot, rCenter));

    float penInnerX = halfLen - 6.8;
    float penHalfW = 7.4;
    if (ay <= penHalfW + lw) {
        lineMask = max(lineMask, aaLine(ax - penInnerX, lw));
    }
    if (ax >= penInnerX - lw && ax <= halfLen + lw) {
        lineMask = max(lineMask, aaLine(ay - penHalfW, lw));
    }

    float goalBoxX = halfLen - 2.6;
    float goalBoxHalfW = 3.8;
    if (ay <= goalBoxHalfW + lw) {
        lineMask = max(lineMask, aaLine(ax - goalBoxX, lw));
    }
    if (ax >= goalBoxX - lw && ax <= halfLen + lw) {
        lineMask = max(lineMask, aaLine(ay - goalBoxHalfW, lw));
    }

    vec2 penSpot = vec2(halfLen - 4.8, 0.0);
    float dPenSpot = length(vec2(ax, p.y) - penSpot);
    lineMask = max(lineMask, 1.0 - smoothstep(0.18, 0.24, dPenSpot));
    if (ax < penInnerX) {
        lineMask = max(lineMask, aaLine(dPenSpot - 3.6, lw));
    }

    float dCorner = length(vec2(ax - halfLen, ay - halfWid));
    if (inPitch) {
        lineMask = max(lineMask, aaLine(dCorner - 1.0, lw));
    }

    return clamp(lineMask, 0.0, 1.0);
}
"""

    const val TURF_FS = """#version 300 es
precision highp float;
$COLOR_IO$LIGHTING$PITCH_LAYOUT

in vec3 vWorldPos;
in vec3 vNormalIn;
in vec2 vBlade;

uniform vec3 uCamPos;
uniform float uTime;
uniform sampler2D uGrass;
uniform vec4 uShadows[15];
uniform int uShadowCount;
uniform vec4 uP1Ring;
uniform vec4 uShotAim; // xy = unit aim dir on XZ, z = charge (0..1), w = sweetSpot (0/1)
uniform vec4 uDrillTarget; // xy = world XZ, z = radius (0 if off), w = mode (1=pass cyan, 2=dribble gold, 3=finish orange)

out vec4 fragColor;

void main() {
    vec2 p = vWorldPos.xz;
    float ax = abs(p.x);
    float ay = abs(p.y);
    vec3 toCam = uCamPos - vWorldPos;
    float dist = length(toCam);
    vec3 V = toCam / dist;

    vec4 fine = texture(uGrass, p * 0.62);
    vec4 mid = texture(uGrass, p.yx * 0.17 + 0.31);
    float broad = texture(uGrass, p * 0.021).g;
    float clumps = texture(uGrass, p * 0.075 + 0.5).g;

    // Mowing pattern: blades lean away in one stripe and towards the camera in the next.
    float stripe = smoothstep(-0.10, 0.10, sin(p.x * 3.14159265 / 3.4285));
    float cross_ = smoothstep(-0.10, 0.10, sin(p.y * 3.14159265 / 3.75));
    float mow = stripe * 0.78 + cross_ * 0.22;

    vec3 grass = mix(vec3(0.030, 0.115, 0.022), vec3(0.082, 0.225, 0.040), mow);
    grass *= 0.62 + fine.r * 0.62 + (mid.r - 0.4) * 0.35;
    grass *= 0.80 + broad * 0.40;
    grass = mix(grass, grass * vec3(1.35, 1.10, 0.75), smoothstep(0.55, 0.85, clumps) * 0.45);

    // Worn areas in front of the goals and around the center spot.
    vec2 g = vec2(ax - 22.6, ay * 0.75);
    float wear = exp(-dot(g, g) / 6.5) * 0.75 + exp(-dot(p, p) / 5.0) * 0.30;
    grass = mix(grass, vec3(0.150, 0.150, 0.060) * (0.6 + fine.r * 0.7), clamp(wear * (0.25 + clumps * 0.95), 0.0, 0.7));

    float outDist = max(ax - 24.0, ay - 15.0);
    vec3 apron = vec3(0.020, 0.080, 0.030) * (0.65 + fine.r * 0.65);
    grass = mix(grass, apron, smoothstep(0.10, 0.30, outDist));
    float track = smoothstep(2.25, 2.40, outDist);
    vec3 floorCol = vec3(0.040, 0.046, 0.058) * (0.75 + mid.g * 0.55);
    grass = mix(grass, floorCol, track);

    float lines = pitchLines(p) * (1.0 - 0.28 * smoothstep(0.55, 0.15, fine.r)) * (1.0 - 0.55 * vBlade.x);
    vec3 albedo = mix(grass, vec3(0.80, 0.83, 0.80), lines);

    vec3 N;
    float rough;
    float occl = 1.0;
    if (vBlade.y > 0.0) {
        N = normalize(vNormalIn * vec3(1.0, 1.0, 1.0) + vec3(0.0, 0.4, 0.0));
        albedo *= mix(0.45, 1.75, vBlade.x) * (0.70 + 0.6 * vBlade.y);
        rough = 0.55;
    } else {
        float detail = (1.0 - smoothstep(10.0, 60.0, dist)) * (1.0 - track) * 0.55;
        N = normalize(vec3((fine.b - 0.5) * detail * 1.6 + (mow - 0.5) * 0.08 * (1.0 - track), 1.0, (fine.a - 0.5) * detail * 1.6));
        rough = mix(0.80, 0.70, track);
    }

    // Four floodlight pools with a gentle falloff towards the corners and the outside.
    float pool = 0.70;
    vec2 q = vec2(ax - 13.0, ay - 6.5);
    pool += 0.42 * exp(-dot(q, q) / 210.0);
    pool *= mix(1.0, 0.36, smoothstep(2.0, 13.0, outDist));

    // Floodlights around the pitch give every player a faint star of extra shadows.
    float contact = 0.0;
    float star = 0.0;
    for (int i = 0; i < 15; i++) {
        if (i >= uShadowCount) break;
        vec4 s = uShadows[i];
        vec2 d = p - s.xy;
        float d2 = dot(d, d);
        if (d2 > 9.0) continue;
        contact = max(contact, exp(-d2 / (s.z * s.z * 0.34)) * s.w);
        for (int k = 0; k < 3; k++) {
            vec2 dir = k == 0 ? vec2(-0.78, 0.62) : k == 1 ? vec2(-0.72, -0.69) : vec2(0.86, 0.50);
            float along = dot(d, dir);
            float side = dot(d, vec2(-dir.y, dir.x));
            float len = s.z * 3.0;
            float w = s.z * 0.42 * (1.0 + max(along, 0.0) * 0.25);
            star += exp(-side * side / (w * w)) * smoothstep(-0.15, 0.10, along) * (1.0 - smoothstep(len * 0.35, len, along)) * s.w;
        }
    }

    float sh = keyShadow(vWorldPos, vec3(0.0, 1.0, 0.0));
    vec3 color = litSurface(N, V, albedo, rough, 0.018, 0.10, sh) * pool;
    color *= 1.0 - clamp(star, 0.0, 1.0) * 0.17;
    color *= 1.0 - contact * 0.55;

    // LED boards reflect softly on the ground next to them.
    float led = exp(-abs(abs(p.y + 17.3)) * 0.55) * step(ax, 25.0) + exp(-abs(ax - 26.3) * 0.55) * smoothstep(3.0, 5.0, ay) * step(ay, 16.5);
    color += (albedo + 0.02) * vec3(0.16, 0.30, 0.55) * clamp(led, 0.0, 1.0);

    // P1 Turf Indicator Ring (pulses Gold -> Fiery Orange-Red on Sweet-Spot shot charge!)
    vec2 dp1 = p - uP1Ring.xy;
    float dP1 = length(dp1);
    float charge = uShotAim.z;
    float isSweet = uShotAim.w;
    float pulse = 0.95 + 0.07 * sin(uTime * (5.0 + charge * 9.0));
    float ringRadius = (0.92 + charge * 0.16) * pulse;
    float ringLine = aaLine(dP1 - ringRadius, 0.062 + charge * 0.03);
    float ringDelta = (dP1 - ringRadius) * 4.2;
    float ringGlow = exp(-(ringDelta * ringDelta)) * (0.52 + charge * 0.35);
    vec3 baseP1Col = mix(vec3(0.20, 0.96, 0.34), vec3(0.50, 1.0, 0.42), uP1Ring.w);
    vec3 chargeCol = mix(vec3(1.0, 0.84, 0.14), vec3(1.0, 0.24, 0.06), isSweet);
    vec3 p1Color = mix(baseP1Col, chargeCol, smoothstep(0.05, 0.45, charge));
    p1Color = toLinear(p1Color);
    color = mix(color, p1Color * 2.0, clamp(ringLine * 0.92, 0.0, 1.0));
    color += p1Color * ringGlow * 0.22;

    // Dynamic On-Turf Shot Aim Arrow while charging CHUTE!
    if (charge > 0.04) {
        vec2 dir = uShotAim.xy;
        float dLen = length(dir);
        if (dLen > 0.01) {
            dir /= dLen;
            vec2 side = vec2(-dir.y, dir.x);
            float proj = dot(dp1, dir);
            float perp = abs(dot(dp1, side));
            float arrowLen = 1.45 + charge * 4.2;
            float shaft = smoothstep(0.92, 1.05, proj) * (1.0 - smoothstep(arrowLen - 0.5, arrowLen, proj)) *
                          (1.0 - smoothstep(0.11, 0.19, perp));
            float headWidth = max(0.0, (arrowLen + 0.55 - proj) * 0.72);
            float head = step(arrowLen - 0.55, proj) * (1.0 - smoothstep(arrowLen + 0.48, arrowLen + 0.62, proj)) *
                         (1.0 - smoothstep(headWidth - 0.06, headWidth + 0.04, perp));
            float arrowMask = max(shaft, head) * (0.45 + 0.55 * charge);
            color = mix(color, toLinear(chargeCol) * 2.2, clamp(arrowMask * 0.88, 0.0, 1.0));
        }
    }

    if (uP1Ring.z > 0.01) {
        float waveR = 0.95 + (1.0 - uP1Ring.z) * 2.8;
        float wave = aaLine(dP1 - waveR, 0.08) * uP1Ring.z;
        color = mix(color, vec3(0.30, 1.6, 2.0), wave * 0.9);
    }

    // Glowing 3D Training Drill Target Ring / Checkpoint Gate on the pitch
    if (uDrillTarget.z > 0.05) {
        vec2 dtP = p - uDrillTarget.xy;
        float dT = length(dtP);
        float baseR = uDrillTarget.z;
        float pulseR = baseR * (0.94 + 0.07 * sin(uTime * 6.0));
        float outerRing = aaLine(dT - pulseR, 0.16);
        float innerWaveR = fract(uTime * 0.85) * baseR;
        float innerRing = aaLine(dT - innerWaveR, 0.08) * (1.0 - innerWaveR / max(baseR, 0.1));
        float fillGlow = (1.0 - smoothstep(0.0, baseR * 1.15, dT)) * 0.28;
        vec3 drillCol = vec3(0.15, 0.92, 1.0); // 1 = Passing Cyan
        if (uDrillTarget.w > 1.5 && uDrillTarget.w < 2.5) {
            drillCol = vec3(1.0, 0.84, 0.14);  // 2 = Dribbling Gold Gate
        } else if (uDrillTarget.w >= 2.5) {
            drillCol = vec3(1.0, 0.42, 0.12);  // 3 = Finishing Orange Target
        }
        float mask = clamp(outerRing * 0.95 + innerRing * 0.72 + fillGlow, 0.0, 1.0);
        color = mix(color, toLinear(drillCol) * 1.9, mask);
    }

    float fog = smoothstep(52.0, 135.0, dist) * 0.62;
    color = mix(color, vec3(0.020, 0.036, 0.075), fog);
    fragColor = vec4(encodeScene(color), 1.0);
}
"""

    // =========================================================================
    // 4. PROCEDURAL GLOSSY 3D SOCCER BALL
    // =========================================================================
    const val BALL_FS = """#version 300 es
precision highp float;
$COLOR_IO$LIGHTING

in vec3 vWorldPos;
in vec3 vWorldNormal;
in vec3 vLocalPos;
in vec2 vUv;

uniform vec3 uCamPos;

out vec4 fragColor;

void main() {
    vec3 p = normalize(vLocalPos);
    float phi = 1.61803398875;
    float inv = 1.0 / sqrt(1.0 + phi * phi);
    float a = inv;
    float b = phi * inv;

    float maxDot = -1.0;
    maxDot = max(maxDot, abs(dot(p, vec3(0.0, a, b))));
    maxDot = max(maxDot, abs(dot(p, vec3(0.0, a, -b))));
    maxDot = max(maxDot, abs(dot(p, vec3(a, b, 0.0))));
    maxDot = max(maxDot, abs(dot(p, vec3(-a, b, 0.0))));
    maxDot = max(maxDot, abs(dot(p, vec3(b, 0.0, a))));
    maxDot = max(maxDot, abs(dot(p, vec3(b, 0.0, -a))));

    float fw = max(fwidth(maxDot), 0.008);
    float isPentagon = smoothstep(0.922 - fw, 0.922 + fw, maxDot);
    float seam = 1.0 - smoothstep(0.0, 0.020, abs(maxDot - 0.922));

    // Crisp embossed leather panel finish with subtle gold trim accents
    vec3 whiteLeather = vec3(0.96, 0.96, 0.94);
    vec3 blackLeather = vec3(0.07, 0.08, 0.10);
    vec3 albedo = mix(whiteLeather, blackLeather, isPentagon);
    float pebble = sin(p.x * 95.0) * sin(p.y * 95.0) * sin(p.z * 95.0) * 0.025;
    albedo = albedo * (1.0 - seam * 0.34) + vec3(pebble * (1.0 - seam));

    vec3 N = normalize(vWorldNormal + vec3(pebble * 1.6, pebble * 1.1, -pebble * 1.4));
    vec3 V = normalize(uCamPos - vWorldPos);
    float sh = keyShadow(vWorldPos, N);
    vec3 col = litSurface(N, V, toLinear(albedo), mix(0.28, 0.6, seam), 0.05, 0.15, sh);
    // Green light bouncing from the pitch, plus contact darkening underneath.
    col += toLinear(albedo) * vec3(0.03, 0.10, 0.02) * max(-N.y, 0.0);
    col *= mix(0.55, 1.0, smoothstep(-0.95, -0.1, N.y));
    fragColor = vec4(encodeScene(col), 1.0);
}
"""

    // =========================================================================
    // 5. ANTI-ALIASED WOVEN GOAL NET & CHAIN-LINK STADIUM FENCE SHADER
    // =========================================================================
    const val NET_VS = """#version 300 es
precision highp float;
layout(location = 0) in vec3 aPos;
layout(location = 1) in vec3 aNormal;
layout(location = 2) in vec2 aUv;

uniform mat4 uModel;
uniform mat4 uViewProj;
uniform float uRipple;

out vec2 vUv;

void main() {
    vec3 pos = aPos;
    if (uRipple > 0.001 && pos.x < -0.1) {
        pos.x -= sin(pos.z * 2.5 + uRipple * 18.0) * cos(pos.y * 2.0) * 0.28 * uRipple;
    }
    vUv = aUv;
    gl_Position = uViewProj * (uModel * vec4(pos, 1.0));
}
"""

    const val NET_FS = """#version 300 es
precision highp float;
$COLOR_IO

in vec2 vUv;

uniform vec3 uNetColor;
uniform vec2 uTiling;
uniform float uThickness;
uniform float uBaseAlpha;

out vec4 fragColor;

void main() {
    vec2 uv = vUv * uTiling;
    vec2 rot = vec2(uv.x + uv.y, uv.x - uv.y);
    vec2 grid = 0.5 - abs(fract(rot) - 0.5);
    vec2 fw = max(fwidth(rot), vec2(0.004));
    // Thin wires keep their average coverage instead of flickering when they shrink below a pixel.
    vec2 w = max(vec2(uThickness), fw * 0.5);
    vec2 cover = (1.0 - smoothstep(w - fw * 0.5, w + fw * 0.5, grid)) * min(vec2(1.0), uThickness / w);
    float wire = max(cover.x, cover.y);

    float alpha = clamp(wire * 0.9 + uBaseAlpha, 0.0, 0.95);
    if (alpha < 0.01) discard;
    fragColor = vec4(encodeScene(toLinear(uNetColor) * 0.95), alpha);
}
"""

    // =========================================================================
    // 6. TWILIGHT SKY & GLOWING FLOODLIGHT HALO SHADER (STRICTLY MATCHED VS/FS)
    // =========================================================================
    const val HALO_VS = """#version 300 es
precision highp float;
layout(location = 0) in vec3 aPos;
layout(location = 1) in vec3 aNormal;
layout(location = 2) in vec2 aUv;

uniform mat4 uModel;
uniform mat4 uViewProj;

out vec2 vUv;

void main() {
    vUv = aUv;
    gl_Position = uViewProj * (uModel * vec4(aPos, 1.0));
}
"""

    const val HALO_FS = """#version 300 es
precision highp float;
$COLOR_IO

in vec2 vUv;
uniform vec3 uColorA;
uniform vec3 uColorB;
uniform int uMode;

out vec4 fragColor;

void main() {
    if (uMode == 0) {
        // Night sky: city glow at the horizon, thin clouds and stars.
        float h = 1.0 - vUv.y;
        vec3 col = mix(vec3(0.050, 0.062, 0.110), vec3(0.006, 0.012, 0.036), smoothstep(0.10, 0.75, h));
        col += vec3(0.100, 0.050, 0.022) * exp(-h * 5.5);
        float cloud = sin(vUv.x * 19.0 + sin(h * 23.0) * 1.2) * sin(h * 31.0 + vUv.x * 7.0);
        col += vec3(0.016, 0.018, 0.028) * smoothstep(0.1, 0.9, cloud) * (1.0 - h);
        vec2 cell = vUv * vec2(230.0, 80.0);
        vec2 id = floor(cell);
        float n = fract(sin(dot(id, vec2(12.9898, 78.233))) * 43758.5453);
        vec2 o = fract(cell) - 0.5 - (vec2(fract(n * 17.0), fract(n * 91.0)) - 0.5) * 0.6;
        col += vec3(0.75, 0.85, 1.0) * step(0.965, n) * exp(-dot(o, o) * 60.0) * smoothstep(0.25, 0.6, h);
        fragColor = vec4(encodeScene(col), 1.0);
    } else if (uMode == 1) {
        vec2 c = vUv * 2.0 - 1.0;
        float r = length(c);
        float glow = exp(-r * r * 9.0) * 0.55 + exp(-r * 3.4) * 0.30;
        float streak = exp(-abs(c.y) * 26.0) * exp(-abs(c.x) * 2.6) * 0.35;
        float a = (glow + streak) * smoothstep(1.0, 0.55, r);
        fragColor = vec4(encodeScene(uColorA * 1.5), a);
    } else {
        // Light shaft: vUv.y = 0 at the lamp, 1 at the ground.
        float along = clamp(vUv.y, 0.0, 1.0);
        float width = mix(0.12, 1.0, along);
        float x = abs(vUv.x * 2.0 - 1.0) / width;
        float a = exp(-x * x * 3.2) * (1.0 - along) * (1.0 - along) * smoothstep(1.0, 0.8, abs(vUv.x * 2.0 - 1.0));
        fragColor = vec4(encodeScene(mix(uColorA, uColorB, along)), a * 0.16);
    }
}
"""

    // =========================================================================
    // 7. DYNAMIC ENERGY BALL TRAIL & PARTICLE BURST SHADER
    // =========================================================================
    const val FX_FS = """#version 300 es
precision highp float;
$COLOR_IO

in vec2 vUv;
uniform vec3 uColorA;
uniform vec3 uColorB;
uniform float uAlpha;
uniform int uFxMode; // 0 = radial spark/puff, 1 = ground shockwave ring

out vec4 fragColor;

void main() {
    vec2 c = vUv * 2.0 - 1.0;
    float r2 = dot(c, c);
    if (uFxMode == 0) {
        float glow = exp(-r2 * 4.5);
        float alpha = glow * smoothstep(1.0, 0.35, sqrt(r2)) * uAlpha;
        if (alpha < 0.02) discard;
        vec3 col = mix(uColorB, uColorA, clamp(glow * 1.15, 0.0, 1.0));
        fragColor = vec4(encodeScene(toLinear(col) * 2.6), alpha);
    } else {
        float r = sqrt(r2);
        float rd = (r - 0.72) * 8.5;
        float ring = exp(-(rd * rd));
        float alpha = ring * uAlpha;
        if (alpha < 0.02) discard;
        vec3 col = mix(uColorB, uColorA, ring);
        fragColor = vec4(encodeScene(toLinear(col) * 2.6), alpha);
    }
}
"""

    // =========================================================================
    // 8. POST-PROCESSING: BLOOM PYRAMID, FILMIC TONE MAPPING AND COLOR GRADE
    // =========================================================================
    /** Full-screen triangle generated from gl_VertexID, no buffers needed. */
    const val POST_VS = """#version 300 es
precision highp float;
out vec2 vUv;
void main() {
    vec2 p = vec2(float((gl_VertexID << 1) & 2), float(gl_VertexID & 2));
    vUv = p;
    gl_Position = vec4(p * 2.0 - 1.0, 0.0, 1.0);
}
"""

    const val BLOOM_DOWN_FS = """#version 300 es
precision highp float;
$COLOR_IO
in vec2 vUv;
uniform sampler2D uTex;
uniform vec2 uTexel;
uniform float uThreshold;
out vec4 fragColor;
vec3 tap(vec2 o) { return decodeScene(texture(uTex, vUv + o * uTexel).rgb); }
void main() {
    vec3 c = tap(vec2(0.0)) * 4.0 + tap(vec2(-1.0, -1.0)) + tap(vec2(1.0, -1.0)) + tap(vec2(-1.0, 1.0)) + tap(vec2(1.0, 1.0));
    c *= 0.125;
    if (uThreshold > 0.0) {
        float l = max(c.r, max(c.g, c.b));
        c *= max(l - uThreshold, 0.0) / max(l, 0.001);
        c = min(c, vec3(7.0));
    }
    fragColor = vec4(encodeScene(c), 1.0);
}
"""

    const val BLOOM_UP_FS = """#version 300 es
precision highp float;
$COLOR_IO
in vec2 vUv;
uniform sampler2D uTex;
uniform vec2 uTexel;
out vec4 fragColor;
vec3 tap(vec2 o) { return decodeScene(texture(uTex, vUv + o * uTexel).rgb); }
void main() {
    vec3 c = (tap(vec2(-1.0, 0.0)) + tap(vec2(1.0, 0.0)) + tap(vec2(0.0, -1.0)) + tap(vec2(0.0, 1.0))) * 0.167
           + (tap(vec2(-0.7, -0.7)) + tap(vec2(0.7, -0.7)) + tap(vec2(-0.7, 0.7)) + tap(vec2(0.7, 0.7))) * 0.083;
    fragColor = vec4(encodeScene(c), 0.72);
}
"""

    const val COMPOSITE_FS = """#version 300 es
precision highp float;
$COLOR_IO
in vec2 vUv;
uniform sampler2D uScene;
uniform sampler2D uBloom;
uniform float uExposure;
uniform float uSeed;
out vec4 fragColor;

// Filmic curve fitted to the ACES reference, applied in a slightly desaturated space.
vec3 filmic(vec3 c) {
    const mat3 inM = mat3(0.59719, 0.07600, 0.02840, 0.35458, 0.90834, 0.13383, 0.04823, 0.01566, 0.83777);
    const mat3 outM = mat3(1.60475, -0.10208, -0.00327, -0.53108, 1.10813, -0.07276, -0.07367, -0.00605, 1.07602);
    c = inM * c;
    c = (c * (c + 0.0245786) - 0.000090537) / (c * (0.983729 * c + 0.4329510) + 0.238081);
    return clamp(outM * c, 0.0, 1.0);
}

void main() {
    vec3 c = decodeScene(texture(uScene, vUv).rgb);
    c += decodeScene(texture(uBloom, vUv).rgb) * 0.20;
    vec2 q = (vUv - 0.5) * vec2(1.05, 1.0);
    c *= 1.0 - smoothstep(0.30, 0.85, length(q)) * 0.42;
    c = filmic(c * uExposure);
    float l = dot(c, vec3(0.2126, 0.7152, 0.0722));
    c = clamp(mix(vec3(l), c, 1.10), 0.0, 1.0);
    c = mix(12.92 * c, 1.055 * pow(max(c, vec3(0.0031)), vec3(1.0 / 2.4)) - 0.055, step(vec3(0.0031308), c));
    float n = fract(52.9829189 * fract(dot(gl_FragCoord.xy + uSeed, vec2(0.06711056, 0.00583715))));
    fragColor = vec4(c + (n - 0.5) / 255.0, 1.0);
}
"""
}
