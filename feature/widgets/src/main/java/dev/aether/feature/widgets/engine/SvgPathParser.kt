package dev.aether.feature.widgets.engine

import android.graphics.Path
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tan

internal object SvgPathParser {

    fun parse(pathData: String): Path {
        val path = Path()
        val len = pathData.length
        var idx = 0

        var currX = 0f
        var currY = 0f
        var startX = 0f
        var startY = 0f
        var lastCtrlX = 0f
        var lastCtrlY = 0f
        var lastCmd = ' '
        var cmd = ' '

        fun skipDelimiters() {
            while (idx < len) {
                val c = pathData[idx]
                if (c == ' ' || c == ',' || c == '\t' || c == '\n' || c == '\r') {
                    idx++
                } else {
                    break
                }
            }
        }

        fun hasNextNumber(): Boolean {
            skipDelimiters()
            if (idx >= len) return false
            val c = pathData[idx]
            return c in '0'..'9' || c == '+' || c == '-' || c == '.'
        }

        fun nextFloat(): Float {
            skipDelimiters()
            val start = idx
            if (idx < len && (pathData[idx] == '+' || pathData[idx] == '-')) idx++
            var seenDot = false
            var seenExp = false
            while (idx < len) {
                val c = pathData[idx]
                when {
                    c in '0'..'9' -> idx++
                    c == '.' && !seenDot && !seenExp -> {
                        seenDot = true
                        idx++
                    }
                    (c == 'e' || c == 'E') && !seenExp -> {
                        seenExp = true
                        idx++
                        if (idx < len && (pathData[idx] == '+' || pathData[idx] == '-')) idx++
                    }
                    else -> break
                }
            }
            if (idx == start) return 0f
            return pathData.substring(start, idx).toFloatOrNull() ?: 0f
        }

        fun nextFlag(): Boolean {
            skipDelimiters()
            if (idx >= len) return false
            val c = pathData[idx]
            if (c == '0' || c == '1') {
                idx++
                return c == '1'
            }
            return nextFloat() != 0f
        }

        while (idx < len) {
            skipDelimiters()
            if (idx >= len) break
            val ch = pathData[idx]
            if (ch.isLetter()) {
                cmd = ch
                idx++
            } else if (cmd == ' ') {
                break
            }

            when (cmd) {
                'M', 'm' -> {
                    var first = true
                    while (hasNextNumber()) {
                        val x = nextFloat()
                        val y = nextFloat()
                        val absX = if (cmd == 'm') currX + x else x
                        val absY = if (cmd == 'm') currY + y else y
                        if (first) {
                            path.moveTo(absX, absY)
                            startX = absX
                            startY = absY
                            first = false
                        } else {
                            path.lineTo(absX, absY)
                        }
                        currX = absX
                        currY = absY
                        lastCtrlX = currX
                        lastCtrlY = currY
                    }
                    lastCmd = cmd
                }

                'L', 'l' -> {
                    while (hasNextNumber()) {
                        val x = nextFloat()
                        val y = nextFloat()
                        currX = if (cmd == 'l') currX + x else x
                        currY = if (cmd == 'l') currY + y else y
                        path.lineTo(currX, currY)
                        lastCtrlX = currX
                        lastCtrlY = currY
                    }
                    lastCmd = cmd
                }

                'H', 'h' -> {
                    while (hasNextNumber()) {
                        val x = nextFloat()
                        currX = if (cmd == 'h') currX + x else x
                        path.lineTo(currX, currY)
                        lastCtrlX = currX
                        lastCtrlY = currY
                    }
                    lastCmd = cmd
                }

                'V', 'v' -> {
                    while (hasNextNumber()) {
                        val y = nextFloat()
                        currY = if (cmd == 'v') currY + y else y
                        path.lineTo(currX, currY)
                        lastCtrlX = currX
                        lastCtrlY = currY
                    }
                    lastCmd = cmd
                }

                'C', 'c' -> {
                    while (hasNextNumber()) {
                        val x1 = nextFloat()
                        val y1 = nextFloat()
                        val x2 = nextFloat()
                        val y2 = nextFloat()
                        val x = nextFloat()
                        val y = nextFloat()
                        val rel = cmd == 'c'
                        val ax1 = if (rel) currX + x1 else x1
                        val ay1 = if (rel) currY + y1 else y1
                        val ax2 = if (rel) currX + x2 else x2
                        val ay2 = if (rel) currY + y2 else y2
                        val ax = if (rel) currX + x else x
                        val ay = if (rel) currY + y else y
                        path.cubicTo(ax1, ay1, ax2, ay2, ax, ay)
                        lastCtrlX = ax2
                        lastCtrlY = ay2
                        currX = ax
                        currY = ay
                    }
                    lastCmd = cmd
                }

                'S', 's' -> {
                    while (hasNextNumber()) {
                        val x2 = nextFloat()
                        val y2 = nextFloat()
                        val x = nextFloat()
                        val y = nextFloat()
                        val ax1 = if (lastCmd in "CcSs") 2f * currX - lastCtrlX else currX
                        val ay1 = if (lastCmd in "CcSs") 2f * currY - lastCtrlY else currY
                        val rel = cmd == 's'
                        val ax2 = if (rel) currX + x2 else x2
                        val ay2 = if (rel) currY + y2 else y2
                        val ax = if (rel) currX + x else x
                        val ay = if (rel) currY + y else y
                        path.cubicTo(ax1, ay1, ax2, ay2, ax, ay)
                        lastCtrlX = ax2
                        lastCtrlY = ay2
                        currX = ax
                        currY = ay
                        lastCmd = cmd
                    }
                }

                'Q', 'q' -> {
                    while (hasNextNumber()) {
                        val x1 = nextFloat()
                        val y1 = nextFloat()
                        val x = nextFloat()
                        val y = nextFloat()
                        val rel = cmd == 'q'
                        val ax1 = if (rel) currX + x1 else x1
                        val ay1 = if (rel) currY + y1 else y1
                        val ax = if (rel) currX + x else x
                        val ay = if (rel) currY + y else y
                        path.quadTo(ax1, ay1, ax, ay)
                        lastCtrlX = ax1
                        lastCtrlY = ay1
                        currX = ax
                        currY = ay
                    }
                    lastCmd = cmd
                }

                'T', 't' -> {
                    while (hasNextNumber()) {
                        val x = nextFloat()
                        val y = nextFloat()
                        val ax1 = if (lastCmd in "QqTt") 2f * currX - lastCtrlX else currX
                        val ay1 = if (lastCmd in "QqTt") 2f * currY - lastCtrlY else currY
                        val rel = cmd == 't'
                        val ax = if (rel) currX + x else x
                        val ay = if (rel) currY + y else y
                        path.quadTo(ax1, ay1, ax, ay)
                        lastCtrlX = ax1
                        lastCtrlY = ay1
                        currX = ax
                        currY = ay
                        lastCmd = cmd
                    }
                }

                'A', 'a' -> {
                    while (hasNextNumber()) {
                        val rx = nextFloat()
                        val ry = nextFloat()
                        val rot = nextFloat()
                        val largeArc = nextFlag()
                        val sweep = nextFlag()
                        val x = nextFloat()
                        val y = nextFloat()
                        val ax = if (cmd == 'a') currX + x else x
                        val ay = if (cmd == 'a') currY + y else y
                        drawArc(path, currX, currY, ax, ay, rx, ry, rot, largeArc, sweep)
                        currX = ax
                        currY = ay
                        lastCtrlX = currX
                        lastCtrlY = currY
                    }
                    lastCmd = cmd
                }

                'Z', 'z' -> {
                    path.close()
                    currX = startX
                    currY = startY
                    lastCtrlX = currX
                    lastCtrlY = currY
                    lastCmd = cmd
                }

                else -> {
                    lastCmd = cmd
                }
            }
        }
        return path
    }

