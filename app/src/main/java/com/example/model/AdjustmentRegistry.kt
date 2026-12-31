package com.example.model

import androidx.compose.runtime.Immutable
import java.util.Locale

@Immutable
data class AdjustmentDef(
    val key: String,
    val label: String,
    val category: ControlCategory,
    val scope: ControlScope,
    val min: Float,
    val max: Float,
    val default: Float,
    val step: Float = 0.01f,
    val unit: String = "",
    val description: String = "",
    val requiresManualFocus: Boolean = false,
    val requiresFlash: Boolean = false,
    val valueFormatter: ((Float) -> String)? = null
) {
    fun formatValue(value: Float): String {
        valueFormatter?.let { return it(value) }
        return when {
            step >= 1f -> "${value.toInt()}$unit"
            step >= 0.1f -> String.format(Locale.US, "%.1f%s", value, unit)
            else -> String.format(Locale.US, "%.2f%s", value, unit)
        }
    }
}

/**
 * Comprehensive registry of 112 genuinely distinct camera, GPU color grading,
 * computational photography, video, and monitoring adjustments.
 * Every control maps cleanly to real Camera2, OpenGL ES 3.2 shader, processing pipeline,
 * MediaCodec video, or live monitoring overlay parameters.
 */
object AdjustmentRegistry {

    private fun pct(v: Float): String = "${(v * 100f).toInt()}%"
    private fun signed(v: Float): String = if (v > 0f) "+${(v * 100f).toInt()}" else "${(v * 100f).toInt()}"
    private fun toggle(v: Float): String = if (v >= 0.5f) "ON" else "OFF"
    private fun shutterFmt(sec: Float): String = when {
        sec >= 1f -> String.format(Locale.US, "%.1fs", sec)
        sec > 0f -> "1/${(1f / sec).toInt().coerceAtLeast(1)}"
        else -> "Auto"
    }

