# Build an AI-Powered Maximum-Performance Camera App

Create a professional Android camera application specifically optimized for my **TECNO Spark 30C (KL5), Android 14**, extracting the maximum possible photography and video quality through advanced camera controls, computational photography, GPU processing, and AI.

This must be a real, fully functional camera application, not a UI prototype or basic camera with filters.

## 1. Core mission

Combine maximum available hardware camera capabilities, advanced computational photography, 100+ genuinely useful camera and image-adjustment controls, real-time color grading, AI-powered natural-language control, reference-photo analysis, built-in and custom presets, and professional manual controls without making everyday use complicated.

I should be able to describe the photograph I want, show the AI a reference image, and let it configure the camera automatically.

## 2. Actual device capabilities

Use these diagnostic measurements as an initial baseline. Verify them again through Camera2 at runtime instead of hardcoding them.

- Device: TECNO KL5 / Spark 30C; Android 14.
- Diagnostic chipset identification: MediaTek MT6769; board mt6768.
- OpenGL ES 3.2; approximately 5.72 GB total RAM reported.

### Rear camera — Camera 0
- Maximum verified JPEG: 4064 × 3048 (12.39 MP); maximum YUV output: 4064 × 3048.
- Manual ISO and shutter verified; reported ISO 100–16000, shutter 1/10000s–30s.
- Manual focus verified, calibration uncalibrated; manual white-balance gains verified.
- Six-frame burst approximately 4.6 FPS.
- RAW/DNG not available in diagnostic; OIS unavailable; EIS exposed and reported available.
- EV compensation exposed, but HDR bracket test ignored by camera HAL.
- 4K/30 profile enumerated, but recorder preparation failed. NOT verified working.

### Front camera — Camera 1
- Maximum verified JPEG/YUV: 3264 × 2448 (approximately 8 MP).
- Manual ISO verified, reported 100–2400; shutter 1/10000s–1/5s; manual white-balance gains verified.
- Fixed-focus lens; do not expose fake manual focus.
- Burst approximately 3.7 FPS; RAW/DNG unavailable in diagnostic.
- EIS exposed and reported available; 1080p/30 video verified working.

Do not falsely advertise 50 MP output, RAW capture, working 4K recording, optical stabilization, or real HDR bracketing. Test capabilities and use confirmed functionality. Front and rear cameras have different capabilities.

## 3. Maximum-performance camera engine

Use Android Camera2 as the primary interface. Explore every safe, accessible capability, including legitimate MediaTek and Transsion vendor-specific characteristics where they can be read and reliably tested.

Implement an adaptive computational photography pipeline:
- Multi-frame stacking, frame alignment and motion compensation.
- Temporal noise reduction and chroma/luminance denoising.
- Computational HDR using verified exposure changes, highlight and shadow recovery.
- Image fusion, super-resolution where real additional detail can be recovered.
- Intelligent sharpening, tone mapping, night photography, subject-aware processing and AI-assisted enhancement.

If true exposure bracketing is unavailable or ignored, investigate verified manual ISO/shutter combinations and measure actual captured brightness before implementing custom bracketing.

Use YUV_420_888 as primary computational input where practical, with JPEG fallback. Do not merely increase output dimensions and call it better resolution. Preserve real detail and avoid halos, smearing and excessive sharpening or noise reduction.

Optimize memory allocation, frame queues and GPU workloads. Process large images in controlled stages or tiles if necessary. Recycle camera buffers properly. Use adaptive performance profiles based on temperature, available memory, battery and processing load. Never disable thermal protection or risk hardware damage. Investigate additional supported capabilities. Do not blindly write undocumented vendor tags, exploit permissions or require root. Optional advanced experiments must be isolated and disabled by default.

## 4. AI camera operator

Integrate configurable third-party AI APIs. Allow provider, endpoint/base URL, API key, model name, vision-capable model selection, connection testing and model switching. Store keys securely and never expose them in logs or exports.

Support compatible vision models for image analysis and structured camera configuration. Example prompts:
- Make this look like a professional DSLR photograph.
- Give this scene a cinematic Japanese night-photography look.
- Make the lighting warm but preserve natural skin tones.
- Capture the best possible low-light photograph.
- Make the video look like a movie.
- Give me soft natural colors with detailed shadows.
- Recreate the color grading from my reference photograph.

Translate requests into structured camera recipes, validate against device capabilities, and apply supported parameters. Distinguish hardware camera settings, live GPU preview adjustments, computational capture settings, post-processing adjustments, and changes requiring physical lighting, positioning or composition.

Never claim software can physically change the sensor, lens, aperture or real lighting. Briefly explain when the requested result cannot be achieved through settings alone.

## 5. Reference-photo camera mode

Make this a major feature. Allow selecting a photograph from the gallery or capturing a reference image. I should be able to say: “Make my camera take photos like this.”

The vision model should analyze overall color palette, white balance, color temperature, tint, contrast, brightness, highlight and shadow treatment, black levels, saturation, vibrance, individual colors, skin tones, sharpness, texture, depth and blur, grain, film effects, lighting mood, photographic style, composition and perspective.

Generate a camera configuration that attempts to reproduce the visual style:
1. Analyze reference.
2. Generate a camera recipe.
3. Validate against device capabilities.
4. Apply supported settings.
5. Display live preview.
6. Let me adjust style strength.
7. Save as a custom preset.

