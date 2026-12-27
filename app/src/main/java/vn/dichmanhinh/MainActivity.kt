package vn.dichmanhinh

import android.app.Activity
import android.content.ComponentName
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.view.View
import android.widget.AdapterView
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.Spinner
import android.widget.TextView
import com.google.android.gms.tasks.Tasks
import com.google.mlkit.common.model.DownloadConditions
import com.google.mlkit.common.model.RemoteModelManager
import com.google.mlkit.nl.translate.TranslateLanguage
import com.google.mlkit.nl.translate.TranslateRemoteModel
import java.util.Locale

class MainActivity : Activity() {
    private lateinit var prefs: Prefs
    private lateinit var modelStatus: TextView
    private lateinit var download: Button
    private val manager get() = RemoteModelManager.getInstance()
    private var downloading = false

    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        setContentView(R.layout.activity_main)
        prefs = Prefs(this)
        modelStatus = findViewById(R.id.modelStatus)
        download = findViewById(R.id.download)
        choose(R.id.source, listOf(Prefs.AUTO) + Prefs.SOURCES, prefs.source) { prefs.source = it }
        choose(R.id.target, TranslateLanguage.getAllLanguages().sortedBy(::nameOf), prefs.target) { prefs.target = it }
        download.setOnClickListener { downloadModels() }
        findViewById<View>(R.id.enable).setOnClickListener { startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }
        findViewById<View>(R.id.appInfo).setOnClickListener {
            startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName")))
        }
    }

    override fun onResume() {
        super.onResume()
        refreshModels()
        val me = ComponentName(this, TranslateService::class.java)
        val on = Settings.Secure.getString(contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES)
            .orEmpty().split(':').any { ComponentName.unflattenFromString(it) == me }
        findViewById<TextView>(R.id.serviceStatus).text =
            if (on) "Dịch vụ đang bật. Nút “Dịch” nằm ở cạnh màn hình."
            else "Bật “Dịch Màn Hình” trong Cài đặt > Trợ năng để hiện nút “Dịch”."
    }

    private fun nameOf(code: String) = if (code == Prefs.AUTO) "Tự nhận diện (Nhật, Anh, Hàn, Trung)"
    else Locale.forLanguageTag(code).getDisplayName(Locale.forLanguageTag("vi")).replaceFirstChar(Char::uppercase)

    private fun choose(id: Int, codes: List<String>, current: String, save: (String) -> Unit) {
        val spinner = findViewById<Spinner>(id)
        spinner.adapter = ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item, codes.map(::nameOf))
        spinner.setSelection(codes.indexOf(current).coerceAtLeast(0))
        spinner.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(p: AdapterView<*>?, v: View?, i: Int, l: Long) { save(codes[i]); refreshModels() }
            override fun onNothingSelected(p: AdapterView<*>?) = Unit
        }
    }

    private fun refreshModels() {
        if (downloading) return
        manager.getDownloadedModels(TranslateRemoteModel::class.java).addOnSuccessListener { have ->
            if (downloading) return@addOnSuccessListener
            val missing = prefs.neededModels() - have.map { it.language }.toSet()
            download.isEnabled = missing.isNotEmpty()
            modelStatus.text = if (missing.isEmpty()) "Đã có đủ gói ngôn ngữ, dịch được cả khi không có mạng."
            else "Cần tải: ${missing.joinToString { nameOf(it) }} (khoảng 30 MB mỗi gói)."
        }
    }

    private fun downloadModels() {
        downloading = true
        download.isEnabled = false
        modelStatus.text = "Đang tải gói ngôn ngữ…"
        val any = DownloadConditions.Builder().build()
        Tasks.whenAll(prefs.neededModels().map { manager.download(TranslateRemoteModel.Builder(it).build(), any) })
            .addOnCompleteListener { t ->
                downloading = false
                if (t.isSuccessful) refreshModels()
                else { modelStatus.text = "Tải không xong. Kiểm tra mạng rồi thử lại."; download.isEnabled = true }
            }
    }
}
