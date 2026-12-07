package com.taehoon.alarm

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationManager
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Rect
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.widget.GridLayout
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.content.IntentCompat
import androidx.core.content.FileProvider
import com.google.android.material.bottomsheet.BottomSheetDialog
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.exifinterface.media.ExifInterface
import com.google.android.gms.tasks.Tasks
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.korean.KoreanTextRecognizerOptions
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.concurrent.Executors
import kotlin.math.max

class MainActivity : AppCompatActivity() {

    private lateinit var prefs: Prefs
    private lateinit var calendar: GridLayout
    private lateinit var monthTitle: TextView
    private lateinit var nextTime: TextView
    private lateinit var nextDate: TextView
    private lateinit var nextKind: TextView
    private lateinit var permWarn: View
    private lateinit var permWarnText: TextView
    private lateinit var pickBtn: TextView
    private lateinit var resultBox: View
    private lateinit var resultTitle: TextView
    private lateinit var resultBody: TextView

    private var shownMonth: YearMonth = YearMonth.now()
    private val bg = Executors.newSingleThreadExecutor()

    private val recognizer by lazy {
        TextRecognition.getClient(KoreanTextRecognizerOptions.Builder().build())
    }

    private val pickImage = registerForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) processImage(uri)
    }

    private var cameraUri: Uri? = null

    private val takePhoto = registerForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        val uri = cameraUri
        if (ok && uri != null) processImage(uri)
    }

    private val askNoti = registerForActivityResult(ActivityResultContracts.RequestPermission()) {
        refreshWarnings()
    }

    private fun c(id: Int) = ContextCompat.getColor(this, id)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        edgeToEdge(lightBackground = true)
        setContentView(R.layout.activity_main)
        prefs = Prefs(this)

        calendar = findViewById(R.id.calendar)
        monthTitle = findViewById(R.id.monthTitle)
        nextTime = findViewById(R.id.nextTime)
        nextDate = findViewById(R.id.nextDate)
        nextKind = findViewById(R.id.nextKind)
        permWarn = findViewById(R.id.permWarn)
        permWarnText = findViewById(R.id.permWarnText)
        pickBtn = findViewById(R.id.pickBtn)
        resultBox = findViewById(R.id.resultBox)
        resultTitle = findViewById(R.id.resultTitle)
        resultBody = findViewById(R.id.resultBody)

        // 상태바/내비게이션바 영역만큼 여백 (제목줄은 위에 고정)
        val column = findViewById<View>(R.id.column)
        val scroll = findViewById<View>(R.id.scroll)
        val bottomBar = findViewById<View>(R.id.bottomBar)
        val scrollBottom = scroll.paddingBottom
        val barBottom = bottomBar.paddingBottom
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.root)) { _, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            column.setPadding(0, bars.top, 0, 0)
            scroll.setPadding(0, 0, 0, scrollBottom + bars.bottom)
            bottomBar.setPadding(
                bottomBar.paddingLeft, bottomBar.paddingTop, bottomBar.paddingRight, barBottom + bars.bottom
            )
            insets
        }

        permWarn.setOnClickListener { fixPermission() }
        findViewById<View>(R.id.settingsBtn).setOnClickListener {
            startActivity(Intent(this, SettingsActivity::class.java))
        }

        pickBtn.setOnClickListener { choosePhotoSource() }
        findViewById<View>(R.id.prevBtn).setOnClickListener {
            shownMonth = shownMonth.minusMonths(1); renderCalendar()
        }
        findViewById<View>(R.id.nextBtn).setOnClickListener {
            shownMonth = shownMonth.plusMonths(1); renderCalendar()
        }

        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS)
            != PackageManager.PERMISSION_GRANTED
        ) {
            askNoti.launch(Manifest.permission.POST_NOTIFICATIONS)
        }

        renderCalendar()
        reschedule()
        handleShare(intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleShare(intent)
    }

    override fun onResume() {
        super.onResume()
        refreshWarnings()
        renderCalendar()
        reschedule()
    }

    /** 아래에서 올라오는 선택창: 사진 찍기 / 앨범에서 고르기 */
    private fun choosePhotoSource() {
        val sheet = BottomSheetDialog(this)
        val v = layoutInflater.inflate(R.layout.sheet_photo, null)
        v.findViewById<View>(R.id.optCamera).setOnClickListener {
            sheet.dismiss()
            openCamera()
        }
        v.findViewById<View>(R.id.optGallery).setOnClickListener {
            sheet.dismiss()
            pickImage.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
        }
        sheet.setContentView(v)
        sheet.show()
    }

    private fun openCamera() {
        val dir = java.io.File(cacheDir, "camera").apply { mkdirs() }
        val file = java.io.File(dir, "schedule.jpg")
        val uri = FileProvider.getUriForFile(this, "$packageName.files", file)
        cameraUri = uri
        try {
            takePhoto.launch(uri)
        } catch (_: Exception) {
            Toast.makeText(this, "카메라를 열 수 없어요", Toast.LENGTH_SHORT).show()
        }
    }

    private fun handleShare(i: Intent?) {
        if (i?.action == Intent.ACTION_SEND) {
            val uri = IntentCompat.getParcelableExtra(i, Intent.EXTRA_STREAM, Uri::class.java)
            if (uri != null) processImage(uri)
            i.action = null
        }
    }

    // ------------------------------------------------------------ 표시 형식

    /** 달력 칸에 들어갈 짧은 시간 "7:00" */
    private fun shortTime(m: Int) = "%d:%02d".format(m / 60, m % 60)

    // ------------------------------------------------------------ 알람

    private fun reschedule() {
        val next = AlarmScheduler.scheduleNext(this)
        if (next == null) {
            nextTime.text = "알람 없음"
            nextDate.text = "다음 두 달 동안 울릴 알람이 없어요"
            nextKind.visibility = View.GONE
            return
        }
        val t = Instant.ofEpochMilli(next.millis).atZone(ZoneId.systemDefault())
        nextTime.text = korTime(t.hour * 60 + t.minute)
        val today = LocalDate.now()
        val d = t.toLocalDate()
        val prefix = when (d) {
            today -> "오늘 · "
            today.plusDays(1) -> "내일 · "
            else -> ""
        }
        nextDate.text = prefix + t.format(DateTimeFormatter.ofPattern("M월 d일 EEEE", Locale.KOREAN))
        nextKind.visibility = View.VISIBLE
        nextKind.text = when (next.kind) {
            "출근 알람" -> "출근"
            "휴무날 알람" -> "쉬는 날"
            "공휴일 알람" -> "공휴일"
            "토요일 알람" -> "토요일"
            "일요일 알람" -> "일요일"
            "다시 울림" -> "다시 알림"
            "테스트 알람" -> "미리 듣기"
            else -> next.kind
        }
    }

    private fun refreshWarnings() {
        // 알람 자체가 안 울릴 수 있는 문제 (빨간 안내)
        val msgs = ArrayList<String>()
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS)
            != PackageManager.PERMISSION_GRANTED
        ) msgs.add("알림 권한이 꺼져 있어요")
        if (Build.VERSION.SDK_INT >= 31 &&
            !getSystemService(AlarmManager::class.java).canScheduleExactAlarms()
        ) msgs.add("정확한 알람 권한이 꺼져 있어요")
        if (!batteryOk(this)) msgs.add("배터리 사용이 제한돼 있어요")
        // 잠금화면 큰 알람 화면만 안 뜨는 문제 (파란 안내) - 앱 업데이트하면 안드로이드가 꺼버림
        val fsiOff = Build.VERSION.SDK_INT >= 34 &&
            !getSystemService(NotificationManager::class.java).canUseFullScreenIntent()

        val title = findViewById<TextView>(R.id.permWarnTitle)
        val action = findViewById<TextView>(R.id.permWarnAction)
        when {
            msgs.isNotEmpty() -> {
                permWarn.visibility = View.VISIBLE
                permWarn.setBackgroundResource(R.drawable.bg_warn)
                title.text = "알람이 안 울릴 수 있어요"
                title.setTextColor(c(R.color.red))
                action.setTextColor(c(R.color.red))
                if (fsiOff) msgs.add("잠금화면 알람 화면 권한이 꺼져 있어요")
                permWarnText.text = msgs.joinToString("\n")
            }
            fsiOff -> {
                permWarn.visibility = View.VISIBLE
                permWarn.setBackgroundResource(R.drawable.bg_notice)
                title.text = "잠금화면에 알람 화면이 안 떠요"
                title.setTextColor(c(R.color.blue))
                action.setTextColor(c(R.color.blue))
                permWarnText.text = "소리와 알림은 정상으로 울려요.\n앱을 업데이트하면 안드로이드가 이 권한을 꺼요."
            }
            else -> permWarn.visibility = View.GONE
        }
    }

    private fun fixPermission() {
        val pkg = Uri.parse("package:$packageName")
        val intent = when {
            Build.VERSION.SDK_INT >= 33 &&
                ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED ->
                Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                    .putExtra(Settings.EXTRA_APP_PACKAGE, packageName)
            Build.VERSION.SDK_INT >= 31 &&
                !getSystemService(AlarmManager::class.java).canScheduleExactAlarms() ->
                Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, pkg)
            Build.VERSION.SDK_INT >= 34 &&
                !getSystemService(NotificationManager::class.java).canUseFullScreenIntent() ->
                Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT, pkg)
            !batteryOk(this) -> {
                openBatterySettings(this); return
            }
            else -> Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, pkg)
        }
        try {
            startActivity(intent)
        } catch (_: Exception) {
            startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, pkg))
        }
    }

    // ------------------------------------------------------------ 달력

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    private fun renderCalendar() {
        monthTitle.text = "${shownMonth.year}년 ${shownMonth.monthValue}월"
        renderHolidayList()
        calendar.removeAllViews()
        val heads = listOf("일", "월", "화", "수", "목", "금", "토")
        for ((i, h) in heads.withIndex()) {
            calendar.addView(TextView(this).apply {
                text = h
                gravity = Gravity.CENTER
                textSize = 13f
                setTextColor(
                    when (i) {
                        0 -> c(R.color.red)
                        6 -> c(R.color.blue)
                        else -> c(R.color.text3)
                    }
                )
            }, cellParams(dp(24)))
        }
        val off = prefs.offDays(shownMonth)
        val firstDow = shownMonth.atDay(1).dayOfWeek.value % 7 // 일요일 = 0
        val today = LocalDate.now()
        repeat(firstDow) { calendar.addView(View(this), cellParams(dp(46))) }
        for (d in 1..shownMonth.lengthOfMonth()) {
            val date = shownMonth.atDay(d)
            val isOff = d in off
            val holiday = prefs.holidayName(date)
            val col = (firstDow + d - 1) % 7
            val (mins, _) = AlarmScheduler.dayPlan(prefs, date)
            val sub = when {
                isOff -> if (mins != null) "휴무 " + shortTime(mins) else "휴무"
                else -> shortTime(mins ?: prefs.workMinutes)
            }
            val cell = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                background = GradientDrawable().apply {
                    cornerRadius = dp(12).toFloat()
                    setColor(if (isOff) c(R.color.blueLight) else Color.TRANSPARENT)
                }
                val num = TextView(this@MainActivity).apply {
                    text = "$d"
                    gravity = Gravity.CENTER
                    textSize = 14f
                    setTypeface(typeface, if (date == today || isOff) Typeface.BOLD else Typeface.NORMAL)
                    setTextColor(
                        when {
                            isOff -> c(R.color.blue)
                            col == 0 || holiday != null -> c(R.color.red)
                            col == 6 -> c(R.color.blue)
                            else -> c(R.color.text1)
                        }
                    )
                    if (date == today) {
                        background = GradientDrawable().apply {
                            shape = GradientDrawable.OVAL
                            setColor(c(R.color.text1))
                        }
                        setTextColor(Color.WHITE)
                        val s = dp(24)
                        layoutParams = LinearLayout.LayoutParams(s, s)
                    }
                }
                addView(num)
                addView(TextView(this@MainActivity).apply {
                    text = sub
                    gravity = Gravity.CENTER
                    textSize = 10f
                    setTextColor(
                        when {
                            isOff -> c(R.color.blue)
                            holiday != null && prefs.holidayOn -> c(R.color.red)
                            else -> c(R.color.text3)
                        }
                    )
                    setPadding(0, dp(1), 0, 0)
                })
                setOnClickListener {
                    val s = prefs.offDays(shownMonth).toMutableSet()
                    if (!s.add(d)) s.remove(d)
                    prefs.setOffDays(shownMonth, s)
                    renderCalendar()
                    reschedule()
                }
                setOnLongClickListener {
                    val was = holiday
                    prefs.toggleHoliday(date)
                    Toast.makeText(
                        this@MainActivity,
                        if (was != null) "${date.monthValue}월 ${d}일 공휴일에서 뺐어요"
                        else "${date.monthValue}월 ${d}일을 공휴일로 넣었어요",
                        Toast.LENGTH_SHORT
                    ).show()
                    renderCalendar()
                    reschedule()
                    true
                }
            }
            calendar.addView(cell, cellParams(dp(46)))
        }
    }

    /** 이번 달 공휴일 목록 한 줄로 */
    private fun renderHolidayList() {
        val tv = findViewById<TextView>(R.id.holidayList)
        val items = (1..shownMonth.lengthOfMonth()).mapNotNull { d ->
            prefs.holidayName(shownMonth.atDay(d))?.let { d to it }
        }
        if (items.isEmpty()) {
            tv.visibility = View.GONE
            return
        }
        // 같은 이름이 이어지면 묶기 (예: 24~26일 추석)
        val parts = ArrayList<String>()
        var i = 0
        while (i < items.size) {
            var j = i
            while (j + 1 < items.size && items[j + 1].second == items[i].second && items[j + 1].first == items[j].first + 1) j++
            val range = if (i == j) "${items[i].first}일" else "${items[i].first}~${items[j].first}일"
            parts.add("$range ${items[i].second}")
            i = j + 1
        }
        tv.text = "공휴일 · " + parts.joinToString(", ")
        tv.visibility = View.VISIBLE
    }

    private fun cellParams(h: Int) = GridLayout.LayoutParams(
        GridLayout.spec(GridLayout.UNDEFINED), GridLayout.spec(GridLayout.UNDEFINED, 1f)
    ).apply {
        width = 0
        height = h
        setMargins(dp(2), dp(1), dp(2), dp(1))
    }

    // ------------------------------------------------------------ 결과 상자

    private fun showResult(title: String, body: String, error: Boolean) {
        resultBox.visibility = View.VISIBLE
        resultTitle.text = title
        resultTitle.setTextColor(c(if (error) R.color.red else R.color.text1))
        resultBody.text = body
        resultBody.visibility = if (body.isEmpty()) View.GONE else View.VISIBLE
    }

    // ------------------------------------------------------------ 사진 읽기

    private fun decode(uri: Uri): Bitmap {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        contentResolver.openInputStream(uri).use { BitmapFactory.decodeStream(it, null, bounds) }
        var sample = 1
        while (max(bounds.outWidth, bounds.outHeight) / sample > 4096) sample *= 2
        val opts = BitmapFactory.Options().apply {
            inSampleSize = sample
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        var bmp = contentResolver.openInputStream(uri).use { BitmapFactory.decodeStream(it, null, opts) }
            ?: throw IllegalStateException("사진을 열 수 없어요")
        val rot = try {
            contentResolver.openInputStream(uri).use { ExifInterface(it!!).rotationDegrees }
        } catch (_: Exception) {
            0
        }
        if (rot != 0) {
            val m = Matrix().apply { postRotate(rot.toFloat()) }
            bmp = Bitmap.createBitmap(bmp, 0, 0, bmp.width, bmp.height, m, true)
        }
        return bmp
    }

    private fun ocr(b: Bitmap) = Tasks.await(recognizer.process(InputImage.fromBitmap(b, 0)))

    private fun progress(msg: String) = runOnUiThread { pickBtn.text = msg }

    private fun processImage(uri: Uri) {
        val keyword = prefs.name.trim()
        if (keyword.isEmpty()) {
            Toast.makeText(this, "휴무표에서 찾을 이름을 먼저 입력해 주세요", Toast.LENGTH_SHORT).show()
            startActivity(Intent(this, SettingsActivity::class.java))
            return
        }
        pickBtn.isEnabled = false
        pickBtn.text = "휴무표 읽는 중..."
        showResult("휴무표를 읽고 있어요", "작은 글씨는 확대해서 여러 번 읽어요. 10초쯤 걸릴 수 있어요.", false)
        hideChips()
        val fallbackYm = shownMonth
        val savedBar = prefs.savedBar

        bg.execute {
            try {
                val full = decode(uri)
                val texts = StringBuilder()

                // 1) 사진 그대로
                progress("휴무표 읽는 중 (1/3)")
                val t1 = ocr(full)
                texts.append(t1.text).append('\n')
                var boxes = ScheduleParser.boxes(t1)

                // 2) 글씨가 작으면: 사진을 조각내서 확대해 읽기
                if (ScheduleParser.buildGeometry(boxes) == null || ScheduleParser.countNumbers(boxes) < 20) {
                    val landscape = full.width > full.height
                    val cols = if (landscape) 3 else 2
                    val rows = if (landscape) 2 else 3
                    val tw = full.width / cols.toFloat()
                    val th = full.height / rows.toFloat()
                    var n = 0
                    for (r in 0 until rows) for (c in 0 until cols) {
                        n++
                        progress("확대해서 읽는 중 ($n/${rows * cols})")
                        val l = max(0, (c * tw - tw * 0.12f).toInt())
                        val t = max(0, (r * th - th * 0.12f).toInt())
                        val rr = kotlin.math.min(full.width, ((c + 1) * tw + tw * 0.12f).toInt())
                        val bb = kotlin.math.min(full.height, ((r + 1) * th + th * 0.12f).toInt())
                        if (rr - l < 20 || bb - t < 20) continue
                        val scale = (2000f / max(rr - l, bb - t)).coerceIn(1f, 4f)
                        val tile = Bitmap.createBitmap(full, l, t, rr - l, bb - t)
                        val big = Bitmap.createScaledBitmap(tile, ((rr - l) * scale).toInt(), ((bb - t) * scale).toInt(), true)
                        val tt = ocr(big)
                        texts.append(tt.text).append('\n')
                        boxes = ScheduleParser.merge(boxes, ScheduleParser.boxes(tt, scale, l, t))
                        if (big !== tile) big.recycle()
                        if (tile !== full) tile.recycle()
                    }
                }

                // 3) 달력 부분만 크게 키워서 한 번 더 (이름 글자 읽기용)
                val geo = ScheduleParser.buildGeometry(boxes)
                if (geo != null) {
                    progress("휴무표 읽는 중 (3/3)")
                    val reg = geo.region()
                    if (reg.intersect(Rect(0, 0, full.width, full.height)) && reg.width() > 50 && reg.height() > 50) {
                        val crop = Bitmap.createBitmap(full, reg.left, reg.top, reg.width(), reg.height())
                        val scale = (2800f / reg.width()).coerceIn(1f, 4f)
                        val big = Bitmap.createScaledBitmap(
                            crop, (crop.width * scale).toInt(), (crop.height * scale).toInt(), true
                        )
                        val t3 = ocr(big)
                        texts.append(t3.text)
                        boxes = ScheduleParser.merge(boxes, ScheduleParser.boxes(t3, scale, reg.left, reg.top))
                        if (big !== crop) big.recycle()
                        if (crop !== full) crop.recycle()
                    }
                }

                val ym = ScheduleParser.findYearMonth(texts.toString())
                val result = ScheduleParser.parse(boxes, full, keyword, ym ?: fallbackYm, savedBar)
                runOnUiThread { applyResult(full, ym ?: fallbackYm, ym != null, result) }
            } catch (e: Exception) {
                runOnUiThread {
                    resetPickButton()
                    showResult("사진을 읽지 못했어요", e.message ?: "", true)
                }
            }
        }
    }

    private fun resetPickButton() {
        pickBtn.isEnabled = true
        pickBtn.text = "휴무표 사진 올리기"
    }

    private fun hideChips() {
        findViewById<View>(R.id.colorLabel).visibility = View.GONE
        findViewById<View>(R.id.colorScroll).visibility = View.GONE
    }

    private var lastResult: ScheduleParser.Result? = null
    private var lastBitmap: Bitmap? = null

    private fun applyResult(bmp: Bitmap, ym: YearMonth, ymFound: Boolean, r: ScheduleParser.Result) {
        resetPickButton()
        shownMonth = ym
        lastResult = r
        lastBitmap = bmp
        if (!r.gridFound) {
            hideChips()
            showResult(
                "달력을 찾지 못했어요",
                "날짜 숫자를 ${r.numbersFound}개밖에 못 읽었어요.\n" +
                    "휴무표가 화면에 꽉 차게, 흔들리지 않게 다시 찍어 주세요.\n아니면 위 달력에서 쉬는 날을 직접 눌러도 돼요.",
                true
            )
            renderCalendar()
            return
        }
        // 이름 글자에서 색을 뽑았으면 다음을 위해 기억
        r.barFromName?.let { prefs.savedBar = it }
        prefs.setOffDays(ym, r.offDays)
        showSummary(ym, ymFound, r.offDays, r.barUsed == null && r.textDays.isEmpty())
        showChips(r)
        renderCalendar()
        reschedule()
    }

    private fun showSummary(ym: YearMonth, ymFound: Boolean, off: Set<Int>, needColor: Boolean) {
        if (needColor) {
            showResult(
                "이름 글자를 읽지 못했어요",
                "아래에서 내 막대 색을 눌러 주세요. 한 번 고르면 다음부터는 자동으로 찾아요.",
                true
            )
            return
        }
        val title = if (off.isEmpty()) "${ym.monthValue}월에 '${prefs.name}' 휴무를 찾지 못했어요"
        else "${ym.monthValue}월 휴무 ${off.size}일을 찾았어요"
        val sb = StringBuilder()
        if (off.isNotEmpty()) sb.append(off.sorted().joinToString(", ") + "일\n")
        if (!ymFound) sb.append("사진에서 몇 월인지 읽지 못해서 ${ym.monthValue}월로 넣었어요.\n")
        sb.append("틀리면 달력에서 눌러 고치거나, 아래에서 내 막대 색을 다시 골라 주세요.")
        showResult(title, sb.toString(), false)
    }

    /** 사진에서 찾은 막대 색들을 동그라미로 보여주고, 누르면 그 색으로 다시 찾기 */
    private fun showChips(r: ScheduleParser.Result) {
        val box = findViewById<LinearLayout>(R.id.colorChips)
        box.removeAllViews()
        if (r.candidates.isEmpty()) {
            hideChips(); return
        }
        findViewById<View>(R.id.colorLabel).visibility = View.VISIBLE
        findViewById<View>(R.id.colorScroll).visibility = View.VISIBLE
        val used = r.barUsed
        for (cand in r.candidates) {
            val selected = used != null && ScheduleParser.similar(used, cand.color)
            val chip = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(10), dp(7), dp(14), dp(7))
                background = GradientDrawable().apply {
                    cornerRadius = dp(100).toFloat()
                    setColor(Color.WHITE)
                    setStroke(dp(if (selected) 2 else 1), if (selected) c(R.color.blue) else Color.parseColor("#E5E8EB"))
                }
                addView(View(this@MainActivity).apply {
                    background = GradientDrawable().apply {
                        shape = GradientDrawable.OVAL
                        setColor(cand.color.display())
                    }
                }, LinearLayout.LayoutParams(dp(18), dp(18)))
                addView(TextView(this@MainActivity).apply {
                    text = "${cand.days.size}일"
                    textSize = 14f
                    setTextColor(if (selected) c(R.color.blue) else c(R.color.text2))
                    setTypeface(typeface, if (selected) Typeface.BOLD else Typeface.NORMAL)
                    setPadding(dp(6), 0, 0, 0)
                })
                setOnClickListener { pickColor(cand) }
            }
            box.addView(chip, LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { marginEnd = dp(8) })
        }
    }

    private fun pickColor(cand: ScheduleParser.Candidate) {
        val r = lastResult ?: return
        val bmp = lastBitmap ?: return
        val cells = r.cells ?: return
        prefs.savedBar = cand.color
        val colorDays = ScheduleParser.daysWithColor(bmp, cells, cand.color, r.textDays)
        val off = HashSet<Int>().apply { addAll(r.textDays); addAll(colorDays) }
        val nr = r.copy(offDays = off, colorDays = colorDays, barUsed = cand.color)
        lastResult = nr
        prefs.setOffDays(cells.ym, off)
        shownMonth = cells.ym
        showSummary(cells.ym, true, off, false)
        showChips(nr)
        renderCalendar()
        reschedule()
    }
}
