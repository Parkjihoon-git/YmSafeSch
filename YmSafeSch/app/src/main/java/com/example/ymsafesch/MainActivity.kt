package com.example.ymsafesch

import android.app.TimePickerDialog
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import androidx.compose.foundation.shape.RoundedCornerShape
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.YearMonth
import java.time.format.DateTimeFormatter

private val RED = Color(0xFFD32F2F)
private val BLUE = Color(0xFF1565C0)
private val ORANGE = Color(0xFFEF6C00)  // 휴일화 표시
private val GREEN = Color(0xFF2E7D32)   // 근무일화 표시
private const val WEEK = "월화수목금토일"
private const val BIN_LIMIT = 1024   // BIN 파일 크기 경고 기준 (바이트)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val repo = HolidayRepo(this)
        setContent { MaterialTheme { Surface(Modifier.fillMaxSize()) { App(repo) } } }
    }
}

@Composable
fun App(repo: HolidayRepo) {
    var tab by remember { mutableIntStateOf(0) }               // 0 달력, 1 내보내기, 2 설정
    var month by remember { mutableStateOf(YearMonth.now()) }
    var version by remember { mutableIntStateOf(0) }          // 데이터 변경 시 화면 갱신
    var selected by remember { mutableStateOf<LocalDate?>(null) }
    var satOff by remember { mutableStateOf(repo.saturdayOff) }
    var now by remember { mutableStateOf(LocalDateTime.now()) }
    LaunchedEffect(Unit) { while (true) { delay(30_000); now = LocalDateTime.now() } }

    val ovs = remember(version) { repo.overrides() }
    val nowLow = remember(version, satOff, now) { repo.isLowSpeed(now) }   // 지금 저속(30)인지

    Scaffold(
        topBar = {
            // 한 줄 상태 표시
            Row(
                Modifier.fillMaxWidth().background(if (nowLow) Color(0xFFFFF3E0) else Color(0xFFE3F2FD))
                    .statusBarsPadding().padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("YmSafeSch", fontWeight = FontWeight.Bold, fontSize = 18.sp, modifier = Modifier.weight(1f))
                Text(now.format(DateTimeFormatter.ofPattern("M/d HH:mm")) + "  ", fontSize = 13.sp, color = Color.Gray)
                Text("지금 ${if (nowLow) repo.speedLow else repo.speedHigh}km/h", fontWeight = FontWeight.Bold,
                    color = if (nowLow) Color(0xFFE65100) else Color(0xFF1565C0))
            }
        },
        bottomBar = {
            NavigationBar {
                listOf("📅" to "달력", "💾" to "내보내기", "⚙️" to "설정").forEachIndexed { i, (icon, label) ->
                    NavigationBarItem(selected = tab == i, onClick = { tab = i },
                        icon = { Text(icon, fontSize = 20.sp) }, label = { Text(label) })
                }
            }
        },
    ) { pad ->
        Column(Modifier.padding(pad).fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp)) {
            when (tab) {
                0 -> {
                    // 월 이동
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        TextButton({ month = month.minusMonths(1) }) { Text("◀", fontSize = 18.sp) }
                        Text("${month.year}년 ${month.monthValue}월", Modifier.weight(1f).clickable { month = YearMonth.now() },
                            textAlign = TextAlign.Center, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                        TextButton({ month = month.plusMonths(1) }) { Text("▶", fontSize = 18.sp) }
                    }
                    Row {
                        "일월화수목금토".forEach {
                            Text(it.toString(), Modifier.weight(1f), textAlign = TextAlign.Center, fontSize = 13.sp,
                                color = when (it) { '일' -> RED; '토' -> BLUE; else -> Color.Gray })
                        }
                    }
                    val lead = month.atDay(1).dayOfWeek.value % 7
                    val cells: List<LocalDate?> = List(lead) { null } + (1..month.lengthOfMonth()).map { month.atDay(it) }
                    cells.chunked(7).forEach { week ->
                        Row {
                            for (i in 0 until 7) {
                                val d = week.getOrNull(i)
                                Box(Modifier.weight(1f).height(60.dp).clickable(enabled = d != null) { selected = d },
                                    contentAlignment = Alignment.TopCenter) {
                                    if (d != null) DayCell(repo, d, repo.overridesOn(d, ovs), satOff)
                                }
                            }
                        }
                    }
                    Text("날짜를 누르면 그 날의 속도를 바꿀 수 있어요   파랑=종일 고속  주황=저속 시간을 정한 날",
                        fontSize = 12.sp, color = Color.Gray, modifier = Modifier.padding(top = 4.dp))

                    Spacer(Modifier.height(16.dp))
                    Text("이번 달 예외", fontWeight = FontWeight.Bold)
                    OverrideList(ovs.filter { YearMonth.from(it.date) == month }, showMonth = false) {
                        repo.delete(it); version++
                    }
                }
                1 -> ExportCard(repo, month.year)
                else -> {
                    Card(Modifier.fillMaxWidth()) {
                        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text("토요일도 종일 ${repo.speedHigh}km/h로", fontWeight = FontWeight.Bold)
                                Text("끄면 토요일도 평일처럼 운영합니다", fontSize = 12.sp, color = Color.Gray)
                            }
                            Switch(satOff, { satOff = it; repo.saturdayOff = it; version++ })
                        }
                    }
                    Spacer(Modifier.height(16.dp))
                    Text("전체 예외 (${ovs.size}개)", fontWeight = FontWeight.Bold)
                    OverrideList(ovs, showMonth = true) { repo.delete(it); version++ }
                    Spacer(Modifier.height(16.dp))
                    Text("공휴일 데이터: 2026~2049년 (2028년부터 예상치)", fontSize = 12.sp, color = Color.Gray)
                }
            }
        }
    }

    selected?.let { d ->
        DayDialog(repo, d, repo.overridesOn(d, ovs), onChange = { version++ }, onDismiss = { selected = null })
    }
}

