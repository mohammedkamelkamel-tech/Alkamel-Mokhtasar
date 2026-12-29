package com.example.ui.addedit

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.model.DecryptedSite
import com.example.data.repository.SiteRepository
import com.example.util.SiteActions
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class FieldError {
    NAME_REQUIRED,
    URL_REQUIRED,
    URL_INVALID,
    SAVE_FAILED,
}

data class AddEditSiteUiState(
    val siteId: Long? = null,
    val name: String = "",
    val url: String = "",
    val username: String = "",
    val password: String = "",
    val category: String = "",
    val notes: String = "",
    val originalCreatedAt: Long? = null,
    val existingCategories: List<String> = emptyList(),
    val nameError: FieldError? = null,
    val urlError: FieldError? = null,
    val generalError: FieldError? = null,
    val isLoading: Boolean = false,
    val isSaving: Boolean = false,
    val isSaved: Boolean = false,
) {
    val isEditMode: Boolean get() = siteId != null && siteId > 0L
}

class AddEditSiteViewModel(
    private val siteRepository: SiteRepository,
    editingSiteId: Long?,
) : ViewModel() {

    private val _uiState = MutableStateFlow(
        AddEditSiteUiState(
            siteId = editingSiteId?.takeIf { it > 0L },
            isLoading = editingSiteId != null && editingSiteId > 0L,
        )
    )
    val uiState: StateFlow<AddEditSiteUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            siteRepository.observeCategories().collect { categories ->
                _uiState.update { it.copy(existingCategories = categories) }
            }
        }

        if (editingSiteId != null && editingSiteId > 0L) {
            loadExistingSite(editingSiteId)
        }
    }

    private fun loadExistingSite(siteId: Long) {
        viewModelScope.launch {
            val existing = runCatching { siteRepository.getSiteById(siteId) }.getOrNull()
            if (existing != null) {
                _uiState.update {
                    it.copy(
                        siteId = existing.id,
                        name = existing.name,
                        url = existing.url,
                        username = existing.username,
                        password = existing.password,
                        category = existing.category,
                        notes = existing.notes,
                        originalCreatedAt = existing.createdAt,
                        isLoading = false,
                    )
                }
            } else {
                _uiState.update { it.copy(isLoading = false) }
            }
        }
    }

    fun onNameChange(value: String) {
        _uiState.update { it.copy(name = value, nameError = null, generalError = null) }
    }

    fun onUrlChange(value: String) {
        _uiState.update { it.copy(url = value, urlError = null, generalError = null) }
    }

    fun onUsernameChange(value: String) {
        _uiState.update { it.copy(username = value, generalError = null) }
    }

    fun onPasswordChange(value: String) {
        _uiState.update { it.copy(password = value, generalError = null) }
    }

    fun onCategoryChange(value: String) {
        _uiState.update { it.copy(category = value, generalError = null) }
    }

    fun onNotesChange(value: String) {
        _uiState.update { it.copy(notes = value, generalError = null) }
    }

    fun saveSite() {
        val current = _uiState.value
        if (current.isSaving) return

        val trimmedName = current.name.trim()
        val trimmedUrl = current.url.trim()

        val nameErr = if (trimmedName.isEmpty()) FieldError.NAME_REQUIRED else null
        val urlErr = when {
            trimmedUrl.isEmpty() -> FieldError.URL_REQUIRED
            SiteActions.normalizeSiteUrl(trimmedUrl) == null -> FieldError.URL_INVALID
            else -> null
        }

        if (nameErr != null || urlErr != null) {
            _uiState.update {
                it.copy(
                    nameError = nameErr,
                    urlError = urlErr,
                )
            }
            return
        }

        _uiState.update { it.copy(isSaving = true, generalError = null) }

        viewModelScope.launch {
            val result = runCatching {
                if (current.isEditMode && current.siteId != null) {
                    siteRepository.updateSite(
                        DecryptedSite(
                            id = current.siteId,
                            name = trimmedName,
                            url = trimmedUrl,
                            username = current.username.trim(),
                            password = current.password,
                            category = current.category.trim(),
                            notes = current.notes.trim(),
                            createdAt = current.originalCreatedAt ?: System.currentTimeMillis(),
                        )
                    )
                } else {
                    siteRepository.addSite(
                        name = trimmedName,
                        url = trimmedUrl,
                        username = current.username.trim(),
                        password = current.password,
                        category = current.category.trim(),
                        notes = current.notes.trim(),
                    )
                }
            }

            if (result.isSuccess) {
                _uiState.update { it.copy(isSaving = false, isSaved = true) }
            } else {
                _uiState.update {
                    it.copy(
                        isSaving = false,
                        generalError = FieldError.SAVE_FAILED,
                    )
                }
            }
        }
    }

    class Factory(
        private val siteRepository: SiteRepository,
        private val editingSiteId: Long?,
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            require(modelClass.isAssignableFrom(AddEditSiteViewModel::class.java)) {
                "Unknown ViewModel class: ${modelClass.name}"
            }
            return AddEditSiteViewModel(
                siteRepository = siteRepository,
                editingSiteId = editingSiteId,
            ) as T
        }
    }
}
