package com.minhtu.mysisterapp.ui

import android.content.Intent
import android.content.res.ColorStateList
import android.net.Uri
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.widget.FrameLayout
import android.widget.GridLayout
import android.widget.ImageButton
import android.widget.ProgressBar
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import com.google.android.material.button.MaterialButton
import com.google.android.material.card.MaterialCardView
import com.minhtu.mysisterapp.BuildConfig
import com.minhtu.mysisterapp.R
import com.minhtu.mysisterapp.storage.StoragePieChartView
import com.minhtu.mysisterapp.storage.StorageStatsHelper
import com.minhtu.mysisterapp.theme.AppTheme
import com.minhtu.mysisterapp.theme.ThemeManager
import com.minhtu.mysisterapp.theme.ThemePatternDrawable
import com.minhtu.mysisterapp.update.AppReleaseInfo
import com.minhtu.mysisterapp.update.AppUpdateChecker
import com.minhtu.mysisterapp.update.UpdateCheckResult

class SettingsActivity : AppCompatActivity() {

    companion object {
        private const val STATE_PENDING_APK_PATH = "state_pending_apk_path"
        private const val STATE_PENDING_APK_VERSION = "state_pending_apk_version"
    }

    private lateinit var tvUpdateStatus: TextView
    private lateinit var progressUpdate: ProgressBar
    private lateinit var btnCheckUpdate: MaterialButton
    private lateinit var tvStorageTotal: TextView
    private lateinit var tvStorageImages: TextView
    private lateinit var tvStorageOther: TextView
    private lateinit var storagePieChart: StoragePieChartView
    private lateinit var gridThemeOptions: GridLayout
    private lateinit var activeTheme: AppTheme

