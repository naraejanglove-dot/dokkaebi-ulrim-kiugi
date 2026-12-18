package com.wooseok.dokkaebi

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.os.Bundle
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
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.sin

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { MaterialTheme { StageScreen() } }
    }
}

@Composable
private fun StageScreen() {
    // 상태 저장: 앱을 닫으면 레벨·팬심·재료가 초기화되면 키우기 루프 자체가 끊긴다.
    // SharedPreferences에 핵심 수치만 저장하고, 공연 퀘스트는 날짜가 바뀌면 새로 시작한다.
    val context = androidx.compose.ui.platform.LocalContext.current
    val prefs = remember { context.getSharedPreferences("dokkaebi_save", Context.MODE_PRIVATE) }
    val today = remember { SimpleDateFormat("yyyyMMdd", Locale.KOREA).format(Date()) }
    val sameDay = remember { prefs.getString("quest_date", today) == today }
    var timeSec by remember { mutableFloatStateOf(0f) }
    var combo by remember { mutableIntStateOf(if (sameDay) prefs.getInt("combo", 0) else 0) }
    var gauge by remember { mutableIntStateOf(20) } // 0..100 응원 게이지
    var auto by remember { mutableStateOf(false) }
    var burst by remember { mutableStateOf(false) }
    var notice by remember { mutableStateOf("무대를 탭해서 응원해봐!") }
    var tab by remember { mutableStateOf("공연") }
    var fans by remember { mutableIntStateOf(prefs.getInt("fans", 300)) } // 팬심: 무대에서 모아 동료 강화에 쓴다. 시작값이 크면 강화가 공짜처럼 느껴져 퀘스트 보상(+500)으로 첫 강화를 여는 값으로 둔다
    var bursts by remember { mutableIntStateOf(if (sameDay) prefs.getInt("bursts", 0) else 0) } // 오늘 공연 퀘스트: 울림 폭발 횟수
    var questDone by remember { mutableStateOf(sameDay && prefs.getBoolean("quest_done", false)) }
    var inBattle by remember { mutableStateOf(false) }
    var room by remember { mutableIntStateOf(1) }
    // 1방 최대 HP는 2400+1*500=2900이다. 예전 초기값 2400이라 HP 바가 처음부터 83%로 보였다.
    var enemyHp by remember { mutableIntStateOf(2900) }
    // HP 바 잔상: 실제 HP는 즉시 꺾이고, 노란 잔상 바가 0.45초에 걸쳐 따라 줄어
    // 방금 얼마나 깎였는지 읽힌다. 잔상이 없으면 큰 데미지도 바 변화로 체감이 안 된다.
    var ghostHp by remember { mutableFloatStateOf(2900f) }
    var battleGauge by remember { mutableIntStateOf(20) }
    var lastDamage by remember { mutableIntStateOf(0) }
    var lastCrit by remember { mutableStateOf(false) }
    // 타격 순간(프레임 시계). 데미지 팝·적 피격 반응·공격자 돌진을 전부 이 값에서 뽑아야
    // 서로 어긋나지 않는다. 예전에는 데미지 숫자가 고정 표시되고 적 반응이 없어 타격감이 없었다.
    var hitTime by remember { mutableFloatStateOf(-10f) }
    var attacker by remember { mutableIntStateOf(-1) } // -1 = 돌진 중인 아군 없음(구슬 개입 등)
    var materials by remember { mutableIntStateOf(prefs.getInt("materials", 0)) }
    var heroLevel by remember { mutableIntStateOf(prefs.getInt("hero_level", 15)) } // 던전 재료로 올리는 실제 성장 수치
    // 동료 레벨도 실제 수치다. 무대 팬심으로 올려서 그 동료가 때릴 때 데미지에 반영한다.
    // 예전에는 카드에 13/12/14가 박혀만 있고 강화도 데미지 연결도 없었다.
    var purpleLevel by remember { mutableIntStateOf(prefs.getInt("purple_level", 13)) }
    var mintLevel by remember { mutableIntStateOf(prefs.getInt("mint_level", 12)) }
    var pinkLevel by remember { mutableIntStateOf(prefs.getInt("pink_level", 14)) }
    val upgradeCost = 3 + (heroLevel - 15) * 2 // 재료 비용은 레벨마다 오른다
    val atkPercent = 100 + (heroLevel - 15) * 10 // 강화 1레벨 = 공격 +10%
    var victory by remember { mutableStateOf(false) } // 승리 순간: 정면 승리 포즈로 얼굴을 보여준다
    var bossSonic by remember { mutableStateOf(false) } // 음파 울림은 보스(7방)만 쓴다
    // 효과음 토글: 미디어 볼륨과 별개로 앱 안에서 끌 수 있어야 한다(밤·공공장소).
    // 저장해 재실행해도 유지하고, Sfx.enabled에 바로 반영해 다음 타격부터 적용된다.
    var soundOn by remember { mutableStateOf(prefs.getBoolean("sound_on", true)) }
    val questReady = combo >= 50 && bursts >= 1

    // Sfx는 object라 Compose 상태를 직접 못 읽는다. 상태가 바뀔 때마다 동기화한다.
    LaunchedEffect(soundOn) { Sfx.enabled = soundOn }
    fun toggleSound() {
        soundOn = !soundOn
        Sfx.enabled = soundOn // LaunchedEffect를 기다리지 않고 즉시 반영
        notice = if (soundOn) "효과음 켰어" else "효과음 껐어 (저장돼서 다음에도 유지돼)"
    }

    // 핵심 수치가 바뀔 때마다 저장한다. 자동 응원 중 팬심이 자주 바뀌므로 apply()로 비동기 기록한다.
    LaunchedEffect(fans, materials, heroLevel, purpleLevel, mintLevel, pinkLevel, combo, bursts, questDone, soundOn) {
        prefs.edit()
            .putInt("fans", fans)
            .putInt("materials", materials)
            .putInt("hero_level", heroLevel)
            .putInt("purple_level", purpleLevel)
            .putInt("mint_level", mintLevel)
            .putInt("pink_level", pinkLevel)
            .putInt("combo", combo)
            .putInt("bursts", bursts)
            .putBoolean("quest_done", questDone)
            .putBoolean("sound_on", soundOn)
            .putString("quest_date", today)
            .apply()
    }

    val stageBg = rememberAssetBitmap("stage_bg.b64")
    val heroFrames = listOf(
        rememberAssetBitmap("hero_0.b64"), rememberAssetBitmap("hero_1.b64"),
        rememberAssetBitmap("hero_2.b64"), rememberAssetBitmap("hero_1.b64")
    )
    val purple = rememberAssetBitmap("purple.b64")
    val mint = rememberAssetBitmap("mint.b64")
    val pink = rememberAssetBitmap("pink.b64")
    val battleBg = rememberAssetBitmap("battle_bg.b64")
    val shadow = rememberAssetBitmap("shadow.b64")
    // 전투 전용 3/4 스프라이트: 몸은 우상단 적을 향하고 얼굴은 3/4로 보인다 (뒤통수 아님)
    val heroBattle = rememberAssetBitmap("hero_battle.b64")
    val purpleBattle = rememberAssetBitmap("purple_battle.b64")
    val mintBattle = rememberAssetBitmap("mint_battle.b64")
    val pinkBattle = rememberAssetBitmap("pink_battle.b64")

    LaunchedEffect(Unit) {
        var start = -1L
        while (true) {
            withFrameNanos { now ->
                if (start < 0) start = now
                timeSec = (now - start) / 1_000_000_000f
            }
        }
    }
    // 춤 프레임은 별도 delay 루프로 돌리지 않는다. delay 루프와 프레임 시계가
    // 따로 놀면 박자가 서서히 어긋나 프레임 교체 순간에 몸이 튀어 보인다.
    // 프레임 번호와 아래 연속 움직임(점프·기울기·눌림)을 같은 timeSec에서 뽑는다.
    // 한 사이클 0.56초: 프레임당 0.14초, 0=착지 1=스텝 2=점프 정점 3(=1)=내려오기.
    val danceCycle = (timeSec % 0.56f) / 0.56f // 0..1
    val frame = (danceCycle * heroFrames.size).toInt().coerceIn(0, heroFrames.size - 1)
    // 점프 높이 0..1. 정점(1.0)이 점프 프레임(2번, 사이클 0.5~0.75)의 한가운데 0.625에 온다.
    val heroHop = 0.5f - 0.5f * cos((danceCycle - 0.125f) * 6.2832f)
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
                Sfx.boss()
                battleGauge = maxOf(0, battleGauge - 25)
                notice = "보스 음파 울림! 울림 게이지 -25%"
                delay(900)
                bossSonic = false
                continue
            }
            if (enemyHp <= 0) continue // 승리 처리는 아래 LaunchedEffect가 맡는다
            attacker = turn % 4
            // 치명타를 공격자 주기와 같은 4로 잡으면 주인공 턴에만 치명타가 뜬다(동료는 영원히 없음).
            // 5턴 주기로 어긋나게 둬 네 명 모두 돌아가며 치명타를 낸다.
            val crit = turn % 5 == 3
            var dmg = 180 + (turn * 37) % 160
            if (crit) dmg *= 3
            if (questDone) dmg = dmg * 120 / 100
            dmg = dmg * atkPercent / 100
            // 동료가 때리는 턴에는 그 동료 레벨만큼 더 세진다 (시작 레벨 대비 +10%/레벨, 도연 강화와 같은 폭).
            // 주인공 턴(attacker 0)은 위 atkPercent가 이미 반영하므로 겹치지 않는다.
            dmg = when (attacker) {
                1 -> dmg * (100 + (purpleLevel - 13) * 10) / 100
                2 -> dmg * (100 + (mintLevel - 12) * 10) / 100
                3 -> dmg * (100 + (pinkLevel - 14) * 10) / 100
                else -> dmg
            }
            lastDamage = dmg
            lastCrit = crit
            hitTime = timeSec
            Sfx.hit(crit) // 타격음은 팝·피격 반응과 같은 순간에 나야 타격감이 붙는다
            enemyHp -= dmg
            battleGauge = minOf(100, battleGauge + 9)
        }
    }
    // 적 처치 처리: 자동전투·구슬·울림 폭발 어느 쪽으로 잡아도 같은 경로로 보상/승리 포즈/다음 방.
    // 예전에는 자동전투 틱 안에서만 검사해서 구슬로 잡으면 최대 0.9초 늦고 한 대를 더 맞혔다.
    LaunchedEffect(enemyHp, inBattle) {
        if (inBattle && enemyHp <= 0 && !victory) {
            materials += room
            fans += 30
            // 전투 중엔 대각 3/4, 승리 순간에만 정면 승리 포즈로 얼굴을 보여준다 (적 제외)
            victory = true
            Sfx.victory()
            delay(2000)
            victory = false
            if (room >= 7) {
                inBattle = false
                notice = "궁궐 던전 클리어! 시장에서 재료로 도연을 강화해봐"
                room = 1
            } else {
                room += 1
                notice = "${room - 1}방 클리어! 다음 방으로 이동"
            }
            enemyHp = 2400 + room * 500
        }
    }

    // 잔상 바 애니메이션: HP가 늘면(다음 방) 즉시 맞추고, 줄면 0.45초에 걸쳐 따라간다.
    // 새 타격이 오면 이 효과가 재시작돼 현재 잔상 위치에서 다시 이어진다.
    LaunchedEffect(enemyHp) {
        val target = maxOf(enemyHp, 0).toFloat()
        if (target >= ghostHp) {
            ghostHp = target
        } else {
            val start = ghostHp
            for (i in 1..15) {
                delay(30)
                ghostHp = start + (target - start) * i / 15f
            }
        }
    }

    fun cheer() {
        combo += 1
        fans += 3
        gauge = minOf(100, gauge + 4)
        notice = "♥ 응원 팡팡! 팬심 +3"
    }

    // 도연 강화는 시장·키우기 두 곳에서 같은 규칙으로 쓴다. 한쪽만 고쳐 규칙이 갈라지지 않게 함수 하나로 둔다.
    fun upgradeHero() {
        if (materials >= upgradeCost) {
            materials -= upgradeCost
            heroLevel += 1
            notice = "도연 Lv.$heroLevel! 공격력 ${atkPercent + 10}%가 됐어"
        } else {
            notice = "재료가 ${upgradeCost - materials}개 부족해. 던전 방을 깨면 방 번호만큼 받아"
        }
    }

    // 팬심 소비처: 동료 강화. 무대에서 모은 팬심이 던전 데미지로 돌아오는 고리다.
    // 비용은 500부터 레벨마다 +250. 팬심 획득(응원 +3, 자동 +2/0.65초, 퀘스트 +500)에 맞춘 값이다.
    fun companionCost(level: Int, startLevel: Int) = 500 + (level - startLevel) * 250
    fun upgradeCompanion(name: String) {
        val level = when (name) { "보라" -> purpleLevel; "초록" -> mintLevel; else -> pinkLevel }
        val start = when (name) { "보라" -> 13; "초록" -> 12; else -> 14 }
        val cost = companionCost(level, start)
        if (fans >= cost) {
            fans -= cost
            when (name) { "보라" -> purpleLevel += 1; "초록" -> mintLevel += 1; else -> pinkLevel += 1 }
            notice = "$name Lv.${level + 1}! 팬심 -$cost, 전투 데미지 +10%"
        } else {
            notice = "팬심이 ${cost - fans} 부족해. 무대에서 응원해 모아봐"
        }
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

        // 동료 3명 대형: 하랑 왼쪽, 보라 오른쪽 뒤, 초록 오른쪽 앞(작게).
        // 예전 대형(보라·초록 왼쪽 겹침, 전원 178dp)은 초록이 주인공 뒤에 가려 얼굴이 안 보였다.
        // 합성 미리보기로 네 명 얼굴이 다 보이는지 확인한 배치다.
        Companion(pink, Alignment.BottomStart, -8, 234, 152, timeSec, 4.2f)
        Companion(purple, Alignment.BottomEnd, -10, 266, 152, timeSec, 0f)
        Companion(mint, Alignment.BottomEnd, -3, 198, 130, timeSec, 2.1f)

        // 주인공 접지 그림자: 점프가 높을수록 작고 옅어져 발이 바닥에서 떨어진 게 읽힌다
        Box(
            Modifier.align(Alignment.BottomCenter)
                .padding(bottom = 190.dp)
                .width(112.dp).height(14.dp)
                .graphicsLayer {
                    scaleX = 1f - heroHop * 0.28f
                    alpha = 1f - heroHop * 0.45f
                }
                .clip(RoundedCornerShape(50))
                .background(Color.Black.copy(alpha = 0.38f))
        )
        // 주인공 프레임 애니메이션 (앞줄 중앙)
        // 상자 너비 240dp가 중요하다: 점프 프레임(hero_2, 460x509)은 다른 프레임(높이 620)보다
        // 가로로 넓어서, 너비 210dp 상자에서는 Fit이 높이를 262->232dp로 줄여 몸이 작아지고
        // 발이 15dp 떠 프레임마다 튀었다. 240dp면 세 프레임 모두 높이 262dp·발 위치 동일.
        Image(
            bitmap = heroFrames[frame],
            contentDescription = "도연 춤",
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 196.dp)
                .height(262.dp)
                .width(240.dp)
                .graphicsLayer {
                    // 회전·눌림의 기준을 발밑(아래 가운데)으로 둬 발이 바닥에서 미끄러지지 않게 한다
                    transformOrigin = TransformOrigin(0.5f, 1f)
                    translationY = -heroHop * 16f
                    rotationZ = sin(danceCycle * 6.2832f) * 2.5f
                    // 착지(hop=0) 순간 눌리고 점프 정점에서 원래대로: 프레임 사이를 잇는 눌림
                    scaleY = 1f - (1f - heroHop) * 0.035f
                    scaleX = 1f + (1f - heroHop) * 0.02f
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
            SoundToggle(soundOn) { toggleSound() }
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
            Text("① 응원해 팬심·버프 → ② 시장에서 던전 → ③ 재료·팬심으로 강화",
                color = Color.White.copy(alpha = 0.85f), fontSize = 11.sp, fontWeight = FontWeight.Bold)
            Text("v0.13 효과음 토글 · 상단에서 바로 끄고 켜기", color = Color.White.copy(alpha = 0.6f), fontSize = 10.sp)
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
                            Sfx.burst()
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
                MemberCard("도연", heroLevel, Modifier.weight(1f))
                MemberCard("보라", purpleLevel, Modifier.weight(1f))
                MemberCard("초록", mintLevel, Modifier.weight(1f))
                MemberCard("하랑", pinkLevel, Modifier.weight(1f))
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
                                    "홈" -> "지금 할 일을 한눈에 보여줘"
                                    "키우기" -> "재료로 도연을 강화할 수 있어"
                                    "공연" -> "공연 화면이야. 응원해서 팬심을 모아봐"
                                    "시장" -> "도깨비 시장에서 준비하고 던전으로 출발해"
                                    else -> "함께하는 동료를 확인해봐"
                                }
                            }
                            .padding(vertical = 6.dp)
                    )
                }
            }
        }

        // 홈·키우기·도감은 안내 문구만 있는 가짜 탭이 아니다. 실제 수치와 실제 동작만 보여준다.
        if (tab == "홈") {
            InfoPanel("홈", { tab = "공연" }) {
                Text(
                    "팬심 ♥$fans · 방망이 재료 ${materials}개\n" +
                        "도연 Lv.$heroLevel (공격력 ${atkPercent}%)\n" +
                        "공연 퀘스트: " + when {
                            questDone -> "완료 · 던전 응원 버프 +20% 받는 중"
                            questReady -> "달성! 공연 화면에서 보상 받기"
                            else -> "콤보 ${minOf(combo, 50)}/50 · 울림 폭발 ${minOf(bursts, 1)}/1"
                        },
                    color = Color(0xFFE6DEFF), fontSize = 14.sp, textAlign = TextAlign.Center
                )
                Text("앱을 닫아도 팬심·재료·레벨은 저장돼",
                    color = Color(0xFFBEB4DC), fontSize = 12.sp)
                Spacer(Modifier.height(14.dp))
                // 지금 상태에 맞는 다음 행동 하나만 크게 보여준다 (10초 안에 읽히는 동선)
                when {
                    !questDone -> ActionButton("공연 퀘스트 하러 가기", Color(0xFFFF5AA0), Modifier.fillMaxWidth()) { tab = "공연" }
                    materials >= upgradeCost -> ActionButton("재료로 도연 강화하러 가기", Color(0xFF6CE8A8), Modifier.fillMaxWidth()) { tab = "키우기" }
                    else -> ActionButton("시장에서 던전 출발하기", Color(0xFFFFB450), Modifier.fillMaxWidth()) { tab = "시장" }
                }
            }
        }

        if (tab == "키우기") {
            InfoPanel("키우기", { tab = "공연" }) {
                Text(
                    "도연 Lv.$heroLevel · 공격력 ${atkPercent}% · 재료 ${materials}개\n" +
                        "팬심 ♥$fans 보유 · 동료 강화 = 데미지 +10%",
                    color = Color(0xFFE6DEFF), fontSize = 14.sp, textAlign = TextAlign.Center
                )
                Spacer(Modifier.height(14.dp))
                ActionButton(
                    if (materials >= upgradeCost) "도연 강화 Lv.$heroLevel→${heroLevel + 1} · 재료 ${upgradeCost}개 (+10%)"
                    else "도연 강화 재료 ${materials}/${upgradeCost}개 (던전에서 모아)",
                    if (materials >= upgradeCost) Color(0xFF6CE8A8) else Color(0xFF8A7FB8),
                    Modifier.fillMaxWidth()
                ) { upgradeHero() }
                // 동료 강화: 무대 팬심을 쓰는 곳. 올리면 카드·도감 레벨과 전투 데미지가 같이 오른다.
                listOf(
                    Triple("보라", purpleLevel, 13),
                    Triple("초록", mintLevel, 12),
                    Triple("하랑", pinkLevel, 14)
                ).forEach { (name, level, start) ->
                    Spacer(Modifier.height(8.dp))
                    val cost = companionCost(level, start)
                    ActionButton(
                        if (fans >= cost) "$name 강화 Lv.$level→${level + 1} · 팬심 ${cost} (+10%)"
                        else "$name 강화 팬심 $fans/${cost} (무대에서 모아)",
                        if (fans >= cost) Color(0xFFFF9EC7) else Color(0xFF8A7FB8),
                        Modifier.fillMaxWidth()
                    ) { upgradeCompanion(name) }
                }
            }
        }

        if (tab == "도감") {
            InfoPanel("도감", { tab = "공연" }) {
                // 보유한 멤버만 보여준다. 총 동료 수·획득 방식은 아직 확정이 아니라 숫자로 박지 않는다.
                // 설정: 주인공은 도깨비왕의 아들, 시작 동료 3명은 인간 세계에서 만난 인간 친구(울림 각성).
                // 스토리 합류 동료는 도깨비로 가는 방향이며, 아직 합류 전이라 도감에 넣지 않는다.
                listOf(
                    CompanionInfo("도연", heroLevel, "도깨비 · 왕자", "무대 센터 · 울림파 공격", "울림 폭발"),
                    CompanionInfo("보라", purpleLevel, "인간 · 울림 각성", "메인 댄서 · 근접 연타", "별빛 스텝"),
                    CompanionInfo("초록", mintLevel, "인간 · 울림 각성", "음향·서브 보컬 · 원거리 견제", "공명 튜닝"),
                    CompanionInfo("하랑", pinkLevel, "인간 · 울림 각성", "응원·팬심 · 힐·버프", "하트 응원")
                ).forEach { info ->
                    Column(
                        Modifier.fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp)).background(Color(0xFF37235F))
                            .padding(horizontal = 14.dp, vertical = 10.dp)
                    ) {
                        Row(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(info.name, color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                            Text("Lv.${info.level}", color = Color(0xFFC8BEFF), fontSize = 13.sp)
                        }
                        Text("${info.species} · ${info.role}", color = Color(0xFFE6DEFF), fontSize = 13.sp)
                        Text("스킬: ${info.skill}", color = Color(0xFFFF9EC7), fontSize = 13.sp)
                    }
                    Spacer(Modifier.height(6.dp))
                }
                Text("새 동료는 스토리(도깨비)·뽑기(인간)로 만나는 방향으로 준비 중",
                    color = Color(0xFFBEB4DC), fontSize = 12.sp)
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
                ActionButton(
                    if (materials >= upgradeCost) "도연 강화 Lv.$heroLevel→${heroLevel + 1} · 재료 ${upgradeCost}개 (+10%)"
                    else "도연 강화 재료 ${materials}/${upgradeCost}개 (던전에서 모아)",
                    if (materials >= upgradeCost) Color(0xFF6CE8A8) else Color(0xFF8A7FB8),
                    Modifier.fillMaxWidth()
                ) { upgradeHero() }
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
            // 마지막 타격 후 지난 시간. 팝·피격·돌진이 같은 값을 공유한다.
            val hitAge = timeSec - hitTime
            val hitFresh = hitAge in 0f..0.28f // 적 피격 반응 구간
            val hitDecay = if (hitFresh) 1f - hitAge / 0.28f else 0f
            Box(Modifier.fillMaxSize().background(Color(0xFF0D0620))) {
                Image(bitmap = battleBg, contentDescription = null,
                    modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                Row(Modifier.fillMaxWidth().padding(12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween) {
                    Pill("궁궐 던전 $room/7방")
                    SoundToggle(soundOn) { toggleSound() }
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
                // 아군은 전투 전용 3/4 스프라이트(몸은 우상단 적 방향, 얼굴은 3/4로 보임)를 쓴다.
                // 정면 스프라이트는 무대·승리 포즈 전용으로 남긴다. 좌우 반전하면 방향이 깨지므로 flip 없음.
                // 뒤쪽 동료일수록 위쪽·작게, 앞쪽 주인공일수록 아래쪽·크게 둬 원근을 맞춘다.
                BattleUnit(purpleBattle, 2, 330, 118, attacker == 1, timeSec, 0f, hitAge)
                BattleUnit(mintBattle, 58, 356, 112, attacker == 2, timeSec, 2.1f, hitAge)
                BattleUnit(pinkBattle, 112, 306, 122, attacker == 3, timeSec, 4.2f, hitAge)
                BattleUnit(heroBattle, 18, 198, 176, attacker == 0, timeSec, 1f, hitAge)
                if (!victory) {
                // 몬스터: 우상단이지만 아군 얼굴이 가려지지 않게 살짝 내렸다 (400dp -> 348dp)
                Column(Modifier.align(Alignment.BottomEnd).padding(bottom = 348.dp, end = 12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(if (room >= 7) "그림자 도깨비 보스" else "그림자 도깨비", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold,
                        modifier = Modifier.background(Color(0xAA140A32), RoundedCornerShape(10.dp))
                            .padding(horizontal = 10.dp, vertical = 3.dp))
                    // HP 바: 노란 잔상(방금 깎인 양)이 뒤에 남고 분홍 실제 HP가 앞에 있다.
                    // 30% 아래에서는 빨갛게 바꿔 마무리 구간이 한눈에 읽힌다.
                    Box(Modifier.width(132.dp).height(12.dp).clip(RoundedCornerShape(6.dp)).background(Color(0xFF3A2A55))) {
                        Box(Modifier.fillMaxWidth((ghostHp / enemyMax).coerceIn(0f, 1f)).height(12.dp)
                            .background(Color(0xFFFFE27A)))
                        Box(Modifier.fillMaxWidth(maxOf(enemyHp, 0).toFloat() / enemyMax).height(12.dp)
                            .background(if (enemyHp * 10 <= enemyMax * 3) Color(0xFFFF4040) else Color(0xFFFF5AA0)))
                    }
                    Text("HP ${maxOf(enemyHp, 0)}/$enemyMax", color = Color.White, fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.background(Color(0xAA140A32), RoundedCornerShape(8.dp))
                            .padding(horizontal = 8.dp, vertical = 2.dp))
                    Image(bitmap = shadow, contentDescription = "그림자 도깨비",
                        modifier = Modifier.height(152.dp).width(158.dp)
                            .graphicsLayer {
                                // 피격 반응: 맞은 순간 옆으로 튕기고(아군 반대쪽) 눌렸다가 0.28초에 돌아온다.
                                // 반응이 없으면 숫자가 떠도 때린 느낌이 나지 않는다.
                                translationY = sin(timeSec * 3.14f) * 5f - hitDecay * 6f
                                translationX = sin(hitAge * 70f) * 7f * hitDecay + hitDecay * 10f
                                scaleY = 1f - hitDecay * 0.07f
                                scaleX = 1f + hitDecay * 0.05f
                            },
                        // 맞은 순간만 하얗게 번쩍인다 (투명 부분은 SrcAtop이라 칠해지지 않음)
                        colorFilter = if (hitFresh) ColorFilter.tint(
                            Color.White.copy(alpha = hitDecay * 0.35f), BlendMode.SrcAtop
                        ) else null,
                        contentScale = ContentScale.Fit)
                }
                }
                // 데미지 팝: 맞은 순간 크게 튀었다가 위로 떠오르며 사라진다.
                // 예전에는 숫자 크기만으로 CRITICAL을 판정해 울림 폭발(1500)도 치명타로 떴고,
                // 숫자가 다음 타격까지 고정돼 있어 어느 공격의 숫자인지 읽히지 않았다.
                if (lastDamage > 0 && !victory && hitAge in 0f..0.8f) {
                    val pop = when {
                        hitAge < 0.12f -> 0.7f + hitAge / 0.12f * 0.55f // 0.7 -> 1.25로 튀어오름
                        hitAge < 0.3f -> 1.25f - (hitAge - 0.12f) / 0.18f * 0.25f // 1.0으로 안착
                        else -> 1f
                    }
                    val popAlpha = if (hitAge < 0.5f) 1f else 1f - (hitAge - 0.5f) / 0.3f
                    Text(if (lastCrit) "CRITICAL\n$lastDamage" else "$lastDamage",
                        color = if (lastCrit) Color(0xFFFF9E5A) else Color(0xFFFFE27A),
                        fontSize = when {
                            lastCrit -> 32.sp
                            lastDamage >= 1000 -> 34.sp // 울림 폭발은 치명타가 아니어도 크게
                            else -> 25.sp
                        },
                        fontWeight = FontWeight.Bold, textAlign = TextAlign.Center,
                        modifier = Modifier.align(Alignment.Center).offset(x = 72.dp, y = (-66).dp)
                            .graphicsLayer {
                                scaleX = pop; scaleY = pop
                                alpha = popAlpha.coerceIn(0f, 1f)
                                translationY = -hitAge * 46f // 위로 떠오름
                            })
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
                                        if (victory || enemyHp <= 0) return@clickable
                                        val dmg = (if (questDone) 360 else 300) * atkPercent / 100
                                        // 구슬은 유저 개입이라 돌진하는 아군이 없다. 팝·피격 반응만 재생한다.
                                        attacker = -1; lastCrit = false
                                        Sfx.orb()
                                        lastDamage = dmg; hitTime = timeSec; enemyHp -= dmg
                                        battleGauge = minOf(100, battleGauge + 6)
                                        notice = "$label 구슬 울림 파동! $dmg"
                                    }.padding(top = 12.dp))
                        }
                        ActionButton("울림 폭발", Color(0xFFFF5AA0), Modifier.weight(1f)) {
                            if (victory || enemyHp <= 0) {
                                // 승리 포즈 중에는 게이지를 쓰지 않는다
                            } else if (battleGauge >= 100) {
                                val dmg = 1500 * atkPercent / 100
                                // 울림 폭발은 도연의 스킬이라 도연이 돌진하며, 치명타 표시는 붙이지 않는다.
                                attacker = 0; lastCrit = false
                                Sfx.burst()
                                battleGauge = 0; lastDamage = dmg; hitTime = timeSec; enemyHp -= dmg
                                notice = "울림 폭발! $dmg"
                            } else notice = "울림 게이지를 100%까지 채워봐"
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        MemberCard("도연", heroLevel, Modifier.weight(1f))
                        MemberCard("보라", purpleLevel, Modifier.weight(1f))
                        MemberCard("초록", mintLevel, Modifier.weight(1f))
                        MemberCard("하랑", pinkLevel, Modifier.weight(1f))
                    }
                    Spacer(Modifier.height(6.dp))
                    ActionButton("시장으로 돌아가기", Color(0xFFFFB450), Modifier.fillMaxWidth()) {
                        inBattle = false; tab = "시장"; victory = false; bossSonic = false
                        if (enemyHp <= 0) enemyHp = 2400 + room * 500
                    }
                }
            }
        }
    }
}

