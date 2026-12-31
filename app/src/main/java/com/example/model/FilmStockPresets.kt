package com.example.model

/**
 * 40 real-time analog film stock simulations (Category D of the Live Camera checklist):
 * - 15 Color Negative stocks
 * - 8 Slide / Reversal stocks
 * - 10 Black & White stocks
 * - 7 Instant & Specialty stocks
 *
 * Every simulation combines calibrated GPU shader parameters, 3-way color wheels,
 * split toning, RGB curves, HSL shifts, halation, bloom, grain, and matte fade so they
 * run live in OpenGL ES 3.0, match in StillGradingProcessor, blend via A+B mixer,
 * and can be applied/customized by the AI Operator. (Simulations, not exact emulsions.)
 */
object FilmStockPresets {
    private val base = AdjustmentRegistry.defaultValues()

    private fun stock(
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

    val colorNegative: List<PresetItem> = listOf(
        stock(
            id = "film_portra_160",
            name = "Kodak Portra 160",
            category = "Color Neg",
            description = "Fine-grain simulation with pastel highlights and soft natural skin tones.",
            accent = 0xFFFDE68A,
            params = mapOf(
                "fx_film_stock" to 1f, "wb_warmth_preview" to 0.08f, "wb_skin_protect" to 0.72f,
                "tone_contrast" to -0.06f, "tone_highlights" to -0.22f, "tone_shadows" to 0.18f,
                "tone_fade" to 0.05f, "tone_rolloff" to 0.65f, "col_saturation" to 0.90f,
                "fx_grain_amount" to 0.08f, "fx_grain_size" to 0.85f
            ),
            curves = CurveControlPoints(master = listOf(0.03f, 0.27f, 0.52f, 0.76f, 0.95f))
        ),
        stock(
            id = "film_portra_400",
            name = "Kodak Portra 400",
            category = "Color Neg",
            description = "Balanced warm skin simulation with generous highlight latitude.",
            accent = 0xFFFBBF24,
            params = mapOf(
                "fx_film_stock" to 1f, "wb_warmth_preview" to 0.12f, "wb_skin_protect" to 0.68f,
                "tone_contrast" to 0.04f, "tone_highlights" to -0.26f, "tone_shadows" to 0.20f,
                "tone_fade" to 0.06f, "tone_rolloff" to 0.70f, "col_saturation" to 0.94f,
                "fx_grain_amount" to 0.16f, "fx_grain_size" to 1.1f
            ),
            highlight = ColorWheelState(x = 0.08f, y = -0.04f, luminance = 0.02f),
            curves = CurveControlPoints(master = listOf(0.04f, 0.26f, 0.52f, 0.77f, 0.94f))
        ),
        stock(
            id = "film_portra_800",
            name = "Kodak Portra 800",
            category = "Color Neg",
            description = "Punchy warm negative simulation with richer shadows and pronounced grain.",
            accent = 0xFFF59E0B,
            params = mapOf(
                "fx_film_stock" to 1f, "wb_warmth_preview" to 0.16f, "wb_skin_protect" to 0.60f,
                "tone_contrast" to 0.16f, "tone_highlights" to -0.20f, "tone_shadows" to 0.10f,
                "tone_fade" to 0.05f, "col_saturation" to 1.06f, "col_vibrance" to 0.14f,
                "fx_grain_amount" to 0.28f, "fx_grain_size" to 1.45f
            ),
            shadow = ColorWheelState(x = 0.05f, y = 0.02f, luminance = -0.02f)
        ),
        stock(
            id = "film_ektar_100",
            name = "Kodak Ektar 100",
            category = "Color Neg",
            description = "Ultra-vivid reds and deep blues with crisp micro-contrast and fine grain.",
            accent = 0xFFEF4444,
            params = mapOf(
                "tone_contrast" to 0.24f, "tone_highlights" to -0.18f, "tone_blacks" to -0.08f,
                "col_saturation" to 1.24f, "col_vibrance" to 0.22f, "det_clarity" to 0.18f,
                "fx_grain_amount" to 0.07f, "fx_grain_size" to 0.8f
            ),
            hsl = hslMix(
                0 to HslChannel(hue = -4f, saturation = 0.28f, luminance = -0.05f),
                5 to HslChannel(hue = 4f, saturation = 0.26f, luminance = -0.10f)
            )
        ),
        stock(
            id = "film_gold_200",
            name = "Kodak Gold 200",
            category = "Color Neg",
            description = "Nostalgic golden-yellow daylight warmth with soft vintage grain.",
            accent = 0xFFEAB308,
            params = mapOf(
                "wb_warmth_preview" to 0.22f, "wb_tint" to 0.04f,
                "tone_contrast" to 0.12f, "tone_fade" to 0.06f, "col_saturation" to 1.05f,
                "col_split_highlight_hue" to 44f, "col_split_highlight_sat" to 0.22f,
                "fx_grain_amount" to 0.22f, "fx_grain_size" to 1.3f, "fx_vignette" to -0.16f
            )
        ),
        stock(
            id = "film_colorplus_200",
            name = "Kodak ColorPlus 200",
            category = "Color Neg",
            description = "Warm amber cast with moderate grain and nostalgic consumer-film softness.",
            accent = 0xFFD97706,
            params = mapOf(
                "wb_warmth_preview" to 0.20f, "wb_tint" to -0.04f,
                "tone_contrast" to 0.08f, "tone_highlights" to -0.16f, "tone_fade" to 0.08f,
                "col_saturation" to 0.96f, "fx_grain_amount" to 0.25f, "fx_grain_size" to 1.4f
            ),
            midtone = ColorWheelState(x = 0.10f, y = -0.04f, luminance = 0f)
        ),
        stock(
            id = "film_ultramax_400",
            name = "Kodak UltraMax 400",
            category = "Color Neg",
            description = "Cool blue shadows paired with punchy everyday greens and lively grain.",
            accent = 0xFF3B82F6,
            params = mapOf(
                "tone_contrast" to 0.18f, "col_saturation" to 1.12f, "col_vibrance" to 0.18f,
                "col_split_shadow_hue" to 218f, "col_split_shadow_sat" to 0.20f,
                "fx_grain_amount" to 0.28f, "fx_grain_size" to 1.5f
            ),
            hsl = hslMix(3 to HslChannel(hue = -6f, saturation = 0.18f, luminance = 0.04f))
        ),
        stock(
            id = "film_vision3_50d",
            name = "Kodak Vision3 50D",
            category = "Color Neg",
            description = "Clean daylight cinema simulation with smooth highlight shoulder.",
            accent = 0xFF38BDF8,
            params = mapOf(
                "tone_contrast" to 0.10f, "tone_highlights" to -0.32f, "tone_rolloff" to 0.78f,
                "tone_fade" to 0.04f, "col_saturation" to 0.96f, "det_sharpen" to 0.18f,
                "fx_grain_amount" to 0.08f, "fx_grain_size" to 0.85f
            ),
            curves = CurveControlPoints(master = listOf(0.02f, 0.24f, 0.51f, 0.78f, 0.96f))
        ),
        stock(
            id = "film_vision3_250d",
            name = "Kodak Vision3 250D",
            category = "Color Neg",
            description = "Balanced cinema latitude with organic foliage greens and natural skin.",
            accent = 0xFF10B981,
            params = mapOf(
                "wb_warmth_preview" to 0.06f, "tone_contrast" to 0.12f, "tone_highlights" to -0.34f,
                "tone_shadows" to 0.16f, "tone_rolloff" to 0.75f, "tone_fade" to 0.05f,
                "col_saturation" to 0.94f, "fx_grain_amount" to 0.15f, "fx_grain_size" to 1.15f
            ),
            hsl = hslMix(3 to HslChannel(hue = 6f, saturation = -0.10f, luminance = -0.04f))
        ),
        stock(
            id = "film_vision3_500t",
            name = "Kodak Vision3 500T",
            category = "Color Neg",
            description = "Tungsten-balanced cinema stock with cool ambient shadows and rich mids.",
            accent = 0xFF22D3EE,
            params = mapOf(
                "fx_film_stock" to 2f, "wb_warmth_preview" to -0.22f, "tone_contrast" to 0.16f,
                "tone_highlights" to -0.30f, "tone_fade" to 0.06f, "tone_rolloff" to 0.72f,
                "col_split_shadow_hue" to 204f, "col_split_shadow_sat" to 0.24f,
                "fx_grain_amount" to 0.26f, "fx_grain_size" to 1.4f
            )
        ),
        stock(
            id = "film_cinestill_800t",
            name = "CineStill 800T",
            category = "Color Neg",
            description = "Tungsten night cinema look with pronounced red-orange specular halation.",
            accent = 0xFFFB7185,
            params = mapOf(
                "fx_film_stock" to 2f, "wb_warmth_preview" to -0.24f, "wb_tint" to -0.06f,
                "tone_contrast" to 0.18f, "tone_shadows" to 0.12f, "tone_fade" to 0.05f,
                "col_saturation" to 1.04f, "fx_halation" to 0.72f, "fx_bloom" to 0.24f,
                "fx_grain_amount" to 0.28f, "fx_grain_size" to 1.45f
            ),
            shadow = ColorWheelState(x = -0.12f, y = 0.06f, luminance = 0f)
        ),
        stock(
            id = "film_cinestill_50d",
            name = "CineStill 50D",
            category = "Color Neg",
            description = "Fine daylight cinema emulation with subtle warm red halation on highlights.",
            accent = 0xFFFDA4AF,
            params = mapOf(
                "tone_contrast" to 0.12f, "tone_highlights" to -0.26f, "tone_rolloff" to 0.68f,
                "col_saturation" to 1.02f, "fx_halation" to 0.36f, "fx_bloom" to 0.16f,
                "fx_grain_amount" to 0.09f, "fx_grain_size" to 0.9f
            )
        ),
        stock(
            id = "film_fuji_pro_400h",
            name = "Fujifilm Pro 400H",
            category = "Color Neg",
            description = "Airy cool cyan-green pastel highlights suited for portraits and daylight.",
            accent = 0xFF5EEAD4,
            params = mapOf(
                "wb_warmth_preview" to -0.08f, "wb_tint" to -0.12f, "tone_contrast" to -0.08f,
                "tone_highlights" to -0.24f, "tone_shadows" to 0.22f, "tone_fade" to 0.08f,
                "col_saturation" to 0.88f, "col_split_highlight_hue" to 168f, "col_split_highlight_sat" to 0.14f,
                "fx_grain_amount" to 0.14f, "fx_grain_size" to 1.1f
            )
        ),
        stock(
            id = "film_fuji_superia_400",
            name = "Fujifilm Superia 400",
            category = "Color Neg",
            description = "Classic magenta-green color balance with crisp everyday contrast and grain.",
            accent = 0xFF34D399,
            params = mapOf(
                "wb_tint" to -0.10f, "tone_contrast" to 0.18f, "col_saturation" to 1.08f,
                "col_split_shadow_hue" to 145f, "col_split_shadow_sat" to 0.16f,
                "col_split_highlight_hue" to 322f, "col_split_highlight_sat" to 0.10f,
                "fx_grain_amount" to 0.24f, "fx_grain_size" to 1.35f
            )
        ),
        stock(
            id = "film_fuji_c200",
            name = "Fujifilm C200",
            category = "Color Neg",
            description = "Slightly cool natural greens with balanced midtones and gentle warmth.",
            accent = 0xFF4ADE80,
            params = mapOf(
                "wb_warmth_preview" to -0.04f, "wb_tint" to -0.08f, "tone_contrast" to 0.08f,
                "col_saturation" to 1.02f, "fx_grain_amount" to 0.18f, "fx_grain_size" to 1.2f
            ),
            hsl = hslMix(3 to HslChannel(hue = 8f, saturation = 0.12f, luminance = -0.04f))
        )
    )

    val slideReversal: List<PresetItem> = listOf(
        stock(
            id = "film_velvia_50",
            name = "Fujifilm Velvia 50",
            category = "Slide Film",
            description = "Extreme landscape saturation, deep velvety blacks, vivid greens and reds.",
            accent = 0xFF059669,
            params = mapOf(
                "fx_film_stock" to 4f, "tone_contrast" to 0.30f, "tone_blacks" to -0.16f,
                "col_saturation" to 1.32f, "col_vibrance" to 0.28f, "det_clarity" to 0.20f,
                "fx_grain_amount" to 0.06f, "fx_grain_size" to 0.75f
            )
        ),
        stock(
            id = "film_provia_100f",
            name = "Fujifilm Provia 100F",
            category = "Slide Film",
            description = "Neutral slide color accuracy with crisp micro-contrast and clean blues.",
            accent = 0xFF06B6D4,
            params = mapOf(
                "tone_contrast" to 0.16f, "tone_highlights" to -0.14f, "col_saturation" to 1.08f,
                "det_clarity" to 0.16f, "det_sharpen" to 0.24f, "fx_grain_amount" to 0.06f
            )
        ),
        stock(
            id = "film_astia_100f",
            name = "Fujifilm Astia 100F",
            category = "Slide Film",
            description = "Soft portrait slide contrast preserving delicate highlight gradations.",
            accent = 0xFFF472B6,
            params = mapOf(
                "wb_skin_protect" to 0.75f, "tone_contrast" to 0.06f, "tone_highlights" to -0.22f,
                "tone_shadows" to 0.12f, "col_saturation" to 1.02f, "fx_grain_amount" to 0.05f
            )
        ),
        stock(
            id = "film_ektachrome_e100",
            name = "Kodak Ektachrome E100",
            category = "Slide Film",
            description = "Cool crisp highlights, clean neutral whites, and vivid sapphire blues.",
            accent = 0xFF60A5FA,
            params = mapOf(
                "wb_warmth_preview" to -0.10f, "tone_contrast" to 0.20f, "tone_whites" to 0.10f,
                "col_saturation" to 1.16f, "det_clarity" to 0.14f, "fx_grain_amount" to 0.06f
            ),
            hsl = hslMix(5 to HslChannel(hue = -4f, saturation = 0.22f, luminance = -0.04f))
        ),
        stock(
            id = "film_kodachrome_64",
            name = "Kodachrome 64",
            category = "Slide Film",
            description = "Archival rich reds, warm deep shadows, timeless high-contrast slide character.",
            accent = 0xFFDC2626,
            params = mapOf(
                "wb_warmth_preview" to 0.14f, "tone_contrast" to 0.26f, "tone_blacks" to -0.12f,
                "col_saturation" to 1.14f, "col_split_shadow_hue" to 32f, "col_split_shadow_sat" to 0.14f,
                "fx_grain_amount" to 0.10f, "fx_vignette" to -0.18f
            ),
            hsl = hslMix(0 to HslChannel(hue = -6f, saturation = 0.30f, luminance = -0.08f))
        ),
        stock(
            id = "film_kodachrome_200",
            name = "Kodachrome 200",
            category = "Slide Film",
            description = "Grittier archival warmth with deeper contrast and coarser vintage grain.",
            accent = 0xFFB45309,
            params = mapOf(
                "wb_warmth_preview" to 0.18f, "tone_contrast" to 0.28f, "tone_blacks" to -0.10f,
                "col_saturation" to 1.08f, "fx_grain_amount" to 0.24f, "fx_grain_size" to 1.4f,
                "fx_vignette" to -0.22f
            )
        ),
        stock(
            id = "film_lomo_xpro",
            name = "Lomo Cross-Process X-Pro",
            category = "Slide Film",
            description = "Experimental yellow-green midtones and deep cyan-blue shadow shift.",
            accent = 0xFFA3E635,
            params = mapOf(
                "wb_tint" to -0.24f, "tone_contrast" to 0.32f, "col_saturation" to 1.26f,
                "col_split_shadow_hue" to 192f, "col_split_shadow_sat" to 0.30f,
                "col_split_highlight_hue" to 64f, "col_split_highlight_sat" to 0.28f,
                "fx_vignette" to -0.34f, "fx_grain_amount" to 0.22f
            )
        ),
        stock(
            id = "film_agfa_vista_200",
            name = "Agfa Vista 200",
            category = "Slide Film",
            description = "Punchy warm reds and nostalgic European contrast.",
            accent = 0xFFF87171,
            params = mapOf(
                "wb_warmth_preview" to 0.12f, "tone_contrast" to 0.18f, "col_saturation" to 1.18f,
                "fx_grain_amount" to 0.18f, "fx_grain_size" to 1.2f
            ),
            hsl = hslMix(0 to HslChannel(hue = -4f, saturation = 0.24f, luminance = 0f))
        )
    )

    val blackAndWhite: List<PresetItem> = listOf(
        stock(
            id = "film_trix_400",
            name = "Kodak Tri-X 400",
            category = "B&W Film",
            description = "Classic gritty photojournalism contrast with bold silver-halide grain.",
            accent = 0xFFE2E8F0,
            params = mapOf(
                "fx_film_stock" to 3f, "col_mono_mix" to 1f, "tone_contrast" to 0.36f,
                "tone_blacks" to -0.14f, "det_clarity" to 0.28f, "fx_grain_amount" to 0.36f,
                "fx_grain_size" to 1.45f
            )
        ),
        stock(
            id = "film_tmax_100",
            name = "Kodak T-Max 100",
            category = "B&W Film",
            description = "Ultra-fine T-grain monochrome with smooth silky midtone transitions.",
            accent = 0xFFCBD5E1,
            params = mapOf(
                "col_mono_mix" to 1f, "tone_contrast" to 0.18f, "det_sharpen" to 0.26f,
                "fx_grain_amount" to 0.08f, "fx_grain_size" to 0.75f
            )
        ),
        stock(
            id = "film_tmax_3200",
            name = "Kodak T-Max 3200",
            category = "B&W Film",
            description = "Heavy expressive low-light grain with dramatic pushed shadow contrast.",
            accent = 0xFF94A3B8,
            params = mapOf(
                "col_mono_mix" to 1f, "tone_contrast" to 0.30f, "tone_fade" to 0.08f,
                "fx_grain_amount" to 0.62f, "fx_grain_size" to 2.1f, "fx_vignette" to -0.24f
            )
        ),
        stock(
            id = "film_ilford_hp5_400",
            name = "Ilford HP5 Plus 400",
            category = "B&W Film",
            description = "Wide gray latitude and forgiving lifted shadows for versatile documentary work.",
            accent = 0xFFD1D5DB,
            params = mapOf(
                "col_mono_mix" to 1f, "tone_contrast" to 0.08f, "tone_shadows" to 0.20f,
                "tone_fade" to 0.10f, "fx_grain_amount" to 0.30f, "fx_grain_size" to 1.35f
            )
        ),
        stock(
            id = "film_ilford_delta_100",
            name = "Ilford Delta 100",
            category = "B&W Film",
            description = "Sharp modern core-shell grain with clean tonal separation.",
            accent = 0xFFE5E7EB,
            params = mapOf(
                "col_mono_mix" to 1f, "tone_contrast" to 0.22f, "det_clarity" to 0.22f,
                "det_sharpen" to 0.30f, "fx_grain_amount" to 0.09f, "fx_grain_size" to 0.8f
            )
        ),
        stock(
            id = "film_ilford_delta_3200",
            name = "Ilford Delta 3200",
            category = "B&W Film",
            description = "Atmospheric moody high-speed grain with soft matte shadows.",
            accent = 0xFF6B7280,
            params = mapOf(
                "col_mono_mix" to 1f, "tone_contrast" to 0.16f, "tone_fade" to 0.14f,
                "fx_grain_amount" to 0.58f, "fx_grain_size" to 2.2f
            )
        ),
        stock(
            id = "film_ilford_fp4_125",
            name = "Ilford FP4 Plus 125",
            category = "B&W Film",
            description = "Rich creamy midtones with gentle highlights and fine classic texture.",
            accent = 0xFFF3F4F6,
            params = mapOf(
                "col_mono_mix" to 1f, "tone_contrast" to 0.14f, "tone_highlights" to -0.18f,
                "tone_midtones" to 0.08f, "fx_grain_amount" to 0.14f, "fx_grain_size" to 0.95f
            )
        ),
        stock(
            id = "film_acros_ii_100",
            name = "Fujifilm Neopan Acros II",
            category = "B&W Film",
            description = "Deepest obsidian blacks, crisp architectural sharpness, near-zero grain.",
            accent = 0xFFFFFFFF,
            params = mapOf(
                "col_mono_mix" to 1f, "tone_contrast" to 0.34f, "tone_blacks" to -0.22f,
                "tone_whites" to 0.14f, "det_sharpen" to 0.32f, "fx_grain_amount" to 0.04f
            )
        ),
        stock(
            id = "film_agfa_apx_400",
            name = "Agfa APX 400",
            category = "B&W Film",
            description = "Vintage European contrast with slightly warm charcoal blacks.",
            accent = 0xFFA8A29E,
            params = mapOf(
                "col_mono_mix" to 0.94f, "wb_warmth_preview" to 0.08f, "tone_contrast" to 0.24f,
                "tone_fade" to 0.07f, "fx_grain_amount" to 0.28f, "fx_grain_size" to 1.35f
            )
        ),
        stock(
            id = "film_cinestill_bwxx",
            name = "CineStill BwXX Double-X",
            category = "B&W Film",
            description = "Classic Hollywood cinema monochrome with dramatic highlights and smooth rolloff.",
            accent = 0xFFCBD5E1,
            params = mapOf(
                "fx_film_stock" to 3f, "col_mono_mix" to 1f, "tone_contrast" to 0.28f,
                "tone_rolloff" to 0.72f, "tone_fade" to 0.06f, "fx_halation" to 0.14f,
                "fx_grain_amount" to 0.24f, "fx_grain_size" to 1.25f
            )
        )
    )

    val instantAndSpecialty: List<PresetItem> = listOf(
        stock(
            id = "film_polaroid_sx70",
            name = "Polaroid SX-70",
            category = "Instant",
            description = "Warm cream highlights, faded cyan-teal shadows, dreamy instant softness.",
            accent = 0xFF67E8F9,
            params = mapOf(
                "wb_warmth_preview" to 0.16f, "tone_contrast" to -0.10f, "tone_fade" to 0.16f,
                "col_split_shadow_hue" to 186f, "col_split_shadow_sat" to 0.22f,
                "fx_glow" to 0.26f, "fx_vignette" to -0.26f, "fx_grain_amount" to 0.18f
            )
        ),
        stock(
            id = "film_polaroid_600",
            name = "Polaroid 600",
            category = "Instant",
            description = "Slight magenta-green shift with lifted blacks and vintage instant glow.",
            accent = 0xFFC084FC,
            params = mapOf(
                "wb_tint" to 0.10f, "tone_fade" to 0.14f, "tone_contrast" to 0.06f,
                "col_saturation" to 0.90f, "fx_bloom" to 0.18f, "fx_vignette" to -0.28f,
                "fx_grain_amount" to 0.20f
            )
        ),
        stock(
            id = "film_instax_mini",
            name = "Fujifilm Instax Mini",
            category = "Instant",
            description = "Crisp cool highlights with punchy snapshot contrast and light matte lift.",
            accent = 0xFF93C5FD,
            params = mapOf(
                "wb_warmth_preview" to -0.10f, "tone_contrast" to 0.22f, "tone_whites" to 0.12f,
                "tone_fade" to 0.10f, "col_saturation" to 1.04f, "fx_grain_amount" to 0.10f
            )
        ),
        stock(
            id = "film_lomochrome_purple",
            name = "LomoChrome Purple",
            category = "Instant",
            description = "Surreal specialty shift turning lush greens toward vivid violet and purple.",
            accent = 0xFFA855F7,
            params = mapOf(
                "tone_contrast" to 0.18f, "col_saturation" to 1.12f, "wb_tint" to 0.18f,
                "fx_grain_amount" to 0.24f, "fx_vignette" to -0.22f
            ),
            hsl = hslMix(
                3 to HslChannel(hue = -30f, saturation = 0.45f, luminance = -0.10f),
                2 to HslChannel(hue = -24f, saturation = 0.25f, luminance = 0f),
                6 to HslChannel(hue = 12f, saturation = 0.40f, luminance = 0.06f)
            )
        ),
        stock(
            id = "film_lomochrome_metropolis",
            name = "LomoChrome Metropolis",
            category = "Instant",
            description = "Desaturated olive-teal urban shadows with muted graphic highlights.",
            accent = 0xFF84CC16,
            params = mapOf(
                "wb_tint" to -0.16f, "tone_contrast" to 0.26f, "tone_fade" to 0.10f,
                "col_saturation" to 0.62f, "col_split_shadow_hue" to 165f, "col_split_shadow_sat" to 0.18f,
                "fx_grain_amount" to 0.26f, "fx_vignette" to -0.24f
            )
        ),
        stock(
            id = "film_kodak_aerochrome",
            name = "Kodak Aerochrome IR",
            category = "Instant",
            description = "False-color infrared simulation shifting foliage toward dramatic crimson red.",
            accent = 0xFFF43F5E,
            params = mapOf(
                "wb_warmth_preview" to 0.18f, "wb_tint" to 0.24f, "tone_contrast" to 0.24f,
                "col_saturation" to 1.24f, "col_red_cyan" to 0.36f,
                "col_split_highlight_hue" to 352f, "col_split_highlight_sat" to 0.28f,
                "fx_grain_amount" to 0.18f
            ),
            hsl = hslMix(
                3 to HslChannel(hue = -30f, saturation = 0.40f, luminance = 0.12f),
                0 to HslChannel(hue = -6f, saturation = 0.45f, luminance = 0.08f)
            )
        ),
        stock(
            id = "film_wet_plate",
            name = "Wet Plate Collodion",
            category = "Instant",
            description = "Antique orthochromatic monochrome with heavy dark edges and aged texture.",
            accent = 0xFF78716C,
            params = mapOf(
                "col_mono_mix" to 0.90f, "wb_warmth_preview" to -0.12f, "tone_contrast" to 0.32f,
                "tone_fade" to 0.14f, "fx_vignette" to -0.68f, "fx_vignette_feather" to 0.35f,
                "fx_grain_amount" to 0.46f, "fx_grain_size" to 1.85f, "fx_light_leak" to 0.18f
            )
        )
    )

    val all: List<PresetItem> = colorNegative + slideReversal + blackAndWhite + instantAndSpecialty
}
