package com.example.gl

/**
 * OpenGL ES 3.2 (GLSL ES 3.00) live camera grading, optical effects, 3D LUT,
 * tone-curve LUT, and real-time monitoring shader (focus peaking, zebras,
 * false color exposure map, clipping indicators, and split before/after compare).
 */
object ColorGradingShaders {

    val VERTEX_SHADER = """#version 300 es
        precision highp float;
        layout(location = 0) in vec2 aPos;
        layout(location = 1) in vec2 aTexCoord;
        uniform mat4 uTexMatrix;
        uniform vec2 uFitScale;
        uniform vec2 uCropScale;
        out vec2 vTexCoord;
        out vec2 vScreenCoord;
        void main() {
            gl_Position = vec4(aPos * uFitScale, 0.0, 1.0);
            vScreenCoord = aTexCoord;
            vec2 cropped = (aTexCoord - 0.5) * uCropScale + 0.5;
            vTexCoord = (uTexMatrix * vec4(cropped, 0.0, 1.0)).xy;
        }
    """.trimIndent()

    val FRAGMENT_SHADER = """#version 300 es
        #extension GL_OES_EGL_image_external_essl3 : require
        precision highp float;
        precision highp int;
        precision mediump sampler2D;
        precision mediump sampler3D;

        in vec2 vTexCoord;
        in vec2 vScreenCoord;
        out vec4 fragColor;

        uniform samplerExternalOES uCameraTex;
        uniform sampler2D uCurveTex; // 256x1 RGBA = (Master, R, G, B)
        uniform sampler3D uLutTex;
        uniform int uHasLut;
        uniform float uLutIntensity;
        uniform vec2 uTexelSize;
        uniform float uTime;

        // Exposure & White Balance
        uniform float uExposureEv;
        uniform float uShadowBoost;
        uniform float uWarmth;
        uniform float uTint;
        uniform float uSkinProtect;
        uniform int uGrayWorld;
        uniform vec3 uGrayWorldGains;
        uniform float uAutoDistortK1;

        // Tonal
        uniform float uContrast;
        uniform float uHighlights;
        uniform float uShadows;
        uniform float uWhites;
        uniform float uBlacks;
        uniform float uGamma;
        uniform float uMidtones;
        uniform float uFade;
        uniform float uRolloff;
        uniform float uCurveStrength;
        uniform float uLogProfile;

        // Color Grading
        uniform float uSaturation;
        uniform float uVibrance;
        uniform float uHueShift;
        uniform vec3 uRgbBalance;
        uniform int uHasChannelMix;
        uniform vec3 uMixRowR;
        uniform vec3 uMixRowG;
        uniform vec3 uMixRowB;
        uniform float uMonoMix;
        uniform int uBwFilter;
        uniform float uColorDensity;
        uniform vec3 uShadowWheel;    // xy = tint, z = luma
        uniform vec3 uMidtoneWheel;
        uniform vec3 uHighlightWheel;
        uniform vec3 uSplitShadow;    // rgb
        uniform vec3 uSplitHighlight;
        uniform float uSplitBalance;
        uniform int uHasHsl;
        uniform vec3 uHslBands[8];    // x=hueDeg(-30..30), y=sat(-1..1), z=luma(-1..1)
        uniform float uSkyBoost;
        uniform float uFoliageBoost;

        // Detail & Effects
        uniform float uSharpen;
        uniform float uClarity;
        uniform float uDehaze;
        uniform float uVignette;
        uniform float uVignetteFeather;
        uniform float uVignetteRound;
        uniform float uGrainAmount;
        uniform float uGrainSize;
        uniform float uBloom;
        uniform float uGlow;
        uniform float uHalation;
        uniform float uAnamorphicFlare;
        uniform float uStarburst;
        uniform float uTiltShift;
        uniform float uRadialBlur;
        uniform int uKaleidoscope;
        uniform int uMirrorMode;
        uniform float uLightLeak;
        uniform float uCrtScanlines;
        uniform float uPixelate;
        uniform float uNeonEdge;
        uniform float uThermal;
        uniform float uNightVision;
        uniform float uDistortion;
        uniform float uGlitch;
        uniform float uDuotone;
        uniform float uPosterize;
        uniform float uSolarize;
        uniform float uVhsBleed;
        uniform float uHalftone;
        uniform float uCrosshatch;
        uniform float uPrismSplit;
        uniform float uOilPaint;
        uniform float uEmboss;
        uniform float uTritone;
        uniform float uRaindrop;
        uniform float uSwirlyBokeh;
        uniform float uChromaticAb;
        uniform float uFilmStock;

        // Monitoring Overlays & Split Compare
        uniform int uShowBeforeAfter;
        uniform float uSplitPos;
        uniform float uPeakingStrength;
        uniform float uPeakingThreshold;
        uniform int uPeakingColor;
        uniform int uZebraEnable;
        uniform float uZebraThreshold;
        uniform int uZebraSkin;
        uniform int uFalseColor;
        uniform int uClipping;
        uniform int uDocEdge;
        uniform int uAebPreview;
        uniform int uGlareWarn;

        float luma(vec3 c) {
            return dot(c, vec3(0.2126, 0.7152, 0.0722));
        }

        float hash21(vec2 p) {
            p = fract(p * vec2(123.34, 456.21));
            p += dot(p, p + 45.32);
            return fract(p.x * p.y);
        }

        vec3 rgbToHsv(vec3 c) {
            vec4 K = vec4(0.0, -1.0 / 3.0, 2.0 / 3.0, -1.0);
            vec4 p = mix(vec4(c.bg, K.wz), vec4(c.gb, K.xy), step(c.b, c.g));
            vec4 q = mix(vec4(p.xyw, c.r), vec4(c.r, p.yzx), step(p.x, c.r));
            float d = q.x - min(q.w, q.y);
            float e = 1.0e-10;
            return vec3(abs(q.z + (q.w - q.y) / (6.0 * d + e)), d / (q.x + e), q.x);
        }

        vec3 hsvToRgb(vec3 c) {
            vec4 K = vec4(1.0, 2.0 / 3.0, 1.0 / 3.0, 3.0);
            vec3 p = abs(fract(c.xxx + K.xyz) * 6.0 - K.www);
            return c.z * mix(K.xxx, clamp(p - K.xxx, 0.0, 1.0), c.y);
        }

        vec3 applyColorWheel(vec3 c, vec3 wheel, float weight) {
            float lum = luma(c);
            vec3 tint = vec3(wheel.x * 0.18 + wheel.y * 0.04, -wheel.y * 0.14, -wheel.x * 0.18 + wheel.y * 0.04);
            return c + (tint + vec3(wheel.z * 0.18)) * weight * (0.4 + 0.6 * (1.0 - abs(lum - 0.5)));
        }

        vec3 sampleBase(vec2 uv) {
            if (uChromaticAb > 0.01) {
                vec2 dir = (uv - 0.5) * uChromaticAb * 0.008;
                float r = texture(uCameraTex, clamp(uv + dir, 0.0, 1.0)).r;
                float g = texture(uCameraTex, clamp(uv, 0.0, 1.0)).g;
                float b = texture(uCameraTex, clamp(uv - dir, 0.0, 1.0)).b;
                return vec3(r, g, b);
            }
            return texture(uCameraTex, uv).rgb;
        }

        vec3 thermalRamp(float t) {
            vec3 c0 = vec3(0.06, 0.0, 0.25);
            vec3 c1 = vec3(0.55, 0.0, 0.55);
            vec3 c2 = vec3(0.95, 0.25, 0.05);
            vec3 c3 = vec3(1.0, 0.85, 0.12);
            vec3 c4 = vec3(1.0, 1.0, 0.96);
            if (t < 0.25) return mix(c0, c1, t * 4.0);
            if (t < 0.50) return mix(c1, c2, (t - 0.25) * 4.0);
            if (t < 0.75) return mix(c2, c3, (t - 0.50) * 4.0);
            return mix(c3, c4, (t - 0.75) * 4.0);
        }

        vec2 warpUv(vec2 baseUv) {
            vec2 u = baseUv;
            if (uMirrorMode == 1) {
                u.x = abs(u.x - 0.5) + 0.5;
            } else if (uMirrorMode == 2) {
                u.y = abs(u.y - 0.5) + 0.5;
            }
            if (uKaleidoscope > 0) {
                vec2 p = u - 0.5;
                float r = length(p);
                float a = atan(p.y, p.x);
                float folds = (uKaleidoscope == 1) ? 4.0 : ((uKaleidoscope == 2) ? 6.0 : 8.0);
                float seg = 6.2831853 / folds;
                a = abs(mod(a, seg) - seg * 0.5);
                u = vec2(cos(a), sin(a)) * r + 0.5;
            }
            if (abs(uDistortion) > 0.005 || abs(uAutoDistortK1) > 0.0005) {
                vec2 p = (u - 0.5) * 2.0;
                float r2 = dot(p, p);
                float k = uDistortion * 0.45 + clamp(uAutoDistortK1, -0.35, 0.35);
                u = (p * (1.0 + k * r2)) * 0.5 + 0.5;
            }
            if (uPixelate > 0.005) {
                float cells = mix(240.0, 28.0, uPixelate);
                u = floor(u * cells) / cells + 0.5 / cells;
            }
            if (uGlitch > 0.005) {
                float band = floor(u.y * 28.0 + floor(uTime * 12.0));
                float rnd = hash21(vec2(band, floor(uTime * 16.0)));
                if (rnd > 0.78) {
                    u.x += (rnd - 0.89) * 0.25 * uGlitch;
                }
            }
            if (uRaindrop > 0.005) {
                vec2 grid = u * vec2(12.0, 18.0);
                vec2 id = floor(grid);
                vec2 gv = fract(grid) - 0.5;
                float n = hash21(id);
                float dropY = fract(n + uTime * 0.04 * (0.5 + n)) - 0.5;
                vec2 d = gv - vec2((n - 0.5) * 0.55, dropY * 0.45);
                float r = length(d * vec2(1.0, 0.75));
                float dropMask = smoothstep(0.18, 0.03, r);
                u -= d * dropMask * 0.065 * uRaindrop;
            }
            return clamp(u, 0.0, 1.0);
        }

        void main() {
            vec2 uv = warpUv(vTexCoord);
            vec3 original = sampleBase(uv);
            if (uGlitch > 0.005) {
                float shift = 0.014 * uGlitch * sin(uTime * 27.0 + uv.y * 40.0);
                original.r = texture(uCameraTex, clamp(uv + vec2(shift, 0.0), 0.0, 1.0)).r;
                original.b = texture(uCameraTex, clamp(uv - vec2(shift, 0.0), 0.0, 1.0)).b;
            }
            if (uPrismSplit > 0.005) {
                vec2 pOff = vec2(0.018, 0.012) * uPrismSplit;
                vec3 pR = texture(uCameraTex, clamp(uv + pOff, 0.0, 1.0)).rgb;
                vec3 pB = texture(uCameraTex, clamp(uv - pOff, 0.0, 1.0)).rgb;
                original = mix(original, vec3(max(original.r, pR.r * 0.9), original.g, max(original.b, pB.b * 0.9)), uPrismSplit * 0.75);
            }
            if (uVhsBleed > 0.005) {
                float wobble = sin(uv.y * 90.0 + uTime * 9.0) * 0.003 * uVhsBleed;
                vec3 v1 = texture(uCameraTex, clamp(uv + vec2(wobble + 0.009 * uVhsBleed, 0.0), 0.0, 1.0)).rgb;
                vec3 v2 = texture(uCameraTex, clamp(uv + vec2(wobble - 0.009 * uVhsBleed, 0.0), 0.0, 1.0)).rgb;
                float yl = luma(original);
                vec3 smeared = vec3(v1.r, original.g, v2.b);
                float sl = luma(smeared);
                original = mix(original, clamp(smeared + vec3(yl - sl), 0.0, 1.0), uVhsBleed * 0.85);
            }
            vec3 col = original;

            // Spatial neighbors for sharpen / clarity / bloom / peaking / neon
            vec2 dx = vec2(uTexelSize.x, 0.0);
            vec2 dy = vec2(0.0, uTexelSize.y);
            vec3 nN = texture(uCameraTex, clamp(uv + dy, 0.0, 1.0)).rgb;
            vec3 nS = texture(uCameraTex, clamp(uv - dy, 0.0, 1.0)).rgb;
            vec3 nE = texture(uCameraTex, clamp(uv + dx, 0.0, 1.0)).rgb;
            vec3 nW = texture(uCameraTex, clamp(uv - dx, 0.0, 1.0)).rgb;
            vec3 blur = (nN + nS + nE + nW) * 0.25;

            // Tilt-shift miniature blur band (guarded)
            if (uTiltShift > 0.005) {
                float bandDist = abs(vScreenCoord.y - 0.5);
                float tsMask = smoothstep(0.14, 0.42, bandDist) * uTiltShift;
                if (tsMask > 0.01) {
                    vec2 stepOff = uTexelSize * (2.5 + 8.0 * tsMask);
                    vec3 acc = col * 0.2;
                    acc += texture(uCameraTex, clamp(uv + vec2(stepOff.x, 0.0), 0.0, 1.0)).rgb * 0.2;
                    acc += texture(uCameraTex, clamp(uv - vec2(stepOff.x, 0.0), 0.0, 1.0)).rgb * 0.2;
                    acc += texture(uCameraTex, clamp(uv + vec2(0.0, stepOff.y), 0.0, 1.0)).rgb * 0.2;
                    acc += texture(uCameraTex, clamp(uv - vec2(0.0, stepOff.y), 0.0, 1.0)).rgb * 0.2;
                    col = mix(col, acc, tsMask);
                }
            }

            // Radial zoom blur (guarded)
            if (uRadialBlur > 0.005) {
                vec2 toCenter = (0.5 - uv) * uRadialBlur * 0.045;
                vec3 acc = col;
                for (int i = 1; i <= 4; i++) {
                    acc += texture(uCameraTex, clamp(uv + toCenter * float(i), 0.0, 1.0)).rgb;
                }
                col = acc / 5.0;
            }

            // Vintage Petzval-style swirly bokeh tangential blur (guarded)
            if (uSwirlyBokeh > 0.005) {
                vec2 p = vScreenCoord - 0.5;
                float r = length(p);
                float swirlMask = smoothstep(0.18, 0.58, r) * uSwirlyBokeh;
                if (swirlMask > 0.01) {
                    vec2 tang = vec2(-p.y, p.x) * swirlMask * 0.055;
                    vec3 acc = col * 0.25;
                    acc += texture(uCameraTex, clamp(uv + tang * 0.5, 0.0, 1.0)).rgb * 0.2;
                    acc += texture(uCameraTex, clamp(uv - tang * 0.5, 0.0, 1.0)).rgb * 0.2;
                    acc += texture(uCameraTex, clamp(uv + tang, 0.0, 1.0)).rgb * 0.175;
                    acc += texture(uCameraTex, clamp(uv - tang, 0.0, 1.0)).rgb * 0.175;
                    col = mix(col, acc, swirlMask);
                }
            }

            // Compact painterly oil-paint quadrant smoothing (guarded)
            if (uOilPaint > 0.005) {
                vec2 r = uTexelSize * (1.8 + 4.5 * uOilPaint);
                vec3 q0 = (col + texture(uCameraTex, clamp(uv + vec2(-r.x, -r.y), 0.0, 1.0)).rgb + texture(uCameraTex, clamp(uv + vec2(0.0, -r.y), 0.0, 1.0)).rgb + texture(uCameraTex, clamp(uv + vec2(-r.x, 0.0), 0.0, 1.0)).rgb) * 0.25;
                vec3 q1 = (col + texture(uCameraTex, clamp(uv + vec2(r.x, -r.y), 0.0, 1.0)).rgb + texture(uCameraTex, clamp(uv + vec2(0.0, -r.y), 0.0, 1.0)).rgb + texture(uCameraTex, clamp(uv + vec2(r.x, 0.0), 0.0, 1.0)).rgb) * 0.25;
                vec3 q2 = (col + texture(uCameraTex, clamp(uv + vec2(-r.x, r.y), 0.0, 1.0)).rgb + texture(uCameraTex, clamp(uv + vec2(0.0, r.y), 0.0, 1.0)).rgb + texture(uCameraTex, clamp(uv + vec2(-r.x, 0.0), 0.0, 1.0)).rgb) * 0.25;
                vec3 q3 = (col + texture(uCameraTex, clamp(uv + vec2(r.x, r.y), 0.0, 1.0)).rgb + texture(uCameraTex, clamp(uv + vec2(0.0, r.y), 0.0, 1.0)).rgb + texture(uCameraTex, clamp(uv + vec2(r.x, 0.0), 0.0, 1.0)).rgb) * 0.25;
                float l0 = luma(q0); float l1 = luma(q1); float l2 = luma(q2); float l3 = luma(q3);
                float lc = luma(col);
                vec3 best = q0; float bestD = abs(l0 - lc);
                if (abs(l1 - lc) < bestD) { best = q1; bestD = abs(l1 - lc); }
                if (abs(l2 - lc) < bestD) { best = q2; bestD = abs(l2 - lc); }
                if (abs(l3 - lc) < bestD) { best = q3; }
                best = floor(best * 12.0 + 0.5) / 12.0;
                col = mix(col, best, uOilPaint);
            }

            // Split Before/After curtain
            if (uShowBeforeAfter == 1 && vScreenCoord.x < uSplitPos - 0.003) {
                fragColor = vec4(original, 1.0);
                return;
            }
            if (uShowBeforeAfter == 1 && abs(vScreenCoord.x - uSplitPos) <= 0.003) {
                fragColor = vec4(0.96, 0.62, 0.04, 1.0); // Amber hairline divider
                return;
            }

            // Sharpen + Clarity (micro-contrast halo-clamped)
            vec3 highPass = col - blur;
            float hpClamped = clamp(luma(highPass), -0.18, 0.18);
            col += hpClamped * (uSharpen * 1.45 + uClarity * 0.55);

            // Exposure EV (+ optional live 3-band AEB preview: -1.5 EV | 0 EV | +1.5 EV)
            float aebEvOffset = 0.0;
            if (uAebPreview == 1) {
                if (vScreenCoord.x < 0.331) aebEvOffset = -1.5;
                else if (vScreenCoord.x > 0.669) aebEvOffset = 1.5;
                else if (abs(vScreenCoord.x - 0.333) <= 0.0025 || abs(vScreenCoord.x - 0.667) <= 0.0025) {
                    fragColor = vec4(0.96, 0.62, 0.04, 1.0);
                    return;
                }
            }
            col *= exp2(uExposureEv + aebEvOffset);

            // Log-style dynamic range compression
            if (uLogProfile > 0.001) {
                vec3 logCol = log2(max(col, vec3(0.0001)) * 12.0 + 1.0) / log2(13.0);
                col = mix(col, logCol, uLogProfile);
            }

            // Dehaze
            if (abs(uDehaze) > 0.001) {
                col = (col - 0.5) * (1.0 + uDehaze * 0.35) + 0.5 - uDehaze * 0.04;
            }

            // Warmth & Tint with skin-tone protection
            float skinMask = 0.0;
            if (uSkinProtect > 0.01) {
                vec3 hsvCheck = rgbToHsv(clamp(col, 0.0, 1.0));
                float hueDist = abs(hsvCheck.x - 0.065);
                skinMask = smoothstep(0.09, 0.02, hueDist) * smoothstep(0.12, 0.32, hsvCheck.y) * smoothstep(0.15, 0.35, hsvCheck.z);
                skinMask *= uSkinProtect * 0.65;
            }
            float wEff = uWarmth * (1.0 - skinMask);
            float tEff = uTint * (1.0 - skinMask * 0.7);
            col.r += wEff * 0.14 + tEff * 0.04;
            col.g -= tEff * 0.10;
            col.b -= wEff * 0.16 - tEff * 0.04;
            col *= (1.0 + uRgbBalance * 0.25);
            if (uGrayWorld == 1) {
                col *= uGrayWorldGains;
            }
            if (uHasChannelMix == 1) {
                vec3 cmSrc = col;
                col = vec3(
                    dot(cmSrc, uMixRowR),
                    dot(cmSrc, uMixRowG),
                    dot(cmSrc, uMixRowB)
                );
            }

            // Tonal regions
            float lum = luma(clamp(col, 0.0, 1.0));
            float shMask = pow(1.0 - lum, 2.0);
            float hiMask = pow(lum, 2.0);
            float midMask = 1.0 - abs(lum - 0.5) * 2.0;
            col += vec3((uShadows + uShadowBoost) * 0.26 * shMask);
            col += vec3(uHighlights * 0.26 * hiMask);
            col += vec3(uMidtones * 0.18 * clamp(midMask, 0.0, 1.0));
            col = col * (1.0 + uWhites * 0.22) + vec3(uBlacks * 0.14 * (1.0 - lum));

            // Gamma
            col = pow(max(col, vec3(0.0001)), vec3(1.0 / max(uGamma, 0.25)));

            // Contrast & Highlight Rolloff
            col = (col - 0.5) * (1.0 + uContrast * 0.65) + 0.5;
            if (uRolloff > 0.01) {
                col = mix(col, col / (1.0 + col * 0.35) * 1.35, uRolloff * smoothstep(0.55, 1.0, lum));
            }
            col = clamp(col, 0.0, 1.0);

            // 3-Way Color Wheels
            col = applyColorWheel(col, uShadowWheel, shMask);
            col = applyColorWheel(col, uMidtoneWheel, clamp(midMask, 0.0, 1.0));
            col = applyColorWheel(col, uHighlightWheel, hiMask);

            // Split Toning
            float splitPivot = clamp(luma(col) + uSplitBalance * 0.25, 0.0, 1.0);
            col = mix(col, col + uSplitShadow * 0.22, (1.0 - splitPivot) * (1.0 - splitPivot));
            col = mix(col, col + uSplitHighlight * 0.22, splitPivot * splitPivot);

            // Curve LUT (Master + RGB)
            if (uCurveStrength > 0.001) {
                float cr = texture(uCurveTex, vec2(clamp(col.r, 0.0, 1.0), 0.5)).g;
                float cg = texture(uCurveTex, vec2(clamp(col.g, 0.0, 1.0), 0.5)).b;
                float cb = texture(uCurveTex, vec2(clamp(col.b, 0.0, 1.0), 0.5)).a;
                vec3 curved = vec3(
                    texture(uCurveTex, vec2(clamp(cr, 0.0, 1.0), 0.5)).r,
                    texture(uCurveTex, vec2(clamp(cg, 0.0, 1.0), 0.5)).r,
                    texture(uCurveTex, vec2(clamp(cb, 0.0, 1.0), 0.5)).r
                );
                col = mix(col, curved, uCurveStrength);
            }

            // Optional 3D .cube LUT
            if (uHasLut == 1 && uLutIntensity > 0.001) {
                vec3 lutCol = texture(uLutTex, clamp(col, 0.0, 1.0)).rgb;
                col = mix(col, lutCol, uLutIntensity);
            }

            // Hue shift, Vibrance, Saturation
            vec3 hsv = rgbToHsv(clamp(col, 0.0, 1.0));
            hsv.x = fract(hsv.x + uHueShift / 360.0 + 1.0);
            float vibBoost = uVibrance * (1.0 - hsv.y);
            hsv.y = clamp(hsv.y * uSaturation + vibBoost * 0.55, 0.0, 1.0);
            if (uHasHsl == 1 && hsv.y > 0.04) {
                float centers[8] = float[8](0.0, 0.0833, 0.1528, 0.3472, 0.5139, 0.6250, 0.7500, 0.8889);
                float hDiff = 0.0;
                float sMul = 0.0;
                float lAdd = 0.0;
                float satGate = smoothstep(0.04, 0.20, hsv.y);
                for (int i = 0; i < 8; i++) {
                    float d = abs(hsv.x - centers[i]);
                    d = min(d, 1.0 - d);
                    float w = smoothstep(0.11, 0.0, d) * satGate;
                    hDiff += uHslBands[i].x * w;
                    sMul += uHslBands[i].y * w;
                    lAdd += uHslBands[i].z * w;
                }
                hsv.x = fract(hsv.x + hDiff / 360.0 + 1.0);
                hsv.y = clamp(hsv.y * (1.0 + sMul * 0.85), 0.0, 1.0);
                hsv.z = clamp(hsv.z + lAdd * 0.28, 0.0, 1.0);
            }
            if (abs(uSkyBoost) > 0.005 && hsv.y > 0.06) {
                float dSky = abs(hsv.x - 0.595);
                dSky = min(dSky, 1.0 - dSky);
                float skyW = smoothstep(0.11, 0.02, dSky) * smoothstep(0.06, 0.22, hsv.y);
                hsv.y = clamp(hsv.y * (1.0 + uSkyBoost * skyW * 0.65), 0.0, 1.0);
                hsv.z = clamp(hsv.z * (1.0 - uSkyBoost * skyW * 0.22), 0.0, 1.0);
            }
            if (abs(uFoliageBoost) > 0.005 && hsv.y > 0.06) {
                float dFol = abs(hsv.x - 0.315);
                dFol = min(dFol, 1.0 - dFol);
                float folW = smoothstep(0.12, 0.02, dFol) * smoothstep(0.06, 0.22, hsv.y);
                hsv.y = clamp(hsv.y * (1.0 + uFoliageBoost * folW * 0.70), 0.0, 1.0);
                hsv.z = clamp(hsv.z * (1.0 + uFoliageBoost * folW * 0.14), 0.0, 1.0);
            }
            col = hsvToRgb(hsv);

            // Subtractive film-dye Color Density (deepens saturated tones instead of clipping)
            if (abs(uColorDensity) > 0.005) {
                float cMax = max(col.r, max(col.g, col.b));
                float cMin = min(col.r, min(col.g, col.b));
                float cSat = (cMax > 0.001) ? (cMax - cMin) / cMax : 0.0;
                col *= clamp(1.0 - uColorDensity * cSat * 0.42, 0.35, 1.45);
            }

            // Film Stock response hint
            if (uFilmStock > 0.5) {
                int stock = int(uFilmStock + 0.5);
                if (stock == 1) { // Portra
                    col = col * vec3(1.03, 1.01, 0.96) + vec3(0.015, 0.01, 0.005);
                } else if (stock == 2) { // CineStill 800T
                    col = col * vec3(0.95, 1.0, 1.07);
                } else if (stock == 3) { // Tri-X
                    float m = luma(col);
                    col = vec3(smoothstep(0.04, 0.96, m));
                } else if (stock == 4) { // Velvia
                    col = clamp((col - 0.5) * 1.18 + 0.5, 0.0, 1.0);
                    float m = luma(col);
                    col = mix(vec3(m), col, 1.24);
                }
            }

            // Monochrome Mix with optional B&W optical glass filter weights
            if (uMonoMix > 0.001) {
                vec3 bwW = vec3(0.299, 0.587, 0.114);
                if (uBwFilter == 1) bwW = vec3(0.75, 0.20, 0.05);      // Red filter (dark skies)
                else if (uBwFilter == 2) bwW = vec3(0.58, 0.34, 0.08); // Orange filter
                else if (uBwFilter == 3) bwW = vec3(0.45, 0.48, 0.07); // Yellow filter
                else if (uBwFilter == 4) bwW = vec3(0.14, 0.72, 0.14); // Green filter (skin/foliage)
                else if (uBwFilter == 5) bwW = vec3(0.08, 0.22, 0.70); // Blue filter (misty sky)
                float mono = clamp(dot(col, bwW), 0.0, 1.0);
                col = mix(col, vec3(mono), uMonoMix);
            }

            // Matte Black Fade
            if (uFade > 0.001) {
                col = mix(col, vec3(uFade * 0.85, uFade * 0.82, uFade * 0.90) + col * (1.0 - uFade * 0.65), 1.0);
            }

            // Bloom, Orton Glow, Halation, Anamorphic Flare & Starburst
            float blurLum = luma(blur);
            if (uBloom > 0.001) {
                float bMask = smoothstep(0.55, 1.0, blurLum);
                col += blur * bMask * uBloom * 0.55;
            }
            if (uGlow > 0.005) {
                vec3 orton = clamp(blur * 1.15, 0.0, 1.0);
                col = mix(col, 1.0 - (1.0 - col) * (1.0 - orton * 0.65), uGlow * 0.55);
            }
            if (uHalation > 0.001) {
                float hMask = smoothstep(0.68, 1.0, blurLum);
                col += vec3(1.0, 0.28, 0.12) * hMask * uHalation * 0.42;
            }
            if (uAnamorphicFlare > 0.005) {
                float streak = 0.0;
                for (int i = -3; i <= 3; i++) {
                    if (i == 0) continue;
                    vec3 s = texture(uCameraTex, clamp(uv + vec2(float(i) * uTexelSize.x * 16.0, 0.0), 0.0, 1.0)).rgb;
                    streak += smoothstep(0.76, 1.0, luma(s));
                }
                col += vec3(0.22, 0.62, 1.0) * (streak / 6.0) * uAnamorphicFlare * 0.65;
            }
            if (uStarburst > 0.005) {
                float star = 0.0;
                vec2 d1 = normalize(vec2(1.0, 1.0)) * uTexelSize * 12.0;
                vec2 d2 = normalize(vec2(-1.0, 1.0)) * uTexelSize * 12.0;
                for (int i = -2; i <= 2; i++) {
                    if (i == 0) continue;
                    float f = float(i);
                    star += smoothstep(0.80, 1.0, luma(texture(uCameraTex, clamp(uv + d1 * f, 0.0, 1.0)).rgb));
                    star += smoothstep(0.80, 1.0, luma(texture(uCameraTex, clamp(uv + d2 * f, 0.0, 1.0)).rgb));
                }
                col += vec3(1.0, 0.94, 0.78) * (star / 8.0) * uStarburst * 0.8;
            }

            // Warm animated light leak burn
            if (uLightLeak > 0.005) {
                float edgeMask = smoothstep(0.65, 0.0, vScreenCoord.x) + smoothstep(0.72, 1.0, vScreenCoord.y) * 0.6;
                float wave = 0.7 + 0.3 * sin(uTime * 0.8 + vScreenCoord.y * 3.0);
                col = 1.0 - (1.0 - clamp(col, 0.0, 1.0)) * (1.0 - vec3(1.0, 0.38, 0.08) * clamp(edgeMask, 0.0, 1.0) * wave * uLightLeak * 0.58);
            }

            // Creative stylization looks
            if (uDuotone > 0.005) {
                float dl = luma(clamp(col, 0.0, 1.0));
                vec3 duo = mix(vec3(0.06, 0.16, 0.38), vec3(0.98, 0.62, 0.22), dl);
                col = mix(col, duo, uDuotone);
            }
            if (uPosterize > 0.005) {
                float lvls = mix(18.0, 3.0, uPosterize);
                col = floor(clamp(col, 0.0, 1.0) * lvls) / lvls;
            }
            if (uSolarize > 0.005) {
                vec3 inv = mix(col, 1.0 - col, step(vec3(0.5), col));
                col = mix(col, inv, uSolarize);
            }
            if (uThermal > 0.005) {
                col = mix(col, thermalRamp(luma(clamp(col, 0.0, 1.0))), uThermal);
            }
            if (uNightVision > 0.005) {
                float nvLum = clamp(luma(col) * 1.55, 0.0, 1.0);
                float nvNoise = (hash21(gl_FragCoord.xy + fract(uTime) * 53.0) - 0.5) * 0.16;
                float nvVig = 1.0 - smoothstep(0.32, 0.72, distance(vScreenCoord, vec2(0.5)));
                vec3 nv = vec3(nvLum * 0.14, nvLum + nvNoise, nvLum * 0.18) * nvVig;
                col = mix(col, clamp(nv, 0.0, 1.0), uNightVision);
            }
            if (uNeonEdge > 0.005) {
                float gx = abs(luma(nE) - luma(nW));
                float gy = abs(luma(nN) - luma(nS));
                float edge = clamp((gx + gy) * 4.5, 0.0, 1.0);
                vec3 neon = mix(vec3(0.05, 0.85, 0.98), vec3(0.98, 0.22, 0.78), vScreenCoord.x) * edge;
                col = mix(col, col * 0.22 + neon, uNeonEdge);
            }
            if (uCrtScanlines > 0.005) {
                float scan = 0.72 + 0.28 * sin(gl_FragCoord.y * 1.85);
                col *= mix(1.0, scan, uCrtScanlines);
            }
            if (uTritone > 0.005) {
                float tl = luma(clamp(col, 0.0, 1.0));
                vec3 tri = (tl < 0.5)
                    ? mix(vec3(0.08, 0.09, 0.28), vec3(0.84, 0.44, 0.16), tl * 2.0)
                    : mix(vec3(0.84, 0.44, 0.16), vec3(0.99, 0.94, 0.80), (tl - 0.5) * 2.0);
                col = mix(col, tri, uTritone);
            }
            if (uEmboss > 0.005) {
                vec3 nw = texture(uCameraTex, clamp(uv + vec2(-uTexelSize.x, uTexelSize.y) * 2.0, 0.0, 1.0)).rgb;
                vec3 se = texture(uCameraTex, clamp(uv + vec2(uTexelSize.x, -uTexelSize.y) * 2.0, 0.0, 1.0)).rgb;
                float relief = clamp(0.5 + luma(se - nw) * 2.8, 0.0, 1.0);
                col = mix(col, vec3(relief), uEmboss);
            }
            if (uHalftone > 0.005) {
                float cellPx = 8.0;
                vec2 p = mod(gl_FragCoord.xy, cellPx) / cellPx - 0.5;
                float hl = luma(clamp(col, 0.0, 1.0));
                float r = sqrt(clamp(1.0 - hl, 0.0, 1.0)) * 0.58;
                float dotMask = smoothstep(r + 0.06, r - 0.06, length(p));
                vec3 paper = mix(vec3(0.97, 0.95, 0.90), vec3(0.09, 0.09, 0.11), dotMask);
                col = mix(col, paper, uHalftone);
            }
            if (uCrosshatch > 0.005) {
                float cl = luma(clamp(col, 0.0, 1.0));
                float ink = 1.0;
                float d1 = mod(gl_FragCoord.x + gl_FragCoord.y, 9.0);
                float d2 = mod(gl_FragCoord.x - gl_FragCoord.y + 4096.0, 9.0);
                if (cl < 0.72 && d1 < 1.6) ink = 0.25;
                if (cl < 0.48 && d2 < 1.6) ink = 0.15;
                if (cl < 0.26 && mod(gl_FragCoord.x, 7.0) < 1.8) ink = 0.06;
                col = mix(col, vec3(ink) * vec3(0.97, 0.95, 0.90), uCrosshatch);
            }

            // Vignette (morphs from circular ellipse to rounded rectangle via uVignetteRound)
            if (abs(uVignette) > 0.001) {
                vec2 vd = abs(vScreenCoord - vec2(0.5));
                float circDist = length(vd);
                vec2 boxQ = max(vd - vec2(0.18), vec2(0.0));
                float rectDist = length(boxQ) + min(max(vd.x - 0.18, vd.y - 0.18), 0.0) + 0.18;
                float dist = mix(circDist, rectDist, clamp(uVignetteRound, 0.0, 1.0));
                float vig = smoothstep(0.25, 0.82 + uVignetteFeather * 0.25, dist);
                col *= (1.0 + uVignette * vig * 0.72);
            }

            // Organic Film Grain
            if (uGrainAmount > 0.001) {
                vec2 gCoord = floor(vScreenCoord * vec2(1080.0 / max(uGrainSize, 0.5)));
                float grain = (hash21(gCoord + fract(uTime) * 17.3) - 0.5) * uGrainAmount * 0.22;
                col += vec3(grain);
            }

            col = clamp(col, 0.0, 1.0);

            // ================= MONITORING OVERLAYS =================
            float finalLum = luma(col);

            if (uFalseColor == 1) {
                if (finalLum < 0.05) col = vec3(0.45, 0.0, 0.65);
                else if (finalLum < 0.18) col = vec3(0.0, 0.2, 0.95);
                else if (finalLum < 0.35) col = vec3(0.0, 0.82, 0.75);
                else if (finalLum < 0.52) col = vec3(0.12, 0.85, 0.25);
                else if (finalLum < 0.68) col = vec3(0.95, 0.88, 0.12);
                else if (finalLum < 0.85) col = vec3(0.96, 0.50, 0.08);
                else col = vec3(0.95, 0.12, 0.12);
            } else {
                if (uZebraEnable == 1 && finalLum >= uZebraThreshold) {
                    float stripe = step(0.5, fract((gl_FragCoord.x + gl_FragCoord.y) * 0.08 + uTime * 2.0));
                    col = mix(col, vec3(0.98, 0.75, 0.14), stripe * 0.7);
                }
                if (uZebraSkin == 1 && finalLum >= 0.65 && finalLum <= 0.75) {
                    float skinStripe = step(0.5, fract((gl_FragCoord.x - gl_FragCoord.y) * 0.09 + uTime * 1.6));
                    col = mix(col, vec3(0.13, 0.83, 0.93), skinStripe * 0.65);
                }
                if (uClipping == 1) {
                    if (finalLum >= 0.985) col = vec3(1.0, 0.12, 0.12);
                    else if (finalLum <= 0.015) col = vec3(0.12, 0.35, 1.0);
                }
                if (uPeakingStrength > 0.01) {
                    float gx = abs(luma(nE) - luma(nW));
                    float gy = abs(luma(nN) - luma(nS));
                    float edge = gx + gy;
                    if (edge > uPeakingThreshold) {
                        vec3 pCol = vec3(0.96, 0.62, 0.04); // Amber
                        if (uPeakingColor == 1) pCol = vec3(0.13, 0.83, 0.93);
                        else if (uPeakingColor == 2) pCol = vec3(0.94, 0.27, 0.27);
                        else if (uPeakingColor == 3) pCol = vec3(0.06, 0.73, 0.51);
                        col = mix(col, pCol, uPeakingStrength * 0.95);
                    }
                }
                if (uDocEdge == 1) {
                    float gx = abs(luma(nE) - luma(nW));
                    float gy = abs(luma(nN) - luma(nS));
                    float mag = gx + gy;
                    if (mag > 0.14) {
                        float eGlow = smoothstep(0.14, 0.36, mag);
                        col = mix(col, vec3(0.08, 0.96, 0.88), eGlow * 0.9);
                    }
                }
                if (uGlareWarn == 1) {
                    float cMaxG = max(col.r, max(col.g, col.b));
                    float cMinG = min(col.r, min(col.g, col.b));
                    float cSatG = (cMaxG > 0.01) ? (cMaxG - cMinG) / cMaxG : 0.0;
                    if (finalLum > 0.90 && cSatG < 0.14) {
                        float pulse = 0.55 + 0.45 * sin(uTime * 6.0);
                        float checker = step(0.5, fract((gl_FragCoord.x + gl_FragCoord.y) * 0.10));
                        col = mix(col, vec3(0.96, 0.16, 0.78), checker * 0.65 * pulse);
                    }
                }
            }

            fragColor = vec4(col, 1.0);
        }
    """.trimIndent()

