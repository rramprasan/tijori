package com.docvault.feature.categories.ui

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBox
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material.icons.filled.Place
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material.icons.filled.Star
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.vectorResource
import com.docvault.R

/**
 * Maps a category's stored `iconKey` to an icon. Keys are stable strings saved in the database;
 * unknown keys fall back to a folder. Icons come from `material-icons-core` or, where core has
 * no suitable icon, from small vector drawables (`res/drawable/ic_category_*.xml`).
 */
object CategoryIcons {

    private sealed interface Source {
        data class Vector(val image: ImageVector) : Source
        data class Drawable(@param:DrawableRes val res: Int) : Source
    }

    private val sources: LinkedHashMap<String, Source> = linkedMapOf(
        "receipt" to Source.Drawable(R.drawable.ic_category_receipt),
        "shield" to Source.Drawable(R.drawable.ic_category_shield),
        "verified" to Source.Drawable(R.drawable.ic_category_verified),
        "badge" to Source.Vector(Icons.Filled.AccountBox),
        "medical" to Source.Drawable(R.drawable.ic_category_medical),
        "car" to Source.Drawable(R.drawable.ic_category_car),
        "home" to Source.Vector(Icons.Filled.Home),
        "school" to Source.Drawable(R.drawable.ic_category_school),
        "tax" to Source.Drawable(R.drawable.ic_category_tax),
        "folder" to Source.Drawable(R.drawable.ic_category_folder),
        "credit_card" to Source.Drawable(R.drawable.ic_category_card),
        "bank" to Source.Drawable(R.drawable.ic_money_bank),
        "cart" to Source.Vector(Icons.Filled.ShoppingCart),
        "build" to Source.Vector(Icons.Filled.Build),
        "person" to Source.Vector(Icons.Filled.Person),
        "favorite" to Source.Vector(Icons.Filled.Favorite),
        "star" to Source.Vector(Icons.Filled.Star),
        "lock" to Source.Vector(Icons.Filled.Lock),
        "place" to Source.Vector(Icons.Filled.Place),
        "email" to Source.Vector(Icons.Filled.Email),
        "phone" to Source.Vector(Icons.Filled.Phone),
    )

    const val FALLBACK_KEY = "folder"

    /** Keys offered when creating or editing a category, in display order. */
    val keys: List<String> = sources.keys.toList()

    /** Spoken name of an icon choice (TalkBack in the category editor). */
    @StringRes
    fun labelRes(key: String): Int = when (key) {
        "receipt" -> R.string.category_icon_receipt
        "shield" -> R.string.category_icon_shield
        "verified" -> R.string.category_icon_verified
        "badge" -> R.string.category_icon_badge
        "medical" -> R.string.category_icon_medical
        "car" -> R.string.category_icon_car
        "home" -> R.string.category_icon_home
        "school" -> R.string.category_icon_school
        "tax" -> R.string.category_icon_tax
        "folder" -> R.string.category_icon_folder
        "credit_card" -> R.string.category_icon_card
        "bank" -> R.string.money_icon_bank
        "cart" -> R.string.category_icon_cart
        "build" -> R.string.category_icon_build
        "person" -> R.string.category_icon_person
        "favorite" -> R.string.category_icon_favorite
        "star" -> R.string.category_icon_star
        "lock" -> R.string.category_icon_lock
        "place" -> R.string.category_icon_place
        "email" -> R.string.category_icon_email
        "phone" -> R.string.category_icon_phone
        else -> R.string.category_icon_folder
    }

    @Composable
    fun icon(key: String): ImageVector =
        when (val source = sources[key] ?: sources.getValue(FALLBACK_KEY)) {
            is Source.Vector -> source.image
            is Source.Drawable -> ImageVector.vectorResource(source.res)
        }
}

/** Accent colors offered for categories (the seeded ones use the first ten). */
object CategoryColors {

    val palette: List<String> = listOf(
        "#F57C00", "#1E88E5", "#43A047", "#5E35B1", "#E53935", "#6D4C41",
        "#00897B", "#3949AB", "#F9A825", "#757575", "#D81B60", "#00ACC1",
    )

    private val fallback = Color(0xFF757575)

    /** Parses `#RRGGBB` (or `#AARRGGBB`); invalid values give grey. */
    fun parse(hex: String): Color =
        try {
            Color(android.graphics.Color.parseColor(hex))
        } catch (_: IllegalArgumentException) {
            fallback
        }
}
