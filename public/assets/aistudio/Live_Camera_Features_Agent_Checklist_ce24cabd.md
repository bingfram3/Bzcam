# Live Professional Camera — Feature Addition Checklist

## Instructions for the coding agent

Extend the **existing camera app**. Do not rebuild the app, replace its architecture, or turn it into a post-capture photo editor. The goal is to add the missing features from the database below, with live preview and live adjustment wherever applicable.

1. First inspect the existing repository, UI, camera pipeline, presets, shaders, settings and capture flow. Run available checks and inventory each feature as existing, partial, missing or unsupported. Identify actual implementations, not just buttons or labels.
2. Skip features already implemented and working. Do not duplicate controls, filters, presets or screens under different names. For partial features, extend the existing implementation only where needed. Preserve working functionality, existing styling and saved settings.
3. Add missing features incrementally, using the current architecture and reusable processing components. Group related controls and keep the viewfinder clean, responsive and easy to use. Make applicable effects adjustable live, stackable, and saveable as custom presets.
4. Prefer real native controls when available. Where possible, provide honest software alternatives for unsupported hardware features. Do not pretend simulated ISO, shutter, aperture, optical zoom or recovered detail is genuine hardware control. Clearly label approximations and unavailable features; never crash or expose broken controls.
5. Effects intended to change the photo should also appear in the saved capture, as closely as the pipeline allows. Monitoring overlays (grids, scopes, warnings, guides) should not be baked into photos by default. Support live video effects where the existing app supports video and performance permits.
6. Optimize for the actual device: avoid unnecessary processing, reuse buffers, degrade expensive effects gracefully and preserve smooth preview. Test combinations, switching cameras, lifecycle, capture, settings persistence and performance. Do not claim support without testing.
7. Work in manageable batches. Report what was already present, what was added, what remains, and any limitations. Do not remove existing features or invent results. Ask before major architectural changes.

## Feature database

The following is a feature-only extraction from the supplied research document. Original numbering and categories are preserved. Hardware architecture, stack recommendations and performance prescriptions have been omitted. These are candidate features, not a guarantee that every effect is supported on every device. Film looks are simulations, not exact reproductions.

### Category A: Live Manual Camera Controls & Exposure

- [ ] 1. **Manual ISO Sensitivity**
   * **Live behavior:** Adjusts sensor gain immediately in viewfinder.
- [ ] 2. **Manual Shutter Speed**
   * **Live behavior:** Controls exposure duration and real-time motion blur.
- [ ] 3. **Exposure Compensation (EV)**
   * **Live behavior:** Biases Auto-Exposure target brightness live.
- [ ] 4. **Manual Focus Distance (Diopters)**
   * **Live behavior:** Racks lens focus smoothly from infinity to macro.
- [ ] 5. **Focus Mode Selector (AF-S, AF-C, Macro, Infinity)**
   * **Live behavior:** Switches live autofocus tracking behavior.
- [ ] 6. **Touch-to-Focus & Meter (Spot Metering)**
   * **Live behavior:** Sets AF/AE metering region to user tap coordinates.
- [ ] 7. **AE Lock (Auto Exposure Lock)**
   * **Live behavior:** Freezes current exposure values while panning.
- [ ] 8. **AWB Lock (Auto White Balance Lock)**
   * **Live behavior:** Freezes color temperature while panning.
- [ ] 9. **Manual White Balance (Kelvin)**
   * **Live behavior:** Adjusts color temp from 2000K–10000K live.
- [ ] 10. **Manual White Balance Tint (Green/Magenta)**
    * **Live behavior:** Compensates fluorescent/LED green-magenta shift.
    * **API/Algorithm:** Adjust G1/G2 channel gains relative to R/B in `RggbChannelVector`.
    * **HW/Perf:** Universal via GPU fallback; <0.1ms.
    * **Verify:** Verify vectorscope shift along G-M axis.
- [ ] 11. **AWB Presets (Daylight, Cloudy, Tungsten, Fluorescent, Shade)**
    * **Live behavior:** Applies hardware AWB tuning matrices.
    * **API/Algorithm:** `CaptureRequest.CONTROL_AWB_MODE`.
    * **HW/Perf:** Universal; 0ms GPU cost.
    * **Verify:** Check `CaptureResult.CONTROL_AWB_MODE`.
- [ ] 12. **Custom Gray-Card White Balance Sampling**
    * **Live behavior:** Samples live center patch to neutralize tint immediately.
    * **API/Algorithm:** 16x16 texture readback -> compute inverse RGB multipliers -> apply to shader/ISP.
    * **HW/Perf:** Universal; <0.2ms on tap.
    * **Verify:** Point at tinted card, sample, verify R=G=B.
- [ ] 13. **Hardware Aperture Control**
    * **Live behavior:** Switches physical diaphragm (e.g., f/1.5 vs f/2.4).
    * **API/Algorithm:** `CaptureRequest.LENS_APERTURE`.
    * **HW/Perf:** Multi-aperture devices only.
    * **Verify:** Confirm `CaptureResult.LENS_APERTURE` changes.