@Composable
fun OverrideList(list: List<Override>, showMonth: Boolean, onDelete: (Long) -> Unit) {
    if (list.isEmpty()) {
        Text("없음", color = Color.Gray, fontSize = 13.sp, modifier = Modifier.padding(vertical = 6.dp))
        return
    }
    list.forEach { o ->
        Row(Modifier.fillMaxWidth().padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(if (o.holiday) "고속" else "저속", fontSize = 11.sp, color = Color.White,
                modifier = Modifier.background(if (o.holiday) HIGH_C else LOW_C, CircleShape).padding(horizontal = 6.dp))
            Text((if (showMonth) "  ${o.date.year}.${o.date.monthValue}.${o.date.dayOfMonth}" else "  ${o.date.dayOfMonth}일") +
                if (o.holiday && Exporter.isFullDay(o)) "  종일 고속" else "  ${o.start}~${o.endText}${if (o.holiday) " 고속" else "만 저속"}", fontSize = 14.sp)
            Text("  ${o.memo}", Modifier.weight(1f), fontSize = 13.sp, color = Color.Gray,
                maxLines = 1, overflow = TextOverflow.Ellipsis)
            TextButton({ onDelete(o.id) }) { Text("삭제") }
        }
    }
}

@Composable
fun ExportCard(repo: HolidayRepo, year: Int) {
    val ctx = LocalContext.current
    val minY = 2026; val maxY = 2049
    var from by remember { mutableIntStateOf(year.coerceIn(minY, maxY)) }
    var count by remember { mutableIntStateOf(1) }                 // 몇 년간
    val to = from + count - 1
    var fmt by remember { mutableStateOf("bin") }        // bin(기본), sch, txt, csv
    var sStart by remember { mutableStateOf(repo.schedStart) }
    var sEnd by remember { mutableStateOf(repo.schedEnd) }
    var sLow by remember { mutableIntStateOf(repo.speedLow) }
    var sHigh by remember { mutableIntStateOf(repo.speedHigh) }
    var warnName by remember { mutableStateOf<String?>(null) }   // BIN 크기 경고 중인 파일 이름
    var bytes by remember { mutableStateOf(ByteArray(0)) }

    fun write(uri: android.net.Uri?) {
        uri ?: return
        runCatching { ctx.contentResolver.openOutputStream(uri, "wt")!!.use { it.write(bytes) } }
            .onSuccess { Toast.makeText(ctx, "저장했습니다", Toast.LENGTH_SHORT).show() }
            .onFailure { Toast.makeText(ctx, "저장 실패: ${it.message}", Toast.LENGTH_LONG).show() }
    }
    val saveTxt = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/plain")) { write(it) }
    val saveCsv = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { write(it) }
    val saveBin = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { write(it) }
    fun pick(t: LocalTime, set: (LocalTime) -> Unit) =
        TimePickerDialog(ctx, { _, h, m -> set(LocalTime.of(h, m)) }, t.hour, t.minute, true).show()

    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(12.dp)) {
            Text("파일로 내보내기", fontWeight = FontWeight.Bold, fontSize = 18.sp)
            YearStepper("시작", from, minY, maxY, "년") { from = it; count = count.coerceAtMost(maxY - it + 1) }
            YearStepper("기간", count, 1, maxY - from + 1, "년간") { count = it }
            if (count > 1) Text("$from ~ $to", fontSize = 13.sp, color = Color.Gray)
            Text("형식", fontSize = 13.sp, color = Color.Gray, modifier = Modifier.padding(top = 8.dp))
            Row {
                FilterChip(fmt == "bin", { fmt = "bin" }, { Text("스케줄 BIN") }); Spacer(Modifier.width(6.dp))
                FilterChip(fmt == "sch", { fmt = "sch" }, { Text("TXT") }); Spacer(Modifier.width(6.dp))
                FilterChip(fmt == "txt", { fmt = "txt" }, { Text("표") }); Spacer(Modifier.width(6.dp))
                FilterChip(fmt == "csv", { fmt = "csv" }, { Text("CSV") })
            }
            if (fmt == "sch" || fmt == "bin") SpeedBand(
                sStart, sEnd, sLow, sHigh,
                onTime = { st, en -> sStart = st; sEnd = en; repo.schedStart = st; repo.schedEnd = en },
                onSpeed = { lo, hi -> sLow = lo; sHigh = hi; repo.speedLow = lo; repo.speedHigh = hi },
            )
            Button({
                val ovs = repo.overrides()
                val span = if (from == to) "$from" else "$from-$to"
                when (fmt) {
                    "sch", "bin" -> {
                        val recs = Exporter.scheduleRecords(repo.names, ovs, from, to, sStart, sEnd)
                        if (fmt == "sch") { bytes = Exporter.scheduleText(recs, sLow, sHigh).toByteArray(); saveTxt.launch("schedule_$span.txt") }
                        else {
                            bytes = Exporter.scheduleBin(recs, sLow, sHigh)
                            if (bytes.size > BIN_LIMIT) warnName = "schedule_$span.bin"   // 경고 후 선택
                            else saveBin.launch("schedule_$span.bin")
                        }
                    }
                    "csv" -> { bytes = Exporter.csv(repo.names, ovs, from, to).toByteArray(); saveCsv.launch("공휴일_$span.csv") }
                    else -> { bytes = Exporter.txt(repo.names, ovs, from, to).toByteArray(); saveTxt.launch("공휴일_$span.txt") }
                }
            }, Modifier.fillMaxWidth()) { Text("파일로 저장") }
            warnName?.let { name ->
                AlertDialog(
                    onDismissRequest = { warnName = null },
                    title = { Text("⚠️ 파일 크기 경고", color = RED) },
                    text = { Text("파일 크기가 ${"%,d".format(bytes.size)} 바이트로 ${"%,d".format(BIN_LIMIT)} 바이트를 넘습니다. " +
                        "기기에서 받지 못할 수 있습니다. 연도 범위를 줄이거나 예외를 정리해 보세요.") },
                    confirmButton = { TextButton({ warnName = null; saveBin.launch(name) }) { Text("그래도 저장") } },
                    dismissButton = { TextButton({ warnName = null }) { Text("취소") } },
                )
            }
            Text("공휴일은 0x22·0x23에, 휴일로 지정한 날은 0x24, 평일로 지정한 날은 0x25에 시각과 함께 들어갑니다.",
                fontSize = 12.sp, color = Color.Gray)
        }
    }
}

