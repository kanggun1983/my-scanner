package com.taehoon.alarm

import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Rect
import android.graphics.RectF
import com.google.mlkit.vision.text.Text
import java.time.LocalDate
import java.time.YearMonth
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * 달력 모양 휴무표 사진을 읽어서 "내 이름"이 들어간 날짜를 찾는다.
 *
 * 1) 글자 인식으로 날짜 숫자(1~31) 위치를 찾아 달력 칸(가로 7칸) 격자를 만든다.
 * 2) 이름 글자가 들어 있는 칸 = 휴무.
 * 3) 이름이 적힌 막대의 색을 따서, 같은 색 막대가 있는 칸도 휴무로 본다
 *    (작은 글씨를 못 읽은 칸까지 잡기 위해).
 */
object ScheduleParser {

    data class Box(val text: String, val rect: Rect)

    data class Num(val v: Int, val rect: Rect, val r: Int, val c: Int)

    class Geometry(
        val xRef: Float, val yRef: Float,
        val colW: Float, val rowH: Float,
        val nums: List<Num>,
    ) {
        val rMin get() = nums.minOf { it.r }
        val rMax get() = nums.maxOf { it.r }
        val cMin get() = nums.minOf { it.c }
        val cMax get() = nums.maxOf { it.c }

        /** 숫자들이 있는 전체 달력 영역 */
        fun region(): Rect {
            val l = xRef + cMin * colW - colW * 0.15f
            val t = yRef + rMin * rowH - rowH * 0.6f
            val r = xRef + (cMax + 1) * colW + colW * 0.1f
            val b = yRef + (rMax + 1) * rowH + rowH * 0.1f
            return Rect(l.toInt(), t.toInt(), r.toInt(), b.toInt())
        }
    }

    data class Result(
        val offDays: Set<Int>,
        val textDays: Set<Int>,
        val colorDays: Set<Int>,
        val gridFound: Boolean,
        val numbersFound: Int,
        val keywordHits: Int,
        val barColor: Int?,
    )

    // ---------------------------------------------------------------- 연월

    fun findYearMonth(fullText: String, today: LocalDate = LocalDate.now()): YearMonth? {
        val s = fullText.replace('\n', ' ')
        Regex("""(20\d{2})\s*년\s*(1[0-2]|0?[1-9])\s*월""").find(s)?.let {
            return YearMonth.of(it.groupValues[1].toInt(), it.groupValues[2].toInt())
        }
        Regex("""(20\d{2})\s*[./-]\s*(1[0-2]|0?[1-9])(?!\d)""").find(s)?.let {
            return YearMonth.of(it.groupValues[1].toInt(), it.groupValues[2].toInt())
        }
        Regex("""(?<!\d)(1[0-2]|0?[1-9])\s*월""").find(s)?.let {
            val m = it.groupValues[1].toInt()
            var y = today.year
            if (m < today.monthValue - 6) y++
            if (m > today.monthValue + 6) y--
            return YearMonth.of(y, m)
        }
        return null
    }

    // ---------------------------------------------------------------- 글자 모으기

    fun elements(text: Text): List<Box> {
        val out = ArrayList<Box>()
        for (b in text.textBlocks) for (l in b.lines) for (e in l.elements) {
            val r = e.boundingBox ?: continue
            out.add(Box(e.text, r))
        }
        return out
    }

    private fun numberValue(t: String): Int? {
        val s = t.trim().trim('.', ',', '|', '\'', '"', '·', ':', ';', '_', '-')
        if (!Regex("""\d{1,2}""").matches(s)) return null
        val v = s.toInt()
        return if (v in 1..31) v else null
    }

    private fun isHangul(ch: Char) = ch in '가'..'힣'

    /** 0: 아님, 2: 정확히 일치, 1: 한 글자 틀림(비슷함) */
    fun matchLevel(t: String, kw: String): Int {
        val s = t.replace(" ", "")
        val k = kw.replace(" ", "")
        if (k.isEmpty() || s.length < k.length) return 0
        if (s.contains(k)) return 2
        if (k.length < 2) return 0
        for (i in 0..s.length - k.length) {
            var diff = 0
            var diffCh = ' '
            for (j in k.indices) if (s[i + j] != k[j]) {
                diff++; diffCh = s[i + j]
            }
            if (diff == 1 && isHangul(diffCh)) return 1
        }
        return 0
    }

    // ---------------------------------------------------------------- 격자

    private fun median(xs: List<Float>): Float {
        if (xs.isEmpty()) return 0f
        val s = xs.sorted()
        return if (s.size % 2 == 1) s[s.size / 2] else (s[s.size / 2 - 1] + s[s.size / 2]) / 2f
    }

    /** 간격 목록에서 한 칸 크기 추정 (칸이 빠져서 2배 간격인 것도 고려) */
    private fun unitSize(diffs: List<Float>): Float {
        if (diffs.isEmpty()) return 0f
        val base = median(diffs)
        if (base <= 0f) return 0f
        val norm = diffs.mapNotNull {
            val k = (it / base).roundToInt()
            if (k >= 1) it / k else null
        }
        return median(norm)
    }

