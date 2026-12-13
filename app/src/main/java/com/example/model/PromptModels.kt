package com.example.model

import androidx.compose.ui.graphics.Color
import com.example.ui.theme.AiChatGptAccent
import com.example.ui.theme.AiClaudeAccent
import com.example.ui.theme.AiGeminiAccent
import com.example.ui.theme.AiMetaAccent
import com.example.ui.theme.AiMidjourneyAccent
import com.example.ui.theme.AiPerplexityAccent
import com.example.ui.theme.AiStudioAccent

enum class TargetAiPlatform(
    val id: String,
    val displayName: String,
    val maker: String,
    val signatureStyle: String,
    val tagline: String,
    val accentColor: Color,
    val strengths: List<String>,
    val codexPrinciple: String,
    val beforeExample: String,
    val afterExample: String,
    val totalInterviewSteps: Int = 3,
    val includeQuestionInsights: Boolean = false
) {
    AI_STUDIO(
        id = "ai_studio",
        displayName = "Google AI Studio",
        maker = "App Builder",
        signatureStyle = "Full-Stack App Blueprint",
        tagline = "Guided 5-question architectural interview with explanations and expected results for building apps in AI Studio.",
        accentColor = AiStudioAccent,
        strengths = listOf(
            "Deep 5-step product & UX discovery interview",
            "Explains why each question matters & its expected app impact",
            "Defines screens, user flows, visual vibe & data persistence",
            "Includes concrete acceptance criteria & edge-case guardrails"
        ),
        codexPrinciple = "Treat an AI Studio build prompt like a crisp product spec: define the core user problem, exact screens and interactions, visual aesthetic direction, data/AI behavior, and clear scope boundaries so the first build nails your vision.",
        beforeExample = "Build me a recipe app with AI.",
        afterExample = "## App Vision\nBuild 'PantryCraft', a sleek kitchen companion that turns leftover ingredients into weeknight meals.\n\n## Core Screens & Flows\n1. Pantry Input: Quick ingredient chips + optional photo capture.\n2. Recipe Studio: 3 tailored recipes with cook time, missing-item callouts, and step-by-step cook mode.\n3. Saved Cookbook: Filterable favorites synced per user.\n\n## Visual Direction\nWarm editorial parchment & herb-green accents, tactile cards, generous spacing.\n\n## Guardrails\n- Include dietary filters (vegetarian, gluten-free).\n- Show clear loading & error states; zero placeholder recipes.",
        totalInterviewSteps = 5,
        includeQuestionInsights = true
    ),
    CHATGPT(
        id = "chatgpt",
        displayName = "ChatGPT",
        maker = "OpenAI",
        signatureStyle = "Role + Structured Markdown",
        tagline = "Excels with sharp personas, numbered frameworks, and explicit reasoning steps.",
        accentColor = AiChatGptAccent,
        strengths = listOf(
            "Explicit Role & Persona anchoring",
            "Structured Markdown headers & tables",
            "Chain-of-thought reasoning before final answer",
            "Few-shot input/output examples"
        ),
        codexPrinciple = "Assign a concrete expert persona, separate Context from Task using Markdown headers, and specify both what to include and what to avoid.",
        beforeExample = "Write a product launch email for my coffee brand.",
        afterExample = "## Role\nAct as a senior DTC brand copywriter specializing in specialty coffee.\n\n## Task\nDraft a 160-word launch email for our single-origin Ethiopian roast.\n\n## Constraints\n- Open with a sensory hook, zero clichés ('game-changer', 'elevate').\n- End with one clear CTA."
    ),
    GEMINI(
        id = "gemini",
        displayName = "Google Gemini",
        maker = "Google",
        signatureStyle = "Context-First Synthesis",
        tagline = "Thrives on rich background context, multi-angle analysis, and crisp output blueprints.",
        accentColor = AiGeminiAccent,
        strengths = listOf(
            "Front-loaded rich background context",
            "Comparative multi-perspective synthesis",
            "Explicit audience & intent calibration",
            "Clear deliverable structure & length targets"
        ),
        codexPrinciple = "Lead with full situational context and intent before stating the task. Ask Gemini to synthesize tradeoffs across viewpoints before recommending a path.",
        beforeExample = "Help me plan a 4-day trip to Kyoto.",
        afterExample = "Context: Two architecture lovers visiting Kyoto in November, walking-first pace, avoiding peak tourist bottlenecks.\n\nObjective: Design a 4-day geographic itinerary grouped by neighborhood.\n\nFormat: Morning / Afternoon / Evening blocks with transit notes and one quiet hidden gem per day."
    ),
    CLAUDE(
        id = "claude",
        displayName = "Claude",
        maker = "Anthropic",
        signatureStyle = "XML-Tagged Architecture",
        tagline = "Responds with extraordinary nuance to XML tags, clear tone craft, and deliberate reasoning.",
        accentColor = AiClaudeAccent,
        strengths = listOf(
            "Clean XML tags (<context>, <task>, <rules>)",
            "Nuanced editorial voice & tonal precision",
            "Dedicated <thinking> scratchpad reasoning",
            "High fidelity to negative constraints"
        ),
        codexPrinciple = "Wrap distinct sections in semantic XML tags (<context>, <instructions>, <constraints>, <output_format>) so Claude separates reference material from rules effortlessly.",
        beforeExample = "Rewrite this paragraph to sound more confident.",
        afterExample = "<role>Editorial director with a crisp, understated voice.</role>\n<instructions>Tighten the draft below so it conveys quiet authority without corporate jargon.</instructions>\n<constraints>Preserve all facts. Keep under 90 words.</constraints>\n<draft>[Paste text here]</draft>"
    ),
    META_AI(
        id = "meta_ai",
        displayName = "Meta AI",
        maker = "Meta · Llama",
        signatureStyle = "Direct Imperative Clarity",
        tagline = "Shines with punchy imperative directives, tight bullet guardrails, and clear scope.",
        accentColor = AiMetaAccent,
        strengths = listOf(
            "Direct, action-verb-first instructions",
            "Concise bulleted guardrails",
            "Explicit formatting templates",
            "Fast iterative refinement cues"
        ),
        codexPrinciple = "Keep instructions direct and front-loaded with strong action verbs. Replace long prose rules with crisp bulleted guardrails and an explicit response skeleton.",
        beforeExample = "Give me workout ideas for busy days.",
        afterExample = "Create 3 bodyweight workouts for a busy professional.\nRules:\n- Exactly 15 minutes each, zero equipment.\n- Low-impact, apartment-friendly.\n- Format each with Warmup (2m), Circuit (11m), Cooldown (2m)."
    ),
    MIDJOURNEY(
        id = "midjourney",
        displayName = "Midjourney",
        maker = "Image Studio",
        signatureStyle = "Cinematic Visual Grammar",
        tagline = "Translates sensory subject, lighting, camera lens, medium, and flags into gallery art.",
        accentColor = AiMidjourneyAccent,
        strengths = listOf(
            "Layered Subject → Environment → Lighting order",
            "Specific camera, focal length & film stock cues",
            "Art medium & tactile texture descriptors",
            "Precision flags (--ar, --stylize, --no)"
        ),
        codexPrinciple = "Drop conversational filler. Compose like a cinematographer: Subject + Action + Setting + Lighting + Lens/Medium + Mood, followed by clean parameter flags.",
        beforeExample = "A cozy futuristic bookstore in the rain.",
        afterExample = "Intimate cyberpunk bookshop tucked in a rain-slicked Kyoto alley at dusk, towering cedar shelves glowing with warm tungsten amber lamps, reflections on wet cobblestones, shot on 35mm Kodak Portra 400, shallow depth of field, atmospheric mist --ar 16:9 --stylize 250"
    ),
    PERPLEXITY(
        id = "perplexity",
        displayName = "Perplexity",
        maker = "Research AI",
        signatureStyle = "Cited Analytical Inquiry",
        tagline = "Built for structured research briefs with timeframe bounds, source rigor, and synthesis tables.",
        accentColor = AiPerplexityAccent,
        strengths = listOf(
            "Timeframe & geography scoping",
            "Source authority prioritization",
            "Side-by-side comparison matrices",
            "Explicit uncertainty & gap flagging"
        ),
        codexPrinciple = "Frame prompts as research briefs: specify the exact timeframe, preferred source types (primary studies, official docs), and request a structured comparison plus open uncertainties.",
        beforeExample = "Compare electric SUVs right now.",
        afterExample = "Research Brief: Compare the top 4 mid-size electric SUVs available in North America in 2025–2026.\nPrioritize EPA range data, charging curve benchmarks, and owner reliability reports.\nOutput: Comparison table + key tradeoffs + cite primary sources."
    );

    companion object {
        fun fromId(id: String): TargetAiPlatform =
            entries.firstOrNull { it.id == id } ?: AI_STUDIO
    }
}

