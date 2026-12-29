package com.example.chessassist

import android.app.Activity
import android.graphics.Color
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import android.animation.ObjectAnimator
import android.animation.ValueAnimator
import android.view.animation.AccelerateDecelerateInterpolator

private data class Lesson(
    val title: String,
    val explanation: String,
    val question: String,
    val options: List<String>,
    val correct: Int,
    val hint: String
)

class TrainingActivity : Activity() {
    private val prefs by lazy { getSharedPreferences("chess_learning", MODE_PRIVATE) }
    private var unlocked = 1
    private var current = 1
    private lateinit var root: LinearLayout
    private lateinit var progress: ProgressBar

    private val modules = listOf(
        listOf("Знакомство с доской", "Поля и координаты", "Белые и чёрные поля", "Начальная расстановка", "Линии и диагонали", "Как читать ход", "Очередь хода", "Цель партии", "Шахматные часы", "Повторение доски"),
        listOf("Пешка", "Ладья", "Слон", "Конь", "Ферзь", "Король", "Ход пешки вперёд", "Взятие пешкой", "Превращение пешки", "Повторение ходов фигур"),
        listOf("Ход ладьи", "Ход слона", "Ход ферзя", "Ход короля", "Прыжок коня", "Путь пешки", "Препятствия на пути", "Занятые поля", "Легальные ходы", "Тренировка ходов"),
        listOf("Что такое взятие", "Взятие ладьёй", "Взятие слоном", "Взятие конём", "Взятие ферзём", "Взятие королём", "Шах", "Защита от шаха", "Мат", "Пат"),
        listOf("Защищённые фигуры", "Фигуры под ударом", "Нападение и защита", "Размен", "Ценность фигур", "Безопасность короля", "Рокировка", "Связка", "Перегрузка", "Проверка угроз"),
        listOf("Двойное нападение", "Вилка конём", "Вилка пешкой", "Связка по линии", "Открытое нападение", "Открытый шах", "Двойной шах", "Отвлечение защитника", "Завлечение", "Выигрыш материала"),
        listOf("Мат в один ход", "Мат ферзём", "Мат ладьёй", "Мат двумя ладьями", "Мат по последней горизонтали", "Спёртый мат", "Лестничный мат", "Коридорный мат", "Защита от мата", "Поиск матовой угрозы"),
        listOf("Зачем развивать фигуры", "Борьба за центр", "Темп", "Вывод коней", "Вывод слонов", "Ранняя рокировка", "Не ходи одной фигурой много раз", "Развитие с угрозой", "Типичные ошибки дебюта", "План в дебюте"),
        listOf("Что такое гамбит", "Принятие гамбита", "Отказ от гамбита", "Инициатива", "Гамбит ради развития", "Риск и компенсация", "Королевский гамбит", "Ферзевый гамбит", "Защита лишней пешки", "Оценка позиции после гамбита"),
        listOf("Оппозиция королей", "Правило квадрата пешки", "Проведение проходной", "Поддержка пешки королём", "Активность короля", "Ладейный эндшпиль", "Ферзь против пешки", "Ничья и пат", "Цугцванг", "Итоговая партия")
    )
    private val explanations = listOf(
        "Шахматная доска состоит из 64 полей: 8 по горизонтали и 8 по вертикали. Поставь доску так, чтобы справа внизу было светлое поле.",
        "У каждой фигуры свой способ движения. Пешка обычно идёт вперёд на одно поле, ладья — по прямой, слон — по диагонали, конь — буквой «Г», ферзь — прямо и по диагонали, король — на одно поле.",
        "Фигура не может перепрыгивать через другие фигуры, кроме коня. Перед ходом проверь, свободен ли путь и не оставляешь ли своего короля под шахом.",
        "Взятие — это ход на поле, занятое фигурой соперника. Шах — нападение на короля. От шаха нужно уйти, закрыться или взять атакующую фигуру. Если защиты нет — мат.",
        "Не оставляй фигуры без защиты. Перед каждым ходом спроси себя: что атакует соперник, что защищаю я и не висит ли моя фигура под боем?",
        "Тактический приём помогает выиграть материал или получить сильную позицию. Вилка атакует сразу две или больше целей; связка ограничивает движение фигуры, потому что за ней важная цель.",
        "Мат — это шах, от которого нельзя защититься. Учись замечать открытого короля, слабую последнюю горизонталь и фигуры, которые не успевают защитить короля.",
        "В дебюте развивай лёгкие фигуры, борись за центр и обеспечь безопасность короля. Не трать много ходов на одну фигуру без причины.",
        "Гамбит — это добровольная отдача материала, часто пешки, ради развития, инициативы или атаки. Прежде чем принимать жертву, оцени опасность для своего короля.",
        "В эндшпиле фигур меньше, поэтому король становится активной фигурой. Помогай проходным пешкам, считай гонку пешек и помни о возможной ничьей."
    )
    private val questions = listOf(
        Triple("Сколько полей на шахматной доске?", listOf("32", "64", "100"), 1),
        Triple("Какая фигура ходит буквой «Г»?", listOf("Слон", "Конь", "Ладья"), 1),
        Triple("Кто может перепрыгивать через фигуры?", listOf("Конь", "Ферзь", "Пешка"), 0),
        Triple("Что означает шах?", listOf("Нападение на короля", "Конец партии всегда", "Взятие пешки"), 0),
        Triple("Что нужно проверить перед своим ходом?", listOf("Только красивый ход", "Угрозы соперника и безопасность фигур", "Сколько осталось времени у соперника"), 1),
        Triple("Что делает вилка?", listOf("Атакует несколько целей одновременно", "Меняет цвет полей", "Защищает только короля"), 0),
        Triple("Когда поставлен мат?", listOf("Король под шахом и нет защиты", "Съедена пешка", "Остался один конь"), 0),
        Triple("Что важно в дебюте?", listOf("Развитие фигур и контроль центра", "Ходить только пешками", "Не выпускать коня"), 0),
        Triple("Что такое гамбит?", listOf("Добровольная жертва материала ради инициативы", "Особый вид шаха", "Обязательная рокировка"), 0),
        Triple("Что особенно важно в эндшпиле?", listOf("Прятать короля в углу", "Активность короля и проходные пешки", "Не двигать пешки"), 1)
    )

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        unlocked = prefs.getInt("unlocked_level", 1).coerceIn(1, 100)
        current = unlocked
        render()
    }

    private fun lesson(level: Int): Lesson {
        val module = (level - 1) / 10
        val step = (level - 1) % 10
        val q = questions[module]
        val detail = when (module) {
            0 -> "Урок ${step + 1} из 10. Найди поле, назови его координаты и проверь, где находятся белые и чёрные фигуры."
            1 -> "Урок ${step + 1} из 10. Представь эту фигуру на доске и проследи её путь. Не забывай: фигуры своего цвета нельзя перепрыгивать."
            2 -> "Урок ${step + 1} из 10. Сначала проверь направление движения, затем свободные поля и безопасность короля."
            3 -> "Урок ${step + 1} из 10. После каждого шаха найди все законные способы защиты. Короля нельзя оставлять под ударом."
            4 -> "Урок ${step + 1} из 10. Смотри не только на свою цель: проверяй, кто защищает фигуру и что произойдёт после размена."
            5 -> "Урок ${step + 1} из 10. Ищи ходы с угрозой сразу нескольким фигурам. Считай ответ соперника, а не только первый ход."
            6 -> "Урок ${step + 1} из 10. Посмотри на поля вокруг короля, пути отхода и фигуры, которые могут помочь защите."
            7 -> "Урок ${step + 1} из 10. Развивай фигуры с пользой: занимай центр, создавай угрозы и не теряй темпы."
            8 -> "Урок ${step + 1} из 10. Перед жертвой посчитай, что получаешь взамен: развитие, открытые линии или атаку."
            else -> "Урок ${step + 1} из 10. Считай варианты до конца и используй короля как активную фигуру, когда ферзей и ладей стало меньше."
        }
        return Lesson(
            modules[module][step],
            explanations[module] + "\n\n" + detail,
            q.first,
            q.second,
            q.third,
            "Подсказка: ${q.second[q.third]}. Вспомни главное правило этого раздела и сравни варианты."
        )
    }

    private fun render() {
        val scroll = ScrollView(this)
        root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(28, 28, 28, 36)
            setBackgroundColor(Color.rgb(247, 245, 239))
        }
        scroll.addView(root)
        setContentView(scroll)

        val header = TextView(this).apply {
            text = "♞ КОНИК\nШахматы с нуля"
            textSize = 28f
            setTextColor(Color.rgb(47, 45, 70))
            gravity = Gravity.CENTER
            setPadding(0, 8, 0, 8)
        }
        root.addView(header)
        val horse = TextView(this).apply {
            text = "🐴"
            textSize = 54f
            gravity = Gravity.CENTER
        }
        root.addView(horse)
        ObjectAnimator.ofFloat(horse, View.TRANSLATION_Y, 0f, -12f, 0f).apply {
            duration = 1100
            repeatCount = ValueAnimator.INFINITE
            interpolator = AccelerateDecelerateInterpolator()
            start()
        }
        addText("Привет! Я Коник. Будем учиться спокойно, шаг за шагом. Ошибаться можно — так мы и учимся.", 16f)
        addText("Учебная доска: выбери свою фигуру, затем нажми на поле для хода. Белые ходят первыми.", 14f)
        val board = ChessBoardView(this).apply {
            onMove = { message -> Toast.makeText(this@TrainingActivity, message, Toast.LENGTH_SHORT).show() }
        }
        root.addView(board, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            (resources.displayMetrics.density * 340).toInt()
        ))
        progress = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply {
            max = 100
            progress = unlocked - 1
        }
        root.addView(progress)
        addText("Открыто уровней: ${unlocked - 1} из 100", 14f)
        val lesson = lesson(current)
        addText("УРОВЕНЬ $current / 100", 14f, true)
        addText(lesson.title, 24f, true)
        addText(lesson.explanation, 17f)
        addText("Мини-вопрос", 19f, true)
        addText(lesson.question, 18f, true)
        lesson.options.forEachIndexed { index, option ->
            val button = Button(this).apply {
                text = option
                textSize = 15f
                isAllCaps = false
                setOnClickListener { answer(index, lesson) }
            }
            root.addView(button, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                topMargin = 6
            })
        }
        val hint = Button(this).apply {
            text = "Попросить подсказку"
            isAllCaps = false
            setOnClickListener { Toast.makeText(this@TrainingActivity, lesson.hint, Toast.LENGTH_LONG).show() }
        }
        root.addView(hint)
        if (current > 1) {
            root.addView(Button(this).apply {
                text = "← Предыдущий уровень"
                isAllCaps = false
                setOnClickListener { current--; render() }
            })
        }
        if (current < unlocked && current < 100) {
            root.addView(Button(this).apply {
                text = "Следующий уровень →"
                isAllCaps = false
                setOnClickListener { current++; render() }
            })
        }
        root.addView(Button(this).apply {
            text = "К списку разделов"
            isAllCaps = false
            setOnClickListener { showModules() }
        })
        root.addView(Button(this).apply {
            text = "← Назад в Chess Assist"
            isAllCaps = false
            setOnClickListener { finish() }
        })
    }

    private fun answer(selected: Int, lesson: Lesson) {
        if (selected != lesson.correct) {
            Toast.makeText(this, "Почти! Попробуй ещё раз. Нажми «Подсказка», если нужно.", Toast.LENGTH_LONG).show()
            return
        }
        if (current == unlocked && unlocked < 100) {
            unlocked++
            prefs.edit().putInt("unlocked_level", unlocked).apply()
        }
        val message = if (current == 100) "Поздравляю! Ты прошёл все 100 уровней!" else "Верно! Уровень пройден. Открыт уровень $unlocked."
        Toast.makeText(this, message, Toast.LENGTH_LONG).show()
        if (current < 100) current = minOf(unlocked, 100)
        render()
    }

    private fun showModules() {
        root.removeAllViews()
        addText("ТВОЙ ПУТЬ ИЗ 100 УРОВНЕЙ", 22f, true)
        modules.forEachIndexed { index, items ->
            val start = index * 10 + 1
            val end = start + 9
            val button = Button(this).apply {
                text = "${index + 1}. ${items.first()} — уровни $start–$end"
                isAllCaps = false
                isEnabled = start <= unlocked
                setOnClickListener { current = maxOf(start, minOf(unlocked, end)); render() }
            }
            root.addView(button)
        }
        root.addView(Button(this).apply {
            text = "Продолжить обучение"
            isAllCaps = false
            setOnClickListener { current = unlocked; render() }
        })
        root.addView(Button(this).apply {
            text = "Назад"
            isAllCaps = false
            setOnClickListener { render() }
        })
    }

    private fun addText(value: String, size: Float, bold: Boolean = false) {
        root.addView(TextView(this).apply {
            text = value
            textSize = size
            setTextColor(Color.rgb(43, 42, 55))
            if (bold) setTypeface(typeface, android.graphics.Typeface.BOLD)
            setPadding(4, 10, 4, 10)
        })
    }
}