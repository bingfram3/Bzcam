package com.example.model

/**
 * Category C1 (25 Cinema & Hollywood Color Grades) and
 * Category C2 (20 Street, Urban & Architectural Looks).
 * All presets combine real live GPU grading parameters (tone, warmth/tint, split-tone,
 * color wheels, curves, HSL, grain, bloom, halation, fade, vignette, anamorphic flare)
 * so they work live in preview, match saved stills, blend via A+B, and are AI-controllable.
 */
object CinemaStreetLookPresets {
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

    val cinemaLooks: List<PresetItem> = listOf(
        look("c1_teal_orange", "Teal & Orange Blockbuster", "Cinema Look", "Classic cyan shadow and warm amber skin separation.", 0xFF06B6D4,
            mapOf("tone_contrast" to 0.24f, "tone_highlights" to -0.25f, "col_split_shadow_hue" to 192f, "col_split_shadow_sat" to 0.34f, "col_split_highlight_hue" to 32f, "col_split_highlight_sat" to 0.30f, "wb_skin_protect" to 0.7f, "fx_vignette" to -0.24f)),
        look("c1_bleach_bypass", "Bleach Bypass", "Cinema Look", "Desaturated silver-retention look with punchy metallic contrast.", 0xFF94A3B8,
            mapOf("tone_contrast" to 0.36f, "tone_blacks" to -0.10f, "col_saturation" to 0.56f, "det_clarity" to 0.28f, "fx_grain_amount" to 0.22f)),
        look("c1_cyberpunk_neon", "Cyberpunk Neon Night", "Cinema Look", "Magenta and electric cyan night shift with glowing highlights.", 0xFFE879F9,
            mapOf("wb_tint" to 0.22f, "tone_contrast" to 0.26f, "col_saturation" to 1.24f, "col_split_shadow_hue" to 188f, "col_split_shadow_sat" to 0.36f, "col_split_highlight_hue" to 315f, "col_split_highlight_sat" to 0.30f, "fx_bloom" to 0.28f, "fx_halation" to 0.32f)),
        look("c1_matrix_green", "Matrix Green Phosphor", "Cinema Look", "Cold emerald phosphor cast across shadows and midtones.", 0xFF10B981,
            mapOf("wb_tint" to -0.34f, "tone_contrast" to 0.26f, "col_saturation" to 0.78f, "col_green_bal" to 0.26f, "col_split_shadow_hue" to 135f, "col_split_shadow_sat" to 0.28f, "fx_vignette" to -0.26f)),
        look("c1_dune_ochre", "Dune Desert Ochre", "Cinema Look", "Sun-bleached sand amber with low saturation and soft matte haze.", 0xFFD97706,
            mapOf("wb_warmth_preview" to 0.24f, "tone_contrast" to 0.14f, "tone_fade" to 0.08f, "col_saturation" to 0.74f, "col_split_highlight_hue" to 42f, "col_split_highlight_sat" to 0.24f, "det_dehaze" to -0.10f)),
        look("c1_joker_emerald", "Joker Emerald & Rust", "Cinema Look", "Deep cyan-teal shadows contrasted against muted rust warmth.", 0xFF14B8A6,
            mapOf("wb_tint" to -0.14f, "tone_contrast" to 0.28f, "tone_fade" to 0.06f, "col_split_shadow_hue" to 168f, "col_split_shadow_sat" to 0.32f, "col_split_highlight_hue" to 26f, "col_split_highlight_sat" to 0.24f, "fx_grain_amount" to 0.20f)),
        look("c1_blade_runner_sodium", "Blade Runner Sodium Vapor", "Cinema Look", "Hazy warm amber glow over deep indigo shadow contrast.", 0xFFF59E0B,
            mapOf("wb_warmth_preview" to 0.28f, "tone_contrast" to 0.20f, "tone_highlights" to -0.22f, "col_split_shadow_hue" to 228f, "col_split_shadow_sat" to 0.28f, "fx_bloom" to 0.34f, "fx_halation" to 0.36f, "fx_anamorphic_flare" to 0.28f)),
        look("c1_golden_anamorphic", "Golden Hour Anamorphic", "Cinema Look", "Warm sunset flare with gentle rolloff and horizontal streak hint.", 0xFFFBBF24,
            mapOf("wb_warmth_preview" to 0.26f, "tone_rolloff" to 0.78f, "tone_fade" to 0.05f, "col_vibrance" to 0.18f, "fx_bloom" to 0.24f, "fx_anamorphic_flare" to 0.42f)),
        look("c1_arctic_moonlight", "Arctic Moonlight Blue", "Cinema Look", "Steel-blue nocturnal palette with crisp icy highlight separation.", 0xFF38BDF8,
            mapOf("wb_warmth_preview" to -0.32f, "tone_contrast" to 0.18f, "col_saturation" to 0.78f, "col_split_shadow_hue" to 214f, "col_split_shadow_sat" to 0.30f, "fx_vignette" to -0.22f)),
        look("c1_noir_silver", "Noir High-Contrast Silver", "Cinema Look", "Classic dark thriller monochrome with hard shadows and bright speculars.", 0xFFE2E8F0,
            mapOf("col_mono_mix" to 1f, "tone_contrast" to 0.42f, "tone_blacks" to -0.18f, "tone_whites" to 0.18f, "fx_grain_amount" to 0.26f, "fx_vignette" to -0.34f)),
        look("c1_neonoir_slate", "Neo-Noir Rain Slate", "Cinema Look", "Cool blue-gray wet asphalt look with subtle magenta specular accent.", 0xFF64748B,
            mapOf("wb_warmth_preview" to -0.16f, "tone_contrast" to 0.28f, "col_saturation" to 0.68f, "col_split_shadow_hue" to 206f, "col_split_shadow_sat" to 0.26f, "det_clarity" to 0.24f, "fx_grain_amount" to 0.18f)),
        look("c1_wes_anderson", "Pastel Wes Anderson", "Cinema Look", "Symmetrical soft yellow-peach warmth with airy low contrast.", 0xFFFDA4AF,
            mapOf("wb_warmth_preview" to 0.16f, "tone_contrast" to -0.12f, "tone_shadows" to 0.24f, "tone_fade" to 0.10f, "col_saturation" to 1.08f, "col_split_highlight_hue" to 48f, "col_split_highlight_sat" to 0.18f)),
        look("c1_italian_espresso", "Warm Italian Espresso", "Cinema Look", "Rich roasted-brown shadows and creamy golden midtones.", 0xFF92400E,
            mapOf("wb_warmth_preview" to 0.20f, "tone_contrast" to 0.20f, "tone_blacks" to -0.06f, "tone_fade" to 0.06f, "col_saturation" to 0.92f, "fx_vignette" to -0.22f),
            shadow = ColorWheelState(x = 0.08f, y = -0.02f, luminance = -0.03f)),
        look("c1_tokyo_rain", "Tokyo Street Rain", "Cinema Look", "Cool jade-blue rain shadows illuminated by warm neon reds.", 0xFF22D3EE,
            mapOf("wb_warmth_preview" to -0.18f, "tone_contrast" to 0.22f, "col_split_shadow_hue" to 196f, "col_split_shadow_sat" to 0.28f, "col_split_highlight_hue" to 348f, "col_split_highlight_sat" to 0.16f, "fx_halation" to 0.42f, "fx_bloom" to 0.20f)),
        look("c1_70s_warm", "Vintage 70s Exploitation", "Cinema Look", "Heavy amber cast, faded matte blacks, coarse warm film grain.", 0xFFEA580C,
            mapOf("wb_warmth_preview" to 0.28f, "tone_fade" to 0.14f, "tone_contrast" to 0.12f, "col_saturation" to 0.86f, "fx_grain_amount" to 0.36f, "fx_grain_size" to 1.6f, "fx_vignette" to -0.30f)),
        look("c1_technicolor_2strip", "Technicolor 2-Strip", "Cinema Look", "Vintage red and cyan-green dye separation cinema grade.", 0xFFF43F5E,
            mapOf("col_red_cyan" to 0.45f, "col_blue_yellow" to -0.25f, "tone_contrast" to 0.24f, "col_saturation" to 1.18f, "fx_grain_amount" to 0.18f),
            hsl = hslMix(5 to HslChannel(hue = -24f, saturation = 0.20f, luminance = 0f))),
        look("c1_technicolor_3strip", "Technicolor 3-Strip", "Cinema Look", "Vibrant classic Hollywood primary separation and deep blacks.", 0xFFEF4444,
            mapOf("tone_contrast" to 0.26f, "tone_blacks" to -0.10f, "col_saturation" to 1.28f, "col_vibrance" to 0.20f, "fx_grain_amount" to 0.12f)),
        look("c1_fincher_olive", "Fincher Olive Desat", "Cinema Look", "Surgical low-saturation olive-yellow shadows with razor clarity.", 0xFF65A30D,
            mapOf("wb_tint" to -0.20f, "wb_warmth_preview" to 0.06f, "tone_contrast" to 0.22f, "col_saturation" to 0.68f, "det_clarity" to 0.22f, "col_split_shadow_hue" to 92f, "col_split_shadow_sat" to 0.18f)),
        look("c1_euphoria_violet", "Euphoria Violet Haze", "Cinema Look", "Dreamy magenta-violet shadow bloom with soft skin highlights.", 0xFFA855F7,
            mapOf("wb_tint" to 0.24f, "tone_fade" to 0.08f, "col_split_shadow_hue" to 272f, "col_split_shadow_sat" to 0.30f, "fx_bloom" to 0.30f, "fx_glow" to 0.24f, "fx_grain_amount" to 0.22f)),
        look("c1_scifi_sterile", "Sci-Fi Sterile Cyan", "Cinema Look", "Clinical icy blue-cyan highlights with clean modern contrast.", 0xFF2DD4BF,
            mapOf("wb_warmth_preview" to -0.24f, "tone_contrast" to 0.18f, "tone_whites" to 0.12f, "col_saturation" to 0.72f, "col_split_highlight_hue" to 184f, "col_split_highlight_sat" to 0.22f, "det_sharpen" to 0.26f)),
        look("c1_western_sepia", "Western Sepia Dust", "Cinema Look", "Sun-scorched dusty sepia warmth with deep frontier contrast.", 0xFFB45309,
            mapOf("col_mono_mix" to 0.65f, "wb_warmth_preview" to 0.30f, "tone_contrast" to 0.26f, "tone_fade" to 0.08f, "fx_grain_amount" to 0.26f, "fx_vignette" to -0.28f)),
        look("c1_autumn_amber", "Autumn Foliage Amber", "Cinema Look", "Deep burnt orange foliage tones paired with cool slate shadows.", 0xFFF97316,
            mapOf("wb_warmth_preview" to 0.18f, "tone_contrast" to 0.16f, "col_vibrance" to 0.20f, "col_split_shadow_hue" to 212f, "col_split_shadow_sat" to 0.14f),
            hsl = hslMix(3 to HslChannel(hue = -28f, saturation = 0.20f, luminance = -0.06f), 1 to HslChannel(hue = -6f, saturation = 0.28f, luminance = 0f))),
        look("c1_midsommar_daylight", "Midsommar Daylight", "Cinema Look", "Bright airy overexposed Nordic daylight with clean pastel greens.", 0xFFFEF08A,
            mapOf("exp_brightness" to 0.38f, "tone_contrast" to -0.08f, "tone_shadows" to 0.28f, "col_vibrance" to 0.18f, "fx_bloom" to 0.20f)),
        look("c1_horror_tungsten", "Horror Sickly Tungsten", "Cinema Look", "Eerie green-yellow shadow cast with heavy contrast and grit.", 0xFF84CC16,
            mapOf("wb_tint" to -0.28f, "exp_brightness" to -0.22f, "tone_contrast" to 0.34f, "tone_blacks" to -0.14f, "col_saturation" to 0.62f, "fx_grain_amount" to 0.30f, "fx_vignette" to -0.44f)),
        look("c1_french_new_wave", "French New Wave Mono", "Cinema Look", "Poetic soft-contrast Parisian monochrome with organic grain.", 0xFFD1D5DB,
            mapOf("col_mono_mix" to 1f, "tone_contrast" to 0.12f, "tone_fade" to 0.12f, "tone_rolloff" to 0.68f, "fx_grain_amount" to 0.28f, "fx_vignette" to -0.20f))
    )

