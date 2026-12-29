package id.lajur.lab

import id.lajur.mobile.LajurSlot
import id.lajur.mobile.UiPart

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.*
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

internal fun pigment(hex: String) = Color(android.graphics.Color.parseColor(hex))

@Composable
internal fun Entity(category: Category, side:Dp=40.dp): Unit = LajurSlot(UiPart.Identity) {
    val color = pigment(category.color)
    val dark = style.dark
    val ink = remember(color, dark) { categoryInk(color, dark) }
    val key = remember(category.icon) { category.icon.substringBefore("-20") }
    Canvas(Modifier.size(side).reflectTone(color, side).componentEntrance(1, emblem = true).background(color.copy(alpha = .09f), RoundedCornerShape(side*.325f))) {
        val factor = size.minDimension / 40f
        translate((size.width - 24f * factor) / 2f, (size.height - 24f * factor) / 2f) {
            scale(factor, pivot = Offset.Zero) { categoryArtwork(key, ink, dark) }
        }
    }
}

// Only lighten a dark-mode custom monogram as much as the actual tinted
// surface requires. This preserves its identity and avoids blanket pastel ink.
internal fun accountMarkInk(tone: Color, surface: Color): Color {
    val backing = tone.copy(.10f).compositeOver(surface)
    var ink = tone
    repeat(16) {
        if ((ink.luminance() + .05f) / (backing.luminance() + .05f) >= 4.5f) return ink
        ink = lerp(ink, Color.White, .12f)
    }
    return Color.White
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun AccountMark(account: Account, size: Dp = 35.dp, captioned: Boolean = false): Unit = LajurSlot(UiPart.Identity) {
    val mark = remember(account) { account.markKey() }
    val brand = remember(mark) { Institution.entries.firstOrNull { it.key == mark } }
    if (brand != null) {
        CompactMark(brand, size, if (captioned) brand.title else account.name)
        return@LajurSlot
    }
    val s = style
    val tone = pigment(account.color)
    Box(Modifier.size(size).reflectTone(tone, size).componentEntrance(2, emblem = true).background(tone.copy(.10f), RoundedCornerShape(10.dp)), contentAlignment = Alignment.Center) {
        // Scale only the monogram independently of the
        // adjacent account name, which follows the user's full font scale.
        val ink = if (s.dark) accountMarkInk(tone, s.field) else lerp(tone, Color.Black, .28f)
        if (mark == CASH_MARK) CashGlyph(ink, size)
        else BasicText(account.initials, Modifier.padding(horizontal=LajurSpacing.space(2)),
            style=TextStyle(color=ink, fontFamily=FontFamily.SansSerif, fontSize=13.sp, fontWeight=FontWeight.SemiBold, textAlign=TextAlign.Center),
            maxLines=1, softWrap=false, overflow=TextOverflow.Ellipsis,
            autoSize=TextAutoSize.StepBased(minFontSize=6.sp,maxFontSize=13.sp,stepSize=.5.sp))
    }
}
