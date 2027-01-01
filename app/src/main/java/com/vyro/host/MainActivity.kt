package com.vyro.host

import android.app.ActivityManager
import android.content.Intent
import android.net.Uri
import android.os.*
import android.provider.OpenableColumns
import androidx.activity.ComponentActivity
import androidx.activity.compose.*
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.*
import kotlinx.coroutines.delay
import java.io.File

class MainActivity : ComponentActivity() {
  override fun onCreate(b: Bundle?) {
    super.onCreate(b)
    if (Build.VERSION.SDK_INT >= 33) requestPermissions(arrayOf("android.permission.POST_NOTIFICATIONS"), 1)
    setContent {
      MaterialTheme(darkColorScheme(primary = Color(0xFF8B5CF6), secondary = Color(0xFF3B82F6), background = Color.Black, surface = Color(0xFF121026))) {
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
          Surface(Modifier.fillMaxSize()) { App() }
        }
      }
    }
  }

  private fun running(c: Class<*>) = (getSystemService(ACTIVITY_SERVICE) as ActivityManager)
    .getRunningServices(50).any { it.service.className == c.name }

  @Composable
  fun App() {
    var project by remember { mutableStateOf<File?>(null) }
    var file by remember { mutableStateOf<File?>(null) }
    var text by remember { mutableStateOf("") }
    var name by remember { mutableStateOf("") }
    var confirm by remember { mutableStateOf(false) }
    var tick by remember { mutableStateOf(0) }
    LaunchedEffect(Unit) { while (true) { delay(1000); tick++ } }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { u: Uri? ->
      val dir = project
      if (u != null && dir != null) {
        val n = contentResolver.query(u, null, null, null, null)?.use {
          if (it.moveToFirst()) it.getString(it.getColumnIndexOrThrow(OpenableColumns.DISPLAY_NAME)) else null
        } ?: "file"
        contentResolver.openInputStream(u)?.use { i -> File(dir, File(n).name).outputStream().use { i.copyTo(it) } }
        tick++
      }
    }
    BackHandler(project != null) { if (file != null) file = null else { project = null; confirm = false } }
    val prefs = getSharedPreferences("run", MODE_PRIVATE)

    Column(Modifier.fillMaxSize().systemBarsPadding().imePadding().verticalScroll(rememberScrollState()).padding(16.dp),
      verticalArrangement = Arrangement.spacedBy(8.dp)) {
      key(tick) {
        val dir = project
        val open = file
        if (open != null) {
          Text(open.name, style = MaterialTheme.typography.titleLarge)
          Button(onClick = { open.writeText(text); file = null }) { Text("حفظ") }
          OutlinedTextField(text, { text = it }, Modifier.fillMaxWidth(), textStyle = TextStyle(textDirection = TextDirection.Ltr))
        } else if (dir == null) {
          Text("VYRO HOST", style = MaterialTheme.typography.headlineMedium, color = MaterialTheme.colorScheme.primary)
          Text("المساحة الفارغة: ${filesDir.usableSpace / 1048576} ميجابايت")
          OutlinedTextField(name, { name = it }, Modifier.fillMaxWidth(), label = { Text("اسم المشروع الجديد") })
          listOf("bots" to "البوتات", "sites" to "المواقع").forEach { (kind, title) ->
            val root = File(filesDir, kind).apply { mkdirs() }
            val list = root.listFiles()?.filter { it.isDirectory } ?: emptyList()
            Text("$title (${list.size})", style = MaterialTheme.typography.titleLarge)
            Button(onClick = {
              val d = File(root, File(name.trim()).name)
              if (name.isNotBlank() && !d.exists()) {
                d.mkdirs()
                if (kind == "bots") File(d, "main.py").writeText("print(\"أهلا من VYRO\")\n")
                else File(d, "index.html").writeText("<h1 dir=\"rtl\">أهلا من VYRO</h1>\n")
                name = ""; project = d
              }
            }) { Text(if (kind == "bots") "إضافة بوت" else "إضافة موقع") }
            list.forEach { p -> OutlinedButton({ project = p }, Modifier.fillMaxWidth()) { Text(p.name) } }
          }
        } else {
          val bot = dir.parentFile?.name == "bots"
          val cls: Class<*> = if (bot) BotService::class.java else SiteService::class.java
          val key = if (bot) "bot" else "site"
          val active = running(cls)
          val mine = active && prefs.getString(key, "") == dir.name
          Text(dir.name, style = MaterialTheme.typography.headlineSmall)
          Text(if (mine) "● يعمل الآن" else if (active) "○ متوقف (مشروع آخر يعمل، أوقفه أولاً)" else "○ متوقف")
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(enabled = !active, onClick = {
              prefs.edit().putString(key, dir.name).apply()
              startForegroundService(Intent(this@MainActivity, cls).putExtra("dir", dir.path))
            }) { Text("تشغيل") }
            Button(enabled = mine, onClick = { stopService(Intent(this@MainActivity, cls)) }) { Text("إيقاف") }
            if (!bot && mine) TextButton({ startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("http://127.0.0.1:8080/"))) }) { Text("فتح الموقع") }
          }
          OutlinedTextField(name, { name = it }, Modifier.fillMaxWidth(), label = { Text("اسم ملف جديد") })
          Row {
            TextButton({ if (name.isNotBlank()) { File(dir, File(name.trim()).name).createNewFile(); name = "" } }) { Text("إنشاء ملف") }
            TextButton({ pick.launch("*/*") }) { Text("رفع من الهاتف") }
          }
          dir.listFiles()?.filter { it.isFile && it.name != "log.txt" }?.forEach { f ->
            Row {
              OutlinedButton({ if (f.length() < 200000) { text = f.readText(); file = f } }, Modifier.weight(1f)) { Text(f.name) }
              TextButton({ f.delete(); tick++ }) { Text("حذف") }
            }
          }
          val log = File(dir, "log.txt")
          Text("سجل الأوامر", style = MaterialTheme.typography.titleMedium)
          TextButton({ log.delete(); tick++ }) { Text("مسح السجل") }
          Text(if (log.exists()) log.readText().takeLast(3000) else "لا توجد رسائل", style = TextStyle(textDirection = TextDirection.Content))
          TextButton({ if (!confirm) confirm = true else { dir.deleteRecursively(); project = null; confirm = false } }, enabled = !mine) {
            Text(if (confirm) "اضغط مرة أخرى لتأكيد الحذف" else "حذف المشروع")
          }
        }
      }
    }
  }
}
