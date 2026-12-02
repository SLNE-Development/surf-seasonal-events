package dev.slne.surf.seasonalevents.paper.i18n

import dev.slne.surf.api.core.messages.Colors
import dev.slne.surf.api.core.messages.pagination.PageButton
import dev.slne.surf.api.core.messages.pagination.Pagination
import dev.slne.surf.api.core.messages.pagination.PaginationBuilder
import dev.slne.surf.core.api.i18n.SurfTranslationsApi
import dev.slne.surf.core.api.i18n.TranslationRegistration
import net.kyori.adventure.audience.Audience
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.event.HoverEvent
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer
import org.slf4j.Logger

// The plugin's texts live in src/main/resources/i18n/seasonal-events/{de,en}.yml and are rendered through
// surf-core's plugin i18n API in the language of each receiver.

/** The namespace of this plugin's texts: the folder `i18n/seasonal-events` and the first part of every key. */
const val TRANSLATION_NAMESPACE = "seasonal-events"

/** Makes the texts of [TRANSLATION_NAMESPACE] available; call once when the plugin loads. */
fun registerTranslations(classLoader: ClassLoader, logger: Logger) {
    when (val result = SurfTranslationsApi.registerTranslations(TRANSLATION_NAMESPACE, classLoader)) {
        is TranslationRegistration.Registered -> result.warnings.forEach { logger.warn("Translation problem: {}", it) }
        else -> logger.error("Translations of {} not registered: {}", TRANSLATION_NAMESPACE, result)
    }
}

/** The language this receiver reads ("de" / "en"); German for the console. */
fun Audience.language(): String = SurfTranslationsApi.language(this)

/** The text of [key] in [language]. */
fun translate(language: String, key: String, vararg placeholders: Pair<String, Any?>): Component =
    SurfTranslationsApi.translate(language, key, *placeholders)

/**
 * The text of [key] in [language] without formatting, for a word that is inserted into another text (or a
 * surf-api builder call) and takes its colour there.
 */
fun plain(language: String, key: String, vararg placeholders: Pair<String, Any?>): String =
    PlainTextComponentSerializer.plainText().serialize(translate(language, key, *placeholders))

/** Sends the text of [key] in this receiver's language. */
fun Audience.sendTranslated(key: String, vararg placeholders: Pair<String, Any?>) =
    sendMessage(translate(language(), key, *placeholders))

/**
 * A [Pagination] whose page buttons are labelled in [language] with surf-core's `common.pagination.*` texts;
 * [block] configures it like `Pagination { … }`.
 */
fun <T> translatedPagination(language: String, block: PaginationBuilder<T>.() -> Unit): Pagination<T> = Pagination {
    firstPageButton = pageButton(Pagination.DEFAULT_FIRST_PAGE_BUTTON, "common.pagination.first-page", language)
    previousPageButton = pageButton(Pagination.DEFAULT_PREVIOUS_PAGE_BUTTON, "common.pagination.previous-page", language)
    nextPageButton = pageButton(Pagination.DEFAULT_NEXT_PAGE_BUTTON, "common.pagination.next-page", language)
    lastPageButton = pageButton(Pagination.DEFAULT_LAST_PAGE_BUTTON, "common.pagination.last-page", language)
    block()
}

private fun pageButton(default: PageButton, key: String, language: String): PageButton = PageButton(
    default.text,
    default.enabledStyle.hoverEvent(HoverEvent.showText(Component.text(plain(language, key), Colors.INFO))),
    default.disabledStyle,
)
