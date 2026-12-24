package com.example.game.gl

import android.opengl.GLES30
import android.util.Log

/**
 * OpenGL ES 3.0 GLSL shaders for Society 7v7.
 * All pow() calls guard against negative bases and all varyings match strictly.
 */
object Shaders {

    private const val TAG = "SocietyShaders"

    fun compileProgram(vertexSrc: String, fragmentSrc: String): Int {
        val vs = compileShader(GLES30.GL_VERTEX_SHADER, vertexSrc)
        val fs = compileShader(GLES30.GL_FRAGMENT_SHADER, fragmentSrc)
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

out vec4 fragColor;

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
        vec3 col = mix(uBaseColor, uAccentColor, fres * 0.6) * 1.35;
        fragColor = vec4(col, uAlpha);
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
        vec3 L1e = normalize(vec3(-0.35, 0.88, 0.52));
        float eyeDiff = max((dot(N, L1e) + 0.55) / 1.55, 0.0);
        float eyeSpec = pow(max(dot(N, normalize(L1e + V)), 0.0001), 96.0) * 0.65;
        vec3 finalEye = col * (0.48 + 0.62 * eyeDiff) + vec3(1.0) * clamp(g1 * 0.96 + g2 * 0.52 + eyeSpec, 0.0, 1.15);
        fragColor = vec4(finalEye, uAlpha);
        return;
    }

