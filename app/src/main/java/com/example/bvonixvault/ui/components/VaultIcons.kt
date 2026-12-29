package com.example.bvonixvault.ui.components

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.dp

/**
 * Outline icon set for Bvonix Vault: 24 dp grid, 1.75 stroke, round caps.
 * The core Material icon set has no vault, key, fingerprint or cloud
 * glyphs, so these are drawn from SVG path data. Tint comes from the caller.
 */
object VaultIcons {
    private fun circle(cx: Float, cy: Float, r: Float) =
        "M${cx - r} $cy a$r $r 0 1 0 ${2 * r} 0 a$r $r 0 1 0 ${-2 * r} 0 z"

    private fun rrect(x: Float, y: Float, w: Float, h: Float, r: Float) =
        "M${x + r} $y h${w - 2 * r} a$r $r 0 0 1 $r $r v${h - 2 * r} a$r $r 0 0 1 ${-r} $r " +
            "h${-(w - 2 * r)} a$r $r 0 0 1 ${-r} ${-r} v${-(h - 2 * r)} a$r $r 0 0 1 $r ${-r} z"

    private fun outline(name: String, vararg paths: String): ImageVector {
        val builder = ImageVector.Builder(
            name = name,
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f,
        )
        paths.forEach { data ->
            builder.addPath(
                pathData = PathParser().parsePathString(data).toNodes(),
                fill = null,
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.75f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            )
        }
        return builder.build()
    }

    private const val SHIELD =
        "M12 3 L5 5.5 V11 c0 4.5 3 8 7 10 c4 -2 7 -5.5 7 -10 V5.5 z"

    private const val CLOUD =
        "M7 18 h10.5 a3.5 3.5 0 0 0 0.6 -6.95 A6 6 0 0 0 6.5 10.2 A4 4 0 0 0 7 18 z"

