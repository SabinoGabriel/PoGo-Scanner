package br.local.pogoscan

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Color
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.WindowInsets
import android.widget.*

enum class Tab(val title: String, val icon: Int, val target: Class<out Activity>) {
    HOME("Início", R.drawable.nav_home, MainActivity::class.java),
    COLLECTION("Coleção", R.drawable.nav_collection, HistoryActivity::class.java),
    BATTLES("Batalhas", R.drawable.nav_battle, BattleActivity::class.java),
    DEX("Pokédex", R.drawable.nav_dex, DexActivity::class.java)
}

private fun Context.night() = App.get(this).appearance.isDark(
    (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
)

fun Context.pocketColor(hex: String): Int {
    // The capture service draws over the game and has its own palette.
    if (this !is PocketActivity || !dark) return Color.parseColor(hex)
    return Color.parseColor(when (hex.uppercase()) {
        "#F0F6F2", "#F1F5F3" -> "#101B19"
        "#FFFFFF" -> "#1C2C28"
        "#E3EFEA" -> "#233F37"
        "#103D38", "#10231F" -> "#EDF7F2"
        "#4E635D" -> "#B7CAC2"
        "#0E5A4C", "#116959" -> "#8AE0BE"
        "#FCEFD2" -> "#493717"
        "#5F4410" -> "#FFDC91"
        "#DCE5E1", "#9DB3AB" -> "#465E56"
        else -> hex
    })
}

abstract class PocketActivity : Activity() {
    var dark = false
        private set

    override fun onCreate(savedInstanceState: Bundle?) {
        dark = night()
        setTheme(if (dark) R.style.PocketDark else R.style.PocketLight)
        super.onCreate(savedInstanceState)
        window.setDecorFitsSystemWindows(false)
        window.statusBarColor = Color.TRANSPARENT
        window.navigationBarColor = Color.TRANSPARENT
    }

    override fun onResume() {
        super.onResume()
        if (dark != night()) recreate()
    }

    fun open(type: Class<out Activity>) = startActivity(Intent(this, type))
    fun collection(filter: String) = startActivity(Intent(this, HistoryActivity::class.java)
        .putExtra("collectionView", filter))

    fun showPage(page: LinearLayout, selected: Tab?, scroll: Boolean = false) {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(pocketColor("#F1F5F3"))
            setOnApplyWindowInsetsListener { v, insets ->
                val safe = insets.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.ime() or WindowInsets.Type.displayCutout())
                v.setPadding(safe.left, safe.top, safe.right, safe.bottom)
                insets
            }
        }
        val content = if (scroll) ScrollView(this).apply { isFillViewport = true; addView(page) } else page
        root.addView(content, LinearLayout.LayoutParams(-1, 0, 1f))
        val nav = LinearLayout(this).apply {
            setBackgroundColor(pocketColor("#FFFFFF"))
            setPadding(dp(6), dp(5), dp(6), dp(5))
            elevation = dp(5).toFloat()
        }
        for (tab in Tab.values()) {
            val active = tab == selected
            val item = label(tab.title, 13, if (active) "#0E5A4C" else "#4E635D", active)
            item.apply {
                gravity = Gravity.CENTER
                isSelected = active
                isFocusable = true
                minimumHeight = dp(58)
                val icon = getDrawable(tab.icon)!!.mutate().apply { setTint(currentTextColor) }
                setCompoundDrawablesWithIntrinsicBounds(null, icon, null, null)
                compoundDrawablePadding = dp(3)
                if (active) background = block("#E3EFEA", 14)
                setOnClickListener {
                    if (tab.target == this@PocketActivity.javaClass) {
                        if (content is ScrollView) content.smoothScrollTo(0,0)
                    } else {
                        startActivity(Intent(this@PocketActivity, tab.target)
                            .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP))
                        if (this@PocketActivity !is MainActivity) finish()
                    }
                }
            }
            nav.addView(item, LinearLayout.LayoutParams(0, -2, 1f))
        }
        root.addView(nav)
        setContentView(root)
    }
}

fun LinearLayout.group(heading: String = "", fill: String = "#FFFFFF"): LinearLayout {
    val box = LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
        background = context.block(fill, 18)
        setPadding(context.dp(16),context.dp(14),context.dp(16),context.dp(8))
        if (heading.isNotEmpty()) addView(context.label(heading, 14, "#0E5A4C", true).apply {
            setPadding(0, 0, 0, context.dp(8))
            isAccessibilityHeading = true
        })
    }
    addView(box, LinearLayout.LayoutParams(-1,-2).apply { bottomMargin = context.dp(14) })
    return box
}

fun LinearLayout.caption(value: String, large: Boolean = false): TextView =
    context.label(value, if (large) 20 else 15, if (large) "#10231F" else "#4E635D", large).also {
        it.setPadding(0, 0, 0, context.dp(10))
        addView(it)
    }

fun LinearLayout.link(title: String, description: String = "", action: () -> Unit): TextView {
    val line = LinearLayout(context).apply {
        gravity = Gravity.CENTER_VERTICAL
        minimumHeight = context.dp(52)
        setPadding(0, context.dp(8), 0, context.dp(8))
        isFocusable = true
        setOnClickListener { action() }
        val attrs = context.obtainStyledAttributes(intArrayOf(android.R.attr.selectableItemBackground))
        background = attrs.getDrawable(0)
        attrs.recycle()
    }
    val col = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
    val name = context.label(title, 16, "#10231F", true)
    col.addView(name)
    if (description.isNotEmpty()) col.addView(context.label(description, 14, "#4E635D"))
    line.addView(col, LinearLayout.LayoutParams(0,-2,1f))
    line.addView(context.label("›", 23, "#0E5A4C").apply { importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO })
    addView(line)
    return name
}
