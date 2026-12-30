package br.local.pogoscan

import android.content.Context
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.*

class RecordAdapter(private val ctx: Context, rows: List<Scan>, private val stars: Map<Long,List<String>>,
                    private val title: (Scan) -> String, private val selected: Set<Long> = emptySet(),
                    private val recommendations: Map<Long, Advice>? = null) : ArrayAdapter<Scan>(ctx, 0, rows) {
    private inner class Row : LinearLayout(ctx) {
        val badge = ctx.label("",16,"#0E5A4C",true)
        val name = ctx.label("",16,"#10231F",true)
        val detail = ctx.label("",14,"#4E635D")
        val note = ctx.label("",14,"#0E5A4C",true)
        val iv = ctx.label("",17,"#10231F",true)
        init {
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0,ctx.dp(10),0,ctx.dp(10))
            badge.gravity = Gravity.CENTER
            badge.background = ctx.block("#E3EFEA",12)
            addView(badge, LayoutParams(ctx.dp(44),ctx.dp(44)))
            val text = LinearLayout(ctx).apply { orientation = VERTICAL }
            text.setPadding(ctx.dp(10),0,ctx.dp(6),0)
            text.addView(name)
            text.addView(detail)
            text.addView(note)
            addView(text,LayoutParams(0,-2,1f))
            addView(iv)
        }
    }

    override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
        val row = convertView as? Row ?: Row()
        val s = getItem(position)!!
        val label = title(s)
        row.badge.text = if (s.id in selected) "✓" else label.take(2)
        row.badge.contentDescription = if (s.id in selected) "Selecionado" else null
        row.name.text = if (s.pinned) "$label · protegido" else label
        row.detail.text = "PC ${s.cp} · PS ${s.hp} · ${s.ivs}"
        row.note.text = recommendations?.get(s.id)?.reason ?: stars[s.id].orEmpty().joinToString(" · ")
        row.note.visibility = if (row.note.text.isEmpty()) View.GONE else View.VISIBLE
        row.iv.text = "${s.ivs.percent}%"
        return row
    }
}
