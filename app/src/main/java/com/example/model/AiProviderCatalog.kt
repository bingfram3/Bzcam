package com.example.model

import androidx.compose.runtime.Immutable

@Immutable
data class SuggestedAiModel(
    val id: String,
    val label: String,
    val visionCapable: Boolean
)

@Immutable
data class AiProviderPreset(
    val id: String,
    val displayName: String,
    val baseUrl: String,
    val protocol: AiApiProtocol,
    val defaultModel: String,
    val defaultVision: Boolean,
    val keyHint: String,
    val supportsModelList: Boolean = true,
    val suggestedModels: List<SuggestedAiModel> = emptyList()
)

object AiProviderCatalog {
    val presets: List<AiProviderPreset> = listOf(
        AiProviderPreset(
            id = "openrouter",
            displayName = "OpenRouter",
            baseUrl = "https://openrouter.ai/api/v1",
            protocol = AiApiProtocol.OPENAI_COMPATIBLE,
            defaultModel = "google/gemini-2.5-flash",
            defaultVision = true,
            keyHint = "sk-or-v1-...",
            suggestedModels = listOf(
                SuggestedAiModel("google/gemini-2.5-flash", "Gemini 2.5 Flash", true),
                SuggestedAiModel("anthropic/claude-3.5-sonnet", "Claude 3.5 Sonnet", true),
                SuggestedAiModel("openai/gpt-4o-mini", "GPT-4o mini", true),
                SuggestedAiModel("qwen/qwen2.5-vl-72b-instruct:free", "Qwen 2.5 VL (Free)", true),
                SuggestedAiModel("deepseek/deepseek-chat-v3-0324:free", "DeepSeek V3 (Free)", false),
                SuggestedAiModel("meta-llama/llama-4-scout:free", "Llama 4 Scout (Free)", true)
            )
        ),
        AiProviderPreset(
            id = "openai",
            displayName = "OpenAI",
            baseUrl = "https://api.openai.com/v1",
            protocol = AiApiProtocol.OPENAI_COMPATIBLE,
            defaultModel = "gpt-4o-mini",
            defaultVision = true,
            keyHint = "sk-...",
            suggestedModels = listOf(
                SuggestedAiModel("gpt-4o-mini", "GPT-4o mini", true),
                SuggestedAiModel("gpt-4o", "GPT-4o", true),
                SuggestedAiModel("gpt-4.1-mini", "GPT-4.1 mini", true)
            )
        ),
        AiProviderPreset(
            id = "anthropic",
            displayName = "Anthropic",
            baseUrl = "https://api.anthropic.com/v1",
            protocol = AiApiProtocol.ANTHROPIC_MESSAGES,
            defaultModel = "claude-3-5-sonnet-latest",
            defaultVision = true,
            keyHint = "sk-ant-...",
            supportsModelList = false,
            suggestedModels = listOf(
                SuggestedAiModel("claude-3-5-sonnet-latest", "Claude 3.5 Sonnet", true),
                SuggestedAiModel("claude-3-5-haiku-latest", "Claude 3.5 Haiku", true),
                SuggestedAiModel("claude-sonnet-4-20250514", "Claude Sonnet 4", true)
            )
        ),
        AiProviderPreset(
            id = "groq",
            displayName = "Groq",
            baseUrl = "https://api.groq.com/openai/v1",
            protocol = AiApiProtocol.OPENAI_COMPATIBLE,
            defaultModel = "meta-llama/llama-4-scout-17b-16e-instruct",
            defaultVision = true,
            keyHint = "gsk_...",
            suggestedModels = listOf(
                SuggestedAiModel("meta-llama/llama-4-scout-17b-16e-instruct", "Llama 4 Scout", true),
                SuggestedAiModel("llama-3.3-70b-versatile", "Llama 3.3 70B", false)
            )
        ),
        AiProviderPreset(
            id = "gemini_api",
            displayName = "Gemini API",
            baseUrl = "https://generativelanguage.googleapis.com/v1beta/openai",
            protocol = AiApiProtocol.OPENAI_COMPATIBLE,
            defaultModel = "gemini-2.5-flash",
            defaultVision = true,
            keyHint = "AIza...",
            suggestedModels = listOf(
                SuggestedAiModel("gemini-2.5-flash", "Gemini 2.5 Flash", true),
                SuggestedAiModel("gemini-2.5-pro", "Gemini 2.5 Pro", true)
            )
        ),
        AiProviderPreset(
            id = "deepseek",
            displayName = "DeepSeek",
            baseUrl = "https://api.deepseek.com/v1",
            protocol = AiApiProtocol.OPENAI_COMPATIBLE,
            defaultModel = "deepseek-chat",
            defaultVision = false,
            keyHint = "sk-...",
            suggestedModels = listOf(
                SuggestedAiModel("deepseek-chat", "DeepSeek V3", false),
                SuggestedAiModel("deepseek-reasoner", "DeepSeek R1", false)
            )
        ),
        AiProviderPreset(
            id = "mistral",
            displayName = "Mistral",
            baseUrl = "https://api.mistral.ai/v1",
            protocol = AiApiProtocol.OPENAI_COMPATIBLE,
            defaultModel = "pixtral-12b-2409",
            defaultVision = true,
            keyHint = "Mistral API key",
            suggestedModels = listOf(
                SuggestedAiModel("pixtral-12b-2409", "Pixtral 12B", true),
                SuggestedAiModel("mistral-small-latest", "Mistral Small", true)
            )
        ),
        AiProviderPreset(
            id = "xai",
            displayName = "xAI Grok",
            baseUrl = "https://api.x.ai/v1",
            protocol = AiApiProtocol.OPENAI_COMPATIBLE,
            defaultModel = "grok-2-vision-1212",
            defaultVision = true,
            keyHint = "xai-...",
            suggestedModels = listOf(
                SuggestedAiModel("grok-2-vision-1212", "Grok 2 Vision", true),
                SuggestedAiModel("grok-3-mini", "Grok 3 mini", false)
            )
        ),
        AiProviderPreset(
            id = "together",
            displayName = "Together AI",
            baseUrl = "https://api.together.xyz/v1",
            protocol = AiApiProtocol.OPENAI_COMPATIBLE,
            defaultModel = "meta-llama/Llama-Vision-Free",
            defaultVision = true,
            keyHint = "Together API key",
            suggestedModels = listOf(
                SuggestedAiModel("meta-llama/Llama-Vision-Free", "Llama Vision Free", true),
                SuggestedAiModel("Qwen/Qwen2.5-VL-72B-Instruct", "Qwen 2.5 VL 72B", true)
            )
        ),
        AiProviderPreset(
            id = "fireworks",
            displayName = "Fireworks",
            baseUrl = "https://api.fireworks.ai/inference/v1",
            protocol = AiApiProtocol.OPENAI_COMPATIBLE,
            defaultModel = "accounts/fireworks/models/llama-v3p2-11b-vision-instruct",
            defaultVision = true,
            keyHint = "fw_...",
            suggestedModels = listOf(
                SuggestedAiModel("accounts/fireworks/models/llama-v3p2-11b-vision-instruct", "Llama 3.2 11B VL", true),
                SuggestedAiModel("accounts/fireworks/models/deepseek-v3", "DeepSeek V3", false)
            )
        ),
        AiProviderPreset(
            id = "custom",
            displayName = "Custom URL",
            baseUrl = "",
            protocol = AiApiProtocol.OPENAI_COMPATIBLE,
            defaultModel = "",
            defaultVision = true,
            keyHint = "Provider API key",
            supportsModelList = true,
            suggestedModels = emptyList()
        )
    )

    fun byId(id: String): AiProviderPreset? = presets.firstOrNull { it.id == id }

    fun inferProviderId(baseUrl: String): String {
        val lower = baseUrl.lowercase()
        return when {
            "openrouter.ai" in lower -> "openrouter"
            "api.openai.com" in lower -> "openai"
            "api.anthropic.com" in lower -> "anthropic"
            "api.groq.com" in lower -> "groq"
            "generativelanguage.googleapis.com" in lower -> "gemini_api"
            "api.deepseek.com" in lower -> "deepseek"
            "api.mistral.ai" in lower -> "mistral"
            "api.x.ai" in lower -> "xai"
            "api.together.xyz" in lower -> "together"
            "api.fireworks.ai" in lower -> "fireworks"
            else -> "custom"
        }
    }
}
