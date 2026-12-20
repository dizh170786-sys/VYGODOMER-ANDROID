package com.vygodomer.app

import android.app.Activity
import android.os.Bundle
import android.graphics.Typeface
import android.text.InputType
import android.view.ViewGroup
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.content.Context
import java.util.Locale

class MainActivity : Activity() {
    private lateinit var priceA: EditText
    private lateinit var amountA: EditText
    private lateinit var priceB: EditText
    private lateinit var amountB: EditText
    private lateinit var discountPrice: EditText
    private lateinit var discountPercent: EditText
    private lateinit var result: TextView
    private var currentTab = 0
    private val prefs by lazy { getSharedPreferences("vygodomer_history", Context.MODE_PRIVATE) }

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
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(14), dp(12), dp(14), 0)
            setBackgroundColor(0xFFF4F6F8.toInt())
        }
        root.addView(text("ВЫГОДОМЕР", 25, true, 0xFF17324D.toInt()))
        root.addView(text("Сравнивай цены и находи выгодную покупку", 13, false, 0xFF526273.toInt()))
        val tabs = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        tabs.addView(tabButton("Сравнение", 0), LinearLayout.LayoutParams(0, dp(48), 1f))
        tabs.addView(tabButton("Скидка", 1), LinearLayout.LayoutParams(0, dp(48), 1f))
        root.addView(tabs)
        val scroll = ScrollView(this)
        val page = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, dp(8), 0, dp(20))
        }
        scroll.addView(page)
        root.addView(scroll, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))

        result = resultView()
        page.addView(section(if (currentTab == 0) "Результат сравнения" else "Результат расчёта скидки"))
        page.addView(result, matchWidth())

        if (currentTab == 0) {
            page.addView(space(8))
            page.addView(section("Товар А"))
            priceA = field("Цена товара А")
            amountA = field("Вес / объём / количество (например, 500)")
            page.addView(priceA); page.addView(amountA)
            page.addView(section("Товар Б"))
            priceB = field("Цена товара Б")
            amountB = field("Вес / объём / количество (например, 750)")
            page.addView(priceB); page.addView(amountB)
            page.addView(text("Используй одинаковые единицы измерения для обоих товаров.", 12, false, 0xFF657386.toInt()))
            page.addView(actionButton("СРАВНИТЬ ТОВАРЫ") { compareProducts() })
        } else {
            page.addView(space(8))
            page.addView(section("Калькулятор скидки"))
            discountPrice = field("Исходная цена")
            discountPercent = field("Скидка в процентах")
            page.addView(discountPrice); page.addView(discountPercent)
            page.addView(actionButton("РАССЧИТАТЬ СКИДКУ") { calculateDiscount() })
        }
        page.addView(space(14))
        page.addView(section("Журнал расчётов"))
        val comment = EditText(this).apply {
            hint = "Короткий комментарий к записи (необязательно)"
            textSize = 14f
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES or InputType.TYPE_TEXT_FLAG_MULTI_LINE
            minLines = 2
            maxLines = 3
            setPadding(dp(12), dp(8), dp(12), dp(8))
            setBackgroundColor(0xFFFFFFFF.toInt())
        }
        page.addView(comment, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(6) })
        page.addView(actionButton("СОХРАНИТЬ КОММЕНТАРИЙ") {
            val note = comment.text.toString().trim()
            if (note.isNotEmpty()) {
                addHistory("Заметка: $note")
                comment.setText("")
                refreshHistory(page)
            } else {
                result.text = "Напиши комментарий в поле журнала."
            }
        })
        val historyBox = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            tag = "history"
        }
        page.addView(historyBox, matchWidth())
        refreshHistory(page)
        setContentView(root)
    }

    private fun compareProducts() {
        val pa = number(priceA); val aa = number(amountA)
        val pb = number(priceB); val ab = number(amountB)
        if (pa == null || aa == null || pb == null || ab == null || pa <= 0 || pb <= 0 || aa <= 0 || ab <= 0) {
            result.text = "Проверь данные. Заполни все четыре поля числами больше нуля."
            return
        }
        val unitA = pa / aa
        val unitB = pb / ab
        val cheaper = if (unitA < unitB) "Товар А выгоднее" else if (unitB < unitA) "Товар Б выгоднее" else "Оба товара одинаковы по цене за единицу"
        val saving = kotlin.math.abs(unitA - unitB)
        val percent = saving / maxOf(unitA, unitB) * 100
        val message = "$cheaper\n\nЦена за единицу:\nТовар А: ${money(unitA)}\nТовар Б: ${money(unitB)}\n\nРазница: ${money(saving)} за единицу (${String.format(Locale.getDefault(), "%.1f", percent)}%)."
        result.text = message
        addHistory("Сравнение: А ${money(unitA)} / Б ${money(unitB)} за единицу — $cheaper")
        refreshHistoryFromView()
    }

    private fun calculateDiscount() {
        val price = number(discountPrice); val discount = number(discountPercent)
        if (price == null || discount == null || price < 0 || discount < 0 || discount > 100) {
            result.text = "Проверь данные. Введи цену и скидку от 0 до 100%."
            return
        }
        val saving = price * discount / 100.0
        val message = "Цена до скидки: ${money(price)}\nСкидка: ${String.format(Locale.getDefault(), "%.1f", discount)}%\nЭкономия: ${money(saving)}\n\nИТОГО К ОПЛАТЕ: ${money(price - saving)}"
        result.text = message
        addHistory("Скидка: ${money(price)} − ${String.format(Locale.getDefault(), "%.1f", discount)}% = ${money(price - saving)}")
        refreshHistoryFromView()
    }

    private var activePage: LinearLayout? = null
    private fun refreshHistoryFromView() { activePage?.let { refreshHistory(it) } }

    private fun refreshHistory(page: LinearLayout) {
        activePage = page
        val box = page.findViewWithTag<LinearLayout>("history") ?: return
        box.removeAllViews()
        val entries = prefs.getString("tab$currentTab", "") ?: ""
        if (entries.isBlank()) {
            box.addView(text("Пока записей нет. Результаты расчётов будут появляться здесь.", 13, false, 0xFF657386.toInt()))
        } else {
            entries.split("\\n").filter { it.isNotBlank() }.asReversed().take(30).forEachIndexed { index, entry ->
                val item = text("${index + 1}. $entry", 13, false, 0xFF263238.toInt())
                item.setPadding(dp(10), dp(9), dp(10), dp(9))
                item.setBackgroundColor(0xFFFFFFFF.toInt())
                box.addView(item, matchWidth())
                box.addView(space(4))
            }
        }
    }

    private fun addHistory(entry: String) {
        val key = "tab$currentTab"
        val old = prefs.getString(key, "") ?: ""
        val updated = (old + if (old.isEmpty()) "" else "\\n" + entry).lines().takeLast(30).joinToString("\\n")
        prefs.edit().putString(key, updated).apply()
    }

    private fun tabButton(label: String, tab: Int) = Button(this).apply {
        text = if (currentTab == tab) "● $label" else label
        isAllCaps = false
        setOnClickListener { currentTab = tab; buildScreen() }
    }

    private fun resultView() = TextView(this).apply {
        text = "Здесь появится результат."
        textSize = 15f
        setTextColor(0xFF17324D.toInt())
        setPadding(dp(14), dp(14), dp(14), dp(14))
        setBackgroundColor(0xFFFFFFFF.toInt())
    }

    private fun number(input: EditText): Double? = input.text.toString().trim().replace(',', '.').toDoubleOrNull()
    private fun money(value: Double): String = String.format(Locale.getDefault(), "%.2f", value)

    private fun field(hintText: String) = EditText(this).apply {
        hint = hintText; textSize = 14f; setSingleLine(true)
        inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL
        setPadding(dp(12), dp(8), dp(12), dp(8)); setBackgroundColor(0xFFFFFFFF.toInt())
        layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(50)).apply { bottomMargin = dp(7) }
    }

    private fun section(value: String) = text(value, 17, true, 0xFF17324D.toInt()).apply {
        setPadding(0, dp(7), 0, dp(7))
    }

    private fun text(value: String, size: Int, bold: Boolean, color: Int = 0xFF263238.toInt()) = TextView(this).apply {
        text = value; textSize = size.toFloat(); setTextColor(color)
        if (bold) setTypeface(null, Typeface.BOLD)
        setPadding(0, dp(4), 0, dp(4))
    }

    private fun actionButton(label: String, action: () -> Unit) = Button(this).apply {
        text = label; textSize = 13f; isAllCaps = false
        setOnClickListener { action() }
        layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(48)).apply {
            topMargin = dp(5); bottomMargin = dp(7)
        }
    }

    private fun space(height: Int) = TextView(this).apply {
        layoutParams = LinearLayout.LayoutParams(1, dp(height))
    }

    private fun matchWidth() = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()
}
