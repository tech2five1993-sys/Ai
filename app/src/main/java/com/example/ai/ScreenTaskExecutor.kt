package com.example.ai

import android.graphics.Bitmap
import com.example.automation.AutomationManager
import com.example.automation.ScreenShareService
import com.example.automation.YasminAccessibilityService
import com.example.core.DiagnosticCategory
import com.example.core.DiagnosticsLogger
import com.example.core.PlannedAction
import com.example.core.YasminSettings
import com.example.data.MemoryEntity
import kotlinx.coroutines.delay

data class ScreenStepAction(
    val type: String,
    val arg1: String,
    val arg2: String = ""
)

data class ScreenTaskRunResult(
    val spokenReply: String,
    val stepsExecuted: List<String>,
    val providerUsed: String
)

/**
 * Coordinates Live Screen Vision (MediaProjection Bitmap + Accessibility UI Tree),
 * Remembered Screen Tasks stored in Permanent Memory ([SCREEN TASK]),
 * and step-by-step on-screen execution via YasminAccessibilityService + AutomationManager.
 */
object ScreenTaskExecutor {

    const val SCREEN_TASK_PREFIX = "[SCREEN TASK] "

    private val screenStepRegex = Regex("""\[\[SCREEN_STEP:([A-Z_]+)\|([^|\]]*)(?:\|([^\]]*))?]]""")

    fun isScreenTaskMemory(memory: MemoryEntity): Boolean {
        return memory.title.startsWith(SCREEN_TASK_PREFIX, ignoreCase = true)
    }

    fun cleanTaskTitle(memory: MemoryEntity): String {
        return memory.title.removePrefix(SCREEN_TASK_PREFIX).trim()
    }

    /**
     * Detects if the user is teaching Yasmin a screen task to remember for later execution.
     * Examples: "Yaad rakhna jab main bolun subah routine to WhatsApp kholna"
     */
    fun detectRememberTaskIntent(prompt: String): Pair<String, String>? {
        val lower = prompt.lowercase()
        val isTeachPhrase = listOf(
            "yaad rakhna", "yad rakhna", "yaad karke rakho", "yad karke rakho",
            "yaad rakh lo", "yad rakh lo", "remember this task", "save screen task",
            "baad mein kar dena", "bad mein kar dena", "jab main bolun", "jab main bolu"
        ).any { lower.contains(it) }

        if (!isTeachPhrase) return null

        val cleaned = prompt.trim()
        val title = cleaned.take(42).ifBlank { "Saved Screen Task" }
        return title to cleaned
    }

    fun stripScreenSteps(raw: String): String {
        return raw.replace(screenStepRegex, "").replace(Regex("\\s{2,}"), " ").trim()
    }

    fun parseScreenSteps(raw: String): List<ScreenStepAction> {
        return screenStepRegex.findAll(raw).map { m ->
            ScreenStepAction(
                type = m.groupValues[1].trim().uppercase(),
                arg1 = m.groupValues[2].trim(),
                arg2 = m.groupValues.getOrNull(3)?.trim().orEmpty()
            )
        }.toList()
    }

    /**
     * Builds extra context injected into Gemini when Live Screen Sharing is active
     * so Yasmin can see both the screenshot, clickable UI tree, and all remembered tasks.
     */
    fun buildLiveScreenSystemContext(savedScreenTasks: List<MemoryEntity>): String {
        val accService = YasminAccessibilityService.getInstance()
        val uiTree = accService?.readVisibleScreenTreeSummary(28).orEmpty()
        val tasksBlock = if (savedScreenTasks.isNotEmpty()) {
            savedScreenTasks.joinToString("\n") { mem ->
                "- ${cleanTaskTitle(mem)}: ${mem.content}"
            }
        } else {
            "(No saved screen tasks yet)"
        }

        return buildString {
            appendLine("\n[LIVE SCREEN SHARE ACTIVE]")
            appendLine("The user is currently sharing their Android screen with you (attached image).")
            appendLine("Accessibility Screen Control: ${if (accService != null) "ACTIVE (you can tap, type, scroll, open apps)" else "NOT ENABLED (describe what to tap or advise enabling Accessibility)"}.")
            if (uiTree.isNotBlank()) {
                appendLine("Visible UI elements with normalized (x,y) centers:")
                appendLine(uiTree)
            }
            appendLine("User's Remembered Screen Tasks ([SCREEN TASK] memory):")
            appendLine(tasksBlock)
            appendLine(
                """
                If the user asks you to perform an action on the shared screen (or asks you to run one of their remembered tasks above), give a short friendly spoken confirmation in their language AND append one or more executable tags at the end of your reply:
                [[SCREEN_STEP:OPEN_APP|AppName|]]
                [[SCREEN_STEP:TAP_TEXT|Visible Button Text|]]
                [[SCREEN_STEP:TAP_XY|0.50|0.50]]
                [[SCREEN_STEP:TYPE|Text to type|Optional field hint]]
                [[SCREEN_STEP:SCROLL|DOWN|]]  (UP/DOWN/LEFT/RIGHT)
                [[SCREEN_STEP:PLAY_YOUTUBE|Song or video query|]]
                [[SCREEN_STEP:BACK||]]
                [[SCREEN_STEP:HOME||]]
                Never tap password/PIN/OTP/payment confirmation buttons. Only emit [[SCREEN_STEP:...]] when the user clearly wants an action executed on screen.
                """.trimIndent()
            )
        }
    }