// ---------- 하루 속도 시간대 (24시간 막대 + 슬라이더 + 빠른 선택) ----------
private val LOW_C = Color(0xFFF57C00)    // 저속
private val HIGH_C = Color(0xFF1E88E5)   // 고속
private fun toMin(t: LocalTime) = if (t == LocalTime.of(23, 59)) 1440 else t.hour * 60 + t.minute
private fun fromMin(m: Int): LocalTime = if (m >= 1440) LocalTime.of(23, 59) else LocalTime.of(m / 60, m % 60)
private fun showMin(m: Int) = if (m >= 1440) "24:00" else "%02d:%02d".format(m / 60, m % 60)

@Composable
fun SpeedBand(start: LocalTime, end: LocalTime, low: Int, high: Int,
              onTime: (LocalTime, LocalTime) -> Unit, onSpeed: (Int, Int) -> Unit) {
    val s = toMin(start); val e = toMin(end)
    fun set(ns: Int, ne: Int) { val fe = if (ns == ne) minOf(1440, ns + 30) else ne; onTime(fromMin(ns), fromMin(fe)) }
    Card(Modifier.fillMaxWidth().padding(top = 8.dp), colors = CardDefaults.cardColors(containerColor = Color(0xFFFAFBFC))) {
        Column(Modifier.padding(12.dp)) {
            Text("하루 속도 시간대", fontSize = 13.sp, color = Color.Gray)
            // 24시간 막대
            val segs = if (s < e) listOf(s to false, (e - s) to true, (1440 - e) to false)
                       else listOf(e to true, (s - e) to false, (1440 - s) to true)
            Row(Modifier.fillMaxWidth().height(34.dp).padding(top = 6.dp)) {
                segs.filter { it.first > 0 }.forEach { (w, lo) ->
                    Box(Modifier.weight(w.toFloat()).fillMaxHeight().background(if (lo) LOW_C else HIGH_C),
                        contentAlignment = Alignment.Center) {
                        if (w >= 120) Text("${if (lo) low else high}", color = Color.White, fontWeight = FontWeight.Bold)
                    }
                }
            }
            Row(Modifier.fillMaxWidth()) {
                listOf("0시", "6시", "12시", "18시", "24시").forEachIndexed { i, t ->
                    Text(t, fontSize = 11.sp, color = Color.Gray, modifier = Modifier.weight(1f),
                        textAlign = when (i) { 0 -> TextAlign.Start; 4 -> TextAlign.End; else -> TextAlign.Center })
                }
            }
            val whole = s == 0 && e >= 1440
            SpeedRow("저속", LOW_C, low, if (whole) "하루 종일" else "${showMin(s)} ~ ${if (e < s) "다음날 " else ""}${showMin(e)}") { onSpeed(it, high) }
            SpeedRow("고속", HIGH_C, high, if (whole) "없음"
                else "${if (e >= 1440) "00:00" else showMin(e)} ~ ${if (e < s || e >= 1440) "" else "다음날 "}${showMin(s)}") { onSpeed(low, it) }
            // − / + 는 30분씩, 가운데 시각을 누르면 시계로 직접 선택 (자정을 넘으면 0시로 돌아감)
            val ctx = LocalContext.current
            fun pickMin(m: Int, onPick: (Int) -> Unit) =
                TimePickerDialog(ctx, { _, h, mm -> onPick(h * 60 + mm) }, (m % 1440) / 60, m % 60, true).show()
            TimeStepper("저속 시작", showMin(s),
                onMinus = { set((s - 30 + 1440) % 1440, e) }, onPlus = { set((s + 30) % 1440, e) },
                onPick = { pickMin(s) { set(it % 1440, e) } })
            TimeStepper("저속 끝", showMin(e),
                onMinus = { set(s, if (e - 30 <= 0) e - 30 + 1440 else e - 30) },
                onPlus = { set(s, if (e + 30 > 1440) e + 30 - 1440 else e + 30) },
                onPick = { pickMin(e) { set(s, if (it == 0) 1440 else it) } })
            Row {
                listOf(Triple("07~21시 (기본)", 420, 1260), Triple("07~22시", 420, 1320), Triple("종일 저속", 0, 1440)).forEach { (l, ps, pe) ->
                    OutlinedButton({ set(ps, pe) }, contentPadding = PaddingValues(horizontal = 10.dp)) { Text(l, fontSize = 12.sp) }
                    Spacer(Modifier.width(6.dp))
                }
            }
        }
    }
}