data class CraftStarter(
    val id: String,
    val title: String,
    val subtitle: String,
    val category: String,
    val suggestedPlatform: TargetAiPlatform,
    val initialGoal: String
)

val DefaultCraftStarters = listOf(
    CraftStarter(
        id = "ai_studio_app_spec",
        title = "AI Studio App Blueprint",
        subtitle = "5-step architect interview with explanations & expected app results",
        category = "App Builder",
        suggestedPlatform = TargetAiPlatform.AI_STUDIO,
        initialGoal = "I want to build a polished mobile or web app in Google AI Studio and need a crystal-clear full-stack prompt spec"
    ),
    CraftStarter(
        id = "strategy_memo",
        title = "Executive Strategy Brief",
        subtitle = "Turn rough ideas into board-ready thinking",
        category = "Strategy",
        suggestedPlatform = TargetAiPlatform.CLAUDE,
        initialGoal = "Turn my rough product idea into a crisp executive strategy brief with clear tradeoffs and a 90-day roadmap"
    ),
    CraftStarter(
        id = "code_architect",
        title = "Code Architecture Review",
        subtitle = "Deep systems critique & refactor plan",
        category = "Engineering",
        suggestedPlatform = TargetAiPlatform.CHATGPT,
        initialGoal = "Review my app architecture, uncover edge-case bugs, and propose a clean modular refactor"
    ),
    CraftStarter(
        id = "cinematic_visual",
        title = "Editorial Visual Concept",
        subtitle = "Gallery-grade imagery & lighting direction",
        category = "Visual Art",
        suggestedPlatform = TargetAiPlatform.MIDJOURNEY,
        initialGoal = "Design a dramatic editorial hero image with bespoke lighting, texture, and camera composition"
    ),
    CraftStarter(
        id = "socratic_tutor",
        title = "Mastery Learning Coach",
        subtitle = "Interactive mental models & active recall",
        category = "Learning",
        suggestedPlatform = TargetAiPlatform.GEMINI,
        initialGoal = "Act as an adaptive Socratic tutor to help me deeply master a complex topic through analogies and micro-quizzes"
    ),
    CraftStarter(
        id = "research_dossier",
        title = "Cited Market Dossier",
        subtitle = "Evidence-backed comparison & blind spots",
        category = "Research",
        suggestedPlatform = TargetAiPlatform.PERPLEXITY,
        initialGoal = "Build a cited comparative market analysis highlighting current benchmarks, pricing, and overlooked risks"
    ),
    CraftStarter(
        id = "punchy_launch",
        title = "Launch Campaign Copy",
        subtitle = "High-converting voice without AI clichés",
        category = "Writing",
        suggestedPlatform = TargetAiPlatform.META_AI,
        initialGoal = "Craft a sharp, human-sounding launch campaign across social posts and a landing hero with zero cliché buzzwords"
    )
)

