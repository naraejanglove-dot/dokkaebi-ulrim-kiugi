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
        var last = -1L
        var frames = 0
        var fpsWindowStart = -1L
        while (true) {
            withFrameNanos { now ->
                if (start < 0L) {
                    start = now
                    last = now
                    fpsWindowStart = now
                }
                timeSec = (now - start) / 1_000_000_000f
                frames++
                if (now - fpsWindowStart >= 500_000_000L) {
                    fps = (frames * 1_000_000_000L / (now - fpsWindowStart)).toInt()
                    frames = 0
                    fpsWindowStart = now
                }
                last = now
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF14102A))
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            text = "도깨비 울림 키우기 · Kotlin 움직임 테스트",
            color = Color.White,
            fontSize = 20.sp,
            fontWeight = FontWeight.Bold
        )
        Text(
            text = "일러스트를 통째로 흔드는 게 아니라 팔·다리를 따로 움직이는지, 발이 땅에 붙는지 봐줘.  FPS $fps",
            color = Color(0xFFCFC8FF),
            fontSize = 14.sp
        )

        SceneCanvas(
            mode = mode,
            t = timeSec,
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Button(onClick = { mode = Mode.STAGE }, modifier = Modifier.weight(1f)) {
                Text("무대 춤 보기")
            }
            Button(onClick = { mode = Mode.BATTLE }, modifier = Modifier.weight(1f)) {
                Text("전투 보기")
            }
        }
        Text(
            text = if (mode == Mode.STAGE) {
                "무대: 캐릭터마다 다른 춤·노래 모션, 음표, 스포트라이트"
            } else {
                "전투: 달려가서 때리고 돌아오기, 피격 반동, 데미지 숫자, 체력바"
            },
            color = Color(0xFF9E96D8),
            fontSize = 13.sp
        )
    }
}

@Composable
private fun SceneCanvas(mode: Mode, t: Float, modifier: Modifier = Modifier) {
    val textMeasurer = rememberTextMeasurer()
    Canvas(modifier = modifier.background(Color(0xFF1D1740))) {
        val w = size.width
        val h = size.height
        val groundY = h * 0.82f

        // 배경: 달과 언덕, 바닥
        drawCircle(Color(0xFFFFE9A8), radius = w * 0.07f, center = Offset(w * 0.84f, h * 0.14f))
        drawRect(Color(0xFF2A2158), topLeft = Offset(0f, groundY), size = Size(w, h - groundY))
        drawLine(Color(0xFF6E5BD6), Offset(0f, groundY), Offset(w, groundY), strokeWidth = w * 0.008f)

        if (mode == Mode.STAGE) {
            drawStage(t, w, h, groundY)
        } else {
            drawBattle(t, w, h, groundY, textMeasurer)
        }
    }
}

private fun DrawScope.drawStage(t: Float, w: Float, h: Float, groundY: Float) {
    // 스포트라이트
    val spots = listOf(0.18f, 0.40f, 0.62f, 0.84f)
    val spotColors = listOf(Color(0x33FFD166), Color(0x33EF476F), Color(0x3306D6A0), Color(0x33118AB2))
    spots.forEachIndexed { i, fx ->
        val path = Path().apply {
            moveTo(w * fx, 0f)
            lineTo(w * fx - w * 0.13f, groundY)
            lineTo(w * fx + w * 0.13f, groundY)
            close()
        }
        drawPath(path, spotColors[i])
        drawOval(
            color = Color(0x44FFFFFF),
            topLeft = Offset(w * fx - w * 0.11f, groundY - w * 0.035f),
            size = Size(w * 0.22f, w * 0.07f)
        )
    }

    val beat = t * 2.2f
    // 주인공: 좌우 스텝 + 양팔 웨이브
    drawCharacter(
        cx = w * 0.40f + sin(beat) * w * 0.025f,
        groundY = groundY,
        s = w * 0.0016f,
        body = Color(0xFFFF8FA3),
        belly = Color(0xFFFFE5EC),
        horn = Color(0xFFFFD166),
        phase = beat * 2f,
        armSwing = 1.5f,
        legSwing = 1.0f,
        bounce = abs(sin(beat * 2f)) * w * 0.025f,
        facing = 1f,
        flash = 0f
    )
    // 떡 장수: 쿵쿵 장단, 팔을 번갈아 내리찍기
    drawCharacter(
        cx = w * 0.18f,
        groundY = groundY,
        s = w * 0.00145f,
        body = Color(0xFF8AC926),
        belly = Color(0xFFF1FA8C),
        horn = Color(0xFF6A4C93),
        phase = beat * 2f + 1.2f,
        armSwing = 2.0f,
        legSwing = 0.35f,
        bounce = abs(sin(beat * 2f + 1.2f)) * w * 0.015f,
        facing = 1f,
        flash = 0f
    )
    // 처녀귀신: 둥실둥실, 팔을 천천히 흔들기
    drawCharacter(
        cx = w * 0.62f,
        groundY = groundY - w * 0.02f - sin(t * 1.6f) * w * 0.02f,
        s = w * 0.00145f,
        body = Color(0xFFB8F1FF),
        belly = Color(0xFFFFFFFF),
        horn = Color(0xFF118AB2),
        phase = t * 2.4f,
        armSwing = 0.7f,
        legSwing = 0.15f,
        bounce = 0f,
        facing = -1f,
        flash = 0f
    )
    // 구미호: 빙글 도는 느낌으로 좌우로 크게 스텝
    drawCharacter(
        cx = w * 0.84f + sin(beat + 2f) * w * 0.035f,
        groundY = groundY,
        s = w * 0.00145f,
        body = Color(0xFFFFB703),
        belly = Color(0xFFFFF3D6),
        horn = Color(0xFFFB8500),
        phase = beat * 2f + 2.4f,
        armSwing = 1.2f,
        legSwing = 1.3f,
        bounce = abs(sin(beat * 2f + 2.4f)) * w * 0.03f,
        facing = if (cos(beat + 2f) >= 0f) 1f else -1f,
        flash = 0f
    )

    // 음표: 아래에서 위로 떠오르며 사라지기
    for (i in 0 until 10) {
        val cycle = ((t * 0.35f + i * 0.137f) % 1f)
        val x = w * (0.12f + (i % 5) * 0.18f) + sin(t * 2f + i) * w * 0.035f
        val y = groundY - cycle * h * 0.55f
        val alpha = 1f - cycle
        drawCircle(Color(0xFFFFD166).copy(alpha = alpha), radius = w * 0.022f, center = Offset(x, y))
        drawLine(
            Color(0xFFFFD166).copy(alpha = alpha),
            Offset(x + w * 0.02f, y),
            Offset(x + w * 0.02f, y - w * 0.085f),
            strokeWidth = w * 0.01f,
            cap = StrokeCap.Round
        )
    }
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
