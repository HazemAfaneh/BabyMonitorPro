package com.hazemafaneh.babymonitorpro.ui.icons

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathBuilder
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.graphics.vector.group
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * The app's own line icons. Six of them, and no more.
 *
 * Each is built from circles and a single path, drawn to a 24dp square at 1.8dp of stroke,
 * so they survive being rendered at 20dp on a phone held at arm's length in a dark room.
 * That constraint is why there are circles rather than detail: a teddy with a stitched nose
 * is a smudge at 20dp.
 *
 * They are never used *instead of* a label — every one of them sits beside a word. A
 * half-asleep parent reads the word; the icon is what makes the screen feel like it was
 * made for their kid rather than for a network appliance. And none of them appears on an
 * error: a fault is the one moment this app has nothing charming to say.
 *
 * Drawn in black and tinted at the call site — `Icon` lays a `ColorFilter` over the whole
 * vector, so the colours baked in here never reach the screen.
 */
object BmpIcons {

    /**
     * The app itself, and this camera.
     *
     * App mark, camera identity, the discovered-camera rows, the live-view bar — the four
     * places a parent needs to know *which device* they are looking at.
     *
     * The same cot as the launcher icon, the notifications and the television banner. It used
     * to be a teddy drawn here by hand, which meant the app had two marks: a cot on the home
     * screen and in the shade, a bear everywhere inside. Neither was wrong and together they
     * were worse than either, because a mark's whole job is to be recognised as the same thing
     * twice.
     *
     * Byte for byte the launcher's own path, so the mark on a home screen and the mark inside
     * the app are the same drawing rather than two drawings of the same idea.
     *
     * Material Symbols are published on a 960x960 grid whose y runs from -960 to 0, so a group
     * places the art rather than the coordinates being rewritten — swapping in another symbol
     * is then one string. It is a filled silhouette where the rest of this set is line work,
     * which is the trade: the mark matches the icon exactly, and it reads heavier than the
     * teddy did beside it.
     */
    val Crib: ImageVector by lazy {
        ImageVector.Builder(
            name = "Crib",
            defaultWidth = ICON_SIZE.dp,
            defaultHeight = ICON_SIZE.dp,
            viewportWidth = SYMBOL_GRID,
            viewportHeight = SYMBOL_GRID,
        ).apply {
            group(translationY = SYMBOL_GRID) {
                addPath(pathData = addPathNodes(COT_PATH), fill = SolidColor(Color.Black))
            }
        }.build()
    }

    /**
     * Viewer, and night.
     *
     * The outline form is the night switch while night is off; [MoonFilled] is the same
     * crescent solid, which is what "on" looks like. Two forms of one shape rather than two
     * icons: the parent is toggling a thing, not choosing between two.
     */
    val Moon: ImageVector by lazy { moon(filled = false) }

    /** Night is on. */
    val MoonFilled: ImageVector by lazy { moon(filled = true) }

    /** Pairing — the "pair another device" card. Three toes and a heel. */
    val Footprint: ImageVector by lazy {
        bmpIcon("Footprint") {
            strokePath {
                moveTo(12f, 20.5f)
                curveToRelative(-3.6f, 0f, -6f, -1.6f, -6f, -4f)
                curveToRelative(0f, -1.7f, 1f, -2.6f, 1f, -4.4f)
                curveTo(7f, 8.4f, 9.2f, 6f, 12f, 6f)
                reflectiveCurveToRelative(5f, 2.4f, 5f, 6.1f)
                curveToRelative(0f, 1.8f, 1f, 2.7f, 1f, 4.4f)
                curveToRelative(0f, 2.4f, -2.4f, 4f, -6f, 4f)
                close()
                circle(7.2f, 4.4f, 1.5f)
                circle(11f, 3.2f, 1.5f)
                circle(14.9f, 3.6f, 1.5f)
            }
        }
    }

    /** Sound and alerts — the microphone row, the sound meter, the alert banner. */
    val Rattle: ImageVector by lazy {
        bmpIcon("Rattle") {
            strokePath {
                circle(9f, 15f, 5f)
                moveTo(12.5f, 11.5f)
                lineToRelative(5f, -5f)
                circle(19f, 5f, 2f)
                // The two ticks on the bell. They are what stop it reading as a magnifier.
                moveTo(7f, 13.5f)
                lineToRelative(1f, 1f)
                moveTo(11f, 13f)
                lineToRelative(1f, 1f)
            }
        }
    }