enum class MessageSender {
    ARTISAN,
    USER
}

data class SculptMessage(
    val id: String,
    val sender: MessageSender,
    val text: String,
    val suggestionChips: List<String> = emptyList(),
    val stageTag: String? = null,
    val questionWhy: String? = null,
    val expectedResult: String? = null
)

enum class RefinementStyle(
    val label: String,
    val shortDescription: String
) {
    SHARPER("Sharper & Concise", "Trim fluff and heighten precision"),
    ADD_EXAMPLES("Add Few-Shot Anchor", "Include an example pattern for higher fidelity"),
    MORE_CREATIVE("Bold & Creative", "Encourage unconventional, vivid breakthroughs"),
    EXECUTIVE_RIGOR("Executive Rigor", "Add verification checklist & risk framing"),
    STEP_BY_STEP("Deep Reasoning", "Force structured reasoning before final output")
}

data class SculptedPromptResult(
    val title: String,
    val targetPlatform: TargetAiPlatform,
    val craftedPrompt: String,
    val artisanNotes: List<String>,
    val techniquesUsed: List<String>,
    val goalSummary: String,
    val isPreviewSample: Boolean = true,
    val appliedRefinements: List<RefinementStyle> = emptyList()
)

data class SavedPromptItem(
    val id: String = "",
    val title: String,
    val targetPlatform: TargetAiPlatform,
    val goalSummary: String,
    val craftedPrompt: String,
    val artisanNotes: List<String>,
    val techniquesUsed: List<String>,
    val isFavorite: Boolean = false,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)