    val Home by lazy {
        outline(
            "Home",
            "M3 10.5 L12 3 L21 10.5 V20 a1 1 0 0 1 -1 1 h-5 v-6 H9 v6 H4 a1 1 0 0 1 -1 -1 z",
        )
    }
    val Vault by lazy {
        outline(
            "Vault",
            rrect(3f, 4f, 18f, 15f, 2f),
            circle(12f, 11.5f, 3f),
            "M12 11.5 h0.01",
            "M7 19 v2 M17 19 v2",
        )
    }
    val CloudUpload by lazy {
        outline("CloudUpload", CLOUD, "M12 15.5 V10.5 M9.7 12.6 L12 10.3 L14.3 12.6")
    }
    val CloudCheck by lazy {
        outline("CloudCheck", CLOUD, "M9.3 13.4 l2 2 l3.6 -3.8")
    }
    val Settings by lazy {
        outline(
            "Settings",
            "M4 7 h9 M17 7 h3 M4 17 h3 M11 17 h9",
            circle(15f, 7f, 2f),
            circle(9f, 17f, 2f),
        )
    }
    val Brand by lazy { outline("Bvonix", SHIELD, "M10 15 V8 h2.4 a1.75 1.75 0 0 1 0 3.5 H10 h2.8 a1.75 1.75 0 0 1 0 3.5 z") }
    val Shield by lazy { outline("Shield", SHIELD) }
    val ShieldCheck by lazy { outline("ShieldCheck", SHIELD, "M9 12 l2.2 2.2 L15 10.5") }
    val Lock by lazy {
        outline("Lock", rrect(5f, 11f, 14f, 10f, 2f), "M8 11 V8 a4 4 0 0 1 8 0 v3", "M12 15 v2")
    }
    val LockOpen by lazy {
        outline("LockOpen", rrect(5f, 11f, 14f, 10f, 2f), "M8 11 V8 a4 4 0 0 1 7.5 -1.9", "M12 15 v2")
    }
    val Key by lazy {
        outline(
            "Key",
            circle(8f, 15f, 4f),
            "M11 12 L20 3 M17 6 l2.5 2.5 M14.5 8.5 l2 2",
        )
    }
    val Fingerprint by lazy {
        outline(
            "Fingerprint",
            "M12 10 a2 2 0 0 0 -2 2 c0 1.02 -0.1 2.51 -0.26 4",
            "M14 13.12 c0 2.38 0 6.38 -1 8.88",
            "M17.29 21.02 c0.12 -0.6 0.43 -2.3 0.5 -3.02",
            "M2 12 a10 10 0 0 1 18 -6",
            "M2 16 h0.01",
            "M21.8 16 c0.2 -2 0.131 -5.354 0 -6",
            "M5 19.5 C5.5 18 6 15 6 12 a6 6 0 0 1 0.34 -2",
            "M8.65 22 c0.21 -0.66 0.45 -1.32 0.57 -2",
            "M9 6.8 a6 6 0 0 1 9 5.2 v2",
        )
    }
    val File by lazy {
        outline(
            "File",
            "M14 3 H7 a2 2 0 0 0 -2 2 v14 a2 2 0 0 0 2 2 h10 a2 2 0 0 0 2 -2 V8 z",
            "M14 3 v5 h5",
            "M9 13 h6 M9 17 h4",
        )
    }
    val FileBroken by lazy {
        outline(
            "FileBroken",
            "M14 3 H7 a2 2 0 0 0 -2 2 v14 a2 2 0 0 0 2 2 h10 a2 2 0 0 0 2 -2 V8 z",
            "M14 3 v5 h5",
            "M9.5 13 l5 5 M14.5 13 l-5 5",
        )
    }
    val Image by lazy {
        outline(
            "Image",
            rrect(3f, 4f, 18f, 16f, 2f),
            circle(9f, 10f, 1.5f),
            "M3 17 l5 -4 l4 3 l3 -2.5 l6 4.5",
        )
    }
    val Video by lazy {
        outline(
            "Video",
            rrect(3f, 5f, 18f, 14f, 2f),
            "M10 9.5 v5 l4.5 -2.5 z",
        )
    }
    val Play by lazy { outline("Play", "M8 5 v14 l11 -7 z") }
    val NoteLock by lazy {
        outline(
            "NoteLock",
            "M5 4 h14 a1 1 0 0 1 1 1 v9 l-6 6 H5 a1 1 0 0 1 -1 -1 V5 a1 1 0 0 1 1 -1 z",
            "M14 20 v-5 a1 1 0 0 1 1 -1 h5",
            "M8 9 h8 M8 13 h4",
        )
    }
    val IdCard by lazy {
        outline(
            "IdCard",
            rrect(3f, 5f, 18f, 14f, 2f),
            circle(8.5f, 11f, 2f),
            "M5.5 16 c0.6 -1.4 1.7 -2 3 -2 s2.4 0.6 3 2",
            "M14.5 10 h4 M14.5 14 h4",
        )
    }
    val Bank by lazy {
        outline(
            "Bank",
            "M3 10 L12 4 L21 10 z",
            "M5.5 10 v7 M9.8 10 v7 M14.2 10 v7 M18.5 10 v7",
            "M3 20 h18",
        )
    }
    val Card by lazy {
        outline("Card", rrect(3f, 6f, 18f, 12f, 2f), "M3 10 h18", "M6.5 14.5 h3")
    }
    val Grid by lazy {
        outline(
            "Grid",
            rrect(4f, 4f, 6.5f, 6.5f, 1.5f),
            rrect(13.5f, 4f, 6.5f, 6.5f, 1.5f),
            rrect(4f, 13.5f, 6.5f, 6.5f, 1.5f),
            rrect(13.5f, 13.5f, 6.5f, 6.5f, 1.5f),
        )
    }
    val Search by lazy { outline("Search", circle(11f, 11f, 6f), "M20 20 l-4.5 -4.5") }
    val Plus by lazy { outline("Plus", "M12 5 v14 M5 12 h14") }
    val Close by lazy { outline("Close", "M6 6 l12 12 M18 6 l-12 12") }
    val Check by lazy { outline("Check", "M5 12.5 l4.5 4.5 L19 7.5") }
    val CheckCircle by lazy {
        outline("CheckCircle", circle(12f, 12f, 9f), "M8.5 12.3 l2.5 2.5 l4.5 -5")
    }
    val ChevronRight by lazy { outline("ChevronRight", "M9 6 l6 6 l-6 6") }
    val ChevronDown by lazy { outline("ChevronDown", "M6 9 l6 6 l6 -6") }
    val ArrowBack by lazy { outline("ArrowBack", "M19 12 H5 M11 6 l-6 6 l6 6") }
    val Eye by lazy {
        outline(
            "Eye",
            "M2 12 s3.5 -7 10 -7 s10 7 10 7 s-3.5 7 -10 7 s-10 -7 -10 -7 z",
            circle(12f, 12f, 3f),
        )
    }
    val EyeOff by lazy {
        outline(
            "EyeOff",
            "M2 12 s3.5 -7 10 -7 s10 7 10 7 s-3.5 7 -10 7 s-10 -7 -10 -7 z",
            circle(12f, 12f, 3f),
            "M4 4 L20 20",
        )
    }
    val Copy by lazy {
        outline(
            "Copy",
            "M9 9 h10 a1 1 0 0 1 1 1 v10 a1 1 0 0 1 -1 1 H9 a1 1 0 0 1 -1 -1 V10 a1 1 0 0 1 1 -1 z",
            "M16 9 V5 a1 1 0 0 0 -1 -1 H5 a1 1 0 0 0 -1 1 v10 a1 1 0 0 0 1 1 h3",
        )
    }
    val Edit by lazy {
        outline(
            "Edit",
            "M4 20 h4 L19 9 a2.8 2.8 0 0 0 -4 -4 L4 16 z",
            "M13.5 6.5 l4 4",
        )
    }
    val Trash by lazy {
        outline(
            "Trash",
            "M4 7 h16 M10 11 v6 M14 11 v6 M6 7 l1 13 h10 l1 -13 M9 7 V4 h6 v3",
        )
    }
    val Info by lazy { outline("Info", circle(12f, 12f, 9f), "M12 11 v5 M12 8 h0.01") }
    val Warning by lazy {
        outline("Warning", "M12 3.5 L2.5 20 h19 z", "M12 10 v4.5 M12 17.3 h0.01")
    }
    val Folder by lazy {
        outline(
            "Folder",
            "M3 6 a1 1 0 0 1 1 -1 h5 l2 2 h9 a1 1 0 0 1 1 1 v10 a1 1 0 0 1 -1 1 H4 a1 1 0 0 1 -1 -1 z",
        )
    }
    val Download by lazy { outline("Download", "M12 4 v11 M8 11 l4 4 l4 -4 M5 20 h14") }
    val Upload by lazy { outline("Upload", "M12 15 V4 M8 8 l4 -4 l4 4 M5 20 h14") }
    val Swap by lazy {
        outline(
            "Swap",
            "M4 8 h13 M14 5 l3 3 l-3 3",
            "M20 16 H7 M10 13 l-3 3 l3 3",
        )
    }
    val Filter by lazy { outline("Filter", "M4 6 h16 M7 12 h10 M10 18 h4") }
    val Sort by lazy {
        outline("Sort", "M7 5 v14 M4 16 l3 3 l3 -3 M17 19 V5 M14 8 l3 -3 l3 3")
    }
    val MoreVert by lazy { outline("MoreVert", "M12 5 h0.01 M12 12 h0.01 M12 19 h0.01") }
    val Clock by lazy { outline("Clock", circle(12f, 12f, 9f), "M12 7 v5 l3 2") }
    val Phone by lazy {
        outline("Phone", rrect(7f, 3f, 10f, 18f, 2f), "M11 18 h2")
    }
    val Globe by lazy {
        outline(
            "Globe",
            circle(12f, 12f, 9f),
            "M3 12 h18",
            "M12 3 c3 3 3 15 0 18 c-3 -3 -3 -15 0 -18",
        )
    }
    val Link by lazy {
        outline(
            "Link",
            "M10 14 a4 4 0 0 0 5.7 0 l3 -3 a4 4 0 0 0 -5.7 -5.7 l-1 1",
            "M14 10 a4 4 0 0 0 -5.7 0 l-3 3 a4 4 0 0 0 5.7 5.7 l1 -1",
        )
    }
    val Calendar by lazy {
        outline("Calendar", rrect(4f, 5f, 16f, 15f, 2f), "M4 10 h16 M8 3 v4 M16 3 v4")
    }
    val Paperclip by lazy {
        outline(
            "Paperclip",
            "M20 11 l-8.5 8.5 a5 5 0 0 1 -7 -7 L13 4 a3.3 3.3 0 0 1 4.7 4.7 L9.2 17.2 a1.7 1.7 0 0 1 -2.4 -2.4 L14.5 7",
        )
    }
    val Star by lazy {
        outline(
            "Star",
            "M12 3 l2.7 5.6 l6.1 0.9 l-4.4 4.3 l1 6.1 L12 17 l-5.4 2.9 l1 -6.1 L3.2 9.5 l6.1 -0.9 z",
        )
    }
    val Heart by lazy {
        outline(
            "Heart",
            "M12 20 s-8 -4.8 -8 -11 a4.5 4.5 0 0 1 8 -2.8 A4.5 4.5 0 0 1 20 9 c0 6.2 -8 11 -8 11 z",
        )
    }
    val Medical by lazy {
        outline("Medical", "M10 3 h4 v7 h7 v4 h-7 v7 h-4 v-7 H3 v-4 h7 z")
    }
    val Briefcase by lazy {
        outline(
            "Briefcase",
            rrect(3f, 8f, 18f, 12f, 2f),
            "M9 8 V5 h6 v3",
            "M3 13 h18",
        )
    }
    val Car by lazy {
        outline(
            "Car",
            "M5 13 l1.5 -5 a2 2 0 0 1 1.9 -1.4 h7.2 a2 2 0 0 1 1.9 1.4 L19 13",
            rrect(3f, 13f, 18f, 5f, 1.5f),
            "M7 18 v2 M17 18 v2 M7 15.5 h0.01 M17 15.5 h0.01",
        )
    }
    val Plane by lazy {
        outline("Plane", "M21 3 L3 10.5 l7 3 l3 7 z", "M10 13.5 L21 3")
    }
    val Graduation by lazy {
        outline(
            "Graduation",
            "M2 9 l10 -5 l10 5 l-10 5 z",
            "M6 11.5 v4.5 c0 1.5 3 3 6 3 s6 -1.5 6 -3 v-4.5",
            "M22 9 v6",
        )
    }
    val Wifi by lazy {
        outline(
            "Wifi",
            "M2 9 a15 15 0 0 1 20 0",
            "M5.5 12.5 a10 10 0 0 1 13 0",
            "M9 16 a5 5 0 0 1 6 0",
            "M12 19.5 h0.01",
        )
    }
    val Receipt by lazy {
        outline(
            "Receipt",
            "M6 3 h12 v18 l-3 -2 l-3 2 l-3 -2 l-3 2 z",
            "M9 8 h6 M9 12 h6",
        )
    }
    val Storage by lazy {
        outline(
            "Storage",
            rrect(3f, 5f, 18f, 6f, 2f),
            rrect(3f, 13f, 18f, 6f, 2f),
            "M7 8 h0.01 M7 16 h0.01",
        )
    }