    val TEMPORAL_VERTEX_SHADER = """#version 300 es
        precision highp float;
        layout(location = 0) in vec2 aPos;
        layout(location = 1) in vec2 aTexCoord;
        out vec2 vUv;
        void main() {
            gl_Position = vec4(aPos, 0.0, 1.0);
            vUv = aTexCoord;
        }
    """.trimIndent()

    val TEMPORAL_BLEND_FRAGMENT_SHADER = """#version 300 es
        precision highp float;
        precision mediump sampler2D;
        in vec2 vUv;
        out vec4 fragColor;
        uniform sampler2D uCurrentTex;
        uniform sampler2D uHistoryTex;
        uniform float uEchoAmount;
        uniform float uBulbAmount;
        uniform int uCopyOnly;
        void main() {
            vec3 curr = texture(uCurrentTex, vUv).rgb;
            if (uCopyOnly == 1) {
                fragColor = vec4(curr, 1.0);
                return;
            }
            vec3 hist = texture(uHistoryTex, vUv).rgb;
            vec3 outCol = curr;
            if (uEchoAmount > 0.005) {
                float decay = mix(0.25, 0.88, clamp(uEchoAmount, 0.0, 1.0));
                outCol = mix(curr, hist, decay);
            }
            if (uBulbAmount > 0.005) {
                float hold = mix(0.86, 0.992, clamp(uBulbAmount, 0.0, 1.0));
                outCol = max(outCol, hist * hold);
            }
            fragColor = vec4(clamp(outCol, 0.0, 1.0), 1.0);
        }
    """.trimIndent()
}