- [ ] 14. **Continuous Optical/Digital Zoom**
    * **Live behavior:** Smooth focal length zoom with seamless lens switching.
    * **API/Algorithm:** `CaptureRequest.CONTROL_ZOOM_RATIO` (Android 11+).
    * **HW/Perf:** Logical multi-camera devices.
    * **Verify:** Check physical camera ID transitions at 0.5x/1x/3x.
- [ ] 15. **Optical Image Stabilization (OIS) Toggle**
    * **Live behavior:** Enables/disables physical lens stabilization.
    * **API/Algorithm:** `CaptureRequest.LENS_OPTICAL_STABILIZATION_MODE`.
    * **HW/Perf:** OIS-equipped sensors only.
    * **Verify:** Pan slowly with OIS on/off; observe jitter reduction.
- [ ] 16. **Electronic Image Stabilization (EIS) Preview Toggle**
    * **Live behavior:** Stabilizes live preview with slight crop.
    * **API/Algorithm:** `CaptureRequest.CONTROL_VIDEO_STABILIZATION_MODE`.
    * **HW/Perf:** Universal; slight FOV crop.
    * **Verify:** Shake device; confirm edge stability.
- [ ] 17. **Antibanding Control (50Hz, 60Hz, Auto, Off)**
    * **Live behavior:** Eliminates flicker under AC artificial lights.
    * **API/Algorithm:** `CaptureRequest.CONTROL_AE_ANTIBANDING_MODE`.
    * **HW/Perf:** Universal; 0ms GPU cost.
    * **Verify:** Point at 50Hz/60Hz LED tube; confirm rolling bands disappear.
- [ ] 18. **Flash Torch Mode (Continuous Fill Light)**
    * **Live behavior:** Uses rear LED as continuous live video light.
    * **API/Algorithm:** `CaptureRequest.FLASH_MODE_TORCH`.
    * **HW/Perf:** Rear flash unit; monitor thermal limits.
    * **Verify:** LED remains lit during preview.
- [ ] 19. **Flash Torch Brightness Control**
    * **Live behavior:** Adjusts continuous LED intensity live.
    * **API/Algorithm:** `CameraManager.turnOnTorchWithStrengthLevel()` (Android 13+).
    * **HW/Perf:** Devices supporting `FLASH_INFO_STRENGTH_MAXIMUM_LEVEL > 1`.
    * **Verify:** Measure lux delta across strength steps.
- [ ] 20. **Hardware Noise Reduction Mode (Off, Fast, High Quality, Minimal)**
    * **Live behavior:** Toggles ISP denoise strength live.
    * **API/Algorithm:** `CaptureRequest.NOISE_REDUCTION_MODE`.
    * **HW/Perf:** Universal; 0ms GPU cost.
    * **Verify:** Inspect shadow grain at ISO 3200.
- [ ] 21. **Hardware Edge Enhancement (Off, Fast, High Quality)**
    * **Live behavior:** Toggles ISP sharpening live.
    * **API/Algorithm:** `CaptureRequest.EDGE_MODE`.
    * **HW/Perf:** Universal; 0ms GPU cost.
    * **Verify:** Check high-contrast edges for halos.
- [ ] 22. **Hardware Shading / Lens Vignette Correction**
    * **Live behavior:** Toggles ISP lens shading correction.
    * **API/Algorithm:** `CaptureRequest.SHADING_MODE`.
    * **HW/Perf:** Universal; 0ms GPU cost.
    * **Verify:** Observe corner brightness on uniform wall.
- [ ] 23. **Hot Pixel Correction Mode**
    * **Live behavior:** Suppresses stuck/hot sensor pixels live.
    * **API/Algorithm:** `CaptureRequest.HOT_PIXEL_MODE`.
    * **HW/Perf:** Universal; 0ms GPU cost.
    * **Verify:** Test in pitch dark at high ISO.
- [ ] 24. **Auto-Exposure Bracketing Live Preview Toggle**
    * **Live behavior:** Cycles preview between -2, 0, +2 EV or splits viewfinder.
    * **API/Algorithm:** Repeating burst `CaptureRequest` or GPU EV preview emulation.
    * **HW/Perf:** Universal; <0.2ms.
    * **Verify:** Confirm alternating/split exposure bands.
- [ ] 25. **Exposure Priority Mode (Shutter vs ISO Priority)**
    * **Live behavior:** User locks shutter or ISO while app adjusts the other.
    * **API/Algorithm:** Software AE loop reading `LENS`/`SENSOR` luminance via `CaptureResult`.
    * **HW/Perf:** Manual sensor capability.
    * **Verify:** Change ambient light; verify locked parameter holds steady.
