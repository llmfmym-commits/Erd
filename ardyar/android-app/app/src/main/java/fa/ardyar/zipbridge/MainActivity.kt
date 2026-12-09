package fa.ardyar.zipbridge

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.OpenableColumns
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.core.content.FileProvider
import androidx.core.view.WindowCompat
import java.io.File
import java.io.FileOutputStream
import java.text.DecimalFormat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * ARDYAR ZIP Bridge 0.2
 * Native Android app for importing ZIP packages and sharing a merged ZIP
 * with ChatGPT or another app using Android's standard Sharesheet.
 */
class MainActivity : Activity() {
    private val requestPickZip = 4101
    private val requestSaveZip = 4102
    private val maxIncomingBytes = 300L * 1024L * 1024L

    private lateinit var packageList: LinearLayout
    private lateinit var statusLabel: TextView
    private lateinit var countLabel: TextView
    private val projectRoot: File by lazy { File(filesDir, "ardyar-project/imported") }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        buildUi()
        refreshPackages()
        handleIncomingIntent(intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncomingIntent(intent)
    }

    private fun buildUi() {
        WindowCompat.setDecorFitsSystemWindows(window, true)
        window.statusBarColor = 0xFF0A1220.toInt()
        window.navigationBarColor = 0xFF0A1220.toInt()
        window.decorView.layoutDirection = View.LAYOUT_DIRECTION_RTL

        val scroll = ScrollView(this).apply {
            setBackgroundColor(0xFF0A1220.toInt())
            isFillViewport = true
        }
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(18), dp(18), dp(22))
            layoutDirection = View.LAYOUT_DIRECTION_RTL
        }
        scroll.addView(root)

        val brand = TextView(this).apply {
            text = "◈  ARDYAR"
            textSize = 27f
            setTextColor(0xFF66DCEC.toInt())
            gravity = Gravity.RIGHT
            typeface = android.graphics.Typeface.DEFAULT_BOLD
        }
        root.addView(brand, matchWrap())
        addText(root, "مدیریت و تبادل پروژه‌های ZIP", 16f, 0xFFFFFFFF.toInt(), true, 3, 14)

        val intro = panel()
        addText(intro, "فقط فایل ZIP", 20f, 0xFFFFFFFF.toInt(), true, 0, 7)
        addText(
            intro,
            "فایل پروژه را از گوشی یا از منوی اشتراک‌گذاری ChatGPT وارد کن. بعد از دریافت، بستهٔ پروژه را دوباره به ChatGPT بفرست یا در گوشی ذخیره کن.",
            14f, 0xFFB8C8D9.toInt(), false, 0, 0
        )
        root.addView(intro, matchWrap(0, 12))

        addActionButton(root, "＋  دریافت فایل ZIP از گوشی یا ChatGPT", true) { openZipPicker() }
        addActionButton(root, "↗  ساخت بسته و ارسال به ChatGPT", false) { createAndShareZip() }
        addActionButton(root, "↓  ساخت و ذخیره ZIP در گوشی", false) { createAndSaveZip() }

        val listPanel = panel()
        val listHeader = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutDirection = View.LAYOUT_DIRECTION_RTL
        }
        val title = TextView(this).apply {
            text = "فایل‌های دریافت‌شده"
            textSize = 17f
            setTextColor(0xFFFFFFFF.toInt())
            typeface = android.graphics.Typeface.DEFAULT_BOLD
        }
        listHeader.addView(title, LinearLayout.LayoutParams(0, dp(36), 1f))
        val refresh = Button(this).apply {
            text = "تازه‌سازی"
            textSize = 11f
            setOnClickListener { refreshPackages() }
        }
        listHeader.addView(refresh, wrapWrap())
        listPanel.addView(listHeader)

        countLabel = TextView(this).apply {
            textSize = 12f
            setTextColor(0xFF9FB2C8.toInt())
            setPadding(0, dp(3), 0, dp(10))
        }
        listPanel.addView(countLabel)
        packageList = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutDirection = View.LAYOUT_DIRECTION_RTL
        }
        listPanel.addView(packageList, matchWrap())
        root.addView(listPanel, matchWrap(0, 14))

        statusLabel = TextView(this).apply {
            text = "آمادهٔ دریافت ZIP"
            textSize = 12f
            setTextColor(0xFF79D5A9.toInt())
            setPadding(dp(4), dp(12), dp(4), dp(6))
        }
        root.addView(statusLabel, matchWrap())

        val note = TextView(this).apply {
            text = "برای دریافت از ChatGPT، ZIP را در چت دانلود کن و از گزینهٔ اشتراک‌گذاری یا «بازکردن با» برنامهٔ ARDYAR را انتخاب کن. برای فرستادن خروجی، دکمهٔ ارسال را بزن و ChatGPT را از فهرست برنامه‌ها انتخاب کن. ARDYAR به تاریخچهٔ چت دسترسی مستقیم ندارد."
            textSize = 11f
            setTextColor(0xFF91A2B8.toInt())
            setPadding(dp(3), dp(8), dp(3), dp(4))
            setLineSpacing(dp(3).toFloat(), 1f)
        }
        root.addView(note, matchWrap())
        setContentView(scroll)
    }

    private fun panel(): LinearLayout = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(dp(15), dp(14), dp(15), dp(14))
        layoutDirection = View.LAYOUT_DIRECTION_RTL
        background = roundedBackground(0xFF142238.toInt(), 14)
    }

    private fun addText(parent: LinearLayout, value: String, size: Float, color: Int, bold: Boolean, top: Int, bottom: Int) {
        val text = TextView(this).apply {
            this.text = value
            textSize = size
            setTextColor(color)
            gravity = Gravity.RIGHT
            if (bold) typeface = android.graphics.Typeface.DEFAULT_BOLD
            setPadding(0, dp(top), 0, dp(bottom))
            setLineSpacing(dp(3).toFloat(), 1f)
        }
        parent.addView(text, matchWrap())
    }

    private fun addActionButton(parent: LinearLayout, label: String, primary: Boolean, action: () -> Unit) {
        val button = Button(this).apply {
            text = label
            textSize = 14f
            isAllCaps = false
            gravity = Gravity.CENTER
            setTextColor(0xFFFFFFFF.toInt())
            background = roundedBackground(if (primary) 0xFF087F9C.toInt() else 0xFF1B304A.toInt(), 12)
            setPadding(dp(10), dp(9), dp(10), dp(9))
            setOnClickListener { action() }
        }
        parent.addView(button, matchWrap(0, 9))
    }

    private fun openZipPicker() {
        // Use the system picker, then enforce the .zip extension after selection.
        // This is more reliable than MIME-only filtering on some Android file providers.
        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "*/*"
            putExtra(Intent.EXTRA_MIME_TYPES, arrayOf("application/zip", "application/x-zip-compressed", "application/octet-stream"))
            putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true)
        }
        startActivityForResult(intent, requestPickZip)
    }

    @Deprecated("Document picker callback kept for broad Android compatibility.")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (resultCode != RESULT_OK || data == null) return
        if (requestCode == requestPickZip) {
            val uris = mutableListOf<Uri>()
            data.clipData?.let { clip ->
                for (i in 0 until clip.itemCount) uris += clip.getItemAt(i).uri
            }
            data.data?.let { if (it !in uris) uris += it }
            if (uris.isEmpty()) toast("فایلی انتخاب نشد.") else importUris(uris)
        } else if (requestCode == requestSaveZip) {
            val uri = data.data ?: return
            val sourcePath = data.getStringExtra("ardyar_export_path") ?: return
            val source = File(sourcePath)
            try {
                contentResolver.openOutputStream(uri, "w")?.use { out ->
                    source.inputStream().use { input -> input.copyTo(out) }
                } ?: throw IllegalStateException("بازکردن محل ذخیره ممکن نشد.")
                status("فایل ZIP در محل انتخاب‌شده ذخیره شد.")
                toast("ذخیره شد")
            } catch (e: Exception) {
                status("ذخیره ناموفق بود: ${e.message}", true)
            } finally {
                source.delete()
            }
        }
    }

    private fun handleIncomingIntent(incoming: Intent?) {
        if (incoming == null) return
        val uris = mutableListOf<Uri>()
        when (incoming.action) {
            Intent.ACTION_SEND -> {
                val stream: Uri? = if (Build.VERSION.SDK_INT >= 33) {
                    incoming.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
                } else {
                    @Suppress("DEPRECATION")
                    incoming.getParcelableExtra(Intent.EXTRA_STREAM)
                }
                if (stream != null) uris += stream
                incoming.clipData?.let { clip ->
                    for (i in 0 until clip.itemCount) if (clip.getItemAt(i).uri !in uris) uris += clip.getItemAt(i).uri
                }
            }
            Intent.ACTION_SEND_MULTIPLE -> {
                @Suppress("DEPRECATION")
                val streams = incoming.getParcelableArrayListExtra<Uri>(Intent.EXTRA_STREAM)
                streams?.let { uris.addAll(it) }
                incoming.clipData?.let { clip ->
                    for (i in 0 until clip.itemCount) if (clip.getItemAt(i).uri !in uris) uris += clip.getItemAt(i).uri
                }
            }
            Intent.ACTION_VIEW -> incoming.data?.let { uris += it }
        }
        if (uris.isNotEmpty()) importUris(uris.distinct())
    }

    private fun importUris(uris: List<Uri>) {
        var imported = 0
        var rejected = 0
        for (uri in uris) {
            var temp: File? = null
            try {
                val displayName = queryDisplayName(uri) ?: "project.zip"
                if (!displayName.lowercase(Locale.ROOT).endsWith(".zip")) {
                    rejected++
                    continue
                }
                temp = File(cacheDir, "incoming_${System.nanoTime()}.zip")
                contentResolver.openInputStream(uri)?.use { input ->
                    FileOutputStream(temp).use { output ->
                        val buffer = ByteArray(32 * 1024)
                        var total = 0L
                        while (true) {
                            val n = input.read(buffer)
                            if (n < 0) break
                            total += n
                            if (total > maxIncomingBytes) throw IllegalArgumentException("فایل ZIP از سقف ۳۰۰ مگابایت بیشتر است.")
                            output.write(buffer, 0, n)
                        }
                    }
                } ?: throw IllegalArgumentException("دسترسی به فایل ممکن نشد.")

                val base = ZipUtils.safeFolderName(displayName)
                val importedRoot = projectRoot.apply { if (!exists()) mkdirs() }
                var target = File(importedRoot, base)
                var suffix = 2
                while (target.exists()) target = File(importedRoot, "${base}_${suffix++}")
                val result = ZipUtils.extractArchive(temp, target)
                if (result.fileCount == 0) {
                    ZipUtils.deleteRecursively(target)
                    throw IllegalArgumentException("ZIP هیچ فایلی نداشت.")
                }
                imported++
            } catch (e: Exception) {
                rejected++
                status("یک ZIP وارد نشد: ${e.message}", true)
            } finally {
                temp?.delete()
            }
        }
        refreshPackages()
        if (imported > 0) status("$imported فایل ZIP دریافت و با موفقیت استخراج شد.")
        if (rejected > 0) toast("$rejected فایل رد شد؛ فقط ZIP سالم پذیرفته می‌شود.")
    }

    private fun queryDisplayName(uri: Uri): String? {
        contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) {
                val index = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (index >= 0) return cursor.getString(index)
            }
        }
        return uri.lastPathSegment?.substringAfterLast('/')
    }

    private fun refreshPackages() {
        packageList.removeAllViews()
        val dirs = projectRoot.listFiles()?.filter { it.isDirectory }?.sortedBy { it.name.lowercase(Locale.ROOT) } ?: emptyList()
        countLabel.text = "${dirs.size} بستهٔ واردشده"
        if (dirs.isEmpty()) {
            val empty = TextView(this).apply {
                text = "هنوز ZIP دریافت نکرده‌ای. از دکمهٔ بالا یک یا چند فایل انتخاب کن."
                textSize = 13f
                setTextColor(0xFF9FB2C8.toInt())
                setPadding(0, dp(9), 0, dp(9))
            }
            packageList.addView(empty)
            return
        }
        dirs.forEach { dir ->
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                layoutDirection = View.LAYOUT_DIRECTION_RTL
                setPadding(0, dp(7), 0, dp(7))
            }
            val details = TextView(this).apply {
                text = "📦  ${dir.name}\n${ZipUtils.countFiles(dir)} فایل · ${formatBytes(ZipUtils.folderSize(dir))}"
                textSize = 13f
                setTextColor(0xFFE7F0FA.toInt())
                setLineSpacing(dp(3).toFloat(), 1f)
            }
            row.addView(details, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
            val remove = Button(this).apply {
                text = "حذف"
                textSize = 11f
                setOnClickListener {
                    ZipUtils.deleteRecursively(dir)
                    refreshPackages()
                    status("بسته حذف شد.")
                }
            }
            row.addView(remove, wrapWrap())
            packageList.addView(row)
            val divider = View(this).apply { setBackgroundColor(0xFF2A3A50.toInt()) }
            packageList.addView(divider, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(1)))
        }
    }

    private fun createExport(): File {
        val dirs = projectRoot.listFiles()?.filter { it.isDirectory } ?: emptyList()
        if (dirs.isEmpty()) throw IllegalStateException("ابتدا حداقل یک فایل ZIP وارد کن.")
        val exportDir = File(cacheDir, "exports").apply { mkdirs() }
        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        val output = File(exportDir, "ARDYAR_AI_Project_$stamp.zip")
        val manifest = buildString {
            appendLine("# بستهٔ پروژه برای هوش مصنوعی")
            appendLine()
            appendLine("این بسته توسط ARDYAR ZIP Bridge روی دستگاه کاربر ساخته شده است.")
            appendLine("محتوای پوشهٔ imported شامل فایل‌های استخراج‌شده از ZIPهای انتخابی کاربر است.")
            appendLine("لطفاً ساختار و فایل‌ها را بررسی کن؛ پیش از حذف یا جایگزینی فایل‌ها تغییرات پیشنهادی را توضیح بده.")
            appendLine("پس از اصلاح، خروجی را به‌صورت یک فایل ZIP سالم و قابل واردکردن تحویل بده.")
            appendLine()
            appendLine("## بسته‌های موجود")
            dirs.forEach { appendLine("- ${it.name}: ${ZipUtils.countFiles(it)} فایل") }
            appendLine()
            appendLine("## محدودیت")
            appendLine("این برنامه فعلاً فقط انتقال و بسته‌بندی ZIP انجام می‌دهد؛ موتور بازی‌سازی یا کامپایلر در این نسخه وجود ندارد.")
        }
        ZipUtils.createZip(projectRoot.parentFile ?: projectRoot, output, manifest)
        return output
    }

    private fun createAndShareZip() {
        try {
            val output = createExport()
            val uri = FileProvider.getUriForFile(this, "$packageName.fileprovider", output)
            val send = Intent(Intent.ACTION_SEND).apply {
                type = "application/zip"
                putExtra(Intent.EXTRA_STREAM, uri)
                putExtra(Intent.EXTRA_SUBJECT, "بستهٔ پروژهٔ ARDYAR")
                putExtra(Intent.EXTRA_TEXT, "لطفاً فایل ZIP پیوست‌شده را بررسی کن و در صورت اعمال تغییرات، نسخهٔ ZIP قابل واردکردن را برگردان.")
                clipData = android.content.ClipData.newUri(contentResolver, output.name, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            startActivity(Intent.createChooser(send, "ارسال ZIP به ChatGPT یا برنامهٔ دیگر"))
            status("بسته آماده شد؛ ChatGPT را از فهرست اشتراک‌گذاری انتخاب کن.")
        } catch (e: Exception) {
            status("ساخت بسته ناموفق بود: ${e.message}", true)
        }
    }

    private fun createAndSaveZip() {
        try {
            val output = createExport()
            val intent = Intent(Intent.ACTION_CREATE_DOCUMENT).apply {
                addCategory(Intent.CATEGORY_OPENABLE)
                type = "application/zip"
                putExtra(Intent.EXTRA_TITLE, output.name)
            }
            // Keep the output in cache for the lifetime of the picker.
            pendingSaveFile = output
            startActivityForResult(intent, requestSaveZip)
        } catch (e: Exception) {
            status("ساخت ZIP ناموفق بود: ${e.message}", true)
        }
    }

    private var pendingSaveFile: File? = null

    private fun status(message: String, error: Boolean = false) {
        statusLabel.text = message
        statusLabel.setTextColor(if (error) 0xFFFF9C8E.toInt() else 0xFF79D5A9.toInt())
    }

    private fun toast(message: String) = Toast.makeText(this, message, Toast.LENGTH_LONG).show()
    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()
    private fun matchWrap(top: Int = 0, bottom: Int = 0) = LinearLayout.LayoutParams(
        LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
    ).apply { topMargin = dp(top); bottomMargin = dp(bottom) }
    private fun wrapWrap() = LinearLayout.LayoutParams(
        LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT
    )
    private fun formatBytes(bytes: Long): String {
        if (bytes < 1024) return "$bytes بایت"
        val kb = bytes / 1024.0
        if (kb < 1024) return "${DecimalFormat("#.0").format(kb)} کیلوبایت"
        return "${DecimalFormat("#.0").format(kb / 1024)} مگابایت"
    }

    private fun roundedBackground(color: Int, radiusDp: Int): android.graphics.drawable.GradientDrawable =
        android.graphics.drawable.GradientDrawable().apply {
            setColor(color)
            cornerRadius = dp(radiusDp).toFloat()
        }
}
