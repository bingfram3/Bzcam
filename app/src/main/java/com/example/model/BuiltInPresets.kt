package com.example.model

/**
 * 19 complete built-in presets combining camera hardware bias, live GPU color grading,
 * tone curves, 3-way color wheels, HSL tuning, effects, and computational pipeline parameters.
 */
object BuiltInPresets {
    private val base = AdjustmentRegistry.defaultValues()

    private fun preset(
        id: String,
        name: String,
        category: String,
        description: String,
        accent: Long,
        favorite: Boolean = false,
        params: Map<String, Float> = emptyMap(),
        shadow: ColorWheelState = ColorWheelState(),
        midtone: ColorWheelState = ColorWheelState(),
        highlight: ColorWheelState = ColorWheelState(),
        curves: CurveControlPoints = CurveControlPoints(),
        hsl: List<HslChannel> = List(8) { HslChannel() },
        autoExposure: Boolean = true,
        autoWb: Boolean = true
    ): PresetItem = PresetItem(
        id = id,
        name = name,
        category = category,
        description = description,
        isBuiltIn = true,
        isFavorite = favorite,
        accentHex = accent,
        settings = CameraSettings(
            params = base + params,
            shadowWheel = shadow,
            midtoneWheel = midtone,
            highlightWheel = highlight,
            curves = curves,
            hslChannels = hsl,
            autoExposure = autoExposure,
            autoWhiteBalance = autoWb,
            activePresetId = id
        )
    )

