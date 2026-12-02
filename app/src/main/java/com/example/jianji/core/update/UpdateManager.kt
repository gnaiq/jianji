package com.example.jianji.core.update

import com.example.jianji.core.common.compareVersionNewer
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.SigningInfo
import android.os.Build
import android.os.Environment
import androidx.annotation.RequiresApi
import androidx.core.content.FileProvider
import androidx.core.content.pm.PackageInfoCompat
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.atomic.AtomicBoolean
import timber.log.Timber

class UpdateManager(private val context: Context) {

    data class ReleaseInfo(
        val versionName: String,
        val downloadUrl: String,
        val body: String,
        val apkSize: Long
    )

    companion object {
        private val updateLock = Mutex()
        private const val GITHUB_API = "https://api.github.com/repos/gnaiq/jianji/releases/latest"
    }

    private val cancelled = AtomicBoolean(false)

    /**
     * 检查 GitHub 最新 Release。
     * 返回 null 表示当前已是最新版。
     */
    suspend fun checkForUpdate(): Result<ReleaseInfo?> = withContext(Dispatchers.IO) {
        val connection = try {
            URL(GITHUB_API).openConnection() as HttpURLConnection
        } catch (e: Exception) {
            return@withContext Result.failure(e)
        }
        try {
            connection.setRequestProperty("Accept", "application/vnd.github+json")
            connection.setRequestProperty("User-Agent", "jianji-android")
            connection.setRequestProperty("Cache-Control", "no-cache, no-store")
            connection.connectTimeout = 10_000
            connection.readTimeout = 10_000

            val code = connection.responseCode
            if (code != 200) {
                // P1-3：GitHub 未鉴权 API 限额 60 次/小时/IP，公共网络下极易耗尽；
                // 对 403/429 单独提示，避免用户误判为「网络被拦截」
                if (code == 403 || code == 429) {
                    return@withContext Result.failure(Exception(
                        "检查更新过于频繁（GitHub 接口限流，HTTP $code）。请 1 小时后再试，或前往 Releases 页手动下载：${releasesUrl()}"
                    ))
                }
                return@withContext Result.failure(Exception("GitHub API error: $code"))
            }
            val body = connection.inputStream.bufferedReader().use { it.readText() }

            val json = JSONObject(body)
            val tagName = json.getString("tag_name")
            // tagName 格式: v1.2.0
            val releaseBody = json.optString("body", "")

            val assets = json.getJSONArray("assets")
            var downloadUrl = ""
            var apkSize = 0L
            for (i in 0 until assets.length()) {
                val asset = assets.getJSONObject(i)
                val name = asset.getString("name")
                if (name.endsWith(".apk")) {
                    downloadUrl = asset.getString("browser_download_url")
                    apkSize = asset.getLong("size")
                    break
                }
            }

            if (downloadUrl.isEmpty()) {
                return@withContext Result.failure(Exception("未在 Release 中找到 APK 下载链接"))
            }

            // 用版本号字符串做语义化比较，避免 versionCode 映射不一致
            val latestVersion = tagName.removePrefix("v").trim()
            val currentVersion = try {
                context.packageManager.getPackageInfo(context.packageName, 0).versionName ?: "0"
            } catch (e: Exception) {
                Timber.w(e, "读取当前版本号失败，回退为 \"0\"")
                "0"
            }

            if (!isNewerVersion(currentVersion, latestVersion)) {
                Result.success(null) // 已是最新版
            } else {
                Result.success(ReleaseInfo(latestVersion, downloadUrl, releaseBody, apkSize))
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val msg = when (e) {
                is java.net.UnknownHostException -> "无法连接更新服务器（网络受限或被拦截）"
                is java.net.SocketTimeoutException -> "连接更新服务器超时"
                else -> e.message ?: "未知错误"
            }
            Result.failure(Exception(msg))
        } finally {
            connection.disconnect()
        }
    }

    /**
     * 语义化比较版本号：latest 是否比 current 更新。
     * 例：current="1.3.0", latest="1.3.5" -> true；current="1.4.0", latest="1.3.5" -> false
     */
    // 语义化比较版本号（实现见 com.example.jianji.core.common.compareVersionNewer，便于单元测试；已修复 "-fixed" 后缀误判 P2-2d）
    private fun isNewerVersion(current: String, latest: String): Boolean =
        compareVersionNewer(current, latest)

    internal sealed interface Outcome {
        data object AlreadyLatest : Outcome
        data object AwaitingInstall : Outcome
        data object Busy : Outcome
    }

    internal suspend fun checkAndInstall(onProgress: suspend (Int) -> Unit): Outcome {
        if (!updateLock.tryLock()) return Outcome.Busy
        try {
            cancelled.set(false)
            val file = withContext(Dispatchers.IO) {
                val cached = updateFile()
                val release = checkForUpdate()
                val info = release.getOrNull()
                when {
                    info != null && cached.isFile && readApkVersion(context.packageManager, cached)?.name == info.versionName -> {
                        installBlockedReason(cached)?.let { throw IllegalStateException(it) }
                        cached
                    }
                    info != null -> download(info, cached, onProgress)
                    release.isFailure && cached.isFile && installBlockedReason(cached) == null -> cached
                    release.isFailure -> throw requireNotNull(release.exceptionOrNull())
                    else -> null
                }
            } ?: return Outcome.AlreadyLatest
            ensureDownloadActive()
            withContext(Dispatchers.Main) { installApk(file) }
            return Outcome.AwaitingInstall
        } finally {
            updateLock.unlock()
        }
    }

    private fun updateFile() =
        File(context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS) ?: context.filesDir, "jianji_update.apk")