    /** Filled logo mark: a shield with a keyhole cut out of it. */
    val LogoMark by lazy {
        ImageVector.Builder(
            name = "LogoMark",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f,
        ).apply {
            addPath(
                pathData = PathParser().parsePathString(
                    "M12 2 L4 5 V11 c0 5 3.4 9.2 8 11 c4.6 -1.8 8 -6 8 -11 V5 z " +
                        "M14.2 10 a2.2 2.2 0 1 1 -4.4 0 a2.2 2.2 0 1 1 4.4 0 z " +
                        "M11.1 11.6 h1.8 l0.7 4.4 h-3.2 z",
                ).toNodes(),
                fill = SolidColor(Color.Black),
                pathFillType = PathFillType.EvenOdd,
            )
        }.build()
    }

    /** Icons a user can choose for a custom category. Keys are stored in the vault. */
    val categoryChoices: List<Pair<String, ImageVector>> by lazy {
        listOf(
            "home" to Home,
            "car" to Car,
            "plane" to Plane,
            "medical" to Medical,
            "graduation" to Graduation,
            "briefcase" to Briefcase,
            "heart" to Heart,
            "key" to Key,
            "wifi" to Wifi,
            "receipt" to Receipt,
            "folder" to Folder,
            "star" to Star,
            "image" to Image,
        )
    }

    fun forKey(key: String): ImageVector = when (key) {
        "idcard" -> IdCard
        "bank" -> Bank
        "card" -> Card
        "file" -> File
        "notelock" -> NoteLock
        "grid" -> Grid
        else -> categoryChoices.firstOrNull { it.first == key }?.second ?: Folder
    }
}
