package com.minhtu.mysisterapp.ui.design

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Color
import android.graphics.drawable.Drawable
import android.text.Editable
import android.text.InputType
import android.text.TextWatcher
import android.util.AttributeSet
import android.view.Gravity
import android.view.MotionEvent
import androidx.appcompat.widget.AppCompatEditText
import androidx.core.content.ContextCompat
import androidx.core.graphics.drawable.DrawableCompat
import com.minhtu.mysisterapp.R
import com.minhtu.mysisterapp.theme.AppTheme
import com.minhtu.mysisterapp.theme.ThemeManager

/**
 * Reusable theme-synced text/number input field.
 * Automatically renders a crisp rounded white box with a subtle theme border
 * that highlights with the active theme's primary color on focus, plus an
 * inline clear (X) button for text inputs when non-empty.
 */
class DsInputField @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = androidx.appcompat.R.attr.editTextStyle
) : AppCompatEditText(context, attrs, defStyleAttr) {

    private var theme: AppTheme = ThemeManager.getActiveTheme(context)
    private var externalFocusListener: OnFocusChangeListener? = null
    private var clearIcon: Drawable? = null
    private var isClearEnabled: Boolean = false

    init {
        setTextColor(ContextCompat.getColor(context, R.color.text_primary))
        setHintTextColor(ContextCompat.getColor(context, R.color.text_hint))
        gravity = gravity or Gravity.CENTER_VERTICAL
        minHeight = DesignSystem.dp(context, 40f)
        applyBorder(hasFocus())

        val padH = DesignSystem.dp(context, 14f)
        val padV = DesignSystem.dp(context, 8f)
        setPaddingRelative(padH, padV, padH, padV)
        compoundDrawablePadding = DesignSystem.dp(context, 6f)

        val inputClass = inputType and InputType.TYPE_MASK_CLASS
        isClearEnabled = inputClass != InputType.TYPE_CLASS_NUMBER &&
            inputClass != InputType.TYPE_CLASS_PHONE

        clearIcon = ContextCompat.getDrawable(context, R.drawable.ic_close)?.mutate()?.let { raw ->
            val wrapped = DrawableCompat.wrap(raw)
            val size = DesignSystem.dp(context, 16f)
            wrapped.setBounds(0, 0, size, size)
            DrawableCompat.setTint(wrapped, ContextCompat.getColor(context, R.color.text_hint))
            wrapped
        }

        addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) = Unit
            override fun afterTextChanged(s: Editable?) {
                updateClearIcon()
            }
        })

        super.setOnFocusChangeListener { v, hasFocus ->
            applyBorder(hasFocus)
            updateClearIcon()
            externalFocusListener?.onFocusChange(v, hasFocus)
        }

        updateClearIcon()
    }

    fun setClearButtonEnabled(enabled: Boolean) {
        isClearEnabled = enabled
        updateClearIcon()
    }

    override fun setInputType(type: Int) {
        super.setInputType(type)
        val inputClass = type and InputType.TYPE_MASK_CLASS
        isClearEnabled = inputClass != InputType.TYPE_CLASS_NUMBER &&
            inputClass != InputType.TYPE_CLASS_PHONE
        updateClearIcon()
    }

    override fun setOnFocusChangeListener(l: OnFocusChangeListener?) {
        externalFocusListener = l
    }

    fun applyTheme(appTheme: AppTheme) {
        theme = appTheme
        applyBorder(hasFocus())
    }

    private fun updateClearIcon() {
        val shouldShow = isClearEnabled && isEnabled && !text.isNullOrEmpty()
        val endDrawable = if (shouldShow) clearIcon else null
        val current = compoundDrawablesRelative
        if (current[2] !== endDrawable) {
            setCompoundDrawablesRelative(current[0], current[1], endDrawable, current[3])
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        val endDrawable = compoundDrawablesRelative[2]
        if (event.action == MotionEvent.ACTION_UP && endDrawable != null && isEnabled) {
            val touchX = event.x
            val hitZoneStart = if (layoutDirection == LAYOUT_DIRECTION_RTL) {
                paddingStart + endDrawable.bounds.width() + DesignSystem.dp(context, 12f)
            } else {
                width - paddingEnd - endDrawable.bounds.width() - DesignSystem.dp(context, 12f)
            }
            val inClearZone = if (layoutDirection == LAYOUT_DIRECTION_RTL) {
                touchX <= hitZoneStart
            } else {
                touchX >= hitZoneStart
            }
            if (inClearZone) {
                setText("")
                requestFocus()
                return true
            }
        }
        return super.onTouchEvent(event)
    }

    private fun applyBorder(focused: Boolean) {
        background = DesignSystem.roundedBox(
            context = context,
            fillColor = Color.WHITE,
            strokeColor = if (focused) theme.primaryColor else theme.borderColor,
            strokeWidthDp = if (focused) 1.6f else 1f,
            cornerRadiusDp = 12f
        )
    }
}
