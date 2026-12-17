package com.xingyiyao.mathinterviewvocab.ui

import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp

/**
 * 连续曲率圆角（"squircle"）。普通圆角在直边与圆弧相接处曲率突变，看起来“过早开始弯”；
 * 这里把每个角的过渡拉长到 [EXTENT] × 半径，用一段三次贝塞尔平滑进入，
 * 视觉大小与同半径的普通圆角相近，但边缘更柔和。
 */
class SmoothCornerShape(private val radius: Dp) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val w = size.width
        val h = size.height
        val r = with(density) { radius.toPx() }
        // 过渡长度不能超过短边的一半，否则相邻两个角会重叠。
        val p = minOf(r * EXTENT, minOf(w, h) / 2f)
        if (p <= 0f) return Outline.Rectangle(androidx.compose.ui.geometry.Rect(0f, 0f, w, h))
        val c = p * HANDLE
        val path = Path().apply {
            moveTo(p, 0f)
            lineTo(w - p, 0f)
            cubicTo(w - p + c, 0f, w, p - c, w, p)
            lineTo(w, h - p)
            cubicTo(w, h - p + c, w - p + c, h, w - p, h)
            lineTo(p, h)
            cubicTo(p - c, h, 0f, h - p + c, 0f, h - p)
            lineTo(0f, p)
            cubicTo(0f, p - c, p - c, 0f, p, 0f)
            close()
        }
        return Outline.Generic(path)
    }

    override fun equals(other: Any?): Boolean = other is SmoothCornerShape && other.radius == radius
    override fun hashCode(): Int = radius.hashCode()
    override fun toString(): String = "SmoothCornerShape($radius)"

    private companion object {
        /** 过渡起点距角顶点的距离 / 半径，接近 Apple 连续圆角的 1.52。 */
        const val EXTENT = 1.52f
        /** 贝塞尔控制柄长度 / 过渡长度；圆弧约为 0.55，越大越“方”。 */
        const val HANDLE = 0.64f
    }
}

fun SmoothShape(radius: Dp): Shape = SmoothCornerShape(radius)

/**
 * 同心圆角：内层元素缩进 [inset] 后，圆角取 外层 − 缩进，两条弧线共用一个圆心。
 * 缩进大于外圆角时保留 [minimum]，避免内层变成直角。
 */
fun concentricRadius(outer: Dp, inset: Dp, minimum: Dp = 4.dp): Dp =
    if (outer - inset > minimum) outer - inset else minimum
