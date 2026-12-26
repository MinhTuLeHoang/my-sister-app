package com.minhtu.mysisterapp.bill

import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.os.Bundle
import android.os.ParcelFileDescriptor
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.FileProvider
import com.google.android.material.button.MaterialButton
import com.google.android.material.card.MaterialCardView
import com.minhtu.mysisterapp.R
import com.minhtu.mysisterapp.theme.ThemeManager
import java.io.File

/**
 * Renders the freshly generated temporary PDF using Android's built-in [PdfRenderer]
 * and provides a prominent Share CTA that launches the system Share Sheet.
 */
class PdfPreviewActivity : AppCompatActivity() {

    companion object {
        const val EXTRA_PDF_PATH = "extra_pdf_path"
        const val EXTRA_BILL_TITLE = "extra_bill_title"
    }

    private var pdfFile: File? = null
    private var billTitle: String = "Báo cáo chia tiền"

    override fun onCreate(savedInstanceState: Bundle?) {
        val activeTheme = ThemeManager.applyStyle(this)
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_pdf_preview)
        ThemeManager.applyWindowBackground(this, activeTheme)

        com.minhtu.mysisterapp.ui.navigation.AppNavigator.registerBackHandler(this)
        findViewById<ImageButton>(R.id.btnBack).setOnClickListener {
            com.minhtu.mysisterapp.ui.navigation.AppNavigator.finishBack(this)
        }
        findViewById<ImageButton>(R.id.btnClose).setOnClickListener {
            com.minhtu.mysisterapp.ui.navigation.AppNavigator.closeLayerToHome(this)
        }

        val path = intent.getStringExtra(EXTRA_PDF_PATH)
        billTitle = intent.getStringExtra(EXTRA_BILL_TITLE) ?: billTitle

        val file = path?.let { File(it) }
        if (file == null || !file.exists()) {
            Toast.makeText(this, "Không tìm thấy file PDF để hiển thị.", Toast.LENGTH_LONG).show()
            com.minhtu.mysisterapp.ui.navigation.AppNavigator.finishBack(this)
            return
        }
        pdfFile = file

        renderPdfPages(file)

        findViewById<MaterialButton>(R.id.btnSharePdf).setOnClickListener {
            sharePdf(file)
        }
    }

    private fun renderPdfPages(file: File) {
        val container = findViewById<LinearLayout>(R.id.llPdfPagesContainer)
        val tvPageCount = findViewById<TextView>(R.id.tvPdfPageCount)

        runCatching {
            ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY).use { fd ->
                PdfRenderer(fd).use { renderer ->
                    val count = renderer.pageCount
                    tvPageCount.text = "$count trang • File tạm (tự tạo lại khi cần)"

                    val targetWidth = (resources.displayMetrics.widthPixels - (32 * resources.displayMetrics.density).toInt())
                        .coerceAtLeast(600)

                    for (i in 0 until count) {
                        renderer.openPage(i).use { page ->
                            val scale = targetWidth.toFloat() / page.width.toFloat()
                            val bitmap = Bitmap.createBitmap(
                                targetWidth,
                                (page.height * scale).toInt().coerceAtLeast(1),
                                Bitmap.Config.ARGB_8888
                            )
                            bitmap.eraseColor(Color.WHITE)
                            page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)

                            val card = MaterialCardView(this).apply {
                                layoutParams = LinearLayout.LayoutParams(
                                    LinearLayout.LayoutParams.MATCH_PARENT,
                                    LinearLayout.LayoutParams.WRAP_CONTENT
                                ).apply {
                                    bottomMargin = (14 * resources.displayMetrics.density).toInt()
                                }
                                radius = 14 * resources.displayMetrics.density
                                cardElevation = 2 * resources.displayMetrics.density
                                setCardBackgroundColor(Color.WHITE)
                            }

                            val imageView = ImageView(this).apply {
                                layoutParams = LinearLayout.LayoutParams(
                                    LinearLayout.LayoutParams.MATCH_PARENT,
                                    LinearLayout.LayoutParams.WRAP_CONTENT
                                )
                                adjustViewBounds = true
                                scaleType = ImageView.ScaleType.FIT_CENTER
                                setImageBitmap(bitmap)
                            }

                            card.addView(imageView)
                            container.addView(card)
                        }
                    }
                }
            }
        }.onFailure { err ->
            Toast.makeText(this, "Không thể hiển thị PDF: ${err.message}", Toast.LENGTH_LONG).show()
        }
    }

    private fun sharePdf(file: File) {
        val uri = FileProvider.getUriForFile(
            this,
            "${packageName}.fileprovider",
            file
        )
        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = "application/pdf"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, "Báo cáo chia tiền: $billTitle")
            putExtra(Intent.EXTRA_TEXT, "Gửi mọi người báo cáo chia tiền \"$billTitle\" từ My-Sister-App nhé!")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        startActivity(Intent.createChooser(shareIntent, "Chia sẻ báo cáo PDF"))
    }
}
