package com.example.inspectionlab4

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.InputStream
import java.util.UUID

private const val MAX_PHOTOS = 3

@Composable
internal fun PageHeading(title: String, onBack: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        TextButton(onClick = onBack) { Text("‹ 返回") }
        Text(title, style = MaterialTheme.typography.headlineSmall)
    }
}

@Composable
fun InspectionForm(task: InspectionTask, dao: InspectionRecordDao, onBack: () -> Unit, onSaved: (Long) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var note by rememberSaveable(task.id) { mutableStateOf("") }
    var address by rememberSaveable(task.id) { mutableStateOf(task.location) }
    var photos by rememberSaveable(task.id) { mutableStateOf(arrayListOf<String>()) }
    var cameraOpen by rememberSaveable { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    val remaining = MAX_PHOTOS - photos.size
    val inspectorName by remember(context) { InspectorNameStore.observe(context) }
        .collectAsState(initial = "未设置")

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
                            savePhoto(context, source)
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

    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { allowed ->
        if (allowed) cameraOpen = true else message = "请授予相机权限，或从相册选择照片"
    }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(MAX_PHOTOS)) { uris: List<Uri> ->
        // 相册返回的是 content:// URI，这里只登记“延迟打开”的输入流，真正读取和落盘交给 addPhotos。
        if (uris.isNotEmpty()) {
            addPhotos(uris.map { uri -> { context.contentResolver.openInputStream(uri) } })
        }
    }
    val discard: () -> Unit = {
        if (!busy) {
            photos.forEach { photoFile(context, it).delete() }
            onBack()
        }
    }
    BackHandler { if (cameraOpen) cameraOpen = false else discard() }
    if (cameraOpen) {
        InspectionCamera(
            onBack = { cameraOpen = false },
            onPhoto = { bytes ->
                cameraOpen = false
                addPhotos(listOf({ bytes.inputStream() }))
            },
        )
        return
    }

    Column(
        Modifier.fillMaxSize().imePadding().verticalScroll(rememberScrollState()).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        PageHeading("填写巡检", discard)
        Text(task.deviceName, style = MaterialTheme.typography.titleLarge)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("现场照片", style = MaterialTheme.typography.titleMedium)
            Text("${photos.size} / $MAX_PHOTOS", Modifier.testTag("photo_count"))
        }
        PhotoStrip(photos, onRemove = { name ->
            if (!busy) {
                photos = ArrayList(photos - name)
                photoFile(context, name).delete()
            }
        })
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(
                onClick = {
                    if (ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) {
                        cameraOpen = true
                    } else {
                        permission.launch(Manifest.permission.CAMERA)
                    }
                },
                enabled = !busy && remaining > 0,
                modifier = Modifier.weight(1f),
            ) { Text("App 内拍照") }
            OutlinedButton(
                onClick = { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                enabled = !busy && remaining > 0,
                modifier = Modifier.weight(1f),
            ) { Text("从相册选择") }
        }
        OutlinedTextField(note, { note = it }, Modifier.fillMaxWidth().testTag("note"),
            enabled = !busy, label = { Text("备注") }, minLines = 2, maxLines = 4)
        OutlinedTextField(address, { address = it }, Modifier.fillMaxWidth().testTag("address"),
            enabled = !busy, label = { Text("巡检地址") }, singleLine = true)
        Text("GPS 定位 · 下节课接入", color = MaterialTheme.colorScheme.onSurfaceVariant)
        message?.let { Text(it, color = MaterialTheme.colorScheme.error) }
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
                                inspectorName = if (inspectorName == "未设置") "" else inspectorName,
                                note = note.trim(),
                                photoNames = photos.joinToString("\n"),
                            )
                        )
                        if (recordId > 0) {
                            onSaved(recordId)
                        } else {
                            message = "保存失败，请重试"
                        }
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

private fun photoFile(context: Context, name: String): File =
    File(File(context.filesDir, "inspection-photos"), name)

private fun savePhoto(context: Context, source: () -> InputStream?): String {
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

@Composable
internal fun PhotoStrip(photos: List<String>, onRemove: ((String) -> Unit)? = null) {
    var selected by remember { mutableStateOf<String?>(null) }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        photos.forEachIndexed { index, name ->
            Box(Modifier.weight(1f).aspectRatio(1f)) {
                StoredPhoto(name, "现场照片 ${index + 1}", Modifier.fillMaxSize().clickable { selected = name }, 320)
                if (onRemove != null) {
                    FilledTonalIconButton(onClick = { onRemove(name) }, modifier = Modifier.align(Alignment.TopEnd)) {
                        Text("×")
                    }
                }
            }
        }
    }
    selected?.let { name ->
        AlertDialog(
            onDismissRequest = { selected = null },
            text = { StoredPhoto(name, "现场照片预览", Modifier.fillMaxWidth().height(320.dp), 1280, ContentScale.Fit) },
            confirmButton = { TextButton(onClick = { selected = null }) { Text("关闭") } },
        )
    }
}

@Composable
private fun StoredPhoto(name: String, description: String, modifier: Modifier, maxSide: Int,
                        scale: ContentScale = ContentScale.Crop) {
    val context = LocalContext.current
    val bitmap by produceState<ImageBitmap?>(null, name, maxSide) {
        value = withContext(Dispatchers.IO) {
            val path = photoFile(context, name).path
            val size = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(path, size)
            var sample = 1
            while (maxOf(size.outWidth, size.outHeight) / sample > maxSide * 2) sample *= 2
            BitmapFactory.decodeFile(path, BitmapFactory.Options().apply { inSampleSize = sample })?.asImageBitmap()
        }
    }
    val image = bitmap
    if (image != null) Image(image, description, modifier, contentScale = scale)
    else Box(modifier, contentAlignment = Alignment.Center) { Text("照片预览") }
}