@Composable
private fun TimeStepper(label: String, time: String, onMinus: () -> Unit, onPlus: () -> Unit, onPick: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.width(64.dp), fontSize = 13.sp, color = Color.Gray)
        OutlinedButton(onMinus, Modifier.size(48.dp), contentPadding = PaddingValues(0.dp)) { Text("−", fontSize = 20.sp) }
        OutlinedButton(onPick, Modifier.weight(1f).height(48.dp).padding(horizontal = 8.dp)) { Text(time, fontSize = 18.sp) }
        OutlinedButton(onPlus, Modifier.size(48.dp), contentPadding = PaddingValues(0.dp)) { Text("+", fontSize = 20.sp) }
    }
}

@Composable
private fun SpeedRow(label: String, color: Color, value: Int, time: String, onValue: (Int) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(12.dp).background(color, RoundedCornerShape(3.dp)))
        Text(" $label ", fontWeight = FontWeight.Bold)
        OutlinedTextField("$value", { v -> v.filter(Char::isDigit).take(3).toIntOrNull()?.let { onValue(it.coerceIn(0, 255)) } },
            Modifier.width(76.dp), singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
        Text(" km/h", fontSize = 13.sp)
        Text(time, Modifier.weight(1f), textAlign = TextAlign.End, fontWeight = FontWeight.Bold, fontSize = 13.sp)
    }
}

