package com.example.data.model

enum class WebAccessMode(val apiValue: String, val label: String, val shortLabel: String) {
    AUTO("auto", "Auto", "Auto"),
    RO("ro", "Read only", "Read"),
    RW("rw", "Read & write", "Write");

    companion object {
        fun fromApi(value: String?): WebAccessMode =
            entries.firstOrNull { it.apiValue.equals(value?.trim(), ignoreCase = true) } ?: AUTO
    }
}

data class ExtraUserFolder(
    val path: String,
    val rw: Boolean = false,
)

data class ExtraUserShare(
    val name: String,
    val path: String,
    val rw: Boolean = false,
)

data class ExtraUserItem(
    val name: String,
    val folders: List<ExtraUserFolder> = emptyList(),
    val disabled: Boolean = false,
    val webMode: WebAccessMode = WebAccessMode.AUTO,
    val webKind: String = "none",
    val webHasLogin: Boolean? = null,
    val hasPassword: Boolean = true,
    val shares: List<ExtraUserShare> = emptyList(),
)

data class ExtraUsersSnapshot(
    val mainUser: String = "",
    val smbPort: Int = 445,
    val webPort: Int = 8080,
    val webBackend: String = "",
    val webOff: Boolean = false,
    val lockdownReason: String = "",
    val internalPath: String = "/storage/emulated/0",
    val sdPaths: List<String> = emptyList(),
    val users: List<ExtraUserItem> = emptyList(),
) {
    val backendDisplayName: String
        get() = when (webBackend.lowercase()) {
            "quantum" -> "FileBrowser Quantum"
            "filebrowser" -> "Classic File Browser"
            "miniserve" -> "Miniserve"
            else -> webBackend.ifBlank { "Not started" }
        }
}

data class FolderListing(
    val path: String = "/storage",
    val dirs: List<String> = emptyList(),
    val error: String = "",
)

data class UserSaveRequest(
    val name: String,
    val password: String,
    val folders: List<ExtraUserFolder>,
    val webMode: WebAccessMode,
    val isNew: Boolean,
) {
    fun validationError(): String? {
        val cleanName = name.trim()
        if (isNew) {
            if (!cleanName.matches(Regex("^[A-Za-z0-9][A-Za-z0-9_.-]{0,31}$"))) {
                return "Username: 1–32 letters, numbers, _ . - (start alphanumeric)."
            }
            if (password.length < 4 || password.contains('\n') || password.contains('\r')) {
                return "Password must be at least 4 characters on one line."
            }
        } else if (password.isNotEmpty() && (password.length < 4 || password.contains('\n') || password.contains('\r'))) {
            return "New password must be at least 4 characters on one line."
        }
        return null
    }
}