@Composable
private fun BattleUnit(bitmap: ImageBitmap, xDp: Int, bottomDp: Int, sizeDp: Int,
                       lunging: Boolean, timeSec: Float, phase: Float, hitAge: Float) {
    // 돌진은 타격 순간에 나갔다가 0.45초 안에 제자리로 돌아오는 곡선이다.
    // 예전에는 다음 턴(0.9초)까지 돌진 위치에 고정돼 있어 순간이동처럼 보였다.
    // 그림자도 몸과 같은 양만큼 따라가야 발밑에서 떨어져 보이지 않는다.
    val strike = if (lunging && hitAge in 0f..0.45f) sin(hitAge / 0.45f * 3.1416f) else 0f
    val strikeX = (strike * 38f).toInt()
    Box(Modifier.fillMaxSize()) {
        // 접지 그림자: 캐릭터가 떠 보이지 않게 발밑에 타원을 깐다
        Box(Modifier.align(Alignment.BottomStart)
            .offset(x = (xDp + strikeX + sizeDp / 8).dp)
            .padding(bottom = (bottomDp - 4).dp)
            .width((sizeDp * 9 / 16).dp).height(13.dp)
            .clip(RoundedCornerShape(50))
            .background(Color.Black.copy(alpha = 0.38f - strike * 0.12f)))
        Image(bitmap = bitmap, contentDescription = null,
            modifier = Modifier.align(Alignment.BottomStart)
                .offset(x = (xDp + strikeX).dp)
                .padding(bottom = bottomDp.dp)
                .height(sizeDp.dp).width((sizeDp * 3 / 4).dp)
                .graphicsLayer {
                    // 돌진은 우상단 몬스터를 향해 대각선으로: 오른쪽 + 위쪽
                    translationY = sin(timeSec * 6.28f + phase) * 6f - strike * 30f
                    // 타격 정점(돌진 중간)에서 살짝 커져 임팩트를 준다
                    scaleX = 1f + strike * 0.05f
                    scaleY = 1f + strike * 0.05f
                },
            contentScale = ContentScale.Fit)
    }
}

