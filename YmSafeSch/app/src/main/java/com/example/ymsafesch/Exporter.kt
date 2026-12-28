package com.example.ymsafesch

import java.time.LocalDate
import java.time.LocalTime

/**
 * 공휴일 + 사용자 예외를 표 형식 텍스트로 만든다.
 * - 하루 종일(00:00~23:59) 휴일화  → 공휴일 표와 hd 배열에 추가
 * - 하루 종일 근무일화           → 공휴일 표와 hd 배열에서 제외
 * - 그 밖의 시간대 예외          → "시간 예외" 표와 ht 배열로 따로 출력
 */
object Exporter {
    private const val W = "월화수목금토일"
    private fun hx(a: Int, b: Int) = "0x%02d%02d".format(a, b)
    private fun wd(d: LocalDate) = W[d.dayOfWeek.value - 1]
    private fun md(d: LocalDate) = "${d.year}년 ${d.monthValue}월 ${d.dayOfMonth}일"   // 2027년 3월 10일
    private fun hd(d: LocalDate) = "0x%04d%02d%02d".format(d.year, d.monthValue, d.dayOfMonth)  // 0x20270310
    fun isFullDay(o: Override) = o.start == LocalTime.MIDNIGHT && o.end == LocalTime.of(23, 59)

    class YearData(val year: Int, val days: List<Pair<LocalDate, String>>, val partial: List<Override>)

    fun collect(names: Map<LocalDate, String>, ovs: List<Override>, year: Int): YearData {
        val m = sortedMapOf<LocalDate, String>().apply { putAll(names.filterKeys { it.year == year }) }
        ovs.filter { it.date.year == year && isFullDay(it) }.sortedBy { it.id }.forEach {
            if (it.holiday) m[it.date] = it.memo.ifBlank { m[it.date] ?: "휴일 지정" }
            else m.remove(it.date)
        }
        val partial = ovs.filter { it.date.year == year && !isFullDay(it) }
            .sortedWith(compareBy({ it.date }, { it.start }))
        return YearData(year, m.toList(), partial)
    }

    /** 첨부 형식: 연도 / 날짜·요일·공휴일 표 / C 배열 */
    fun txt(names: Map<LocalDate, String>, ovs: List<Override>, from: Int, to: Int): String = buildString {
        for (y in from..to) {
            val d = collect(names, ovs, y)
            append("$y\n날짜\t요일\t공휴일\n")
            d.days.forEach { (k, n) -> append("${md(k)}\t${wd(k)}\t$n\n") }
            val v = d.days.map { hd(it.first) } + "0"
            append("\nconst unsigned long hd$y[] = {\n  ")
            append(v.chunked(8).joinToString(",\n  ") { it.joinToString(",") })
            append("\n};\n")
            if (d.partial.isNotEmpty()) {
                append("\n시간 예외\n날짜\t요일\t시작\t종료\t구분\t메모\n")
                d.partial.forEach { o ->
                    append("${md(o.date)}\t${wd(o.date)}\t${o.start}\t${o.endText}\t" +
                        "${if (o.holiday) "휴일화" else "근무일화"}\t${o.memo}\n")
                }
                append("\n// {연월일, 시작시분, 종료시분, 1=휴일화 0=근무일화}  종료 < 시작 이면 다음날 종료시분까지\n")
                append("const unsigned long ht$y[][4] = {\n")
                d.partial.forEach { o ->
                    append("  {${hd(o.date)},${hx(o.start.hour, o.start.minute)}," +
                        "${hx(o.end.hour, o.end.minute)},${if (o.holiday) 1 else 0}},\n")
                }
                append("  {0,0,0,0}\n};\n")
            }
            append("\n")
        }
    }

    /** 엑셀에서 바로 열리는 CSV (UTF-8 BOM) */
    fun csv(names: Map<LocalDate, String>, ovs: List<Override>, from: Int, to: Int): String = buildString {
        append('﻿')
        append("날짜,요일,시작,종료,구분,이름\n")
        for (y in from..to) {
            val d = collect(names, ovs, y)
            val rows = d.days.map { (k, n) -> Triple(k, "00:00", "$k,${wd(k)},00:00,23:59,공휴일,${q(n)}") } +
                d.partial.map { o ->
                    Triple(o.date, o.start.toString(),
                        "${o.date},${wd(o.date)},${o.start},${o.endText},${if (o.holiday) "휴일화" else "근무일화"},${q(o.memo)}")
                }
            rows.sortedWith(compareBy({ it.first }, { it.second })).forEach { append(it.third).append('\n') }
        }
    }

