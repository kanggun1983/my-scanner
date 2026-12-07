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
import android.text.Editable
import android.text.TextWatcher
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.GridLayout
import android.widget.ImageView
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.content.IntentCompat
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
    private lateinit var status: TextView
    private lateinit var nextAlarm: TextView
    private lateinit var permWarn: TextView
    private lateinit var workTime: TextView
    private lateinit var offTime: TextView
    private lateinit var offSwitch: MaterialSwitch
    private lateinit var pickBtn: Button
    private lateinit var preview: ImageView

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
            updateSoundName()
        }
    }

    private val askNoti = registerForActivityResult(ActivityResultContracts.RequestPermission()) {
        refreshWarnings()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)
        prefs = Prefs(this)

        calendar = findViewById(R.id.calendar)
        monthTitle = findViewById(R.id.monthTitle)
        status = findViewById(R.id.status)
        nextAlarm = findViewById(R.id.nextAlarm)
        permWarn = findViewById(R.id.permWarn)
        workTime = findViewById(R.id.workTime)
        offTime = findViewById(R.id.offTime)
        offSwitch = findViewById(R.id.offSwitch)
        pickBtn = findViewById(R.id.pickBtn)
        preview = findViewById(R.id.preview)

        val nameEdit = findViewById<EditText>(R.id.nameEdit)
        nameEdit.setText(prefs.name)
        nameEdit.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun afterTextChanged(s: Editable?) {
                prefs.name = s?.toString()?.trim().orEmpty()
            }
        })

        workTime.text = fmtMin(prefs.workMinutes)
        offTime.text = fmtMin(prefs.offMinutes)
        offSwitch.isChecked = prefs.offAlarmOn
        updateOffTimeLook()

        findViewById<View>(R.id.workTimeRow).setOnClickListener { pickTime(true) }
        workTime.setOnClickListener { pickTime(true) }
        offTime.setOnClickListener { pickTime(false) }
        offSwitch.setOnCheckedChangeListener { _, on ->
            prefs.offAlarmOn = on
            updateOffTimeLook()
            reschedule()
        }

        pickBtn.setOnClickListener {
            pickImage.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
        }
        findViewById<Button>(R.id.prevBtn).setOnClickListener {
            shownMonth = shownMonth.minusMonths(1); renderCalendar()
        }
        findViewById<Button>(R.id.nextBtn).setOnClickListener {
            shownMonth = shownMonth.plusMonths(1); renderCalendar()
        }
        findViewById<Button>(R.id.testBtn).setOnClickListener {
            prefs.testAt = System.currentTimeMillis() + 10_000L
            reschedule()
            Toast.makeText(this, "10초 뒤에 울려요. 화면 꺼도 됩니다.", Toast.LENGTH_LONG).show()
        }
        permWarn.setOnClickListener { fixPermission() }
        findViewById<View>(R.id.soundRow).setOnClickListener { openSoundPicker() }
        findViewById<Button>(R.id.batteryBtn).setOnClickListener { openBatterySettings() }
        updateSoundName()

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
        reschedule()
    }

    private fun handleShare(i: Intent?) {
        if (i?.action == Intent.ACTION_SEND) {
            val uri = IntentCompat.getParcelableExtra(i, Intent.EXTRA_STREAM, Uri::class.java)
            if (uri != null) processImage(uri)
            i.action = null
        }
    }

    // ------------------------------------------------------------ 시간 설정

    private fun fmtMin(m: Int) = "%02d:%02d".format(m / 60, m % 60)

    private fun updateOffTimeLook() {
        offTime.alpha = if (prefs.offAlarmOn) 1f else 0.3f
    }

    private fun pickTime(work: Boolean) {
        val cur = if (work) prefs.workMinutes else prefs.offMinutes
        TimePickerDialog(this, { _, h, m ->
            val v = h * 60 + m
            if (work) {
                prefs.workMinutes = v; workTime.text = fmtMin(v)
            } else {
                prefs.offMinutes = v; offTime.text = fmtMin(v)
                if (!prefs.offAlarmOn) { offSwitch.isChecked = true }
            }
            renderCalendar()
            reschedule()
        }, cur / 60, cur % 60, true).show()
    }

    // ------------------------------------------------------------ 소리 / 배터리

    private fun currentSoundUri(): Uri? =
        prefs.soundUri.takeIf { it.isNotEmpty() }?.let { Uri.parse(it) }

    private fun updateSoundName() {
        val tv = findViewById<TextView>(R.id.soundName)
        val uri = currentSoundUri()
        tv.text = if (uri == null) {
            "폰 기본 알람음"
        } else {
            try {
                RingtoneManager.getRingtone(this, uri)?.getTitle(this) ?: "선택한 소리"
            } catch (_: Exception) {
                "선택한 소리"
            }
        }
    }

    private fun openSoundPicker() {
        val i = Intent(RingtoneManager.ACTION_RINGTONE_PICKER).apply {
            putExtra(RingtoneManager.EXTRA_RINGTONE_TYPE, RingtoneManager.TYPE_ALARM)
            putExtra(RingtoneManager.EXTRA_RINGTONE_TITLE, "알람 소리 고르기")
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
            Toast.makeText(this, "소리 고르는 화면을 열 수 없어요", Toast.LENGTH_SHORT).show()
        }
    }

    private fun batteryOk(): Boolean =
        getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(packageName)

    private fun updateBatteryButton() {
        findViewById<Button>(R.id.batteryBtn).text =
            if (batteryOk()) "🔋 배터리: 제한 없음 ✅ (눌러서 다시 확인)"
            else "🔋 배터리 설정 (알람 꺼짐 방지) — 눌러서 켜기"
    }

    @android.annotation.SuppressLint("BatteryLife")
    private fun openBatterySettings() {
        val pkg = Uri.parse("package:$packageName")
        if (!batteryOk()) {
            // "백그라운드에서 계속 실행할까요?" → 허용 누르면 갤럭시에서 '제한 없음'이 됨
            try {
                startActivity(Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, pkg))
                return
            } catch (_: Exception) {
            }
        }
        Toast.makeText(
            this, "배터리 → '제한 없음'을 골라 주세요", Toast.LENGTH_LONG
        ).show()
        try {
            startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, pkg))
        } catch (_: Exception) {
        }
    }

    // ------------------------------------------------------------ 알람

    private fun reschedule() {
        val next = AlarmScheduler.scheduleNext(this)
        nextAlarm.text = if (next == null) {
            "다음 알람: 없음"
        } else {
            val t = Instant.ofEpochMilli(next.millis).atZone(ZoneId.systemDefault())
            "다음 알람: " + t.format(DateTimeFormatter.ofPattern("M월 d일 (E) HH:mm", Locale.KOREAN)) +
                "\n" + next.kind
        }
    }

    private fun refreshWarnings() {
        updateBatteryButton()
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
        ) msgs.add("잠금화면 전체화면 알람 권한이 꺼져 있어요")
        if (msgs.isEmpty()) {
            permWarn.visibility = View.GONE
        } else {
            permWarn.visibility = View.VISIBLE
            permWarn.text = "⚠ " + msgs.joinToString("\n⚠ ") + "\n→ 여기를 눌러서 켜 주세요"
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
                setTextColor(if (i == 0) Color.parseColor("#D32F2F") else if (i == 6) Color.parseColor("#1E4FD8") else Color.DKGRAY)
                setPadding(0, dp(4), 0, dp(4))
            }, cellParams(dp(28)))
        }
        val off = prefs.offDays(shownMonth)
        val firstDow = shownMonth.atDay(1).dayOfWeek.value % 7 // 일요일=0
        val today = LocalDate.now()
        repeat(firstDow) { calendar.addView(View(this), cellParams(dp(58))) }
        for (d in 1..shownMonth.lengthOfMonth()) {
            val date = shownMonth.atDay(d)
            val isOff = d in off
            val col = (firstDow + d - 1) % 7
            val alarm = when {
                !isOff -> fmtMin(prefs.workMinutes)
                prefs.offAlarmOn -> fmtMin(prefs.offMinutes)
                else -> "휴무"
            }
            val tv = TextView(this).apply {
                text = "$d\n$alarm"
                gravity = Gravity.CENTER
                textSize = 13f
                setTypeface(typeface, if (isOff) Typeface.BOLD else Typeface.NORMAL)
                val fg = when {
                    isOff -> Color.WHITE
                    col == 0 -> Color.parseColor("#D32F2F")
                    col == 6 -> Color.parseColor("#1E4FD8")
                    else -> Color.parseColor("#222222")
                }
                setTextColor(fg)
                background = GradientDrawable().apply {
                    cornerRadius = dp(6).toFloat()
                    setColor(if (isOff) Color.parseColor("#1E4FD8") else Color.parseColor("#F1F3F8"))
                    if (date == today) setStroke(dp(2), Color.parseColor("#FF9800"))
                }
                setOnClickListener {
                    val s = prefs.offDays(shownMonth).toMutableSet()
                    if (!s.add(d)) s.remove(d)
                    prefs.setOffDays(shownMonth, s)
                    renderCalendar()
                    reschedule()
                }
            }
            calendar.addView(tv, cellParams(dp(58)))
        }
    }

    private fun cellParams(h: Int) = GridLayout.LayoutParams(
        GridLayout.spec(GridLayout.UNDEFINED), GridLayout.spec(GridLayout.UNDEFINED, 1f)
    ).apply {
        width = 0
        height = h
        setMargins(dp(2), dp(2), dp(2), dp(2))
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
            Toast.makeText(this, "내 이름을 먼저 적어 주세요", Toast.LENGTH_SHORT).show()
            return
        }
        pickBtn.isEnabled = false
        status.setTextColor(Color.parseColor("#555555"))
        status.text = "사진 읽는 중... (몇 초 걸려요)"
        val fallbackYm = shownMonth

        bg.execute {
            try {
                val full = decode(uri)
                val t1 = Tasks.await(recognizer.process(InputImage.fromBitmap(full, 0)))
                var ym = ScheduleParser.findYearMonth(t1.text)
                var result = ScheduleParser.parse(t1, full, keyword, ym ?: fallbackYm)

                // 달력 부분만 잘라서 크게 키운 뒤 한 번 더 읽기 (작은 글씨용)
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
                runOnUiThread { applyResult(full, finalYm, ym != null, result) }
            } catch (e: Exception) {
                runOnUiThread {
                    pickBtn.isEnabled = true
                    status.setTextColor(Color.parseColor("#B00020"))
                    status.text = "사진을 읽지 못했어요: ${e.message}"
                }
            }
        }
    }

    private fun applyResult(bmp: Bitmap, ym: YearMonth, ymFound: Boolean, r: ScheduleParser.Result) {
        pickBtn.isEnabled = true
        preview.setImageBitmap(bmp)
        preview.visibility = View.VISIBLE
        shownMonth = ym
        val name = prefs.name
        if (!r.gridFound) {
            status.setTextColor(Color.parseColor("#B00020"))
            status.text = "달력 칸을 못 찾았어요 😢\n사진을 더 가깝고 선명하게(달력이 화면 가득) 다시 찍어 보거나, " +
                "아래 달력에서 휴무날을 직접 눌러 주세요."
            renderCalendar()
            return
        }
        prefs.setOffDays(ym, r.offDays)
        val days = r.offDays.sorted().joinToString(", ") { "${it}일" }
        val sb = StringBuilder()
        sb.append("✅ ${ym.year}년 ${ym.monthValue}월")
        if (!ymFound) sb.append(" (사진에서 몇 월인지 못 읽어서 보고 있던 달로 넣었어요)")
        sb.append("\n'$name' 휴무 ${r.offDays.size}일: ")
        sb.append(if (days.isEmpty()) "없음" else days)
        sb.append("\n(글자로 찾음 ${r.textDays.size}일 · 색으로 찾음 ${r.colorDays.size}일)")
        sb.append("\n아래 달력이 맞는지 꼭 확인하고, 틀린 날은 눌러서 고치세요.")
        status.setTextColor(Color.parseColor("#1B5E20"))
        status.text = sb.toString()
        renderCalendar()
        reschedule()
    }
}
