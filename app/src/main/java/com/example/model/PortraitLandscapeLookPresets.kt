package com.example.model

/**
 * Category C3 (20 Portrait & Fashion Editorial Looks) and
 * Category C4 (20 Landscape, Nature & Travel Looks).
 * All presets run live in OpenGL ES 3.0, match in StillGradingProcessor, blend via A+B,
 * save as custom presets, and are directly selectable by the AI Operator.
 */
object PortraitLandscapeLookPresets {
    private val base = AdjustmentRegistry.defaultValues()

    private fun look(
        id: String,
        name: String,
        category: String,
        description: String,
        accent: Long,
        params: Map<String, Float> = emptyMap(),
        shadow: ColorWheelState = ColorWheelState(),
        midtone: ColorWheelState = ColorWheelState(),
        highlight: ColorWheelState = ColorWheelState(),
        curves: CurveControlPoints = CurveControlPoints(),
        hsl: List<HslChannel> = List(8) { HslChannel() }
    ): PresetItem = PresetItem(
        id = id,
        name = name,
        category = category,
        description = description,
        isBuiltIn = true,
        accentHex = accent,
        settings = CameraSettings(
            params = base + params,
            shadowWheel = shadow,
            midtoneWheel = midtone,
            highlightWheel = highlight,
            curves = curves,
            hslChannels = hsl,
            activePresetId = id
        )
    )

    private fun hslMix(vararg entries: Pair<Int, HslChannel>): List<HslChannel> {
        val list = MutableList(8) { HslChannel() }
        entries.forEach { (idx, ch) -> if (idx in 0..7) list[idx] = ch }
        return list
    }

