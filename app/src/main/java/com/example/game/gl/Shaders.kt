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
    // The models use orthogonal axes with different scales.
    mat3 m = mat3(uModel);
    vec3 scale2 = vec3(dot(m[0], m[0]), dot(m[1], m[1]), dot(m[2], m[2]));
    vWorldNormal = normalize(m * (aNormal / max(scale2, vec3(0.000001))));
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
uniform int uNumber;
uniform float uShininess;
uniform float uRimStrength;
uniform float uAlpha;

out vec4 fragColor;

// Seven segments, antialiased in torso space. No per-frame number textures.
float shirtDigit(vec2 p, int digit) {
    const int masks[10] = int[10](63,6,91,79,102,109,125,7,127,111);
    int mask = masks[clamp(digit,0,9)];
    float horizontal = min(abs(p.y), abs(abs(p.y)-0.80));
    int hBit = abs(p.y) < 0.40 ? 64 : (p.y > 0.0 ? 1 : 8);
    int vBit = p.x > 0.0 ? (p.y > 0.0 ? 2 : 4) : (p.y > 0.0 ? 32 : 16);
    float h = (mask & hBit) != 0 ? max(horizontal,abs(p.x)-0.31) : 2.0;
    float v = (mask & vBit) != 0 ? max(abs(abs(p.x)-0.38),abs(abs(p.y)-0.4)-0.32) : 2.0;
    float aa = clamp(max(fwidth(p.x), fwidth(p.y))*0.48,0.025,0.22);
    return 1.0-smoothstep(0.112-aa,0.112+aa,min(h,v));
}

void main() {
    vec3 N = normalize(vWorldNormal);
    vec3 V = normalize(uCamPos - vWorldPos);

    vec3 albedo = uBaseColor;
    if (uPattern == 1) {
        float collar = smoothstep(0.32, 0.42, vLocalPos.y);
        float sideBand = smoothstep(0.36, 0.44, abs(vLocalPos.x)) * smoothstep(-0.35, 0.15, vLocalPos.y);
        albedo = mix(uBaseColor, uAccentColor, max(collar, sideBand * 0.85));
    } else if (uPattern == 2) {
        float vNeck = smoothstep(0.33, 0.43, vLocalPos.y + (0.14 - abs(vLocalPos.x)) * 0.65) * step(0.0, vLocalPos.z);
        float sideWhite = smoothstep(0.39, 0.46, abs(vLocalPos.x)) * (1.0 - smoothstep(0.25, 0.36, vLocalPos.y));
        albedo = mix(uBaseColor, uAccentColor, max(vNeck * 0.9, sideWhite * 0.7));
    } else if (uPattern == 4) {
        float nv = clamp(1.0 - max(dot(N, V), 0.0), 0.0001, 1.0);
        float fres = pow(nv, 1.6);
        vec3 col = mix(uBaseColor, uAccentColor, fres * 0.6) * 1.35;
        fragColor = vec4(col, uAlpha);
        return;
    }

    if (uPattern == 1 || uPattern == 2) {
        vec2 fabric = vLocalPos.xy;
        float trim = 1.0-smoothstep(0.012,0.028,abs(fabric.y-0.225));
        albedo = mix(albedo,uAccentColor,trim*0.72);
        float inkLight = 1.0-step(0.58,dot(uBaseColor,vec3(0.2126,0.7152,0.0722)));
        vec3 ink = mix(vec3(0.025,0.045,0.11),vec3(1.0),inkLight);
        vec2 xy = vec2(-fabric.x, fabric.y+0.045) / 0.227;
        bool two = uNumber >= 10;
        int digit = two && xy.x < 0.0 ? uNumber / 10 : uNumber % 10;
        if (two) xy.x -= (xy.x < 0.0 ? -0.61 : 0.61);
        float printMask = shirtDigit(xy,digit)*step(vLocalPos.z,-0.1);
        float badge = (1.0-smoothstep(0.056,0.073,length(fabric-vec2(0.185,0.095))))*step(0.1,vLocalPos.z);
        albedo = mix(albedo,ink,max(printMask,badge));
    }
    vec3 L1 = normalize(vec3(-0.35, 0.88, 0.48));
    vec3 L2 = normalize(vec3(0.55, 0.78, -0.32));

    float wrapDiff1 = max((dot(N, L1) + 0.35) / 1.35, 0.0);
    float diff2 = max((dot(N, L2) + 0.25) / 1.25, 0.0);

    vec3 H1 = normalize(L1 + V);
    vec3 H2 = normalize(L2 + V);
    float spec1 = pow(max(dot(N, H1), 0.0001), max(uShininess, 4.0)) * 0.38;
    float spec2 = pow(max(dot(N, H2), 0.0001), max(uShininess, 4.0)) * 0.22;

    vec3 skyAmb = vec3(0.30, 0.36, 0.48);
    vec3 turfBounce = vec3(0.16, 0.27, 0.14);
    vec3 ambient = mix(turfBounce, skyAmb, N.y * 0.5 + 0.5);

    float rimBase = clamp(1.0 - max(dot(N, V), 0.0), 0.0001, 1.0);
    float rim = pow(rimBase, 2.8) * uRimStrength;
    vec3 rimCol = vec3(0.85, 0.94, 1.0) * rim * (0.45 + 0.55 * max(N.y, 0.0));

    vec3 lit = albedo * (ambient * 0.72 + vec3(1.0, 0.98, 0.93) * wrapDiff1 * 0.78 + vec3(0.82, 0.90, 1.0) * diff2 * 0.35)
             + vec3(1.0, 0.99, 0.95) * (spec1 + spec2)
             + rimCol;

    float dist = length(uCamPos - vWorldPos);
    float fog = smoothstep(42.0, 95.0, dist) * 0.45;
    lit = mix(lit, vec3(0.06, 0.10, 0.17), fog);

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

    vec3 lit = vColor * (ambient * 0.72 + vec3(1.0, 0.98, 0.93) * wrapDiff1 * 0.76 + vec3(0.82, 0.90, 1.0) * diff2 * 0.32)
             + vec3(1.0, 0.99, 0.95) * spec
             + vec3(0.82, 0.92, 1.0) * rim;

    float dist = length(uCamPos - vWorldPos);
    float fog = smoothstep(44.0, 96.0, dist) * 0.44;
    lit = mix(lit, vec3(0.06, 0.10, 0.17), fog);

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
    float fw = max(fwidth(d), 0.014);
    return 1.0 - smoothstep(halfWidth - fw, halfWidth + fw, abs(d));
}