    val all: List<PresetItem> = listOf(
        preset(
            id = "natural",
            name = "Natural",
            category = "Core",
            description = "Balanced reference profile with gentle shadow recovery and truthful colors.",
            accent = 0xFF10B981,
            favorite = true,
            params = mapOf(
                "det_sharpen" to 0.15f,
                "noi_luma_nr" to 0.25f,
                "cmp_hdr_fusion" to 0.45f,
                "tone_rolloff" to 0.25f
            )
        ),
        preset(
            id = "professional",
            name = "Professional",
            category = "Core",
            description = "DSLR-inspired micro-contrast, crisp highlight guard, and clean neutral color.",
            accent = 0xFFF59E0B,
            favorite = true,
            params = mapOf(
                "exp_ev" to -0.3f,
                "exp_highlight_protect" to 0.65f,
                "tone_contrast" to 0.18f,
                "tone_highlights" to -0.25f,
                "tone_shadows" to 0.22f,
                "det_clarity" to 0.20f,
                "det_texture" to 0.18f,
                "det_sharpen" to 0.28f,
                "col_vibrance" to 0.12f,
                "cmp_stack_frames" to 5f,
                "cmp_hdr_fusion" to 0.7f
            ),
            curves = CurveControlPoints(master = listOf(0f, 0.22f, 0.51f, 0.79f, 0.98f))
        ),
        preset(
            id = "cinematic",
            name = "Cinematic",
            category = "Cinema",
            description = "Teal-amber separation, rolled highlights, matte black lift, subtle film grain.",
            accent = 0xFF22D3EE,
            favorite = true,
            params = mapOf(
                "exp_ev" to -0.4f,
                "wb_kelvin" to 5200f,
                "tone_contrast" to 0.22f,
                "tone_highlights" to -0.38f,
                "tone_shadows" to -0.08f,
                "tone_fade" to 0.06f,
                "tone_rolloff" to 0.6f,
                "col_saturation" to 0.90f,
                "col_split_shadow_hue" to 198f,
                "col_split_shadow_sat" to 0.28f,
                "col_split_highlight_hue" to 36f,
                "col_split_highlight_sat" to 0.24f,
                "fx_grain_amount" to 0.18f,
                "fx_vignette" to -0.28f,
                "fx_bloom" to 0.14f,
                "fx_halation" to 0.12f
            ),
            shadow = ColorWheelState(-0.14f, 0.08f, -0.04f),
            highlight = ColorWheelState(0.16f, -0.02f, 0.02f),
            curves = CurveControlPoints(master = listOf(0.05f, 0.24f, 0.50f, 0.76f, 0.94f))
        ),
        preset(
            id = "warm_film",
            name = "Warm Film",
            category = "Film",
            description = "Portra-inspired warm highlights, forgiving skin tones, soft creamy contrast.",
            accent = 0xFFFB923C,
            favorite = true,
            params = mapOf(
                "wb_warmth_preview" to 0.22f,
                "wb_skin_protect" to 0.75f,
                "tone_contrast" to -0.06f,
                "tone_highlights" to -0.22f,
                "tone_shadows" to 0.26f,
                "tone_fade" to 0.08f,
                "col_vibrance" to 0.18f,
                "col_saturation" to 0.94f,
                "fx_grain_amount" to 0.24f,
                "fx_grain_size" to 1.3f,
                "fx_film_stock" to 1f,
                "fx_bloom" to 0.12f
            ),
            highlight = ColorWheelState(0.15f, 0.04f, 0.03f),
            shadow = ColorWheelState(0.04f, 0.04f, 0.04f)
        ),
        preset(
            id = "vintage_film",
            name = "Vintage Film",
            category = "Film",
            description = "Faded blacks, nostalgic olive-gold cast, optical vignette, tactile grain.",
            accent = 0xFFD97706,
            params = mapOf(
                "wb_warmth_preview" to 0.18f,
                "wb_tint" to 0.08f,
                "tone_fade" to 0.14f,
                "tone_contrast" to -0.10f,
                "col_saturation" to 0.76f,
                "col_split_shadow_hue" to 120f,
                "col_split_shadow_sat" to 0.16f,
                "col_split_highlight_hue" to 48f,
                "col_split_highlight_sat" to 0.22f,
                "fx_grain_amount" to 0.36f,
                "fx_grain_size" to 1.7f,
                "fx_vignette" to -0.42f,
                "fx_chromatic_ab" to 0.16f
            ),
            curves = CurveControlPoints(master = listOf(0.09f, 0.27f, 0.50f, 0.72f, 0.90f))
        ),
        preset(
            id = "tokyo_night",
            name = "Tokyo Night",
            category = "Night",
            description = "Cool cyan-indigo shadows with glowing magenta/red neon halation and crisp rain reflections.",
            accent = 0xFF38BDF8,
            favorite = true,
            params = mapOf(
                "exp_ev" to -0.6f,
                "wb_kelvin" to 3800f,
                "wb_tint" to 0.16f,
                "tone_contrast" to 0.30f,
                "tone_highlights" to -0.30f,
                "tone_shadows" to 0.15f,
                "tone_blacks" to -0.15f,
                "col_vibrance" to 0.28f,
                "col_split_shadow_hue" to 205f,
                "col_split_shadow_sat" to 0.40f,
                "col_split_highlight_hue" to 330f,
                "col_split_highlight_sat" to 0.22f,
                "fx_halation" to 0.48f,
                "fx_bloom" to 0.30f,
                "fx_grain_amount" to 0.22f,
                "fx_film_stock" to 2f,
                "cmp_stack_frames" to 6f,
                "noi_temporal_nr" to 0.65f,
                "noi_chroma_nr" to 0.65f
            ),
            shadow = ColorWheelState(-0.22f, 0.12f, -0.05f),
            highlight = ColorWheelState(0.18f, -0.14f, 0.04f)
        ),
        preset(
            id = "neon_night",
            name = "Neon Night",
            category = "Night",
            description = "Electric magenta/cyan punch, deep ink blacks, aggressive glow for signage.",
            accent = 0xFFE879F9,
            params = mapOf(
                "exp_ev" to -0.5f,
                "wb_tint" to 0.24f,
                "tone_contrast" to 0.38f,
                "tone_blacks" to -0.22f,
                "col_saturation" to 1.24f,
                "col_vibrance" to 0.35f,
                "fx_halation" to 0.55f,
                "fx_bloom" to 0.42f,
                "fx_anamorphic_flare" to 0.35f,
                "cmp_stack_frames" to 6f,
                "noi_chroma_nr" to 0.70f
            ),
            shadow = ColorWheelState(-0.20f, 0.22f, -0.06f),
            highlight = ColorWheelState(0.24f, -0.18f, 0.05f)
        ),
        preset(
            id = "moody",
            name = "Moody",
            category = "Cinema",
            description = "Deep shadows, desaturated greens, brooding atmospheric contrast.",
            accent = 0xFF64748B,
            params = mapOf(
                "exp_ev" to -0.7f,
                "tone_contrast" to 0.28f,
                "tone_highlights" to -0.45f,
                "tone_shadows" to -0.28f,
                "tone_fade" to 0.05f,
                "col_saturation" to 0.72f,
                "det_dehaze" to 0.25f,
                "det_clarity" to 0.26f,
                "fx_vignette" to -0.45f
            ),
            hsl = listOf(
                HslChannel(), HslChannel(), HslChannel(-12f, -0.45f, -0.2f), HslChannel(10f, -0.55f, -0.2f),
                HslChannel(), HslChannel(), HslChannel(), HslChannel()
            )
        ),
        preset(
            id = "horror",
            name = "Horror",
            category = "Cinema",
            description = "Sickly desaturated green-cyan shadows, high micro-texture, heavy grain and vignette.",
            accent = 0xFFEF4444,
            params = mapOf(
                "exp_ev" to -0.9f,
                "wb_kelvin" to 4100f,
                "wb_tint" to -0.28f,
                "tone_contrast" to 0.44f,
                "tone_shadows" to -0.35f,
                "col_saturation" to 0.48f,
                "det_clarity" to 0.45f,
                "det_texture" to 0.38f,
                "fx_grain_amount" to 0.52f,
                "fx_grain_size" to 1.8f,
                "fx_vignette" to -0.68f
            ),
            shadow = ColorWheelState(-0.18f, -0.18f, -0.08f)
        ),
        preset(
            id = "black_and_white",
            name = "Black and White",
            category = "Classic",
            description = "Tri-X inspired high-contrast monochrome with crisp structure and classic grain.",
            accent = 0xFFE2E8F0,
            favorite = true,
            params = mapOf(
                "col_mono_mix" to 1.0f,
                "tone_contrast" to 0.34f,
                "tone_highlights" to -0.15f,
                "tone_shadows" to 0.12f,
                "tone_blacks" to -0.14f,
                "det_clarity" to 0.35f,
                "det_texture" to 0.25f,
                "fx_grain_amount" to 0.32f,
                "fx_film_stock" to 3f,
                "fx_vignette" to -0.26f
            ),
            curves = CurveControlPoints(master = listOf(0.02f, 0.20f, 0.52f, 0.82f, 0.98f))
        ),
        preset(
            id = "portrait",
            name = "Portrait",
            category = "People",
            description = "Flattering warm skin protection, gentle texture softening, soft glowing highlights.",
            accent = 0xFFFDA4AF,
            params = mapOf(
                "wb_warmth_preview" to 0.10f,
                "wb_skin_protect" to 0.90f,
                "tone_contrast" to -0.04f,
                "tone_highlights" to -0.20f,
                "tone_shadows" to 0.25f,
                "det_texture" to -0.16f,
                "det_sharpen" to 0.18f,
                "noi_grain_preserve" to 0.45f,
                "fx_bloom" to 0.10f,
                "cmp_subject_pop" to 0.30f
            )
        ),
        preset(
            id = "selfie",
            name = "Selfie",
            category = "People",
            description = "Tuned for Camera 1 fixed-focus 8 MP sensor with bright clean skin tones and low chroma noise.",
            accent = 0xFFF472B6,
            params = mapOf(
                "exp_ev" to 0.2f,
                "wb_warmth_preview" to 0.08f,
                "wb_skin_protect" to 0.95f,
                "tone_shadows" to 0.30f,
                "det_texture" to -0.18f,
                "det_sharpen" to 0.14f,
                "noi_luma_nr" to 0.35f,
                "noi_chroma_nr" to 0.58f,
                "cmp_stack_frames" to 4f
            )
        ),
        preset(
            id = "landscape",
            name = "Landscape",
            category = "Nature",
            description = "Velvia-inspired sky depth, dehaze clarity, rich greens and horizon detail recovery.",
            accent = 0xFF34D399,
            params = mapOf(
                "exp_ev" to -0.3f,
                "exp_highlight_protect" to 0.80f,
                "tone_highlights" to -0.42f,
                "tone_shadows" to 0.30f,
                "col_vibrance" to 0.32f,
                "det_dehaze" to 0.32f,
                "det_clarity" to 0.28f,
                "det_sharpen" to 0.32f,
                "fx_film_stock" to 4f,
                "cmp_hdr_fusion" to 0.80f
            )
        ),
        preset(
            id = "food",
            name = "Food",
            category = "Lifestyle",
            description = "Warm appetizing amber tones, crisp texture punch, boosted natural saturation.",
            accent = 0xFFF97316,
            params = mapOf(
                "wb_warmth_preview" to 0.18f,
                "tone_contrast" to 0.14f,
                "tone_shadows" to 0.24f,
                "col_vibrance" to 0.28f,
                "col_saturation" to 1.12f,
                "det_texture" to 0.28f,
                "det_clarity" to 0.20f,
                "det_sharpen" to 0.28f,
                "fx_vignette" to -0.16f
            )
        ),
        preset(
            id = "street",
            name = "Street Photography",
            category = "Urban",
            description = "Fast shutter bias, gritty micro-contrast, decisive shadows, classic documentary tone.",
            accent = 0xFFFBBF24,
            params = mapOf(
                "exp_ev" to -0.3f,
                "exp_auto_min_shutter" to 0.004f,
                "tone_contrast" to 0.26f,
                "tone_blacks" to -0.10f,
                "col_saturation" to 0.86f,
                "det_clarity" to 0.34f,
                "det_micro_contrast" to 0.42f,
                "fx_grain_amount" to 0.20f,
                "fx_vignette" to -0.22f
            )
        ),
        preset(
            id = "night_photo",
            name = "Night Photography",
            category = "Night",
            description = "8-frame temporal stack with strong chroma NR, hot-pixel guard, and shadow lift.",
            accent = 0xFF60A5FA,
            params = mapOf(
                "cmp_stack_frames" to 8f,
                "cmp_stack_strength" to 0.90f,
                "cmp_ghost_reject" to 0.72f,
                "cmp_hdr_fusion" to 0.65f,
                "cmp_tone_map" to 0.65f,
                "noi_luma_nr" to 0.52f,
                "noi_chroma_nr" to 0.78f,
                "noi_temporal_nr" to 0.85f,
                "noi_shadow_denoise" to 0.72f,
                "noi_hot_pixel" to 0.80f,
                "tone_shadows" to 0.36f,
                "tone_highlights" to -0.32f,
                "det_sharpen" to 0.12f
            )
        ),
        preset(
            id = "product",
            name = "Product Photography",
            category = "Studio",
            description = "Clean neutral white balance, crisp edge micro-contrast, controlled specular rolloff.",
            accent = 0xFF94A3B8,
            params = mapOf(
                "exp_ev" to 0.1f,
                "wb_kelvin" to 5500f,
                "tone_contrast" to 0.14f,
                "tone_highlights" to -0.28f,
                "tone_whites" to 0.16f,
                "col_saturation" to 0.98f,
                "det_texture" to 0.30f,
                "det_sharpen" to 0.36f,
                "det_halo_clamp" to 0.82f,
                "noi_luma_nr" to 0.35f,
                "cmp_stack_frames" to 5f
            )
        ),
        preset(
            id = "dramatic_video",
            name = "Dramatic Video",
            category = "Video",
            description = "1080p/24fps 180° shutter cinema rule, rich contrast, deep moody shadows, EIS active.",
            accent = 0xFFA78BFA,
            params = mapOf(
                "vid_fps" to 24f,
                "vid_bitrate_mbps" to 24f,
                "vid_shutter_angle" to 1f,
                "vid_eis" to 1f,
                "vid_bake_grade" to 1f,
                "tone_contrast" to 0.28f,
                "tone_highlights" to -0.40f,
                "tone_fade" to 0.07f,
                "col_saturation" to 0.88f,
                "col_split_shadow_hue" to 202f,
                "col_split_shadow_sat" to 0.30f,
                "col_split_highlight_hue" to 38f,
                "col_split_highlight_sat" to 0.22f,
                "fx_vignette" to -0.32f,
                "fx_grain_amount" to 0.14f
            )
        ),
        preset(
            id = "natural_video",
            name = "Natural Video",
            category = "Video",
            description = "Verified 1080p/30fps stable capture with clean dynamic range and smooth skin tones.",
            accent = 0xFF2DD4BF,
            params = mapOf(
                "vid_fps" to 30f,
                "vid_bitrate_mbps" to 18f,
                "vid_resolution" to 1f,
                "vid_eis" to 1f,
                "vid_bake_grade" to 1f,
                "tone_highlights" to -0.22f,
                "tone_shadows" to 0.18f,
                "wb_skin_protect" to 0.65f,
                "det_sharpen" to 0.14f
            )
        )
    ) + FilmStockPresets.all + CinemaStreetLookPresets.all + PortraitLandscapeLookPresets.all
}