    val portraitLooks: List<PresetItem> = listOf(
        look("c3_warm_porcelain", "Warm Glow Porcelain", "Portrait Look", "Luminous smooth highlights with flattering warm peach skin.", 0xFFFECACA,
            mapOf("wb_warmth_preview" to 0.12f, "wb_skin_protect" to 0.85f, "exp_brightness" to 0.14f, "tone_contrast" to -0.06f, "fx_glow" to 0.18f, "det_clarity" to -0.10f)),
        look("c3_fashion_mono", "High-Fashion Editorial Mono", "Portrait Look", "Sharp luxury magazine black & white with sculpted cheekbones.", 0xFFE2E8F0,
            mapOf("col_mono_mix" to 1f, "tone_contrast" to 0.30f, "tone_highlights" to -0.12f, "det_clarity" to 0.18f, "fx_grain_amount" to 0.14f)),
        look("c3_sunkissed_bronze", "Sun-Kissed Bronze", "Portrait Look", "Warm golden-tan radiance with creamy rolled highlights.", 0xFFD97706,
            mapOf("wb_warmth_preview" to 0.22f, "wb_skin_protect" to 0.72f, "tone_contrast" to 0.12f, "col_vibrance" to 0.18f, "col_split_highlight_hue" to 38f, "col_split_highlight_sat" to 0.18f)),
        look("c3_pastel_peach", "Soft Pastel Peach", "Portrait Look", "Airy dreamy peach-pink tone with lifted soft shadows.", 0xFFFDA4AF,
            mapOf("wb_warmth_preview" to 0.10f, "wb_tint" to 0.08f, "tone_fade" to 0.10f, "tone_contrast" to -0.10f, "col_saturation" to 0.90f)),
        look("c3_chiaroscuro", "Moody Chiaroscuro", "Portrait Look", "Painterly dark-background contrast sculpting directional light.", 0xFF78716C,
            mapOf("exp_brightness" to -0.18f, "tone_contrast" to 0.32f, "tone_blacks" to -0.16f, "wb_skin_protect" to 0.75f, "fx_vignette" to -0.40f)),
        look("c3_vogue_crisp", "Vogue Studio Crisp", "Portrait Look", "Clean glossy studio punch with accurate neutral skin tones.", 0xFFF8FAFC,
            mapOf("tone_contrast" to 0.22f, "tone_whites" to 0.12f, "wb_skin_protect" to 0.80f, "det_sharpen" to 0.28f, "col_saturation" to 0.96f)),
        look("c3_airy_wedding", "Airy Bright Wedding", "Portrait Look", "Bright luminous whites with delicate soft-focus warmth.", 0xFFFEF9C3,
            mapOf("exp_brightness" to 0.26f, "tone_contrast" to -0.08f, "tone_shadows" to 0.28f, "tone_highlights" to -0.18f, "fx_bloom" to 0.16f)),
        look("c3_golden_backlight", "Golden Backlight Bloom", "Portrait Look", "Sun-rimmed hair glow with warm diffusion bloom.", 0xFFFBBF24,
            mapOf("wb_warmth_preview" to 0.24f, "tone_fade" to 0.08f, "fx_bloom" to 0.34f, "fx_glow" to 0.24f, "wb_skin_protect" to 0.75f)),
        look("c3_cool_studio", "Cool Studio Neutral", "Portrait Look", "Editorial cool gray backdrop balance keeping natural skin.", 0xFF93C5FD,
            mapOf("wb_warmth_preview" to -0.10f, "wb_skin_protect" to 0.85f, "tone_contrast" to 0.12f, "col_saturation" to 0.88f)),
        look("c3_matte_vintage_mag", "Matte Vintage Magazine", "Portrait Look", "Soft print-magazine blacks with refined desaturated warmth.", 0xFFD6D3D1,
            mapOf("tone_fade" to 0.14f, "tone_contrast" to 0.06f, "col_saturation" to 0.82f, "fx_grain_amount" to 0.20f)),
        look("c3_rich_cocoa", "Rich Cocoa Skin", "Portrait Look", "Warm luminous midtone lift enhancing deeper skin richness.", 0xFF92400E,
            mapOf("wb_warmth_preview" to 0.14f, "tone_shadows" to 0.22f, "tone_contrast" to 0.18f, "wb_skin_protect" to 0.82f, "col_vibrance" to 0.16f)),
        look("c3_velvet_rose", "Velvet Rose Tint", "Portrait Look", "Romantic muted rose highlights and soft matte shadow base.", 0xFFF472B6,
            mapOf("wb_tint" to 0.14f, "tone_fade" to 0.08f, "col_split_highlight_hue" to 342f, "col_split_highlight_sat" to 0.18f, "fx_glow" to 0.16f)),
        look("c3_dramatic_lowkey", "Dramatic Low-Key", "Portrait Look", "Deep studio blacks isolating lit subject contours.", 0xFF334155,
            mapOf("exp_brightness" to -0.26f, "tone_contrast" to 0.36f, "tone_blacks" to -0.22f, "fx_vignette" to -0.46f)),
        look("c3_clean_beauty", "Clean Beauty Daylight", "Portrait Look", "Crisp balanced natural skin tone with gentle pore softness.", 0xFFBAE6FD,
            mapOf("exp_brightness" to 0.12f, "wb_skin_protect" to 0.90f, "det_clarity" to -0.08f, "tone_shadows" to 0.20f, "col_saturation" to 0.98f)),
        look("c3_dreamy_glamour", "Dreamy Soft Glamour", "Portrait Look", "Orton soft-focus portrait glow with luminous skin highlights.", 0xFFFBCFE8,
            mapOf("fx_glow" to 0.36f, "fx_bloom" to 0.28f, "tone_contrast" to -0.08f, "wb_skin_protect" to 0.82f)),
        look("c3_indie_green", "Indie Film Portrait Green", "Portrait Look", "Slightly cool sage-green cast with subtle nostalgic grain.", 0xFF6EE7B7,
            mapOf("wb_tint" to -0.14f, "tone_fade" to 0.10f, "col_saturation" to 0.86f, "col_split_shadow_hue" to 148f, "col_split_shadow_sat" to 0.16f, "fx_grain_amount" to 0.20f)),
        look("c3_flash_snap", "High-Contrast Flash Snap", "Portrait Look", "Direct 90s paparazzi flash punch with crisp deep falloff.", 0xFFFFFFFF,
            mapOf("tone_contrast" to 0.30f, "tone_whites" to 0.18f, "tone_blacks" to -0.10f, "det_sharpen" to 0.30f, "fx_vignette" to -0.28f, "fx_grain_amount" to 0.18f)),
        look("c3_autumn_knitwear", "Warm Autumn Knitwear", "Portrait Look", "Cozy camel, ochre, and cinnamon palette for fall portraits.", 0xFFEA580C,
            mapOf("wb_warmth_preview" to 0.20f, "tone_fade" to 0.06f, "col_vibrance" to 0.14f, "wb_skin_protect" to 0.78f)),
        look("c3_ethereal_fairy", "Ethereal Fairy Highlight", "Portrait Look", "Soft glowing highlights with pearlescent cool-pink radiance.", 0xFFE9D5FF,
            mapOf("exp_brightness" to 0.20f, "fx_bloom" to 0.38f, "fx_glow" to 0.30f, "col_split_highlight_hue" to 306f, "col_split_highlight_sat" to 0.14f)),
        look("c3_hollywood_silver", "Classic Hollywood Silver", "Portrait Look", "Timeless studio key-light monochrome with luminous glow.", 0xFFE5E7EB,
            mapOf("col_mono_mix" to 1f, "tone_contrast" to 0.22f, "fx_glow" to 0.20f, "fx_bloom" to 0.16f, "fx_grain_amount" to 0.16f))
    )