    // ---------- 스케줄 파일 ----------
    // 0x20nn 정보(nn=뒤따르는 바이트 수) / 0x2100 시작·종료 시각 / 0x2200 공통 공휴일
    // 0x23yy 연도별 공휴일 / 0x24yy,0xmodd,시작,종료 휴일 지정 / 0x25yy,0xmodd,시작,종료 평일 지정 / 0x2f00 끝
    private val COMMON = listOf("0101", "0301", "0501", "0505", "0606", "0717", "0815", "1003", "1009", "1225")
    private fun bcd(s: String) = s.toInt(16)                       // "1215" → 0x1215
    private fun tw(t: LocalTime) = bcd("%02d%02d".format(t.hour, t.minute))

    fun scheduleRecords(names: Map<LocalDate, String>, ovs: List<Override>, from: Int, to: Int,
                        start: LocalTime, end: LocalTime): List<IntArray> {
        val r = mutableListOf<IntArray>()
        r += intArrayOf(0x2100, tw(start), tw(end))
        r += intArrayOf(0x2200) + COMMON.map(::bcd)
        for (y in from..to) {
            val md = names.keys.filter { it.year == y }
                .map { "%02d%02d".format(it.monthValue, it.dayOfMonth) }.filter { it !in COMMON }.sorted()
            r += intArrayOf(0x2300 or bcd("%02d".format(y % 100))) + md.map(::bcd)
        }
        // 예외: 0x24yy,0xmodd,시작,종료 = 휴일 지정 / 0x25yy,0xmodd,시작,종료 = 평일 지정
        // 같은 날은 마지막에 지정한 것만. 휴일 지정(0x24)을 먼저, 그다음 평일 지정(0x25), 각각 날짜순
        val days = ovs.sortedBy { it.id }.associateBy { it.date }.toSortedMap().values.filter { it.date.year in from..to }
        for (hol in listOf(true, false)) days.filter { it.holiday == hol }.forEach {
            r += intArrayOf((if (hol) 0x2400 else 0x2500) or bcd("%02d".format(it.date.year % 100)),
                bcd("%02d%02d".format(it.date.monthValue, it.date.dayOfMonth)), tw(it.start), tw(it.end))
        }
        r += intArrayOf(0x2f00)
        return r
    }

    const val IDENT = 0x4516

    /** CRC-8 (다항식 0x07, 초기값 0x00, 반전 없음) */
    fun crc8(data: ByteArray, from: Int = 0): Int {
        var c = 0
        for (i in from until data.size) {
            c = c xor (data[i].toInt() and 0xff)
            repeat(8) { c = if (c and 0x80 != 0) ((c shl 1) xor 0x07) and 0xff else (c shl 1) and 0xff }
        }
        return c
    }

    /** 헤더 16바이트: 0x200e, 0x4516(식별), 파일 크기(리틀 엔디언 4바이트), CRC-8(0x10~파일 끝), 저속, 고속, 0x00 × 5 */
    fun scheduleBin(recs: List<IntArray>, low: Int, high: Int, littleEndian: Boolean = true): ByteArray {
        val w = recs.flatMap { it.toList() }
        val out = ByteArray(16 + w.size * 2)
        fun put16(o: Int, v: Int) {
            out[o + if (littleEndian) 0 else 1] = (v and 0xff).toByte()
            out[o + if (littleEndian) 1 else 0] = (v shr 8).toByte()
        }
        put16(0, 0x2000 or 14); put16(2, IDENT)
        for (i in 0 until 4) out[4 + i] = (out.size ushr (8 * i)).toByte()   // 파일 크기: 항상 리틀 엔디언
        w.forEachIndexed { i, v -> put16(16 + i * 2, v) }
        out[8] = crc8(out, 16).toByte()
        out[9] = (low and 0xff).toByte(); out[10] = (high and 0xff).toByte()
        return out
    }

    fun scheduleText(recs: List<IntArray>, low: Int, high: Int): String = buildString {
        val bin = scheduleBin(recs, low, high)
        append("0x0000: 0x200e,0x%04x,0x%08x,0x%02x,0x%02x,0x%02x,".format(IDENT, bin.size, bin[8].toInt() and 0xff, low and 0xff, high and 0xff))
        append(List(5) { "0x00" }.joinToString(",")).append(",\n")
        var addr = 16
        recs.forEach { rec ->
            append("0x%04x: ".format(addr)).append(rec.joinToString(",") { "0x%04x".format(it) }).append(",\n")
            addr += rec.size * 2
        }
    }

    private fun q(s: String) =
        if (s.any { it == ',' || it == '"' || it == '\n' }) "\"" + s.replace("\"", "\"\"") + "\"" else s
}
