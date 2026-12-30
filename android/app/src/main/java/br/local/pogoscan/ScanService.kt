package br.local.pogoscan

import android.app.*
import android.content.*
import android.content.pm.ServiceInfo
import android.graphics.*
import android.hardware.display.*
import android.media.*
import android.media.projection.*
import android.os.*
import android.provider.Settings
import android.view.*
import android.widget.*
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlin.math.abs

class ScanService : Service() {
    private val wm by lazy { getSystemService(WindowManager::class.java) }
    private val handler = Handler(Looper.getMainLooper())
    private var projection:MediaProjection? = null
    private var display:VirtualDisplay? = null
    private var reader:ImageReader? = null
    private var latest:Image? = null
    private var overlay:LinearLayout? = null
    private val arc by lazy { ArcOverlay(this,wm) }
    private var shownBars = emptyList<Int?>()
    private var detectedAngle:Double? = null
    private var measuredAngle:Double? = null
    private var lastBars = emptyList<Int?>()
    private var bubbleX = 25
    private var holdReading = false
    private var notice = false
    private var band = false
    private var details = false
    private var cardArc = false
    private var manualFields = false
    private lateinit var text:TextView
    private lateinit var buttons:LinearLayout
    private val ocr = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
    private val automaticRetry = IvRetry()
    private val manualRetry = IvRetry()
    private var revision = 0L
    private var waiting = false
    private var busy = false
    private var expanded = false
    private lateinit var app:App

    // Reading being shown
    private var raw:Raw? = null
    private var species:Species? = null
    private var options = emptyList<Species>()
    private var found:Identified? = null // how this reading was understood
    private var seen = emptyList<Appraisal.Line>() // text of the last picture, kept in memory only
    private var shown = emptyList<Appraisal.Line>() // text behind the reading on the card
    private var shadow = false
    private var readShadow = false // what the screen itself showed
    private var saved:Scan? = null
    private var saveNote = ""
    private var repeated = false
    private var compact = false
    private var bubbleY = 350
    private var older = emptyList<Scan>() // saved records that may be this Pokemon before growing

    // Reading the moves: waits for the user to scroll the Pokemon's own screen
    private var movesFor:Scan? = null
    private var pendingMoves:Moves? = null
    private var nextMoveCheck = 0L
    private var paused = false // a question is on the card: do not replace it

    // Automatic mode
    private var lastSignature:BooleanArray? = null
    private var doneSignature:BooleanArray? = null
    private var doneAt = 0L
    private var pendingRaw:List<Any?>? = null
    private var equals = 0 // equal readings in a row
    private var committed:List<Any?>? = null
    private var misses = 0
    private val swipe = SwipeWatcher()
    private val params = WindowManager.LayoutParams(-2,-2,WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE, PixelFormat.TRANSLUCENT).apply {
        gravity = Gravity.TOP or Gravity.START
        x = 25
        y = 350
    }
    override fun onBind(intent:Intent?) = null
    override fun onStartCommand(intent:Intent?,flags:Int,startId:Int):Int {
        if (intent?.action == "stop" || !Settings.canDrawOverlays(this)) {
            if (::app.isInitialized) app.capturing=false
            stopSelf()
            return START_NOT_STICKY
        }
        if (projection != null) return START_NOT_STICKY
        val consent = intent?.getParcelableExtra<Intent>("consent") ?: run { stopSelf(); return START_NOT_STICKY }
        try {
            app = App.get(this)
            val nm = getSystemService(NotificationManager::class.java)
            nm.createNotificationChannel(NotificationChannel("scan","Captura",NotificationManager.IMPORTANCE_LOW))
            val stop = PendingIntent.getService(this,0,Intent(this,ScanService::class.java).setAction("stop"),PendingIntent.FLAG_IMMUTABLE)
            val notification = Notification.Builder(this,"scan").setSmallIcon(R.drawable.mark)
                .setContentTitle("IV de bolso ativo").setContentText("Toque aqui para encerrar a captura")
                .setContentIntent(stop).setOngoing(true).build()
            startForeground(1,notification,ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION)
            val p = getSystemService(MediaProjectionManager::class.java).getMediaProjection(Activity.RESULT_OK,consent)
                ?: error("Sem autorização")
            projection = p
            p.registerCallback(object:MediaProjection.Callback() {
                override fun onStop() { stopSelf() }
                override fun onCapturedContentResize(width:Int,height:Int) {
                    if (display != null && width > 0 && height > 0 && (reader?.width != width || reader?.height != height)) {
                        display?.resize(width,height,resources.displayMetrics.densityDpi)
                        val old = reader
                        display?.setSurface(newReader(width,height).surface)
                        old?.close()
                    }
                }
            },handler)
            val bounds = wm.maximumWindowMetrics.bounds
            val surface = newReader(bounds.width(),bounds.height()).surface
            display = p.createVirtualDisplay("Leitura",bounds.width(),bounds.height(),resources.displayMetrics.densityDpi,
                DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,surface,null,handler)
            showButton()
            app.capturing = true
            handler.post(tick)
        } catch (e:Exception) {
            Toast.makeText(this,"Não foi possível iniciar. Confira as permissões e tente de novo.",Toast.LENGTH_LONG).show()
            stopSelf()
        }
        return START_NOT_STICKY
    }

