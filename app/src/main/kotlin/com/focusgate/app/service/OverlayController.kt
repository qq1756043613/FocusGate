package com.focusgate.app.service

import android.content.Context
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.text.Editable
import android.text.InputFilter
import android.text.InputType
import android.text.TextWatcher
import android.util.TypedValue
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import com.focusgate.app.FocusGateApp
import com.focusgate.app.domain.ClockSnapshot
import com.focusgate.app.domain.CurfewConfig
import com.focusgate.app.domain.GateStateCalculator
import com.focusgate.app.domain.ManagedApp
import com.focusgate.app.domain.PurposeValidationResult
import com.focusgate.app.domain.PurposeValidator
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class OverlayController(private val context: Context) {

    private val mainHandler = Handler(Looper.getMainLooper())
    private val windowManager = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager

    private var blockingOverlayView: View? = null
    private var blockingMode: BlockingMode = BlockingMode.NONE
    private var blockingPackageName: String? = null
    private var cooldownTickRunnable: Runnable? = null
    private var delayedRemoveRunnable: Runnable? = null

    private var bannerView: View? = null
    private var bannerDismissRunnable: Runnable? = null

    enum class BlockingMode { NONE, INTENT_GATE, COOLDOWN_LOCK, CURFEW_LOCK }

    private fun isDarkOverlay(): Boolean {
        val app = context.applicationContext as? FocusGateApp ?: return true
        return app.repository.isDarkThemeEffective()
    }

    fun isBlockingPackage(packageName: String): Boolean {
        return blockingOverlayView != null && blockingPackageName == packageName
    }

    fun showIntentGate(
        app: ManagedApp,
        onConfirm: (purpose: String, durationMinutes: Int) -> Unit,
        onCancel: () -> Unit
    ) {
        mainHandler.post {
            if (!Settings.canDrawOverlays(context)) {
                onCancel()
                return@post
            }
            if (blockingOverlayView != null &&
                blockingMode == BlockingMode.INTENT_GATE &&
                blockingPackageName == app.packageName
            ) {
                return@post
            }
            removeBlockingOverlayInternal()

            val presets = GateStateCalculator.availableDurationPresets(app.maxSessionMinutes)
            var selectedMinutes = if (5 in presets) 5 else presets.first()
            var exiting = false

            fun performCancelExit(inputView: View?) {
                if (exiting) return
                exiting = true
                if (inputView != null) hideSoftKeyboard(inputView)
                // Go Home FIRST so focus doesn't bounce back to target app and trigger a second gate!
                onCancel()
                scheduleRemoveOverlayAfterHomeTransition(showStarToast = true)
            }

            val dark = isDarkOverlay()
            val scrimColor = if (dark) "#F20B0E11" else "#EBEEF1EF"
            val cardBg = if (dark) "#161B20" else "#FFFFFF"
            val cardStroke = if (dark) "#252E36" else "#DDE3DF"
            val badgeBg = if (dark) "#183028" else "#E4F0EB"
            val badgeFg = if (dark) "#88C9B0" else "#1F5A47"
            val titleFg = if (dark) "#F4F6F8" else "#14191C"
            val subFg = if (dark) "#8B98A4" else "#6B7780"
            val labelFg = if (dark) "#C7D1DA" else "#3C464E"
            val inputBg = if (dark) "#0F1317" else "#F4F6F5"
            val inputStroke = if (dark) "#2B353E" else "#DCE2DE"
            val inputFg = if (dark) "#F3F6F8" else "#14191C"
            val inputHintFg = if (dark) "#596672" else "#8A96A0"
            val chipInactiveBg = if (dark) "#1D242A" else "#F1F4F2"
            val chipInactiveStroke = if (dark) "#2A343D" else "#DFE5E1"
            val chipInactiveFg = if (dark) "#B5C0CA" else "#4C5861"
            val primaryBtnBg = if (dark) "#2E735C" else "#1F5A47"
            val secBtnBg = if (dark) "#1E262D" else "#F1F4F2"
            val secBtnStroke = if (dark) "#2D3741" else "#DCE2DE"
            val secBtnFg = if (dark) "#B5C0CA" else "#3B464F"

            var purposeInputRef: EditText? = null
            val root = BackInterceptFrameLayout(context) {
                performCancelExit(purposeInputRef)
            }.apply {
                setBackgroundColor(Color.parseColor(scrimColor))
                setPadding(dp(20), dp(40), dp(20), dp(28))
                isFocusableInTouchMode = true
            }

            val scrollView = ScrollView(context).apply {
                isFillViewport = true
                overScrollMode = View.OVER_SCROLL_NEVER
            }

            val centerWrapper = LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
            }

            val card = LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                background = roundedDrawable(Color.parseColor(cardBg), dp(28), Color.parseColor(cardStroke), dp(1))
                setPadding(dp(24), dp(26), dp(24), dp(24))
            }

            val badgeText = if (app.groupId.isNullOrBlank()) {
                "念止 · 目的门禁"
            } else {
                "念止 · ${app.groupId}组联动"
            }
            val badge = TextView(context).apply {
                text = badgeText
                setTextColor(Color.parseColor(badgeFg))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
                typeface = Typeface.DEFAULT_BOLD
                background = roundedDrawable(Color.parseColor(badgeBg), dp(99))
                setPadding(dp(12), dp(5), dp(12), dp(5))
            }
            card.addView(badge, wrapParams())

            val title = TextView(context).apply {
                text = "这次需要打开 ${app.appName} 吗？"
                setTextColor(Color.parseColor(titleFg))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 21f)
                typeface = Typeface.DEFAULT_BOLD
            }
            card.addView(title, matchWrapParams(topMargin = dp(14)))

            val groupHint = if (!app.groupId.isNullOrBlank()) "（同组联动冷却）" else ""
            val subtitle = TextView(context).apply {
                text = "限时使用，到期锁定 ${app.cooldownMinutes} 分钟$groupHint · 不可延长"
                setTextColor(Color.parseColor(subFg))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
            }
            card.addView(subtitle, matchWrapParams(topMargin = dp(4)))

            val purposeLabel = TextView(context).apply {
                text = "本次打开目的"
                setTextColor(Color.parseColor(labelFg))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
                typeface = Typeface.DEFAULT_BOLD
            }
            card.addView(purposeLabel, matchWrapParams(topMargin = dp(20)))

            val errorText = TextView(context).apply {
                setTextColor(Color.parseColor(if (dark) "#EB8E7E" else "#C24E3B"))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                visibility = View.GONE
            }

            val purposeInput = EditText(context).apply {
                hint = "例如：查番茄炒蛋做法、看周末出行攻略"
                setHintTextColor(Color.parseColor(inputHintFg))
                setTextColor(Color.parseColor(inputFg))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
                background = roundedDrawable(Color.parseColor(inputBg), dp(16), Color.parseColor(inputStroke), dp(1))
                setPadding(dp(16), dp(14), dp(16), dp(14))
                minLines = 2
                maxLines = 3
                gravity = Gravity.TOP or Gravity.START
                inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE
                filters = arrayOf(InputFilter.LengthFilter(PurposeValidator.MAX_LENGTH))
                addTextChangedListener(object : TextWatcher {
                    override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
                    override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                        errorText.visibility = View.GONE
                    }
                    override fun afterTextChanged(s: Editable?) = Unit
                })
            }
            purposeInputRef = purposeInput
            card.addView(purposeInput, matchWrapParams(topMargin = dp(8)))
            card.addView(errorText, matchWrapParams(topMargin = dp(6)))

            val durationLabel = TextView(context).apply {
                text = "使用时长（上限 ${app.maxSessionMinutes} 分钟）"
                setTextColor(Color.parseColor(labelFg))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
                typeface = Typeface.DEFAULT_BOLD
            }
            card.addView(durationLabel, matchWrapParams(topMargin = dp(18)))

            val chipViews = mutableMapOf<Int, TextView>()
            fun refreshChips() {
                chipViews.forEach { (mins, view) ->
                    val active = mins == selectedMinutes
                    view.background = if (active) {
                        roundedDrawable(Color.parseColor(primaryBtnBg), dp(14))
                    } else {
                        roundedDrawable(Color.parseColor(chipInactiveBg), dp(14), Color.parseColor(chipInactiveStroke), dp(1))
                    }
                    view.setTextColor(if (active) Color.WHITE else Color.parseColor(chipInactiveFg))
                    view.typeface = if (active) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
                }
            }

            val chipRowsContainer = LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
            }
            presets.chunked(4).forEachIndexed { rowIdx, rowItems ->
                val row = LinearLayout(context).apply {
                    orientation = LinearLayout.HORIZONTAL
                }
                rowItems.forEachIndexed { colIdx, mins ->
                    val chip = TextView(context).apply {
                        text = "${mins}m"
                        gravity = Gravity.CENTER
                        setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
                        setPadding(dp(10), dp(11), dp(10), dp(11))
                        setOnClickListener {
                            selectedMinutes = mins
                            refreshChips()
                        }
                    }
                    chipViews[mins] = chip
                    val lp = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                        if (colIdx > 0) leftMargin = dp(8)
                    }
                    row.addView(chip, lp)
                }
                chipRowsContainer.addView(row, matchWrapParams(topMargin = if (rowIdx == 0) 0 else dp(8)))
            }
            refreshChips()
            card.addView(chipRowsContainer, matchWrapParams(topMargin = dp(10)))

            val cancelBtn = TextView(context).apply {
                text = "算了，不看了  ✦"
                gravity = Gravity.CENTER
                setTextColor(Color.WHITE)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
                typeface = Typeface.DEFAULT_BOLD
                background = roundedDrawable(Color.parseColor(primaryBtnBg), dp(16))
                setPadding(dp(16), dp(15), dp(16), dp(15))
                setOnClickListener {
                    performCancelExit(purposeInput)
                }
            }
            card.addView(cancelBtn, matchWrapParams(topMargin = dp(22)))

            val confirmBtn = TextView(context).apply {
                text = "仍要打开并开始计时"
                gravity = Gravity.CENTER
                setTextColor(Color.parseColor(secBtnFg))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
                typeface = Typeface.DEFAULT_BOLD
                background = roundedDrawable(Color.parseColor(secBtnBg), dp(16), Color.parseColor(secBtnStroke), dp(1))
                setPadding(dp(16), dp(13), dp(16), dp(13))
                setOnClickListener {
                    if (exiting) return@setOnClickListener
                    when (val result = PurposeValidator.validate(purposeInput.text.toString())) {
                        is PurposeValidationResult.Invalid -> {
                            errorText.text = result.reason
                            errorText.visibility = View.VISIBLE
                        }
                        is PurposeValidationResult.Valid -> {
                            exiting = true
                            hideSoftKeyboard(purposeInput)
                            removeBlockingOverlayInternal()
                            onConfirm(result.normalizedText, selectedMinutes)
                        }
                    }
                }
            }
            card.addView(confirmBtn, matchWrapParams(topMargin = dp(10)))

            centerWrapper.addView(card, matchWrapParams())
            scrollView.addView(centerWrapper, FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ))
            root.addView(scrollView, FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            ))

            @Suppress("DEPRECATION")
            val params = WindowManager.LayoutParams(
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                    WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH,
                PixelFormat.TRANSLUCENT
            ).apply {
                softInputMode = WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE or
                    WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE
            }

            runCatching {
                windowManager.addView(root, params)
                blockingOverlayView = root
                blockingMode = BlockingMode.INTENT_GATE
                blockingPackageName = app.packageName
                purposeInput.requestFocus()
                mainHandler.postDelayed({
                    if (blockingOverlayView === root && !exiting) {
                        val imm = context.getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
                        imm?.showSoftInput(purposeInput, InputMethodManager.SHOW_IMPLICIT)
                    }
                }, 120L)
            }
        }
    }

    fun showCooldownLock(
        app: ManagedApp,
        clockProvider: () -> ClockSnapshot,
        onGoHome: () -> Unit
    ) {
        mainHandler.post {
            if (!Settings.canDrawOverlays(context)) {
                onGoHome()
                return@post
            }
            if (blockingOverlayView != null &&
                blockingMode == BlockingMode.COOLDOWN_LOCK &&
                blockingPackageName == app.packageName
            ) {
                return@post
            }
            removeBlockingOverlayInternal()

            var exiting = false
            fun exitToHome() {
                if (exiting) return
                exiting = true
                onGoHome()
                scheduleRemoveOverlayAfterHomeTransition(showStarToast = false)
            }

            val dark = isDarkOverlay()
            val root = BackInterceptFrameLayout(context) {
                exitToHome()
            }.apply {
                setBackgroundColor(Color.parseColor(if (dark) "#F70B0E11" else "#F2F1F3F2"))
                setPadding(dp(24), dp(48), dp(24), dp(36))
                isFocusableInTouchMode = true
            }

            val card = LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER_HORIZONTAL
                background = roundedDrawable(
                    Color.parseColor(if (dark) "#151A1F" else "#FFFFFF"),
                    dp(30),
                    Color.parseColor(if (dark) "#242C34" else "#DFE5E1"),
                    dp(1)
                )
                setPadding(dp(26), dp(34), dp(26), dp(28))
            }

            val lockBadge = TextView(context).apply {
                text = if (app.groupId.isNullOrBlank()) {
                    "冷却锁定 · 不可延长"
                } else {
                    "${app.groupId}组联动锁定 · 不可延长"
                }
                setTextColor(Color.parseColor(if (dark) "#EB8E7E" else "#C24E3B"))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
                typeface = Typeface.DEFAULT_BOLD
                background = roundedDrawable(Color.parseColor(if (dark) "#2F1C19" else "#FBEDE9"), dp(99))
                setPadding(dp(14), dp(6), dp(14), dp(6))
            }
            card.addView(lockBadge, wrapParams())

            val title = TextView(context).apply {
                text = app.appName
                setTextColor(Color.parseColor(if (dark) "#F3F6F8" else "#14191C"))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 21f)
                typeface = Typeface.DEFAULT_BOLD
                gravity = Gravity.CENTER
            }
            card.addView(title, matchWrapParams(topMargin = dp(18)))

            val countdownText = TextView(context).apply {
                text = GateStateCalculator.formatDurationMmSs(
                    GateStateCalculator.remainingCooldownMs(app, clockProvider())
                )
                setTextColor(if (dark) Color.WHITE else Color.parseColor("#14191C"))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 48f)
                typeface = Typeface.MONOSPACE
                gravity = Gravity.CENTER
            }
            card.addView(countdownText, matchWrapParams(topMargin = dp(14)))

            val unlockFmt = SimpleDateFormat("HH:mm", Locale.CHINA)
            val unlockAtText = TextView(context).apply {
                val remMs = GateStateCalculator.remainingCooldownMs(app, clockProvider())
                val unlockWall = System.currentTimeMillis() + remMs
                text = "预计 ${unlockFmt.format(Date(unlockWall))} 恢复可用"
                setTextColor(Color.parseColor(if (dark) "#83909C" else "#6B7780"))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
                gravity = Gravity.CENTER
            }
            card.addView(unlockAtText, matchWrapParams(topMargin = dp(4)))

            if (!app.activePurpose.isNullOrBlank()) {
                val purposeQuote = TextView(context).apply {
                    text = app.activePurpose
                    setTextColor(Color.parseColor(if (dark) "#B4BFC9" else "#48545D"))
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f)
                    gravity = Gravity.CENTER
                    setLineSpacing(dp(3).toFloat(), 1f)
                    background = roundedDrawable(Color.parseColor(if (dark) "#0F1317" else "#F4F6F5"), dp(14))
                    setPadding(dp(16), dp(12), dp(16), dp(12))
                }
                card.addView(purposeQuote, matchWrapParams(topMargin = dp(22)))
            }

            val hint = TextView(context).apply {
                text = "把注意力还给此刻更重要的事"
                setTextColor(Color.parseColor(if (dark) "#6B7782" else "#838F98"))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
                gravity = Gravity.CENTER
            }
            card.addView(hint, matchWrapParams(topMargin = dp(20)))

            val homeBtn = TextView(context).apply {
                text = "返回桌面"
                gravity = Gravity.CENTER
                setTextColor(Color.WHITE)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
                typeface = Typeface.DEFAULT_BOLD
                background = roundedDrawable(Color.parseColor(if (dark) "#2A343E" else "#1F5A47"), dp(16))
                setPadding(dp(20), dp(15), dp(20), dp(15))
                setOnClickListener { exitToHome() }
            }
            card.addView(homeBtn, matchWrapParams(topMargin = dp(24)))

            root.addView(
                card,
                FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    Gravity.CENTER
                )
            )

            val params = WindowManager.LayoutParams(
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                PixelFormat.TRANSLUCENT
            )

            runCatching {
                windowManager.addView(root, params)
                blockingOverlayView = root
                blockingMode = BlockingMode.COOLDOWN_LOCK
                blockingPackageName = app.packageName
                root.requestFocus()

                val ticker = object : Runnable {
                    override fun run() {
                        if (blockingOverlayView !== root) return
                        val rem = GateStateCalculator.remainingCooldownMs(app, clockProvider())
                        if (rem <= 0L) {
                            removeBlockingOverlayInternal()
                            return
                        }
                        countdownText.text = GateStateCalculator.formatDurationMmSs(rem)
                        mainHandler.postDelayed(this, 1000L)
                    }
                }
                cooldownTickRunnable = ticker
                mainHandler.postDelayed(ticker, 1000L)
            }
        }
    }

    fun showCurfewLock(
        app: ManagedApp,
        curfew: CurfewConfig,
        remainingProvider: () -> Long,
        onGoHome: () -> Unit
    ) {
        mainHandler.post {
            if (!Settings.canDrawOverlays(context)) {
                onGoHome()
                return@post
            }
            if (blockingOverlayView != null &&
                blockingMode == BlockingMode.CURFEW_LOCK &&
                blockingPackageName == app.packageName
            ) {
                return@post
            }
            removeBlockingOverlayInternal()

            var exiting = false
            fun exitToHome() {
                if (exiting) return
                exiting = true
                onGoHome()
                scheduleRemoveOverlayAfterHomeTransition(showStarToast = false)
            }

            val root = BackInterceptFrameLayout(context) {
                exitToHome()
            }.apply {
                setBackgroundColor(Color.parseColor("#FA080B10"))
                setPadding(dp(24), dp(48), dp(24), dp(36))
                isFocusableInTouchMode = true
            }

            val card = LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER_HORIZONTAL
                background = roundedDrawable(Color.parseColor("#121720"), dp(30), Color.parseColor("#242E3D"), dp(1))
                setPadding(dp(26), dp(36), dp(26), dp(28))
            }

            val badge = TextView(context).apply {
                text = "深夜宵禁 · ${curfew.formatWindow()}"
                setTextColor(Color.parseColor("#9FB8E8"))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
                typeface = Typeface.DEFAULT_BOLD
                background = roundedDrawable(Color.parseColor("#1C273A"), dp(99))
                setPadding(dp(14), dp(6), dp(14), dp(6))
            }
            card.addView(badge, wrapParams())

            val title = TextView(context).apply {
                text = "夜深了，${app.appName} 已宵禁"
                setTextColor(Color.parseColor("#F1F4F8"))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 21f)
                typeface = Typeface.DEFAULT_BOLD
                gravity = Gravity.CENTER
            }
            card.addView(title, matchWrapParams(topMargin = dp(18)))

            val countdownText = TextView(context).apply {
                text = GateStateCalculator.formatDurationMmSs(remainingProvider())
                setTextColor(Color.WHITE)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 44f)
                typeface = Typeface.MONOSPACE
                gravity = Gravity.CENTER
            }
            card.addView(countdownText, matchWrapParams(topMargin = dp(14)))

            val sub = TextView(context).apply {
                text = "距离解除宵禁（${CurfewConfig.formatMinute(curfew.endMinuteOfDay)}）· 宵禁期间不可放行"
                setTextColor(Color.parseColor("#8291A6"))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
                gravity = Gravity.CENTER
            }
            card.addView(sub, matchWrapParams(topMargin = dp(6)))

            val hint = TextView(context).apply {
                text = "放下手机，好好睡一觉。"
                setTextColor(Color.parseColor("#6B798C"))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
                gravity = Gravity.CENTER
            }
            card.addView(hint, matchWrapParams(topMargin = dp(20)))

            val homeBtn = TextView(context).apply {
                text = "返回桌面休息"
                gravity = Gravity.CENTER
                setTextColor(Color.WHITE)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
                typeface = Typeface.DEFAULT_BOLD
                background = roundedDrawable(Color.parseColor("#253247"), dp(16))
                setPadding(dp(20), dp(15), dp(20), dp(15))
                setOnClickListener { exitToHome() }
            }
            card.addView(homeBtn, matchWrapParams(topMargin = dp(24)))

            root.addView(
                card,
                FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    Gravity.CENTER
                )
            )

            val params = WindowManager.LayoutParams(
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                PixelFormat.TRANSLUCENT
            )

            runCatching {
                windowManager.addView(root, params)
                blockingOverlayView = root
                blockingMode = BlockingMode.CURFEW_LOCK
                blockingPackageName = app.packageName
                root.requestFocus()

                val ticker = object : Runnable {
                    override fun run() {
                        if (blockingOverlayView !== root) return
                        val rem = remainingProvider()
                        if (rem <= 0L) {
                            removeBlockingOverlayInternal()
                            return
                        }
                        countdownText.text = GateStateCalculator.formatDurationMmSs(rem)
                        mainHandler.postDelayed(this, 1000L)
                    }
                }
                cooldownTickRunnable = ticker
                mainHandler.postDelayed(ticker, 1000L)
            }
        }
    }

    fun dismissBlockingOverlay() {
        mainHandler.post { removeBlockingOverlayInternal() }
    }

    fun showWarningBanner(appName: String, purpose: String?, cooldownMinutes: Int) {
        val msg = if (!purpose.isNullOrBlank()) {
            val shortPurpose = if (purpose.length > 14) purpose.take(14) + "…" else purpose
            "$appName 剩 30 秒 · 「$shortPurpose」办完了吗？"
        } else {
            "$appName 还剩 30 秒 · 到期锁定 $cooldownMinutes 分钟"
        }
        showFloatingBanner(
            message = msg,
            bgColor = Color.parseColor("#EB8E4229"),
            durationMs = 4500L
        )
    }

    fun showGuardNotice(message: String) {
        showFloatingBanner(
            message = message,
            bgColor = Color.parseColor("#EB1D242B"),
            durationMs = 3500L
        )
    }

    private fun scheduleRemoveOverlayAfterHomeTransition(showStarToast: Boolean) {
        delayedRemoveRunnable?.let { mainHandler.removeCallbacks(it) }
        val r = Runnable {
            removeBlockingOverlayInternal()
            if (showStarToast) {
                showFloatingBanner(
                    message = "✦ 已克制一次 · 点亮 1 颗清醒星",
                    bgColor = Color.parseColor("#EB1E4337"),
                    durationMs = 2400L
                )
            }
        }
        delayedRemoveRunnable = r
        mainHandler.postDelayed(r, 260L)
    }

    private fun showFloatingBanner(message: String, bgColor: Int, durationMs: Long) {
        mainHandler.post {
            if (!Settings.canDrawOverlays(context)) return@post
            removeBannerInternal()

            val tv = TextView(context).apply {
                text = message
                setTextColor(Color.WHITE)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
                typeface = Typeface.DEFAULT_BOLD
                gravity = Gravity.CENTER
                background = roundedDrawable(bgColor, dp(99))
                setPadding(dp(18), dp(11), dp(18), dp(11))
            }

            val container = FrameLayout(context).apply {
                setPadding(dp(16), dp(46), dp(16), dp(8))
                addView(
                    tv,
                    FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT,
                        Gravity.CENTER_HORIZONTAL
                    )
                )
            }

            val params = WindowManager.LayoutParams(
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                    WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                    WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                PixelFormat.TRANSLUCENT
            ).apply {
                gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
            }

            runCatching {
                windowManager.addView(container, params)
                bannerView = container
                val dismiss = Runnable { removeBannerInternal() }
                bannerDismissRunnable = dismiss
                mainHandler.postDelayed(dismiss, durationMs)
            }
        }
    }

    private fun removeBlockingOverlayInternal() {
        delayedRemoveRunnable?.let { mainHandler.removeCallbacks(it) }
        delayedRemoveRunnable = null
        cooldownTickRunnable?.let { mainHandler.removeCallbacks(it) }
        cooldownTickRunnable = null
        blockingOverlayView?.let { view ->
            runCatching { windowManager.removeViewImmediate(view) }
        }
        blockingOverlayView = null
        blockingMode = BlockingMode.NONE
        blockingPackageName = null
    }

    private fun removeBannerInternal() {
        bannerDismissRunnable?.let { mainHandler.removeCallbacks(it) }
        bannerDismissRunnable = null
        bannerView?.let { view ->
            runCatching { windowManager.removeViewImmediate(view) }
        }
        bannerView = null
    }

    private fun hideSoftKeyboard(view: View) {
        val imm = context.getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
        imm?.hideSoftInputFromWindow(view.windowToken, 0)
    }

    private fun dp(value: Int): Int {
        return TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_DIP,
            value.toFloat(),
            context.resources.displayMetrics
        ).toInt()
    }

    private fun roundedDrawable(
        fillColor: Int,
        radiusPx: Int,
        strokeColor: Int? = null,
        strokeWidthPx: Int = 0
    ): GradientDrawable {
        return GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = radiusPx.toFloat()
            setColor(fillColor)
            if (strokeColor != null && strokeWidthPx > 0) {
                setStroke(strokeWidthPx, strokeColor)
            }
        }
    }

    private fun wrapParams() = LinearLayout.LayoutParams(
        ViewGroup.LayoutParams.WRAP_CONTENT,
        ViewGroup.LayoutParams.WRAP_CONTENT
    )

    private fun matchWrapParams(topMargin: Int = 0) = LinearLayout.LayoutParams(
        ViewGroup.LayoutParams.MATCH_PARENT,
        ViewGroup.LayoutParams.WRAP_CONTENT
    ).apply {
        this.topMargin = topMargin
    }

    private class BackInterceptFrameLayout(
        context: Context,
        private val onBackPressed: () -> Unit
    ) : FrameLayout(context) {
        override fun dispatchKeyEvent(event: KeyEvent): Boolean {
            if (event.keyCode == KeyEvent.KEYCODE_BACK && event.action == KeyEvent.ACTION_UP) {
                onBackPressed()
                return true
            }
            return super.dispatchKeyEvent(event)
        }
    }
}
