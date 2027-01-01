package de.voculupo.historicalcamplayout.sync

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** docs/join.html. The code stands behind the #, which browsers don't send to the web server. */
private const val PAGE = "https://wollkopf93.github.io/historical-camp-layout/join.html"

/** Tells the page to open the debug app, which has groups of its own. */
private const val TEST_MARK = "test-"

internal fun inviteLink(
    code: String,
    isTest: Boolean,
): String = "$PAGE#${if (isTest) TEST_MARK else ""}$code"

/** From a whole link, from the one that the page opens the app with, or from the code alone. */
internal fun inviteCode(text: String): String = text.trim().substringAfterLast('#').removePrefix(TEST_MARK)

/** The system hands over links before or while the app shows anything. */
object OpenedInvitation {
    private val _code = MutableStateFlow<String?>(null)
    val code: StateFlow<String?> = _code.asStateFlow()

    fun open(link: String) {
        if ('#' in link) _code.value = inviteCode(link)
    }

    fun done() {
        _code.value = null
    }
}