    // -------------------------------------------------------------------------
    // PATTERN 11: SILKY LAYERED ANISOTROPIC HAIR
    // -------------------------------------------------------------------------
    if (uPattern == 11) {
        isHair = true;
        float strands = sin(vUv.x * 145.0 + sin(vUv.y * 18.0) * 1.4) * 0.5 + 0.5;
        float fine = sin(vUv.x * 290.0 - vUv.y * 10.0) * 0.5 + 0.5;
        albedo = uBaseColor * (0.86 + strands * 0.18 + fine * 0.08);
        roughnessSpec = 42.0;
        specBoost = 1.15;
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

    // =========================================================================
    // STUDIO 3-POINT + TURF BOUNCE + SSS + RIM LIGHTING
    // =========================================================================
    vec3 L1 = normalize(vec3(-0.32, 0.84, 0.56));
    vec3 L2 = normalize(vec3(0.58, 0.72, -0.35));

    float ndl1 = dot(N, L1);
    float wrapDiff1 = max((ndl1 + 0.38) / 1.38, 0.0);
    float diff2 = max((dot(N, L2) + 0.28) / 1.28, 0.0);

    // Warm subsurface scattering along skin shadow terminator (safe square without pow(neg))
    vec3 sssGlow = vec3(0.0);
    if (sssAmount > 0.01) {
        float sssT = (ndl1 + 0.08) * 2.4;
        float term = exp(-(sssT * sssT));
        sssGlow = vec3(0.95, 0.44, 0.28) * term * sssAmount * 0.26;
    }

    vec3 H1 = normalize(L1 + V);
    vec3 H2 = normalize(L2 + V);
    float spec1 = pow(max(dot(N, H1), 0.0001), roughnessSpec) * 0.36 * specBoost;
    float spec2 = pow(max(dot(N, H2), 0.0001), roughnessSpec) * 0.20 * specBoost;

    // Anisotropic shifted sheen band for silky hair
    if (isHair) {
        vec3 T = normalize(cross(N, vec3(0.0, 1.0, 0.05)));
        float th = dot(T, H1);
        float sinTH = sqrt(max(1.0 - th * th, 0.0001));
        float hairBand = pow(sinTH, 36.0) * 0.28 * max(N.y * 0.5 + 0.65, 0.0);
        spec1 += hairBand;
    }

    vec3 skyAmb = vec3(0.34, 0.40, 0.52);
    vec3 turfBounce = vec3(0.18, 0.28, 0.16);
    vec3 ambient = mix(turfBounce, skyAmb, N.y * 0.5 + 0.5);

    float rimBase = clamp(1.0 - max(dot(N, V), 0.0), 0.0001, 1.0);
    float rim = pow(rimBase, 2.6) * uRimStrength;
    vec3 rimCol = vec3(0.88, 0.95, 1.0) * rim * (0.42 + 0.58 * max(N.y, 0.0));

    vec3 lit = albedo * (ambient * 0.74 + vec3(1.0, 0.98, 0.93) * wrapDiff1 * 0.86 + vec3(0.82, 0.91, 1.0) * diff2 * 0.40)
             + sssGlow
             + vec3(1.0, 0.99, 0.96) * (spec1 + spec2)
             + rimCol;

    float dist = length(uCamPos - vWorldPos);
    float fog = smoothstep(68.0, 145.0, dist) * 0.28;
    lit = mix(lit, vec3(0.05, 0.09, 0.16), fog);

    // ACES filmic tone mapping for PS4-style smooth highlight roll-off & rich contrast
    lit *= 1.08;
    lit = clamp((lit * (2.51 * lit + 0.03)) / (lit * (2.43 * lit + 0.59) + 0.14), 0.0, 1.0);

    fragColor = vec4(lit, uAlpha);
}
"""

    // =========================================================================
    // 2. SINGLE-DRAW-CALL BATCHED STADIUM & CHEERING CROWD SHADER
    // =========================================================================
    const val STATIC_ARENA_VS = """#version 300 es
precision highp float;
layout(location = 0) in vec3 aPos;
layout(location = 1) in vec3 aNormal;
layout(location = 2) in vec3 aColor;
layout(location = 3) in vec2 aAnim; // x = bounceWeight, y = phase (or -1.0 if emissive)

uniform mat4 uViewProj;
uniform float uTime;
uniform float uCheerAmp;
uniform float uCheerFreq;

out vec3 vWorldPos;
out vec3 vWorldNormal;
out vec3 vColor;
out float vEmissive;

void main() {
    vec3 pos = aPos;
    if (aAnim.x > 0.001) {
        pos.y += abs(sin(uTime * uCheerFreq + aAnim.y)) * uCheerAmp * aAnim.x;
    }
    vWorldPos = pos;
    vWorldNormal = normalize(aNormal);
    vColor = aColor;
    vEmissive = aAnim.y < -0.5 ? 1.0 : 0.0;
    gl_Position = uViewProj * vec4(pos, 1.0);
}
"""

    const val STATIC_ARENA_FS = """#version 300 es
precision highp float;

in vec3 vWorldPos;
in vec3 vWorldNormal;
in vec3 vColor;
in float vEmissive;

uniform vec3 uCamPos;

out vec4 fragColor;

void main() {
    if (vEmissive > 0.5) {
        fragColor = vec4(vColor * 1.32, 1.0);
        return;
    }
    vec3 N = normalize(vWorldNormal);
    vec3 V = normalize(uCamPos - vWorldPos);
    vec3 L1 = normalize(vec3(-0.35, 0.88, 0.48));
    vec3 L2 = normalize(vec3(0.55, 0.78, -0.32));

    float wrapDiff1 = max((dot(N, L1) + 0.30) / 1.30, 0.0);
    float diff2 = max((dot(N, L2) + 0.25) / 1.25, 0.0);
    vec3 H1 = normalize(L1 + V);
    float spec = pow(max(dot(N, H1), 0.0001), 24.0) * 0.22;

    vec3 ambient = mix(vec3(0.16, 0.24, 0.16), vec3(0.30, 0.36, 0.48), N.y * 0.5 + 0.5);
    float rimBase = clamp(1.0 - max(dot(N, V), 0.0), 0.0001, 1.0);
    float rim = pow(rimBase, 3.0) * 0.22;

    vec3 lit = vColor * (ambient * 0.72 + vec3(1.0, 0.98, 0.93) * wrapDiff1 * 0.82 + vec3(0.82, 0.90, 1.0) * diff2 * 0.36)
             + vec3(1.0, 0.99, 0.95) * (spec * 1.35)
             + vec3(0.82, 0.92, 1.0) * (rim * 1.25);

    // Subtle warm stadium ad-board bounce glow near the ground perimeter
    float nearBoard = (1.0 - smoothstep(0.0, 3.2, vWorldPos.y)) * smoothstep(14.5, 19.0, max(abs(vWorldPos.x) - 8.5, abs(vWorldPos.z)));
    lit += vec3(0.16, 0.14, 0.09) * nearBoard * 0.35;

    float dist = length(uCamPos - vWorldPos);
    float fog = smoothstep(68.0, 145.0, dist) * 0.32;
    lit = mix(lit, vec3(0.05, 0.09, 0.16), fog);

    lit *= 1.06;
    lit = clamp((lit * (2.51 * lit + 0.03)) / (lit * (2.43 * lit + 0.59) + 0.14), 0.0, 1.0);

    fragColor = vec4(lit, 1.0);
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
out vec3 vWorldPos;

void main() {
    vWorldPos = aPos;
    gl_Position = uViewProj * vec4(aPos, 1.0);
}
"""

    const val TURF_FS = """#version 300 es
precision highp float;

in vec3 vWorldPos;

uniform vec3 uCamPos;
uniform float uTime;
uniform vec4 uShadows[15];
uniform int uShadowCount;
uniform vec4 uP1Ring;
uniform vec4 uShotAim; // xy = unit aim dir on XZ, z = charge (0..1), w = sweetSpot (0/1)
uniform vec4 uDrillTarget; // xy = world XZ, z = radius (0 if off), w = mode (1=pass cyan, 2=dribble gold, 3=finish orange)

out vec4 fragColor;

float hash21(vec2 p) {
    p = fract(p * vec2(123.34, 456.21));
    p += dot(p, p + 45.32);
    return fract(p.x * p.y);
}

float smoothNoise(vec2 p) {
    vec2 i = floor(p);
    vec2 f = fract(p);
    f = f * f * (3.0 - 2.0 * f);
    float a = hash21(i);
    float b = hash21(i + vec2(1.0, 0.0));
    float c = hash21(i + vec2(0.0, 1.0));
    float d = hash21(i + vec2(1.0, 1.0));
    return mix(mix(a, b, f.x), mix(c, d, f.x), f.y);
}

float aaLine(float d, float halfWidth) {
    float fw = max(fwidth(d), 0.013);
    return 1.0 - smoothstep(halfWidth - fw, halfWidth + fw, abs(d));
}

void main() {
    vec2 p = vWorldPos.xz;
    float halfLen = 24.0;
    float halfWid = 15.0;
    float ax = abs(p.x);
    float ay = abs(p.y);

    // Alternating mowed pitch stripes with subtle cross-hatch mowing sheen
    float stripePhase = sin(p.x * 3.14159265 / 3.4285);
    float stripe = smoothstep(-0.14, 0.14, stripePhase);

    // Multi-octave organic grass + blade-level directional micro-grain (anti-aliased via dist fade)
    float dist = length(uCamPos - vWorldPos);
    float bladeFade = 1.0 - smoothstep(24.0, 64.0, dist);
    float n1 = smoothNoise(p * 0.45);
    float n2 = smoothNoise(p * 2.2);
    float n3 = smoothNoise(p * vec2(9.5, 11.5)) * bladeFade;
    float microGrass = (n1 * 0.50 + n2 * 0.30 + n3 * 0.20) - 0.5;
    float bladeSpeckle = (hash21(floor(p * 18.0)) - 0.5) * bladeFade;

    bool inPitch = (ax <= halfLen + 0.14) && (ay <= halfWid + 0.14);
    // Rich console-grade stadium turf colors
    vec3 grassLight = vec3(0.24, 0.56, 0.16);
    vec3 grassDark  = vec3(0.15, 0.41, 0.12);
    vec3 apronGrass = vec3(0.11, 0.27, 0.10);

    vec3 turf = mix(grassDark, grassLight, stripe);
    turf += microGrass * vec3(0.055, 0.080, 0.032);
    turf += bladeSpeckle * vec3(0.018, 0.028, 0.010);

    // Authentic subtle turf wear inside goalmouth & center spot
    float goalWear = exp(-dot(vec2(ax - 22.8, ay), vec2(ax - 22.8, ay)) / 10.5);
    float centerWear = exp(-dot(p, p) / 9.0);
    turf = mix(turf, vec3(0.23, 0.36, 0.15), (goalWear * 0.42 + centerWear * 0.16) * (0.65 + n2 * 0.35));

    float outDist = max(ax - halfLen, ay - halfWid);
    float apronMask = smoothstep(0.05, 0.32, outDist);
    turf = mix(turf, apronGrass + microGrass * 0.02, apronMask);

    // Wet slate concrete perimeter track with subtle sheen variation
    float trackMask = smoothstep(2.2, 2.55, outDist);
    float trackGrain = (n2 - 0.5) * 0.04;
    turf = mix(turf, vec3(0.17, 0.20, 0.24) + vec3(trackGrain), trackMask);

    // Analytically anti-aliased crisp chalk field lines
    float lineMask = 0.0;
    float lw = 0.095;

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

    // Subtle organic chalk dust texture so painted lines sit realistically on grass blades
    float chalkTex = 0.84 + 0.16 * n3;
    turf = mix(turf, vec3(0.94, 0.96, 0.94), lineMask * 0.90 * chalkTex);

    // Rich 4-tower floodlight floor pools + subtle nighttime vignette outside touchline
    float lightPool = 0.62;
    vec2 lp1 = p - vec2(-15.0, -7.0);
    vec2 lp2 = p - vec2( 15.0, -7.0);
    vec2 lp3 = p - vec2(-15.0,  7.0);
    vec2 lp4 = p - vec2( 15.0,  7.0);
    lightPool += 0.30 * exp(-dot(lp1, lp1) / 360.0);
    lightPool += 0.30 * exp(-dot(lp2, lp2) / 360.0);
    lightPool += 0.28 * exp(-dot(lp3, lp3) / 360.0);
    lightPool += 0.28 * exp(-dot(lp4, lp4) / 360.0);

    // Subtle dewy night pitch specular sheen + mowed stripe retro-reflection
    vec3 V = normalize(uCamPos - vWorldPos);
    vec3 L = normalize(vec3(-0.18, 0.78, -0.59));
    vec3 H = normalize(L + V);
    float sheen = pow(max(H.y, 0.0001), 22.0) * (0.11 + 0.06 * stripe);
    float wetTrackSheen = pow(max(H.y, 0.0001), 40.0) * 0.16 * trackMask;

    // Slight warm tint on grass highlights under stadium halogens
    vec3 color = turf * lightPool * vec3(1.01, 1.00, 0.97)
               + vec3(0.90, 0.98, 0.88) * sheen
               + vec3(0.84, 0.92, 1.00) * wetTrackSheen;

    // Dual-layer contact AO + soft directional shadows under all 14 players & ball
    float shadowAcc = 0.0;
    for (int i = 0; i < 15; i++) {
        if (i >= uShadowCount) break;
        vec4 s = uShadows[i];
        vec2 dp = (p - s.xy) / max(s.z, 0.05);
        dp.x *= 0.84;
        float d2 = dot(dp, dp);
        float softSh = exp(-d2 * 2.1) * s.w;
        float aoCore = exp(-d2 * 7.8) * s.w * 0.55;
        shadowAcc = max(shadowAcc, max(softSh, aoCore));
    }
    color *= (1.0 - shadowAcc * 0.64);

    // P1 Turf Indicator Ring (pulses Gold -> Fiery Orange-Red on Sweet-Spot shot charge!)
    vec2 dp1 = p - uP1Ring.xy;
    float dP1 = length(dp1);
    float charge = uShotAim.z;
    float isSweet = uShotAim.w;
    float pulse = 0.95 + 0.07 * sin(uTime * (5.0 + charge * 9.0));
    float ringRadius = (0.92 + charge * 0.16) * pulse;
    float ringLine = aaLine(dP1 - ringRadius, 0.095 + charge * 0.03);
    float ringDelta = (dP1 - ringRadius) * 4.2;
    float ringGlow = exp(-(ringDelta * ringDelta)) * (0.52 + charge * 0.35);
    vec3 baseP1Col = mix(vec3(0.20, 0.96, 0.34), vec3(0.50, 1.0, 0.42), uP1Ring.w);
    vec3 chargeCol = mix(vec3(1.0, 0.84, 0.14), vec3(1.0, 0.24, 0.06), isSweet);
    vec3 p1Color = mix(baseP1Col, chargeCol, smoothstep(0.05, 0.45, charge));
    color = mix(color, p1Color, clamp(ringLine * 0.96 + ringGlow * 0.72, 0.0, 1.0));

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
            color = mix(color, chargeCol * 1.25, clamp(arrowMask * 0.88, 0.0, 1.0));
        }
    }

