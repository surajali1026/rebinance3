package com.surajali.rebinance3

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { ReBinance3Screen() }
    }
}

@Composable
private fun ReBinance3Screen() {
    MaterialTheme(colorScheme = darkColorScheme()) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = Color(0xFF0B0E11)
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Text("REBINANCE3", color = Color.White, style = MaterialTheme.typography.titleLarge)
                Text("PURE FUTURES FOOTPRINT", color = Color(0xFF00C087), style = MaterialTheme.typography.labelLarge)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("BTCUSDT · Binance Futures", color = Color.White)
                    Text("LIVE FEED NOT CONNECTED", color = Color(0xFFFFB020), style = MaterialTheme.typography.labelSmall)
                }
                Column(
                    Modifier.fillMaxWidth().background(Color(0xFF151A21)).padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text("Footprint engine initialized", color = Color.White)
                    Text("Only executed trade prints create bid/ask levels.", color = Color.LightGray)
                    Text("Bybit: excluded", color = Color(0xFFFF6B6B))
                    Text("Diagonal imbalance · Stacked imbalance · Absorption · POC", color = Color(0xFFB8C4D6))
                }
                Text(
                    "Chart and exchange WebSocket integration are the next implementation layer.",
                    color = Color.Gray,
                    style = MaterialTheme.typography.bodySmall
                )
            }
        }
    }
}
