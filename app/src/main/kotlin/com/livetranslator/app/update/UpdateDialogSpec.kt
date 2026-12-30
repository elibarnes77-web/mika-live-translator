package com.livetranslator.app.update

enum class UpdateDialogKind {
    CHECKING,
    UP_TO_DATE,
    AVAILABLE,
    DOWNLOADING,
    READY,
    ERROR,
}

data class UpdateDialogSpec(
    val kind: UpdateDialogKind,
    val title: String,
    val buttons: List<String>,
    val dismissible: Boolean = true,
) {
    val showsDownloadButton: Boolean
        get() = buttons.contains("Download update")

    companion object {
        fun of(kind: UpdateDialogKind): UpdateDialogSpec = when (kind) {
            UpdateDialogKind.CHECKING -> UpdateDialogSpec(
                kind = kind,
                title = "Checking for updates",
                buttons = listOf("Cancel"),
            )
            UpdateDialogKind.UP_TO_DATE -> UpdateDialogSpec(
                kind = kind,
                title = "You have the latest version",
                buttons = listOf("OK"),
            )
            UpdateDialogKind.AVAILABLE -> UpdateDialogSpec(
                kind = kind,
                title = "Update available",
                buttons = listOf("Download update", "Later"),
            )
            UpdateDialogKind.DOWNLOADING -> UpdateDialogSpec(
                kind = kind,
                title = "Update available",
                buttons = listOf("Cancel", "Hide"),
            )
            UpdateDialogKind.READY -> UpdateDialogSpec(
                kind = kind,
                title = "Update available",
                buttons = listOf("Install update", "Later"),
            )
            UpdateDialogKind.ERROR -> UpdateDialogSpec(
                kind = kind,
                title = "Update available",
                buttons = listOf("Retry", "Download in browser", "Close"),
            )
        }

        fun showsDialog(manual: Boolean, newer: Boolean): Boolean = manual || newer
    }
}