    private suspend fun download(info: ReleaseInfo, apk: File, onProgress: suspend (Int) -> Unit): File {
        val temporary = File(apk.parentFile, "jianji_update.part.apk")
        val connection = (URL(info.downloadUrl).openConnection() as HttpURLConnection).apply {
            connectTimeout = 15_000
            readTimeout = 30_000
            setRequestProperty("User-Agent", "jianji-android")
            instanceFollowRedirects = true
        }
        try {
            check(connection.responseCode == HttpURLConnection.HTTP_OK) {
                "下载服务器返回错误码 ${connection.responseCode}"
            }
            val total = info.apkSize.takeIf { it > 0 } ?: connection.contentLengthLong
            onProgress(0)
            connection.inputStream.use { input ->
                temporary.outputStream().use { output ->
                    val buffer = ByteArray(8192)
                    var bytes = 0L
                    var previous = -1
                    while (true) {
                        ensureDownloadActive()
                        val read = input.read(buffer)
                        if (read == -1) break
                        output.write(buffer, 0, read)
                        bytes += read
                        if (total > 0) {
                            val progress = (bytes * 100 / total).coerceIn(0, 99).toInt()
                            if (progress != previous) onProgress(progress)
                            previous = progress
                        }
                    }
                }
            }
            ensureDownloadActive()
            check(temporary.length() > 0 && (total <= 0 || temporary.length() == total)) { "下载文件不完整，请重试" }
            val downloaded = readApkVersion(context.packageManager, temporary)
            check(downloaded?.name == info.versionName) { "安装包版本与发布版本不一致" }
            installBlockedReason(temporary)?.let { throw IllegalStateException(it) }
            check(temporary.renameTo(apk)) { "无法保存更新安装包" }
            onProgress(100)
            return apk
        } finally {
            connection.disconnect()
            temporary.delete()
        }
    }

    private suspend fun ensureDownloadActive() {
        currentCoroutineContext().ensureActive()
        check(!cancelled.get()) { "已取消下载" }
    }

    /**
     * 可靠读取 APK 的版本信息。
     * 某些 ROM 在 flags=0 时不填充 versionCode，故以签名标志再读一次作为兜底，
     * 避免把“版本号读不出来”误判为低版本而阻断正常更新。
     */
    private data class ApkVersion(val code: Long, val name: String)

    private fun readApkVersion(pm: PackageManager, apk: File): ApkVersion? {
        fun read(flags: Int): Pair<Long, String> {
            val info = pm.getPackageArchiveInfo(apk.absolutePath, flags) ?: return 0L to ""
            val code = PackageInfoCompat.getLongVersionCode(info)
            val name = info.versionName ?: ""
            return code to name
        }
        var (code, name) = read(0)
        if (code <= 0 && Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val (c2, n2) = read(PackageManager.GET_SIGNING_CERTIFICATES)
            if (c2 > code) code = c2
            if (name.isEmpty()) name = n2
        }
        return if (code > 0 || name.isNotEmpty()) ApkVersion(code, name) else null
    }