    val landscapeLooks: List<PresetItem> = listOf(
        look("c4_alpine_pine", "Deep Alpine Pine", "Landscape Look", "Rich cool mountain shadows with deep evergreen saturation.", 0xFF047857,
            mapOf("tone_contrast" to 0.20f, "det_dehaze" to 0.24f, "wb_warmth_preview" to -0.06f),
            hsl = hslMix(3 to HslChannel(hue = 10f, saturation = 0.26f, luminance = -0.10f))),
        look("c4_tropical_turquoise", "Tropical Turquoise Ocean", "Landscape Look", "Vibrant aquamarine water and clean sunny daylight contrast.", 0xFF06B6D4,
            mapOf("col_vibrance" to 0.28f, "tone_highlights" to -0.22f, "det_dehaze" to 0.18f),
            hsl = hslMix(4 to HslChannel(hue = -6f, saturation = 0.40f, luminance = 0.08f), 5 to HslChannel(hue = -10f, saturation = 0.26f, luminance = 0f))),
        look("c4_desert_terracotta", "Desert Terracotta", "Landscape Look", "Rich clay reds and golden sunlight over dry arid canyons.", 0xFFDC2626,
            mapOf("wb_warmth_preview" to 0.22f, "tone_contrast" to 0.22f, "det_dehaze" to 0.20f, "col_vibrance" to 0.20f)),
        look("c4_misty_emerald", "Misty Forest Emerald", "Landscape Look", "Moody atmospheric woodland greens with soft matte shadows.", 0xFF10B981,
            mapOf("tone_fade" to 0.08f, "det_dehaze" to -0.10f, "tone_contrast" to 0.12f),
            hsl = hslMix(3 to HslChannel(hue = 8f, saturation = 0.20f, luminance = -0.08f))),
        look("c4_vivid_wildflower", "Vivid Wildflower Boost", "Landscape Look", "Bright meadow vibrancy enhancing petals without harsh clipping.", 0xFFF43F5E,
            mapOf("col_saturation" to 1.18f, "col_vibrance" to 0.30f, "tone_rolloff" to 0.65f, "det_clarity" to 0.14f)),
        look("c4_volcanic_basalt", "Volcanic Basalt Dark", "Landscape Look", "Dramatic obsidian rock texture with deep moody skies.", 0xFF475569,
            mapOf("tone_contrast" to 0.30f, "tone_blacks" to -0.18f, "col_saturation" to 0.72f, "det_clarity" to 0.34f, "det_texture" to 0.28f)),
        look("c4_mediterranean", "Mediterranean White & Blue", "Landscape Look", "Crisp whitewashed walls paired with electric cobalt sea.", 0xFF2563EB,
            mapOf("tone_whites" to 0.14f, "tone_highlights" to -0.20f, "det_dehaze" to 0.22f),
            hsl = hslMix(5 to HslChannel(hue = 4f, saturation = 0.34f, luminance = -0.08f))),
        look("c4_nordic_fjord", "Nordic Fjord Desat", "Landscape Look", "Calm overcast steel-blue water and muted cool evergreens.", 0xFF64748B,
            mapOf("wb_warmth_preview" to -0.16f, "col_saturation" to 0.66f, "tone_contrast" to 0.14f, "tone_fade" to 0.06f)),
        look("c4_sunrise_peach", "Sunrise Peach Horizon", "Landscape Look", "Soft pastel peach and lavender dawn gradient recovery.", 0xFFFB923C,
            mapOf("wb_warmth_preview" to 0.16f, "tone_highlights" to -0.32f, "tone_shadows" to 0.24f, "col_split_highlight_hue" to 24f, "col_split_highlight_sat" to 0.22f)),
        look("c4_autumn_crimson", "Autumn Maple Crimson", "Landscape Look", "Intensified ruby and golden-amber autumn foliage.", 0xFFEF4444,
            mapOf("tone_contrast" to 0.18f, "col_vibrance" to 0.24f),
            hsl = hslMix(0 to HslChannel(hue = -4f, saturation = 0.36f, luminance = -0.04f), 2 to HslChannel(hue = -18f, saturation = 0.28f, luminance = 0f))),
        look("c4_mossy_shadows", "Mossy Green Shadows", "Landscape Look", "Deep lush forest floor shadows with cool earthy highlights.", 0xFF16A34A,
            mapOf("tone_shadows" to -0.06f, "col_split_shadow_hue" to 128f, "col_split_shadow_sat" to 0.22f, "tone_contrast" to 0.16f)),
        look("c4_storm_clouds", "Dramatic Storm Clouds", "Landscape Look", "Heavy sculpted thunderhead drama with strong dehaze clarity.", 0xFF334155,
            mapOf("tone_contrast" to 0.32f, "tone_highlights" to -0.40f, "det_dehaze" to 0.42f, "det_clarity" to 0.34f, "col_saturation" to 0.78f)),
        look("c4_golden_wheat", "Golden Wheat Field", "Landscape Look", "Warm late-summer pastoral glow across sunlit open fields.", 0xFFEAB308,
            mapOf("wb_warmth_preview" to 0.24f, "tone_rolloff" to 0.70f, "col_vibrance" to 0.18f, "fx_bloom" to 0.14f)),
        look("c4_glacial_ice", "Glacial Ice Blue", "Landscape Look", "Pure arctic cyan-white snow and crisp glacier shadows.", 0xFF7DD3FC,
            mapOf("wb_warmth_preview" to -0.24f, "tone_whites" to 0.14f, "det_clarity" to 0.20f, "col_split_shadow_hue" to 204f, "col_split_shadow_sat" to 0.22f)),
        look("c4_canyon_red_rock", "Canyon Red Rock", "Landscape Look", "Bold red sandstone warmth with crisp sky blue contrast.", 0xFFEA580C,
            mapOf("tone_contrast" to 0.24f, "det_dehaze" to 0.26f, "col_vibrance" to 0.26f),
            hsl = hslMix(1 to HslChannel(hue = -8f, saturation = 0.30f, luminance = -0.06f), 5 to HslChannel(hue = 2f, saturation = 0.22f, luminance = -0.08f))),
        look("c4_rainforest_humid", "Lush Rainforest", "Landscape Look", "Rich humid jungle greens with lifted shadow canopy detail.", 0xFF22C55E,
            mapOf("tone_shadows" to 0.24f, "col_vibrance" to 0.26f, "det_texture" to 0.20f),
            hsl = hslMix(3 to HslChannel(hue = 6f, saturation = 0.32f, luminance = -0.04f))),
        look("c4_savanna_dry_gold", "Savanna Dry Gold", "Landscape Look", "Warm dry-grass tones with deep contrasty sunlit horizons.", 0xFFD97706,
            mapOf("wb_warmth_preview" to 0.22f, "tone_contrast" to 0.18f, "col_saturation" to 0.88f, "tone_fade" to 0.06f)),
        look("c4_coastal_mist", "Pastel Coastal Mist", "Landscape Look", "Soft serene sea-foam blues and warm sandy highlights.", 0xFF99F6E4,
            mapOf("tone_contrast" to -0.10f, "tone_fade" to 0.10f, "col_saturation" to 0.84f, "col_split_shadow_hue" to 176f, "col_split_shadow_sat" to 0.16f)),
        look("c4_ansel_zone", "Ansel Zone System Mono", "Landscape Look", "Deep dynamic-range monochrome spanning pure black to crisp white.", 0xFFFFFFFF,
            mapOf("col_mono_mix" to 1f, "tone_contrast" to 0.34f, "tone_highlights" to -0.32f, "tone_shadows" to 0.24f, "det_dehaze" to 0.28f, "det_clarity" to 0.26f)),
        look("c4_aerial_haze_cutter", "Aerial Haze Cutter", "Landscape Look", "Strong atmospheric dehaze recovering distant mountain peaks.", 0xFF38BDF8,
            mapOf("det_dehaze" to 0.56f, "det_clarity" to 0.32f, "tone_contrast" to 0.20f, "col_vibrance" to 0.22f))
    )

    val all: List<PresetItem> = portraitLooks + landscapeLooks
}
