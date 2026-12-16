package com.wooseok.dokkaebi

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme {
                DokkaebiTestApp()
            }
        }
    }
}

private enum class Mode { STAGE, BATTLE }

@Composable
private fun DokkaebiTestApp() {
    var mode by remember { mutableStateOf(Mode.STAGE) }
    var timeSec by remember { mutableFloatStateOf(0f) }
    var fps by remember { mutableIntStateOf(0) }

    LaunchedEffect(Unit) {
        var start = -1L
        var frames = 0
        var fpsWindowStart = -1L
        while (true) {
            withFrameNanos { now ->
                if (start < 0L) {
                    start = now
                    fpsWindowStart = now
                }
                timeSec = (now - start) / 1_000_000_000f
                frames++
                if (now - fpsWindowStart >= 500_000_000L) {
                    fps = (frames * 1_000_000_000L / (now - fpsWindowStart)).toInt()
                    frames = 0
                    fpsWindowStart = now
                }
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF120B33))
            .padding(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        SceneCanvas(
            mode = mode,
            t = timeSec,
            fps = fps,
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Button(
                onClick = { mode = Mode.STAGE },
                modifier = Modifier.weight(1f),
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (mode == Mode.STAGE) Color(0xFFFF2E88) else Color(0xFF2A2158)
                )
            ) { Text("♪ 공연") }
            Button(
                onClick = { mode = Mode.BATTLE },
                modifier = Modifier.weight(1f),
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (mode == Mode.BATTLE) Color(0xFFFF2E88) else Color(0xFF2A2158)
                )
            ) { Text("던전 전투") }
        }
    }
}

@Composable
private fun SceneCanvas(mode: Mode, t: Float, fps: Int, modifier: Modifier = Modifier) {
    val textMeasurer = rememberTextMeasurer()
    Canvas(modifier = modifier.background(Color(0xFF1B1145))) {
        val w = size.width
        val h = size.height
        val groundY = h * 0.80f

        drawMarketBackground(t, w, h, groundY, textMeasurer)

        if (mode == Mode.STAGE) {
            drawStage(t, w, h, groundY, textMeasurer)
        } else {
            drawBattle(t, w, h, groundY, textMeasurer)
        }

        val fpsLayout = textMeasurer.measure(
            text = "FPS $fps",
            style = TextStyle(color = Color(0xAAFFFFFF), fontSize = 11.sp, fontWeight = FontWeight.Bold)
        )
        drawText(fpsLayout, topLeft = Offset(w - fpsLayout.size.width - w * 0.02f, h - fpsLayout.size.height - h * 0.01f))
    }
}

private fun DrawScope.label(
    measurer: androidx.compose.ui.text.TextMeasurer,
    text: String,
    x: Float,
    y: Float,
    sizeSp: Int,
    color: Color = Color.White,
    bold: Boolean = true
) {
    val layout = measurer.measure(
        text = text,
        style = TextStyle(color = color, fontSize = sizeSp.sp, fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal)
    )
    drawText(layout, topLeft = Offset(x, y))
}

private fun DrawScope.panel(x: Float, y: Float, w: Float, h: Float, color: Color, radius: Float) {
    drawRoundRect(color, Offset(x, y), Size(w, h), CornerRadius(radius, radius))
    drawRoundRect(
        Color(0x66FFFFFF), Offset(x, y), Size(w, h), CornerRadius(radius, radius),
        style = Stroke(width = max(1.5f, w * 0.006f))
    )
}

