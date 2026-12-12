package com.example.designsystem

import android.graphics.Bitmap
import android.graphics.Canvas as AndroidCanvas
import android.graphics.Color as AndroidColor
import android.graphics.Paint as AndroidPaint
import android.graphics.Path as AndroidPath
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.Clear
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.ui.theme.CairoFontFamily
import com.example.ui.theme.ChampagneGold
import com.example.ui.theme.ChampagneGoldBright
import com.example.ui.theme.DeepNavy
import com.example.ui.theme.LocalMoallemColors

/**
 * Exact Reference Brand Emblem: Golden open book + mortarboard/sparkle above it.
 */
@Composable
fun MoallemBrandEmblem(
    modifier: Modifier = Modifier.size(38.dp),
) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val cx = w / 2f

        // Open book pages (warm ivory fill)
        val leftPage = Path().apply {
            moveTo(cx - w * 0.03f, h * 0.84f)
            lineTo(w * 0.14f, h * 0.74f)
            lineTo(w * 0.14f, h * 0.44f)
            quadraticTo(w * 0.32f, h * 0.44f, cx - w * 0.03f, h * 0.54f)
            close()
        }
        val rightPage = Path().apply {
            moveTo(cx + w * 0.03f, h * 0.84f)
            lineTo(w * 0.86f, h * 0.74f)
            lineTo(w * 0.86f, h * 0.44f)
            quadraticTo(w * 0.68f, h * 0.44f, cx + w * 0.03f, h * 0.54f)
            close()
        }
        drawPath(leftPage, color = Color(0xFFFAF4E6))
        drawPath(rightPage, color = Color(0xFFFAF4E6))

        // Gold outer book cradle
        val cradle = Path().apply {
            moveTo(w * 0.08f, h * 0.50f)
            lineTo(w * 0.08f, h * 0.79f)
            lineTo(cx, h * 0.90f)
            lineTo(w * 0.92f, h * 0.79f)
            lineTo(w * 0.92f, h * 0.50f)
        }
        drawPath(
            path = cradle,
            color = ChampagneGoldBright,
            style = Stroke(width = w * 0.075f, cap = StrokeCap.Round, join = StrokeJoin.Round),
        )

        // Graduation cap above the open book (matching Home/Classes TopBar emblem)
        val capDiamond = Path().apply {
            moveTo(cx, h * 0.12f)
            lineTo(w * 0.78f, h * 0.27f)
            lineTo(cx, h * 0.41f)
            lineTo(w * 0.22f, h * 0.27f)
            close()
        }
        drawPath(capDiamond, color = ChampagneGoldBright)
        drawRoundRect(
            color = ChampagneGold,
            topLeft = Offset(cx - w * 0.16f, h * 0.34f),
            size = Size(w * 0.32f, h * 0.10f),
            cornerRadius = CornerRadius(w * 0.04f),
        )
        drawLine(
            color = ChampagneGoldBright,
            start = Offset(w * 0.75f, h * 0.27f),
            end = Offset(w * 0.75f, h * 0.43f),
            strokeWidth = w * 0.045f,
            cap = StrokeCap.Round,
        )
    }
}

/**
 * Reference Deep Navy Top Header (#0B213F) with Moallem PRO lockup & action slots.
 */
@Composable
fun MoallemBrandTopBar(
    modifier: Modifier = Modifier,
    actions: @Composable RowScope.() -> Unit = {},
) {
    val ext = LocalMoallemColors.current
    Surface(
        modifier = modifier.fillMaxWidth(),
        color = ext.navContainer,
        contentColor = Color.White,
        shadowElevation = 2.dp,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .height(62.dp)
                .padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                MoallemBrandEmblem(modifier = Modifier.size(38.dp))
                Column(verticalArrangement = Arrangement.spacedBy(0.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        Text(
                            text = "مُعلِّم",
                            fontFamily = CairoFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 19.sp,
                            color = Color.White,
                        )
                        Text(
                            text = "PRO",
                            fontFamily = CairoFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 16.sp,
                            color = ChampagneGoldBright,
                        )
                    }
                    Text(
                        text = "MOALLEM AI",
                        fontFamily = CairoFontFamily,
                        fontWeight = FontWeight.Medium,
                        fontSize = 10.sp,
                        letterSpacing = 1.4.sp,
                        color = Color(0xFFD5C18A),
                    )
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                content = actions,
            )
        }
    }
}