    /**
     * Runs a dedicated multimodal Screen Vision + Task Execution turn using the latest
     * shared screen snapshot + saved screen tasks.
     */
    suspend fun analyzeScreenAndRunTask(
        goal: String,
        settings: YasminSettings,
        savedScreenTasks: List<MemoryEntity>,
        geminiManager: GeminiManager,
        automationManager: AutomationManager,
        onStatus: (String) -> Unit = {}
    ): ScreenTaskRunResult {
        val screenBitmap: Bitmap? = ScreenShareService.captureLatestBitmapCopy()
        val accService = YasminAccessibilityService.getInstance()

        val systemPrompt = buildString {
            appendLine("You are ${settings.assistantName}, a visual Android AI assistant looking directly at the user's shared phone screen.")
            appendLine("Speak naturally and concisely in ${settings.language.label}.")
            append(buildLiveScreenSystemContext(savedScreenTasks))
        }

        val userPrompt = buildString {
            if (screenBitmap == null) {
                appendLine("[Note: Live screen frame not captured yet — rely on Accessibility UI tree and saved task instructions.]")
            }
            appendLine("User Goal / Task: $goal")
            appendLine("Analyze the shared screen and remembered tasks, reply briefly, and output any needed [[SCREEN_STEP:...]] tags.")
        }

        onStatus("Screen dekh kar plan bana rahi hoon...")
        val (rawReply, providerUsed) = geminiManager.streamChatReply(
            preferredModel = settings.geminiModel,
            systemInstruction = systemPrompt,
            historyMessages = emptyList(),
            userPrompt = userPrompt,
            attachedImage = screenBitmap,
            lowLatencyVoice = true,
            onDelta = null,
            onChunk = {}
        )

        val steps = parseScreenSteps(rawReply)
        val cleanReply = stripScreenSteps(rawReply).ifBlank {
            if (steps.isNotEmpty()) "Screen par kaam shuru kar diya hai." else "Screen dekh li hai."
        }

        val executedLogs = executeSteps(
            steps = steps,
            settings = settings,
            automationManager = automationManager,
            accessibilityService = accService,
            onStatus = onStatus
        )

        return ScreenTaskRunResult(
            spokenReply = cleanReply,
            stepsExecuted = executedLogs,
            providerUsed = providerUsed
        )
    }

    suspend fun executeSteps(
        steps: List<ScreenStepAction>,
        settings: YasminSettings,
        automationManager: AutomationManager,
        accessibilityService: YasminAccessibilityService? = YasminAccessibilityService.getInstance(),
        onStatus: (String) -> Unit = {}
    ): List<String> {
        if (steps.isEmpty()) return emptyList()
        val logs = mutableListOf<String>()

        for ((idx, step) in steps.take(6).withIndex()) {
            onStatus("Step ${idx + 1}/${steps.size}: ${step.type} ${step.arg1}")
            val result = when (step.type) {
                "OPEN_APP" -> automationManager.openAppOrIntent(step.arg1)
                "PLAY_YOUTUBE" -> automationManager.playOnYouTube(step.arg1)
                "SEND_WHATSAPP" -> automationManager.sendWhatsAppMessage(step.arg1, step.arg2)
                "TAP_TEXT" -> {
                    val acc = accessibilityService ?: YasminAccessibilityService.getInstance()
                    if (acc == null) {
                        "Accessibility OFF — '${step.arg1}' tap nahi ho saka"
                    } else if (acc.clickNodeByText(step.arg1)) {
                        "Tapped '${step.arg1}'"
                    } else {
                        "Button '${step.arg1}' screen par nahi mila"
                    }
                }
                "TAP_XY" -> {
                    val acc = accessibilityService ?: YasminAccessibilityService.getInstance()
                    val x = step.arg1.toFloatOrNull()
                    val y = step.arg2.toFloatOrNull()
                    if (acc == null) {
                        "Accessibility OFF — screen tap nahi ho saka"
                    } else if (x != null && y != null && acc.tapAtNormalized(x, y)) {
                        "Tapped screen at (${"%.2f".format(x)}, ${"%.2f".format(y)})"
                    } else {
                        "Invalid tap coordinates"
                    }
                }
                "TYPE" -> {
                    val acc = accessibilityService ?: YasminAccessibilityService.getInstance()
                    if (acc == null) {
                        "Accessibility OFF — type nahi ho saka"
                    } else if (acc.typeIntoField(step.arg1, step.arg2.ifBlank { null })) {
                        "Typed '${step.arg1.take(28)}'"
                    } else {
                        "Input box screen par nahi mila"
                    }
                }
                "SCROLL" -> {
                    val acc = accessibilityService ?: YasminAccessibilityService.getInstance()
                    if (acc == null) "Accessibility OFF"
                    else if (acc.swipeScreen(step.arg1.ifBlank { "DOWN" })) "Scrolled ${step.arg1.ifBlank { "DOWN" }}"
                    else "Scroll failed"
                }
                "BACK" -> {
                    val acc = accessibilityService ?: YasminAccessibilityService.getInstance()
                    if (acc?.navigateBack() == true) "Pressed Back" else "Accessibility OFF"
                }
                "HOME" -> {
                    val acc = accessibilityService ?: YasminAccessibilityService.getInstance()
                    if (acc?.navigateHome() == true) "Pressed Home" else "Accessibility OFF"
                }
                else -> {
                    automationManager.executeConfirmedAction(
                        PlannedAction(
                            id = "screen_step_$idx",
                            actionType = step.type,
                            target = step.arg1,
                            parameter = step.arg2,
                            summary = "Screen step ${step.type}",
                            requiresConfirmation = false
                        ),
                        settings
                    )
                }
            }
            logs.add(result)
            DiagnosticsLogger.logInfo(
                DiagnosticCategory.SYSTEM,
                "Screen Step Executed: ${step.type}",
                result
            )
            // Brief settle pause between screen transitions
            if (idx < steps.lastIndex) {
                delay(if (step.type == "OPEN_APP") 1100L else 550L)
            }
        }
        return logs
    }
}
