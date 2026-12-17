package com.wooseok.dokkaebi

import android.graphics.BitmapFactory
import android.os.Bundle
import android.util.Base64
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlin.math.sin

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { MaterialTheme { StageScreen() } }
    }
}

@Composable
private fun StageScreen() {
    var frame by remember { mutableIntStateOf(0) }
    var timeSec by remember { mutableFloatStateOf(0f) }
    var combo by remember { mutableIntStateOf(0) }
    var gauge by remember { mutableIntStateOf(20) } // 0..100 응원 게이지
    var auto by remember { mutableStateOf(false) }
    var burst by remember { mutableStateOf(false) }
    var notice by remember { mutableStateOf("무대를 탭해서 응원해봐!") }
    var tab by remember { mutableStateOf("공연") }
    var fans by remember { mutableIntStateOf(12483) } // 팬심: 무대에서 모아 던전 응원 버프로 쓴다
    var bursts by remember { mutableIntStateOf(0) } // 오늘 공연 퀘스트: 울림 폭발 횟수
    var questDone by remember { mutableStateOf(false) }
    var inBattle by remember { mutableStateOf(false) }
    var room by remember { mutableIntStateOf(1) }
    var enemyHp by remember { mutableIntStateOf(2400) }
    var battleGauge by remember { mutableIntStateOf(20) }
    var lastDamage by remember { mutableIntStateOf(0) }
    var attacker by remember { mutableIntStateOf(0) }
    var materials by remember { mutableIntStateOf(0) }
    var victory by remember { mutableStateOf(false) } // 승리 순간: 정면 승리 포즈로 얼굴을 보여준다
    var bossSonic by remember { mutableStateOf(false) } // 음파 울림은 보스(7방)만 쓴다
    val questReady = combo >= 50 && bursts >= 1

    val stageBg = rememberBitmap(GameAssets.stageBg)
    val heroFrames = listOf(
        rememberBitmap(GameAssets.hero0), rememberBitmap(GameAssets.hero1),
        rememberBitmap(GameAssets.hero2), rememberBitmap(GameAssets.hero1)
    )
    val purple = rememberBitmap(GameAssets.purple)
    val mint = rememberBitmap(GameAssets.mint)
    val pink = rememberBitmap(GameAssets.pink)
    val battleBg = rememberBitmap(GameAssets.battleBg)
    val shadow = rememberBitmap(GameAssets.shadow)

    LaunchedEffect(Unit) {
        var start = -1L
        while (true) {
            withFrameNanos { now ->
                if (start < 0) start = now
                timeSec = (now - start) / 1_000_000_000f
            }
        }
    }
    LaunchedEffect(Unit) {
        // 4프레임만으로는 끊겨 보인다. 프레임 교체는 150ms로 빠르게 하고,
        // 프레임 사이에는 아래 graphicsLayer의 연속 움직임(통통·기울기·눌림)으로 이어 붙인다.
        while (true) { delay(150); frame = (frame + 1) % heroFrames.size }
    }
    LaunchedEffect(auto) {
        while (auto) {
            delay(650)
            combo += 1
            fans += 2
            gauge = minOf(100, gauge + 3)
        }
    }
    LaunchedEffect(burst) {
        if (burst) { delay(1400); burst = false }
    }

    // 던전 자동 전투: 동료가 번갈아 달려들어 때리고, 공연 퀘스트 버프가 있으면 +20%
    LaunchedEffect(inBattle) {
        var turn = 0
        while (inBattle) {
            delay(900)
            if (victory) continue // 승리 포즈 보여주는 동안 전투 정지
            turn += 1
            // 보스(7방)만 음파 울림 공격: 울림 게이지를 깎아 개입 타이밍을 흔든다
            if (room >= 7 && turn % 3 == 0) {
                bossSonic = true
                battleGauge = maxOf(0, battleGauge - 25)
                notice = "보스 음파 울림! 울림 게이지 -25%"
                delay(900)
                bossSonic = false
                continue
            }
            attacker = turn % 4
            val crit = turn % 4 == 0
            var dmg = 180 + (turn * 37) % 160
            if (crit) dmg *= 3
            if (questDone) dmg = dmg * 120 / 100
            lastDamage = dmg
            enemyHp -= dmg
            battleGauge = minOf(100, battleGauge + 9)
            if (enemyHp <= 0) {
                materials += room
                fans += 30
                // 전투 중엔 대각 뒷모습, 승리 순간에만 정면 승리 포즈로 얼굴을 보여준다 (적 제외)
                victory = true
                delay(2000)
                victory = false
                if (room >= 7) {
                    inBattle = false
                    notice = "궁궐 던전 클리어! 방망이 재료 +$materials · 팬심 +210"
                    room = 1
                } else {
                    room += 1
                    notice = "${room - 1}방 클리어! 다음 방으로 이동"
                }
                enemyHp = 2400 + room * 500
            }
        }
    }

    fun cheer() {
        combo += 1
        fans += 3
        gauge = minOf(100, gauge + 4)
        notice = "♥ 응원 팡팡! 팬심 +3"
    }

    Box(Modifier.fillMaxSize().background(Color(0xFF160B33))) {
        Image(
            bitmap = stageBg,
            contentDescription = null,
            modifier = Modifier.fillMaxSize(),
            contentScale = ContentScale.Crop
        )
        // 무대 탭 영역 (하단 UI보다 먼저 그려져 버튼이 우선함)
        Box(Modifier.fillMaxSize().clickable { cheer() })

        // 동료 3명 (뒷줄, 박자 맞춰 통통)
        Companion(purple, Alignment.BottomStart, 0, 238, timeSec, 0f)
        Companion(mint, Alignment.BottomStart, 74, 252, timeSec, 2.1f)
        Companion(pink, Alignment.BottomEnd, 0, 238, timeSec, 4.2f)

        // 주인공 프레임 애니메이션 (앞줄 중앙)
        // 프레임 교체 사이를 연속 움직임으로 메워 GIF처럼 뚝뚝 끊기지 않게 한다.
        Image(
            bitmap = heroFrames[frame],
            contentDescription = "도연 춤",
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 196.dp)
                .height(262.dp)
                .width(210.dp)
                .graphicsLayer {
                    val beat = sin(timeSec * 12.56f) // 박자마다 통통
                    translationY = -kotlin.math.abs(beat) * 14f
                    rotationZ = sin(timeSec * 6.28f) * 2.5f
                    scaleY = 1f - kotlin.math.abs(beat) * 0.03f
                    scaleX = 1f + kotlin.math.abs(beat) * 0.02f
                },
            contentScale = ContentScale.Fit
        )

        if (burst) {
            Text(
                "✨ 울림 폭발! ✨",
                color = Color(0xFFFFE27A), fontSize = 34.sp, fontWeight = FontWeight.Bold,
                modifier = Modifier.align(Alignment.Center).offset(y = (-90).dp)
            )
        }

        // 상단 HUD
        Row(
            Modifier.fillMaxWidth().padding(12.dp),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Pill("♥ 응원 $gauge%")
            Pill("콤보 x$combo")
        }
        Column(
            Modifier.align(Alignment.TopCenter).padding(top = 54.dp)
                .background(Color(0xCC1B1035), RoundedCornerShape(14.dp))
                .padding(horizontal = 14.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                "오늘 공연 퀘스트  콤보 ${minOf(combo, 50)}/50 · 울림 폭발 ${minOf(bursts, 1)}/1",
                color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold
            )
            Text(
                when {
                    questDone -> "퀘스트 완료! 던전 응원 버프 +20% 받는 중"
                    questReady -> "퀘스트 달성! 아래 스킬 자리에서 보상 받기"
                    else -> "보상: 팬심 +500 · 던전 응원 버프 +20%"
                },
                color = Color(0xFFFFD25A), fontSize = 12.sp
            )
            Text(
                "팬심 ♥$fans · 주간 연습 랭킹 7위 (실유저 랭킹은 서버 붙일 때)",
                color = Color(0xFFC8BEFF), fontSize = 11.sp
            )
            Text("v0.5 던전 전투", color = Color.White.copy(alpha = 0.6f), fontSize = 10.sp)
        }
        Text(
            notice,
            color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold,
            modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 466.dp)
                .background(Color(0xAA1B1035), RoundedCornerShape(14.dp))
                .padding(horizontal = 14.dp, vertical = 6.dp)
        )

        // 하단 UI
        Column(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth()
                .background(Color(0xF21B1035)).padding(10.dp)
        ) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ActionButton(
                    if (questReady && !questDone) "퀘스트 보상" else "스킬",
                    Color(0xFFFF5AA0), Modifier.weight(1f)
                ) {
                    when {
                        questReady && !questDone -> {
                            questDone = true; fans += 500
                            notice = "공연 퀘스트 완료! 팬심 +500, 던전 버프 +20%"
                        }
                        gauge >= 100 -> {
                            gauge = 0; burst = true; bursts += 1; combo += 25; fans += 50
                            notice = "울림 폭발! 콤보 +25 · 팬심 +50"
                        }
                        else -> notice = "게이지를 100%까지 채워봐 (${gauge}%)"
                    }
                }
                ActionButton(if (auto) "♪팡팡! 자동 ON" else "♪팡팡! 자동 OFF", Color(0xFF5AC8FF), Modifier.weight(1.2f)) {
                    auto = !auto
                    notice = if (auto) "자동 응원 시작!" else "자동 응원 끔"
                }
                ActionButton("시장으로", Color(0xFFFFB450), Modifier.weight(1f)) {
                    tab = "시장"
                    notice = if (questDone) "도깨비 시장에서 응원 버프 +20%로 던전 출발!" else "공연 퀘스트를 깨면 응원 버프를 받아"
                }
            }
            Spacer(Modifier.height(8.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                MemberCard("도연", 15, Modifier.weight(1f))
                MemberCard("보라", 13, Modifier.weight(1f))
                MemberCard("초록", 12, Modifier.weight(1f))
                MemberCard("하랑", 14, Modifier.weight(1f))
            }
            Spacer(Modifier.height(6.dp))
            Row(Modifier.fillMaxWidth()) {
                // 무대에서 바로 던전으로 가지 않는다. 하단은 도깨비 시장으로 두고, 시장에서 던전으로 출발한다.
                listOf("홈", "키우기", "공연", "시장", "도감").forEach { label ->
                    Text(
                        label,
                        color = if (label == tab) Color(0xFFFFD25A) else Color(0xFFBEB4DC),
                        fontSize = 14.sp,
                        fontWeight = if (label == tab) FontWeight.Bold else FontWeight.Normal,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.weight(1f)
                            .clip(RoundedCornerShape(10.dp))
                            .clickable {
                                tab = label
                                notice = when (label) {
                                    "공연" -> "공연 화면이야. 응원해서 팬심을 모아봐"
                                    "시장" -> "도깨비 시장에서 준비하고 던전으로 출발해"
                                    else -> "$label 화면은 다음 단계에서 열려"
                                }
                            }
                            .padding(vertical = 6.dp)
                    )
                }
            }
        }

        if (tab == "시장") {
            Column(
                Modifier.align(Alignment.Center).fillMaxWidth().padding(horizontal = 22.dp)
                    .background(Color(0xF21B1035), RoundedCornerShape(20.dp))
                    .border(2.dp, Color(0xFFFFB450), RoundedCornerShape(20.dp))
                    .padding(20.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text("도깨비 시장", color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(8.dp))
                Text(
                    "여기서 준비하고 요괴 던전으로 출발해\n던전 보상: 방망이 재료·장비·동료 성장\n" +
                        "그 성장이 다시 무대 점수와 랭킹을 올려줘\n" +
                        "지금 팬심 ♥$fans · 응원 버프 ${if (questDone) "+20%" else "없음 (공연 퀘스트 필요)"}",
                    color = Color(0xFFE6DEFF), fontSize = 14.sp, textAlign = TextAlign.Center
                )
                Spacer(Modifier.height(14.dp))
                ActionButton("궁궐 던전 출발 (1~7방)", Color(0xFF5AC8FF), Modifier.fillMaxWidth()) {
                    inBattle = true
                }
                Spacer(Modifier.height(8.dp))
                ActionButton("공연으로 돌아가기", Color(0xFFFF5AA0), Modifier.fillMaxWidth()) {
                    tab = "공연"
                }
                Spacer(Modifier.height(8.dp))
                Text(
                    "방 이동·자동 전투·울림 구슬 개입 · 방망이 재료 ${materials}개 보유",
                    color = Color(0xFFBEB4DC), fontSize = 12.sp
                )
            }
        }

        if (inBattle) {
            val enemyMax = 2400 + room * 500
            Box(Modifier.fillMaxSize().background(Color(0xFF0D0620))) {
                Image(bitmap = battleBg, contentDescription = null,
                    modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                Row(Modifier.fillMaxWidth().padding(12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween) {
                    Pill("궁궐 던전 $room/7방")
                    Pill("달빛 인장 ${minOf(room / 3, 2)}/2")
                }
                Column(Modifier.align(Alignment.TopCenter).padding(top = 54.dp)
                    .background(Color(0xCC1B1035), RoundedCornerShape(14.dp))
                    .padding(horizontal = 14.dp, vertical = 8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("그림자 도깨비 출현!", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                    Text(if (questDone) "응원 버프 +20% 적용 중 · 울림 구슬로 개입해봐" else "공연 퀘스트를 깨면 응원 버프 +20%",
                        color = Color(0xFFFFD25A), fontSize = 12.sp)
                }
                // 대각 대립(세로 화면): 아군은 좌하단 전경, 몬스터는 우상단 중경.
                // 아군 스프라이트는 우상단을 향한 3/4 뒷모습, 몬스터는 좌하단을 향한 3/4 앞모습으로 그려야 한다.
                // (현재 정면 스프라이트는 방향 에셋 교체 전까지의 자리표시자다. battle_diagonal_preview_v3 참고)
                // 뒤쪽 동료일수록 위쪽·작게, 앞쪽 주인공일수록 아래쪽·크게 둬 원근을 맞춘다.
                BattleUnit(purple, 2, 330, 118, attacker == 1, true, timeSec, 0f)
                BattleUnit(mint, 58, 356, 112, attacker == 2, true, timeSec, 2.1f)
                BattleUnit(pink, 112, 306, 122, attacker == 3, false, timeSec, 4.2f)
                BattleUnit(heroFrames[frame], 18, 198, 176, attacker == 0, false, timeSec, 1f)
                if (!victory) {
                // 몬스터: 우상단이지만 아군 얼굴이 가려지지 않게 살짝 내렸다 (400dp -> 348dp)
                Column(Modifier.align(Alignment.BottomEnd).padding(bottom = 348.dp, end = 12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(if (room >= 7) "그림자 도깨비 보스" else "그림자 도깨비", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold,
                        modifier = Modifier.background(Color(0xAA140A32), RoundedCornerShape(10.dp))
                            .padding(horizontal = 10.dp, vertical = 3.dp))
                    Box(Modifier.width(132.dp).height(10.dp).clip(RoundedCornerShape(5.dp)).background(Color(0xFF3A2A55))) {
                        Box(Modifier.fillMaxWidth(maxOf(enemyHp, 0).toFloat() / enemyMax).height(10.dp)
                            .background(Color(0xFFFF5AA0)))
                    }
                    Image(bitmap = shadow, contentDescription = "그림자 도깨비",
                        modifier = Modifier.height(152.dp).width(158.dp)
                            .graphicsLayer { translationY = sin(timeSec * 3.14f) * 5f },
                        contentScale = ContentScale.Fit)
                }
                }
                if (lastDamage > 0 && !victory) {
                    Text(if (lastDamage >= 700) "CRITICAL\n$lastDamage" else "$lastDamage",
                        color = Color(0xFFFFE27A), fontSize = if (lastDamage >= 700) 30.sp else 24.sp,
                        fontWeight = FontWeight.Bold, textAlign = TextAlign.Center,
                        modifier = Modifier.align(Alignment.Center).offset(x = 72.dp, y = (-66).dp))
                }
                if (bossSonic) {
                    Text("♪ 음파 울림! ♪", color = Color(0xFFB79CFF), fontSize = 30.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.align(Alignment.Center).offset(x = 40.dp, y = (-40).dp)
                            .graphicsLayer { scaleX = 1f + sin(timeSec * 18f) * 0.08f; scaleY = scaleX })
                }
                if (victory) {
                    // 승리 포즈: 적 없이 주인공·동료 정면으로 얼굴을 보여준다
                    Column(Modifier.align(Alignment.Center).offset(y = (-70).dp),
                        horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("✨ 승리! ✨", color = Color(0xFFFFE27A), fontSize = 40.sp, fontWeight = FontWeight.Bold)
                        Text("방망이 재료 +$room · 팬심 +30", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold,
                            modifier = Modifier.background(Color(0xAA1B1035), RoundedCornerShape(12.dp))
                                .padding(horizontal = 12.dp, vertical = 5.dp))
                    }
                    Row(Modifier.align(Alignment.BottomCenter).padding(bottom = 190.dp),
                        verticalAlignment = Alignment.Bottom) {
                        listOf(purple, heroFrames[0], pink, mint).forEachIndexed { i, bmp ->
                            Image(bitmap = bmp, contentDescription = null,
                                modifier = Modifier.height(if (i == 1) 210.dp else 170.dp)
                                    .width(if (i == 1) 150.dp else 118.dp)
                                    .graphicsLayer { translationY = -kotlin.math.abs(sin(timeSec * 9.42f + i)) * 16f },
                                contentScale = ContentScale.Fit)
                        }
                    }
                }
                Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth()
                    .background(Color(0xF21B1035)).padding(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("울림 게이지", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.width(8.dp))
                        Box(Modifier.weight(1f).height(12.dp).clip(RoundedCornerShape(6.dp)).background(Color(0xFF3A2A55))) {
                            Box(Modifier.fillMaxWidth(battleGauge / 100f).height(12.dp).background(Color(0xFFFF5AA0)))
                        }
                        Spacer(Modifier.width(8.dp))
                        Text("$battleGauge%", color = Color.White, fontSize = 13.sp)
                    }
                    Spacer(Modifier.height(8.dp))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        listOf("달" to Color(0xFF8A6CFF), "불" to Color(0xFFFF7A59), "물" to Color(0xFF5AC8FF),
                            "바람" to Color(0xFF6CE8A8), "별" to Color(0xFFFFD25A)).forEach { (label, color) ->
                            Text(label, color = Color(0xFF1E0A28), fontSize = 14.sp, fontWeight = FontWeight.Bold,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.size(46.dp).clip(RoundedCornerShape(23.dp)).background(color)
                                    .clickable {
                                        val dmg = if (questDone) 360 else 300
                                        lastDamage = dmg; enemyHp -= dmg
                                        battleGauge = minOf(100, battleGauge + 6)
                                        notice = "$label 구슬 울림 파동! $dmg"
                                    }.padding(top = 12.dp))
                        }
                        ActionButton("울림 폭발", Color(0xFFFF5AA0), Modifier.weight(1f)) {
                            if (battleGauge >= 100) {
                                battleGauge = 0; lastDamage = 1500; enemyHp -= 1500
                                notice = "울림 폭발! 1500"
                            } else notice = "울림 게이지를 100%까지 채워봐"
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        MemberCard("도연", 15, Modifier.weight(1f))
                        MemberCard("보라", 13, Modifier.weight(1f))
                        MemberCard("초록", 12, Modifier.weight(1f))
                        MemberCard("하랑", 14, Modifier.weight(1f))
                    }
                    Spacer(Modifier.height(6.dp))
                    ActionButton("시장으로 돌아가기", Color(0xFFFFB450), Modifier.fillMaxWidth()) {
                        inBattle = false; tab = "시장"
                    }
                }
            }
        }
    }
}

@Composable
private fun BattleUnit(bitmap: ImageBitmap, xDp: Int, bottomDp: Int, sizeDp: Int,
                       lunging: Boolean, flip: Boolean, timeSec: Float, phase: Float) {
    Box(Modifier.fillMaxSize()) {
        Image(bitmap = bitmap, contentDescription = null,
            modifier = Modifier.align(Alignment.BottomStart)
                .offset(x = (xDp + if (lunging) 30 else 0).dp)
                .padding(bottom = bottomDp.dp)
                .height(sizeDp.dp).width((sizeDp * 3 / 4).dp)
                .graphicsLayer {
                    scaleX = if (flip) -1f else 1f
                    // 돌진은 우상단 몬스터를 향해 대각선으로: 오른쪽 + 위쪽
                    translationY = sin(timeSec * 6.28f + phase) * 6f - if (lunging) 26f else 0f
                },
            contentScale = ContentScale.Fit)
    }
}

@Composable
private fun Companion(bitmap: ImageBitmap, align: Alignment, xDp: Int, bottomDp: Int, timeSec: Float, phase: Float) {
    Box(Modifier.fillMaxSize()) {
        Image(
            bitmap = bitmap,
            contentDescription = null,
            modifier = Modifier
                .align(align)
                .offset(x = xDp.dp)
                .padding(bottom = bottomDp.dp)
                .height(178.dp)
                .width(132.dp)
                .graphicsLayer { translationY = sin(timeSec * 6.28f + phase) * 9f },
            contentScale = ContentScale.Fit
        )
    }
}

@Composable
private fun Pill(text: String) {
    Text(
        text, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold,
        modifier = Modifier.background(Color(0xCC140A32), RoundedCornerShape(18.dp))
            .padding(horizontal = 16.dp, vertical = 8.dp)
    )
}

@Composable
private fun ActionButton(label: String, color: Color, modifier: Modifier, onClick: () -> Unit) {
    Text(
        label, color = Color(0xFF1E0A28), fontSize = 15.sp, fontWeight = FontWeight.Bold,
        textAlign = TextAlign.Center,
        modifier = modifier.clip(RoundedCornerShape(14.dp)).background(color)
            .clickable { onClick() }.padding(vertical = 13.dp)
    )
}

@Composable
private fun MemberCard(name: String, level: Int, modifier: Modifier) {
    Column(
        modifier.clip(RoundedCornerShape(12.dp)).background(Color(0xFF37235F))
            .border(1.5.dp, Color(0xFF966EFF), RoundedCornerShape(12.dp))
            .padding(vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(name, color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.Bold)
        Text("Lv.$level", color = Color(0xFFC8BEFF), fontSize = 13.sp)
    }
}

@Composable
private fun rememberBitmap(base64: String): ImageBitmap = remember(base64) {
    val bytes = Base64.decode(base64, Base64.DEFAULT)
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size).asImageBitmap()
}
