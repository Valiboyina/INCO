package com.example.inco

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun IncoBrand(
    modifier: Modifier = Modifier,
    logoWidth: Dp = 148.dp
) {
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.Start
    ) {
        Image(
            painter = painterResource(R.drawable.inco_wordmark),
            contentDescription = "INCO digital security logo",
            contentScale = ContentScale.Fit,
            modifier = Modifier.width(logoWidth).aspectRatio(2.52f)
        )
        Spacer(Modifier.size(2.dp))
        Text(
            text = "DIGITAL SECURITY",
            color = Color(0xFFF3F6FB),
            fontSize = 6.sp,
            letterSpacing = 2.sp,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
            modifier = Modifier.width(logoWidth)
        )
    }
}