    /** Privacy — every "on your WiFi" line, and nowhere else. */
    val Shield: ImageVector by lazy {
        bmpIcon("Shield") {
            strokePath {
                moveTo(12f, 21f)
                curveToRelative(-4.5f, -2.6f, -7f, -5.6f, -7f, -9.4f)
                verticalLineTo(6.2f)
                lineTo(12f, 3.4f)
                lineToRelative(7f, 2.8f)
                verticalLineToRelative(5.4f)
                curveToRelative(0f, 3.8f, -2.5f, 6.8f, -7f, 9.4f)
                close()
                moveTo(9.3f, 11.9f)
                lineToRelative(2f, 2f)
                lineToRelative(3.4f, -3.6f)
            }
        }
    }

    /**
     * A camera. The role picker's Camera card, and the lens row in camera settings.
     *
     * Not a baby icon and not from Material either: the design reference draws its own
     * camcorder, which is the reason this app still has no icon dependency. The functional
     * glyphs the spec names as "Material core" — `Close`, `ContentCopy`, `VolumeUp` and the
     * rest — are not on the classpath, and the app uses words for those instead.
     */
    val Camera: ImageVector by lazy {
        bmpIcon("Camera") {
            strokePath {
                roundRect(3f, 7f, 13f, 11f, 3f)
                // The lens barrel, pointing right — the wedge is what separates a camera
                // from a rectangle with a dot in it.
                moveTo(16f, 12.5f)
                lineToRelative(4.5f, -3f)
                verticalLineToRelative(7f)
                close()
                circle(9.5f, 12.5f, 2.4f)
            }
        }
    }

    /**
     * Discovery — the find-a-camera empty state.
     *
     * The design boards label this one "Nursery", which is what it means; it is a house
     * because that is what a house looks like at 24dp.
     */
    val House: ImageVector by lazy {
        bmpIcon("House") {
            strokePath {
                moveTo(4f, 19f)
                verticalLineTo(9.5f)
                lineTo(12f, 4f)
                lineToRelative(8f, 5.5f)
                verticalLineTo(19f)
                arcToRelative(1.5f, 1.5f, 0f, isMoreThanHalf = false, isPositiveArc = true, -1.5f, 1.5f)
                horizontalLineToRelative(-13f)
                arcTo(1.5f, 1.5f, 0f, isMoreThanHalf = false, isPositiveArc = true, 4f, 19f)
                close()
                // The door, left open at the top — a closed rectangle here reads as a window.
                moveTo(9.5f, 20.5f)
                verticalLineToRelative(-5f)
                horizontalLineToRelative(5f)
                verticalLineToRelative(5f)
            }
        }
    }

    /** Leave the live view. A cross, because at this size a word is three buttons wide. */
    val Close: ImageVector by lazy {
        bmpIcon("Close") {
            strokePath {
                moveTo(7f, 7f)
                lineTo(17f, 17f)
                moveTo(17f, 7f)
                lineTo(7f, 17f)
            }
        }
    }

    /**
     * Shrink the picture into the popup window.
     *
     * The platform glyph: the screen as an outline, with the small window it becomes drawn
     * solid in the corner it lands in. Solid rather than stroked because two nested outlines
     * at 20dp read as one thick rectangle.
     */
    val Popup: ImageVector by lazy {
        bmpIcon("Popup") {
            strokePath {
                moveTo(4f, 6.5f)
                lineTo(20f, 6.5f)
                moveTo(4f, 6.5f)
                lineTo(4f, 17.5f)
                moveTo(4f, 17.5f)
                lineTo(11f, 17.5f)
                moveTo(20f, 6.5f)
                lineTo(20f, 11f)
            }
            solidPath {
                moveTo(12.5f, 12.5f)
                lineTo(21f, 12.5f)
                lineTo(21f, 18.5f)
                lineTo(12.5f, 18.5f)
                close()
            }
        }
    }

    /** Give the picture the whole window: four corners, pulled outwards. */
    val Expand: ImageVector by lazy {
        bmpIcon("Expand") {
            strokePath {
                moveTo(9f, 4.5f); lineTo(4.5f, 4.5f); lineTo(4.5f, 9f)
                moveTo(15f, 4.5f); lineTo(19.5f, 4.5f); lineTo(19.5f, 9f)
                moveTo(9f, 19.5f); lineTo(4.5f, 19.5f); lineTo(4.5f, 15f)
                moveTo(15f, 19.5f); lineTo(19.5f, 19.5f); lineTo(19.5f, 15f)
            }
        }
    }

    /** And back beside the list: the same corners, pointing in. */
    val Shrink: ImageVector by lazy {
        bmpIcon("Shrink") {
            strokePath {
                moveTo(9f, 4.5f); lineTo(9f, 9f); lineTo(4.5f, 9f)
                moveTo(15f, 4.5f); lineTo(15f, 9f); lineTo(19.5f, 9f)
                moveTo(9f, 19.5f); lineTo(9f, 15f); lineTo(4.5f, 15f)
                moveTo(15f, 19.5f); lineTo(15f, 15f); lineTo(19.5f, 15f)
            }
        }
    }

