package com.gexenoff.tiktokdownloader

import android.app.DownloadManager
import android.content.Context
import android.net.Uri
import android.os.Bundle
import android.os.Environment
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

private val Pink = Color(0xFFE83E70)
private val Ink = Color(0xFF17171B)
private const val TIKWM_API = "https://www.tikwm.com/api/"

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { MaterialTheme(colorScheme = lightColorScheme(primary = Pink, secondary = Ink)) { DownloaderScreen() } }
    }
}

@Composable
private fun DownloaderScreen() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var link by remember { mutableStateOf("") }
    var batch by remember { mutableStateOf(false) }
    var audio by remember { mutableStateOf(false) }
    var quality by remember { mutableStateOf("1080") }
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf("Вставь ссылку на TikTok, чтобы начать") }
    var history by remember { mutableStateOf(loadHistory(context)) }
    var showHistory by remember { mutableStateOf(false) }

    fun startDownload(raw: String) {
        val urls = raw.lines().map { it.trim() }.filter { it.startsWith("http://") || it.startsWith("https://") }
        if (urls.isEmpty()) { message = "Вставь корректную ссылку на видео"; return }
        scope.launch {
            busy = true
            var completed = 0
            for (item in urls) {
                message = "Получаем ссылку на загрузку…"
                try {
                    val direct = withContext(Dispatchers.IO) { resolveTikTok(item, audio, quality) }
                    enqueueDownload(context, direct, audio)
                    history = (listOf(item) + history).distinct().take(30)
                    saveHistory(context, history)
                    completed++
                    message = "Ссылка обработана: $completed из ${urls.size}"
                } catch (e: Exception) {
                    message = "Не удалось загрузить: ${e.message ?: "ошибка сервиса"}"
                }
            }
            if (completed > 0) message = "Загрузка добавлена: $completed. Файл появится в папке Downloads."
            busy = false
        }
    }

    Scaffold(
        bottomBar = {
            NavigationBar {
                NavigationBarItem(selected = !showHistory, onClick = { showHistory = false }, icon = { Icon(Icons.Default.Home, null) }, label = { Text("Главная") })
                NavigationBarItem(selected = showHistory, onClick = { showHistory = true }, icon = { Icon(Icons.Default.History, null) }, label = { Text("История") })
            }
        }
    ) { padding ->
        Column(Modifier.fillMaxSize().background(Color(0xFFFAFAFA)).padding(padding).padding(horizontal = 18.dp)) {
            Row(Modifier.fillMaxWidth().padding(top = 18.dp, bottom = 22.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.Menu, contentDescription = null, tint = Ink, modifier = Modifier.size(30.dp))
                Spacer(Modifier.width(14.dp))
                Text("TikTok Загрузчик", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = Ink)
                Spacer(Modifier.weight(1f))
                Surface(color = Color(0xFFFFE4EC), shape = RoundedCornerShape(20.dp)) { Text("БЕСПЛАТНО", Modifier.padding(horizontal = 12.dp, vertical = 7.dp), color = Pink, fontWeight = FontWeight.Bold) }
            }
            if (showHistory) {
                Text("История загрузок", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(12.dp))
                if (history.isEmpty()) Text("Пока ничего не загружалось", color = Color.Gray)
                LazyColumn {
                    items(history) { item ->
                        ListItem(
                            headlineContent = { Text(item, maxLines = 2) },
                            leadingContent = { Icon(Icons.Default.PlayCircle, null, tint = Pink) },
                            trailingContent = { IconButton(onClick = { link = item; showHistory = false }) { Icon(Icons.Default.Refresh, "Повторить") } }
                        )
                        HorizontalDivider()
                    }
                }
            } else {
                OutlinedTextField(
                    value = link, onValueChange = { link = it }, modifier = Modifier.fillMaxWidth(),
                    placeholder = { Text("Вставь ссылку TikTok") },
                    trailingIcon = { if (link.isNotEmpty()) IconButton(onClick = { link = "" }) { Icon(Icons.Default.Close, "Очистить") } },
                    shape = RoundedCornerShape(18.dp), minLines = if (batch) 3 else 1,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri)
                )
                Spacer(Modifier.height(12.dp))
                Button(onClick = { startDownload(link) }, enabled = !busy, modifier = Modifier.fillMaxWidth().height(56.dp), shape = RoundedCornerShape(16.dp), colors = ButtonDefaults.buttonColors(containerColor = Pink)) {
                    if (busy) CircularProgressIndicator(color = Color.White, modifier = Modifier.size(22.dp), strokeWidth = 2.dp)
                    else { Icon(Icons.Default.Download, null); Spacer(Modifier.width(8.dp)); Text("Скачать", fontWeight = FontWeight.Bold) }
                }
                Spacer(Modifier.height(18.dp))
                Card(shape = RoundedCornerShape(20.dp), colors = CardDefaults.cardColors(containerColor = Color.White), elevation = CardDefaults.cardElevation(1.dp)) {
                    Column(Modifier.padding(16.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.HighQuality, null, tint = Pink)
                            Spacer(Modifier.width(8.dp))
                            Text("Качество видео", fontWeight = FontWeight.SemiBold)
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            listOf("1080", "720", "480").forEach { q ->
                                FilterChip(selected = quality == q, onClick = { quality = q }, label = { Text("${q}p") }, modifier = Modifier.padding(end = 6.dp))
                            }
                        }
                        HorizontalDivider(Modifier.padding(vertical = 8.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.MusicNote, null, tint = Pink)
                            Spacer(Modifier.width(8.dp))
                            Text("Скачать аудио", modifier = Modifier.weight(1f))
                            Switch(checked = audio, onCheckedChange = { audio = it })
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.LibraryAdd, null, tint = Pink)
                            Spacer(Modifier.width(8.dp))
                            Text("Пакетная загрузка", modifier = Modifier.weight(1f))
                            Switch(checked = batch, onCheckedChange = { batch = it; link = "" })
                        }
                    }
                }
                Spacer(Modifier.height(14.dp))
                Card(shape = RoundedCornerShape(16.dp), colors = CardDefaults.cardColors(containerColor = Color.White)) {
                    Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Info, null, tint = Pink)
                        Spacer(Modifier.width(10.dp))
                        Text(message, color = Color.DarkGray)
                    }
                }
                Spacer(Modifier.height(12.dp))
                Text("Поддерживаются публичные ссылки TikTok. Скачивай только контент, который разрешено сохранять.", color = Color.Gray, style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

/*
 * TikWM expects a form-encoded POST, not the JSON body used by the old
 * cobalt integration. Short vt.tiktok.com links are accepted by the resolver.
 */
private fun resolveTikTok(url: String, audio: Boolean, quality: String): String {
    val hd = if (quality == "480") "0" else "1"
    val form = "url=${URLEncoder.encode(url, "UTF-8")}&hd=$hd&web=1&count=12&cursor=0"
    val connection = (URL(TIKWM_API).openConnection() as HttpURLConnection).apply {
        requestMethod = "POST"
        connectTimeout = 20000
        readTimeout = 45000
        doOutput = true
        setRequestProperty("Content-Type", "application/x-www-form-urlencoded; charset=UTF-8")
        setRequestProperty("Accept", "application/json, text/plain, */*")
        setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android 13) AppleWebKit/537.36 Chrome/120.0 Mobile Safari/537.36")
        setRequestProperty("Referer", "https://www.tikwm.com/")
    }
    try {
        connection.outputStream.use { it.write(form.toByteArray(Charsets.UTF_8)) }
        val code = connection.responseCode
        val stream = if (code in 200..299) connection.inputStream else connection.errorStream
        val response = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
        if (code !in 200..299) throw IllegalStateException("TikWM HTTP $code")
        val json = try { JSONObject(response) } catch (_: Exception) {
            throw IllegalStateException("Сервис вернул непонятный ответ")
        }
        if (json.optInt("code", -1) != 0) {
            val reason = json.optString("msg").ifBlank { "сервис не смог обработать эту ссылку" }
            throw IllegalStateException(reason)
        }
        val data = json.optJSONObject("data") ?: throw IllegalStateException("В ответе нет данных видео")
        val direct = if (audio) {
            data.optString("music")
        } else {
            val hdUrl = data.optString("hdplay")
            val normalUrl = data.optString("play")
            if (quality == "480") normalUrl.ifBlank { hdUrl } else hdUrl.ifBlank { normalUrl }
        }
        if (direct.isBlank() || direct == "null") {
            throw IllegalStateException(if (audio) "Не удалось получить аудиодорожку" else "Ссылка на видео не найдена")
        }
        return if (direct.startsWith("/")) "https://www.tikwm.com$direct" else direct
    } finally {
        connection.disconnect()
    }
}

private fun enqueueDownload(context: Context, url: String, audio: Boolean) {
    val name = "TikTok_${System.currentTimeMillis()}.${if (audio) "mp3" else "mp4"}"
    val request = DownloadManager.Request(Uri.parse(url))
        .setTitle(name)
        .setDescription("Загрузка через TikTok Загрузчик")
        .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
        .setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, name)
        .setAllowedOverMetered(true)
        .setAllowedOverRoaming(false)
        .addRequestHeader("Referer", "https://www.tikwm.com/")
        .addRequestHeader("User-Agent", "Mozilla/5.0 (Linux; Android 13) AppleWebKit/537.36 Chrome/120.0 Mobile Safari/537.36")
    val manager = context.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
    manager.enqueue(request)
}

private fun loadHistory(context: Context): List<String> =
    context.getSharedPreferences("downloads", Context.MODE_PRIVATE).getString("history", "")!!
        .split("\n").filter { it.isNotBlank() }

private fun saveHistory(context: Context, values: List<String>) {
    context.getSharedPreferences("downloads", Context.MODE_PRIVATE).edit().putString("history", values.joinToString("\n")).apply()
}