- [ ] 26. **Slow-Shutter Long Exposure Simulation (Live Bulb)**
    * **Live behavior:** Accumulates light trails live in viewfinder up to 30s.
    * **API/Algorithm:** Ping-pong FP16 FBO averaging/maximum blending in GLES/Vulkan.
    * **HW/Perf:** Universal GPU; <0.8ms per frame.
    * **Verify:** Wave light source; watch continuous trail build live.
- [ ] 27. **RAW/DNG Live Stream Preview Toggle**
    * **Live behavior:** Displays un-processed linear Bayer preview.
    * **API/Algorithm:** `ImageFormat.RAW_SENSOR` -> GPU demosaic shader (Malvar-He-Cutler).
    * **HW/Perf:** `REQUEST_AVAILABLE_CAPABILITIES_RAW`; ~2.5ms.
    * **Verify:** Verify raw linear contrast and true sensor dynamic range.
- [ ] 28. **Frame Rate Target Selector (24, 30, 60 FPS)**
    * **Live behavior:** Adjusts sensor frame duration for motion cadence.
    * **API/Algorithm:** `CaptureRequest.CONTROL_AE_TARGET_FPS_RANGE`.
    * **HW/Perf:** Sensor-dependent.
    * **Verify:** Verify frame delta timestamps.
- [ ] 29. **Color Correction Transform Matrix Override**
    * **Live behavior:** Bypasses default camera color profile for flat/log look.
    * **API/Algorithm:** `COLOR_CORRECTION_TRANSFORM` (`ColorSpaceTransform`).
    * **HW/Perf:** Manual post-processing capability.
    * **Verify:** Confirm color gamut shifts on Macbeth ColorChecker.
- [ ] 30. **AE Metering Mode (Center-Weighted, Spot, Matrix/Multi)**
    * **Live behavior:** Changes how brightness is weighted across the frame.
    * **API/Algorithm:** Custom `MeteringRectangle[]` weighting grids.
    * **HW/Perf:** Universal; 0ms GPU cost.
    * **Verify:** Place bright bulb at corner vs center; verify exposure response.


### Category B: Real-Time Color Grading & Image Adjustments

- [ ] 31. **Exposure (GPU EV Gain)** — Multiplies linear RGB by $2^{\text{ev}}$.
- [ ] 32. **Brightness (Linear Offset)** — Additive offset in linear/gamma space.
- [ ] 33. **Contrast (S-Curve / Pivot)** — Pivot-centered power/logistic curve around 0.18 middle gray.
- [ ] 34. **Highlights Recovery** — Luminance-masked compression above 0.7 threshold.
- [ ] 35. **Shadows Lift** — Luminance-masked exponential boost below 0.3 threshold.
- [ ] 36. **Whites Point** — Remaps upper clipping threshold (0.85–1.0).
- [ ] 37. **Blacks Point** — Remaps lower black floor (0.0–0.15).
- [ ] 38. **Clarity (Midtone Local Contrast)** — High-pass difference-of-Gaussians weighted to midtones.
- [ ] 39. **Dehaze** — Dark-channel prior approximation boosting contrast & saturation in hazy regions.
- [ ] 40. **Texture / Micro-Contrast** — High-frequency Laplacian sharpening masked to protect skin/noise.
- [ ] 41. **Saturation (Global)** — Interpolates between Rec.709 luma and RGB.
- [ ] 42. **Vibrance (Smart Saturation)** — Boosts low-saturation pixels while protecting skin tones and clipping.
- [ ] 43. **Color Temperature (GPU Mired Shift)** — Shifts RGB along Planckian curve.
- [ ] 44. **Color Tint (GPU Green-Magenta)** — Adjusts green vs red+blue balance.
- [ ] 45. **3-Way Color Wheels: Shadows Lift** — Additive RGB vector weighted by shadow luma mask.
- [ ] 46. **3-Way Color Wheels: Midtones Gamma** — Power curve per channel weighted by midtone bell curve.
- [ ] 47. **3-Way Color Wheels: Highlights Gain** — Multiplicative RGB vector weighted by highlight mask.
- [ ] 48. **RGB Master Tone Curve (5-Point Spline)** — 1D LUT texture generated on CPU from cubic spline.
- [ ] 49. **Red Channel Curve** — Independent 1D LUT for Red channel.
- [ ] 50. **Green Channel Curve** — Independent 1D LUT for Green channel.
- [ ] 51. **Blue Channel Curve** — Independent 1D LUT for Blue channel.
- [ ] 52. **HSL Secondary: Red (Hue/Sat/Lum)** — Smoothstep hue mask around $0^\circ/360^\circ$.
- [ ] 53. **HSL Secondary: Orange (Hue/Sat/Lum)** — Smoothstep hue mask around $30^\circ$.
- [ ] 54. **HSL Secondary: Yellow (Hue/Sat/Lum)** — Smoothstep hue mask around $60^\circ$.
- [ ] 55. **HSL Secondary: Green (Hue/Sat/Lum)** — Smoothstep hue mask around $120^\circ$.
- [ ] 56. **HSL Secondary: Aqua/Cyan (Hue/Sat/Lum)** — Smoothstep hue mask around $180^\circ$.
- [ ] 57. **HSL Secondary: Blue (Hue/Sat/Lum)** — Smoothstep hue mask around $240^\circ$.
- [ ] 58. **HSL Secondary: Purple (Hue/Sat/Lum)** — Smoothstep hue mask around $280^\circ$.
- [ ] 59. **HSL Secondary: Magenta (Hue/Sat/Lum)** — Smoothstep hue mask around $320^\circ$.
- [ ] 60. **Channel Mixer (R/G/B Output Matrix)** — $3 \times 3$ matrix multiplication for infrared/mono looks.
- [ ] 61. **Split Toning: Highlight Hue & Saturation** — Screen/Overlay tint above luminance pivot.
- [ ] 62. **Split Toning: Shadow Hue & Saturation** — Multiply/Softlight tint below luminance pivot.
- [ ] 63. **Split Toning Balance** — Shifts the shadow/highlight pivot point.
- [ ] 64. **Fade (Lifted Black Floor)** — Linearly maps $0.0 \rightarrow \text{fade\_level}$ for matte film look.
- [ ] 65. **Highlight Roll-off (Filmic Knee)** — ACES/Reinhard soft shoulder compression to prevent harsh clipping.
- [ ] 66. **Color Density / Subtractive Saturation** — Darkens highly saturated colors like analog dye layers.
- [ ] 67. **B&W Color Filter Mixer (R, O, Y, G, C, B)** — Weighted monochrome conversion simulating glass lens filters.
- [ ] 68. **Skin Tone Line Qualifier & Protection** — Isolates I-line ($123^\circ$) hue to preserve natural skin during heavy grading.
- [ ] 69. **Global Hue Rotate** — Rodrigues rotation matrix around the neutral $(1,1,1)$ axis.
- [ ] 70. **Log Profile Conversion (sLog3 / V-Log / C-Log Emulation)** — Logarithmic curve shaping for video/flat stills.



