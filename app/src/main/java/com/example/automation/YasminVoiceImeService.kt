package com.example.automation

import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.inputmethodservice.InputMethodService
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.view.Gravity
import android.view.View
import android.view.inputmethod.InputMethodManager
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView

/**
 * Android Input Method Service providing Hindi, English, and Hinglish voice typing
 * with quick punctuation controls and system keyboard switcher.
 */
class YasminVoiceImeService : InputMethodService() {

    private var speechRecognizer: SpeechRecognizer? = null
    private var isListening = false
    private var selectedLocale = "en-IN"
    private var statusView: TextView? = null
    private var micButton: Button? = null

    override fun onCreateInputView(): View {
        val density = resources.displayMetrics.density
        fun dp(v: Int) = (v * density).toInt()

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.parseColor("#0D0A18"))
            setPadding(dp(12), dp(12), dp(12), dp(16))
        }

        val headerRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }

        statusView = TextView(this).apply {
            text = "YASMIN Voice Keyboard · Hinglish"
            setTextColor(Color.parseColor("#E9D5FF"))
            textSize = 13f
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        headerRow.addView(statusView)

        val languages = listOf("Hinglish" to "en-IN", "Hindi" to "hi-IN", "English" to "en-US")
        languages.forEach { (label, locale) ->
            val langBtn = createPillButton(label, "#1D1633", "#C084FC", dp(8)) {
                selectedLocale = locale
                statusView?.text = "YASMIN Voice · $label"
            }
            headerRow.addView(langBtn)
        }
        root.addView(headerRow)

        val micRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            setPadding(0, dp(10), 0, dp(10))
        }

        micButton = createPillButton("Start Voice Typing", "#7E22CE", "#FFFFFF", dp(16)) {
            if (isListening) stopVoiceTyping() else startVoiceTyping()
        }.apply {
            layoutParams = LinearLayout.LayoutParams(0, dp(48), 1f)
        }
        micRow.addView(micButton)
        root.addView(micRow)

        val toolsRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
        }

        val quickKeys = listOf("." to ". ", "," to ", ", "?" to "? ", "!" to "! ", "Space" to " ", "Enter" to "\n")
        quickKeys.forEach { (label, commit) ->
            toolsRow.addView(createPillButton(label, "#171327", "#F5F3FF", dp(6)) {
                currentInputConnection?.commitText(commit, 1)
            })
        }

        toolsRow.addView(createPillButton("⌫", "#3B1764", "#FB7185", dp(8)) {
            currentInputConnection?.deleteSurroundingText(1, 0)
        })

        toolsRow.addView(createPillButton("⌨", "#171327", "#38BDF8", dp(8)) {
            val imm = getSystemService(INPUT_METHOD_SERVICE) as? InputMethodManager
            imm?.showInputMethodPicker()
        })

        root.addView(toolsRow)
        return root
    }

    private fun createPillButton(
        label: String,
        bgHex: String,
        fgHex: String,
        hPad: Int,
        onClick: () -> Unit
    ): Button {
        val density = resources.displayMetrics.density
        val bg = GradientDrawable().apply {
            setColor(Color.parseColor(bgHex))
            cornerRadius = 14f * density
            setStroke((1 * density).toInt(), Color.parseColor("#5B21B6"))
        }
        return Button(this).apply {
            text = label
            isAllCaps = false
            textSize = 12f
            setTextColor(Color.parseColor(fgHex))
            background = bg
            minWidth = (40 * density).toInt()
            minHeight = (40 * density).toInt()
            setPadding(hPad, (6 * density).toInt(), hPad, (6 * density).toInt())
            val lp = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
            lp.setMargins((3 * density).toInt(), 0, (3 * density).toInt(), 0)
            layoutParams = lp
            setOnClickListener { onClick() }
        }
    }

    private fun startVoiceTyping() {
        if (!SpeechRecognizer.isRecognitionAvailable(this)) {
            statusView?.text = "Speech recognizer unavailable on device"
            return
        }
        runCatching { speechRecognizer?.destroy() }
        speechRecognizer = SpeechRecognizer.createSpeechRecognizer(this).apply {
            setRecognitionListener(object : RecognitionListener {
                override fun onReadyForSpeech(params: Bundle?) {
                    isListening = true
                    micButton?.text = "Stop Listening"
                    statusView?.text = "Listening ($selectedLocale)..."
                }
                override fun onBeginningOfSpeech() = Unit
                override fun onRmsChanged(rmsdB: Float) = Unit
                override fun onBufferReceived(buffer: ByteArray?) = Unit
                override fun onEndOfSpeech() {
                    isListening = false
                    micButton?.text = "Start Voice Typing"
                }
                override fun onError(error: Int) {
                    isListening = false
                    micButton?.text = "Start Voice Typing"
                    statusView?.text = "Mic error ($error) — grant mic permission in Yasmin AI"
                }
                override fun onResults(results: Bundle?) {
                    isListening = false
                    micButton?.text = "Start Voice Typing"
                    val spoken = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                        ?.firstOrNull()?.trim().orEmpty()
                    if (spoken.isNotEmpty()) {
                        currentInputConnection?.commitText("$spoken ", 1)
                        statusView?.text = "Inserted: ${spoken.take(28)}"
                    }
                }
                override fun onPartialResults(partialResults: Bundle?) {
                    val p = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()
                    if (!p.isNullOrBlank()) statusView?.text = p
                }
                override fun onEvent(eventType: Int, params: Bundle?) = Unit
            })
        }

        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, selectedLocale)
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
        }
        runCatching { speechRecognizer?.startListening(intent) }
    }

    private fun stopVoiceTyping() {
        isListening = false
        micButton?.text = "Start Voice Typing"
        runCatching { speechRecognizer?.stopListening() }
        statusView?.text = "YASMIN Voice Keyboard · Ready"
    }

    override fun onDestroy() {
        super.onDestroy()
        runCatching { speechRecognizer?.destroy() }
    }
}