    val streetLooks: List<PresetItem> = listOf(
        look("c2_concrete_neutral", "Concrete Jungle Neutral", "Street Look", "Balanced urban gray tones with crisp architectural texture.", 0xFF94A3B8,
            mapOf("tone_contrast" to 0.16f, "col_saturation" to 0.84f, "det_clarity" to 0.24f, "det_texture" to 0.20f)),
        look("c2_night_market", "Night Market Tungsten", "Street Look", "Warm glowing street stalls balanced against deep twilight shadows.", 0xFFF59E0B,
            mapOf("wb_warmth_preview" to 0.18f, "tone_contrast" to 0.22f, "tone_shadows" to 0.16f, "col_vibrance" to 0.22f, "fx_halation" to 0.30f)),
        look("c2_rainy_asphalt", "Rainy Asphalt", "Street Look", "Glossy wet-road contrast with cool slate midtones and deep blacks.", 0xFF475569,
            mapOf("wb_warmth_preview" to -0.14f, "tone_contrast" to 0.26f, "tone_blacks" to -0.10f, "det_clarity" to 0.30f, "col_saturation" to 0.78f)),
        look("c2_brutalist_mono", "Brutalist High-Key Mono", "Street Look", "Bright crisp architectural concrete monochrome.", 0xFFF1F5F9,
            mapOf("col_mono_mix" to 1f, "exp_brightness" to 0.24f, "tone_contrast" to 0.28f, "det_clarity" to 0.26f, "det_sharpen" to 0.28f)),
        look("c2_subway_fluor", "Subway Fluorescent", "Street Look", "Authentic gritty green-cyan underground fluorescent mood.", 0xFF10B981,
            mapOf("wb_tint" to -0.26f, "tone_contrast" to 0.22f, "col_saturation" to 0.82f, "fx_grain_amount" to 0.24f)),
        look("c2_golden_alley", "Golden Alleyway", "Street Look", "Low-angle warm sunlight cutting across deep urban shadows.", 0xFFFBBF24,
            mapOf("wb_warmth_preview" to 0.20f, "tone_contrast" to 0.28f, "tone_highlights" to -0.22f, "tone_blacks" to -0.08f, "det_clarity" to 0.22f)),
        look("c2_blue_hour", "Blue Hour Twilight", "Street Look", "Balanced cobalt dusk sky paired with glowing streetlamps.", 0xFF3B82F6,
            mapOf("wb_warmth_preview" to -0.22f, "tone_contrast" to 0.18f, "tone_shadows" to 0.18f, "col_split_shadow_hue" to 220f, "col_split_shadow_sat" to 0.26f)),
        look("c2_foggy_morning", "Foggy Morning Low-Con", "Street Look", "Airy atmospheric haze with soft lifted blacks.", 0xFFCBD5E1,
            mapOf("tone_contrast" to -0.18f, "tone_fade" to 0.14f, "det_dehaze" to -0.24f, "col_saturation" to 0.72f)),
        look("c2_vivid_graffiti", "Vivid Graffiti Punch", "Street Look", "Energetic mural colors with bold clarity and sharp edges.", 0xFFEC4899,
            mapOf("tone_contrast" to 0.22f, "col_saturation" to 1.24f, "col_vibrance" to 0.24f, "det_clarity" to 0.30f)),
        look("c2_minimal_white_slate", "Minimalist White & Slate", "Street Look", "Clean Scandi urban neutrals with restrained color saturation.", 0xFFE2E8F0,
            mapOf("tone_contrast" to 0.10f, "tone_whites" to 0.16f, "col_saturation" to 0.62f, "wb_warmth_preview" to -0.06f)),
        look("c2_sunset_silhouette", "Sunset Silhouette", "Street Look", "Deep shadow silhouettes framed by rich orange-crimson skies.", 0xFFEA580C,
            mapOf("exp_brightness" to -0.16f, "wb_warmth_preview" to 0.24f, "tone_contrast" to 0.34f, "tone_blacks" to -0.18f, "col_vibrance" to 0.26f)),
        look("c2_gritty_xpro", "Gritty Cross-Process", "Street Look", "Raw yellow-green cross-processed documentary edge.", 0xFF84CC16,
            mapOf("wb_tint" to -0.18f, "tone_contrast" to 0.30f, "col_split_shadow_hue" to 176f, "col_split_shadow_sat" to 0.22f, "fx_grain_amount" to 0.28f)),
        look("c2_chrome_steel", "Chrome & Glass Steel", "Street Look", "Sharp metallic cool blues for glass towers and transit.", 0xFF38BDF8,
            mapOf("wb_warmth_preview" to -0.18f, "tone_contrast" to 0.24f, "col_saturation" to 0.74f, "det_clarity" to 0.32f, "det_sharpen" to 0.30f)),
        look("c2_neon_glow", "Neon Sign Glow", "Street Look", "Luminous urban signage halo with clean dark shadows.", 0xFFF43F5E,
            mapOf("tone_contrast" to 0.24f, "col_saturation" to 1.18f, "fx_bloom" to 0.34f, "fx_halation" to 0.36f)),
        look("c2_overcast_editorial", "Overcast Editorial Matte", "Street Look", "Soft overcast street light with refined matte fade.", 0xFF9CA3AF,
            mapOf("tone_contrast" to -0.04f, "tone_fade" to 0.10f, "col_saturation" to 0.80f, "tone_rolloff" to 0.65f)),
        look("c2_high_iso_mono", "High-ISO Street Mono", "Street Look", "Raw high-grain candid black & white street look.", 0xFF64748B,
            mapOf("col_mono_mix" to 1f, "tone_contrast" to 0.32f, "fx_grain_amount" to 0.54f, "fx_grain_size" to 1.9f)),
        look("c2_dusty_rust", "Dusty Industrial Rust", "Street Look", "Muted iron-rust warmth over weathered concrete textures.", 0xFFB45309,
            mapOf("wb_warmth_preview" to 0.14f, "tone_contrast" to 0.20f, "col_saturation" to 0.78f, "det_texture" to 0.32f)),
        look("c2_bistro_candlelight", "Warm Bistro Candlelight", "Street Look", "Cozy amber cafe glow with forgiving lifted low-light shadows.", 0xFFD97706,
            mapOf("wb_warmth_preview" to 0.28f, "tone_shadows" to 0.22f, "tone_fade" to 0.08f, "fx_bloom" to 0.22f, "fx_grain_amount" to 0.18f)),
        look("c2_cyber_wet", "Cyberpunk Rain Wetness", "Street Look", "High-clarity specular reflections in vivid cyan-magenta.", 0xFF06B6D4,
            mapOf("tone_contrast" to 0.28f, "det_clarity" to 0.32f, "col_split_shadow_hue" to 188f, "col_split_shadow_sat" to 0.34f, "col_split_highlight_hue" to 312f, "col_split_highlight_sat" to 0.24f, "fx_bloom" to 0.24f)),
        look("c2_scandi_arch", "Clean Scandi Architecture", "Street Look", "Bright minimal cool whites with precise structural detail.", 0xFFBAE6FD,
            mapOf("wb_warmth_preview" to -0.08f, "exp_brightness" to 0.18f, "tone_contrast" to 0.08f, "col_saturation" to 0.76f, "det_sharpen" to 0.28f))
    )

    val all: List<PresetItem> = cinemaLooks + streetLooks
}
