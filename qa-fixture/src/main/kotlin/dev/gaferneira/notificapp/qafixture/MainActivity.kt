package dev.gaferneira.notificapp.qafixture

import android.Manifest
import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.ColorStateList
import android.os.Build
import android.os.Bundle
import android.text.Editable
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.TextWatcher
import android.text.style.RelativeSizeSpan
import android.util.Log
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import java.util.Random

/**
 * QA fixture screen. Intent extras (all optional Strings) let tests drive it without typing:
 * `marker` (overrides the field), `action` (`post_bank` | `post_chat` | `post_grouped` | `post_reply` | `post_buttons` | `post_template` | `post_custom` | `post_vibrate` | `post_message` | `post_open` | `clear`),
 * for `post_custom` and `post_vibrate`: `title` and `text` (posted as given, plus the post-time stamp),
 * for `post_message`: `title` (the sender), `text`, optional `shortcut_id` and `same_id` (`true` updates one notification per sender),
 * for `post_open`: `title`, `text`, and `delay_ms` (non-negative milliseconds; defaults to zero),
 * for `post_template`: `template` (an asset file name without `.json`, e.g. `bank-payment-tracker`; see [QaTemplates],
 * the list screen has one button per template),
 * and for `post_bank`: `amount`, `currency`, `merchant`, `variant` (`control` posts a non-bank
 * "QA Weather" notification instead). Handled in onCreate (first creation only, not on recreation) and onNewIntent (singleTop).
 * `clear` reports `Cleared all test alerts (<marker>)`, so callers can wait on a fresh marker nonce.
 */
class MainActivity : Activity() {
    private lateinit var markerInput: EditText
    private lateinit var statusText: TextView
    private lateinit var notifier: QaNotifier

    /** Every post button with the lowercase text the search box matches against (its name and preview). */
    private val searchable = mutableListOf<Pair<View, String>>()

