package com.vygodomer.app

import android.app.Activity
import android.os.Bundle
import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.text.InputType
import android.view.Gravity
import android.view.ViewGroup
import android.widget.*
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale

class MainActivity : Activity() {
    private data class Product(val name: EditText, val price: EditText, val amount: EditText)
    private val products = mutableListOf<Product>()
    private lateinit var resultBox: LinearLayout
    private lateinit var resultText: TextView
    private lateinit var recentBox: LinearLayout
    private lateinit var productList: LinearLayout
    private lateinit var unitSpinner: Spinner
    private lateinit var discountPrice: EditText
    private lateinit var discountPercent: EditText
    private lateinit var saveComment: EditText
    private var currentTab = 0
    private var resultPlain = ""
    private val prefs by lazy { getSharedPreferences("vygodomer_history", Context.MODE_PRIVATE) }
    private val navy = Color.rgb(25, 48, 71)
    private val muted = Color.rgb(103, 119, 136)
    private val blue = Color.rgb(35, 105, 180)
    private val pageBg = Color.rgb(243, 247, 251)
    private val units = arrayOf("граммы (г)", "килограммы (кг)", "миллилитры (мл)", "литры (л)", "штуки (шт)")

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        currentTab = savedInstanceState?.getInt("tab") ?: 0
        resultPlain = prefs.getString("last_result", "") ?: ""
        buildScreen()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putInt("tab", currentTab)
        super.onSaveInstanceState(outState)
    }

    private fun buildScreen() {
        products.clear()
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(12), dp(5), dp(12), dp(4))
            setBackgroundColor(pageBg)
        }
        root.addView(text("ВЫГОДОМЕР", 21, true, navy))
        val tabs = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        tabs.addView(tabButton("Сравнение", 0), LinearLayout.LayoutParams(0, dp(40), 1f).apply { rightMargin = dp(4) })
        tabs.addView(tabButton("Скидка", 1), LinearLayout.LayoutParams(0, dp(40), 1f).apply { leftMargin = dp(4) })
        root.addView(tabs)

        root.addView(section(if (currentTab == 0) "ПОСЛЕДНИЙ РЕЗУЛЬТАТ" else "ПОСЛЕДНИЙ РАСЧЁТ"))
        resultBox = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(10), dp(8), dp(10), dp(8))
            background = rounded(Color.WHITE, 0xFFDCE5EE.toInt(), 13)
        }
        resultText = text(resultPlain.ifBlank { "Здесь появится результат расчёта." }, 14, true, navy)
        resultBox.addView(resultText)
        root.addView(resultBox, LinearLayout.LayoutParams(-1, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(4) })

        root.addView(section("ИСТОРИЯ РАСЧЁТОВ · ИЗБРАННОЕ ВВЕРХУ"))
        recentBox = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        root.addView(recentBox, LinearLayout.LayoutParams(-1, dp(112)))

        val scroll = ScrollView(this).apply { isFillViewport = false }
        val page = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(0, dp(3), 0, dp(12)) }
        scroll.addView(page)
        root.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f))

        if (currentTab == 0) {
            page.addView(section("ТОВАРЫ"))
            page.addView(text("Название, цена и количество", 12, false, muted))
            unitSpinner = Spinner(this).apply {
                adapter = ArrayAdapter(this@MainActivity, android.R.layout.simple_spinner_dropdown_item, units)
                setSelection(prefs.getInt("unit", 0).coerceIn(units.indices))
                onItemSelectedListener = object : android.widget.AdapterView.OnItemSelectedListener {
                    override fun onNothingSelected(parent: android.widget.AdapterView<*>?) {}
                    override fun onItemSelected(parent: android.widget.AdapterView<*>?, view: android.view.View?, position: Int, id: Long) {
                        prefs.edit().putInt("unit", position).apply()
                    }
                }
            }
            page.addView(unitSpinner, LinearLayout.LayoutParams(-1, dp(42)))
            productList = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
            page.addView(productList)
            val savedProducts = loadProducts()
            if (savedProducts.isEmpty()) {
                addProduct("Товар 1", "", "", "")
                addProduct("Товар 2", "", "", "")
            } else savedProducts.forEach { addProduct(it.optString("name"), it.optString("price"), it.optString("amount"), "") }
            page.addView(actionButton("+ ДОБАВИТЬ ТОВАР", false) { addProduct("Новый товар", "", "", "") })
            val buttons = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            buttons.addView(actionButton("ОЧИСТИТЬ", false) { clearComparison() }, LinearLayout.LayoutParams(0, dp(45), 1f).apply { rightMargin = dp(4) })
            buttons.addView(actionButton("СРАВНИТЬ", true) { compareProducts() }, LinearLayout.LayoutParams(0, dp(45), 1f).apply { leftMargin = dp(4) })
            page.addView(buttons)
            page.addView(section("КОММЕНТАРИЙ К РАСЧЁТУ"))
            saveComment = field("Например: магазин А, акция до пятницы", false)
            page.addView(saveComment)
            page.addView(actionButton("СОХРАНИТЬ В ИСТОРИЮ", false) { saveCurrentResult() })
        } else {
            page.addView(section("КАЛЬКУЛЯТОР СКИДКИ"))
            discountPrice = field("Исходная цена", true)
            discountPercent = field("Размер скидки, %", true)
            page.addView(discountPrice)
            page.addView(discountPercent)
            page.addView(actionButton("РАССЧИТАТЬ", true) { calculateDiscount() })
            page.addView(actionButton("ОЧИСТИТЬ", false) {
                discountPrice.setText(""); discountPercent.setText("")
                resultPlain = ""; prefs.edit().putString("last_discount_result", "").apply()
                renderPlain("Здесь появится результат расчёта.")
            })
            page.addView(section("КОММЕНТАРИЙ К РАСЧЁТУ"))
            saveComment = field("Короткая заметка к расчёту", false)
            page.addView(saveComment)
            page.addView(actionButton("СОХРАНИТЬ В ИСТОРИЮ", false) { saveCurrentResult() })
        }
        refreshRecent()
        setContentView(root)
    }

    private fun addProduct(defaultName: String, priceValue: String, amountValue: String, unused: String) {
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(8), dp(7), dp(8), dp(7))
            background = rounded(Color.WHITE, 0xFFDCE5EE.toInt(), 12)
        }
        val name = field("Название товара", false).apply { setText(defaultName) }
        val price = field("Цена", true).apply { setText(priceValue) }
        val amount = field("Количество", true).apply { setText(amountValue) }
        val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        row.addView(name, LinearLayout.LayoutParams(0, dp(43), 1f))
        val remove = Button(this).apply {
            text = "×"; isAllCaps = false; textSize = 19f
            setTextColor(Color.rgb(177, 67, 67))
            background = rounded(0xFFFFEEEE.toInt(), 0xFFF1D0D0.toInt(), 10)
            setOnClickListener { if (products.size > 2) { products.removeAll { it.name === name }; productList.removeView(card) } else toast("Оставь минимум два товара.") }
        }
        row.addView(remove, LinearLayout.LayoutParams(dp(42), dp(40)).apply { leftMargin = dp(5) })
        card.addView(row); card.addView(price); card.addView(amount)
        val p = Product(name, price, amount)
        products.add(p)
        productList.addView(card, LinearLayout.LayoutParams(-1, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(6) })
    }

    private fun compareProducts() {
        if (products.size < 2) { toast("Добавь минимум два товара."); return }
        val values = mutableListOf<Triple<String, Double, Int>>()
        products.forEachIndexed { i, p ->
            val price = number(p.price); val amount = number(p.amount)
            if (p.name.text.toString().isBlank() || price == null || amount == null || price <= 0 || amount <= 0) {
                toast("Заполни название, цену и количество товара ${i + 1}."); return
            }
            values.add(Triple(p.name.text.toString().trim(), price / amount, i))
        }
        val sorted = values.sortedBy { it.second }
        val unit = units[unitSpinner.selectedItemPosition].substringAfter("(").substringBefore(")")
        val unitPrices = sorted.map { it.second }
        val min = unitPrices.first(); val max = unitPrices.last()
        resultBox.removeAllViews()
        resultBox.addView(text("САМЫЙ ВЫГОДНЫЙ: ${sorted.first().first}", 15, true, Color.rgb(25, 125, 65)))
        sorted.forEachIndexed { rank, item ->
            val fraction = if (max == min) 0.0 else (item.second - min) / (max - min)
            val color = rankColor(fraction)
            val line = text("${item.first} — ${money(item.second)} за 1 $unit", 13, true, navy).apply {
                setPadding(dp(8), dp(7), dp(8), dp(7))
                background = rounded(color, color, 8)
            }
            resultBox.addView(line, LinearLayout.LayoutParams(-1, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(3) })
        }
        val spread = "Разница между лучшим и худшим: ${money(max - min)} за 1 $unit"
        resultBox.addView(text(spread, 12, false, muted))
        resultPlain = "САМЫЙ ВЫГОДНЫЙ: ${sorted.first().first}\n" + sorted.joinToString("\n") { "${it.first}: ${money(it.second)} за 1 $unit" } + "\n$spread"
        prefs.edit().putString("last_result", resultPlain).apply()
        persistProducts()
        refreshRecent()
    }

    private fun rankColor(fraction: Double): Int {
        val start = intArrayOf(205, 245, 218)
        val end = intArrayOf(190, 35, 45)
        val t = fraction.coerceIn(0.0, 1.0)
        return Color.rgb((start[0] + (end[0] - start[0]) * t).toInt(), (start[1] + (end[1] - start[1]) * t).toInt(), (start[2] + (end[2] - start[2]) * t).toInt())
    }

    private fun calculateDiscount() {
        val price = number(discountPrice); val discount = number(discountPercent)
        if (price == null || discount == null || price < 0 || discount < 0 || discount > 100) { toast("Введи корректную цену и скидку от 0 до 100%."); return }
        val saving = price * discount / 100.0
        resultPlain = "Цена до скидки: ${money(price)}\nСкидка: ${money(discount)}%\nЭкономия: ${money(saving)}\nИТОГО К ОПЛАТЕ: ${money(price - saving)}"
        prefs.edit().putString("last_discount_result", resultPlain).apply()
        renderPlain(resultPlain); refreshRecent()
    }

    private fun clearComparison() {
        productList.removeAllViews(); products.clear()
        addProduct("Товар 1", "", "", ""); addProduct("Товар 2", "", "", "")
        resultPlain = ""
        prefs.edit().putString("last_result", "").apply()
        resultBox.removeAllViews()
        resultBox.addView(text("Здесь появится результат сравнения.", 14, false, muted))
        persistProducts(); refreshRecent()
    }

    private fun renderPlain(value: String) {
        resultBox.removeAllViews()
        resultBox.addView(text(value, 14, true, navy))
    }

    private fun saveCurrentResult() {
        if (resultPlain.isBlank()) { toast("Сначала выполни расчёт."); return }
        val arr = JSONArray(prefs.getString("saved_results", "[]"))
        val item = JSONObject().put("tab", currentTab).put("result", resultPlain).put("time", System.currentTimeMillis()).put("comment", saveComment.text.toString().trim()).put("pinned", false)
        if (currentTab == 0) {
            val input = JSONArray()
            products.forEach { input.put(JSONObject().put("name", it.name.text.toString()).put("price", it.price.text.toString()).put("amount", it.amount.text.toString())) }
            item.put("products", input).put("unit", unitSpinner.selectedItemPosition)
        }
        arr.put(item)
        while (arr.length() > 20) arr.remove(0)
        prefs.edit().putString("saved_results", arr.toString()).apply()
        refreshRecent(); toast("Результат сохранён.")
    }

    private fun refreshRecent() {
        if (!::recentBox.isInitialized) return
        recentBox.removeAllViews()
        val arr = JSONArray(prefs.getString("saved_results", "[]"))
        if (arr.length() == 0) {
            recentBox.addView(text("Пока история пуста. Сохраняй расчёты, чтобы вернуться к ним позже.", 12, false, muted))
            return
        }
        val entries = (0 until arr.length()).map { arr.getJSONObject(it) }
            .sortedWith(compareByDescending<JSONObject> { it.optBoolean("pinned", false) }.thenByDescending { it.optLong("time", 0L) })
            .take(4)
        entries.forEach { obj ->
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(5), dp(2), dp(5), dp(2))
                background = rounded(Color.WHITE, 0xFFDCE5EE.toInt(), 9)
            }
            val title = obj.optString("result").lineSequence().firstOrNull().orEmpty()
            val note = obj.optString("comment")
            val caption = text((if (obj.optBoolean("pinned")) "★ " else "") + title + if (note.isNotBlank()) " · $note" else "", 11, true, blue).apply {
                setPadding(dp(4), dp(3), dp(4), dp(3))
                setOnClickListener { restoreSaved(obj) }
            }
            row.addView(caption, LinearLayout.LayoutParams(0, dp(30), 1f))
            val pin = Button(this).apply {
                text = if (obj.optBoolean("pinned")) "★" else "☆"
                isAllCaps = false
                textSize = 17f
                setTextColor(if (obj.optBoolean("pinned")) Color.rgb(190, 135, 20) else muted)
                background = rounded(0xFFF7F9FC.toInt(), 0xFFE0E7EF.toInt(), 8)
                setOnClickListener {
                    obj.put("pinned", !obj.optBoolean("pinned"))
                    val updated = JSONArray()
                    for (i in 0 until arr.length()) {
                        val old = arr.getJSONObject(i)
                        updated.put(if (old.optLong("time") == obj.optLong("time") && old.optString("result") == obj.optString("result")) obj else old)
                    }
                    prefs.edit().putString("saved_results", updated.toString()).apply()
                    refreshRecent()
                }
            }
            row.addView(pin, LinearLayout.LayoutParams(dp(38), dp(32)))
            row.setOnClickListener { restoreSaved(obj) }
            recentBox.addView(row, LinearLayout.LayoutParams(-1, dp(34)).apply { bottomMargin = dp(3) })
        }
    }

    private fun restoreSaved(obj: JSONObject) {
        resultPlain = obj.optString("result")
        if (obj.optInt("tab") == currentTab && currentTab == 0 && ::productList.isInitialized) {
            productList.removeAllViews(); products.clear()
            val arr = obj.optJSONArray("products") ?: JSONArray()
            for (i in 0 until arr.length()) {
                val p = arr.getJSONObject(i)
                addProduct(p.optString("name"), p.optString("price"), p.optString("amount"), "")
            }
            if (::unitSpinner.isInitialized) unitSpinner.setSelection(obj.optInt("unit", 0).coerceIn(units.indices))
        }
        renderPlain(resultPlain)
        prefs.edit().putString(if (currentTab == 0) "last_result" else "last_discount_result", resultPlain).apply()
        toast("Сохранённый результат открыт.")
    }

    private fun persistProducts() {
        if (!::productList.isInitialized) return
        val arr = JSONArray()
        products.forEach { arr.put(JSONObject().put("name", it.name.text.toString()).put("price", it.price.text.toString()).put("amount", it.amount.text.toString())) }
        prefs.edit().putString("products", arr.toString()).putInt("unit", if (::unitSpinner.isInitialized) unitSpinner.selectedItemPosition else 0).apply()
    }

    private fun loadProducts(): List<JSONObject> {
        val arr = JSONArray(prefs.getString("products", "[]"))
        return (0 until arr.length()).map { arr.getJSONObject(it) }
    }

    private fun tabButton(label: String, tab: Int) = Button(this).apply {
        text = label; isAllCaps = false; textSize = 13f
        setTextColor(if (currentTab == tab) Color.WHITE else navy)
        background = rounded(if (currentTab == tab) blue else Color.WHITE, if (currentTab == tab) blue else 0xFFDCE5EE.toInt(), 12)
        setOnClickListener {
            if (currentTab == 0 && ::productList.isInitialized) persistProducts()
            if (currentTab == 1 && ::discountPrice.isInitialized) prefs.edit().putString("discount_price", discountPrice.text.toString()).putString("discount_percent", discountPercent.text.toString()).apply()
            currentTab = tab
            resultPlain = prefs.getString(if (tab == 0) "last_result" else "last_discount_result", "") ?: ""
            buildScreen()
        }
    }

    private fun field(hintText: String, numeric: Boolean = true) = EditText(this).apply {
        hint = hintText; textSize = 14f; setSingleLine(true)
        inputType = if (numeric) InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL else InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
        setTextColor(navy); setHintTextColor(0xFF8998A8.toInt()); setPadding(dp(10), dp(6), dp(10), dp(6))
        background = rounded(Color.WHITE, 0xFFDCE5EE.toInt(), 10)
        layoutParams = LinearLayout.LayoutParams(-1, dp(42)).apply { bottomMargin = dp(5) }
    }

    private fun section(value: String) = text(value, 11, true, muted).apply { setPadding(dp(2), dp(4), dp(2), dp(3)) }
    private fun text(value: String, size: Int, bold: Boolean, color: Int) = TextView(this).apply {
        text = value; textSize = size.toFloat(); setTextColor(color)
        if (bold) setTypeface(null, Typeface.BOLD)
        setPadding(0, dp(2), 0, dp(2))
    }
    private fun actionButton(label: String, primary: Boolean, action: () -> Unit) = Button(this).apply {
        text = label; textSize = 12f; isAllCaps = false; setTypeface(null, Typeface.BOLD)
        setTextColor(if (primary) Color.WHITE else blue)
        background = rounded(if (primary) blue else Color.WHITE, if (primary) blue else 0xFFB9D0E6.toInt(), 12)
        setOnClickListener { action() }
        layoutParams = LinearLayout.LayoutParams(-1, dp(43)).apply { topMargin = dp(3); bottomMargin = dp(4) }
    }
    private fun rounded(fill: Int, stroke: Int, radius: Int) = GradientDrawable().apply { setColor(fill); cornerRadius = dp(radius).toFloat(); setStroke(dp(1), stroke) }
    private fun number(input: EditText): Double? = input.text.toString().trim().replace(',', '.').toDoubleOrNull()
    private fun money(value: Double): String = String.format(Locale.getDefault(), "%.2f", value)
    private fun toast(value: String) = Toast.makeText(this, value, Toast.LENGTH_SHORT).show()
    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()
}