/** 예상 이미지의 밤 요괴시장: 기와지붕, 현수막, 등불, 대형 전광판, 무대 바닥. */
private fun DrawScope.drawMarketBackground(
    t: Float,
    w: Float,
    h: Float,
    groundY: Float,
    measurer: androidx.compose.ui.text.TextMeasurer
) {
    // 밤하늘
    drawRect(
        brush = Brush.verticalGradient(
            listOf(Color(0xFF160B45), Color(0xFF3B1470), Color(0xFF6D1B7A)),
            startY = 0f, endY = groundY
        ),
        size = Size(w, groundY)
    )
    // 별
    for (i in 0 until 42) {
        val x = ((i * 173) % 100) / 100f * w
        val y = ((i * 97) % 38) / 100f * h
        val tw = 0.45f + 0.55f * abs(sin(t * 1.7f + i))
        drawCircle(Color.White.copy(alpha = 0.55f * tw), radius = w * 0.0045f, center = Offset(x, y))
    }
    // 달
    drawCircle(Color(0xFFFFF3C4), radius = w * 0.055f, center = Offset(w * 0.82f, h * 0.115f))
    drawCircle(Color(0xFFE8D9A8), radius = w * 0.012f, center = Offset(w * 0.80f, h * 0.10f))
    drawCircle(Color(0xFFE8D9A8), radius = w * 0.009f, center = Offset(w * 0.845f, h * 0.13f))

    // 좌우 기와지붕 건물
    drawRoofBuilding(w, h, left = true)
    drawRoofBuilding(w, h, left = false)

    // 가게 간판
    panel(w * 0.015f, h * 0.315f, w * 0.20f, h * 0.045f, Color(0xFFFFE8C2), w * 0.012f)
    label(measurer, "호떡 3,000원", w * 0.035f, h * 0.322f, 13, Color(0xFF5B3413))
    panel(w * 0.225f, h * 0.345f, w * 0.15f, h * 0.04f, Color(0xFFFF9F1C), w * 0.012f)
    label(measurer, "떡볶이", w * 0.265f, h * 0.352f, 13, Color(0xFF4A1D00))
    panel(w * 0.635f, h * 0.425f, w * 0.24f, h * 0.04f, Color(0xFFFFE8C2), w * 0.012f)
    label(measurer, "도깨비 방망이", w * 0.675f, h * 0.432f, 13, Color(0xFF5B3413))

    // 현수막
    drawBanner(measurer, w * 0.085f, h * 0.155f, w * 0.13f, h * 0.20f, Color(0xFF5B2EE5), "도깨비", "장터")
    drawBanner(measurer, w * 0.235f, h * 0.175f, w * 0.115f, h * 0.18f, Color(0xFFFF4D8D), "요괴시장", "밤공연")

    // 대형 전광판 (오른쪽)
    panel(w * 0.615f, h * 0.185f, w * 0.375f, h * 0.235f, Color(0xFF3D0A6E), w * 0.018f)
    drawRoundRect(
        Color(0xFFFF2E88), Offset(w * 0.615f, h * 0.185f), Size(w * 0.375f, h * 0.235f),
        CornerRadius(w * 0.018f, w * 0.018f), style = Stroke(width = w * 0.008f)
    )
    // 전광판 속 아기 도깨비 얼굴
    val fx = w * 0.80f
    val fy = h * 0.295f
    val fr = w * 0.105f
    drawCircle(Color(0xFFFFD9E8), radius = fr, center = Offset(fx, fy))
    listOf(-0.55f, 0f, 0.55f).forEachIndexed { i, off ->
        val hornColor = listOf(Color(0xFFFFD166), Color(0xFF06D6A0), Color(0xFFFF4D8D))[i]
        val path = Path().apply {
            moveTo(fx + off * fr - fr * 0.16f, fy - fr * 0.82f)
            lineTo(fx + off * fr, fy - fr * 1.35f)
            lineTo(fx + off * fr + fr * 0.16f, fy - fr * 0.82f)
            close()
        }
        drawPath(path, hornColor)
    }
    drawCircle(Color(0xFF221C35), radius = fr * 0.13f, center = Offset(fx - fr * 0.38f, fy - fr * 0.05f))
    drawArc(
        Color(0xFF221C35), 200f, 140f, false,
        Offset(fx + fr * 0.18f, fy - fr * 0.22f), Size(fr * 0.42f, fr * 0.30f),
        style = Stroke(width = fr * 0.09f, cap = StrokeCap.Round)
    )
    drawOval(Color(0xFFFF5D8F), Offset(fx - fr * 0.28f, fy + fr * 0.28f), Size(fr * 0.56f, fr * 0.42f))
    drawCircle(Color(0x88FF6B9D), radius = fr * 0.22f, center = Offset(fx - fr * 0.62f, fy + fr * 0.30f))
    drawCircle(Color(0x88FF6B9D), radius = fr * 0.22f, center = Offset(fx + fr * 0.62f, fy + fr * 0.30f))
    label(measurer, "팡팡!", w * 0.645f, h * 0.375f, 20, Color(0xFFFFE66D))

    // 등불 줄
    for (row in 0..1) {
        val y0 = h * (0.20f + row * 0.075f)
        for (i in 0 until 9) {
            val fx2 = 0.06f + i * 0.11f
            val sag = sin(fx2 * PI.toFloat()) * h * 0.035f
            val cx = w * fx2
            val cy = y0 + sag + sin(t * 2f + i + row * 3f) * h * 0.004f
            if (i > 0) {
                val pfx = 0.06f + (i - 1) * 0.11f
                drawLine(
                    Color(0x88FFE8C2), Offset(w * pfx, y0 + sin(pfx * PI.toFloat()) * h * 0.035f),
                    Offset(cx, cy), strokeWidth = w * 0.004f
                )
            }
            val lantern = listOf(Color(0xFFFF6B6B), Color(0xFFFFD166), Color(0xFF4ECDC4), Color(0xFFFF4D8D))[(i + row) % 4]
            drawOval(lantern.copy(alpha = 0.28f), Offset(cx - w * 0.035f, cy - w * 0.035f), Size(w * 0.07f, w * 0.07f))
            drawOval(lantern, Offset(cx - w * 0.021f, cy - w * 0.026f), Size(w * 0.042f, w * 0.052f))
        }
    }

    // 무대 바닥: 빛나는 원형 링
    drawRect(Color(0xFF24104F), topLeft = Offset(0f, groundY - h * 0.10f), size = Size(w, h * 0.20f))
    for (ring in 0..2) {
        val rw = w * (0.92f - ring * 0.16f)
        val rh = h * (0.17f - ring * 0.032f)
        drawOval(
            color = listOf(Color(0xFFFF2E88), Color(0xFF00E5FF), Color(0xFFFFD166))[ring].copy(alpha = 0.75f),
            topLeft = Offset(w / 2f - rw / 2f, groundY - rh / 2f),
            size = Size(rw, rh),
            style = Stroke(width = w * 0.007f)
        )
    }
    drawOval(
        Color(0x33FF2E88),
        topLeft = Offset(w * 0.08f, groundY - h * 0.075f),
        size = Size(w * 0.84f, h * 0.15f)
    )
}