    private fun drawArc(
        p: Path,
        x0: Float,
        y0: Float,
        x1: Float,
        y1: Float,
        aIn: Float,
        bIn: Float,
        thetaDeg: Float,
        isMoreThanHalf: Boolean,
        isPositiveArc: Boolean
    ) {
        val a = abs(aIn).toDouble()
        val b = abs(bIn).toDouble()
        if (a < 1e-6 || b < 1e-6 || (x0 == x1 && y0 == y1)) {
            p.lineTo(x1, y1)
            return
        }

        val theta = Math.toRadians(thetaDeg.toDouble())
        val cosTheta = cos(theta)
        val sinTheta = sin(theta)

        val x0p = (x0 * cosTheta + y0 * sinTheta) / a
        val y0p = (-x0 * sinTheta + y0 * cosTheta) / b
        val x1p = (x1 * cosTheta + y1 * sinTheta) / a
        val y1p = (-x1 * sinTheta + y1 * cosTheta) / b

        val dx = x0p - x1p
        val dy = y0p - y1p
        val xm = (x0p + x1p) / 2.0
        val ym = (y0p + y1p) / 2.0
        val dsq = dx * dx + dy * dy
        if (dsq == 0.0) return

        val disc = 1.0 / dsq - 0.25
        if (disc < 0.0) {
            val adjust = sqrt(dsq) / 1.99999
            drawArc(p, x0, y0, x1, y1, (a * adjust).toFloat(), (b * adjust).toFloat(), thetaDeg, isMoreThanHalf, isPositiveArc)
            return
        }

        val s = sqrt(disc)
        val sdx = s * dx
        val sdy = s * dy
        val cx: Double
        val cy: Double
        if (isMoreThanHalf == isPositiveArc) {
            cx = xm - sdy
            cy = ym + sdx
        } else {
            cx = xm + sdy
            cy = ym - sdx
        }

        val eta0 = atan2(y0p - cy, x0p - cx)
        val eta1 = atan2(y1p - cy, x1p - cx)
        var sweep = eta1 - eta0
        if (isPositiveArc != (sweep >= 0)) {
            sweep += if (sweep > 0) -2.0 * Math.PI else 2.0 * Math.PI
        }

        val cxOrig = cx * a
        val cyOrig = cy * b
        val realCx = cxOrig * cosTheta - cyOrig * sinTheta
        val realCy = cxOrig * sinTheta + cyOrig * cosTheta

        arcToBezier(p, realCx, realCy, a, b, x0.toDouble(), y0.toDouble(), theta, eta0, sweep)
    }