    fun buildGeometry(text: Text): Geometry? {
        val nums = elements(text).mapNotNull { b -> numberValue(b.text)?.let { b to it } }
        if (nums.size < 6) return null
        val medH = median(nums.map { it.first.rect.height().toFloat() })
        if (medH <= 0f) return null

        // 같은 줄끼리 묶기
        val sorted = nums.sortedBy { it.first.rect.exactCenterY() }
        val rows = ArrayList<MutableList<Pair<Box, Int>>>()
        var cur = ArrayList<Pair<Box, Int>>()
        var rowStart = Float.NaN
        for (n in sorted) {
            val cy = n.first.rect.exactCenterY()
            if (cur.isEmpty() || cy - rowStart <= medH * 0.7f) {
                if (cur.isEmpty()) rowStart = cy
                cur.add(n)
            } else {
                rows.add(cur); cur = arrayListOf(n); rowStart = cy
            }
        }
        if (cur.isNotEmpty()) rows.add(cur)
        val kept = rows.filter { it.size >= 3 }
        if (kept.size < 2) return null

        val colDiffs = ArrayList<Float>()
        for (row in kept) {
            val ls = row.map { it.first.rect.left.toFloat() }.sorted()
            for (i in 1 until ls.size) {
                val d = ls[i] - ls[i - 1]
                if (d > medH * 0.8f) colDiffs.add(d)
            }
        }
        val colW = unitSize(colDiffs)
        val rowTops = kept.map { r -> median(r.map { it.first.rect.top.toFloat() }) }.sorted()
        val rowDiffs = (1 until rowTops.size).map { rowTops[it] - rowTops[it - 1] }.filter { it > medH }
        val rowH = unitSize(rowDiffs)
        if (colW <= medH || rowH <= medH) return null

        val all = kept.flatten()
        val minL = all.minOf { it.first.rect.left }.toFloat()
        val minT = all.minOf { it.first.rect.top }.toFloat()
        val xRef = median(all.map {
            val l = it.first.rect.left.toFloat(); l - ((l - minL) / colW).roundToInt() * colW
        })
        val yRef = median(all.map {
            val t = it.first.rect.top.toFloat(); t - ((t - minT) / rowH).roundToInt() * rowH
        })
        val out = all.map { (b, v) ->
            Num(
                v, b.rect,
                ((b.rect.top - yRef) / rowH).roundToInt(),
                ((b.rect.left - xRef) / colW).roundToInt()
            )
        }
        // 같은 칸에 숫자가 두 개 잡히면 하나만
        val dedup = out.groupBy { it.r to it.c }.map { (_, v) -> v.first() }
        return Geometry(xRef, yRef, colW, rowH, dedup)
    }

    // ---------------------------------------------------------------- 색

    private fun colorDist(a: Int, b: Int): Float {
        val dr = (Color.red(a) - Color.red(b)).toFloat()
        val dg = (Color.green(a) - Color.green(b)).toFloat()
        val db = (Color.blue(a) - Color.blue(b)).toFloat()
        return sqrt(dr * dr + dg * dg + db * db)
    }

    private fun isBackgroundLike(c: Int): Boolean {
        val r = Color.red(c); val g = Color.green(c); val b = Color.blue(c)
        val mx = max(r, max(g, b)); val mn = min(r, min(g, b))
        return mn > 170 && mx - mn < 45 // 흰색/밝은 회색
    }

    /** 이름 글자 주변에서 막대 색(가장 많은 진한 색)을 뽑는다 */
    private fun barColorAt(bmp: Bitmap, r: Rect): Int? {
        val rr = Rect(r)
        if (!rr.intersect(0, 0, bmp.width, bmp.height) || rr.width() < 2 || rr.height() < 2) return null
        val w = rr.width(); val h = rr.height()
        val px = IntArray(w * h)
        bmp.getPixels(px, 0, w, rr.left, rr.top, w, h)
        val buckets = HashMap<Int, MutableList<Int>>()
        var total = 0
        for (c in px) {
            total++
            if (isBackgroundLike(c)) continue
            val key = (Color.red(c) shr 5 shl 10) or (Color.green(c) shr 5 shl 5) or (Color.blue(c) shr 5)
            buckets.getOrPut(key) { ArrayList() }.add(c)
        }
        val best = buckets.values.maxByOrNull { it.size } ?: return null
        if (best.size < total * 0.2f) return null
        var sr = 0L; var sg = 0L; var sb = 0L
        for (c in best) { sr += Color.red(c); sg += Color.green(c); sb += Color.blue(c) }
        val n = best.size
        return Color.rgb((sr / n).toInt(), (sg / n).toInt(), (sb / n).toInt())
    }

