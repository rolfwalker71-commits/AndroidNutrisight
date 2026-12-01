package ch.rolfwalker.nutrisight.ui.screens.capture

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ExperimentalGetImage
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import ch.rolfwalker.nutrisight.capture.ImageProcessing
import ch.rolfwalker.nutrisight.core.Fmt
import ch.rolfwalker.nutrisight.core.Lang
import ch.rolfwalker.nutrisight.core.Meal
import ch.rolfwalker.nutrisight.core.fmt
import ch.rolfwalker.nutrisight.ui.Brand
import ch.rolfwalker.nutrisight.ui.MealThumbnail
import ch.rolfwalker.nutrisight.ui.Tok
import com.google.mlkit.vision.barcode.BarcodeScannerOptions
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.common.InputImage
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.util.concurrent.Executors

// ---- Numbers ------------------------------------------------------------------------------------------------------

/** Number without grouping (".number.grouping(.never)"): "125", "12.5". */
fun plain(value: Double): String = DecimalFormat("0.##", DecimalFormatSymbols(Lang.locale)).format(value)

/** Parses user input with "." or ",". */
fun parseNumber(text: String): Double? = text.trim().replace(",", ".").replace("'", "").replace("’", "").toDoubleOrNull()

/**
 * Decimal input field bound to a Double. Keeps its own text while typing and follows outside changes of [value]
 * (e.g. scaling).
 */
@Composable
fun NumberField(
    value: Double?,
    onValue: (Double?) -> Unit,
    modifier: Modifier = Modifier,
    placeholder: String = "0",
    textStyle: TextStyle = MaterialTheme.typography.bodyLarge.copy(textAlign = TextAlign.End),
) {
    var text by remember { mutableStateOf(value?.let(::plain) ?: "") }
    // Follow outside changes only (an empty field and 0 count as equal, so clearing the field is possible).
    LaunchedEffect(value) { if ((parseNumber(text) ?: 0.0) != (value ?: 0.0)) text = value?.let(::plain) ?: "" }
    TextField(
        value = text,
        onValueChange = { t -> text = t; onValue(parseNumber(t)) },
        modifier = modifier,
        singleLine = true,
        placeholder = { Text(placeholder, style = textStyle, modifier = Modifier.fillMaxWidth(), color = Tok.tertiary) },
        textStyle = textStyle,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        colors = fieldColors(),
        shape = RoundedCornerShape(8.dp),
    )
}

@Composable
fun fieldColors() = TextFieldDefaults.colors(
    focusedContainerColor = Tok.fill, unfocusedContainerColor = Tok.fill, disabledContainerColor = Tok.fill,
    focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent, disabledIndicatorColor = Color.Transparent,
)

/** Plain text field without underline on a filled background. */
@Composable
fun PlainField(value: String, onValue: (String) -> Unit, placeholder: String, modifier: Modifier = Modifier, singleLine: Boolean = true, minLines: Int = 1, maxLines: Int = 1, textStyle: TextStyle = MaterialTheme.typography.bodyLarge) {
    TextField(
        value = value, onValueChange = onValue, modifier = modifier.fillMaxWidth(),
        placeholder = { Text(placeholder, color = Tok.tertiary, style = textStyle) },
        singleLine = singleLine, minLines = minLines, maxLines = if (singleLine) 1 else maxLines,
        textStyle = textStyle, colors = fieldColors(), shape = RoundedCornerShape(12.dp),
    )
}

// ---- Buttons ------------------------------------------------------------------------------------------------------

/** Prominent full-width button (.borderedProminent) with optional spinner. */
@Composable
fun ProminentButton(title: String, icon: ImageVector?, enabled: Boolean = true, loading: Boolean = false, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Button(
        onClick = onClick, enabled = enabled && !loading, modifier = modifier.fillMaxWidth().height(52.dp),
        shape = RoundedCornerShape(14.dp), colors = ButtonDefaults.buttonColors(containerColor = Brand.accent, contentColor = Color.White),
    ) {
        if (loading) CircularProgressIndicator(Modifier.size(22.dp), color = Color.White, strokeWidth = 2.dp)
        else {
            if (icon != null) { Icon(icon, null, Modifier.size(20.dp)); Spacer(Modifier.width(8.dp)) }
            Text(title, fontWeight = FontWeight.SemiBold)
        }
    }
}

/** Card like the iOS `.card()` modifier, as a column. */
@Composable
fun CardColumn(modifier: Modifier = Modifier, spacing: Dp = 10.dp, content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit) {
    Column(modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(Tok.card).padding(16.dp), verticalArrangement = Arrangement.spacedBy(spacing), content = content)
}

// ---- Meal row (MealRow in TodayView.swift) -----------------------------------------------------------------------

