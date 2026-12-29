package com.example.bvonixvault.ui.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.bvonixvault.core.security.AesGcmCipher
import com.example.bvonixvault.data.preferences.VaultPreferences
import com.example.bvonixvault.data.vault.VaultRepository
import com.example.bvonixvault.domain.model.BackupEntry
import com.example.bvonixvault.domain.model.VaultDataState
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class PinnedItem(val id: String, val title: String, val category: String, val icon: String, val note: Boolean)

data class HomeUiState(
    val loading: Boolean = true,
    val errorMessage: String? = null,
    val selfTestPassed: Boolean? = null,
    val pinned: List<PinnedItem> = emptyList(),
    val recordCount: Int = 0,
    val documentCount: Int = 0,
    val categoryCount: Int = 0,
    val lastBackup: BackupEntry? = null,
    val storageBytes: Long = 0,
    val autoLockMinutes: Int = VaultPreferences.DEFAULT_AUTO_LOCK_MINUTES,
    val screenProtected: Boolean = true,
)

@HiltViewModel
class HomeViewModel @Inject constructor(
    private val cipher: AesGcmCipher,
    private val repository: VaultRepository,
    preferences: VaultPreferences,
) : ViewModel() {
    private val selfTest = MutableStateFlow<Boolean?>(null)

    val uiState: StateFlow<HomeUiState> = combine(
        repository.state,
        selfTest,
        preferences.autoLockMinutes,
        preferences.allowScreenCapture,
    ) { data, test, autoLock, allowCapture ->
        when (data) {
            VaultDataState.Locked, VaultDataState.Loading -> HomeUiState(loading = true)
            is VaultDataState.Failed -> HomeUiState(loading = false, errorMessage = data.message)
            is VaultDataState.Ready -> {
                val snapshot = data.snapshot
                HomeUiState(
                    loading = false,
                    selfTestPassed = test,
                    pinned = snapshot.records.filter { it.pinned }.sortedByDescending { it.updatedAt }.map { record ->
                        val category = snapshot.category(record.categoryId)
                        PinnedItem(record.id, record.title, category?.name.orEmpty(), category?.iconKey.orEmpty(),
                            record.categoryId == com.example.bvonixvault.domain.model.DefaultCategoryIds.NOTES)
                    },
                    recordCount = snapshot.records.size,
                    documentCount = snapshot.documents.size,
                    categoryCount = snapshot.categories.size,
                    lastBackup = snapshot.backups.maxByOrNull { it.createdAt },
                    storageBytes = repository.storageBytes().totalBytes,
                    autoLockMinutes = autoLock,
                    screenProtected = !allowCapture,
                )
            }
        }
    }.flowOn(Dispatchers.Default).stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = HomeUiState(),
    )

    init {
        runSelfTest()
    }

    fun runSelfTest() {
        viewModelScope.launch {
            selfTest.value = withContext(Dispatchers.Default) { cipher.selfTest() }
        }
    }

    fun retry() {
        viewModelScope.launch { repository.reload() }
        runSelfTest()
    }
}
