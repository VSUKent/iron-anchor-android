package com.ironanchor.landsome

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.ui.Modifier
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import com.ironanchor.landsome.data.ListingsRepositoryProvider
import com.ironanchor.landsome.ui.listings.ListingsApp
import com.ironanchor.landsome.ui.listings.ListingsStateHolder
import com.ironanchor.landsome.ui.theme.LandsomeTheme

open class MainActivity : ComponentActivity() {
    private val listingsStateHolder: ListingsStateHolder by lazy {
        ViewModelProvider(
            this,
            object : ViewModelProvider.Factory {
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    if (!modelClass.isAssignableFrom(ListingsStateHolder::class.java)) {
                        throw IllegalArgumentException("Unsupported ViewModel type: ${modelClass.name}")
                    }
                    return modelClass.cast(
                        ListingsStateHolder(
                            ListingsRepositoryProvider.create(BuildConfig.API_BASE_URL),
                        ),
                    ) ?: throw IllegalStateException("Could not create ListingsStateHolder.")
                }
            },
        )[ListingsStateHolder::class.java]
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            LandsomeTheme {
                Scaffold(modifier = Modifier.fillMaxSize()) { innerPadding ->
                    ListingsApp(
                        stateHolder = listingsStateHolder,
                        modifier = Modifier.padding(innerPadding)
                    )
                }
            }
        }
    }
}