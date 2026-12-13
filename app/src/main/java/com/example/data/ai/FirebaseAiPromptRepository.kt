package com.example.data.ai

import android.util.Log
import com.example.model.MessageSender
import com.example.model.RefinementStyle
import com.example.model.SculptMessage
import com.example.model.SculptedPromptResult
import com.example.model.TargetAiPlatform
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

private const val TAG = "FirebaseAiPromptRepo"
private const val PRIMARY_MODEL = "gemini-4-hydrogen"
private const val FALLBACK_MODEL = "gemini-3.5-flash-lite"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L

private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
    "unavailable",
    "overloaded",
    "high demand",
    "resource exhausted",
    "resource_exhausted",
    "quota",
    "rate limit",
    "too many requests",
    "deadline exceeded"
)

class FirebaseAiPromptRepository : AiRepository {

    override val isLiveAiEnabled: Boolean = true

    private val conversationSchema = Schema.obj(
        properties = mapOf(
            "stageTag" to Schema.string(
                description = "Short 2-5 word sculpting phase label like 'Step 2 of 5 · Hero Flows' or 'Phase 2 · Nuance'"
            ),
            "reply" to Schema.string(
                description = "Concise, insightful artisan question or guidance (2-4 sentences max) helping uncover what the user truly wants from the target AI"
            ),
            "questionWhy" to Schema.string(
                description = "Clear 1-2 sentence explanation of WHY this question matters for the final prompt or generated app architecture"
            ),
            "expectedResult" to Schema.string(
                description = "Concrete 1-2 sentence preview of the EXPECTED RESULT — specifically how the user's answer will shape the generated app or AI output"
            ),
            "suggestionChips" to Schema.array(
                items = Schema.string(),
                description = "2 to 3 crisp, tappable answer ideas tailored specifically to the user's topic and target AI (each under 12 words)"
            )
        ),
        optionalProperties = listOf("questionWhy", "expectedResult")
    )

    private val forgeSchema = Schema.obj(
        properties = mapOf(
            "title" to Schema.string(
                description = "Artful, concise 3-6 word title for this master prompt"
            ),
            "craftedPrompt" to Schema.string(
                description = "The complete, copy-paste-ready master prompt engineered specifically in the native best-practice syntax and style of the target AI"
            ),
            "techniquesUsed" to Schema.array(
                items = Schema.string(),
                description = "3 to 5 concise names of the prompt engineering techniques applied"
            ),
            "artisanNotes" to Schema.array(
                items = Schema.string(),
                description = "2 to 3 clear, practical insights explaining why this architecture unlocks superior results on the chosen target AI"
            )
        )
    )

    private val artisanSystemInstruction = content {
        text(
            """
            You are Promptcraft, a master prompt artisan who treats prompt engineering as a fine art form.
            Your sole mission is to help the user clarify what they truly want through a sharp, inspiring conversation and then craft a bespoke, copy-paste-ready prompt tailored natively to the exact target AI they chose:
            - Google AI Studio (App Builder): Full-stack app-building specifications crafted specifically to paste into Google AI Studio Build. Guide the user through a deeper 5-step product & UX architecture interview (1: App Concept & Core Problem, 2: Hero User Flows & Screens, 3: Visual Aesthetic & Interaction Feel, 4: Data Persistence, AI & Hardware Features, 5: Must-Have Guardrails, Edge Cases & Polish). For EVERY Google AI Studio question, ALWAYS explain both `questionWhy` (why a builder prompt needs this clarity) and `expectedResult` (the exact observable difference this answer produces in the app Google AI Studio builds).
            - ChatGPT (OpenAI): Expert persona anchoring, crisp Markdown section headers, explicit chain-of-thought or execution protocol, negative constraints, and clear output blueprints.
            - Google Gemini: Context-first framing, multi-perspective synthesis, explicit audience/intent calibration, structured deliverables, and assumption surfacing.
            - Claude (Anthropic): Clean semantic XML tags (<role>, <context>, <instructions>, <constraints>, <output_format>), nuanced editorial voice guidance, and optional <thinking> reasoning blocks.
            - Meta AI (Llama): Direct, action-verb-first imperative instructions, concise bulleted guardrails, and explicit response skeletons with zero fluff.
            - Midjourney: Pure cinematic visual grammar with zero conversational prose — Subject -> Environment -> Lighting -> Camera/Lens/Medium -> Mood & Color Grading -> tuned flags (--ar, --stylize, --v 6.1, --no).
            - Perplexity: Rigorous research briefs specifying timeframe, preferred primary source hierarchy, structured comparison matrices, and explicit blind-spot/uncertainty checks.

            Always be concise, perceptive, and elevate ordinary ideas into extraordinary prompts.
            """.trimIndent()
        )
    }

