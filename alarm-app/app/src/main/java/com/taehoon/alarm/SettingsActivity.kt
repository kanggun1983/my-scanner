package com.taehoon.alarm

import android.app.TimePickerDialog
import android.content.Intent
import android.net.Uri
import android.media.RingtoneManager
import android.os.Bundle
import android.os.PowerManager
import android.provider.Settings
import android.text.InputType
import android.view.View
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import android.widget.LinearLayout
import android.widget.NumberPicker
import android.view.Gravity
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.content.IntentCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.google.android.material.materialswitch.MaterialSwitch

class SettingsActivity : AppCompatActivity() {

    private lateinit var prefs: Prefs
    private lateinit var offSwitch: MaterialSwitch
    private lateinit var holidaySwitch: MaterialSwitch
    private lateinit var satSwitch: MaterialSwitch
    private lateinit var sunSwitch: MaterialSwitch

    private val pickSound = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { res ->
        if (res.resultCode == RESULT_OK) {
            val uri = res.data?.let {
                IntentCompat.getParcelableExtra(it, RingtoneManager.EXTRA_RINGTONE_PICKED_URI, Uri::class.java)
            }
            prefs.soundUri = uri?.toString() ?: ""
            refresh()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        edgeToEdge(lightBackground = true)
        setContentView(R.layout.activity_settings)
        prefs = Prefs(this)

        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.root)) { v, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.setPadding(0, bars.top, 0, 0)
            findViewById<View>(R.id.scroll).setPadding(0, 0, 0, bars.bottom)
            insets
        }

        findViewById<View>(R.id.backBtn).setOnClickListener { finish() }

        offSwitch = findViewById(R.id.offSwitch)
        holidaySwitch = findViewById(R.id.holidaySwitch)
        satSwitch = findViewById(R.id.satSwitch)
        sunSwitch = findViewById(R.id.sunSwitch)
        findViewById<View>(R.id.rowSat).setOnClickListener {
            if (prefs.satOn) pickTime(Kind.SAT) else satSwitch.isChecked = true
        }
        findViewById<View>(R.id.rowSun).setOnClickListener {
            if (prefs.sunOn) pickTime(Kind.SUN) else sunSwitch.isChecked = true
        }
        satSwitch.isChecked = prefs.satOn
        satSwitch.setOnCheckedChangeListener { _, on -> prefs.satOn = on; changed() }
        sunSwitch.isChecked = prefs.sunOn
        sunSwitch.setOnCheckedChangeListener { _, on -> prefs.sunOn = on; changed() }

