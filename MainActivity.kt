package com.jarvis.app

import android.Manifest
import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.ColorStateList
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.provider.Settings
import android.speech.RecognizerIntent
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast

class MainActivity : Activity() {

    private val reqSpeech = 42
    private lateinit var statusView: TextView
    private lateinit var enableBtn: Button
    private lateinit var taskInput: EditText
    private lateinit var keyInput: EditText
    private lateinit var urlInput: EditText
    private lateinit var modelInput: EditText

    private val darkMode: Boolean
        get() = (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
            Configuration.UI_MODE_NIGHT_YES

    private val pageColor: Int get() = Color.parseColor(if (darkMode) "#10151D" else "#F3F6FB")
    private val cardColor: Int get() = Color.parseColor(if (darkMode) "#1A2330" else "#FFFFFF")
    private val textColor: Int get() = Color.parseColor(if (darkMode) "#F2F5FA" else "#172033")
    private val secondaryTextColor: Int get() = Color.parseColor(if (darkMode) "#B7C2D1" else "#526176")
    private fun dp(value: Int) = (value * resources.displayMetrics.density).toInt()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(24), dp(20), dp(20))
        }

        content.addView(TextView(this).apply {
            text = "Jarvis"
            setTextColor(textColor)
            setCompoundDrawablesRelativeWithIntrinsicBounds(R.drawable.ic_launcher, 0, 0, 0)
            compoundDrawablePadding = dp(12)
            textSize = 30f
            setTypeface(typeface, Typeface.BOLD)
            contentDescription = "Jarvis assistant"
        })
        content.addView(bodyText(
            "Give Jarvis a task by voice or text. It can use your screen to help, and the floating mic works across apps.",
            bottom = 16
        ))

        val statusCard = card("Status")
        statusView = bodyText("")
        statusView.accessibilityLiveRegion = View.ACCESSIBILITY_LIVE_REGION_POLITE
        statusCard.addView(statusView)
        enableBtn = actionButton("Enable accessibility service", "Open Android Accessibility settings") {
            startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
        }
        enableBtn.text = "Turn on Jarvis in Accessibility"
        statusCard.addView(enableBtn, topMarginParams(10))
        content.addView(statusCard, cardParams())

        val taskCard = card("Your task")
        taskCard.addView(bodyText("Describe what you want Jarvis to do.", bottom = 8))
        taskInput = EditText(this).apply {
            id = View.generateViewId()
            hint = "e.g. Open YouTube and search for Telugu Ramayana"
            minLines = 3
            gravity = Gravity.TOP
            setTextColor(textColor)
            setHintTextColor(secondaryTextColor)
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE or
                InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
            contentDescription = "Task for Jarvis"
        }
        taskCard.addView(label("Task description", taskInput))
        taskCard.addView(taskInput, topMarginParams(4))

        val taskActions = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val mic = actionButton("🎙 Speak", "Speak your task") { startSpeech() }
        val go = actionButton("Start  ▶", "Start the Jarvis task") { startJarvis() }
        taskActions.addView(mic, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        taskActions.addView(View(this), LinearLayout.LayoutParams(dp(10), 1))
        taskActions.addView(go, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        taskCard.addView(taskActions, topMarginParams(12))
        val stop = actionButton("Stop current task", "Stop the task currently running") {
            JarvisService.instance?.stopTask()
            toast("Stopping")
        }
        stop.backgroundTintList = ColorStateList.valueOf(Color.parseColor("#B42318"))
        taskCard.addView(stop, topMarginParams(8))
        content.addView(taskCard, cardParams())

        val handsFreeCard = card("Hands-free")
        handsFreeCard.addView(bodyText(
            "Say “Jarvis” and a task, or say “Jarvis”, pause, then give your task. " +
                "Works in any app while your screen is on and unlocked. Listening uses battery and internet; " +
                "Android shows its microphone indicator.",
            bottom = 8
        ))
        handsFreeCard.addView(settingSwitch(
            "Always listen for “Jarvis”",
            "Listen for the Jarvis wake word while the screen is on",
            Prefs.KEY_HANDS_FREE
        ) { on -> JarvisService.instance?.setHandsFree(on) })
        content.addView(handsFreeCard, cardParams())

        val bubbleCard = card("Floating mic button")
        bubbleCard.addView(bodyText(
            "The mic stays above other apps while Jarvis is enabled. Tap to speak, tap again while working to stop, " +
                "drag to move it, or long-press to open Jarvis. Its icon and color show whether it is listening, " +
                "working, finished, or needs attention.",
            bottom = 8
        ))
        bubbleCard.addView(settingSwitch(
            "Show floating mic button",
            "Show the floating microphone control over other apps",
            Prefs.KEY_BUBBLE
        ) { on ->
            val service = JarvisService.instance
            if (on) service?.showBubble() else service?.hideBubble()
        })
        content.addView(bubbleCard, cardParams())

        val settingsCard = card("AI settings")
        settingsCard.addView(bodyText("Your API key is saved on this phone.", bottom = 6))
        keyInput = EditText(this).apply {
            id = View.generateViewId()
            hint = "API key"
            setText(Prefs.get(this@MainActivity, Prefs.KEY_API))
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
            setSingleLine(true)
        }
        urlInput = EditText(this).apply {
            id = View.generateViewId()
            hint = "https://example.com/v1"
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI
            setText(Prefs.get(this@MainActivity, Prefs.KEY_URL, Prefs.DEF_URL))
            setSingleLine(true)
        }
        modelInput = EditText(this).apply {
            id = View.generateViewId()
            hint = "Vision model"
            setText(Prefs.model(this@MainActivity))
            setSingleLine(true)
        }
        addField(settingsCard, "API key", keyInput, 4)
        addField(settingsCard, "Server URL (OpenAI-compatible)", urlInput, 12)
        addField(settingsCard, "Model (must support images)", modelInput, 12)
        settingsCard.addView(actionButton("Save settings", "Save AI connection settings") {
            save()
            toast("Saved")
        }, topMarginParams(14))
        content.addView(settingsCard, cardParams())

        val tipsCard = card("Good to know")
        tipsCard.addView(bodyText(
            "• If Android blocks the Accessibility switch (Android 13+ APK installs), open Settings → Apps → Jarvis → ⋮ → Allow restricted settings.\n\n" +
                "• Jarvis asks before sending, paying, or deleting, and will not type passwords or one-time codes.\n\n" +
                "• Some banking and payment apps block screenshots; Jarvis may only see their text.",
            bottom = 0
        ))
        content.addView(tipsCard, cardParams())

        setContentView(ScrollView(this).apply {
            setBackgroundColor(pageColor)
            isFillViewport = true
            clipToPadding = false
            addView(content)
        })
    }

    override fun onResume() {
        super.onResume()
        refreshStatus()
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO), 9)
        }
    }

    private fun refreshStatus() {
        val on = JarvisService.instance != null
        val last = Prefs.get(this, Prefs.KEY_LAST)
        val state = if (on) "Ready — accessibility is on" else "Accessibility is off — turn it on to start"
        statusView.text = (if (on) "●  " else "○  ") + state +
            if (last.isNotBlank()) "\n\nLast task: $last" else ""
        statusView.contentDescription = state + if (last.isNotBlank()) ". Last task: $last" else ""
        enableBtn.visibility = if (on) View.GONE else View.VISIBLE
    }

    private fun card(title: String) = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(dp(16), dp(16), dp(16), dp(16))
        background = GradientDrawable().apply {
            setColor(cardColor)
            cornerRadius = dp(18).toFloat()
        }
        addView(TextView(this@MainActivity).apply {
            text = title
            textSize = 18f
            setTextColor(textColor)
            setTypeface(typeface, Typeface.BOLD)
            setPadding(0, 0, 0, dp(8))
        })
    }

    private fun bodyText(text: String, bottom: Int) = TextView(this).apply {
        this.text = text
        textSize = 14f
        setTextColor(secondaryTextColor)
        setLineSpacing(dp(2).toFloat(), 1f)
        if (bottom > 0) setPadding(0, 0, 0, dp(bottom))
    }

    private fun label(text: String, input: EditText) = TextView(this).apply {
        id = View.generateViewId()
        this.text = text
        textSize = 13f
        setTextColor(secondaryTextColor)
        labelFor = input.id
        importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_YES
    }

    private fun addField(card: LinearLayout, title: String, input: EditText, top: Int) {
        card.addView(label(title, input), topMarginParams(top))
        card.addView(input, topMarginParams(2))
    }

    private fun actionButton(text: String, accessibleName: String, action: () -> Unit) =
        Button(this).apply {
            this.text = text
            contentDescription = accessibleName
            minHeight = dp(48)
            backgroundTintList = ColorStateList.valueOf(Color.parseColor("#245FDB"))
            setTextColor(Color.WHITE)
            setPadding(dp(12), paddingTop, dp(12), paddingBottom)
            setOnClickListener { action() }
        }

    private fun settingSwitch(
        title: String,
        accessibleName: String,
        key: String,
        action: (Boolean) -> Unit
    ) = Switch(this).apply {
        text = title
        contentDescription = accessibleName
        textSize = 15f
        minHeight = dp(52)
        setPadding(0, dp(6), 0, dp(6))
        isChecked = Prefs.get(this@MainActivity, key, "1") == "1"
        setOnCheckedChangeListener { _, on ->
            Prefs.set(this@MainActivity, key, if (on) "1" else "0")
            action(on)
        }
    }

    private fun cardParams() = LinearLayout.LayoutParams(
        LinearLayout.LayoutParams.MATCH_PARENT,
        LinearLayout.LayoutParams.WRAP_CONTENT
    ).apply { bottomMargin = dp(14) }

    private fun topMarginParams(top: Int) = LinearLayout.LayoutParams(
        LinearLayout.LayoutParams.MATCH_PARENT,
        LinearLayout.LayoutParams.WRAP_CONTENT
    ).apply { topMargin = dp(top) }

    private fun save() {
        Prefs.set(this, Prefs.KEY_API, keyInput.text.toString().trim())
        Prefs.set(this, Prefs.KEY_URL, urlInput.text.toString().trim().ifEmpty { Prefs.DEF_URL })
        Prefs.set(this, Prefs.KEY_MODEL, modelInput.text.toString().trim().ifEmpty { Prefs.DEF_MODEL })
    }

    private fun startJarvis() {
        save()
        val task = taskInput.text.toString().trim()
        if (task.isEmpty()) { toast("Type or say a task first"); return }
        if (Prefs.get(this, Prefs.KEY_API).isBlank()) { toast("Add your API key in AI settings"); return }
        val service = JarvisService.instance
        if (service == null) {
            toast("Turn on Jarvis in Accessibility first")
            startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
            return
        }
        service.startTask(task)
        moveTaskToBack(true)
    }

    private fun startSpeech() {
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            .putExtra(RecognizerIntent.EXTRA_PROMPT, "Say a task for Jarvis")
        try {
            @Suppress("DEPRECATION")
            startActivityForResult(intent, reqSpeech)
        } catch (_: ActivityNotFoundException) {
            toast("Voice input isn't available on this phone")
        }
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == reqSpeech && resultCode == RESULT_OK) {
            val said = data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()
            if (!said.isNullOrBlank()) taskInput.setText(said)
        }
    }

    private fun toast(text: String) = Toast.makeText(this, text, Toast.LENGTH_SHORT).show()
}
