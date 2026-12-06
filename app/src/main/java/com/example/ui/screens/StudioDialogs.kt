package com.example.ui.screens

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color as AndroidColor
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.EditNote
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.ui.theme.AmethystSurface
import com.example.ui.theme.AmethystSurfaceHigh
import com.example.ui.theme.ElectricViolet
import com.example.ui.theme.EmeraldOnline
import com.example.ui.theme.GlowingBorderColor
import com.example.ui.theme.MidnightVelvet
import com.example.ui.theme.MistLavender
import com.example.ui.theme.StarlightWhite
import com.example.viewmodel.YasminViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.abs

private enum class SketchFilterMode(val label: String) {
    PENCIL_SKETCH("Pencil Sketch"),
    CHARCOAL_INK("Charcoal Ink"),
    NEON_CYBER("Neon Cyber"),
    ORIGINAL("Original")
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CreateImageStudioDialog(
    viewModel: YasminViewModel,
    onDismiss: () -> Unit,
    onAskAiWithPhoto: (Uri, String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var selectedUri by remember { mutableStateOf<Uri?>(null) }
    var sourceBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var processedBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var filterMode by remember { mutableStateOf(SketchFilterMode.PENCIL_SKETCH) }
    var isProcessing by remember { mutableStateOf(false) }
    var saveFeedback by remember { mutableStateOf<String?>(null) }

    val photoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            selectedUri = uri
            saveFeedback = null
            scope.launch {
                isProcessing = true
                val bmp = viewModel.loadScaledBitmap(uri)
                sourceBitmap = bmp
                processedBitmap = bmp?.let { applySketchFilter(it, filterMode) }
                isProcessing = false
            }
        }
    }