### Category C: Live Filters, Effects & Photographic Looks

#### Sub-Category C1: Cinema & Hollywood Color Grades (25 Looks)
- [ ] 71. Teal & Orange Blockbuster
- [ ] 72. Bleach Bypass (Low sat, high contrast)
- [ ] 73. Cyberpunk Neon Night (Magenta/Cyan shift)
- [ ] 74. Matrix Green Phosphor
- [ ] 75. Dune Desert Ochre
- [ ] 76. Joker Emerald & Rust
- [ ] 77. Blade Runner Sodium Vapor
- [ ] 78. Golden Hour Anamorphic
- [ ] 79. Arctic Moonlight Blue
- [ ] 80. Noir High-Contrast Silver
- [ ] 81. Neo-Noir Rain Slate
- [ ] 82. Pastel Wes Anderson Symmetry
- [ ] 83. Warm Italian Espresso
- [ ] 84. Tokyo Street Rain (Cool shadows, warm neon)
- [ ] 85. Vintage 70s Exploitation Warm
- [ ] 86. Technicolor 2-Strip (Red/Cyan)
- [ ] 87. Technicolor 3-Strip (Vibrant primary separation)
- [ ] 88. Fincher Olive Green Desat
- [ ] 89. Euphoria Violet Haze
- [ ] 90. Sci-Fi Clean Sterile Cyan
- [ ] 91. Western Sepia Dust
- [ ] 92. Autumn Foliage Amber
- [ ] 93. Midsommar Bright Overexposed Daylight
- [ ] 94. Horror Sickly Tungsten
- [ ] 95. French New Wave Soft Mono

#### Sub-Category C2: Street, Urban & Architectural Looks (20 Looks)
- [ ] 96. Concrete Jungle Neutral
- [ ] 97. Night Market Tungsten Pop
- [ ] 98. Rainy Asphalt Reflectance
- [ ] 99. Brutalist High-Key Mono
- [ ] 100. Subway Fluorescent Green
- [ ] 101. Golden Alleyway Contrast
- [ ] 102. Blue Hour Twilight Balance
- [ ] 103. Foggy Morning Low-Contrast
- [ ] 104. Vivid Graffitti Punch
- [ ] 105. Minimalist White & Slate
- [ ] 106. Sunset Silhouette Warmth
- [ ] 107. Gritty Cross-Process Urban
- [ ] 108. Chrome & Glass Cool Steel
- [ ] 109. Neon Sign Glow Boost
- [ ] 110. Overcast Editorial Matte
- [ ] 111. High-ISO Street Grain Mono
- [ ] 112. Dusty Industrial Rust
- [ ] 113. Warm Bistro Candlelight
- [ ] 114. Cyberpunk Rain Wetness
- [ ] 115. Clean Scandi Architecture

