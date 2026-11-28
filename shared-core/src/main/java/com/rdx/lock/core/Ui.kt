package com.rdx.lock.core

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.Alignment
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

class ScreenModel : ViewModel() {
    var busy by mutableStateOf(false)
        private set
    var error by mutableStateOf("")
        private set

    fun run(action: suspend () -> Unit) {
        if (busy) return
        viewModelScope.launch {
            busy = true
            error = ""
            try {
                action()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                error = e.localizedMessage ?: "Request failed"
            } finally {
                busy = false
            }
        }
    }
}

@Composable
fun RdxTheme(content: @Composable () -> Unit) {
    val dark = isSystemInDarkTheme()
    MaterialTheme(
        colorScheme = if (dark) darkColorScheme(
            primary = Color(0xffa7c5ff), onPrimary = Color(0xff0a285a),
            primaryContainer = Color(0xff203a69), onPrimaryContainer = Color(0xffe2ecff),
            tertiaryContainer = Color(0xff113d32), onTertiaryContainer = Color(0xffa3efd3),
            background = Color(0xff0b1220), surface = Color(0xff141e30),
            surfaceContainer = Color(0xff172236), surfaceContainerHigh = Color(0xff202d43),
            outlineVariant = Color(0xff33415a)
        ) else lightColorScheme(
            primary = Color(0xff204fbb), onPrimary = Color.White,
            primaryContainer = Color(0xffdce8ff), onPrimaryContainer = Color(0xff142f69),
            tertiaryContainer = Color(0xffd8f5e9), onTertiaryContainer = Color(0xff12513b),
            background = Color(0xfff2f5fb), surface = Color.White,
            surfaceContainer = Color(0xfff8faff), surfaceContainerHigh = Color(0xffeaf0fa),
            outlineVariant = Color(0xffdbe3f1)
        ),
        content = content
    )
}

@Composable
fun BrandBar(role: String) {
    Surface(color = MaterialTheme.colorScheme.surface, tonalElevation = 1.dp) {
        Row(
            Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 20.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Image(painterResource(R.drawable.rdx_shield), null, Modifier.size(34.dp))
            Text("RDX Lock", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            Spacer(Modifier.weight(1f))
            StatusPill(role)
        }
    }
}

@Composable
fun RdxNavigation(tabs: List<String>, selected: String, change: (String) -> Unit) {
    NavigationBar(containerColor = MaterialTheme.colorScheme.surface, tonalElevation = 2.dp) {
        tabs.forEach { tab ->
            NavigationBarItem(selected == tab, { change(tab) }, icon = { NavGlyph(tab) },
                label = { Text(tab, maxLines = 1) })
        }
    }
}

@Composable
private fun NavGlyph(tab: String) {
    val ink = LocalContentColor.current
    Canvas(Modifier.size(22.dp)) {
        val u = size.width / 24f
        fun point(x: Int, y: Int) = Offset(x * u, y * u)
        fun line(x: Int, y: Int, endX: Int, endY: Int) =
            drawLine(ink, point(x, y), point(endX, endY), 1.8f * u, StrokeCap.Round)
        fun box(left: Int, top: Int, right: Int, bottom: Int) =
            drawRoundRect(ink, point(left, top), Size((right-left)*u,(bottom-top)*u),
                androidx.compose.ui.geometry.CornerRadius(2*u), style = Stroke(1.7f*u))
        fun ring(x: Int, y: Int, radius: Int) =
            drawCircle(ink, radius*u, point(x,y), style = Stroke(1.7f*u))
        when (tab) {
            "Home" -> {
                line(3,11,12,4); line(12,4,21,11); line(6,10,6,20); line(18,10,18,20)
                line(6,20,18,20); line(10,20,10,15); line(14,20,14,15)
            }
            "Customers" -> {
                ring(10,8,3); drawArc(ink,180f,180f,false,point(3,14),Size(14*u,10*u),style=Stroke(1.7f*u))
                line(19,7,19,13); line(16,10,22,10)
            }
            "Payments" -> { box(3,6,21,18); line(3,10,21,10); line(7,14,11,14) }
            "Settings" -> {
                line(5,7,19,7); line(5,12,19,12); line(5,17,19,17)
                line(9,5,9,9); line(15,10,15,14); line(10,15,10,19)
            }
            "EMI Plan" -> { box(5,4,19,20); line(8,9,16,9); line(8,13,16,13); line(8,17,13,17) }
            else -> { ring(12,12,8); line(12,11,12,16); drawCircle(ink, u, point(12,8)) }
        }
    }
}

@Composable
fun Header(title: String, subtitle: String, overdue: Boolean = false) {
    val colors = if (overdue) listOf(Color(0xff371019), Color(0xff98243c))
        else listOf(Color(0xff0d1c3b), Color(0xff2348a8), Color(0xff46329a))
    val shape = RoundedCornerShape(28.dp)
    Box(Modifier.fillMaxWidth().background(Brush.linearGradient(colors), shape)) {
        Canvas(Modifier.matchParentSize()) {
            val center = Offset(size.width * .89f, size.height * .53f)
            listOf(.23f, .34f, .47f).forEach { radius ->
                drawCircle(Color.White.copy(alpha = .10f), size.height * radius, center, style = Stroke(1.dp.toPx()))
            }
        }
        Column(Modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
            Image(painterResource(R.drawable.rdx_shield), null, Modifier.size(46.dp))
            Text(title, style = MaterialTheme.typography.headlineMedium, color = Color.White, fontWeight = FontWeight.Bold)
            Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = Color(0xffe7eeff))
        }
    }
}

