package com.vygodomer.app

import android.app.Activity
import android.app.AlertDialog
import android.os.Bundle
import android.os.Build
import android.os.Environment
import android.content.ContentValues
import android.provider.MediaStore
import java.io.File
import java.io.FileOutputStream
import android.content.Context
import android.graphics.Color
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Rect
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.text.InputType
import android.text.TextWatcher
import android.text.Editable
import android.text.SpannableString
import android.text.style.ForegroundColorSpan
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.view.WindowInsets
import android.widget.*
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class MainActivity : Activity() {
    private fun createHeaderBrandBitmap(): Bitmap {
        val source = BitmapFactory.decodeResource(resources, R.drawable.vygodomer_brand_header) ?: return Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888)
        val w = source.width
        val h = source.height
        val pixels = IntArray(w * h)
        source.getPixels(pixels, 0, w, 0, 0, w, h)
        val transparent = BooleanArray(w * h)
        val queue = IntArray(w * h)
        var head = 0
        var tail = 0
        fun enqueue(index: Int) {
            if (!transparent[index]) {
                val color = pixels[index]
                val white = Color.red(color) >= 238 && Color.green(color) >= 238 && Color.blue(color) >= 238
                if (white) {
                    transparent[index] = true
                    queue[tail++] = index
                }
            }
        }
        for (x in 0 until w) { enqueue(x); enqueue((h - 1) * w + x) }
        for (y in 0 until h) { enqueue(y * w); enqueue(y * w + w - 1) }
        while (head < tail) {
            val i = queue[head++]
            val x = i % w
            val y = i / w
            if (x > 0) enqueue(i - 1)
            if (x < w - 1) enqueue(i + 1)
            if (y > 0) enqueue(i - w)
            if (y < h - 1) enqueue(i + w)
        }
        var minX = w; var minY = h; var maxX = 0; var maxY = 0
        for (i in pixels.indices) {
            if (transparent[i]) pixels[i] = Color.TRANSPARENT
            else {
                val x = i % w; val y = i / w
                if (x < minX) minX = x
                if (x > maxX) maxX = x
                if (y < minY) minY = y
                if (y > maxY) maxY = y
            }
        }
        val cleaned = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        cleaned.setPixels(pixels, 0, w, 0, 0, w, h)
        val cropped = Bitmap.createBitmap(cleaned, minX, minY, maxX - minX + 1, maxY - minY + 1)
        source.recycle()
        cleaned.recycle()
        return cropped
    }

    private data class Product(val name: EditText, val price: EditText, val amount: EditText, val card: LinearLayout)
    private data class DiscountProduct(val name: EditText, val price: EditText, val percent: EditText, val card: LinearLayout, val fieldsScroll: ScrollView)
    private val products = mutableListOf<Product>()
    private val discountProducts = mutableListOf<DiscountProduct>()
    private lateinit var discountStrip: LinearLayout
    private lateinit var discountCards: HorizontalScrollView
    private lateinit var discountVerticalCards: ScrollView
    private lateinit var discountPagerControls: LinearLayout
    private var lastDiscountChart = emptyList<Pair<String, Double>>()
    private var lastDiscountResults = emptyList<Triple<String, Double, Pair<Double, Double>>>()
    private lateinit var root: LinearLayout
    private lateinit var resultBox: LinearLayout
    private var resultPanelContainer: View? = null
    private lateinit var workArea: LinearLayout
    private lateinit var productStrip: LinearLayout
    private lateinit var historyPanel: LinearLayout
    private lateinit var bottomBar: LinearLayout
    private lateinit var unitRowView: LinearLayout
    private var keyboardShiftViews = emptyList<View>()
    private var keyboardShiftCards: View? = null
    private var keyboardShiftUnitRow: View? = null
    private var keyboardShiftApplied = 0f
    private var keyboardWasVisible = false
    private val productFieldScrolls = mutableListOf<ScrollView>()
    private lateinit var historyButton: Button
    private lateinit var unitSpinner: Spinner
    private lateinit var horizontalCards: HorizontalScrollView
    private lateinit var verticalCards: ScrollView
    private lateinit var modeButton: Button
    private lateinit var pagerControls: LinearLayout
    private var allProductsMode = false
    private var currentTab = 0
    private var historyOpen = false
    private var resultPlain = ""
    private var chartMode = false
    // 0 — таблица, 1 — карточки, 2 — диаграмма. Режимы хранятся отдельно для вкладок.
    private var resultDisplayMode = 0
    private var resultExpanded = false
    private var comparisonSortIndex = 0
    private var discountSortIndex = 0
    private var lastComparison = emptyList<Pair<String, Double>>()
    private val prefs by lazy { getSharedPreferences("vygodomer_history", Context.MODE_PRIVATE) }
    private var darkTheme = false
    private var themeIndex = 0
    private var languageIndex = 1
    private var bg = Color.rgb(22, 34, 48)
    private var panel = Color.rgb(34, 49, 65)
    private var panel2 = Color.rgb(43, 60, 77)
    private var white = Color.rgb(235, 243, 248)
    private var muted = Color.rgb(157, 176, 190)
    private var green = Color.rgb(67, 220, 142)
    private var greenSoft = Color.rgb(37, 91, 72)
    private var blue = Color.rgb(72, 143, 205)
    private var headerColor = Color.rgb(18, 105, 67)
    private val units = arrayOf("граммы (г)", "килограммы (кг)", "миллилитры (мл)", "литры (л)", "штуки (шт)")

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_NOTHING)
        currentTab = savedInstanceState?.getInt("tab") ?: 0
        darkTheme = prefs.getBoolean("dark_theme", false)
        themeIndex = prefs.getInt("theme_index", 0).coerceIn(0, 11)
        val savedLanguage = prefs.getInt("language_index", 1)
        languageIndex = if (savedLanguage == 2) 2 else 1
        applyThemeColors()
        resultPlain = prefs.getString(if (currentTab == 0) "last_result" else "last_discount_result", "") ?: ""
        buildScreen()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putInt("tab", currentTab)
        super.onSaveInstanceState(outState)
    }

    private fun buildScreen() {
        products.clear()
        discountProducts.clear()
        allProductsMode = false
        productFieldScrolls.clear()
        root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(12), dp(7), dp(12), dp(8))
            setBackgroundColor(bg)
        }
        val tabs = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dp(2), 0, dp(7))
        }
        tabs.addView(tabButton(tr("СРАВНЕНИЕ"), 0), LinearLayout.LayoutParams(0, dp(42), 1f).apply { rightMargin = dp(3) })
        tabs.addView(tabButton(tr("СКИДКА"), 1), LinearLayout.LayoutParams(0, dp(42), 1f).apply { leftMargin = dp(3); rightMargin = dp(3) })
        tabs.addView(actionButton("◐", false) { switchTheme() }, LinearLayout.LayoutParams(dp(40), dp(40)).apply { leftMargin = dp(3) })
        tabs.addView(actionButton("🎨", false) { nextColorScheme() }, LinearLayout.LayoutParams(dp(40), dp(40)).apply { leftMargin = dp(3) })
        tabs.addView(actionButton("⚙", false) { showSettings() }, LinearLayout.LayoutParams(dp(40), dp(40)).apply { leftMargin = dp(3) })
        root.addView(tabs)

        resultBox = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(12), dp(9), dp(12), dp(9))
            background = rounded(panel, panel2, 14)
        }
        val displayKey = if (currentTab == 0) "comparison_display_mode" else "discount_display_mode"
        resultDisplayMode = if (prefs.contains(displayKey)) prefs.getInt(displayKey, 0).coerceIn(0, 2)
            else if (prefs.getBoolean("best_choice_chart", false)) 2 else 0
        chartMode = resultDisplayMode == 2
        val stored = prefs.getString(if (currentTab == 0) "last_result" else "last_discount_result", "") ?: ""
        resultBox.addView(text(stored.ifBlank { tr("Результат появится здесь после расчёта.") }, 14, true, if (stored.isBlank()) muted else green))
        if (currentTab == 1) {
            // Keep the discount result panel fixed in the screen layout.
            // Only its data viewport scrolls; the panel itself never moves or
            // changes height when rows are added or the chart is displayed.
            resultPanelContainer = resultBox
            root.addView(resultBox, LinearLayout.LayoutParams(-1, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(6) })
        } else {
            resultPanelContainer = resultBox
            root.addView(resultBox, LinearLayout.LayoutParams(-1, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(6) })
        }

        historyPanel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            visibility = if (historyOpen) View.VISIBLE else View.GONE
            setPadding(dp(7), dp(6), dp(7), dp(6))
            background = rounded(panel, panel2, 12)
        }
        workArea = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER_HORIZONTAL }
        root.addView(workArea, LinearLayout.LayoutParams(-1, 0, 1f))

        if (currentTab == 0) {
            buildComparison()
            if (stored.isNotBlank()) {
                val restored = products.mapNotNull { p ->
                    val price = number(p.price)
                    val amount = number(p.amount)
                    if (price != null && amount != null && price > 0 && amount > 0)
                        p.name.text.toString().trim() to (price / amount)
                    else null
                }.sortedBy { it.second }
                if (restored.size >= 2) renderComparison(restored)
            }
        } else {
            buildDiscount()
            // Rebuild the structured discount result from the saved product fields
            // whenever the user returns to this tab. The plain history string is
            // not a substitute for the five-column result table.
            if (stored.isNotBlank()) {
                val restoredResults = discountProducts.mapNotNull { product ->
                    val price = number(product.price)
                    val percent = number(product.percent)
                    if (price != null && percent != null &&
                        product.name.text.isNotBlank() && price > 0 && percent in 0.0..100.0
                    ) {
                        Triple(
                            product.name.text.toString().trim(),
                            price,
                            Pair(percent, price * percent / 100.0)
                        )
                    } else null
                }
                if (restoredResults.isNotEmpty()) renderDiscountResults(restoredResults)
            }
        }

        // Журнал расположен внизу экрана — непосредственно над панелью действий.
        root.addView(historyPanel, LinearLayout.LayoutParams(-1, dp(116)).apply { topMargin = dp(5) })
        buildBottomBar()
        setContentView(root)
        // При открытии клавиатуры поднимаем верхние блоки и карточки:
        // нижняя граница карточки совмещается с верхним краем клавиатуры.
        // Журнал и нижняя панель остаются на исходных координатах.
        root.clipChildren = false
        root.clipToPadding = false
        // Карточки при вертикальном листании должны оставаться внутри
        // рабочей области: не заходить под верхнюю шапку и нижние панели.
        workArea.clipChildren = true
        workArea.clipToPadding = true
        if (::horizontalCards.isInitialized) {
            horizontalCards.clipChildren = false
            horizontalCards.clipToPadding = false
        }
        if (::verticalCards.isInitialized) {
            verticalCards.clipChildren = true
            verticalCards.clipToPadding = true
        }
        if (::discountVerticalCards.isInitialized) {
            discountVerticalCards.clipChildren = true
            discountVerticalCards.clipToPadding = true
        }
        // Keep the result table attached to the header while the active
        // input card is lifted above the keyboard. Both move by the same amount.
        keyboardShiftViews = listOf(tabs, resultBox)
        keyboardShiftUnitRow = if (::unitRowView.isInitialized) unitRowView else null
        keyboardShiftCards = when (currentTab) { 0 -> if (::horizontalCards.isInitialized) (if (allProductsMode) verticalCards else horizontalCards) else null; else -> if (::discountCards.isInitialized) (if (allProductsMode && ::discountVerticalCards.isInitialized) discountVerticalCards else discountCards) else null }
        keyboardShiftApplied = 0f
        keyboardWasVisible = false
        root.viewTreeObserver.addOnGlobalLayoutListener {
            updateKeyboardCardPosition(root)
        }
    }

    private fun updateKeyboardCardPosition(container: View) {
        if (!container.isAttachedToWindow) return

        val visibleFrame = Rect()
        container.getWindowVisibleDisplayFrame(visibleFrame)
        val rootView = container.rootView
        val rootLocation = IntArray(2)
        rootView.getLocationOnScreen(rootLocation)
        val rootBottom = rootLocation[1] + rootView.height

        // On Android 11+ read the actual IME inset. The visible-frame fallback
        // is retained for Android 6–10.
        val imeBottom = if (Build.VERSION.SDK_INT >= 30) {
            rootView.rootWindowInsets?.getInsets(WindowInsets.Type.ime())?.bottom ?: 0
        } else 0
        val keyboardTop = if (imeBottom > dp(140)) rootBottom - imeBottom else visibleFrame.bottom
        val keyboardVisible = (rootBottom - keyboardTop) > dp(140)

        val cards = keyboardShiftCards
        // Use the card that actually owns the focused field. In the discount tab
        // the pager can be on a later product, so using the first card may measure
        // an off-screen child and leave the visible card behind the keyboard.
        val activeCard = if (currentTab == 0) {
            products.firstOrNull { it.name.hasFocus() || it.price.hasFocus() || it.amount.hasFocus() }?.card
                ?: products.firstOrNull()?.card
        } else {
            discountProducts.firstOrNull { it.name.hasFocus() || it.price.hasFocus() || it.percent.hasFocus() }?.card
                ?: discountProducts.firstOrNull()?.card
        }
        val shift = if (keyboardVisible && cards != null && activeCard != null) {
            val cardLocation = IntArray(2)
            activeCard.getLocationOnScreen(cardLocation)
            // Restore the previous translation before calculating the new offset.
            val naturalCardBottom = cardLocation[1] + activeCard.height + keyboardShiftApplied
            val requiredShift = (naturalCardBottom - keyboardTop).coerceAtLeast(0f)
            // Both tabs move the active product card fully above the keyboard.
            // The comparison tab uses the same unclamped movement as discounts.
            requiredShift
        } else 0f

        val delta = shift - keyboardShiftApplied
        if (delta != 0f) {
            keyboardShiftViews.forEach { it.translationY -= delta }
            keyboardShiftUnitRow?.translationY = (keyboardShiftUnitRow?.translationY ?: 0f) - delta
            cards?.translationY = (cards?.translationY ?: 0f) - delta
            keyboardShiftApplied = shift
        }

        // Reveal the focused input once the keyboard has actually appeared.
        // This keeps the active value field inside the card's own viewport.
        if (keyboardVisible && !keyboardWasVisible) {
            val focused: EditText?
            val scroller: ScrollView?
            if (currentTab == 0) {
                val index = products.indexOfFirst { it.name.hasFocus() || it.price.hasFocus() || it.amount.hasFocus() }
                val product = products.getOrNull(index)
                focused = product?.let { when { it.name.hasFocus() -> it.name; it.price.hasFocus() -> it.price; else -> it.amount } }
                scroller = productFieldScrolls.getOrNull(index)
            } else {
                val product = discountProducts.firstOrNull { it.name.hasFocus() || it.price.hasFocus() || it.percent.hasFocus() }
                focused = product?.let { when { it.name.hasFocus() -> it.name; it.price.hasFocus() -> it.price; else -> it.percent } }
                scroller = product?.fieldsScroll
            }
            if (focused != null && scroller != null) scroller.post {
                val rect = Rect(0, 0, focused.width, focused.height)
                (scroller.getChildAt(0) as? ViewGroup)?.let { fields ->
                    fields.offsetDescendantRectToMyCoords(focused, rect)
                    scroller.requestChildRectangleOnScreen(fields, rect, true)
                }
            }
        }
        keyboardWasVisible = keyboardVisible
    }

    private fun buildComparison() {
        val unitRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        unitRowView = unitRow
        unitRow.addView(text(tr("ЕДИНИЦА ИЗМЕРЕНИЯ"), 11, true, muted), LinearLayout.LayoutParams(0, dp(42), 1f))
        unitSpinner = Spinner(this).apply {
            adapter = themedAdapter(localizedUnits(), compact = true); setPopupBackgroundDrawable(rounded(panel, panel2, 10))
            setSelection(prefs.getInt("unit", 0).coerceIn(units.indices))
            onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
                override fun onNothingSelected(parent: AdapterView<*>?) {}
                override fun onItemSelected(parent: AdapterView<*>?, view: View?, position: Int, id: Long) { prefs.edit().putInt("unit", position).apply() }
            }
        }
        unitRow.addView(unitSpinner, LinearLayout.LayoutParams(0, dp(22), 0.425f)); workArea.addView(unitRow, match())
        productStrip = LinearLayout(this).apply { orientation = if (allProductsMode) LinearLayout.VERTICAL else LinearLayout.HORIZONTAL; gravity = Gravity.TOP }
        horizontalCards = HorizontalScrollView(this).apply { isFillViewport = false; isHorizontalScrollBarEnabled = true }
        verticalCards = ScrollView(this).apply { isFillViewport = false; isVerticalScrollBarEnabled = true }
        if (allProductsMode) { verticalCards.addView(productStrip); enableOneCardSnapping(verticalCards, productStrip) } else horizontalCards.addView(productStrip)
        workArea.addView(if (allProductsMode) verticalCards else horizontalCards, LinearLayout.LayoutParams(-1, 0, 1f).apply { topMargin = dp(5) })
        pagerControls = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        val pageLabel = text(tr("ТОВАРЫ") + " · 1", 10, true, muted).apply { gravity = Gravity.CENTER }
        pagerControls.addView(actionButton("‹", false) { horizontalCards.smoothScrollTo((horizontalCards.scrollX - horizontalCards.width).coerceAtLeast(0), 0) }, LinearLayout.LayoutParams(dp(42), dp(30)))
        pagerControls.addView(pageLabel, LinearLayout.LayoutParams(0, dp(30), 1f))
        pagerControls.addView(actionButton("›", false) { horizontalCards.smoothScrollTo(horizontalCards.scrollX + horizontalCards.width, 0) }, LinearLayout.LayoutParams(dp(42), dp(30)))
        workArea.addView(pagerControls)
        horizontalCards.setOnScrollChangeListener { _, x, _, _, _ ->
            val currentIndex = (0 until productStrip.childCount)
                .minByOrNull { index -> kotlin.math.abs(productStrip.getChildAt(index).left - x) } ?: 0
            pageLabel.text = tr("ТОВАРЫ") + " · " + (currentIndex + 1).coerceIn(1, products.size) + "/" + products.size
        }
        val saved = loadProducts()
        if (saved.isEmpty()) { addProduct(tr("ТОВАР") + " 1", "", ""); addProduct(tr("ТОВАР") + " 2", "", "") }
        else saved.forEach { addProduct(localizeGeneratedProductName(it.optString("name")), it.optString("price"), it.optString("amount")) }
        pageLabel.text = tr("ТОВАРЫ") + " · 1/" + products.size
        switchProductDisplay()
    }

    private fun switchProductDisplay() {
        if (!::productStrip.isInitialized || !::horizontalCards.isInitialized || !::verticalCards.isInitialized) return
        (productStrip.parent as? ViewGroup)?.removeView(productStrip)
        productStrip.orientation = if (allProductsMode) LinearLayout.VERTICAL else LinearLayout.HORIZONTAL
        products.forEach { p -> (p.card.layoutParams as? LinearLayout.LayoutParams)?.let { lp -> lp.width = if (allProductsMode) ViewGroup.LayoutParams.MATCH_PARENT else dp((resources.displayMetrics.widthPixels / resources.displayMetrics.density).toInt() - 58); lp.rightMargin = if (allProductsMode) 0 else dp(8); lp.bottomMargin = if (allProductsMode) dp(8) else 0; p.card.layoutParams = lp } }
        if (allProductsMode) verticalCards.addView(productStrip) else horizontalCards.addView(productStrip)
        verticalCards.visibility = if (allProductsMode) View.VISIBLE else View.GONE
        horizontalCards.visibility = if (allProductsMode) View.GONE else View.VISIBLE
        if (::pagerControls.isInitialized) pagerControls.visibility = if (allProductsMode) View.GONE else View.VISIBLE
     }
    private fun buildDiscount() {
        workArea.addView(text(tr("РАСЧЁТ СКИДКИ"), 12, true, muted))
        discountStrip = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.TOP
            clipChildren = false
            clipToPadding = false
        }
        discountCards = HorizontalScrollView(this).apply {
            isFillViewport = false
            isHorizontalScrollBarEnabled = true
            clipChildren = false
            clipToPadding = false
            addView(discountStrip)
        }
        discountVerticalCards = ScrollView(this).apply {
            isFillViewport = false
            isVerticalScrollBarEnabled = true
            clipChildren = false
            clipToPadding = false
            visibility = if (allProductsMode) View.VISIBLE else View.GONE
        }
        workArea.addView(discountCards, LinearLayout.LayoutParams(-1, 0, 1f).apply { topMargin = dp(8) })
        workArea.addView(discountVerticalCards, LinearLayout.LayoutParams(-1, 0, 1f).apply { topMargin = dp(8) })
        discountCards.visibility = if (allProductsMode) View.GONE else View.VISIBLE
        discountPagerControls = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        val discountPageLabel = text(tr("ТОВАРЫ") + " · 1", 10, true, muted).apply { gravity = Gravity.CENTER }
        discountPagerControls.addView(actionButton("‹", false) { discountCards.smoothScrollTo((discountCards.scrollX - discountCards.width).coerceAtLeast(0), 0) }, LinearLayout.LayoutParams(dp(42), dp(30)))
        discountPagerControls.addView(discountPageLabel, LinearLayout.LayoutParams(0, dp(30), 1f))
        discountPagerControls.addView(actionButton("›", false) { discountCards.smoothScrollTo(discountCards.scrollX + discountCards.width, 0) }, LinearLayout.LayoutParams(dp(42), dp(30)))
        workArea.addView(discountPagerControls)
        discountPagerControls.visibility = if (allProductsMode) View.GONE else View.VISIBLE
        discountCards.setOnScrollChangeListener { _, x, _, _, _ ->
            val currentIndex = (0 until discountStrip.childCount)
                .minByOrNull { index -> kotlin.math.abs(discountStrip.getChildAt(index).left - x) } ?: 0
            discountPageLabel.text = tr("ТОВАРЫ") + " · " + (currentIndex + 1).coerceIn(1, discountProducts.size) + "/" + discountProducts.size
        }
        val saved = loadDiscountProducts()
        if (saved.isEmpty()) {
            val legacyPrice = prefs.getString("discount_price", "") ?: ""
            val legacyPercent = prefs.getString("discount_percent", "") ?: ""
            addDiscountProduct(tr("ТОВАР") + " 1", legacyPrice, legacyPercent)
        } else {
            saved.forEach {
                addDiscountProduct(
                    localizeGeneratedProductName(it.optString("name")),
                    it.optString("price"),
                    it.optString("percent")
                )
            }
        }
        discountPageLabel.text = tr("ТОВАРЫ") + " · 1/" + discountProducts.size
        switchDiscountDisplay()
    }

    private fun switchDiscountDisplay() {
        if (!::discountStrip.isInitialized || !::discountCards.isInitialized || !::discountVerticalCards.isInitialized) return
        (discountStrip.parent as? ViewGroup)?.removeView(discountStrip)
        discountStrip.orientation = if (allProductsMode) LinearLayout.VERTICAL else LinearLayout.HORIZONTAL
        val cardWidth = (resources.displayMetrics.widthPixels / resources.displayMetrics.density).toInt() - 58
        discountProducts.forEach { product ->
            (product.card.layoutParams as? LinearLayout.LayoutParams)?.let { lp ->
                lp.width = if (allProductsMode) ViewGroup.LayoutParams.MATCH_PARENT else dp(cardWidth)
                lp.rightMargin = if (allProductsMode) 0 else dp(8)
                lp.bottomMargin = if (allProductsMode) dp(8) else 0
                product.card.layoutParams = lp
            }
        }
        if (allProductsMode) { discountVerticalCards.addView(discountStrip); enableOneCardSnapping(discountVerticalCards, discountStrip) } else discountCards.addView(discountStrip)
        discountCards.visibility = if (allProductsMode) View.GONE else View.VISIBLE
        discountVerticalCards.visibility = if (allProductsMode) View.VISIBLE else View.GONE
        if (::discountPagerControls.isInitialized) discountPagerControls.visibility = if (allProductsMode) View.GONE else View.VISIBLE
    }

    private fun addDiscountProduct(label: String, priceValue: String, percentValue: String) {
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(8), dp(7), dp(8), dp(7))
            background = rounded(panel, panel2, 14)
        }
        val index = discountProducts.size + 1
        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(2), 0, 0, dp(4))
        }
        val numberBadge = TextView(this).apply {
            text = "$index"
            textSize = 13f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            background = rounded(green, green, 18)
        }
        header.addView(numberBadge, LinearLayout.LayoutParams(dp(30), dp(30)).apply { rightMargin = dp(8) })
        header.addView(text(tr("ТОВАР") + " $index", 14, true, green), LinearLayout.LayoutParams(0, dp(34), 1f))
        val remove = Button(this).apply {
            text = "⌫"
            isAllCaps = false
            textSize = 15f
            setTextColor(if (darkTheme) Color.rgb(226, 150, 150) else Color.rgb(165, 76, 76))
            minWidth = 0; minimumWidth = 0; minHeight = 0; minimumHeight = 0
            setPadding(0, 0, 0, 0)
            background = rounded(
                if (darkTheme) Color.rgb(75, 48, 52) else Color.rgb(250, 238, 238),
                if (darkTheme) Color.rgb(95, 58, 62) else Color.rgb(235, 215, 215), 10
            )
            setOnClickListener {
                if (discountProducts.size <= 1) {
                    toast(tr("Для расчёта скидки нужен минимум один товар."))
                    return@setOnClickListener
                }
                discountProducts.removeAll { it.card === card }
                discountStrip.removeView(card)
                renumberDiscountProducts()
                persistDiscount()
            }
        }
        header.addView(remove, LinearLayout.LayoutParams(dp(28), dp(26)))
        card.addView(header)
        val separator = View(this).apply {
            setBackgroundColor(if (darkTheme) Color.rgb(61, 82, 72) else Color.rgb(218, 229, 222))
        }
        card.addView(separator, LinearLayout.LayoutParams(-1, dp(1)).apply { bottomMargin = dp(5) })

        val name = field(tr("Название товара"), false).apply { setText(label) }
        val price = field(tr("Цена до скидки"), true).apply { setText(priceValue) }
        val percent = field(tr("Скидка в процентах"), true).apply { setText(percentValue) }
        val fieldsScroll = ScrollView(this).apply {
            isFillViewport = false
            isVerticalScrollBarEnabled = true
            isSmoothScrollingEnabled = true
            overScrollMode = View.OVER_SCROLL_IF_CONTENT_SCROLLS
            clipToPadding = false
        }
        val fields = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        fields.addView(name, match().apply { bottomMargin = dp(5) })
        val priceDiscountRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        val priceColumn = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        priceColumn.addView(text(tr("ЦЕНА ДО СКИДКИ"), 9, true, muted).apply { setPadding(dp(2), 0, 0, dp(2)) })
        priceColumn.addView(price, match())
        val percentColumn = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        percentColumn.addView(text(tr("СКИДКА, %"), 9, true, muted).apply { setPadding(dp(2), 0, 0, dp(2)) })
        percentColumn.addView(percent, match())
        priceDiscountRow.addView(priceColumn, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.8f).apply { rightMargin = dp(7) })
        priceDiscountRow.addView(percentColumn, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 0.7f))
        fields.addView(priceDiscountRow)
        fieldsScroll.addView(fields)
        listOf(name, price, percent).forEach { input ->
            input.setOnFocusChangeListener { focusedView, hasFocus ->
                if (hasFocus) {
                    // Keep calculated results visible while the user edits or
                    // swipes between product cards. Focus must never hide the
                    // result panel; only the input viewport is adjusted.
                    fieldsScroll.post {
                        val rect = Rect(0, 0, focusedView.width, focusedView.height)
                        fields.offsetDescendantRectToMyCoords(focusedView, rect)
                        fieldsScroll.requestChildRectangleOnScreen(fields, rect, true)
                    }
                }
            }
        }
        card.addView(fieldsScroll, LinearLayout.LayoutParams(-1, dp(112)))
        discountProducts.add(DiscountProduct(name, price, percent, card, fieldsScroll))
        val cardWidth = (resources.displayMetrics.widthPixels / resources.displayMetrics.density).toInt() - 58
        discountStrip.addView(card, LinearLayout.LayoutParams(if (allProductsMode) ViewGroup.LayoutParams.MATCH_PARENT else dp(cardWidth), ViewGroup.LayoutParams.WRAP_CONTENT)
            .apply { rightMargin = if (allProductsMode) 0 else dp(8); bottomMargin = if (allProductsMode) dp(8) else 0 })
        val watcher = object : TextWatcher {
            override fun beforeTextChanged(value: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(value: CharSequence?, start: Int, before: Int, count: Int) { persistDiscount() }
            override fun afterTextChanged(value: Editable?) {}
        }
        name.addTextChangedListener(watcher)
        price.addTextChangedListener(watcher)
        percent.addTextChangedListener(watcher)
    }

    private fun renumberDiscountProducts() {
        discountProducts.forEachIndexed { index, product ->
            val header = product.card.getChildAt(0) as LinearLayout
            (header.getChildAt(0) as TextView).text = "${index + 1}"
            (header.getChildAt(1) as TextView).text = tr("ТОВАР") + " ${index + 1}"
        }
    }

    private fun localizeGeneratedProductName(name: String): String {
        if (languageIndex == 2 && name.matches(Regex("Товар\\s+\\d+"))) return name.replaceFirst("Товар", "Product")
        return name
    }

    private fun addProduct(label: String, priceValue: String, amountValue: String) {
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(10), dp(9), dp(10), dp(9))
            background = rounded(panel, panel2, 14)
        }
        val index = products.size + 1
        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(2), 0, 0, dp(4))
        }
        val numberBadge = TextView(this).apply {
            text = "$index"
            textSize = 13f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            background = rounded(green, green, 18)
        }
        header.addView(numberBadge, LinearLayout.LayoutParams(dp(30), dp(30)).apply { rightMargin = dp(8) })
        header.addView(text(tr("ТОВАР") + " $index", 14, true, green), LinearLayout.LayoutParams(0, dp(34), 1f))
        val remove = Button(this).apply {
            text = "⌫"; isAllCaps = false; textSize = 15f; setTextColor(if (darkTheme) Color.rgb(226, 150, 150) else Color.rgb(165, 76, 76))
            minWidth = 0; minimumWidth = 0; minHeight = 0; minimumHeight = 0
            setPadding(0, 0, 0, 0)
            background = rounded(if (darkTheme) Color.rgb(75, 48, 52) else Color.rgb(250, 238, 238), if (darkTheme) Color.rgb(95, 58, 62) else Color.rgb(235, 215, 215), 10)
            setOnClickListener {
                if (products.size <= 2) { toast(tr("Для сравнения нужно минимум два товара.")); return@setOnClickListener }
                products.removeAll { it.card === card }
                productStrip.removeView(card)
                renumberProducts()
                persistProducts()
            }
        }
        header.addView(remove, LinearLayout.LayoutParams(dp(28), dp(26)))
        card.addView(header)
        val separator = View(this).apply { setBackgroundColor(if (darkTheme) Color.rgb(61, 82, 72) else Color.rgb(218, 229, 222)) }
        card.addView(separator, LinearLayout.LayoutParams(-1, dp(1)).apply { bottomMargin = dp(5) })
        val name = field(tr("Название товара"), false).apply { setText(label) }
        val price = field(tr("Цена"), true).apply { setText(priceValue) }
        val amount = field(tr("Количество"), true).apply { setText(amountValue) }
        // Карточка остаётся в обычном размере. При появлении клавиатуры
        // Android сжимает окно (adjustResize), а внутренний ScrollView
        // прокручивает только содержимое карточки к активному полю.
        val fieldsScroll = ScrollView(this).apply {
            isFillViewport = false
            isVerticalScrollBarEnabled = true
            isSmoothScrollingEnabled = true
            overScrollMode = View.OVER_SCROLL_IF_CONTENT_SCROLLS
            clipToPadding = false
        }
        val fields = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        fields.addView(name, match().apply { bottomMargin = dp(5) })
        val priceAmountRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        val priceColumn = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        priceColumn.addView(text(tr("ЦЕНА"), 9, true, muted).apply { setPadding(dp(2), 0, 0, dp(2)) })
        priceColumn.addView(price, match())
        val amountColumn = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        amountColumn.addView(text(tr("КОЛИЧЕСТВО"), 9, true, muted).apply { setPadding(dp(2), 0, 0, dp(2)) })
        amountColumn.addView(amount, match())
        priceAmountRow.addView(priceColumn, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.15f).apply { rightMargin = dp(7) })
        priceAmountRow.addView(amountColumn, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        fields.addView(priceAmountRow)
        fieldsScroll.addView(fields)
        listOf(name, price, amount).forEach { input ->
            input.setOnFocusChangeListener { focusedView, hasFocus ->
                if (hasFocus) {
                    fieldsScroll.post {
                        val rect = Rect(0, 0, focusedView.width, focusedView.height)
                        fields.offsetDescendantRectToMyCoords(focusedView, rect)
                        fieldsScroll.requestChildRectangleOnScreen(fields, rect, true)
                    }
                }
            }
        }
        productFieldScrolls.add(fieldsScroll)
        card.addView(fieldsScroll, LinearLayout.LayoutParams(-1, dp(112)))
        val p = Product(name, price, amount, card)
        products.add(p)
        val cardWidth = (resources.displayMetrics.widthPixels / resources.displayMetrics.density).toInt() - 58
        productStrip.addView(card, LinearLayout.LayoutParams(if (allProductsMode) ViewGroup.LayoutParams.MATCH_PARENT else dp(cardWidth), ViewGroup.LayoutParams.WRAP_CONTENT).apply { rightMargin = if (allProductsMode) 0 else dp(8); bottomMargin = if (allProductsMode) dp(8) else 0 })
        val saveWatcher = object : TextWatcher {
            override fun beforeTextChanged(value: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(value: CharSequence?, start: Int, before: Int, count: Int) { persistProducts() }
            override fun afterTextChanged(value: Editable?) {}
        }
        name.addTextChangedListener(saveWatcher)
        price.addTextChangedListener(saveWatcher)
        amount.addTextChangedListener(saveWatcher)
    }

    private fun renumberProducts() {
        products.forEachIndexed { index, p ->
            val header = p.card.getChildAt(0) as LinearLayout
            (header.getChildAt(0) as TextView).text = "${index + 1}"
            (header.getChildAt(1) as TextView).text = tr("ТОВАР") + " ${index + 1}"
        }
    }

    private fun buildBottomBar() {
        val bar = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(2), dp(5), dp(2), dp(2)); background = rounded(bg, bg, 0) }
        bottomBar = bar
        val actionRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        val calculate = actionButton(tr("РАССЧИТАТЬ"), true) { if (currentTab == 0) compareProducts() else calculateDiscount() }
        calculate.textSize = 18f
        actionRow.addView(calculate, LinearLayout.LayoutParams(0, dp(62), 2f).apply { rightMargin = dp(5) })
        if (currentTab == 0) {
            actionRow.addView(actionButton("+  " + tr("ДОБАВИТЬ ТОВАР"), false) { addProduct(tr("ТОВАР") + " " + (products.size + 1), "", ""); horizontalCards.post { horizontalCards.fullScroll(View.FOCUS_RIGHT) }; persistProducts() }, LinearLayout.LayoutParams(0, dp(62), 1f).apply { leftMargin = dp(5) })
        } else {
            actionRow.addView(actionButton("+  " + tr("ДОБАВИТЬ ТОВАР"), false) {
                addDiscountProduct(tr("ТОВАР") + " " + (discountProducts.size + 1), "", "")
                discountCards.post { discountCards.fullScroll(View.FOCUS_RIGHT) }
                persistDiscount()
            }, LinearLayout.LayoutParams(0, dp(62), 1f).apply { leftMargin = dp(5) })
        }
        bar.addView(actionRow, LinearLayout.LayoutParams(-1, dp(62)).apply { leftMargin = dp(8); rightMargin = dp(8); bottomMargin = dp(4) })
        val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER }
        historyButton = actionButton("▤  " + tr("ЖУРНАЛ"), false) { toggleHistory() }
        if (currentTab == 0) {
            row.addView(actionButton("↺  " + tr("ОЧИСТИТЬ"), false) { clearComparison() }, LinearLayout.LayoutParams(0, dp(42), 1f).apply { rightMargin = dp(4) })
            row.addView(historyButton, LinearLayout.LayoutParams(0, dp(42), 1f).apply { leftMargin = dp(4) })
        } else {
            row.addView(actionButton("↺  " + tr("ОЧИСТИТЬ"), false) { clearDiscount() }, LinearLayout.LayoutParams(0, dp(42), 1f).apply { rightMargin = dp(4) })
            row.addView(historyButton, LinearLayout.LayoutParams(0, dp(42), 1f).apply { leftMargin = dp(4) })
        }
        bar.addView(row); root.addView(bar)
    }
    private fun compareProducts() {
        if (products.size < 2) { toast(tr("Добавь минимум два товара.")); return }
        val values = mutableListOf<Pair<String, Double>>()
        products.forEachIndexed { i, p ->
            val price = number(p.price); val amount = number(p.amount)
            if (p.name.text.toString().isBlank() || price == null || amount == null || price <= 0 || amount <= 0) {
                toast(tr("Заполни название, цену и количество товара") + " ${i + 1}."); return
            }
            values.add(p.name.text.toString().trim() to (price / amount))
        }
        val sorted = values.sortedWith(compareBy<Pair<String, Double>> { it.second }.thenBy { it.first.lowercase() })
        renderComparison(sorted)
        prefs.edit().putString("last_result", resultPlain).apply()
        persistProducts()
        autoSaveHistory(0, resultPlain)
    }

    // Отрисовка результата вынесена отдельно: её можно повторно вызвать
    // при запуске приложения и восстановлении записи из журнала.
    private fun sortComparisonResults(items: List<Pair<String, Double>>): List<Pair<String, Double>> =
        when (comparisonSortIndex) {
            1 -> items.sortedWith(compareByDescending<Pair<String, Double>> { it.second }.thenBy { it.first.lowercase() })
            2 -> items.sortedWith(compareBy<Pair<String, Double>> { it.first.lowercase() }.thenBy { it.second })
            else -> items.sortedWith(compareBy<Pair<String, Double>> { it.second }.thenBy { it.first.lowercase() })
        }

    private fun showComparisonSort() {
        val choices = arrayOf(tr("Сначала самая низкая цена"), tr("Сначала самая высокая цена"), tr("Название А–Я"))
        showThemedSortDialog(choices, comparisonSortIndex) { which ->
            comparisonSortIndex = which
            renderComparison(sortComparisonResults(lastComparison))
        }
    }

    private fun showThemedSortDialog(choices: Array<String>, selected: Int, onSelect: (Int) -> Unit) {
        val dialog = AlertDialog.Builder(this)
            .setTitle(tr("Сортировка результатов"))
            .setSingleChoiceItems(choices, selected) { d, which -> onSelect(which); d.dismiss() }
            .setNegativeButton(tr("ОТМЕНА"), null)
            .create()
        dialog.setOnShowListener {
            dialog.window?.setBackgroundDrawable(rounded(panel, panel2, 16))
            dialog.window?.setDimAmount(0.45f)
            dialog.getButton(AlertDialog.BUTTON_NEGATIVE)?.setTextColor(green)
            val list = dialog.listView
            list.setBackgroundColor(panel)
            list.divider = android.graphics.drawable.ColorDrawable(panel2)
            list.dividerHeight = dp(1)
            for (i in 0 until list.childCount) {
                val row = list.getChildAt(i)
                if (row is android.widget.CheckedTextView) {
                    row.setTextColor(if (darkTheme) Color.WHITE else Color.rgb(35, 48, 43))
                    row.setCheckMarkTintList(android.content.res.ColorStateList.valueOf(green))
                }
            }
        }
        dialog.show()
    }

    private fun sortDiscountResults(items: List<Triple<String, Double, Pair<Double, Double>>>): List<Triple<String, Double, Pair<Double, Double>>> =
        when (discountSortIndex) {
            1 -> items.sortedWith(compareByDescending<Triple<String, Double, Pair<Double, Double>>> { it.third.second }.thenByDescending { it.third.first }.thenBy { it.second - it.third.second }.thenBy { it.first.lowercase() })
            2 -> items.sortedWith(compareBy<Triple<String, Double, Pair<Double, Double>>> { it.second - it.third.second }.thenByDescending { it.third.first }.thenBy { it.first.lowercase() })
            3 -> items.sortedBy { it.first.lowercase() }
            else -> items.sortedWith(compareByDescending<Triple<String, Double, Pair<Double, Double>>> { it.third.first }.thenByDescending { it.third.second }.thenBy { it.second - it.third.second }.thenBy { it.first.lowercase() })
        }

    private fun showDiscountSort() {
        val choices = arrayOf(tr("Наибольший процент скидки"), tr("Наибольшая экономия"), tr("Самая низкая цена со скидкой"), tr("Название А–Я"))
        showThemedSortDialog(choices, discountSortIndex) { which ->
            discountSortIndex = which
            renderDiscountResults(lastDiscountResults)
        }
    }

    private fun renderComparison(sorted: List<Pair<String, Double>>) {
        if (sorted.isEmpty()) return
        val display = sortComparisonResults(sorted)
        lastComparison = display.toList()
        val unitIndex = if (::unitSpinner.isInitialized) unitSpinner.selectedItemPosition.coerceIn(units.indices) else prefs.getInt("unit", 0).coerceIn(units.indices)
        val unit = localizedUnits()[unitIndex].substringAfter("(").substringBefore(")")
        val min = display.minOf { it.second }
        val max = display.maxOf { it.second }
        resultBox.removeAllViews()

        // Заголовок возвращён: он помогает сразу понять назначение панели результатов.
        // Победитель дополнительно отмечен золотой рамкой в первой строке таблицы.
        val bestHeader = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        bestHeader.addView(text(tr("ЛУЧШИЙ ВЫБОР"), 13, true, green).apply { maxLines = 1 }, LinearLayout.LayoutParams(0, dp(36), 1f))
        bestHeader.addView(sortIconButton { showComparisonSort() }, LinearLayout.LayoutParams(dp(38), dp(32)).apply { rightMargin = dp(4) })
        bestHeader.addView(resultViewButton(), LinearLayout.LayoutParams(dp(34), dp(30)).apply { rightMargin = dp(4) })
        bestHeader.addView(toolbarIconButton(true, tr("Сохранить")) { showExportFormatDialog() }, LinearLayout.LayoutParams(dp(32), dp(30)).apply { rightMargin = dp(3) })
        bestHeader.addView(resultExpandButton(), LinearLayout.LayoutParams(dp(32), dp(32)))
        resultBox.addView(bestHeader)

        if (resultDisplayMode == 2) {
            val chart = createBestChoiceChart(display)
        } else if (resultDisplayMode == 1) {
            addCardsViewport(createComparisonCards(display), 48)
        } else {
            val chartScroll = HorizontalScrollView(this).apply { isHorizontalScrollBarEnabled = true; isFillViewport = false; addView(chart, ViewGroup.LayoutParams(maxOf(dp(300), dp(display.size * 82)), dp(158))) }
            resultBox.addView(chartScroll, LinearLayout.LayoutParams(-1, dp(158)).apply { topMargin = dp(3) })
        } else {
            val tableScroll = ScrollView(this).apply { isFillViewport = false; isVerticalScrollBarEnabled = true }
            val table = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }; tableScroll.addView(table)
            val tableHeader = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setPadding(dp(8), dp(5), dp(8), dp(5)); background = rounded(panel2, panel2, 7) }
            tableHeader.addView(text(tr("ТОВАР"), 11, true, muted).apply { gravity = Gravity.CENTER }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.15f))
            tableHeader.addView(text(tr("ЦЕНА ЗА 1"), 11, true, muted).apply { gravity = Gravity.CENTER }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            table.addView(tableHeader, match().apply { bottomMargin = dp(3) })
            display.forEachIndexed { index, item ->
                val color = bestChoiceColor(index, display.size)
                val winner = index == 0
                val row = LinearLayout(this).apply {
                    orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
                    setPadding(dp(9), dp(9), dp(9), dp(9))
                    background = rounded(color, color, 9)
                }
                row.addView(text(item.first, 16, true, if (winner) Color.rgb(245, 255, 249) else Color.WHITE).apply {
                    gravity = Gravity.CENTER
                    maxLines = 2
                }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.15f))
                row.addView(text(money(item.second), 16, true, Color.WHITE).apply { gravity = Gravity.CENTER }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
                table.addView(row, match().apply { bottomMargin = dp(3) })
            }
            val measuredWidth = (resultBox.width - resultBox.paddingLeft - resultBox.paddingRight).takeIf { it > 0 } ?: dp(336)
            table.measure(View.MeasureSpec.makeMeasureSpec(measuredWidth, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED))
            val compactHeight = (0 until minOf(table.childCount, 4)).sumOf { index ->
                val child = table.getChildAt(index)
                val margins = (child.layoutParams as? LinearLayout.LayoutParams)?.let { it.topMargin + it.bottomMargin } ?: 0
                child.measuredHeight + margins
            }
            val expandedLimit = fitExpandedResultHeight(table.measuredHeight, 48)
            val listHeight = if (!resultExpanded) minOf(table.measuredHeight, compactHeight) else if (table.measuredHeight > expandedLimit) expandedLimit else ViewGroup.LayoutParams.WRAP_CONTENT
            resultBox.addView(tableScroll, LinearLayout.LayoutParams(-1, listHeight).apply { topMargin = dp(2) })
        }
        // Дополнительная строка под таблицей убрана — цена и оценка уже показаны в колонках.
        applyResultPanelHeight()
        resultPlain = tr("Самый выгодный") + ": ${display.first().first}\n" +
            display.joinToString("\n") { "${it.first}: ${money(it.second)} " + tr("за 1") + " $unit" } +
            "\n" + tr("Разница") + ": ${money(max - min)}"
    }

    private fun addCardsViewport(cards: View, reservedDp: Int) {
        val width = (resultBox.width - resultBox.paddingLeft - resultBox.paddingRight).takeIf { it > 0 } ?: dp(336)
        cards.measure(View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED))
        val compactHeight = (cards as? ViewGroup)?.let { group ->
            (0 until minOf(group.childCount, 3)).sumOf { index ->
                val child = group.getChildAt(index)
                val margins = (child.layoutParams as? LinearLayout.LayoutParams)?.let { it.topMargin + it.bottomMargin } ?: 0
                child.measuredHeight + margins
            }
        } ?: cards.measuredHeight
        val expandedLimit = fitExpandedResultHeight(cards.measuredHeight, reservedDp)
        val height = if (!resultExpanded) minOf(cards.measuredHeight, compactHeight)
            else if (cards.measuredHeight > expandedLimit) expandedLimit else ViewGroup.LayoutParams.WRAP_CONTENT
        val scroll = ScrollView(this).apply { isFillViewport = false; isVerticalScrollBarEnabled = true; addView(cards) }
        resultBox.addView(scroll, LinearLayout.LayoutParams(-1, height).apply { topMargin = dp(2) })
    }

    private fun resultViewButton() = TextView(this).apply {
        text = when (resultDisplayMode) { 1 -> "▦"; 2 -> "▥"; else -> "▤" }
        textSize = 19f
        gravity = Gravity.CENTER
        setTextColor(white)
        background = rounded(panel2, if (darkTheme) Color.rgb(65, 86, 105) else Color.rgb(190, 202, 211), 8)
        contentDescription = when (resultDisplayMode) { 1 -> tr("Карточки · нажми для диаграммы"); 2 -> tr("Диаграмма · нажми для таблицы"); else -> tr("Таблица · нажми для карточек") }
        isClickable = true
        setOnClickListener {
            resultDisplayMode = (resultDisplayMode + 1) % 3
            chartMode = resultDisplayMode == 2
            val key = if (currentTab == 0) "comparison_display_mode" else "discount_display_mode"
            prefs.edit().putInt(key, resultDisplayMode).putBoolean("best_choice_chart", chartMode).apply()
            if (currentTab == 0 && lastComparison.isNotEmpty()) renderComparison(lastComparison)
            else if (currentTab == 1 && lastDiscountResults.isNotEmpty()) renderDiscountResults(lastDiscountResults)
        }
    }

    private fun createComparisonCards(items: List<Pair<String, Double>>): View {
        val list = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        items.forEachIndexed { index, item ->
            val color = bestChoiceColor(index, items.size)
            val card = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp(11), dp(8), dp(11), dp(8))
                background = rounded(color, color, 10)
            }
            card.addView(text(item.first, 14, true, Color.WHITE).apply { maxLines = 2 })
            card.addView(text(tr("ЦЕНА ЗА 1") + ": " + money(item.second), 13, true, Color.WHITE))
            list.addView(card, match().apply { bottomMargin = dp(4) })
        }
        return list
    }

    private fun createDiscountCards(items: List<Triple<String, Double, Pair<Double, Double>>>): View {
        val list = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        items.forEachIndexed { index, item ->
            val color = bestChoiceColor(index, items.size)
            val card = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp(11), dp(8), dp(11), dp(8))
                background = rounded(color, color, 10)
            }
            card.addView(text(item.first, 14, true, Color.WHITE).apply { maxLines = 2 })
            val pay = item.second - item.third.second
            card.addView(text(tr("К ОПЛАТЕ") + ": " + compactMoney(pay), 14, true, Color.WHITE))
            card.addView(text(tr("ЦЕНА ДО СКИДКИ") + ": " + compactMoney(item.second) +
                "   ·   " + tr("СКИДКА") + ": " + compactMoney(item.third.first) + "%", 12, false, Color.WHITE))
            card.addView(text(tr("ЭКОНОМИЯ") + ": " + compactMoney(item.third.second), 12, true, Color.WHITE))
            list.addView(card, match().apply { bottomMargin = dp(4) })
        }
        return list
    }

    private fun bestChoiceColor(index: Int, count: Int): Int {
        // Более спокойная глубокая шкала: изумруд → нефрит → янтарь → терракота → бордо.
        val palette = intArrayOf(
            Color.rgb(19, 112, 73),
            Color.rgb(54, 132, 104),
            Color.rgb(151, 126, 58),
            Color.rgb(174, 96, 57),
            Color.rgb(145, 61, 66)
        )
        if (count <= 1) return palette[0]
        val scaled = (index.toDouble() / (count - 1)) * (palette.size - 1)
        val segment = scaled.toInt().coerceAtMost(palette.size - 2)
        return interpolate(palette[segment], palette[segment + 1], scaled - segment)
    }

    private fun createBestChoiceChart(items: List<Pair<String, Double>>): View {
        val maxValue = items.maxOfOrNull { it.second }?.coerceAtLeast(0.000001) ?: 1.0
        val chart = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.BOTTOM; setPadding(dp(4), dp(2), dp(4), dp(2)) }
        items.forEachIndexed { index, item ->
            val column = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER_HORIZONTAL }
            column.addView(text(money(item.second), 12, true, white).apply { gravity = Gravity.CENTER; maxLines = 1 }, LinearLayout.LayoutParams(-1, dp(20)))
            val area = android.widget.FrameLayout(this)
            val heightPx = ((dp(94) * (item.second / maxValue)).toInt()).coerceAtLeast(dp(5))
            val barColor = bestChoiceColor(index, items.size)
            val bar = View(this).apply { background = rounded(barColor, barColor, 5) }
            area.addView(bar, android.widget.FrameLayout.LayoutParams(dp(22), heightPx, Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL))
            column.addView(area, LinearLayout.LayoutParams(-1, 0, 1f))
            val label = if (item.first.length > 9) item.first.take(8) + "…" else item.first
            column.addView(text(label, 11, true, muted).apply { gravity = Gravity.CENTER; maxLines = 1 }, LinearLayout.LayoutParams(-1, dp(22)))
            chart.addView(column, LinearLayout.LayoutParams(0, dp(150), 1f).apply { leftMargin = dp(1); rightMargin = dp(1) })
        }
        return chart
    }

    private fun saveBestChoiceChart(format: String) {
        if (lastComparison.isEmpty()) { toast(tr("Сначала рассчитай сравнение товаров.")); return }
        try {
            val width = maxOf(dp(380), dp(lastComparison.size * 110))
            val export = if (chartMode) createBestChoiceChart(lastComparison).also {
                it.measure(View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(dp(210), View.MeasureSpec.EXACTLY))
                it.layout(0, 0, width, dp(210))
            } else LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL; setPadding(dp(14), dp(12), dp(14), dp(12)); setBackgroundColor(if (darkTheme) bg else Color.WHITE)
                addView(text(tr("ЛУЧШИЙ ВЫБОР") + " · " + lastComparison.first().first, 17, true, green))
                lastComparison.forEachIndexed { index, item ->
                    val color = bestChoiceColor(index, lastComparison.size)
                    val row = LinearLayout(this@MainActivity).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setPadding(dp(10), dp(9), dp(10), dp(9)); background = rounded(color, color, 9) }
                    row.addView(text(item.first, 14, true, Color.WHITE), LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.2f))
                    row.addView(text(money(item.second), 14, true, Color.WHITE).apply { gravity = Gravity.END }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
                    addView(row, match().apply { topMargin = dp(5) })
                }
            }.also { it.measure(View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED)); it.layout(0, 0, width, it.measuredHeight) }
            val bitmap = Bitmap.createBitmap(width, export.height.coerceAtLeast(dp(180)), Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bitmap); canvas.drawColor(if (darkTheme) bg else Color.WHITE); export.draw(canvas)
            saveResultImage(bitmap, "Vygodomer_comparison", chartMode, format)
        } catch (e: Exception) { toast(tr("Не удалось сохранить изображение.") + " " + (e.message ?: "")) }
    }

    private fun saveDiscountChart(format: String) {
        if (lastDiscountResults.isEmpty()) { toast(tr("Сначала рассчитай скидку.")); return }
        try {
            val width = maxOf(dp(540), dp(lastDiscountResults.size * 540 / 4))
            val export = if (chartMode) createBestChoiceChart(lastDiscountResults.map { it.first to it.third.first }).also {
                it.measure(View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(dp(210), View.MeasureSpec.EXACTLY))
                it.layout(0, 0, width, dp(210))
            } else LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL; setPadding(dp(14), dp(12), dp(14), dp(12)); setBackgroundColor(if (darkTheme) bg else Color.WHITE)
                addView(text(tr("РЕЗУЛЬТАТ СКИДКИ") + " · " + lastDiscountResults.first().first, 17, true, green))
                val widths = intArrayOf(126, 112, 112, 82, 100)
                val headings = listOf("ТОВАР", "ЦЕНА СО СКИДКОЙ", "ЦЕНА БЕЗ СКИДКИ", "СКИДКА, %", "ЭКОНОМИЯ")
                val header = LinearLayout(this@MainActivity).apply { orientation = LinearLayout.HORIZONTAL; setPadding(dp(6), dp(7), dp(6), dp(7)); background = rounded(panel2, panel2, 7) }
                headings.forEachIndexed { i, h -> header.addView(text(tr(h), 12, true, muted), LinearLayout.LayoutParams(dp(widths[i]), ViewGroup.LayoutParams.WRAP_CONTENT)) }
                addView(header, match().apply { topMargin = dp(8) })
                lastDiscountResults.forEachIndexed { index, item ->
                    val color = bestChoiceColor(index, lastDiscountResults.size)
                    val winner = index == 0
                    val row = LinearLayout(this@MainActivity).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setPadding(dp(6), dp(9), dp(6), dp(9)); background = rounded(color, color, 9) }
                    val values = listOf(item.first, compactMoney(item.second - item.third.second), compactMoney(item.second), compactMoney(item.third.first), compactMoney(item.third.second))
                    values.forEachIndexed { i, value -> row.addView(text(value, 13, i != 0, Color.WHITE), LinearLayout.LayoutParams(dp(widths[i]), ViewGroup.LayoutParams.WRAP_CONTENT)) }
                    addView(row, match().apply { topMargin = dp(4) })
                }
            }.also { it.measure(View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED)); it.layout(0, 0, width, it.measuredHeight) }
            val bitmap = Bitmap.createBitmap(width, export.height.coerceAtLeast(dp(180)), Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bitmap); canvas.drawColor(if (darkTheme) bg else Color.WHITE); export.draw(canvas)
            saveResultImage(bitmap, "Vygodomer_discount", chartMode, format)
        } catch (e: Exception) { toast(tr("Не удалось сохранить изображение.") + " " + (e.message ?: "")) }
    }

    private fun showExportFormatDialog() {
        val formats = arrayOf("PNG · Изображение", "JPG · Изображение", "PDF · Документ", "TXT · Текст", "DOCX · Word", "XLSX · Excel", "CSV · Таблица")
        AlertDialog.Builder(this).setTitle(tr("Выберите формат сохранения")).setItems(formats) { _, which ->
            val format = arrayOf("png", "jpg", "pdf", "txt", "docx", "xlsx", "csv")[which]
            if (currentTab == 0) saveBestChoiceChart(format) else saveDiscountChart(format)
        }.setNegativeButton(tr("Отмена"), null).show()
    }

    private fun exportRows(): Pair<List<String>, List<List<String>>> = if (currentTab == 0) {
        listOf("Товар", "Цена за единицу") to lastComparison.map { listOf(it.first, money(it.second)) }
    } else {
        listOf("Товар", "Цена со скидкой", "Цена без скидки", "Скидка, %", "Экономия") to lastDiscountResults.map {
            listOf(it.first, compactMoney(it.second - it.third.second), compactMoney(it.second), compactMoney(it.third.first), compactMoney(it.third.second))
        }
    }

    private fun exportText(format: String): ByteArray {
        val (headers, rows) = exportRows()
        val separator = if (format == "csv") ";" else "\t"
        val content = (listOf(headers) + rows).joinToString("\n") { row -> row.joinToString(separator) { value ->
            if (format == "csv") "\"" + value.replace("\"", "\"\"") + "\"" else value.replace("\t", " ").replace("\n", " ")
        } }
        return ("\uFEFF" + content).toByteArray(Charsets.UTF_8)
    }

    private fun xmlEscape(value: String): String = value.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;").replace("\u0027", "&apos;")

    private fun exportOffice(format: String): ByteArray {
        val (headers, rows) = exportRows()
        val out = java.io.ByteArrayOutputStream()
        java.util.zip.ZipOutputStream(out).use { zip ->
            fun put(name: String, content: String) { zip.putNextEntry(java.util.zip.ZipEntry(name)); zip.write(content.toByteArray(Charsets.UTF_8)); zip.closeEntry() }
            val isWord = format == "docx"
            put("[Content_Types].xml", if (isWord) """<?xml version="1.0" encoding="UTF-8"?><Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types"><Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/><Default Extension="xml" ContentType="application/xml"/><Override PartName="/word/document.xml" ContentType="application/vnd.openxmlformats-officedocument.wordprocessingml.document.main+xml"/></Types>""" else """<?xml version="1.0" encoding="UTF-8"?><Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types"><Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/><Default Extension="xml" ContentType="application/xml"/><Override PartName="/xl/workbook.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml"/><Override PartName="/xl/worksheets/sheet1.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml"/></Types>""")
            put("_rels/.rels", if (isWord) """<?xml version="1.0" encoding="UTF-8"?><Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships"><Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="word/document.xml"/></Relationships>""" else """<?xml version="1.0" encoding="UTF-8"?><Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships"><Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="xl/workbook.xml"/></Relationships>""")
            val all = listOf(headers) + rows
            if (isWord) {
                val body = all.joinToString("") { row -> "<w:tr>" + row.joinToString("") { cell -> "<w:tc><w:p><w:r><w:t xml:space=\"preserve\">" + xmlEscape(cell) + "</w:t></w:r></w:p></w:tc>" } + "</w:tr>" }
                put("word/document.xml", """<?xml version="1.0" encoding="UTF-8"?><w:document xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main"><w:body><w:tbl>$body</w:tbl><w:sectPr/></w:body></w:document>""")
            } else {
                put("xl/workbook.xml", """<?xml version="1.0" encoding="UTF-8"?><workbook xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships"><sheets><sheet name="Vygodomer" sheetId="1" r:id="rId1"/></sheets></workbook>""")
                put("xl/_rels/workbook.xml.rels", """<?xml version="1.0" encoding="UTF-8"?><Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships"><Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet" Target="worksheets/sheet1.xml"/></Relationships>""")
                val body = all.mapIndexed { ri, row -> "<row r=\"" + (ri + 1) + "\">" + row.mapIndexed { ci, cell -> "<c r=\"" + ('A'.code + ci).toChar() + (ri + 1) + "\" t=\"inlineStr\"><is><t>" + xmlEscape(cell) + "</t></is></c>" }.joinToString("") + "</row>" }.joinToString("")
                put("xl/worksheets/sheet1.xml", """<?xml version="1.0" encoding="UTF-8"?><worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main"><sheetData>$body</sheetData></worksheet>""")
            }
        }
        return out.toByteArray()
    }

    private fun saveExportBytes(bytes: ByteArray, name: String, mime: String) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val values = ContentValues().apply { put(MediaStore.Downloads.DISPLAY_NAME, name); put(MediaStore.Downloads.MIME_TYPE, mime); put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/Выгодомер"); put(MediaStore.Downloads.IS_PENDING, 1) }
            val uri = contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values) ?: throw IllegalStateException("Не удалось создать файл")
            contentResolver.openOutputStream(uri)?.use { it.write(bytes) } ?: throw IllegalStateException("Не удалось открыть файл")
            values.clear(); values.put(MediaStore.Downloads.IS_PENDING, 0); contentResolver.update(uri, values, null, null)
        } else { val folder = File(getExternalFilesDir(Environment.DIRECTORY_DOCUMENTS), "Выгодомер"); if (!folder.exists()) folder.mkdirs(); FileOutputStream(File(folder, name)).use { it.write(bytes) } }
    }

    private fun saveResultImage(bitmap: Bitmap, prefix: String, savedAsChart: Boolean, format: String) {
        try {
            val name = prefix + "_" + System.currentTimeMillis() + "." + format
            when (format) {
                "png", "jpg" -> { val bytes = java.io.ByteArrayOutputStream().use { out -> val kind = if (format == "png") Bitmap.CompressFormat.PNG else Bitmap.CompressFormat.JPEG; if (!bitmap.compress(kind, if (format == "png") 100 else 94, out)) throw IllegalStateException("Ошибка изображения"); out.toByteArray() }; saveExportBytes(bytes, name, if (format == "png") "image/png" else "image/jpeg"); toast(tr("Изображение сохранено в папку «Загрузки/Выгодомер».")) }
                "pdf" -> { val doc = android.graphics.pdf.PdfDocument(); val w = 595; val h = maxOf(842, (w.toFloat() * bitmap.height / bitmap.width).toInt() + 32); val page = doc.startPage(android.graphics.pdf.PdfDocument.PageInfo.Builder(w, h, 1).create()); val scale = minOf((w - 32f) / bitmap.width, (h - 32f) / bitmap.height); val dw = (bitmap.width * scale).toInt(); val dh = (bitmap.height * scale).toInt(); page.canvas.drawBitmap(bitmap, null, android.graphics.Rect(16, 16, 16 + dw, 16 + dh), Paint(Paint.ANTI_ALIAS_FLAG)); doc.finishPage(page); val bytes = java.io.ByteArrayOutputStream().use { doc.writeTo(it); it.toByteArray() }; doc.close(); saveExportBytes(bytes, name, "application/pdf"); toast(tr("PDF сохранён в папку «Загрузки/Выгодомер».")) }
                "txt", "csv" -> { saveExportBytes(exportText(format), name, if (format == "csv") "text/csv" else "text/plain"); toast(tr("Файл сохранён в папку «Загрузки/Выгодомер».")) }
                "docx", "xlsx" -> { saveExportBytes(exportOffice(format), name, if (format == "docx") "application/vnd.openxmlformats-officedocument.wordprocessingml.document" else "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"); toast(tr("Файл сохранён в папку «Загрузки/Выгодомер».")) }
                else -> throw IllegalArgumentException("Неизвестный формат")
            }
            bitmap.recycle(); showSavedContentPopup(savedAsChart)
        } catch (e: Exception) { if (!bitmap.isRecycled) bitmap.recycle(); toast(tr("Не удалось сохранить файл.") + " " + (e.message ?: "")) }
    }
    private fun showSavedContentPopup(savedAsChart: Boolean) {
        try {
            val popupContent = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                setPadding(dp(18), dp(14), dp(18), dp(12))
                background = rounded(if (darkTheme) panel2 else Color.WHITE, if (darkTheme) panel2 else Color.WHITE, 16)
                elevation = dp(12).toFloat()
            }
            val icon = object : View(this) {
                private val iconPaint = Paint(Paint.ANTI_ALIAS_FLAG)
                override fun onDraw(canvas: Canvas) {
                    super.onDraw(canvas)
                    canvas.save()
                    canvas.scale(width / 48f, height / 48f)
                    if (savedAsChart) {
                        val colors = intArrayOf(Color.rgb(235,75,75), Color.rgb(245,174,45), Color.rgb(65,190,110), Color.rgb(65,145,230))
                        val heights = floatArrayOf(17f, 27f, 39f, 23f)
                        for (i in 0..3) {
                            iconPaint.style = Paint.Style.FILL
                            iconPaint.color = colors[i]
                            val x = 5f + i * 10f
                            canvas.drawRoundRect(x, 43f-heights[i], x+7f, 43f, 2f, 2f, iconPaint)
                        }
                        iconPaint.color = if (darkTheme) Color.WHITE else Color.DKGRAY
                        iconPaint.strokeWidth = 2.2f
                        canvas.drawLine(3f, 44f, 45f, 44f, iconPaint)
                    } else {
                        iconPaint.color = green
                        iconPaint.style = Paint.Style.STROKE
                        iconPaint.strokeWidth = 3f
                        iconPaint.strokeJoin = Paint.Join.ROUND
                        canvas.drawRoundRect(5f, 5f, 43f, 43f, 5f, 5f, iconPaint)
                        iconPaint.style = Paint.Style.FILL
                        for (y in floatArrayOf(15f, 24f, 33f)) {
                            canvas.drawCircle(12f, y, 2f, iconPaint)
                            canvas.drawRoundRect(19f, y-2f, 37f, y+2f, 2f, 2f, iconPaint)
                        }
                    }
                    canvas.restore()
                }
            }
            popupContent.addView(icon, LinearLayout.LayoutParams(dp(48), dp(48)))
            popupContent.addView(text(tr(if (savedAsChart) "ГРАФИК СОХРАНЁН" else "СПИСОК СОХРАНЁН"), 12, true, if (darkTheme) Color.WHITE else Color.rgb(0, 88, 54)).apply {
                gravity = Gravity.CENTER
                textSize = 12f
                setTypeface(typeface, android.graphics.Typeface.BOLD)
                maxLines = 2
                includeFontPadding = false
                setPadding(dp(4), dp(2), dp(4), dp(2))
            }, LinearLayout.LayoutParams(-1, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(8) })
            val popup = android.widget.PopupWindow(popupContent, dp(176), dp(116), false).apply {
                isOutsideTouchable = true
                isFocusable = false
                setBackgroundDrawable(android.graphics.drawable.ColorDrawable(Color.TRANSPARENT))
                elevation = dp(14).toFloat()
            }
            popup.showAtLocation(window.decorView, Gravity.CENTER, 0, 0)
            popupContent.postDelayed({ if (popup.isShowing) popup.dismiss() }, 1100)
        } catch (_: Exception) { }
    }

    private fun fitExpandedResultHeight(contentHeight: Int, reservedDp: Int): Int {
        val visibleFrame = android.graphics.Rect()
        window.decorView.getWindowVisibleDisplayFrame(visibleFrame)
        val location = IntArray(2)
        resultBox.getLocationOnScreen(location)
        val available = visibleFrame.bottom - location[1] - dp(reservedDp)
        return minOf(contentHeight, available.coerceAtLeast(dp(1)))
    }

    private fun applyResultPanelHeight() {
        if (!::resultBox.isInitialized) return
        val lp = resultBox.layoutParams as? LinearLayout.LayoutParams ?: return
        lp.height = ViewGroup.LayoutParams.WRAP_CONTENT
        lp.weight = 0f
        resultBox.layoutParams = lp
        resultBox.requestLayout()
    }

    private fun toggleResultExpanded() {
        resultExpanded = !resultExpanded
        if (currentTab == 0 && lastComparison.isNotEmpty()) renderComparison(lastComparison)
        else if (currentTab == 1 && lastDiscountResults.isNotEmpty()) renderDiscountResults(lastDiscountResults)
    }

    private fun calculateDiscount() {
        if (discountProducts.isEmpty()) {
            addDiscountProduct(tr("ТОВАР") + " 1", "", "")
        }
        val results = mutableListOf<Triple<String, Double, Pair<Double, Double>>>()
        discountProducts.forEachIndexed { index, product ->
            val name = product.name.text.toString().trim()
            val price = number(product.price)
            val percent = number(product.percent)
            if (name.isBlank() || price == null || percent == null || price <= 0 || percent < 0 || percent > 100) {
                toast(tr("Проверь название, цену и скидку от 0 до 100%.") + " · " + (index + 1))
                return
            }
            val saving = price * percent / 100.0
            results.add(Triple(name, price, Pair(percent, saving)))
        }
        val sortedResults = results.sortedWith(
            compareByDescending<Triple<String, Double, Pair<Double, Double>>> { it.third.first }
                .thenByDescending { it.third.second }
                .thenBy { it.second - it.third.second }
                .thenBy { it.first.lowercase() }
        )
        lastDiscountChart = sortedResults.map { it.first to it.third.second }
        resultPlain = sortedResults.joinToString("\n\n") { item ->
            "${item.first}\n" + tr("ЦЕНА ДО СКИДКИ") + ": ${money(item.second)}\n" +
                tr("СКИДКА") + ": ${money(item.third.first)}%\n" +
                tr("ЭКОНОМИЯ") + ": ${money(item.third.second)}\n" +
                tr("К ОПЛАТЕ") + ": ${money(item.second - item.third.second)}"
        }
        prefs.edit().putString("last_discount_result", resultPlain).apply()
        // Close the keyboard and restore the fixed result panel immediately,
        // so the freshly calculated result is visible without changing tabs.
        val focusedInput = currentFocus
        val inputMethodManager = getSystemService(Context.INPUT_METHOD_SERVICE) as android.view.inputmethod.InputMethodManager
        focusedInput?.windowToken?.let { inputMethodManager.hideSoftInputFromWindow(it, 0) }
        focusedInput?.clearFocus()
        resultPanelContainer?.visibility = View.VISIBLE
        renderDiscountResults(sortedResults)
        persistDiscount()
        autoSaveHistory(1, resultPlain)
    }

    private fun renderDiscountResults(results: List<Triple<String, Double, Pair<Double, Double>>>) {
        val sortedResults = sortDiscountResults(results)
        if (sortedResults.isEmpty()) return
        lastDiscountResults = sortedResults.toList()
        lastDiscountChart = sortedResults.map { it.first to it.third.first }
        resultBox.removeAllViews()
        val resultHeader = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        val discountTitle = text(tr("РЕЗУЛЬТАТ СКИДКИ"), 15, true, green).apply {
            maxLines = 1
            ellipsize = android.text.TextUtils.TruncateAt.END
            gravity = Gravity.CENTER_VERTICAL
            isClickable = true
            setOnClickListener { toggleResultExpanded() }
        }
        resultHeader.addView(discountTitle, LinearLayout.LayoutParams(0, dp(38), 1f))
        resultHeader.addView(sortIconButton { showDiscountSort() }, LinearLayout.LayoutParams(dp(38), dp(32)).apply { rightMargin = dp(4) })
        resultHeader.addView(resultViewButton(), LinearLayout.LayoutParams(dp(34), dp(30)).apply { rightMargin = dp(4) })
        resultHeader.addView(toolbarIconButton(true, tr("Сохранить")) { showExportFormatDialog() }, LinearLayout.LayoutParams(dp(32), dp(30)).apply { rightMargin = dp(3) })
        resultHeader.addView(resultExpandButton(), LinearLayout.LayoutParams(dp(32), dp(32)))
        resultBox.addView(resultHeader)
        if (resultDisplayMode == 2) {
            val chart = createBestChoiceChart(lastDiscountResults.map { it.first to it.third.first })
            val chartScroll = HorizontalScrollView(this).apply {
                isHorizontalScrollBarEnabled = true
                isFillViewport = false
                // The chart itself is 150dp tall; giving it only 76dp clipped
                // the columns at the same visible height. Keep the viewport tall
                // enough to show each proportional bar in full, like comparison.
                addView(chart, ViewGroup.LayoutParams(maxOf(dp(300), dp(sortedResults.size * 82)), dp(158)))
            }
            resultBox.addView(chartScroll, LinearLayout.LayoutParams(-1, dp(158)).apply { topMargin = dp(3) })
        } else if (resultDisplayMode == 1) {
            addCardsViewport(createDiscountCards(sortedResults), 78)
        } else {
            // Адаптивная таблица: все пять колонок помещаются в ширину телефона.
            // Заголовок остаётся неподвижным, прокручиваются только строки.
            val headings = listOf("ТОВАР", "ЦЕНА СО СКИДКОЙ", "ЦЕНА БЕЗ СКИДКИ", "СКИДКА, %", "ЭКОНОМИЯ")
            val weights = floatArrayOf(1.15f, 1f, 1f, 0.72f, 0.9f)
            val headerRow = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(3), dp(6), dp(3), dp(6))
                background = rounded(panel2, panel2, 7)
            }
            headings.forEachIndexed { i, heading ->
                headerRow.addView(text(tr(heading), 10, true, muted).apply {
                    gravity = Gravity.CENTER
                    maxLines = 3
                }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, weights[i]))
            }
            resultBox.addView(headerRow, match().apply { topMargin = dp(2); bottomMargin = dp(2) })
            val vertical = ScrollView(this).apply {
                isFillViewport = false
                isVerticalScrollBarEnabled = true
            }
            val table = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
            vertical.addView(table)
            sortedResults.forEachIndexed { index, item ->
                val color = bestChoiceColor(index, sortedResults.size)
                val winner = index == 0
                val row = LinearLayout(this).apply {
                    orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
                    setPadding(dp(4), dp(8), dp(4), dp(8))
                    background = rounded(color, color, 9)
                }
                val values = listOf(item.first, compactMoney(item.second - item.third.second), compactMoney(item.second), compactMoney(item.third.first), compactMoney(item.third.second))
                values.forEachIndexed { i, value ->
                    row.addView(text(value, 14, true, if (winner && i == 0) Color.rgb(245, 255, 249) else Color.WHITE).apply {
                        gravity = if (i == 0) Gravity.START else Gravity.CENTER
                        maxLines = 2
                        setPadding(dp(1), 0, dp(1), 0)
                    }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, weights[i]))
                }
                table.addView(row, match().apply { bottomMargin = dp(2) })
            }
            val measuredWidth = (resultBox.width - resultBox.paddingLeft - resultBox.paddingRight).takeIf { it > 0 } ?: dp(336)
            table.measure(View.MeasureSpec.makeMeasureSpec(measuredWidth, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED))
            val compactHeight = (0 until minOf(table.childCount, 3)).sumOf { index ->
                val child = table.getChildAt(index)
                val margins = (child.layoutParams as? LinearLayout.LayoutParams)?.let { it.topMargin + it.bottomMargin } ?: 0
                child.measuredHeight + margins
            }
            val expandedLimit = fitExpandedResultHeight(table.measuredHeight, 78)
            val listHeight = if (!resultExpanded) minOf(table.measuredHeight, compactHeight) else if (table.measuredHeight > expandedLimit) expandedLimit else ViewGroup.LayoutParams.WRAP_CONTENT
            resultBox.addView(vertical, LinearLayout.LayoutParams(-1, listHeight).apply { topMargin = dp(1) })
        }
        val totalSaving = sortedResults.sumOf { it.third.second }
        resultBox.addView(text("${sortedResults.size} · " + tr("ТОВАРОВ") + "   ·   " + tr("ОБЩАЯ ЭКОНОМИЯ") + ": ${money(totalSaving)}", 12, true, muted))
        applyResultPanelHeight()
    }

    private fun renderPlain(value: String) {
        resultBox.removeAllViews()
        resultBox.addView(text(value, 14, true, green))
    }

    private fun autoSaveHistory(tab: Int, result: String) {
        val arr = JSONArray(prefs.getString("saved_results", "[]"))
        val now = System.currentTimeMillis()
        val item = JSONObject()
            .put("tab", tab).put("result", result).put("time", now)
            .put("comment", "").put("pinned", false)
        if (tab == 0) {
            val input = JSONArray()
            products.forEach { input.put(JSONObject().put("name", it.name.text.toString()).put("price", it.price.text.toString()).put("amount", it.amount.text.toString())) }
            item.put("products", input).put("unit", unitSpinner.selectedItemPosition)
        } else {
            val input = JSONArray()
            discountProducts.forEach { input.put(JSONObject().put("name", it.name.text.toString()).put("price", it.price.text.toString()).put("percent", it.percent.text.toString())) }
            item.put("discountProducts", input)
        }
        arr.put(item)
        while (arr.length() > 100) arr.remove(0)
        prefs.edit().putString("saved_results", arr.toString()).apply()
        toast(tr("Расчёт автоматически добавлен в историю."))
    }

    private fun toggleHistory() {
        historyOpen = !historyOpen
        historyPanel.visibility = if (historyOpen) View.VISIBLE else View.GONE
        if (historyOpen) populateHistory()
    }

    private fun populateHistory() {
        historyPanel.removeAllViews()
        val title = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        title.addView(text(tr("ИСТОРИЯ"), 11, true, green), LinearLayout.LayoutParams(0, dp(25), 1f))
        title.addView(historyDeleteButton({ confirmClearHistory() }, 15f).apply {
            contentDescription = tr("Удалить всю историю")
        }, LinearLayout.LayoutParams(dp(34), dp(28)).apply { rightMargin = dp(4) })
        title.addView(text(tr("Нажми — открыть · удерживай — комментарий"), 9, false, muted))
        historyPanel.addView(title)
        val scroll = ScrollView(this)
        val list = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        scroll.addView(list)
        historyPanel.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f))
        val arr = JSONArray(prefs.getString("saved_results", "[]"))
        // Каждая вкладка показывает только собственные расчёты.
        val entries = (0 until arr.length()).map { arr.getJSONObject(it) }
            .filter { it.optInt("tab", 0) == currentTab }
            .sortedWith(compareByDescending<JSONObject> { it.optBoolean("pinned") }.thenByDescending { it.optLong("time") })
        if (entries.isEmpty()) list.addView(text(tr("История пока пуста."), 12, false, muted))
        entries.forEach { obj ->
            val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setPadding(dp(5), dp(3), dp(5), dp(3)); background = rounded(panel2, panel2, 8) }
            val label = obj.optString("result").lineSequence().firstOrNull().orEmpty()
            val caption = text((if (obj.optBoolean("pinned")) "★ " else "") + dateTime(obj.optLong("time")) + " · " + label, 10, true, white)
            row.addView(caption, LinearLayout.LayoutParams(0, dp(34), 1f))
            val pin = Button(this).apply {
                text = if (obj.optBoolean("pinned")) "★" else "☆"; isAllCaps = false; textSize = 17f
                setTextColor(if (obj.optBoolean("pinned")) green else muted); background = rounded(panel, panel, 8)
                setOnClickListener {
                    obj.put("pinned", !obj.optBoolean("pinned"))
                    writeHistoryArray(arr, obj)
                    populateHistory()
                }
            }
            row.addView(pin, LinearLayout.LayoutParams(dp(36), dp(32)))
            val delete = historyDeleteButton({ confirmDeleteHistoryItem(obj) }, 19f).apply {
                contentDescription = tr("Удалить запись")
            }
            row.addView(delete, LinearLayout.LayoutParams(dp(34), dp(32)).apply { leftMargin = dp(3) })
            row.setOnClickListener { restoreSaved(obj) }
            row.setOnLongClickListener { editHistoryComment(obj, arr); true }
            list.addView(row, match().apply { bottomMargin = dp(3) })
        }
    }

    private fun confirmDeleteHistoryItem(target: JSONObject) {
        AlertDialog.Builder(this)
            .setTitle(tr("Удалить запись?"))
            .setMessage(tr("Эту запись журнала нельзя будет восстановить."))
            .setNegativeButton(tr("ОТМЕНА"), null)
            .setPositiveButton(tr("Удалить")) { _, _ ->
                val arr = JSONArray(prefs.getString("saved_results", "[]"))
                val updated = JSONArray()
                var removed = false
                for (i in 0 until arr.length()) {
                    val item = arr.getJSONObject(i)
                    val same = !removed && item.optLong("time") == target.optLong("time") &&
                        item.optString("result") == target.optString("result") &&
                        item.optInt("tab", 0) == target.optInt("tab", 0)
                    if (same) removed = true else updated.put(item)
                }
                prefs.edit().putString("saved_results", updated.toString()).apply()
                populateHistory()
            }.show()
    }

    private fun confirmClearHistory() {
        AlertDialog.Builder(this)
            .setTitle(tr("Очистить журнал целиком?"))
            .setMessage(tr("Будут удалены все записи журнала на обеих вкладках."))
            .setNegativeButton(tr("ОТМЕНА"), null)
            .setPositiveButton(tr("Удалить всё")) { _, _ ->
                prefs.edit().putString("saved_results", "[]").apply()
                populateHistory()
                toast(tr("История удалена."))
            }.show()
    }

    private fun editHistoryComment(obj: JSONObject, arr: JSONArray) {
        val input = EditText(this).apply {
            setText(obj.optString("comment"))
            setSingleLine(false)
            hint = tr("Комментарий к этому расчёту")
        }
        val dialog = AlertDialog.Builder(this).setTitle(tr("Комментарий к расчёту")).setView(input)
            .setPositiveButton(tr("СОХРАНИТЬ")) { _, _ ->
                obj.put("comment", input.text.toString().trim())
                writeHistoryArray(arr, obj)
                populateHistory()
            }.setNegativeButton(tr("ОТМЕНА"), null).create()
        dialog.setOnShowListener {
            dialog.window?.setBackgroundDrawable(rounded(panel, panel2, 14))
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setTextColor(green)
            dialog.getButton(AlertDialog.BUTTON_NEGATIVE).setTextColor(white)
        }
        dialog.show()
    }

    private fun writeHistoryArray(arr: JSONArray, changed: JSONObject) {
        val out = JSONArray()
        for (i in 0 until arr.length()) {
            val old = arr.getJSONObject(i)
            out.put(if (old.optLong("time") == changed.optLong("time") && old.optInt("tab") == changed.optInt("tab")) changed else old)
        }
        prefs.edit().putString("saved_results", out.toString()).apply()
    }

    private fun restoreSaved(obj: JSONObject) {
        val tab = obj.optInt("tab", 0)
        if (tab != currentTab) {
            currentTab = tab
            buildScreen()
        }
        resultPlain = obj.optString("result")
        if (tab == 0) {
            productStrip.removeAllViews(); products.clear()
            val arr = obj.optJSONArray("products") ?: JSONArray()
            for (i in 0 until arr.length()) {
                val p = arr.getJSONObject(i)
                addProduct(localizeGeneratedProductName(p.optString("name")), p.optString("price"), p.optString("amount"))
            }
            unitSpinner.setSelection(obj.optInt("unit", 0).coerceIn(units.indices))
            prefs.edit().putString("last_result", resultPlain).apply()
            val restored = products.mapNotNull { p ->
                val price = number(p.price)
                val amount = number(p.amount)
                if (price != null && amount != null && price > 0 && amount > 0)
                    p.name.text.toString().trim() to (price / amount)
                else null
            }.sortedBy { it.second }
            if (restored.size >= 2) renderComparison(restored) else renderPlain(resultPlain)
            val hs = workArea.getChildAt(1) as? HorizontalScrollView
            hs?.post { hs.scrollTo(0, 0) }
        } else {
            discountStrip.removeAllViews()
            discountProducts.clear()
            val arr = obj.optJSONArray("discountProducts")
            if (arr != null && arr.length() > 0) {
                for (i in 0 until arr.length()) {
                    val p = arr.getJSONObject(i)
                    addDiscountProduct(localizeGeneratedProductName(p.optString("name")),
                        p.optString("price"), p.optString("percent"))
                }
            } else {
                addDiscountProduct(tr("ТОВАР") + " 1", obj.optString("price"), obj.optString("percent"))
            }
            prefs.edit().putString("last_discount_result", resultPlain).apply()
            val restoredResults = discountProducts.mapNotNull { p ->
                val price = number(p.price)
                val percent = number(p.percent)
                if (price != null && percent != null && p.name.text.isNotBlank() && price > 0 && percent in 0.0..100.0)
                    Triple(p.name.text.toString(), price, Pair(percent, price * percent / 100.0))
                else null
            }
            if (restoredResults.isNotEmpty()) renderDiscountResults(restoredResults) else renderPlain(resultPlain)
        }
        if (tab == 0) persistProducts() else persistDiscount()
        toast(tr("Расчёт восстановлен. Можно изменить данные и рассчитать заново."))
        if (historyOpen) populateHistory()
    }

    private fun clearComparison() {
        productStrip.removeAllViews(); products.clear()
        addProduct(tr("ТОВАР") + " 1", "", "")
        addProduct(tr("ТОВАР") + " 2", "", "")
        resultPlain = ""
        prefs.edit().putString("last_result", "").apply()
        resultBox.removeAllViews()
        resultBox.addView(text(tr("Результат появится здесь после расчёта."), 13, false, muted))
        persistProducts()
    }

    private fun clearDiscount() {
        lastDiscountChart = emptyList()
        discountStrip.removeAllViews()
        discountProducts.clear()
        addDiscountProduct(tr("ТОВАР") + " 1", "", "")
        resultPlain = ""
        prefs.edit().putString("last_discount_result", "").putString("discount_price", "")
            .putString("discount_percent", "").putString("discount_products", "[]").apply()
        resultBox.removeAllViews()
        resultBox.addView(text(tr("Результат появится здесь после расчёта."), 13, false, muted))
    }

    private fun persistProducts() {
        if (currentTab != 0 || !::productStrip.isInitialized) return
        val arr = JSONArray()
        products.forEach { arr.put(JSONObject().put("name", it.name.text.toString()).put("price", it.price.text.toString()).put("amount", it.amount.text.toString())) }
        prefs.edit().putString("products", arr.toString()).putInt("unit", unitSpinner.selectedItemPosition).apply()
    }

    private fun loadProducts(): List<JSONObject> {
        val arr = JSONArray(prefs.getString("products", "[]"))
        return (0 until arr.length()).map { arr.getJSONObject(it) }
    }

    private fun loadDiscountProducts(): List<JSONObject> {
        val arr = JSONArray(prefs.getString("discount_products", "[]"))
        return (0 until arr.length()).map { arr.getJSONObject(it) }
    }

    private fun persistDiscount() {
        if (currentTab != 1 || !::discountStrip.isInitialized) return
        val arr = JSONArray()
        discountProducts.forEach {
            arr.put(JSONObject().put("name", it.name.text.toString())
                .put("price", it.price.text.toString())
                .put("percent", it.percent.text.toString()))
        }
        val first = discountProducts.firstOrNull()
        prefs.edit()
            .putString("discount_products", arr.toString())
            .putString("discount_price", first?.price?.text?.toString() ?: "")
            .putString("discount_percent", first?.percent?.text?.toString() ?: "")
            .apply()
    }

    private fun tabButton(label: String, tab: Int) = actionButton(label, currentTab == tab) {
        if (currentTab == 0) persistProducts() else persistDiscount()
        currentTab = tab
        resultPlain = prefs.getString(if (tab == 0) "last_result" else "last_discount_result", "") ?: ""
        historyOpen = false
        buildScreen()
    }

    private fun field(hintText: String, numeric: Boolean) = EditText(this).apply {
        hint = hintText
        textSize = 15f
        setSingleLine(true)
        inputType = if (numeric) InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL else InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
        setTextColor(if (numeric) green else white)
        setHintTextColor(muted)
        setPadding(dp(10), dp(7), dp(10), dp(7))
        background = rounded(if (darkTheme) Color.rgb(27, 41, 56) else Color.rgb(255, 255, 255), if (darkTheme) Color.rgb(67, 87, 105) else Color.rgb(190, 202, 211), 10)
        layoutParams = LinearLayout.LayoutParams(-1, dp(44)).apply { bottomMargin = dp(5) }
    }

    // Компактные векторные иконки панели графика: разноцветные столбцы и дискета.
    private fun toolbarIconButton(saveIcon: Boolean, description: String, action: () -> Unit): View =
        object : View(this) {
            private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
            init {
                contentDescription = description
                isClickable = true
                isFocusable = true
                setOnClickListener { action() }
            }
            override fun onDraw(canvas: Canvas) {
                super.onDraw(canvas)
                val w = width.toFloat()
                val h = height.toFloat()
                val radius = dp(6).toFloat()
                paint.style = Paint.Style.FILL
                paint.color = panel2
                canvas.drawRoundRect(0f, 0f, w, h, radius, radius, paint)
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = dp(1).toFloat()
                paint.color = if (darkTheme) Color.rgb(65, 86, 105) else Color.rgb(190, 202, 211)
                canvas.drawRoundRect(dp(1).toFloat(), dp(1).toFloat(), w-dp(1), h-dp(1), radius, radius, paint)
                val cx = w / 2f
                val cy = h / 2f
                canvas.save()
                canvas.translate(cx - dp(11), cy - dp(11))
                canvas.scale(dp(22) / 22f, dp(22) / 22f)
                if (!saveIcon) {
                    paint.style = Paint.Style.FILL
                    val colors = intArrayOf(Color.rgb(235,75,75), Color.rgb(245,174,45), Color.rgb(65,190,110), Color.rgb(65,145,230))
                    val heights = floatArrayOf(8f, 13f, 19f, 11f)
                    for (i in 0..3) {
                        paint.color = colors[i]
                        val x = 1f + i * 5.2f
                        canvas.drawRoundRect(x, 20f-heights[i], x+3.5f, 20f, 0.8f, 0.8f, paint)
                    }
                    paint.color = white
                    paint.strokeWidth = 1.2f
                    paint.strokeCap = Paint.Cap.ROUND
                    canvas.drawLine(0f, 21f, 22f, 21f, paint)
                } else {
                    val path = android.graphics.Path().apply {
                        moveTo(4f, 1.5f); lineTo(16f, 1.5f); lineTo(21f, 6.5f)
                        lineTo(21f, 19f); quadTo(21f, 21f, 19f, 21f)
                        lineTo(3f, 21f); quadTo(1f, 21f, 1f, 19f)
                        lineTo(1f, 3.5f); quadTo(1f, 1.5f, 4f, 1.5f); close()
                    }
                    paint.style = Paint.Style.STROKE
                    paint.strokeWidth = 1.8f
                    paint.strokeJoin = Paint.Join.ROUND
                    paint.color = white
                    canvas.drawPath(path, paint)
                    paint.style = Paint.Style.STROKE
                    canvas.drawRect(6f, 2.5f, 16f, 8f, paint)
                    paint.style = Paint.Style.FILL
                    paint.color = Color.rgb(65,190,110)
                    canvas.drawRoundRect(5f, 12f, 17f, 19f, 1f, 1f, paint)
                    paint.style = Paint.Style.STROKE
                    paint.strokeWidth = 1f
                    paint.color = bg
                    canvas.drawLine(8f, 14.5f, 14f, 14.5f, paint)
                    canvas.drawLine(8f, 16.5f, 14f, 16.5f, paint)
                }
                canvas.restore()
            }
        }

    private fun historyDeleteButton(action: () -> Unit, size: Float) = Button(this).apply {
        text = "⌫"; isAllCaps = false; textSize = size
        setTextColor(if (darkTheme) Color.rgb(226, 150, 150) else Color.rgb(165, 76, 76))
        minWidth = 0; minimumWidth = 0; minHeight = 0; minimumHeight = 0
        setPadding(0, 0, 0, 0)
        background = rounded(
            if (darkTheme) Color.rgb(75, 48, 52) else Color.rgb(250, 238, 238),
            if (darkTheme) Color.rgb(95, 58, 62) else Color.rgb(235, 215, 215),
            10
        )
        setOnClickListener { action() }
    }

    private fun sortIconButton(action: () -> Unit) = object : View(this) {
        private val arrowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = white
            style = Paint.Style.STROKE
            strokeWidth = dp(3).toFloat()
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }
        init {
            background = rounded(panel2, if (darkTheme) Color.rgb(65, 86, 105) else Color.rgb(190, 202, 211), 9)
            contentDescription = tr("СОРТИРОВКА")
            setOnClickListener { action() }
        }
        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val centerY = height / 2f
            val leftX = width * 0.38f
            val rightX = width * 0.66f
            val top = height * 0.25f
            val bottom = height * 0.75f
            val head = dp(5).toFloat()
            // Левая стрелка вверх
            canvas.drawLine(leftX, bottom, leftX, top, arrowPaint)
            canvas.drawLine(leftX - head, top + head, leftX, top, arrowPaint)
            canvas.drawLine(leftX + head, top + head, leftX, top, arrowPaint)
            // Правая стрелка вниз
            canvas.drawLine(rightX, top, rightX, bottom, arrowPaint)
            canvas.drawLine(rightX - head, bottom - head, rightX, bottom, arrowPaint)
            canvas.drawLine(rightX + head, bottom - head, rightX, bottom, arrowPaint)
        }
    }

    // Яркая контрастная стрелка переключения высоты панели результатов.
    // Фон кнопки совпадает с поверхностью текущей цветовой схемы.
    private fun resultExpandButton() = object : View(this) {
        private val outline = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(35, 35, 35); style = Paint.Style.STROKE
            strokeWidth = dp(5).toFloat(); strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND
        }
        private val arrow = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(255, 235, 59); style = Paint.Style.STROKE
            strokeWidth = dp(3).toFloat(); strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND
        }
        init {
            background = rounded(panel2, panel2, 9)
            contentDescription = if (resultExpanded) "Свернуть результаты" else "Развернуть результаты"
            isClickable = true
            setOnClickListener { toggleResultExpanded() }
        }
        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val cx = width / 2f
            val cy = height / 2f
            val d = dp(7).toFloat()
            val path = android.graphics.Path().apply {
                if (resultExpanded) {
                    moveTo(cx - d, cy + d / 2); lineTo(cx, cy - d / 2); lineTo(cx + d, cy + d / 2)
                } else {
                    moveTo(cx - d, cy - d / 2); lineTo(cx, cy + d / 2); lineTo(cx + d, cy - d / 2)
                }
            }
            canvas.drawPath(path, outline)
            canvas.drawPath(path, arrow)
        }
    }

    private fun actionButton(label: String, primary: Boolean, action: () -> Unit) = Button(this).apply {
        text = label; textSize = 12f; isAllCaps = false; setTypeface(null, Typeface.BOLD)
        setTextColor(if (primary) Color.rgb(18, 39, 31) else white)
        background = rounded(if (primary) green else panel2, if (primary) green else if (darkTheme) Color.rgb(65, 86, 105) else Color.rgb(190, 202, 211), 22)
        setOnClickListener { action() }
    }

    private fun text(value: String, size: Int, bold: Boolean, color: Int) = TextView(this).apply {
        text = value; textSize = size.toFloat(); setTextColor(color)
        if (bold) setTypeface(null, Typeface.BOLD)
        setPadding(0, dp(2), 0, dp(2))
    }


    // В режиме «Списком» прокрутка останавливается ровно на следующей/предыдущей карточке.
    private fun enableOneCardSnapping(scroll: ScrollView, strip: LinearLayout) {
        var downY = 0f
        scroll.setOnTouchListener { _, event ->
            when (event.actionMasked) {
                android.view.MotionEvent.ACTION_DOWN -> { downY = event.y; false }
                android.view.MotionEvent.ACTION_UP, android.view.MotionEvent.ACTION_CANCEL -> {
                    val swipeDirection = if (event.actionMasked == android.view.MotionEvent.ACTION_UP && kotlin.math.abs(event.y - downY) > dp(18)) {
                        if (event.y < downY) 1 else -1
                    } else 0
                    scroll.post {
                        val cards = (0 until strip.childCount).map { strip.getChildAt(it) }
                        if (cards.isNotEmpty()) {
                            val current = scroll.scrollY
                            val index = cards.indices.minByOrNull { kotlin.math.abs(cards[it].top - current) } ?: 0
                            val next = (index + swipeDirection).coerceIn(0, cards.lastIndex)
                            scroll.smoothScrollTo(0, cards[next].top)
                        }
                    }
                    false
                }
                else -> false
            }
        }
    }

    private fun showSettings() {
        val languages = arrayOf("🇷🇺 Русский", "🇬🇧 English")
        val schemes = arrayOf("Изумрудная", "Тёмно-синяя", "Фиолетовая", "Рубиновая", "Янтарная", "Бирюзовая", "Океанская", "Графитовая", "Розовая", "Лесная", "Закатная", "Индиго")
        val schemesEn = arrayOf("Emerald", "Dark blue", "Violet", "Ruby", "Amber", "Turquoise", "Ocean", "Graphite", "Rose", "Forest", "Sunset", "Indigo")
        val layout = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(18), dp(10), dp(18), dp(8)); setBackgroundColor(panel) }
        val brandHeader = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER; setPadding(0, dp(2), 0, dp(14)) }
        brandHeader.addView(text(tr("ВЫГОДОМЕР"), 24, true, green).apply { gravity = Gravity.CENTER; letterSpacing = 0.12f; setShadowLayer(dp(5).toFloat(), 0f, dp(2).toFloat(), if (darkTheme) Color.rgb(0, 0, 0) else Color.rgb(190, 220, 198)) })
        brandHeader.addView(text(tr("НАСТРОЙКИ"), 12, true, muted).apply { gravity = Gravity.CENTER; letterSpacing = 0.18f; setPadding(0, dp(1), 0, 0) })
        layout.addView(brandHeader, LinearLayout.LayoutParams(-1, ViewGroup.LayoutParams.WRAP_CONTENT))
        layout.addView(text(tr("ЯЗЫК ПРИЛОЖЕНИЯ"), 12, true, white))
        val language = Spinner(this).apply { adapter = themedAdapter(languages); setSelection(if (languageIndex == 2) 1 else 0) }
        layout.addView(language, match())
        layout.addView(text(if (languageIndex == 2) "COLOR SCHEME" else "ЦВЕТОВАЯ СХЕМА", 12, true, white))
        val scheme = Spinner(this).apply {
            adapter = themedAdapter(if (languageIndex == 2) schemesEn else schemes)
            setSelection(themeIndex)
        }
        layout.addView(scheme, match())
        val mode = actionButton(if (darkTheme) tr("ТЁМНАЯ ТЕМА · НАЖМИ ДЛЯ СВЕТЛОЙ") else tr("СВЕТЛАЯ ТЕМА · НАЖМИ ДЛЯ ТЁМНОЙ"), false) {
            darkTheme = !darkTheme
            prefs.edit().putBoolean("dark_theme", darkTheme).apply()
            applyThemeColors()
        }
        layout.addView(mode, match())
        val resetButton = actionButton(tr("СБРОСИТЬ НАСТРОЙКИ"), false) {
            AlertDialog.Builder(this)
                .setTitle(tr("Сброс настроек"))
                .setMessage(tr("Вернуть начальные настройки программы? Будут сброшены язык, цветовая схема, светлая/тёмная тема, единица измерения, режим отображения и вид результатов. Товары и история расчётов останутся без изменений."))
                .setPositiveButton(tr("СБРОСИТЬ")) { _, _ ->
                    // Сбрасываем только параметры интерфейса. Данные товаров и история сохраняются.
                    darkTheme = false
                    themeIndex = 0
                    languageIndex = 1
                    chartMode = false
                    resultDisplayMode = 0
                    comparisonSortIndex = 0
                    discountSortIndex = 0
                    prefs.edit()
                        .putBoolean("dark_theme", false)
                        .putInt("theme_index", 0)
                        .putInt("language_index", 1)
                        .putInt("unit", 0)
                        .putBoolean("all_products_mode", false)
                        .putBoolean("best_choice_chart", false)
                        .putInt("comparison_display_mode", 0)
                        .putInt("discount_display_mode", 0)
                        .apply()
                    applyThemeColors()
                    buildScreen()
                    toast(tr("Настройки возвращены к начальным."))
                }
                .setNegativeButton(tr("ОТМЕНА"), null)
                .show()
                .also { confirmation ->
                    confirmation.getButton(AlertDialog.BUTTON_POSITIVE)?.setTextColor(green)
                    confirmation.getButton(AlertDialog.BUTTON_NEGATIVE)?.setTextColor(white)
                    confirmation.window?.setBackgroundDrawable(rounded(panel, panel2, 16))
                }
        }
        layout.addView(resetButton, LinearLayout.LayoutParams(-1, dp(44)).apply { topMargin = dp(10) })
        val dialog = AlertDialog.Builder(this).setView(layout)
            .setPositiveButton(tr("ПРИМЕНИТЬ"), null).setNegativeButton(tr("ЗАКРЫТЬ"), null).create()
        dialog.setOnShowListener {
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setTextColor(green)
            dialog.getButton(AlertDialog.BUTTON_NEGATIVE).setTextColor(white)
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                languageIndex = if (language.selectedItemPosition == 1) 2 else 1
                themeIndex = scheme.selectedItemPosition.coerceIn(0, 11)
                prefs.edit().putInt("language_index", languageIndex).putInt("theme_index", themeIndex)
                    .putBoolean("dark_theme", darkTheme).putBoolean("all_products_mode", false).apply()
                applyThemeColors(); dialog.dismiss(); buildScreen()
            }
            dialog.window?.setBackgroundDrawable(rounded(panel, panel2, 16))
        }
        dialog.show()
    }

    private fun nextColorScheme() {
        if (currentTab == 0) persistProducts() else persistDiscount()
        themeIndex = (themeIndex + 1) % 12
        prefs.edit().putInt("theme_index", themeIndex).apply()
        applyThemeColors()
        buildScreen()
    }

    private fun switchTheme() {
        if (currentTab == 0) persistProducts() else persistDiscount()
        darkTheme = !darkTheme
        prefs.edit().putBoolean("dark_theme", darkTheme).apply()
        applyThemeColors()
        buildScreen()
    }


    private fun applyThemeColors() {
        // Для каждой цветовой схемы предусмотрены светлый и тёмный варианты.
        // Переключатель режима остаётся независимым от выбранной палитры.
        val palettes = arrayOf(
            intArrayOf(0xFFF1F8F3.toInt(),0xFFFFFFFF.toInt(),0xFFE2EFE5.toInt(),0xFF1E3728.toInt(),0xFF4E6757.toInt(),0xFF188B4E.toInt(),0xFFDAF1E1.toInt(),0xFF2D74AA.toInt(),0xFF126943.toInt()),
            intArrayOf(0xFF142620.toInt(),0xFF1D362C.toInt(),0xFF284639.toInt(),0xFFF5FAF7.toInt(),0xFFBED3C7.toInt(),0xFF44CD84.toInt(),0xFF235B3E.toInt(),0xFF509BD2.toInt(),0xFF126943.toInt()),
            intArrayOf(0xFFEFF5FD.toInt(),0xFFFFFFFF.toInt(),0xFFE0EBFA.toInt(),0xFF1B2B43.toInt(),0xFF5B708F.toInt(),0xFF276CBE.toInt(),0xFFD8E7FB.toInt(),0xFF3082D5.toInt(),0xFF285B9D.toInt()),
            intArrayOf(0xFF0A1324.toInt(),0xFF111F36.toInt(),0xFF1B2E4C.toInt(),0xFFF0F6FF.toInt(),0xFFA1B5D3.toInt(),0xFF5BA6FF.toInt(),0xFF19365B.toInt(),0xFF69B9FF.toInt(),0xFF173967.toInt()),
            intArrayOf(0xFFF0F3FF.toInt(),0xFFFFFFFF.toInt(),0xFFDDE5FF.toInt(),0xFF252D55.toInt(),0xFF68739B.toInt(),0xFF526BD6.toInt(),0xFFD8E0FF.toInt(),0xFF657FE5.toInt(),0xFF35499F.toInt()),
            intArrayOf(0xFF141A36.toInt(),0xFF20294C.toInt(),0xFF303C68.toInt(),0xFFF0F3FF.toInt(),0xFFAAB5DC.toInt(),0xFF8EA5FF.toInt(),0xFF344477.toInt(),0xFF9AB0FF.toInt(),0xFF293B85.toInt()),
            intArrayOf(0xFFFFF0F0.toInt(),0xFFFFFFFF.toInt(),0xFFF8DEDE.toInt(),0xFF4A2528.toInt(),0xFF956C70.toInt(),0xFFBE4654.toInt(),0xFFF6D6DA.toInt(),0xFFD15B69.toInt(),0xFF96303D.toInt()),
            intArrayOf(0xFF2B1218.toInt(),0xFF401C25.toInt(),0xFF592832.toInt(),0xFFFFF2F3.toInt(),0xFFD8AEB4.toInt(),0xFFFF7184.toInt(),0xFF6D303C.toInt(),0xFFE77D8B.toInt(),0xFF8E2637.toInt()),
            intArrayOf(0xFFFFF8EB.toInt(),0xFFFFFFFF.toInt(),0xFFFAEBD0.toInt(),0xFF463016.toInt(),0xFF876C4B.toInt(),0xFFBE7719.toInt(),0xFFFAE5BE.toInt(),0xFFC48B34.toInt(),0xFF91530F.toInt()),
            intArrayOf(0xFF261B0D.toInt(),0xFF3A2A15.toInt(),0xFF523B1B.toInt(),0xFFFFF8EB.toInt(),0xFFD7BE97.toInt(),0xFFFFB84D.toInt(),0xFF69481E.toInt(),0xFFEBA648.toInt(),0xFF854C11.toInt()),
            intArrayOf(0xFFEBFAF8.toInt(),0xFFFFFFFF.toInt(),0xFFD3EFEB.toInt(),0xFF183E3B.toInt(),0xFF537D78.toInt(),0xFF129184.toInt(),0xFFCFF0EB.toInt(),0xFF238B9D.toInt(),0xFF0A6F6C.toInt()),
            intArrayOf(0xFF0C2326.toInt(),0xFF143336.toInt(),0xFF1D484A.toInt(),0xFFEBFAF8.toInt(),0xFFA4CAC5.toInt(),0xFF4AD3BE.toInt(),0xFF1E5B54.toInt(),0xFF46AEBE.toInt(),0xFF0A5B60.toInt()),
            intArrayOf(0xFFECF6FF.toInt(),0xFFFFFFFF.toInt(),0xFFD8EAFE.toInt(),0xFF1E3B59.toInt(),0xFF6586A6.toInt(),0xFF287EC0.toInt(),0xFFD4E9FC.toInt(),0xFF4598D2.toInt(),0xFF155B91.toInt()),
            intArrayOf(0xFF0B2036.toInt(),0xFF142D49.toInt(),0xFF1D3E60.toInt(),0xFFEAF5FF.toInt(),0xFFA6C2DE.toInt(),0xFF69B8F2.toInt(),0xFF214D76.toInt(),0xFF71C5F5.toInt(),0xFF12466F.toInt()),
            intArrayOf(0xFFF2F7FC.toInt(),0xFFFFFFFF.toInt(),0xFFE0E8F1.toInt(),0xFF23303F.toInt(),0xFF697789.toInt(),0xFF57697D.toInt(),0xFFD7E1EE.toInt(),0xFF6E91B4.toInt(),0xFF2F435B.toInt()),
            intArrayOf(0xFF131B27.toInt(),0xFF1D2837.toInt(),0xFF2B394B.toInt(),0xFFF1F6FC.toInt(),0xFFAEBCCC.toInt(),0xFF91B1D3.toInt(),0xFF33445B.toInt(),0xFF789EC6.toInt(),0xFF23364E.toInt()),
            intArrayOf(0xFFFFF1F5.toInt(),0xFFFFFFFF.toInt(),0xFFFADEE8.toInt(),0xFF4B2335.toInt(),0xFF8B5B6F.toInt(),0xFFCD4B7E.toInt(),0xFFF9D5E5.toInt(),0xFFC25D91.toInt(),0xFF97305B.toInt()),
            intArrayOf(0xFF2A1422.toInt(),0xFF3E1D30.toInt(),0xFF562741.toInt(),0xFFFFF1F8.toInt(),0xFFD6A6BE.toInt(),0xFFFF70B1.toInt(),0xFF682A4C.toInt(),0xFFE669A5.toInt(),0xFF842452.toInt()),
            intArrayOf(0xFFEFF8EF.toInt(),0xFFFFFFFF.toInt(),0xFFDCEDDA.toInt(),0xFF223D23.toInt(),0xFF5B775B.toInt(),0xFF3F8B41.toInt(),0xFFD5EDD3.toInt(),0xFF539166.toInt(),0xFF276934.toInt()),
            intArrayOf(0xFF131B16.toInt(),0xFF1B3320.toInt(),0xFF27462C.toInt(),0xFFF2FAF1.toInt(),0xFFAECBAE.toInt(),0xFF70D069.toInt(),0xFF2F5B31.toInt(),0xFF67AD6F.toInt(),0xFF1C5B27.toInt()),
            intArrayOf(0xFFFFF4EC.toInt(),0xFFFFFFFF.toInt(),0xFFFAE2D2.toInt(),0xFF4A2B1F.toInt(),0xFF8B6553.toInt(),0xFFD8693D.toInt(),0xFFFADAC7.toInt(),0xFFCD7D4E.toInt(),0xFF9D4326.toInt()),
            intArrayOf(0xFF2B1818.toInt(),0xFF41221F.toInt(),0xFF582E28.toInt(),0xFFFFF5EF.toInt(),0xFFDAB19F.toInt(),0xFFFF915D.toInt(),0xFF6D362A.toInt(),0xFFE28257.toInt(),0xFF8F3623.toInt()),
            intArrayOf(0xFFF3F1FF.toInt(),0xFFFFFFFF.toInt(),0xFFE4DFFA.toInt(),0xFF2B244C.toInt(),0xFF67608F.toInt(),0xFF6853C4.toInt(),0xFFE0DAFA.toInt(),0xFF7169CD.toInt(),0xFF4B3997.toInt()),
            intArrayOf(0xFF171330.toInt(),0xFF231D44.toInt(),0xFF31295B.toInt(),0xFFF7F4FF.toInt(),0xFFB9B0DC.toInt(),0xFFA691FF.toInt(),0xFF3F3270.toInt(),0xFF9187F0.toInt(),0xFF403187.toInt())
        )
        val palette = palettes[themeIndex.coerceIn(0, 11) * 2 + if (darkTheme) 1 else 0]
        bg = palette[0]; panel = palette[1]; panel2 = palette[2]
        white = palette[3]; muted = palette[4]; green = palette[5]
        greenSoft = palette[6]; blue = palette[7]; headerColor = palette[8]
    }

    private fun localizedUnits(): Array<String> {
        return if (languageIndex == 2) {
            arrayOf("grams (g)", "kilograms (kg)", "milliliters (ml)", "liters (l)", "pieces (pcs)")
        } else {
            arrayOf("граммы (г)", "килограммы (кг)", "миллилитры (мл)", "литры (л)", "штуки (шт)")
        }
    }

    private fun themedAdapter(values: Array<String>, compact: Boolean = false): ArrayAdapter<String> = object : ArrayAdapter<String>(this, android.R.layout.simple_spinner_item, values) {
        override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
            val v = super.getView(position, convertView, parent) as TextView
            v.setTextColor(white); v.textSize = if (compact) 12f else 15f; v.minHeight = dp(if (compact) 22 else 44); v.setPadding(dp( if (compact) 7 else 12), dp(if (compact) 1 else 10), dp(if (compact) 7 else 12), dp(if (compact) 1 else 10)); v.background = rounded(panel2, panel2, 9)
            return v
        }
        override fun getDropDownView(position: Int, convertView: View?, parent: ViewGroup): View {
            val v = super.getDropDownView(position, convertView, parent) as TextView
            v.setTextColor(white); v.textSize = 15f; v.minHeight = dp(48); v.setPadding(dp(14), dp(13), dp(14), dp(13)); v.setBackgroundColor(panel2)
            return v
        }
    }.also { it.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item) }

    private fun tr(value: String): String {
        val en = mapOf(
            "Товар" to "Product", "из" to "of", "ТОВАР" to "PRODUCT",
            "ЛУЧШИЙ ВЫБОР" to "BEST VALUE", "разница" to "difference",
            "Самый выгодный" to "Best value", "за 1" to "per 1",
            "ЦЕНА ДО СКИДКИ" to "PRICE BEFORE DISCOUNT", "СКИДКА" to "DISCOUNT",
            "ЭКОНОМИЯ" to "SAVINGS", "К ОПЛАТЕ" to "TOTAL", "Экономия" to "Savings",
            "скидка" to "discount", "Комментарий к этому расчёту" to "Comment on this calculation",
            "Заполни название, цену и количество товара" to "Enter product name, price and quantity for product",
            "ВЫГОДОМЕР" to "VYGODOMER", "НАСТРОЙКИ" to "SETTINGS",
            "ОТОБРАЖЕНИЕ КАРТОЧЕК" to "CARD DISPLAY", "Страничная" to "Paged",
            "Списком" to "List",
            "Умный расчёт — максимум выгоды" to "Smart calculations — maximum value",
            "РАССЧИТАТЬ" to "CALCULATE", "ЖУРНАЛ" to "HISTORY", "ДОБАВИТЬ ТОВАР" to "ADD PRODUCT",
            "ЯЗЫК ПРИЛОЖЕНИЯ" to "APP LANGUAGE", "НАСТРОЙКИ" to "SETTINGS",
            "ПРИМЕНИТЬ" to "APPLY", "ЗАКРЫТЬ" to "CLOSE",
            "СБРОСИТЬ НАСТРОЙКИ" to "RESET SETTINGS", "Сброс настроек" to "Reset settings",
            "СБРОСИТЬ" to "RESET", "ОТМЕНА" to "CANCEL",
            "Вернуть начальные настройки программы? Будут сброшены язык, цветовая схема, светлая/тёмная тема, единица измерения, режим отображения и вид результатов. Товары и история расчётов останутся без изменений." to "Restore the app's default settings? Language, color scheme, light/dark theme, measurement unit, display mode and result view will be reset. Products and calculation history will remain unchanged.",
            "Настройки возвращены к начальным." to "Settings restored to defaults.",
            "ТЁМНАЯ ТЕМА · НАЖМИ ДЛЯ СВЕТЛОЙ" to "DARK MODE · TAP FOR LIGHT",
            "СВЕТЛАЯ ТЕМА · НАЖМИ ДЛЯ ТЁМНОЙ" to "LIGHT MODE · TAP FOR DARK",
            "СОХРАНИТЬ ПОЛЯ" to "SAVE FIELDS", "Введённые значения сохранены." to "Values saved.",
            "Для сравнения нужно минимум два товара." to "At least two products are required for comparison.",
            "Добавь минимум два товара." to "Add at least two products.",
            "Итог, экономия и процент будут показаны в верхней карточке." to "The total, savings and discount percentage will appear in the top card.",
            "Цена за 1" to "Price per 1", "Разница" to "Difference",
            "Проверь цену и скидку от 0 до 100%." to "Check the price and make sure the discount is between 0 and 100%.",
            "Расчёт автоматически добавлен в историю." to "The calculation was automatically added to history.",
            "ИСТОРИЯ" to "HISTORY",
            "Нажми — открыть · удерживай — комментарий" to "Tap to open · hold to add a comment",
            "Комментарий к расчёту" to "Calculation comment",
            "Расчёт восстановлен. Можно изменить данные и рассчитать заново." to "Calculation restored. You can edit the values and calculate again.",
            "СРАВНЕНИЕ" to "COMPARISON", "Результат появится здесь после расчёта." to "The result will appear here after calculation.",
            "Для расчёта скидки нужен минимум один товар." to "At least one product is required to calculate a discount.",
            "Проверь название, цену и скидку от 0 до 100%." to "Check the product name, price and discount from 0 to 100%.",
            "ЦЕНА ДО СКИДКИ" to "PRICE BEFORE DISCOUNT", "РЕЗУЛЬТАТ СКИДКИ" to "DISCOUNT RESULT",
            "ЕДИНИЦА ИЗМЕРЕНИЯ ДЛЯ ВСЕХ ТОВАРОВ" to "UNIT FOR ALL PRODUCTS",
            "РАСЧЁТ СКИДКИ" to "DISCOUNT CALCULATION", "Цена до скидки" to "Price before discount",
            "Скидка в процентах" to "Discount percentage", "Название товара" to "Product name",
            "Цена" to "Price", "Количество" to "Quantity", "ЦЕНА" to "PRICE",
            "КОЛИЧЕСТВО" to "QUANTITY", "ИТОГО К ОПЛАТЕ" to "TOTAL TO PAY",
            "История пока пуста." to "History is empty.", "СОХРАНИТЬ" to "SAVE",
            "ОТМЕНА" to "CANCEL", "ЕДИНИЦА ИЗМЕРЕНИЯ" to "UNIT",
            "ВИД СПИСКА" to "VIEW", "ВСЕ ТОВАРЫ" to "ALL PRODUCTS",
            "ПО ОДНОМУ" to "ONE BY ONE", "ОЧИСТИТЬ" to "CLEAR", "ТОВАРЫ" to "PRODUCTS",
            "ЦЕНА ЗА 1" to "PRICE PER 1", "ОЦЕНКА" to "RATING", "НАЗАД" to "BACK", "ВПЕРЁД" to "NEXT"
        )
        return if (languageIndex == 2) en[value] ?: value else value
    }

    private fun rounded(fill: Int, stroke: Int, radius: Int) = GradientDrawable().apply {
        setColor(fill); cornerRadius = dp(radius).toFloat(); setStroke(dp(1), stroke)
    }
    private fun interpolate(a: Int, b: Int, t: Double): Int {
        val f = t.coerceIn(0.0, 1.0)
        return Color.rgb(
            (Color.red(a) + (Color.red(b) - Color.red(a)) * f).toInt(),
            (Color.green(a) + (Color.green(b) - Color.green(a)) * f).toInt(),
            (Color.blue(a) + (Color.blue(b) - Color.blue(a)) * f).toInt()
        )
    }
    private fun number(input: EditText): Double? = input.text.toString().trim().replace(',', '.').toDoubleOrNull()
    private fun money(value: Double): String = String.format(Locale.getDefault(), "%.2f", value)
    private fun compactMoney(value: Double): String {
        val rounded = kotlin.math.round(value)
        if (kotlin.math.abs(value - rounded) < 0.0000001) return rounded.toLong().toString()
        return String.format(Locale.getDefault(), "%.2f", value).trimEnd('0').trimEnd('.', ',')
    }
    private fun dateTime(time: Long): String = SimpleDateFormat("dd.MM.yy HH:mm", Locale.getDefault()).format(Date(time))
    private fun match() = LinearLayout.LayoutParams(-1, ViewGroup.LayoutParams.WRAP_CONTENT)
    private fun toast(value: String) = Toast.makeText(this, value, Toast.LENGTH_SHORT).show()
    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()
    private fun HorizontalScrollView.childAtEnd(): Int = getChildAt(0)?.width ?: 0
}