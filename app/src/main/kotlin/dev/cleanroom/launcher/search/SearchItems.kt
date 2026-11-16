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
