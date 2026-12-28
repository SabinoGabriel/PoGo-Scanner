package br.local.pogoscan

import android.app.*
import android.app.job.*
import android.content.Context
import android.content.Intent
import android.os.Handler
import android.os.Looper
import android.util.AtomicFile
import java.io.ByteArrayOutputStream
import java.io.File
import java.net.URL
import java.util.concurrent.Executors
import javax.net.ssl.HttpsURLConnection

private const val DAY = 86_400_000L
private const val JOB = 3107

class Updates(private val ctx: Context) {
    private val prefs = ctx.getSharedPreferences("updates", Context.MODE_PRIVATE)
    private val disk = AtomicFile(File(ctx.filesDir, "catalog-v1"))
    private val main = Handler(Looper.getMainLooper())
    private val io = Executors.newSingleThreadExecutor()
    val installed = ctx.packageManager.getPackageInfo(ctx.packageName, 0)
    private val bundled = Catalog.bundled { ctx.assets.open(it).bufferedReader().use { r -> r.readText() } }
    private fun cached(): Catalog? = runCatching {
        disk.openRead().use { input ->
            require(input.available() <= Catalog.LIMIT + 129)
            Catalog.restore(input.readBytes()).also {
                require(it.dex.byId.keys.containsAll(bundled.dex.byId.keys))
            }
        }
    }.getOrNull()

    @Volatile var catalog = cached() ?: bundled
        private set
    @Volatile var calc = Calc(catalog.dex)
        private set
    val checked get() = prefs.getLong("checked", 0L)
    val release get() = prefs.getString("release", null)?.let { Release.newer(it, installed.longVersionCode) }
    val automatic get() = prefs.getBoolean("auto", false)
    val status get() = prefs.getString("status", null)
    var busy = false
        private set
    private val listeners = mutableSetOf<() -> Unit>()
    fun listen(listener: () -> Unit) { listeners.add(listener); listener() }
    fun remove(listener: () -> Unit) { listeners.remove(listener) }
    private fun refresh() = listeners.toList().forEach { it() }

    fun schedule(enabled: Boolean) {
        val jobs = ctx.getSystemService(JobScheduler::class.java)
        if (!enabled) jobs.cancel(JOB)
        else if (jobs.getPendingJob(JOB) == null) {
            val info = JobInfo.Builder(JOB, android.content.ComponentName(ctx, UpdateJob::class.java))
                .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY).setPeriodic(DAY).setPersisted(true).build()
            jobs.schedule(info)
        }
        prefs.edit().putBoolean("auto", enabled).apply()
        refresh()
        if (enabled) check(false)
    }

    // Only requests fixed public paths. No identifiers, screenshots or collection data.
    private fun get(path: String, limit: Int = 512): ByteArray {
        val conn = URL("$RAW/$path").openConnection() as HttpsURLConnection
        try {
            conn.instanceFollowRedirects = false
            conn.useCaches = false
            conn.connectTimeout = 12000
            conn.readTimeout = 18000
            require(conn.responseCode == 200 && conn.contentLengthLong <= limit)
            return conn.inputStream.use { input ->
                val out = ByteArrayOutputStream()
                val buffer = ByteArray(8192)
                while (true) {
                    val n = input.read(buffer)
                    if (n < 0) break
                    require(out.size() + n <= limit)
                    out.write(buffer, 0, n)
                }
                out.toByteArray()
            }
        } finally { conn.disconnect() }
    }

    private fun save(next: Catalog) {
        val out = disk.startWrite()
        try {
            out.write(next.persist())
            disk.finishWrite(out)
        } catch (e: Exception) {
            disk.failWrite(out)
            throw e
        }
    }

    /** Called on the main thread. One download at a time, even when a job coincides with a tap. */
    fun check(manual: Boolean, done: () -> Unit = {}) {
        val now = System.currentTimeMillis()
        val elapsed = now - prefs.getLong("attempt", 0L)
        if (busy || !manual && (!automatic || elapsed in 0 until DAY)) { main.post { done() }; return }
        busy = true
        prefs.edit().putLong("attempt", now).apply()
        refresh()
        io.execute {
            val version = runCatching {
                Release.newer(get("main/android/versao.txt").decodeToString(), installed.longVersionCode)
            }
            val current = catalog
            val result = runCatching {
                val index = get("catalogo/indice.txt").decodeToString()
                Catalog.fetch(index, current.hash, current.time) {
                    get("catalogo/catalogo.dat", Catalog.LIMIT)
                }?.also {
                    require(it.dex.byId.keys.containsAll(current.dex.byId.keys))
                    require(it.dex.moves.keys.containsAll(current.dex.moves.keys))
                    save(it)
                }
            }
            main.post {
                val next = result.getOrNull()
                if (next != null) {
                    calc = Calc(next.dex, calc.minScore)
                    catalog = next
                }
                val message = when {
                    result.isFailure -> "Não foi possível validar ou baixar os dados. O catálogo atual foi mantido."
                    next != null -> "Catálogo atualizado. Reabra os times para ver os novos resultados."
                    else -> "Seu catálogo está atualizado."
                } + if (version.isFailure) " Não foi possível consultar a versão do aplicativo." else ""
                val edit = prefs.edit().putString("status", message)
                if (result.isSuccess) edit.putLong("checked", System.currentTimeMillis())
                if (version.isSuccess) edit.putString("release", version.getOrNull()?.toString())
                edit.apply()
                busy = false
                refresh()
                done()
                version.getOrNull()?.let { runCatching { notifyRelease(it) } }
            }
        }
    }

    private fun notifyRelease(r: Release) {
        val nm = ctx.getSystemService(NotificationManager::class.java)
        if (!nm.areNotificationsEnabled() || prefs.getLong("notified", 0) >= r.code) return
        nm.createNotificationChannel(NotificationChannel("updates", "Novas versões", NotificationManager.IMPORTANCE_DEFAULT))
        val open = PendingIntent.getActivity(ctx, JOB, Intent(ctx, UpdatesActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        nm.notify(JOB, Notification.Builder(ctx, "updates").setSmallIcon(R.drawable.mark)
            .setContentTitle("IV de Bolso ${r.name} disponível")
            .setContentText("Toque para ver a atualização e as instruções de backup.")
            .setContentIntent(open).setAutoCancel(true).build())
        prefs.edit().putLong("notified", r.code).apply()
    }
}

class UpdateJob : JobService() {
    private var active: JobParameters? = null
    override fun onStartJob(params: JobParameters): Boolean {
        active = params
        App.get(this).updates.check(false) {
            if (active === params) { active = null; jobFinished(params, false) }
        }
        return active != null
    }
    override fun onStopJob(params: JobParameters): Boolean { active = null; return false }
}
