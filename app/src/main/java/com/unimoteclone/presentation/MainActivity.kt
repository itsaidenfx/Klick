package com.unimoteclone.presentation

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.unimoteclone.presentation.component.GlassBackground
import com.unimoteclone.presentation.navigation.AppNavHost
import com.unimoteclone.presentation.navigation.ROUTE_REMOTE
import com.unimoteclone.presentation.theme.UniMoteTheme
import dagger.hilt.android.AndroidEntryPoint

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            UniMoteTheme {
                val navController = rememberNavController()
                val backStackEntry by navController.currentBackStackEntryAsState()
                // The backdrop glows drift on every setup screen; the remote
                // page keeps them still so nothing moves behind the keys.
                val animateBackdrop = backStackEntry?.destination?.route != ROUTE_REMOTE

                Box(modifier = Modifier.fillMaxSize()) {
                    // The glass backdrop lives behind every screen.
                    GlassBackground(animated = animateBackdrop)
                    Surface(
                        modifier = Modifier.fillMaxSize(),
                        color = Color.Transparent
                    ) {
                        AppNavHost(navController)
                    }
                }
            }
        }
    }
}