@Composable
fun CaptureMealRow(meal: Meal, modifier: Modifier = Modifier) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        MealThumbnail(meal)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(meal.name, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium, maxLines = 1, modifier = Modifier.weight(1f, fill = false))
                if (meal.isFavorite) Icon(Icons.Filled.Star, null, tint = Tok.yellow, modifier = Modifier.size(12.dp))
            }
            val t = meal.totals
            Text(
                "${Fmt.time(meal.date)} · ${meal.totalGrams.fmt(0)} g · E ${t.protein.fmt(0)} K ${t.carbs.fmt(0)} F ${t.fat.fmt(0)}",
                style = MaterialTheme.typography.bodySmall, color = Tok.secondary, maxLines = 1,
            )
        }
        Column(horizontalAlignment = Alignment.End) {
            Text(meal.totals.calories.fmt(0), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            Text("kcal", style = MaterialTheme.typography.labelSmall, color = Tok.secondary)
        }
    }
}

// ---- Images -------------------------------------------------------------------------------------------------------

@Composable
fun rememberBitmap(data: ByteArray?, maxEdge: Int = 1280): Bitmap? = remember(data) { data?.let { ImageProcessing.decode(it, maxEdge) } }

@Composable
fun PhotoBox(data: ByteArray, height: Dp, modifier: Modifier = Modifier, overlay: @Composable () -> Unit = {}) {
    val bmp = rememberBitmap(data)
    Box(modifier.fillMaxWidth().height(height).clip(RoundedCornerShape(24.dp)).background(Tok.fill)) {
        if (bmp != null) Image(bmp.asImageBitmap(), null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        overlay()
    }
}

// ---- Scan overlay (ScanOverlay in Illustrations.swift) -----------------------------------------------------------

/** Darkened photo with an animated scan band and four white corner marks. */
@Composable
fun ScanOverlay(modifier: Modifier = Modifier) {
    val t = rememberInfiniteTransition(label = "scan")
    val phase by t.animateFloat(0f, 1f, infiniteRepeatable(tween(1400, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "phase")
    BoxWithConstraints(modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.28f))) {
        val h = maxHeight
        val bandY = (-h / 2 + 40.dp) + (h - 80.dp) * phase
        Box(
            Modifier.align(Alignment.Center).offset(y = bandY).fillMaxWidth().height(70.dp).clip(RoundedCornerShape(14.dp))
                .background(Brush.verticalGradient(listOf(Color.Transparent, Brand.accentLight.copy(alpha = 0.9f), Color.Transparent)))
        )
        Canvas(Modifier.fillMaxSize()) {
            val m = 28.dp.toPx()
            val s = 34.dp.toPx()
            val centers = listOf(Offset(m, m), Offset(size.width - m, m), Offset(size.width - m, size.height - m), Offset(m, size.height - m))
            centers.forEachIndexed { i, c ->
                rotate(i * 90f, pivot = c) {
                    val p = Path().apply {
                        moveTo(c.x - s / 2, c.y + s / 2); lineTo(c.x - s / 2, c.y - s / 2); lineTo(c.x + s / 2, c.y - s / 2)
                    }
                    drawPath(p, Color.White, style = Stroke(5.dp.toPx(), cap = StrokeCap.Round))
                }
            }
        }
    }
}

/** Capsule label on a translucent background (the glass pills of iOS). */
@Composable
fun Pill(text: String, icon: ImageVector? = null, modifier: Modifier = Modifier) {
    Row(
        modifier.clip(CircleShape).background(Tok.card.copy(alpha = 0.92f)).padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (icon != null) Icon(icon, null, Modifier.size(18.dp), tint = Tok.label)
        Text(text, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium, color = Tok.label)
    }
}

// ---- Camera permission -------------------------------------------------------------------------------------------

fun hasCameraPermission(ctx: Context) = ContextCompat.checkSelfPermission(ctx, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED

fun hasCamera(ctx: Context) = ctx.packageManager.hasSystemFeature(PackageManager.FEATURE_CAMERA_ANY)

/** Returns a function that runs [then] with the result of the (runtime) camera permission request. */
@Composable
fun rememberCameraPermission(then: (Boolean) -> Unit): () -> Unit {
    val ctx = LocalContext.current
    var pending by remember { mutableStateOf<((Boolean) -> Unit)?>(null) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        pending?.invoke(granted); pending = null
    }
    return {
        if (!hasCamera(ctx)) then(false)
        else if (hasCameraPermission(ctx)) then(true)
        else { pending = then; launcher.launch(Manifest.permission.CAMERA) }
    }
}

// ---- Camera (CameraPicker) ---------------------------------------------------------------------------------------

/** Full-screen CameraX photo capture. Delivers a downscaled JPEG, or null on cancel. */
@Composable
fun CameraCaptureDialog(onResult: (ByteArray?) -> Unit) {
    Dialog(onDismissRequest = { onResult(null) }, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        val ctx = LocalContext.current
        val owner = LocalLifecycleOwner.current
        val capture = remember { ImageCapture.Builder().setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY).build() }
        val executor = remember { Executors.newSingleThreadExecutor() }
        var busy by remember { mutableStateOf(false) }
        DisposableEffect(Unit) { onDispose { executor.shutdown() } }
        Box(Modifier.fillMaxSize().background(Color.Black)) {
            AndroidView(
                factory = { c ->
                    val view = PreviewView(c).apply { scaleType = PreviewView.ScaleType.FIT_CENTER }
                    val future = ProcessCameraProvider.getInstance(c)
                    future.addListener({
                        val provider = future.get()
                        val preview = Preview.Builder().build().also { it.surfaceProvider = view.surfaceProvider }
                        runCatching {
                            provider.unbindAll()
                            provider.bindToLifecycle(owner, CameraSelector.DEFAULT_BACK_CAMERA, preview, capture)
                        }
                    }, ContextCompat.getMainExecutor(c))
                    view
                },
                onRelease = { runCatching { ProcessCameraProvider.getInstance(ctx).get().unbindAll() } },
                modifier = Modifier.fillMaxSize(),
            )
            IconButton(onClick = { onResult(null) }, modifier = Modifier.statusBarsPadding().padding(12.dp).align(Alignment.TopStart)) {
                Icon(Icons.Filled.Close, "Abbrechen", tint = Color.White)
            }
            Box(
                Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 28.dp).size(76.dp)
                    .border(4.dp, Color.White, CircleShape).padding(8.dp).clip(CircleShape)
                    .background(if (busy) Color.White.copy(alpha = 0.4f) else Color.White)
                    .let { m ->
                        if (busy) m else m.then(Modifier.clickableNoRipple {
                            busy = true
                            capture.takePicture(executor, object : ImageCapture.OnImageCapturedCallback() {
                                override fun onCaptureSuccess(image: ImageProxy) {
                                    val jpeg = runCatching {
                                        val bmp = ImageProcessing.rotate(image.toBitmap(), image.imageInfo.rotationDegrees)
                                        ImageProcessing.jpeg(bmp)
                                    }.getOrNull()
                                    image.close()
                                    ContextCompat.getMainExecutor(ctx).execute { busy = false; onResult(jpeg) }
                                }

                                override fun onError(exception: ImageCaptureException) {
                                    ContextCompat.getMainExecutor(ctx).execute { busy = false }
                                }
                            })
                        })
                    },
            )
        }
    }
}

