package com.example.ymsafesch

import android.app.TimePickerDialog
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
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
    val nowHoliday = remember(version, satOff, now) { repo.isHoliday(now) }

    Scaffold(
        topBar = {
            // 한 줄 상태 표시
            Row(
                Modifier.fillMaxWidth().background(if (nowHoliday) Color(0xFFFFEBEE) else Color(0xFFE8F5E9))
                    .statusBarsPadding().padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("YmSafeSch", fontWeight = FontWeight.Bold, fontSize = 18.sp, modifier = Modifier.weight(1f))
                Text(now.format(DateTimeFormatter.ofPattern("M/d HH:mm")) + "  ", fontSize = 13.sp, color = Color.Gray)
                Text(if (nowHoliday) "휴일" else "근무일", fontWeight = FontWeight.Bold,
                    color = if (nowHoliday) RED else GREEN)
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
                    Text("날짜를 누르면 시간대 예외를 추가할 수 있어요   휴=휴일화  근=근무일화",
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
                                Text("토요일도 휴일로", fontWeight = FontWeight.Bold)
                                Text("끄면 토요일은 근무일로 판정합니다", fontSize = 12.sp, color = Color.Gray)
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
            Text(if (o.holiday) "휴" else "근", fontSize = 11.sp, color = Color.White,
                modifier = Modifier.background(if (o.holiday) ORANGE else GREEN, CircleShape).padding(horizontal = 5.dp))
            Text((if (showMonth) "  ${o.date.year}.${o.date.monthValue}.${o.date.dayOfMonth}" else "  ${o.date.dayOfMonth}일") +
                "  ${o.start}~${o.endText}", fontSize = 14.sp)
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
    var to by remember { mutableIntStateOf(year.coerceIn(minY, maxY)) }
    var fmt by remember { mutableStateOf("bin") }        // bin(기본), sch, txt, csv
    var sStart by remember { mutableStateOf(repo.schedStart) }
    var sEnd by remember { mutableStateOf(repo.schedEnd) }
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
            YearStepper("부터", from, minY, maxY) { from = it; if (to < it) to = it }
            YearStepper("까지", to, minY, maxY) { to = it; if (from > it) from = it }
            Text("형식", fontSize = 13.sp, color = Color.Gray, modifier = Modifier.padding(top = 8.dp))
            Row {
                FilterChip(fmt == "bin", { fmt = "bin" }, { Text("스케줄 BIN") }); Spacer(Modifier.width(6.dp))
                FilterChip(fmt == "sch", { fmt = "sch" }, { Text("TXT") }); Spacer(Modifier.width(6.dp))
                FilterChip(fmt == "txt", { fmt = "txt" }, { Text("표") }); Spacer(Modifier.width(6.dp))
                FilterChip(fmt == "csv", { fmt = "csv" }, { Text("CSV") })
            }
            if (fmt == "sch" || fmt == "bin") Row(verticalAlignment = Alignment.CenterVertically) {
                Text("시작·종료(0x21) ")
                OutlinedButton({ pick(sStart) { sStart = it; repo.schedStart = it } }) { Text("$sStart") }
                Text(" ~ ")
                OutlinedButton({ pick(sEnd) { sEnd = it; repo.schedEnd = it } }) { Text("$sEnd") }
            }
            Button({
                val ovs = repo.overrides()
                val span = if (from == to) "$from" else "$from-$to"
                when (fmt) {
                    "sch", "bin" -> {
                        val recs = Exporter.scheduleRecords(repo.names, ovs, from, to, sStart, sEnd)
                        if (fmt == "sch") { bytes = Exporter.scheduleText(recs, true).toByteArray(); saveTxt.launch("schedule_$span.txt") }
                        else { bytes = Exporter.scheduleBin(recs, true); saveBin.launch("schedule_$span.bin") }
                    }
                    "csv" -> { bytes = Exporter.csv(repo.names, ovs, from, to).toByteArray(); saveCsv.launch("공휴일_$span.csv") }
                    else -> { bytes = Exporter.txt(repo.names, ovs, from, to).toByteArray(); saveTxt.launch("공휴일_$span.txt") }
                }
            }, Modifier.fillMaxWidth()) { Text("파일로 저장") }
            Text("스케줄 파일: 공휴일은 0x22·0x23에, 내가 추가한 예외는 전부 0x24 레코드로 들어갑니다.",
                fontSize = 12.sp, color = Color.Gray)
        }
    }
}

@Composable
fun YearStepper(label: String, v: Int, minY: Int, maxY: Int, set: (Int) -> Unit) =
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.width(40.dp))
        TextButton({ set((v - 1).coerceAtLeast(minY)) }) { Text("−") }
        Text("$v")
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
            if (ovs.any { it.holiday }) Text("휴", fontSize = 10.sp, color = Color.White,
                modifier = Modifier.background(ORANGE, CircleShape).padding(horizontal = 3.dp))
            if (ovs.any { !it.holiday }) Text("근", fontSize = 10.sp, color = Color.White,
                modifier = Modifier.background(GREEN, CircleShape).padding(horizontal = 3.dp))
        }
    }
}