    private fun showButton() {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            elevation = dp(5).toFloat()
        }
        text = label("IV",18,"#FFFFFF",true)
        buttons = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        root.addView(text,LinearLayout.LayoutParams(-1,-2))
        root.addView(ScrollView(this).apply { addView(buttons); isFillViewport=false },LinearLayout.LayoutParams(-1,0,1f))
        root.addOnLayoutChangeListener { _,_,_,_,_,_,_,_,_ -> anchor() }
        overlay = root
        var x = 0f
        var y = 0f
        var left = 0
        var top = 0
        var moved = false
        text.setOnTouchListener { _, e ->
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    x=e.rawX; y=e.rawY; left=params.x; top=params.y; moved=false
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = (e.rawX-x).toInt()
                    val dy = (e.rawY-y).toInt()
                    if (abs(dx)+abs(dy)>dp(8)) moved=true
                    if (moved && !expanded) {
                        params.x = (left+dx).coerceAtLeast(0)
                        params.y = (top+dy).coerceAtLeast(0)
                        wm.updateViewLayout(root,params)
                    }
                }
                MotionEvent.ACTION_UP -> if (!moved) {
                    when {
                        notice -> { notice=false; showCard() }
                        band && species != null -> { details = true; showCard() }
                        expanded -> closePanel()
                        e.eventTime-e.downTime > 650 -> stopSelf()
                        !busy -> capture()
                    }
                }
            }
            true
        }
        layout("IV")
        wm.addView(root,params)
    }

    /** Sets the text and size; the caller adds the buttons. */
    private fun layout(message:String) {
        text.text=message
        text.textSize=if (expanded) 15f else 18f
        text.maxLines=if (band) 3 else 9
        text.ellipsize=android.text.TextUtils.TruncateAt.END
        text.minHeight=if (notice) dp(44) else 0
        text.setTextColor(Color.parseColor(if (expanded && attention()) "#5F4410" else "#FFFFFF"))
        text.gravity=if (expanded) Gravity.START else Gravity.CENTER
        buttons.removeAllViews()
        val pad=dp(if (band) 5 else if (expanded) 10 else 0)
        overlay?.setPadding(pad,pad,pad,pad)
        overlay?.background=block(if (expanded && attention()) "#FCEFD2" else "#0E5A4C",if (expanded) 18 else 28)
        text.layoutParams=LinearLayout.LayoutParams(-1,if (expanded) -2 else dp(56))
        params.width=if (expanded) wm.currentWindowMetrics.bounds.width()-dp(20) else dp(56)
        params.height=if (expanded) -2 else dp(56)
    }
    private fun closePanel() {
        movesFor=null; paused=false; details=false; notice=false
        render(null)
    }

    private fun arcState(level: Double):Pair<Double,ArcState> {
        val maxLevel = app.arcMax
        val expected = LevelArc.angle(app.dex,level,maxLevel)
        val state = if (!app.arcVisible) ArcState.CALCULATED else if (level>maxLevel) ArcState.DIVERGENT else LevelArc.state(expected,detectedAngle)
        return (if (state == ArcState.CONFIRMED) detectedAngle!! else expected) to state
    }

    private fun anchor() {
        val root = overlay ?: return
        if (!root.isAttachedToWindow || !expanded || root.height <= 0) return
        val screen = wm.currentWindowMetrics
        val size = screen.bounds
        val status = screen.windowInsets.getInsets(WindowInsets.Type.systemBars()).top
        val bound = size.height()*355/1000
        if (band) {
            val room = (bound-status).coerceAtLeast(dp(48))
            val wanted = (bound-minOf(root.height,room)).coerceAtLeast(status)
            if (params.y != wanted || root.height>room) {
                params.y = wanted
                if (root.height>room) params.height=room
                wm.updateViewLayout(root,params)
                val ticket=revision
                root.postOnAnimation { if (revision == ticket && params.y == wanted) drawArc() }
                return
            }
        }
        drawArc()
    }

    private fun drawArc() {
        val root = overlay ?: return
        if (!cardArc || !root.isAttachedToWindow || root.alpha == 0f || !app.arcVisible) return
        val level = identified()?.levels?.singleOrNull() ?: return
        val size = wm.currentWindowMetrics.bounds
        val w = reader?.width ?: return
        val h = reader?.height ?: return
        if (w>size.width() || w>=h || h>size.height()) return
        val coords = IntArray(2)
        root.getLocationOnScreen(coords)
        val (angle,state) = arcState(level)
        val y0 = minOf(size.height()-h,wm.currentWindowMetrics.windowInsets.getInsets(WindowInsets.Type.statusBars()).top)
        arc.show(w,coords[1]-dp(2),(size.width()-w)/2,y0,angle,state,Report.num(level))
    }

    private fun render(message:String?, strip:Boolean=false, withArc:Boolean=false, editing:Boolean=false) {
        val v = overlay ?: return
        revision++
        busy=false
        arc.hide()
        band=strip
        cardArc=withArc
        if (manualFields && !editing) getSystemService(android.view.inputmethod.InputMethodManager::class.java)
            .hideSoftInputFromWindow(v.windowToken,0)
        manualFields=editing
        params.flags=if (editing) WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL else WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
        if (strip) params.flags=params.flags or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
        params.setFitInsetsTypes(if (strip) 0 else WindowInsets.Type.systemBars())
        params.softInputMode=WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE
        if (message != null) {
            if (!expanded) { bubbleY=params.y; bubbleX=params.x }
            params.x=dp(10)
            params.y=when {
                strip -> (wm.currentWindowMetrics.bounds.height()*355/1000 - dp(if (notice) 54 else 96)).coerceAtLeast(0)
                editing -> 0
                else -> wm.currentWindowMetrics.bounds.height()*22/100
            }
        } else {
            if (expanded) { params.y=bubbleY; params.x=bubbleX }
            notice=false; details=false; holdReading=false
        }
        expanded=message!=null
        v.alpha=1f
        params.alpha=1f
        layout(message ?: "IV")
        if (v.isAttachedToWindow) {
            wm.updateViewLayout(v,params)
            val token = revision
            v.post { if (revision == token) anchor() }
        }
    }
    private fun row(items:List<Pair<String,()->Unit>>) {
        val line = LinearLayout(this)
        for ((name,click) in items) line.addView(label(name,13,"#103D38",true).apply {
            gravity=Gravity.CENTER
            maxLines=2
            minHeight=dp(44)
            setPadding(dp(4),dp(9),dp(4),dp(9))
            background=block("#DDF3EA",10)
            setOnClickListener { click() }
        },LinearLayout.LayoutParams(0,-2,1f).apply { setMargins(dp(2),dp(5),dp(2),0) })
        buttons.addView(line)
    }

    private fun identified():Identified? {
        val r = raw ?: return null
        val chosen = species ?: return found
        if (!r.complete) return found
        return Identified(chosen,app.dex.fit(chosen,r.cp!!,r.hp!!,r.ivs!!),emptyList(),null,r,found?.filled)
    }
    /** What makes two readings the same: a number calculated in one of them may have been read in the other. */
    private fun outcome(f:Identified):List<Any?> =
        listOf(f.species?.id ?: f.likely?.id ?: f.raw.clues.told ?: f.raw.name,f.raw.cp,f.raw.hp,f.raw.ivs,f.raw.clues.caught,f.problem)
    /** Starts a new reading: identify, optionally save, and show. */
    private fun present(reading:Raw, looksShadow:Boolean, save:Boolean) {
        val understood=app.dex.identify(reading)
        details=false
        notice=false
        holdReading = !save
        shownBars=lastBars
        detectedAngle=measuredAngle
        found=understood
        raw=understood.raw
        shown=seen
        saved=null
        saveNote=""
        species=null
        shadow=looksShadow
        readShadow=looksShadow
        repeated=false
        older=emptyList()
        compact=save
        species=understood.species
        options=understood.options
        val r = understood.raw
        if (species == null && r.complete && options.size > 1) {
            val known = understood.onlySavedOption(app.store.candidates(r.cp!!,r.hp!!))
            if (known != null) {
                species = app.dex.byId[known.species]
                val verified = identified()?.asScan(System.currentTimeMillis(),shadow)
                saved = if (save && verified != null) known.refreshed(verified).also(app.store::update) else known
                repeated = true
                shadow = known.shadow
                saveNote = "✓ Já salvo"
            }
        }
        if (save && saved == null) save()
        if (save && saved != null && older.isEmpty() && !paused) {
            notice=true
            val status = if (repeated) "Já salvo" else "Salvo"
            val mismatch = identified()?.levels?.singleOrNull()?.let { arcState(it).second == ArcState.DIVERGENT } == true
            val warning = if (mismatch) "\n  Nível divergente no arco · confira" else ""
            render("  $status  ·  ${species?.label}  ${r.ivs?.percent}%   ›$warning",strip=true,withArc=true)
            val ticket=revision
            handler.postDelayed({ if (revision==ticket && notice) closePanel() },2000)
        } else showCard()
    }
    private fun attention() = raw?.complete != true || species == null || older.isNotEmpty()
    private fun save(another:Boolean=false) {
        val scan = identified()?.asScan(System.currentTimeMillis(), shadow)
        if (scan == null) {
            saveNote = if (options.isNotEmpty()) "Escolha a espécie ou forma antes de salvar." else "Não salvo"
            return
        }
        if (!another) {
            val candidates = app.store.candidates(scan)
            val dates = scan.dateConflicts(candidates)
            if (dates.isNotEmpty()) { askDate(dates,scan); return }
            if (candidates.none { it.matches(scan) && it.species == scan.species }) {
                val conflicts = candidates.filter { it.formConflict(scan, app.dex) }
                if (conflicts.isNotEmpty()) {
                    askForm(conflicts, scan)
                    return
                }
            }
        }
        val (stored,new) = app.store.save(scan,another)
        saved=stored
        shadow=stored.shadow
        repeated=!new
        older=if (new && !another) app.store.growthCandidates(stored,app.dex) else emptyList()
        saveNote=if (older.isNotEmpty()) "✓ Salvo. É um destes, que cresceu?" else if (new) "✓ Salvo (${app.store.count()} na coleção)" else "✓ Já salvo"
    }

    private fun askDate(conflicts:List<Scan>, scan:Scan, index:Int=0) {
        val old = conflicts[index]
        fun date(s:Scan) = s.caught.orEmpty().split("-").reversed().joinToString("/")
        paused=true
        render("${app.report.title(old)} · PC ${old.cp} · PS ${old.hp} · IV ${old.ivs}\n" +
            "Captura salva  ${date(old)}\nCaptura lida  ${date(scan)}\nÉ o mesmo? A data salva será mantida.",strip=true)
        row(listOf("É o mesmo" to {
            val kept = old.refreshed(scan)
            app.store.update(kept)
            saved=kept; shadow=kept.shadow; repeated=true; paused=false
            saveNote="✓ Data salva mantida"
            showCard()
        }, "É outro" to { paused=false; save(another=true); showCard() }))
        if (conflicts.size>1) row(listOf("Ver próximo" to { askDate(conflicts,scan,(index+1)%conflicts.size) }))
        row(listOf("Cancelar" to { paused=false; saveNote="Não salvo"; showCard() }))
    }

    private fun askForm(conflicts:List<Scan>, scan:Scan, index:Int = 0) {
        val old = conflicts[index]
        val target = app.dex.byId.getValue(scan.species)
        val fixed = old.withSpecies(target, scan.level).refreshed(scan)
        paused = true
        render("Li ${target.label}. Já existe ${app.report.title(old)} com PC ${old.cp}, PS ${old.hp} e IV ${old.ivs}." +
            "\nCadastro #${old.id} · ${index + 1} de ${conflicts.size}" +
            if (old.moves != null && fixed.moves == null) "\nAo corrigir, os golpes incompatíveis serão removidos." else "",strip=true)
        row(listOf("É o mesmo" to {
            app.store.update(fixed)
            saved = fixed
            shadow = fixed.shadow
            paused = false
            saveNote = "✓ Forma corrigida no mesmo registro"
            showCard()
        }, "É outro" to {
            paused = false
            save(another=true)
            showCard()
        }))
        if (conflicts.size > 1) row(listOf("Ver próximo" to { askForm(conflicts,scan,(index+1)%conflicts.size) }))
        row(listOf("Cancelar" to { paused=false; saveNote="Não salvo"; showCard() }))
    }

    private fun correction(page:Int=0) {
        val r = raw ?: return
        val current = species ?: return
        val forms = app.dex.compatibleForms(current, r)
        val fits = forms + app.dex.all.filter { !it.mega && it.dex != current.dex && app.dex.fit(it,r.cp!!,r.hp!!,r.ivs!!).isNotEmpty() }
        paused = true
        render("Corrigir ${current.label}\nEscolha uma espécie compatível com PC, PS e IV.",strip=true)
        fits.drop(page*6).take(6).forEach { sp ->
            val types = sp.types.joinToString("/") { Report.TYPES[it] ?: it }
            row(listOf("${sp.label} · $types" to { choose(sp) }))
        }
        val actions = mutableListOf<Pair<String,()->Unit>>()
        if (page > 0) actions += "Anterior" to { correction(page-1) }
        if (fits.size > (page+1)*6) actions += "Próxima" to { correction(page+1) }
        actions += "Voltar" to { paused=false; showCard() }
        row(actions)
    }

    private fun choose(s:Species) {
        val r = raw ?: return
        val full = app.dex.solve(s,r).singleOrNull()
        if (full == null) {
            toast(if (r.missing.isNotEmpty()) "Faltou ler o ${r.missing.joinToString(" e o ")}. Leia de novo."
                else "PC, PS e IV não fecham com ${s.label}. Leia de novo.")
            return
        }
        val levels = app.dex.fit(s,full.cp!!,full.hp!!,full.ivs!!)
        val old = saved
        val fixed = old?.withSpecies(s,levels.first())
        fun applyChoice() {
            paused = false
            found=Identified(s,levels,emptyList(),null,full,r.missing.firstOrNull() ?: found?.filled)
            raw=full
            species=s
            options=emptyList()
            saveNote=""
            if (fixed != null) {
                app.store.update(fixed)
                saved = fixed
                older = emptyList()
                saveNote = "✓ Registro corrigido"
            } else if (compact) save()
            showCard()
        }
        if (old?.moves != null && fixed?.moves == null) {
            paused=true
            render("Os golpes salvos são incompatíveis com ${s.label}. Corrigir e remover os golpes?")
            row(listOf("Corrigir" to ::applyChoice, "Cancelar" to { paused=false; showCard() }))
        } else applyChoice()
    }
    /** The user says which number was misread. Only this makes a corrected reading valid. */
    private fun correct(fix:Raw) {
        val s = found?.likely ?: return
        raw=fix
        saveNote=""
        choose(s)
    }
    private fun fixLabel(fix:Raw, r:Raw) = when {
        fix.cp != r.cp -> "PC é ${fix.cp}"
        fix.hp != r.hp -> "PS é ${fix.hp}"
        else -> "IV é ${fix.ivs}"
    }
    private fun diagnostic(): String {
        val values = shownBars
        val fields = listOf("Ataque","Defesa","PS").mapIndexed { i,k -> "$k ${values.getOrNull(i) ?: "?"}" }
        return fields.joinToString("   ·   ") + if (values.size == 3) "" else "\nNão identifiquei três barras alinhadas."
    }
    private fun showTranscript() {
        paused=true
        val lines = diagnostic() + "\n\n" + Appraisal.transcript(shown)
        render("Barras e texto da última leitura")
        val body = label(lines,13,"#103D38").apply { background=block("#DDF3EA",10); setPadding(dp(8),dp(8),dp(8),dp(8)) }
        val scroll = ScrollView(this).apply { addView(body); isScrollbarFadingEnabled=false }
        buttons.addView(scroll,LinearLayout.LayoutParams(-1,wm.maximumWindowMetrics.bounds.height()*40/100))
        row(listOf("Copiar texto" to { app.copy(lines); toast("Copiado") }, "Voltar" to { paused=false; showCard() }))
    }

    /** Explicit user input only. Never trust the nickname or infer a missing IV. */
    private fun manualEntry() {
        val original = raw ?: return
        paused=true
        render("Corrigir leitura · confira no jogo\n${diagnostic()}",editing=true)
        val roster = app.dex.all.filterNot { it.mega }
        val suggested = found?.likely ?: app.dex.find(original.clues.told ?: original.name.orEmpty()).singleOrNull()
        val name = AutoCompleteTextView(this).apply {
            hint="Espécie ou forma"
            setTextColor(Color.parseColor("#10231F"))
            setHintTextColor(Color.parseColor("#4E635D"))
            background=block("#FFFFFF",10)
            threshold=1
            minHeight=dp(48)
            setPadding(dp(10),0,dp(10),0)
            contentDescription="Espécie ou forma"
            isSingleLine=true
            imeOptions=android.view.inputmethod.EditorInfo.IME_FLAG_NO_EXTRACT_UI
            setAdapter(ArrayAdapter(this@ScanService,android.R.layout.simple_dropdown_item_1line,roster.map { it.label }))
            setText(suggested?.label ?: original.clues.told ?: "",false)
        }
        buttons.addView(name)
        fun inputs(labels:List<String>, values:List<Int?>): List<EditText> {
            val line = LinearLayout(this)
            buttons.addView(line)
            return labels.mapIndexed { index,title ->
                val col = LinearLayout(this).apply { orientation=LinearLayout.VERTICAL }
                line.addView(col,LinearLayout.LayoutParams(0,-2,1f).apply { setMargins(dp(2),dp(5),dp(2),0) })
                col.addView(label(title,14,"#10231F",true).apply { gravity=Gravity.CENTER })
                EditText(this).apply {
                    inputType=android.text.InputType.TYPE_CLASS_NUMBER
                    imeOptions=android.view.inputmethod.EditorInfo.IME_FLAG_NO_EXTRACT_UI
                    setTextColor(Color.parseColor("#10231F"))
                    background=block("#FFFFFF",10)
                    minHeight=dp(44)
                    gravity=Gravity.CENTER
                    contentDescription=title
                    setText(values.getOrNull(index)?.toString().orEmpty())
                    col.addView(this)
                }
            }
        }
        val fields = inputs(listOf("PC","PS máximo"),listOf(original.cp,original.hp)) +
            inputs(listOf("Ataque","Defesa","PS (IV)"),shownBars)
        val help = label("",14,"#5F4410",true)
        buttons.addView(help)
        row(listOf("Conferir" to {
            val q = Dex.normalize(name.text.toString())
            val target = roster.singleOrNull { Dex.normalize(it.label)==q }
            val checked = target?.let { app.dex.manualReading(original,it,fields.map { f -> f.text.toString().toIntOrNull() }) }
            if (target == null) help.text="Selecione uma espécie e sua forma."
            else if (checked == null) help.text="Confira os cinco valores. Os IVs vão de 0 a 15 e os números precisam combinar."
            else {
                raw=checked.raw; found=checked; species=target; options=emptyList()
                saveNote="Confira e toque em Salvar"
                saved=null; repeated=false; older=emptyList()
                compact=false; details=true; paused=false
                showCard()
            }
        }, "Cancelar" to { paused=false; showCard() }))
    }

    private fun changeShadow() {
        shadow=!shadow
        saved?.let { saved=it.copy(shadow=shadow).also(app.store::update) }
        showCard()
    }

    private fun showCard() {
        if (paused) return
        notice=false
        val r = raw ?: return
        val found = identified() ?: return
        val current = found.species
        if (current == null) {
            val issue = if (options.isNotEmpty() && r.complete) "Escolha a espécie ou forma" else
                found.problem?.replaceFirstChar { it.uppercase() } ?: "Leitura incompleta"
            val bars = if (r.ivs == null) "\n${diagnostic()}" else ""
            render("${r.name ?: "Sem nome"}   ·   PC ${r.cp ?: "?"}   ·   PS ${r.hp ?: "?"}\n$issue$bars",strip=true)
            options.take(8).chunked(2).forEach { pair ->
                row(pair.map { s -> (s.form.takeIf { it.isNotEmpty() && options.all { o -> o.dex == s.dex } } ?: s.label) to { choose(s) } })
            }
            found.fixes.chunked(3).forEach { list -> row(list.map { fix -> fixLabel(fix,r) to { correct(fix) } }) }
            row(listOf("Ler de novo" to { capture() }, "Corrigir" to ::manualEntry))
            row(listOf("Ver texto lido" to ::showTranscript, "Fechar" to ::closePanel))
            return
        }
        val iv = r.ivs ?: return
        val level = found.levels.firstOrNull() ?: return
        val state = if (found.levels.size == 1) arcState(level).second else ArcState.CALCULATED
        val best = app.advisor.bestPvp(current,iv,level,shadow)?.takeIf { it.third.position <= PvpNames.lastPosition(app.nameMinimum) }
        val pvp = best?.let { (sp,l,rank) -> "${PvpNames.marker(l,app.circledLeague)} ${sp.label} ${rank.betterThan}% · ${rank.position}º" }
            ?: "Sem destaque no PvP"
        val title = "${iv.percent}%   ${current.label}" + if (shadow) "   ★ Sombroso" else ""
        val levelText = found.levels.joinToString(" ou ") { Report.num(it) }
        val warning = if (state == ArcState.DIVERGENT) " · arco divergente" else ""
        val more = if (details) {
            val ranks = Planner(app.calc,Scan(0,0,current.name,current.id,r.cp!!,r.hp!!,iv,level,shadow)).meta()
                .filter { it.rank.position <= PvpNames.lastPosition(app.nameMinimum) }.take(3)
                .joinToString("\n") { "${it.league.short}  ${it.stage.species.label}  ${it.rank.betterThan}%  ·  ${it.rank.position}º" }
            val savedMoves = saved?.moves?.let { "\n${app.report.moves(it)}" }.orEmpty()
            "\nPC ${r.cp}  ·  PS ${r.hp}  ·  IV $iv\nNível $levelText · ${state.label}\n${ranks.ifEmpty { pvp }}$savedMoves"
        } else "\n$pvp$warning"
        val note = if (saveNote.isEmpty()) "" else "\n$saveNote"
        render(title+more+note,strip=!details,withArc=found.levels.size==1)
        val copy = "Copiar" to { chooseNickname(current,iv,level) }
        val dark = (if (shadow) "✓ Sombroso" else "Sombroso") to ::changeShadow
        val store = "Salvar" to { save(); showCard() }
        if (!details) {
            row(listOf(copy, if (saved == null) store else dark, "Detalhes" to { details=true; showCard() }, "Fechar" to ::closePanel))
            if (repeated) row(listOf("Corrigir" to { correction() }, "É outro" to ::anotherRecord))
        } else {
            row(listOf(copy,dark,if (saved == null) store else "Ler golpes" to ::waitForMoves))
            val actions = mutableListOf<Pair<String,()->Unit>>("Corrigir" to { correction() }, "Ver texto lido" to ::showTranscript)
            if (repeated) actions += "É outro" to ::anotherRecord
            row(actions)
            row(listOf("Recolher" to { details=false; showCard() }, "Fechar" to ::closePanel))
        }
        older.take(3).forEach { old -> row(listOf("Comparar com ${app.report.title(old)} PC ${old.cp}" to { confirmGrowth(old) })) }
    }

    private fun anotherRecord() {
        shadow=readShadow
        save(another=true)
        showCard()
    }
    private fun chooseNickname(s: Species, ivs: Ivs, level: Double) {
        val choices = app.nameChoices(s, ivs, level, shadow)
        if (choices.size == 1) {
            // Nothing to choose: one tap is enough.
            app.copy(choices[0].nickname)
            toast("Copiado: ${choices[0].nickname}")
            return
        }
        paused = true
        render("${s.label} · IV ${ivs.percent}%\nQual nome copiar?")
        val list = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        for (choice in choices) {
            list.addView(label(choice.preview, 14, "#103D38", true).apply {
                gravity = Gravity.CENTER
                setPadding(dp(5), dp(8), dp(5), dp(8))
                background = block("#DDF3EA", 10)
                setOnClickListener {
                    app.copy(choice.nickname)
                    paused = false
                    showCard()
                    toast("Copiado: ${choice.nickname}")
                }
            }, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(5) })
        }
        val scroll = ScrollView(this).apply { addView(list); isScrollbarFadingEnabled = false }
        val maxHeight = wm.maximumWindowMetrics.bounds.height() * 42 / 100
        list.measure(View.MeasureSpec.makeMeasureSpec(dp(300), View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED))
        buttons.addView(scroll, LinearLayout.LayoutParams(-1, minOf(maxHeight, list.measuredHeight)))
        row(listOf("Mudar modelo" to {
            closePanel()
            startActivity(Intent(this,MainActivity::class.java).putExtra("edit_names",true)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP))
        }, "Voltar" to { paused = false; showCard() }))
    }

    private fun confirmGrowth(old:Scan) {
        val new = saved ?: return
        paused=true
        render(app.report.growth(old,new))
        row(listOf("É o mesmo: atualizar" to {
            paused=false
            saved=app.store.merge(old,new)
            shadow=saved!!.shadow
            older=emptyList()
            saveNote="✓ Registro atualizado"
            showCard()
        }, "São diferentes" to { paused=false; older=emptyList(); saveNote="✓ Salvo como outro exemplar"; showCard() }))
        row(listOf("Voltar" to { paused=false; showCard() }))
    }
    private fun waitForMoves() {
        movesFor=saved
        nextMoveCheck=SystemClock.elapsedRealtime()+1000
        pendingMoves=null
        render("Golpes de ${species?.label}\nFeche a avaliação deste Pokémon e role a tela até os golpes aparecerem.",strip=true)
        row(listOf("Cancelar" to { movesFor=null; showCard() }))
    }
    /** The second charged move may be off the screen, unless the game offers to unlock it. */
    private fun checkSecond(target:Scan, s:Species, moves:Moves, single:Boolean) {
        if (single || moves.charged.size == 2) { storeMoves(target,moves); return }
        paused=true
        render("Li um golpe carregado: ${app.report.moves(moves)}\n${s.label} tem um segundo?")
        row(listOf("Não, só este" to { storeMoves(target,moves) }, "Tem outro" to {
            render("Qual é o segundo golpe carregado?")
            s.allCharged.filter { it !in moves.charged }.chunked(3).forEach { ids ->
                row(ids.map { id -> (app.dex.moves[id]?.name ?: id) to { storeMoves(target,moves.copy(charged=moves.charged+id)) } })
            }
        }, "Ler de novo" to { paused=false; waitForMoves() }))
    }
    private fun storeMoves(target:Scan, moves:Moves) {
        paused=false
        saved=target.copy(moves=moves).also(app.store::update)
        saveNote="✓ Golpes: ${app.report.moves(moves)}"
        showCard()
    }
    private fun lookForMoves(target:Scan) {
        val time=SystemClock.elapsedRealtime()
        if (time < nextMoveCheck) return
        nextMoveCheck=time+1000
        val s = app.dex.byId[target.species]
        if (s == null) { movesFor=null; return }
        val ticket=revision
        busy=true
        hideForOcr()
        handler.postDelayed({
            if (ticket != revision || movesFor != target || overlay == null) return@postDelayed
            val bitmap = grab()
            restoreAfterOcr()
            if (bitmap == null) busy=false else readMovesFrame(target,s,bitmap)
        },100)
    }
    private fun readMovesFrame(target: Scan, s: Species, bitmap: Bitmap) {
        val height = bitmap.height
        ocr.process(InputImage.fromBitmap(bitmap,0)).addOnSuccessListener { result ->
            busy=false
            if (overlay == null || movesFor != target) return@addOnSuccessListener
            val lines = result.textBlocks.flatMap { it.lines }.sortedBy { it.boundingBox?.top ?: 0 }
            val cp = Appraisal.parse(lines.mapNotNull { l -> l.boundingBox?.let { Appraisal.Line(l.text,it.exactCenterY()/height) } },emptyList()).cp
            // Another Pokemon is on the screen.
            val moves = if (cp != null && cp != target.cp) null else app.dex.readMoves(s,lines.map { it.text })
            if (moves != null && moves == pendingMoves) {
                movesFor=null
                val single = lines.any { Dex.normalize(it.text) in listOf("novoataque","newattack") }
                // The CP on the same screen proves whose moves these are.
                if (cp == target.cp) checkSecond(target,s,moves,single) else {
                    paused=true
                    render("Golpes lidos: ${app.report.moves(moves)}\nO PC não aparece junto. São mesmo de ${s.label} PC ${target.cp}?")
                    row(listOf("Sim" to { checkSecond(target,s,moves,single) }, "Ler de novo" to { paused=false; waitForMoves() },
                        "Cancelar" to { paused=false; showCard() }))
                }
            }
            pendingMoves=moves
        }.addOnFailureListener { busy=false }.addOnCompleteListener { bitmap.recycle() }
    }

    private val timeout = Runnable {
        if (waiting) {
            waiting=false
            render("Sem imagem. Volte ao jogo e tente de novo.")
        }
    }
    private fun hideForOcr() {
        arc.hide()
        overlay?.let { root ->
            if (root.alpha==0f || !root.isAttachedToWindow) return
            root.alpha=0f
            params.alpha=0f
            params.flags=params.flags or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
            wm.updateViewLayout(root,params)
        }
    }
    private fun restoreAfterOcr() {
        val root=overlay ?: return
        if (root.alpha > 0f || !root.isAttachedToWindow) return
        root.alpha=1f
        params.alpha=1f
        params.flags=params.flags and WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE.inv()
        wm.updateViewLayout(root,params)
        drawArc()
    }
    private fun capture() {
        revision++
        manualRetry.reset()
        busy=true
        hideForOcr()
        latest?.close(); latest=null
        handler.postDelayed({
            waiting=true
            handler.postDelayed(timeout,2500)
            if (latest != null) read()
        },200)
    }

    /** Automatic mode: a cheap look at the bars, and OCR only for a new and steady screen. */
    private val tick = object:Runnable {
        override fun run() {
            handler.postDelayed(this,350)
            try { look() } catch (e:Exception) { busy=false }
        }
        private fun look() {
            if (busy || waiting || paused) return
            if (latest == null) { restoreAfterOcr(); return }
            movesFor?.let { lookForMoves(it); return }
            if (details || holdReading || !app.auto) return
            val bitmap = grab() ?: return
            if (bitmap.width >= bitmap.height) { bitmap.recycle(); return }
            val (pixels,h) = shrink(bitmap)
            val bars = Appraisal.bars(pixels,h)
            if (committed != null) swipe.see(bars)
            // Never leave actions from the previous catch live across a swipe.
            if (band && committed != null && (bars.size!=3 || swipe.swiped)) closePanel()
            if (bars.size != 3) {
                automaticRetry.reset()
                pendingRaw=null
                equals=0
                bitmap.recycle()
                if (++misses == 4) {
                    val shown = committed != null
                    lastSignature=null; doneSignature=null; pendingRaw=null; committed=null
                    // Keep the card open while a choice is still pending.
                    if (shown && expanded && species != null) render(null)
                }
                return
            }
            misses=0
            val now = Appraisal.signature(pixels,h,bars)
            if (automaticRetry.waiting(SystemClock.elapsedRealtime(),null !in bars)) {
                pendingRaw=null; equals=0; bitmap.recycle(); return
            }
            val steady = Appraisal.similar(now,lastSignature)
            lastSignature=now
            val known = Appraisal.similar(now,doneSignature) && !swipe.swiped &&
                (species != null || SystemClock.elapsedRealtime()-doneAt < 1200 || expanded)
            if (!steady) {
                doneSignature=null; pendingRaw=null; equals=0
                if (band && committed != null) closePanel()
            }
            if (!steady || known) { bitmap.recycle(); return }
            busy=true
            val started = revision
            recognizeAutomatic(bitmap,now) recognize@{ reading,looksShadow ->
                if (started != revision) return@recognize
                busy=false
                if (paused || movesFor != null) return@recognize
                if (!stillCurrent(now)) {
                    pendingRaw=null; equals=0; lastSignature=null; doneSignature=null
                    return@recognize
                }
                // At least two equal readings in a row before saving anything.
                val understood = reading?.let(app.dex::identify)
                val outcome = understood?.let(::outcome)
                equals = if (outcome != null && outcome == pendingRaw) equals+1 else 1
                // A calculated number leaves less to check the bars against, so it takes one more equal reading.
                if (reading != null && equals >= (if (understood?.filled != null) 3 else 2)) {
                    doneSignature=now
                    doneAt=SystemClock.elapsedRealtime()
                    if (outcome != committed || swipe.swiped) {
                        committed=outcome
                        swipe.accept(reading.ivs)
                        present(reading,looksShadow,save=true)
                    }
                }
                if (reading == null || outcome == committed) restoreAfterOcr()
                pendingRaw=outcome
            }
        }
    }
    // A swipe can finish while ML Kit is still processing an older frame.
    private fun stillCurrent(signature:BooleanArray):Boolean {
        val recent = grab() ?: return true
        try {
            if (recent.width >= recent.height) return false
            val (pixels,h) = shrink(recent)
            val bars = Appraisal.bars(pixels,h)
            swipe.see(bars)
            return bars.size == 3 && Appraisal.similar(Appraisal.signature(pixels,h,bars),signature)
        } finally { recent.recycle() }
    }

    /** Never feed a visible card or arc to OCR. Keep the overlay hidden across
     * consecutive readings, restoring it on a rejected frame or a quiet screen. */
    private fun recognizeAutomatic(previous:Bitmap, signature:BooleanArray, done:(Raw?,Boolean)->Unit) {
        val token=revision
        val root=overlay ?: run { previous.recycle(); busy=false; return }
        val wasVisible = root.alpha > 0f
        hideForOcr()
        fun consume(frame: Bitmap) {
            if (frame.width >= frame.height) { frame.recycle(); done(null,false); return }
            val (pixels,h)=shrink(frame)
            val bars = Appraisal.bars(pixels,h)
            if (bars.size != 3 || !Appraisal.similar(signature,Appraisal.signature(pixels,h,bars))) {
                frame.recycle()
                done(null,false)
                return
            }
            measuredAngle=LevelArc.detect(pixels,h)
            recognize(frame,bars,done)
        }
        if (!wasVisible) consume(previous) else {
            previous.recycle()
            handler.postDelayed({
                if (token == revision && overlay != null) {
                    val frame = grab()
                    if (frame == null) done(null,false) else consume(frame)
                }
            },100)
        }
        // If the game stops producing images, never strand an invisible button.
        handler.postDelayed({
            if (revision == token && overlay != null && !busy && !waiting && root.alpha == 0f) {
                restoreAfterOcr()
            }
        },1100)
    }

    private fun recognize(bitmap:Bitmap, bars:List<Int?>, done:(Raw?,Boolean)->Unit) {
        val height = bitmap.height
        val width = bitmap.width
        ocr.process(InputImage.fromBitmap(bitmap,0)).addOnSuccessListener { result ->
            if (overlay == null) return@addOnSuccessListener
            val lines=result.textBlocks.flatMap { it.lines }.mapNotNull { line ->
                line.boundingBox?.let { Appraisal.Line(line.text,it.exactCenterY()/height,it.exactCenterX()/width) }
            }
            lastBars=bars
            seen=lines
            done(Appraisal.parse(lines,bars),lines.any { Regex("purificar|purify",RegexOption.IGNORE_CASE).containsMatchIn(it.text) })
        }.addOnFailureListener { if (overlay != null) done(null,false) }
            .addOnCompleteListener { bitmap.recycle() }
    }
    private fun newReader(w:Int,h:Int):ImageReader {
        latest?.close()
        latest=null
        val source = ImageReader.newInstance(w,h,PixelFormat.RGBA_8888,3)
        reader=source
        source.setOnImageAvailableListener({
            if (it === reader) {
                val next = it.acquireLatestImage()
                if (next != null) {
                    latest?.close()
                    latest=next
                    if (waiting) read()
                }
            }
        },handler)
        return source
    }
    /** Takes the newest frame as a bitmap, without the row padding. */
    private fun grab():Bitmap? {
        val image=latest ?: return null
        latest=null
        return image.use {
            val plane=it.planes[0]
            val width=plane.rowStride/plane.pixelStride
            val padded=Bitmap.createBitmap(width,it.height,Bitmap.Config.ARGB_8888)
            padded.copyPixelsFromBuffer(plane.buffer)
            val result=Bitmap.createBitmap(padded,0,0,it.width,it.height)
            if (result !== padded) padded.recycle()
            result
        }
    }
    private fun shrink(bitmap:Bitmap):Pair<IntArray,Int> {
        val h=bitmap.height*540/bitmap.width
        val small=Bitmap.createScaledBitmap(bitmap,540,h,true)
        val pixels=IntArray(540*h)
        small.getPixels(pixels,0,540,0,0,540,h)
        if (small !== bitmap) small.recycle()
        return pixels to h
    }
    private var retryFrame:Bitmap? = null
    private fun read() {
        try {
            val fallback = retryFrame
            retryFrame=null
            val bitmap=grab()?.also { fallback?.recycle() } ?: fallback ?: return
            waiting=false
            handler.removeCallbacks(timeout)
            if (bitmap.width >= bitmap.height) {
                bitmap.recycle()
                render("Use o modo retrato e tente novamente.")
                return
            }
            val (pixels,h)=shrink(bitmap)
            val bars = Appraisal.bars(pixels,h)
            if (manualRetry.waiting(SystemClock.elapsedRealtime(), bars.size == 3 && null !in bars)) {
                handler.postDelayed({ if (overlay != null) read() }, 180)
                // Keep the last frame as a fallback when projection stops delivering frames.
                retryFrame=bitmap
                return
            }
            measuredAngle=LevelArc.detect(pixels,h)
            val signature = Appraisal.signature(pixels,h,bars)
            val started = revision
            recognize(bitmap,bars) { reading,looksShadow ->
                if (started != revision) return@recognize
                if (reading?.ivs != null && !stillCurrent(signature)) {
                    render("A tela mudou. Toque para fechar e leia de novo.")
                    return@recognize
                }
                if (reading == null) render("Falha ao ler. Tente novamente.")
                else present(reading,looksShadow,save=false)
            }
        } catch (e:Exception) {
            waiting=false
            render("Imagem indisponível. Reinicie a captura.")
        }
    }
    override fun onDestroy() {
        if (::app.isInitialized) app.capturing=false
        arc.hide()
        retryFrame?.recycle()
        handler.removeCallbacksAndMessages(null)
        overlay?.let { if (it.isAttachedToWindow) wm.removeView(it) }
        overlay=null
        display?.release()
        display=null
        latest?.close()
        latest=null
        reader?.close()
        projection?.stop()
        ocr.close()
        super.onDestroy()
    }
}