@Composable
private fun Companion(bitmap: ImageBitmap, align: Alignment, xDp: Int, bottomDp: Int, sizeDp: Int, timeSec: Float, phase: Float) {
    // 동료는 정지 이미지 1장이라 위아래로만 오르내리면 그림째 떠다니는 것처럼 보인다.
    // 발밑 기준 기울기·눌림·좌우 흔들림과 접지 그림자를 같이 줘 춤추는 몸으로 읽히게 한다.
    // 상자 너비는 높이의 150/178 비율: 초록(mint, 460x550)은 다른 동료(높이 620)보다 넓어
    // 좁은 상자에서는 Fit이 높이를 줄여 발이 떠 있었다. 이 비율이면 전원 표시 높이=sizeDp 동일.
    val hop = 0.5f - 0.5f * cos(timeSec * 11.22f + phase) // 주인공과 같은 0.56초 박자, 위상만 다르게
    val boxW = sizeDp * 150 / 178
    val shadowW = 84 * sizeDp / 178
    val shadowX = if (align == Alignment.BottomEnd) xDp - (boxW - shadowW) / 2 else xDp + (boxW - shadowW) / 2
    Box(Modifier.fillMaxSize()) {
        Box(
            Modifier.align(align)
                .offset(x = shadowX.dp)
                .padding(bottom = (bottomDp - 6).dp)
                .width(shadowW.dp).height(11.dp)
                .graphicsLayer {
                    scaleX = 1f - hop * 0.28f
                    alpha = 1f - hop * 0.45f
                }
                .clip(RoundedCornerShape(50))
                .background(Color.Black.copy(alpha = 0.38f))
        )
        Image(
            bitmap = bitmap,
            contentDescription = null,
            modifier = Modifier
                .align(align)
                .offset(x = xDp.dp)
                .padding(bottom = bottomDp.dp)
                .height(sizeDp.dp)
                .width(boxW.dp)
                .graphicsLayer {
                    transformOrigin = TransformOrigin(0.5f, 1f)
                    translationY = -hop * 11f
                    translationX = sin(timeSec * 5.61f + phase) * 4f
                    rotationZ = sin(timeSec * 5.61f + phase) * 3f
                    scaleY = 1f - (1f - hop) * 0.03f
                    scaleX = 1f + (1f - hop) * 0.018f
                },
            contentScale = ContentScale.Fit
        )
    }
}

