@file:OptIn(org.readium.r2.shared.ExperimentalReadiumApi::class)

package uk.leaf.reader

import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.net.Uri
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.*
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.*
import androidx.datastore.preferences.core.edit
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.withResumed
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.first
import org.readium.r2.navigator.epub.*
import org.readium.r2.navigator.input.InputListener
import org.readium.r2.navigator.input.TapEvent
import org.readium.r2.navigator.preferences.FontFamily
import org.readium.r2.navigator.preferences.Theme
import org.readium.r2.shared.publication.Locator
import kotlin.math.roundToInt

class ReaderActivity : AppCompatActivity() {
    private val books by lazy { Books(applicationContext) }
    private var book: Book? = null
    private var navigator: EpubNavigatorFragment? = null
    private var tracking: Job? = null
    private var busy = false
    private var chapter = 0
    private lateinit var chapters: Chapters
    private var style = Style()
    private lateinit var pages: FrameLayout
    private lateinit var controls: LinearLayout
    private lateinit var status: TextView
    private lateinit var heading: TextView
    private lateinit var progress: SeekBar
    private lateinit var previous: Button
    private lateinit var next: Button
    private lateinit var welcome: LinearLayout
    private val picker = registerForActivityResult(ActivityResultContracts.OpenDocument()) {
        if (it != null) load(it)
    }

