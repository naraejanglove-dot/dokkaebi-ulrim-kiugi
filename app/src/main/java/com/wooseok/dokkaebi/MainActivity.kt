package com.wooseok.dokkaebi

import android.content.Context
import android.content.pm.ActivityInfo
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
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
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
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.random.Random
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.sin

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            // 기기 글자 크기(접근성 확대)가 크면 이름표·버튼 글자가 화면을
            // 덮고 잘린다(실기기 영상). 게임 UI는 글자 배율을 1.0으로 고정해
            // 어느 기기에서든 같은 레이아웃이 나오게 한다.
            val baseDensity = LocalDensity.current
            CompositionLocalProvider(
                LocalDensity provides Density(baseDensity.density, 1f)
            ) { MaterialTheme { StageScreen() } }
        }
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
    // 오프닝: 처음 켠 사람에게 금지령 전제와 핵심 루프(무대 팬심 -> 시장 ->
    // 던전 보상 -> 강화 -> 다시 무대)를 한 화면으로 보여준다. 기존 세이브
    // (fans 키가 이미 있음)는 업데이트 때 갑자기 오프닝이 끼지 않게 본 것으로
    // 치고, 홈에서 다시 볼 수 있다. 닫으면 intro_seen으로 저장돼 다시 안 뜬다.
    var showIntro by remember {
        mutableStateOf(!prefs.getBoolean("intro_seen", false) && !prefs.contains("fans"))
    }
    var introSeen by remember { mutableStateOf(prefs.getBoolean("intro_seen", false)) }
    var fans by remember { mutableIntStateOf(prefs.getInt("fans", 300)) } // 팬심: 무대에서 모아 동료 강화에 쓴다. 시작값이 크면 강화가 공짜처럼 느껴져 퀘스트 보상(+500)으로 첫 강화를 여는 값으로 둔다
    var bursts by remember { mutableIntStateOf(if (sameDay) prefs.getInt("bursts", 0) else 0) } // 오늘 공연 퀘스트: 울림 폭발 횟수
    var questDone by remember { mutableStateOf(sameDay && prefs.getBoolean("quest_done", false)) }
    var inBattle by remember { mutableStateOf(false) }
    var room by remember { mutableIntStateOf(1) }
    // 던전 단계: 보스(7방)를 깨면 다음 단계가 열린다. 단계마다 적 HP +40%·반격 +20%·
    // 방 보상(재료 +1·팬심 +10)이 올라, 강화한 만큼 더 센 던전에 도전하는 고리가 된다.
    // 예전에는 보스를 깨도 기록이 없어 같은 1~7방만 반복됐다. 클리어 횟수는 저장한다.
    var dungeonClears by remember { mutableIntStateOf(prefs.getInt("dungeon_clears", 0)) }
    // 스토리 합류 동료 뭉치: 어릴 적 소꿉친구 도깨비가 걱정돼 쫓아와, 던전 1단계를
    // 깨면 합류한다. 별도 저장 키 없이 클리어 횟수에서 파생하므로 이미 1단계를
    // 깬 기존 세이브도 업데이트 즉시 합류 상태가 된다. 효과는 탱커답게 적 반격
    // 피해 -15%(뭉치 방패). 시뮬 기준(공연 버프+재료 전액 도연 강화, 개입 제외):
    // 방패가 없으면 4단계 체력 98/1720으로 아슬아슬하고 5단계에서 전멸해 절벽이
    // 생기는데, 방패가 있으면 5단계 248/1880 클리어, 6단계는 동료 팬심 강화나
    // 구슬·울림 폭발 개입이 필요해져 무대↔던전 두 축을 다 쓰게 된다.
    val mungchiJoined = dungeonClears >= 1
    // 합류 연출은 0->1로 바뀌는 순간에만 띄운다. 이미 합류한 세이브로 앱을 켤 때마다
    // 다시 띄우면 축하가 아니라 방해가 되므로, 저장값이 아닌 이번 실행의 전환으로만 켠다.
    var showMungchiJoin by remember { mutableStateOf(false) }
    // 두 번째 스토리 합류 동료 떡 장수 도깨비: 시장 상인 어른이 왕자 편을 들어
    // 던전 2단계를 깨면 합류한다(companion-settings 설계안의 챕터 동료를 단계
    // 클리어에 대응). 뭉치와 같은 파생 방식이라 기존 세이브도 즉시 합류 상태다.
    // 효과는 꿀떡 보급: 방 클리어 재료 +1(런당 +7). 재료가 도연 강화·장비
    // 강화의 공통 재화라, 합류 후 강화 선택이 조금 더 자주 열린다.
    val tteokJoined = dungeonClears >= 2
    val tteokMaterialBonus = if (tteokJoined) 1 else 0
    var showTteokJoin by remember { mutableStateOf(false) }
    // 세 번째 스토리 합류 동료 수줍은 처녀귀신: 노래를 좋아하지만 금지령 때문에
    // 숨어 지내던 귀신이 던전 3단계(궁궐 정원)를 깨면 합류한다. 효과는
    // 한 맺힌 가락: 방 클리어마다 울림 게이지 +10%. 게이지는 직접 발동하는
    // 울림 폭발 자원이라 자동전투 밸런스 전제(버프 클리어·무버프 보스 전멸)는
    // 그대로고, 개입 타이밍만 조금 빨라진다.
    val ghostJoined = dungeonClears >= 3
    var showGhostJoin by remember { mutableStateOf(false) }
    // 네 번째 스토리 합류 동료 갓 쓴 저승사자: 왕의 명을 받고 주인공을 감시하다
    // 무대를 보고 전향해 던전 4단계(궁궐 지하)를 깨면 합류한다. 효과는
    // 명부 선고: 적 체력이 30% 이하일 때 자동전투 데미지 +20%(처형형).
    // 구슬·울림 폭발 같은 직접 발동에는 안 붙어 개입 수치는 그대로다.
    val reaperJoined = dungeonClears >= 4
    var showReaperJoin by remember { mutableStateOf(false) }
    // 다섯 번째 스토리 합류 동료 아기 구미호: 산신령 숲에서 주인공을 형처럼
    // 따르던 구미호가 던전 5단계(왕의 전각)를 깨면 합류한다. 효과는
    // 여우불 연사: 자동전투 6턴마다 여우불이 겹쳐 그 턴 데미지 +15%.
    // 도깨비왕전(6단계) 직전 합류라 최종전 개입·강화 선택은 그대로 남는다.
    val gumihoJoined = dungeonClears >= 5
    var showGumihoJoin by remember { mutableStateOf(false) }
    // 여섯 번째 스토리 합류 동료 장승 수호자: 저승 입구를 지키며 오래전 음악이
    // 있던 시절을 기억하는 장승이, 도깨비왕전(6단계)을 이겨 금지령이 풀리면
    // 합동 무대의 수호자로 합류한다. 효과는 수호의 울림: 방 클리어 체력
    // 회복 30% -> 40%. 합류 시점이 엔딩 이후라 최종전 밸런스는 그대로고,
    // 심연 반복 도전(7단계부터, 단계마다 반격 +20%)의 버티는 힘이 된다.
    val jangseungJoined = dungeonClears >= 6
    val roomHealPercent = if (jangseungJoined) 40 else 30
    var showJangseungJoin by remember { mutableStateOf(false) }
    // 마지막 스토리 합류 동료 호위대장 단우: 왕자 호위대장이 걱정돼 몰래 쫓아와
    // 지켜보다가, 도깨비왕전(6단계)으로 처음 출발하는 순간 앞을 막고 합류한다
    // (companion-settings의 "전설의 무대 직전, 화해의 열쇠"). 단계 클리어 파생이
    // 아니라 출발 전환이라 danwoo_joined로 저장하고, 이미 왕전을 깬 세이브
    // (dungeonClears>=6)는 연출 없이 합류 상태로 둔다. 효과는 호위의 일격:
    // 보스방(7방) 자동전투 데미지 +15%로 최종전 특화다.
    var danwooJoined by remember {
        mutableStateOf(prefs.getBoolean("danwoo_joined", false) || dungeonClears >= 6)
    }
    var showDanwooJoin by remember { mutableStateOf(false) }
    // 스토리 엔딩 연출도 5->6 전환 순간에만 띄운다(심연 궁궐 6단계 보스=도깨비왕).
    // 이미 깬 세이브로 켤 때마다 다시 띄우지 않는다.
    var showEnding by remember { mutableStateOf(false) }
    fun enemyMaxHp(r: Int) = (2400 + r * 500) * (100 + dungeonClears * 40) / 100
    // 방별 그림자 정체성: 같은 스프라이트라도 이름·빛무리 색·크기가 방마다 달라져
    // 1방에서 보스까지 "깊어지는" 진행감이 화면으로 읽힌다. 수치(HP·반격)는
    // 기존 공식 그대로라 밸런스 시뮬 전제가 바뀌지 않는다. 새 적 아트 없이
    // 색조(알파 0.16)와 크기만으로 구분하므로 아트 스타일이 갈라지지 않는다.
    // 6단계(심연 궁궐) 7방 보스는 스토리 최종보스 도깨비왕이다. 전용 스프라이트
    // (king_battle, 금색 뿔·왕의 한복·방망이)에 금색 빛무리를 입혀 구분하고,
    // 음파 울림(금지령의 울림) 규칙은 그대로다.
    // 7단계부터는 금지령이 풀린 뒤의 심연 그림자 반복 도전이다.
    fun enemyIdentity(r: Int): Triple<String, Color, Int> = when {
        r >= 7 && dungeonClears == 5 -> Triple("도깨비왕", Color(0xFFFFD25A), 168)
        r == 1 -> Triple("그림자 도깨비", Color(0xFF8A6CFF), 146)
        r == 2 -> Triple("잿빛 그림자", Color(0xFF9AA3B2), 150)
        r == 3 -> Triple("푸른 그림자", Color(0xFF5AC8FF), 152)
        r == 4 -> Triple("붉은 그림자", Color(0xFFFF7A59), 154)
        r == 5 -> Triple("황금 그림자", Color(0xFFFFD25A), 156)
        r == 6 -> Triple("심연 그림자", Color(0xFFB79CFF), 160)
        else -> Triple("그림자 도깨비 보스", Color(0xFFFF3B7A), 168)
    }
    // 던전 단계별 정체성: 단계가 올라도 배경·이름이 같으면 강화해서 더 깊이
    // 들어가는 진행감이 화면으로 안 읽힌다. 새 배경 아트 없이 전투 배경에
    // 단계 고유 색조(알파 0.30, 합성 미리보기로 구분·디테일 확인)를 입히고
    // 궁궐 안쪽으로 깊어지는 이름을 붙인다. 수치 공식은 그대로다.
    fun dungeonStageIdentity(stage: Int): Pair<String, Color> = when (stage) {
        1 -> "궁궐 외곽" to Color(0xFF8A6CFF)
        2 -> "궁궐 회랑" to Color(0xFF5AC8FF)
        3 -> "궁궐 정원" to Color(0xFF6CE8A8)
        4 -> "궁궐 지하" to Color(0xFFB79CFF)
        5 -> "왕의 전각" to Color(0xFFFFD25A)
        else -> "심연 궁궐" to Color(0xFFFF3B7A)
    }
    val dungeonStage = dungeonClears + 1
    val (stageName, stageColor) = dungeonStageIdentity(dungeonStage)
    // 1방 최대 HP는 1단계 기준 2400+1*500=2900이다. 초기값을 최대와 맞춰 HP 바가 처음부터 83%로 보이지 않게 한다.
    var enemyHp by remember { mutableIntStateOf(enemyMaxHp(1)) }
    // HP 바 잔상: 실제 HP는 즉시 꺾이고, 노란 잔상 바가 0.45초에 걸쳐 따라 줄어
    // 방금 얼마나 깎였는지 읽힌다. 잔상이 없으면 큰 데미지도 바 변화로 체감이 안 된다.
    var ghostHp by remember { mutableFloatStateOf(enemyMaxHp(1).toFloat()) }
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
    // 장비(울림 방망이): 장비=능력치, 스킨=외형으로 나눈 설계안 중 장비부터 연결한다.
    // 시장에서 방망이 재료로 강화하고, 단계마다 전원 데미지 +5%·아군 최대 체력 +30.
    // 도연 강화(공격 +10%·체력 +80·진화)와 재료가 겹쳐 선택이 생긴다. 시뮬(공연 버프+
    // 자동전투만): 장비 없이 재료 전액 도연 강화면 6단계 보스 전멸(-16), 장비와 섞으면
    // 6단계 체력 920/2080 클리어로 재료 잔여분이 갈 곳이 생긴다. 상한 10단계.
    var equipTier by remember { mutableIntStateOf(prefs.getInt("equip_tier", 0).coerceIn(0, 10)) }
    val equipPercent = 100 + equipTier * 5
    val equipCost = 5 + equipTier * 3
    fun equipNameOf(tier: Int) = listOf(
        "낡은 방망이", "단단한 방망이", "단단한 방망이", "울림 방망이", "울림 방망이",
        "별빛 방망이", "별빛 방망이", "도깨비왕 방망이", "도깨비왕 방망이",
        "전설의 울림 방망이", "전설의 울림 방망이"
    )[tier.coerceIn(0, 10)]
    val equipName = equipNameOf(equipTier)
    // 주인공 진화(주인공만 진화): 레벨 구간마다 단계·칭호·울림 오라가 바뀌고
    // 울림 폭발이 단계마다 +15% 세진다(무대 팬심 보상도 단계마다 +10).
    // 별도 저장 키 없이 heroLevel에서 파생하므로 기존 세이브도 즉시 반영된다.
    // 단계별 외형은 키우기 갤러리에서 실제 레벨 기준으로 보여준다. 무대 춤·전투
    // 프레임은 아직 현재 주인공 에셋을 공유하므로, 그쪽은 오라·칭호로 구분한다.
    fun evolutionOf(level: Int) = when {
        level >= 35 -> 5; level >= 30 -> 4; level >= 25 -> 3; level >= 20 -> 2; else -> 1
    }
    val evolutionStage = evolutionOf(heroLevel)
    val evolutionTitles = listOf("아기 도깨비", "연습생", "무대 주인공", "요괴 아이돌", "전설의 도깨비")
    val evolutionLevels = listOf(15, 20, 25, 30, 35)
    val evolutionTitle = evolutionTitles[evolutionStage - 1]
    val evolutionColor = listOf(
        Color(0xFF8A6CFF), Color(0xFF5AC8FF), Color(0xFFFF5AA0),
        Color(0xFFFFB450), Color(0xFFFFD25A)
    )[evolutionStage - 1]
    val burstPercent = 100 + (evolutionStage - 1) * 15 // 진화 단계마다 울림 폭발 +15%
    // 스킨(외형 세트): 장비=능력치, 스킨=외형으로 나눈 설계안의 외형 쪽.
    // 능력치는 전혀 안 바뀌고 무대 오라 색만 갈린다. 팬심으로 사서 장착하며
    // 보유·장착을 저장한다. 기본 스킨은 진화 단계 색을 그대로 쓴다.
    // 새 외형 프레임이 아니라 색 세트라, 프레임 스킨은 아트 작업이 남는다.
    var skinOwnedMask by remember { mutableIntStateOf(prefs.getInt("skin_owned_mask", 1) or 1) }
    var skinEquipped by remember { mutableIntStateOf(prefs.getInt("skin_equipped", 0).coerceIn(0, 3)) }
    val skinNames = listOf("기본 울림", "별빛 분홍", "청록 파도", "황금 전설")
    val skinCosts = listOf(0, 1500, 3000, 6000)
    val skinColor = when (skinEquipped) {
        1 -> Color(0xFFFF5AA0); 2 -> Color(0xFF2EE6C8); 3 -> Color(0xFFFFD25A)
        else -> evolutionColor
    }
    // 뽑기 동료 8명(인간 6·도깨비 2, UR 인간·도깨비 각 1 — companion-settings 설계안 확정 진행).
    // 8명 전원을 세우면 대형이 과밀해 대표 게스트 1명만 무대 왼쪽 앞줄에 선다(v0.64). 전투는 v0.66부터 4인 고정이라 게스트를 표시하지 않는다.
    // 대표는 도감 카드 탭으로 바꾸고, 고른 적이 없으면 보유 중 최고 등급·레벨이 자동으로 선다.
    // 중복은 그 동료 레벨 +1(상한 10), 상한 중복은 팬심 400 환급. 레벨은 gacha_0..7로 저장.
    var gachaLevels by remember { mutableStateOf(List(8) { prefs.getInt("gacha_$it", 0).coerceIn(0, 10) }) }
    var lastGacha by remember { mutableStateOf("") }
    var gachaGuest by remember { mutableIntStateOf(prefs.getInt("gacha_guest", -1).coerceIn(-1, 7)) }
    // 파티 편성(기획서: 도연 필수+선택 3명, 전방2/후방2). 시작 동료 3명과
    // 합류한 스토리 동료 7명 중에서 고른다. 뽑기 동료는 전투 스프라이트가
    // 아직 없어 편성 후보에서 빼고 패시브+대표 게스트로만 활용한다.
    val partyNames = listOf("보라", "초록", "하랑", "뭉치", "떡 장수", "처녀귀신", "저승사자", "아기 구미호", "장승 수호자", "단우")
    val partySkills = listOf("별빛 베기", "바람 노래", "물결 치유", "방패 돌진", "떡메 강타", "한 맺힌 가락", "명부 선고", "여우불", "수호진", "호위의 일격")
    var partySlots by remember { mutableStateOf(List(3) { prefs.getInt("party_$it", it).coerceIn(0, 9) }) }
    var partyReplaceSlot by remember { mutableIntStateOf(2) } // 편성 UI에서 교체할 자리
    val partyJoined = listOf(true, true, true, mungchiJoined, tteokJoined, ghostJoined, reaperJoined, gumihoJoined, jangseungJoined, danwooJoined)
    val effectiveParty: List<Int> = run {
        val picked = partySlots.filter { partyJoined[it] }.distinct().toMutableList()
        for (id in 0..9) { if (picked.size >= 3) break; if (partyJoined[id] && id !in picked) picked.add(id) }
        picked.take(3)
    }
    val gachaGradeRank = listOf(0, 0, 1, 1, 2, 4, 3, 4) // 일반<희귀<영웅<전설<UR
    val effectiveGachaGuest = when {
        gachaGuest in 0..7 && gachaLevels[gachaGuest] > 0 -> gachaGuest
        else -> (0..7).filter { gachaLevels[it] > 0 }
            .maxWithOrNull(compareBy({ gachaGradeRank[it] }, { gachaLevels[it] })) ?: -1
    }
    val gachaNames = listOf("길거리 버스커", "트로트 지망생", "국악 전공생", "아이돌 연습생", "안무가", "무속인 집안 딸", "산도깨비 두령", "달빛 도깨비")
    val gachaGrades = listOf("일반", "일반", "희귀", "희귀", "영웅", "UR", "전설", "UR")
    val gachaSpecies = listOf("인간", "인간", "인간", "인간", "인간", "인간", "도깨비", "도깨비")
    fun gachaEffect(index: Int, level: Int) = when (index) {
        0 -> "응원 팬심 +${level}"
        1 -> "던전 방 클리어 팬심 +${level * 10}"
        2 -> "전원 데미지 +${level}%"
        3 -> "아군 최대 체력 +${level * 20}"
        4 -> "전원 데미지 +${level * 2}%"
        5 -> "전원 데미지 +${level * 3}%"
        6 -> "아군 최대 체력 +${level * 40}"
        else -> "적 반격 피해 -${level * 2}%"
    }
    val gachaAtkPercent = 100 + gachaLevels[2] + gachaLevels[4] * 2 + gachaLevels[5] * 3
    val gachaHpBonus = gachaLevels[3] * 20 + gachaLevels[6] * 40
    val gachaFanBonus = gachaLevels[0]
    val gachaDungeonFanBonus = gachaLevels[1] * 10
    val gachaCounterPercent = 100 - gachaLevels[7] * 2
    val nextEvolutionLevel = listOf(20, 25, 30, 35).firstOrNull { heroLevel < it }
    var victory by remember { mutableStateOf(false) } // 승리 순간: 각자 전투 자리에서 정면 승리 포즈로 전환한다
    var victoryProgress by remember { mutableFloatStateOf(0f) } // 0=전투 스프라이트, 1=승리 포즈 (이동 없이 크로스페이드만)
    var roomFade by remember { mutableFloatStateOf(0f) } // 다음 방 전환 페이드
    var bossSonic by remember { mutableStateOf(false) } // 음파 울림은 보스(7방)만 쓴다
    var bossSonicTime by remember { mutableFloatStateOf(-10f) } // 음파 링이 퍼지는 기준 시각
    // 아군 체력: 적이 반격하지 않으면 전투가 시간만 재는 DPS 검사가 돼 개입할 이유가 없다.
    // 최대 체력은 도연 레벨로 오른다(강화 +80). 방 클리어 시 30% 회복, 전멸하면 시장으로 돌아간다.
    // 시뮬 기준(실제 코드 턴 흐름 그대로, v0.27 반격 재조정): 버프·개입 없이 자동전투만 하면
    // 보스(7방)에서 전멸하고, 공연 퀘스트 버프(+20%)를 받으면 체력 175/1000 남기고 클리어한다.
    // 울림 폭발 개입만으로도 넘을 수 있어(체력 약 270), 공연→버프→던전 루프와 개입 둘 다 이유가 된다.
    val partyMaxHp = 1000 + (heroLevel - 15) * 80 + equipTier * 30 + gachaHpBonus // 장비 +30/단계, 뽑기 동료 체력 패시브
    var partyHp by remember { mutableIntStateOf(partyMaxHp) } // 저장된 도연 레벨이 15보다 높으면 최대 체력도 그만큼 크다
    var enemyHitTime by remember { mutableFloatStateOf(-10f) } // 적 반격 순간(아군 피격 반응·데미지 팝)
    var lastEnemyDamage by remember { mutableIntStateOf(0) }
    var defeated by remember { mutableStateOf(false) }
    var skillReadyAt by remember { mutableStateOf(List(4) { 0f }) } // 대표 스킬 4개 개별 쿨다운 종료 시각(프레임 시계 기준)
    // 동료 스킬 표시: 도감에 이름만 있던 스킬이 실제 전투 효과와 함께 뜨게 한다.
    var skillLabel by remember { mutableStateOf("") }
    var skillTime by remember { mutableFloatStateOf(-10f) }
    // 효과음 토글: 미디어 볼륨과 별개로 앱 안에서 끌 수 있어야 한다(밤·공공장소).
    // 저장해 재실행해도 유지하고, Sfx.enabled에 바로 반영해 다음 타격부터 적용된다.
    var soundOn by remember { mutableStateOf(prefs.getBoolean("sound_on", true)) }
    val questReady = combo >= 50 && bursts >= 1

    // Sfx는 object라 Compose 상태를 직접 못 읽는다. 상태가 바뀔 때마다 동기화한다.
    LaunchedEffect(soundOn) { Sfx.enabled = soundOn }
    // 화면 방향은 세로로 통일한다(우석 결정 2026-12-20 17:00, 가로 전투가
    // 정신없다는 실기기 영상 피드백). 전투도 세로로 그리고 시스템 바는
    // 숨기지 않는다. 매니페스트 screenOrientation=portrait와 같은 방향이다.
    LaunchedEffect(Unit) {
        val activity = context as? android.app.Activity
        activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
        if (android.os.Build.VERSION.SDK_INT >= 30) {
            activity?.window?.insetsController
                ?.show(android.view.WindowInsets.Type.systemBars())
        }
    }
    fun toggleSound() {
        soundOn = !soundOn
        Sfx.enabled = soundOn // LaunchedEffect를 기다리지 않고 즉시 반영
        notice = if (soundOn) "효과음 켰어" else "효과음 껐어 (저장돼서 다음에도 유지돼)"
    }

    // 핵심 수치가 바뀔 때마다 저장한다. 자동 응원 중 팬심이 자주 바뀌므로 apply()로 비동기 기록한다.
    LaunchedEffect(fans, materials, heroLevel, purpleLevel, mintLevel, pinkLevel, combo, bursts, questDone, soundOn, dungeonClears, danwooJoined, equipTier, skinOwnedMask, skinEquipped, gachaLevels, gachaGuest, introSeen, partySlots) {
        val editor = prefs.edit()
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
            .putInt("dungeon_clears", dungeonClears)
            .putBoolean("danwoo_joined", danwooJoined)
            .putBoolean("intro_seen", introSeen)
            .putInt("equip_tier", equipTier)
            .putInt("skin_owned_mask", skinOwnedMask)
            .putInt("skin_equipped", skinEquipped)
            .putString("quest_date", today)
        gachaLevels.forEachIndexed { index, level -> editor.putInt("gacha_$index", level) }
        editor.putInt("gacha_guest", gachaGuest)
        partySlots.forEachIndexed { index, id -> editor.putInt("party_$index", id) }
        editor.apply()
    }

    val stageBg = rememberAssetBitmap("stage_bg.b64")
    // 춤 프레임: 주인공·동료 모두 AI 루프 영상에서 추출한 24프레임/4초. 주인공 460x620, 동료는 표시 크기(130~152dp)에 맞춰 340x460으로 축소해 용량·디코드 메모리 절감
    val heroFrames = (0..23).map { rememberAssetBitmap("hero_dance_$it.b64") }
    val purpleFrames = (0..23).map { rememberAssetBitmap("purple_dance_$it.b64") } // 보라도 마젠타 루프 영상 추출 24프레임
    val mintFrames = (0..23).map { rememberAssetBitmap("mint_dance_$it.b64") } // 초록도 마젠타 루프 영상 추출 24프레임
    val pinkFrames = (0..23).map { rememberAssetBitmap("pink_dance_$it.b64") } // 하랑도 파란 배경 루프 영상 추출 24프레임
    val purple = purpleFrames[0]
    val mint = mintFrames[0]
    val pink = pinkFrames[0]
    // 전투 에셋 지연 로딩: 첫 화면은 무대뿐인데 전투 88장(배경 1 + 적 대기 18 + 왕 1 +
    // 전투 스프라이트 4 + 공격 프레임 64, 디코드 약 75MB)을 앱 시작에
    // 전부 풀면 첫 화면만 늦어진다. 던전 출발 관문인 시장 탭에 들어올 때 IO
    // 백그라운드에서 미리 디코드해 출발 버튼을 누를 때쯤 준비되게 하고, 그래도
    // 안 끝났으면 전투 화면이 "준비 중"을 보여준다(빈 화면·깨진 프레임 방지).
    // 한 번 로드하면 battleAssets에 캐시돼 화면을 오가도 재디코드하지 않는다.
    // 조건부 rememberAssetBitmap 호출로 훅 개수가 바뀌지 않게 단일 상태로 묶고,
    // 로드 본체는 loadBattleAssets()가 GameAssets.loadBitmap을 직접 호출한다.
    var battleAssets by remember { mutableStateOf<BattleAssets?>(null) }
    var battleAssetsLoading by remember { mutableStateOf(false) }
    var battleLoadFailed by remember { mutableStateOf(false) }
    var battleLoadAttempt by remember { mutableIntStateOf(0) }
    val preloadScope = rememberCoroutineScope()
    val battleWanted = inBattle || tab == "시장"
    // 자동전투 시작 조건. 에셋이 준비되기 전에 타이머가 돌면 "준비 중" 화면 뒤에서
    // 타격·보스 음파·효과음이 먼저 진행돼, 화면이 열릴 때 이미 HP가 깎여 있다.
    val battleReady = battleAssets != null
    LaunchedEffect(battleWanted, battleLoadAttempt) {
        if (battleWanted && battleAssets == null && !battleAssetsLoading) {
            battleAssetsLoading = true
            battleLoadFailed = false
            // 시장을 바로 떠나도 로드가 취소돼 처음부터 다시 풀지 않게
            // LaunchedEffect가 아닌 화면 스코프에 건다.
            preloadScope.launch {
                try {
                    battleAssets = withContext(Dispatchers.IO) {
                        loadBattleAssets(context.applicationContext)
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    // 디코드 실패가 앱 크래시나 영원한 "준비 중"으로 끝나지 않게
                    // 실패 상태를 남겨 준비 화면에서 다시 시도할 수 있게 한다.
                    battleLoadFailed = true
                } finally {
                    battleAssetsLoading = false
                }
            }
        }
    }

    // 뭉치 무대 춤 프레임(24장): 합류 전에는 무대에 없으므로 앱 시작에 풀지 않는다.
    // 합류한 세이브로 시작하거나 던전 1단계를 깨고 돌아오면 IO에서 불러 뒷줄에 세운다.
    // 전투 에셋과 같은 이유로 조건부 rememberAssetBitmap을 쓰지 않고 단일 상태로 묶는다.
    var mungchiDanceFrames by remember { mutableStateOf<List<ImageBitmap>>(emptyList()) }
    var mungchiDanceLoading by remember { mutableStateOf(false) }
    LaunchedEffect(mungchiJoined) {
        if (mungchiJoined && mungchiDanceFrames.isEmpty() && !mungchiDanceLoading) {
            mungchiDanceLoading = true
            preloadScope.launch {
                try {
                    mungchiDanceFrames = withContext(Dispatchers.IO) {
                        (0..23).map {
                            GameAssets.loadBitmap(context.applicationContext, "mungchi_dance_$it.b64")
                        }
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    // 춤 프레임 로드 실패가 무대 전체를 막으면 안 된다. 뭉치만 빠진 채
                    // 공연은 계속되고, 방패 효과와 전투 등장은 그대로다.
                } finally {
                    mungchiDanceLoading = false
                }
            }
        }
    }

    // 떡 장수 무대 춤 프레임(24장): 뭉치와 같은 방식으로 합류 후에만 IO에서 불러
    // 오른쪽 뒷줄 백댄서로 세운다. 꿀떡 보급 효과는 프레임과 무관하게 항상 적용된다.
    var tteokDanceFrames by remember { mutableStateOf<List<ImageBitmap>>(emptyList()) }
    var tteokDanceLoading by remember { mutableStateOf(false) }
    LaunchedEffect(tteokJoined) {
        if (tteokJoined && tteokDanceFrames.isEmpty() && !tteokDanceLoading) {
            tteokDanceLoading = true
            preloadScope.launch {
                try {
                    tteokDanceFrames = withContext(Dispatchers.IO) {
                        (0..23).map {
                            GameAssets.loadBitmap(context.applicationContext, "tteok_dance_$it.b64")
                        }
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    // 춤 프레임 로드 실패가 무대 전체를 막으면 안 된다. 떡 장수만 빠진 채
                    // 공연은 계속되고, 꿀떡 보급과 도감 초상은 그대로다.
                } finally {
                    tteokDanceLoading = false
                }
            }
        }
    }

    // 처녀귀신 무대 춤 프레임(24장): 떡 장수와 같은 방식으로 합류 후에만 IO에서 불러
    // 왼쪽 뒷줄 발라드 보컬로 세운다. 한 맺힌 가락 효과는 프레임과 무관하게 항상 적용된다.
    var ghostDanceFrames by remember { mutableStateOf<List<ImageBitmap>>(emptyList()) }
    var ghostDanceLoading by remember { mutableStateOf(false) }
    LaunchedEffect(ghostJoined) {
        if (ghostJoined && ghostDanceFrames.isEmpty() && !ghostDanceLoading) {
            ghostDanceLoading = true
            preloadScope.launch {
                try {
                    ghostDanceFrames = withContext(Dispatchers.IO) {
                        (0..23).map {
                            GameAssets.loadBitmap(context.applicationContext, "ghost_dance_$it.b64")
                        }
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    // 춤 프레임 로드 실패가 무대 전체를 막으면 안 된다. 처녀귀신만 빠진 채
                    // 공연은 계속되고, 한 맺힌 가락과 도감 초상은 그대로다.
                } finally {
                    ghostDanceLoading = false
                }
            }
        }
    }

    // 저승사자 무대 춤 프레임(24장): 처녀귀신과 같은 방식으로 합류 후에만 IO에서 불러
    // 오른쪽 뒷줄 끝에서 무표정 로봇춤(밈 담당)으로 세운다. 명부 선고 효과는 프레임과
    // 무관하게 항상 적용된다.
    var reaperDanceFrames by remember { mutableStateOf<List<ImageBitmap>>(emptyList()) }
    var reaperDanceLoading by remember { mutableStateOf(false) }
    LaunchedEffect(reaperJoined) {
        if (reaperJoined && reaperDanceFrames.isEmpty() && !reaperDanceLoading) {
            reaperDanceLoading = true
            preloadScope.launch {
                try {
                    reaperDanceFrames = withContext(Dispatchers.IO) {
                        (0..23).map {
                            GameAssets.loadBitmap(context.applicationContext, "reaper_dance_$it.b64")
                        }
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    // 춤 프레임 로드 실패가 무대 전체를 막으면 안 된다. 저승사자만 빠진 채
                    // 공연은 계속되고, 명부 선고와 도감 초상은 그대로다.
                } finally {
                    reaperDanceLoading = false
                }
            }
        }
    }

// 아기 구미호 무대 발춤 프레임(24장): 저승사자와 같은 방식으로 합류 후에만 IO에서 불러
    // 앞줄 왼쪽 마스코트 자리에서 여우불과 함께 발춤을 춘다. 여우불 연사 효과는 프레임과
    // 무관하게 항상 적용된다.
    var gumihoDanceFrames by remember { mutableStateOf<List<ImageBitmap>>(emptyList()) }
    var gumihoDanceLoading by remember { mutableStateOf(false) }
    LaunchedEffect(gumihoJoined) {
        if (gumihoJoined && gumihoDanceFrames.isEmpty() && !gumihoDanceLoading) {
            gumihoDanceLoading = true
            preloadScope.launch {
                try {
                    gumihoDanceFrames = withContext(Dispatchers.IO) {
                        (0..23).map {
                            GameAssets.loadBitmap(context.applicationContext, "gumiho_dance_$it.b64")
                        }
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    // 춤 프레임 로드 실패가 무대 전체를 막으면 안 된다. 구미호만 빠진 채
                    // 공연은 계속되고, 여우불 연사와 도감 초상은 그대로다.
                } finally {
                    gumihoDanceLoading = false
                }
            }
        }
    }

    // 장승 수호자 무대 스웨이 프레임(24장): 구미호와 같은 방식으로 합류 후에만 IO에서 불러
    // 무대 중앙 뒷줄에서 지팡이를 짚고 묵직하게 흔들며 무대를 지킨다. 수호의 울림
    // 효과는 프레임과 무관하게 항상 적용된다.
    var jangseungDanceFrames by remember { mutableStateOf<List<ImageBitmap>>(emptyList()) }
    var jangseungDanceLoading by remember { mutableStateOf(false) }
    LaunchedEffect(jangseungJoined) {
        if (jangseungJoined && jangseungDanceFrames.isEmpty() && !jangseungDanceLoading) {
            jangseungDanceLoading = true
            preloadScope.launch {
                try {
                    jangseungDanceFrames = withContext(Dispatchers.IO) {
                        (0..23).map {
                            GameAssets.loadBitmap(context.applicationContext, "jangseung_dance_$it.b64")
                        }
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    // 춤 프레임 로드 실패가 무대 전체를 막으면 안 된다. 장승만 빠진 채
                    // 공연은 계속되고, 수호의 울림과 도감 초상은 그대로다.
                } finally {
                    jangseungDanceLoading = false
                }
            }
        }
    }


    // 단우 무대 경호춤 프레임(24장): 장승과 같은 방식으로 합류 후에만 IO에서 불러
    // 앞줄 오른쪽 경호 자리에서 지휘하듯 팔을 쓸고 짧게 절하며 춤춘다. 호위의 일격
    // 효과는 프레임과 무관하게 항상 적용된다.
    var danwooDanceFrames by remember { mutableStateOf<List<ImageBitmap>>(emptyList()) }
    var danwooDanceLoading by remember { mutableStateOf(false) }
    LaunchedEffect(danwooJoined) {
        if (danwooJoined && danwooDanceFrames.isEmpty() && !danwooDanceLoading) {
            danwooDanceLoading = true
            preloadScope.launch {
                try {
                    danwooDanceFrames = withContext(Dispatchers.IO) {
                        (0..23).map {
                            GameAssets.loadBitmap(context.applicationContext, "danwoo_dance_$it.b64")
                        }
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    // 춤 프레임 로드 실패가 무대 전체를 막으면 안 된다. 단우만 빠진 채
                    // 공연은 계속되고, 호위의 일격과 도감 초상은 그대로다.
                } finally {
                    danwooDanceLoading = false
                }
            }
        }
    }

    // 뽑기 동료 초상 8장: 도감에서만 보이므로 앱 시작에 풀지 않고 도감을 열 때 IO로 불러온다.
    // 미보유는 검은 실루엣으로 가려 수집욕을 유지하고, 보유하면 컬러로 보여준다.
    var gachaPortraits by remember { mutableStateOf<List<ImageBitmap>>(emptyList()) }
    var gachaPortraitsLoading by remember { mutableStateOf(false) }
    LaunchedEffect(tab) {
        if (tab == "도감" && gachaPortraits.isEmpty() && !gachaPortraitsLoading) {
            gachaPortraitsLoading = true
            preloadScope.launch {
                try {
                    gachaPortraits = withContext(Dispatchers.IO) {
                        (0..7).map {
                            GameAssets.loadBitmap(context.applicationContext, "gacha_$it.b64")
                        }
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    // 초상 로드 실패가 도감 전체를 막으면 안 된다. 글자 카드만으로 계속 본다.
                } finally {
                    gachaPortraitsLoading = false
                }
            }
        }
    }

    // 대표 게스트 초상 1장: 무대에 서는 한 명만 IO로 불러온다(도감 8장과 별개).
    // 대표가 바뀌면 새 초상으로 갈고, 로드 실패 시 게스트만 빠진 채 공연은 계속된다.
    var gachaGuestBitmap by remember { mutableStateOf<ImageBitmap?>(null) }
    var gachaGuestLoadedFor by remember { mutableIntStateOf(-2) }
    LaunchedEffect(effectiveGachaGuest) {
        if (effectiveGachaGuest >= 0 && gachaGuestLoadedFor != effectiveGachaGuest) {
            try {
                gachaGuestBitmap = withContext(Dispatchers.IO) {
                    GameAssets.loadBitmap(context.applicationContext, "gacha_$effectiveGachaGuest.b64")
                }
                gachaGuestLoadedFor = effectiveGachaGuest
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // 게스트 초상 실패가 공연을 막으면 안 된다.
            }
        }
    }

    // 떡 장수 초상 1장: 도감 카드와 합류 연출에서만 보이므로 필요할 때 IO로 불러온다.
    var tteokPortrait by remember { mutableStateOf<ImageBitmap?>(null) }
    var tteokPortraitLoading by remember { mutableStateOf(false) }
    LaunchedEffect(tab, showTteokJoin) {
        if ((tab == "도감" || showTteokJoin) && tteokPortrait == null && !tteokPortraitLoading) {
            tteokPortraitLoading = true
            preloadScope.launch {
                try {
                    tteokPortrait = withContext(Dispatchers.IO) {
                        GameAssets.loadBitmap(context.applicationContext, "tteok_portrait.b64")
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    // 초상 로드 실패가 도감·연출을 막으면 안 된다. 글자만으로 계속 본다.
                } finally {
                    tteokPortraitLoading = false
                }
            }
        }
    }

    // 처녀귀신 초상 1장: 떡 장수와 같은 규칙(도감·합류 연출에서만 IO 로드).
    var ghostPortrait by remember { mutableStateOf<ImageBitmap?>(null) }
    var ghostPortraitLoading by remember { mutableStateOf(false) }
    LaunchedEffect(tab, showGhostJoin) {
        if ((tab == "도감" || showGhostJoin) && ghostPortrait == null && !ghostPortraitLoading) {
            ghostPortraitLoading = true
            preloadScope.launch {
                try {
                    ghostPortrait = withContext(Dispatchers.IO) {
                        GameAssets.loadBitmap(context.applicationContext, "ghost_portrait.b64")
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    // 초상 로드 실패가 도감·연출을 막으면 안 된다. 글자만으로 계속 본다.
                } finally {
                    ghostPortraitLoading = false
                }
            }
        }
    }

    // 저승사자 초상 1장: 처녀귀신과 같은 규칙(도감·합류 연출에서만 IO 로드).
    var reaperPortrait by remember { mutableStateOf<ImageBitmap?>(null) }
    var reaperPortraitLoading by remember { mutableStateOf(false) }
    LaunchedEffect(tab, showReaperJoin) {
        if ((tab == "도감" || showReaperJoin) && reaperPortrait == null && !reaperPortraitLoading) {
            reaperPortraitLoading = true
            preloadScope.launch {
                try {
                    reaperPortrait = withContext(Dispatchers.IO) {
                        GameAssets.loadBitmap(context.applicationContext, "reaper_portrait.b64")
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    // 초상 로드 실패가 도감·연출을 막으면 안 된다. 글자만으로 계속 본다.
                } finally {
                    reaperPortraitLoading = false
                }
            }
        }
    }

    // 구미호 초상 1장: 저승사자와 같은 규칙(도감·합류 연출에서만 IO 로드).
    var gumihoPortrait by remember { mutableStateOf<ImageBitmap?>(null) }
    var gumihoPortraitLoading by remember { mutableStateOf(false) }
    LaunchedEffect(tab, showGumihoJoin) {
        if ((tab == "도감" || showGumihoJoin) && gumihoPortrait == null && !gumihoPortraitLoading) {
            gumihoPortraitLoading = true
            preloadScope.launch {
                try {
                    gumihoPortrait = withContext(Dispatchers.IO) {
                        GameAssets.loadBitmap(context.applicationContext, "gumiho_portrait.b64")
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    // 초상 로드 실패가 도감·연출을 막으면 안 된다. 글자만으로 계속 본다.
                } finally {
                    gumihoPortraitLoading = false
                }
            }
        }
    }

    // 장승 초상 1장: 구미호와 같은 규칙(도감·합류 연출에서만 IO 로드).
    var jangseungPortrait by remember { mutableStateOf<ImageBitmap?>(null) }
    var jangseungPortraitLoading by remember { mutableStateOf(false) }
    LaunchedEffect(tab, showJangseungJoin) {
        if ((tab == "도감" || showJangseungJoin) && jangseungPortrait == null && !jangseungPortraitLoading) {
            jangseungPortraitLoading = true
            preloadScope.launch {
                try {
                    jangseungPortrait = withContext(Dispatchers.IO) {
                        GameAssets.loadBitmap(context.applicationContext, "jangseung_portrait.b64")
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    // 초상 로드 실패가 도감·연출을 막으면 안 된다. 글자만으로 계속 본다.
                } finally {
                    jangseungPortraitLoading = false
                }
            }
        }
    }

    // 단우 초상 1장: 장승과 같은 규칙(도감·합류 연출에서만 IO 로드).
    var danwooPortrait by remember { mutableStateOf<ImageBitmap?>(null) }
    var danwooPortraitLoading by remember { mutableStateOf(false) }
    LaunchedEffect(tab, showDanwooJoin) {
        if ((tab == "도감" || showDanwooJoin) && danwooPortrait == null && !danwooPortraitLoading) {
            danwooPortraitLoading = true
            preloadScope.launch {
                try {
                    danwooPortrait = withContext(Dispatchers.IO) {
                        GameAssets.loadBitmap(context.applicationContext, "danwoo_portrait.b64")
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    // 초상 로드 실패가 도감·연출을 막으면 안 된다. 글자만으로 계속 본다.
                } finally {
                    danwooPortraitLoading = false
                }
            }
        }
    }

    // 도연 진화 외형 5장: 키우기 갤러리에서만 보이므로 그 탭을 열 때 IO로 불러온다.
    // 지난 단계와 현재 단계는 컬러, 아직 닿지 않은 단계는 검은 실루엣으로 가린다.
    var evolutionPortraits by remember { mutableStateOf<List<ImageBitmap>>(emptyList()) }
    var evolutionPortraitsLoading by remember { mutableStateOf(false) }
    LaunchedEffect(tab) {
        if (tab == "키우기" && evolutionPortraits.isEmpty() && !evolutionPortraitsLoading) {
            evolutionPortraitsLoading = true
            preloadScope.launch {
                try {
                    evolutionPortraits = withContext(Dispatchers.IO) {
                        (1..5).map {
                            GameAssets.loadBitmap(context.applicationContext, "evolution_$it.b64")
                        }
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    // 외형 로드 실패가 키우기 전체를 막으면 안 된다. 글자 정보만으로 계속 본다.
                } finally {
                    evolutionPortraitsLoading = false
                }
            }
        }
    }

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
    // 주인공은 영상 원본 속도 그대로 한 사이클 4초: 24프레임 x 약 0.167초.
    // 영상 안에 점프·스텝·턴이 이미 들어 있어 코드로 또 흔들면 둥실 떠 보인다.
    val danceCycle = (timeSec % 4f) / 4f // 0..1
    val frame = (danceCycle * heroFrames.size).toInt().coerceIn(0, heroFrames.size - 1)
    // 프레임 경계에서 그림이 툭 바뀌면 끊겨 보인다. 경계 직후 25% 구간에서 이전 프레임과
    // 크로스페이드해 교체 순간을 잇는다.
    val framePhase = (danceCycle * heroFrames.size) % 1f
    val prevFrame = (frame + heroFrames.size - 1) % heroFrames.size
    val frameFade = (framePhase / 0.25f).coerceIn(0f, 1f)
    // 점프 높이 0..1. 정점이 점프 프레임(2~3번, 사이클 0.25~0.5) 한가운데 0.375에 온다.
    val heroHop = 0.5f - 0.5f * cos(danceCycle * 6.2832f * 2f) // 그림자 호흡용(몸은 영상 움직임만)
    // 자동응원은 공연 화면에서만 돈다. 예전에는 auto만 보고 돌아서, 켜 둔 채
    // 시장·던전으로 가도 0.65초마다 콤보·팬심·게이지가 계속 올랐다.
    // 던전 한 번(약 70초)이면 콤보 +100 이상이라 공연 퀘스트(콤보 50)가
    // 무대에 서지 않고도 끝나고, "공연 버프 받고 던전" 루프 전제가 깨진다.
    // 탭 응원을 공연 탭에서만 켠 것과 같은 규칙으로 맞춘다. 다른 화면에서는
    // 일시정지되고 공연으로 돌아오면 이어서 돈다(auto 자체는 끄지 않는다).
    val autoActive = auto && tab == "공연" && !inBattle
    LaunchedEffect(autoActive) {
        while (autoActive) {
            delay(650)
            combo += 1
            fans += 2 + gachaFanBonus
            gauge = minOf(100, gauge + 3)
        }
    }
    LaunchedEffect(burst) {
        if (burst) { delay(1400); burst = false }
    }

    // 던전 자동 전투: 동료가 번갈아 달려들어 때리고, 공연 퀘스트 버프가 있으면 +20%
    // battleReady가 켜진 뒤에만 시작한다. 준비 중에는 첫 타격 카운트다운도 돌지 않는다.
    LaunchedEffect(inBattle, battleReady) {
        if (!inBattle || !battleReady) return@LaunchedEffect
        var turn = 0
        while (inBattle) {
            delay(900)
            if (victory || defeated) continue // 승리 포즈·전멸 연출 동안 전투 정지
            turn += 1
            // 보스(7방)만 음파 울림 공격: 울림 게이지를 깎아 개입 타이밍을 흔든다
            if (room >= 7 && turn % 3 == 0) {
                bossSonic = true
                bossSonicTime = timeSec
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
            // 동료 스킬: 도감 표기(별빛 스텝·공명 튜닝·하트 응원)가 이름만 있고
            // 전투에서 발동하지 않던 것을 실제 효과로 연결한다. 라운드마다 한 명씩
            // 어긋나게 발동해(초록 1·5라운드, 하랑 2·6라운드, 보라 4·8라운드)
            // 어느 스킬이 터졌는지 읽히고, 효과는 데미지 팝과 같은 순간에 적용된다.
            val round = (turn - 1) / 4 + 1
            val skill = when {
                attacker == 1 && round % 4 == 0 -> "${partyNames[effectiveParty[0]]} · ${partySkills[effectiveParty[0]]}! 연타 +40%"
                attacker == 2 && round % 4 == 1 -> "${partyNames[effectiveParty[1]]} · ${partySkills[effectiveParty[1]]}! 게이지 +12%"
                attacker == 3 && round % 4 == 2 -> "${partyNames[effectiveParty[2]]} · ${partySkills[effectiveParty[2]]}! 체력 회복"
                else -> ""
            }
            when (attacker) {
                1 -> if (skill.isNotEmpty()) dmg = dmg * 140 / 100 // 연타 합산으로 표시
                2 -> if (skill.isNotEmpty()) battleGauge = minOf(100, battleGauge + 12)
                3 -> if (skill.isNotEmpty()) partyHp = minOf(partyMaxHp, partyHp + partyMaxHp * 2 / 100)
            }
            dmg = dmg * equipPercent / 100 * gachaAtkPercent / 100 // 장비·뽑기 동료 데미지 패시브
            // 명부 선고: 저승사자 합류 후 적 체력 30% 이하 구간은 처형 데미지 +20%.
            // 스킬 라벨이 비어 있을 때만 이름을 띄워 동료 스킬 표시를 가리지 않는다.
            val executing = reaperJoined && enemyHp * 10 <= enemyMaxHp(room) * 3
            if (executing) dmg = dmg * 120 / 100
            if (executing && skill.isEmpty()) {
                skillLabel = "저승사자 · 명부 선고! 처형 +20%"
                skillTime = timeSec
            }
            // 여우불 연사: 구미호 합류 후 자동전투 6턴마다 여우불이 겹쳐 +15%.
            // 명부 선고와 같은 턴이면 데미지는 겹치되 라벨은 처형 쪽을 우선한다.
            val foxfire = gumihoJoined && turn % 6 == 0
            if (foxfire) dmg = dmg * 115 / 100
            if (foxfire && skill.isEmpty() && !executing) {
                skillLabel = "아기 구미호 · 여우불 연사! +15%"
                skillTime = timeSec
            }
            // 호위의 일격: 단우 합류 후 보스방(7방) 자동전투 데미지 +15%.
            // 명부 선고·여우불과 겹치면 데미지는 겹치고 라벨은 그쪽을 우선한다.
            val guardStrike = danwooJoined && room >= 7
            if (guardStrike) dmg = dmg * 115 / 100
            if (guardStrike && skill.isEmpty() && !executing && !foxfire) {
                skillLabel = "단우 · 호위의 일격! 보스 +15%"
                skillTime = timeSec
            }
            if (skill.isNotEmpty()) {
                skillLabel = skill
                skillTime = timeSec
                Sfx.orb() // 타격음과 겹쳐 스킬 발동이 귀로도 구분되게
            }
            lastDamage = dmg
            lastCrit = crit
            hitTime = timeSec
            Sfx.hit(crit) // 타격음은 팝·피격 반응과 같은 순간에 나야 타격감이 붙는다
            enemyHp -= dmg
            battleGauge = minOf(100, battleGauge + 9)
            // 적 반격: 4턴마다(3.6초) 아군 전체를 때린다. 방이 깊을수록 세진다(1방 65 ~ 보스 185).
            // 예전 40+방*18은 버프 없이도 자동전투만으로 클리어돼 공연 버프 전제가 깨져 있었다.
            // 처치한 턴에는 반격하지 않는다. 보스 음파(게이지 감소)와는 별개다.
            if (enemyHp > 0 && turn % 4 == 2) {
                var enemyDmg = (45 + room * 20) * (100 + dungeonClears * 20) / 100 // 단계마다 반격 +20%
                if (mungchiJoined) enemyDmg = enemyDmg * 85 / 100 // 뭉치 방패: 반격 피해 -15%
                enemyDmg = enemyDmg * gachaCounterPercent / 100 // 달빛 도깨비 패시브
                lastEnemyDamage = enemyDmg
                enemyHitTime = timeSec
                partyHp = maxOf(0, partyHp - enemyDmg)
                Sfx.hit(false)
            }
        }
    }
    // 전멸 처리: 얻은 재료·팬심은 그대로 두고 시장으로 돌아간다(몰수 없음).
    // 다시 출발하면 체력·방이 초기화되므로, 강화하고 재도전하는 고리가 된다.
    LaunchedEffect(partyHp, inBattle) {
        if (inBattle && partyHp <= 0 && !victory && !defeated) {
            defeated = true
            notice = "전멸했어... 시장에서 강화하고 다시 도전해봐"
            delay(1800)
            inBattle = false
            tab = "시장"
            room = 1
            enemyHp = enemyMaxHp(1)
            partyHp = partyMaxHp
            defeated = false
            bossSonic = false
        }
    }
    // 적 처치 처리: 자동전투·구슬·울림 폭발 어느 쪽으로 잡아도 같은 경로로 보상/승리 포즈/다음 방.
    // 예전에는 자동전투 틱 안에서만 검사해서 구슬로 잡으면 최대 0.9초 늦고 한 대를 더 맞혔다.
    LaunchedEffect(enemyHp, inBattle) {
        if (inBattle && enemyHp <= 0 && !victory) {
          // 전환 도중 enemyHp를 다음 방 값으로 바꾸면 이 효과의 키가 바뀌어
          // 자기 자신이 취소되고 roomFade=1(검은 화면)에 멈춘다(실기기 영상에서 확인).
          // 승리 연출~다음 방 페이드아웃까지는 취소 불가로 끝까지 돌린다.
          withContext(NonCancellable) {
            materials += room + dungeonClears + tteokMaterialBonus // 단계 보상 + 떡 장수 꿀떡 보급(+1)
            fans += 30 + dungeonClears * 10 + gachaDungeonFanBonus
            partyHp = minOf(partyMaxHp, partyHp + partyMaxHp * roomHealPercent / 100) // 방 클리어 회복 30%(장승 합류 후 40%)
            if (ghostJoined) gauge = minOf(100, gauge + 10) // 한 맺힌 가락: 방 클리어 게이지 +10%
            // 전투 중엔 대각 3/4, 승리 순간에만 정면 승리 포즈로 얼굴을 보여준다 (적 제외)
            victory = true
            Sfx.victory()
            // 중앙으로 모이지 않는다. 있던 자리에서 정면 포즈로 0.35초 크로스페이드만 한다.
            for (i in 1..12) { delay(30); victoryProgress = i / 12f }
            delay(1600)
            // 다음 방은 화면 페이드로 넘겨 적·대형이 툭 바뀌지 않게 한다.
            for (i in 1..10) { delay(30); roomFade = i / 10f }
            victory = false
            victoryProgress = 0f
            if (room >= 7) {
                inBattle = false
                dungeonClears += 1 // 다음 단계 개방. 승리 포즈가 끝난 뒤라 보상 표시는 옛 단계 기준 그대로다
                if (dungeonClears == 1) showMungchiJoin = true // 공지 한 줄로 지나가지 않게 합류 연출을 띄운다
                if (dungeonClears == 2) showTteokJoin = true // 떡 장수 합류 연출도 전환 순간에만
                if (dungeonClears == 3) showGhostJoin = true // 처녀귀신 합류 연출도 전환 순간에만
                if (dungeonClears == 4) showReaperJoin = true // 저승사자 합류 연출도 전환 순간에만
                if (dungeonClears == 5) showGumihoJoin = true // 구미호 합류 연출도 전환 순간에만
                if (dungeonClears == 6) {
                    showEnding = true // 도깨비왕전 승리=금지령 해제 엔딩
                    showJangseungJoin = true // 엔딩을 닫으면 장승 합류 연출이 이어진다(엔딩이 위에 그려짐)
                }
                notice = if (dungeonClears == 6)
                    "도깨비왕에게 인정받았어! 음악·춤 금지령이 풀렸어"
                else if (dungeonClears == 1)
                    "궁궐 외곽 1단계 클리어! 소꿉친구 뭉치가 합류했어 (뭉치 방패: 반격 -15%)"
                else if (dungeonClears == 2)
                    "궁궐 회랑 2단계 클리어! 떡 장수 도깨비가 합류했어 (꿀떡 보급: 방마다 재료 +1)"
                else if (dungeonClears == 3)
                    "궁궐 정원 3단계 클리어! 수줍은 처녀귀신이 합류했어 (한 맺힌 가락: 방 클리어 게이지 +10%)"
                else if (dungeonClears == 4)
                    "궁궐 지하 4단계 클리어! 갓 쓴 저승사자가 합류했어 (명부 선고: 체력 30% 이하 적 처형 +20%)"
                else if (dungeonClears == 5)
                    "왕의 전각 5단계 클리어! 아기 구미호가 합류했어 (여우불 연사: 6턴마다 자동전투 +15%)"
                else
                    "${dungeonStageIdentity(dungeonClears).first} ${dungeonClears}단계 클리어! 다음은 ${dungeonStageIdentity(dungeonClears + 1).first} ${dungeonClears + 1}단계, 시장에서 강화하고 도전해봐"
                room = 1
            } else {
                room += 1
                notice = "${room - 1}방 클리어! ${room}방 ${enemyIdentity(room).first} 등장"
            }
            enemyHp = enemyMaxHp(room)
            for (i in 9 downTo 0) { delay(30); roomFade = i / 10f }
            roomFade = 0f
          }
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

    // 던전 출발: 시장 출발 버튼과 단우 합류 연출의 출발 버튼이 같은 규칙을 쓴다.
    // 새 런은 1방·풀체력·게이지 20%부터고, 지난 타격 표시를 지운다.
    fun startDungeon() {
        room = 1
        enemyHp = enemyMaxHp(1)
        partyHp = partyMaxHp
        battleGauge = 20
        lastDamage = 0
        skillLabel = ""
        skillTime = -10f
        lastEnemyDamage = 0
        skillReadyAt = List(4) { 0f }
        attacker = -1
        bossSonic = false
        roomFade = 0f
        victory = false
        victoryProgress = 0f
        defeated = false
        inBattle = true
    }

    fun cheer() {
        combo += 1
        fans += 3 + gachaFanBonus
        gauge = minOf(100, gauge + 4)
        notice = "♥ 응원 팡팡! 팬심 +${3 + gachaFanBonus}"
    }

    // 도연 강화는 시장·키우기 두 곳에서 같은 규칙으로 쓴다. 한쪽만 고쳐 규칙이 갈라지지 않게 함수 하나로 둔다.
    fun upgradeHero() {
        if (materials >= upgradeCost) {
            materials -= upgradeCost
            val beforeStage = evolutionOf(heroLevel)
            heroLevel += 1
            val afterStage = evolutionOf(heroLevel)
            notice = if (afterStage > beforeStage)
                "✨ 도연 진화! ${afterStage}단계 ${listOf("아기 도깨비", "연습생", "무대 주인공", "요괴 아이돌", "전설의 도깨비")[afterStage - 1]} · 울림 폭발 +${(afterStage - 1) * 15}%"
            else
                "도연 Lv.$heroLevel! 공격력 ${atkPercent + 10}%가 됐어"
        } else {
            notice = "재료가 ${upgradeCost - materials}개 부족해. 던전 방을 깨면 방 번호만큼 받아"
        }
    }

    // 장비 강화는 시장에서만 한다(도깨비 시장이 출발 버튼만이 아니게). 상한 10단계.
    fun upgradeEquipment() {
        if (equipTier >= 10) {
            notice = "$equipName +10, 더는 강화할 수 없어 (최대 단계)"
        } else if (materials >= equipCost) {
            materials -= equipCost
            equipTier += 1
            // equipName은 이번 컴포지션 값이라 단계가 바뀐 이름은 직접 구한다.
            notice = "⚒ ${equipNameOf(equipTier)} +$equipTier! 전원 데미지 +${equipTier * 5}% · 최대 체력 +${equipTier * 30}"
        } else {
            notice = "재료가 ${equipCost - materials}개 부족해. 던전 방을 깨면 방 번호만큼 받아"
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

    // 스킨 구매·장착: 보유하면 장착만, 없으면 팬심을 내고 사서 바로 장착한다.
    fun buyOrEquipSkin(index: Int) {
        val owned = skinOwnedMask and (1 shl index) != 0
        when {
            skinEquipped == index -> notice = "${skinNames[index]} 스킨 장착 중이야"
            owned -> { skinEquipped = index; notice = "${skinNames[index]} 스킨으로 갈아입었어 (외형만 바뀌어)" }
            fans >= skinCosts[index] -> {
                fans -= skinCosts[index]
                skinOwnedMask = skinOwnedMask or (1 shl index)
                skinEquipped = index
                notice = "${skinNames[index]} 스킨 구매·장착! 팬심 -${skinCosts[index]}"
            }
            else -> notice = "팬심이 ${skinCosts[index] - fans} 부족해. 무대에서 응원해 모아봐"
        }
    }

    // 뽑기 1회 팬심 800. 확률은 화면 표기와 같은 값으로 굴린다(표기=실제).
    // UR 2%(인간·도깨비 각 1%) · 전설 5% · 영웅 10% · 희귀 28% · 일반 55%, 등급 안에서는 균등.
    fun drawGacha() {
        if (fans < 800) {
            notice = "팬심이 ${800 - fans} 부족해. 무대에서 응원해 모아봐"
            return
        }
        fans -= 800
        val roll = Random.nextInt(10000)
        val index = when {
            roll < 200 -> if (roll < 100) 5 else 7
            roll < 700 -> 6
            roll < 1700 -> 4
            roll < 4500 -> if (roll % 2 == 0) 2 else 3
            else -> if (roll % 2 == 0) 0 else 1
        }
        val level = gachaLevels[index]
        if (level >= 10) {
            fans += 400
            lastGacha = "${gachaGrades[index]} ${gachaNames[index]} 중복 (Lv.10 최대) · 팬심 400 환급"
        } else {
            gachaLevels = gachaLevels.mapIndexed { i, v -> if (i == index) v + 1 else v }
            lastGacha = if (level == 0) "✨ ${gachaGrades[index]} ${gachaNames[index]} 합류! ${gachaEffect(index, 1)}"
                else "${gachaGrades[index]} ${gachaNames[index]} Lv.${level + 1}! ${gachaEffect(index, level + 1)}"
        }
        notice = lastGacha
        Sfx.orb()
    }

    var bottomPanelHeightDp by remember { mutableFloatStateOf(0f) }
    BoxWithConstraints(Modifier.fillMaxSize().background(Color(0xFF160B33))) {
        // 하단 패널 높이는 기기·글자 크기에 따라 달라진다. 패널 실측 높이를 재서
        // 무대 캐릭터를 패널 위로 올려, 패널 뒤에 가려 뿔만 보이는 일을 막는다.
        val density = LocalDensity.current
        val stageLift = (bottomPanelHeightDp - 232f).coerceIn(0f, maxHeight.value * 0.34f).toInt()
        Image(
            bitmap = stageBg,
            contentDescription = null,
            modifier = Modifier.fillMaxSize(),
            contentScale = ContentScale.Crop
        )
        // 무대 탭 영역 (하단 UI보다 먼저 그려져 버튼이 우선함).
        // 공연 탭에서만 켠다. 패널·전투 화면은 클릭을 소비하지 않는 Box라,
        // 그냥 두면 시장/도감/전투 빈 곳을 탭해도 뒤의 무대 응원이 새어
        // 전투 중에 팬심·콤보가 오르는 구멍이 된다.
        Box(Modifier.fillMaxSize().clickable(enabled = tab == "공연" && !inBattle) { cheer() })

        // 동료 3명 대형: 하랑 왼쪽, 보라 오른쪽 뒤, 초록 오른쪽 앞(작게).
        // 예전 대형(보라·초록 왼쪽 겹침, 전원 178dp)은 초록이 주인공 뒤에 가려 얼굴이 안 보였다.
        // 합성 미리보기로 네 명 얼굴이 다 보이는지 확인한 배치다.
        // 뭉치는 합류 후 왼쪽 뒷줄 백댄서로 선다. 하랑보다 뒤·위라 얼굴이 가리지 않고,
        // 박자를 3프레임 늦춰(phase 0.51) 서툴게 따라 추는 느낌을 준다. 방패는 무대에 없다.
        // 처녀귀신은 합류 후 왼쪽 뒷줄 끝에서 수줍게 흔들며 발라드를 맡는다.
        // 하랑보다 뒤·위, 뭉치보다 왼쪽이라 얼굴이 가리지 않고, 박자는 5프레임
        // 늦춰(phase 0.85) 뭉치(0.51)·떡 장수(0.68)와도 어긋나는 군무가 된다.
        // 합성 미리보기로 얼굴 확인한 배치다(중앙 뒷줄은 주인공에 가려 탈락).
        // 장승 수호자는 합류 후 무대 중앙 뒷줄에서 가장 크게 서서 무대를 지킨다.
        // 전원보다 뒤·위라 얼굴이 가리지 않고, 박자는 8프레임 늦춰(phase 1.36)
        // 군무가 어긋난다. 합성 미리보기로 후보 3개를 비교해 고른 배치다
        // (왼쪽 끝 후보는 처녀귀신에 가리고 잘려 탈락).
        // 무대도 편성 파티 4명만 표시한다(기획서: 무대 전원 표시 금지).
        // 합류했지만 편성에서 빠진 동료는 도감·패시브로 활용되고, 편성하면
        // 그 동료의 춤 프레임이 무대에 선다. 자리: 슬롯0 왼쪽 앞, 슬롯1 오른쪽 뒤, 슬롯2 오른쪽 앞.
        val stageDanceFrames = listOf(purpleFrames, mintFrames, pinkFrames, mungchiDanceFrames,
            tteokDanceFrames, ghostDanceFrames, reaperDanceFrames, gumihoDanceFrames,
            jangseungDanceFrames, danwooDanceFrames)
        effectiveParty.forEachIndexed { slot, id ->
            val frames = stageDanceFrames[id]
            if (frames.isNotEmpty()) {
                when (slot) {
                    0 -> Companion(frames, Alignment.BottomStart, -4, 252 + stageLift, 154, timeSec, 0f)
                    1 -> Companion(frames, Alignment.BottomEnd, -6, 290 + stageLift, 154, timeSec, 0.17f)
                    else -> Companion(frames, Alignment.BottomEnd, -2, 236 + stageLift, 136, timeSec, 0.34f)
                }
            }
        }

        // 진화 오라: 단계가 오를수록 크고 진해지는 울림 빛무리. 외형 에셋이
        // 단계별로 갈리기 전에도 무대에서 진화가 눈에 보이게 한다(합성 미리보기로 확인).
        val auraSize = 170 + evolutionStage * 24
        Box(
            Modifier.align(Alignment.BottomCenter)
                .padding(bottom = (388 + stageLift - auraSize / 2).dp)
                .size(auraSize.dp)
                .graphicsLayer {
                    val pulse = 1f + 0.03f * sin(timeSec * 3.1416f)
                    scaleX = pulse; scaleY = pulse
                }
                .clip(RoundedCornerShape(50))
                .background(skinColor.copy(alpha = 0.09f + evolutionStage * 0.03f))
                .border(3.dp, skinColor.copy(alpha = 0.35f + evolutionStage * 0.09f), RoundedCornerShape(50))
        )
        // 주인공 접지 그림자: 점프가 높을수록 작고 옅어져 발이 바닥에서 떨어진 게 읽힌다
        Box(
            Modifier.align(Alignment.BottomCenter)
                .padding(bottom = (232 + stageLift).dp)
                .width(112.dp).height(14.dp)
                .graphicsLayer {
                    scaleX = 1f - heroHop * 0.28f
                    alpha = 1f - heroHop * 0.45f
                }
                .clip(RoundedCornerShape(50))
                .background(Color.Black.copy(alpha = 0.38f))
        )
        // 주인공 영상 프레임 애니메이션 (앞줄 중앙). 24프레임 모두 같은 460x620 캔버스·
        // 원본 좌표라 발 baseline과 점프 높이가 프레임마다 흔들리지 않는다.
        // 캔버스 안에 여백이 있어 상자는 300x320dp로 키워 실제 몸 크기를 맞춘다.
        // 크로스페이드는 이전 프레임을 불투명하게 깔고 새 프레임만 페이드인한다.
        // 둘 다 반투명으로 겹치면(1-fade / fade) 중간 지점에서 합성 불투명도가
        // 75%로 떨어져 프레임 경계마다 몸이 옅어졌다 진해지는 깜빡임이 생긴다.
        if (frameFade < 1f) {
            Image(
                bitmap = heroFrames[prevFrame],
                contentDescription = null,
                modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = (238 + stageLift).dp)
                    .height(244.dp).width(220.dp),
                contentScale = ContentScale.Fit
            )
        }
        Image(
            bitmap = heroFrames[frame],
            contentDescription = "도연 춤",
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = (238 + stageLift).dp)
                .height(244.dp)
                .width(220.dp)
                .graphicsLayer {
                    alpha = frameFade
                },
            contentScale = ContentScale.Fit
        )

        if (burst) { delay(1400); burst = false }
    }

    // 던전 자동 전투: 동료가 번갈아 달려들어 때리고, 공연 퀘스트 버프가 있으면 +20%
    // battleReady가 켜진 뒤에만 시작한다. 준비 중에는 첫 타격 카운트다운도 돌지 않는다.
    LaunchedEffect(inBattle, battleReady) {
        if (!inBattle || !battleReady) return@LaunchedEffect
        var turn = 0
        while (inBattle) {
            delay(900)
            if (victory || defeated) continue // 승리 포즈·전멸 연출 동안 전투 정지
            turn += 1
            // 보스(7방)만 음파 울림 공격: 울림 게이지를 깎아 개입 타이밍을 흔든다
            if (room >= 7 && turn % 3 == 0) {
                bossSonic = true
                bossSonicTime = timeSec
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
            // 동료 스킬: 도감 표기(별빛 스텝·공명 튜닝·하트 응원)가 이름만 있고
            // 전투에서 발동하지 않던 것을 실제 효과로 연결한다. 라운드마다 한 명씩
            // 어긋나게 발동해(초록 1·5라운드, 하랑 2·6라운드, 보라 4·8라운드)
            // 어느 스킬이 터졌는지 읽히고, 효과는 데미지 팝과 같은 순간에 적용된다.
            val round = (turn - 1) / 4 + 1
            val skill = when {
                attacker == 1 && round % 4 == 0 -> "보라 · 별빛 스텝! 연타 +40%"
                attacker == 2 && round % 4 == 1 -> "초록 · 공명 튜닝! 게이지 +12%"
                attacker == 3 && round % 4 == 2 -> "하랑 · 하트 응원! 체력 회복"
                else -> ""
            }
            when (attacker) {
                1 -> if (skill.isNotEmpty()) dmg = dmg * 140 / 100 // 연타 합산으로 표시
                2 -> if (skill.isNotEmpty()) battleGauge = minOf(100, battleGauge + 12)
                3 -> if (skill.isNotEmpty()) partyHp = minOf(partyMaxHp, partyHp + partyMaxHp * 2 / 100)
            }
            dmg = dmg * equipPercent / 100 * gachaAtkPercent / 100 // 장비·뽑기 동료 데미지 패시브
            // 명부 선고: 저승사자 합류 후 적 체력 30% 이하 구간은 처형 데미지 +20%.
            // 스킬 라벨이 비어 있을 때만 이름을 띄워 동료 스킬 표시를 가리지 않는다.
            val executing = reaperJoined && enemyHp * 10 <= enemyMaxHp(room) * 3
            if (executing) dmg = dmg * 120 / 100
            if (executing && skill.isEmpty()) {
                skillLabel = "저승사자 · 명부 선고! 처형 +20%"
                skillTime = timeSec
            }
            // 여우불 연사: 구미호 합류 후 자동전투 6턴마다 여우불이 겹쳐 +15%.
            // 명부 선고와 같은 턴이면 데미지는 겹치되 라벨은 처형 쪽을 우선한다.
            val foxfire = gumihoJoined && turn % 6 == 0
            if (foxfire) dmg = dmg * 115 / 100
            if (foxfire && skill.isEmpty() && !executing) {
                skillLabel = "아기 구미호 · 여우불 연사! +15%"
                skillTime = timeSec
            }
            // 호위의 일격: 단우 합류 후 보스방(7방) 자동전투 데미지 +15%.
            // 명부 선고·여우불과 겹치면 데미지는 겹치고 라벨은 그쪽을 우선한다.
            val guardStrike = danwooJoined && room >= 7
            if (guardStrike) dmg = dmg * 115 / 100
            if (guardStrike && skill.isEmpty() && !executing && !foxfire) {
                skillLabel = "단우 · 호위의 일격! 보스 +15%"
                skillTime = timeSec
            }
            if (skill.isNotEmpty()) {
                skillLabel = skill
                skillTime = timeSec
                Sfx.orb() // 타격음과 겹쳐 스킬 발동이 귀로도 구분되게
            }
            lastDamage = dmg
            lastCrit = crit
            hitTime = timeSec
            Sfx.hit(crit) // 타격음은 팝·피격 반응과 같은 순간에 나야 타격감이 붙는다
            enemyHp -= dmg
            battleGauge = minOf(100, battleGauge + 9)
            // 적 반격: 4턴마다(3.6초) 아군 전체를 때린다. 방이 깊을수록 세진다(1방 65 ~ 보스 185).
            // 예전 40+방*18은 버프 없이도 자동전투만으로 클리어돼 공연 버프 전제가 깨져 있었다.
            // 처치한 턴에는 반격하지 않는다. 보스 음파(게이지 감소)와는 별개다.
            if (enemyHp > 0 && turn % 4 == 2) {
                var enemyDmg = (45 + room * 20) * (100 + dungeonClears * 20) / 100 // 단계마다 반격 +20%
                if (mungchiJoined) enemyDmg = enemyDmg * 85 / 100 // 뭉치 방패: 반격 피해 -15%
                enemyDmg = enemyDmg * gachaCounterPercent / 100 // 달빛 도깨비 패시브
                lastEnemyDamage = enemyDmg
                enemyHitTime = timeSec
                partyHp = maxOf(0, partyHp - enemyDmg)
                Sfx.hit(false)
            }
        }
    }
    // 전멸 처리: 얻은 재료·팬심은 그대로 두고 시장으로 돌아간다(몰수 없음).
    // 다시 출발하면 체력·방이 초기화되므로, 강화하고 재도전하는 고리가 된다.
    LaunchedEffect(partyHp, inBattle) {
        if (inBattle && partyHp <= 0 && !victory && !defeated) {
            defeated = true
            notice = "전멸했어... 시장에서 강화하고 다시 도전해봐"
            delay(1800)
            inBattle = false
            tab = "시장"
            room = 1
            enemyHp = enemyMaxHp(1)
            partyHp = partyMaxHp
            defeated = false
            bossSonic = false
        }
    }
    // 적 처치 처리: 자동전투·구슬·울림 폭발 어느 쪽으로 잡아도 같은 경로로 보상/승리 포즈/다음 방.
    // 예전에는 자동전투 틱 안에서만 검사해서 구슬로 잡으면 최대 0.9초 늦고 한 대를 더 맞혔다.
    LaunchedEffect(enemyHp, inBattle) {
        if (inBattle && enemyHp <= 0 && !victory) {
          // 전환 도중 enemyHp를 다음 방 값으로 바꾸면 이 효과의 키가 바뀌어
          // 자기 자신이 취소되고 roomFade=1(검은 화면)에 멈춘다(실기기 영상에서 확인).
          // 승리 연출~다음 방 페이드아웃까지는 취소 불가로 끝까지 돌린다.
          withContext(NonCancellable) {
            materials += room + dungeonClears + tteokMaterialBonus // 단계 보상 + 떡 장수 꿀떡 보급(+1)
            fans += 30 + dungeonClears * 10 + gachaDungeonFanBonus
            partyHp = minOf(partyMaxHp, partyHp + partyMaxHp * roomHealPercent / 100) // 방 클리어 회복 30%(장승 합류 후 40%)
            if (ghostJoined) gauge = minOf(100, gauge + 10) // 한 맺힌 가락: 방 클리어 게이지 +10%
            // 전투 중엔 대각 3/4, 승리 순간에만 정면 승리 포즈로 얼굴을 보여준다 (적 제외)
            victory = true
            Sfx.victory()
            // 중앙으로 모이지 않는다. 있던 자리에서 정면 포즈로 0.35초 크로스페이드만 한다.
            for (i in 1..12) { delay(30); victoryProgress = i / 12f }
            delay(1600)
            // 다음 방은 화면 페이드로 넘겨 적·대형이 툭 바뀌지 않게 한다.
            for (i in 1..10) { delay(30); roomFade = i / 10f }
            victory = false
            victoryProgress = 0f
            if (room >= 7) {
                inBattle = false
                dungeonClears += 1 // 다음 단계 개방. 승리 포즈가 끝난 뒤라 보상 표시는 옛 단계 기준 그대로다
                if (dungeonClears == 1) showMungchiJoin = true // 공지 한 줄로 지나가지 않게 합류 연출을 띄운다
                if (dungeonClears == 2) showTteokJoin = true // 떡 장수 합류 연출도 전환 순간에만
                if (dungeonClears == 3) showGhostJoin = true // 처녀귀신 합류 연출도 전환 순간에만
                if (dungeonClears == 4) showReaperJoin = true // 저승사자 합류 연출도 전환 순간에만
                if (dungeonClears == 5) showGumihoJoin = true // 구미호 합류 연출도 전환 순간에만
                if (dungeonClears == 6) {
                    showEnding = true // 도깨비왕전 승리=금지령 해제 엔딩
                    showJangseungJoin = true // 엔딩을 닫으면 장승 합류 연출이 이어진다(엔딩이 위에 그려짐)
                }
                notice = if (dungeonClears == 6)
                    "도깨비왕에게 인정받았어! 음악·춤 금지령이 풀렸어"
                else if (dungeonClears == 1)
                    "궁궐 외곽 1단계 클리어! 소꿉친구 뭉치가 합류했어 (뭉치 방패: 반격 -15%)"
                else if (dungeonClears == 2)
                    "궁궐 회랑 2단계 클리어! 떡 장수 도깨비가 합류했어 (꿀떡 보급: 방마다 재료 +1)"
                else if (dungeonClears == 3)
                    "궁궐 정원 3단계 클리어! 수줍은 처녀귀신이 합류했어 (한 맺힌 가락: 방 클리어 게이지 +10%)"
                else if (dungeonClears == 4)
                    "궁궐 지하 4단계 클리어! 갓 쓴 저승사자가 합류했어 (명부 선고: 체력 30% 이하 적 처형 +20%)"
                else if (dungeonClears == 5)
                    "왕의 전각 5단계 클리어! 아기 구미호가 합류했어 (여우불 연사: 6턴마다 자동전투 +15%)"
                else
                    "${dungeonStageIdentity(dungeonClears).first} ${dungeonClears}단계 클리어! 다음은 ${dungeonStageIdentity(dungeonClears + 1).first} ${dungeonClears + 1}단계, 시장에서 강화하고 도전해봐"
                room = 1
            } else {
                room += 1
                notice = "${room - 1}방 클리어! ${room}방 ${enemyIdentity(room).first} 등장"
            }
            enemyHp = enemyMaxHp(room)
            for (i in 9 downTo 0) { delay(30); roomFade = i / 10f }
            roomFade = 0f
          }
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

    // 던전 출발: 시장 출발 버튼과 단우 합류 연출의 출발 버튼이 같은 규칙을 쓴다.
    // 새 런은 1방·풀체력·게이지 20%부터고, 지난 타격 표시를 지운다.
    fun startDungeon() {
        room = 1
        enemyHp = enemyMaxHp(1)
        partyHp = partyMaxHp
        battleGauge = 20
        lastDamage = 0
        skillLabel = ""
        skillTime = -10f
        lastEnemyDamage = 0
        skillReadyAt = List(4) { 0f }
        attacker = -1
        bossSonic = false
        roomFade = 0f
        victory = false
        victoryProgress = 0f
        defeated = false
        inBattle = true
    }

    fun cheer() {
        combo += 1
        fans += 3 + gachaFanBonus
        gauge = minOf(100, gauge + 4)
        notice = "♥ 응원 팡팡! 팬심 +${3 + gachaFanBonus}"
    }

    // 도연 강화는 시장·키우기 두 곳에서 같은 규칙으로 쓴다. 한쪽만 고쳐 규칙이 갈라지지 않게 함수 하나로 둔다.
    fun upgradeHero() {
        if (materials >= upgradeCost) {
            materials -= upgradeCost
            val beforeStage = evolutionOf(heroLevel)
            heroLevel += 1
            val afterStage = evolutionOf(heroLevel)
            notice = if (afterStage > beforeStage)
                "✨ 도연 진화! ${afterStage}단계 ${listOf("아기 도깨비", "연습생", "무대 주인공", "요괴 아이돌", "전설의 도깨비")[afterStage - 1]} · 울림 폭발 +${(afterStage - 1) * 15}%"
            else
                "도연 Lv.$heroLevel! 공격력 ${atkPercent + 10}%가 됐어"
        } else {
            notice = "재료가 ${upgradeCost - materials}개 부족해. 던전 방을 깨면 방 번호만큼 받아"
        }
    }

    // 장비 강화는 시장에서만 한다(도깨비 시장이 출발 버튼만이 아니게). 상한 10단계.
    fun upgradeEquipment() {
        if (equipTier >= 10) {
            notice = "$equipName +10, 더는 강화할 수 없어 (최대 단계)"
        } else if (materials >= equipCost) {
            materials -= equipCost
            equipTier += 1
            // equipName은 이번 컴포지션 값이라 단계가 바뀐 이름은 직접 구한다.
            notice = "⚒ ${equipNameOf(equipTier)} +$equipTier! 전원 데미지 +${equipTier * 5}% · 최대 체력 +${equipTier * 30}"
        } else {
            notice = "재료가 ${equipCost - materials}개 부족해. 던전 방을 깨면 방 번호만큼 받아"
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

    // 스킨 구매·장착: 보유하면 장착만, 없으면 팬심을 내고 사서 바로 장착한다.
    fun buyOrEquipSkin(index: Int) {
        val owned = skinOwnedMask and (1 shl index) != 0
        when {
            skinEquipped == index -> notice = "${skinNames[index]} 스킨 장착 중이야"
            owned -> { skinEquipped = index; notice = "${skinNames[index]} 스킨으로 갈아입었어 (외형만 바뀌어)" }
            fans >= skinCosts[index] -> {
                fans -= skinCosts[index]
                skinOwnedMask = skinOwnedMask or (1 shl index)
                skinEquipped = index
                notice = "${skinNames[index]} 스킨 구매·장착! 팬심 -${skinCosts[index]}"
            }
            else -> notice = "팬심이 ${skinCosts[index] - fans} 부족해. 무대에서 응원해 모아봐"
        }
    }

    // 뽑기 1회 팬심 800. 확률은 화면 표기와 같은 값으로 굴린다(표기=실제).
    // UR 2%(인간·도깨비 각 1%) · 전설 5% · 영웅 10% · 희귀 28% · 일반 55%, 등급 안에서는 균등.
    fun drawGacha() {
        if (fans < 800) {
            notice = "팬심이 ${800 - fans} 부족해. 무대에서 응원해 모아봐"
            return
        }
        fans -= 800
        val roll = Random.nextInt(10000)
        val index = when {
            roll < 200 -> if (roll < 100) 5 else 7
            roll < 700 -> 6
            roll < 1700 -> 4
            roll < 4500 -> if (roll % 2 == 0) 2 else 3
            else -> if (roll % 2 == 0) 0 else 1
        }
        val level = gachaLevels[index]
        if (level >= 10) {
            fans += 400
            lastGacha = "${gachaGrades[index]} ${gachaNames[index]} 중복 (Lv.10 최대) · 팬심 400 환급"
        } else {
            gachaLevels = gachaLevels.mapIndexed { i, v -> if (i == index) v + 1 else v }
            lastGacha = if (level == 0) "✨ ${gachaGrades[index]} ${gachaNames[index]} 합류! ${gachaEffect(index, 1)}"
                else "${gachaGrades[index]} ${gachaNames[index]} Lv.${level + 1}! ${gachaEffect(index, level + 1)}"
        }
        notice = lastGacha
        Sfx.orb()
    }

    var bottomPanelHeightDp by remember { mutableFloatStateOf(0f) }
    BoxWithConstraints(Modifier.fillMaxSize().background(Color(0xFF160B33))) {
        // 하단 패널 높이는 기기·글자 크기에 따라 달라진다. 패널 실측 높이를 재서
        // 무대 캐릭터를 패널 위로 올려, 패널 뒤에 가려 뿔만 보이는 일을 막는다.
        val density = LocalDensity.current
        val stageLift = (bottomPanelHeightDp - 232f).coerceIn(0f, maxHeight.value * 0.34f).toInt()
        Image(
            bitmap = stageBg,
            contentDescription = null,
            modifier = Modifier.fillMaxSize(),
            contentScale = ContentScale.Crop
        )
        // 무대 탭 영역 (하단 UI보다 먼저 그려져 버튼이 우선함).
        // 공연 탭에서만 켠다. 패널·전투 화면은 클릭을 소비하지 않는 Box라,
        // 그냥 두면 시장/도감/전투 빈 곳을 탭해도 뒤의 무대 응원이 새어
        // 전투 중에 팬심·콤보가 오르는 구멍이 된다.
        Box(Modifier.fillMaxSize().clickable(enabled = tab == "공연" && !inBattle) { cheer() })

        // 동료 3명 대형: 하랑 왼쪽, 보라 오른쪽 뒤, 초록 오른쪽 앞(작게).
        // 예전 대형(보라·초록 왼쪽 겹침, 전원 178dp)은 초록이 주인공 뒤에 가려 얼굴이 안 보였다.
        // 합성 미리보기로 네 명 얼굴이 다 보이는지 확인한 배치다.
        // 뭉치는 합류 후 왼쪽 뒷줄 백댄서로 선다. 하랑보다 뒤·위라 얼굴이 가리지 않고,
        // 박자를 3프레임 늦춰(phase 0.51) 서툴게 따라 추는 느낌을 준다. 방패는 무대에 없다.
        // 처녀귀신은 합류 후 왼쪽 뒷줄 끝에서 수줍게 흔들며 발라드를 맡는다.
        // 하랑보다 뒤·위, 뭉치보다 왼쪽이라 얼굴이 가리지 않고, 박자는 5프레임
        // 늦춰(phase 0.85) 뭉치(0.51)·떡 장수(0.68)와도 어긋나는 군무가 된다.
        // 합성 미리보기로 얼굴 확인한 배치다(중앙 뒷줄은 주인공에 가려 탈락).
        // 장승 수호자는 합류 후 무대 중앙 뒷줄에서 가장 크게 서서 무대를 지킨다.
        // 전원보다 뒤·위라 얼굴이 가리지 않고, 박자는 8프레임 늦춰(phase 1.36)
        // 군무가 어긋난다. 합성 미리보기로 후보 3개를 비교해 고른 배치다
        // (왼쪽 끝 후보는 처녀귀신에 가리고 잘려 탈락).
        // 무대도 편성 파티 4명만 표시한다(기획서: 무대 전원 표시 금지).
        // 합류했지만 편성에서 빠진 동료는 도감·패시브로 활용되고, 편성하면
        // 그 동료의 춤 프레임이 무대에 선다. 자리: 슬롯0 왼쪽 앞, 슬롯1 오른쪽 뒤, 슬롯2 오른쪽 앞.
        val stageDanceFrames = listOf(purpleFrames, mintFrames, pinkFrames, mungchiDanceFrames,
            tteokDanceFrames, ghostDanceFrames, reaperDanceFrames, gumihoDanceFrames,
            jangseungDanceFrames, danwooDanceFrames)
        effectiveParty.forEachIndexed { slot, id ->
            val frames = stageDanceFrames[id]
            if (frames.isNotEmpty()) {
                when (slot) {
                    0 -> Companion(frames, Alignment.BottomStart, -4, 252 + stageLift, 154, timeSec, 0f)
                    1 -> Companion(frames, Alignment.BottomEnd, -6, 290 + stageLift, 154, timeSec, 0.17f)
                    else -> Companion(frames, Alignment.BottomEnd, -2, 236 + stageLift, 136, timeSec, 0.34f)
                }
            }
        }

        // 진화 오라: 단계가 오를수록 크고 진해지는 울림 빛무리. 외형 에셋이
        // 단계별로 갈리기 전에도 무대에서 진화가 눈에 보이게 한다(합성 미리보기로 확인).
        val auraSize = 170 + evolutionStage * 24
        Box(
            Modifier.align(Alignment.BottomCenter)
                .padding(bottom = (388 + stageLift - auraSize / 2).dp)
                .size(auraSize.dp)
                .graphicsLayer {
                    val pulse = 1f + 0.03f * sin(timeSec * 3.1416f)
                    scaleX = pulse; scaleY = pulse
                }
                .clip(RoundedCornerShape(50))
                .background(skinColor.copy(alpha = 0.09f + evolutionStage * 0.03f))
                .border(3.dp, skinColor.copy(alpha = 0.35f + evolutionStage * 0.09f), RoundedCornerShape(50))
        )
        // 주인공 접지 그림자: 점프가 높을수록 작고 옅어져 발이 바닥에서 떨어진 게 읽힌다
        Box(
            Modifier.align(Alignment.BottomCenter)
                .padding(bottom = (232 + stageLift).dp)
                .width(112.dp).height(14.dp)
                .graphicsLayer {
                    scaleX = 1f - heroHop * 0.28f
                    alpha = 1f - heroHop * 0.45f
                }
                .clip(RoundedCornerShape(50))
                .background(Color.Black.copy(alpha = 0.38f))
        )
        // 주인공 영상 프레임 애니메이션 (앞줄 중앙). 24프레임 모두 같은 460x620 캔버스·
        // 원본 좌표라 발 baseline과 점프 높이가 프레임마다 흔들리지 않는다.
        // 캔버스 안에 여백이 있어 상자는 300x320dp로 키워 실제 몸 크기를 맞춘다.
        // 크로스페이드는 이전 프레임을 불투명하게 깔고 새 프레임만 페이드인한다.
        // 둘 다 반투명으로 겹치면(1-fade / fade) 중간 지점에서 합성 불투명도가
        // 75%로 떨어져 프레임 경계마다 몸이 옅어졌다 진해지는 깜빡임이 생긴다.
        if (frameFade < 1f) {
            Image(
                bitmap = heroFrames[prevFrame],
                contentDescription = null,
                modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = (238 + stageLift).dp)
                    .height(244.dp).width(220.dp),
                contentScale = ContentScale.Fit
            )
        }
        Image(
            bitmap = heroFrames[frame],
            contentDescription = "도연 춤",
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = (238 + stageLift).dp)
                .height(244.dp)
                .width(220.dp)
                .graphicsLayer {
                    alpha = frameFade
                },
            contentScale = ContentScale.Fit
        )

        // 단우는 합류 후 앞줄 오른쪽, 주인공과 초록 사이 경호 자리에서 춤춘다.
        // 주인공보다 앞에 그려 경호대장답게 서되 얼굴은 가리지 않고, 박자는
        // 9프레임 늦춰(phase 1.53) 군무가 어긋난다. 합성 미리보기로 후보를
        // 비교해 고른 배치다(왼쪽 앞줄 후보는 구미호를 가려 탈락).
        if (danwooJoined && danwooDanceFrames.isNotEmpty()) {
            Companion(danwooDanceFrames, Alignment.BottomEnd, 64, 236 + stageLift, 134, timeSec, 1.53f)
        }
        // 뽑기 대표 게스트는 왼쪽 앞줄(BottomStart 0, bottom 234, 100dp)에 선다.
        // 합성 후보 비교에서 오른쪽 안은 초록을 가려 탈락했고 왼쪽 안은 하랑 얼굴이
        // 게스트 위로 보인다. 아직 춤 프레임이 없어 초상 1장에 박자 흔들림만 얹는다
        // (Companion 4포즈 분기 재사용 — 프레임 애니메이션이라고 말하지 않는다).
        if (effectiveGachaGuest >= 0 && gachaGuestLoadedFor == effectiveGachaGuest) {
            gachaGuestBitmap?.let { guest ->
                Companion(listOf(guest, guest, guest, guest), Alignment.BottomStart, 0, 234 + stageLift, 100, timeSec, 1.7f)
            }
        }

        if (burst) {
            Text(
                "✨ 울림 폭발! ✨",
                color = Color(0xFFFFE27A), fontSize = 34.sp, fontWeight = FontWeight.Bold,
                modifier = Modifier.align(Alignment.Center).offset(y = (-90).dp)
            )
        }

        // 상단 HUD
        Row(
            Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 12.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Pill("♥ 팬심 $fans")
            SoundToggle(soundOn) { toggleSound() }
        }
        if (tab == "공연" && !inBattle) Column(
            Modifier.align(Alignment.TopCenter).fillMaxWidth().statusBarsPadding().padding(top = 46.dp, start = 12.dp, end = 12.dp)
                .background(Color(0xFF1B1035), RoundedCornerShape(14.dp))
                .padding(horizontal = 14.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text("♪ 오늘 공연 퀘스트", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "콤보 ${minOf(combo, 50)}/50 · 폭발 ${minOf(bursts, 1)}/1",
                    color = Color(0xFF9BE8C8), fontSize = 13.sp, fontWeight = FontWeight.Bold
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    when {
                        questDone -> "완료 · 버프 +20%"
                        questReady -> "달성! 보상 받기"
                        else -> "보상 +500 ♥"
                    },
                    color = Color(0xFF1E0A28), fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1,
                    modifier = Modifier.background(Color(0xFFFFD25A), RoundedCornerShape(12.dp))
                        .padding(horizontal = 10.dp, vertical = 3.dp)
                )
            }
        }
        if (tab == "공연" && !inBattle) Text(
            notice,
            color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold, maxLines = 2, textAlign = TextAlign.Center, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.align(Alignment.TopCenter).statusBarsPadding().padding(top = 138.dp, start = 16.dp, end = 16.dp)
                .background(Color(0xFF1B1035), RoundedCornerShape(14.dp))
                .padding(horizontal = 14.dp, vertical = 6.dp)
        )

        // 하단 UI
        Column(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth()
                .onSizeChanged { bottomPanelHeightDp = it.height / density.density }
                .background(Color(0xFF1B1035)).navigationBarsPadding().padding(8.dp)
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("♥", color = Color(0xFFFF5AA0), fontSize = 16.sp)
                Spacer(Modifier.width(6.dp))
                Box(Modifier.weight(1f).height(14.dp).clip(RoundedCornerShape(7.dp)).background(Color(0xFF3A2A55))) {
                    Box(Modifier.fillMaxWidth(gauge / 100f).height(14.dp).background(Color(0xFFFF5AA0)))
                }
                Spacer(Modifier.width(8.dp))
                Text("응원 $gauge%", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.width(8.dp))
                Text(
                    "🔥 콤보 x$combo",
                    color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold, maxLines = 1,
                    modifier = Modifier.background(Color(0xFFFF7A59), RoundedCornerShape(12.dp))
                        .padding(horizontal = 10.dp, vertical = 5.dp)
                )
            }
            Spacer(Modifier.height(8.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ActionButton(
                    if (questReady && !questDone) "퀘스트 보상\n팬심 +500" else "✦ 스킬\n게이지 $gauge%",
                    Color(0xFFFF5AA0), Modifier.weight(1f)
                ) {
                    when {
                        questReady && !questDone -> {
                            questDone = true; fans += 500
                            notice = "공연 퀘스트 완료! 팬심 +500, 던전 버프 +20%"
                        }
                        gauge >= 100 -> {
                            gauge = 0; burst = true; bursts += 1; combo += 25
                            val burstFans = 50 + (evolutionStage - 1) * 10
                            fans += burstFans
                            Sfx.burst()
                            notice = "울림 폭발! 콤보 +25 · 팬심 +$burstFans"
                        }
                        else -> notice = "게이지를 100%까지 채워봐 (${gauge}%)"
                    }
                }
                ActionButton(
                    when {
                        !auto -> "♪ 자동응원\nOFF"
                        tab == "공연" && !inBattle -> "♪ 자동응원\nON"
                        else -> "♪ 자동응원\n일시정지"
                    },
                    Color(0xFF5AC8FF), Modifier.weight(1.2f)
                ) {
                    auto = !auto
                    notice = if (auto) "자동 응원 시작! (공연 화면에서만 돌아)" else "자동 응원 끔"
                }
                ActionButton("🧺 시장으로\n던전 출발 준비", Color(0xFFFFB450), Modifier.weight(1f)) {
                    tab = "시장"
                    notice = if (questDone) "도깨비 시장에서 응원 버프 +20%로 던전 출발!" else "공연 퀘스트를 깨면 응원 버프를 받아"
                }
            }
            Spacer(Modifier.height(8.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                MemberCard("도연", heroLevel, Modifier.weight(1f), heroFrames[0],
                    levelText = "Lv.$heroLevel 진화${evolutionStage}")
                MemberCard("보라", purpleLevel, Modifier.weight(1f), purple)
                MemberCard("초록", mintLevel, Modifier.weight(1f), mint)
                MemberCard("하랑", pinkLevel, Modifier.weight(1f), pink)
                // 뭉치는 레벨 강화 대상이 아니라 합류 상태와 실제 효과를 보여준다.
                if (mungchiJoined) {
                    MemberCard("뭉치", 0, Modifier.weight(1f),
                        mungchiDanceFrames.firstOrNull(), levelText = "방패 -15%")
                }
            }
            Spacer(Modifier.height(6.dp))
            Row(Modifier.fillMaxWidth()) {
                // 무대에서 바로 던전으로 가지 않는다. 하단은 도깨비 시장으로 두고, 시장에서 던전으로 출발한다.
                listOf("홈" to "⌂", "키우기" to "🐾", "공연" to "🎤", "시장" to "🧺", "도감" to "📖").forEach { (label, icon) ->
                    Text(
                        "$icon\n$label",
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
            InfoPanel("홈", { tab = "공연" }, notice) {
                Text(
                    "팬심 ♥$fans · 방망이 재료 ${materials}개\n" +
                        "도연 Lv.$heroLevel · 진화 ${evolutionStage}단계 $evolutionTitle (공격력 ${atkPercent}%) · $stageName ${dungeonStage}단계 도전 중\n" +
                        "장비 $equipName +$equipTier (전원 데미지 +${equipTier * 5}% · 최대 체력 +${equipTier * 30}) · 스킨 ${skinNames[skinEquipped]}\n" +
                        "공연 퀘스트: " + when {
                            questDone -> "완료 · 던전 응원 버프 +20% 받는 중"
                            questReady -> "달성! 공연 화면에서 보상 받기"
                            else -> "콤보 ${minOf(combo, 50)}/50 · 울림 폭발 ${minOf(bursts, 1)}/1"
                        },
                    color = Color(0xFFE6DEFF), fontSize = 14.sp, textAlign = TextAlign.Center
                )
                Text("앱을 닫아도 팬심·재료·레벨은 저장돼 · v0.70",
                    color = Color(0xFFBEB4DC), fontSize = 12.sp)
                Text("📖 오프닝 다시 보기", color = Color(0xFF9BE8C8), fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.clip(RoundedCornerShape(10.dp))
                        .clickable { showIntro = true }
                        .padding(horizontal = 10.dp, vertical = 6.dp))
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
            InfoPanel("키우기", { tab = "공연" }, notice) {
                Text(
                    "도연 Lv.$heroLevel · 공격력 ${atkPercent}% · 재료 ${materials}개\n" +
                        "진화 ${evolutionStage}단계 $evolutionTitle · 울림 폭발 +${(evolutionStage - 1) * 15}% · " +
                        (nextEvolutionLevel?.let { "다음 진화 Lv.${it}까지 ${it - heroLevel}레벨" } ?: "최종 진화 완료") + "\n" +
                        "장비 $equipName +$equipTier (전원 데미지 +${equipTier * 5}%) · 강화는 시장에서\n" +
                        "팬심 ♥$fans 보유 · 동료 강화 = 데미지 +10%",
                    color = Color(0xFFE6DEFF), fontSize = 14.sp, textAlign = TextAlign.Center
                )
                Spacer(Modifier.height(12.dp))
                Text("파티 편성 · 도연 + ${effectiveParty.joinToString(" · ") { partyNames[it] }}",
                    color = Color(0xFFFF9EC7), fontSize = 14.sp, fontWeight = FontWeight.Bold)
                Text("편성된 동료를 눌러 교체할 자리를 고른 뒤, 합류한 다른 동료를 눌러. 무대와 전투에 편성한 3명만 서고 빠진 동료 패시브는 그대로 적용돼.",
                    color = Color(0xFFBEB4DC), fontSize = 12.sp, textAlign = TextAlign.Center)
                Spacer(Modifier.height(6.dp))
                (0..9).chunked(5).forEach { rowIds ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        rowIds.forEach { id ->
                            val joined = partyJoined[id]
                            val inParty = id in effectiveParty
                            Text(if (joined) partyNames[id] else "???",
                                color = if (inParty) Color(0xFF1E0A28) else Color.White,
                                fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.weight(1f).clip(RoundedCornerShape(10.dp))
                                    .background(when { inParty -> Color(0xFFFFD25A); joined -> Color(0xFF37235F); else -> Color(0xFF241447) })
                                    .clickable(enabled = joined) {
                                        if (inParty) {
                                            partyReplaceSlot = effectiveParty.indexOf(id)
                                            notice = "${partyNames[id]} 자리 교체 중 · 바꿀 동료를 눌러줘"
                                        } else {
                                            partySlots = effectiveParty.mapIndexed { i, old -> if (i == partyReplaceSlot) id else old }
                                            notice = "${partyNames[id]} 편성! 무대·전투에 서게 돼"
                                        }
                                    }
                                    .padding(vertical = 8.dp))
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                }
                Spacer(Modifier.height(4.dp))
                Text("도연 진화 외형 · 현재 ${evolutionStage}단계",
                    color = Color(0xFFFF9EC7), fontSize = 13.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(6.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    evolutionTitles.forEachIndexed { index, title ->
                        val stage = index + 1
                        val unlocked = stage <= evolutionStage
                        Column(
                            Modifier.weight(1f)
                                .clip(RoundedCornerShape(12.dp))
                                .background(Color(0xFF241447))
                                .border(
                                    if (stage == evolutionStage) 2.dp else 1.dp,
                                    if (stage == evolutionStage) Color(0xFFFFD25A) else Color(0xFF5A4A85),
                                    RoundedCornerShape(12.dp)
                                )
                                .padding(horizontal = 3.dp, vertical = 6.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Box(Modifier.fillMaxWidth().height(104.dp), contentAlignment = Alignment.BottomCenter) {
                                evolutionPortraits.getOrNull(index)?.let { portrait ->
                                    Image(
                                        bitmap = portrait,
                                        contentDescription = if (unlocked) "도연 진화 ${stage}단계 $title" else "아직 닿지 않은 진화 실루엣",
                                        modifier = Modifier.fillMaxWidth().height((62 + index * 10).dp),
                                        contentScale = ContentScale.Fit,
                                        alignment = Alignment.BottomCenter,
                                        colorFilter = if (unlocked) null else ColorFilter.tint(Color.Black, BlendMode.SrcIn)
                                    )
                                }
                            }
                            Text(if (unlocked) title else "???", color = Color.White,
                                fontSize = 10.sp, fontWeight = FontWeight.Bold, maxLines = 1,
                                overflow = TextOverflow.Ellipsis)
                            Text("Lv.${evolutionLevels[index]}", color = Color(0xFFC8BEFF),
                                fontSize = 10.sp, maxLines = 1)
                        }
                    }
                }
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
                Spacer(Modifier.height(12.dp))
                Text("스킨 (외형만 · 능력치 변화 없음) · 장착: ${skinNames[skinEquipped]}",
                    color = Color(0xFFFF9EC7), fontSize = 13.sp, fontWeight = FontWeight.Bold)
                skinNames.forEachIndexed { index, name ->
                    Spacer(Modifier.height(8.dp))
                    val owned = skinOwnedMask and (1 shl index) != 0
                    ActionButton(
                        when {
                            skinEquipped == index -> "👗 $name · 장착 중"
                            owned -> "👗 $name 장착하기"
                            else -> "👗 $name 구매·장착 · 팬심 ${skinCosts[index]}"
                        },
                        when {
                            skinEquipped == index -> Color(0xFF6CE8A8)
                            owned || fans >= skinCosts[index] -> Color(0xFFFFD25A)
                            else -> Color(0xFF8A7FB8)
                        },
                        Modifier.fillMaxWidth()
                    ) { buyOrEquipSkin(index) }
                }
                Spacer(Modifier.height(12.dp))
                Text("동료 뽑기 (인간 6 · 도깨비 2 · UR 양쪽 각 1명)",
                    color = Color(0xFFFF9EC7), fontSize = 13.sp, fontWeight = FontWeight.Bold)
                Text("UR 2% · 전설 5% · 영웅 10% · 희귀 28% · 일반 55% · 중복은 레벨 +1 (최대 10)\n보유 ${gachaLevels.count { it > 0 }}/8명 · 패시브는 바로 적용돼 (도감에서 확인)",
                    color = Color(0xFFE6DEFF), fontSize = 12.sp, textAlign = TextAlign.Center)
                Spacer(Modifier.height(8.dp))
                ActionButton(
                    if (fans >= 800) "🎲 동료 뽑기 1회 · 팬심 800" else "🎲 동료 뽑기 팬심 $fans/800 (무대에서 모아)",
                    if (fans >= 800) Color(0xFFB48CFF) else Color(0xFF8A7FB8),
                    Modifier.fillMaxWidth()
                ) { drawGacha() }
                if (lastGacha.isNotEmpty()) {
                    Spacer(Modifier.height(6.dp))
                    Text(lastGacha, color = Color(0xFFFFD25A), fontSize = 13.sp, textAlign = TextAlign.Center)
                }
            }
        }

        if (tab == "도감") {
            InfoPanel("도감", { tab = "공연" }, notice) {
                // 보유한 멤버만 보여준다. 총 동료 수·획득 방식은 아직 확정이 아니라 숫자로 박지 않는다.
                // 설정: 주인공은 도깨비왕의 아들, 시작 동료 3명은 인간 세계에서 만난 인간 친구(울림 각성).
                // 스토리 합류 동료는 도깨비로 간다. 첫 합류 뭉치는 아래 카드로 실제 상태를 보여준다.
                listOf(
                    CompanionInfo("도연", heroLevel, "도깨비 · 왕자 · 진화 ${evolutionStage}단계 $evolutionTitle", "무대 센터 · 울림파 공격", "울림 폭발 · 게이지 100%에서 직접 발동 (진화 보너스 +${(evolutionStage - 1) * 15}%)"),
                    CompanionInfo("보라", purpleLevel, "인간 · 울림 각성", "메인 댄서 · 근접 연타", "별빛 스텝 · 4라운드마다 연타 피해 +40%"),
                    CompanionInfo("초록", mintLevel, "인간 · 울림 각성", "음향·서브 보컬 · 원거리 견제", "공명 튜닝 · 4라운드마다 울림 게이지 +12%"),
                    CompanionInfo("하랑", pinkLevel, "인간 · 울림 각성", "응원·팬심 · 힐·버프", "하트 응원 · 4라운드마다 아군 체력 2% 회복")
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
                // 뭉치 카드: 합류 전에는 조건만, 합류 후에는 실제 효과를 보여준다.
                // 이름만 있는 준비 중 문구를 두지 않는다 (표기=실제 데이터).
                Column(
                    Modifier.fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(if (mungchiJoined) Color(0xFF37235F) else Color(0xFF241447))
                        .padding(horizontal = 14.dp, vertical = 10.dp)
                ) {
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(if (mungchiJoined) "뭉치" else "???",
                            color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                        Text(if (mungchiJoined) "합류 완료" else "미합류",
                            color = Color(0xFFC8BEFF), fontSize = 13.sp)
                    }
                    if (mungchiJoined) {
                        Text("도깨비 · 소꿉친구 · 탱커", color = Color(0xFFE6DEFF), fontSize = 13.sp)
                        Text("스킬: 뭉치 방패 · 적 반격 피해 -15% (항상 적용)",
                            color = Color(0xFFFF9EC7), fontSize = 13.sp)
                    } else {
                        Text("도깨비 시장 어딘가에서 걱정하며 지켜보는 소꿉친구",
                            color = Color(0xFFE6DEFF), fontSize = 13.sp)
                        Text("합류 조건: 궁궐 던전 1단계 클리어",
                            color = Color(0xFFFF9EC7), fontSize = 13.sp)
                    }
                }
                // 떡 장수 카드: 뭉치와 같은 규칙(합류 전 ???·실루엣, 합류 후 실제 효과).
                Spacer(Modifier.height(6.dp))
                Row(
                    Modifier.fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(if (tteokJoined) Color(0xFF37235F) else Color(0xFF241447))
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    tteokPortrait?.let { portrait ->
                        Image(
                            bitmap = portrait,
                            contentDescription = if (tteokJoined) "떡 장수 도깨비" else "미합류 동료 실루엣",
                            modifier = Modifier.size(width = 52.dp, height = 72.dp),
                            contentScale = ContentScale.Fit,
                            colorFilter = if (tteokJoined) null
                                else ColorFilter.tint(Color.Black, BlendMode.SrcIn)
                        )
                        Spacer(Modifier.width(12.dp))
                    }
                    Column(Modifier.weight(1f)) {
                        Row(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(if (tteokJoined) "떡 장수 도깨비" else "???",
                                color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                            Text(if (tteokJoined) "합류 완료" else "미합류",
                                color = Color(0xFFC8BEFF), fontSize = 13.sp)
                        }
                        if (tteokJoined) {
                            Text("도깨비 · 시장 상인 · 보급 서포터", color = Color(0xFFE6DEFF), fontSize = 13.sp)
                            Text("스킬: 꿀떡 보급 · 방 클리어 재료 +1 (항상 적용)",
                                color = Color(0xFFFF9EC7), fontSize = 13.sp)
                        } else {
                            Text("도깨비 시장에서 왕자 편을 들어주는 어른 상인",
                                color = Color(0xFFE6DEFF), fontSize = 13.sp)
                            Text("합류 조건: 궁궐 던전 2단계 클리어",
                                color = Color(0xFFFF9EC7), fontSize = 13.sp)
                        }
                    }
                }
                // 처녀귀신 카드: 떡 장수와 같은 규칙(합류 전 ???·실루엣, 합류 후 실제 효과).
                Spacer(Modifier.height(6.dp))
                Row(
                    Modifier.fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(if (ghostJoined) Color(0xFF37235F) else Color(0xFF241447))
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    ghostPortrait?.let { portrait ->
                        Image(
                            bitmap = portrait,
                            contentDescription = if (ghostJoined) "수줍은 처녀귀신" else "미합류 동료 실루엣",
                            modifier = Modifier.size(width = 52.dp, height = 72.dp),
                            contentScale = ContentScale.Fit,
                            colorFilter = if (ghostJoined) null
                                else ColorFilter.tint(Color.Black, BlendMode.SrcIn)
                        )
                        Spacer(Modifier.width(12.dp))
                    }
                    Column(Modifier.weight(1f)) {
                        Row(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(if (ghostJoined) "수줍은 처녀귀신" else "???",
                                color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                            Text(if (ghostJoined) "합류 완료" else "미합류",
                                color = Color(0xFFC8BEFF), fontSize = 13.sp)
                        }
                        if (ghostJoined) {
                            Text("귀신 · 발라드 보컬 · 게이지 서포터", color = Color(0xFFE6DEFF), fontSize = 13.sp)
                            Text("스킬: 한 맺힌 가락 · 방 클리어 울림 게이지 +10% (항상 적용)",
                                color = Color(0xFFFF9EC7), fontSize = 13.sp)
                        } else {
                            Text("금지령 때문에 숨어서 노래하던 귀신 마을 주민",
                                color = Color(0xFFE6DEFF), fontSize = 13.sp)
                            Text("합류 조건: 궁궐 던전 3단계 클리어",
                                color = Color(0xFFFF9EC7), fontSize = 13.sp)
                        }
                    }
                }
                // 저승사자 카드: 처녀귀신과 같은 규칙(합류 전 ???·실루엣, 합류 후 실제 효과).
                Spacer(Modifier.height(6.dp))
                Row(
                    Modifier.fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(if (reaperJoined) Color(0xFF37235F) else Color(0xFF241447))
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    reaperPortrait?.let { portrait ->
                        Image(
                            bitmap = portrait,
                            contentDescription = if (reaperJoined) "갓 쓴 저승사자" else "미합류 동료 실루엣",
                            modifier = Modifier.size(width = 52.dp, height = 72.dp),
                            contentScale = ContentScale.Fit,
                            colorFilter = if (reaperJoined) null
                                else ColorFilter.tint(Color.Black, BlendMode.SrcIn)
                        )
                        Spacer(Modifier.width(12.dp))
                    }
                    Column(Modifier.weight(1f)) {
                        Row(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(if (reaperJoined) "갓 쓴 저승사자" else "???",
                                color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                            Text(if (reaperJoined) "합류 완료" else "미합류",
                                color = Color(0xFFC8BEFF), fontSize = 13.sp)
                        }
                        if (reaperJoined) {
                            Text("저승사자 · 무표정 댄서 · 처형 딜러", color = Color(0xFFE6DEFF), fontSize = 13.sp)
                            Text("스킬: 명부 선고 · 체력 30% 이하 적 자동전투 데미지 +20% (항상 적용)",
                                color = Color(0xFFFF9EC7), fontSize = 13.sp)
                        } else {
                            Text("왕의 명으로 주인공을 감시하다 무대에 마음이 흔들린 저승사자",
                                color = Color(0xFFE6DEFF), fontSize = 13.sp)
                            Text("합류 조건: 궁궐 던전 4단계 클리어",
                                color = Color(0xFFFF9EC7), fontSize = 13.sp)
                        }
                    }
                }
                // 구미호 카드: 저승사자와 같은 규칙(합류 전 ???·실루엣, 합류 후 실제 효과).
                Spacer(Modifier.height(6.dp))
                Row(
                    Modifier.fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(if (gumihoJoined) Color(0xFF37235F) else Color(0xFF241447))
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    gumihoPortrait?.let { portrait ->
                        Image(
                            bitmap = portrait,
                            contentDescription = if (gumihoJoined) "아기 구미호" else "미합류 동료 실루엣",
                            modifier = Modifier.size(width = 52.dp, height = 72.dp),
                            contentScale = ContentScale.Fit,
                            colorFilter = if (gumihoJoined) null
                                else ColorFilter.tint(Color.Black, BlendMode.SrcIn)
                        )
                        Spacer(Modifier.width(12.dp))
                    }
                    Column(Modifier.weight(1f)) {
                        Row(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(if (gumihoJoined) "아기 구미호" else "???",
                                color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                            Text(if (gumihoJoined) "합류 완료" else "미합류",
                                color = Color(0xFFC8BEFF), fontSize = 13.sp)
                        }
                        if (gumihoJoined) {
                            Text("구미호 · 애교 담당 · 여우불 딜러", color = Color(0xFFE6DEFF), fontSize = 13.sp)
                            Text("스킬: 여우불 연사 · 자동전투 6턴마다 데미지 +15% (항상 적용)",
                                color = Color(0xFFFF9EC7), fontSize = 13.sp)
                        } else {
                            Text("산신령 숲에서 주인공을 형처럼 따르는 장난꾸러기 구미호",
                                color = Color(0xFFE6DEFF), fontSize = 13.sp)
                            Text("합류 조건: 궁궐 던전 5단계 클리어",
                                color = Color(0xFFFF9EC7), fontSize = 13.sp)
                        }
                    }
                }
                // 장승 카드: 구미호와 같은 규칙(합류 전 ???·실루엣, 합류 후 실제 효과).
                Spacer(Modifier.height(6.dp))
                Row(
                    Modifier.fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(if (jangseungJoined) Color(0xFF37235F) else Color(0xFF241447))
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    jangseungPortrait?.let { portrait ->
                        Image(
                            bitmap = portrait,
                            contentDescription = if (jangseungJoined) "장승 수호자" else "미합류 동료 실루엣",
                            modifier = Modifier.size(width = 52.dp, height = 72.dp),
                            contentScale = ContentScale.Fit,
                            colorFilter = if (jangseungJoined) null
                                else ColorFilter.tint(Color.Black, BlendMode.SrcIn)
                        )
                        Spacer(Modifier.width(12.dp))
                    }
                    Column(Modifier.weight(1f)) {
                        Row(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(if (jangseungJoined) "장승 수호자" else "???",
                                color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                            Text(if (jangseungJoined) "합류 완료" else "미합류",
                                color = Color(0xFFC8BEFF), fontSize = 13.sp)
                        }
                        if (jangseungJoined) {
                            Text("장승 · 무대 수호자 · 초대형 탱커", color = Color(0xFFE6DEFF), fontSize = 13.sp)
                            Text("스킬: 수호의 울림 · 방 클리어 체력 회복 40% (항상 적용)",
                                color = Color(0xFFFF9EC7), fontSize = 13.sp)
                        } else {
                            Text("저승 입구를 지키며 오래전 음악이 있던 시절을 기억하는 장승",
                                color = Color(0xFFE6DEFF), fontSize = 13.sp)
                            Text("합류 조건: 도깨비왕전(던전 6단계) 클리어",
                                color = Color(0xFFFF9EC7), fontSize = 13.sp)
                        }
                    }
                }
                // 단우 카드: 장승과 같은 규칙(합류 전 ???·실루엣, 합류 후 실제 효과).
                Spacer(Modifier.height(6.dp))
                Row(
                    Modifier.fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(if (danwooJoined) Color(0xFF37235F) else Color(0xFF241447))
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    danwooPortrait?.let { portrait ->
                        Image(
                            bitmap = portrait,
                            contentDescription = if (danwooJoined) "호위대장 단우" else "미합류 동료 실루엣",
                            modifier = Modifier.size(width = 52.dp, height = 72.dp),
                            contentScale = ContentScale.Fit,
                            colorFilter = if (danwooJoined) null
                                else ColorFilter.tint(Color.Black, BlendMode.SrcIn)
                        )
                        Spacer(Modifier.width(12.dp))
                    }
                    Column(Modifier.weight(1f)) {
                        Row(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(if (danwooJoined) "호위대장 단우" else "???",
                                color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                            Text(if (danwooJoined) "합류 완료" else "미합류",
                                color = Color(0xFFC8BEFF), fontSize = 13.sp)
                        }
                        if (danwooJoined) {
                            Text("도깨비 · 왕자 호위대장 · 보스전 특화", color = Color(0xFFE6DEFF), fontSize = 13.sp)
                            Text("스킬: 호위의 일격 · 보스방 자동전투 데미지 +15% (항상 적용)",
                                color = Color(0xFFFF9EC7), fontSize = 13.sp)
                        } else {
                            Text("왕자를 걱정해 몰래 쫓아와 지켜보는 호위대장",
                                color = Color(0xFFE6DEFF), fontSize = 13.sp)
                            Text("합류 조건: 도깨비왕전(던전 6단계)으로 출발",
                                color = Color(0xFFFF9EC7), fontSize = 13.sp)
                        }
                    }
                }
                // 뽑기 동료 카드: 미보유는 등급·종족만, 보유는 이름·레벨·실제 패시브를 보여준다.
                Spacer(Modifier.height(6.dp))
                Text("뽑기 동료 ${gachaLevels.count { it > 0 }}/8 · 키우기 탭에서 팬심 800으로 뽑아\n보유 카드 탭 = 무대 대표 게스트로 세우기",
                    color = Color(0xFFFF9EC7), fontSize = 13.sp, fontWeight = FontWeight.Bold)
                gachaNames.forEachIndexed { index, name ->
                    val level = gachaLevels[index]
                    Spacer(Modifier.height(6.dp))
                    Row(
                        Modifier.fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(if (index == effectiveGachaGuest) Color(0xFF5A3A1F) else if (level > 0) Color(0xFF37235F) else Color(0xFF241447))
                            .clickable(enabled = level > 0) {
                                gachaGuest = index
                                notice = "${gachaNames[index]}를 무대 대표 게스트로 세웠어"
                            }
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        // 초상: 보유하면 컬러, 미보유는 검은 실루엣(???와 같은 규칙).
                        gachaPortraits.getOrNull(index)?.let { portrait ->
                            Image(
                                bitmap = portrait,
                                contentDescription = if (level > 0) name else "미보유 동료 실루엣",
                                modifier = Modifier.size(width = 52.dp, height = 72.dp),
                                contentScale = ContentScale.Fit,
                                colorFilter = if (level > 0) null
                                    else ColorFilter.tint(Color.Black, BlendMode.SrcIn)
                            )
                            Spacer(Modifier.width(12.dp))
                        }
                        Column(Modifier.weight(1f)) {
                            Row(
                                Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(if (level > 0) name else "???",
                                    color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                                Text(if (level > 0) "${gachaGrades[index]} · Lv.$level" + if (index == effectiveGachaGuest) " · ★대표" else "" else gachaGrades[index],
                                    color = Color(0xFFC8BEFF), fontSize = 13.sp)
                            }
                            Text("${gachaSpecies[index]} · " + if (level > 0) "패시브: ${gachaEffect(index, level)}" else "아직 만나지 못했어",
                                color = Color(0xFFE6DEFF), fontSize = 13.sp)
                        }
                    }
                }
            }
        }

        if (tab == "시장") {
            Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.55f)).clickable { })
            Column(
                Modifier.align(Alignment.Center).fillMaxWidth().padding(horizontal = 22.dp, vertical = 72.dp)
                    .heightIn(max = 560.dp)
                    .background(Color(0xFF1B1035), RoundedCornerShape(20.dp))
                    .border(2.dp, Color(0xFFFFB450), RoundedCornerShape(20.dp))
                    .verticalScroll(rememberScrollState())
                    .padding(20.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text("도깨비 시장", color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(6.dp))
                Text(notice, color = Color(0xFFFFD25A), fontSize = 13.sp, fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center)
                Spacer(Modifier.height(8.dp))
                Text(
                    "① 공연으로 팬심·버프 → ② 시장에서 던전 → ③ 재료로 강화\n$stageName ${dungeonStage}단계 보상: 방마다 재료 ${1 + dungeonClears + tteokMaterialBonus}~${7 + dungeonClears + tteokMaterialBonus}개 · 팬심 +${30 + dungeonClears * 10 + gachaDungeonFanBonus}\n" +
                        (if (dungeonStage == 6) "7방에는 아버지 도깨비왕이 기다려. 음파 울림을 이기고 인정받아봐\n" else "방을 오를수록 그림자가 커지고, 7방 보스는 음파 울림을 써\n") +
                        "강화한 공격력이 다음 던전과 무대 퀘스트를 쉽게 해줘\n" +
                        "장비 $equipName +$equipTier · 전원 데미지 +${equipTier * 5}% · 최대 체력 +${equipTier * 30}\n" +
                        (if (mungchiJoined) "뭉치 방패 적용 중: 적 반격 피해 -15%\n"
                         else "던전 1단계를 깨면 소꿉친구 뭉치가 합류해\n") +
                        (if (tteokJoined) "꿀떡 보급 적용 중: 방 클리어 재료 +1\n"
                         else if (mungchiJoined) "던전 2단계를 깨면 떡 장수 도깨비가 합류해\n" else "") +
                        (if (ghostJoined) "한 맺힌 가락 적용 중: 방 클리어 게이지 +10%\n"
                         else if (tteokJoined) "던전 3단계를 깨면 수줍은 처녀귀신이 합류해\n" else "") +
                        (if (reaperJoined) "명부 선고 적용 중: 체력 30% 이하 적 처형 +20%\n"
                         else if (ghostJoined) "던전 4단계를 깨면 갓 쓴 저승사자가 합류해\n" else "") +
                        (if (gumihoJoined) "여우불 연사 적용 중: 자동전투 6턴마다 +15%\n"
                         else if (reaperJoined) "던전 5단계를 깨면 아기 구미호가 합류해\n" else "") +
                        (if (danwooJoined) "호위의 일격 적용 중: 보스방 자동전투 +15%\n"
                         else if (gumihoJoined) "심연 궁궐(6단계)로 출발하면 호위대장 단우가 합류해\n" else "") +
                        (if (jangseungJoined) "수호의 울림 적용 중: 방 클리어 체력 회복 40%\n"
                         else if (gumihoJoined) "도깨비왕을 이기면 장승 수호자가 합류해\n" else "") +
                        "지금 팬심 ♥$fans · 응원 버프 ${if (questDone) "+20%" else "없음 (공연 퀘스트 필요)"}",
                    color = Color(0xFFE6DEFF), fontSize = 14.sp, textAlign = TextAlign.Center
                )
                Spacer(Modifier.height(14.dp))
                ActionButton("$stageName ${dungeonStage}단계 출발 (1~7방 · 적 HP ${100 + dungeonClears * 40}%)", Color(0xFF5AC8FF), Modifier.fillMaxWidth()) {
                    // 도깨비왕전 첫 출발 순간 단우가 앞을 막고 합류한다. 연출을
                    // 닫고 출발 버튼을 누르면 그때 전투가 시작된다.
                    if (dungeonStage == 6 && !danwooJoined) {
                        danwooJoined = true
                        showDanwooJoin = true
                    } else {
                        startDungeon()
                    }
                }
                Spacer(Modifier.height(8.dp))
                ActionButton(
                    if (materials >= upgradeCost) "도연 강화 Lv.$heroLevel→${heroLevel + 1} · 재료 ${upgradeCost}개 (+10%)"
                    else "도연 강화 재료 ${materials}/${upgradeCost}개 (던전에서 모아)",
                    if (materials >= upgradeCost) Color(0xFF6CE8A8) else Color(0xFF8A7FB8),
                    Modifier.fillMaxWidth()
                ) { upgradeHero() }
                Spacer(Modifier.height(8.dp))
                ActionButton(
                    when {
                        equipTier >= 10 -> "⚒ $equipName +10 (최대 단계)"
                        materials >= equipCost -> "⚒ 장비 강화 $equipName +$equipTier→+${equipTier + 1} · 재료 ${equipCost}개 (데미지 +5%·체력 +30)"
                        else -> "⚒ 장비 강화 재료 ${materials}/${equipCost}개 (던전에서 모아)"
                    },
                    if (equipTier < 10 && materials >= equipCost) Color(0xFFFFD25A) else Color(0xFF8A7FB8),
                    Modifier.fillMaxWidth()
                ) { upgradeEquipment() }
                Spacer(Modifier.height(8.dp))
                ActionButton("공연으로 돌아가기", Color(0xFFFF5AA0), Modifier.fillMaxWidth()) {
                    tab = "공연"
                }
                Spacer(Modifier.height(8.dp))
                Text(
                    "적도 반격해 · 방을 깨면 체력 ${roomHealPercent}% 회복, 전멸하면 재료는 그대로 시장으로 · 재료 ${materials}개",
                    color = Color(0xFFBEB4DC), fontSize = 12.sp
                )
            }
        }

        if (inBattle) {
          val assets = battleAssets
          if (assets == null) {
            // 시장 미리 로드가 아직 안 끝난 경우. 전투 본문을 그리지 않고
            // 준비 중 화면만 보여준다(로드는 이미 백그라운드에서 진행 중).
            Box(Modifier.fillMaxSize().background(Color(0xFF0D0620)),
                contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        if (battleLoadFailed) "던전 준비에 실패했어" else "던전 준비 중...",
                        color = Color(0xFFE6DEFF), fontSize = 18.sp,
                        fontWeight = FontWeight.Bold
                    )
                    if (battleLoadFailed) {
                        Spacer(Modifier.height(14.dp))
                        ActionButton("다시 준비하기", Color(0xFF5AC8FF), Modifier.width(180.dp)) {
                            battleLoadAttempt += 1
                        }
                        Spacer(Modifier.height(8.dp))
                        ActionButton("시장으로 돌아가기", Color(0xFFFF5AA0), Modifier.width(180.dp)) {
                            inBattle = false
                            tab = "시장"
                        }
                    }
                }
            }
          } else {
            // 기존 전투 본문은 변수명을 그대로 쓰도록 여기서 풀어준다.
            // 본문 들여쓰기는 대규모 diff를 피하려 바꾸지 않았다.
            val battleBg = assets.bg
            val shadowFrames = assets.shadowFrames
            val heroBattle = assets.heroBattle
            val purpleBattle = assets.purpleBattle
            val mintBattle = assets.mintBattle
            val pinkBattle = assets.pinkBattle
            val kingBattle = assets.kingBattle
            // 스토리 동료 전투 스프라이트는 v0.66 4인 고정 대형에서 표시하지
            // 않으므로 여기서 풀지 않는다(에셋 로드 자체는 기존 그대로).
            val heroAtk = assets.heroAtk
            val purpleAtk = assets.purpleAtk
            val mintAtk = assets.mintAtk
            val pinkAtk = assets.pinkAtk
            // 전투 한 화면 재설계(우석 결정 2026-12-20 17:00 세로 통일): 세로형,
            // 파티 총 4명 고정(도연 필수+보라·초록·하랑, 전방2/후방2), 적 3체,
            // 무대 동작과 전투 동작 분리. 합류한 스토리·뽑기 동료는 전투 화면에
            // 전원 표시하지 않는다(정신없음·적 1 대 동료 과다 지적). 그들의
            // 패시브 수치(뭉치 방패·명부 선고 등)는 기존 공식 그대로 적용되고,
            // 화면 표시만 4명으로 제한한다. 편성 선택 UI는 아직 없어 시작
            // 동료 3명이 고정 편성이다.
            // 적 3체는 기존 방 HP 풀(enemyHp)을 3구간으로 나눠 각자 HP바를
            // 보여준다. 앞 적부터 구간이 비어 사라지므로 타격이 어느 적을
            // 깎는지 읽히고, 방 총 HP·보상·반격 공식은 그대로라 밸런스
            // 전제가 바뀌지 않는다. 개별 적 AI·타깃 선택은 아직 없다.
            val enemyMax = enemyMaxHp(room)
            val hitAge = timeSec - hitTime
            val hitFresh = hitAge in 0f..0.28f
            val hitDecay = if (hitFresh) 1f - hitAge / 0.28f else 0f
            val isBoss = room >= 7
            val isKing = room >= 7 && dungeonClears == 5
            val (enemyName, enemyColor, _) = enemyIdentity(room)
            val segBase = enemyMax / 3
            val segRem = enemyMax % 3
            val segMaxes = List(3) { segBase + if (it < segRem) 1 else 0 }
            fun segHp(total: Int, idx: Int): Int {
                var rest = total
                for (i in 0 until idx) rest -= segMaxes[i]
                return rest.coerceIn(0, segMaxes[idx])
            }
            // 구간 2(앞 적)부터 비고 구간 0(뒷줄 오른쪽, 보스 자리)이 마지막까지 남는다.
            val targetSeg = (2 downTo 0).firstOrNull { segHp(enemyHp, it) > 0 } ?: 0
            // 대표 스킬 4개: 기존 구슬 5종(1.2초 공용 쿨다운) 자리를 캐릭터별
            // 대표 스킬로 바꿨다. 각자 쿨다운과 실제 효과가 있고, 자동전투
            // 스킬(별빛 스텝 등)과 별개로 직접 눌러 개입한다.
            val skillColors = listOf(Color(0xFFB79CFF), Color(0xFF6CE8A8), Color(0xFFFF9EC7), Color(0xFFFFB450),
                Color(0xFFFFD25A), Color(0xFFC8BEFF), Color(0xFF8A9CFF), Color(0xFFFF9E5A), Color(0xFF6CE8A8), Color(0xFF5AC8FF))
            val skillDefs = listOf(Triple("도연", "울림 파동", Color(0xFFFFB450))) +
                effectiveParty.map { Triple(partyNames[it], partySkills[it], skillColors[it]) }
            val skillCooldowns = listOf(6f, 9f, 10f, 12f)
            fun castSkill(index: Int) {
                if (victory || defeated || enemyHp <= 0) return
                if (timeSec < skillReadyAt[index]) return
                val memberId = if (index == 0) -1 else effectiveParty[index - 1]
                val isHeal = memberId == 2 || memberId == 8
                val isGauge = memberId == 1 || memberId == 5
                if (isHeal && partyHp >= partyMaxHp) {
                    notice = "아군 체력이 가득해"
                    return
                }
                skillReadyAt = skillReadyAt.mapIndexed { i, v ->
                    if (i == index) timeSec + skillCooldowns[index] else v
                }
                attacker = index
                lastCrit = false
                Sfx.orb()
                skillLabel = "${skillDefs[index].first} · ${skillDefs[index].second}!"
                skillTime = timeSec
                when {
                    index == 0 -> {
                        val dmg = (if (questDone) 360 else 300) * atkPercent / 100 *
                            equipPercent / 100 * gachaAtkPercent / 100
                        lastDamage = dmg; hitTime = timeSec; enemyHp -= dmg
                        battleGauge = minOf(100, battleGauge + 6)
                        notice = "도연 울림 파동! $dmg"
                    }
                    isGauge -> {
                        val dmg = 240 * atkPercent / 100 * gachaAtkPercent / 100
                        lastDamage = dmg; hitTime = timeSec; enemyHp -= dmg
                        battleGauge = minOf(100, battleGauge + 25)
                        notice = "${skillDefs[index].first} ${skillDefs[index].second}! $dmg · 울림 게이지 +25%"
                    }
                    isHeal -> {
                        val heal = partyMaxHp * 8 / 100
                        partyHp = minOf(partyMaxHp, partyHp + heal)
                        battleGauge = minOf(100, battleGauge + 6)
                        notice = "${skillDefs[index].first} ${skillDefs[index].second}! 아군 체력 +$heal"
                    }
                    else -> {
                        val dmg = 520 * atkPercent / 100 * equipPercent / 100 * gachaAtkPercent / 100
                        lastDamage = dmg; hitTime = timeSec; enemyHp -= dmg
                        battleGauge = minOf(100, battleGauge + 8)
                        notice = "${skillDefs[index].first} ${skillDefs[index].second}! $dmg"
                    }
                }
            }
            Box(Modifier.fillMaxSize().background(Color(0xFF0D0620))) {
              Image(bitmap = battleBg, contentDescription = null,
                    modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop,
                    colorFilter = ColorFilter.tint(stageColor.copy(alpha = 0.30f), BlendMode.SrcAtop))
              // 세로 화면 안전 영역(상태·내비게이션 바) 안쪽에서만 배치한다.
              BoxWithConstraints(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.systemBars)) {
                val screenW = maxWidth.value
                val screenH = maxHeight.value
                fun xAt(f: Float) = (screenW * f).toInt()
                fun yAt(f: Float) = (screenH * f).toInt()
                // 상단 바: 단계·방 진행, 응원 버프, 나가기·효과음
                Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Pill("$stageName ${dungeonStage}단계 $room/7방")
                        Spacer(Modifier.width(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            for (i in 1..7) {
                                Box(Modifier.size(8.dp).clip(RoundedCornerShape(50))
                                    .background(if (i <= room) Color(0xFFFF5AA0) else Color(0xFF5A4A85)))
                            }
                        }
                        if (questDone) {
                            Spacer(Modifier.width(8.dp))
                            Text("버프 +20%", color = Color(0xFFFFD25A), fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.background(Color(0xFF140A32), RoundedCornerShape(12.dp))
                                    .padding(horizontal = 10.dp, vertical = 4.dp))
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        // 승리 포즈 중 나가면 다음 방·단계 개방 처리가 취소돼 보스를 깨도 단계가 안 오른다.
                        Text("나가기", color = Color(0xFFE6DEFF), fontSize = 13.sp, fontWeight = FontWeight.Bold,
                            modifier = Modifier.clip(RoundedCornerShape(12.dp))
                                .background(Color(0xFF1B1035))
                                .clickable(enabled = !victory) {
                                    inBattle = false; tab = "시장"; victory = false
                                    victoryProgress = 0f; roomFade = 0f; bossSonic = false; defeated = false
                                    if (enemyHp <= 0) enemyHp = enemyMaxHp(room)
                                }
                                .padding(horizontal = 12.dp, vertical = 6.dp))
                        Spacer(Modifier.width(8.dp))
                        SoundToggle(soundOn) { toggleSound() }
                    }
                }
                // 파티 4명: 후방(초록·하랑) 먼저, 전방(보라·도연) 나중에 그려 원근을 만든다.
                // 전투 스프라이트·공격 프레임만 쓰고 무대 춤 프레임은 전투에 가져오지 않는다.
                // 승리 포즈도 전투 스프라이트 그대로 제자리 환호만 한다(동작 분리).
                // 세로 배치(battle_4party_portrait_v1 기준): 적은 위, 파티는 아래.
                // 후방(초록·하랑)은 위쪽 좌우, 전방(보라·도연)은 아래쪽 좌우.
                // 크기는 너비 비율, 높이는 높이 비율로 잡아 기기 비율이 달라도 유지된다.
                val partyBitmaps = listOf(purpleBattle, mintBattle, pinkBattle, assets.mungchiBattle,
                    assets.tteokBattle, assets.ghostBattle, assets.reaperBattle, assets.gumihoBattle,
                    assets.jangseungBattle, assets.danwooBattle)
                // 옛 공격 영상 프레임은 웃는 춤 자세라 쓰지 않는다. 새 전투 자세
                // 스프라이트로 돌진(위쪽 적 방향)만 얹어 표정·자세 일관성을 지킨다.
                BattleUnit(partyBitmaps[effectiveParty[1]], listOf(partyBitmaps[effectiveParty[1]], partyBitmaps[effectiveParty[1]]),
                    partyBitmaps[effectiveParty[1]], victoryProgress,
                    xAt(0.03f), yAt(0.335f), xAt(0.40f), attacker == 2, timeSec, 2.1f, hitAge, timeSec - enemyHitTime)
                BattleUnit(partyBitmaps[effectiveParty[2]], listOf(partyBitmaps[effectiveParty[2]], partyBitmaps[effectiveParty[2]]),
                    partyBitmaps[effectiveParty[2]], victoryProgress,
                    xAt(0.60f), yAt(0.335f), xAt(0.40f), attacker == 3, timeSec, 4.2f, hitAge, timeSec - enemyHitTime)
                BattleUnit(partyBitmaps[effectiveParty[0]], listOf(partyBitmaps[effectiveParty[0]], partyBitmaps[effectiveParty[0]]),
                    partyBitmaps[effectiveParty[0]], victoryProgress,
                    xAt(0.06f), yAt(0.19f), xAt(0.46f), attacker == 1, timeSec, 0f, hitAge, timeSec - enemyHitTime)
                BattleUnit(heroBattle, listOf(heroBattle, heroBattle), heroBattle, victoryProgress,
                    xAt(0.52f), yAt(0.18f), xAt(0.50f), attacker == 0, timeSec, 1f, hitAge, timeSec - enemyHitTime)
                listOf(
                    Triple("${partyNames[effectiveParty[1]]} · 후방", 0.045f, 0.335f + 0.40f * screenW / screenH),
                    Triple("${partyNames[effectiveParty[2]]} · 후방", 0.615f, 0.335f + 0.40f * screenW / screenH),
                    Triple("${partyNames[effectiveParty[0]]} · 전방", 0.075f, 0.19f + 0.46f * screenW / screenH),
                    Triple("도연 · 전방", 0.555f, 0.18f + 0.50f * screenW / screenH)
                ).forEach { (label, xf, topF) ->
                    Text(label, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold,
                        maxLines = 1, softWrap = false,
                        modifier = Modifier.align(Alignment.BottomStart)
                            .offset(x = xAt(xf).dp, y = (-yAt(topF) - 2).dp)
                            .background(Color(0xFF140A32), RoundedCornerShape(8.dp))
                            .padding(horizontal = 7.dp, vertical = 2.dp))
                }
                // 적 3체: 뒷줄 2체 먼저, 앞 적 나중에. 구간 HP가 0이면 사라진다.
                // 뒷줄 좌우 2체(구간1 왼쪽, 구간0=보스 자리 오른쪽), 앞 적(구간2) 중앙.
                val enemySlots = listOf(
                    Triple(0.04f, 0.63f, 0.38f) to 0,
                    Triple(0.52f, 0.63f, 0.38f) to 1,
                    Triple(0.27f, 0.515f, 0.46f) to 2
                )
                val slotTints = listOf(enemyColor, Color(0xFF5AC8FF), Color(0xFF8A6CFF))
                for ((pos, segIdx) in enemySlots) {
                    val hp = segHp(enemyHp, segIdx)
                    if (hp > 0) {
                        val isBossSlot = isBoss && segIdx == 0
                        val eSize = (screenW * pos.third * (if (isBossSlot) 1.05f else 1f)).toInt()
                        val eWidth = eSize * 104 / 100
                        val segMax = segMaxes[segIdx]
                        Column(Modifier.align(Alignment.BottomEnd)
                            .padding(bottom = yAt(pos.second).dp, end = xAt(pos.first).dp)
                            .graphicsLayer { alpha = 1f - victoryProgress },
                            horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                if (isBossSlot) enemyName else if (isBoss) "그림자 호위" else enemyName,
                                color = if (isBossSlot) Color(0xFFFFD25A) else slotTints[segIdx],
                                fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false,
                                modifier = Modifier.background(
                                    if (isBossSlot) Color(0xFF4A0E2E) else Color(0xFF140A32),
                                    RoundedCornerShape(9.dp))
                                    .padding(horizontal = 8.dp, vertical = 3.dp))
                            Box(Modifier.width((eWidth * 0.72f).toInt().dp).height(10.dp)
                                .clip(RoundedCornerShape(5.dp)).background(Color(0xFF3A2A55))) {
                                Box(Modifier.fillMaxWidth(
                                    (segHp(ghostHp.toInt(), segIdx).toFloat() / segMax).coerceIn(0f, 1f))
                                    .height(10.dp).background(Color(0xFFFFE27A)))
                                Box(Modifier.fillMaxWidth(hp.toFloat() / segMax).height(10.dp)
                                    .background(if (hp * 10 <= segMax * 3) Color(0xFFFF4040) else Color(0xFFFF5AA0)))
                            }
                            Box(contentAlignment = Alignment.BottomCenter) {
                                val auraPulse = 0.5f + 0.5f * sin(timeSec * 3.2f + segIdx)
                                Box(Modifier.align(Alignment.Center).size((eSize - 8).dp)
                                    .graphicsLayer {
                                        scaleX = 0.92f + auraPulse * 0.10f
                                        scaleY = scaleX
                                        alpha = (if (isBossSlot) 0.10f else 0.05f) +
                                            auraPulse * (if (isBossSlot) 0.08f else 0.04f)
                                    }
                                    .clip(RoundedCornerShape(50)).background(slotTints[segIdx])
                                    .border(2.dp, slotTints[segIdx].copy(alpha = 0.55f), RoundedCornerShape(50)))
                                if (isBossSlot && bossSonic) {
                                    val sonicAge = (timeSec - bossSonicTime).coerceIn(0f, 0.9f)
                                    for (ring in 0..2) {
                                        val ringAge = (sonicAge - ring * 0.18f).coerceIn(0f, 0.72f)
                                        if (sonicAge >= ring * 0.18f) {
                                            Box(Modifier.align(Alignment.Center).size(110.dp)
                                                .graphicsLayer {
                                                    val s = 0.55f + ringAge * 1.15f
                                                    scaleX = s; scaleY = s
                                                    alpha = (1f - ringAge / 0.72f).coerceIn(0f, 1f) * 0.75f
                                                }
                                                .border(3.dp, Color(0xFFB79CFF), RoundedCornerShape(50)))
                                        }
                                    }
                                }
                                Box(Modifier.width((eWidth - 38).dp).height(12.dp)
                                    .clip(RoundedCornerShape(50))
                                    .background(Color.Black.copy(alpha = 0.42f -
                                        (if (segIdx == targetSeg) hitDecay else 0f) * 0.1f)))
                                val slotHitDecay = if (segIdx == targetSeg) hitDecay else 0f
                                val idlePos = ((timeSec + segIdx * 0.7f) % 3f) / 3f * shadowFrames.size
                                val idleFrame = idlePos.toInt().coerceIn(0, shadowFrames.size - 1)
                                val idlePrev = (idleFrame + shadowFrames.size - 1) % shadowFrames.size
                                val idleFade = ((idlePos % 1f) / 0.25f).coerceIn(0f, 1f)
                                val enemyHitFilter = if (segIdx == targetSeg && hitFresh) ColorFilter.tint(
                                    Color.White.copy(alpha = hitDecay * 0.35f), BlendMode.SrcAtop
                                ) else if (isKing && segIdx == 0) null
                                else ColorFilter.tint(slotTints[segIdx].copy(alpha = 0.16f), BlendMode.SrcAtop)
                                if (isKing && segIdx == 0) {
                                    val kingBreath = 1f + 0.012f * sin(timeSec * 2.1f)
                                    Image(bitmap = kingBattle, contentDescription = enemyName,
                                        modifier = Modifier.height(eSize.dp).width(eWidth.dp).padding(bottom = 5.dp)
                                            .graphicsLayer {
                                                transformOrigin = TransformOrigin(0.5f, 1f)
                                                translationY = -slotHitDecay * 5f
                                                translationX = sin(hitAge * 70f) * 7f * slotHitDecay + slotHitDecay * 10f
                                                scaleY = kingBreath * (1f - slotHitDecay * 0.07f)
                                                scaleX = (2f - kingBreath) * (1f + slotHitDecay * 0.05f)
                                            },
                                        colorFilter = enemyHitFilter, contentScale = ContentScale.Fit)
                                } else {
                                    if (idleFade < 1f) {
                                        Image(bitmap = shadowFrames[idlePrev], contentDescription = null,
                                            modifier = Modifier.height(eSize.dp).width(eWidth.dp).padding(bottom = 5.dp)
                                                .graphicsLayer {
                                                    transformOrigin = TransformOrigin(0.5f, 1f)
                                                    translationY = -slotHitDecay * 5f
                                                    translationX = sin(hitAge * 70f) * 7f * slotHitDecay + slotHitDecay * 10f
                                                    scaleY = 1f - slotHitDecay * 0.07f
                                                    scaleX = 1f + slotHitDecay * 0.05f
                                                },
                                            colorFilter = enemyHitFilter, contentScale = ContentScale.Fit)
                                    }
                                    Image(bitmap = shadowFrames[idleFrame],
                                        contentDescription = enemyName,
                                        modifier = Modifier.height(eSize.dp).width(eWidth.dp).padding(bottom = 5.dp)
                                            .graphicsLayer {
                                                transformOrigin = TransformOrigin(0.5f, 1f)
                                                alpha = idleFade
                                                translationY = -slotHitDecay * 5f
                                                translationX = sin(hitAge * 70f) * 7f * slotHitDecay + slotHitDecay * 10f
                                                scaleY = 1f - slotHitDecay * 0.07f
                                                scaleX = 1f + slotHitDecay * 0.05f
                                            },
                                        colorFilter = enemyHitFilter, contentScale = ContentScale.Fit)
                                }
                            }
                        }
                    }
                }
                // 데미지 팝: 적 진영 쪽에 크게 튀었다가 떠오르며 사라진다.
                if (lastDamage > 0 && !victory && hitAge in 0f..0.8f) {
                    val pop = when {
                        hitAge < 0.12f -> 0.7f + hitAge / 0.12f * 0.55f
                        hitAge < 0.3f -> 1.25f - (hitAge - 0.12f) / 0.18f * 0.25f
                        else -> 1f
                    }
                    val popAlpha = if (hitAge < 0.5f) 1f else 1f - (hitAge - 0.5f) / 0.3f
                    Text(if (lastCrit) "CRITICAL\n$lastDamage" else "$lastDamage",
                        color = if (lastCrit) Color(0xFFFF9E5A) else Color(0xFFFFE27A),
                        fontSize = when {
                            lastCrit -> 30.sp
                            lastDamage >= 1000 -> 32.sp
                            else -> 24.sp
                        },
                        fontWeight = FontWeight.Bold, textAlign = TextAlign.Center,
                        modifier = Modifier.align(Alignment.Center)
                            .offset(y = (-yAt(0.16f)).dp)
                            .graphicsLayer {
                                scaleX = pop; scaleY = pop
                                alpha = popAlpha.coerceIn(0f, 1f)
                                translationY = -hitAge * 46f
                            })
                }
                val enemyHitAge = timeSec - enemyHitTime
                if (lastEnemyDamage > 0 && !victory && enemyHitAge in 0f..0.8f) {
                    Text("-$lastEnemyDamage", color = Color(0xFFFF6B6B), fontSize = 24.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.align(Alignment.Center)
                            .offset(y = yAt(0.10f).dp)
                            .graphicsLayer {
                                alpha = if (enemyHitAge < 0.5f) 1f else 1f - (enemyHitAge - 0.5f) / 0.3f
                                translationY = -enemyHitAge * 40f
                            })
                }
                val skillAge = timeSec - skillTime
                if (skillLabel.isNotEmpty() && !victory && skillAge in 0f..0.9f) {
                    Text(skillLabel, color = Color(0xFF1E0A28), fontSize = 15.sp,
                        fontWeight = FontWeight.Bold, maxLines = 1,
                        modifier = Modifier.align(Alignment.TopCenter)
                            .offset(y = yAt(0.46f).dp)
                            .graphicsLayer {
                                alpha = if (skillAge < 0.6f) 1f else 1f - (skillAge - 0.6f) / 0.3f
                                translationY = -skillAge * 34f
                            }
                            .background(Color(0xFFFF9EC7), RoundedCornerShape(12.dp))
                            .padding(horizontal = 12.dp, vertical = 5.dp))
                }
                if (defeated) {
                    Text("전멸...", color = Color(0xFFFF6B6B), fontSize = 38.sp, fontWeight = FontWeight.Bold,
                        modifier = Modifier.align(Alignment.Center).offset(y = (-yAt(0.10f)).dp))
                }
                if (bossSonic) {
                    Text("♪ 음파 울림! ♪", color = Color(0xFFB79CFF), fontSize = 28.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.align(Alignment.Center)
                            .offset(y = (-yAt(0.24f)).dp)
                            .graphicsLayer { scaleX = 1f + sin(timeSec * 18f) * 0.08f; scaleY = scaleX })
                }
                if (victory) {
                    Column(Modifier.align(Alignment.Center).offset(y = (-yAt(0.30f)).dp)
                        .graphicsLayer { alpha = victoryProgress },
                        horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("✨ 승리! ✨", color = Color(0xFFFFE27A), fontSize = 38.sp, fontWeight = FontWeight.Bold)
                        Text("방망이 재료 +${room + dungeonClears + tteokMaterialBonus} · 팬심 +${30 + dungeonClears * 10 + gachaDungeonFanBonus} · 체력 회복 $roomHealPercent%",
                            color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold,
                            modifier = Modifier.background(Color(0xFF1B1035), RoundedCornerShape(12.dp))
                                .padding(horizontal = 12.dp, vertical = 5.dp))
                    }
                }
                // 하단: 대표 스킬 4개+울림 폭발 한 줄, 그 아래 아군 체력·울림 게이지 바.
                Row(Modifier.align(Alignment.BottomStart)
                    .padding(start = 10.dp, bottom = 84.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    skillDefs.forEachIndexed { index, (who, skill, color) ->
                        val remain = skillReadyAt[index] - timeSec
                        val ready = remain <= 0f && !victory && !defeated && enemyHp > 0
                        Box(Modifier.size(62.dp).clip(RoundedCornerShape(50))
                            .background(if (ready) Color(0xFF1B1035) else Color(0xFF1B1035).copy(alpha = 0.55f))
                            .border(3.dp, if (ready) color else color.copy(alpha = 0.35f), RoundedCornerShape(50))
                            .clickable { castSkill(index) },
                            contentAlignment = Alignment.Center) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(who, color = Color.White, fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                                Text(if (remain > 0f) "${remain.toInt() + 1}초" else skill,
                                    color = if (ready) color else Color(0xFFBEB4DC), fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                            }
                        }
                    }
                }
                Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 8.dp)
                    .background(Color(0xFF140A32).copy(alpha = 0.82f), RoundedCornerShape(12.dp))
                    .padding(horizontal = 10.dp, vertical = 6.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(if (mungchiJoined) "아군 체력 · 뭉치 방패" else "아군 체력",
                            color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                        Spacer(Modifier.width(6.dp))
                        Box(Modifier.weight(1f).height(11.dp).clip(RoundedCornerShape(6.dp))
                            .background(Color(0xFF3A2A55))) {
                            Box(Modifier.fillMaxWidth((partyHp.toFloat() / partyMaxHp).coerceIn(0f, 1f))
                                .height(11.dp)
                                .background(if (partyHp * 10 <= partyMaxHp * 3) Color(0xFFFF4040) else Color(0xFF6CE8A8)))
                        }
                        Spacer(Modifier.width(6.dp))
                        Text("$partyHp/$partyMaxHp", color = Color.White, fontSize = 12.sp, maxLines = 1)
                    }
                    Spacer(Modifier.height(5.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("울림 게이지", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.width(6.dp))
                        Box(Modifier.weight(1f).height(11.dp).clip(RoundedCornerShape(6.dp))
                            .background(Color(0xFF3A2A55))) {
                            Box(Modifier.fillMaxWidth(battleGauge / 100f).height(11.dp)
                                .background(Color(0xFFFF5AA0)))
                        }
                        Spacer(Modifier.width(6.dp))
                        Text("$battleGauge%", color = Color.White, fontSize = 12.sp, maxLines = 1)
                    }
                }
                // 하단 오른쪽: 울림 폭발(게이지 100%에서 직접 발동)
                Box(Modifier.align(Alignment.BottomEnd)
                    .padding(end = 10.dp, bottom = 74.dp)
                    .size(68.dp).clip(RoundedCornerShape(50))
                    .background(if (battleGauge >= 100) Color(0xFF7A1FA2) else Color(0xFF1B1035).copy(alpha = 0.72f))
                    .border(3.dp, if (battleGauge >= 100) Color(0xFFFFD25A) else Color(0xFF5A4A85),
                        RoundedCornerShape(50))
                    .clickable {
                        if (victory || defeated || enemyHp <= 0) {
                            // 승리 포즈·전멸 중에는 게이지를 쓰지 않는다
                        } else if (battleGauge >= 100) {
                            val dmg = 1500 * atkPercent / 100 * burstPercent / 100 *
                                equipPercent / 100 * gachaAtkPercent / 100
                            attacker = 0; lastCrit = false
                            Sfx.burst()
                            battleGauge = 0; lastDamage = dmg; hitTime = timeSec; enemyHp -= dmg
                            notice = "울림 폭발! $dmg"
                        } else notice = "울림 게이지를 100%까지 채워봐"
                    }, contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("울림 폭발", color = Color.White, fontSize = 15.sp,
                            fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                        Text("$battleGauge%", color = Color(0xFFFFD25A), fontSize = 12.sp,
                            fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                    }
                }
                if (roomFade > 0f) {
                    Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = roomFade)))
                }
              }
            }
          }
        }

        // 뭉치 합류 연출: 첫 1단계 클리어 직후에만 전체 화면으로 띄운다.
        // 춤 프레임이 아직 안 풀렸으면 전투 스프라이트로 대신해 빈 화면을 만들지 않는다.
        // 배경 탭으로는 닫히지 않게 클릭을 소비하고, 다음 행동(무대/시장) 버튼으로만 나간다.
        if (showMungchiJoin && !inBattle) {
            val joinBitmap = mungchiDanceFrames.getOrNull(frame) ?: battleAssets?.mungchiBattle
            Box(
                Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.72f))
                    .clickable { },
                contentAlignment = Alignment.Center
            ) {
                Column(
                    Modifier.fillMaxWidth().padding(horizontal = 28.dp, vertical = 24.dp)
                        .heightIn(max = 640.dp).verticalScroll(rememberScrollState())
                        .background(Color(0xFF1B1035), RoundedCornerShape(24.dp))
                        .border(2.dp, Color(0xFFFFD25A), RoundedCornerShape(24.dp))
                        .padding(horizontal = 20.dp, vertical = 18.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text("✨ 새 동료 합류! ✨", color = Color(0xFFFFE27A), fontSize = 26.sp,
                        fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
                    if (joinBitmap != null) {
                        Image(
                            bitmap = joinBitmap,
                            contentDescription = "뭉치",
                            modifier = Modifier.height(210.dp).width(170.dp),
                            contentScale = ContentScale.Fit
                        )
                    }
                    Text("뭉치", color = Color.White, fontSize = 30.sp, fontWeight = FontWeight.Bold)
                    Text("도깨비 · 소꿉친구 · 탱커", color = Color(0xFF9BE8C8), fontSize = 14.sp,
                        fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "\"왕자님 혼자 인간 세계에 가다니... 걱정돼서 쫓아왔어!\"\n" +
                            "무대에서는 서툰 백댄서, 던전에서는 방패 담당이야.\n" +
                            "뭉치 방패: 적 반격 피해 -15% (항상 적용)",
                        color = Color(0xFFE6DEFF), fontSize = 14.sp, textAlign = TextAlign.Center
                    )
                    Spacer(Modifier.height(14.dp))
                    ActionButton("무대에서 같이 춤추기", Color(0xFFFF5AA0), Modifier.fillMaxWidth()) {
                        showMungchiJoin = false
                        tab = "공연"
                        notice = "뭉치가 무대 뒷줄에 섰어! 같이 응원해봐"
                    }
                    Spacer(Modifier.height(8.dp))
                    ActionButton("시장에서 강화하고 2단계 준비", Color(0xFFFFB450), Modifier.fillMaxWidth()) {
                        showMungchiJoin = false
                        tab = "시장"
                        notice = "뭉치 방패 적용 중. 재료로 강화하고 2단계에 도전해봐"
                    }
                }
            }
        }

        // 떡 장수 합류 연출: 첫 2단계 클리어 직후에만 전체 화면으로 띄운다.
        // 뭉치 연출과 같은 규칙(배경 탭으로 안 닫힘, 다음 행동 버튼으로만 나감).
        if (showTteokJoin && !inBattle) {
            Box(
                Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.72f))
                    .clickable { },
                contentAlignment = Alignment.Center
            ) {
                Column(
                    Modifier.fillMaxWidth().padding(horizontal = 28.dp, vertical = 24.dp)
                        .heightIn(max = 640.dp).verticalScroll(rememberScrollState())
                        .background(Color(0xFF1B1035), RoundedCornerShape(24.dp))
                        .border(2.dp, Color(0xFFFFB450), RoundedCornerShape(24.dp))
                        .padding(horizontal = 20.dp, vertical = 18.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text("✨ 새 동료 합류! ✨", color = Color(0xFFFFE27A), fontSize = 26.sp,
                        fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
                    tteokPortrait?.let { portrait ->
                        Image(
                            bitmap = portrait,
                            contentDescription = "떡 장수 도깨비",
                            modifier = Modifier.height(210.dp).width(170.dp),
                            contentScale = ContentScale.Fit
                        )
                    }
                    Text("떡 장수 도깨비", color = Color.White, fontSize = 30.sp, fontWeight = FontWeight.Bold)
                    Text("도깨비 · 시장 상인 · 보급 서포터", color = Color(0xFFFFD9A0), fontSize = 14.sp,
                        fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "\"왕자님 무대, 시장에서도 소문이 자자해요. 떡 먹고 힘내요!\"\n" +
                            "던전 방을 깰 때마다 꿀떡 보급으로 재료를 더 챙겨줘.\n" +
                            "꿀떡 보급: 방 클리어 재료 +1 (항상 적용)",
                        color = Color(0xFFE6DEFF), fontSize = 14.sp, textAlign = TextAlign.Center
                    )
                    Spacer(Modifier.height(14.dp))
                    ActionButton("시장에서 강화하고 3단계 준비", Color(0xFFFFB450), Modifier.fillMaxWidth()) {
                        showTteokJoin = false
                        tab = "시장"
                        notice = "꿀떡 보급 적용 중. 재료로 강화하고 3단계에 도전해봐"
                    }
                    Spacer(Modifier.height(8.dp))
                    ActionButton("무대에서 공연하기", Color(0xFFFF5AA0), Modifier.fillMaxWidth()) {
                        showTteokJoin = false
                        tab = "공연"
                        notice = "떡 장수가 무대 뒤에서 꿀떡을 나눠줘"
                    }
                }
            }
        }

        // 처녀귀신 합류 연출: 첫 3단계 클리어 직후에만 전체 화면으로 띄운다.
        if (showGhostJoin && !inBattle) {
            Box(
                Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.72f))
                    .clickable { },
                contentAlignment = Alignment.Center
            ) {
                Column(
                    Modifier.fillMaxWidth().padding(horizontal = 28.dp, vertical = 24.dp)
                        .heightIn(max = 640.dp).verticalScroll(rememberScrollState())
                        .background(Color(0xFF1B1035), RoundedCornerShape(24.dp))
                        .border(2.dp, Color(0xFF5AC8FF), RoundedCornerShape(24.dp))
                        .padding(horizontal = 20.dp, vertical = 18.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text("✨ 새 동료 합류! ✨", color = Color(0xFFFFE27A), fontSize = 26.sp,
                        fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
                    ghostPortrait?.let { portrait ->
                        Image(
                            bitmap = portrait,
                            contentDescription = "수줍은 처녀귀신",
                            modifier = Modifier.height(210.dp).width(170.dp),
                            contentScale = ContentScale.Fit
                        )
                    }
                    Text("수줍은 처녀귀신", color = Color.White, fontSize = 30.sp, fontWeight = FontWeight.Bold)
                    Text("귀신 · 발라드 보컬 · 게이지 서포터", color = Color(0xFFBFE3FF), fontSize = 14.sp,
                        fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "\"저... 노래해도 돼요? 무대 뒤에서 조용히 부를게요...\"\n" +
                            "방을 깰 때마다 한 맺힌 가락이 울림 게이지를 채워줘.\n" +
                            "한 맺힌 가락: 방 클리어 울림 게이지 +10% (항상 적용)",
                        color = Color(0xFFE6DEFF), fontSize = 14.sp, textAlign = TextAlign.Center
                    )
                    Spacer(Modifier.height(14.dp))
                    ActionButton("시장에서 강화하고 4단계 준비", Color(0xFF5AC8FF), Modifier.fillMaxWidth()) {
                        showGhostJoin = false
                        tab = "시장"
                        notice = "한 맺힌 가락 적용 중. 재료로 강화하고 4단계에 도전해봐"
                    }
                    Spacer(Modifier.height(8.dp))
                    ActionButton("무대에서 공연하기", Color(0xFFFF5AA0), Modifier.fillMaxWidth()) {
                        showGhostJoin = false
                        tab = "공연"
                        notice = "처녀귀신이 무대 뒤에서 발라드를 불러줘"
                    }
                }
            }
        }

        if (showReaperJoin && !inBattle) {
            Box(
                Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.72f))
                    .clickable { },
                contentAlignment = Alignment.Center
            ) {
                Column(
                    Modifier.fillMaxWidth().padding(horizontal = 28.dp, vertical = 24.dp)
                        .heightIn(max = 640.dp).verticalScroll(rememberScrollState())
                        .background(Color(0xFF1B1035), RoundedCornerShape(24.dp))
                        .border(2.dp, Color(0xFF8A6CFF), RoundedCornerShape(24.dp))
                        .padding(horizontal = 20.dp, vertical = 18.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text("✨ 새 동료 합류! ✨", color = Color(0xFFFFE27A), fontSize = 26.sp,
                        fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
                    reaperPortrait?.let { portrait ->
                        Image(
                            bitmap = portrait,
                            contentDescription = "갓 쓴 저승사자",
                            modifier = Modifier.height(210.dp).width(170.dp),
                            contentScale = ContentScale.Fit
                        )
                    }
                    Text("갓 쓴 저승사자", color = Color.White, fontSize = 30.sp, fontWeight = FontWeight.Bold)
                    Text("저승사자 · 무표정 댄서 · 처형 딜러", color = Color(0xFFD8CCFF), fontSize = 14.sp,
                        fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "\"명부에 네 이름은 없다. ...무대는, 나쁘지 않군.\"\n" +
                            "약해진 적을 명부 선고로 마무리해줘.\n" +
                            "명부 선고: 체력 30% 이하 적 자동전투 데미지 +20% (항상 적용)",
                        color = Color(0xFFE6DEFF), fontSize = 14.sp, textAlign = TextAlign.Center
                    )
                    Spacer(Modifier.height(14.dp))
                    ActionButton("시장에서 강화하고 5단계 준비", Color(0xFF8A6CFF), Modifier.fillMaxWidth()) {
                        showReaperJoin = false
                        tab = "시장"
                        notice = "명부 선고 적용 중. 재료로 강화하고 5단계에 도전해봐"
                    }
                    Spacer(Modifier.height(8.dp))
                    ActionButton("무대에서 공연하기", Color(0xFFFF5AA0), Modifier.fillMaxWidth()) {
                        showReaperJoin = false
                        tab = "공연"
                        notice = "저승사자가 무표정으로 춤을 춰... 의외로 인기야"
                    }
                }
            }
        }

        // 구미호 합류 연출: 첫 5단계 클리어 직후에만 전체 화면으로 띄운다.
        if (showGumihoJoin && !inBattle) {
            Box(
                Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.72f))
                    .clickable { },
                contentAlignment = Alignment.Center
            ) {
                Column(
                    Modifier.fillMaxWidth().padding(horizontal = 28.dp, vertical = 24.dp)
                        .heightIn(max = 640.dp).verticalScroll(rememberScrollState())
                        .background(Color(0xFF1B1035), RoundedCornerShape(24.dp))
                        .border(2.dp, Color(0xFFFF9A3D), RoundedCornerShape(24.dp))
                        .padding(horizontal = 20.dp, vertical = 18.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text("✨ 새 동료 합류! ✨", color = Color(0xFFFFE27A), fontSize = 26.sp,
                        fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
                    gumihoPortrait?.let { portrait ->
                        Image(
                            bitmap = portrait,
                            contentDescription = "아기 구미호",
                            modifier = Modifier.height(210.dp).width(170.dp),
                            contentScale = ContentScale.Fit
                        )
                    }
                    Text("아기 구미호", color = Color.White, fontSize = 30.sp, fontWeight = FontWeight.Bold)
                    Text("구미호 · 애교 담당 · 여우불 딜러", color = Color(0xFFFFC98A), fontSize = 14.sp,
                        fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "\"형아 무대, 나도 같이 설래! 여우불은 덤이야!\"\n" +
                            "자동전투 6턴마다 여우불이 겹쳐 더 세게 때려줘.\n" +
                            "여우불 연사: 자동전투 6턴마다 데미지 +15% (항상 적용)",
                        color = Color(0xFFE6DEFF), fontSize = 14.sp, textAlign = TextAlign.Center
                    )
                    Spacer(Modifier.height(14.dp))
                    ActionButton("시장에서 강화하고 도깨비왕전 준비", Color(0xFFFF9A3D), Modifier.fillMaxWidth()) {
                        showGumihoJoin = false
                        tab = "시장"
                        notice = "여우불 연사 적용 중. 다음은 아버지 도깨비왕이 기다리는 6단계야"
                    }
                    Spacer(Modifier.height(8.dp))
                    ActionButton("무대에서 공연하기", Color(0xFFFF5AA0), Modifier.fillMaxWidth()) {
                        showGumihoJoin = false
                        tab = "공연"
                        notice = "구미호가 꼬리를 흔들며 애교를 부려... 신규 팬이 몰려와"
                    }
                }
            }
        }

        // 장승 합류 연출: 첫 6단계 클리어 직후 엔딩을 닫으면 이어서 뜬다.
        // 엔딩 연출이 이 블록보다 뒤에 그려져 위에 오므로 순서가 보장된다.
        if (showJangseungJoin && !inBattle) {
            Box(
                Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.72f))
                    .clickable { },
                contentAlignment = Alignment.Center
            ) {
                Column(
                    Modifier.fillMaxWidth().padding(horizontal = 28.dp, vertical = 24.dp)
                        .heightIn(max = 640.dp).verticalScroll(rememberScrollState())
                        .background(Color(0xFF1B1035), RoundedCornerShape(24.dp))
                        .border(2.dp, Color(0xFF2EC4A6), RoundedCornerShape(24.dp))
                        .padding(horizontal = 20.dp, vertical = 18.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text("✨ 새 동료 합류! ✨", color = Color(0xFFFFE27A), fontSize = 26.sp,
                        fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
                    jangseungPortrait?.let { portrait ->
                        Image(
                            bitmap = portrait,
                            contentDescription = "장승 수호자",
                            modifier = Modifier.height(210.dp).width(170.dp),
                            contentScale = ContentScale.Fit
                        )
                    }
                    Text("장승 수호자", color = Color.White, fontSize = 30.sp, fontWeight = FontWeight.Bold)
                    Text("장승 · 무대 수호자 · 초대형 탱커", color = Color(0xFF9BE8D8), fontSize = 14.sp,
                        fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "\"오래 기다렸다. 이 무대, 내가 지키마.\"\n" +
                            "금지령이 풀린 합동 무대의 수호자로 합류했어.\n" +
                            "수호의 울림: 방 클리어 체력 회복 40% (항상 적용)",
                        color = Color(0xFFE6DEFF), fontSize = 14.sp, textAlign = TextAlign.Center
                    )
                    Spacer(Modifier.height(14.dp))
                    ActionButton("시장에서 심연 반복 도전 준비", Color(0xFF2EC4A6), Modifier.fillMaxWidth()) {
                        showJangseungJoin = false
                        tab = "시장"
                        notice = "수호의 울림 적용 중. 심연 궁궐 반복 도전이 열려 있어"
                    }
                    Spacer(Modifier.height(8.dp))
                    ActionButton("합동 무대에서 공연하기", Color(0xFFFF5AA0), Modifier.fillMaxWidth()) {
                        showJangseungJoin = false
                        tab = "공연"
                        notice = "장승이 무대 뒤에서 묵직하게 박자를 맞춰... 든든해"
                    }
                }
            }
        }

        // 단우 합류 연출: 도깨비왕전 첫 출발 순간에만. 출발 버튼이 실제 전투로 잇는다.
        if (showDanwooJoin && !inBattle) {
            Box(
                Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.72f))
                    .clickable { },
                contentAlignment = Alignment.Center
            ) {
                Column(
                    Modifier.fillMaxWidth().padding(horizontal = 28.dp, vertical = 24.dp)
                        .heightIn(max = 640.dp).verticalScroll(rememberScrollState())
                        .background(Color(0xFF1B1035), RoundedCornerShape(24.dp))
                        .border(2.dp, Color(0xFF5AC8FF), RoundedCornerShape(24.dp))
                        .padding(horizontal = 20.dp, vertical = 18.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text("✨ 새 동료 합류! ✨", color = Color(0xFFFFE27A), fontSize = 26.sp,
                        fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
                    danwooPortrait?.let { portrait ->
                        Image(
                            bitmap = portrait,
                            contentDescription = "호위대장 단우",
                            modifier = Modifier.height(210.dp).width(170.dp),
                            contentScale = ContentScale.Fit
                        )
                    }
                    Text("호위대장 단우", color = Color.White, fontSize = 30.sp, fontWeight = FontWeight.Bold)
                    Text("도깨비 · 왕자 호위대장 · 보스전 특화", color = Color(0xFF9BD8FF), fontSize = 14.sp,
                        fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "\"왕자님을 데려가려 했는데... 이 무대는 지켜야겠습니다.\"\n" +
                            "걱정돼 쫓아온 호위대장이 도깨비왕전 직전 합류했어.\n" +
                            "호위의 일격: 보스방 자동전투 데미지 +15% (항상 적용)",
                        color = Color(0xFFE6DEFF), fontSize = 14.sp, textAlign = TextAlign.Center
                    )
                    Spacer(Modifier.height(14.dp))
                    ActionButton("단우와 함께 도깨비왕전으로 출발", Color(0xFF5AC8FF), Modifier.fillMaxWidth()) {
                        showDanwooJoin = false
                        startDungeon()
                    }
                    Spacer(Modifier.height(8.dp))
                    ActionButton("시장에서 한 번 더 준비하기", Color(0xFFFFB450), Modifier.fillMaxWidth()) {
                        showDanwooJoin = false
                        tab = "시장"
                        notice = "호위의 일격 적용 중. 준비되면 심연 궁궐로 출발해봐"
                    }
                }
            }
        }

        // 엔딩 연출: 도깨비왕(6단계 보스)을 이긴 순간에만. 인간·도깨비 합동 무대가
        // 이야기의 결말이고, 이후 심연 단계는 반복 도전으로 계속 열린다.
        if (showEnding && !inBattle) {
            Box(
                Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.72f))
                    .clickable { },
                contentAlignment = Alignment.Center
            ) {
                Column(
                    Modifier.fillMaxWidth().padding(horizontal = 28.dp, vertical = 24.dp)
                        .heightIn(max = 640.dp).verticalScroll(rememberScrollState())
                        .background(Color(0xFF1B1035), RoundedCornerShape(24.dp))
                        .border(2.dp, Color(0xFFFFD25A), RoundedCornerShape(24.dp))
                        .padding(horizontal = 20.dp, vertical = 18.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text("👑 금지령 해제 👑", color = Color(0xFFFFE27A), fontSize = 28.sp,
                        fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
                    // 방금 이긴 왕 본인이 엔딩에도 서야 대사가 얼굴과 붙는다.
                    battleAssets?.kingBattle?.let { king ->
                        Image(bitmap = king, contentDescription = "도깨비왕",
                            modifier = Modifier.height(190.dp).width(150.dp),
                            contentScale = ContentScale.Fit)
                    }
                    Spacer(Modifier.height(10.dp))
                    Text(
                        "\"춤과 노래가 이렇게 사람을 모으는구나.\n내가 틀렸다, 아들아.\"\n\n" +
                            "도깨비왕이 인정했어. 도깨비 세계의 음악·춤 금지령이 풀리고,\n" +
                            "인간 동료와 도깨비 동료가 한 무대에 서는 합동 공연이 열렸어!\n\n" +
                            "이야기는 여기까지, 심연 궁궐 반복 도전과 무대 성장은 계속돼.",
                        color = Color(0xFFE6DEFF), fontSize = 15.sp, textAlign = TextAlign.Center
                    )
                    Spacer(Modifier.height(14.dp))
                    ActionButton("합동 무대에서 공연하기", Color(0xFFFF5AA0), Modifier.fillMaxWidth()) {
                        showEnding = false
                        tab = "공연"
                        notice = "인간·도깨비 합동 무대! 팬심을 모아봐"
                    }
                    Spacer(Modifier.height(8.dp))
                    ActionButton("시장에서 심연 반복 도전 준비", Color(0xFFFFB450), Modifier.fillMaxWidth()) {
                        showEnding = false
                        tab = "시장"
                        notice = "심연 궁궐 반복 도전이 열려 있어"
                    }
                }
            }
        }

        // 오프닝 오버레이: 합류·엔딩 연출보다 위에 그려 첫 화면을 막는다.
        // 배경 탭으로는 닫히지 않고, 실제 다음 행동 버튼으로만 나간다.
        if (showIntro && !inBattle) {
            Box(
                Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.72f))
                    .clickable { },
                contentAlignment = Alignment.Center
            ) {
                Column(
                    Modifier.fillMaxWidth().padding(horizontal = 28.dp, vertical = 24.dp)
                        .heightIn(max = 640.dp).verticalScroll(rememberScrollState())
                        .background(Color(0xFF1B1035), RoundedCornerShape(24.dp))
                        .border(2.dp, Color(0xFFFF5AA0), RoundedCornerShape(24.dp))
                        .padding(horizontal = 20.dp, vertical = 18.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text("🎤 도깨비 울림 키우기", color = Color(0xFFFFE27A), fontSize = 26.sp,
                        fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
                    Image(
                        bitmap = heroFrames[frame],
                        contentDescription = "도연",
                        modifier = Modifier.height(190.dp).width(170.dp),
                        contentScale = ContentScale.Fit
                    )
                    Text(
                        "도깨비왕은 도깨비 세계에서 음악과 춤을 금지했어.\n" +
                            "아들 도연은 \"왜 안 되는지\"를 증명하러 인간 세계로 와 무대에 섰어.\n" +
                            "팬심이 모이면 울림이 강해지고, 그 울림으로 던전을 넘어\n" +
                            "아버지에게 인정받는 게 목표야.",
                        color = Color(0xFFE6DEFF), fontSize = 14.sp, textAlign = TextAlign.Center
                    )
                    Spacer(Modifier.height(12.dp))
                    Text(
                        "🎤 무대 응원 → ♥ 팬심\n" +
                            "🧺 도깨비 시장 → ⚔ 던전 출발\n" +
                            "🎁 재료·팬심 보상 → 🐾 강화 → 다시 무대",
                        color = Color(0xFF9BE8C8), fontSize = 15.sp,
                        fontWeight = FontWeight.Bold, textAlign = TextAlign.Center
                    )
                    Spacer(Modifier.height(14.dp))
                    ActionButton("무대에서 응원 시작하기", Color(0xFFFF5AA0), Modifier.fillMaxWidth()) {
                        showIntro = false
                        introSeen = true
                        tab = "공연"
                        notice = "무대를 탭해서 응원해봐! 콤보 50·울림 폭발 1회가 오늘 퀘스트야"
                    }
                    Spacer(Modifier.height(8.dp))
                    ActionButton("시장부터 둘러보기", Color(0xFFFFB450), Modifier.fillMaxWidth()) {
                        showIntro = false
                        introSeen = true
                        tab = "시장"
                        notice = "도깨비 시장에서 준비하고 던전으로 출발해. 공연 퀘스트를 깨면 버프 +20%"
                    }
                }
            }
        }
    }
}

// 동료 공격 프레임 수. 보라/초록/하랑 모두 마젠타 루프 영상에서 추출한
// 16프레임(purple/mint/pink_atk_0..15.b64)을 쓴다.
private const val COMPANION_ATK_FRAMES = 16

// 전투 에셋 묶음. 시장 탭 첫 진입 때 한 번만 디코드해 StageScreen 상태에 캐시한다.
private class BattleAssets(
    val bg: ImageBitmap,
    val shadowFrames: List<ImageBitmap>,
    val heroBattle: ImageBitmap,
    val purpleBattle: ImageBitmap,
    val mintBattle: ImageBitmap,
    val pinkBattle: ImageBitmap,
    val mungchiBattle: ImageBitmap,
    val tteokBattle: ImageBitmap,
    val ghostBattle: ImageBitmap,
    val reaperBattle: ImageBitmap,
    val gumihoBattle: ImageBitmap,
    val jangseungBattle: ImageBitmap,
    val danwooBattle: ImageBitmap,
    val kingBattle: ImageBitmap,
    val mungchiIdle: List<ImageBitmap>,
    val heroAtk: List<ImageBitmap>,
    val purpleAtk: List<ImageBitmap>,
    val mintAtk: List<ImageBitmap>,
    val pinkAtk: List<ImageBitmap>
)

// 메인 스레드에서 부르면 안 된다(88장 디코드). 호출 쪽이 Dispatchers.IO로 감싼다.
private fun loadBattleAssets(context: Context): BattleAssets = BattleAssets(
    bg = GameAssets.loadBitmap(context, "battle_bg.b64"),
    // 적 대기: AI 마젠타 루프 영상(3초)에서 추출한 18프레임, 발 baseline 고정
    shadowFrames = (0..17).map { GameAssets.loadBitmap(context, "shadow_idle_$it.b64") },
    // 전투 전용 3/4 스프라이트: 몸은 우상단 적을 향하고 얼굴은 3/4로 보인다 (뒤통수 아님)
    heroBattle = GameAssets.loadBitmap(context, "hero_battle.b64"),
    purpleBattle = GameAssets.loadBitmap(context, "purple_battle.b64"),
    mintBattle = GameAssets.loadBitmap(context, "mint_battle.b64"),
    pinkBattle = GameAssets.loadBitmap(context, "pink_battle.b64"),
    // 뭉치 전투 스프라이트: 기존 전투 캐릭터를 기준으로 생성한 3/4 방패 자세 (340x460)
    mungchiBattle = GameAssets.loadBitmap(context, "mungchi_battle.b64"),
    // 떡 장수 전투 스프라이트: 초상과 같은 인물로 생성해 마젠타 키잉 (360x480)
    tteokBattle = GameAssets.loadBitmap(context, "tteok_battle.b64"),
    // 처녀귀신 전투 스프라이트: 초상과 같은 인물로 생성해 마젠타 키잉 (360x480)
    ghostBattle = GameAssets.loadBitmap(context, "ghost_battle.b64"),
    // 저승사자 전투 스프라이트: 초상과 같은 인물로 생성해 마젠타 키잉 (360x480)
    reaperBattle = GameAssets.loadBitmap(context, "reaper_battle.b64"),
    // 구미호 전투 스프라이트: 초상과 같은 인물로 생성해 마젠타 키잉 (360x480)
    gumihoBattle = GameAssets.loadBitmap(context, "gumiho_battle.b64"),
    // 장승 수호자 전투 스프라이트: 초상과 같은 인물로 생성해 마젠타 키잉 (360x480)
    jangseungBattle = GameAssets.loadBitmap(context, "jangseung_battle.b64"),
    // 단우 전투 스프라이트: 초상과 같은 인물로 생성해 마젠타 키잉 (360x480)
    danwooBattle = GameAssets.loadBitmap(context, "danwoo_battle.b64"),
    // 도깨비왕 전용 스프라이트: 주인공과 같은 스타일로 생성해 마젠타 키잉 (375x620)
    kingBattle = GameAssets.loadBitmap(context, "king_battle.b64"),
    // 뭉치 대기: 마젠타 루프 영상(3초)에서 추출한 18프레임, 발 baseline 고정.
    // 몸 높이를 정적 스프라이트와 같은 캔버스 92%로 맞춰 크기 점프가 없다.
    mungchiIdle = (0..17).map { GameAssets.loadBitmap(context, "mungchi_idle_$it.b64") },
    // 주인공·동료 공격 모두 마젠타 루프 영상에서 추출한 16프레임이다.
    // 동료 프레임은 몸 높이를 캔버스의 85~89%로 맞춰 전투 스프라이트와
    // 크기 점프가 없게 크롭했다 (extract_companion_atk.py).
    heroAtk = emptyList(), // 옛 웃는 공격 프레임 미사용(v0.70 전투 자세 일관성)
    purpleAtk = emptyList(), // 옛 웃는 공격 프레임 미사용(v0.70 전투 자세 일관성)
    mintAtk = emptyList(), // 옛 웃는 공격 프레임 미사용(v0.70 전투 자세 일관성)
    pinkAtk = emptyList(), // 옛 웃는 공격 프레임 미사용(v0.70 전투 자세 일관성)
)

@Composable
private fun BattleUnit(bitmap: ImageBitmap, atkFrames: List<ImageBitmap>, frontBitmap: ImageBitmap, victoryProgress: Float,
                       xDp: Int, bottomDp: Int, sizeDp: Int,
                       lunging: Boolean, timeSec: Float, phase: Float, hitAge: Float, hurtAge: Float = 99f,
                       idleFrames: List<ImageBitmap> = emptyList()) {
    // 돌진은 타격 순간에 나갔다가 0.45초 안에 제자리로 돌아오는 곡선이다.
    // 예전에는 다음 턴(0.9초)까지 돌진 위치에 고정돼 있어 순간이동처럼 보였다.
    // 그림자도 몸과 같은 양만큼 따라가야 발밑에서 떨어져 보이지 않는다.
    val strike = if (lunging && hitAge in 0f..0.45f) sin(hitAge / 0.45f * 3.1416f) else 0f
    // 공격 포즈 교체: 돌진 초반(0~0.12초)은 준비 포즈, 타격 구간(0.12~0.38초)은 타격 포즈,
    // 그 외에는 대기 스프라이트. 포즈가 바뀌어야 공격이 1장으로 미끄러져 보이지 않는다.
    // 영상 프레임(주인공 16장, 동료도 같은 규칙)이면 공격 턴 0.9초에 걸쳐 순서 재생하고
    // 경계 직후 25%는 이전 프레임과 크로스페이드한다.
    val atkVideo = lunging && atkFrames.size > 2 && hitAge in 0f..0.9f
    // 영상 앞부분 3프레임은 대기 자세라 그대로 틀면 타격 포즈(5~7프레임)가
    // 데미지 팝·적 피격 반응(0~0.28초)보다 늦게 온다. 3프레임부터 시작해
    // 타격 순간이 팝과 겹치게 한다.
    val atkPos = if (atkVideo) 3f + hitAge / 0.9f * (atkFrames.size - 3) else 0f
    val atkIndex = atkPos.toInt().coerceIn(0, atkFrames.lastIndex)
    val atkPrev = (atkIndex + atkFrames.size - 1) % atkFrames.size
    val atkFade = if (atkVideo) ((atkPos % 1f) / 0.25f).coerceIn(0f, 1f) else 1f
    // 대기 영상 프레임(뭉치): 3초 사이클 순서 재생 + 경계 크로스페이드.
    // phase를 오프셋으로 써서 다른 아군 움직임과 박자가 겹치지 않게 한다.
    val idleVideo = !lunging && idleFrames.size > 2
    val idlePos = if (idleVideo) ((timeSec + phase) % 3f) / 3f * idleFrames.size else 0f
    val idleIndex = idlePos.toInt().coerceIn(0, maxOf(idleFrames.lastIndex, 0))
    val idlePrev = if (idleFrames.isEmpty()) 0 else (idleIndex + idleFrames.size - 1) % idleFrames.size
    val idleFade = if (idleVideo) ((idlePos % 1f) / 0.25f).coerceIn(0f, 1f) else 1f
    val pose = when {
        idleVideo -> idleFrames[idleIndex]
        !lunging -> bitmap
        atkVideo -> atkFrames[atkIndex]
        hitAge in 0f..0.12f -> atkFrames[0]
        hitAge in 0.12f..0.38f -> atkFrames[1]
        else -> bitmap
    }
    val strikeX = (strike * 14f).toInt()
    Box(Modifier.fillMaxSize()) {
        // 접지 그림자: 캐릭터가 떠 보이지 않게 발밑에 타원을 깐다
        Box(Modifier.align(Alignment.BottomStart)
            .offset(x = (xDp + strikeX + sizeDp / 8).dp)
            .padding(bottom = (bottomDp - 4).dp)
            .width((sizeDp * 9 / 16).dp).height(13.dp)
            .clip(RoundedCornerShape(50))
            .background(Color.Black.copy(alpha = 0.38f - strike * 0.12f)))
        // 전투 포즈와 정면 승리 포즈를 같은 상자에서 크로스페이드한다. 위치·크기 이동 없음.
        val layers = when {
            victoryProgress > 0f ->
                listOf(pose to 1f - victoryProgress, frontBitmap to victoryProgress)
            atkVideo && atkFade < 1f && atkIndex > 0 ->
                listOf(atkFrames[atkPrev] to 1f, pose to atkFade)
            idleVideo && idleFade < 1f ->
                listOf(idleFrames[idlePrev] to 1f, pose to idleFade)
            else -> listOf(pose to 1f)
        }
        for ((bmp, a) in layers) {
            Image(bitmap = bmp, contentDescription = null,
                modifier = Modifier.align(Alignment.BottomStart)
                    .offset(x = (xDp + strikeX).dp)
                    .padding(bottom = bottomDp.dp)
                    .height(sizeDp.dp).width((sizeDp * 3 / 4).dp)
                    .graphicsLayer {
                        alpha = a
                        // 돌진은 오른쪽 적 진영을 향해 가로로: 오른쪽 + 살짝 위쪽
                        // 승리 포즈에서는 제자리에서 살짝 뛰는 환호만 얹는다.
                        // 대기 영상 프레임이 있으면 호흡이 영상 안에 있어 코드 bob을 끈다
                        translationY = (if (idleVideo) 0f else sin(timeSec * 6.28f + phase) * 4f) - strike * 42f -
                            victoryProgress * kotlin.math.abs(sin(timeSec * 9.42f + phase)) * 10f
                        // 적 반격을 맞은 순간 좌우로 흔들린다(전체 피격이라 네 명 공통)
                        translationX = if (hurtAge in 0f..0.28f) sin(hurtAge * 70f) * 6f * (1f - hurtAge / 0.28f) else 0f
                        scaleX = 1f + strike * 0.05f
                        scaleY = 1f + strike * 0.05f
                    },
                contentScale = ContentScale.Fit)
        }
    }
}

@Composable
private fun Companion(frames: List<ImageBitmap>, align: Alignment, xDp: Int, bottomDp: Int, sizeDp: Int, timeSec: Float, phase: Float) {
    // 동료 춤 영상 프레임(24장/4초)을 순서대로 돌리고 경계에서 크로스페이드한다. (4포즈 에셋이면 핑퐁 분기 유지)
    // 발밑 기준 기울기·눌림·접지 그림자도 같이 줘 그림째 떠다니지 않게 한다.
    // 상자 너비는 높이의 150/178 비율이라 전원 표시 높이=sizeDp 동일.
    // 박자는 주인공 영상 루프(4초)의 절반인 2초 프레이즈에 맞춘다. 예전 1.44초는
    // 주인공이 영상 춤으로 바뀐 뒤 혼자 빨라 군무가 아니라 따로 노는 것처럼 보였다.
    // phase는 초 단위 오프셋(보라 0 / 초록 0.17 / 하랑 0.34 = 영상 0/1/2프레임)이라
    // 셋이 완전히 똑같이 움직이지 않고 살짝 어긋나게 추는 군무가 된다.
    val local = timeSec + phase
    // 점프 포즈(스텝 2, 프레이즈 0.67~1.0초) 한가운데서 hop이 정점이 되게 위상을 맞춘다.
    val hop = 0.5f - 0.5f * cos((local + 0.167f) * 3.1416f) // 주기 2초, 정점은 점프 포즈 한가운데(프레이즈 0.83초)
    // 영상 추출 프레임(보라 24장)은 원본 4초 루프를 순서대로, 4포즈 동료는 핑퐁 2초로 돈다.
    val isVideo = frames.size > 4
    val cycle = if (isVideo) 4f else 2f
    val seq = if (isVideo) IntArray(frames.size) { it } else intArrayOf(0, 1, 2, 3, 2, 1)
    val stepFloat = (local % cycle) / cycle * seq.size
    val step = stepFloat.toInt().coerceIn(0, seq.size - 1)
    val prevStep = (step + seq.size - 1) % seq.size
    val fade = ((stepFloat % 1f) / (if (isVideo) 0.25f else 0.35f)).coerceIn(0f, 1f)
    // graphicsLayer 이동량은 px 단위라 dp로 환산하지 않으면 고밀도 폰에서 움직임이 사라진다.
    val density = LocalDensity.current
    val hopPx = with(density) { 7.dp.toPx() }
    val swayPx = with(density) { 3.dp.toPx() }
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
        // 주인공과 같은 이유로 이전 포즈는 불투명하게 깔고 새 포즈만 페이드인한다.
        // (둘 다 반투명이면 경계 중간에서 몸이 옅어지는 깜빡임이 생긴다)
        val layers = if (fade < 1f) listOf(frames[seq[prevStep]] to 1f, frames[seq[step]] to fade)
                     else listOf(frames[seq[step]] to 1f)
        for ((bmp, a) in layers) {
            Image(
                bitmap = bmp,
                contentDescription = null,
                modifier = Modifier
                    .align(align)
                    .offset(x = xDp.dp)
                    .padding(bottom = bottomDp.dp)
                    .height(sizeDp.dp)
                    .width(boxW.dp)
                    .graphicsLayer {
                        transformOrigin = TransformOrigin(0.5f, 1f)
                        // 영상 프레임은 점프·스텝이 이미 들어 있어 코드 흔들림을 겹치지 않는다(둥실 방지).
                        if (!isVideo) {
                            translationY = -hop * hopPx
                            translationX = sin(local * 1.5708f) * swayPx // 주기 4초 = 주인공 루프와 같은 흔들림
                            rotationZ = sin(local * 1.5708f) * 3f
                            scaleY = 1f - (1f - hop) * 0.03f
                            scaleX = 1f + (1f - hop) * 0.018f
                        }
                        alpha = a
                    },
                contentScale = ContentScale.Fit
            )
        }
    }
}

@Composable
private fun androidx.compose.foundation.layout.BoxScope.InfoPanel(
    title: String, onClose: () -> Unit, notice: String = "", content: @Composable () -> Unit
) {
    // 뒤 무대·HUD가 패널 글자와 겹쳐 보이지 않게 어둡게 가리고 클릭도 막는다.
    Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.55f)).clickable { })
    Column(
        Modifier.align(Alignment.Center).fillMaxWidth().padding(horizontal = 22.dp, vertical = 72.dp)
            .heightIn(max = 560.dp)
            .background(Color(0xFF1B1035), RoundedCornerShape(20.dp))
            .border(2.dp, Color(0xFF966EFF), RoundedCornerShape(20.dp))
            .verticalScroll(rememberScrollState())
            .padding(20.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(title, color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.Bold)
        if (notice.isNotEmpty()) {
            Spacer(Modifier.height(6.dp))
            Text(notice, color = Color(0xFFFFD25A), fontSize = 13.sp, fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center)
        }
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
        fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false,
        modifier = Modifier.background(Color(0xFF140A32), RoundedCornerShape(18.dp))
            .clickable { onToggle() }
            .padding(horizontal = 12.dp, vertical = 8.dp)
    )
}

@Composable
private fun Pill(text: String) {
    Text(
        text, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis,
        modifier = Modifier.background(Color(0xFF140A32), RoundedCornerShape(18.dp))
            .padding(horizontal = 16.dp, vertical = 8.dp)
    )
}

@Composable
private fun ActionButton(label: String, color: Color, modifier: Modifier, onClick: () -> Unit) {
    Text(
        label, color = Color(0xFF1E0A28), fontSize = 14.sp, fontWeight = FontWeight.Bold,
        textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis,
        modifier = modifier.clip(RoundedCornerShape(14.dp)).background(color)
            .clickable { onClick() }.padding(horizontal = 4.dp, vertical = 6.dp)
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
private fun MemberCard(name: String, level: Int, modifier: Modifier, portrait: ImageBitmap? = null,
                       levelText: String = "Lv.$level") {
    Column(
        modifier.clip(RoundedCornerShape(12.dp)).background(Color(0xFF37235F))
            .border(1.5.dp, Color(0xFF966EFF), RoundedCornerShape(12.dp))
            .padding(vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        if (portrait != null) {
            Image(bitmap = portrait, contentDescription = name,
                modifier = Modifier.size(27.dp).clip(RoundedCornerShape(50))
                    .background(Color(0xFF241447)),
                contentScale = ContentScale.Crop, alignment = Alignment.TopCenter)
        }
        Text(name, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1)
        Text(levelText, color = Color(0xFFC8BEFF), fontSize = 10.sp, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(horizontal = 2.dp))
    }
}

@Composable
private fun MemberIcon(name: String, level: Int, portrait: ImageBitmap, modifier: Modifier) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Image(bitmap = portrait, contentDescription = name,
            modifier = Modifier.size(46.dp).clip(RoundedCornerShape(50))
                .border(1.5.dp, Color(0xFF966EFF), RoundedCornerShape(50))
                .background(Color(0xFF241447)),
            contentScale = ContentScale.Crop, alignment = Alignment.TopCenter)
        Text("$name Lv.$level", color = Color(0xFFE6DEFF), fontSize = 11.sp, maxLines = 1,
            overflow = TextOverflow.Ellipsis)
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