@Composable
fun DayDialog(repo: HolidayRepo, d: LocalDate, ovs: List<Override>, onChange: () -> Unit, onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    val base = repo.isBaseHoliday(d)
    var holiday by remember { mutableStateOf(!base) }  // 평일이면 휴일화, 휴일이면 근무일화를 기본으로
    var start by remember { mutableStateOf(LocalTime.of(9, 0)) }
    var end by remember { mutableStateOf(LocalTime.of(18, 0)) }
    var memo by remember { mutableStateOf("") }

    fun pick(t: LocalTime, set: (LocalTime) -> Unit) =
        TimePickerDialog(ctx, { _, h, m -> set(LocalTime.of(h, m)) }, t.hour, t.minute, true).show()

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text("${d.monthValue}월 ${d.dayOfMonth}일 (${WEEK[d.dayOfWeek.value - 1]}) · " +
                (repo.holidayName(d) ?: if (base) "휴일" else "평일"), fontSize = 18.sp)
        },
        text = {
            Column {
                ovs.forEach { o ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("${o.date.monthValue}/${o.date.dayOfMonth} ${o.start}~${o.endText} ${if (o.holiday) "휴일화" else "근무일화"} ${o.memo}",
                            Modifier.weight(1f), fontSize = 14.sp)
                        TextButton({ repo.delete(o.id); onChange() }) { Text("삭제") }
                    }
                }
                if (ovs.isNotEmpty()) HorizontalDivider(Modifier.padding(vertical = 8.dp))
                Text("시간대 예외 추가", fontWeight = FontWeight.Bold)
                Row {
                    FilterChip(holiday, { holiday = true }, { Text("휴일화") })
                    Spacer(Modifier.width(8.dp))
                    FilterChip(!holiday, { holiday = false }, { Text("근무일화") })
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    OutlinedButton({ pick(start) { start = it } }) { Text("$start") }
                    Text("  ~  ")
                    OutlinedButton({ pick(end) { end = it } }) { Text("$end") }
                }
                TextButton({ start = LocalTime.MIDNIGHT; end = LocalTime.of(23, 59) }) { Text("하루 종일") }
                Text(if (end.isBefore(start)) "→ $start ~ 다음날 $end 까지 적용" else "→ $start ~ $end (당일)",
                    fontSize = 13.sp, color = Color.Gray)
                OutlinedTextField(memo, { memo = it }, label = { Text("메모 (선택)") }, singleLine = true)
            }
        },
        confirmButton = {
            TextButton({
                repo.add(Override(System.currentTimeMillis(), d, start, end, holiday, memo.trim()))
                onChange(); onDismiss()
            }) { Text("추가") }
        },
        dismissButton = { TextButton(onDismiss) { Text("닫기") } },
    )
}