/**
 * Reference Deep Navy Bottom Bar (#0B213F) with gold active icon, label & underline indicator.
 */
data class ReferenceNavTab(
    val route: String,
    val labelAr: String,
    val labelEn: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
)

@Composable
fun MoallemReferenceBottomBar(
    tabs: List<ReferenceNavTab>,
    currentRoute: String,
    onSelectTab: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val ext = LocalMoallemColors.current
    Surface(
        modifier = modifier.fillMaxWidth(),
        color = ext.navContainer,
        contentColor = Color.White,
        shadowElevation = 8.dp,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .height(66.dp)
                .padding(horizontal = 6.dp),
            horizontalArrangement = Arrangement.SpaceAround,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            tabs.forEach { tab ->
                val selected = currentRoute == tab.route
                val itemColor = if (selected) ChampagneGoldBright else Color(0xFFC5D0E0)
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clickable { onSelectTab(tab.route) }
                        .padding(vertical = 6.dp)
                        .testTag("nav_tab_${tab.route}"),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    Icon(
                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                        contentDescription = tr(tab.labelAr, tab.labelEn),
                        tint = itemColor,
                        modifier = Modifier.size(24.dp),
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = tr(tab.labelAr, tab.labelEn),
                        fontFamily = CairoFontFamily,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                        fontSize = 11.sp,
                        color = itemColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.height(3.dp))
                    Box(
                        modifier = Modifier
                            .width(if (selected) 34.dp else 0.dp)
                            .height(2.5.dp)
                            .clip(RoundedCornerShape(999.dp))
                            .background(if (selected) ChampagneGoldBright else Color.Transparent),
                    )
                }
            }
        }
    }
}

/**
 * Clean Editorial Books + Graduation Cap + Olive Leaf Illustration for Home Hero Card (Reference Image 1).
 */
@Composable
fun EditorialBooksCapIllustration(
    modifier: Modifier = Modifier.size(width = 116.dp, height = 84.dp),
) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height

        // Soft ambient oval glow behind illustration
        drawCircle(
            color = Color(0xFFE7DEC9).copy(alpha = 0.7f),
            radius = w * 0.34f,
            center = Offset(w * 0.44f, h * 0.56f),
        )

        // Olive leaf sprig on left
        val stem = Path().apply {
            moveTo(w * 0.24f, h * 0.90f)
            quadraticTo(w * 0.16f, h * 0.68f, w * 0.18f, h * 0.42f)
        }
        drawPath(stem, color = Color(0xFF4B6B4F), style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round))
        listOf(
            Offset(w * 0.15f, h * 0.55f),
            Offset(w * 0.22f, h * 0.62f),
            Offset(w * 0.17f, h * 0.72f),
        ).forEach { pt ->
            drawOval(
                color = Color(0xFF7D9A72),
                topLeft = Offset(pt.x - 5.dp.toPx(), pt.y - 3.dp.toPx()),
                size = Size(10.dp.toPx(), 6.dp.toPx()),
            )
        }

        // Bottom Gold Book
        drawRoundRect(
            color = Color(0xFFC5963E),
            topLeft = Offset(w * 0.27f, h * 0.73f),
            size = Size(w * 0.64f, h * 0.17f),
            cornerRadius = CornerRadius(4.dp.toPx()),
        )
        drawRoundRect(
            color = Color(0xFFFAF5EA),
            topLeft = Offset(w * 0.33f, h * 0.765f),
            size = Size(w * 0.55f, h * 0.10f),
            cornerRadius = CornerRadius(2.dp.toPx()),
        )

        // Middle Mint/Teal Book
        drawRoundRect(
            color = Color(0xFF4A8B71),
            topLeft = Offset(w * 0.32f, h * 0.56f),
            size = Size(w * 0.56f, h * 0.16f),
            cornerRadius = CornerRadius(4.dp.toPx()),
        )
        drawRoundRect(
            color = Color(0xFFFAF5EA),
            topLeft = Offset(w * 0.37f, h * 0.595f),
            size = Size(w * 0.48f, h * 0.09f),
            cornerRadius = CornerRadius(2.dp.toPx()),
        )

        // Top Navy Book
        drawRoundRect(
            color = DeepNavy,
            topLeft = Offset(w * 0.36f, h * 0.40f),
            size = Size(w * 0.48f, h * 0.15f),
            cornerRadius = CornerRadius(4.dp.toPx()),
        )
        drawRoundRect(
            color = Color(0xFFFAF5EA),
            topLeft = Offset(w * 0.41f, h * 0.435f),
            size = Size(w * 0.40f, h * 0.08f),
            cornerRadius = CornerRadius(2.dp.toPx()),
        )

        // Graduation Cap on top
        val capPath = Path().apply {
            moveTo(w * 0.60f, h * 0.08f)
            lineTo(w * 0.87f, h * 0.22f)
            lineTo(w * 0.60f, h * 0.34f)
            lineTo(w * 0.33f, h * 0.22f)
            close()
        }
        drawPath(capPath, color = DeepNavy)
        drawRoundRect(
            color = Color(0xFF17365F),
            topLeft = Offset(w * 0.47f, h * 0.27f),
            size = Size(w * 0.26f, h * 0.12f),
            cornerRadius = CornerRadius(3.dp.toPx()),
        )
        drawLine(
            color = ChampagneGold,
            start = Offset(w * 0.83f, h * 0.22f),
            end = Offset(w * 0.83f, h * 0.38f),
            strokeWidth = 2.dp.toPx(),
            cap = StrokeCap.Round,
        )
        drawCircle(
            color = ChampagneGold,
            radius = 2.5.dp.toPx(),
            center = Offset(w * 0.83f, h * 0.39f),
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MoallemTopBar(
    title: String,
    subtitle: String? = null,
    onBack: (() -> Unit)? = null,
    actions: @Composable () -> Unit = {},
) {
    val ext = LocalMoallemColors.current
    TopAppBar(
        title = {
            Column {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleLarge,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (!subtitle.isNullOrBlank()) {
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.labelMedium,
                        color = ChampagneGoldBright,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        },
        navigationIcon = {
            if (onBack != null) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier.testTag("top_bar_back_button"),
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = tr("رجوع", "Back"),
                        tint = Color.White,
                    )
                }
            }
        },
        actions = { actions() },
        colors = TopAppBarDefaults.topAppBarColors(
            containerColor = ext.navContainer,
            titleContentColor = Color.White,
            actionIconContentColor = Color.White,
        ),
    )
}

