package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.util.Size
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.OptIn
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.ExperimentalGetImage
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AddBox
import androidx.compose.material.icons.filled.AddShoppingCart
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.FlashOff
import androidx.compose.material.icons.filled.FlashOn
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.Keyboard
import androidx.compose.material.icons.filled.QrCode
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Storefront
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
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
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.airbnb.lottie.compose.LottieAnimation
import com.airbnb.lottie.compose.LottieCompositionSpec
import com.airbnb.lottie.compose.LottieConstants
import com.airbnb.lottie.compose.rememberLottieComposition
import com.example.R
import com.example.data.model.BarcodeFormatType
import com.example.data.model.Product
import com.example.data.model.Store
import com.example.ui.components.KobaltProductImage
import com.example.ui.components.formatDualMoney
import com.example.ui.theme.CobaltPrimary
import com.example.ui.theme.CyanAccent
import com.example.ui.theme.LocalKobaltColors
import com.example.ui.theme.ManropeFontFamily
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.common.InputImage
import java.util.concurrent.Executors

enum class ScannerPurpose {
    GENERAL,
    STORE_JOIN,
    FILL_PRODUCT_BARCODE
}

data class ScannedCodeResult(
    val rawValue: String,
    val formatType: BarcodeFormatType,
)

@OptIn(ExperimentalGetImage::class)
@Composable
fun ScannerScreen(
    store: Store,
    products: List<Product>,
    purpose: ScannerPurpose = ScannerPurpose.GENERAL,
    onClose: () -> Unit,
    onRegisterNewProduct: (barcode: String, format: BarcodeFormatType) -> Unit,
    onOpenExistingProduct: (Product) -> Unit,
    onAddProductToCart: (Product) -> Unit,
    onJoinStoreScanned: (String) -> Unit,
    onBarcodeCapturedForForm: (barcode: String, format: BarcodeFormatType) -> Unit,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val kobaltColors = LocalKobaltColors.current

    var hasCameraPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED
        )
    }
    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted -> hasCameraPermission = granted }

    LaunchedEffect(Unit) {
        if (!hasCameraPermission) {
            permissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    var torchEnabled by remember { mutableStateOf(false) }
    var cameraRef by remember { mutableStateOf<Camera?>(null) }
    var detectedResult by remember { mutableStateOf<ScannedCodeResult?>(null) }
    var manualEntryMode by remember { mutableStateOf(false) }
    var manualCodeInput by remember { mutableStateOf("") }

    fun turnOffTorch() {
        torchEnabled = false
        runCatching { cameraRef?.cameraControl?.enableTorch(false) }
    }

    DisposableEffect(Unit) {
        onDispose {
            runCatching { cameraRef?.cameraControl?.enableTorch(false) }
        }
    }

    LaunchedEffect(torchEnabled, cameraRef) {
        runCatching { cameraRef?.cameraControl?.enableTorch(torchEnabled) }
    }

    // Also auto-turn off torch if purpose is product registration or barcode capture as soon as a code is locked
    LaunchedEffect(detectedResult) {
        if (detectedResult != null && purpose == ScannerPurpose.FILL_PRODUCT_BARCODE) {
            turnOffTorch()
        }
    }

    val matchedProduct = remember(detectedResult, products) {
        val code = detectedResult?.rawValue?.trim() ?: return@remember null
        products.firstOrNull {
            it.barcode.equals(code, ignoreCase = true) || it.sku.equals(code, ignoreCase = true)
        }
    }

    val isJoinPayload = remember(detectedResult, purpose) {
        val code = detectedResult?.rawValue?.trim() ?: return@remember false
        purpose == ScannerPurpose.STORE_JOIN ||
            code.startsWith("kobaltpos://join/", ignoreCase = true) ||
            code.matches(Regex("^KBL-\\d{4}-[A-Z0-9]{2}$", RegexOption.IGNORE_CASE))
    }

    val reticleWidth by animateDpAsState(
        targetValue = when (detectedResult?.formatType) {
            BarcodeFormatType.QR -> 228.dp
            BarcodeFormatType.BARCODE -> 312.dp
            null -> 244.dp
        },
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow, dampingRatio = 0.78f),
        label = "reticleWidth",
    )
    val reticleHeight by animateDpAsState(
        targetValue = when (detectedResult?.formatType) {
            BarcodeFormatType.QR -> 228.dp
            BarcodeFormatType.BARCODE -> 158.dp
            null -> 208.dp
        },
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow, dampingRatio = 0.78f),
        label = "reticleHeight",
    )
    val reticleBorderColor by animateColorAsState(
        targetValue = when (detectedResult?.formatType) {
            BarcodeFormatType.QR -> CyanAccent
            BarcodeFormatType.BARCODE -> Color(0xFF2E7BFF)
            null -> Color.White.copy(alpha = 0.7f)
        },
        label = "reticleColor",
    )

    val lottieComposition by rememberLottieComposition(LottieCompositionSpec.RawRes(R.raw.scanner))

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black),
    ) {
        if (hasCameraPermission && !manualEntryMode) {
            val cameraExecutor = remember { Executors.newSingleThreadExecutor() }
            val scannerClient = remember { BarcodeScanning.getClient() }

            DisposableEffect(Unit) {
                onDispose {
                    runCatching { scannerClient.close() }
                    cameraExecutor.shutdown()
                }
            }

            AndroidView(
                modifier = Modifier.fillMaxSize(),
                factory = { ctx ->
                    val previewView = PreviewView(ctx).apply {
                        scaleType = PreviewView.ScaleType.FILL_CENTER
                    }
                    val providerFuture = ProcessCameraProvider.getInstance(ctx)
                    providerFuture.addListener({
                        val provider = providerFuture.get()
                        val preview = Preview.Builder().build().also {
                            it.surfaceProvider = previewView.surfaceProvider
                        }
                        val analysis = ImageAnalysis.Builder()
                            .setTargetResolution(Size(1280, 720))
                            .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                            .build()

                        analysis.setAnalyzer(cameraExecutor) { imageProxy ->
                            val mediaImage = imageProxy.image
                            if (mediaImage != null && detectedResult == null) {
                                val input = InputImage.fromMediaImage(
                                    mediaImage,
                                    imageProxy.imageInfo.rotationDegrees
                                )
                                scannerClient.process(input)
                                    .addOnSuccessListener { barcodes ->
                                        val first = barcodes.firstOrNull { !it.rawValue.isNullOrBlank() }
                                        if (first != null && detectedResult == null) {
                                            val raw = first.rawValue!!.trim()
                                            val fmt = if (first.format == Barcode.FORMAT_QR_CODE) {
                                                BarcodeFormatType.QR
                                            } else {
                                                BarcodeFormatType.BARCODE
                                            }
                                            detectedResult = ScannedCodeResult(raw, fmt)
                                        }
                                    }
                                    .addOnCompleteListener {
                                        imageProxy.close()
                                    }
                            } else {
                                imageProxy.close()
                            }
                        }

                        runCatching {
                            provider.unbindAll()
                            val cam = provider.bindToLifecycle(
                                lifecycleOwner,
                                CameraSelector.DEFAULT_BACK_CAMERA,
                                preview,
                                analysis,
                            )
                            cameraRef = cam
                        }
                    }, ContextCompat.getMainExecutor(ctx))
                    previewView
                },
            )
        } else {
            // Permission denied or manual code input mode
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.background),
                contentAlignment = Alignment.Center,
            ) {
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 24.dp),
                    shape = RoundedCornerShape(22.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                ) {
                    Column(
                        modifier = Modifier.padding(22.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Icon(
                            imageVector = Icons.Default.QrCodeScanner,
                            contentDescription = null,
                            tint = kobaltColors.cyanHighlight,
                            modifier = Modifier.size(44.dp),
                        )
                        Text(
                            text = if (hasCameraPermission) "Ingreso manual de código" else "Permiso de cámara requerido",
                            style = MaterialTheme.typography.titleMedium.copy(fontFamily = ManropeFontFamily),
                        )
                        Text(
                            text = if (hasCameraPermission) {
                                "Escribe o pega un código de barras, SKU o código QR de tienda."
                            } else {
                                "Autoriza la cámara para escanear códigos de barras y QR, o ingresa un código manualmente."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        if (!hasCameraPermission) {
                            Button(
                                onClick = { permissionLauncher.launch(Manifest.permission.CAMERA) },
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text("Permitir cámara")
                            }
                        }
                        OutlinedTextField(
                            value = manualCodeInput,
                            onValueChange = { manualCodeInput = it },
                            label = { Text("Código de barras o QR") },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("scanner_manual_input"),
                            shape = RoundedCornerShape(14.dp),
                        )
                        Button(
                            onClick = {
                                val trimmed = manualCodeInput.trim()
                                if (trimmed.isNotEmpty()) {
                                    val fmt = if (trimmed.startsWith("KBL-", true) || trimmed.contains("kobaltpos://", true)) {
                                        BarcodeFormatType.QR
                                    } else {
                                        BarcodeFormatType.BARCODE
                                    }
                                    detectedResult = ScannedCodeResult(trimmed, fmt)
                                    manualEntryMode = false
                                }
                            },
                            enabled = manualCodeInput.isNotBlank(),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("scanner_manual_submit"),
                            shape = RoundedCornerShape(14.dp),
                        ) {
                            Text("Usar código")
                        }
                    }
                }
            }
        }

        // Dark translucent vignette + top controls
        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            // Top bar overlay
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Surface(
                    shape = CircleShape,
                    color = Color.Black.copy(alpha = 0.55f),
                ) {
                    IconButton(
                        onClick = {
                            turnOffTorch()
                            onClose()
                        },
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("scanner_back_button"),
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Cerrar escáner",
                            tint = Color.White,
                        )
                    }
                }

                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = Color.Black.copy(alpha = 0.62f),
                    border = BorderStroke(1.dp, reticleBorderColor.copy(alpha = 0.5f)),
                ) {
                    Text(
                        text = when {
                            detectedResult?.formatType == BarcodeFormatType.QR -> "Código QR detectado"
                            detectedResult?.formatType == BarcodeFormatType.BARCODE -> "Código de Barras detectado"
                            purpose == ScannerPurpose.STORE_JOIN -> "Escanea QR de tienda"
                            purpose == ScannerPurpose.FILL_PRODUCT_BARCODE -> "Escanea código del producto"
                            else -> "Apunta a un Código o QR"
                        },
                        style = MaterialTheme.typography.labelLarge,
                        color = Color.White,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Surface(
                        shape = CircleShape,
                        color = Color.Black.copy(alpha = 0.55f),
                    ) {
                        IconButton(
                            onClick = { manualEntryMode = !manualEntryMode },
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("scanner_manual_toggle"),
                        ) {
                            Icon(
                                imageVector = Icons.Default.Keyboard,
                                contentDescription = "Ingreso manual",
                                tint = Color.White,
                            )
                        }
                    }

                    if (hasCameraPermission && !manualEntryMode) {
                        Surface(
                            shape = CircleShape,
                            color = if (torchEnabled) CyanAccent else Color.Black.copy(alpha = 0.55f),
                        ) {
                            IconButton(
                                onClick = { torchEnabled = !torchEnabled },
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("scanner_torch_button"),
                            ) {
                                Icon(
                                    imageVector = if (torchEnabled) Icons.Default.FlashOn else Icons.Default.FlashOff,
                                    contentDescription = if (torchEnabled) "Apagar linterna" else "Encender linterna",
                                    tint = if (torchEnabled) Color(0xFF00242A) else Color.White,
                                )
                            }
                        }
                    }
                }
            }

            // Center dynamic animated reticle with transparent Lottie scanner inside
            if (hasCameraPermission && !manualEntryMode) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    contentAlignment = Alignment.Center,
                ) {
                    Box(
                        modifier = Modifier
                            .size(width = reticleWidth, height = reticleHeight)
                            .clip(RoundedCornerShape(22.dp))
                            .clipToBounds()
                            .background(
                                when (detectedResult?.formatType) {
                                    BarcodeFormatType.QR -> CyanAccent.copy(alpha = 0.08f)
                                    BarcodeFormatType.BARCODE -> CobaltPrimary.copy(alpha = 0.14f)
                                    null -> Color.Transparent
                                }
                            )
                            .border(
                                width = if (detectedResult != null) 3.dp else 2.dp,
                                color = reticleBorderColor,
                                shape = RoundedCornerShape(22.dp),
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (lottieComposition != null) {
                            LottieAnimation(
                                composition = lottieComposition,
                                iterations = LottieConstants.IterateForever,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize(),
                            )
                        }
                    }
                }
            } else {
                Spacer(modifier = Modifier.weight(1f))
            }

            // Bottom floating preview card when code is detected
            AnimatedVisibility(
                visible = detectedResult != null,
                enter = slideInVertically(initialOffsetY = { it / 2 }) + fadeIn(),
            ) {
                val result = detectedResult
                if (result != null) {
                    val isQr = result.formatType == BarcodeFormatType.QR
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        shape = RoundedCornerShape(22.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                        border = BorderStroke(1.5.dp, reticleBorderColor.copy(alpha = 0.7f)),
                    ) {
                        Column(
                            modifier = Modifier.padding(18.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(999.dp),
                                    color = if (isQr) CyanAccent.copy(alpha = 0.18f) else CobaltPrimary,
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Icon(
                                            imageVector = if (isQr) Icons.Default.QrCode else Icons.Default.QrCodeScanner,
                                            contentDescription = null,
                                            tint = if (isQr) CyanAccent else Color.White,
                                            modifier = Modifier.size(16.dp),
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            text = result.formatType.label,
                                            style = MaterialTheme.typography.labelMedium,
                                            color = if (isQr) CyanAccent else Color.White,
                                        )
                                    }
                                }

                                Text(
                                    text = result.rawValue,
                                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.padding(start = 10.dp),
                                )
                            }

                            when {
                                purpose == ScannerPurpose.FILL_PRODUCT_BARCODE -> {
                                    Button(
                                        onClick = {
                                            turnOffTorch()
                                            onBarcodeCapturedForForm(result.rawValue, result.formatType)
                                        },
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(48.dp)
                                            .testTag("scanner_use_for_product_button"),
                                        shape = RoundedCornerShape(14.dp),
                                    ) {
                                        Icon(Icons.Default.CheckCircle, contentDescription = null)
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text("Usar este código en el producto")
                                    }
                                }

                                isJoinPayload -> {
                                    val cleanJoinCode = result.rawValue
                                        .removePrefix("kobaltpos://join/")
                                        .removePrefix("KOBALTPOS://JOIN/")
                                        .trim()
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(Icons.Default.Storefront, null, tint = CyanAccent)
                                        Spacer(modifier = Modifier.width(10.dp))
                                        Column {
                                            Text("Código de tienda kobaltPOS", style = MaterialTheme.typography.titleSmall)
                                            Text("ID: $cleanJoinCode", style = MaterialTheme.typography.bodySmall, color = kobaltColors.cyanHighlight)
                                        }
                                    }
                                    Button(
                                        onClick = {
                                            turnOffTorch()
                                            onJoinStoreScanned(cleanJoinCode)
                                        },
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(48.dp)
                                            .testTag("scanner_join_store_button"),
                                        shape = RoundedCornerShape(14.dp),
                                    ) {
                                        Text("Conectar a esta tienda")
                                    }
                                }

                                matchedProduct != null -> {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        KobaltProductImage(
                                            photoUri = matchedProduct.resolvedCoverPhotoUri(),
                                            contentDescription = matchedProduct.name,
                                            modifier = Modifier.size(56.dp),
                                            cornerRadius = 14.dp,
                                        )
                                        Spacer(modifier = Modifier.width(12.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = matchedProduct.name,
                                                style = MaterialTheme.typography.titleMedium,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                            Text(
                                                text = "SKU: ${matchedProduct.sku} • Stock: ${matchedProduct.computedTotalStock}",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                        }
                                        Text(
                                            text = formatDualMoney(matchedProduct.basePriceExclTax, store),
                                            style = MaterialTheme.typography.titleMedium.copy(
                                                fontFamily = ManropeFontFamily,
                                                fontFeatureSettings = "tnum",
                                            ),
                                            color = kobaltColors.cyanHighlight,
                                        )
                                    }
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    ) {
                                        OutlinedButton(
                                            onClick = {
                                                turnOffTorch()
                                                onOpenExistingProduct(matchedProduct)
                                            },
                                            modifier = Modifier
                                                .weight(1f)
                                                .height(48.dp)
                                                .testTag("scanner_view_product_button"),
                                            shape = RoundedCornerShape(14.dp),
                                        ) {
                                            Text("Ver ficha")
                                        }
                                        Button(
                                            onClick = {
                                                turnOffTorch()
                                                onAddProductToCart(matchedProduct)
                                            },
                                            modifier = Modifier
                                                .weight(1f)
                                                .height(48.dp)
                                                .testTag("scanner_add_to_sale_button"),
                                            shape = RoundedCornerShape(14.dp),
                                        ) {
                                            Icon(Icons.Default.AddShoppingCart, null, modifier = Modifier.size(18.dp))
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text("A venta")
                                        }
                                    }
                                }

                                else -> {
                                    Text(
                                        text = "Producto no registrado en ${store.name}",
                                        style = MaterialTheme.typography.titleSmall,
                                        color = MaterialTheme.colorScheme.onSurface,
                                    )
                                    Text(
                                        text = "Puedes darlo de alta ahora con su nombre, descripción, foto y precio sin IVA.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                    Button(
                                        onClick = {
                                            // Always shut off flashlight before entering product registration
                                            turnOffTorch()
                                            onRegisterNewProduct(result.rawValue, result.formatType)
                                        },
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(48.dp)
                                            .testTag("scanner_register_product_button"),
                                        shape = RoundedCornerShape(14.dp),
                                        colors = ButtonDefaults.buttonColors(containerColor = CobaltPrimary),
                                    ) {
                                        Icon(Icons.Default.AddBox, contentDescription = null)
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text("Registrar producto")
                                    }
                                }
                            }

                            OutlinedButton(
                                onClick = { detectedResult = null },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(44.dp)
                                    .testTag("scanner_rescan_button"),
                                shape = RoundedCornerShape(12.dp),
                            ) {
                                Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Volver a escanear")
                            }
                        }
                    }
                }
            }
        }
    }
}