@Composable
private fun androidx.compose.foundation.layout.BoxScope.InfoPanel(
    title: String, onClose: () -> Unit, content: @Composable () -> Unit
) {
    Column(
        Modifier.align(Alignment.Center).fillMaxWidth().padding(horizontal = 22.dp)
            .background(Color(0xF21B1035), RoundedCornerShape(20.dp))
            .border(2.dp, Color(0xFF966EFF), RoundedCornerShape(20.dp))
            .padding(20.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(title, color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(8.dp))
        content()
        Spacer(Modifier.height(12.dp))
        ActionButton("공연으로 돌아가기", Color(0xFFFF5AA0), Modifier.fillMaxWidth()) { onClose() }
    }
}

@Composable
private fun SoundToggle(soundOn: Boolean, onToggle: () -> Unit) {
    Text(
        if (soundOn) "♪ 소리 ON" else "♪ 소리 OFF",
        color = if (soundOn) Color(0xFF6CE8A8) else Color(0xFFBEB4DC),
        fontSize = 13.sp, fontWeight = FontWeight.Bold,
        modifier = Modifier.background(Color(0xCC140A32), RoundedCornerShape(18.dp))
            .clickable { onToggle() }
            .padding(horizontal = 12.dp, vertical = 8.dp)
    )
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

// 도감 표시용 동료 설정. 레벨은 실제 상태값을 그대로 받아 표시한다.
private data class CompanionInfo(
    val name: String,
    val level: Int,
    val species: String,
    val role: String,
    val skill: String
)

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
private fun rememberAssetBitmap(name: String): ImageBitmap {
    val context = androidx.compose.ui.platform.LocalContext.current
    return remember(name) { GameAssets.loadBitmap(context, name) }
}

// 전투 효과음. 음성(TTS·캐릭터 보이스)은 보류 중이라 넣지 않고, 타격·울림·승리
// 효과음만 코드로 합성한다. 에셋 파일을 늘리지 않고, 파형은 로컬에서 같은 수식으로
// 렌더해 피크(최대 0.86)·클리핑 없음·꼬리 감쇠를 확인한 값이다.
// 소리는 미디어 볼륨을 따르고, 앱 내 토글(enabled)로도 끌 수 있다. 끈 상태에서는
// 버퍼 합성조차 하지 않게 각 진입점에서 먼저 막는다(끄고 시작한 유저에게 합성 비용 없음).
private object Sfx {
    private const val SR = 44100
    @Volatile var enabled = true

    // 주파수가 f0에서 f1로 미끄러지는 사인파 + 배음 + 짧은 노이즈 어택.
    // 타격음은 피치가 떨어져야 "퍽" 하고, 울림음은 올라가며 길게 울려야 한다.
    private fun tone(
        durSec: Double, f0: Double, f1: Double, amp: Double,
        decay: Double, noiseAmp: Double, harmAmp: Double
    ): ShortArray {
        val n = (durSec * SR).toInt()
        val out = ShortArray(n)
        val rnd = java.util.Random(7)
        var phase = 0.0
        for (i in 0 until n) {
            val t = i.toDouble() / SR
            val f = f0 + (f1 - f0) * i / n
            phase += 2.0 * Math.PI * f / SR
            val attack = minOf(1.0, t / 0.005) // 클릭 노이즈 방지용 5ms 어택
            var v = amp * attack * exp(-decay * t) * (sin(phase) + harmAmp * sin(2.0 * phase))
            v += noiseAmp * attack * exp(-60.0 * t) * (rnd.nextDouble() * 2.0 - 1.0)
            out[i] = (v.coerceIn(-0.95, 0.95) * 32767).toInt().toShort()
        }
        return out
    }

    private fun victoryTone(): ShortArray {
        val notes = doubleArrayOf(523.25, 659.25, 783.99, 1046.5) // 도-미-솔-도
        val n = (0.8 * SR).toInt()
        val mix = DoubleArray(n)
        for (k in notes.indices) {
            val start = (k * 0.11 * SR).toInt()
            for (i in start until n) {
                val t = (i - start).toDouble() / SR
                val attack = minOf(1.0, t / 0.005)
                mix[i] += 0.32 * attack * exp(-8.0 * t) *
                    (sin(2.0 * Math.PI * notes[k] * t) + 0.3 * sin(4.0 * Math.PI * notes[k] * t))
            }
        }
        return ShortArray(n) { (mix[it].coerceIn(-0.95, 0.95) * 32767).toInt().toShort() }
    }

    // 버퍼는 한 번만 합성해 재사용한다. 타격마다 합성하면 자동전투 박자에 부담이 된다.
    private val hitBuf by lazy { tone(0.14, 340.0, 110.0, 0.55, 28.0, 0.25, 0.3) }
    private val critBuf by lazy { tone(0.26, 560.0, 170.0, 0.6, 16.0, 0.3, 0.45) }
    private val orbBuf by lazy { tone(0.30, 740.0, 1180.0, 0.4, 9.0, 0.0, 0.5) }
    private val burstBuf by lazy { tone(0.65, 200.0, 920.0, 0.55, 5.0, 0.12, 0.4) }
    private val bossBuf by lazy { tone(0.55, 170.0, 75.0, 0.6, 6.0, 0.05, 0.2) }
    private val victoryBuf by lazy { victoryTone() }

    fun hit(crit: Boolean) { if (enabled) play(if (crit) critBuf else hitBuf) }
    fun orb() { if (enabled) play(orbBuf) }
    fun burst() { if (enabled) play(burstBuf) }
    fun boss() { if (enabled) play(bossBuf) }
    fun victory() { if (enabled) play(victoryBuf) }

    private fun play(samples: ShortArray) {
        // 재생은 별도 스레드에서 하고 끝나면 반드시 release한다.
        // 메인 스레드에서 write하면 전투 프레임이 끊기고, release를 빼먹으면
        // AudioTrack이 쌓여 어느 순간 소리가 아예 안 난다.
        Thread {
            try {
                val track = AudioTrack.Builder()
                    .setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_GAME)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                            .build()
                    )
                    .setAudioFormat(
                        AudioFormat.Builder()
                            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                            .setSampleRate(SR)
                            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                            .build()
                    )
                    .setBufferSizeInBytes(samples.size * 2)
                    .setTransferMode(AudioTrack.MODE_STREAM)
                    .build()
                track.play()
                track.write(samples, 0, samples.size)
                // 버퍼가 샘플 전체 크기라 write가 바로 돌아온다. 재생 시간만큼
                // 기다리지 않고 stop하면 소리가 중간에 잘린다.
                Thread.sleep(samples.size * 1000L / SR + 80)
                track.stop()
                track.release()
            } catch (e: Exception) {
                // 소리 재생 실패가 전투를 멈추면 안 된다. 조용히 넘어간다.
            }
        }.start()
    }
}