void main() {
    vec2 p = vWorldPos.xz;
    float halfLen = 24.0;
    float halfWid = 15.0;

    float stripePhase = sin(p.x * 3.14159265 / 3.4285);
    float stripe = smoothstep(-0.18, 0.18, stripePhase);

    float n1 = smoothNoise(p * 0.55);
    float n2 = smoothNoise(p * 2.1);
    float microGrass = (n1 * 0.65 + n2 * 0.35) - 0.5;

    bool inPitch = (abs(p.x) <= halfLen + 0.14) && (abs(p.y) <= halfWid + 0.14);
    vec3 grassLight = vec3(0.235, 0.538, 0.229);
    vec3 grassDark  = vec3(0.179, 0.462, 0.207);
    vec3 apronGrass = vec3(0.086, 0.305, 0.176);

    vec3 turf = mix(grassDark, grassLight, stripe);
    float blade = hash21(floor(p*vec2(42.0,21.0))) - 0.5;
    float detail = 1.0-smoothstep(0.035,0.14,length(fwidth(p)));
    turf += microGrass * vec3(0.05,0.078,0.035) + blade*detail*vec3(0.075,0.10,0.057);
    turf *= 1.0-0.12*smoothstep(0.65,1.12,length(p/vec2(26.0,18.0)));

    float outDist = max(abs(p.x) - halfLen, abs(p.y) - halfWid);
    float apronMask = smoothstep(0.05, 0.35, outDist);
    turf = mix(turf, apronGrass + microGrass * 0.02, apronMask);

    float trackMask = smoothstep(2.2, 2.55, outDist);
    turf = mix(turf, vec3(0.24, 0.27, 0.30), trackMask);

    float lineMask = 0.0;
    float lw = 0.095;

    if (abs(p.x) <= halfLen + 0.15) {
        lineMask = max(lineMask, aaLine(abs(p.y) - halfWid, lw));
    }
    if (abs(p.y) <= halfWid + 0.15) {
        lineMask = max(lineMask, aaLine(abs(p.x) - halfLen, lw));
        lineMask = max(lineMask, aaLine(p.x, lw));
    }

    float rCenter = length(p);
    lineMask = max(lineMask, aaLine(rCenter - 4.6, lw));
    float fwSpot = max(fwidth(rCenter), 0.015);
    lineMask = max(lineMask, 1.0 - smoothstep(0.26 - fwSpot, 0.26 + fwSpot, rCenter));

    float ax = abs(p.x);
    float ay = abs(p.y);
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

    turf = mix(turf, vec3(0.93, 0.96, 0.94), lineMask * 0.88);

    float lightPool = 0.72;
    vec2 lp1 = p - vec2(-15.0, -7.0);
    vec2 lp2 = p - vec2( 15.0, -7.0);
    vec2 lp3 = p - vec2(-15.0,  7.0);
    vec2 lp4 = p - vec2( 15.0,  7.0);
    lightPool += 0.24 * exp(-dot(lp1, lp1) / 420.0);
    lightPool += 0.24 * exp(-dot(lp2, lp2) / 420.0);
    lightPool += 0.22 * exp(-dot(lp3, lp3) / 420.0);
    lightPool += 0.22 * exp(-dot(lp4, lp4) / 420.0);

    vec3 V = normalize(uCamPos - vWorldPos);
    vec3 L = normalize(vec3(0.0, 0.82, -0.57));
    vec3 H = normalize(L + V);
    float sheen = pow(max(H.y, 0.0001), 18.0) * 0.09;

    vec3 color = turf * lightPool + vec3(0.92, 0.98, 0.88) * sheen;

    float shadowAcc = 0.0;
    for (int i = 0; i < 15; i++) {
        if (i >= uShadowCount) break;
        vec4 s = uShadows[i];
        vec2 dp = (p - s.xy) / max(s.z, 0.05);
        dp.x *= 0.86;
        float d2 = dot(dp, dp);
        vec2 castOffset = (dp - vec2(0.47,-0.34)) * vec2(0.76,1.14);
        float sh = (0.78*exp(-d2*3.6) + 0.36*exp(-dot(castOffset,castOffset)*1.55))*s.w;
        shadowAcc = max(shadowAcc, sh);
    }
    color *= (1.0 - shadowAcc * 0.58);

    vec2 dp1 = p - uP1Ring.xy;
    float dP1 = length(dp1);
    float pulse = 0.95 + 0.07 * sin(uTime * 5.0);
    float ringRadius = 0.92 * pulse;
    float ringLine = aaLine(dP1 - ringRadius, 0.095);
    float ringDelta = (dP1 - ringRadius) * 4.5;
    float ringGlow = exp(-(ringDelta * ringDelta)) * 0.55;
    vec3 p1Color = mix(vec3(0.20, 0.95, 0.34), vec3(0.50, 1.0, 0.42), uP1Ring.w);
    color = mix(color, p1Color, clamp(ringLine * 0.95 + ringGlow * 0.65, 0.0, 1.0));

    if (uP1Ring.z > 0.01) {
        float waveR = 0.95 + (1.0 - uP1Ring.z) * 2.8;
        float wave = aaLine(dP1 - waveR, 0.08) * uP1Ring.z;
        color = mix(color, vec3(0.45, 0.95, 1.0), wave * 0.9);
    }

    float dist = length(uCamPos - vWorldPos);
    float fog = smoothstep(46.0, 96.0, dist) * 0.42;
    color = mix(color, vec3(0.06, 0.10, 0.17), fog);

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
    float seam = 1.0 - smoothstep(0.0, 0.015, abs(maxDot - 0.922));

    vec3 albedo = mix(vec3(0.96, 0.97, 0.98), vec3(0.09, 0.10, 0.12), isPentagon);
    albedo *= (1.0 - seam * 0.22);

    vec3 N = normalize(vWorldNormal);
    vec3 V = normalize(uCamPos - vWorldPos);
    vec3 L1 = normalize(vec3(-0.3, 0.9, 0.45));
    vec3 L2 = normalize(vec3(0.5, 0.8, -0.3));

    float diff1 = max((dot(N, L1) + 0.30) / 1.30, 0.0);
    float diff2 = max((dot(N, L2) + 0.25) / 1.25, 0.0);
    float spec = pow(max(dot(N, normalize(L1 + V)), 0.0001), 48.0) * 0.72;
    float rimBase = clamp(1.0 - max(dot(N, V), 0.0), 0.0001, 1.0);
    float rim = pow(rimBase, 2.5) * 0.35;

    vec3 ambient = mix(vec3(0.20, 0.34, 0.17), vec3(0.35, 0.42, 0.54), N.y * 0.5 + 0.5);
    vec3 col = albedo * (ambient * 0.7 + vec3(1.0, 0.99, 0.95) * diff1 * 0.85 + vec3(0.85, 0.92, 1.0) * diff2 * 0.35)
             + vec3(1.0) * spec
             + vec3(0.90, 0.96, 1.0) * rim;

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
        vec3 col = mix(uColorA, uColorB, pow(t, 0.75));
        fragColor = vec4(col, 1.0);
    } else {
        vec2 c = vUv * 2.0 - 1.0;
        float r2 = dot(c, c);
        float core = exp(-r2 * 6.5);
        float halo = exp(-r2 * 1.8) * 0.45;
        float r = sqrt(r2);
        float alpha = clamp(core + halo, 0.0, 1.0) * (1.0 - smoothstep(0.6, 1.0, r));
        vec3 col = mix(uColorB, uColorA, core);
        fragColor = vec4(col, alpha);
    }
}
"""
}