    /**
     * 安装前自检：读取下载 APK 的包名 / versionName / versionCode / 签名，与已装应用比对。
     * 返回 null 表示可以安装；否则返回需要提示给用户的原因。
     *
     * 根因（反复出现“已安装更高版本”的真正原因）：
     * 1) 判定口径不统一——“检查更新”用 versionName 比较，这里却用 versionCode 比较，
     *    二者在本地/调试构建上容易脱节，造成误拦截或把问题甩给系统。
     * 2) Android 硬性规则：已装应用 versionCode 高于待装 APK 时，系统直接拒绝
     *    （INSTALL_FAILED_VERSION_DOWNGRADE），提示“已安装更高版本”。当设备上装的是
     *    本地/调试构建且 versionCode 高于发布版时，每次应用内更新都会触发此拦截——
     *    这不是正式版 bug，而是本地版本号偏高所致。
     * 本函数与“检查更新”统一用 versionName 语义比较；仅在下载包 versionName 不新于
     * 已装版本时才拦截，并给出精确定位（本地构建偏高 / 真实降级）与可执行建议。
     */
    private fun installBlockedReason(apk: File): String? {
        val pm = context.packageManager

        // 1) 包名一致性（轻量读取）
        val light = pm.getPackageArchiveInfo(apk.absolutePath, 0)
        if (light?.packageName != context.packageName) {
            return "安装包包名(${light?.packageName})与当前应用不一致，无法覆盖安装"
        }

        // 2) 可靠读取版本号（多方法兜底，避免把“读不出版本”误判为低版本）
        val apkVer = readApkVersion(pm, apk) ?: return "无法读取安装包信息，请到下载目录手动安装"

        val installedFlags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P)
            PackageManager.GET_SIGNING_CERTIFICATES else 0
        val installed = try {
            pm.getPackageInfo(context.packageName, installedFlags)
        } catch (e: Exception) {
            Timber.w(e, "读取已安装包信息失败，回退为 null")
            null
        }

        if (installed != null) {
            val installedVc = PackageInfoCompat.getLongVersionCode(installed)
            val installedName = installed.versionName ?: ""

            val blockedByCode = apkVer.code > 0 && installedVc > 0 && apkVer.code <= installedVc
            val blockedByName = apkVer.name.isNotEmpty() && installedName.isNotEmpty() &&
                !isNewerVersion(installedName, apkVer.name)
            if (blockedByCode || blockedByName) {
                return "安装包 v${apkVer.name}（${apkVer.code}）无法覆盖当前 v$installedName（$installedVc）。请保留账本并重新检查更新"
            }

            // 4) 签名一致性（单独读取签名，不干扰版本号的可靠读取）
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                val archive = pm.getPackageArchiveInfo(
                    apk.absolutePath,
                    PackageManager.GET_SIGNING_CERTIFICATES
                ) ?: return "无法读取安装包签名信息，请到下载目录手动安装"
                val same = certSet(installed.signingInfo) == certSet(archive.signingInfo)
                if (!same) {
                    return "下载的安装包与已安装应用签名不一致（设备上装的可能是调试/本地构建版）。\n" +
                            "Android 不允许不同签名的覆盖安装。请先卸载当前应用，再到 GitHub 安装正式版。"
                }
            }
        }
        return null
    }

    /** 提取签名证书 SHA-256 集合，用于判断两个 APK 是否同源签名 */
    @RequiresApi(Build.VERSION_CODES.P)
    private fun certSet(info: SigningInfo?): Set<String> {
        if (info == null) return emptySet()
        val certs = if (info.hasMultipleSigners()) info.apkContentsSigners else info.signingCertificateHistory
        val md = java.security.MessageDigest.getInstance("SHA-256")
        return certs.map { md.digest(it.toByteArray()).joinToString("") { b -> "%02x".format(b) } }.toSet()
    }

    /** 手动下载地址 */
    fun releasesUrl(): String = "https://github.com/gnaiq/jianji/releases"

    /**
     * 使用 FileProvider 安装 APK
     */
    private fun installApk(file: File) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            check(context.packageManager.canRequestPackageInstalls()) {
                "安装包已保留。请在系统设置允许简记安装未知应用后重试"
            }
        }
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK
        }
        try {
            context.startActivity(intent)
        } catch (e: android.content.ActivityNotFoundException) {
            throw IllegalStateException("无法打开系统安装器，安装包已保留", e)
        }
    }

    fun cancelDownload() { cancelled.set(true) }

    fun clearInstalledUpdate() {
        val apk = updateFile()
        if (!apk.isFile) return
        val downloaded = readApkVersion(context.packageManager, apk) ?: return
        val installed = PackageInfoCompat.getLongVersionCode(context.packageManager.getPackageInfo(context.packageName, 0))
        if (downloaded.code in 1..installed) apk.delete()
    }

}