    /** Pan the zoomed picture. Four of one shape, because a remote has four directions. */
    val ArrowUp: ImageVector by lazy { arrow(0f) }
    val ArrowRight: ImageVector by lazy { arrow(90f) }
    val ArrowDown: ImageVector by lazy { arrow(180f) }
    val ArrowLeft: ImageVector by lazy { arrow(270f) }

    /**
     * Zoom in and out — the television's answer to a pinch.
     *
     * A magnifier with a plus or a minus in it. The lens is a circle and the handle a short
     * stroke, which is as much detail as survives at 20dp; the sign inside is what separates
     * the two, so it is drawn heavier than the glass around it.
     */
    val ZoomIn: ImageVector by lazy { magnifier(plus = true) }

    /** The other half of the pair. */
    val ZoomOut: ImageVector by lazy { magnifier(plus = false) }

    /**
     * Turn the picture — the viewer's rotate control.
     *
     * An arc with an arrowhead, which is the one rotation glyph that still reads at 20dp.
     * A full circle with a gap reads as a loading spinner, and this control is neither
     * loading nor waiting for anything.
     */
    val Rotate: ImageVector by lazy {
        bmpIcon("Rotate") {
            strokePath {
                // Three quarters of a circle, open at the top right.
                moveTo(19.5f, 8.5f)
                arcTo(8f, 8f, 0f, isMoreThanHalf = true, isPositiveArc = true, 15.5f, 4.8f)
            }
            // The arrowhead, solid so it survives the stroke width.
            solidPath {
                moveTo(20.6f, 9.6f)
                lineTo(14.6f, 8.2f)
                lineTo(19.0f, 3.6f)
                close()
            }
        }
    }

    /**
     * Settings — the home screen's second tab.
     *
     * Three sliders rather than a gear. A gear at 18dp on a television seen from three metres
     * is a grey disc, and this set has no teeth small enough to survive the stroke width; two
     * lines and a knob each read at any size. It also happens to be what the screen contains.
     */
    val Sliders: ImageVector by lazy {
        bmpIcon("Sliders") {
            strokePath {
                moveTo(4f, 7f)
                horizontalLineTo(20f)
                moveTo(4f, 12f)
                horizontalLineTo(20f)
                moveTo(4f, 17f)
                horizontalLineTo(20f)
            }
            // The knobs, solid so they stay distinct from the rails they sit on. Staggered,
            // because three knobs in a column reads as a single vertical line.
            solidPath {
                circle(9f, 7f, 2.1f)
                circle(15f, 12f, 2.1f)
                circle(7.5f, 17f, 2.1f)
            }
        }
    }
}

/**
 * A chevron pointing [degrees] clockwise from up.
 *
 * Drawn four times rather than rotated at the call site, so each one is a plain ImageVector
 * that behaves like every other icon in the set — and a rotation modifier on a focusable
 * button is one more thing to go wrong on a television.
 */
private fun arrow(degrees: Float): ImageVector = bmpIcon("Arrow$degrees") {
    val radians = degrees * PI.toFloat() / 180f
    val cosine = cos(radians)
    val sine = sin(radians)
    // Rotate each point about the 12,12 centre.
    fun x(px: Float, py: Float) = 12f + (px - 12f) * cosine - (py - 12f) * sine
    fun y(px: Float, py: Float) = 12f + (px - 12f) * sine + (py - 12f) * cosine

    strokePath {
        moveTo(x(6f, 14.5f), y(6f, 14.5f))
        lineTo(x(12f, 8.5f), y(12f, 8.5f))
        lineTo(x(18f, 14.5f), y(18f, 14.5f))
    }
}

private fun magnifier(plus: Boolean): ImageVector =
    bmpIcon(if (plus) "ZoomIn" else "ZoomOut") {
        strokePath {
            circle(11f, 11f, 6.4f)
            // The handle, running out of the glass at the usual angle.
            moveTo(15.8f, 15.8f)
            lineTo(20.5f, 20.5f)
            // The sign inside: a bar, and a second one crossing it when zooming in.
            moveTo(8.2f, 11f)
            horizontalLineTo(13.8f)
            if (plus) {
                moveTo(11f, 8.2f)
                verticalLineTo(13.8f)
            }
        }
    }

private fun moon(filled: Boolean): ImageVector =
    bmpIcon(if (filled) "MoonFilled" else "Moon") {
        // The crescent, filled when night is on, so the switch reads as a state at a glance
        // rather than as a second, differently-drawn icon.
        if (filled) solidPath { crescent() } else strokePath { crescent() }
        // The spark beside it is always solid — at 1.8dp of stroke it would close into a
        // blob anyway, and it is what stops the crescent reading as a loading spinner.
        solidPath { spark() }
    }

