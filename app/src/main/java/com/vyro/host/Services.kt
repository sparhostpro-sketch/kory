package com.vyro.host

import android.app.*
import android.content.Intent
import android.os.IBinder
import android.webkit.MimeTypeMap
import com.chaquo.python.Python
import com.chaquo.python.android.AndroidPlatform
import java.io.File
import java.net.*
import kotlin.concurrent.thread

fun Service.notice(id: Int, text: String) {
  getSystemService(NotificationManager::class.java)
    .createNotificationChannel(NotificationChannel("run", "الخدمات النشطة", NotificationManager.IMPORTANCE_LOW))
  val open = PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
  val stop = PendingIntent.getService(this, id, Intent(this, javaClass).setAction("stop"), PendingIntent.FLAG_IMMUTABLE)
  startForeground(id, Notification.Builder(this, "run").setSmallIcon(android.R.drawable.ic_media_play)
    .setContentTitle("VYRO HOST").setContentText(text).setContentIntent(open)
    .addAction(Notification.Action.Builder(null, "إيقاف", stop).build()).build())
}

class BotService : Service() {
  private var started = false
  override fun onBind(i: Intent?): IBinder? = null
  override fun onStartCommand(i: Intent?, flags: Int, id: Int): Int {
    if (i == null || i.action == "stop") { stopSelf(); return START_NOT_STICKY }
    val dir = i.getStringExtra("dir") ?: return START_NOT_STICKY
    notice(1, "البوت يعمل: " + File(dir).name)
    if (!started) {
      started = true
      thread {
        if (!Python.isStarted()) Python.start(AndroidPlatform(this))
        Python.getInstance().getModule("runner").callAttr("run", dir, "main.py", "$dir/log.txt")
        stopSelf()
      }
    }
    return START_NOT_STICKY
  }
  override fun onDestroy() { android.os.Process.killProcess(android.os.Process.myPid()) }
}

class SiteService : Service() {
  private var server: ServerSocket? = null
  override fun onBind(i: Intent?): IBinder? = null
  override fun onStartCommand(i: Intent?, flags: Int, id: Int): Int {
    if (i == null || i.action == "stop") { stopSelf(); return START_NOT_STICKY }
    val root = File(i.getStringExtra("dir") ?: return START_NOT_STICKY).canonicalFile
    notice(2, "الموقع يعمل على المنفذ 8080: " + root.name)
    server?.close()
    try {
      val s = ServerSocket(8080, 50, InetAddress.getByName("127.0.0.1"))
      server = s
      thread { while (!s.isClosed) try { val c = s.accept(); thread { serve(c, root) } } catch (e: Exception) {} }
    } catch (e: Exception) {
      File(root, "log.txt").appendText("تعذر تشغيل الخادم: ${e.message}\n"); stopSelf()
    }
    return START_NOT_STICKY
  }
  private fun serve(c: Socket, root: File) {
    try {
      c.use {
        c.soTimeout = 5000
        val line = c.getInputStream().bufferedReader().readLine() ?: return
        val path = URLDecoder.decode(line.split(" ")[1].substringBefore("?"), "UTF-8")
        var f = File(root, path).canonicalFile
        if (f.isDirectory) f = File(f, "index.html")
        val ok = f.path.startsWith(root.path + "/") && f.isFile && f.name != "log.txt"
        val body = if (ok) f.readBytes() else "الصفحة غير موجودة".toByteArray()
        val type = if (ok) MimeTypeMap.getSingleton().getMimeTypeFromExtension(f.extension) ?: "application/octet-stream" else "text/plain"
        val out = c.getOutputStream()
        out.write("HTTP/1.1 ${if (ok) "200 OK" else "404 Not Found"}\r\nContent-Type: $type; charset=utf-8\r\nContent-Length: ${body.size}\r\nConnection: close\r\n\r\n".toByteArray())
        out.write(body)
      }
    } catch (e: Exception) { File(root, "log.txt").appendText("خطأ: ${e.message}\n") }
  }
  override fun onDestroy() { server?.close() }
}
