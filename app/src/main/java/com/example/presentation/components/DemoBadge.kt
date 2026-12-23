package com.example.presentation.components

import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.presentation.localization.LocalAppLanguage
import com.example.ui.theme.ETBTheme

/**
 * Composable badge component indicating that displayed data is sample or demo data.
 */
@Composable
fun DemoBadge() {
    val langManager = LocalAppLanguage.current
    val isAm = langManager.isAmharic()
    val colors = ETBTheme.colors
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = colors.amberBg,
        border = androidx.compose.foundation.BorderStroke(1.dp, colors.amberBorder)
    ) {
        Text(
            // [AM-REVIEW]
            text = if (isAm) "የናሙና መረጃ" else "SAMPLE DATA",
            color = colors.amberFg,
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
        )
    }
}
