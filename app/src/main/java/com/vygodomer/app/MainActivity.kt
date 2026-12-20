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
import android.graphics.Rect
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.text.InputType
import android.text.TextWatcher
import android.text.Editable
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.*
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class MainActivity : Activity() {
    private data class Product(val name: EditText, val price: EditText, val amount: EditText, val card: LinearLayout)
    private val products = mutableListOf<Product>()
    private lateinit var root: LinearLayout
    private lateinit var resultBox: LinearLayout
    private lateinit var workArea: LinearLayout
    private lateinit var productStrip: LinearLayout
    private lateinit var historyPanel: LinearLayout
    private lateinit var bottomBar: LinearLayout
    private lateinit var unitRowView: LinearLayout
    private val productFieldScrolls = mutableListOf<ScrollView>()
    private lateinit var historyButton: Button
    private lateinit var unitSpinner: Spinner
    private lateinit var horizontalCards: HorizontalScrollView
    private lateinit var verticalCards: ScrollView
    private lateinit var modeButton: Button
    private lateinit var pagerControls: LinearLayout
    private var allProductsMode = false
    private lateinit var discountPrice: EditText
    private lateinit var discountPercent: EditText
    private var currentTab = 0
    private var historyOpen = false
    private var resultPlain = ""
    private var chartMode = false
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
    private val units = arrayOf("граммы (г)", "килограммы (кг)", "миллилитры (мл)", "литры (л)", "штуки (шт)")

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
        currentTab = savedInstanceState?.getInt("tab") ?: 0
        darkTheme = prefs.getBoolean("dark_theme", false)
        themeIndex = prefs.getInt("theme_index", 0).coerceIn(0, 5)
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
        root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(12), dp(7), dp(12), dp(8))
            setBackgroundColor(bg)
        }
        val heading = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        heading.background = rounded(Color.rgb(18, 105, 67), Color.rgb(18, 105, 67), 14)
        heading.setPadding(dp(10), dp(5), dp(6), dp(5))
        heading.addView(text(tr("ВЫГОДОМЕР"), 17, true, Color.WHITE), LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        heading.addView(actionButton("◐", false) { switchTheme() }, LinearLayout.LayoutParams(dp(42), dp(38)))
        heading.addView(actionButton("⚙", false) { showSettings() }, LinearLayout.LayoutParams(dp(42), dp(38)))
        root.addView(heading)
        root.addView(text(tr("Умный расчёт — максимум выгоды"), 11, false, muted))
        val tabs = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; setPadding(0, dp(7), 0, dp(5)) }
        tabs.addView(tabButton(tr("СРАВНЕНИЕ"), 0), LinearLayout.LayoutParams(0, dp(40), 1f).apply { rightMargin = dp(4) })
        tabs.addView(tabButton(tr("СКИДКА"), 1), LinearLayout.LayoutParams(0, dp(40), 1f).apply { leftMargin = dp(4) })
        root.addView(tabs)

        resultBox = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(12), dp(9), dp(12), dp(9))
            background = rounded(panel, panel2, 14)
        }
        chartMode = prefs.getBoolean("best_choice_chart", false)
        val stored = prefs.getString(if (currentTab == 0) "last_result" else "last_discount_result", "") ?: ""
        resultBox.addView(text(stored.ifBlank { tr("Результат появится здесь после расчёта.") }, 14, true, if (stored.isBlank()) muted else green))
        root.addView(resultBox, LinearLayout.LayoutParams(-1, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(6) })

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
        } else buildDiscount()

        // Журнал расположен внизу экрана — непосредственно над панелью действий.
        root.addView(historyPanel, LinearLayout.LayoutParams(-1, dp(116)).apply { topMargin = dp(5) })
        buildBottomBar()
        setContentView(root)
        root.viewTreeObserver.addOnGlobalLayoutListener {
            val visible = Rect()
            root.getWindowVisibleDisplayFrame(visible)
            val keyboardVisible = root.rootView.height - visible.bottom > dp(180)
            if (root.childCount >= 7) {
                root.getChildAt(0).visibility = if (keyboardVisible) View.GONE else View.VISIBLE
                root.getChildAt(1).visibility = if (keyboardVisible) View.GONE else View.VISIBLE
                root.getChildAt(2).visibility = if (keyboardVisible) View.GONE else View.VISIBLE
                resultBox.visibility = if (keyboardVisible) View.GONE else View.VISIBLE
                historyPanel.visibility = if (keyboardVisible) View.GONE else if (historyOpen) View.VISIBLE else View.GONE
                bottomBar.visibility = if (keyboardVisible) View.GONE else View.VISIBLE
                unitRowView.visibility = if (keyboardVisible) View.GONE else View.VISIBLE
            }
            productFieldScrolls.forEach { scroll ->
                val h = if (keyboardVisible) (visible.bottom - visible.top - dp(105)).coerceAtLeast(dp(95)) else dp(190)
                if (scroll.layoutParams.height != h) {
                    scroll.layoutParams.height = h
                    scroll.requestLayout()
                }
            }
        }
    }

    private fun buildComparison() {
        val unitRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        unitRowView = unitRow
        unitRow.addView(text(tr("ЕДИНИЦА ИЗМЕРЕНИЯ"), 11, true, muted), LinearLayout.LayoutParams(0, dp(42), 1f))
        unitSpinner = Spinner(this).apply {
            adapter = themedAdapter(localizedUnits()); setPopupBackgroundDrawable(rounded(panel, panel2, 10))
            setSelection(prefs.getInt("unit", 0).coerceIn(units.indices))
            onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
                override fun onNothingSelected(parent: AdapterView<*>?) {}
                override fun onItemSelected(parent: AdapterView<*>?, view: View?, position: Int, id: Long) { prefs.edit().putInt("unit", position).apply() }
            }
        }
        unitRow.addView(unitSpinner, LinearLayout.LayoutParams(0, dp(44), 0.85f)); workArea.addView(unitRow, match())
        allProductsMode = false
        productStrip = LinearLayout(this).apply { orientation = if (allProductsMode) LinearLayout.VERTICAL else LinearLayout.HORIZONTAL; gravity = Gravity.TOP }
        horizontalCards = HorizontalScrollView(this).apply { isFillViewport = false; isHorizontalScrollBarEnabled = true }
        verticalCards = ScrollView(this).apply { isFillViewport = false; isVerticalScrollBarEnabled = true }
        if (allProductsMode) verticalCards.addView(productStrip) else horizontalCards.addView(productStrip)
        workArea.addView(if (allProductsMode) verticalCards else horizontalCards, LinearLayout.LayoutParams(-1, 0, 1f).apply { topMargin = dp(5) })
        pagerControls = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        val pageLabel = text(tr("ТОВАРЫ") + " · 1", 10, true, muted).apply { gravity = Gravity.CENTER }
        pagerControls.addView(actionButton("‹", false) { horizontalCards.smoothScrollTo((horizontalCards.scrollX - horizontalCards.width).coerceAtLeast(0), 0) }, LinearLayout.LayoutParams(dp(42), dp(30)))
        pagerControls.addView(pageLabel, LinearLayout.LayoutParams(0, dp(30), 1f))
        pagerControls.addView(actionButton("›", false) { horizontalCards.smoothScrollTo(horizontalCards.scrollX + horizontalCards.width, 0) }, LinearLayout.LayoutParams(dp(42), dp(30)))
        workArea.addView(pagerControls)
        horizontalCards.setOnScrollChangeListener { _, x, _, _, _ -> pageLabel.text = tr("ТОВАРЫ") + " · " + (x / horizontalCards.width.coerceAtLeast(1) + 1) + "/" + products.size }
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
        val savedPrice = prefs.getString("discount_price", "") ?: ""
        val savedPercent = prefs.getString("discount_percent", "") ?: ""
        discountPrice = field(tr("Цена до скидки"), true).apply { setText(savedPrice) }
        discountPercent = field(tr("Скидка в процентах"), true).apply { setText(savedPercent) }
        workArea.addView(discountPrice, match().apply { topMargin = dp(10) })
        workArea.addView(discountPercent, match().apply { topMargin = dp(8) })
        workArea.addView(text(tr("Итог, экономия и процент будут показаны в верхней карточке."), 12, false, muted))
        workArea.addView(View(this), LinearLayout.LayoutParams(1, 0, 1f))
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
        card.addView(separator, LinearLayout.LayoutParams(-1, dp(1)).apply { bottomMargin = dp(8) })
        val name = field(tr("Название товара"), false).apply { setText(label) }
        val price = field(tr("Цена"), true).apply { setText(priceValue) }
        val amount = field(tr("Количество"), true).apply { setText(amountValue) }
        // При открытии клавиатуры автоматически прокручиваем карточку к активному полю.
        listOf(name, price, amount).forEach { input ->
            input.setOnFocusChangeListener { focusedView, hasFocus ->
                if (hasFocus) focusedView.post {
                    focusedView.requestRectangleOnScreen(Rect(0, 0, focusedView.width, focusedView.height), true)
                }
            }
        }
        val fieldsScroll = ScrollView(this).apply {
            isFillViewport = false
            isVerticalScrollBarEnabled = true
            overScrollMode = View.OVER_SCROLL_IF_CONTENT_SCROLLS
        }
        val fields = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        fields.addView(name, match().apply { bottomMargin = dp(8) })
        fields.addView(text(tr("ЦЕНА"), 10, true, muted).apply { setPadding(dp(2), dp(2), 0, dp(2)) })
        fields.addView(price, match().apply { bottomMargin = dp(8) })
        fields.addView(text(tr("КОЛИЧЕСТВО"), 10, true, muted).apply { setPadding(dp(2), dp(2), 0, dp(2)) })
        fields.addView(amount, match())
        fieldsScroll.addView(fields)
        productFieldScrolls.add(fieldsScroll)
        card.addView(fieldsScroll, LinearLayout.LayoutParams(-1, dp(190)))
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
        }
        bar.addView(actionRow, LinearLayout.LayoutParams(-1, dp(62)).apply { leftMargin = dp(8); rightMargin = dp(8); bottomMargin = dp(4) })
        val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER }
        historyButton = actionButton("▤  " + tr("ЖУРНАЛ"), false) { toggleHistory() }
        if (currentTab == 0) {
            row.addView(actionButton("↺  " + tr("ОЧИСТИТЬ"), false) { clearComparison() }, LinearLayout.LayoutParams(0, dp(42), 1f).apply { rightMargin = dp(4) })
            row.addView(historyButton, LinearLayout.LayoutParams(0, dp(42), 1f).apply { leftMargin = dp(4) })
        } else {
            row.addView(actionButton(tr("СОХРАНИТЬ ПОЛЯ"), false) { persistDiscount(); toast(tr("Введённые значения сохранены.")) }, LinearLayout.LayoutParams(0, dp(42), 1f))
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
        val sorted = values.sortedBy { it.second }
        renderComparison(sorted)
        prefs.edit().putString("last_result", resultPlain).apply()
        persistProducts()
        autoSaveHistory(0, resultPlain)
    }

    // Отрисовка результата вынесена отдельно: её можно повторно вызвать
    // при запуске приложения и восстановлении записи из журнала.
    private fun renderComparison(sorted: List<Pair<String, Double>>) {
        if (sorted.isEmpty()) return
        lastComparison = sorted.toList()
        val unitIndex = if (::unitSpinner.isInitialized) unitSpinner.selectedItemPosition.coerceIn(units.indices) else prefs.getInt("unit", 0).coerceIn(units.indices)
        val unit = localizedUnits()[unitIndex].substringAfter("(").substringBefore(")")
        val min = sorted.first().second
        val max = sorted.last().second
        resultBox.removeAllViews()

        val bestHeader = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        bestHeader.addView(text(tr("ЛУЧШИЙ ВЫБОР") + " · ${sorted.first().first}", 14, true, green),
            LinearLayout.LayoutParams(0, dp(34), 1f))
        val toggle = actionButton(if (chartMode) "☷" else "▥", false) {
            chartMode = !chartMode
            prefs.edit().putBoolean("best_choice_chart", chartMode).apply()
            renderComparison(lastComparison)
        }.apply {
            textSize = 17f
            contentDescription = tr(if (chartMode) "Показать список" else "Показать график")
        }
        bestHeader.addView(toggle, LinearLayout.LayoutParams(dp(34), dp(30)).apply { rightMargin = dp(4) })
        val saveChart = actionButton("↓", false) { saveBestChoiceChart() }.apply {
            textSize = 18f
            contentDescription = tr("Сохранить график")
        }
        bestHeader.addView(saveChart, LinearLayout.LayoutParams(dp(34), dp(30)))
        resultBox.addView(bestHeader)

        if (chartMode) {
            val chart = createBestChoiceChart(sorted)
            val chartScroll = HorizontalScrollView(this).apply {
                isHorizontalScrollBarEnabled = true
                isFillViewport = false
                addView(chart, ViewGroup.LayoutParams(
                    maxOf(dp(300), dp(sorted.size * 82)), dp(158)))
            }
            resultBox.addView(chartScroll, LinearLayout.LayoutParams(-1, dp(158)).apply { topMargin = dp(3) })
        } else {
            val tableScroll = ScrollView(this).apply {
                isFillViewport = false
                isVerticalScrollBarEnabled = true
            }
            val table = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
            tableScroll.addView(table)
            val tableHeader = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(8), dp(5), dp(8), dp(5))
                background = rounded(panel2, panel2, 7)
            }
            tableHeader.addView(text(tr("ТОВАР"), 9, true, muted), LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.15f))
            tableHeader.addView(text(tr("ЦЕНА ЗА 1"), 9, true, muted).apply { gravity = Gravity.END }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            tableHeader.addView(text(tr("ОЦЕНКА"), 9, true, muted).apply { gravity = Gravity.END }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 0.7f))
            table.addView(tableHeader, match().apply { bottomMargin = dp(3) })

            sorted.forEachIndexed { index, item ->
                val color = bestChoiceColor(index, sorted.size)
                val mark = when {
                    max == min -> "★"
                    index == 0 -> "★"
                    index == sorted.lastIndex -> "▲"
                    else -> "●"
                }
                val row = LinearLayout(this).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    setPadding(dp(8), dp(6), dp(8), dp(6))
                    background = rounded(color, color, 7)
                }
                row.addView(text(item.first, 11, true, Color.WHITE), LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.15f))
                row.addView(text(money(item.second), 12, true, Color.WHITE).apply { gravity = Gravity.END }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
                row.addView(text(mark, 13, true, Color.WHITE).apply { gravity = Gravity.END }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 0.7f))
                table.addView(row, match().apply { bottomMargin = dp(3) })
            }
            resultBox.addView(tableScroll, LinearLayout.LayoutParams(-1, dp(92)).apply { topMargin = dp(4) })
        }
        resultBox.addView(text(tr("Цена за 1") + " $unit · " + tr("разница") + ": ${money(max - min)}", 10, false, muted))
        resultPlain = tr("Самый выгодный") + ": ${sorted.first().first}\n" +
            sorted.joinToString("\n") { "${it.first}: ${money(it.second)} " + tr("за 1") + " $unit" } +
            "\n" + tr("Разница") + ": ${money(max - min)}"
    }

    private fun bestChoiceColor(index: Int, count: Int): Int {
        val palette = intArrayOf(
            Color.rgb(20, 145, 75),
            Color.rgb(125, 185, 65),
            Color.rgb(220, 185, 45),
            Color.rgb(235, 130, 45),
            Color.rgb(190, 55, 55)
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
            column.addView(text(money(item.second), 9, true, white).apply { gravity = Gravity.CENTER; maxLines = 1 }, LinearLayout.LayoutParams(-1, dp(20)))
            val area = android.widget.FrameLayout(this)
            val heightPx = ((dp(94) * (item.second / maxValue)).toInt()).coerceAtLeast(dp(5))
            val barColor = bestChoiceColor(index, items.size)
            val bar = View(this).apply { background = rounded(barColor, barColor, 5) }
            area.addView(bar, android.widget.FrameLayout.LayoutParams(dp(30), heightPx, Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL))
            column.addView(area, LinearLayout.LayoutParams(-1, 0, 1f))
            val label = if (item.first.length > 9) item.first.take(8) + "…" else item.first
            column.addView(text(label, 9, true, muted).apply { gravity = Gravity.CENTER; maxLines = 1 }, LinearLayout.LayoutParams(-1, dp(22)))
            chart.addView(column, LinearLayout.LayoutParams(dp(82), dp(150)).apply { leftMargin = dp(2); rightMargin = dp(2) })
        }
        return chart
    }

    private fun saveBestChoiceChart() {
        if (lastComparison.size < 2) {
            toast(tr("Сначала рассчитай сравнение товаров."))
            return
        }
        try {
            val chartWidth = maxOf(dp(360), dp(lastComparison.size * 100))
            val chartView = createBestChoiceChart(lastComparison)
            val widthSpec = View.MeasureSpec.makeMeasureSpec(chartWidth, View.MeasureSpec.EXACTLY)
            val heightSpec = View.MeasureSpec.makeMeasureSpec(dp(190), View.MeasureSpec.EXACTLY)
            chartView.measure(widthSpec, heightSpec)
            chartView.layout(0, 0, chartWidth, dp(190))
            val bitmap = Bitmap.createBitmap(chartWidth, dp(190), Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bitmap)
            canvas.drawColor(if (darkTheme) bg else Color.WHITE)
            chartView.draw(canvas)

            val fileName = "Vygodomer_chart_${System.currentTimeMillis()}.png"
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val values = ContentValues().apply {
                    put(MediaStore.Images.Media.DISPLAY_NAME, fileName)
                    put(MediaStore.Images.Media.MIME_TYPE, "image/png")
                    put(MediaStore.Images.Media.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/Выгодомер")
                    put(MediaStore.Images.Media.IS_PENDING, 1)
                }
                val uri = contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                    ?: throw IllegalStateException("Не удалось создать файл")
                contentResolver.openOutputStream(uri)?.use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
                    ?: throw IllegalStateException("Не удалось записать файл")
                values.clear()
                values.put(MediaStore.Images.Media.IS_PENDING, 0)
                contentResolver.update(uri, values, null, null)
            } else {
                val folder = File(getExternalFilesDir(Environment.DIRECTORY_PICTURES), "Выгодомер")
                if (!folder.exists()) folder.mkdirs()
                FileOutputStream(File(folder, fileName)).use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
            }
            bitmap.recycle()
            toast(tr("График сохранён в папку «Изображения/Выгодомер»."))
        } catch (e: Exception) {
            toast(tr("Не удалось сохранить график.") + " " + (e.message ?: ""))
        }
    }

    private fun calculateDiscount() {
        val price = number(discountPrice); val percent = number(discountPercent)
        if (price == null || percent == null || price < 0 || percent < 0 || percent > 100) { toast(tr("Проверь цену и скидку от 0 до 100%.")); return }
        val saving = price * percent / 100.0
        resultPlain = tr("ЦЕНА ДО СКИДКИ") + ": ${money(price)}\n" + tr("СКИДКА") + ": ${money(percent)}%\n" + tr("ЭКОНОМИЯ") + ": ${money(saving)}\n" + tr("К ОПЛАТЕ") + ": ${money(price - saving)}"
        prefs.edit().putString("last_discount_result", resultPlain).apply()
        renderDiscountResult(price, percent, saving)
        persistDiscount()
        autoSaveHistory(1, resultPlain)
    }

    private fun renderDiscountResult(price: Double, percent: Double, saving: Double) {
        resultBox.removeAllViews()
        resultBox.addView(text(tr("ИТОГО К ОПЛАТЕ"), 11, true, muted))
        resultBox.addView(text(money(price - saving), 27, true, green))
        resultBox.addView(text(tr("Экономия") + " ${money(saving)}  ·  " + tr("скидка") + " ${money(percent)}%", 12, true, white))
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
        } else item.put("price", discountPrice.text.toString()).put("percent", discountPercent.text.toString())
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
        title.addView(text(tr("ИСТОРИЯ · ИЗБРАННОЕ СВЕРХУ"), 11, true, green), LinearLayout.LayoutParams(0, dp(25), 1f))
        title.addView(actionButton("⌫", false) { confirmClearHistory() }.apply {
            textSize = 15f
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
            val delete = actionButton("×", false) { confirmDeleteHistoryItem(obj) }.apply {
                textSize = 19f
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
            discountPrice.setText(obj.optString("price"))
            discountPercent.setText(obj.optString("percent"))
            prefs.edit().putString("last_discount_result", resultPlain).apply()
            val price = number(discountPrice); val percent = number(discountPercent)
            if (price != null && percent != null) renderDiscountResult(price, percent, price * percent / 100.0) else renderPlain(resultPlain)
        }
        persistProducts()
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
        discountPrice.setText(""); discountPercent.setText("")
        resultPlain = ""
        prefs.edit().putString("last_discount_result", "").putString("discount_price", "").putString("discount_percent", "").apply()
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

    private fun persistDiscount() {
        prefs.edit().putString("discount_price", discountPrice.text.toString()).putString("discount_percent", discountPercent.text.toString()).apply()
    }

    private fun tabButton(label: String, tab: Int) = actionButton(label, currentTab == tab) {
        if (currentTab == 0) persistProducts() else if (::discountPrice.isInitialized) persistDiscount()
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
        setTextColor(if (numeric) { if (darkTheme) Color.rgb(130, 245, 180) else Color.rgb(18, 105, 67) } else white)
        setHintTextColor(muted)
        setPadding(dp(10), dp(7), dp(10), dp(7))
        background = rounded(if (darkTheme) Color.rgb(27, 41, 56) else Color.rgb(255, 255, 255), if (darkTheme) Color.rgb(67, 87, 105) else Color.rgb(190, 202, 211), 10)
        layoutParams = LinearLayout.LayoutParams(-1, dp(44)).apply { bottomMargin = dp(5) }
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


    private fun showSettings() {
        val languages = arrayOf("🇷🇺 Русский", "🇬🇧 English")
        val layout = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(18), dp(8), dp(18), dp(4)); setBackgroundColor(panel) }
        layout.addView(text(tr("ЯЗЫК ПРИЛОЖЕНИЯ"), 12, true, white))
        val language = Spinner(this).apply { adapter = themedAdapter(languages); setSelection(if (languageIndex == 2) 1 else 0) }
        layout.addView(language, match())
        val mode = actionButton(if (darkTheme) tr("ТЁМНАЯ ТЕМА · НАЖМИ ДЛЯ СВЕТЛОЙ") else tr("СВЕТЛАЯ ТЕМА · НАЖМИ ДЛЯ ТЁМНОЙ"), false) {
            darkTheme = !darkTheme; prefs.edit().putBoolean("dark_theme", darkTheme).apply(); applyThemeColors()
        }
        layout.addView(mode, match())
        val dialog = AlertDialog.Builder(this).setTitle(tr("НАСТРОЙКИ")).setView(layout)
            .setPositiveButton(tr("ПРИМЕНИТЬ"), null).setNegativeButton(tr("ЗАКРЫТЬ"), null).create()
        dialog.setOnShowListener {
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setTextColor(green)
            dialog.getButton(AlertDialog.BUTTON_NEGATIVE).setTextColor(white)
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                languageIndex = if (language.selectedItemPosition == 1) 2 else 1
                prefs.edit().putInt("language_index", languageIndex).putBoolean("dark_theme", darkTheme).apply()
                applyThemeColors(); dialog.dismiss(); buildScreen()
            }
            dialog.window?.setBackgroundDrawable(rounded(panel, panel2, 16))
        }
        dialog.show()
    }

    private fun switchTheme() {
        if (currentTab == 0) persistProducts() else if (::discountPrice.isInitialized) persistDiscount()
        darkTheme = !darkTheme
        prefs.edit().putBoolean("dark_theme", darkTheme).apply()
        applyThemeColors()
        buildScreen()
    }


    private fun applyThemeColors() {
        if (darkTheme) {
            bg = Color.rgb(20, 38, 32); panel = Color.rgb(29, 54, 44); panel2 = Color.rgb(40, 70, 57)
            white = Color.rgb(245, 250, 247); muted = Color.rgb(190, 211, 199)
            green = Color.rgb(68, 205, 132); greenSoft = Color.rgb(35, 91, 62); blue = Color.rgb(80, 155, 210)
        } else {
            bg = Color.rgb(241, 248, 243); panel = Color.WHITE; panel2 = Color.rgb(226, 239, 229)
            white = Color.rgb(30, 55, 40); muted = Color.rgb(78, 103, 87)
            green = Color.rgb(24, 139, 78); greenSoft = Color.rgb(218, 241, 225); blue = Color.rgb(45, 116, 170)
        }
    }

    private fun localizedUnits(): Array<String> {
        val all = arrayOf(
            arrayOf("грами (г)", "кілограм (кг)", "мілілітри (мл)", "літри (л)", "штуки (шт)"),
            arrayOf("граммы (г)", "килограммы (кг)", "миллилитры (мл)", "литры (л)", "штуки (шт)"),
            arrayOf("grams (g)", "kilograms (kg)", "milliliters (ml)", "liters (l)", "pieces (pcs)"),
            arrayOf("gramy (g)", "kilogramy (kg)", "mililitry (ml)", "litry (l)", "sztuki (szt)"),
            arrayOf("Gramm (g)", "Kilogramm (kg)", "Milliliter (ml)", "Liter (l)", "Stück (St.)"),
            arrayOf("grammes (g)", "kilogrammes (kg)", "millilitres (ml)", "litres (l)", "pièces (pcs)"),
            arrayOf("gramos (g)", "kilogramos (kg)", "mililitros (ml)", "litros (l)", "unidades (uds.)"),
            arrayOf("grammi (g)", "chilogrammi (kg)", "millilitri (ml)", "litri (l)", "pezzi (pz)"),
            arrayOf("gramas (g)", "quilogramas (kg)", "mililitros (ml)", "litros (l)", "unidades (un.)"),
            arrayOf("grame (g)", "kilograme (kg)", "mililitri (ml)", "litri (l)", "bucăți (buc)")
        )
        return all.getOrElse(languageIndex) { all[1] }
    }

    private fun themedAdapter(values: Array<String>): ArrayAdapter<String> = object : ArrayAdapter<String>(this, android.R.layout.simple_spinner_item, values) {
        override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
            val v = super.getView(position, convertView, parent) as TextView
            v.setTextColor(white); v.textSize = 15f; v.minHeight = dp(44); v.setPadding(dp(12), dp(10), dp(12), dp(10)); v.background = rounded(panel2, panel2, 9)
            return v
        }
        override fun getDropDownView(position: Int, convertView: View?, parent: ViewGroup): View {
            val v = super.getDropDownView(position, convertView, parent) as TextView
            v.setTextColor(white); v.textSize = 15f; v.minHeight = dp(48); v.setPadding(dp(14), dp(13), dp(14), dp(13)); v.setBackgroundColor(panel2)
            return v
        }
    }.also { it.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item) }

    private fun tr(value: String): String {
        val uk = mapOf("Товар" to "Товар", "из" to "із", "ТОВАР" to "ТОВАР", "ЛУЧШИЙ ВЫБОР" to "НАЙКРАЩИЙ ВИБІР", "разница" to "різниця", "Самый выгодный" to "Найвигідніший", "за 1" to "за 1", "ЦЕНА ДО СКИДКИ" to "ЦІНА ДО ЗНИЖКИ", "СКИДКА" to "ЗНИЖКА", "ЭКОНОМИЯ" to "ЕКОНОМІЯ", "К ОПЛАТЕ" to "ДО СПЛАТИ", "Экономия" to "Економія", "скидка" to "знижка", "Комментарий к этому расчёту" to "Коментар до цього розрахунку", "Заполни название, цену и количество товара" to "Заповни назву, ціну та кількість товару", "ВЫГОДОМЕР" to "КАЛЬКУЛЯТОР ТОВАРІВ", "Умный расчёт — максимум выгоды" to "Розумний розрахунок — максимум вигоди", "РАССЧИТАТЬ" to "РОЗРАХУВАТИ", "ЖУРНАЛ" to "ЖУРНАЛ", "ДОБАВИТЬ ТОВАР" to "ДОДАТИ ТОВАР", "ЯЗЫК ПРИЛОЖЕНИЯ" to "МОВА ЗАСТОСУНКУ", "НАСТРОЙКИ" to "НАЛАШТУВАННЯ", "ПРИМЕНИТЬ" to "ЗАСТОСУВАТИ", "ЗАКРЫТЬ" to "ЗАКРИТИ", "ТЁМНАЯ ТЕМА · НАЖМИ ДЛЯ СВЕТЛОЙ" to "ТЕМНА ТЕМА · НАТИСНИ ДЛЯ СВІТЛОЇ", "СВЕТЛАЯ ТЕМА · НАЖМИ ДЛЯ ТЁМНОЙ" to "СВІТЛА ТЕМА · НАТИСНИ ДЛЯ ТЕМНОЇ", "СОХРАНИТЬ ПОЛЯ" to "ЗБЕРЕГТИ ПОЛЯ", "Введённые значения сохранены." to "Введені значення збережено.")
        val en = mapOf("Товар" to "Product", "из" to "of", "ТОВАР" to "PRODUCT", "ЛУЧШИЙ ВЫБОР" to "BEST VALUE", "разница" to "difference", "Самый выгодный" to "Best value", "за 1" to "per 1", "ЦЕНА ДО СКИДКИ" to "PRICE BEFORE DISCOUNT", "СКИДКА" to "DISCOUNT", "ЭКОНОМИЯ" to "SAVINGS", "К ОПЛАТЕ" to "TOTAL", "Экономия" to "Savings", "скидка" to "discount", "Комментарий к этому расчёту" to "Comment on this calculation", "Заполни название, цену и количество товара" to "Enter product name, price and quantity for product", "ВЫГОДОМЕР" to "VYGODOMER", "Умный расчёт — максимум выгоды" to "Smart calculations — maximum value", "РАССЧИТАТЬ" to "CALCULATE", "ЖУРНАЛ" to "HISTORY", "ДОБАВИТЬ ТОВАР" to "ADD PRODUCT", "ЯЗЫК ПРИЛОЖЕНИЯ" to "APP LANGUAGE", "НАСТРОЙКИ" to "SETTINGS", "ПРИМЕНИТЬ" to "APPLY", "ЗАКРЫТЬ" to "CLOSE", "ТЁМНАЯ ТЕМА · НАЖМИ ДЛЯ СВЕТЛОЙ" to "DARK MODE · TAP FOR LIGHT", "СВЕТЛАЯ ТЕМА · НАЖМИ ДЛЯ ТЁМНОЙ" to "LIGHT MODE · TAP FOR DARK", "СОХРАНИТЬ ПОЛЯ" to "SAVE FIELDS", "Введённые значения сохранены." to "Values saved.", "Для сравнения нужно минимум два товара." to "At least two products are required for comparison.", "Добавь минимум два товара." to "Add at least two products.", "Итог, экономия и процент будут показаны в верхней карточке." to "The total, savings and discount percentage will appear in the top card.", "Цена за 1" to "Price per 1", "Разница" to "Difference", "Проверь цену и скидку от 0 до 100%." to "Check the price and make sure the discount is between 0 and 100%.", "Расчёт автоматически добавлен в историю." to "The calculation was automatically added to history.", "ИСТОРИЯ · ИЗБРАННОЕ СВЕРХУ" to "HISTORY · FAVORITES FIRST", "Нажми — открыть · удерживай — комментарий" to "Tap to open · hold to add a comment", "Комментарий к расчёту" to "Calculation comment", "Расчёт восстановлен. Можно изменить данные и рассчитать заново." to "Calculation restored. You can edit the values and calculate again.")
        val pl = mapOf("Товар" to "Produkt", "из" to "z", "ТОВАР" to "PRODUKT", "ЛУЧШИЙ ВЫБОР" to "NAJLEPSZY WYBÓR", "разница" to "różnica", "Самый выгодный" to "Najkorzystniejszy", "за 1" to "za 1", "ЦЕНА ДО СКИДКИ" to "CENA PRZED RABATEM", "СКИДКА" to "RABAT", "ЭКОНОМИЯ" to "OSZCZĘDNOŚĆ", "К ОПЛАТЕ" to "DO ZAPŁATY", "Экономия" to "Oszczędność", "скидка" to "rabat", "Комментарий к этому расчёту" to "Komentarz do obliczenia", "Заполни название, цену и количество товара" to "Wpisz nazwę, cenę i ilość produktu", "ВЫГОДОМЕР" to "VYGODOMER", "Умный расчёт — максимум выгоды" to "Mądre obliczenia — maksymalne korzyści", "РАССЧИТАТЬ" to "OBLICZ", "ЖУРНАЛ" to "HISTORIA", "ДОБАВИТЬ ТОВАР" to "DODAJ PRODUKT", "ЯЗЫК ПРИЛОЖЕНИЯ" to "JĘZYK APLIKACJI", "НАСТРОЙКИ" to "USTAWIENIA", "ПРИМЕНИТЬ" to "ZASTOSUJ", "ЗАКРЫТЬ" to "ZAMKNIJ", "СОХРАНИТЬ ПОЛЯ" to "ZAPISZ POLA")
        val de = mapOf("Товар" to "Produkt", "из" to "von", "ТОВАР" to "PRODUKT", "ЛУЧШИЙ ВЫБОР" to "BESTER PREIS", "разница" to "Differenz", "Самый выгодный" to "Am günstigsten", "за 1" to "pro 1", "ЦЕНА ДО СКИДКИ" to "PREIS VOR RABATT", "СКИДКА" to "RABATT", "ЭКОНОМИЯ" to "ERSPARNIS", "К ОПЛАТЕ" to "ZU ZAHLEN", "Экономия" to "Ersparnis", "скидка" to "Rabatt", "Комментарий к этому расчёту" to "Kommentar zur Berechnung", "Заполни название, цену и количество товара" to "Produktname, Preis und Menge eingeben", "ВЫГОДОМЕР" to "VYGODOMER", "Умный расчёт — максимум выгоды" to "Clever rechnen — mehr sparen", "РАССЧИТАТЬ" to "BERECHNEN", "ЖУРНАЛ" to "VERLAUF", "ДОБАВИТЬ ТОВАР" to "PRODUKT HINZUFÜGEN", "ЯЗЫК ПРИЛОЖЕНИЯ" to "APP-SPRACHE", "НАСТРОЙКИ" to "EINSTELLUNGEN", "ПРИМЕНИТЬ" to "ANWENDEN", "ЗАКРЫТЬ" to "SCHLIESSEN", "СОХРАНИТЬ ПОЛЯ" to "FELDER SPEICHERN")
        val fr = mapOf("Товар" to "Produit", "из" to "sur", "ТОВАР" to "PRODUIT", "ЛУЧШИЙ ВЫБОР" to "MEILLEUR CHOIX", "разница" to "différence", "Самый выгодный" to "Le plus avantageux", "за 1" to "par 1", "ЦЕНА ДО СКИДКИ" to "PRIX AVANT REMISE", "СКИДКА" to "REMISE", "ЭКОНОМИЯ" to "ÉCONOMIE", "К ОПЛАТЕ" to "À PAYER", "Экономия" to "Économie", "скидка" to "remise", "Комментарий к этому расчёту" to "Commentaire sur ce calcul", "Заполни название, цену и количество товара" to "Saisissez le nom, le prix et la quantité du produit", "ВЫГОДОМЕР" to "VYGODOMER", "Умный расчёт — максимум выгоды" to "Calcul intelligent — économies maximales", "РАССЧИТАТЬ" to "CALCULER", "ЖУРНАЛ" to "HISTORIQUE", "ДОБАВИТЬ ТОВАР" to "AJOUTER UN PRODUIT", "ЯЗЫК ПРИЛОЖЕНИЯ" to "LANGUE DE L’APPLICATION", "НАСТРОЙКИ" to "PARAMÈTRES", "ПРИМЕНИТЬ" to "APPLIQUER", "ЗАКРЫТЬ" to "FERMER", "СОХРАНИТЬ ПОЛЯ" to "ENREGISTRER")
        val es = mapOf("Товар" to "Producto", "из" to "de", "ТОВАР" to "PRODUCTO", "ЛУЧШИЙ ВЫБОР" to "MEJOR OPCIÓN", "разница" to "diferencia", "Самый выгодный" to "Más económico", "за 1" to "por 1", "ЦЕНА ДО СКИДКИ" to "PRECIO ANTES DEL DESCUENTO", "СКИДКА" to "DESCUENTO", "ЭКОНОМИЯ" to "AHORRO", "К ОПЛАТЕ" to "A PAGAR", "Экономия" to "Ahorro", "скидка" to "descuento", "Комментарий к этому расчёту" to "Comentario del cálculo", "Заполни название, цену и количество товара" to "Introduce nombre, precio y cantidad del producto", "ВЫГОДОМЕР" to "VYGODOMER", "Умный расчёт — максимум выгоды" to "Cálculo inteligente — máximo ahorro", "РАССЧИТАТЬ" to "CALCULAR", "ЖУРНАЛ" to "HISTORIAL", "ДОБАВИТЬ ТОВАР" to "AÑADIR PRODUCTO", "ЯЗЫК ПРИЛОЖЕНИЯ" to "IDIOMA DE LA APP", "НАСТРОЙКИ" to "AJUSTES", "ПРИМЕНИТЬ" to "APLICAR", "ЗАКРЫТЬ" to "CERRAR", "СОХРАНИТЬ ПОЛЯ" to "GUARDAR CAMPOS")
        val it = mapOf("Товар" to "Prodotto", "из" to "di", "ТОВАР" to "PRODOTTO", "ЛУЧШИЙ ВЫБОР" to "SCELTA MIGLIORE", "разница" to "differenza", "Самый выгодный" to "Più conveniente", "за 1" to "per 1", "ЦЕНА ДО СКИДКИ" to "PREZZO PRIMA DELLO SCONTO", "СКИДКА" to "SCONTO", "ЭКОНОМИЯ" to "RISPARMIO", "К ОПЛАТЕ" to "DA PAGARE", "Экономия" to "Risparmio", "скидка" to "sconto", "Комментарий к этому расчёту" to "Commento al calcolo", "Заполни название, цену и количество товара" to "Inserisci nome, prezzo e quantità del prodotto", "ВЫГОДОМЕР" to "VYGODOMER", "Умный расчёт — максимум выгоды" to "Calcolo intelligente — massimo risparmio", "РАССЧИТАТЬ" to "CALCOLA", "ЖУРНАЛ" to "CRONOLOGIA", "ДОБАВИТЬ ТОВАР" to "AGGIUNGI PRODOTTO", "ЯЗЫК ПРИЛОЖЕНИЯ" to "LINGUA APP", "НАСТРОЙКИ" to "IMPOSTAZIONI", "ПРИМЕНИТЬ" to "APPLICA", "ЗАКРЫТЬ" to "CHIUDI", "СОХРАНИТЬ ПОЛЯ" to "SALVA CAMPI")
        val pt = mapOf("Товар" to "Produto", "из" to "de", "ТОВАР" to "PRODUTO", "ЛУЧШИЙ ВЫБОР" to "MELHOR OPÇÃO", "разница" to "diferença", "Самый выгодный" to "Mais económico", "за 1" to "por 1", "ЦЕНА ДО СКИДКИ" to "PREÇO ANTES DO DESCONTO", "СКИДКА" to "DESCONTO", "ЭКОНОМИЯ" to "POUPANÇA", "К ОПЛАТЕ" to "A PAGAR", "Экономия" to "Poupança", "скидка" to "desconto", "Комментарий к этому расчёту" to "Comentário deste cálculo", "Заполни название, цену и количество товара" to "Introduza nome, preço e quantidade do produto", "ВЫГОДОМЕР" to "VYGODOMER", "Умный расчёт — максимум выгоды" to "Cálculo inteligente — máxima economia", "РАССЧИТАТЬ" to "CALCULAR", "ЖУРНАЛ" to "HISTÓRICO", "ДОБАВИТЬ ТОВАР" to "ADICIONAR PRODUTO", "ЯЗЫК ПРИЛОЖЕНИЯ" to "IDIOMA DA APP", "НАСТРОЙКИ" to "DEFINIÇÕES", "ПРИМЕНИТЬ" to "APLICAR", "ЗАКРЫТЬ" to "FECHAR", "СОХРАНИТЬ ПОЛЯ" to "GUARDAR CAMPOS")
        val ro = mapOf("Товар" to "Produs", "из" to "din", "ТОВАР" to "PRODUS", "ЛУЧШИЙ ВЫБОР" to "CEA MAI AVANTAJOASĂ", "разница" to "diferență", "Самый выгодный" to "Cel mai avantajos", "за 1" to "per 1", "ЦЕНА ДО СКИДКИ" to "PREȚ ÎNAINTE DE REDUCERE", "СКИДКА" to "REDUCERE", "ЭКОНОМИЯ" to "ECONOMIE", "К ОПЛАТЕ" to "DE PLATĂ", "Экономия" to "Economie", "скидка" to "reducere", "Комментарий к этому расчёту" to "Comentariu pentru calcul", "Заполни название, цену и количество товара" to "Introdu numele, prețul și cantitatea produsului", "ВЫГОДОМЕР" to "VYGODOMER", "Умный расчёт — максимум выгоды" to "Calcul inteligent — economie maximă", "РАССЧИТАТЬ" to "CALCULEAZĂ", "ЖУРНАЛ" to "ISTORIC", "ДОБАВИТЬ ТОВАР" to "ADAUGĂ PRODUS", "ЯЗЫК ПРИЛОЖЕНИЯ" to "LIMBA APLICAȚIEI", "НАСТРОЙКИ" to "SETĂRI", "ПРИМЕНИТЬ" to "APLICĂ", "ЗАКРЫТЬ" to "ÎNCHIDE", "СОХРАНИТЬ ПОЛЯ" to "SALVEAZĂ CÂMPURILE")
        val common = arrayOf(
            mapOf("СРАВНЕНИЕ" to "ПОРІВНЯННЯ", "СКИДКА" to "ЗНИЖКА", "Результат появится здесь после расчёта." to "Результат з’явиться тут після розрахунку.", "ЕДИНИЦА ИЗМЕРЕНИЯ ДЛЯ ВСЕХ ТОВАРОВ" to "ОДИНИЦЯ ВИМІРУ ДЛЯ ВСІХ ТОВАРІВ", "РАСЧЁТ СКИДКИ" to "РОЗРАХУНОК ЗНИЖКИ", "Цена до скидки" to "Ціна до знижки", "Скидка в процентах" to "Знижка у відсотках", "Название товара" to "Назва товару", "Цена" to "Ціна", "Количество" to "Кількість", "ЦЕНА" to "ЦІНА", "КОЛИЧЕСТВО" to "КІЛЬКІСТЬ", "ИТОГО К ОПЛАТЕ" to "РАЗОМ ДО СПЛАТИ", "История пока пуста." to "Історія поки порожня.", "СОХРАНИТЬ" to "ЗБЕРЕГТИ", "ОТМЕНА" to "СКАСУВАТИ"),
            emptyMap(),
            mapOf("СРАВНЕНИЕ" to "COMPARISON", "СКИДКА" to "DISCOUNT", "Результат появится здесь после расчёта." to "The result will appear here after calculation.", "ЕДИНИЦА ИЗМЕРЕНИЯ ДЛЯ ВСЕХ ТОВАРОВ" to "UNIT FOR ALL PRODUCTS", "РАСЧЁТ СКИДКИ" to "DISCOUNT CALCULATION", "Цена до скидки" to "Price before discount", "Скидка в процентах" to "Discount percentage", "Название товара" to "Product name", "Цена" to "Price", "Количество" to "Quantity", "ЦЕНА" to "PRICE", "КОЛИЧЕСТВО" to "QUANTITY", "ИТОГО К ОПЛАТЕ" to "TOTAL TO PAY", "История пока пуста." to "History is empty.", "СОХРАНИТЬ" to "SAVE", "ОТМЕНА" to "CANCEL", "ЕДИНИЦА ИЗМЕРЕНИЯ" to "UNIT", "ВИД СПИСКА" to "VIEW", "ВСЕ ТОВАРЫ" to "ALL PRODUCTS", "ПО ОДНОМУ" to "ONE BY ONE", "ОЧИСТИТЬ" to "CLEAR", "ТОВАРЫ" to "PRODUCTS"),
            mapOf("СРАВНЕНИЕ" to "PORÓWNANIE", "СКИДКА" to "RABAT", "Результат появится здесь после расчёта." to "Wynik pojawi się po obliczeniu.", "ЕДИНИЦА ИЗМЕРЕНИЯ ДЛЯ ВСЕХ ТОВАРОВ" to "JEDNOSTKA DLA WSZYSTKICH PRODUKTÓW", "РАСЧЁТ СКИДКИ" to "OBLICZANIE RABATU", "Цена до скидки" to "Cena przed rabatem", "Скидка в процентах" to "Rabat procentowy", "Название товара" to "Nazwa produktu", "Цена" to "Cena", "Количество" to "Ilość", "ЦЕНА" to "CENA", "КОЛИЧЕСТВО" to "ILOŚĆ", "ИТОГО К ОПЛАТЕ" to "DO ZAPŁATY", "История пока пуста." to "Historia jest pusta.", "СОХРАНИТЬ" to "ZAPISZ", "ОТМЕНА" to "ANULUJ"),
            mapOf("СРАВНЕНИЕ" to "VERGLEICH", "СКИДКА" to "RABATT", "Результат появится здесь после расчёта." to "Das Ergebnis erscheint nach der Berechnung.", "ЕДИНИЦА ИЗМЕРЕНИЯ ДЛЯ ВСЕХ ТОВАРОВ" to "EINHEIT FÜR ALLE PRODUKTE", "РАСЧЁТ СКИДКИ" to "RABATT BERECHNEN", "Цена до скидки" to "Preis vor Rabatt", "Скидка в процентах" to "Rabatt in Prozent", "Название товара" to "Produktname", "Цена" to "Preis", "Количество" to "Menge", "ЦЕНА" to "PREIS", "КОЛИЧЕСТВО" to "MENGE", "ИТОГО К ОПЛАТЕ" to "ZU ZAHLEN", "История пока пуста." to "Der Verlauf ist leer.", "СОХРАНИТЬ" to "SPEICHERN", "ОТМЕНА" to "ABBRECHEN"),
            mapOf("СРАВНЕНИЕ" to "COMPARAISON", "СКИДКА" to "REMISE", "Результат появится здесь после расчёта." to "Le résultat apparaîtra après le calcul.", "ЕДИНИЦА ИЗМЕРЕНИЯ ДЛЯ ВСЕХ ТОВАРОВ" to "UNITÉ POUR TOUS LES PRODUITS", "РАСЧЁТ СКИДКИ" to "CALCUL DE REMISE", "Цена до скидки" to "Prix avant remise", "Скидка в процентах" to "Remise en pourcentage", "Название товара" to "Nom du produit", "Цена" to "Prix", "Количество" to "Quantité", "ЦЕНА" to "PRIX", "КОЛИЧЕСТВО" to "QUANTITÉ", "ИТОГО К ОПЛАТЕ" to "TOTAL À PAYER", "История пока пуста." to "L’historique est vide.", "СОХРАНИТЬ" to "ENREGISTRER", "ОТМЕНА" to "ANNULER"),
            mapOf("СРАВНЕНИЕ" to "COMPARACIÓN", "СКИДКА" to "DESCUENTO", "Результат появится здесь после расчёта." to "El resultado aparecerá tras calcular.", "ЕДИНИЦА ИЗМЕРЕНИЯ ДЛЯ ВСЕХ ТОВАРОВ" to "UNIDAD PARA TODOS LOS PRODUCTOS", "РАСЧЁТ СКИДКИ" to "CÁLCULO DEL DESCUENTO", "Цена до скидки" to "Precio antes del descuento", "Скидка в процентах" to "Descuento porcentual", "Название товара" to "Nombre del producto", "Цена" to "Precio", "Количество" to "Cantidad", "ЦЕНА" to "PRECIO", "КОЛИЧЕСТВО" to "CANTIDAD", "ИТОГО К ОПЛАТЕ" to "TOTAL A PAGAR", "История пока пуста." to "El historial está vacío.", "СОХРАНИТЬ" to "GUARDAR", "ОТМЕНА" to "CANCELAR"),
            mapOf("СРАВНЕНИЕ" to "CONFRONTO", "СКИДКА" to "SCONTO", "Результат появится здесь после расчёта." to "Il risultato apparirà dopo il calcolo.", "ЕДИНИЦА ИЗМЕРЕНИЯ ДЛЯ ВСЕХ ТОВАРОВ" to "UNITÀ PER TUTTI I PRODOTTI", "РАСЧЁТ СКИДКИ" to "CALCOLO DELLO SCONTO", "Цена до скидки" to "Prezzo prima dello sconto", "Скидка в процентах" to "Sconto percentuale", "Название товара" to "Nome prodotto", "Цена" to "Prezzo", "Количество" to "Quantità", "ЦЕНА" to "PREZZO", "КОЛИЧЕСТВО" to "QUANTITÀ", "ИТОГО К ОПЛАТЕ" to "TOTALE DA PAGARE", "История пока пуста." to "La cronologia è vuota.", "СОХРАНИТЬ" to "SALVA", "ОТМЕНА" to "ANNULLA"),
            mapOf("СРАВНЕНИЕ" to "COMPARAÇÃO", "СКИДКА" to "DESCONTO", "Результат появится здесь после расчёта." to "O resultado aparecerá após o cálculo.", "ЕДИНИЦА ИЗМЕРЕНИЯ ДЛЯ ВСЕХ ТОВАРОВ" to "UNIDADE PARA TODOS OS PRODUTOS", "РАСЧЁТ СКИДКИ" to "CÁLCULO DO DESCONTO", "Цена до скидки" to "Preço antes do desconto", "Скидка в процентах" to "Desconto percentual", "Название товара" to "Nome do produto", "Цена" to "Preço", "Количество" to "Quantidade", "ЦЕНА" to "PREÇO", "КОЛИЧЕСТВО" to "QUANTIDADE", "ИТОГО К ОПЛАТЕ" to "TOTAL A PAGAR", "История пока пуста." to "O histórico está vazio.", "СОХРАНИТЬ" to "GUARDAR", "ОТМЕНА" to "CANCELAR"),
            mapOf("СРАВНЕНИЕ" to "COMPARAȚIE", "СКИДКА" to "REDUCERE", "Результат появится здесь после расчёта." to "Rezultatul va apărea după calcul.", "ЕДИНИЦА ИЗМЕРЕНИЯ ДЛЯ ВСЕХ ТОВАРОВ" to "UNITATE PENTRU TOATE PRODUSELE", "РАСЧЁТ СКИДКИ" to "CALCULUL REDUCERII", "Цена до скидки" to "Preț înainte de reducere", "Скидка в процентах" to "Reducere procentuală", "Название товара" to "Numele produsului", "Цена" to "Preț", "Количество" to "Cantitate", "ЦЕНА" to "PREȚ", "КОЛИЧЕСТВО" to "CANTITATE", "ИТОГО К ОПЛАТЕ" to "TOTAL DE PLATĂ", "История пока пуста." to "Istoricul este gol.", "СОХРАНИТЬ" to "SALVEAZĂ", "ОТМЕНА" to "ANULEAZĂ")
        )
        val maps = arrayOf(uk, emptyMap(), en, pl, de, fr, es, it, pt, ro)
        val extra = arrayOf(
            mapOf("ЦЕНА ЗА 1" to "ЦІНА ЗА 1", "ОЦЕНКА" to "ОЦІНКА", "НАЗАД" to "НАЗАД", "ВПЕРЁД" to "ДАЛІ"),
            mapOf("ЦЕНА ЗА 1" to "ЦЕНА ЗА 1", "ОЦЕНКА" to "ОЦЕНКА", "НАЗАД" to "НАЗАД", "ВПЕРЁД" to "ВПЕРЁД"),
            mapOf("ЦЕНА ЗА 1" to "PRICE PER 1", "ОЦЕНКА" to "RATING", "НАЗАД" to "BACK", "ВПЕРЁД" to "NEXT"),
            mapOf("ЦЕНА ЗА 1" to "CENA ZA 1", "ОЦЕНКА" to "OCENA", "НАЗАД" to "WSTECZ", "ВПЕРЁД" to "DALEJ"),
            mapOf("ЦЕНА ЗА 1" to "PREIS PRO 1", "ОЦЕНКА" to "BEWERTUNG", "НАЗАД" to "ZURÜCK", "ВПЕРЁД" to "WEITER"),
            mapOf("ЦЕНА ЗА 1" to "PRIX POUR 1", "ОЦЕНКА" to "ÉVALUATION", "НАЗАД" to "RETOUR", "ВПЕРЁД" to "SUIVANT"),
            mapOf("ЦЕНА ЗА 1" to "PRECIO POR 1", "ОЦЕНКА" to "VALORACIÓN", "НАЗАД" to "ATRÁS", "ВПЕРЁД" to "SIGUIENTE"),
            mapOf("ЦЕНА ЗА 1" to "PREZZO PER 1", "ОЦЕНКА" to "VALUTAZIONE", "НАЗАД" to "INDIETRO", "ВПЕРЁД" to "AVANTI"),
            mapOf("ЦЕНА ЗА 1" to "PREÇO POR 1", "ОЦЕНКА" to "AVALIAÇÃO", "НАЗАД" to "VOLTAR", "ВПЕРЁД" to "AVANÇAR"),
            mapOf("ЦЕНА ЗА 1" to "PREȚ PER 1", "ОЦЕНКА" to "EVALUARE", "НАЗАД" to "ÎNAPOI", "ВПЕРЁД" to "ÎNAINTE")
        )
        return extra.getOrNull(languageIndex)?.get(value)
            ?: common.getOrNull(languageIndex)?.get(value)
            ?: maps.getOrNull(languageIndex)?.get(value)
            ?: value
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
    private fun dateTime(time: Long): String = SimpleDateFormat("dd.MM.yy HH:mm", Locale.getDefault()).format(Date(time))
    private fun match() = LinearLayout.LayoutParams(-1, ViewGroup.LayoutParams.WRAP_CONTENT)
    private fun toast(value: String) = Toast.makeText(this, value, Toast.LENGTH_SHORT).show()
    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()
    private fun HorizontalScrollView.childAtEnd(): Int = getChildAt(0)?.width ?: 0
}