@Composable
fun Panel(content: @Composable ColumnScope.() -> Unit) {
    val shape = RoundedCornerShape(22.dp)
    Surface(Modifier.fillMaxWidth(), shape = shape, color = MaterialTheme.colorScheme.surface,
        border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp), content = content)
    }
}

@Composable
fun Section(title: String, description: String? = null) {
    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Text(title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        if (description != null) Text(description, style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
fun Metric(label: String, value: String, modifier: Modifier = Modifier) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
    }
}

@Composable
fun InfoRow(label: String, value: String) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(label, Modifier.weight(1f), color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodyMedium)
        Text(value, Modifier.weight(1f, fill = false), fontWeight = FontWeight.SemiBold,
            textAlign = androidx.compose.ui.text.style.TextAlign.End, style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
fun StatusPill(label: String) {
    val scheme = MaterialTheme.colorScheme
    val (background, ink) = when (label) {
        "Overdue", "Reversal" -> scheme.errorContainer to scheme.onErrorContainer
        "Paid", "Active", "Completed", "Enrolled" -> scheme.tertiaryContainer to scheme.onTertiaryContainer
        else -> scheme.primaryContainer to scheme.onPrimaryContainer
    }
    Surface(shape = RoundedCornerShape(50), color = background, contentColor = ink) {
        Text(label, Modifier.padding(horizontal = 10.dp, vertical = 5.dp), style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold)
    }
}

@Composable
fun BalanceGauge(remaining: Long, paid: Long, total: Long) {
    val fraction = if (total > 0L) (paid.toDouble() / total).toFloat().coerceIn(0f, 1f) else 0f
    val animated by animateFloatAsState(fraction, label = "Payment progress")
    val track = MaterialTheme.colorScheme.outlineVariant
    val accent = MaterialTheme.colorScheme.primary
    Box(Modifier.fillMaxWidth().height(150.dp).semantics {
        progressBarRangeInfo = ProgressBarRangeInfo(fraction, 0f..1f)
    }, contentAlignment = Alignment.Center) {
        Canvas(Modifier.size(144.dp)) {
            val width = 9.dp.toPx()
            val origin = Offset(width, width)
            val arc = Size(size.width - 2 * width, size.height - 2 * width)
            val stroke = Stroke(width, cap = StrokeCap.Round)
            drawArc(track, 140f, 260f, false, origin, arc, style = stroke)
            if (animated > 0f) drawArc(accent, 140f, 260f * animated, false, origin, arc, style = stroke)
        }
        Column(Modifier.offset(y = (-5).dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text("Balance", style = MaterialTheme.typography.labelMedium)
            Text(money(remaining), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
fun Field(label: String, value: String, keyboard: KeyboardType = KeyboardType.Text, change: (String) -> Unit) {
    OutlinedTextField(value, change, modifier = Modifier.fillMaxWidth(), label = { Text(label) }, singleLine = true,
        shape = RoundedCornerShape(14.dp), keyboardOptions = KeyboardOptions(keyboardType = keyboard))
}

@Composable
fun PrimaryAction(label: String, enabled: Boolean = true, action: () -> Unit) {
    Button(action, Modifier.fillMaxWidth().heightIn(min = 50.dp), enabled = enabled,
        shape = RoundedCornerShape(15.dp)) { Text(label, fontWeight = FontWeight.SemiBold) }
}

@Composable
fun Progress(model: ScreenModel) {
    if (model.busy) LinearProgressIndicator(Modifier.fillMaxWidth())
    if (model.error.isNotBlank()) Surface(color = MaterialTheme.colorScheme.errorContainer,
        contentColor = MaterialTheme.colorScheme.onErrorContainer, shape = RoundedCornerShape(14.dp)) {
        Text(model.error, Modifier.fillMaxWidth().padding(12.dp), style = MaterialTheme.typography.bodyMedium)
    }
}