private fun DrawScope.drawRoofBuilding(w: Float, h: Float, left: Boolean) {
    val x0 = if (left) -w * 0.04f else w * 0.60f
    val bw = w * 0.44f
    // 벽
    drawRect(Color(0xFF4A235A), topLeft = Offset(x0, h * 0.16f), size = Size(bw, h * 0.42f))
    // 창문 불빛
    for (i in 0 until 3) {
        drawRoundRect(
            Color(0xFFFFC65C).copy(alpha = 0.9f),
            Offset(x0 + bw * (0.10f + i * 0.30f), h * 0.30f),
            Size(bw * 0.18f, h * 0.075f), CornerRadius(w * 0.01f, w * 0.01f)
        )
    }
    // 기와지붕 (처마 곡선)
    val roof = Path().apply {
        moveTo(x0 - w * 0.02f, h * 0.175f)
        quadraticBezierTo(x0 + bw * 0.5f, h * 0.055f, x0 + bw + w * 0.02f, h * 0.175f)
        lineTo(x0 + bw - w * 0.03f, h * 0.205f)
        quadraticBezierTo(x0 + bw * 0.5f, h * 0.115f, x0 + w * 0.03f, h * 0.205f)
        close()
    }
    drawPath(roof, Color(0xFF1D2A5E))
    drawPath(roof, Color(0xFF4ECDC4).copy(alpha = 0.35f), style = Stroke(width = w * 0.005f))
}

private fun DrawScope.drawBanner(
    measurer: androidx.compose.ui.text.TextMeasurer,
    x: Float, y: Float, w: Float, h: Float, color: Color, line1: String, line2: String
) {
    val path = Path().apply {
        moveTo(x, y)
        lineTo(x + w, y)
        lineTo(x + w, y + h)
        lineTo(x + w / 2f, y + h * 0.88f)
        lineTo(x, y + h)
        close()
    }
    drawPath(path, color)
    drawPath(path, Color(0xFFFFD166), style = Stroke(width = w * 0.035f))
    drawCircle(Color(0xFFFFD9E8), radius = w * 0.24f, center = Offset(x + w / 2f, y + h * 0.24f))
    drawCircle(Color(0xFF221C35), radius = w * 0.045f, center = Offset(x + w * 0.41f, y + h * 0.23f))
    drawCircle(Color(0xFF221C35), radius = w * 0.045f, center = Offset(x + w * 0.59f, y + h * 0.23f))
    label(measurer, line1, x + w * 0.10f, y + h * 0.42f, 15)
    label(measurer, line2, x + w * 0.22f, y + h * 0.60f, 15)
}

private fun DrawScope.drawStage(
    t: Float,
    w: Float,
    h: Float,
    groundY: Float,
    measurer: androidx.compose.ui.text.TextMeasurer
) {
    // 스포트라이트 4줄기
    val spots = listOf(0.22f, 0.42f, 0.62f, 0.84f)
    val spotColors = listOf(Color(0x55FF2E88), Color(0x55FFD166), Color(0x5500E5FF), Color(0x55B388FF))
    spots.forEachIndexed { i, fx ->
        val sway = sin(t * 1.4f + i * 1.7f) * w * 0.045f
        val path = Path().apply {
            moveTo(w * fx, h * 0.045f)
            lineTo(w * fx + sway - w * 0.14f, groundY + h * 0.02f)
            lineTo(w * fx + sway + w * 0.14f, groundY + h * 0.02f)
            close()
        }
        drawPath(path, spotColors[i])
        drawCircle(Color.White.copy(alpha = 0.9f), radius = w * 0.012f, center = Offset(w * fx, h * 0.045f))
    }

    val beat = t * 2.4f

    // 뒤줄 동료 2명, 주인공 가운데 크게, 앞줄 왼쪽 1명 (예상 이미지 구도)
    drawIdol(w * 0.27f, groundY - h * 0.015f, w * 0.00155f, beat, 0f,
        hair = Color(0xFFFFE3A3), top = Color(0xFFFFFFFF), accent = Color(0xFF3A86FF), skirt = Color(0xFF2B50AA), horn = Color(0xFFFF9F1C))
    drawIdol(w * 0.78f, groundY - h * 0.01f, w * 0.00155f, beat, 2.1f,
        hair = Color(0xFFC77DFF), top = Color(0xFFFFE5F1), accent = Color(0xFFFF2E88), skirt = Color(0xFFFF5D8F), horn = Color(0xFFFF4D8D))
    drawIdol(w * 0.52f, groundY + h * 0.015f, w * 0.00205f, beat, 1.05f,
        hair = Color(0xFF241B35), top = Color(0xFFFFFFFF), accent = Color(0xFF00B4A2), skirt = Color(0xFFFF5D8F), horn = Color(0xFF06D6A0))
    drawIdol(w * 0.15f, groundY + h * 0.075f, w * 0.00145f, beat, 3.4f,
        hair = Color(0xFF5EEAD4), top = Color(0xFFFFD166), accent = Color(0xFF1D3557), skirt = Color(0xFF241B35), horn = Color(0xFFFFD166))

    // 음표와 하트
    for (i in 0 until 12) {
        val cycle = (t * 0.28f + i * 0.113f) % 1f
        val x = w * (0.10f + (i % 6) * 0.16f) + sin(t * 2f + i * 1.3f) * w * 0.03f
        val y = groundY - h * 0.08f - cycle * h * 0.48f
        val alpha = (1f - cycle).coerceIn(0f, 1f)
        if (i % 3 == 2) {
            drawCircle(Color(0xFFFF5D8F).copy(alpha = alpha), radius = w * 0.018f, center = Offset(x - w * 0.014f, y))
            drawCircle(Color(0xFFFF5D8F).copy(alpha = alpha), radius = w * 0.018f, center = Offset(x + w * 0.014f, y))
            val heart = Path().apply {
                moveTo(x - w * 0.03f, y + w * 0.008f)
                lineTo(x + w * 0.03f, y + w * 0.008f)
                lineTo(x, y + w * 0.05f)
                close()
            }
            drawPath(heart, Color(0xFFFF5D8F).copy(alpha = alpha))
        } else {
            val noteColor = listOf(Color(0xFF00E5FF), Color(0xFFFFD166), Color(0xFFFF5D8F))[i % 3].copy(alpha = alpha)
            drawCircle(noteColor, radius = w * 0.02f, center = Offset(x, y))
            drawLine(noteColor, Offset(x + w * 0.018f, y), Offset(x + w * 0.018f, y - w * 0.075f), strokeWidth = w * 0.009f, cap = StrokeCap.Round)
            drawLine(noteColor, Offset(x + w * 0.018f, y - w * 0.075f), Offset(x + w * 0.05f, y - w * 0.055f), strokeWidth = w * 0.009f, cap = StrokeCap.Round)
        }
    }

    drawAudience(t, w, h)
    drawStageHud(t, w, h, measurer)
}