private fun Modifier.clickableNoRipple(onClick: () -> Unit): Modifier = this.then(Modifier.clickable(onClick = onClick))

// ---- Barcode scanner (DataScannerViewController) -----------------------------------------------------------------

/** Live CameraX preview with ML Kit barcode recognition (EAN-13, EAN-8, UPC-E, Code 128, QR). */
@androidx.annotation.OptIn(ExperimentalGetImage::class)
@Composable
fun BarcodeScannerView(modifier: Modifier = Modifier, onCode: (String) -> Unit) {
    val ctx = LocalContext.current
    val owner = LocalLifecycleOwner.current
    val latest = androidx.compose.runtime.rememberUpdatedState(onCode)
    val executor = remember { Executors.newSingleThreadExecutor() }
    val scanner = remember {
        BarcodeScanning.getClient(
            BarcodeScannerOptions.Builder().setBarcodeFormats(
                Barcode.FORMAT_EAN_13, Barcode.FORMAT_EAN_8, Barcode.FORMAT_UPC_E, Barcode.FORMAT_UPC_A, Barcode.FORMAT_CODE_128, Barcode.FORMAT_QR_CODE,
            ).build()
        )
    }
    DisposableEffect(Unit) { onDispose { scanner.close(); executor.shutdown() } }
    AndroidView(
        factory = { c ->
            val view = PreviewView(c).apply { scaleType = PreviewView.ScaleType.FILL_CENTER }
            val future = ProcessCameraProvider.getInstance(c)
            future.addListener({
                val provider = future.get()
                val preview = Preview.Builder().build().also { it.surfaceProvider = view.surfaceProvider }
                val analysis = ImageAnalysis.Builder().setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST).build()
                analysis.setAnalyzer(executor) { proxy ->
                    val media = proxy.image
                    if (media == null) { proxy.close(); return@setAnalyzer }
                    val input = InputImage.fromMediaImage(media, proxy.imageInfo.rotationDegrees)
                    scanner.process(input)
                        .addOnSuccessListener { codes ->
                            codes.firstNotNullOfOrNull { it.rawValue }?.let { code -> ContextCompat.getMainExecutor(c).execute { latest.value(code) } }
                        }
                        .addOnCompleteListener { proxy.close() }
                }
                runCatching {
                    provider.unbindAll()
                    provider.bindToLifecycle(owner, CameraSelector.DEFAULT_BACK_CAMERA, preview, analysis)
                }
            }, ContextCompat.getMainExecutor(c))
            view
        },
        onRelease = { runCatching { ProcessCameraProvider.getInstance(ctx).get().unbindAll() } },
        modifier = modifier,
    )
}

// ---- Full-screen sheet (sheets of the iOS editor) ---------------------------------------------------------------

/** Full-screen dialog on the grouped background (iOS sheet with NavigationStack). */
@Composable
fun FullScreenSheet(onDismiss: () -> Unit, content: @Composable () -> Unit) {
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        Box(Modifier.fillMaxSize().background(Tok.background)) {
            val stack = remember { ch.rolfwalker.nutrisight.ui.NavStack() }
            ch.rolfwalker.nutrisight.ui.NavHostStack(stack) { content() }
        }
    }
}
