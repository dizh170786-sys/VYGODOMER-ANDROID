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
import java.util.Locale

class MainActivity : Activity() {
    private lateinit var priceA: EditText
    private lateinit var amountA: EditText
    private lateinit var priceB: EditText
    private lateinit var amountB: EditText
    private lateinit var discountPrice: EditText
    private lateinit var discountPercent: EditText
    private lateinit var result: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        buildScreen()
    }

    private fun buildScreen() {
        val page = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(18), dp(18), dp(28))
            setBackgroundColor(0xFFF4F6F8.toInt())
        }
        val scroll = ScrollView(this).apply { addView(page) }
        page.addView(text("ВЫГОДОМЕР", 26, true, 0xFF17324D.toInt()))
        page.addView(text("Сравнивай цены и находи выгодную покупку", 14, false, 0xFF526273.toInt()))
        page.addView(space(18))
        page.addView(section("1. Сравнение двух товаров"))
        page.addView(text("Товар А", 16, true))
        priceA = field("Цена товара А")
        amountA = field("Вес или объём товара А (например, 500)")
        page.addView(priceA)
        page.addView(amountA)
        page.addView(text("Товар Б", 16, true))
        priceB = field("Цена товара Б")
        amountB = field("Вес или объём товара Б (например, 750)")
        page.addView(priceB)
        page.addView(amountB)
        page.addView(text("Указывай одинаковые единицы измерения: граммы с граммами, миллилитры с миллилитрами, штуки со штуками.", 12, false, 0xFF657386.toInt()))
        page.addView(actionButton("СРАВНИТЬ ЦЕНУ ЗА ЕДИНИЦУ") { compareProducts() })
        page.addView(space(8))
        page.addView(section("2. Калькулятор скидки"))
        discountPrice = field("Исходная цена")
        discountPercent = field("Скидка в процентах")
        page.addView(discountPrice)
        page.addView(discountPercent)
        page.addView(actionButton("РАССЧИТАТЬ СКИДКУ") { calculateDiscount() })
        page.addView(space(16))
        page.addView(section("Результат"))
        result = TextView(this).apply {
            text = "Здесь появится результат расчёта."
            textSize = 16f
            setTextColor(0xFF17324D.toInt())
            setPadding(dp(14), dp(14), dp(14), dp(14))
            setBackgroundColor(0xFFFFFFFF.toInt())
        }
        page.addView(result, matchWidth())
        page.addView(space(18))
        page.addView(text("Выгодомер • версия 1.0 • работает без интернета", 12, false, 0xFF7B8794.toInt()))
        setContentView(scroll)
    }

    private fun compareProducts() {
        val pa = number(priceA); val aa = number(amountA)
        val pb = number(priceB); val ab = number(amountB)
        if (pa == null || aa == null || pb == null || ab == null || pa <= 0 || pb <= 0 || aa <= 0 || ab <= 0) {
            showError("Заполни все четыре поля числами больше нуля."); return
        }
        val unitA = pa / aa
        val unitB = pb / ab
        val cheaper = if (unitA < unitB) "Товар А выгоднее" else if (unitB < unitA) "Товар Б выгоднее" else "Оба товара одинаковы по цене за единицу"
        val saving = kotlin.math.abs(unitA - unitB)
        val percent = if (maxOf(unitA, unitB) > 0) saving / maxOf(unitA, unitB) * 100 else 0.0
        result.text = "$cheaper\n\nЦена за единицу:\nТовар А: ${money(unitA)}\nТовар Б: ${money(unitB)}\n\nРазница: ${money(saving)} за единицу (${String.format(Locale.getDefault(), "%.1f", percent)}%)."
    }

    private fun calculateDiscount() {
        val price = number(discountPrice); val discount = number(discountPercent)
        if (price == null || discount == null || price < 0 || discount < 0 || discount > 100) {
            showError("Введи цену и скидку от 0 до 100%."); return
        }
        val saving = price * discount / 100.0
        result.text = "Цена до скидки: ${money(price)}\nСкидка: ${String.format(Locale.getDefault(), "%.1f", discount)}%\nЭкономия: ${money(saving)}\n\nИТОГО К ОПЛАТЕ: ${money(price - saving)}"
    }

    private fun showError(message: String) { result.text = "Проверь данные.\n$message" }
    private fun number(input: EditText): Double? = input.text.toString().trim().replace(',', '.').toDoubleOrNull()
    private fun money(value: Double): String = String.format(Locale.getDefault(), "%.2f", value)

    private fun field(hintText: String) = EditText(this).apply {
        hint = hintText; textSize = 15f; setSingleLine(true)
        inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL
        setPadding(dp(12), dp(8), dp(12), dp(8)); setBackgroundColor(0xFFFFFFFF.toInt())
        layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(52)).apply { bottomMargin = dp(8) }
    }
    private fun section(value: String) = text(value, 19, true, 0xFF17324D.toInt()).apply { setPadding(0, dp(8), 0, dp(10)) }
    private fun text(value: String, size: Int, bold: Boolean, color: Int = 0xFF263238.toInt()) = TextView(this).apply {
        text = value; textSize = size.toFloat(); setTextColor(color)
        if (bold) setTypeface(null, Typeface.BOLD)
        setPadding(0, dp(4), 0, dp(4))
    }
    private fun actionButton(label: String, action: () -> Unit) = Button(this).apply {
        text = label; textSize = 14f; isAllCaps = false
        setOnClickListener { action() }
        layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(52)).apply {
            topMargin = dp(6); bottomMargin = dp(8)
        }
    }
    private fun space(height: Int) = TextView(this).apply { layoutParams = LinearLayout.LayoutParams(1, dp(height)) }
    private fun matchWidth() = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()
}
