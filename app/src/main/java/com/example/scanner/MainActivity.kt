package com.example.scanner

import android.app.AlertDialog
import android.content.Intent
import android.os.Bundle
import android.widget.*
import androidx.activity.ComponentActivity
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.FileProvider
import com.google.mlkit.vision.documentscanner.GmsDocumentScannerOptions
import com.google.mlkit.vision.documentscanner.GmsDocumentScanning
import com.google.mlkit.vision.documentscanner.GmsDocumentScanningResult
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class MainActivity : ComponentActivity() {
    private val dir by lazy { File(filesDir, "scans").apply { mkdirs() } }
    private lateinit var adapter: ArrayAdapter<String>
    private var files = listOf<File>()

    private val scan = registerForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { r ->
        if (r.resultCode != RESULT_OK) return@registerForActivityResult
        val pdf = GmsDocumentScanningResult.fromActivityResultIntent(r.data)?.pdf
            ?: return@registerForActivityResult
        val name = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        try {
            contentResolver.openInputStream(pdf.uri)!!.use { input ->
                File(dir, "Scan_$name.pdf").outputStream().use { input.copyTo(it) }
            }
            refresh()
        } catch (e: Exception) {
            toast("Gagal menyimpan: ${e.message}")
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val button = Button(this).apply { text = "+ Scan Dokumen"; setOnClickListener { startScan() } }
        val empty = TextView(this).apply { text = "Belum ada dokumen"; setPadding(48, 48, 48, 48) }
        adapter = ArrayAdapter(this, android.R.layout.simple_list_item_1, mutableListOf<String>())
        val list = ListView(this)
        list.adapter = adapter
        list.emptyView = empty
        list.setOnItemClickListener { _, _, i, _ -> open(files[i]) }
        list.setOnItemLongClickListener { _, _, i, _ -> menu(files[i]); true }

        setContentView(LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            addView(button)
            addView(empty)
            addView(list, LinearLayout.LayoutParams(-1, 0, 1f))
        })
        refresh()
    }

    private fun startScan() {
        val options = GmsDocumentScannerOptions.Builder()
            .setGalleryImportAllowed(true)
            .setResultFormats(GmsDocumentScannerOptions.RESULT_FORMAT_PDF)
            .setScannerMode(GmsDocumentScannerOptions.SCANNER_MODE_FULL)
            .build()
        GmsDocumentScanning.getClient(options).getStartScanIntent(this)
            .addOnSuccessListener { scan.launch(IntentSenderRequest.Builder(it).build()) }
            .addOnFailureListener { toast("Scanner tidak tersedia: ${it.message}") }
    }

    private fun refresh() {
        files = dir.listFiles()?.sortedByDescending { it.lastModified() } ?: emptyList()
        adapter.clear()
        adapter.addAll(files.map { "${it.nameWithoutExtension}  (${it.length() / 1024} KB)" })
    }

    private fun uri(f: File) = FileProvider.getUriForFile(this, "$packageName.files", f)

    private fun open(f: File) {
        val i = Intent(Intent.ACTION_VIEW).setDataAndType(uri(f), "application/pdf")
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        try { startActivity(i) } catch (e: Exception) { toast("Tidak ada aplikasi pembuka PDF") }
    }

    private fun share(f: File) {
        val i = Intent(Intent.ACTION_SEND).setType("application/pdf")
            .putExtra(Intent.EXTRA_STREAM, uri(f))
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        startActivity(Intent.createChooser(i, "Bagikan PDF"))
    }

    private fun menu(f: File) {
        AlertDialog.Builder(this).setTitle(f.name)
            .setItems(arrayOf("Bagikan / simpan ke Drive", "Ganti nama", "Hapus")) { _, which ->
                when (which) {
                    0 -> share(f)
                    1 -> rename(f)
                    else -> AlertDialog.Builder(this).setMessage("Hapus ${f.name}?")
                        .setPositiveButton("Hapus") { _, _ -> f.delete(); refresh() }
                        .setNegativeButton("Batal", null).show()
                }
            }.show()
    }

    private fun rename(f: File) {
        val input = EditText(this).apply { setText(f.nameWithoutExtension) }
        AlertDialog.Builder(this).setTitle("Ganti nama").setView(input)
            .setPositiveButton("Simpan") { _, _ ->
                val name = input.text.toString().replace(Regex("[\\\\/:*?\"<>|]"), "_").trim()
                val target = File(dir, "$name.pdf")
                if (name.isEmpty() || target.exists()) toast("Nama kosong atau sudah dipakai")
                else { f.renameTo(target); refresh() }
            }
            .setNegativeButton("Batal", null).show()
    }

    private fun toast(s: String) = Toast.makeText(this, s, Toast.LENGTH_LONG).show()
}