/** 관객 실루엣과 응원봉 */
private fun DrawScope.drawAudience(t: Float, w: Float, h: Float) {
    val baseY = h * 0.985f
    for (i in 0 until 8) {
        val cx = w * (0.05f + i * 0.13f)
        val bob = abs(sin(t * 4.8f + i * 0.9f)) * h * 0.012f
        // 응원봉
        val stickColor = listOf(Color(0xFFFF2E88), Color(0xFF00E5FF), Color(0xFFFFD166), Color(0xFFB388FF))[i % 4]
        val handX = cx + w * 0.045f
        val handY = baseY - h * 0.085f - bob
        drawLine(Color(0xFF14092E), Offset(cx + w * 0.02f, baseY - h * 0.03f), Offset(handX, handY), strokeWidth = w * 0.018f, cap = StrokeCap.Round)
        drawLine(stickColor.copy(alpha = 0.35f), Offset(handX, handY), Offset(handX + w * 0.02f, handY - h * 0.055f), strokeWidth = w * 0.03f, cap = StrokeCap.Round)
        drawLine(stickColor, Offset(handX, handY), Offset(handX + w * 0.02f, handY - h * 0.055f), strokeWidth = w * 0.014f, cap = StrokeCap.Round)
        drawCircle(stickColor, radius = w * 0.016f, center = Offset(handX + w * 0.022f, handY - h * 0.06f))
        // 머리
        drawCircle(Color(0xFF14092E), radius = w * 0.055f, center = Offset(cx, baseY - h * 0.035f - bob * 0.5f))
    }
    drawRect(Color(0xFF14092E), topLeft = Offset(0f, h * 0.965f), size = Size(w, h * 0.035f))
}

/** 예상 이미지식 HUD: 레벨/곡/LIVE/재화/콤보/팬 수/하단 카드 */
private fun DrawScope.drawStageHud(
    t: Float,
    w: Float,
    h: Float,
    measurer: androidx.compose.ui.text.TextMeasurer
) {
    // 왼쪽 프로필
    panel(w * 0.012f, h * 0.012f, w * 0.27f, h * 0.072f, Color(0xCC1B1145), w * 0.02f)
    panel(w * 0.02f, h * 0.018f, w * 0.075f, h * 0.06f, Color(0xFFFF5D8F), w * 0.014f)
    drawCircle(Color(0xFFFFD9E8), radius = w * 0.027f, center = Offset(w * 0.057f, h * 0.05f))
    drawCircle(Color(0xFF221C35), radius = w * 0.005f, center = Offset(w * 0.048f, h * 0.048f))
    drawCircle(Color(0xFF221C35), radius = w * 0.005f, center = Offset(w * 0.066f, h * 0.048f))
    label(measurer, "Lv. 28  깨비", w * 0.105f, h * 0.02f, 15)
    panel(w * 0.105f, h * 0.05f, w * 0.16f, h * 0.02f, Color(0xFF3A2A6E), w * 0.01f)
    panel(w * 0.105f, h * 0.05f, w * 0.115f, h * 0.02f, Color(0xFFFF2E88), w * 0.01f)
    label(measurer, "도깨비 아이돌", w * 0.105f, h * 0.072f, 11, Color(0xFF8CE8FF))

    // 가운데 곡 정보
    panel(w * 0.30f, h * 0.012f, w * 0.40f, h * 0.072f, Color(0xCC1B1145), w * 0.02f)
    val progress = (t % 92f) / 92f
    val barX = w * 0.33f
    val barW = w * 0.34f
    drawRoundRect(
        brush = Brush.horizontalGradient(
            listOf(Color(0xFFFF2E88), Color(0xFFFFD166), Color(0xFF06D6A0), Color(0xFF00B4FF), Color(0xFFB388FF))
        ),
        topLeft = Offset(barX, h * 0.022f), size = Size(barW, h * 0.014f),
        cornerRadius = CornerRadius(h * 0.007f, h * 0.007f)
    )
    drawCircle(Color.White, radius = w * 0.011f, center = Offset(barX + barW * progress, h * 0.029f))
    label(measurer, "도깨비 팡팡! - Dokkaebi ver.", w * 0.325f, h * 0.04f, 13)
    val sec = (t % 92f).toInt()
    label(measurer, "00:%02d / 01:32".format(sec), w * 0.325f, h * 0.062f, 12, Color(0xFFCFC8FF))
    panel(w * 0.60f, h * 0.058f, w * 0.085f, h * 0.022f, Color(0xFFFF2E88), w * 0.01f)
    label(measurer, "LIVE", w * 0.622f, h * 0.06f, 12)

    // 오른쪽 재화
    val currencies = listOf("12,480" to Color(0xFFFFD166), "326" to Color(0xFFFF5D8F), "58" to Color(0xFF06D6A0))
    currencies.forEachIndexed { i, (amount, color) ->
        val y = h * (0.012f + i * 0.026f)
        panel(w * 0.725f, y, w * 0.21f, h * 0.023f, Color(0xCC1B1145), w * 0.012f)
        drawCircle(color, radius = w * 0.013f, center = Offset(w * 0.75f, y + h * 0.0115f))
        label(measurer, amount, w * 0.815f, y + h * 0.001f, 13)
        drawCircle(Color(0xFFFF2E88), radius = w * 0.013f, center = Offset(w * 0.915f, y + h * 0.0115f))
        label(measurer, "+", w * 0.909f, y - h * 0.001f, 13)
    }

    // 콤보
    val combo = 27 + (t * 2f).toInt() % 40
    label(measurer, "콤보", w * 0.025f, h * 0.40f, 16, Color(0xFFFFE66D))
    label(measurer, "$combo", w * 0.02f, h * 0.425f, 40, Color(0xFFFF5D8F))
    label(measurer, "PERFECT!", w * 0.015f, h * 0.485f, 20, Color(0xFFFFE66D))
    drawCircle(Color(0xFFFF6B00), radius = w * 0.052f, center = Offset(w * 0.075f, h * 0.565f))
    drawCircle(Color(0xFFFFD166), radius = w * 0.044f, center = Offset(w * 0.075f, h * 0.565f))
    label(measurer, "FEVER", w * 0.038f, h * 0.552f, 12, Color(0xFF7A1E00))
    label(measurer, "×2", w * 0.062f, h * 0.60f, 16, Color(0xFFFFE66D))

    // 팬 수
    panel(w * 0.775f, h * 0.435f, w * 0.215f, h * 0.055f, Color(0xF2FFFFFF), w * 0.016f)
    label(measurer, "팬  12,483", w * 0.80f, h * 0.44f, 16, Color(0xFF221C35))
    label(measurer, "♥ ↑+1,203", w * 0.80f, h * 0.465f, 12, Color(0xFF0A9D58))

    // 말풍선
    panel(w * 0.83f, h * 0.52f, w * 0.155f, h * 0.055f, Color(0xF2FFFFFF), w * 0.02f)
    label(measurer, "깨비야", w * 0.87f, h * 0.525f, 13, Color(0xFF221C35))
    label(measurer, "최고! ♥", w * 0.865f, h * 0.55f, 13, Color(0xFF221C35))
}

