package com.example.deepskin

import androidx.compose.foundation.layout.Row
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.example.deepskin.ui.theme.PrimaryAccent

@Composable
fun AppLogo() {
    Row {
        Text(
            text = "Deep",
            fontSize = 22.sp,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface
        )
        Text(
            text = "Skin",
            fontSize = 22.sp,
            fontWeight = FontWeight.Bold,
            color = PrimaryAccent
        )
    }
}
