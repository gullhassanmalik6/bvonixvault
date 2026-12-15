package com.example.bvonixvault.domain.model

enum class FieldType(val label: String) {
    Text("Text"),
    Multiline("Multiline"),
    Password("Password"),
    Secret("Secret"),
    Date("Date"),
    Url("URL"),
    ;

    /** Sensitive values are masked in the UI until the user taps to reveal them. */
    val sensitive: Boolean get() = this == Password || this == Secret

    companion object {
        fun fromName(name: String): FieldType = entries.firstOrNull { it.name == name } ?: Text
    }
}

data class FieldTemplate(val label: String, val type: FieldType)

data class VaultCategory(
    val id: String,
    val name: String,
    val description: String,
    val iconKey: String,
    val isDefault: Boolean,
    val sortOrder: Int,
    val templates: List<FieldTemplate>,
)

data class VaultField(
    val id: String,
    val label: String,
    val type: FieldType,
    val value: String,
)

data class VaultRecord(
    val id: String,
    val categoryId: String,
    val title: String,
    val fields: List<VaultField>,
    val pinned: Boolean,
    val createdAt: Long,
    val updatedAt: Long,
)

/**
 * Metadata for an encrypted document. The bytes live in a separate
 * AES-256-GCM file named [storageName]. The display name is never used as
 * a file name.
 */
data class VaultDocument(
    val id: String,
    val name: String,
    val mimeType: String,
    val sizeBytes: Long,
    val storageName: String,
    val addedAt: Long,
    val recordId: String?,
    /** Storage name of a small encrypted JPEG preview. Only photos and videos have one. */
    val thumbnailName: String? = null,
    /** Length of a video in milliseconds. Zero when unknown or not a video. */
    val durationMs: Long = 0L,
) {
    val isImage: Boolean get() = mimeType.startsWith("image/")
    val isVideo: Boolean get() = mimeType.startsWith("video/")
    val isMedia: Boolean get() = isImage || isVideo
}

data class BackupEntry(
    val id: String,
    val createdAt: Long,
    val destination: String,
    val fileName: String,
    val sizeBytes: Long,
    val verified: Boolean,
)

data class VaultSnapshot(
    val categories: List<VaultCategory>,
    val records: List<VaultRecord>,
    val documents: List<VaultDocument>,
    val backups: List<BackupEntry>,
) {
    fun category(id: String): VaultCategory? = categories.firstOrNull { it.id == id }

    fun recordsIn(categoryId: String): List<VaultRecord> =
        records.filter { it.categoryId == categoryId }

    companion object {
        val Empty = VaultSnapshot(emptyList(), emptyList(), emptyList(), emptyList())
    }
}

sealed interface VaultDataState {
    data object Locked : VaultDataState
    data object Loading : VaultDataState
    data class Ready(val snapshot: VaultSnapshot) : VaultDataState
    data class Failed(val message: String) : VaultDataState
}

object DefaultCategoryIds {
    const val PERSONAL = "personal"
    const val FINANCIAL = "financial"
    const val DOCUMENTS = "documents"
    const val MEDIA = "media"
    const val NOTES = "notes"
    const val PASSWORDS = "passwords"
    const val OTHER = "other"
}

/** The six categories every vault starts with. They cannot be edited or deleted. */
object DefaultCategories {
    val all: List<VaultCategory> = listOf(
        VaultCategory(
            id = DefaultCategoryIds.PERSONAL,
            name = "Personal Information",
            description = "Identity, contact, records",
            iconKey = "idcard",
            isDefault = true,
            sortOrder = 0,
            templates = listOf(
                FieldTemplate("Full name", FieldType.Text),
                FieldTemplate("Phone", FieldType.Text),
                FieldTemplate("Email", FieldType.Text),
                FieldTemplate("Notes", FieldType.Multiline),
            ),
        ),
        VaultCategory(
            id = DefaultCategoryIds.FINANCIAL,
            name = "Financial Records",
            description = "Banks, accounts, cards",
            iconKey = "bank",
            isDefault = true,
            sortOrder = 1,
            templates = listOf(
                FieldTemplate("Institution", FieldType.Text),
                FieldTemplate("Account holder", FieldType.Text),
                FieldTemplate("Account number", FieldType.Secret),
                FieldTemplate("Website", FieldType.Url),
                FieldTemplate("Notes", FieldType.Multiline),
            ),
        ),
        VaultCategory(
            id = DefaultCategoryIds.DOCUMENTS,
            name = "Documents",
            description = "PDFs, certificates, IDs",
            iconKey = "file",
            isDefault = true,
            sortOrder = 2,
            templates = emptyList(),
        ),
        // Shares sort order 2 with Documents so vaults created before this category existed
        // keep their order. Ties stay in list order, which puts this one right after Documents.
        VaultCategory(
            id = DefaultCategoryIds.MEDIA,
            name = "Photos & Videos",
            description = "Private images and clips",
            iconKey = "image",
            isDefault = true,
            sortOrder = 2,
            templates = listOf(
                FieldTemplate("Date taken", FieldType.Date),
                FieldTemplate("Location", FieldType.Text),
                FieldTemplate("People or album", FieldType.Text),
                FieldTemplate("Notes", FieldType.Multiline),
            ),
        ),
        VaultCategory(
            id = DefaultCategoryIds.NOTES,
            name = "Private Notes",
            description = "Confidential text",
            iconKey = "notelock",
            isDefault = true,
            sortOrder = 3,
            templates = listOf(FieldTemplate(NOTE_BODY_LABEL, FieldType.Multiline)),
        ),
        VaultCategory(
            id = DefaultCategoryIds.PASSWORDS,
            name = "Passwords & Accounts",
            description = "Logins and recovery codes",
            iconKey = "key",
            isDefault = true,
            sortOrder = 4,
            templates = listOf(
                FieldTemplate("Username", FieldType.Text),
                FieldTemplate("Password", FieldType.Password),
                FieldTemplate("Login URL", FieldType.Url),
                FieldTemplate("Recovery codes", FieldType.Secret),
                FieldTemplate("Notes", FieldType.Multiline),
            ),
        ),
        VaultCategory(
            id = DefaultCategoryIds.OTHER,
            name = "Other Data",
            description = "Custom records",
            iconKey = "grid",
            isDefault = true,
            sortOrder = 5,
            templates = listOf(FieldTemplate("Details", FieldType.Multiline)),
        ),
    )

    const val NOTE_BODY_LABEL = "Note"
}