#### Sub-Category C3: Portrait & Fashion Editorial Looks (20 Looks)
- [ ] 116. Warm Glow Porcelain
- [ ] 117. High-Fashion Editorial Mono
- [ ] 118. Sun-Kissed Bronze
- [ ] 119. Soft Pastel Peach
- [ ] 120. Moody Chiaroscuro Portrait
- [ ] 121. Vogue Studio Crisp
- [ ] 122. Airy Bright White Wedding
- [ ] 123. Golden Backlight Bloom
- [ ] 124. Cool Studio Neutral
- [ ] 125. Matte Vintage Magazine
- [ ] 126. Rich Cocoa Skin Contrast
- [ ] 127. Velvet Rose Tint
- [ ] 128. Dramatic Low-Key Black
- [ ] 129. Clean Beauty Daylight
- [ ] 130. Dreamy Soft-Focus Glamour
- [ ] 131. Indie Film Portrait Green
- [ ] 132. High-Contrast Flash Snap
- [ ] 133. Warm Autumn Knitwear
- [ ] 134. Ethereal Fairy Highlight
- [ ] 135. Classic Hollywood Silver

#### Sub-Category C4: Landscape, Nature & Travel Looks (20 Looks)
- [ ] 136. Deep Alpine Pine
- [ ] 137. Tropical Turquoise Ocean
- [ ] 138. Desert Terracotta
- [ ] 139. Misty Forest Emerald
- [ ] 140. Vivid Wildflower Boost
- [ ] 141. Volcanic Basalt Dark
- [ ] 142. Mediterranean White & Blue
- [ ] 143. Nordic Fjord Desaturated
- [ ] 144. Sunrise Peach Horizon
- [ ] 145. Autumn Maple Crimson
- [ ] 146. Mossy Green Shadows
- [ ] 147. Dramatic Storm Clouds
- [ ] 148. Golden Wheat Field
- [ ] 149. Glacial Ice Blue
- [ ] 150. Canyon Red Rock
- [ ] 151. Lush Rainforest Humidity
- [ ] 152. Savanna Dry Gold
- [ ] 153. Pastel Coastal Mist
- [ ] 154. Monochrome Ansel Zone System
- [ ] 155. Aerial Haze Cutter

