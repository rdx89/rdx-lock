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

private val Night = Color(0xff070b18)
private val Aqua = Color(0xff68f4e4)
private val Violet = Color(0xffa18bff)
private val Mist = Color(0xffc3cce5)

@Composable
internal fun DealerGlass(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = Aqua, onPrimary = Color(0xff042421),
            primaryContainer = Color(0xff183f46), onPrimaryContainer = Color(0xffbcfff7),
            secondary = Violet, secondaryContainer = Color(0xff2b2858), onSecondaryContainer = Color(0xffebe5ff),
            tertiaryContainer = Color(0xff193c36), onTertiaryContainer = Color(0xffacffe3),
            background = Night, onBackground = Color(0xfff1f5ff),
            surface = Color(0xff11192d), onSurface = Color(0xfff1f5ff),
            onSurfaceVariant = Mist, surfaceContainer = Color(0xff152139),
            surfaceContainerHigh = Color(0xff1c2946), outline = Color(0xff8492b2),
            outlineVariant = Color(0xff354263)
        ), content = content
    )
}

@Composable
internal fun DealerBackdrop() {
    Canvas(Modifier.fillMaxSize().background(Night)) {
        drawRect(Brush.radialGradient(
            listOf(Color(0xff17384b), Color.Transparent), Offset(size.width * .88f, size.height * .13f),
            size.width * .82f
        ))
        drawRect(Brush.radialGradient(
            listOf(Color(0xff292050), Color.Transparent), Offset(size.width * .04f, size.height * .74f),
            size.width * .92f
        ))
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
            drawCircle(Aqua.copy(alpha = .65f * (1f - progress)), ringRadius, center,
                style = Stroke(1.5.dp.toPx()))
            drawCircle(Violet.copy(alpha = .34f * (1f - progress)), ringRadius * 1.35f, center,
                style = Stroke(1.dp.toPx()))
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.graphicsLayer {
                alpha = .35f + reveal.value * .65f
                scaleX = .84f + reveal.value * .16f
                scaleY = scaleX
            }) {
            Image(painterResource(com.rdx.lock.core.R.drawable.rdx_shield), null, Modifier.size(116.dp))
            Text("RDX Lock", color = Color.White, style = MaterialTheme.typography.displaySmall, fontWeight = FontWeight.Black)
            Text("DEALER", color = Aqua, style = MaterialTheme.typography.labelLarge)
        }
    }
}

@Composable
internal fun GlassPanel(content: @Composable ColumnScope.() -> Unit) {
    val shape = RoundedCornerShape(24.dp)
    Column(
        Modifier.fillMaxWidth().background(
            Brush.linearGradient(listOf(Color(0xc822304a), Color(0xae121b31))), shape
        ).border(1.dp, Brush.linearGradient(listOf(Aqua.copy(alpha = .35f), Violet.copy(alpha = .23f))), shape)
            .padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(11.dp),
        content = content
    )
}

@Composable
internal fun DealerHero(amount: String, shop: String, description: String = "Total outstanding") {
    val shape = RoundedCornerShape(28.dp)
    Box(Modifier.fillMaxWidth().background(
        Brush.linearGradient(listOf(Color(0xff1b3445), Color(0xff17243f), Color(0xff292050))), shape
    ).border(1.dp, Brush.linearGradient(listOf(Aqua, Violet)), shape)) {
        Canvas(Modifier.matchParentSize()) {
            val origin = Offset(size.width * .84f, size.height * .36f)
            for (index in 1..3) drawCircle(Aqua.copy(alpha = .09f), (index * 18).dp.toPx(),
                origin, style = Stroke(1.dp.toPx()))
        }
        Column(Modifier.padding(22.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(shop, color = Aqua, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
            Text(amount, color = Color.White, style = MaterialTheme.typography.displaySmall, fontWeight = FontWeight.Black)
            Text(description, color = Mist, style = MaterialTheme.typography.bodyMedium)
        }
    }
}
