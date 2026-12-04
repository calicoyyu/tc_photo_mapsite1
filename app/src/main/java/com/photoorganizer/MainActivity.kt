package com.photoorganizer

import android.Manifest
import android.annotation.SuppressLint
import android.content.ContentUris
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.MediaStore
import android.util.Size
import android.view.GestureDetector
import android.view.MotionEvent
import android.view.ScaleGestureDetector
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.ImageView
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import java.util.concurrent.Executors
import kotlin.math.abs

data class PhotoItem(
    val id: Long,
    val uri: Uri,
    val name: String,
    val sizeBytes: Long,
    val folder: String
)

enum class Decision { KEEP, DELETE, SKIP }

class MainActivity : AppCompatActivity() {

    private lateinit var ivPhoto: ImageView
    private lateinit var tvProgress: TextView
    private lateinit var tvFreedSpace: TextView
    private lateinit var tvPhotoInfo: TextView
    private lateinit var tvSwipeHint: TextView
    private lateinit var btnTrashAll: Button
    private lateinit var btnFolderFilter: Button

    private val executor = Executors.newSingleThreadExecutor()
    private val allPhotos = mutableListOf<PhotoItem>()
    private val photos = mutableListOf<PhotoItem>()
    private val trashList = mutableListOf<PhotoItem>()
    private val history = mutableListOf<Pair<PhotoItem, Decision>>()
    private var currentIndex = 0
    private var selectedFolder: String? = null // null 代表「全部照片」

    // 滑動與縮放狀態
    private var downX = 0f
    private var downY = 0f
    private var lastTouchX = 0f
    private var lastTouchY = 0f
    private var scaleFactor = 1f
    private var panX = 0f
    private var panY = 0f
    private var wasMultiTouch = false

    private lateinit var scaleDetector: ScaleGestureDetector
    private lateinit var gestureDetector: GestureDetector