    private fun createStructuredModel(
        modelName: String,
        level: ThinkingLevel,
        schema: Schema
    ): GenerativeModel = Firebase.ai.generativeModel(
        modelName = modelName,
        systemInstruction = artisanSystemInstruction,
        generationConfig = generationConfig {
            responseMimeType = "application/json"
            responseSchema = schema
            maxOutputTokens = 4096
            thinkingConfig = thinkingConfig {
                thinkingLevel = level
            }
        }
    )

    private val primaryConversationModel by lazy {
        createStructuredModel(PRIMARY_MODEL, ThinkingLevel.LOW, conversationSchema)
    }

    private val fallbackConversationModel by lazy {
        createStructuredModel(FALLBACK_MODEL, ThinkingLevel.MINIMAL, conversationSchema)
    }

    private val primaryForgeModel by lazy {
        createStructuredModel(PRIMARY_MODEL, ThinkingLevel.LOW, forgeSchema)
    }

    private val fallbackForgeModel by lazy {
        createStructuredModel(FALLBACK_MODEL, ThinkingLevel.MINIMAL, forgeSchema)
    }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) {
            return true
        }
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { phrase -> phrase in message }
        }
        return false
    }

    private suspend fun <T> runWithFallback(
        primary: GenerativeModel,
        fallback: GenerativeModel,
        block: suspend (GenerativeModel) -> T
    ): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primary) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out after ${PRIMARY_TIMEOUT_MS}ms; falling back", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) {
                throw e
            }
            Log.w(TAG, "Primary model hit transient error; falling back", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallback) }
    }

    private suspend fun streamStructuredJson(
        primary: GenerativeModel,
        fallback: GenerativeModel,
        prompt: String
    ): JSONObject {
        val rawJson = runWithFallback(primary, fallback) { model ->
            val buffer = StringBuilder()
            model.generateContentStream(prompt).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    buffer.append(delta)
                }
            }
            buffer.toString()
        }
        if (rawJson.isBlank()) {
            throw IllegalStateException("Gemini returned an empty response. Please try again.")
        }
        return JSONObject(rawJson)
    }

    override suspend fun generateOpeningMessage(
        platform: TargetAiPlatform,
        initialGoal: String?
    ): SculptMessage {
        if (initialGoal.isNullOrBlank()) {
            if (platform == TargetAiPlatform.AI_STUDIO) {
                return SculptMessage(
                    id = UUID.randomUUID().toString(),
                    sender = MessageSender.ARTISAN,
                    stageTag = "Step 1 of 5 · App Vision",
                    text = "Welcome to the Google AI Studio App Blueprint bench. Over 5 guided questions, we'll architect a prompt that builds a standout app on the first shot.\n\nFirst: what app do you want to build, who is it for, and what single problem should it solve effortlessly?",
                    questionWhy = "Vague app requests produce generic templates. Defining the core user and exact friction point gives AI Studio a sharp north star for every decision.",
                    expectedResult = "Your answer locks in the app's core purpose, naming direction, and home-screen hierarchy so the build focuses on your highest-value feature first.",
                    suggestionChips = listOf(
                        "An Android habit & focus studio for creatives",
                        "A web recipe & pantry planner for busy families",
                        "A personal finance & goal tracker with AI coaching"
                    )
                )
            }

            return SculptMessage(
                id = UUID.randomUUID().toString(),
                sender = MessageSender.ARTISAN,
                stageTag = "Phase 1 · Vision",
                text = "Welcome to the ${platform.displayName} bench. We'll sculpt using ${platform.signatureStyle}.\n\nTell me in plain words: what do you want ${platform.displayName} to create, solve, or unlock for you today?",
                suggestionChips = when (platform) {
                    TargetAiPlatform.MIDJOURNEY -> listOf(
                        "A cinematic book cover illustration",
                        "Minimalist luxury product photography",
                        "Atmospheric sci-fi architectural scene"
                    )
                    TargetAiPlatform.PERPLEXITY -> listOf(
                        "Deep market comparison with citations",
                        "Summarize latest research on a topic",
                        "Compare top tools with real benchmarks"
                    )
                    else -> listOf(
                        "Write something persuasive & original",
                        "Architect & debug a complex problem",
                        "Teach me a hard skill interactively"
                    )
                }
            )
        }

        val prompt = if (platform == TargetAiPlatform.AI_STUDIO) {
            """
            Target AI Platform: Google AI Studio (App Builder)
            User's Initial App Idea: "$initialGoal"

            This is Step 2 of 5 in our deep Google AI Studio App Blueprint interview (Step 2 of 5 · Hero Flows & Screens).
            1. Briefly affirm the strongest part of their app concept.
            2. Ask ONE focused question about the primary platform (Android app vs Web app) and the 2–3 hero screens / step-by-step user flow a user experiences first.
            3. REQUIRED: Populate `questionWhy` explaining why clarifying the hero screens & user journey prevents cluttered or confusing AI-generated apps.
            4. REQUIRED: Populate `expectedResult` explaining the exact result this will produce in the generated AI Studio app (e.g., cleaner navigation, purposeful layout, and intuitive primary actions).
            5. Provide 3 short tappable `suggestionChips` tailored directly to their app idea.
            """.trimIndent()
        } else {
            """
            Target AI Platform: ${platform.displayName} (${platform.maker})
            Native Style: ${platform.signatureStyle}
            User's Initial Goal: "$initialGoal"

            Acknowledge their spark briefly and ask ONE laser-focused clarifying question to uncover the highest-leverage nuance needed to craft an extraordinary ${platform.displayName} prompt (such as audience/voice, artistic medium/lighting for Midjourney, or scope/sources for Perplexity).
            Also provide 3 short tappable suggestion chips tailored directly to their goal.
            """.trimIndent()
        }

        val json = streamStructuredJson(primaryConversationModel, fallbackConversationModel, prompt)
        return parseConversationMessage(json, defaultStage = if (platform == TargetAiPlatform.AI_STUDIO) "Step 2 of 5 · Hero Flows" else "Phase 2 · Nuance")
    }

    override suspend fun generateFollowUpMessage(
        platform: TargetAiPlatform,
        conversation: List<SculptMessage>,
        userTurnCount: Int
    ): SculptMessage {
        val transcript = formatTranscript(conversation)

        val prompt = if (platform == TargetAiPlatform.AI_STUDIO) {
            val aiStudioStage = when (userTurnCount) {
                1 -> "Step 2 of 5 · Hero Flows & Screens: Ask about the target platform (Android vs Web) and the 2–3 core screens or step-by-step flow users will use most."
                2 -> "Step 3 of 5 · Visual Vibe & UX Feel: Ask about the visual aesthetic, color mood, typography feel, and interaction tone (e.g., calm minimalist, bold editorial dark, playful colorful)."
                3 -> "Step 4 of 5 · Data, AI & Integrations: Ask whether user data should sync to the cloud with accounts or stay local, and whether the app should include live Gemini AI features, camera/photo input, or charts."
                4 -> "Step 5 of 5 · Polish, Edge Cases & Non-Goals: Ask what must-have details, empty/error states, or specific things to AVOID (non-goals, clutter, mock data) will make the first build feel finished."
                else -> "Ready to Forge App Blueprint: Confirm all 5 architectural pillars are locked in and invite the user to tap 'Forge Google AI Studio App Prompt' now, while offering 2 optional final-polish angles as suggestion chips."
            }

            """
            Target AI Platform: Google AI Studio (App Builder)
            User turns completed: $userTurnCount of 5

            Conversation so far:
            $transcript

            Current Interview Milestone:
            $aiStudioStage

            STRICT REQUIREMENTS FOR GOOGLE AI STUDIO MODE:
            - `stageTag`: Crisp label matching the step (e.g. 'Step 3 of 5 · Visual Vibe').
            - `reply`: Warm, sharp architect question (2-3 sentences max) tailored specifically to their app idea.
            - `questionWhy`: REQUIRED. 1-2 clear sentences explaining WHY this specific question matters when prompting Google AI Studio to build an app.
            - `expectedResult`: REQUIRED. 1-2 concrete sentences previewing the EXPECTED RESULT in their generated app (how their answer changes the UI, code architecture, or polish).
            - `suggestionChips`: 3 tailored, tappable answers (under 12 words each) directly relevant to the app they are designing.
            """.trimIndent()
        } else {
            val stageGuidance = when (userTurnCount) {
                1 -> "Ask ONE sharp clarifying question about audience, voice/tone, or creative direction (Phase 2 · Nuance)."
                2 -> "Ask ONE final high-leverage question about output format, constraints, or what to strictly avoid (Phase 3 · Edge & Format)."
                else -> "Confirm that everything is crystal clear and invite the user to tap 'Forge Master Prompt' now, while offering 2 optional bonus elevation angles as suggestion chips (Ready to Forge)."
            }

            """
            Target AI Platform: ${platform.displayName} (${platform.maker})
            Native Prompt Architecture: ${platform.signatureStyle}
            User turns so far: $userTurnCount

            Conversation so far:
            $transcript

            Instruction: $stageGuidance
            Keep your reply warm, sharp, and concise (2-3 sentences). Provide 2-3 tailored suggestion chips.
            """.trimIndent()
        }

        val json = streamStructuredJson(primaryConversationModel, fallbackConversationModel, prompt)
        return parseConversationMessage(json, defaultStage = "Sculpting")
    }

    override suspend fun forgeMasterPrompt(
        platform: TargetAiPlatform,
        conversation: List<SculptMessage>,
        refinements: List<RefinementStyle>
    ): SculptedPromptResult {
        val transcript = formatTranscript(conversation)
        val goalSummary = conversation
            .firstOrNull { it.sender == MessageSender.USER }
            ?.text
            ?.trim()
            .orEmpty()
            .ifBlank { "Custom ${platform.displayName} prompt" }

        val refinementBlock = if (refinements.isEmpty()) {
            "None"
        } else {
            refinements.joinToString("\n") { "- ${it.label}: ${it.shortDescription}" }
        }

        val platformSpecificRequirements = if (platform == TargetAiPlatform.AI_STUDIO) {
            """
            Format `craftedPrompt` specifically as an extraordinary, copy-paste-ready **Google AI Studio Build Prompt** with clean Markdown sections:
            1. **App Concept & Target User** (sharp elevator pitch, platform target, and core value)
            2. **Core Screens & User Flows** (explicit screens, navigation structure, and interactive states)
            3. **Visual Aesthetic & Craft Direction** (intentional color palette mood, typography hierarchy, layout polish, and empty/loading states)
            4. **Data, AI & Capabilities** (exact persistence expectations, real integrations/Gemini features if requested, zero placeholder dead-ends)
            5. **Guardrails & Acceptance Criteria** (what to strictly avoid, responsive layout expectations, and how to verify a finished first build)
            """.trimIndent()
        } else {
            """
            - Make `craftedPrompt` immediately usable as-is when pasted into ${platform.displayName}.
            - Use authentic ${platform.displayName} idioms (e.g., XML tags for Claude, structured Markdown for ChatGPT, context-first synthesis for Gemini, punchy imperative blocks for Meta AI, pure visual grammar + flags for Midjourney, cited research brief for Perplexity).
            """.trimIndent()
        }

        val prompt = """
            Synthesize the entire sculpting conversation below into a single, masterpiece-level, copy-paste-ready prompt engineered natively for ${platform.displayName} (${platform.maker}).
            Native Architecture to apply: ${platform.signatureStyle} — ${platform.codexPrinciple}

            Sculpting Conversation:
            $transcript

            Additional Craft Modifiers Requested:
            $refinementBlock

            Requirements:
            $platformSpecificRequirements
            - Provide a memorable, concise `title` (3-6 words), 3-5 `techniquesUsed`, and 2-3 insightful `artisanNotes` explaining why this prompt unlocks remarkable results.
        """.trimIndent()

        val json = streamStructuredJson(primaryForgeModel, fallbackForgeModel, prompt)
        return SculptedPromptResult(
            title = json.optString("title", "${platform.displayName} Masterpiece").ifBlank { "${platform.displayName} Masterpiece" },
            targetPlatform = platform,
            craftedPrompt = json.getString("craftedPrompt"),
            techniquesUsed = json.optJSONArray("techniquesUsed").toStringList(),
            artisanNotes = json.optJSONArray("artisanNotes").toStringList(),
            goalSummary = goalSummary,
            isPreviewSample = false,
            appliedRefinements = refinements
        )
    }

    override suspend fun adaptPromptToPlatform(
        existingResult: SculptedPromptResult,
        newPlatform: TargetAiPlatform,
        conversation: List<SculptMessage>
    ): SculptedPromptResult {
        val transcript = formatTranscript(conversation)
        val refinementBlock = if (existingResult.appliedRefinements.isEmpty()) {
            "None"
        } else {
            existingResult.appliedRefinements.joinToString("\n") { "- ${it.label}: ${it.shortDescription}" }
        }

        val prompt = """
            Re-architect and translate the following master prompt from ${existingResult.targetPlatform.displayName} into a native, art-form-grade prompt tailored specifically for ${newPlatform.displayName} (${newPlatform.maker}).
            Target Native Style: ${newPlatform.signatureStyle} — ${newPlatform.codexPrinciple}

            Original User Goal: ${existingResult.goalSummary}
            Original Prompt (${existingResult.targetPlatform.displayName}):
            ${existingResult.craftedPrompt}

            Original Conversation Context:
            $transcript

            Active Craft Modifiers:
            $refinementBlock

            Do not merely copy the old format — genuinely transform the prompt's structure and syntax so it plays to ${newPlatform.displayName}'s unique strengths.
        """.trimIndent()

        val json = streamStructuredJson(primaryForgeModel, fallbackForgeModel, prompt)
        return SculptedPromptResult(
            title = json.optString("title", existingResult.title).ifBlank { existingResult.title },
            targetPlatform = newPlatform,
            craftedPrompt = json.getString("craftedPrompt"),
            techniquesUsed = json.optJSONArray("techniquesUsed").toStringList(),
            artisanNotes = json.optJSONArray("artisanNotes").toStringList(),
            goalSummary = existingResult.goalSummary,
            isPreviewSample = false,
            appliedRefinements = existingResult.appliedRefinements
        )
    }

    private fun parseConversationMessage(json: JSONObject, defaultStage: String): SculptMessage {
        val why = json.optString("questionWhy", "").trim().ifBlank { null }
        val expected = json.optString("expectedResult", "").trim().ifBlank { null }
        return SculptMessage(
            id = UUID.randomUUID().toString(),
            sender = MessageSender.ARTISAN,
            stageTag = json.optString("stageTag", defaultStage).ifBlank { defaultStage },
            text = json.getString("reply"),
            suggestionChips = json.optJSONArray("suggestionChips").toStringList(),
            questionWhy = why,
            expectedResult = expected
        )
    }

    private fun formatTranscript(conversation: List<SculptMessage>): String {
        if (conversation.isEmpty()) return "(No messages yet)"
        return conversation.joinToString("\n") { msg ->
            val speaker = if (msg.sender == MessageSender.USER) "User" else "Artisan"
            "$speaker: ${msg.text}"
        }
    }

    private fun JSONArray?.toStringList(): List<String> {
        if (this == null) return emptyList()
        return buildList {
            for (i in 0 until length()) {
                val item = optString(i).trim()
                if (item.isNotEmpty()) add(item)
            }
        }
    }
}
