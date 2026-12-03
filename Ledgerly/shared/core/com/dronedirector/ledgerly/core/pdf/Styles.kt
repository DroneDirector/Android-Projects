package com.dronedirector.ledgerly.core.pdf

import com.dronedirector.ledgerly.core.TemplateId

/** The building blocks every invoice design is made of. */
internal enum class Head { CLASSIC, MODERN, MINIMAL, EXECUTIVE, CENTERED, BANNER, STACKED, SPLIT }
internal enum class TableHead { RULES, TINT, UNDERLINE, ACCENT_BAR, BOXED }
internal enum class Rows { LINES, ZEBRA, NONE, GRID }
internal enum class TotalStyle { BOXED, MODERN, DOUBLE, TINT, SIDEBAR }
internal enum class Deco { TOP_BAR, SIDE_RULE, DOUBLE_TOP, CORNER, BOTTOM_BAR, FRAME }

internal data class Style(
    val head: Head,
    val table: TableHead,
    val rows: Rows,
    val total: TotalStyle,
    val deco: Set<Deco> = emptySet(),
    val serif: Boolean = false,
    /** Black and grey only. */
    val mono: Boolean = false,
)

/**
 * All designs are on white and use colour only for thin lines, light tints and text,
 * so they look professional and print with very little ink.
 */
internal object Styles {
    fun of(t: TemplateId): Style = when (t) {
        TemplateId.CLASSIC -> Style(Head.CLASSIC, TableHead.RULES, Rows.LINES, TotalStyle.BOXED)
        TemplateId.MODERN -> Style(Head.MODERN, TableHead.TINT, Rows.LINES, TotalStyle.MODERN, setOf(Deco.TOP_BAR))
        TemplateId.MINIMAL -> Style(Head.MINIMAL, TableHead.UNDERLINE, Rows.LINES, TotalStyle.DOUBLE, mono = true)
        TemplateId.EXECUTIVE -> Style(Head.EXECUTIVE, TableHead.RULES, Rows.LINES, TotalStyle.DOUBLE, setOf(Deco.SIDE_RULE), serif = true)
        TemplateId.CORPORATE -> Style(Head.BANNER, TableHead.RULES, Rows.LINES, TotalStyle.BOXED)
        TemplateId.ELEGANT -> Style(Head.CENTERED, TableHead.UNDERLINE, Rows.NONE, TotalStyle.DOUBLE, setOf(Deco.DOUBLE_TOP), serif = true)
        TemplateId.SWISS -> Style(Head.SPLIT, TableHead.ACCENT_BAR, Rows.NONE, TotalStyle.SIDEBAR)
        TemplateId.BOLD -> Style(Head.MODERN, TableHead.TINT, Rows.ZEBRA, TotalStyle.TINT, setOf(Deco.TOP_BAR))
        TemplateId.STUDIO -> Style(Head.MINIMAL, TableHead.UNDERLINE, Rows.ZEBRA, TotalStyle.MODERN, setOf(Deco.CORNER))
        TemplateId.LEDGER -> Style(Head.CLASSIC, TableHead.BOXED, Rows.GRID, TotalStyle.BOXED)
        TemplateId.NORDIC -> Style(Head.CENTERED, TableHead.UNDERLINE, Rows.NONE, TotalStyle.TINT)
        TemplateId.HERITAGE -> Style(Head.CLASSIC, TableHead.RULES, Rows.LINES, TotalStyle.BOXED, setOf(Deco.SIDE_RULE), serif = true)
        TemplateId.FRESH -> Style(Head.BANNER, TableHead.TINT, Rows.ZEBRA, TotalStyle.TINT)
        TemplateId.CONSULTANT -> Style(Head.STACKED, TableHead.UNDERLINE, Rows.LINES, TotalStyle.DOUBLE)
        TemplateId.ARCHITECT -> Style(Head.SPLIT, TableHead.BOXED, Rows.LINES, TotalStyle.SIDEBAR, setOf(Deco.FRAME))
        TemplateId.MONOCHROME -> Style(Head.CLASSIC, TableHead.RULES, Rows.LINES, TotalStyle.BOXED, mono = true)
        TemplateId.BANNER -> Style(Head.BANNER, TableHead.ACCENT_BAR, Rows.LINES, TotalStyle.MODERN, setOf(Deco.BOTTOM_BAR))
        TemplateId.PREMIUM -> Style(Head.EXECUTIVE, TableHead.UNDERLINE, Rows.NONE, TotalStyle.DOUBLE, setOf(Deco.DOUBLE_TOP), serif = true)
        TemplateId.TECH -> Style(Head.MODERN, TableHead.ACCENT_BAR, Rows.ZEBRA, TotalStyle.SIDEBAR, setOf(Deco.CORNER))
        TemplateId.BOUTIQUE -> Style(Head.CENTERED, TableHead.TINT, Rows.NONE, TotalStyle.TINT, serif = true)
        TemplateId.SLATE -> Style(Head.STACKED, TableHead.TINT, Rows.LINES, TotalStyle.MODERN, setOf(Deco.BOTTOM_BAR), mono = true)
        TemplateId.FOLIO -> Style(Head.SPLIT, TableHead.UNDERLINE, Rows.LINES, TotalStyle.DOUBLE, serif = true)
        TemplateId.HORIZON -> Style(Head.BANNER, TableHead.RULES, Rows.LINES, TotalStyle.TINT, setOf(Deco.BOTTOM_BAR))
        TemplateId.SIGNATURE -> Style(Head.EXECUTIVE, TableHead.BOXED, Rows.GRID, TotalStyle.BOXED, setOf(Deco.FRAME), serif = true)
    }
}