    private val permissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) loadAllPhotos()
        else Toast.makeText(this, "需要相簿權限才能整理照片", Toast.LENGTH_LONG).show()
    }

    private val trashLauncher = registerForActivityResult(
        ActivityResultContracts.StartIntentSenderForResult()
    ) { result ->
        if (result.resultCode == RESULT_OK) {
            val trashedIds = trashList.map { it.id }.toSet()
            allPhotos.removeAll { it.id in trashedIds }
            val count = trashList.size
            trashList.clear()
            updateStats()
            Toast.makeText(this, "已將 $count 張照片移至系統垃圾桶", Toast.LENGTH_LONG).show()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        findViewById<ViewGroup>(R.id.cardContainer).clipChildren = true

        ivPhoto = findViewById(R.id.ivPhoto)
        tvProgress = findViewById(R.id.tvProgress)
        tvFreedSpace = findViewById(R.id.tvFreedSpace)
        tvPhotoInfo = findViewById(R.id.tvPhotoInfo)
        tvSwipeHint = findViewById(R.id.tvSwipeHint)
        btnTrashAll = findViewById(R.id.btnTrashAll)
        btnFolderFilter = findViewById(R.id.btnFolderFilter)

        findViewById<Button>(R.id.btnDelete).setOnClickListener { decideCurrent(Decision.DELETE) }
        findViewById<Button>(R.id.btnKeep).setOnClickListener { decideCurrent(Decision.KEEP) }
        findViewById<Button>(R.id.btnSkip).setOnClickListener { decideCurrent(Decision.SKIP) }
        findViewById<Button>(R.id.btnUndo).setOnClickListener { undoLast() }
        btnTrashAll.setOnClickListener { executeTrashRequest() }
        btnFolderFilter.setOnClickListener { showFolderPicker() }

        setupTouchAndZoom()
        checkPermissionAndLoad()
    }

    private fun checkPermissionAndLoad() {
        val perm = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            Manifest.permission.READ_MEDIA_IMAGES
        } else {
            Manifest.permission.READ_EXTERNAL_STORAGE
        }
        if (ContextCompat.checkSelfPermission(this, perm) == PackageManager.PERMISSION_GRANTED) {
            loadAllPhotos()
        } else {
            permissionLauncher.launch(perm)
        }
    }

    private fun loadAllPhotos() {
        executor.execute {
            val list = mutableListOf<PhotoItem>()
            val projection = arrayOf(
                MediaStore.Images.Media._ID,
                MediaStore.Images.Media.DISPLAY_NAME,
                MediaStore.Images.Media.SIZE,
                MediaStore.Images.Media.BUCKET_DISPLAY_NAME
            )
            contentResolver.query(
                MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                projection,
                null,
                null,
                null
            )?.use { cursor ->
                val idCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media._ID)
                val nameCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.DISPLAY_NAME)
                val sizeCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.SIZE)
                val bucketCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.BUCKET_DISPLAY_NAME)
                while (cursor.moveToNext()) {
                    val id = cursor.getLong(idCol)
                    val name = cursor.getString(nameCol) ?: "未命名"
                    val size = cursor.getLong(sizeCol)
                    val folder = cursor.getString(bucketCol) ?: "其他"
                    val uri = ContentUris.withAppendedId(
                        MediaStore.Images.Media.EXTERNAL_CONTENT_URI, id
                    )
                    list.add(PhotoItem(id, uri, name, size, folder))
                }
            }
            runOnUiThread {
                allPhotos.clear()
                allPhotos.addAll(list)
                applyFolderFilter(null)
            }
        }
    }

    private fun showFolderPicker() {
        if (allPhotos.isEmpty()) {
            Toast.makeText(this, "相簿內沒有可篩選的照片", Toast.LENGTH_SHORT).show()
            return
        }
        val counts = allPhotos.groupingBy { it.folder }.eachCount()
        val sortedFolders = counts.entries
            .sortedByDescending { it.value }
            .map { it.key }

        val labels = mutableListOf("全部照片 (${allPhotos.size})")
        sortedFolders.forEach { folder ->
            labels.add("$folder (${counts[folder]})")
        }

        val checkedIndex = if (selectedFolder == null) 0
        else sortedFolders.indexOf(selectedFolder) + 1

        AlertDialog.Builder(this)
            .setTitle("選擇要整理的相簿資料夾")
            .setSingleChoiceItems(labels.toTypedArray(), checkedIndex) { dialog, which ->
                val chosen = if (which == 0) null else sortedFolders[which - 1]
                applyFolderFilter(chosen)
                dialog.dismiss()
            }
            .setNegativeButton("取消", null)
            .show()
    }

    private fun applyFolderFilter(folder: String?) {
        selectedFolder = folder
        val trashedIds = trashList.map { it.id }.toSet()
        val filtered = allPhotos
            .filter { (folder == null || it.folder == folder) && it.id !in trashedIds }
            .shuffled()

        photos.clear()
        photos.addAll(filtered)
        history.clear()
        currentIndex = 0

        val title = folder ?: "全部照片"
        btnFolderFilter.text = "📁 $title (${photos.size}) ▼"
        showCurrentPhoto()
    }

    private fun showCurrentPhoto() {
        resetZoom(animate = false)
        updateStats()
        if (currentIndex >= photos.size) {
            ivPhoto.setImageDrawable(null)
            tvPhotoInfo.text = "此資料夾的照片已整理完畢！可切換其他資料夾，或點擊右上角「移至垃圾桶」。"
            return
        }
        val item = photos[currentIndex]
        val sizeMb = String.format("%.2f MB", item.sizeBytes / (1024.0 * 1024.0))
        tvPhotoInfo.text = "[${item.folder}] ${item.name}  •  $sizeMb"

        executor.execute {
            val bmp = try {
                contentResolver.loadThumbnail(item.uri, Size(1080, 1440), null)
            } catch (e: Exception) {
                null
            }
            runOnUiThread {
                if (currentIndex < photos.size && photos[currentIndex].id == item.id) {
                    if (bmp != null) ivPhoto.setImageBitmap(bmp)
                    else ivPhoto.setImageURI(item.uri)
                }
            }
        }
    }

    private fun decideCurrent(decision: Decision) {
        if (currentIndex >= photos.size) return
        val item = photos[currentIndex]
        history.add(item to decision)
        if (decision == Decision.DELETE) {
            trashList.add(item)
        } else if (decision == Decision.SKIP) {
            photos.add(item)
        }
        currentIndex++
        showCurrentPhoto()
    }

    private fun undoLast() {
        if (history.isEmpty()) return
        val (item, decision) = history.removeAt(history.lastIndex)
        if (decision == Decision.DELETE) {
            trashList.remove(item)
        } else if (decision == Decision.SKIP && photos.isNotEmpty() && photos.last().id == item.id) {
            photos.removeAt(photos.lastIndex)
        }
        if (currentIndex > 0) currentIndex--
        showCurrentPhoto()
    }

    private fun updateStats() {
        val total = photos.size
        val shown = currentIndex.coerceAtMost(total)
        tvProgress.text = "進度：$shown / $total"
        val totalBytes = trashList.sumOf { it.sizeBytes }
        val mb = totalBytes / (1024.0 * 1024.0)
        tvFreedSpace.text = String.format("預計釋放：%.2f MB", mb)
        btnTrashAll.text = "移至垃圾桶 (${trashList.size})"
    }

    private fun executeTrashRequest() {
        if (trashList.isEmpty()) {
            Toast.makeText(this, "目前沒有標記淘汰的照片", Toast.LENGTH_SHORT).show()
            return
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val uris = trashList.map { it.uri }
            val pendingIntent = MediaStore.createTrashRequest(contentResolver, uris, true)
            val request = IntentSenderRequest.Builder(pendingIntent.intentSender).build()
            trashLauncher.launch(request)
        } else {
            Toast.makeText(this, "一鍵移至垃圾桶需要 Android 11 以上系統", Toast.LENGTH_LONG).show()
        }
    }

    private fun applyZoomTransform() {
        val maxPanX = (ivPhoto.width * (scaleFactor - 1f)) / 2f
        val maxPanY = (ivPhoto.height * (scaleFactor - 1f)) / 2f
        panX = panX.coerceIn(-maxPanX, maxPanX)
        panY = panY.coerceIn(-maxPanY, maxPanY)

        ivPhoto.scaleX = scaleFactor
        ivPhoto.scaleY = scaleFactor
        ivPhoto.translationX = panX
        ivPhoto.translationY = panY
        ivPhoto.rotation = 0f
    }

    private fun resetZoom(animate: Boolean) {
        scaleFactor = 1f
        panX = 0f
        panY = 0f
        tvSwipeHint.visibility = View.GONE
        if (animate) {
            ivPhoto.animate()
                .scaleX(1f).scaleY(1f)
                .translationX(0f).translationY(0f)
                .rotation(0f)
                .setDuration(150)
                .start()
        } else {
            ivPhoto.scaleX = 1f
            ivPhoto.scaleY = 1f
            ivPhoto.translationX = 0f
            ivPhoto.translationY = 0f
            ivPhoto.rotation = 0f
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun setupTouchAndZoom() {
        scaleDetector = ScaleGestureDetector(
            this,
            object : ScaleGestureDetector.SimpleOnScaleGestureListener() {
                override fun onScale(detector: ScaleGestureDetector): Boolean {
                    scaleFactor = (scaleFactor * detector.scaleFactor).coerceIn(1f, 4f)
                    tvSwipeHint.visibility = View.GONE
                    applyZoomTransform()
                    return true
                }
            }
        )

        gestureDetector = GestureDetector(
            this,
            object : GestureDetector.SimpleOnGestureListener() {
                override fun onDoubleTap(e: MotionEvent): Boolean {
                    if (scaleFactor > 1.05f) {
                        resetZoom(animate = true)
                    } else {
                        scaleFactor = 2.5f
                        panX = 0f
                        panY = 0f
                        ivPhoto.animate()
                            .scaleX(scaleFactor).scaleY(scaleFactor)
                            .translationX(0f).translationY(0f)
                            .rotation(0f)
                            .setDuration(180)
                            .start()
                    }
                    return true
                }
            }
        )

        ivPhoto.setOnTouchListener { view, event ->
            scaleDetector.onTouchEvent(event)
            gestureDetector.onTouchEvent(event)

            if (event.pointerCount > 1) {
                wasMultiTouch = true
                tvSwipeHint.visibility = View.GONE
                return@setOnTouchListener true
            }

            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    downX = event.rawX
                    downY = event.rawY
                    lastTouchX = event.rawX
                    lastTouchY = event.rawY
                    wasMultiTouch = false
                }
                MotionEvent.ACTION_MOVE -> {
                    if (wasMultiTouch || scaleDetector.isInProgress) return@setOnTouchListener true

                    if (scaleFactor > 1.05f) {
                        panX += event.rawX - lastTouchX
                        panY += event.rawY - lastTouchY
                        lastTouchX = event.rawX
                        lastTouchY = event.rawY
                        applyZoomTransform()
                    } else {
                        val dx = event.rawX - downX
                        val dy = event.rawY - downY
                        view.translationX = dx
                        view.translationY = dy * 0.3f
                        view.rotation = dx * 0.03f

                        when {
                            dx > 120 -> {
                                tvSwipeHint.text = "保留"
                                tvSwipeHint.setTextColor(0xFF4CAF50.toInt())
                                tvSwipeHint.visibility = View.VISIBLE
                            }
                            dx < -120 -> {
                                tvSwipeHint.text = "淘汰"
                                tvSwipeHint.setTextColor(0xFFE53935.toInt())
                                tvSwipeHint.visibility = View.VISIBLE
                            }
                            dy < -160 && abs(dx) < 120 -> {
                                tvSwipeHint.text = "跳過"
                                tvSwipeHint.setTextColor(0xFFFF9800.toInt())
                                tvSwipeHint.visibility = View.VISIBLE
                            }
                            else -> tvSwipeHint.visibility = View.GONE
                        }
                    }
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    if (scaleFactor <= 1.05f && !wasMultiTouch) {
                        val dx = event.rawX - downX
                        val dy = event.rawY - downY
                        tvSwipeHint.visibility = View.GONE
                        view.animate().translationX(0f).translationY(0f).rotation(0f).setDuration(150).start()

                        when {
                            dx > 180 -> decideCurrent(Decision.KEEP)
                            dx < -180 -> decideCurrent(Decision.DELETE)
                            dy < -200 && abs(dx) < 150 -> decideCurrent(Decision.SKIP)
                        }
                    } else if (scaleFactor <= 1.05f) {
                        resetZoom(animate = true)
                    }
                    wasMultiTouch = false
                }
            }
            true
        }
    }
}