@Composable
fun YearStepper(label: String, v: Int, minY: Int, maxY: Int, unit: String = "", set: (Int) -> Unit) =
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.width(40.dp))
        TextButton({ set((v - 1).coerceAtLeast(minY)) }) { Text("−") }
        Text("$v$unit")
        TextButton({ set((v + 1).coerceAtMost(maxY)) }) { Text("+") }
    }

@Composable
fun DayCell(repo: HolidayRepo, d: LocalDate, ovs: List<Override>, satOff: Boolean) {
    val base = remember(d, satOff) { repo.isBaseHoliday(d) }
    val today = d == LocalDate.now()
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text("${d.dayOfMonth}",
            Modifier.then(if (today) Modifier.background(Color(0xFFE3F2FD), CircleShape).padding(horizontal = 6.dp) else Modifier),
            color = if (base) RED else Color.Unspecified, fontWeight = if (today) FontWeight.Bold else null)
        repo.holidayName(d)?.let {
            Text(it, fontSize = 9.sp, color = RED, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Row {
            if (ovs.any { it.holiday }) Text("${repo.speedHigh}", fontSize = 10.sp, color = Color.White,
                modifier = Modifier.background(HIGH_C, CircleShape).padding(horizontal = 3.dp))
            if (ovs.any { !it.holiday }) Text("${repo.speedLow}", fontSize = 10.sp, color = Color.White,
                modifier = Modifier.background(LOW_C, CircleShape).padding(horizontal = 3.dp))
        }
    }
}

@Composable
fun DayDialog(repo: HolidayRepo, d: LocalDate, ovs: List<Override>, onChange: () -> Unit, onDismiss: () -> Unit) {
    // 그 날의 속도를 막대로 보여 주고, 50(휴일처럼) / 30(평일처럼) 으로 바꿈
    val ctx = LocalContext.current
    val baseHol = repo.isBaseHoliday(d)
    val low = repo.speedLow; val high = repo.speedHigh
    val gS = toMin(repo.schedStart) % 1440; val gE = toMin(repo.schedEnd)
    val cur0 = ovs.firstOrNull { it.date == d }
    var choice by remember { mutableStateOf(if (cur0 == null) "none" else if (cur0.holiday) "hi" else "lo") }
    var ds by remember { mutableIntStateOf(cur0?.takeIf { !it.holiday }?.let { toMin(it.start) % 1440 } ?: gS) }
    var de by remember { mutableIntStateOf(cur0?.takeIf { !it.holiday }?.let { toMin(it.end) } ?: gE) }
    var memo by remember { mutableStateOf(cur0?.memo ?: "") }
    fun inWin(m: Int, s0: Int, e0: Int) = if (s0 < e0) m in s0 until e0 else m >= s0 || m < e0
    // 종일 고속(hi) / 정한 시간만 저속(lo) / 평소대로(none)
    fun lowAt(m: Int) = when (choice) { "hi" -> false; "lo" -> inWin(m, ds, de); else -> !baseHol && inWin(m, gS, gE) }
    fun fixLen() { if (ds == de) de = minOf(1440, ds + 30) }
    fun pickMin(m: Int, onPick: (Int) -> Unit) =
        TimePickerDialog(ctx, { _, h, mm -> onPick(h * 60 + mm) }, (m % 1440) / 60, m % 60, true).show()

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("${d.monthValue}월 ${d.dayOfMonth}일 (${WEEK[d.dayOfWeek.value - 1]})" +
            (repo.holidayName(d)?.let { " · $it" } ?: ""), fontSize = 18.sp) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text(if (baseHol) "기본: 하루 종일 ${high}km/h (${if (repo.holidayName(d) != null) "공휴일" else "주말"})"
                     else "기본: ${showMin(gS)}~${showMin(gE)} ${low}km/h, 그 외 ${high}km/h", fontSize = 13.sp, color = Color.Gray)
                // 그 날의 24시간 막대 (30분 칸 48개)
                val slots = (0 until 48).map { lowAt(it * 30) }
                val runs = mutableListOf<Pair<Int, Boolean>>()
                slots.forEach { lo -> if (runs.isNotEmpty() && runs.last().second == lo) runs[runs.size - 1] = (runs.last().first + 30) to lo else runs += 30 to lo }
                Row(Modifier.fillMaxWidth().height(34.dp).padding(top = 8.dp)) {
                    runs.forEach { (w, lo) ->
                        Box(Modifier.weight(w.toFloat()).fillMaxHeight().background(if (lo) LOW_C else HIGH_C), contentAlignment = Alignment.Center) {
                            if (w >= 120) Text("${if (lo) low else high}", color = Color.White, fontWeight = FontWeight.Bold)
                        }
                    }
                }
                Row(Modifier.fillMaxWidth()) {
                    listOf("0시", "6시", "12시", "18시", "24시").forEachIndexed { i, t ->
                        Text(t, fontSize = 11.sp, color = Color.Gray, modifier = Modifier.weight(1f),
                            textAlign = when (i) { 0 -> TextAlign.Start; 4 -> TextAlign.End; else -> TextAlign.Center })
                    }
                }
                Text("이 날은", fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 8.dp, bottom = 4.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    ChoiceCard("평소대로", if (baseHol) "종일 $high" else "${gS / 60}~${gE / 60}시 $low", null, choice == "none", Modifier.weight(1f)) { choice = "none" }
                    ChoiceCard("종일 $high", "쉬는 날처럼", HIGH_C, choice == "hi", Modifier.weight(1f)) { choice = "hi" }
                    ChoiceCard("$low 시간대", "시간 직접 선택", LOW_C, choice == "lo", Modifier.weight(1f)) { choice = "lo" }
                }
                if (choice == "lo") {
                    TimeStepper("$low 시작", showMin(ds), onMinus = { ds = (ds - 30 + 1440) % 1440; fixLen() },
                        onPlus = { ds = (ds + 30) % 1440; fixLen() }, onPick = { pickMin(ds) { ds = it % 1440; fixLen() } })
                    TimeStepper("$low 끝", showMin(de), onMinus = { de = if (de - 30 <= 0) de - 30 + 1440 else de - 30; fixLen() },
                        onPlus = { de = if (de + 30 > 1440) de + 30 - 1440 else de + 30; fixLen() },
                        onPick = { pickMin(de) { de = if (it == 0) 1440 else it; fixLen() } })
                    Text("${showMin(ds)} ~ ${if (de < ds) "다음날 " else ""}${showMin(de)}만 ${low}km/h, 나머지는 ${high}km/h",
                        fontSize = 12.sp, color = Color.Gray, modifier = Modifier.padding(top = 4.dp))
                }
                if (choice != "none") {
                    OutlinedTextField(memo, { memo = it }, label = { Text("메모 (예: 개교기념일, 행사)") }, singleLine = true,
                        modifier = Modifier.fillMaxWidth().padding(top = 6.dp))
                }
            }
        },
        confirmButton = {
            TextButton({
                cur0?.let { repo.delete(it.id) }
                ovs.filter { it.date == d }.forEach { repo.delete(it.id) }
                if (choice == "hi")        // 0x24: 종일 고속
                    repo.setDay(Override(System.currentTimeMillis(), d, LocalTime.MIDNIGHT, LocalTime.of(23, 59), true, memo.trim()))
                else if (choice == "lo")   // 0x25: 정한 시간만 저속
                    repo.setDay(Override(System.currentTimeMillis(), d, fromMin(ds), fromMin(de), false, memo.trim()))
                onChange(); onDismiss()
            }) { Text("저장") }
        },
        dismissButton = { TextButton(onDismiss) { Text("취소") } },
    )
}

@Composable
private fun ChoiceCard(title: String, sub: String, color: Color?, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    OutlinedCard(onClick, modifier, border = BorderStroke(if (selected) 2.dp else 1.dp, if (selected) Color(0xFF1565C0) else Color(0xFFDDDDDD)),
        colors = CardDefaults.outlinedCardColors(containerColor = if (selected) Color(0xFFE3F2FD) else Color.White)) {
        Column(Modifier.fillMaxWidth().padding(vertical = 10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (color != null) Box(Modifier.size(10.dp).background(color, RoundedCornerShape(2.dp)))
                Text(" $title", fontWeight = FontWeight.Bold, fontSize = 13.sp)
            }
            Text(sub, fontSize = 11.sp, color = Color.Gray)
        }
    }
}
