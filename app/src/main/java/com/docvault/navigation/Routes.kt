package com.docvault.navigation

import kotlinx.serialization.Serializable

// Type-safe navigation routes. Arguments are data class properties.

@Serializable
data object HomeRoute

/** The Documents tab: all documents (same screen as [DocumentListRoute] with no filter). */
@Serializable
data object DocumentsRoute

@Serializable
data object RemindersRoute

@Serializable
data object SettingsRoute

/**
 * Document list opened from Home: one category ([categoryId]), favorites only, or all
 * (both left at their defaults).
 * @property sortByExpiry start sorted by expiry date (Home summary "expiring soon").
 * @property expiredOnly start with the "Expired" filter on (Home summary "expired").
 * @property personId start filtered to one family member (section 14).
 * @property sharedOnly start filtered to documents with no one set (section 14, D103).
 */
@Serializable
data class DocumentListRoute(
    val categoryId: Long? = null,
    val favoritesOnly: Boolean = false,
    val sortByExpiry: Boolean = false,
    val expiredOnly: Boolean = false,
    val personId: Long? = null,
    val sharedOnly: Boolean = false,
)

@Serializable
data class DocumentDetailRoute(val documentId: Long)

/**
 * Add ([documentId] == null) or edit a document.
 * @property categoryId preselected category for a new document (e.g. opened from a category list).
 * @property pendingFileIds staged files to attach right away (files shared into the app).
 * @property personId preselected family member for a new document (opened from a person-filtered list).
 */
@Serializable
data class DocumentEditRoute(
    val documentId: Long? = null,
    val categoryId: Long? = null,
    val pendingFileIds: List<String> = emptyList(),
    val personId: Long? = null,
)

@Serializable
data object SearchRoute

@Serializable
data object CategoriesRoute

/** Settings → Family members (section 14). */
@Serializable
data object PeopleRoute

/** Backup & restore (section 7), opened from Settings or a backup notification. */
@Serializable
data object BackupRoute

/** Settings → About → Open-source licenses (section 8). */
@Serializable
data object LicensesRoute

/** In-app viewer for one attachment (image or PDF). */
@Serializable
data class ViewerRoute(val attachmentId: Long)