    if (uP1Ring.z > 0.01) {
        float waveR = 0.95 + (1.0 - uP1Ring.z) * 2.8;
        float wave = aaLine(dP1 - waveR, 0.08) * uP1Ring.z;
        color = mix(color, vec3(0.45, 0.95, 1.0), wave * 0.9);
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
        color = mix(color, drillCol * 1.18, mask);
    }

    // Smooth atmospheric stadium haze
    float fog = smoothstep(68.0, 145.0, dist) * 0.28;
    color = mix(color, vec3(0.05, 0.09, 0.16), fog);

    // ACES filmic tone mapping
    color *= 1.08;
    color = clamp((color * (2.51 * color + 0.03)) / (color * (2.43 * color + 0.59) + 0.14), 0.0, 1.0);

    fragColor = vec4(color, 1.0);
}
"""

    // =========================================================================
    // 4. PROCEDURAL GLOSSY 3D SOCCER BALL
    // =========================================================================
    const val BALL_FS = """#version 300 es
precision highp float;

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
    vec3 L1 = normalize(vec3(-0.32, 0.88, 0.48));
    vec3 L2 = normalize(vec3(0.55, 0.78, -0.32));

    float diff1 = max((dot(N, L1) + 0.32) / 1.32, 0.0);
    float diff2 = max((dot(N, L2) + 0.28) / 1.28, 0.0);
    float clearCoat = pow(max(dot(N, normalize(L1 + V)), 0.0001), 78.0) * (0.95 - seam * 0.7);
    float spec2 = pow(max(dot(N, normalize(L2 + V)), 0.0001), 42.0) * 0.32;
    float rimBase = clamp(1.0 - max(dot(N, V), 0.0), 0.0001, 1.0);
    float rim = pow(rimBase, 2.4) * 0.42;

    vec3 ambient = mix(vec3(0.20, 0.36, 0.16), vec3(0.36, 0.44, 0.56), N.y * 0.5 + 0.5);
    vec3 col = albedo * (ambient * 0.72 + vec3(1.0, 0.99, 0.95) * diff1 * 0.88 + vec3(0.84, 0.92, 1.0) * diff2 * 0.38)
             + vec3(1.0, 0.99, 0.96) * (clearCoat + spec2)
             + vec3(0.90, 0.96, 1.0) * rim;

    col *= 1.08;
    col = clamp((col * (2.51 * col + 0.03)) / (col * (2.43 * col + 0.59) + 0.14), 0.0, 1.0);

    fragColor = vec4(col, 1.0);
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

