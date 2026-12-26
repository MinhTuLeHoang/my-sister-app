package com.minhtu.mysisterapp.ui

import android.content.Intent
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.view.View
import android.widget.EditText
import android.widget.ImageButton
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.minhtu.mysisterapp.R
import com.minhtu.mysisterapp.bill.BillListActivity
import com.minhtu.mysisterapp.bill.BillPdfGenerator
import com.minhtu.mysisterapp.model.FeatureCatalog
import com.minhtu.mysisterapp.model.FeatureItem
import com.minhtu.mysisterapp.theme.AppTheme
import com.minhtu.mysisterapp.theme.ThemeManager
import com.minhtu.mysisterapp.update.AppUpdateChecker
import java.text.Normalizer

class MainActivity : AppCompatActivity() {

    private lateinit var rvFeatures: RecyclerView
    private lateinit var etSearch: EditText
    private lateinit var btnClearSearch: ImageButton
    private lateinit var emptyState: View
    private lateinit var adapter: FeatureAdapter
    private lateinit var activeTheme: AppTheme

    private val allItems = FeatureCatalog.defaultItems
    private var currentIsListMode: Boolean? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        activeTheme = ThemeManager.applyStyle(this)
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)
        ThemeManager.applyWindowBackground(this, activeTheme)

        // Clean up any leftover downloaded APK files or temp PDF reports
        Thread {
            AppUpdateChecker.cleanupOldApksSync(applicationContext)
            BillPdfGenerator.cleanupOldReports(applicationContext)
        }.start()

        rvFeatures = findViewById(R.id.rvFeatures)
        etSearch = findViewById(R.id.etSearch)
        btnClearSearch = findViewById(R.id.btnClearSearch)
        emptyState = findViewById(R.id.emptyState)

        adapter = FeatureAdapter(::openFeatureDetail)
        rvFeatures.adapter = adapter

        findViewById<ImageButton>(R.id.btnSettings).setOnClickListener {
            com.minhtu.mysisterapp.ui.navigation.AppNavigator.openLayer(
                this,
                Intent(this, SettingsActivity::class.java)
            )
        }

        btnClearSearch.setOnClickListener {
            etSearch.setText("")
            etSearch.clearFocus()
        }

        etSearch.setOnFocusChangeListener { _, _ ->
            applyFilter(etSearch.text?.toString().orEmpty())
        }

        etSearch.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) = Unit
            override fun afterTextChanged(s: Editable?) {
                val query = s?.toString().orEmpty()
                btnClearSearch.visibility = if (query.isNotEmpty()) View.VISIBLE else View.GONE
                applyFilter(query)
            }
        })

        // Default: 2-column square grid
        applyFilter("")
    }

    override fun onResume() {
        super.onResume()
        if (ThemeManager.getActiveTheme(this) != activeTheme) {
            recreate()
        }
    }

    private fun applyFilter(rawQuery: String) {
        val trimmed = rawQuery.trim()
        val shouldUseListMode = etSearch.hasFocus() || trimmed.isNotEmpty()

        val normalizedQuery = normalize(trimmed)
        val filtered = if (normalizedQuery.isEmpty()) {
            allItems
        } else {
            allItems.filter { item ->
                normalize(item.title).contains(normalizedQuery) ||
                    normalize(item.subtitle).contains(normalizedQuery)
            }
        }

        if (currentIsListMode != shouldUseListMode) {
            currentIsListMode = shouldUseListMode
            rvFeatures.layoutManager = if (shouldUseListMode) {
                LinearLayoutManager(this)
            } else {
                GridLayoutManager(this, 2)
            }
        }

        adapter.submit(filtered, shouldUseListMode)
        emptyState.visibility = if (filtered.isEmpty()) View.VISIBLE else View.GONE
        rvFeatures.visibility = if (filtered.isEmpty()) View.GONE else View.VISIBLE
    }

    private fun openFeatureDetail(item: FeatureItem) {
        if (item.id == FeatureCatalog.ID_BILL_SPLIT) {
            com.minhtu.mysisterapp.ui.navigation.AppNavigator.openLayer(
                this,
                Intent(this, BillListActivity::class.java)
            )
            return
        }
        val intent = Intent(this, FeatureDetailActivity::class.java).apply {
            putExtra(FeatureDetailActivity.EXTRA_TITLE, item.title)
            putExtra(FeatureDetailActivity.EXTRA_SUBTITLE, item.subtitle)
            putExtra(FeatureDetailActivity.EXTRA_ICON_RES, item.iconRes)
            putExtra(FeatureDetailActivity.EXTRA_ICON_BG_COLOR_RES, item.iconBgColorRes)
            putExtra(FeatureDetailActivity.EXTRA_ICON_TINT_COLOR_RES, item.iconTintColorRes)
        }
        com.minhtu.mysisterapp.ui.navigation.AppNavigator.openLayer(this, intent)
    }

    private fun normalize(text: String): String {
        val lowered = text.lowercase()
        return Normalizer.normalize(lowered, Normalizer.Form.NFD)
            .replace("\\p{Mn}+".toRegex(), "")
            .replace("đ", "d")
    }
}
