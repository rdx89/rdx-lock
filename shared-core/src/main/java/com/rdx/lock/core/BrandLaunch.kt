package com.rdx.lock.core

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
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
import androidx.compose.ui.unit.sp

@Composable
fun BrandLaunch(role: String, content: @Composable () -> Unit) {
    var launched by rememberSaveable { mutableStateOf(false) }
    if (launched) {
        content()
        return
    }
    val progress = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        progress.animateTo(1f, tween(durationMillis = 920, easing = FastOutSlowInEasing))
        launched = true
    }
    Box(
        Modifier.fillMaxSize().background(Brush.linearGradient(listOf(Color(0xff0b1735), Color(0xff142962), Color(0xff253b8d)))),
        contentAlignment = Alignment.Center
    ) {
        Canvas(Modifier.matchParentSize()) {
            val frame = progress.value
            val center = Offset(size.width / 2f, size.height / 2f - 34.dp.toPx())
            listOf(72.dp, 103.dp, 147.dp).forEachIndexed { index, radius ->
                drawCircle(Color(0xffa6d5ff).copy(alpha = (1f - frame) * .26f + .07f),
                    radius.toPx() * (.66f + frame * .46f), center,
                    style = Stroke(if (index == 0) 2.dp.toPx() else 1.dp.toPx()))
            }
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Image(
                painterResource(R.drawable.rdx_shield), contentDescription = null,
                modifier = Modifier.size(120.dp).graphicsLayer {
                    scaleX = .82f + progress.value * .18f
                    scaleY = scaleX
                    alpha = .65f + progress.value * .35f
                }
            )
            Text(
                "RDX Lock", style = MaterialTheme.typography.displaySmall, fontWeight = FontWeight.Black,
                letterSpacing = 1.5.sp, color = Color.White
            )
            Text(role, style = MaterialTheme.typography.labelLarge, color = Color(0xffc7dbff))
        }
    }
}

@Composable
fun screenMotion(screen: Any?): Modifier {
    val reveal = remember { Animatable(0f) }
    LaunchedEffect(screen) {
        reveal.snapTo(0f)
        reveal.animateTo(1f, tween(durationMillis = 240, easing = FastOutSlowInEasing))
    }
    return Modifier.graphicsLayer {
        alpha = .83f + reveal.value * .17f
        translationY = 7.dp.toPx() * (1f - reveal.value)
    }
}
