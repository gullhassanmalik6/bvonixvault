package com.example.bvonixvault.data.drive

import com.example.bvonixvault.domain.model.VaultSnapshot

/** Keep attachment choices independent. An excluded parent must not leave a dangling link. */
internal fun VaultSnapshot.forDrive(excluded: Set<String>): VaultSnapshot {
    val selected = records.filterNot { "r:" + it.id in excluded }
    val parents = selected.mapTo(hashSetOf()) { it.id }
    return copy(
        records = selected,
        documents = documents.filterNot { "f:" + it.id in excluded }.map {
            if (it.recordId == null || it.recordId in parents) it else it.copy(recordId = null)
        },
        backups = emptyList(),
    )
}