Include controls to match closely, create an inspired version, preserve natural realism, or apply stronger artistic grading. Distinguish reproducible settings from properties requiring different lighting, scenery, subjects or physical positioning.

Do not automatically upload reference photographs or live camera images to external services without explicit user action. Use efficient resized image inputs when possible. If the model lacks vision, explain that limitation rather than pretending to analyze the image.

## 6. 100+ adjustment controls

Create a comprehensive registry of at least 100 distinct, useful adjustments. Categories:

- **Exposure:** ISO, shutter speed, exposure compensation, metering, AE lock, brightness, exposure curves.
- **Focus:** autofocus mode, focus distance where supported, focus peaking, focus assist, tracking and lock.
- **White balance:** Kelvin, tint, RGB gains, auto white balance, lock and presets.
- **Color grading:** hue, saturation, vibrance, temperature, tint, RGB curves, individual channels, HSL, color wheels, color balance and LUT intensity.
- **Tonal:** contrast, highlights, shadows, whites, blacks, gamma, midtones, tone curves and black/white points.
- **Detail:** sharpening, clarity, texture, local contrast, dehaze, micro-contrast and edge enhancement.
- **Noise:** luminance and chroma noise reduction, temporal noise reduction, grain preservation and detail recovery.
- **Effects:** bloom, halation, vignette, film grain, glow, lens effects, fade and split toning.
- **Computational:** stacking strength, frame alignment, ghost removal, HDR fusion, denoising, super-resolution and processing quality.
- **Video:** frame rate, bitrate, exposure, white balance, stabilization, grading, codec and available recording formats.
- **Monitoring:** histogram, waveform, zebras, focus peaking, clipping indicators, false color and composition guides.

Count only unique, genuinely implemented adjustments. Do not pad with duplicates or decorative controls. Clearly indicate whether each control affects hardware capture, live preview, recorded video or post-processing.

## 7. Live color grading

Implement real-time GPU-powered grading with RGB and individual channel curves, HSL, shadow/midtone/highlight color wheels, temperature, tint, contrast, tone mapping, highlight and shadow recovery, imported .cube LUTs, film simulation, grain, vignette and before/after comparison.

Use OpenGL ES 3.2 where appropriate. Apply grading to actual captured photos and encoded videos, not just a preview overlay. Maintain consistency between preview and final output; test the difference between preview, photo and exported video.

## 8. Preset system

Include Natural, Professional, Cinematic, Warm Film, Vintage Film, Tokyo Night, Neon Night, Moody, Horror, Black and White, Portrait, Selfie, Landscape, Food, Street Photography, Night Photography, Product Photography, Dramatic Video and Natural Video.

Presets must combine meaningful camera, color and processing settings, not just filters. Allow creating, renaming, editing, duplicating, deleting, importing and exporting presets; saving AI-generated configurations; adjusting intensity; combining compatible presets; and quick switching. Store locally and keep available offline.

## 9. Simple, Pro and Expert modes

- **Simple:** clean camera screen with AI prompts, reference matching, favorites and essential controls.
- **Pro:** manual exposure, focus, white balance, grading and advanced adjustments.
- **Expert:** full adjustment registry, diagnostics, supported vendor information and performance controls.

The AI operator should be the easiest way to control the app. Provide live preview, quick preset switching, undo, reset and a view of exactly what the AI changed. Use a polished, intuitive phone interface with clear labels and discoverable controls.

## 10. Technical architecture

Choose suitable native Android technologies: Kotlin, Camera2, Jetpack Compose, OpenGL ES 3.2, Android NDK/C++ where profiling proves beneficial, OpenCV or equivalent where useful, efficient image buffers and asynchronous processing, MediaCodec for video encoding, and local configuration/preset storage.

Use GPU acceleration when beneficial without unnecessary libraries or infrastructure. The application should work without a backend. External AI services are optional and used only for features that need them.

## 11. Performance and quality validation

Build a real benchmarking and diagnostics module measuring camera opening latency, capture latency, preview FPS, recording stability, CPU/GPU usage where available, RAM, thermal behavior, battery impact, processing duration, actual output resolution and quality.

Test each feature on the actual TECNO KL5. Compare original and processed images in daylight, indoors, low light, portraits, landscapes, moving subjects and video. Reduce expensive processing when hot or memory is limited. Include safe fallbacks when a feature fails.

## 12. Development requirements

First inspect the available project and environment. Reuse existing code where appropriate. Design an extensible architecture. Build working functionality, not demonstration screens.

Implement and test in stages:
1. Camera detection, preview and photo capture.
2. Verified manual controls.
3. GPU live color grading.
4. Photo processing and computational photography.
5. Presets and custom adjustments.
6. Video capture and video effects.
7. AI API integration.
8. Reference-photo analysis and automatic camera configuration.
9. Performance optimization and final testing.

Prioritize a complete working foundation before complicated features. Do not pretend incomplete features are finished. Keep the interface polished and intuitive. Document architecture, supported controls, known limitations, API setup and testing.

## Final objective

I want a personal professional camera system that makes the absolute best use of my TECNO KL5. I should be able to open the app, select a preset, upload a reference photo, or simply describe the photograph I want.

The AI should become my personal camera operator while the application handles hardware, computational photography, color grading and performance optimization.

**Think beyond the stock camera application. Explore every legitimate hardware capability, develop better computational methods, test them on the actual device, and deliver the best possible working result.**