    private fun colorFraction(bmp: Bitmap, rf: RectF, color: Int, tol: Float): Float {
        val r = Rect(rf.left.toInt(), rf.top.toInt(), rf.right.toInt(), rf.bottom.toInt())
        if (!r.intersect(0, 0, bmp.width, bmp.height) || r.width() < 2 || r.height() < 2) return 0f
        val w = r.width(); val h = r.height()
        val px = IntArray(w * h)
        bmp.getPixels(px, 0, w, r.left, r.top, w, h)
        var hit = 0; var tot = 0
        var i = 0
        while (i < px.size) {
            tot++
            if (colorDist(px[i], color) < tol) hit++
            i += 2
        }
        return if (tot == 0) 0f else hit.toFloat() / tot
    }

    // ---------------------------------------------------------------- 본체

    fun parse(text: Text, bmp: Bitmap, keyword: String, ym: YearMonth): Result {
        val geo = buildGeometry(text)
        val els = elements(text)
        val hits = els.mapNotNull { b -> matchLevel(b.text, keyword).takeIf { it > 0 }?.let { b to it } }
        if (geo == null) {
            return Result(emptySet(), emptySet(), emptySet(), false, 0, hits.size, null)
        }
        val len = ym.lengthOfMonth()
        val rMin = geo.rMin; val rMax = geo.rMax

        // 이번 달 숫자인지 (첫 줄의 20 이상 = 지난달, 아래쪽 줄의 작은 수 = 다음달)
        val current = geo.nums.filter { n ->
            !(n.r == rMin && n.v >= 20) && !(n.r - rMin >= 3 && n.v <= 14) && n.v <= len
        }
        val votes = current.groupingBy { 7 * it.r + it.c - (it.v - 1) }.eachCount()
        val (first, support) = votes.maxByOrNull { it.value }?.toPair()
            ?: return Result(emptySet(), emptySet(), emptySet(), false, geo.nums.size, hits.size, null)
        if (support < 3) {
            return Result(emptySet(), emptySet(), emptySet(), false, geo.nums.size, hits.size, null)
        }

        // 가로 7칸 위치 정하기
        val cMin = geo.cMin; val cMax = geo.cMax
        var cLo = cMin
        if (cMax - cMin < 6) {
            val cands = (cMax - 6..cMin).filter { lo ->
                val left = geo.xRef + lo * geo.colW
                val right = geo.xRef + (lo + 7) * geo.colW
                left > -geo.colW * 0.4f && right < bmp.width + geo.colW * 0.4f
            }
            if (cands.isNotEmpty()) cLo = if (cMin in cands) cMin else cands.first()
        }

        // 날짜별 칸 영역
        val cells = HashMap<Int, RectF>()
        for (r in rMin - 1..rMax + 1) for (c in cLo..cLo + 6) {
            val d = 7 * r + c - first + 1
            if (d !in 1..len) continue
            val left = geo.xRef + c * geo.colW - geo.colW * 0.05f
            val top = geo.yRef + r * geo.rowH - geo.rowH * 0.1f
            val rf = RectF(left, top, left + geo.colW, top + geo.rowH)
            if (rf.bottom < 0 || rf.top > bmp.height || rf.right < 0 || rf.left > bmp.width) continue
            cells[d] = rf
        }

        fun dayAt(x: Float, y: Float): Int? =
            cells.entries.firstOrNull { it.value.contains(x, y) }?.key

        // 1) 이름 글자
        val textDays = HashSet<Int>()
        val exact = hits.filter { it.second == 2 }
        val useHits = exact.ifEmpty { hits }
        for ((b, _) in useHits) {
            dayAt(b.rect.exactCenterX(), b.rect.exactCenterY())?.let { textDays.add(it) }
        }

        // 2) 막대 색
        val colors = useHits.mapNotNull { (b, _) ->
            if (dayAt(b.rect.exactCenterX(), b.rect.exactCenterY()) == null) null
            else barColorAt(bmp, b.rect)
        }
        var barColor: Int? = null
        if (colors.isNotEmpty()) {
            barColor = colors.maxByOrNull { c -> colors.count { colorDist(it, c) < 50f } }
        }
        val colorDays = HashSet<Int>()
        val bc = barColor
        if (bc != null) {
            val fr = cells.mapValues { (_, rf) -> colorFraction(bmp, rf, bc, 62f) }
            // 이름이 확실히 있는 칸의 비율을 기준으로 문턱값 결정
            val known = textDays.mapNotNull { fr[it] }
            val ref = if (known.isNotEmpty()) median(known) else 0.1f
            val th = max(0.025f, ref * 0.35f)
            for ((d, f) in fr) if (f >= th) colorDays.add(d)
            // 거의 모든 날이 잡히면 색을 잘못 뽑은 것 → 색 결과 버림
            if (colorDays.size > len * 0.6f) colorDays.clear()
        }

        val off = HashSet<Int>().apply { addAll(textDays); addAll(colorDays) }
        return Result(off, textDays, colorDays, true, geo.nums.size, hits.size, barColor)
    }
}