    private fun choose() {
        if (!busy) picker.launch(arrayOf("application/epub+zip", "application/octet-stream", "application/zip"))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        // The navigator needs a reopened publication before it can be constructed.
        super.onCreate(null)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        val root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        ViewCompat.setOnApplyWindowInsetsListener(root) { v, insets ->
            val edges = insets.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout())
            v.setPadding(edges.left, edges.top, edges.right, edges.bottom)
            insets
        }
        val stack = FrameLayout(this)
        pages = FrameLayout(this).apply { id = R.id.pages }
        stack.addView(pages)
        welcome = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            addView(label("Leaf", 44f).apply { typeface = Typeface.SERIF })
            addView(label("Choose an EPUB to start reading", 16f))
            addView(button("Open book") { choose() })
        }
        stack.addView(welcome)
        root.addView(stack, LinearLayout.LayoutParams(-1, 0, 1f))
        controls = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            visibility = View.GONE
        }
        // Overlay the controls so opening them doesn't repaginate the book.
        stack.addView(controls, FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM))
        heading = label("", 16f).apply { maxLines = 2 }
        controls.addView(heading)
        progress = SeekBar(this).apply {
            max = 1000
            contentDescription = "Book progress"
            minimumHeight = dp(48)
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onStartTrackingTouch(bar: SeekBar) {}
                override fun onProgressChanged(bar: SeekBar, value: Int, user: Boolean) {
                    if (user) status.text = "${value / 10}%"
                }
                override fun onStopTrackingTouch(bar: SeekBar) {
                    val locations = book?.positions.orEmpty()
                    if (locations.isNotEmpty()) {
                        navigator?.go(locations[((locations.size - 1) * bar.progress / 1000.0).roundToInt()], false)
                    }
                    hideControls()
                }
            })
        }
        controls.addView(progress)
        previous = button("‹") { jump(chapter - 1) }.apply { contentDescription = "Previous chapter" }
        next = button("›") { jump(chapter + 1) }.apply { contentDescription = "Next chapter" }
        controls.addView(row(previous, button("Chapters") { contents() }, next))
        controls.addView(row(button("Open book") { choose() }, button("Aa") { appearanceDialog() },
            button("Done") { hideControls() }))
        status = label("", 12f)
        root.addView(status, LinearLayout.LayoutParams(-1, dp(26)))
        setContentView(root)
        load(null)
    }

    private fun dp(n: Int) = (n * resources.displayMetrics.density).roundToInt()
    private fun label(value: String, size: Float) = TextView(this).apply {
        text = value
        textSize = size
        gravity = Gravity.CENTER
        setTextColor(Color.rgb(36, 63, 49))
    }
    private fun button(value: String, action: () -> Unit) =
        Button(this, null, android.R.attr.borderlessButtonStyle).apply {
            text = value
            isAllCaps = false
            setOnClickListener { action() }
        }
    private fun row(vararg views: View) = LinearLayout(this).apply {
        views.forEach { addView(it, LinearLayout.LayoutParams(0, -2, 1f)) }
    }
    private fun hideControls() { controls.visibility = View.GONE }

    private fun load(uri: Uri?) {
        if (busy) return
        busy = true
        status.text = "Opening…"
        lifecycleScope.launch {
            var pending: Book? = null
            try {
                style = Style.decode(settings.data.first()[appearance])
                val loaded = books.load(uri) ?: return@launch
                pending = loaded
                lifecycle.withResumed {
                    val factory = EpubNavigatorFactory(loaded.publication)
                        .createFragmentFactory(initialLocator = loaded.start, initialPreferences = preferences())
                    val reader = factory.instantiate(classLoader, EpubNavigatorFragment::class.java.name)
                        as EpubNavigatorFragment
                    reader.addInputListener(object : InputListener {
                        override fun onTap(event: TapEvent): Boolean {
                            val x = event.point.x / pages.width
                            when {
                                controls.isVisible -> hideControls()
                                x < 1f / 3 -> reader.goBackward(false)
                                x > 2f / 3 -> reader.goForward(false)
                                else -> controls.isVisible = true
                            }
                            return true
                        }
                    })
                    supportFragmentManager.beginTransaction().replace(R.id.pages, reader).commitNow()
                    tracking?.cancel()
                    book?.publication?.close()
                    navigator = reader
                    book = loaded
                    pending = null
                    welcome.isVisible = false
                    hideControls()
                    applyColors()
                    chapters = Chapters(loaded.publication.readingOrder.map { it.href.toString() },
                        loaded.chapters.map { it.href.toString() to it.title })
                    chapter = 0
                    tracking = lifecycleScope.launch {
                        reader.currentLocator.collect { location ->
                            update(loaded, location)
                            settings.edit { it[bookmark(loaded.file.name)] = location.toJSON().toString() }
                        }
                    }
                }
                books.select(loaded)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                android.util.Log.w("Leaf", "Open failed", e)
                Toast.makeText(this@ReaderActivity,
                    "Couldn't open this book. Check the file and choose a DRM-free EPUB.", Toast.LENGTH_LONG).show()
            } finally {
                pending?.publication?.close()
                busy = false
                if (book == null) status.text = ""
                book?.let { update(it, navigator!!.currentLocator.value) }
            }
        }
    }

    private fun update(current: Book, location: Locator) {
        val fraction = location.locations.totalProgression ?: 0.0
        if (!progress.isPressed) {
            progress.isEnabled = current.positions.isNotEmpty()
            progress.progress = (fraction * 1000).roundToInt()
        }
        chapter = chapters.at(location.href.toString(), location.title, chapter)
        previous.isEnabled = chapter > 0
        next.isEnabled = chapter < current.chapters.lastIndex
        heading.text = current.chapters[chapter].title ?: current.publication.metadata.title
        status.text = "${(fraction * 100).roundToInt()}%    ·    Chapter ${chapter + 1} of ${current.chapters.size}"
    }

    private fun jump(index: Int) {
        val link = book?.chapters?.getOrNull(index) ?: return
        if (navigator?.go(link, false) == true) chapter = index
        hideControls()
    }

    private fun contents() {
        val current = book ?: return
        val names = current.chapters.mapIndexed { i, link -> link.title ?: "Chapter ${i + 1}" }
        AlertDialog.Builder(this).setTitle(current.publication.metadata.title)
            .setSingleChoiceItems(names.toTypedArray(), chapter) { dialog, index ->
                dialog.dismiss()
                jump(index)
            }.show()
    }

    private fun preferences() = EpubPreferences(
        fontFamily = FontFamily(listOf("serif", "sans-serif", "monospace")[style.font]),
        fontSize = style.size / 100.0, theme = listOf(Theme.LIGHT, Theme.SEPIA, Theme.DARK)[style.paper],
        lineHeight = listOf(1.25, 1.5, 1.8)[style.spacing],
        pageMargins = listOf(0.5, 1.0, 1.5)[style.margin],
        publisherStyles = false, scroll = false
    )

    private fun applyColors() {
        val dark = style.paper == 2
        val bg = Color.parseColor(listOf("#FFFFFF", "#FAF5E9", "#181818")[style.paper])
        val fg = if (dark) Color.WHITE else Color.rgb(36, 63, 49)
        controls.setBackgroundColor(bg)
        status.setBackgroundColor(bg)
        status.setTextColor(fg)
        heading.setTextColor(fg)
        controls.descendants.filterIsInstance<Button>().forEach {
            it.setTextColor(ColorStateList(arrayOf(intArrayOf(-android.R.attr.state_enabled), intArrayOf()),
                intArrayOf(Color.GRAY, fg)))
        }
        progress.progressTintList = ColorStateList.valueOf(fg)
        progress.thumbTintList = ColorStateList.valueOf(fg)
        WindowCompat.getInsetsController(window, pages).apply {
            isAppearanceLightStatusBars = !dark
            isAppearanceLightNavigationBars = !dark
        }
        (pages.parent.parent as View).setBackgroundColor(bg)
    }

    private fun appearanceDialog() {
        val panel = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val size = label("${style.size}%", 16f)
        fun change(value: Style) {
            style = value
            size.text = "${style.size}%"
            applyColors()
            navigator?.submitPreferences(preferences())
            lifecycleScope.launch { settings.edit { it[appearance] = value.encode() } }
        }
        panel.addView(row(button("A−") { change(style.resize(-10)) }, size,
            button("A+") { change(style.resize(10)) }))
        fun options(title: String, choices: List<String>, selected: Int, select: (Int) -> Unit) {
            val control = button("$title · ${choices[selected]}") {}
            control.setOnClickListener {
                AlertDialog.Builder(this).setTitle(title).setItems(choices.toTypedArray()) { _, index ->
                    control.text = "$title · ${choices[index]}"
                    select(index)
                }.show()
            }
            panel.addView(control)
        }
        options("Font", listOf("Serif", "Sans serif", "Monospace"), style.font) { change(style.copy(font = it)) }
        options("Paper", listOf("White", "Warm", "Dark"), style.paper) { change(style.copy(paper = it)) }
        options("Spacing", listOf("Compact", "Normal", "Relaxed"), style.spacing) { change(style.copy(spacing = it)) }
        options("Margins", listOf("Narrow", "Normal", "Wide"), style.margin) { change(style.copy(margin = it)) }
        AlertDialog.Builder(this).setTitle("Appearance").setView(ScrollView(this).apply { addView(panel) })
            .setPositiveButton("Done", null).show()
    }

    override fun onDestroy() {
        tracking?.cancel()
        super.onDestroy()
        book?.publication?.close()
    }
}
