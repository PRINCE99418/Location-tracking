package net.tracenet.app.ui.theme

import androidx.compose.ui.graphics.Color

/**
 * TRACENET Arctic Frosted Glass palettes (Dark & Light fallback when
 * Material You dynamic color is unavailable or manually overridden).
 * Hex color values are defined exclusively in this file.
 */
object TraceColors {
    // ─── Dark Arctic Ice-Blue Glass (Exact Reference Image Palette) ───
    val BgRoot = Color(0xFF0E1317)        // Deep charcoal-obsidian matte backdrop
    val BgPanel = Color(0xFF1E394B)       // Frosted arctic slate-blue glass interior
    val BgElevated = Color(0xFF2B5066)    // Lighter frosted mist-blue glass layer
    val GlassDeep = Color(0xFF152938)     // Deeper slate-navy ice gradient anchor
    val GlassHighlight = Color(0xFFD9F3FC)// Crisp specular ice rim & frost crystal glint
    val GlowBlue = Color(0xFF5FA3C4)      // Inner frosted glacier-blue mist halo
    val Border = Color(0xFF7FC4E0)        // Luminous ice-blue frosted glass outline
    val Primary = Color(0xFFB3E4F4)       // Pale luminous glacier-cyan action pill
    val PrimaryDim = Color(0xFF7AB9D6)    // Soft frosted steel-cyan
    val Warn = Color(0xFFF3C87D)          // Soft frosted amber
    val Danger = Color(0xFFF2808A)        // Soft frosted coral-red
    val Info = Color(0xFF8CD2EC)          // Clear frosted sky-blue
    val Text = Color(0xFFEAF6FC)          // Crisp frosty white-blue text
    val TextMuted = Color(0xFF99B9CB)     // Cool slate-ice secondary text
    val Black = Color(0xFF0F222E)         // Deep slate ink on luminous ice pills

    // ─── Light Arctic Ice-Blue Glass (Daylight Fallback) ───
    val LightBgRoot = Color(0xFFE7F2F8)        // Bright glacier mist backdrop
    val LightBgPanel = Color(0xFFF4FAFD)       // Frosted white-ice card base
    val LightBgElevated = Color(0xFFFFFFFF)    // Pure crystal elevated surface
    val LightGlassDeep = Color(0xFFD2E6F2)     // Cool frosted blue gradient anchor
    val LightGlassHighlight = Color(0xFF0F2D3E)// Deep slate ink for high-contrast highlights
    val LightGlowBlue = Color(0xFF6BB7D8)      // Soft glacier-blue ambient aura
    val LightBorder = Color(0xFF8CB9D0)        // Crisp ice-blue glass rim
    val LightPrimary = Color(0xFF15658A)       // Rich arctic sapphire accent
    val LightPrimaryDim = Color(0xFF3E81A0)    // Soft steel-blue
    val LightWarn = Color(0xFFB36B00)          // Accessible amber
    val LightDanger = Color(0xFFC02A3A)        // Accessible coral-red
    val LightInfo = Color(0xFF0277BD)          // Clear sky-blue
    val LightText = Color(0xFF0D2330)          // Crisp dark slate text
    val LightTextMuted = Color(0xFF4F6F82)     // Muted cool slate
    val LightOnPrimary = Color(0xFFFFFFFF)     // White text on solid primary button
}