#### Sub-Category C5: Optical & Spatial Real-Time Effects (35 Effects)
- [ ] 156. **Halation (Red/Orange Highlight Fringe)** — High-luma threshold -> Red channel Gaussian blur -> Screen blend.
- [ ] 157. **Pro-Mist / Black Diffusion (1/8, 1/4, 1/2, 1)** — Multi-level mipmap bloom with lifted shadows.
- [ ] 158. **Anamorphic Horizontal Streak Flare** — 1D horizontal blur on specular highlights.
- [ ] 159. **Starburst Diffraction Filter (4-point / 6-point)** — Rotated 1D directional blur streaks.
- [ ] 160. **Chromatic Aberration (Radial R/B Fringe)** — Radial UV scaling per RGB channel.
- [ ] 161. **Swirly Bokeh (Petzval Effect)** — Tangential radial blur outside center radius.
- [ ] 162. **Tilt-Shift Miniature (Linear Band)** — Distance-to-line variable Gaussian blur.
- [ ] 163. **Radial Zoom Blur** — Multi-tap ray sampling from center point.
- [ ] 164. **Orton Glow Effect** — Overexposed blurred layer multiplied over sharp base.
- [ ] 165. **Vignette (Optical Cos⁴ Falloff)** — Natural radial darkening matching lens physics.
- [ ] 166. **Vignette (Feather & Roundness Adjustable)** — Rounded rectangle SDF mask darkening.
- [ ] 167. **Kaleidoscope (4-way / 6-way / 8-way)** — Polar coordinate angle folding.
- [ ] 168. **Mirror Split (Horizontal / Vertical)** — UV reflection across center axis.
- [ ] 169. **Light Leak (Warm Edge Burn)** — Animated procedural noise gradient in screen blend.
- [ ] 170. **Double Exposure (Live Ghost Overlay)** — Blends frozen reference frame with live feed.
- [ ] 171. **CRT Scanlines & Phosphor Mask** — Modulo row darkening + subpixel RGB striping.
- [ ] 172. **VHS Chromatic Bleed & Tracking Wave** — Horizontal UV sine wave + YIQ chroma blur.
- [ ] 173. **Pixelate / Mosaic** — Quantized UV sampling coordinates.
- [ ] 174. **Halftone Newspaper Dots** — Rotated sine-grid dot thresholding.
- [ ] 175. **Crosshatch Sketch Shader** — Multi-angle Sobel edge hatching.
- [ ] 176. **Sobel Neon Edge Outline** — Gradient magnitude mapped to neon hue.
- [ ] 177. **Thermal / False Infrared Vision** — Luma mapped to Ironbow color ramp.
- [ ] 178. **Night Vision Phosphor Green** — Boosted luma + green ramp + scan noise + circular vignette.
- [ ] 179. **Glitch RGB Channel Split** — Random block UV offset driven by frame clock.
- [ ] 180. **Fisheye / Barrel Distortion** — Radial polynomial UV warp ($r' = r + k_1 r^3$).
- [ ] 181. **Pincushion / Defish Correction** — Negative $k_1$ radial warp.
- [ ] 182. **Prism Split Refraction** — Multi-offset translucent RGB overlays.
- [ ] 183. **Dreamy Motion Trail (Echo)** — Temporal ping-pong frame decay blend.
- [ ] 184. **Duotone Gradient Map** — Smooth luma interpolation between two user colors.
- [ ] 185. **Tritone Gradient Map** — Luma interpolation across shadow/mid/highlight colors.
- [ ] 186. **Posterize / Quantize** — `floor(color * levels) / levels`.
- [ ] 187. **Solarize (Sabattier Effect)** — Inverts luminance values above threshold.
- [ ] 188. **Oil Paint (Kuwahara Filter)** — Quadrant variance minimization (optimized 5x5 radius).
- [ ] 189. **Soft Emboss Relief** — Directional convolution kernel offset.
- [ ] 190. **Glass Raindrop Refraction** — Normal-mapped cellular noise refraction over live feed.


### Category D: Real-Time Film Stock Simulations (40 Distinct Stocks)

#### Color Negative Stocks (15)
- [ ] 191. **Kodak Portra 160** (Fine grain, soft pastel skin tones)
- [ ] 192. **Kodak Portra 400** (Balanced warm skin, wide highlight latitude)
- [ ] 193. **Kodak Portra 800** (Punchy warmth, rich shadows)
- [ ] 194. **Kodak Ektar 100** (Ultra-vivid reds/blues, fine grain)
- [ ] 195. **Kodak Gold 200** (Nostalgic golden yellow bias)
- [ ] 196. **Kodak ColorPlus 200** (Warm amber cast, moderate grain)
- [ ] 197. **Kodak UltraMax 400** (Cool blue shadows, punchy greens)
- [ ] 198. **Kodak Vision3 50D** (Daylight cinema, clean highlights)
- [ ] 199. **Kodak Vision3 250D** (Cinema latitude, organic greens)
- [ ] 200. **Kodak Vision3 500T** (Tungsten cinema, cool ambient)
- [ ] 201. **CineStill 800T** (Tungsten balance + strong red halation)
- [ ] 202. **CineStill 50D** (Daylight cinema + subtle halation)
- [ ] 203. **Fujifilm Pro 400H** (Cool cyan/green pastel highlights)
- [ ] 204. **Fujifilm Superia 400** (Magenta-green balance, crisp grain)
- [ ] 205. **Fujifilm C200** (Slightly cool natural greens)

#### Slide / Reversal Stocks (8)
- [ ] 206. **Fujifilm Velvia 50** (Extreme saturation, deep blacks)
- [ ] 207. **Fujifilm Provia 100F** (Neutral accuracy, crisp micro-contrast)
- [ ] 208. **Fujifilm Astia 100F** (Soft portrait slide contrast)
- [ ] 209. **Kodak Ektachrome E100** (Cool crisp highlights, vivid blues)
- [ ] 210. **Kodachrome 64** (Classic archival reds, warm deep shadows)
- [ ] 211. **Kodachrome 200** (Grittier archival warmth)
- [ ] 212. **Lomography Cross-Process X-Pro** (Extreme yellow/green/blue shift)
- [ ] 213. **Agfa Vista 200** (Punchy warm reds)

#### Black & White Stocks (10)
- [ ] 214. **Kodak Tri-X 400** (Classic gritty contrast, bold grain)
- [ ] 215. **Kodak T-Max 100** (Ultra-fine T-grain, smooth midtones)
- [ ] 216. **Kodak T-Max 3200** (Heavy expressive grain, high speed)
- [ ] 217. **Ilford HP5 Plus 400** (Wide gray latitude, flat shadows)
- [ ] 218. **Ilford Delta 100** (Sharp modern core-shell grain)
- [ ] 219. **Ilford Delta 3200** (Atmospheric moody grain)
- [ ] 220. **Ilford FP4 Plus 125** (Rich creamy midtones)
- [ ] 221. **Fujifilm Neopan Acros II 100** (Deepest blacks, extreme sharpness)
- [ ] 222. **Agfa APX 400** (Vintage European contrast)
- [ ] 223. **Cinestill BwXX (Double-X)** (Classic Hollywood cinema mono)

#### Instant & Specialty Stocks (7)
- [ ] 224. **Polaroid SX-70** (Warm faded cyan shadows, soft glow)
- [ ] 225. **Polaroid 600** (Slight magenta-green shift, vintage border option)
- [ ] 226. **Fujifilm Instax Mini** (High-contrast cool highlights)
- [ ] 227. **LomoChrome Purple** (Shifts greens to vibrant purples)
- [ ] 228. **LomoChrome Metropolis** (Desaturated olive-teal shadows)
- [ ] 229. **Kodak Aerochrome (Infrared Emulation)** (Shifts foliage to crimson red)
- [ ] 230. **Wet Plate Collodion** (Ortho blue-sensitive mono + heavy border artifacts)


### Category E: Live Portrait, Background Blur & Face Enhancement

- [ ] 231. **Live Person Segmentation Mask** — 256x256/512x512 TFLite Selfie Segmenter running at 30fps with bilateral upsampling.
- [ ] 232. **Real-Time Bokeh (Circular Disk Blur)** — Weighted disk kernel applied using inverse segmentation mask.
- [ ] 233. **Aperture Blade Bokeh (Hexagonal / Octagonal)** — Polygonal kernel sampling for authentic lens blades.
- [ ] 234. **Anamorphic Oval Bokeh** — Stretched vertical ellipse blur kernel.
- [ ] 235. **Live Foreground/Background Depth Separation** — Uses dual-camera disparity or ToF sensor when available.
- [ ] 236. **Edge Feather & Hair Refinement** — Guided Filter edge-aware smoothing on mask boundary.
- [ ] 237. **Background Desaturation (Color Pop)** — Keeps subject in color while desaturating background.
- [ ] 238. **Background Dimming (Studio Vignette)** — Lowers background exposure by 1–3 stops live.
- [ ] 239. **Background Replacement (Chroma/AI)** — Composites custom image/gradient behind live subject.
- [ ] 240. **Virtual Studio Key Light** — Directional lighting overlay anchored to 3D face mesh normals.
- [ ] 241. **Virtual Studio Rim Light** — Sobel edge detection on person mask to add subtle rim glow.
- [ ] 242. **Live Skin Smoothing (Frequency Separation)** — Bilateral/Surface blur applied strictly inside face skin mask.
- [ ] 243. **Real-Time Blemish/Acne Softening** — Local variance thresholding inside face mesh cheek/forehead ROIs.
- [ ] 244. **Live Under-Eye Brightening** — Luma lift mapped to MediaPipe Face Mesh infraorbital landmarks.
- [ ] 245. **Eye Clarity & Catchlight Boost** — Micro-contrast + circular catchlight reflection on iris landmarks.
- [ ] 246. **Teeth Whitening** — Yellow-desaturation + luma boost masked to inner lip landmarks.
- [ ] 247. **Lip Tint Enhancement** — Natural hue-shifted overlay masked to lip polygons.
- [ ] 248. **Face Glow / Dewy Skin Specular** — Soft highlight boost on forehead/nose/cheekbone normals.
- [ ] 249. **Natural Skin Tone Evenness** — Smooths red/green chrominance variance inside face mask.
- [ ] 250. **Live Face Mesh Relighting (Rembrandt / Split)** — 3D normal-dot-light shading using 468 Face Mesh points.
- [ ] 251. **Subtle Eye Enlarge** — Local radial UV pinch around iris center landmarks.
- [ ] 252. **Subtle Face Contour / Slimming** — Mesh vertex displacement along jawline landmarks.
- [ ] 253. **Live Head Pose Guide** — Tracks yaw/pitch/roll for symmetrical passport/studio framing.
- [ ] 254. **Multi-Face Live Tracking & Bokeh Priority** — Ensures all detected faces stay sharp.
- [ ] 255. **Portrait Background Grain Control** — Applies heavier film grain to blurred background only.


### Category F: Computational Photography & Real-Time Enhancement

- [ ] 256. **Live Temporal Denoising** — Optical-flow/motion-compensated exponential moving average across frames.
- [ ] 257. **Real-Time Multi-Frame HDR Preview** — Fuses alternating short/long exposure preview frames via Mertens exposure fusion.
- [ ] 258. **Zero-Shutter-Lag (ZSL) Ring Buffer** — Continuously caches last 10 full-res frames in RAM for instant capture.
- [ ] 259. **Live Super-Resolution Digital Zoom (Detail Boost)** — Multi-frame shift-and-add alignment for 2x–5x zoom.
- [ ] 260. **Adaptive Local Tone Mapping (Shadow Boost)** — Real-time luminance pyramid compression to lift dark scenes live.
- [ ] 261. **Real-Time Sky Detection & Enhancement** — Semantic mask boosts sky blue contrast without affecting foreground.
- [ ] 262. **Live Foliage Enhancement** — Semantic mask enriches greens naturally.
- [ ] 263. **Highlight Clipping Recovery (RAW/10-bit)** — Reconstructs blown highlights using 10-bit HDR/RAW10 buffer headroom.
- [ ] 264. **Ultra HDR (JPEG_R) Gainmap Preview** — Android 14+ HDR live preview displaying >1.0 peak luminance.
- [ ] 265. **Live Motion-Blur Free Frame Selection (Lucky Shot)** — Scores sharpness via Laplacian variance on ZSL ring buffer.
- [ ] 266. **Real-Time Lens Distortion Auto-Correction** — Uses `LENS_DISTORTION` intrinsics in vertex shader.
- [ ] 267. **Real-Time Chromatic Aberration Auto-Correction** — Uses calibrated lens intrinsics per focal length.
- [ ] 268. **Live Document Perspective Rectification Preview** — Detects 4 corners and shows live warped top-down preview.
- [ ] 269. **Live Glare/Reflection Reduction** — Highlights high-specular flat regions for user angle guidance.
- [ ] 270. **Real-Time Color Constancy (Auto Gray-World)** — Dynamic GPU white-balance stabilization.
- [ ] 271. **Live Panorama Stitching Guide** — Gyroscope-assisted frame alignment overlay.
- [ ] 272. **Live Astrophotography Star Stack Preview** — Aligns and accumulates starlight frames live.
- [ ] 273. **Hardware HDR+ / Vendor Night Extension** — Android `CameraExtensionCharacteristics` (`EXTENSION_NIGHT`, `EXTENSION_HDR`).
- [ ] 274. **Auto Scene Classification Engine** — Lightweight MobileNet suggests optimal LUT/exposure profile.
- [ ] 275. **Live Flicker Frequency Detection** — Temporal FFT on luminance strips to auto-set shutter speed.


### Category G: Professional Monitoring Tools & Composition Guides

- [ ] 276. **Focus Peaking (Red, Green, Blue, Yellow, White)** — Sobel edge threshold overlay highlighting in-focus planes.
- [ ] 277. **Focus Peaking Sensitivity Slider** — Adjusts gradient magnitude threshold live.
- [ ] 278. **Zebra Stripes (Overexposure Warning, 70%–100%)** — Animated diagonal stripes where luma > threshold.
- [ ] 279. **Zebra Stripes (Skin Tone Range, 50%–70%)** — Flags optimal skin exposure bands.
- [ ] 280. **False Color Exposure Map (IRE Scale)** — Maps luminance values to ARRI-style spectral exposure colors.
- [ ] 281. **Clip Warning (RGB Blown Channels)** — Flashes pure black/blue for crushed shadows and red for clipped highlights.
- [ ] 282. **Real-Time RGB Histogram** — Vulkan/GLES Compute shader atomic-add bins rendered at 15–30Hz.
- [ ] 283. **Real-Time Luminance Histogram** — Single-channel brightness distribution overlay.
- [ ] 284. **Live Waveform Monitor (Luma)** — Vertical column brightness projection matching broadcast scopes.
- [ ] 285. **Live Vectorscope (Chrominance + Skin Line)** — UV scatter plot with I-line reference reticle.
- [ ] 286. **Rule of Thirds Grid** — Classic 3x3 framing overlay.
- [ ] 287. **Golden Ratio / Phi Grid (1:0.618:1)** — Harmonic composition grid.
- [ ] 288. **Golden Spiral (Fibonacci, 4 Orientations)** — Logarithmic spiral guide.
- [ ] 289. **Diagonal Triangles Guide** — Dynamic diagonal composition lines.
- [ ] 290. **Center Crosshair & Level Reticle** — Precision axis alignment.
- [ ] 291. **Dual-Axis Digital Spirit Level (Roll & Pitch)** — Driven by `Sensor.TYPE_ROTATION_VECTOR` smoothed with low-pass filter.
- [ ] 292. **Top-Down Flat-Lay Level** — Circular bubble reticle for 90-degree overhead shots.
- [ ] 293. **Aspect Ratio Crop Masks (16:9, 4:3, 1:1, 3:2, 2.39:1, 9:16)** — Translucent or solid letterbox mattes.
- [ ] 294. **Social Safe-Zone Overlays (Reels/TikTok/YouTube)** — Shows UI obstruction zones live.
- [ ] 295. **Live Loupe / Punch-In Focus Assist (2x / 4x)** — Crops GPU texture center for critical manual focusing.
- [ ] 296. **Split-Screen Before/After Wipe** — Draggable vertical divider comparing raw ISP feed vs active shader pipeline.
- [ ] 297. **Ghost Reference Overlay (Opacity Adjustable)** — Loads previous photo semi-transparently for exact alignment.
- [ ] 298. **Live Audio Level Meter (dBFS)** — Dual-channel peak meter for video readiness.
- [ ] 299. **Battery & Thermal Headroom HUD** — Real-time thermal status & storage remaining estimate.
- [ ] 300. **Live Shutter Angle / Exposure Readout** — Displays ISO, Shutter ($1/x$), Aperture, EV offset, and Kelvin.
- [ ] 301. **Histogram Clipping Indicator LEDs** — Instant corner flags for highlight/shadow clip.
- [ ] 302. **Grid Color & Opacity Customization** — Ensures visibility against bright or dark scenes.
- [ ] 303. **Tap-to-Hide HUD Clean Viewfinder** — Full immersion mode while keeping shaders active.
- [ ] 304. **Custom Preset QR Export/Import** — Encodes active shader graph parameters into a shareable preset code.
- [ ] 305. **Hardware Volume Key Shutter & Focus Control** — Tactile physical camera operation.