@Composable
fun SectionHeader(
    title: String,
    modifier: Modifier = Modifier,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(width = 4.dp, height = 18.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(LocalMoallemColors.current.gold),
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onBackground,
                fontWeight = FontWeight.Bold,
            )
        }
        if (actionLabel != null && onAction != null) {
            TextButton(onClick = onAction) {
                Text(
                    text = actionLabel,
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
        }
    }
}

@Composable
fun StatMetricCard(
    label: String,
    value: String,
    icon: ImageVector,
    accentColor: Color,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    onClick: (() -> Unit)? = null,
    containerColor: Color = MaterialTheme.colorScheme.surface,
) {
    Card(
        modifier = modifier
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = containerColor),
        border = BorderStroke(1.dp, accentColor.copy(alpha = 0.14f)),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = accentColor,
                modifier = Modifier.size(24.dp),
            )
            Text(
                text = value,
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onSurface,
                fontWeight = FontWeight.ExtraBold,
                maxLines = 1,
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = accentColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
fun StatusBadge(
    text: String,
    containerColor: Color,
    contentColor: Color,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier,
        color = containerColor,
        contentColor = contentColor,
        shape = RoundedCornerShape(999.dp),
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
fun LuxuryEmptyState(
    title: String,
    subtitle: String,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val ext = LocalMoallemColors.current
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, ext.cardBorder.copy(alpha = 0.75f)),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Image(
                painter = painterResource(id = R.drawable.img_empty_classroom_1797025251146),
                contentDescription = title,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxWidth(0.72f)
                    .height(148.dp)
                    .clip(RoundedCornerShape(16.dp)),
            )
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge,
                textAlign = TextAlign.Center,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium,
                textAlign = TextAlign.Center,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (actionLabel != null && onAction != null) {
                Button(
                    onClick = onAction,
                    modifier = Modifier.testTag("empty_state_action_button"),
                ) {
                    Text(actionLabel)
                }
            }
        }
    }
}

