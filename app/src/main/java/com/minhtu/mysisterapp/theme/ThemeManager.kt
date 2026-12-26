package com.minhtu.mysisterapp.theme

import android.app.Activity
import android.content.Context
import android.graphics.Color
import android.view.View
import android.view.ViewGroup
import androidx.annotation.StyleRes
import com.minhtu.mysisterapp.R

enum class AppTheme(
    val id: String,
    val displayName: String,
    val subtitle: String,
    @StyleRes val styleRes: Int,
    val canvasColor: Int,
    val primaryColor: Int,
    val secondaryColor: Int,
    val primarySoftColor: Int,
    val patternColor: Int,
    val patternType: PatternType,
    val surfaceSoftColor: Int,
    val borderColor: Int
) {
    BLUSH_PETAL(
        id = "blush-petal",
        displayName = "Cánh hoa hồng",
        subtitle = "Hồng phấn ngọt ngào",
        styleRes = R.style.Theme_MySisterApp_BlushPetal,
        canvasColor = Color.parseColor("#FDF6F8"),
        primaryColor = Color.parseColor("#CF6287"),
        secondaryColor = Color.parseColor("#9A5FB5"),
        primarySoftColor = Color.parseColor("#FCEBF1"),
        patternColor = Color.parseColor("#D9779B"),
        patternType = PatternType.HEARTS_AND_PETALS,
        surfaceSoftColor = Color.parseColor("#FAF2F5"),
        borderColor = Color.parseColor("#EBDCE3")
    ),
    LAVENDER_MIST(
        id = "lavender-mist",
        displayName = "Sương tím",
        subtitle = "Tím phấn dịu mắt",
        styleRes = R.style.Theme_MySisterApp_LavenderMist,
        canvasColor = Color.parseColor("#F6F5FA"),
        primaryColor = Color.parseColor("#5D6CE0"),
        secondaryColor = Color.parseColor("#8266DC"),
        primarySoftColor = Color.parseColor("#EEF0FF"),
        patternColor = Color.parseColor("#8B7CE8"),
        patternType = PatternType.MOONS_AND_STARS,
        surfaceSoftColor = Color.parseColor("#F3F3FA"),
        borderColor = Color.parseColor("#DFE1F0")
    ),
    WARM_MOCHA(
        id = "warm-mocha",
        displayName = "Trà sữa ấm",
        subtitle = "Nâu sữa đáng yêu",
        styleRes = R.style.Theme_MySisterApp_WarmMocha,
        canvasColor = Color.parseColor("#F8F4F0"),
        primaryColor = Color.parseColor("#8F6448"),
        secondaryColor = Color.parseColor("#946375"),
        primarySoftColor = Color.parseColor("#F6EFEA"),
        patternColor = Color.parseColor("#8F6448"),
        patternType = PatternType.TEDDY_BEARS,
        surfaceSoftColor = Color.parseColor("#F6F1EC"),
        borderColor = Color.parseColor("#E6DBD1")
    ),
    EDITORIAL_SLATE(
        id = "editorial-slate",
        displayName = "Tối giản",
        subtitle = "Thanh lịch & nhẹ mắt",
        styleRes = R.style.Theme_MySisterApp_EditorialSlate,
        canvasColor = Color.parseColor("#F7F8FA"),
        primaryColor = Color.parseColor("#485E82"),
        secondaryColor = Color.parseColor("#6267B3"),
        primarySoftColor = Color.parseColor("#EEF2F8"),
        patternColor = Color.parseColor("#485E82"),
        patternType = PatternType.NONE,
        surfaceSoftColor = Color.parseColor("#F3F5F8"),
        borderColor = Color.parseColor("#DCE2EB")
    );

    enum class PatternType {
        HEARTS_AND_PETALS,
        MOONS_AND_STARS,
        TEDDY_BEARS,
        NONE
    }

    companion object {
        fun fromId(id: String?): AppTheme {
            return entries.firstOrNull { it.id == id } ?: BLUSH_PETAL
        }
    }
}

object ThemeManager {

    private const val PREF_NAME = "app_theme_prefs"
    private const val KEY_THEME_ID = "active_theme_id"

    fun getActiveTheme(context: Context): AppTheme {
        val prefs = context.applicationContext.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
        return AppTheme.fromId(prefs.getString(KEY_THEME_ID, AppTheme.BLUSH_PETAL.id))
    }

    fun setActiveTheme(context: Context, theme: AppTheme) {
        val prefs = context.applicationContext.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
        prefs.edit().putString(KEY_THEME_ID, theme.id).apply()
    }

    /**
     * Call BEFORE `super.onCreate()` in every Activity.
     */
    fun applyStyle(activity: Activity): AppTheme {
        val theme = getActiveTheme(activity)
        activity.setTheme(theme.styleRes)
        return theme
    }

    /**
     * Call AFTER `setContentView(...)` in every Activity to paint the patterned theme background
     * and sync system bars.
     */
    fun applyWindowBackground(activity: Activity, theme: AppTheme = getActiveTheme(activity)) {
        activity.window.statusBarColor = theme.canvasColor
        activity.window.navigationBarColor = theme.canvasColor

        val content = activity.findViewById<ViewGroup>(android.R.id.content)
        val root: View? = content?.getChildAt(0)
        val drawable = ThemePatternDrawable(theme, activity.resources.displayMetrics.density)
        activity.window.setBackgroundDrawable(drawable)
        root?.background = drawable
    }
}