    val all: List<AdjustmentDef> = listOf(
        // ==================== 1. EXPOSURE (12) ====================
        AdjustmentDef("exp_iso", "ISO Sensitivity", ControlCategory.EXPOSURE, ControlScope.HARDWARE, 100f, 16000f, 200f, 50f, "", "Sensor analog/digital gain"),
        AdjustmentDef("exp_shutter_sec", "Shutter Speed", ControlCategory.EXPOSURE, ControlScope.HARDWARE, 0.0001f, 30f, 0.0166f, 0.0005f, "s", "Exposure integration time", valueFormatter = ::shutterFmt),
        AdjustmentDef("exp_ev", "EV Compensation", ControlCategory.EXPOSURE, ControlScope.HARDWARE, -3f, 3f, 0f, 0.1f, " EV", "AE target exposure offset"),
        AdjustmentDef("exp_metering_mode", "Metering Mode", ControlCategory.EXPOSURE, ControlScope.HARDWARE, 0f, 2f, 0f, 1f, "", "0=Matrix, 1=Center, 2=Spot", valueFormatter = { when (it.toInt()) { 1 -> "Center"; 2 -> "Spot"; else -> "Matrix" } }),
        AdjustmentDef("exp_ae_priority", "AE Priority Bias", ControlCategory.EXPOSURE, ControlScope.HARDWARE, -1f, 1f, 0f, 0.05f, "", "Bias shutter vs ISO in auto mode", valueFormatter = ::signed),
        AdjustmentDef("exp_brightness", "Exposure Lift", ControlCategory.EXPOSURE, ControlScope.PREVIEW, -2f, 2f, 0f, 0.02f, " EV", "Linear GPU exposure multiplier"),
        AdjustmentDef("exp_highlight_protect", "Highlight Guard", ControlCategory.EXPOSURE, ControlScope.POST, 0f, 1f, 0.35f, 0.01f, "", "Auto-bias to prevent sky clipping", valueFormatter = ::pct),
        AdjustmentDef("exp_shadow_boost", "Shadow Exposure Lift", ControlCategory.EXPOSURE, ControlScope.PREVIEW, 0f, 1f, 0f, 0.01f, "", "Selective low-luminance gain", valueFormatter = ::pct),
        AdjustmentDef("exp_auto_max_iso", "Auto ISO Ceiling", ControlCategory.EXPOSURE, ControlScope.HARDWARE, 400f, 16000f, 3200f, 100f, "", "Upper ISO limit for auto exposure"),
        AdjustmentDef("exp_auto_min_shutter", "Min Handhold Shutter", ControlCategory.EXPOSURE, ControlScope.HARDWARE, 0.002f, 0.125f, 0.0166f, 0.001f, "", "Slowest shutter allowed before raising ISO", valueFormatter = ::shutterFmt),
        AdjustmentDef("exp_flicker_freq", "Anti-Banding", ControlCategory.EXPOSURE, ControlScope.HARDWARE, 0f, 2f, 0f, 1f, "", "0=Auto, 1=50Hz, 2=60Hz", valueFormatter = { when (it.toInt()) { 1 -> "50Hz"; 2 -> "60Hz"; else -> "Auto" } }),
        AdjustmentDef("exp_flash_strength", "Torch Assist Level", ControlCategory.EXPOSURE, ControlScope.HARDWARE, 0f, 1f, 0f, 0.05f, "", "Continuous fill-torch intensity", requiresFlash = true, valueFormatter = ::pct),
        AdjustmentDef("exp_priority_mode", "Exposure Priority", ControlCategory.EXPOSURE, ControlScope.HARDWARE, 0f, 2f, 0f, 1f, "", "0=Manual/Auto, 1=Shutter Priority (S), 2=ISO Priority (I)", valueFormatter = { when (it.toInt()) { 1 -> "S-Pri"; 2 -> "ISO-Pri"; else -> "Off" } }),

        // ==================== 2. FOCUS (9) ====================
        AdjustmentDef("foc_distance", "Manual Focus Distance", ControlCategory.FOCUS, ControlScope.HARDWARE, 0f, 10f, 0f, 0.05f, " D", "Diopters (0=infinity, 10=macro)", requiresManualFocus = true),
        AdjustmentDef("foc_mode", "Autofocus Mode", ControlCategory.FOCUS, ControlScope.HARDWARE, 0f, 3f, 0f, 1f, "", "0=CAF Photo, 1=CAF Video, 2=Single, 3=EDOF", valueFormatter = { when (it.toInt()) { 1 -> "CAF-V"; 2 -> "AF-S"; 3 -> "EDOF"; else -> "CAF-P" } }),
        AdjustmentDef("foc_peaking_strength", "Focus Peaking Intensity", ControlCategory.FOCUS, ControlScope.PREVIEW, 0f, 1f, 0f, 0.05f, "", "Sobel high-contrast edge overlay", valueFormatter = ::pct),
        AdjustmentDef("foc_peaking_threshold", "Peaking Threshold", ControlCategory.FOCUS, ControlScope.PREVIEW, 0.05f, 0.8f, 0.25f, 0.02f, "", "Edge gradient sensitivity", valueFormatter = ::pct),
        AdjustmentDef("foc_peaking_color", "Peaking Color", ControlCategory.FOCUS, ControlScope.PREVIEW, 0f, 3f, 0f, 1f, "", "0=Amber, 1=Cyan, 2=Red, 3=Green", valueFormatter = { when (it.toInt()) { 1 -> "Cyan"; 2 -> "Red"; 3 -> "Green"; else -> "Amber" } }),
        AdjustmentDef("foc_assist_zoom", "Focus Magnifier", ControlCategory.FOCUS, ControlScope.PREVIEW, 1f, 4f, 1f, 0.25f, "×", "Center loupe assist zoom factor"),
        AdjustmentDef("foc_macro_bias", "Macro Preference", ControlCategory.FOCUS, ControlScope.HARDWARE, 0f, 1f, 0f, 0.05f, "", "Bias AF search toward close range", requiresManualFocus = true, valueFormatter = ::pct),
        AdjustmentDef("foc_touch_hold", "Touch Focus Hold", ControlCategory.FOCUS, ControlScope.HARDWARE, 1f, 10f, 4f, 1f, "s", "Seconds before returning to CAF"),
        AdjustmentDef("foc_track_sensitivity", "AF Tracking Speed", ControlCategory.FOCUS, ControlScope.HARDWARE, 0f, 1f, 0.6f, 0.05f, "", "Refocus responsiveness for moving subjects", valueFormatter = ::pct),

        // ==================== 3. WHITE BALANCE (8) ====================
        AdjustmentDef("wb_kelvin", "Color Temperature", ControlCategory.WHITE_BALANCE, ControlScope.HARDWARE, 2000f, 10000f, 5600f, 50f, "K", "Correlated color temperature"),
        AdjustmentDef("wb_tint", "Green-Magenta Tint", ControlCategory.WHITE_BALANCE, ControlScope.PREVIEW, -1f, 1f, 0f, 0.01f, "", "Fine chromatic tint shift", valueFormatter = ::signed),
        AdjustmentDef("wb_gain_r", "Red Gain", ControlCategory.WHITE_BALANCE, ControlScope.HARDWARE, 0.5f, 3.0f, 1.55f, 0.02f, "×", "Sensor RGGB red channel multiplier"),
        AdjustmentDef("wb_gain_g", "Green Gain", ControlCategory.WHITE_BALANCE, ControlScope.HARDWARE, 0.5f, 2.0f, 1.0f, 0.02f, "×", "Sensor RGGB green channel multiplier"),
        AdjustmentDef("wb_gain_b", "Blue Gain", ControlCategory.WHITE_BALANCE, ControlScope.HARDWARE, 0.5f, 3.0f, 1.55f, 0.02f, "×", "Sensor RGGB blue channel multiplier"),
        AdjustmentDef("wb_preset", "WB Preset", ControlCategory.WHITE_BALANCE, ControlScope.HARDWARE, 0f, 6f, 0f, 1f, "", "0=Auto, 1=Daylight, 2=Cloudy, 3=Shade, 4=Tungsten, 5=Fluor, 6=Flash", valueFormatter = {
            when (it.toInt()) { 1 -> "Day"; 2 -> "Cloud"; 3 -> "Shade"; 4 -> "Tung"; 5 -> "Fluor"; 6 -> "Flash"; else -> "AWB" }
        }),
        AdjustmentDef("wb_warmth_preview", "Live Warmth Offset", ControlCategory.WHITE_BALANCE, ControlScope.PREVIEW, -1f, 1f, 0f, 0.01f, "", "Shader-level warm/cool grading shift", valueFormatter = ::signed),
        AdjustmentDef("wb_skin_protect", "Skin Tone Protection", ControlCategory.WHITE_BALANCE, ControlScope.PREVIEW, 0f, 1f, 0.25f, 0.01f, "", "Stabilizes orange/peach hue under heavy grades", valueFormatter = ::pct),
        AdjustmentDef("wb_auto_gray_world", "Auto Gray-World", ControlCategory.WHITE_BALANCE, ControlScope.PREVIEW, 0f, 1f, 0f, 1f, "", "Dynamic GPU color constancy stabilization from live frame", valueFormatter = ::toggle),

        // ==================== 4. COLOR GRADING (16) ====================
        AdjustmentDef("col_saturation", "Saturation", ControlCategory.COLOR_GRADING, ControlScope.PREVIEW, 0f, 2f, 1f, 0.01f, "", "Global chroma multiplier", valueFormatter = { "${((it - 1f) * 100f).toInt()}%" }),
        AdjustmentDef("col_vibrance", "Vibrance", ControlCategory.COLOR_GRADING, ControlScope.PREVIEW, -1f, 1f, 0f, 0.01f, "", "Adaptive boost for muted colors", valueFormatter = ::signed),
        AdjustmentDef("col_hue_shift", "Global Hue Shift", ControlCategory.COLOR_GRADING, ControlScope.PREVIEW, -180f, 180f, 0f, 1f, "°", "Full-spectrum hue rotation"),
        AdjustmentDef("col_red_bal", "Red Balance", ControlCategory.COLOR_GRADING, ControlScope.PREVIEW, -1f, 1f, 0f, 0.01f, "", "Post-WB red channel trim", valueFormatter = ::signed),
        AdjustmentDef("col_green_bal", "Green Balance", ControlCategory.COLOR_GRADING, ControlScope.PREVIEW, -1f, 1f, 0f, 0.01f, "", "Post-WB green channel trim", valueFormatter = ::signed),
        AdjustmentDef("col_blue_bal", "Blue Balance", ControlCategory.COLOR_GRADING, ControlScope.PREVIEW, -1f, 1f, 0f, 0.01f, "", "Post-WB blue channel trim", valueFormatter = ::signed),
        AdjustmentDef("col_red_cyan", "R/C Channel Mix", ControlCategory.COLOR_GRADING, ControlScope.PREVIEW, -1f, 1f, 0f, 0.01f, "", "Red-to-Cyan axis balance", valueFormatter = ::signed),
        AdjustmentDef("col_green_magenta", "G/M Channel Mix", ControlCategory.COLOR_GRADING, ControlScope.PREVIEW, -1f, 1f, 0f, 0.01f, "", "Green-to-Magenta axis balance", valueFormatter = ::signed),
        AdjustmentDef("col_blue_yellow", "B/Y Channel Mix", ControlCategory.COLOR_GRADING, ControlScope.PREVIEW, -1f, 1f, 0f, 0.01f, "", "Blue-to-Yellow axis balance", valueFormatter = ::signed),
        AdjustmentDef("col_mix_rg", "Mix R ← Green", ControlCategory.COLOR_GRADING, ControlScope.PREVIEW, -1f, 1f, 0f, 0.01f, "", "3×3 matrix: green contribution into red output", valueFormatter = ::signed),
        AdjustmentDef("col_mix_rb", "Mix R ← Blue", ControlCategory.COLOR_GRADING, ControlScope.PREVIEW, -1f, 1f, 0f, 0.01f, "", "3×3 matrix: blue contribution into red output", valueFormatter = ::signed),
        AdjustmentDef("col_mix_gr", "Mix G ← Red", ControlCategory.COLOR_GRADING, ControlScope.PREVIEW, -1f, 1f, 0f, 0.01f, "", "3×3 matrix: red contribution into green output", valueFormatter = ::signed),
        AdjustmentDef("col_mix_gb", "Mix G ← Blue", ControlCategory.COLOR_GRADING, ControlScope.PREVIEW, -1f, 1f, 0f, 0.01f, "", "3×3 matrix: blue contribution into green output", valueFormatter = ::signed),
        AdjustmentDef("col_mix_br", "Mix B ← Red", ControlCategory.COLOR_GRADING, ControlScope.PREVIEW, -1f, 1f, 0f, 0.01f, "", "3×3 matrix: red contribution into blue output", valueFormatter = ::signed),
        AdjustmentDef("col_mix_bg", "Mix B ← Green", ControlCategory.COLOR_GRADING, ControlScope.PREVIEW, -1f, 1f, 0f, 0.01f, "", "3×3 matrix: green contribution into blue output", valueFormatter = ::signed),
        AdjustmentDef("col_lut_intensity", "3D LUT Intensity", ControlCategory.COLOR_GRADING, ControlScope.PREVIEW, 0f, 1f, 1f, 0.01f, "", "Blend weight for imported .cube LUT", valueFormatter = ::pct),
        AdjustmentDef("col_split_shadow_hue", "Shadow Split Hue", ControlCategory.COLOR_GRADING, ControlScope.PREVIEW, 0f, 360f, 210f, 1f, "°", "Hue tint applied to shadows"),
        AdjustmentDef("col_split_shadow_sat", "Shadow Split Strength", ControlCategory.COLOR_GRADING, ControlScope.PREVIEW, 0f, 1f, 0f, 0.01f, "", "Shadow split-toning intensity", valueFormatter = ::pct),
        AdjustmentDef("col_split_highlight_hue", "Highlight Split Hue", ControlCategory.COLOR_GRADING, ControlScope.PREVIEW, 0f, 360f, 38f, 1f, "°", "Hue tint applied to highlights"),
        AdjustmentDef("col_split_highlight_sat", "Highlight Split Strength", ControlCategory.COLOR_GRADING, ControlScope.PREVIEW, 0f, 1f, 0f, 0.01f, "", "Highlight split-toning intensity", valueFormatter = ::pct),
        AdjustmentDef("col_split_balance", "Split Tone Balance", ControlCategory.COLOR_GRADING, ControlScope.PREVIEW, -1f, 1f, 0f, 0.01f, "", "Shifts shadow vs highlight pivot", valueFormatter = ::signed),
        AdjustmentDef("col_mono_mix", "Monochrome Mix", ControlCategory.COLOR_GRADING, ControlScope.PREVIEW, 0f, 1f, 0f, 0.01f, "", "Blend to luminance-weighted B&W", valueFormatter = ::pct),
        AdjustmentDef("col_bw_filter", "B&W Glass Filter", ControlCategory.COLOR_GRADING, ControlScope.PREVIEW, 0f, 5f, 0f, 1f, "", "0=Neutral, 1=Red, 2=Orange, 3=Yellow, 4=Green, 5=Blue", valueFormatter = {
            when (it.toInt()) { 1 -> "Red"; 2 -> "Orange"; 3 -> "Yellow"; 4 -> "Green"; 5 -> "Blue"; else -> "Std" }
        }),
        AdjustmentDef("col_density", "Color Density", ControlCategory.COLOR_GRADING, ControlScope.PREVIEW, -1f, 1f, 0f, 0.01f, "", "Subtractive film-dye density for rich colors", valueFormatter = ::signed),
        AdjustmentDef("col_sky_boost", "Sky Enhancer", ControlCategory.COLOR_GRADING, ControlScope.PREVIEW, -1f, 1f, 0f, 0.01f, "", "Selective cyan/blue sky depth & clarity", valueFormatter = ::signed),
        AdjustmentDef("col_foliage_boost", "Foliage Enhancer", ControlCategory.COLOR_GRADING, ControlScope.PREVIEW, -1f, 1f, 0f, 0.01f, "", "Selective organic green depth & vibrance", valueFormatter = ::signed),
        AdjustmentDef("col_cct_override", "ISP Color Matrix", ControlCategory.COLOR_GRADING, ControlScope.HARDWARE, 0f, 2f, 0f, 1f, "", "Hardware COLOR_CORRECTION_TRANSFORM: 0=Default, 1=Flat, 2=Log-Soft", valueFormatter = { when (it.toInt()) { 1 -> "Flat"; 2 -> "Log"; else -> "Std" } }),

        // ==================== 5. TONAL (11) ====================
        AdjustmentDef("tone_contrast", "Contrast", ControlCategory.TONAL, ControlScope.PREVIEW, -1f, 1f, 0f, 0.01f, "", "S-curve tonal contrast", valueFormatter = ::signed),
        AdjustmentDef("tone_highlights", "Highlights", ControlCategory.TONAL, ControlScope.PREVIEW, -1f, 1f, 0f, 0.01f, "", "Recover or push bright regions", valueFormatter = ::signed),
        AdjustmentDef("tone_shadows", "Shadows", ControlCategory.TONAL, ControlScope.PREVIEW, -1f, 1f, 0f, 0.01f, "", "Open or deepen dark regions", valueFormatter = ::signed),
        AdjustmentDef("tone_whites", "Whites Point", ControlCategory.TONAL, ControlScope.PREVIEW, -1f, 1f, 0f, 0.01f, "", "Upper luminance endpoint", valueFormatter = ::signed),
        AdjustmentDef("tone_blacks", "Blacks Point", ControlCategory.TONAL, ControlScope.PREVIEW, -1f, 1f, 0f, 0.01f, "", "Lower luminance endpoint", valueFormatter = ::signed),
        AdjustmentDef("tone_gamma", "Gamma", ControlCategory.TONAL, ControlScope.PREVIEW, 0.5f, 2.0f, 1f, 0.01f, "", "Non-linear midtone power curve"),
        AdjustmentDef("tone_midtones", "Midtones", ControlCategory.TONAL, ControlScope.PREVIEW, -1f, 1f, 0f, 0.01f, "", "Center tonal lift", valueFormatter = ::signed),
        AdjustmentDef("tone_fade", "Matte Fade", ControlCategory.TONAL, ControlScope.PREVIEW, 0f, 0.5f, 0f, 0.01f, "", "Film-style lifted black floor", valueFormatter = ::pct),
        AdjustmentDef("tone_rolloff", "Highlight Rolloff", ControlCategory.TONAL, ControlScope.PREVIEW, 0f, 1f, 0.2f, 0.01f, "", "Soft-shoulder filmic compression", valueFormatter = ::pct),
        AdjustmentDef("tone_curve_strength", "Tone Curve Mix", ControlCategory.TONAL, ControlScope.PREVIEW, 0f, 1f, 1f, 0.01f, "", "Blend strength of custom RGB curves", valueFormatter = ::pct),
        AdjustmentDef("tone_log_profile", "Log-Style Flatness", ControlCategory.TONAL, ControlScope.PREVIEW, 0f, 1f, 0f, 0.01f, "", "Compresses dynamic range for grading", valueFormatter = ::pct),

        // ==================== 6. DETAIL (9) ====================
        AdjustmentDef("det_sharpen", "Sharpening", ControlCategory.DETAIL, ControlScope.PREVIEW, 0f, 1f, 0.15f, 0.01f, "", "Adaptive unsharp mask intensity", valueFormatter = ::pct),
        AdjustmentDef("det_sharpen_radius", "Sharpen Radius", ControlCategory.DETAIL, ControlScope.POST, 0.5f, 3.0f, 1.1f, 0.1f, "px", "Unsharp mask Gaussian radius"),
        AdjustmentDef("det_clarity", "Clarity", ControlCategory.DETAIL, ControlScope.PREVIEW, -1f, 1f, 0f, 0.01f, "", "Midtone local contrast punch", valueFormatter = ::signed),
        AdjustmentDef("det_texture", "Texture", ControlCategory.DETAIL, ControlScope.PREVIEW, -1f, 1f, 0f, 0.01f, "", "Fine-frequency micro-detail boost", valueFormatter = ::signed),
        AdjustmentDef("det_local_contrast", "Local Contrast", ControlCategory.DETAIL, ControlScope.POST, 0f, 1f, 0.15f, 0.01f, "", "Tile-aware contrast equalization", valueFormatter = ::pct),
        AdjustmentDef("det_dehaze", "Dehaze", ControlCategory.DETAIL, ControlScope.PREVIEW, -1f, 1f, 0f, 0.01f, "", "Atmospheric contrast restoration", valueFormatter = ::signed),
        AdjustmentDef("det_micro_contrast", "Micro-Contrast", ControlCategory.DETAIL, ControlScope.POST, 0f, 1f, 0.1f, 0.01f, "", "Acuity boost without edge halos", valueFormatter = ::pct),
        AdjustmentDef("det_edge_mode", "HAL Edge Mode", ControlCategory.DETAIL, ControlScope.HARDWARE, 0f, 2f, 2f, 1f, "", "0=Off, 1=Fast, 2=High Quality", valueFormatter = { when (it.toInt()) { 0 -> "Off"; 2 -> "HQ"; else -> "Fast" } }),
        AdjustmentDef("det_shading_mode", "Lens Shading Fix", ControlCategory.DETAIL, ControlScope.HARDWARE, 0f, 2f, 2f, 1f, "", "ISP lens vignette correction (0=Off, 1=Fast, 2=HQ)", valueFormatter = { when (it.toInt()) { 0 -> "Off"; 2 -> "HQ"; else -> "Fast" } }),
        AdjustmentDef("det_halo_clamp", "Halo Suppression", ControlCategory.DETAIL, ControlScope.POST, 0f, 1f, 0.65f, 0.01f, "", "Clamps overshoot ringing on edges", valueFormatter = ::pct),

        // ==================== 7. NOISE (8) ====================
        AdjustmentDef("noi_luma_nr", "Luminance NR", ControlCategory.NOISE, ControlScope.POST, 0f, 1f, 0.10f, 0.01f, "", "Edge-preserving brightness denoising", valueFormatter = ::pct),
        AdjustmentDef("noi_chroma_nr", "Chroma NR", ControlCategory.NOISE, ControlScope.POST, 0f, 1f, 0.20f, 0.01f, "", "Removes color blotching in shadows", valueFormatter = ::pct),
        AdjustmentDef("noi_temporal_nr", "Temporal NR", ControlCategory.NOISE, ControlScope.POST, 0f, 1f, 0.4f, 0.01f, "", "Multi-frame noise averaging strength", valueFormatter = ::pct),
        AdjustmentDef("noi_hal_nr_mode", "HAL Noise Mode", ControlCategory.NOISE, ControlScope.HARDWARE, 0f, 2f, 2f, 1f, "", "0=Minimal, 1=Fast, 2=High Quality", valueFormatter = { when (it.toInt()) { 0 -> "Min"; 2 -> "HQ"; else -> "Fast" } }),
        AdjustmentDef("noi_detail_recover", "Detail Recovery", ControlCategory.NOISE, ControlScope.POST, 0f, 1f, 0.4f, 0.01f, "", "Re-injects fine texture after NR", valueFormatter = ::pct),
        AdjustmentDef("noi_grain_preserve", "Preserve Natural Grain", ControlCategory.NOISE, ControlScope.POST, 0f, 1f, 0.2f, 0.01f, "", "Prevents waxy/plastic skin smoothing", valueFormatter = ::pct),
        AdjustmentDef("noi_shadow_denoise", "Deep Shadow NR", ControlCategory.NOISE, ControlScope.POST, 0f, 1f, 0.15f, 0.01f, "", "Extra denoising below 20% luma", valueFormatter = ::pct),
        AdjustmentDef("noi_hot_pixel", "Hot Pixel Suppress", ControlCategory.NOISE, ControlScope.POST, 0f, 1f, 0.5f, 0.01f, "", "Median filter for long-exposure specks", valueFormatter = ::pct),

        // ==================== 8. EFFECTS (10) ====================
        AdjustmentDef("fx_vignette", "Vignette Amount", ControlCategory.EFFECTS, ControlScope.PREVIEW, -1f, 1f, 0f, 0.01f, "", "Negative darkens, positive brightens corners", valueFormatter = ::signed),
        AdjustmentDef("fx_vignette_feather", "Vignette Feather", ControlCategory.EFFECTS, ControlScope.PREVIEW, 0.1f, 1f, 0.55f, 0.01f, "", "Softness of vignette falloff", valueFormatter = ::pct),
        AdjustmentDef("fx_grain_amount", "Film Grain", ControlCategory.EFFECTS, ControlScope.PREVIEW, 0f, 1f, 0f, 0.01f, "", "Organic silver-halide grain overlay", valueFormatter = ::pct),
        AdjustmentDef("fx_grain_size", "Grain Size", ControlCategory.EFFECTS, ControlScope.PREVIEW, 0.5f, 3.0f, 1.2f, 0.05f, "px", "Coarseness of simulated grain"),
        AdjustmentDef("fx_bloom", "Pro-Mist Bloom", ControlCategory.EFFECTS, ControlScope.PREVIEW, 0f, 1f, 0f, 0.01f, "", "Soft highlight diffusion glow", valueFormatter = ::pct),
        AdjustmentDef("fx_halation", "Film Halation", ControlCategory.EFFECTS, ControlScope.PREVIEW, 0f, 1f, 0f, 0.01f, "", "Warm red-orange glow on specular edges", valueFormatter = ::pct),
        AdjustmentDef("fx_glow", "Orton Dream Glow", ControlCategory.EFFECTS, ControlScope.PREVIEW, 0f, 1f, 0f, 0.01f, "", "Soft luminous mid-high haze", valueFormatter = ::pct),
        AdjustmentDef("fx_chromatic_ab", "Chromatic Fringe", ControlCategory.EFFECTS, ControlScope.PREVIEW, 0f, 1f, 0f, 0.01f, "", "Subtle vintage lens RGB edge shift", valueFormatter = ::pct),
        AdjustmentDef("fx_anamorphic_flare", "Streak Hint", ControlCategory.EFFECTS, ControlScope.PREVIEW, 0f, 1f, 0f, 0.01f, "", "Horizontal specular highlight accent", valueFormatter = ::pct),
        AdjustmentDef("fx_film_stock", "Film Stock Response", ControlCategory.EFFECTS, ControlScope.PREVIEW, 0f, 4f, 0f, 1f, "", "0=None, 1=Portra, 2=Cinestill, 3=Tri-X, 4=Fuji Velvia", valueFormatter = {
            when (it.toInt()) { 1 -> "Portra"; 2 -> "Cine800"; 3 -> "Tri-X"; 4 -> "Velvia"; else -> "None" }
        }),
        AdjustmentDef("fx_starburst", "Starburst 4-Pt", ControlCategory.EFFECTS, ControlScope.PREVIEW, 0f, 1f, 0f, 0.02f, "", "4-point diffraction star streaks on highlights", valueFormatter = ::pct),
        AdjustmentDef("fx_tilt_shift", "Tilt-Shift Band", ControlCategory.EFFECTS, ControlScope.PREVIEW, 0f, 1f, 0f, 0.02f, "", "Miniature horizontal focus band blur", valueFormatter = ::pct),
        AdjustmentDef("fx_radial_blur", "Radial Zoom Blur", ControlCategory.EFFECTS, ControlScope.PREVIEW, 0f, 1f, 0f, 0.02f, "", "Action motion zoom blur from center", valueFormatter = ::pct),
        AdjustmentDef("fx_kaleidoscope", "Kaleidoscope", ControlCategory.EFFECTS, ControlScope.PREVIEW, 0f, 3f, 0f, 1f, "", "0=Off, 1=4-way, 2=6-way, 3=8-way fold", valueFormatter = { when (it.toInt()) { 1 -> "4-Way"; 2 -> "6-Way"; 3 -> "8-Way"; else -> "Off" } }),
        AdjustmentDef("fx_mirror_mode", "Mirror Split", ControlCategory.EFFECTS, ControlScope.PREVIEW, 0f, 2f, 0f, 1f, "", "0=Off, 1=Horizontal, 2=Vertical", valueFormatter = { when (it.toInt()) { 1 -> "Horiz"; 2 -> "Vert"; else -> "Off" } }),
        AdjustmentDef("fx_light_leak", "Light Leak Burn", ControlCategory.EFFECTS, ControlScope.PREVIEW, 0f, 1f, 0f, 0.02f, "", "Warm analog film edge leak", valueFormatter = ::pct),
        AdjustmentDef("fx_crt_scanlines", "CRT Scanlines", ControlCategory.EFFECTS, ControlScope.PREVIEW, 0f, 1f, 0f, 0.02f, "", "Retro CRT row mask & phosphor tint", valueFormatter = ::pct),
        AdjustmentDef("fx_pixelate", "Pixelate Mosaic", ControlCategory.EFFECTS, ControlScope.PREVIEW, 0f, 1f, 0f, 0.02f, "", "Quantized mosaic block sampling", valueFormatter = ::pct),
        AdjustmentDef("fx_neon_edge", "Neon Edge Outline", ControlCategory.EFFECTS, ControlScope.PREVIEW, 0f, 1f, 0f, 0.02f, "", "Sobel gradient edge neon glow", valueFormatter = ::pct),
        AdjustmentDef("fx_thermal", "Thermal Vision", ControlCategory.EFFECTS, ControlScope.PREVIEW, 0f, 1f, 0f, 0.02f, "", "Ironbow false infrared luma map", valueFormatter = ::pct),
        AdjustmentDef("fx_night_vision", "Night Vision", ControlCategory.EFFECTS, ControlScope.PREVIEW, 0f, 1f, 0f, 0.02f, "", "Phosphor green boost + scan vignette", valueFormatter = ::pct),
        AdjustmentDef("fx_distortion", "Fisheye / Defish", ControlCategory.EFFECTS, ControlScope.PREVIEW, -1f, 1f, 0f, 0.02f, "", "Negative=defish pincushion, Positive=fisheye barrel", valueFormatter = ::signed),
        AdjustmentDef("fx_glitch", "RGB Glitch Split", ControlCategory.EFFECTS, ControlScope.PREVIEW, 0f, 1f, 0f, 0.02f, "", "Chromatic block shift glitch", valueFormatter = ::pct),
        AdjustmentDef("fx_duotone", "Duotone Map", ControlCategory.EFFECTS, ControlScope.PREVIEW, 0f, 1f, 0f, 0.02f, "", "Shadow-to-highlight split-tone duo map", valueFormatter = ::pct),
        AdjustmentDef("fx_posterize", "Posterize Levels", ControlCategory.EFFECTS, ControlScope.PREVIEW, 0f, 1f, 0f, 0.02f, "", "Stepped color quantization", valueFormatter = ::pct),
        AdjustmentDef("fx_solarize", "Solarize", ControlCategory.EFFECTS, ControlScope.PREVIEW, 0f, 1f, 0f, 0.02f, "", "Sabattier highlight inversion", valueFormatter = ::pct),
        AdjustmentDef("fx_vhs_bleed", "VHS Chroma Bleed", ControlCategory.EFFECTS, ControlScope.PREVIEW, 0f, 1f, 0f, 0.02f, "", "Horizontal analog chroma smear & wobble", valueFormatter = ::pct),
        AdjustmentDef("fx_halftone", "Halftone Dots", ControlCategory.EFFECTS, ControlScope.PREVIEW, 0f, 1f, 0f, 0.02f, "", "Print screen dot raster pattern", valueFormatter = ::pct),
        AdjustmentDef("fx_crosshatch", "Ink Crosshatch", ControlCategory.EFFECTS, ControlScope.PREVIEW, 0f, 1f, 0f, 0.02f, "", "Luminance-banded sketch crosshatching", valueFormatter = ::pct),
        AdjustmentDef("fx_prism_split", "Prism Refraction", ControlCategory.EFFECTS, ControlScope.PREVIEW, 0f, 1f, 0f, 0.02f, "", "Angled crystal rainbow offset split", valueFormatter = ::pct),
        AdjustmentDef("fx_oil_paint", "Oil Paint", ControlCategory.EFFECTS, ControlScope.PREVIEW, 0f, 1f, 0f, 0.02f, "", "Painterly quadrant smoothing filter", valueFormatter = ::pct),
        AdjustmentDef("fx_emboss", "Relief Emboss", ControlCategory.EFFECTS, ControlScope.PREVIEW, 0f, 1f, 0f, 0.02f, "", "Directional 3x3 sculptural relief", valueFormatter = ::pct),
        AdjustmentDef("fx_tritone", "Tritone Map", ControlCategory.EFFECTS, ControlScope.PREVIEW, 0f, 1f, 0f, 0.02f, "", "3-stop indigo, amber & cream tone map", valueFormatter = ::pct),
        AdjustmentDef("fx_raindrop", "Raindrop Glass", ControlCategory.EFFECTS, ControlScope.PREVIEW, 0f, 1f, 0f, 0.02f, "", "Subtle refractive droplets on lens surface", valueFormatter = ::pct),
        AdjustmentDef("fx_swirly_bokeh", "Swirly Bokeh", ControlCategory.EFFECTS, ControlScope.PREVIEW, 0f, 1f, 0f, 0.02f, "", "Vintage Helios-style tangential corner swirl blur", valueFormatter = ::pct),
        AdjustmentDef("fx_vignette_round", "Vignette Shape", ControlCategory.EFFECTS, ControlScope.PREVIEW, 0f, 1f, 0f, 0.02f, "", "0=Circular oval, 1=Rounded cinema rectangle", valueFormatter = ::pct),
        AdjustmentDef("fx_echo_trail", "Motion Echo Trail", ControlCategory.EFFECTS, ControlScope.PREVIEW, 0f, 1f, 0f, 0.02f, "", "Ping-pong FBO dreamy temporal decay trail", valueFormatter = ::pct),
        AdjustmentDef("fx_live_bulb", "Live Bulb Trails", ControlCategory.EFFECTS, ControlScope.PREVIEW, 0f, 1f, 0f, 0.02f, "", "Ping-pong FBO light-painting peak accumulation", valueFormatter = ::pct),

        // ==================== 9. COMPUTATIONAL (10) ====================
        AdjustmentDef("cmp_stack_frames", "Stack Frame Count", ControlCategory.COMPUTATIONAL, ControlScope.POST, 1f, 12f, 1f, 1f, " fr", "Frames merged per shot (1=HAL ZSL, up to 12 for burst/night)"),
        AdjustmentDef("cmp_stack_strength", "Stacking Blend", ControlCategory.COMPUTATIONAL, ControlScope.POST, 0f, 1f, 0.7f, 0.05f, "", "Weight of secondary burst frames", valueFormatter = ::pct),
        AdjustmentDef("cmp_align_radius", "Alignment Search", ControlCategory.COMPUTATIONAL, ControlScope.POST, 2f, 12f, 6f, 1f, "px", "Block-match motion alignment radius"),
        AdjustmentDef("cmp_ghost_reject", "Ghost Removal", ControlCategory.COMPUTATIONAL, ControlScope.POST, 0f, 1f, 0.65f, 0.05f, "", "Rejects moving-subject frame mismatches", valueFormatter = ::pct),
        AdjustmentDef("cmp_hdr_fusion", "HDR Exposure Fusion", ControlCategory.COMPUTATIONAL, ControlScope.POST, 0f, 1f, 0.5f, 0.05f, "", "Multi-scale Laplacian Mertens HDR fusion", valueFormatter = ::pct),
        AdjustmentDef("cmp_bracket_ev_span", "Manual Bracket Span", ControlCategory.COMPUTATIONAL, ControlScope.HARDWARE, 0.5f, 2.5f, 1.5f, 0.25f, " EV", "Verified ISO/shutter spread around base"),
        AdjustmentDef("cmp_super_res", "Detail Super-Res", ControlCategory.COMPUTATIONAL, ControlScope.POST, 0f, 1f, 0f, 0.05f, "", "Sub-pixel multi-frame detail recovery", valueFormatter = ::pct),
        AdjustmentDef("cmp_tone_map", "Adaptive Tone Map", ControlCategory.COMPUTATIONAL, ControlScope.POST, 0f, 1f, 0.18f, 0.05f, "", "Balances bright sky & dark foreground", valueFormatter = ::pct),
        AdjustmentDef("cmp_subject_pop", "Subject Separation", ControlCategory.COMPUTATIONAL, ControlScope.POST, 0f, 1f, 0.15f, 0.05f, "", "Center-weighted micro-contrast lift", valueFormatter = ::pct),
        AdjustmentDef("cmp_jpeg_quality", "JPEG Output Quality", ControlCategory.COMPUTATIONAL, ControlScope.POST, 75f, 100f, 96f, 1f, "%", "Saved file compression quality"),
        AdjustmentDef("cmp_lucky_shot", "Lucky Shot Select", ControlCategory.COMPUTATIONAL, ControlScope.POST, 0f, 1f, 1f, 1f, "", "Auto-picks sharpest burst frame via Laplacian variance", valueFormatter = ::toggle),
        AdjustmentDef("cmp_max_quality_override", "Max Quality Override", ControlCategory.COMPUTATIONAL, ControlScope.POST, 0f, 1f, 0f, 1f, "", "Ignores thermal/RAM caps for full 12-fr HDR+ & bilateral NR", valueFormatter = ::toggle),

        // ==================== 10. VIDEO (10) ====================
        AdjustmentDef("vid_fps", "Target Frame Rate", ControlCategory.VIDEO, ControlScope.VIDEO, 24f, 30f, 30f, 6f, " fps", "24 or 30 fps capture target"),
        AdjustmentDef("vid_bitrate_mbps", "Video Bitrate", ControlCategory.VIDEO, ControlScope.VIDEO, 8f, 32f, 18f, 2f, " Mbps", "H.264/HEVC encoding bitrate"),
        AdjustmentDef("vid_codec", "Video Codec", ControlCategory.VIDEO, ControlScope.VIDEO, 0f, 1f, 0f, 1f, "", "0=H.264 AVC, 1=H.265 HEVC", valueFormatter = { if (it >= 0.5f) "HEVC" else "H.264" }),
        AdjustmentDef("vid_resolution", "Video Resolution", ControlCategory.VIDEO, ControlScope.VIDEO, 0f, 2f, 1f, 1f, "", "0=720p, 1=1080p (Verified), 2=4K (Unverified Exp.)", valueFormatter = { when (it.toInt()) { 0 -> "720p"; 2 -> "4K*"; else -> "1080p" } }),
        AdjustmentDef("vid_eis", "EIS Stabilization", ControlCategory.VIDEO, ControlScope.VIDEO, 0f, 1f, 1f, 1f, "", "Electronic stabilization where exposed", valueFormatter = ::toggle),
        AdjustmentDef("vid_shutter_angle", "180° Shutter Rule", ControlCategory.VIDEO, ControlScope.VIDEO, 0f, 1f, 1f, 1f, "", "Auto-locks 1/(2×FPS) for motion blur", valueFormatter = ::toggle),
        AdjustmentDef("vid_audio_gain", "Mic Gain Trim", ControlCategory.VIDEO, ControlScope.VIDEO, 0f, 2f, 1f, 0.05f, "×", "Audio meter sensitivity scaling"),
        AdjustmentDef("vid_bake_grade", "Bake Live Grade", ControlCategory.VIDEO, ControlScope.VIDEO, 0f, 1f, 1f, 1f, "", "Apply color grading look to recordings", valueFormatter = ::toggle),
        AdjustmentDef("vid_dynamic_fps", "Low-Light FPS Drop", ControlCategory.VIDEO, ControlScope.VIDEO, 0f, 1f, 0f, 1f, "", "Allow HAL to lower fps in dark scenes", valueFormatter = ::toggle),
        AdjustmentDef("vid_audio_mute", "Mute Recording Audio", ControlCategory.VIDEO, ControlScope.VIDEO, 0f, 1f, 0f, 1f, "", "Silent video capture toggle", valueFormatter = ::toggle),

        // ==================== 11. MONITORING (9) ====================
        AdjustmentDef("mon_histogram", "RGB Histogram", ControlCategory.MONITORING, ControlScope.PREVIEW, 0f, 1f, 1f, 1f, "", "Show live RGB/luma histogram HUD", valueFormatter = ::toggle),
        AdjustmentDef("mon_waveform", "Luma Waveform", ControlCategory.MONITORING, ControlScope.PREVIEW, 0f, 1f, 0f, 1f, "", "Show compact luminance waveform", valueFormatter = ::toggle),
        AdjustmentDef("mon_vectorscope", "Vectorscope", ControlCategory.MONITORING, ControlScope.PREVIEW, 0f, 1f, 0f, 1f, "", "Live UV chrominance scope with skin I-line", valueFormatter = ::toggle),
        AdjustmentDef("mon_zebra_enable", "Zebra Stripes", ControlCategory.MONITORING, ControlScope.PREVIEW, 0f, 1f, 0f, 1f, "", "Diagonal stripes on overexposed pixels", valueFormatter = ::toggle),
        AdjustmentDef("mon_zebra_threshold", "Zebra Threshold", ControlCategory.MONITORING, ControlScope.PREVIEW, 0.70f, 1.0f, 0.92f, 0.01f, "", "Luminance trigger level for zebras", valueFormatter = ::pct),
        AdjustmentDef("mon_zebra_skin", "Skin-Tone Zebra", ControlCategory.MONITORING, ControlScope.PREVIEW, 0f, 1f, 0f, 1f, "", "Highlights 65–75% IRE skin band in cyan", valueFormatter = ::toggle),
        AdjustmentDef("mon_false_color", "False Color Map", ControlCategory.MONITORING, ControlScope.PREVIEW, 0f, 1f, 0f, 1f, "", "IRE-style exposure heatmap overlay", valueFormatter = ::toggle),
        AdjustmentDef("mon_clipping", "Clipping Indicators", ControlCategory.MONITORING, ControlScope.PREVIEW, 0f, 1f, 0f, 1f, "", "Highlights pure white (red) & crushed black (blue)", valueFormatter = ::toggle),
        AdjustmentDef("mon_doc_edge", "Document Edges", ControlCategory.MONITORING, ControlScope.PREVIEW, 0f, 1f, 0f, 1f, "", "Highlights strong page/card edges in cyan (preview only)", valueFormatter = ::toggle),
        AdjustmentDef("mon_flicker_warn", "Flicker Warning", ControlCategory.MONITORING, ControlScope.PREVIEW, 0f, 1f, 1f, 1f, "", "Detects 50/60 Hz LED banding ripples in live preview", valueFormatter = ::toggle),
        AdjustmentDef("mon_level_gauge", "Horizon Spirit Level", ControlCategory.MONITORING, ControlScope.PREVIEW, 0f, 1f, 1f, 1f, "", "Accelerometer-driven roll angle gauge", valueFormatter = ::toggle),
        AdjustmentDef("mon_grid_color", "Grid Color", ControlCategory.MONITORING, ControlScope.PREVIEW, 0f, 4f, 0f, 1f, "", "0=White, 1=Amber, 2=Cyan, 3=Green, 4=Red", valueFormatter = {
            when (it.toInt()) { 1 -> "Amber"; 2 -> "Cyan"; 3 -> "Green"; 4 -> "Red"; else -> "White" }
        }),
        AdjustmentDef("mon_grid_opacity", "Grid Opacity", ControlCategory.MONITORING, ControlScope.PREVIEW, 0.1f, 1.0f, 0.3f, 0.05f, "", "Composition guide line visibility", valueFormatter = ::pct),
        AdjustmentDef("mon_audio_meter", "Stereo Audio Meters", ControlCategory.MONITORING, ControlScope.VIDEO, 0f, 1f, 1f, 1f, "", "Live mic dB level bars in video mode", valueFormatter = ::toggle),
        AdjustmentDef("mon_hud_opacity", "HUD Opacity", ControlCategory.MONITORING, ControlScope.PREVIEW, 0.35f, 1.0f, 0.9f, 0.05f, "", "Overlay glass readability opacity", valueFormatter = ::pct),
        AdjustmentDef("mon_aeb_preview", "Live AEB Split", ControlCategory.MONITORING, ControlScope.PREVIEW, 0f, 1f, 0f, 1f, "", "Splits preview into -1.5 EV | 0 EV | +1.5 EV bands", valueFormatter = ::toggle),
        AdjustmentDef("mon_glare_warn", "Glare Warning", ControlCategory.MONITORING, ControlScope.PREVIEW, 0f, 1f, 0f, 1f, "", "Flags specular white reflections in pulsing magenta", valueFormatter = ::toggle),
        AdjustmentDef("mon_panorama_guide", "Panorama Guide", ControlCategory.MONITORING, ControlScope.PREVIEW, 0f, 1f, 0f, 1f, "", "Gyroscope-assisted horizontal sweep alignment reticle", valueFormatter = ::toggle),
        AdjustmentDef("mon_spiral_orient", "Spiral Corner", ControlCategory.MONITORING, ControlScope.PREVIEW, 0f, 3f, 0f, 1f, "", "Golden spiral orientation (0=BR, 1=BL, 2=TR, 3=TL)", valueFormatter = { when (it.toInt()) { 1 -> "BL"; 2 -> "TR"; 3 -> "TL"; else -> "BR" } }),
        AdjustmentDef("mon_pitch_level", "Dual-Axis Pitch", ControlCategory.MONITORING, ControlScope.PREVIEW, 0f, 1f, 1f, 1f, "", "Shows vertical horizon pitch bar alongside roll level", valueFormatter = ::toggle)
    )

    val count: Int get() = all.size

    private val map: Map<String, AdjustmentDef> = all.associateBy { it.key }

    fun byKey(key: String): AdjustmentDef? = map[key]

    fun defaultFor(key: String): Float = map[key]?.default ?: 0f

    fun defaultValues(): Map<String, Float> = all.associate { it.key to it.default }

    fun byCategory(category: ControlCategory): List<AdjustmentDef> =
        all.filter { it.category == category }
}
