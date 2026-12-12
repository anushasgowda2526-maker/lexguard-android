package com.example.domain.util

import android.content.Context
import android.graphics.Typeface
import android.graphics.fonts.Font
import android.graphics.fonts.FontFamily
import android.graphics.fonts.FontStyle
import android.os.Build
import androidx.core.content.res.ResourcesCompat
import com.example.R
import com.example.domain.model.AppLanguage

/**
 * Provides multi-script Unicode [Typeface] instances backed by bundled Noto Sans TTF fonts
 * covering English (Latin), Kannada, Hindi (Devanagari), and Telugu without square-box glyphs.
 */
object UnicodeFontProvider {

    fun fontResForLanguage(language: AppLanguage): Int = when (language) {
        AppLanguage.EN -> R.font.noto_sans
        AppLanguage.KN -> R.font.noto_sans_kannada
        AppLanguage.HI -> R.font.noto_sans_devanagari
        AppLanguage.TE -> R.font.noto_sans_telugu
    }

    fun getReportTypeface(
        context: Context,
        primaryLanguage: AppLanguage,
        bold: Boolean = false,
        italic: Boolean = false,
        monospace: Boolean = false
    ): Typeface {
        val style = when {
            bold && italic -> Typeface.BOLD_ITALIC
            bold -> Typeface.BOLD
            italic -> Typeface.ITALIC
            else -> Typeface.NORMAL
        }

        if (monospace) {
            val mono = runCatching { ResourcesCompat.getFont(context, R.font.jetbrains_mono) }.getOrNull()
            if (mono != null) return Typeface.create(mono, style)
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val multiScript = buildMultiScriptTypefaceApi29(context, primaryLanguage, bold, italic)
            if (multiScript != null) {
                return multiScript
            }
        }

        val targetRes = fontResForLanguage(primaryLanguage)
        val loaded = runCatching { ResourcesCompat.getFont(context, targetRes) }.getOrNull()
            ?: runCatching { ResourcesCompat.getFont(context, R.font.noto_sans) }.getOrNull()
        return if (loaded != null) {
            Typeface.create(loaded, style)
        } else {
            Typeface.create(Typeface.SANS_SERIF, style)
        }
    }

    private fun buildMultiScriptTypefaceApi29(
        context: Context,
        primaryLanguage: AppLanguage,
        bold: Boolean,
        italic: Boolean
    ): Typeface? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return null
        return runCatching {
            val weight = if (bold) FontStyle.FONT_WEIGHT_BOLD else FontStyle.FONT_WEIGHT_NORMAL
            val slant = if (italic) FontStyle.FONT_SLANT_ITALIC else FontStyle.FONT_SLANT_UPRIGHT

            // Always start with Latin Noto Sans so numbers, ASCII punctuation, and original English clauses look crisp
            val latinFont = Font.Builder(context.resources, R.font.noto_sans)
                .setWeight(weight)
                .setSlant(slant)
                .build()
            val builder = Typeface.CustomFallbackBuilder(FontFamily.Builder(latinFont).build())

            // Order Indic script fallbacks with the active report language first
            val indicOrder = listOf(
                AppLanguage.KN to R.font.noto_sans_kannada,
                AppLanguage.HI to R.font.noto_sans_devanagari,
                AppLanguage.TE to R.font.noto_sans_telugu
            ).sortedByDescending { it.first == primaryLanguage }

            indicOrder.forEach { (_, resId) ->
                val f = Font.Builder(context.resources, resId)
                    .setWeight(weight)
                    .setSlant(slant)
                    .build()
                builder.addCustomFallback(FontFamily.Builder(f).build())
            }

            builder.setSystemFallback("sans-serif")
                .setStyle(FontStyle(weight, slant))
                .build()
        }.getOrNull()
    }
}