    LaunchedEffect(filterMode, sourceBitmap) {
        val src = sourceBitmap ?: return@LaunchedEffect
        isProcessing = true
        processedBitmap = applySketchFilter(src, filterMode)
        isProcessing = false
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.94f)
                .border(1.dp, GlowingBorderColor, RoundedCornerShape(28.dp)),
            shape = RoundedCornerShape(28.dp),
            color = MidnightVelvet
        ) {
            Column(
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            "Create Image Studio",
                            style = MaterialTheme.typography.titleLarge,
                            color = StarlightWhite,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            "Photos into pencil sketches & cyber art",
                            style = MaterialTheme.typography.bodySmall,
                            color = MistLavender
                        )
                    }
                    IconButton(onClick = onDismiss, modifier = Modifier.testTag("close_image_studio")) {
                        Icon(Icons.Filled.Close, contentDescription = "Close", tint = MistLavender)
                    }
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(240.dp)
                        .clip(RoundedCornerShape(20.dp))
                        .background(AmethystSurface)
                        .border(1.dp, GlowingBorderColor.copy(alpha = 0.5f), RoundedCornerShape(20.dp))
                        .clickable {
                            photoPicker.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        },
                    contentAlignment = Alignment.Center
                ) {
                    when {
                        isProcessing -> {
                            CircularProgressIndicator(color = ElectricViolet)
                        }
                        processedBitmap != null -> {
                            Image(
                                bitmap = processedBitmap!!.asImageBitmap(),
                                contentDescription = "Transformed artwork",
                                contentScale = ContentScale.Fit,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                        else -> {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    Icons.Filled.PhotoLibrary,
                                    contentDescription = "Pick photo",
                                    tint = ElectricViolet,
                                    modifier = Modifier.size(44.dp)
                                )
                                Text(
                                    "Tap to pick any photo from Gallery",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = StarlightWhite
                                )
                                Text(
                                    "Uses Android Photo Picker (no storage permission needed)",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MistLavender
                                )
                            }
                        }
                    }
                }

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    SketchFilterMode.entries.forEach { mode ->
                        FilterChip(
                            selected = filterMode == mode,
                            onClick = { filterMode = mode },
                            label = { Text(mode.label) }
                        )
                    }
                }

                if (saveFeedback != null) {
                    Text(
                        text = saveFeedback!!,
                        style = MaterialTheme.typography.bodySmall,
                        color = EmeraldOnline
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            photoPicker.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        },
                        modifier = Modifier.weight(1f).testTag("pick_photo_button")
                    ) {
                        Icon(Icons.Filled.PhotoLibrary, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.size(6.dp))
                        Text("Pick Photo")
                    }
                    Button(
                        onClick = {
                            val bmp = processedBitmap ?: return@Button
                            scope.launch {
                                val saved = saveBitmapToGallery(context, bmp, filterMode.name.lowercase())
                                saveFeedback = if (saved) "Saved to Pictures/YasminAI!" else "Could not save image."
                            }
                        },
                        enabled = processedBitmap != null,
                        colors = ButtonDefaults.buttonColors(containerColor = ElectricViolet),
                        modifier = Modifier.weight(1f).testTag("save_sketch_button")
                    ) {
                        Icon(Icons.Filled.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.size(6.dp))
                        Text("Save Art")
                    }
                }

                if (selectedUri != null) {
                    OutlinedButton(
                        onClick = {
                            onAskAiWithPhoto(
                                selectedUri!!,
                                "Analyze this photo and suggest creative artistic ideas or captions."
                            )
                            onDismiss()
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Filled.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.size(6.dp))
                        Text("Analyze & Describe with YASMIN Vision")
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun WriteStudioDialog(
    onDismiss: () -> Unit,
    onSubmitPrompt: (String) -> Unit
) {
    val templates = listOf(
        "Quick Notes" to "Create clean, structured bullet notes about: ",
        "Write Code" to "Write clean, production-ready code with explanation for: ",
        "Email / Message" to "Draft a clear, natural message/email for: ",
        "Story / Script" to "Write an engaging creative story/script about: ",
        "Hindi / Hinglish Caption" to "Write 5 catchy Hinglish captions for: "
    )
    var selectedTemplate by remember { mutableStateOf(templates.first()) }
    var topicText by remember { mutableStateOf("") }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.92f)
                .border(1.dp, GlowingBorderColor, RoundedCornerShape(28.dp)),
            shape = RoundedCornerShape(28.dp),
            color = MidnightVelvet
        ) {
            Column(
                modifier = Modifier.padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Filled.EditNote, contentDescription = null, tint = ElectricViolet)
                        Text(
                            "Write Studio",
                            style = MaterialTheme.typography.titleLarge,
                            color = StarlightWhite,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Filled.Close, contentDescription = "Close", tint = MistLavender)
                    }
                }

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    templates.forEach { tpl ->
                        FilterChip(
                            selected = selectedTemplate == tpl,
                            onClick = { selectedTemplate = tpl },
                            label = { Text(tpl.first) }
                        )
                    }
                }

                OutlinedTextField(
                    value = topicText,
                    onValueChange = { topicText = it },
                    label = { Text("What should YASMIN write?") },
                    placeholder = { Text("e.g. Birthday wish for best friend, Kotlin timer code...") },
                    minLines = 3,
                    modifier = Modifier.fillMaxWidth().testTag("write_studio_input")
                )

                Button(
                    onClick = {
                        if (topicText.isNotBlank()) {
                            onSubmitPrompt(selectedTemplate.second + topicText.trim())
                            onDismiss()
                        }
                    },
                    enabled = topicText.isNotBlank(),
                    colors = ButtonDefaults.buttonColors(containerColor = ElectricViolet),
                    shape = RoundedCornerShape(999.dp),
                    modifier = Modifier.fillMaxWidth().height(48.dp).testTag("write_studio_generate")
                ) {
                    Text("Generate in Chat", fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

private suspend fun applySketchFilter(source: Bitmap, mode: SketchFilterMode): Bitmap = withContext(Dispatchers.Default) {
    if (mode == SketchFilterMode.ORIGINAL) return@withContext source

    val maxDim = 640
    val scale = minOf(1f, maxDim.toFloat() / maxOf(source.width, source.height).coerceAtLeast(1))
    val w = (source.width * scale).toInt().coerceAtLeast(2)
    val h = (source.height * scale).toInt().coerceAtLeast(2)
    val scaled = Bitmap.createScaledBitmap(source, w, h, true)

    val pixels = IntArray(w * h)
    scaled.getPixels(pixels, 0, w, 0, 0, w, h)
    val gray = IntArray(w * h)
    for (i in pixels.indices) {
        val c = pixels[i]
        gray[i] = ((AndroidColor.red(c) * 30 + AndroidColor.green(c) * 59 + AndroidColor.blue(c) * 11) / 100)
    }

    val out = IntArray(w * h)
    for (y in 0 until h) {
        for (x in 0 until w) {
            val idx = y * w + x
            val gx = if (x in 1 until w - 1) gray[idx + 1] - gray[idx - 1] else 0
            val gy = if (y in 1 until h - 1) gray[idx + w] - gray[idx - w] else 0
            val edge = (abs(gx) + abs(gy)).coerceIn(0, 255)
            out[idx] = when (mode) {
                SketchFilterMode.PENCIL_SKETCH -> {
                    val tone = (255 - (edge * 1.85f).toInt()).coerceIn(20, 250)
                    val blended = ((tone * 0.72f) + (gray[idx] * 0.28f)).toInt().coerceIn(0, 255)
                    AndroidColor.rgb(blended, blended, (blended * 0.97f).toInt())
                }
                SketchFilterMode.CHARCOAL_INK -> {
                    val v = if (edge > 34) (255 - edge * 2.2f).toInt().coerceIn(0, 255) else (gray[idx] / 2 + 128).coerceIn(0, 255)
                    AndroidColor.rgb(v, v, v)
                }
                SketchFilterMode.NEON_CYBER -> {
                    val r = (edge * 1.4f).toInt().coerceIn(14, 230)
                    val g = (edge * 0.65f).toInt().coerceIn(8, 200)
                    val b = (edge * 2.2f + 30).toInt().coerceIn(28, 255)
                    AndroidColor.rgb(r, g, b)
                }
                SketchFilterMode.ORIGINAL -> pixels[idx]
            }
        }
    }
    Bitmap.createBitmap(out, w, h, Bitmap.Config.ARGB_8888)
}

private suspend fun saveBitmapToGallery(context: Context, bitmap: Bitmap, suffix: String): Boolean =
    withContext(Dispatchers.IO) {
        runCatching {
            val filename = "YASMIN_${suffix}_${System.currentTimeMillis()}.png"
            val values = ContentValues().apply {
                put(MediaStore.Images.Media.DISPLAY_NAME, filename)
                put(MediaStore.Images.Media.MIME_TYPE, "image/png")
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/YasminAI")
                }
            }
            val uri = context.contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                ?: return@runCatching false
            context.contentResolver.openOutputStream(uri)?.use { stream ->
                bitmap.compress(Bitmap.CompressFormat.PNG, 95, stream)
            } ?: false
        }.getOrDefault(false)
    }