    private var pendingInstallApkPath: String? = null
    private var pendingInstallVersion: String? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        activeTheme = ThemeManager.applyStyle(this)
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_settings)
        ThemeManager.applyWindowBackground(this, activeTheme)

        pendingInstallApkPath = savedInstanceState?.getString(STATE_PENDING_APK_PATH)
        pendingInstallVersion = savedInstanceState?.getString(STATE_PENDING_APK_VERSION)

        com.minhtu.mysisterapp.ui.navigation.AppNavigator.registerBackHandler(this)
        findViewById<ImageButton>(R.id.btnBack).setOnClickListener {
            com.minhtu.mysisterapp.ui.navigation.AppNavigator.finishBack(this)
        }
        findViewById<ImageButton>(R.id.btnClose).setOnClickListener {
            com.minhtu.mysisterapp.ui.navigation.AppNavigator.closeLayerToHome(this)
        }

        val tvCurrentVersion = findViewById<TextView>(R.id.tvCurrentVersion)
        tvCurrentVersion.text = getString(
            R.string.settings_version_format,
            BuildConfig.VERSION_NAME,
            BuildConfig.VERSION_CODE
        )

        tvUpdateStatus = findViewById(R.id.tvUpdateStatus)
        progressUpdate = findViewById(R.id.progressUpdate)
        btnCheckUpdate = findViewById(R.id.btnCheckUpdate)
        tvStorageTotal = findViewById(R.id.tvStorageTotal)
        tvStorageImages = findViewById(R.id.tvStorageImages)
        tvStorageOther = findViewById(R.id.tvStorageOther)
        storagePieChart = findViewById(R.id.storagePieChart)
        gridThemeOptions = findViewById(R.id.gridThemeOptions)
        buildThemeOptions()

        findViewById<ImageButton>(R.id.btnRefreshStorage).setOnClickListener {
            refreshStorageStats()
        }

        btnCheckUpdate.setOnClickListener { checkForUpdates() }

        findViewById<MaterialButton>(R.id.btnOpenReleases).setOnClickListener {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(AppUpdateChecker.RELEASES_PAGE_URL))
            startActivity(intent)
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString(STATE_PENDING_APK_PATH, pendingInstallApkPath)
        outState.putString(STATE_PENDING_APK_VERSION, pendingInstallVersion)
    }

    override fun onResume() {
        super.onResume()
        if (ThemeManager.getActiveTheme(this) != activeTheme) {
            recreate()
            return
        }
        tryResumePendingInstall()
        refreshStorageStats()
    }

    private fun buildThemeOptions() {
        gridThemeOptions.removeAllViews()
        val inflater = LayoutInflater.from(this)
        val density = resources.displayMetrics.density

        val themes = AppTheme.entries
        val columnCount = 2
        val totalRows = (themes.size + columnCount - 1) / columnCount
        val halfGapPx = (5f * density + 0.5f).toInt()

        themes.forEachIndexed { index, option ->
            val cardView = inflater.inflate(R.layout.item_theme_option, gridThemeOptions, false)
            val card = cardView.findViewById<MaterialCardView>(R.id.cardThemeOption)
            val previewCanvas = cardView.findViewById<FrameLayout>(R.id.themePreviewCanvas)
            val swatchPrimary = cardView.findViewById<View>(R.id.swatchPrimary)
            val swatchSecondary = cardView.findViewById<View>(R.id.swatchSecondary)
            val tvActiveBadge = cardView.findViewById<TextView>(R.id.tvActiveBadge)
            val tvName = cardView.findViewById<TextView>(R.id.tvThemeName)
            val tvSubtitle = cardView.findViewById<TextView>(R.id.tvThemeSubtitle)

            previewCanvas.background = ThemePatternDrawable(option, density * 0.72f)
            swatchPrimary.backgroundTintList = ColorStateList.valueOf(option.primaryColor)
            swatchSecondary.backgroundTintList = ColorStateList.valueOf(option.secondaryColor)
            tvName.text = option.displayName
            tvSubtitle.text = option.subtitle

            val isSelected = option == activeTheme
            if (isSelected) {
                card.strokeColor = option.primaryColor
                card.strokeWidth = (2.2f * density).toInt()
                tvActiveBadge.visibility = View.VISIBLE
                tvActiveBadge.backgroundTintList = ColorStateList.valueOf(option.primarySoftColor)
                tvActiveBadge.setTextColor(option.primaryColor)
            } else {
                card.strokeColor = ContextCompat.getColor(this, R.color.border_subtle)
                card.strokeWidth = (1f * density).toInt()
                tvActiveBadge.visibility = View.GONE
            }

            card.setOnClickListener {
                if (option != activeTheme) {
                    ThemeManager.setActiveTheme(this, option)
                    recreate()
                }
            }

            val row = index / columnCount
            val col = index % columnCount
            val params = GridLayout.LayoutParams().apply {
                width = 0
                height = GridLayout.LayoutParams.WRAP_CONTENT
                columnSpec = GridLayout.spec(GridLayout.UNDEFINED, 1f)
                setMargins(
                    if (col == 0) 0 else halfGapPx,
                    if (row == 0) 0 else halfGapPx,
                    if (col == columnCount - 1) 0 else halfGapPx,
                    if (row == totalRows - 1) 0 else halfGapPx
                )
            }
            gridThemeOptions.addView(cardView, params)
        }
    }

    private fun refreshStorageStats() {
        Thread {
            val stats = StorageStatsHelper.calculate(applicationContext)
            runOnUiThread {
                if (isFinishing || isDestroyed) return@runOnUiThread
                storagePieChart.setData(stats)
                tvStorageTotal.text =
                    "Tổng bộ nhớ ứng dụng đang dùng: ${StorageStatsHelper.formatSize(stats.totalBytes)}"
                tvStorageImages.text =
                    "${StorageStatsHelper.formatSize(stats.imageBytes)} (${StoragePieChartView.formatPercent(stats.imagePercent)})"
                tvStorageOther.text =
                    "${StorageStatsHelper.formatSize(stats.otherDataBytes)} (${StoragePieChartView.formatPercent(stats.otherPercent)})"
            }
        }.start()
    }

    private fun checkForUpdates() {
        btnCheckUpdate.isEnabled = false
        progressUpdate.visibility = View.GONE
        tvUpdateStatus.text = getString(R.string.settings_update_checking)

        Thread {
            val result = AppUpdateChecker.checkLatestRelease(BuildConfig.VERSION_NAME)
            val statusValue = result.getOrNull()
            if (statusValue == UpdateCheckResult.UpToDate || statusValue == UpdateCheckResult.NoReleasesYet) {
                AppUpdateChecker.cleanupOldApksSync(applicationContext)
            }

            runOnUiThread {
                if (isFinishing || isDestroyed) return@runOnUiThread
                btnCheckUpdate.isEnabled = true

                result.onSuccess { status ->
                    when (status) {
                        is UpdateCheckResult.UpdateAvailable -> {
                            tvUpdateStatus.text =
                                getString(R.string.settings_update_available, status.release.versionName)
                            showUpdateDialog(status.release)
                        }

                        UpdateCheckResult.NoReleasesYet -> {
                            tvUpdateStatus.text = getString(R.string.settings_update_no_release)
                            refreshStorageStats()
                        }

                        UpdateCheckResult.UpToDate -> {
                            tvUpdateStatus.text =
                                getString(R.string.settings_update_latest, BuildConfig.VERSION_NAME)
                            refreshStorageStats()
                        }
                    }
                }.onFailure { err ->
                    tvUpdateStatus.text = "Không thể kiểm tra cập nhật: ${err.message ?: "lỗi mạng"}"
                }
            }
        }.start()
    }

    private fun showUpdateDialog(release: AppReleaseInfo) {
        val hasCached = AppUpdateChecker.getCachedApk(this, release.assetName) != null
        val positiveLabel = if (hasCached) "Cài đặt ngay" else "Tải & cài đặt"
        val message = if (hasCached) {
            "Phiên bản hiện tại: v${BuildConfig.VERSION_NAME}\n" +
                "Phiên bản mới: v${release.versionName}\n\n" +
                "Bản cập nhật đã được tải sẵn. Bạn có muốn cài đặt ngay không?"
        } else {
            "Phiên bản hiện tại: v${BuildConfig.VERSION_NAME}\n" +
                "Phiên bản mới: v${release.versionName}\n\n" +
                "Bạn có muốn tải và cài đặt ngay không?"
        }
        AlertDialog.Builder(this)
            .setTitle("Có bản cập nhật v${release.versionName}")
            .setMessage(message)
            .setNegativeButton("Để sau", null)
            .setPositiveButton(positiveLabel) { _, _ ->
                downloadAndInstall(release)
            }
            .show()
    }

    private fun downloadAndInstall(release: AppReleaseInfo) {
        val cachedApk = AppUpdateChecker.getCachedApk(this, release.assetName)
        if (cachedApk != null) {
            progressUpdate.visibility = View.GONE
            launchApkInstall(cachedApk, release.versionName)
            return
        }

        btnCheckUpdate.isEnabled = false
        progressUpdate.visibility = View.VISIBLE
        progressUpdate.progress = 0
        tvUpdateStatus.text = getString(R.string.settings_update_downloading, 0)

        Thread {
            val result = AppUpdateChecker.downloadApk(
                context = applicationContext,
                downloadUrl = release.downloadUrl,
                fileName = release.assetName,
                onProgress = { pct ->
                    runOnUiThread {
                        if (isFinishing || isDestroyed) return@runOnUiThread
                        progressUpdate.progress = pct
                        tvUpdateStatus.text = getString(R.string.settings_update_downloading, pct)
                    }
                }
            )

            runOnUiThread {
                if (isFinishing || isDestroyed) return@runOnUiThread
                btnCheckUpdate.isEnabled = true

                result.onSuccess { apkFile ->
                    progressUpdate.visibility = View.GONE
                    refreshStorageStats()
                    launchApkInstall(apkFile, release.versionName)
                }.onFailure { err ->
                    progressUpdate.visibility = View.GONE
                    tvUpdateStatus.text = "Tải cập nhật thất bại: ${err.message ?: "lỗi mạng"}"
                }
            }
        }.start()
    }

    private fun launchApkInstall(apkFile: java.io.File, versionName: String) {
        val launched = AppUpdateChecker.installApk(this, apkFile)
        if (launched) {
            pendingInstallApkPath = null
            pendingInstallVersion = null
            tvUpdateStatus.text = "Đã mở trình cài đặt v$versionName."
        } else {
            pendingInstallApkPath = apkFile.absolutePath
            pendingInstallVersion = versionName
            tvUpdateStatus.text =
                "Hãy bật quyền cài đặt từ nguồn này — ứng dụng sẽ tự động cài v$versionName khi bạn quay lại."
        }
    }

    private fun tryResumePendingInstall() {
        val path = pendingInstallApkPath ?: return
        val version = pendingInstallVersion ?: return
        val apkFile = java.io.File(path)
        if (!apkFile.exists() || apkFile.length() <= 0L) {
            pendingInstallApkPath = null
            pendingInstallVersion = null
            return
        }
        if (packageManager.canRequestPackageInstalls()) {
            pendingInstallApkPath = null
            pendingInstallVersion = null
            val launched = AppUpdateChecker.installApk(this, apkFile)
            tvUpdateStatus.text = if (launched) {
                "Đã mở trình cài đặt v$version."
            } else {
                "Không thể mở trình cài đặt v$version."
            }
        }
    }
}
