package id.lajur.lab

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.unit.dp

// Original common 24-unit stroke grammar; motion comes from the enclosing control.
internal enum class LajurGlyph { Plus, Sliders, Calendar, Wallet, List, Chart, Target, Tag, Shield, Gear, Link, Person, Group, Trash, Box, Spark, Transfer, Globe }
@Composable internal fun LajurIcon(glyph: LajurGlyph, ink: Color, modifier: Modifier = Modifier) {
    Canvas(modifier.size(22.dp)) {
        scale(size.width / 24f, size.height / 24f, Offset.Zero) {
            fun line(x: Float, y: Float, x2: Float, y2: Float) = drawLine(ink, Offset(x,y), Offset(x2,y2), 1.65f, StrokeCap.Round)
            fun rect(x: Float, y: Float, w: Float, h: Float, r: Float = 2.5f) = drawRoundRect(ink, Offset(x,y), Size(w,h), CornerRadius(r), style = Stroke(1.65f))
            fun circle(x: Float, y: Float, r: Float) = drawCircle(ink,r,Offset(x,y),style=Stroke(1.65f))
            when(glyph) {
                LajurGlyph.Plus -> { line(12f,5f,12f,19f); line(5f,12f,19f,12f) }
                LajurGlyph.Sliders -> { listOf(5f,12f,19f).forEachIndexed { i,y -> line(3f,y,21f,y); val x=if(i==1) 15f else 9f; drawCircle(ink,3f,Offset(x,y)) } }
                LajurGlyph.Calendar -> { rect(4f,5f,16f,16f); line(8f,3f,8f,7f);line(16f,3f,16f,7f);line(4f,10f,20f,10f) }
                LajurGlyph.Wallet -> { rect(3f,5f,18f,15f);rect(14f,10f,7f,5f,1.5f);drawCircle(ink,1f,Offset(17f,12.5f)) }
                LajurGlyph.List -> { listOf(6f,12f,18f).forEach { y -> drawCircle(ink,1.4f,Offset(4f,y));line(9f,y,21f,y) } }
                LajurGlyph.Chart -> { line(4f,20f,21f,20f);line(7f,17f,7f,11f);line(12f,17f,12f,5f);line(17f,17f,17f,8f) }
                LajurGlyph.Target -> { circle(12f,12f,9f);circle(12f,12f,5f);drawCircle(ink,1.6f,Offset(12f,12f)) }
                LajurGlyph.Tag -> { line(3f,5f,12f,5f);line(3f,5f,3f,13f);line(12f,5f,21f,14f);line(3f,13f,11f,21f);line(11f,21f,21f,14f);circle(7f,9f,1.5f) }
                LajurGlyph.Shield -> { line(12f,3f,4f,6f);line(12f,3f,20f,6f);line(4f,6f,5f,16f);line(20f,6f,19f,16f);line(5f,16f,12f,21f);line(19f,16f,12f,21f);line(9f,12f,11f,14f);line(11f,14f,15f,10f) }
                LajurGlyph.Gear -> { circle(12f,12f,7f);circle(12f,12f,3f);listOf(0.0,1.57,3.14,4.71).forEach { a->val x=kotlin.math.cos(a).toFloat();val y=kotlin.math.sin(a).toFloat();line(12+7*x,12+7*y,12+10*x,12+10*y) } }
                LajurGlyph.Link -> { rect(3f,6f,9f,9f);rect(12f,10f,9f,9f);line(10f,13f,14f,11f) }
                LajurGlyph.Person -> { circle(12f,7f,3.5f);rect(5f,13f,14f,8f,4f) }
                LajurGlyph.Group -> { circle(8f,7f,3f);circle(17f,8f,2.5f);rect(2f,13f,12f,7f,3f);line(16f,14f,21f,14f);line(21f,14f,21f,20f) }
                LajurGlyph.Trash -> { line(4f,6f,20f,6f);line(9f,3f,15f,3f);rect(6f,6f,12f,15f);line(10f,10f,10f,17f);line(14f,10f,14f,17f) }
                LajurGlyph.Box -> { rect(4f,5f,16f,15f);line(4f,10f,20f,10f);line(10f,14f,14f,14f) }
                LajurGlyph.Spark -> { line(12f,3f,12f,21f);line(3f,12f,21f,12f);line(6f,6f,18f,18f);line(6f,18f,18f,6f) }
                LajurGlyph.Transfer -> { line(3f,8f,21f,8f);line(17f,4f,21f,8f);line(21f,8f,17f,12f);line(21f,16f,3f,16f);line(7f,12f,3f,16f);line(3f,16f,7f,20f) }
                LajurGlyph.Globe -> { circle(12f,12f,9f);line(3f,12f,21f,12f);line(12f,3f,12f,21f) }
            }
        }
    }
}
internal fun FeatureRoute.glyph(): LajurGlyph = when(this) {
    FeatureRoute.AccountList, FeatureRoute.Loans, FeatureRoute.Billing, FeatureRoute.Currencies -> LajurGlyph.Wallet
    FeatureRoute.Inventory, FeatureRoute.Venture -> LajurGlyph.Box
    FeatureRoute.Investments, FeatureRoute.Budget -> LajurGlyph.Chart
    FeatureRoute.Journal, FeatureRoute.Groups, FeatureRoute.Optimizations -> LajurGlyph.List
    FeatureRoute.Automations, FeatureRoute.Ai -> LajurGlyph.Spark
    FeatureRoute.Trash -> LajurGlyph.Trash
    FeatureRoute.Goals, FeatureRoute.Trackers -> LajurGlyph.Target
    FeatureRoute.Subscriptions, FeatureRoute.Planned -> LajurGlyph.Calendar
    FeatureRoute.Appearance, FeatureRoute.General, FeatureRoute.Administration -> LajurGlyph.Gear
    FeatureRoute.Language -> LajurGlyph.Globe
    FeatureRoute.Security -> LajurGlyph.Shield
    FeatureRoute.Categories, FeatureRoute.Tags -> LajurGlyph.Tag
    FeatureRoute.Payees -> LajurGlyph.Person
    FeatureRoute.AccountGroups, FeatureRoute.Sharing, FeatureRoute.Household -> LajurGlyph.Group
    FeatureRoute.ImportExport -> LajurGlyph.Transfer
    FeatureRoute.Connected -> LajurGlyph.Link
}
