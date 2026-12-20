package com.vygodomer.app

import android.app.Activity
import android.app.AlertDialog
import android.os.Bundle
import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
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
    private lateinit var historyButton: Button
    private lateinit var unitSpinner: Spinner
    private lateinit var discountPrice: EditText
    private lateinit var discountPercent: EditText
    private var currentTab = 0
    private var historyOpen = false
    private var resultPlain = ""
    private val prefs by lazy { getSharedPreferences("vygodomer_history", Context.MODE_PRIVATE) }
    private var darkTheme = true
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
        currentTab = savedInstanceState?.getInt("tab") ?: 0
        darkTheme = prefs.getBoolean("dark_theme", true)
        themeIndex = prefs.getInt("theme_index", 0).coerceIn(0, 5)
        languageIndex = prefs.getInt("language_index", 1).coerceIn(0, 9)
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
        heading.addView(text("КАЛЬКУЛЯТОР ТОВАРОВ", 19, true, white), LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        heading.addView(actionButton("⚙", false) { showSettings() }, LinearLayout.LayoutParams(dp(42), dp(38)))
        root.addView(heading)
        root.addView(text("Сравнивай цены. Находи настоящую выгоду.", 11, false, muted))
        val tabs = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; setPadding(0, dp(7), 0, dp(5)) }
        tabs.addView(tabButton("СРАВНЕНИЕ", 0), LinearLayout.LayoutParams(0, dp(40), 1f).apply { rightMargin = dp(4) })
        tabs.addView(tabButton("СКИДКА", 1), LinearLayout.LayoutParams(0, dp(40), 1f).apply { leftMargin = dp(4) })
        root.addView(tabs)

        resultBox = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(12), dp(9), dp(12), dp(9))
            background = rounded(panel, panel2, 14)
        }
        val stored = prefs.getString(if (currentTab == 0) "last_result" else "last_discount_result", "") ?: ""
        resultBox.addView(text(stored.ifBlank { "Результат появится здесь после расчёта." }, 14, true, if (stored.isBlank()) muted else green))
        root.addView(resultBox, LinearLayout.LayoutParams(-1, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(6) })

        historyPanel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            visibility = View.GONE
            setPadding(dp(7), dp(6), dp(7), dp(6))
            background = rounded(panel, panel2, 12)
        }
        root.addView(historyPanel, LinearLayout.LayoutParams(-1, dp(116)).apply { bottomMargin = dp(5) })

        workArea = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER_HORIZONTAL }
        root.addView(workArea, LinearLayout.LayoutParams(-1, 0, 1f))

        if (currentTab == 0) buildComparison() else buildDiscount()
        buildBottomBar()
        setContentView(root)
    }

    private fun buildComparison() {
        workArea.addView(text("ЕДИНИЦА ИЗМЕРЕНИЯ ДЛЯ ВСЕХ ТОВАРОВ", 10, true, muted))
        unitSpinner = Spinner(this).apply {
            adapter = ArrayAdapter(this@MainActivity, android.R.layout.simple_spinner_dropdown_item, units).also { it.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item) }
            setSelection(prefs.getInt("unit", 0).coerceIn(units.indices))
            onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
                override fun onNothingSelected(parent: AdapterView<*>?) {}
                override fun onItemSelected(parent: AdapterView<*>?, view: View?, position: Int, id: Long) { prefs.edit().putInt("unit", position).apply() }
            }
        }
        workArea.addView(unitSpinner, LinearLayout.LayoutParams(-1, dp(42)))
        val horizontal = HorizontalScrollView(this).apply {
            isFillViewport = false
            isHorizontalScrollBarEnabled = true
            overScrollMode = View.OVER_SCROLL_IF_CONTENT_SCROLLS
        }
        productStrip = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.TOP }
        horizontal.addView(productStrip, ViewGroup.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.MATCH_PARENT))
        
        workArea.addView(horizontal, LinearLayout.LayoutParams(-1, 0, 1f).apply { topMargin = dp(5) })
        val pager = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setPadding(0, dp(5), 0, dp(2)) }
        val pageLabel = text("Товар 1 из 2", 12, true, muted).apply { gravity = Gravity.CENTER }
        val pageStep = dp((resources.displayMetrics.widthPixels / resources.displayMetrics.density).toInt() - 58)
        val previous = actionButton("← НАЗАД", false) { horizontal.smoothScrollTo((horizontal.scrollX - pageStep).coerceAtLeast(0), 0) }
        val next = actionButton("ВПЕРЁД →", false) { horizontal.smoothScrollTo(horizontal.scrollX + pageStep, 0) }
        pager.addView(previous, LinearLayout.LayoutParams(0, dp(38), 1f).apply { rightMargin = dp(5) })
        pager.addView(pageLabel, LinearLayout.LayoutParams(0, dp(38), 0.8f))
        pager.addView(next, LinearLayout.LayoutParams(0, dp(38), 1f).apply { leftMargin = dp(5) })
        workArea.addView(pager)
        horizontal.setOnScrollChangeListener { _, scrollX, _, _, _ ->
            if (products.isNotEmpty()) {
                val page = (scrollX / pageStep.coerceAtLeast(1)).coerceIn(0, products.size - 1)
                pageLabel.text = "Товар ${page + 1} из ${products.size}"
            }
        }

        val saved = loadProducts()
        if (saved.isEmpty()) {
            addProduct("Товар 1", "", "")
            addProduct("Товар 2", "", "")
        } else saved.forEach { addProduct(it.optString("name"), it.optString("price"), it.optString("amount")) }
        horizontal.post { horizontal.scrollTo(horizontal.childAtEnd(), 0) }
    }

    private fun buildDiscount() {
        workArea.addView(text("РАСЧЁТ СКИДКИ", 12, true, muted))
        val savedPrice = prefs.getString("discount_price", "") ?: ""
        val savedPercent = prefs.getString("discount_percent", "") ?: ""
        discountPrice = field("Цена до скидки", true).apply { setText(savedPrice) }
        discountPercent = field("Скидка в процентах", true).apply { setText(savedPercent) }
        workArea.addView(discountPrice, match().apply { topMargin = dp(10) })
        workArea.addView(discountPercent, match().apply { topMargin = dp(8) })
        workArea.addView(text("Итог, экономия и процент будут показаны в верхней карточке.", 12, false, muted))
        workArea.addView(View(this), LinearLayout.LayoutParams(1, 0, 1f))
    }

    private fun addProduct(label: String, priceValue: String, amountValue: String) {
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(10), dp(9), dp(10), dp(9))
            background = rounded(panel, panel2, 14)
        }
        val index = products.size + 1
        val header = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        header.addView(text("ТОВАР $index", 12, true, green), LinearLayout.LayoutParams(0, dp(30), 1f))
        val remove = Button(this).apply {
            text = "×"; isAllCaps = false; textSize = 20f; setTextColor(white)
            background = rounded(panel2, panel2, 9)
            setOnClickListener {
                if (products.size <= 2) { toast("Для сравнения нужно минимум два товара."); return@setOnClickListener }
                products.removeAll { it.card === card }
                productStrip.removeView(card)
                renumberProducts()
                persistProducts()
            }
        }
        header.addView(remove, LinearLayout.LayoutParams(dp(36), dp(32)))
        card.addView(header)
        val name = field("Название товара", false).apply { setText(label) }
        val price = field("Цена", true).apply { setText(priceValue) }
        val amount = field("Количество", true).apply { setText(amountValue) }
        card.addView(name, match().apply { topMargin = dp(7) })
        card.addView(text("ЦЕНА", 9, true, muted))
        card.addView(price, match())
        card.addView(text("КОЛИЧЕСТВО", 9, true, muted))
        card.addView(amount, match())
        val p = Product(name, price, amount, card)
        products.add(p)
        val cardWidth = (resources.displayMetrics.widthPixels / resources.displayMetrics.density).toInt() - 58
        productStrip.addView(card, LinearLayout.LayoutParams(dp(cardWidth), ViewGroup.LayoutParams.WRAP_CONTENT).apply { rightMargin = dp(8) })
        card.setOnFocusChangeListener { _, _ -> persistProducts() }
    }

    private fun renumberProducts() {
        products.forEachIndexed { index, p ->
            val header = p.card.getChildAt(0) as LinearLayout
            (header.getChildAt(0) as TextView).text = "ТОВАР ${index + 1}"
        }
    }

    private fun buildBottomBar() {
        val bar = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, dp(6), 0, 0)
            background = rounded(bg, bg, 0)
        }
        val top = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        historyButton = actionButton("ИСТОРИЯ", false) { toggleHistory() }
        top.addView(historyButton, LinearLayout.LayoutParams(0, dp(43), 1f).apply { rightMargin = dp(4) })
        if (currentTab == 0) {
            top.addView(actionButton("+ ТОВАР", false) {
                addProduct("Товар ${products.size + 1}", "", "")
                val hs = workArea.getChildAt(2) as? HorizontalScrollView
                hs?.post { hs.fullScroll(View.FOCUS_RIGHT) }
                persistProducts()
            }, LinearLayout.LayoutParams(0, dp(43), 1f).apply { leftMargin = dp(4) })
        } else {
            top.addView(actionButton("РАССЧИТАТЬ", true) { calculateDiscount() }, LinearLayout.LayoutParams(0, dp(43), 1f).apply { leftMargin = dp(4) })
        }
        bar.addView(top)
        val bottom = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        bottom.addView(actionButton("ОЧИСТИТЬ", false) { if (currentTab == 0) clearComparison() else clearDiscount() }, LinearLayout.LayoutParams(0, dp(42), 1f).apply { rightMargin = dp(4) })
        if (currentTab == 0) bottom.addView(actionButton("СРАВНИТЬ", true) { compareProducts() }, LinearLayout.LayoutParams(0, dp(42), 1f).apply { leftMargin = dp(4) })
        else bottom.addView(actionButton("СОХРАНИТЬ ПОЛЯ", false) { persistDiscount(); toast("Введённые значения сохранены.") }, LinearLayout.LayoutParams(0, dp(42), 1f).apply { leftMargin = dp(4) })
        bar.addView(bottom)
        root.addView(bar)
    }

    private fun compareProducts() {
        if (products.size < 2) { toast("Добавь минимум два товара."); return }
        val values = mutableListOf<Pair<String, Double>>()
        products.forEachIndexed { i, p ->
            val price = number(p.price); val amount = number(p.amount)
            if (p.name.text.toString().isBlank() || price == null || amount == null || price <= 0 || amount <= 0) {
                toast("Заполни название, цену и количество товара ${i + 1}."); return
            }
            values.add(p.name.text.toString().trim() to (price / amount))
        }
        val sorted = values.sortedBy { it.second }
        val unit = units[unitSpinner.selectedItemPosition].substringAfter("(").substringBefore(")")
        val min = sorted.first().second; val max = sorted.last().second
        resultBox.removeAllViews()
        resultBox.addView(text("ЛУЧШИЙ ВЫБОР · ${sorted.first().first}", 15, true, green))
        sorted.forEach { item ->
            val t = if (max == min) 0.0 else (item.second - min) / (max - min)
            val color = interpolate(Color.rgb(46, 112, 78), Color.rgb(112, 76, 83), t)
            val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setPadding(dp(8), dp(4), dp(8), dp(4)); background = rounded(color, color, 8) }
            row.addView(text(item.first, 12, true, white), LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            row.addView(text("${money(item.second)}", 14, true, green))
            resultBox.addView(row, match().apply { topMargin = dp(3) })
        }
        resultBox.addView(text("Цена за 1 $unit · разница: ${money(max - min)}", 10, false, muted))
        resultPlain = "Самый выгодный: ${sorted.first().first}\n" + sorted.joinToString("\n") { "${it.first}: ${money(it.second)} за 1 $unit" } + "\nРазница: ${money(max - min)}"
        prefs.edit().putString("last_result", resultPlain).apply()
        persistProducts()
        autoSaveHistory(0, resultPlain)
    }

    private fun calculateDiscount() {
        val price = number(discountPrice); val percent = number(discountPercent)
        if (price == null || percent == null || price < 0 || percent < 0 || percent > 100) { toast("Проверь цену и скидку от 0 до 100%."); return }
        val saving = price * percent / 100.0
        resultPlain = "ЦЕНА ДО СКИДКИ: ${money(price)}\nСКИДКА: ${money(percent)}%\nЭКОНОМИЯ: ${money(saving)}\nК ОПЛАТЕ: ${money(price - saving)}"
        prefs.edit().putString("last_discount_result", resultPlain).apply()
        renderDiscountResult(price, percent, saving)
        persistDiscount()
        autoSaveHistory(1, resultPlain)
    }

    private fun renderDiscountResult(price: Double, percent: Double, saving: Double) {
        resultBox.removeAllViews()
        resultBox.addView(text("ИТОГО К ОПЛАТЕ", 11, true, muted))
        resultBox.addView(text(money(price - saving), 27, true, green))
        resultBox.addView(text("Экономия ${money(saving)}  ·  скидка ${money(percent)}%", 12, true, white))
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
            .put("comment", dateTime(now)).put("pinned", false)
        if (tab == 0) {
            val input = JSONArray()
            products.forEach { input.put(JSONObject().put("name", it.name.text.toString()).put("price", it.price.text.toString()).put("amount", it.amount.text.toString())) }
            item.put("products", input).put("unit", unitSpinner.selectedItemPosition)
        } else item.put("price", discountPrice.text.toString()).put("percent", discountPercent.text.toString())
        arr.put(item)
        while (arr.length() > 100) arr.remove(0)
        prefs.edit().putString("saved_results", arr.toString()).apply()
        toast("Расчёт автоматически добавлен в историю.")
    }

    private fun toggleHistory() {
        historyOpen = !historyOpen
        historyPanel.visibility = if (historyOpen) View.VISIBLE else View.GONE
        if (historyOpen) populateHistory()
    }

    private fun populateHistory() {
        historyPanel.removeAllViews()
        val title = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        title.addView(text("ИСТОРИЯ · ИЗБРАННОЕ СВЕРХУ", 11, true, green), LinearLayout.LayoutParams(0, dp(25), 1f))
        title.addView(text("Нажми — открыть · удерживай — комментарий", 9, false, muted))
        historyPanel.addView(title)
        val scroll = ScrollView(this)
        val list = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        scroll.addView(list)
        historyPanel.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f))
        val arr = JSONArray(prefs.getString("saved_results", "[]"))
        val entries = (0 until arr.length()).map { arr.getJSONObject(it) }
            .sortedWith(compareByDescending<JSONObject> { it.optBoolean("pinned") }.thenByDescending { it.optLong("time") })
        if (entries.isEmpty()) list.addView(text("История пока пуста.", 12, false, muted))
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
            row.setOnClickListener { restoreSaved(obj) }
            row.setOnLongClickListener { editHistoryComment(obj, arr); true }
            list.addView(row, match().apply { bottomMargin = dp(3) })
        }
    }

    private fun editHistoryComment(obj: JSONObject, arr: JSONArray) {
        val input = EditText(this).apply {
            setText(obj.optString("comment"))
            setSingleLine(false)
            hint = "Комментарий к этому расчёту"
        }
        AlertDialog.Builder(this).setTitle("Комментарий к расчёту").setView(input)
            .setPositiveButton("СОХРАНИТЬ") { _, _ ->
                obj.put("comment", input.text.toString().trim())
                writeHistoryArray(arr, obj)
                populateHistory()
            }.setNegativeButton("ОТМЕНА", null).show()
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
                addProduct(p.optString("name"), p.optString("price"), p.optString("amount"))
            }
            unitSpinner.setSelection(obj.optInt("unit", 0).coerceIn(units.indices))
            prefs.edit().putString("last_result", resultPlain).apply()
            renderPlain(resultPlain)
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
        toast("Расчёт восстановлен. Можно изменить данные и рассчитать заново.")
        if (historyOpen) populateHistory()
    }

    private fun clearComparison() {
        productStrip.removeAllViews(); products.clear()
        addProduct("Товар 1", "", "")
        addProduct("Товар 2", "", "")
        resultPlain = ""
        prefs.edit().putString("last_result", "").apply()
        resultBox.removeAllViews()
        resultBox.addView(text("Результат появится здесь после расчёта.", 13, false, muted))
        persistProducts()
    }

    private fun clearDiscount() {
        discountPrice.setText(""); discountPercent.setText("")
        resultPlain = ""
        prefs.edit().putString("last_discount_result", "").putString("discount_price", "").putString("discount_percent", "").apply()
        resultBox.removeAllViews()
        resultBox.addView(text("Результат появится здесь после расчёта.", 13, false, muted))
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
        setTextColor(if (numeric) green else white)
        setHintTextColor(muted)
        setPadding(dp(10), dp(7), dp(10), dp(7))
        background = rounded(if (darkTheme) Color.rgb(27, 41, 56) else Color.rgb(255, 255, 255), if (darkTheme) Color.rgb(67, 87, 105) else Color.rgb(190, 202, 211), 10)
        layoutParams = LinearLayout.LayoutParams(-1, dp(44)).apply { bottomMargin = dp(5) }
    }

    private fun actionButton(label: String, primary: Boolean, action: () -> Unit) = Button(this).apply {
        text = label; textSize = 12f; isAllCaps = false; setTypeface(null, Typeface.BOLD)
        setTextColor(if (primary) Color.rgb(18, 39, 31) else white)
        background = rounded(if (primary) green else panel2, if (primary) green else if (darkTheme) Color.rgb(65, 86, 105) else Color.rgb(190, 202, 211), 11)
        setOnClickListener { action() }
    }

    private fun text(value: String, size: Int, bold: Boolean, color: Int) = TextView(this).apply {
        text = value; textSize = size.toFloat(); setTextColor(color)
        if (bold) setTypeface(null, Typeface.BOLD)
        setPadding(0, dp(2), 0, dp(2))
    }


    private fun showSettings() {
        val languages = arrayOf("Українська", "Русский", "English", "Polski", "Deutsch", "Français", "Español", "Italiano", "Português", "Română")
        val flags = arrayOf("🇺🇦", "🇷🇺", "🇬🇧", "🇵🇱", "🇩🇪", "🇫🇷", "🇪🇸", "🇮🇹", "🇵🇹", "🇷🇴")
        val themes = arrayOf("Изумрудная", "Светлая", "Бордовая", "Красная", "Синяя", "Голубая")
        val layout = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(20), dp(8), dp(20), dp(4)) }
        layout.addView(text("ЯЗЫК ПРИЛОЖЕНИЯ", 11, true, muted))
        val language = Spinner(this).apply {
            adapter = ArrayAdapter(this@MainActivity, android.R.layout.simple_spinner_dropdown_item, languages.indices.map { flags[it] + "  " + languages[it] })
            setSelection(languageIndex)
        }
        layout.addView(language, match())
        layout.addView(text("ЦВЕТОВАЯ СХЕМА", 11, true, muted))
        val theme = Spinner(this).apply {
            adapter = ArrayAdapter(this@MainActivity, android.R.layout.simple_spinner_dropdown_item, themes)
            setSelection(themeIndex)
        }
        layout.addView(theme, match())
        val mode = actionButton(if (darkTheme) "ТЁМНАЯ ТЕМА · НАЖМИ ДЛЯ СВЕТЛОЙ" else "СВЕТЛАЯ ТЕМА · НАЖМИ ДЛЯ ТЁМНОЙ", false) { darkTheme = !darkTheme; prefs.edit().putBoolean("dark_theme", darkTheme).apply(); applyThemeColors() }
        layout.addView(mode, match())
        AlertDialog.Builder(this).setTitle("Настройки").setView(layout).setPositiveButton("ПРИМЕНИТЬ") { _, _ ->
            languageIndex = language.selectedItemPosition
            themeIndex = theme.selectedItemPosition
            prefs.edit().putInt("language_index", languageIndex).putInt("theme_index", themeIndex).putBoolean("dark_theme", darkTheme).apply()
            applyThemeColors()
            buildScreen()
        }.setNegativeButton("ЗАКРЫТЬ", null).show()
    }

    private fun switchTheme() {
        if (currentTab == 0) persistProducts() else if (::discountPrice.isInitialized) persistDiscount()
        darkTheme = !darkTheme
        prefs.edit().putBoolean("dark_theme", darkTheme).apply()
        applyThemeColors()
        buildScreen()
    }


    private fun applyThemeColors() {
        val accents = arrayOf(
            intArrayOf(Color.rgb(67,220,142), Color.rgb(20,145,88)),
            intArrayOf(Color.rgb(50,150,100), Color.rgb(20,125,75)),
            intArrayOf(Color.rgb(221,130,160), Color.rgb(150,45,85)),
            intArrayOf(Color.rgb(255,125,125), Color.rgb(190,45,55)),
            intArrayOf(Color.rgb(110,170,245), Color.rgb(40,105,190)),
            intArrayOf(Color.rgb(90,205,225), Color.rgb(25,145,175))
        )
        if (darkTheme) {
            bg = Color.rgb(22,34,48); panel = Color.rgb(34,49,65); panel2 = Color.rgb(43,60,77)
            white = Color.rgb(235,243,248); muted = Color.rgb(157,176,190)
            green = accents[themeIndex][0]; greenSoft = Color.rgb(37,91,72); blue = Color.rgb(72,143,205)
        } else {
            bg = Color.rgb(245,247,249); panel = Color.WHITE; panel2 = Color.rgb(228,235,240)
            white = Color.rgb(35,51,64); muted = Color.rgb(102,120,133)
            green = accents[themeIndex][1]; greenSoft = Color.rgb(220,239,228); blue = Color.rgb(48,119,174)
        }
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