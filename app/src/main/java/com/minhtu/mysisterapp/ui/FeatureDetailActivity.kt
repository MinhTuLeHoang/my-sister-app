package com.minhtu.mysisterapp.ui

import android.content.res.ColorStateList
import android.os.Bundle
import android.widget.FrameLayout
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import com.google.android.material.button.MaterialButton
import com.google.android.material.snackbar.Snackbar
import com.minhtu.mysisterapp.R
import com.minhtu.mysisterapp.theme.AppTheme
import com.minhtu.mysisterapp.theme.ThemeManager

/**
 * Reusable skeleton Activity for any child feature opened from Home.
 * Replace or route to dedicated Activities/Fragments as individual features are built.
 */
class FeatureDetailActivity : AppCompatActivity() {

    companion object {
        const val EXTRA_TITLE = "extra_title"
        const val EXTRA_SUBTITLE = "extra_subtitle"
        const val EXTRA_ICON_RES = "extra_icon_res"
        const val EXTRA_ICON_BG_COLOR_RES = "extra_icon_bg_color_res"
        const val EXTRA_ICON_TINT_COLOR_RES = "extra_icon_tint_color_res"
    }

    private lateinit var activeTheme: AppTheme

    override fun onCreate(savedInstanceState: Bundle?) {
        activeTheme = ThemeManager.applyStyle(this)
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_feature_detail)
        ThemeManager.applyWindowBackground(this, activeTheme)

        val title = intent.getStringExtra(EXTRA_TITLE) ?: getString(R.string.app_name)
        val subtitle = intent.getStringExtra(EXTRA_SUBTITLE).orEmpty()
        val iconRes = intent.getIntExtra(EXTRA_ICON_RES, R.drawable.ic_note)
        val iconBgColorRes = intent.getIntExtra(EXTRA_ICON_BG_COLOR_RES, R.color.tile_rose_bg)
        val iconTintColorRes = intent.getIntExtra(EXTRA_ICON_TINT_COLOR_RES, R.color.tile_rose_fg)

        com.minhtu.mysisterapp.ui.navigation.AppNavigator.registerBackHandler(this)
        findViewById<ImageButton>(R.id.btnBack).setOnClickListener {
            com.minhtu.mysisterapp.ui.navigation.AppNavigator.finishBack(this)
        }
        findViewById<ImageButton>(R.id.btnClose).setOnClickListener {
            com.minhtu.mysisterapp.ui.navigation.AppNavigator.closeLayerToHome(this)
        }
        findViewById<TextView>(R.id.tvHeaderTitle).text = title
        findViewById<TextView>(R.id.tvHeroTitle).text = title
        findViewById<TextView>(R.id.tvHeroSubtitle).text = subtitle

        val heroIconContainer = findViewById<FrameLayout>(R.id.heroIconContainer)
        val ivHeroIcon = findViewById<ImageView>(R.id.ivHeroIcon)
        ivHeroIcon.setImageResource(iconRes)
        heroIconContainer.backgroundTintList = ColorStateList.valueOf(
            ContextCompat.getColor(this, iconBgColorRes)
        )
        ivHeroIcon.imageTintList = ColorStateList.valueOf(
            ContextCompat.getColor(this, iconTintColorRes)
        )

        val btnPrimaryAction = findViewById<MaterialButton>(R.id.btnPrimaryAction)
        btnPrimaryAction.setOnClickListener { view ->
            Snackbar.make(
                view,
                getString(R.string.detail_action_feedback, title),
                Snackbar.LENGTH_SHORT
            ).show()
        }
    }
}