    // Last values typed in the custom-notification dialog (kept for this screen's lifetime).
    private var customTitle = ""
    private var customText = ""

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)
        notifier = QaNotifier(applicationContext)
        notifier.ensureChannel()
        markerInput = findViewById(R.id.marker_input)
        statusText = findViewById(R.id.status_text)
        markerInput.setText(randomMarker())
        applySystemBarInsets(findViewById(R.id.root))

        findViewById<Button>(R.id.open_custom).setOnClickListener { showCustomDialog() }
        findViewById<Button>(R.id.post_bank_alert).apply {
            describe(getString(R.string.post_bank_alert), notifier.bankPreview())
            setOnClickListener { show(notifier.postBank(marker())) }
        }
        findViewById<Button>(R.id.send_chat_alerts).apply {
            describe(getString(R.string.send_chat_alerts), notifier.chatsPreview())
            setOnClickListener { show(notifier.postChats(marker())) }
        }
        findViewById<Button>(R.id.post_grouped_message).apply {
            describe(getString(R.string.post_grouped_message), notifier.groupedPreview())
            setOnClickListener { show(notifier.postGrouped(marker())) }
        }
        findViewById<Button>(R.id.post_reply_message).apply {
            describe(getString(R.string.post_reply_message), notifier.replyPreview())
            setOnClickListener { show(notifier.postReply(marker())) }
        }
        findViewById<Button>(R.id.post_buttons_message).apply {
            describe(getString(R.string.post_buttons_message), notifier.buttonsPreview())
            setOnClickListener { show(notifier.postButtons(marker())) }
        }
        val templateList = findViewById<LinearLayout>(R.id.template_list)
        QaTemplates.all.forEach { sample ->
            templateList.addView(
                Button(this).apply {
                    describe(sample.key, notifier.templatePreview(sample))
                    backgroundTintList = ColorStateList.valueOf(getColor(sample.kind.color()))
                    tag = "template_${sample.key}"
                    setOnClickListener { show(postTemplate(sample.key, marker(), source = "button")) }
                },
            )
        }
        findViewById<Button>(R.id.clear_test_alerts).apply {
            describe(getString(R.string.clear_test_alerts), getString(R.string.clear_test_alerts_detail))
            setOnClickListener { show(notifier.clear(marker())) }
        }
        setUpSearch()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), REQUEST_POST_NOTIFICATIONS)
        }
        if (savedInstanceState == null) handle(intent)
    }

    /** Shows the latest reply or button tap received since the last time the screen was shown. */
    override fun onResume() {
        super.onResume()
        InteractionStatus.consume(this)?.let(::show)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handle(intent)
    }

    private fun handle(intent: Intent?) {
        intent ?: return
        intent.getStringExtra(EXTRA_MARKER)?.takeIf { it.isNotBlank() }?.let { markerInput.setText(it) }
        val action = intent.getStringExtra(EXTRA_ACTION) ?: return
        val runMarker = marker()
        val result = when (action) {
            ACTION_POST_BANK ->
                if (intent.getStringExtra(EXTRA_VARIANT) == VARIANT_CONTROL) {
                    notifier.postControl(runMarker)
                } else {
                    notifier.postBank(
                        marker = runMarker,
                        amount = intent.getStringExtra(EXTRA_AMOUNT) ?: QaNotifier.DEFAULT_AMOUNT,
                        currency = intent.getStringExtra(EXTRA_CURRENCY) ?: QaNotifier.DEFAULT_CURRENCY,
                        merchant = intent.getStringExtra(EXTRA_MERCHANT) ?: QaNotifier.DEFAULT_MERCHANT,
                    )
                }
            ACTION_POST_CHAT -> notifier.postChats(runMarker)
            ACTION_POST_GROUPED -> notifier.postGrouped(
                runMarker,
                intent.getStringExtra(EXTRA_TITLE)?.takeIf { it.isNotBlank() } ?: QaNotifier.GROUPED_TITLE,
                intent.getStringExtra(EXTRA_TEXT)?.takeIf { it.isNotBlank() } ?: "Grouped message",
            )
            ACTION_POST_REPLY -> notifier.postReply(runMarker)
            ACTION_POST_BUTTONS -> notifier.postButtons(runMarker)
            ACTION_POST_TEMPLATE -> postTemplate(intent.getStringExtra(EXTRA_TEMPLATE).orEmpty(), runMarker, source = "intent")
            ACTION_POST_CUSTOM ->
                notifier.postCustom(
                    title = intent.getStringExtra(EXTRA_TITLE).orEmpty(),
                    text = intent.getStringExtra(EXTRA_TEXT).orEmpty(),
                    marker = runMarker,
                )
            ACTION_POST_VIBRATE ->
                notifier.postVibrate(
                    title = intent.getStringExtra(EXTRA_TITLE).orEmpty(),
                    text = intent.getStringExtra(EXTRA_TEXT).orEmpty(),
                    marker = runMarker,
                )
            ACTION_POST_MESSAGE ->
                notifier.postMessage(
                    title = intent.getStringExtra(EXTRA_TITLE).orEmpty(),
                    text = intent.getStringExtra(EXTRA_TEXT).orEmpty(),
                    marker = runMarker,
                    shortcutId = intent.getStringExtra(EXTRA_SHORTCUT_ID)?.takeIf { it.isNotBlank() },
                    sameId = intent.getStringExtra(EXTRA_SAME_ID) == "true",
                )
            ACTION_POST_OPEN ->
                notifier.scheduleOpen(
                    title = intent.getStringExtra(EXTRA_TITLE).orEmpty(),
                    text = intent.getStringExtra(EXTRA_TEXT).orEmpty(),
                    marker = runMarker,
                    delay = intent.getStringExtra(EXTRA_DELAY_MS) ?: "0",
                )
            ACTION_CLEAR -> notifier.clear(runMarker)
            else -> return
        }
        val success = result.startsWith("Posted ") || result.startsWith("Cleared ") || result.startsWith("Scheduled ")
        Log.i("QaFixture", "Command $action ($runMarker) success=$success")
        show(result)
    }

    private fun postTemplate(key: String, runMarker: String, source: String): String {
        val result = notifier.postTemplate(key, runMarker)
        if (result.startsWith("Posted template ")) {
            Log.i("QaFixture", "Posted template $key ($runMarker) from $source")
        }
        return result
    }

    /**
     * The app targets an SDK that draws edge to edge, so the content would sit under the status and navigation bars;
     * pad the scrolling root by the system bar, cutout and keyboard insets instead.
     */
    private fun applySystemBarInsets(root: View) {
        val base = root.paddingTop
        ViewCompat.setOnApplyWindowInsetsListener(root) { view, insets ->
            val bars = insets.getInsets(
                WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout() or WindowInsetsCompat.Type.ime(),
            )
            view.setPadding(base + bars.left, base + bars.top, base + bars.right, base + bars.bottom)
            insets
        }
    }

    /**
     * Dialog with a title and a text field. Post keeps the dialog open when both are blank; the fields keep what was
     * typed last, so a tester can post the same custom notification again with a fresh stamp.
     */
    private fun showCustomDialog() {
        val form = layoutInflater.inflate(R.layout.dialog_custom, null)
        val titleInput = form.findViewById<EditText>(R.id.custom_title_input).apply { setText(customTitle) }
        val textInput = form.findViewById<EditText>(R.id.custom_text_input).apply { setText(customText) }
        val dialog = AlertDialog.Builder(this)
            .setTitle(R.string.post_custom)
            .setView(form)
            .setPositiveButton(R.string.post, null)
            .setNegativeButton(R.string.cancel, null)
            .create()
        dialog.setOnShowListener {
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                customTitle = titleInput.text.toString()
                customText = textInput.text.toString()
                val status = notifier.postCustom(customTitle, customText, marker())
                show(status)
                if (status != QaNotifier.CUSTOM_EMPTY) dialog.dismiss()
            }
        }
        dialog.show()
        titleInput.requestFocus()
    }

    /** Filters the post buttons as the user types; the quick-alerts card hides when none of its buttons match. */
    private fun setUpSearch() {
        val quickSection = findViewById<View>(R.id.quick_section)
        val quickButtons = listOf(
            findViewById<View>(R.id.post_bank_alert),
            findViewById(R.id.send_chat_alerts),
            findViewById(R.id.post_grouped_message),
            findViewById(R.id.post_reply_message),
            findViewById(R.id.post_buttons_message),
        )
        val noMatch = findViewById<View>(R.id.no_match_text)
        findViewById<EditText>(R.id.search_input).addTextChangedListener(
            object : TextWatcher {
                override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit

                override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) = Unit

                override fun afterTextChanged(s: Editable?) {
                    val query = s?.toString()?.trim()?.lowercase().orEmpty()
                    searchable.forEach { (view, text) -> view.visibility = if (text.contains(query)) View.VISIBLE else View.GONE }
                    quickSection.visibility = if (quickButtons.any { it.visibility == View.VISIBLE }) View.VISIBLE else View.GONE
                    noMatch.visibility = if (searchable.none { it.first.visibility == View.VISIBLE }) View.VISIBLE else View.GONE
                }
            },
        )
    }

    private fun QaTemplates.Kind.color(): Int = when (this) {
        QaTemplates.Kind.TRACK -> R.color.qa_kind_track
        QaTemplates.Kind.QUIET -> R.color.qa_kind_quiet
        QaTemplates.Kind.ALERT -> R.color.qa_kind_alert
        QaTemplates.Kind.ACT -> R.color.qa_kind_act
    }

    /**
     * Two-line label: [title], then a smaller line with what the button will post. Post buttons (all but Clear)
     * become searchable by both lines.
     */
    private fun Button.describe(title: String, detail: String) {
        if (id != R.id.clear_test_alerts) searchable += this to "$title $detail".lowercase()
        isAllCaps = false
        gravity = Gravity.START or Gravity.CENTER_VERTICAL
        text = SpannableStringBuilder(title).append('\n').apply {
            val start = length
            append(detail)
            setSpan(RelativeSizeSpan(DETAIL_TEXT_SCALE), start, length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        }
    }

    private fun marker(): String = markerInput.text.toString().trim().ifEmpty { randomMarker() }

    /** Shows [message] in the status line and as a short toast, so every post is confirmed on screen. */
    private fun show(message: String) {
        statusText.text = message
        Toast.makeText(this, message, Toast.LENGTH_SHORT).show()
    }

    private fun randomMarker(): String {
        val random = Random()
        return "QA-" + (1..MARKER_LENGTH).map { MARKER_CHARS[random.nextInt(MARKER_CHARS.length)] }.joinToString("")
    }

    companion object {
        private const val DETAIL_TEXT_SCALE = 0.8f
        const val EXTRA_MARKER = "marker"
        const val EXTRA_ACTION = "action"
        const val EXTRA_AMOUNT = "amount"
        const val EXTRA_CURRENCY = "currency"
        const val EXTRA_MERCHANT = "merchant"
        const val EXTRA_VARIANT = "variant"
        const val EXTRA_TEMPLATE = "template"
        const val EXTRA_TITLE = "title"
        const val EXTRA_TEXT = "text"
        const val ACTION_POST_BANK = "post_bank"
        const val ACTION_POST_CHAT = "post_chat"
        const val ACTION_POST_GROUPED = "post_grouped"
        const val ACTION_POST_REPLY = "post_reply"
        const val ACTION_POST_BUTTONS = "post_buttons"
        const val ACTION_POST_TEMPLATE = "post_template"
        const val ACTION_POST_CUSTOM = "post_custom"
        const val ACTION_POST_VIBRATE = "post_vibrate"
        const val EXTRA_DELAY_MS = "delay_ms"
        const val ACTION_POST_OPEN = "post_open"
        const val ACTION_CLEAR = "clear"
        const val ACTION_POST_MESSAGE = "post_message"
        const val EXTRA_SHORTCUT_ID = "shortcut_id"
        const val EXTRA_SAME_ID = "same_id"
        const val VARIANT_CONTROL = "control"
        private const val REQUEST_POST_NOTIFICATIONS = 1
        private const val MARKER_LENGTH = 4
        private const val MARKER_CHARS = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
    }
}
