package com.example.inspectionlab4

import android.content.Context
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.InputStream
import java.util.UUID

private const val MAX_PHOTOS = 3

/** 巡检填写页：照片导入（拍照 / 相册共用 addPhotos）、备注与地址、写入 Room。 */
@Composable
fun InspectionForm(task: InspectionTask, dao: InspectionRecordDao, onBack: () -> Unit, onSaved: (Long) -> Unit) {
    val context = LocalContext.current.applicationContext
    val scope = rememberCoroutineScope()
    var note by rememberSaveable(task.id) { mutableStateOf("") }
    var address by rememberSaveable(task.id) { mutableStateOf(task.location) }
    var photos by rememberSaveable(task.id) { mutableStateOf(arrayListOf<String>()) }
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    val remaining = MAX_PHOTOS - photos.size
    val inspectorName by remember(context) { InspectorNameStore.observe(context) }
        .collectAsState(initial = null)

    fun addPhotos(sources: List<() -> InputStream?>) {
        // 拍照和相册共用同一入口：按当前表单里已有的照片数计算本次剩余名额。
        val slots = (MAX_PHOTOS - photos.size).coerceAtLeast(0)
        if (busy || slots == 0 || sources.isEmpty()) return
        busy = true
        scope.launch {
            try {
                val imported = withContext(Dispatchers.IO) {
                    val accepted = sources.take(slots)
                    accepted.mapNotNull { source ->
                        try {
                            InspectionPhotos.save(context, source)
                        } catch (error: CancellationException) {
                            throw error
                        } catch (_: Exception) {
                            null
                        }
                    }
                }
                photos = ArrayList(photos + imported)
                message = when {
                    imported.size < minOf(slots, sources.size) -> "部分照片无法读取，请重试"
                    sources.size > slots -> "本次最多保存 3 张照片"
                    else -> null
                }
            } finally {
                busy = false
            }
        }
    }

    // 系统相机：点击时先建好临时文件 URI，拍完在回调里把字节交给同一个 addPhotos
    var captureUri by remember { mutableStateOf<Uri?>(null) }
    val cameraLauncher = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        val uri = captureUri
        captureUri = null
        if (ok && uri != null) {
            val bytes = SystemCamera.readCaptured(context, uri)
            if (bytes != null) addPhotos(listOf({ bytes.inputStream() })) else message = "照片为空，请重试"
        }
    }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(MAX_PHOTOS)) { uris: List<Uri> ->
        // 相册返回 content:// URI：只登记“延迟打开”的输入流，真正读取与落盘交给 addPhotos。
        if (uris.isNotEmpty()) {
            addPhotos(uris.map { uri -> { context.contentResolver.openInputStream(uri) } })
        }
    }
    val discard: () -> Unit = {
        if (!busy) {
            photos.forEach { InspectionPhotos.photoFile(context, it).delete() }
            onBack()
        }
    }
    BackHandler { discard() }

    Column(
        Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)
            .safeDrawingPadding().imePadding().verticalScroll(rememberScrollState()).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = discard) { Text("‹ 返回") }
            Text("填写巡检", style = MaterialTheme.typography.headlineSmall)
        }
        Text(task.deviceName, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        Text("${task.id} · ${task.location}", style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("现场照片", style = MaterialTheme.typography.titleMedium)
            Text("${photos.size} / $MAX_PHOTOS", Modifier.testTag("photoCount"))
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            photos.forEachIndexed { index, name ->
                Box(Modifier.weight(1f).aspectRatio(1f).clip(MaterialTheme.shapes.small)
                    .background(MaterialTheme.colorScheme.surfaceVariant)) {
                    StoredPhoto(name, Modifier.fillMaxSize(), "现场照片 ${index + 1}")
                    SmallButton(
                        text = "×",
                        modifier = Modifier.align(Alignment.TopEnd).testTag("remove_${index + 1}"),
                        onClick = {
                            if (!busy) {
                                photos = ArrayList(photos - name)
                                InspectionPhotos.photoFile(context, name).delete()
                            }
                        }
                    )
                }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(
                onClick = {
                    val uri = SystemCamera.newCaptureUri(context)
                    captureUri = uri
                    cameraLauncher.launch(uri)
                },
                enabled = !busy && remaining > 0,
                modifier = Modifier.weight(1f).testTag("takePhoto")
            ) { Text("拍照") }
            OutlinedButton(
                onClick = { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                enabled = !busy && remaining > 0,
                modifier = Modifier.weight(1f).testTag("pickPhoto")
            ) { Text("从相册选择") }
        }
        OutlinedTextField(note, { note = it }, Modifier.fillMaxWidth().testTag("note"),
            enabled = !busy, label = { Text("备注") }, minLines = 2, maxLines = 4)
        OutlinedTextField(address, { address = it }, Modifier.fillMaxWidth().testTag("address"),
            enabled = !busy, label = { Text("巡检地址") }, singleLine = true)
        Text(
            "巡检员：${inspectorName ?: "读取中…"}",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.testTag("formInspector")
        )
        message?.let { Text(it, color = MaterialTheme.colorScheme.error, modifier = Modifier.testTag("formMessage")) }
        Button(
            enabled = !busy && address.isNotBlank(),
            modifier = Modifier.fillMaxWidth().testTag("save"),
            onClick = {
                busy = true
                scope.launch {
                    try {
                        // 照片字段沿用工程约定：多个文件名用换行分隔。
                        val recordId = dao.insert(
                            InspectionRecord(
                                taskId = task.id,
                                deviceName = task.deviceName,
                                location = address.trim(),
                                inspectorName = (inspectorName ?: "").let { if (it == "未设置") "" else it },
                                note = note.trim(),
                                photoNames = photos.joinToString("\n"),
                            )
                        )
                        if (recordId > 0) onSaved(recordId) else message = "保存失败，请重试"
                    } catch (error: CancellationException) {
                        throw error
                    } catch (_: Exception) {
                        message = "保存失败，请重试"
                    } finally {
                        busy = false
                    }
                }
            },
        ) { Text("保存巡检记录") }
    }
}

@Composable
private fun SmallButton(text: String, modifier: Modifier, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        modifier = modifier.size(30.dp),
        shape = MaterialTheme.shapes.extraLarge,
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 2.dp
    ) {
        Box(contentAlignment = Alignment.Center) { Text(text, style = MaterialTheme.typography.labelLarge) }
    }
}