private fun PathBuilder.crescent() {
    moveTo(19f, 14.5f)
    arcTo(7.5f, 7.5f, 0f, isMoreThanHalf = false, isPositiveArc = true, 9.5f, 5f)
    arcToRelative(7.5f, 7.5f, 0f, isMoreThanHalf = true, isPositiveArc = false, 9.5f, 9.5f)
    close()
}

private fun PathBuilder.spark() {
    moveTo(6.8f, 4.6f)
    lineToRelative(0.7f, 1.9f)
    lineToRelative(1.9f, 0.7f)
    lineToRelative(-1.9f, 0.7f)
    lineToRelative(-0.7f, 1.9f)
    lineToRelative(-0.7f, -1.9f)
    lineTo(4.2f, 7.2f)
    lineToRelative(1.9f, -0.7f)
    close()
}

/**
 * A circle, as a subpath.
 *
 * Two half-arcs, which is the same construction an `<circle>` element compiles down to.
 * Written out here because [PathBuilder] has no circle of its own and four of the six icons
 * are mostly circles.
 */
private fun PathBuilder.circle(centreX: Float, centreY: Float, radius: Float) {
    moveTo(centreX - radius, centreY)
    arcToRelative(radius, radius, 0f, isMoreThanHalf = true, isPositiveArc = false, radius * 2, 0f)
    arcToRelative(radius, radius, 0f, isMoreThanHalf = true, isPositiveArc = false, -radius * 2, 0f)
    close()
}

/** A rounded rectangle, as a subpath — the shape an `<rect rx>` element compiles to. */
private fun PathBuilder.roundRect(x: Float, y: Float, width: Float, height: Float, radius: Float) {
    moveTo(x + radius, y)
    horizontalLineTo(x + width - radius)
    arcTo(radius, radius, 0f, isMoreThanHalf = false, isPositiveArc = true, x + width, y + radius)
    verticalLineTo(y + height - radius)
    arcTo(
        radius, radius, 0f,
        isMoreThanHalf = false, isPositiveArc = true,
        x + width - radius, y + height,
    )
    horizontalLineTo(x + radius)
    arcTo(radius, radius, 0f, isMoreThanHalf = false, isPositiveArc = true, x, y + height - radius)
    verticalLineTo(y + radius)
    arcTo(radius, radius, 0f, isMoreThanHalf = false, isPositiveArc = true, x + radius, y)
    close()
}

/** 24dp square — the one geometry every icon in the set is drawn to. */
private fun bmpIcon(name: String, paths: ImageVector.Builder.() -> Unit): ImageVector =
    ImageVector.Builder(
        name = name,
        defaultWidth = ICON_SIZE.dp,
        defaultHeight = ICON_SIZE.dp,
        viewportWidth = ICON_SIZE,
        viewportHeight = ICON_SIZE,
    ).apply(paths).build()

/**
 * A drawn line.
 *
 * Round caps, miter joins — the same pair the design reference uses. Round joins were the
 * obvious guess for a nursery app and they are wrong here: they round off the shield's
 * point and the roof's apex, which are the two features that make those two shapes
 * readable at all at 20dp.
 */
private fun ImageVector.Builder.strokePath(block: PathBuilder.() -> Unit) {
    path(
        fill = null,
        stroke = SolidColor(Color.Black),
        strokeLineWidth = STROKE_WIDTH,
        strokeLineCap = StrokeCap.Round,
        pathBuilder = block,
    )
}

/** A filled shape — the details that would close up if they were stroked. */
private fun ImageVector.Builder.solidPath(block: PathBuilder.() -> Unit) {
    path(fill = SolidColor(Color.Black), pathBuilder = block)
}

private const val ICON_SIZE = 24f

/** Material Symbols' canvas. See [BmpIcons.Crib]. */
private const val SYMBOL_GRID = 960f

/** `crib` from Material Symbols (Apache 2.0) — the launcher icon's path, unchanged. */
private const val COT_PATH =
    "M480-80q-69 0-132.5-23T230-168q-14-11-15-28.5t11-29.5q12-12 28.5-12t30.5 11q8 7 17 13t18 " +
        "11v-117h-80q-33 0-56.5-23.5T160-400v-240q0-66 47-113t113-47h120q17 0 28.5 11.5T480-760" +
        "v160h240q33 0 56.5 23.5T800-520v120q0 33-23.5 56.5T720-320h-80v117q10-6 19-12t18-13q13" +
        "-11 30-10t28 12q12 12 11 28.5T732-170q-54 43-118.5 66.5T480-80Zm0-80q20 0 40-2.5t40-7." +
        "5v-150H400v150q20 5 40 7.5t40 2.5Z"


/** 1.8dp at 24dp. Thin enough to read as a line drawing, thick enough to survive at 20dp. */
private const val STROKE_WIDTH = 1.8f
