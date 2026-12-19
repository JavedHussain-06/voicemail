package com.personal.voicemail.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.personal.voicemail.data.CallerTag

/** The small "Spam" / "Promotional" / "Bank / Govt" label next to an unsaved caller. */
@Composable
fun CallerTagChip(tag: CallerTag, modifier: Modifier = Modifier, fontSize: TextUnit = 11.sp) {
    val color = when (tag) {
        CallerTag.SPAM -> Color(0xFFFF453A)
        CallerTag.PROMOTION -> Color(0xFFFF9F0A)
        CallerTag.SERVICE -> Color(0xFF0A84FF)
    }
    Box(modifier.clip(RoundedCornerShape(6.dp)).background(color.copy(alpha = 0.18f)).padding(horizontal = 7.dp, vertical = 2.dp)) {
        Text(tag.label, color = color, fontSize = fontSize, lineHeight = 1.3.em, fontWeight = FontWeight.SemiBold, maxLines = 1)
    }
}
