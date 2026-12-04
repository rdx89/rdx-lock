package com.rdx.lock.dealer

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

private val Paper = Color(0xfff3f6ff)
private val Ink = Color(0xff162442)
private val Indigo = Color(0xff304bd4)
private val Slate = Color(0xff4d5a77)

@Composable
internal fun DealerGlass(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = lightColorScheme(
            primary = Indigo, onPrimary = Color.White,
            primaryContainer = Color(0xffdfe7ff), onPrimaryContainer = Color(0xff172e83),
            secondary = Color(0xff5a527d), secondaryContainer = Color(0xffeee6ff),
            onSecondaryContainer = Color(0xff3e315e),
            tertiary = Color(0xff0d695b), tertiaryContainer = Color(0xffd7f5eb),
            onTertiaryContainer = Color(0xff075747),
            background = Paper, onBackground = Ink,
            surface = Color.White, onSurface = Ink, onSurfaceVariant = Slate,
            surfaceContainer = Color(0xfff6f8ff), surfaceContainerHigh = Color(0xffe9eefb),
            outline = Color(0xff72819d), outlineVariant = Color(0xffd7e0f1)
        ), content = content
    )
}

@Composable
internal fun DealerBackdrop() {
    Box(Modifier.fillMaxSize().background(
        Brush.verticalGradient(listOf(Paper, Color(0xfffaf7ff), Color(0xfff7fbff)))
    ))
}

@Composable
internal fun DealerBrandBar(role: String) {
    Surface(color = MaterialTheme.colorScheme.surface) {
        Row(
            Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 20.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Image(painterResource(R.drawable.rdx_dealer_mark), null, Modifier.size(36.dp))
            Text("RDX Lock", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            Spacer(Modifier.weight(1f))
            com.rdx.lock.core.StatusPill(role)
        }
    }
}

@Composable
internal fun DealerLaunch(content: @Composable () -> Unit) {
    var complete by rememberSaveable { mutableStateOf(false) }
    if (complete) {
        content()
        return
    }
    val reveal = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        reveal.animateTo(1f, tween(1050, easing = FastOutSlowInEasing))
        complete = true
    }
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        DealerBackdrop()
        Canvas(Modifier.fillMaxSize()) {
            val center = Offset(size.width / 2f, size.height / 2f)
            val progress = reveal.value
            val ringRadius = 70.dp.toPx() + progress * 38.dp.toPx()
            drawCircle(Indigo.copy(alpha = .32f * (1f - progress)), ringRadius, center,
                style = Stroke(1.5.dp.toPx()))
            drawCircle(Color(0xff41a994).copy(alpha = .28f * (1f - progress)), ringRadius * 1.35f, center,
                style = Stroke(1.dp.toPx()))
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.graphicsLayer {
                alpha = .35f + reveal.value * .65f
                scaleX = .84f + reveal.value * .16f
                scaleY = scaleX
            }) {
            Image(painterResource(R.drawable.rdx_dealer_mark), null, Modifier.size(116.dp))
            Text("RDX Lock", color = Ink, style = MaterialTheme.typography.displaySmall, fontWeight = FontWeight.Black)
            Text("Dealer", color = Indigo, style = MaterialTheme.typography.labelLarge)
        }
    }
}

@Composable
internal fun GlassPanel(content: @Composable ColumnScope.() -> Unit) {
    val shape = RoundedCornerShape(24.dp)
    Column(
        Modifier.fillMaxWidth().background(
            Brush.linearGradient(listOf(Color.White, Color(0xfffbfcff))), shape
        ).border(1.dp, Color(0xffe0e6f3), shape)
            .padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(11.dp),
        content = content
    )
}

@Composable
internal fun DealerHero(amount: String, shop: String, description: String = "Total outstanding") {
    val shape = RoundedCornerShape(28.dp)
    Box(Modifier.fillMaxWidth().background(
        Brush.linearGradient(listOf(Color(0xffe1eaff), Color(0xffeef1ff), Color(0xffe1f7f1))), shape
    ).border(1.dp, Color(0xffccd9fa), shape)) {
        Canvas(Modifier.matchParentSize()) {
            val origin = Offset(size.width * .84f, size.height * .36f)
            for (index in 1..3) drawCircle(Indigo.copy(alpha = .08f), (index * 18).dp.toPx(),
                origin, style = Stroke(1.dp.toPx()))
        }
        Column(Modifier.padding(22.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(shop, color = Indigo, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
            Text(amount, color = Ink, style = MaterialTheme.typography.displaySmall, fontWeight = FontWeight.Black)
            Text(description, color = Slate, style = MaterialTheme.typography.bodyMedium)
        }
    }
}
