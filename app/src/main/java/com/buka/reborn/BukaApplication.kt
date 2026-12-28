package com.buka.reborn

import android.app.AlarmManager
import android.app.Application
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Looper
import android.os.Process
import android.os.SystemClock
import android.util.Log
import coil.ImageLoader
import coil.ImageLoaderFactory
import dagger.hilt.android.HiltAndroidApp
import java.io.File
import javax.inject.Inject
import kotlin.system.exitProcess

@HiltAndroidApp
class BukaApplication : Application(), ImageLoaderFactory {

    @Inject
    lateinit var imageLoader: ImageLoader

    /** AsyncImage resolves its loader here, so CDN images use the same restored BoringSSL stack. */
    override fun newImageLoader(): ImageLoader = imageLoader

    override fun onCreate() {
        super.onCreate()
        runCatching { installCrashGuard() }
            .onFailure { Log.e("BukaCrash", "installCrashGuard failed", it) }
    }

    /**
     * 全局异常兜底，保证 App 不因未捕获异常直接闪退：
     *  - 后台线程 / 协程：记录日志后吞掉，进程继续运行（该线程自身的任务丢弃即可）。
     *  - 主线程：记录日志 → 延迟拉起首页 → 结束当前进程，实现“无感重启”。
     *    1 分钟内连续崩溃超过 [MAX_RESTART_PER_MINUTE] 次时不再重启，避免崩溃循环。
     */
    private fun installCrashGuard() {
        val defaultHandler = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            val isMain = thread === Looper.getMainLooper().thread
            runCatching { Log.e("BukaCrash", "uncaught on ${thread.name} (main=$isMain)", error) }
            runCatching { writeCrashLog(error, thread.name, isMain) }
            if (!isMain) return@setDefaultUncaughtExceptionHandler

            val canRestart = runCatching { allowRestart() }.getOrDefault(false)
            if (canRestart) {
                runCatching { scheduleRestart() }
                runCatching { Process.killProcess(Process.myPid()) }
                exitProcess(10)
            } else {
                // 短时间内反复崩溃：不再重启，安静退出（不弹系统“已停止运行”弹窗）
                runCatching { defaultHandler?.let { /* 不交给系统默认处理器，避免闪退弹窗 */ } }
                runCatching { Process.killProcess(Process.myPid()) }
                exitProcess(0)
            }
        }
    }

    /** 用 AlarmManager 拉起首页再杀进程：进程被杀后闹钟仍会由系统重新拉起 App。 */
    private fun scheduleRestart() {
        val intent = Intent(this, MainActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
        }
        val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            PendingIntent.FLAG_ONE_SHOT or PendingIntent.FLAG_IMMUTABLE
        } else {
            PendingIntent.FLAG_ONE_SHOT
        }
        val pending = PendingIntent.getActivity(this, 0x42554B41, intent, flags)
        val alarm = getSystemService(Context.ALARM_SERVICE) as AlarmManager
        alarm.set(AlarmManager.ELAPSED_REALTIME, SystemClock.elapsedRealtime() + 300L, pending)
    }

    /** 简单限流：60 秒内最多重启 5 次。 */
    private fun allowRestart(): Boolean {
        val prefs = getSharedPreferences("buka_crash_guard", MODE_PRIVATE)
        val now = System.currentTimeMillis()
        val history = prefs.getString("restarts", "").orEmpty()
            .split(',')
            .mapNotNull { it.trim().toLongOrNull() }
            .filter { now - it < 60_000L }
            .toMutableList()
        val allowed = history.size < MAX_RESTART_PER_MINUTE
        if (allowed) history.add(now)
        prefs.edit().putString("restarts", history.joinToString(",")).apply()
        return allowed
    }

    private fun writeCrashLog(error: Throwable, threadName: String, isMain: Boolean) {
        val file = File(filesDir, "crash_last.txt")
        file.writeText(
            buildString {
                append("time=").append(System.currentTimeMillis()).append('\n')
                append("thread=").append(threadName).append(" main=").append(isMain).append('\n')
                append(Log.getStackTraceString(error))
            }.take(16_000),
        )
    }

    private companion object {
        const val MAX_RESTART_PER_MINUTE = 5
    }
}