        findViewById<View>(R.id.rowName).setOnClickListener { editName() }
        findViewById<View>(R.id.rowWork).setOnClickListener { pickTime(Kind.WORK) }
        findViewById<View>(R.id.rowHoliday).setOnClickListener {
            if (prefs.holidayOn) pickTime(Kind.HOLIDAY) else holidaySwitch.isChecked = true
        }
        findViewById<View>(R.id.rowOff).setOnClickListener {
            if (prefs.offAlarmOn) pickTime(Kind.OFF) else offSwitch.isChecked = true
        }
        holidaySwitch.isChecked = prefs.holidayOn
        holidaySwitch.setOnCheckedChangeListener { _, on ->
            prefs.holidayOn = on; changed()
        }
        offSwitch.isChecked = prefs.offAlarmOn
        offSwitch.setOnCheckedChangeListener { _, on ->
            prefs.offAlarmOn = on; changed()
        }
        findViewById<View>(R.id.rowSound).setOnClickListener { openSoundPicker() }
        findViewById<View>(R.id.rowRing).setOnClickListener { pickRingMinutes() }
        findViewById<View>(R.id.rowRepeat).setOnClickListener { pickRepeat() }
        findViewById<View>(R.id.rowTest).setOnClickListener {
            prefs.testAt = System.currentTimeMillis() + 10_000L
            AlarmScheduler.scheduleNext(this)
            Toast.makeText(this, "10초 뒤에 울려요. 화면을 꺼 두고 확인해 보세요.", Toast.LENGTH_LONG).show()
        }
        findViewById<View>(R.id.rowBattery).setOnClickListener { openBatterySettings(this) }
        refresh()
    }

    override fun onResume() {
        super.onResume()
        if (::prefs.isInitialized) refresh()
    }

    private fun changed() {
        refresh()
        AlarmScheduler.scheduleNext(this)
    }

    private fun refresh() {
        findViewById<TextView>(R.id.valName).text = prefs.name.ifEmpty { "입력해 주세요" }
        findViewById<TextView>(R.id.valWork).text = korTime(prefs.workMinutes)
        findViewById<TextView>(R.id.valSat).text =
            if (prefs.satOn) korTime(prefs.satMinutes) + "에 울려요" else "평일과 같은 시간이에요"
        findViewById<TextView>(R.id.valSun).text =
            if (prefs.sunOn) korTime(prefs.sunMinutes) + "에 울려요" else "평일과 같은 시간이에요"
        findViewById<TextView>(R.id.valHoliday).text =
            if (prefs.holidayOn) korTime(prefs.holidayMinutes) + "에 울려요" else "공휴일도 출근 시간과 같아요"
        findViewById<TextView>(R.id.valOff).text =
            if (prefs.offAlarmOn) korTime(prefs.offMinutes) + "에 울려요" else "쉬는 날은 알람이 울리지 않아요"
        findViewById<TextView>(R.id.valSound).text = soundTitle()
        findViewById<TextView>(R.id.valRing).text = "${prefs.ringMinutes}분"
        findViewById<TextView>(R.id.valRepeat).text =
            when {
                prefs.repeatMax == 0 -> "안 함"
                prefs.repeatMax < 0 -> "${prefs.repeatGap}분마다 · 끌 때까지"
                else -> "${prefs.repeatGap}분 뒤 · ${prefs.repeatMax}번"
            }
        val ok = batteryOk(this)
        findViewById<TextView>(R.id.valBattery).apply {
            text = if (ok) "제한 없음" else "확인 필요"
            setTextColor(ContextCompat.getColor(context, if (ok) R.color.blue else R.color.red))
        }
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
        MaterialAlertDialogBuilder(this)
            .setTitle("휴무표에서 찾을 이름")
            .setMessage("휴무표에 적히는 그대로 입력해 주세요")
            .setView(box)
            .setPositiveButton("확인") { _, _ ->
                prefs.name = edit.text.toString().trim()
                refresh()
            }
            .setNegativeButton("취소", null)
            .show()
    }

    private enum class Kind { WORK, SAT, SUN, HOLIDAY, OFF }

    private fun pickTime(kind: Kind) {
        val cur = when (kind) {
            Kind.WORK -> prefs.workMinutes
            Kind.SAT -> prefs.satMinutes
            Kind.SUN -> prefs.sunMinutes
            Kind.HOLIDAY -> prefs.holidayMinutes
            Kind.OFF -> prefs.offMinutes
        }
        TimePickerDialog(this, { _, h, m ->
            val v = h * 60 + m
            when (kind) {
                Kind.WORK -> prefs.workMinutes = v
                Kind.SAT -> prefs.satMinutes = v
                Kind.SUN -> prefs.sunMinutes = v
                Kind.HOLIDAY -> prefs.holidayMinutes = v
                Kind.OFF -> prefs.offMinutes = v
            }
            changed()
        }, cur / 60, cur % 60, false).show()
    }

    private fun pickRingMinutes() {
        val opts = intArrayOf(1, 3, 5, 10, 15)
        val labels = opts.map { "${it}분" }.toTypedArray<String>() + "직접 정하기"
        val cur = opts.indexOf(prefs.ringMinutes).let { if (it < 0) opts.size else it }
        MaterialAlertDialogBuilder(this)
            .setTitle("한 번 울릴 때 몇 분 울릴까요?")
            .setSingleChoiceItems(labels, cur) { d, which ->
                d.dismiss()
                if (which < opts.size) {
                    prefs.ringMinutes = opts[which]; refresh()
                } else {
                    numberDialog("울리는 시간", listOf(Triple("분", 1..30, prefs.ringMinutes))) { v ->
                        prefs.ringMinutes = v[0]; refresh()
                    }
                }
            }
            .setNegativeButton("취소", null)
            .show()
    }

    private fun pickRepeat() {
        // (간격 분, 횟수)
        val opts = listOf(0 to 0, 5 to 3, 5 to 5, 10 to 3, 5 to -1, 10 to -1)
        val labels = opts.map { (g, n) ->
            when {
                n == 0 -> "안 함"
                n < 0 -> "${g}분마다 · 끌 때까지 계속"
                else -> "${g}분 뒤 다시 · 최대 ${n}번"
            }
        }
            .toTypedArray<String>() + "직접 정하기"
        val cur = if (prefs.repeatMax == 0) 0
        else opts.indexOfFirst { it.first == prefs.repeatGap && it.second == prefs.repeatMax }
            .let { if (it < 0) opts.size else it }
        MaterialAlertDialogBuilder(this)
            .setTitle("못 끄면 다시 울리기")
            .setSingleChoiceItems(labels, cur) { d, which ->
                d.dismiss()
                if (which < opts.size) {
                    val (g, n) = opts[which]
                    if (n > 0) prefs.repeatGap = g
                    prefs.repeatMax = n
                    refresh()
                } else {
                    numberDialog(
                        "다시 울리기 직접 정하기",
                        listOf(
                            Triple("몇 분 뒤", 1..60, prefs.repeatGap),
                            Triple("최대 몇 번", 1..21, if (prefs.repeatMax < 0) 21 else prefs.repeatMax.coerceAtLeast(1)),
                        ),
                        lastLabel = "끌 때까지"
                    ) { v ->
                        prefs.repeatGap = v[0]
                        prefs.repeatMax = if (v[1] == 21) -1 else v[1]
                        refresh()
                    }
                }
            }
            .setNegativeButton("취소", null)
            .show()
    }

    /** 숫자 돌려서 고르는 창. (이름, 범위, 현재값) 목록 */
    private fun numberDialog(
        title: String,
        fields: List<Triple<String, IntRange, Int>>,
        lastLabel: String? = null,
        onOk: (List<Int>) -> Unit,
    ) {
        val dp = resources.displayMetrics.density
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            setPadding((16 * dp).toInt(), (12 * dp).toInt(), (16 * dp).toInt(), 0)
        }
        val pickers = fields.mapIndexed { idx, (label, range, cur) ->
            val col = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER_HORIZONTAL
            }
            col.addView(TextView(this).apply {
                text = label
                textSize = 14f
                setTextColor(ContextCompat.getColor(context, R.color.text3))
            })
            val np = NumberPicker(this).apply {
                minValue = range.first
                maxValue = range.last
                if (lastLabel != null && idx == fields.lastIndex) {
                    displayedValues = range.map { if (it == range.last) lastLabel else "${it}번" }.toTypedArray()
                }
                value = cur.coerceIn(range)
                wrapSelectorWheel = false
            }
            col.addView(np)
            row.addView(col, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
            np
        }
        MaterialAlertDialogBuilder(this)
            .setTitle(title)
            .setView(row)
            .setPositiveButton("확인") { _, _ -> onOk(pickers.map { it.value }) }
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
}

/** 420 → "오전 7:00" */
fun korTime(m: Int): String {
    val h = m / 60; val mm = m % 60
    val h12 = if (h % 12 == 0) 12 else h % 12
    return (if (h < 12) "오전 " else "오후 ") + "%d:%02d".format(h12, mm)
}

fun batteryOk(a: AppCompatActivity): Boolean =
    a.getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(a.packageName)

@android.annotation.SuppressLint("BatteryLife")
fun openBatterySettings(a: AppCompatActivity) {
    val pkg = Uri.parse("package:${a.packageName}")
    if (!batteryOk(a)) {
        // "백그라운드에서 계속 실행할까요?" → 허용하면 갤럭시에서 '제한 없음'으로 바뀜
        try {
            a.startActivity(Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, pkg))
            return
        } catch (_: Exception) {
        }
    }
    Toast.makeText(a, "배터리 → '제한 없음'을 선택해 주세요", Toast.LENGTH_LONG).show()
    try {
        a.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, pkg))
    } catch (_: Exception) {
    }
}
