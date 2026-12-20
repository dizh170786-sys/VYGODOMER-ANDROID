package com.vygodomer.app

import android.app.Activity
import android.os.Bundle
import android.content.Context
import android.graphics.Typeface
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.text.InputType
import android.view.Gravity
import android.view.ViewGroup
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import java.util.Locale

class MainActivity : Activity() {
    private data class Product(val name: EditText, val price: EditText, val amount: EditText)
    private val products = mutableListOf<Product>()
    private lateinit var result: TextView
    private lateinit var historyBox: LinearLayout
    private lateinit var comment: EditText
    private lateinit var discountPrice: EditText
    private lateinit var discountPercent: EditText
    private var currentTab = 0
    private var activePage: LinearLayout? = null
    private val prefs by lazy { getSharedPreferences("vygodomer_history", Context.MODE_PRIVATE) }
    private val navy = Color.rgb(25, 48, 71)
    private val muted = Color.rgb(103, 119, 136)
    private val blue = Color.rgb(35, 105, 180)
    private val pageBg = Color.rgb(243, 247, 251)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        currentTab = savedInstanceState?.getInt("tab") ?: 0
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
            setPadding(dp(16), dp(12), dp(16), dp(4))
            setBackgroundColor(pageBg)
        }
        root.addView(text("ВЫГОДОМЕР", 25, true, navy))
        root.addView(text("Сравнивай цены и выбирай выгоднее", 13, false, muted))
        val tabs = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, dp(10), 0, dp(8))
        }
        tabs.addView(tabButton("Сравнение", 0), LinearLayout.LayoutParams(0, dp(46), 1f).apply { rightMargin = dp(5) })
        tabs.addView(tabButton("Скидка", 1), LinearLayout.LayoutParams(0, dp(46), 1f).apply { leftMargin = dp(5) })
        root.addView(tabs)

        val scroll = ScrollView(this)
        val page = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, dp(4), 0, dp(20))
        }
        scroll.addView(page)
        root.addView(scroll, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))

        result = TextView(this).apply {
            text = if (currentTab == 0) "Результат сравнения появится здесь" else "Результат расчёта появится здесь"
            textSize = 16f
            setTextColor(navy)
            setPadding(dp(16), dp(16), dp(16), dp(16))
            background = rounded(Color.WHITE, 0xFFDCE5EE.toInt(), 16)
            setLineSpacing(dp(3).toFloat(), 1f)
        }
        page.addView(section(if (currentTab == 0) "РЕЗУЛЬТАТ" else "РЕЗУЛЬТАТ РАСЧЁТА"))
        page.addView(result, matchWidth())

        if (currentTab == 0) {
            page.addView(space(10))
            page.addView(section("ТОВАРЫ ДЛЯ СРАВНЕНИЯ"))
            val list = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
            page.addView(list, matchWidth())
            addProduct(list, "Товар 1")
            addProduct(list, "Товар 2")
            page.addView(actionButton("+ ДОБАВИТЬ ТОВАР", false) {
                addProduct(list, "Товар ${products.size + 1}")
            })
            page.addView(text("Укажи одинаковую единицу измерения для всех товаров: например, граммы, миллилитры или штуки.", 12, false, muted))
            page.addView(actionButton("СРАВНИТЬ ТОВАРЫ", true) { compareProducts() })
        } else {
            page.addView(space(10))
            page.addView(section("КАЛЬКУЛЯТОР СКИДКИ"))
            discountPrice = field("Исходная цена")
            discountPercent = field("Размер скидки, %")
            page.addView(discountPrice)
            page.addView(discountPercent)
            page.addView(actionButton("РАССЧИТАТЬ СКИДКУ", true) { calculateDiscount() })
        }

        page.addView(space(12))
        page.addView(section("ЖУРНАЛ РАСЧЁТОВ"))
        comment = field("Комментарий к записи (необязательно)", false).apply {
            minLines = 2
            maxLines = 3
            gravity = Gravity.TOP
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES or InputType.TYPE_TEXT_FLAG_MULTI_LINE
        }
        page.addView(comment, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(76)))
        page.addView(actionButton("СОХРАНИТЬ КОММЕНТАРИЙ", false) {
            val note = comment.text.toString().trim()
            if (note.isNotEmpty()) {
                addHistory("Комментарий: $note")
                comment.setText("")
                refreshHistory()
            } else result.text = "Сначала напиши комментарий."
        })
        historyBox = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        page.addView(historyBox, matchWidth())
        activePage = page
        refreshHistory()
        setContentView(root)
    }

    private fun addProduct(list: LinearLayout, defaultName: String) {
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(12), dp(10), dp(12), dp(10))
            background = rounded(Color.WHITE, 0xFFDCE5EE.toInt(), 14)
        }
        val header = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        val name = field(defaultName, false).apply {
            setText(defaultName)
            textSize = 15f
            setTypeface(null, Typeface.BOLD)
        }
        header.addView(name, LinearLayout.LayoutParams(0, dp(46), 1f))
        val product = Product(name, field("Цена", true), field("Количество (г / мл / шт)", true))
        products.add(product)
        val remove = Button(this).apply {
            text = "−"
            textSize = 20f
            isAllCaps = false
            setTextColor(Color.rgb(177, 67, 67))
            background = rounded(0xFFFFEEEE.toInt(), 0xFFF1D0D0.toInt(), 12)
            setOnClickListener {
                if (products.size > 2) {
                    products.remove(product)
                    list.removeView(card)
                } else result.text = "Для сравнения нужно оставить минимум два товара."
            }
        }
        header.addView(remove, LinearLayout.LayoutParams(dp(44), dp(42)).apply { leftMargin = dp(6) })
        card.addView(header)
        card.addView(product.price)
        card.addView(product.amount)
        list.addView(card, matchWidth().apply { bottomMargin = dp(8) })
    }

    private fun compareProducts() {
        val values = products.mapIndexed { index, p ->
            val price = number(p.price)
            val amount = number(p.amount)
            if (price == null || amount == null || price <= 0 || amount <= 0) {
                result.text = "Проверь товар ${index + 1}: цена и количество должны быть больше нуля."
                return
            }
            Triple(p.name.text.toString().ifBlank { "Товар ${index + 1}" }, price / amount, index)
        }
        val sorted = values.sortedBy { it.second }
        val best = sorted.first()
        val lines = values.map { "${it.first}: ${money(it.second)} за единицу" }
        val message = "ВЫГОДНЕЕ: ${best.first}\n\n" + lines.joinToString("\n") +
            if (sorted.size > 1) "\n\nРазница с самым дорогим: ${money(sorted.last().second - best.second)} за единицу." else ""
        result.text = message
        addHistory("Сравнение: ${best.first} выгоднее. " + lines.joinToString("; "))
        refreshHistory()
    }

    private fun calculateDiscount() {
        val price = number(discountPrice)
        val discount = number(discountPercent)
        if (price == null || discount == null || price < 0 || discount < 0 || discount > 100) {
            result.text = "Введи корректную цену и скидку от 0 до 100%."
            return
        }
        val saving = price * discount / 100.0
        result.text = "Цена до скидки: ${money(price)}\nСкидка: ${String.format(Locale.getDefault(), "%.1f", discount)}%\nЭкономия: ${money(saving)}\n\nИТОГО К ОПЛАТЕ: ${money(price - saving)}"
        addHistory("Скидка: ${money(price)} − ${discount}% = ${money(price - saving)}")
        refreshHistory()
    }

    private fun refreshHistory() {
        if (!::historyBox.isInitialized) return
        historyBox.removeAllViews()
        val entries = (prefs.getString("tab$currentTab", "") ?: "").split("\n").filter { it.isNotBlank() }
        if (entries.isEmpty()) {
            historyBox.addView(text("Пока записей нет. Результаты расчётов будут появляться здесь.", 13, false, muted))
        } else entries.asReversed().take(30).forEachIndexed { index, entry ->
            val item = text("${index + 1}. $entry", 13, false, navy).apply {
                setPadding(dp(12), dp(10), dp(12), dp(10))
                background = rounded(Color.WHITE, 0xFFE0E7EF.toInt(), 12)
            }
            historyBox.addView(item, matchWidth().apply { bottomMargin = dp(5) })
        }
    }

    private fun addHistory(entry: String) {
        val key = "tab$currentTab"
        val old = prefs.getString(key, "") ?: ""
        val updated = (old + if (old.isEmpty()) "" else "\n" + entry).lines().takeLast(30).joinToString("\n")
        prefs.edit().putString(key, updated).apply()
    }

    private fun tabButton(label: String, tab: Int) = Button(this).apply {
        text = label
        isAllCaps = false
        textSize = 14f
        setTextColor(if (currentTab == tab) Color.WHITE else navy)
        background = rounded(if (currentTab == tab) blue else Color.WHITE, if (currentTab == tab) blue else 0xFFDCE5EE.toInt(), 14)
        setOnClickListener { currentTab = tab; buildScreen() }
    }

    private fun field(hintText: String, numeric: Boolean = true) = EditText(this).apply {
        hint = hintText
        textSize = 14f
        setSingleLine(numeric)
        inputType = if (numeric) InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL else InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
        setTextColor(navy)
        setHintTextColor(0xFF8998A8.toInt())
        setPadding(dp(12), dp(8), dp(12), dp(8))
        background = rounded(Color.WHITE, 0xFFDCE5EE.toInt(), 12)
        layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, if (numeric) dp(48) else dp(46)).apply { bottomMargin = dp(7) }
    }

    private fun section(value: String) = text(value, 12, true, muted).apply {
        setPadding(dp(2), dp(8), dp(2), dp(6))
        letterSpacing = 0.08f
    }

    private fun text(value: String, size: Int, bold: Boolean, color: Int) = TextView(this).apply {
        text = value
        textSize = size.toFloat()
        setTextColor(color)
        if (bold) setTypeface(null, Typeface.BOLD)
        setPadding(0, dp(4), 0, dp(4))
    }

    private fun actionButton(label: String, primary: Boolean, action: () -> Unit) = Button(this).apply {
        text = label
        textSize = 13f
        isAllCaps = false
        setTypeface(null, Typeface.BOLD)
        setTextColor(if (primary) Color.WHITE else blue)
        background = rounded(if (primary) blue else Color.WHITE, if (primary) blue else 0xFFB9D0E6.toInt(), 14)
        setOnClickListener { action() }
        layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(48)).apply {
            topMargin = dp(5); bottomMargin = dp(7)
        }
    }

    private fun rounded(fill: Int, stroke: Int, radius: Int) = GradientDrawable().apply {
        setColor(fill)
        cornerRadius = dp(radius).toFloat()
        setStroke(dp(1), stroke)
    }

    private fun number(input: EditText): Double? = input.text.toString().trim().replace(',', '.').toDoubleOrNull()
    private fun money(value: Double): String = String.format(Locale.getDefault(), "%.2f", value)
    private fun space(height: Int) = TextView(this).apply { layoutParams = LinearLayout.LayoutParams(1, dp(height)) }
    private fun matchWidth() = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()
}
