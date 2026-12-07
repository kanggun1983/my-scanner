package com.taehoon.alarm

import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Rect
import android.graphics.RectF
import com.google.mlkit.vision.text.Text
import java.time.LocalDate
import java.time.YearMonth
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * 달력 모양 휴무표 사진을 읽어서 "내 이름"이 들어간 날짜를 찾는다.
 *
 * 1) 글자 인식으로 날짜 숫자(1~31) 위치를 찾아 달력 칸(가로 7칸) 격자를 만든다.
 * 2) 이름 글자가 들어 있는 칸 = 휴무.
 * 3) 이름 막대 색(또는 저장해 둔 내 색)과 같은 색 막대가 있는 칸도 휴무.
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

        /** 달력 전체 영역 (숫자 못 찾은 줄도 포함하도록 위아래 한 줄씩 여유) */
        fun region(): Rect {
            val l = xRef + min(cMin, cMax - 6) * colW - colW * 0.15f
            val t = yRef + (rMin - 1) * rowH - rowH * 0.3f
            val r = xRef + (max(cMax, cMin + 6) + 1) * colW + colW * 0.1f
            val b = yRef + (rMax + 2) * rowH + rowH * 0.1f
            return Rect(l.toInt(), t.toInt(), r.toInt(), b.toInt())
        }
    }

    /** 막대 색: 색상(hue) 기준 또는 (검정/회색 막대면) RGB 기준 */
    data class BarColor(val useHue: Boolean, val hue: Float, val rgb: Int) {
        /** 화면에 보여줄 대표 색 */
        fun display(): Int = if (useHue) Color.HSVToColor(floatArrayOf(hue, 0.75f, 0.9f)) else rgb
    }

    /** 달력 칸 (날짜 → 사진 속 영역) */
    class Cells(val ym: YearMonth, val map: Map<Int, RectF>)

    data class Candidate(val color: BarColor, val days: Set<Int>)

    data class Result(
        val offDays: Set<Int>,
        val textDays: Set<Int>,
        val colorDays: Set<Int>,
        val gridFound: Boolean,
        val numbersFound: Int,
        val keywordHits: Int,
        /** 이름 글자에서 뽑은 막대 색 (못 읽었으면 null) */
        val barFromName: BarColor?,
        /** 실제로 쓴 막대 색 */
        val barUsed: BarColor?,
        /** 사진에 있는 막대 색 후보들 */
        val candidates: List<Candidate>,
        val cells: Cells?,
    )

    // ---------------------------------------------------------------- 연월

    fun findYearMonth(fullText: String, today: LocalDate = LocalDate.now()): YearMonth? {
        val s = fullText.replace('\n', ' ')
        Regex("""(20\d{2})\s*년\s*(1[0-2]|0?[1-9])\s*월""").find(s)?.let {
            return YearMonth.of(it.groupValues[1].toInt(), it.groupValues[2].toInt())
        }
        Regex("""(?<!\d)(1[0-2]|0?[1-9])\s*월""").find(s)?.let {
            val m = it.groupValues[1].toInt()
            var y = today.year
            if (m < today.monthValue - 6) y++
            if (m > today.monthValue + 6) y--
            return YearMonth.of(y, m)
        }
        Regex("""(20\d{2})\s*[./-]\s*(1[0-2]|0?[1-9])(?!\d)""").find(s)?.let {
            return YearMonth.of(it.groupValues[1].toInt(), it.groupValues[2].toInt())
        }
        return null
    }

    // ---------------------------------------------------------------- 글자 모으기

    /** 인식 결과 글자 상자를 원래 사진 좌표로 옮겨서 모음 (확대·잘라낸 조각용) */
    fun boxes(text: Text, scale: Float = 1f, offX: Int = 0, offY: Int = 0): List<Box> {
        val out = ArrayList<Box>()
        for (b in text.textBlocks) for (l in b.lines) for (e in l.elements) {
            val r = e.boundingBox ?: continue
            out.add(
                Box(
                    e.text,
                    Rect(
                        (r.left / scale).toInt() + offX, (r.top / scale).toInt() + offY,
                        (r.right / scale).toInt() + offX, (r.bottom / scale).toInt() + offY
                    )
                )
            )
        }
        return out
    }

    /** 여러 번 읽은 결과 합치기 (같은 글자가 거의 같은 자리에 있으면 하나만) */
    fun merge(vararg lists: List<Box>): List<Box> {
        val out = ArrayList<Box>()
        for (list in lists) for (b in list) {
            val tol = max(4, b.rect.height() / 2)
            val dup = out.any {
                it.text == b.text && abs(it.rect.left - b.rect.left) <= tol && abs(it.rect.top - b.rect.top) <= tol
            }
            if (!dup) out.add(b)
        }
        return out
    }

    private fun numberValue(t: String): Int? {
        val s = t.trim().trim('.', ',', '|', '\'', '"', '·', ':', ';', '_', '-', '(', ')')
        if (!Regex("""\d{1,2}""").matches(s)) return null
        val v = s.toInt()
        return if (v in 1..31) v else null
    }

    fun countNumbers(boxes: List<Box>) = boxes.count { numberValue(it.text) != null }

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

    fun buildGeometry(all: List<Box>): Geometry? {
        val nums = all.mapNotNull { b -> numberValue(b.text)?.let { b to it } }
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

        val allNums = kept.flatten()
        val minL = allNums.minOf { it.first.rect.left }.toFloat()
        val minT = allNums.minOf { it.first.rect.top }.toFloat()
        val xRef = median(allNums.map {
            val l = it.first.rect.left.toFloat(); l - ((l - minL) / colW).roundToInt() * colW
        })
        val yRef = median(allNums.map {
            val t = it.first.rect.top.toFloat(); t - ((t - minT) / rowH).roundToInt() * rowH
        })
        // 줄에서 빠진 외톨이 숫자도 격자에 잘 맞으면 포함
        val out = nums.mapNotNull { (b, v) ->
            val rf = (b.rect.top - yRef) / rowH
            val cf = (b.rect.left - xRef) / colW
            val r = rf.roundToInt(); val c = cf.roundToInt()
            if (abs(rf - r) > 0.25f || abs(cf - c) > 0.25f) null else Num(v, b.rect, r, c)
        }
        val dedup = out.groupBy { it.r to it.c }.map { (_, v) -> v.first() }
        if (dedup.size < 4) return null
        return Geometry(xRef, yRef, colW, rowH, dedup)
    }

    /** 격자 + 연월 → 날짜별 칸 영역 */
    fun buildCells(geo: Geometry, ym: YearMonth, w: Int, h: Int): Cells? {
        val len = ym.lengthOfMonth()
        // 이번 달 1일 위치를 다수결로 (지난달/다음달 숫자는 자연스럽게 소수표가 됨)
        val votes = geo.nums.filter { it.v <= len }.groupingBy { 7 * it.r + it.c - (it.v - 1) }.eachCount()
        val best = votes.maxByOrNull { it.value } ?: return null
        val first = best.key
        if (best.value < 3) return null

        val cMin = geo.cMin; val cMax = geo.cMax
        var cLo = cMin
        if (cMax - cMin < 6) {
            val cands = (cMax - 6..cMin).filter { lo ->
                val left = geo.xRef + lo * geo.colW
                val right = geo.xRef + (lo + 7) * geo.colW
                left > -geo.colW * 0.4f && right < w + geo.colW * 0.4f
            }
            if (cands.isNotEmpty()) cLo = if (cMin in cands) cMin else cands.first()
        }

        val cells = HashMap<Int, RectF>()
        val rFirst = Math.floorDiv(first - cLo, 7) - 1
        for (r in rFirst..rFirst + 7) for (c in cLo..cLo + 6) {
            val d = 7 * r + c - first + 1
            if (d !in 1..len) continue
            val left = geo.xRef + c * geo.colW - geo.colW * 0.05f
            val top = geo.yRef + r * geo.rowH - geo.rowH * 0.1f
            val rf = RectF(left, top, left + geo.colW, top + geo.rowH)
            if (rf.bottom < 0 || rf.top > h || rf.right < 0 || rf.left > w) continue
            cells[d] = rf
        }
        return if (cells.isEmpty()) null else Cells(ym, cells)
    }

    // ---------------------------------------------------------------- 색

    private fun colorDist(a: Int, b: Int): Float {
        val dr = (Color.red(a) - Color.red(b)).toFloat()
        val dg = (Color.green(a) - Color.green(b)).toFloat()
        val db = (Color.blue(a) - Color.blue(b)).toFloat()
        return sqrt(dr * dr + dg * dg + db * db)
    }

    private fun sat(c: Int): Int {
        val r = Color.red(c); val g = Color.green(c); val b = Color.blue(c)
        return max(r, max(g, b)) - min(r, min(g, b))
    }

    private fun bright(c: Int) = max(Color.red(c), max(Color.green(c), Color.blue(c)))

    private fun hueOf(c: Int): Float {
        val r = Color.red(c).toFloat(); val g = Color.green(c).toFloat(); val b = Color.blue(c).toFloat()
        val mx = max(r, max(g, b)); val mn = min(r, min(g, b))
        val d = max(mx - mn, 1e-3f)
        return when (mx) {
            r -> ((g - b) / d).mod(6f)
            g -> (b - r) / d + 2f
            else -> (r - g) / d + 4f
        } * 60f
    }

    private fun hueDiff(a: Float, b: Float): Float {
        val d = abs(a - b) % 360f
        return if (d > 180f) 360f - d else d
    }

    private fun pixels(bmp: Bitmap, rf: RectF): IntArray? {
        val r = Rect(rf.left.toInt(), rf.top.toInt(), rf.right.toInt(), rf.bottom.toInt())
        if (!r.intersect(0, 0, bmp.width, bmp.height) || r.width() < 2 || r.height() < 2) return null
        val px = IntArray(r.width() * r.height())
        bmp.getPixels(px, 0, r.width(), r.left, r.top, r.width(), r.height())
        return px
    }

    /** 이름 글자 주변 픽셀에서 막대 색을 뽑는다 */
    private fun barColorAt(bmp: Bitmap, r: Rect): BarColor? {
        val px = pixels(bmp, RectF(r)) ?: return null
        val colorful = px.filter { sat(it) >= 50 }
        if (colorful.size >= px.size * 0.3f) {
            val hist = IntArray(36)
            for (c in colorful) hist[(hueOf(c) / 10f).toInt().coerceIn(0, 35)]++
            val k = hist.indices.maxBy { hist[it] }
            val sel = colorful.map { hueOf(it) }.filter { hueDiff(it, k * 10f + 5f) <= 15f }
            if (sel.isEmpty()) return null
            return BarColor(true, median(sel), 0)
        }
        val dark = px.filter { bright(it) < 90 }
        if (dark.size < px.size * 0.3f) return null
        return BarColor(false, 0f, average(dark))
    }

    private fun average(cs: List<Int>): Int {
        var sr = 0L; var sg = 0L; var sb = 0L
        for (c in cs) { sr += Color.red(c); sg += Color.green(c); sb += Color.blue(c) }
        val n = max(1, cs.size)
        return Color.rgb((sr / n).toInt(), (sg / n).toInt(), (sb / n).toInt())
    }

    private fun matchesBar(c: Int, bar: BarColor): Boolean =
        if (bar.useHue) sat(c) >= 45 && hueDiff(hueOf(c), bar.hue) < 14f
        else sat(c) < 45 && colorDist(c, bar.rgb) < 50f

    fun similar(a: BarColor, b: BarColor): Boolean =
        a.useHue == b.useHue && (if (a.useHue) hueDiff(a.hue, b.hue) < 12f else colorDist(a.rgb, b.rgb) < 50f)

    private fun colorFraction(bmp: Bitmap, rf: RectF, bar: BarColor): Float {
        val px = pixels(bmp, rf) ?: return 0f
        var hit = 0; var tot = 0
        var i = 0
        while (i < px.size) {
            tot++
            if (matchesBar(px[i], bar)) hit++
            i += 2
        }
        return if (tot == 0) 0f else hit.toFloat() / tot
    }

    /** 이 색 막대가 있는 날짜들 */
    fun daysWithColor(bmp: Bitmap, cells: Cells, bar: BarColor, knownDays: Set<Int> = emptySet()): Set<Int> {
        val fr = cells.map.mapValues { (_, rf) -> colorFraction(bmp, rf, bar) }
        val known = knownDays.mapNotNull { fr[it] }.filter { it > 0f }
        val ref = if (known.isNotEmpty()) median(known) else 0.1f
        val th = max(0.025f, ref * 0.35f)
        val days = fr.filter { it.value >= th }.keys
        // 거의 모든 날이 잡히면 막대가 아니라 배경색 → 버림
        return if (days.size > cells.map.size * 0.6f) emptySet() else days
    }

    /** 사진 속 달력 칸들에 있는 막대 색 후보 (사람마다 색이 다른 휴무표용) */
    fun findCandidates(bmp: Bitmap, cells: Cells): List<Candidate> {
        val hist = IntArray(36)
        var darkCells = 0
        for (rf in cells.map.values) {
            val px = pixels(bmp, rf) ?: continue
            var dark = 0
            var i = 0
            while (i < px.size) {
                val c = px[i]
                if (sat(c) >= 50 && bright(c) > 60) hist[(hueOf(c) / 10f).toInt().coerceIn(0, 35)]++
                else if (sat(c) < 40 && bright(c) < 70) dark++
                i += 2
            }
            if (dark > px.size / 2 * 0.06f) darkCells++
        }
        val total = hist.sum()
        val out = ArrayList<Candidate>()
        if (total > 0) {
            val used = BooleanArray(36)
            while (true) {
                val k = (0 until 36).filter { !used[it] }.maxByOrNull { hist[it] } ?: break
                if (hist[k] < max(30, total / 25)) break
                // 주변 칸까지 묶어서 평균 색상
                var sx = 0.0; var sy = 0.0
                for (d in -1..1) {
                    val j = (k + d + 36) % 36
                    used[j] = true
                    val ang = Math.toRadians((j * 10 + 5).toDouble())
                    sx += hist[j] * Math.cos(ang); sy += hist[j] * Math.sin(ang)
                }
                var hue = Math.toDegrees(Math.atan2(sy, sx)).toFloat()
                if (hue < 0) hue += 360f
                val bar = BarColor(true, hue, 0)
                val days = daysWithColor(bmp, cells, bar)
                if (days.isNotEmpty() && out.none { similar(it.color, bar) }) out.add(Candidate(bar, days))
                if (out.size >= 6) break
            }
        }
        if (darkCells >= 1) {
            val bar = BarColor(false, 0f, Color.rgb(35, 38, 45))
            val days = daysWithColor(bmp, cells, bar)
            if (days.isNotEmpty()) out.add(Candidate(bar, days))
        }
        return out.sortedByDescending { it.days.size }
    }

    // ---------------------------------------------------------------- 본체

    fun parse(
        all: List<Box>, bmp: Bitmap, keyword: String, ym: YearMonth, savedBar: BarColor?,
    ): Result {
        val hits = all.mapNotNull { b -> matchLevel(b.text, keyword).takeIf { it > 0 }?.let { b to it } }
        val geo = buildGeometry(all)
        val cells = geo?.let { buildCells(it, ym, bmp.width, bmp.height) }
        if (geo == null || cells == null) {
            return Result(
                emptySet(), emptySet(), emptySet(), false, countNumbers(all), hits.size,
                null, null, emptyList(), null
            )
        }

        fun dayAt(x: Float, y: Float): Int? =
            cells.map.entries.firstOrNull { it.value.contains(x, y) }?.key

        // 1) 이름 글자
        val exact = hits.filter { it.second == 2 }
        val useHits = exact.ifEmpty { hits }
        val textDays = HashSet<Int>()
        for ((b, _) in useHits) dayAt(b.rect.exactCenterX(), b.rect.exactCenterY())?.let { textDays.add(it) }

        // 2) 막대 색: 이름에서 뽑은 색 > 저장해 둔 내 색
        val colors = useHits.mapNotNull { (b, _) ->
            if (dayAt(b.rect.exactCenterX(), b.rect.exactCenterY()) == null) null else barColorAt(bmp, b.rect)
        }
        val fromName = colors.maxByOrNull { c -> colors.count { similar(it, c) } }
        val bar = fromName ?: savedBar
        val colorDays = if (bar != null) daysWithColor(bmp, cells, bar, textDays) else emptySet()

        val candidates = findCandidates(bmp, cells)
        val off = HashSet<Int>().apply { addAll(textDays); addAll(colorDays) }
        return Result(
            off, textDays, colorDays, true, geo.nums.size, hits.size,
            fromName, bar, candidates, cells
        )
    }
}