@Composable
fun ConfirmDangerDialog(
    title: String,
    message: String,
    confirmLabel: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                imageVector = Icons.Outlined.WarningAmber,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.error,
            )
        },
        title = { Text(title, style = MaterialTheme.typography.titleLarge) },
        text = { Text(message, style = MaterialTheme.typography.bodyMedium) },
        confirmButton = {
            Button(
                onClick = onConfirm,
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                modifier = Modifier.testTag("confirm_danger_button"),
            ) {
                Text(confirmLabel)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(tr("إلغاء", "Cancel"))
            }
        },
    )
}

@Composable
fun SignaturePadCard(
    onSaveSignature: (Bitmap) -> Unit,
    modifier: Modifier = Modifier,
) {
    val strokes = remember { mutableStateListOf<List<Offset>>() }
    val currentStroke = remember { mutableStateListOf<Offset>() }
    val ext = LocalMoallemColors.current

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(150.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(Color.White)
                .border(1.5.dp, ext.gold, RoundedCornerShape(14.dp))
                .pointerInput(Unit) {
                    detectDragGestures(
                        onDragStart = { offset ->
                            currentStroke.clear()
                            currentStroke.add(offset)
                        },
                        onDrag = { change, _ ->
                            change.consume()
                            currentStroke.add(change.position)
                        },
                        onDragEnd = {
                            if (currentStroke.isNotEmpty()) {
                                strokes.add(currentStroke.toList())
                                currentStroke.clear()
                            }
                        },
                    )
                },
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val allStrokes = strokes + listOf(currentStroke.toList())
                allStrokes.forEach { pts ->
                    if (pts.size > 1) {
                        val path = Path().apply {
                            moveTo(pts.first().x, pts.first().y)
                            pts.drop(1).forEach { lineTo(it.x, it.y) }
                        }
                        drawPath(
                            path = path,
                            color = Color(0xFF0F1F3D),
                            style = Stroke(width = 5f, cap = StrokeCap.Round, join = StrokeJoin.Round),
                        )
                    }
                }
            }
            if (strokes.isEmpty() && currentStroke.isEmpty()) {
                Text(
                    text = tr("ارسم توقيع المدرس هنا", "Draw teacher signature here"),
                    style = MaterialTheme.typography.bodySmall,
                    color = Color(0xFF8A94A6),
                    modifier = Modifier.align(Alignment.Center),
                )
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            OutlinedButton(
                onClick = {
                    strokes.clear()
                    currentStroke.clear()
                },
                modifier = Modifier.weight(1f),
            ) {
                Icon(Icons.Outlined.Clear, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(tr("مسح", "Clear"))
            }
            Button(
                onClick = {
                    if (strokes.isNotEmpty()) {
                        val bmp = renderSignatureBitmap(strokes)
                        onSaveSignature(bmp)
                    }
                },
                enabled = strokes.isNotEmpty(),
                modifier = Modifier
                    .weight(1f)
                    .testTag("save_signature_button"),
            ) {
                Text(tr("حفظ التوقيع", "Save Signature"))
            }
        }
    }
}

private fun renderSignatureBitmap(strokes: List<List<Offset>>): Bitmap {
    val width = 600
    val height = 220
    val bmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
    val canvas = AndroidCanvas(bmp)
    canvas.drawColor(AndroidColor.WHITE)
    val allPoints = strokes.flatten()
    if (allPoints.isEmpty()) return bmp
    val minX = allPoints.minOf { it.x }
    val maxX = allPoints.maxOf { it.x }.coerceAtLeast(minX + 1f)
    val minY = allPoints.minOf { it.y }
    val maxY = allPoints.maxOf { it.y }.coerceAtLeast(minY + 1f)
    val pad = 24f
    val scale = minOf((width - pad * 2) / (maxX - minX), (height - pad * 2) / (maxY - minY))
    val paint = AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG).apply {
        color = AndroidColor.parseColor("#0F1F3D")
        style = AndroidPaint.Style.STROKE
        strokeWidth = 6f
        strokeCap = AndroidPaint.Cap.ROUND
        strokeJoin = AndroidPaint.Join.ROUND
    }
    strokes.forEach { pts ->
        if (pts.size > 1) {
            val path = AndroidPath()
            pts.forEachIndexed { idx, p ->
                val x = pad + (p.x - minX) * scale
                val y = pad + (p.y - minY) * scale
                if (idx == 0) path.moveTo(x, y) else path.lineTo(x, y)
            }
            canvas.drawPath(path, paint)
        }
    }
    return bmp
}
