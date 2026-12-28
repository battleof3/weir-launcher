package dev.cleanroom.launcher.search

import dev.cleanroom.launcher.model.AppEntry

/** The sections below the apps, in their fixed display order (spec 07 §1.1). */
enum class Section { CONTACTS, SETTINGS, MESSAGES, WEB }

/** A contact found by the provider's name filter (spec 07 §2). */
class ContactHit(
    val id: Long,
    val lookupKey: String,
    val name: String,
    val photoUri: String?,
    val isWork: Boolean,
    val hasNumber: Boolean,
)

/** A text message found in the SMS provider (spec 07 §4). */
class MessageHit(
    val id: Long,
    val threadId: Long,
    val address: String,
    val body: String,
    val date: Long,
    val sent: Boolean,
)

/** One row of the search result list. */
sealed interface SearchItem {
    class Result(val entry: AppEntry, val subtitle: String?) : SearchItem
    class Message(val text: String) : SearchItem
    class StoreAction(val query: String) : SearchItem
    class Header(val section: Section) : SearchItem
    class Contact(val hit: ContactHit, val enterTarget: Boolean = false) : SearchItem
    class ShowMore(val extra: Int) : SearchItem
    class Permission(val section: Section) : SearchItem
    class Setting(val entry: SettingsEntry, val enterTarget: Boolean = false) : SearchItem
    class Sms(val hit: MessageHit, val enterTarget: Boolean = false) : SearchItem
    class WebRow(val query: String, val target: String, val enterTarget: Boolean) : SearchItem
}

/** The same row before and after a change of the list. */
val SearchItem.id: String get() = when (this) {
    is SearchItem.Result -> "app/" + entry.key.id
    is SearchItem.Message -> "msg"
    is SearchItem.StoreAction -> "store"
    is SearchItem.Header -> "h/$section"
    is SearchItem.Contact -> "c/" + hit.lookupKey + hit.isWork
    is SearchItem.ShowMore -> "more"
    is SearchItem.Permission -> "perm/$section"
    is SearchItem.Setting -> "s/" + entry.title + "/" + entry.key
    is SearchItem.Sms -> "sms/" + hit.id
    is SearchItem.WebRow -> "web"
}

/** The section a row belongs to; null for the apps' part of the list. */
val SearchItem.section: Section? get() = when (this) {
    is SearchItem.Header -> section
    is SearchItem.Contact, is SearchItem.ShowMore -> Section.CONTACTS
    is SearchItem.Permission -> section
    is SearchItem.Setting -> Section.SETTINGS
    is SearchItem.Sms -> Section.MESSAGES
    is SearchItem.WebRow -> Section.WEB
    else -> null
}

/** Whether the keyboard's arrows stop at the row. */
val SearchItem.takesFocus: Boolean get() = this !is SearchItem.Header && this !is SearchItem.Message
