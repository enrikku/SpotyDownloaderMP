package com.enrikku.spotydownloadermp.ui.navigation

import androidx.annotation.DrawableRes
import com.enrikku.spotydownloadermp.R
import kotlinx.serialization.Serializable

@Serializable data object SearchRoute
@Serializable data object DownloadsRoute
@Serializable data object SettingsRoute
@Serializable data object OnboardingRoute

enum class TopLevelDestination(
    val route: Any,
    val label: String,
    @DrawableRes val icon: Int,
    @DrawableRes val selectedIcon: Int,
) {
    Search(SearchRoute, "Buscar", R.drawable.ic_search, R.drawable.ic_search),
    Downloads(DownloadsRoute, "Descargas", R.drawable.ic_download, R.drawable.ic_download_filled),
    Settings(SettingsRoute, "Ajustes", R.drawable.ic_settings, R.drawable.ic_settings_filled),
}
