// SPDX-License-Identifier: GPL-3.0-or-later
package de.wg.metron.ui

import androidx.compose.material3.ColorScheme
import androidx.compose.ui.graphics.Color
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.cbrt
import kotlin.math.pow
import kotlin.math.sqrt

/**
 * Contrast after WCAG 2 and colour difference (CIE76, a just noticeable difference is about 2) as people with
 * deuteranopia and protanopia see the colours, simulated after Machado, Oliveira and Fernandes (2009).
 */
class ChartColorsTest {
    private val themes = listOf(Triple("light", LightChartColors, Light), Triple("dark", DarkChartColors, Dark))

    /** Lanes drawn directly above each other: the start screen, then the app detail. */
    private val neighbours = listOf(
        LaneKind.SCREEN to LaneKind.CELL, LaneKind.CELL to LaneKind.CPU, LaneKind.CPU to LaneKind.GPS,
        LaneKind.CPU to LaneKind.WAKELOCK, LaneKind.WAKELOCK to LaneKind.NETWORK, LaneKind.NETWORK to LaneKind.ALARMS,
    )

    private val protan = listOf(
        floatArrayOf(0.152286f, 1.052583f, -0.204868f), floatArrayOf(0.114503f, 0.786281f, 0.099216f),
        floatArrayOf(-0.003882f, -0.048116f, 1.051998f),
    )
    private val deutan = listOf(
        floatArrayOf(0.367322f, 0.860646f, -0.227968f), floatArrayOf(0.280085f, 0.672501f, 0.047413f),
        floatArrayOf(-0.011820f, 0.042940f, 0.968881f),
    )

    private fun linear(c: Float) = if (c <= 0.04045f) c / 12.92 else ((c + 0.055) / 1.055).pow(2.4)
    private fun linear(c: Color) = doubleArrayOf(linear(c.red), linear(c.green), linear(c.blue))
    private fun luminance(v: DoubleArray) = 0.2126 * v[0] + 0.7152 * v[1] + 0.0722 * v[2]

    private fun contrast(a: Color, b: Color): Double {
        val x = luminance(linear(a))
        val y = luminance(linear(b))
        return (maxOf(x, y) + 0.05) / (minOf(x, y) + 0.05)
    }

    private fun lab(color: Color, sight: List<FloatArray>): DoubleArray {
        val v = linear(color)
        val s = DoubleArray(3) { i -> (0..2).sumOf { sight[i][it] * v[it] }.coerceIn(0.0, 1.0) }
        fun f(t: Double) = if (t > 0.008856) cbrt(t) else 7.787 * t + 16.0 / 116
        val fx = f((0.4124 * s[0] + 0.3576 * s[1] + 0.1805 * s[2]) / 0.95047)
        val fy = f(luminance(s))
        val fz = f((0.0193 * s[0] + 0.1192 * s[1] + 0.9505 * s[2]) / 1.08883)
        return doubleArrayOf(116 * fy - 16, 500 * (fx - fy), 200 * (fy - fz))
    }

    private fun difference(a: Color, b: Color, sight: List<FloatArray>): Double {
        val x = lab(a, sight)
        val y = lab(b, sight)
        return sqrt((0..2).sumOf { (x[it] - y[it]).pow(2) })
    }

    private fun ChartColors.all() = listOf(screen, data, cpu, gps, wakelock, alarms, battery, charging, apps, android, other)

    @Test
    fun everyColourStandsOutFromItsSurfaces() {
        for ((name, chart, scheme: ColorScheme) in themes) {
            for (color in chart.all()) {
                for (surface in listOf(scheme.surface, scheme.surfaceContainerHighest)) {
                    val ratio = contrast(color, surface)
                    assertTrue("$name: $color on $surface is $ratio:1", ratio >= 3.0)
                }
            }
        }
    }

    @Test
    fun neighbouringLanesStayApartWithoutRedOrGreenVision() {
        for ((name, chart, _) in themes) {
            for ((a, b) in neighbours) {
                for ((sight, matrix) in listOf("protanopia" to protan, "deuteranopia" to deutan)) {
                    val delta = difference(chart.of(a), chart.of(b), matrix)
                    assertTrue("$name, $sight: $a and $b differ by $delta", delta >= 15.0)
                }
            }
        }
    }
}