    private fun arcToBezier(
        p: Path,
        cx: Double,
        cy: Double,
        a: Double,
        b: Double,
        e1xStart: Double,
        e1yStart: Double,
        theta: Double,
        start: Double,
        sweep: Double
    ) {
        val numSegments = ceil(abs(sweep * 4.0 / Math.PI)).toInt().coerceAtLeast(1)
        var eta1 = start
        val cosTheta = cos(theta)
        val sinTheta = sin(theta)
        val cosEta1Init = cos(eta1)
        val sinEta1Init = sin(eta1)
        var ep1x = (-a * cosTheta * sinEta1Init) - (b * sinTheta * cosEta1Init)
        var ep1y = (-a * sinTheta * sinEta1Init) + (b * cosTheta * cosEta1Init)
        var e1x = e1xStart
        var e1y = e1yStart

        val anglePerSegment = sweep / numSegments
        for (i in 0 until numSegments) {
            val eta2 = eta1 + anglePerSegment
            val sinEta2 = sin(eta2)
            val cosEta2 = cos(eta2)
            val e2x = cx + (a * cosTheta * cosEta2) - (b * sinTheta * sinEta2)
            val e2y = cy + (a * sinTheta * cosEta2) + (b * cosTheta * sinEta2)
            val ep2x = -a * cosTheta * sinEta2 - b * sinTheta * cosEta2
            val ep2y = -a * sinTheta * sinEta2 + b * cosTheta * cosEta2
            val tanDiff2 = tan((eta2 - eta1) / 2.0)
            val alpha = sin(eta2 - eta1) * (sqrt(4.0 + (3.0 * tanDiff2 * tanDiff2)) - 1.0) / 3.0
            val q1x = e1x + alpha * ep1x
            val q1y = e1y + alpha * ep1y
            val q2x = e2x - alpha * ep2x
            val q2y = e2y - alpha * ep2y

            p.cubicTo(
                q1x.toFloat(), q1y.toFloat(),
                q2x.toFloat(), q2y.toFloat(),
                e2x.toFloat(), e2y.toFloat()
            )
            eta1 = eta2
            e1x = e2x
            e1y = e2y
            ep1x = ep2x
            ep1y = ep2y
        }
    }
}
