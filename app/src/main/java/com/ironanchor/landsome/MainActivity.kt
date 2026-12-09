package com.ironanchor.landsome

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.ui.Modifier
import com.ironanchor.landsome.data.HttpListingsRepository
import com.ironanchor.landsome.data.ListingsRepositoryProvider
import com.ironanchor.landsome.data.ListingsRepository
import com.ironanchor.landsome.ui.listings.ListingsApp
import com.ironanchor.landsome.ui.theme.LandsomeTheme

open class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            LandsomeTheme {
                Scaffold(modifier = Modifier.fillMaxSize()) { innerPadding ->
                    ListingsApp(
                        repository = ListingsRepositoryProvider.create(BuildConfig.API_BASE_URL),
                        modifier = Modifier.padding(innerPadding)
                    )
                }
            }
        }
    }
}