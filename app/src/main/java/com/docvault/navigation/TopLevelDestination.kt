package com.docvault.navigation

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.vectorResource
import com.docvault.R
import kotlin.reflect.KClass

/**
 * A tab icon: a Material core icon, or a vector drawable from `res/drawable` for icons that are
 * only in `material-icons-extended` (not a dependency).
 */
sealed interface TabIcon {
    data class Vector(val image: ImageVector) : TabIcon
    data class Drawable(@param:DrawableRes val id: Int) : TabIcon
}

@Composable
fun TabIcon.toImageVector(): ImageVector = when (this) {
    is TabIcon.Vector -> image
    is TabIcon.Drawable -> ImageVector.vectorResource(id)
}

/**
 * The tabs of the bottom bar, in display order. [MONEY] shows only while Money is turned on
 * (section 17, D138); [visibleTabs] gives the ones to show.
 */
enum class TopLevelDestination(
    val route: Any,
    val routeClass: KClass<*>,
    val selectedIcon: TabIcon,
    val unselectedIcon: TabIcon,
    @param:StringRes val labelRes: Int,
) {
    HOME(
        route = HomeRoute,
        routeClass = HomeRoute::class,
        selectedIcon = TabIcon.Vector(Icons.Filled.Home),
        unselectedIcon = TabIcon.Vector(Icons.Outlined.Home),
        labelRes = R.string.nav_home,
    ),
    DOCUMENTS(
        route = DocumentsRoute,
        routeClass = DocumentsRoute::class,
        selectedIcon = TabIcon.Drawable(R.drawable.ic_category_folder),
        unselectedIcon = TabIcon.Drawable(R.drawable.ic_folder_outlined),
        labelRes = R.string.nav_documents,
    ),
    MONEY(
        route = MoneyRoute,
        routeClass = MoneyRoute::class,
        selectedIcon = TabIcon.Drawable(R.drawable.ic_payments_filled),
        unselectedIcon = TabIcon.Drawable(R.drawable.ic_payments),
        labelRes = R.string.nav_money,
    ),
    REMINDERS(
        route = RemindersRoute,
        routeClass = RemindersRoute::class,
        selectedIcon = TabIcon.Vector(Icons.Filled.Notifications),
        unselectedIcon = TabIcon.Vector(Icons.Outlined.Notifications),
        labelRes = R.string.nav_reminders,
    ),
    SETTINGS(
        route = SettingsRoute,
        routeClass = SettingsRoute::class,
        selectedIcon = TabIcon.Vector(Icons.Filled.Settings),
        unselectedIcon = TabIcon.Vector(Icons.Outlined.Settings),
        labelRes = R.string.nav_settings,
    ),
}

/** The tabs to show: all of them, or all but Money while it is off. */
fun visibleTabs(moneyEnabled: Boolean): List<TopLevelDestination> =
    TopLevelDestination.entries.filter { moneyEnabled || it != TopLevelDestination.MONEY }
