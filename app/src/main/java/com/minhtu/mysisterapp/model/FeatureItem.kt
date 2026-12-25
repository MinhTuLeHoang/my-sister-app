package com.minhtu.mysisterapp.model

import androidx.annotation.ColorRes
import androidx.annotation.DrawableRes
import com.minhtu.mysisterapp.R

data class FeatureItem(
    val id: String,
    val title: String,
    val subtitle: String,
    @DrawableRes val iconRes: Int,
    @ColorRes val iconBgColorRes: Int,
    @ColorRes val iconTintColorRes: Int
)

object FeatureCatalog {
    const val ID_BILL_SPLIT = "bill_split"

    val defaultItems: List<FeatureItem> = listOf(
        FeatureItem(
            id = ID_BILL_SPLIT,
            title = "Chia tiền nhóm",
            subtitle = "Hóa đơn, hệ số & tài trợ",
            iconRes = R.drawable.ic_wallet,
            iconBgColorRes = R.color.tile_rose_bg,
            iconTintColorRes = R.color.tile_rose_fg
        ),
        FeatureItem(
            id = "notes",
            title = "Ghi chú",
            subtitle = "Lưu nhanh ý tưởng",
            iconRes = R.drawable.ic_note,
            iconBgColorRes = R.color.tile_lavender_bg,
            iconTintColorRes = R.color.tile_lavender_fg
        ),
        FeatureItem(
            id = "reminders",
            title = "Lịch nhắc",
            subtitle = "Việc cần làm",
            iconRes = R.drawable.ic_calendar,
            iconBgColorRes = R.color.tile_mint_bg,
            iconTintColorRes = R.color.tile_mint_fg
        ),
        FeatureItem(
            id = "memories",
            title = "Kỷ niệm",
            subtitle = "Kho ảnh đáng nhớ",
            iconRes = R.drawable.ic_gallery,
            iconBgColorRes = R.color.tile_peach_bg,
            iconTintColorRes = R.color.tile_peach_fg
        ),
        FeatureItem(
            id = "wellness",
            title = "Sức khỏe",
            subtitle = "Chăm sóc bản thân",
            iconRes = R.drawable.ic_heart,
            iconBgColorRes = R.color.tile_sky_bg,
            iconTintColorRes = R.color.tile_sky_fg
        ),
        FeatureItem(
            id = "contacts",
            title = "Liên hệ",
            subtitle = "Người thân yêu",
            iconRes = R.drawable.ic_contacts,
            iconBgColorRes = R.color.tile_amber_bg,
            iconTintColorRes = R.color.tile_amber_fg
        )
    )
}
