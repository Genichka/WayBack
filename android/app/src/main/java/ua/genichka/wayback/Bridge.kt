package ua.genichka.wayback

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Environment
import android.os.PowerManager
import android.provider.Settings
import android.provider.MediaStore
import android.view.WindowManager
import android.webkit.JavascriptInterface

/** Обʼєкт window.WayBackNative у веб-частині. Викликається не з UI-потоку. */
class Bridge(private val act: MainActivity) {

    /** Веб повідомляє, що змінилось: точки, ціль, шар, поточний трек. */
    @JavascriptInterface
    fun sync(json: String) = WebState.update(json)

    /** Треки з машини й паркування, які веб ще не забрав. */
    @JavascriptInterface
    fun pending(): String = TripStore.pendingJson()

    @JavascriptInterface
    fun ack(json: String) = TripStore.ack(json)

    @JavascriptInterface
    fun tileBytes(): String = TileStore.sizeBytes().toString()

    @JavascriptInterface
    fun clearTiles() = TileStore.clear()

    @JavascriptInterface
    fun carRecording(): Boolean = TripStore.isRecording

    /** Запис сліду з телефона у фоні: GPS пише Android, навіть коли екран вимкнено. */
    @JavascriptInterface
    fun recStart(id: String, minStep: Double, maxAcc: Double): Boolean = PhoneTrack.start(act, id, minStep, maxAcc)

    @JavascriptInterface
    fun recStop() = PhoneTrack.stop(act)

    /** Чи ввімкнений GPS на телефоні. */
    @JavascriptInterface
    fun gpsOn(): Boolean = LocationHub.gpsOn(act)

    @JavascriptInterface
    fun openGpsSettings() {
        act.runOnUiThread {
            try { act.startActivity(Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS)) } catch (e: Exception) { /* */ }
        }
    }

    /** true — система не обмежує WayBack у фоні (оптимізацію батареї вимкнено). */
    @JavascriptInterface
    fun batteryFree(): Boolean = try {
        (act.getSystemService(Context.POWER_SERVICE) as PowerManager).isIgnoringBatteryOptimizations(act.packageName)
    } catch (e: Exception) { true }

    /** Попросити систему не обмежувати WayBack у фоні; не вийшло — відкрити налаштування додатка. */
    @JavascriptInterface
    fun openBatterySettings() {
        act.runOnUiThread {
            val pkg = Uri.parse("package:" + act.packageName)
            val tries = listOf(
                Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, pkg),
                Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS),
                Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, pkg),
            )
            for (i in tries) {
                try { act.startActivity(i); break } catch (e: Exception) { /* наступний */ }
            }
        }
    }

    /** Точки треку [id] починаючи з номера [from]: {"id","n","rec","pts":[[lat,lon,t,acc,alt],…]} */
    @JavascriptInterface
    fun recPts(id: String, from: Int): String = PhoneTrack.json(id, from)

    @JavascriptInterface
    fun keepScreen(on: Boolean) {
        act.runOnUiThread {
            if (on) act.window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            else act.window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
    }

    /** Експорт GPX/JSON у «Завантаження/WayBack». */
    @JavascriptInterface
    fun saveFile(name: String, text: String, mime: String): Boolean = try {
        val values = ContentValues().apply {
            put(MediaStore.Downloads.DISPLAY_NAME, name)
            put(MediaStore.Downloads.MIME_TYPE, mime.ifBlank { "application/octet-stream" })
            put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/WayBack")
        }
        val r = act.contentResolver
        val uri = r.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
        if (uri == null) false
        else {
            r.openOutputStream(uri)?.use { it.write(text.toByteArray(Charsets.UTF_8)) }
            true
        }
    } catch (e: Exception) {
        false
    }

    /** «Вийти з WayBack» у меню: закрити додаток і прибрати його зі списку нещодавніх. */
    @JavascriptInterface
    fun exit() {
        act.runOnUiThread { act.finishAndRemoveTask() }
    }

    @JavascriptInterface
    fun share(title: String, text: String) {
        act.runOnUiThread {
            val send = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_SUBJECT, title)
                putExtra(Intent.EXTRA_TEXT, text)
            }
            try { act.startActivity(Intent.createChooser(send, title)) } catch (e: Exception) { /* */ }
        }
    }
}
