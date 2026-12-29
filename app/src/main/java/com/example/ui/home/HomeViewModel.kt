package com.example.ui.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.model.DecryptedSite
import com.example.data.preferences.SettingsRepository
import com.example.data.repository.SiteRepository
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class HomeUiState(
    val searchQuery: String = "",
    val selectedCategory: String? = null,
    val categories: List<String> = emptyList(),
    val sites: List<DecryptedSite> = emptyList(),
    val totalSiteCount: Int = 0,
    val useCustomTabs: Boolean = false,
    val activeCredentialsSite: DecryptedSite? = null,
    val isLoading: Boolean = true,
)

@OptIn(ExperimentalCoroutinesApi::class)
class HomeViewModel(
    private val siteRepository: SiteRepository,
    private val settingsRepository: SettingsRepository,
) : ViewModel() {

    private val searchQueryFlow = MutableStateFlow("")
    private val selectedCategoryFlow = MutableStateFlow<String?>(null)
    private val activeCredentialsSiteIdFlow = MutableStateFlow<Long?>(null)

    private val filteredSitesFlow = combine(
        searchQueryFlow.flatMapLatest { query ->
            if (query.isBlank()) {
                siteRepository.observeAllSites()
            } else {
                siteRepository.searchSites(query)
            }
        },
        selectedCategoryFlow,
    ) { sites, category ->
        if (category == null) {
            sites
        } else {
            sites.filter { it.category == category }
        }
    }

    private val activeCredentialsSiteFlow = activeCredentialsSiteIdFlow.flatMapLatest { siteId ->
        if (siteId == null) {
            flowOf(null)
        } else {
            siteRepository.observeSiteById(siteId)
        }
    }

    private val filterMetaFlow = combine(
        searchQueryFlow,
        selectedCategoryFlow,
        siteRepository.observeCategories(),
        siteRepository.observeSiteCount(),
        settingsRepository.settings,
    ) { query, selectedCategory, categories, totalCount, appSettings ->
        val validCategory = if (selectedCategory != null && selectedCategory in categories) {
            selectedCategory
        } else {
            null
        }
        FilterMeta(
            searchQuery = query,
            selectedCategory = validCategory,
            categories = categories,
            totalCount = totalCount,
            useCustomTabs = appSettings.useCustomTabs,
        )
    }

    val uiState: StateFlow<HomeUiState> = combine(
        filterMetaFlow,
        filteredSitesFlow,
        activeCredentialsSiteFlow,
    ) { meta, sites, activeSite ->
        HomeUiState(
            searchQuery = meta.searchQuery,
            selectedCategory = meta.selectedCategory,
            categories = meta.categories,
            sites = sites,
            totalSiteCount = meta.totalCount,
            useCustomTabs = meta.useCustomTabs,
            activeCredentialsSite = activeSite,
            isLoading = false,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = HomeUiState(),
    )

    fun onSearchQueryChange(query: String) {
        searchQueryFlow.value = query
    }

    fun onCategorySelected(category: String?) {
        selectedCategoryFlow.value = if (selectedCategoryFlow.value == category) null else category
    }

    fun clearFilters() {
        searchQueryFlow.value = ""
        selectedCategoryFlow.value = null
    }

    fun openCredentialsSheet(siteId: Long) {
        activeCredentialsSiteIdFlow.value = siteId
    }

    fun dismissCredentialsSheet() {
        activeCredentialsSiteIdFlow.value = null
    }

    fun deleteSite(siteId: Long, onDeleted: () -> Unit = {}) {
        viewModelScope.launch {
            val deleted = siteRepository.deleteSiteById(siteId)
            if (deleted) {
                if (activeCredentialsSiteIdFlow.value == siteId) {
                    activeCredentialsSiteIdFlow.value = null
                }
                onDeleted()
            }
        }
    }

    private data class FilterMeta(
        val searchQuery: String,
        val selectedCategory: String?,
        val categories: List<String>,
        val totalCount: Int,
        val useCustomTabs: Boolean,
    )

    class Factory(
        private val siteRepository: SiteRepository,
        private val settingsRepository: SettingsRepository,
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            require(modelClass.isAssignableFrom(HomeViewModel::class.java)) {
                "Unknown ViewModel class: ${modelClass.name}"
            }
            return HomeViewModel(
                siteRepository = siteRepository,
                settingsRepository = settingsRepository,
            ) as T
        }
    }
}
