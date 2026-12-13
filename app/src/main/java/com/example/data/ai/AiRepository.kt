package com.example.data.ai

import com.example.model.RefinementStyle
import com.example.model.SculptMessage
import com.example.model.SculptedPromptResult
import com.example.model.TargetAiPlatform

/**
 * Single AI abstraction boundary for all prompt-sculpting conversations and prompt synthesis.
 * Currently backed by [SampleStudioAiRepository] because Firebase setup was declined;
 * can be swapped cleanly for a Firebase AI Logic implementation once Firebase is enabled.
 */
interface AiRepository {
    val isLiveAiEnabled: Boolean

    suspend fun generateOpeningMessage(
        platform: TargetAiPlatform,
        initialGoal: String? = null
    ): SculptMessage

    suspend fun generateFollowUpMessage(
        platform: TargetAiPlatform,
        conversation: List<SculptMessage>,
        userTurnCount: Int
    ): SculptMessage

    suspend fun forgeMasterPrompt(
        platform: TargetAiPlatform,
        conversation: List<SculptMessage>,
        refinements: List<RefinementStyle> = emptyList()
    ): SculptedPromptResult

    suspend fun adaptPromptToPlatform(
        existingResult: SculptedPromptResult,
        newPlatform: TargetAiPlatform,
        conversation: List<SculptMessage>
    ): SculptedPromptResult
}