in vec2 vUv;

uniform vec3 uNetColor;
uniform vec2 uTiling;
uniform float uThickness;
uniform float uBaseAlpha;

out vec4 fragColor;

void main() {
    vec2 uv = vUv * uTiling;
    vec2 rot = vec2(uv.x + uv.y, uv.x - uv.y);
    vec2 grid = abs(fract(rot) - 0.5);
    float d = min(grid.x, grid.y);
    float fw = max(fwidth(d), 0.02);
    float wire = 1.0 - smoothstep(uThickness - fw, uThickness + fw, d);

    float alpha = clamp(wire * 0.88 + uBaseAlpha, 0.0, 0.92);
    if (alpha < 0.04) discard;
    fragColor = vec4(uNetColor, alpha);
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

in vec2 vUv;
uniform vec3 uColorA;
uniform vec3 uColorB;
uniform int uMode;

out vec4 fragColor;

void main() {
    if (uMode == 0) {
        float t = clamp(vUv.y, 0.0001, 1.0);
        vec3 col = mix(uColorA, uColorB, pow(t, 0.72));
        fragColor = vec4(col, 1.0);
    } else if (uMode == 1) {
        vec2 c = vUv * 2.0 - 1.0;
        float r2 = dot(c, c);
        float core = exp(-r2 * 7.2);
        float halo = exp(-r2 * 1.9) * 0.48;
        float r = sqrt(r2);
        float alpha = clamp(core + halo, 0.0, 1.0) * smoothstep(1.0, 0.58, r);
        vec3 col = mix(uColorB, uColorA, core);
        fragColor = vec4(col, alpha);
    } else {
        // Volumetric diagonal floodlight cone shaft (uMode == 2)
        float along = clamp(vUv.y, 0.0, 1.0);
        float widthMask = 1.0 - abs(vUv.x * 2.0 - 1.0);
        float edgeSoft = pow(max(widthMask, 0.0001), 2.1);
        float fade = (1.0 - along) * (1.0 - along) * smoothstep(0.0, 0.14, along);
        float alpha = edgeSoft * fade * 0.11;
        vec3 col = mix(uColorA, uColorB, along);
        fragColor = vec4(col, alpha);
    }
}
"""

    // =========================================================================
    // 7. DYNAMIC ENERGY BALL TRAIL & PARTICLE BURST SHADER
    // =========================================================================
    const val FX_FS = """#version 300 es
precision highp float;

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
        fragColor = vec4(col, alpha);
    } else {
        float r = sqrt(r2);
        float rd = (r - 0.72) * 8.5;
        float ring = exp(-(rd * rd));
        float alpha = ring * uAlpha;
        if (alpha < 0.02) discard;
        vec3 col = mix(uColorB, uColorA, ring);
        fragColor = vec4(col, alpha);
    }
}
"""
}
