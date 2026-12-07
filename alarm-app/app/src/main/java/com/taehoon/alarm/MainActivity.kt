package com.taehoon.alarm

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationManager
import android.app.TimePickerDialog
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Rect
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.provider.Settings
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.GridLayout
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.content.IntentCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.exifinterface.media.ExifInterface
import com.google.android.gms.tasks.Tasks
import com.google.android.material.materialswitch.MaterialSwitch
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
    private lateinit var offSwitch: MaterialSwitch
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

    private val pickSound = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { res ->
        if (res.resultCode == RESULT_OK) {
            val uri = res.data?.let {
                IntentCompat.getParcelableExtra(it, RingtoneManager.EXTRA_RINGTONE_PICKED_URI, Uri::class.java)
            }
            prefs.soundUri = uri?.toString() ?: ""
            refreshSettings()
        }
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
        offSwitch = findViewById(R.id.offSwitch)
        pickBtn = findViewById(R.id.pickBtn)
        resultBox = findViewById(R.id.resultBox)
        resultTitle = findViewById(R.id.resultTitle)
        resultBody = findViewById(R.id.resultBody)

        // 상태바/내비게이션바 영역만큼 여백
        val scroll = findViewById<View>(R.id.scroll)
        val bottomBar = findViewById<View>(R.id.bottomBar)
        val scrollBottom = scroll.paddingBottom
        val barBottom = bottomBar.paddingBottom
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.root)) { _, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            scroll.setPadding(0, bars.top, 0, scrollBottom + bars.bottom)
            bottomBar.setPadding(
                bottomBar.paddingLeft, bottomBar.paddingTop, bottomBar.paddingRight, barBottom + bars.bottom
            )
            insets
        }

        findViewById<View>(R.id.rowName).setOnClickListener { editName() }
        findViewById<View>(R.id.rowWork).setOnClickListener { pickTime(true) }
        findViewById<View>(R.id.rowOff).setOnClickListener {
            if (prefs.offAlarmOn) pickTime(false) else offSwitch.isChecked = true
        }
        offSwitch.isChecked = prefs.offAlarmOn
        offSwitch.setOnCheckedChangeListener { _, on ->
            prefs.offAlarmOn = on
            refreshSettings(); renderCalendar(); reschedule()
        }
        findViewById<View>(R.id.rowSound).setOnClickListener { openSoundPicker() }
        findViewById<View>(R.id.rowRing).setOnClickListener { pickRingMinutes() }
        findViewById<View>(R.id.rowRepeat).setOnClickListener { pickRepeat() }
        findViewById<View>(R.id.rowTest).setOnClickListener {
            prefs.testAt = System.currentTimeMillis() + 10_000L
            reschedule()
            Toast.makeText(this, "10초 뒤에 울려요. 화면을 꺼 두고 확인해 보세요.", Toast.LENGTH_LONG).show()
        }
        findViewById<View>(R.id.rowBattery).setOnClickListener { openBatterySettings() }
        permWarn.setOnClickListener { fixPermission() }

        pickBtn.setOnClickListener {
            pickImage.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
        }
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

        refreshSettings()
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
        reschedule()
    }

    private fun handleShare(i: Intent?) {
        if (i?.action == Intent.ACTION_SEND) {
            val uri = IntentCompat.getParcelableExtra(i, Intent.EXTRA_STREAM, Uri::class.java)
            if (uri != null) processImage(uri)
            i.action = null
        }
    }

    // ------------------------------------------------------------ 표시 형식

    /** 420 → "오전 7:00" */
    private fun korTime(m: Int): String {
        val h = m / 60; val mm = m % 60
        val h12 = if (h % 12 == 0) 12 else h % 12
        return (if (h < 12) "오전 " else "오후 ") + "%d:%02d".format(h12, mm)
    }

    /** 달력 칸에 들어갈 짧은 시간 "7:00" */
    private fun shortTime(m: Int) = "%d:%02d".format(m / 60, m % 60)

    // ------------------------------------------------------------ 설정

    private fun refreshSettings() {
        findViewById<TextView>(R.id.valName).text = prefs.name.ifEmpty { "입력해 주세요" }
        findViewById<TextView>(R.id.valWork).text = korTime(prefs.workMinutes)
        findViewById<TextView>(R.id.valOff).text =
            if (prefs.offAlarmOn) korTime(prefs.offMinutes) + "에 울려요" else "쉬는 날은 알람이 울리지 않아요"
        findViewById<TextView>(R.id.valSound).text = soundTitle()
        findViewById<TextView>(R.id.valRing).text = "${prefs.ringMinutes}분"
        findViewById<TextView>(R.id.valRepeat).text =
            if (prefs.repeatMax == 0) "안 함" else "${prefs.repeatGap}분 뒤 · ${prefs.repeatMax}번"
    }

    private fun editName() {
        val pad = (20 * resources.displayMetrics.density).toInt()
        val edit = EditText(this).apply {
            setText(prefs.name)
            inputType = InputType.TYPE_CLASS_TEXT
            setSelection(text.length)
        }
        val box = FrameLayout(this).apply {
            setPadding(pad, pad / 2, pad, 0)
            addView(edit)
        }
        AlertDialog.Builder(this)
            .setTitle("휴무표에서 찾을 이름")
            .setMessage("휴무표에 적히는 그대로 입력해 주세요")
            .setView(box)
            .setPositiveButton("확인") { _, _ ->
                prefs.name = edit.text.toString().trim()
                refreshSettings()
            }
            .setNegativeButton("취소", null)
            .show()
    }

    private fun pickTime(work: Boolean) {
        val cur = if (work) prefs.workMinutes else prefs.offMinutes
        TimePickerDialog(this, { _, h, m ->
            val v = h * 60 + m
            if (work) prefs.workMinutes = v else prefs.offMinutes = v
            refreshSettings(); renderCalendar(); reschedule()
        }, cur / 60, cur % 60, false).show()
    }

    private fun pickRingMinutes() {
        val opts = intArrayOf(1, 3, 5, 10, 15)
        val labels = opts.map { "${it}분" }.toTypedArray()
        AlertDialog.Builder(this)
            .setTitle("한 번 울릴 때 몇 분 울릴까요?")
            .setSingleChoiceItems(labels, opts.indexOf(prefs.ringMinutes)) { d, which ->
                prefs.ringMinutes = opts[which]
                refreshSettings(); d.dismiss()
            }
            .setNegativeButton("취소", null)
            .show()
    }

    private fun pickRepeat() {
        // (간격 분, 횟수)
        val opts = listOf(0 to 0, 5 to 3, 5 to 5, 10 to 3, 3 to 5)
        val labels = opts.map { (g, n) -> if (n == 0) "안 함" else "${g}분 뒤 다시 · 최대 ${n}번" }.toTypedArray()
        val cur = opts.indexOfFirst { it.first == prefs.repeatGap && it.second == prefs.repeatMax }
            .let { if (prefs.repeatMax == 0) 0 else it }
        AlertDialog.Builder(this)
            .setTitle("못 끄면 다시 울리기")
            .setSingleChoiceItems(labels, cur) { d, which ->
                val (g, n) = opts[which]
                if (n > 0) prefs.repeatGap = g
                prefs.repeatMax = n
                refreshSettings(); d.dismiss()
            }
            .setNegativeButton("취소", null)
            .show()
    }

    private fun currentSoundUri(): Uri? =
        prefs.soundUri.takeIf { it.isNotEmpty() }?.let { Uri.parse(it) }

    private fun soundTitle(): String {
        val uri = currentSoundUri() ?: return "기본 알람음"
        return try {
            RingtoneManager.getRingtone(this, uri)?.getTitle(this) ?: "선택한 소리"
        } catch (_: Exception) {
            "선택한 소리"
        }
    }

    private fun openSoundPicker() {
        val i = Intent(RingtoneManager.ACTION_RINGTONE_PICKER).apply {
            putExtra(RingtoneManager.EXTRA_RINGTONE_TYPE, RingtoneManager.TYPE_ALARM)
            putExtra(RingtoneManager.EXTRA_RINGTONE_TITLE, "알람음")
            putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_DEFAULT, true)
            putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_SILENT, false)
            putExtra(
                RingtoneManager.EXTRA_RINGTONE_DEFAULT_URI,
                RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
            )
            putExtra(RingtoneManager.EXTRA_RINGTONE_EXISTING_URI, currentSoundUri())
        }
        try {
            pickSound.launch(i)
        } catch (_: Exception) {
            Toast.makeText(this, "알람음 목록을 열 수 없어요", Toast.LENGTH_SHORT).show()
        }
    }

    private fun batteryOk(): Boolean =
        getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(packageName)

    @android.annotation.SuppressLint("BatteryLife")
    private fun openBatterySettings() {
        val pkg = Uri.parse("package:$packageName")
        if (!batteryOk()) {
            // "백그라운드에서 계속 실행할까요?" → 허용하면 갤럭시에서 '제한 없음'으로 바뀜
            try {
                startActivity(Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, pkg))
                return
            } catch (_: Exception) {
            }
        }
        Toast.makeText(this, "배터리 → '제한 없음'을 선택해 주세요", Toast.LENGTH_LONG).show()
        try {
            startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, pkg))
        } catch (_: Exception) {
        }
    }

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
            "다시 울림" -> "다시 알림"
            "테스트 알람" -> "미리 듣기"
            else -> next.kind
        }
    }

    private fun refreshWarnings() {
        val battery = batteryOk()
        findViewById<TextView>(R.id.valBattery).apply {
            text = if (battery) "제한 없음" else "확인 필요"
            setTextColor(c(if (battery) R.color.blue else R.color.red))
        }
        val msgs = ArrayList<String>()
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS)
            != PackageManager.PERMISSION_GRANTED
        ) msgs.add("알림 권한이 꺼져 있어요")
        if (Build.VERSION.SDK_INT >= 31 &&
            !getSystemService(AlarmManager::class.java).canScheduleExactAlarms()
        ) msgs.add("정확한 알람 권한이 꺼져 있어요")
        if (Build.VERSION.SDK_INT >= 34 &&
            !getSystemService(NotificationManager::class.java).canUseFullScreenIntent()
        ) msgs.add("잠금화면 알람 권한이 꺼져 있어요")
        if (msgs.isEmpty()) {
            permWarn.visibility = View.GONE
        } else {
            permWarn.visibility = View.VISIBLE
            permWarnText.text = msgs.joinToString("\n")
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
            Build.VERSION.SDK_INT >= 34 ->
                Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT, pkg)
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
            }, cellParams(dp(30)))
        }
        val off = prefs.offDays(shownMonth)
        val firstDow = shownMonth.atDay(1).dayOfWeek.value % 7 // 일요일 = 0
        val today = LocalDate.now()
        repeat(firstDow) { calendar.addView(View(this), cellParams(dp(56))) }
        for (d in 1..shownMonth.lengthOfMonth()) {
            val date = shownMonth.atDay(d)
            val isOff = d in off
            val col = (firstDow + d - 1) % 7
            val sub = when {
                !isOff -> shortTime(prefs.workMinutes)
                prefs.offAlarmOn -> "휴무 " + shortTime(prefs.offMinutes)
                else -> "휴무"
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
                    textSize = 15f
                    setTypeface(typeface, if (date == today || isOff) Typeface.BOLD else Typeface.NORMAL)
                    setTextColor(
                        when {
                            isOff -> c(R.color.blue)
                            col == 0 -> c(R.color.red)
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
                        val s = dp(26)
                        layoutParams = LinearLayout.LayoutParams(s, s)
                    }
                }
                addView(num)
                addView(TextView(this@MainActivity).apply {
                    text = sub
                    gravity = Gravity.CENTER
                    textSize = 10.5f
                    setTextColor(if (isOff) c(R.color.blue) else c(R.color.text3))
                    setPadding(0, dp(2), 0, 0)
                })
                setOnClickListener {
                    val s = prefs.offDays(shownMonth).toMutableSet()
                    if (!s.add(d)) s.remove(d)
                    prefs.setOffDays(shownMonth, s)
                    renderCalendar()
                    reschedule()
                }
            }
            calendar.addView(cell, cellParams(dp(56)))
        }
    }

    private fun cellParams(h: Int) = GridLayout.LayoutParams(
        GridLayout.spec(GridLayout.UNDEFINED), GridLayout.spec(GridLayout.UNDEFINED, 1f)
    ).apply {
        width = 0
        height = h
        setMargins(dp(2), dp(2), dp(2), dp(2))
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

    private fun processImage(uri: Uri) {
        val keyword = prefs.name.trim()
        if (keyword.isEmpty()) {
            Toast.makeText(this, "휴무표에서 찾을 이름을 먼저 입력해 주세요", Toast.LENGTH_SHORT).show()
            editName()
            return
        }
        pickBtn.isEnabled = false
        pickBtn.text = "휴무표 읽는 중..."
        showResult("휴무표를 읽고 있어요", "잠시만 기다려 주세요", false)
        val fallbackYm = shownMonth

        bg.execute {
            try {
                val full = decode(uri)
                val t1 = Tasks.await(recognizer.process(InputImage.fromBitmap(full, 0)))
                var ym = ScheduleParser.findYearMonth(t1.text)
                var result = ScheduleParser.parse(t1, full, keyword, ym ?: fallbackYm)

                // 달력 부분만 잘라 크게 키운 뒤 한 번 더 읽기 (작은 글씨용)
                val geo = ScheduleParser.buildGeometry(t1)
                if (geo != null) {
                    val reg = geo.region()
                    if (reg.intersect(Rect(0, 0, full.width, full.height)) && reg.width() > 50 && reg.height() > 50) {
                        val crop = Bitmap.createBitmap(full, reg.left, reg.top, reg.width(), reg.height())
                        val scale = (2800f / reg.width()).coerceIn(0.5f, 4f)
                        val big = Bitmap.createScaledBitmap(
                            crop, (crop.width * scale).toInt(), (crop.height * scale).toInt(), true
                        )
                        val t2 = Tasks.await(recognizer.process(InputImage.fromBitmap(big, 0)))
                        if (ym == null) ym = ScheduleParser.findYearMonth(t2.text)
                        val r2 = ScheduleParser.parse(t2, big, keyword, ym ?: fallbackYm)
                        if (ym != null && !result.gridFound) {
                            result = ScheduleParser.parse(t1, full, keyword, ym)
                        }
                        if (r2.gridFound && (r2.keywordHits >= result.keywordHits || !result.gridFound)) {
                            result = r2
                        }
                    }
                }
                val finalYm = ym ?: fallbackYm
                runOnUiThread { applyResult(finalYm, ym != null, result) }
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

    private fun applyResult(ym: YearMonth, ymFound: Boolean, r: ScheduleParser.Result) {
        resetPickButton()
        shownMonth = ym
        if (!r.gridFound) {
            showResult(
                "달력을 찾지 못했어요",
                "달력이 화면에 꽉 차게 다시 찍어 주세요.\n아니면 위 달력에서 쉬는 날을 직접 눌러도 돼요.",
                true
            )
            renderCalendar()
            return
        }
        prefs.setOffDays(ym, r.offDays)
        val title = if (r.offDays.isEmpty()) {
            "${ym.monthValue}월에 '${prefs.name}' 휴무를 찾지 못했어요"
        } else {
            "${ym.monthValue}월 휴무 ${r.offDays.size}일을 찾았어요"
        }
        val sb = StringBuilder()
        if (r.offDays.isNotEmpty()) sb.append(r.offDays.sorted().joinToString(", ") + "일\n")
        if (!ymFound) sb.append("사진에서 몇 월인지 읽지 못해서 ${ym.monthValue}월로 넣었어요.\n")
        sb.append("틀린 날짜가 있으면 달력에서 눌러 고쳐 주세요.")
        showResult(title, sb.toString(), false)
        renderCalendar()
        reschedule()
    }
}