/**
 * 한복풍 아이돌 캐릭터. 통짜 그림이 아니라 머리·팔·다리·치마를 따로 그려
 * 박자에 맞춰 팔을 들고 다리를 차는 춤 동작을 만든다.
 */
private fun DrawScope.drawIdol(
    cx: Float,
    groundY: Float,
    s: Float,
    beat: Float,
    phaseOffset: Float,
    hair: Color,
    top: Color,
    accent: Color,
    skirt: Color,
    horn: Color
) {
    val u = 100f * s
    val ph = beat * 2f + phaseOffset
    val bounce = abs(sin(ph)) * u * 0.16f
    val sway = sin(ph * 0.5f) * u * 0.10f
    val hipY = groundY - u * 0.95f - bounce
    val shoulderY = hipY - u * 0.78f
    val headR = u * 0.46f
    val headCx = cx + sway
    val headCy = shoulderY - headR * 0.92f

    // 그림자
    drawOval(Color(0x66000000), Offset(cx - u * 0.62f, groundY - u * 0.14f), Size(u * 1.24f, u * 0.28f))

    // 다리: 한쪽은 땅, 한쪽은 옆으로 차기 (박자마다 교대)
    val kick = sin(ph)
    listOf(-1f, 1f).forEach { side ->
        val lift = max(0f, kick * side)
        val footX = cx + side * u * (0.30f + lift * 0.55f)
        val footY = groundY - lift * u * 0.55f - bounce * 0.4f
        val kneeX = cx + side * u * (0.26f + lift * 0.22f)
        val kneeY = (hipY + footY) / 2f - lift * u * 0.10f
        drawLine(Color(0xFFFFD9C0), Offset(cx + side * u * 0.20f, hipY), Offset(kneeX, kneeY), strokeWidth = u * 0.24f, cap = StrokeCap.Round)
        drawLine(Color(0xFFFFD9C0), Offset(kneeX, kneeY), Offset(footX, footY - u * 0.08f), strokeWidth = u * 0.20f, cap = StrokeCap.Round)
        // 운동화
        drawRoundRect(
            Color.White, Offset(footX - u * 0.20f, footY - u * 0.16f),
            Size(u * 0.42f, u * 0.18f), CornerRadius(u * 0.08f, u * 0.08f)
        )
        drawLine(accent, Offset(footX - u * 0.20f, footY - u * 0.02f), Offset(footX + u * 0.22f, footY - u * 0.02f), strokeWidth = u * 0.06f, cap = StrokeCap.Round)
    }

    // 치마/바지 자락
    val skirtPath = Path().apply {
        moveTo(cx - u * 0.42f, hipY - u * 0.22f)
        lineTo(cx + u * 0.42f, hipY - u * 0.22f)
        lineTo(cx + u * 0.62f + sway, hipY + u * 0.34f)
        quadraticBezierTo(cx, hipY + u * 0.52f, cx - u * 0.62f + sway, hipY + u * 0.34f)
        close()
    }
    drawPath(skirtPath, skirt)
    drawPath(skirtPath, Color.White.copy(alpha = 0.55f), style = Stroke(width = u * 0.045f))

    // 팔: 한쪽은 위로 번쩍, 반대쪽은 옆으로 (박자마다 교대)
    listOf(-1f, 1f).forEach { side ->
        val raise = 0.5f + 0.5f * sin(ph + if (side > 0f) 0f else PI.toFloat())
        val shoulder = Offset(cx + sway * 0.6f + side * u * 0.40f, shoulderY + u * 0.10f)
        val elbow = Offset(
            shoulder.x + side * u * (0.42f + raise * 0.18f),
            shoulder.y - raise * u * 0.42f + (1f - raise) * u * 0.22f
        )
        val hand = Offset(
            elbow.x + side * u * 0.16f,
            elbow.y - raise * u * 0.52f + (1f - raise) * u * 0.10f
        )
        // 소매(한복 저고리 소매처럼 넓게)
        drawLine(top, shoulder, elbow, strokeWidth = u * 0.34f, cap = StrokeCap.Round)
        drawLine(accent, elbow, Offset((elbow.x + hand.x) / 2f, (elbow.y + hand.y) / 2f), strokeWidth = u * 0.26f, cap = StrokeCap.Round)
        drawLine(Color(0xFFFFD9C0), Offset((elbow.x + hand.x) / 2f, (elbow.y + hand.y) / 2f), hand, strokeWidth = u * 0.18f, cap = StrokeCap.Round)
        drawCircle(Color(0xFFFFD9C0), radius = u * 0.13f, center = hand)
    }

    // 저고리 몸통
    val torso = Path().apply {
        moveTo(cx + sway * 0.6f - u * 0.44f, shoulderY)
        lineTo(cx + sway * 0.6f + u * 0.44f, shoulderY)
        lineTo(cx + u * 0.40f, hipY - u * 0.10f)
        lineTo(cx - u * 0.40f, hipY - u * 0.10f)
        close()
    }
    drawPath(torso, top)
    // 옷고름/띠
    drawLine(accent, Offset(cx + sway * 0.6f - u * 0.30f, shoulderY + u * 0.06f), Offset(cx + u * 0.10f, hipY - u * 0.18f), strokeWidth = u * 0.11f, cap = StrokeCap.Round)
    drawLine(accent, Offset(cx + sway * 0.6f + u * 0.30f, shoulderY + u * 0.06f), Offset(cx - u * 0.10f, hipY - u * 0.18f), strokeWidth = u * 0.11f, cap = StrokeCap.Round)
    drawRect(accent, Offset(cx - u * 0.42f, hipY - u * 0.28f), Size(u * 0.84f, u * 0.14f))
    // 나비매듭 리본 자락
    val ribbon = Path().apply {
        moveTo(cx, hipY - u * 0.20f)
        quadraticBezierTo(cx + u * 0.55f, hipY + u * 0.05f, cx + u * 0.48f + sway, hipY + u * 0.55f)
        quadraticBezierTo(cx + u * 0.18f, hipY + u * 0.25f, cx, hipY - u * 0.05f)
        close()
    }
    drawPath(ribbon, accent.copy(alpha = 0.9f))

    // 머리: 얼굴 + 머리카락 + 뿔
    drawCircle(Color(0xFFFFE3D3), radius = headR, center = Offset(headCx, headCy))
    // 머리카락 (윗부분과 옆머리)
    drawArc(hair, 180f, 180f, true, Offset(headCx - headR * 1.06f, headCy - headR * 1.18f), Size(headR * 2.12f, headR * 1.9f))
    drawRoundRect(hair, Offset(headCx - headR * 1.08f, headCy - headR * 0.45f), Size(headR * 0.34f, headR * 1.05f), CornerRadius(headR * 0.16f, headR * 0.16f))
    drawRoundRect(hair, Offset(headCx + headR * 0.74f, headCy - headR * 0.45f), Size(headR * 0.34f, headR * 1.05f), CornerRadius(headR * 0.16f, headR * 0.16f))
    // 뿔 2개
    listOf(-1f, 1f).forEach { side ->
        val path = Path().apply {
            moveTo(headCx + side * headR * 0.52f - headR * 0.16f, headCy - headR * 0.78f)
            lineTo(headCx + side * headR * 0.72f, headCy - headR * 1.42f)
            lineTo(headCx + side * headR * 0.52f + headR * 0.18f, headCy - headR * 0.72f)
            close()
        }
        drawPath(path, horn)
    }
    // 눈 (윙크/웃는 눈 교대), 입, 볼터치
    val wink = sin(ph * 0.5f) > 0.55f
    if (wink) {
        drawArc(Color(0xFF221C35), 200f, 140f, false, Offset(headCx - headR * 0.55f, headCy - headR * 0.18f), Size(headR * 0.4f, headR * 0.3f), style = Stroke(width = headR * 0.09f, cap = StrokeCap.Round))
    } else {
        drawCircle(Color(0xFF221C35), radius = headR * 0.11f, center = Offset(headCx - headR * 0.36f, headCy + headR * 0.02f))
        drawCircle(Color.White, radius = headR * 0.04f, center = Offset(headCx - headR * 0.32f, headCy - headR * 0.02f))
    }
    drawCircle(Color(0xFF221C35), radius = headR * 0.11f, center = Offset(headCx + headR * 0.36f, headCy + headR * 0.02f))
    drawCircle(Color.White, radius = headR * 0.04f, center = Offset(headCx + headR * 0.40f, headCy - headR * 0.02f))
    drawOval(Color(0xFFFF5D8F), Offset(headCx - headR * 0.20f, headCy + headR * 0.30f), Size(headR * 0.40f, headR * 0.34f))
    drawCircle(Color(0x66FF6B9D), radius = headR * 0.20f, center = Offset(headCx - headR * 0.62f, headCy + headR * 0.32f))
    drawCircle(Color(0x66FF6B9D), radius = headR * 0.20f, center = Offset(headCx + headR * 0.62f, headCy + headR * 0.32f))
}