/** 照片文件统一放在 filesDir/inspection-photos，文件名是随机 UUID，Room 里只存文件名。 */
object InspectionPhotos {
    fun photoFile(context: Context, name: String): File =
        File(File(context.filesDir, "inspection-photos"), name)

    fun save(context: Context, source: () -> InputStream?): String {
        val name = UUID.randomUUID().toString()
        val file = photoFile(context, name)
        file.parentFile?.mkdirs()
        try {
            checkNotNull(source()).use { input -> file.outputStream().use { input.copyTo(it) } }
            val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(file.path, options)
            check(options.outWidth > 0 && options.outHeight > 0)
            return name
        } catch (error: Exception) {
            file.delete()
            throw error
        }
    }

    fun decode(context: Context, name: String, maxSide: Int): ImageBitmap? {
        val path = photoFile(context, name).path
        val size = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(path, size)
        if (size.outWidth <= 0) return null
        var sample = 1
        while (maxOf(size.outWidth, size.outHeight) / sample > maxSide * 2) sample *= 2
        return BitmapFactory.decodeFile(path, BitmapFactory.Options().apply { inSampleSize = sample })
            ?.asImageBitmap()
    }
}

@Composable
internal fun PhotoStrip(photos: List<String>) {
    var selected by remember { mutableStateOf<String?>(null) }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        photos.forEachIndexed { index, name ->
            StoredPhoto(name, Modifier.weight(1f).aspectRatio(1f).clickable { selected = name }, "现场照片 ${index + 1}")
        }
    }
    selected?.let { name ->
        AlertDialog(
            onDismissRequest = { selected = null },
            text = { StoredPhoto(name, Modifier.fillMaxWidth().height(320.dp), "现场照片预览") },
            confirmButton = { TextButton(onClick = { selected = null }) { Text("关闭") } },
        )
    }
}

@Composable
internal fun PageHeading(title: String, onBack: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        TextButton(onClick = onBack) { Text("‹ 返回") }
        Text(title, style = MaterialTheme.typography.headlineSmall)
    }
}

