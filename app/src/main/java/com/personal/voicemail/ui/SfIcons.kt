package com.personal.voicemail.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.dp

/**
 * Hand-drawn thin-line icons in the style of SF Symbols (24 x 24 grid, rounded caps). Tinted by the Icon that shows them.
 */
object Sf {
    private fun build(name: String, block: ImageVector.Builder.() -> Unit): ImageVector =
        ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f).apply(block).build()

    private fun ImageVector.Builder.line(d: String, width: Float = 1.6f) {
        addPath(
            PathParser().parsePathString(d).toNodes(), stroke = SolidColor(Color.Black), strokeLineWidth = width,
            strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round
        )
    }

    private fun ImageVector.Builder.solid(d: String) {
        addPath(PathParser().parsePathString(d).toNodes(), fill = SolidColor(Color.Black))
    }

    private const val RING = "M12 2.8a9.2 9.2 0 1 0 0 18.4a9.2 9.2 0 1 0 0-18.4z"
    private const val STAR = "M12 3.2l2.6 5.5 6 .8-4.4 4.2 1.1 6-5.3-2.9-5.3 2.9 1.1-6L3.4 9.5l6-.8z"

    val Back = build("back") { line("M15 4.5 7.5 12l7.5 7.5", 2.4f) }
    val Chevron = build("chevron") { line("m9 5 7 7-7 7", 2.2f) }
    val Plus = build("plus") { line("M12 5v14M5 12h14", 2.2f) }
    val Close = build("close") { line("M6 6l12 12M18 6 6 18", 2f) }
    val Check = build("check") { line("m5 12.5 5 5L19 7", 2.4f) }
    val CheckCircle = build("checkCircle") { line(RING); line("m8 12.2 2.7 2.8L16 9.5") }
    val MoreCircle = build("moreCircle") {
        line(RING)
        solid("M7.8 11a1 1 0 1 0 0 2a1 1 0 1 0 0-2zM12 11a1 1 0 1 0 0 2a1 1 0 1 0 0-2zM16.2 11a1 1 0 1 0 0 2a1 1 0 1 0 0-2z")
    }
    val Star = build("star") { line(STAR, 1.7f) }
    val StarFilled = build("starFilled") { solid(STAR); line(STAR, 1.7f) }
    val Share = build("share") { line("M12 15V3M8 7l4-4 4 4M6 11H5a1 1 0 0 0-1 1v8a1 1 0 0 0 1 1h14a1 1 0 0 0 1-1v-8a1 1 0 0 0-1-1h-1") }
    val Trash = build("trash") { line("M4 7h16M9.5 7V4.5h5V7M6 7l.9 12.5h10.2L18 7M10 11v5M14 11v5") }
    val AddToList = build("addToList") {
        line("M12.5 8a3.5 3.5 0 1 0-7 0 3.5 3.5 0 0 0 7 0z"); line("M2.5 20c0-3.6 2.9-6 6.5-6s6.5 2.4 6.5 6M19 8v6M16 11h6")
    }
    val Merge = build("merge") { line("M7 4v5a5 5 0 0 0 5 5 5 5 0 0 1 5 5v1M17 4v5a5 5 0 0 1-5 5M4.5 6.5 7 4l2.5 2.5") }
    val Qr = build("qr") { line("M3 3h7v7H3zM14 3h7v7h-7zM3 14h7v7H3zM14 14h3v3h-3zM20 14v3M14 20h3M20 20h1") }
    val AddHome = build("addHome") { line("M3 5h18v14H3zM12 9v6M9 12h6") }
    val Bell = build("bell") { line("M18 8a6 6 0 0 0-12 0c0 7-3 9-3 9h18s-3-2-3-9M13.7 21a2 2 0 0 1-3.4 0") }
    val Voicemail = build("voicemail") { line("M7 8.6a3.4 3.4 0 1 0 0 6.8 3.4 3.4 0 0 0 0-6.8zM17 8.6a3.4 3.4 0 1 0 0 6.8 3.4 3.4 0 0 0 0-6.8zM7 15.4h10") }
    val MoveTo = build("moveTo") { line("M3 12h18M15 6l6 6-6 6") }
    val CopyTo = build("copyTo") { line("M9 9h11v11H9zM5 15H4V4h11v1") }
    val Unlink = build("unlink") { line("M10 14a4 4 0 0 1 0-6l2-2a4 4 0 0 1 6 6M14 10a4 4 0 0 1 0 6l-2 2a4 4 0 0 1-6-6M4 4l16 16") }
    val Block = build("block") { line("M12 2.8a9.2 9.2 0 1 0 0 18.4a9.2 9.2 0 1 0 0-18.4zM5.5 5.5l13 13") }
    val Copy = build("copy") { line("M9 9h11v11H9zM5 15H4V4h11v1") }
    val Edit = build("edit") { line("M12 20h9M16.5 3.5a2.1 2.1 0 0 1 3 3L7 19l-4 1 1-4z") }
    val Restore = build("restore") { line("M3.5 12a8.5 8.5 0 1 0 2.6-6.1L3.5 8.5M3.5 3.5v5h5M12 8v4.5l3 1.8") }
    val Person = build("person") { solid("M12 3.8a4.2 4.2 0 1 0 0 8.4a4.2 4.2 0 0 0 0-8.4zM3.8 21c0-4.4 3.6-7 8.2-7s8.2 2.6 8.2 7z") }
    val Group = build("group") {
        line("M9 4.5a3.5 3.5 0 1 0 0 7 3.5 3.5 0 0 0 0-7zM2.5 20c0-3.6 2.9-6 6.5-6s6.5 2.4 6.5 6M16 4.7a3.5 3.5 0 0 1 0 6.6M18 14.3c2.2.7 3.5 2.6 3.5 5.7")
    }
    val Search = build("search") { line("M10.5 4a6.5 6.5 0 1 0 0 13 6.5 6.5 0 0 0 0-13zM20 20l-4.8-4.8", 2f) }
    val Download = build("download") { line("M12 3v12M8 11l4 4 4-4M5 20h14") }
    val Upload = build("upload") { line("M12 15V3M8 7l4-4 4 4M5 20h14") }
    val Speed = build("speed") {
        solid("M6 3.5a1.8 1.8 0 1 0 0 3.6 1.8 1.8 0 0 0 0-3.6zM12 3.5a1.8 1.8 0 1 0 0 3.6 1.8 1.8 0 0 0 0-3.6zM18 3.5a1.8 1.8 0 1 0 0 3.6 1.8 1.8 0 0 0 0-3.6zM6 9.5a1.8 1.8 0 1 0 0 3.6 1.8 1.8 0 0 0 0-3.6zM12 9.5a1.8 1.8 0 1 0 0 3.6 1.8 1.8 0 0 0 0-3.6zM18 9.5a1.8 1.8 0 1 0 0 3.6 1.8 1.8 0 0 0 0-3.6zM6 15.5a1.8 1.8 0 1 0 0 3.6 1.8 1.8 0 0 0 0-3.6zM12 15.5a1.8 1.8 0 1 0 0 3.6 1.8 1.8 0 0 0 0-3.6zM18 15.5a1.8 1.8 0 1 0 0 3.6 1.8 1.8 0 0 0 0-3.6z")
    }
    val Settings = build("settings") { line("M4 7h10M18 7h2M4 17h2M10 17h10M16 4v6M8 14v6") }

    // Solid glyphs for the four action tiles
    val Message = build("message") {
        solid("M12 3C6.5 3 2 6.6 2 11c0 2.4 1.3 4.5 3.4 6-.2 1.3-.8 2.5-1.7 3.5a.5.5 0 0 0 .5.8c2-.3 3.7-1.1 4.9-2.1.9.2 1.9.3 2.9.3 5.5 0 10-3.6 10-8S17.5 3 12 3z")
    }
    val Phone = build("phone") {
        solid("M6.6 10.8a15 15 0 0 0 6.6 6.6l2.2-2.2a1 1 0 0 1 1-.3 11.4 11.4 0 0 0 3.6.6 1 1 0 0 1 1 1V20a1 1 0 0 1-1 1A17 17 0 0 1 3 4a1 1 0 0 1 1-1h3.5a1 1 0 0 1 1 1c0 1.3.2 2.5.6 3.6a1 1 0 0 1-.3 1z")
    }
    val Video = build("video") {
        solid("M2 7a3 3 0 0 1 3-3h9a3 3 0 0 1 3 3v10a3 3 0 0 1-3 3H5a3 3 0 0 1-3-3zM18.5 10.4l3.6-2.5a.8.8 0 0 1 1.2.7v6.8a.8.8 0 0 1-1.2.7l-3.6-2.5z")
    }
    val Mail = build("mail") {
        solid("M3 5.5A2.5 2.5 0 0 1 5.5 3h13A2.5 2.5 0 0 1 21 5.5v.3l-9 5.9-9-5.9zM3 8.2v9.3A2.5 2.5 0 0 0 5.5 20h13a2.5 2.5 0 0 0 2.5-2.5V8.2l-8.4 5.5a1.2 1.2 0 0 1-1.2 0z")
    }
}