private fun DrawScope.drawBattle(
    t: Float,
    w: Float,
    h: Float,
    groundY: Float,
    textMeasurer: androidx.compose.ui.text.TextMeasurer
) {
    // 아군 3명, 적 3마리. 각자 주기를 어긋나게 공격한다.
    val allies = listOf(
        Triple(0.16f, Color(0xFFFF8FA3), Color(0xFFFFD166)),
        Triple(0.10f, Color(0xFF8AC926), Color(0xFF6A4C93)),
        Triple(0.22f, Color(0xFFFFB703), Color(0xFFFB8500))
    )
    val enemies = listOf(0.78f, 0.86f, 0.70f)

    // 적 먼저 (뒤쪽)
    enemies.forEachIndexed { i, fx ->
        val hitPhase = ((t + i * 0.55f) % 1.8f) / 1.8f
        val flash = if (hitPhase in 0.42f..0.55f) 0.75f else 0f
        val knock = if (hitPhase in 0.42f..0.65f) sin((hitPhase - 0.42f) / 0.23f * PI.toFloat()) * w * 0.02f else 0f
        drawCharacter(
            cx = w * fx + knock,
            groundY = groundY - i * w * 0.015f,
            s = w * 0.0015f,
            body = Color(0xFF5E548E),
            belly = Color(0xFF9F86C0),
            horn = Color(0xFF231942),
            phase = t * 5f + i * 2f,
            armSwing = 0.5f,
            legSwing = 0.4f,
            bounce = abs(sin(t * 5f + i)) * w * 0.01f,
            facing = -1f,
            flash = flash
        )
        // 체력바
        val hp = 1f - ((t * 0.08f + i * 0.23f) % 1f)
        val barW = w * 0.14f
        val barX = w * fx - barW / 2f
        val barY = groundY - w * 0.34f - i * w * 0.015f
        drawRoundRect(Color(0xFF33265E), Offset(barX, barY), Size(barW, w * 0.03f), CornerRadius(w * 0.015f, w * 0.015f))
        drawRoundRect(Color(0xFFEF476F), Offset(barX, barY), Size(barW * max(0.05f, hp), w * 0.03f), CornerRadius(w * 0.015f, w * 0.015f))

        // 데미지 숫자
        if (hitPhase in 0.42f..0.85f) {
            val rise = (hitPhase - 0.42f) / 0.43f
            val dmg = 120 + i * 37
            val layout = textMeasurer.measure(
                text = "$dmg",
                style = TextStyle(color = Color(0xFFFFE66D), fontSize = 24.sp, fontWeight = FontWeight.Bold)
            )
            drawText(
                textLayoutResult = layout,
                topLeft = Offset(w * fx - layout.size.width / 2f, barY - w * 0.09f - rise * w * 0.115f)
            )
        }
    }

    // 아군: 달려가서 때리고 돌아오는 런지
    allies.forEachIndexed { i, (fx, body, horn) ->
        val period = 1.8f
        val phase01 = ((t + i * 0.55f) % period) / period
        // 0~0.42 달려가기, 0.42 타격, 0.42~0.8 돌아오기, 나머지 대기
        val lunge = when {
            phase01 < 0.42f -> sin(phase01 / 0.42f * (PI / 2).toFloat())
            phase01 < 0.8f -> cos((phase01 - 0.42f) / 0.38f * (PI / 2).toFloat())
            else -> 0f
        }
        val targetX = w * enemies[i] - w * 0.13f
        val homeX = w * fx
        val cx = homeX + (targetX - homeX) * lunge
        val running = phase01 < 0.8f
        drawCharacter(
            cx = cx,
            groundY = groundY - i * w * 0.01f,
            s = w * 0.0016f,
            body = body,
            belly = Color(0xFFFFF6E5),
            horn = horn,
            phase = if (running) t * 16f + i * 2f else t * 4f + i,
            armSwing = if (running) 1.6f else 0.4f,
            legSwing = if (running) 1.5f else 0.2f,
            bounce = if (running) abs(sin(t * 16f + i)) * w * 0.02f else abs(sin(t * 4f + i)) * w * 0.008f,
            facing = 1f,
            flash = 0f
        )
    }

    val layout = textMeasurer.measure(
        text = "던전 1 / 5",
        style = TextStyle(color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold)
    )
    drawText(layout, topLeft = Offset(w / 2f - layout.size.width / 2f, w * 0.045f))
}

