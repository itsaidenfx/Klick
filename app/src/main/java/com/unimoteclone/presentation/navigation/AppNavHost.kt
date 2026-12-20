package com.unimoteclone.presentation.navigation

import android.net.Uri
import androidx.compose.runtime.Composable
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.navArgument
import com.unimoteclone.domain.model.DiscoveredTv
import com.unimoteclone.presentation.screen.discovery.DiscoveryScreen
import com.unimoteclone.presentation.screen.onboarding.OnboardingScreen
import com.unimoteclone.presentation.screen.pairing.PairingScreen
import com.unimoteclone.presentation.screen.remote.RemoteScreen

const val ROUTE_ONBOARDING = "onboarding"
const val ROUTE_DISCOVERY = "discovery"
const val ROUTE_PAIRING = "pairing/{tvName}/{tvIp}/{tvBrand}/{tvPort}/{tvMac}/{tvService}"
const val ROUTE_REMOTE = "remote/{tvId}"

/** Builds a pairing route carrying everything the handshake needs. */
private fun pairingRoute(tv: DiscoveredTv): String {
    // A blank value would create an empty path segment, which Navigation
    // can't match; "-" is decoded back to "" by PairingViewModel.
    fun enc(value: String): String = Uri.encode(value.ifBlank { "-" })
    return "pairing/${enc(tv.name)}/${enc(tv.ipAddress)}/${enc(tv.brand)}/${tv.port}/${enc(tv.macAddress)}/${tv.serviceType}"
}

@Composable
fun AppNavHost(navController: NavHostController, startDestination: String = ROUTE_ONBOARDING) {
    NavHost(navController, startDestination = startDestination) {
        composable(ROUTE_ONBOARDING) {
            OnboardingScreen(onPermissionsGranted = {
                navController.navigate(ROUTE_DISCOVERY) {
                    popUpTo(ROUTE_ONBOARDING) { inclusive = true }
                }
            })
        }
        composable(ROUTE_DISCOVERY) {
            DiscoveryScreen(
                onTvSelected = { tv ->
                    navController.navigate(pairingRoute(tv)) {
                        popUpTo(ROUTE_DISCOVERY) { inclusive = true }
                    }
                },
                onAddIrRemote = {
                    // Navigate to IR setup when implemented
                }
            )
        }
        composable(
            route = ROUTE_PAIRING,
            arguments = listOf(
                navArgument("tvName") { type = NavType.StringType },
                navArgument("tvIp") { type = NavType.StringType },
                navArgument("tvBrand") { type = NavType.StringType },
                navArgument("tvPort") { type = NavType.IntType },
                navArgument("tvMac") { type = NavType.StringType },
                navArgument("tvService") { type = NavType.StringType }
            )
        ) { _ ->
            // PairingViewModel reads the TV details straight from SavedStateHandle.
            PairingScreen(
                onPaired = { tvId ->
                    navController.navigate(ROUTE_REMOTE.replace("{tvId}", tvId.toString())) {
                        popUpTo(ROUTE_ONBOARDING) { inclusive = true }
                    }
                },
                onCancel = {
                    navController.navigate(ROUTE_DISCOVERY) {
                        popUpTo(ROUTE_PAIRING) { inclusive = true }
                    }
                }
            )
        }
        composable(
            route = ROUTE_REMOTE,
            arguments = listOf(navArgument("tvId") { type = NavType.LongType })
        ) { backStackEntry ->
            val tvId = backStackEntry.arguments?.getLong("tvId") ?: 0L
            RemoteScreen(tvId = tvId)
        }
    }
}