/**
 * 캐릭터를 통짜 그림으로 흔들지 않고, 팔·다리를 관절처럼 따로 그린다.
 * s는 크기 배율(대략 화면 너비 기준), phase는 걸음/춤 위상.
 */
private fun DrawScope.drawCharacter(
    cx: Float,
    groundY: Float,
    s: Float,
    body: Color,
    belly: Color,
    horn: Color,
    phase: Float,
    armSwing: Float,
    legSwing: Float,
    bounce: Float,
    facing: Float,
    flash: Float
) {
    val u = 100f * s // 기본 단위
    val bodyW = u * 0.95f
    val bodyH = u * 1.05f
    val hipY = groundY - u * 0.42f - bounce
    val bodyTop = hipY - bodyH
    val centerY = bodyTop + bodyH / 2f

    fun mix(c: Color): Color =
        if (flash <= 0f) c else Color(
            red = c.red + (1f - c.red) * flash,
            green = c.green + (1f - c.green) * flash,
            blue = c.blue + (1f - c.blue) * flash,
            alpha = c.alpha
        )

    // 그림자: 발이 땅에 붙어 보이게, 뛸수록 작고 옅게
    val shadowScale = 1f - (bounce / (u * 1.2f)).coerceIn(0f, 0.35f)
    drawOval(
        color = Color(0x55000000),
        topLeft = Offset(cx - bodyW * 0.55f * shadowScale, groundY - u * 0.16f),
        size = Size(bodyW * 1.1f * shadowScale, u * 0.32f)
    )

    val legPhase = sin(phase)
    val armPhase = sin(phase + PI.toFloat()) // 팔은 다리와 반대로

    // 다리 (뒤쪽 먼저)
    listOf(-1f, 1f).forEach { side ->
        val swing = legPhase * legSwing * side
        val footX = cx + side * u * 0.22f + swing * u * 0.28f * facing
        val footY = groundY - max(0f, cos(phase) * side) * legSwing * u * 0.16f
        val kneeX = cx + side * u * 0.24f + swing * u * 0.12f * facing
        val kneeY = (hipY + footY) / 2f
        drawLine(mix(body), Offset(cx + side * u * 0.2f, hipY), Offset(kneeX, kneeY), strokeWidth = u * 0.20f, cap = StrokeCap.Round)
        drawLine(mix(body), Offset(kneeX, kneeY), Offset(footX, footY - u * 0.06f), strokeWidth = u * 0.17f, cap = StrokeCap.Round)
        // 발
        drawOval(
            color = mix(horn),
            topLeft = Offset(footX - u * 0.16f, footY - u * 0.12f),
            size = Size(u * 0.34f, u * 0.15f)
        )
    }

    // 뒤쪽 팔
    run {
        val swing = armPhase * armSwing
        val shoulder = Offset(cx - facing * u * 0.42f, bodyTop + u * 0.38f)
        val hand = Offset(
            shoulder.x + sin(swing) * u * 0.55f * facing - facing * u * 0.1f,
            shoulder.y + cos(swing) * u * 0.55f
        )
        drawLine(mix(body), shoulder, hand, strokeWidth = u * 0.18f, cap = StrokeCap.Round)
        drawCircle(mix(belly), radius = u * 0.13f, center = hand)
    }

    // 몸통
    drawRoundRect(
        color = mix(body),
        topLeft = Offset(cx - bodyW / 2f, bodyTop),
        size = Size(bodyW, bodyH),
        cornerRadius = CornerRadius(bodyW * 0.45f, bodyH * 0.45f)
    )
    // 배
    drawOval(
        color = mix(belly),
        topLeft = Offset(cx - bodyW * 0.30f, centerY + u * 0.10f),
        size = Size(bodyW * 0.60f, bodyH * 0.40f)
    )

    // 뿔
    listOf(-1f, 1f).forEach { side ->
        val base = Offset(cx + side * u * 0.30f, bodyTop + u * 0.10f)
        val tip = Offset(cx + side * u * 0.46f, bodyTop - u * 0.34f)
        val path = Path().apply {
            moveTo(base.x - u * 0.13f, base.y)
            lineTo(tip.x, tip.y)
            lineTo(base.x + u * 0.13f, base.y)
            close()
        }
        drawPath(path, mix(horn))
    }

    // 눈·입 (바라보는 방향으로 살짝 이동)
    val faceShift = facing * u * 0.08f
    listOf(-1f, 1f).forEach { side ->
        drawCircle(Color.White, radius = u * 0.13f, center = Offset(cx + faceShift + side * u * 0.22f, bodyTop + u * 0.42f))
        drawCircle(Color(0xFF221C35), radius = u * 0.065f, center = Offset(cx + faceShift * 1.6f + side * u * 0.22f, bodyTop + u * 0.44f))
    }
    drawArc(
        color = Color(0xFF221C35),
        startAngle = 15f,
        sweepAngle = 150f,
        useCenter = false,
        topLeft = Offset(cx + faceShift - u * 0.16f, bodyTop + u * 0.52f),
        size = Size(u * 0.32f, u * 0.24f),
        style = Stroke(width = u * 0.05f, cap = StrokeCap.Round)
    )
    // 볼터치
    listOf(-1f, 1f).forEach { side ->
        drawCircle(Color(0x66FF6B9D), radius = u * 0.11f, center = Offset(cx + faceShift + side * u * 0.38f, bodyTop + u * 0.60f))
    }

    // 앞쪽 팔 (몸통 위에)
    run {
        val swing = -armPhase * armSwing
        val shoulder = Offset(cx + facing * u * 0.42f, bodyTop + u * 0.38f)
        val hand = Offset(
            shoulder.x + sin(swing) * u * 0.58f * facing + facing * u * 0.08f,
            shoulder.y + cos(swing) * u * 0.58f
        )
        drawLine(mix(body), shoulder, hand, strokeWidth = u * 0.19f, cap = StrokeCap.Round)
        drawCircle(mix(belly), radius = u * 0.14f, center = hand)
    }
}
