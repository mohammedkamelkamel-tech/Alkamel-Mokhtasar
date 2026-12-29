package com.example.ui.home

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SearchOff
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.FloatingActionButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.model.DecryptedSite
import com.example.security.LockScope
import com.example.ui.lock.AppLockViewModel
import com.example.ui.lock.LockScreen
import com.example.ui.theme.MediumPurpleButton
import com.example.util.SiteActions
import kotlinx.coroutines.launch

@Composable
fun HomeScreen(
    viewModel: HomeViewModel,
    appLockViewModel: AppLockViewModel,
    onAddSiteClick: () -> Unit,
    onEditSiteClick: (Long) -> Unit,
    onSettingsClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val lockState by appLockViewModel.uiState.collectAsStateWithLifecycle()
    var pendingSiteIdForLockGate by remember { mutableStateOf<Long?>(null) }
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }
    val coroutineScope = rememberCoroutineScope()
    val colorScheme = MaterialTheme.colorScheme

    val openErrorMsg = stringResource(R.string.site_open_error)
    val copiedUsernameMsg = stringResource(R.string.copied_username_message)
    val copiedPasswordMsg = stringResource(R.string.copied_password_message)
    val deletedMsg = stringResource(R.string.site_deleted_message)
    val usernameClipLabel = stringResource(R.string.credentials_username_label)
    val passwordClipLabel = stringResource(R.string.credentials_password_label)

    val launchUrl: (String) -> Unit = { url ->
        val opened = SiteActions.openSite(
            context = context,
            rawUrl = url,
            useCustomTabs = uiState.useCustomTabs,
        )
        if (!opened) {
            coroutineScope.launch {
                snackbarHostState.showSnackbar(openErrorMsg)
            }
        }
    }

    Scaffold(
        modifier = modifier
            .fillMaxSize()
            .drawBehind {
                drawRect(color = colorScheme.background)
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            colorScheme.primary.copy(alpha = 0.24f),
                            Color.Transparent,
                        ),
                        center = Offset(size.width * 0.85f, size.height * 0.06f),
                        radius = size.minDimension * 0.78f,
                    ),
                    radius = size.minDimension * 0.78f,
                    center = Offset(size.width * 0.85f, size.height * 0.06f),
                )
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            colorScheme.tertiary.copy(alpha = 0.14f),
                            Color.Transparent,
                        ),
                        center = Offset(size.width * 0.10f, size.height * 0.42f),
                        radius = size.minDimension * 0.62f,
                    ),
                    radius = size.minDimension * 0.62f,
                    center = Offset(size.width * 0.10f, size.height * 0.42f),
                )
            },
        containerColor = Color.Transparent,
        contentWindowInsets = WindowInsets.safeDrawing,
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        floatingActionButton = {
            FloatingActionButton(
                onClick = onAddSiteClick,
                containerColor = MediumPurpleButton,
                contentColor = colorScheme.onBackground,
                shape = RoundedCornerShape(18.dp),
                elevation = FloatingActionButtonDefaults.elevation(defaultElevation = 6.dp),
                modifier = Modifier.testTag("add_site_fab"),
            ) {
                Icon(
                    imageVector = Icons.Filled.Add,
                    contentDescription = stringResource(R.string.home_add_site_fab_cd),
                    modifier = Modifier.size(28.dp),
                )
            }
        },
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 640.dp),
            ) {
                HomeTopHeader(
                    totalCount = uiState.totalSiteCount,
                    onSettingsClick = onSettingsClick,
                )

                HomeSearchBar(
                    query = uiState.searchQuery,
                    onQueryChange = viewModel::onSearchQueryChange,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                )

                if (uiState.categories.isNotEmpty()) {
                    CategoryFilterRow(
                        categories = uiState.categories,
                        selectedCategory = uiState.selectedCategory,
                        onCategorySelected = viewModel::onCategorySelected,
                    )
                } else {
                    Spacer(modifier = Modifier.height(12.dp))
                }

                when {
                    !uiState.isLoading && uiState.totalSiteCount == 0 -> {
                        EmptyVaultState(
                            onAddSiteClick = onAddSiteClick,
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f)
                                .padding(horizontal = 24.dp),
                        )
                    }

                    !uiState.isLoading && uiState.sites.isEmpty() -> {
                        NoSearchResultsState(
                            onClearFilters = viewModel::clearFilters,
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f)
                                .padding(horizontal = 24.dp),
                        )
                    }

                    else -> {
                        LazyColumn(
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f)
                                .testTag("sites_list"),
                            contentPadding = PaddingValues(
                                start = 16.dp,
                                end = 16.dp,
                                top = 6.dp,
                                bottom = 96.dp,
                            ),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            items(
                                items = uiState.sites,
                                key = { it.id },
                            ) { site ->
                                AnimatedVisibility(
                                    visible = true,
                                    enter = fadeIn(animationSpec = spring()),
                                ) {
                                    SiteCard(
                                        site = site,
                                        onCardClick = { launchUrl(site.url) },
                                        onCredentialsClick = {
                                            val needsCredentialsUnlock = lockState.config.isEnabled &&
                                                lockState.config.lockScope == LockScope.CREDENTIALS_ONLY
                                            if (needsCredentialsUnlock) {
                                                pendingSiteIdForLockGate = site.id
                                            } else {
                                                viewModel.openCredentialsSheet(site.id)
                                            }
                                        },
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    uiState.activeCredentialsSite?.let { activeSite ->
        CredentialsSheet(
            site = activeSite,
            onDismiss = viewModel::dismissCredentialsSheet,
            onOpenUrl = launchUrl,
            onCopyUsername = { username ->
                if (SiteActions.copyToClipboard(context, usernameClipLabel, username, isSensitive = false)) {
                    coroutineScope.launch {
                        snackbarHostState.showSnackbar(copiedUsernameMsg)
                    }
                }
            },
            onCopyPassword = { password ->
                if (SiteActions.copyToClipboard(context, passwordClipLabel, password, isSensitive = true)) {
                    coroutineScope.launch {
                        snackbarHostState.showSnackbar(copiedPasswordMsg)
                    }
                }
            },
            onEdit = { siteId ->
                viewModel.dismissCredentialsSheet()
                onEditSiteClick(siteId)
            },
            onConfirmDelete = { siteId ->
                viewModel.deleteSite(siteId) {
                    coroutineScope.launch {
                        snackbarHostState.showSnackbar(deletedMsg)
                    }
                }
            },
        )
    }

    pendingSiteIdForLockGate?.let { siteId ->
        BackHandler {
            pendingSiteIdForLockGate = null
        }
        LockScreen(
            viewModel = appLockViewModel,
            isCredentialsGate = true,
            onUnlocked = {
                pendingSiteIdForLockGate = null
                viewModel.openCredentialsSheet(siteId)
            },
            onCancel = {
                pendingSiteIdForLockGate = null
            },
        )
    }
}

@Composable
private fun HomeTopHeader(
    totalCount: Int,
    onSettingsClick: () -> Unit,
) {
    val colorScheme = MaterialTheme.colorScheme
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = colorScheme.surfaceContainer,
            border = BorderStroke(1.dp, colorScheme.primary.copy(alpha = 0.45f)),
        ) {
            Image(
                painter = painterResource(id = R.drawable.ic_alkamel_icon),
                contentDescription = stringResource(R.string.brand_icon_cd),
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(14.dp)),
            )
        }

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = stringResource(R.string.app_name),
                style = MaterialTheme.typography.headlineSmall,
                color = colorScheme.onBackground,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = stringResource(R.string.app_tagline),
                style = MaterialTheme.typography.bodyMedium,
                color = colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }

        Surface(
            shape = CircleShape,
            color = colorScheme.primaryContainer,
            border = BorderStroke(1.dp, colorScheme.primary.copy(alpha = 0.4f)),
            modifier = Modifier.testTag("site_count_badge"),
        ) {
            Text(
                text = stringResource(R.string.home_sites_count, totalCount),
                style = MaterialTheme.typography.labelMedium,
                color = colorScheme.onPrimaryContainer,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            )
        }

        IconButton(
            onClick = onSettingsClick,
            modifier = Modifier.testTag("open_settings_button"),
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(colorScheme.surfaceContainer),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Filled.Settings,
                    contentDescription = stringResource(R.string.home_settings_cd),
                    tint = colorScheme.primary,
                    modifier = Modifier.size(22.dp),
                )
            }
        }
    }
}

@Composable
private fun HomeSearchBar(
    query: String,
    onQueryChange: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colorScheme = MaterialTheme.colorScheme
    OutlinedTextField(
        value = query,
        onValueChange = onQueryChange,
        modifier = modifier.testTag("home_search_input"),
        singleLine = true,
        shape = RoundedCornerShape(18.dp),
        placeholder = {
            Text(
                text = stringResource(R.string.home_search_placeholder),
                style = MaterialTheme.typography.bodyLarge,
                color = colorScheme.onSurfaceVariant.copy(alpha = 0.78f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        },
        leadingIcon = {
            Icon(
                imageVector = Icons.Filled.Search,
                contentDescription = null,
                tint = colorScheme.primary,
            )
        },
        trailingIcon = {
            if (query.isNotEmpty()) {
                IconButton(
                    onClick = { onQueryChange("") },
                    modifier = Modifier.testTag("home_search_clear_button"),
                ) {
                    Icon(
                        imageVector = Icons.Filled.Close,
                        contentDescription = stringResource(R.string.home_search_clear_cd),
                        tint = colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
        },
        colors = OutlinedTextFieldDefaults.colors(
            focusedContainerColor = colorScheme.surfaceContainer,
            unfocusedContainerColor = colorScheme.surfaceContainer.copy(alpha = 0.85f),
            focusedBorderColor = colorScheme.primary,
            unfocusedBorderColor = colorScheme.outline.copy(alpha = 0.6f),
            focusedTextColor = colorScheme.onSurface,
            unfocusedTextColor = colorScheme.onSurface,
            cursorColor = colorScheme.primary,
        ),
    )
}

@Composable
private fun CategoryFilterRow(
    categories: List<String>,
    selectedCategory: String?,
    onCategorySelected: (String?) -> Unit,
) {
    val colorScheme = MaterialTheme.colorScheme
    LazyRow(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 10.dp)
            .testTag("category_filter_row"),
        contentPadding = PaddingValues(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item(key = "all_categories") {
            FilterChip(
                selected = selectedCategory == null,
                onClick = { onCategorySelected(null) },
                label = {
                    Text(
                        text = stringResource(R.string.home_category_all),
                        style = MaterialTheme.typography.labelLarge,
                    )
                },
                shape = CircleShape,
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = MediumPurpleButton,
                    selectedLabelColor = colorScheme.onBackground,
                    containerColor = colorScheme.surfaceContainer,
                    labelColor = colorScheme.onSurfaceVariant,
                ),
                border = FilterChipDefaults.filterChipBorder(
                    enabled = true,
                    selected = selectedCategory == null,
                    borderColor = colorScheme.outline.copy(alpha = 0.6f),
                    selectedBorderColor = colorScheme.primary,
                ),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("category_chip_all"),
            )
        }

        items(
            items = categories,
            key = { it },
        ) { category ->
            val isSelected = selectedCategory == category
            FilterChip(
                selected = isSelected,
                onClick = { onCategorySelected(category) },
                label = {
                    Text(
                        text = category,
                        style = MaterialTheme.typography.labelLarge,
                    )
                },
                shape = CircleShape,
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = MediumPurpleButton,
                    selectedLabelColor = colorScheme.onBackground,
                    containerColor = colorScheme.surfaceContainer,
                    labelColor = colorScheme.onSurfaceVariant,
                ),
                border = FilterChipDefaults.filterChipBorder(
                    enabled = true,
                    selected = isSelected,
                    borderColor = colorScheme.outline.copy(alpha = 0.6f),
                    selectedBorderColor = colorScheme.primary,
                ),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("category_chip_$category"),
            )
        }
    }
}

@Composable
private fun SiteCard(
    site: DecryptedSite,
    onCardClick: () -> Unit,
    onCredentialsClick: () -> Unit,
) {
    val colorScheme = MaterialTheme.colorScheme
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.medium)
            .clickable(
                onClickLabel = stringResource(R.string.site_card_open_hint),
                onClick = onCardClick,
            )
            .testTag("site_card_${site.id}"),
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(
            containerColor = colorScheme.surfaceContainer,
        ),
        border = BorderStroke(1.dp, colorScheme.outline.copy(alpha = 0.6f)),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 14.dp, end = 8.dp, top = 14.dp, bottom = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(13.dp))
                    .background(colorScheme.primaryContainer.copy(alpha = 0.9f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Filled.Language,
                    contentDescription = null,
                    tint = colorScheme.secondary,
                    modifier = Modifier.size(22.dp),
                )
            }

            Spacer(modifier = Modifier.width(12.dp))

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = site.name,
                        style = MaterialTheme.typography.titleMedium,
                        color = colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    if (site.category.isNotBlank()) {
                        Surface(
                            shape = CircleShape,
                            color = colorScheme.surfaceContainerHigh,
                        ) {
                            Text(
                                text = site.category,
                                style = MaterialTheme.typography.labelMedium,
                                color = colorScheme.primary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                            )
                        }
                    }
                }

                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                    Text(
                        text = site.url,
                        style = MaterialTheme.typography.bodyMedium,
                        color = colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }

            Spacer(modifier = Modifier.width(4.dp))

            // Side Key/Eye icon button with guaranteed 48dp touch target
            IconButton(
                onClick = onCredentialsClick,
                modifier = Modifier.testTag("site_credentials_button_${site.id}"),
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(colorScheme.primaryContainer),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Filled.Key,
                        contentDescription = stringResource(R.string.site_card_credentials_cd, site.name),
                        tint = colorScheme.primary,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun EmptyVaultState(
    onAddSiteClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colorScheme = MaterialTheme.colorScheme
    Column(
        modifier = modifier.testTag("home_empty_state"),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = colorScheme.surfaceContainer,
            border = BorderStroke(1.dp, colorScheme.primary.copy(alpha = 0.45f)),
            tonalElevation = 4.dp,
        ) {
            Image(
                painter = painterResource(id = R.drawable.ic_alkamel_icon),
                contentDescription = stringResource(R.string.brand_icon_cd),
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(92.dp)
                    .clip(RoundedCornerShape(24.dp)),
            )
        }

        Spacer(modifier = Modifier.height(20.dp))

        Text(
            text = stringResource(R.string.home_empty_title),
            style = MaterialTheme.typography.headlineSmall,
            color = colorScheme.onBackground,
            textAlign = TextAlign.Center,
        )

        Spacer(modifier = Modifier.height(8.dp))

        Text(
            text = stringResource(R.string.home_empty_subtitle),
            style = MaterialTheme.typography.bodyLarge,
            color = colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )

        Spacer(modifier = Modifier.height(24.dp))

        Button(
            onClick = onAddSiteClick,
            shape = MaterialTheme.shapes.medium,
            colors = ButtonDefaults.buttonColors(
                containerColor = MediumPurpleButton,
                contentColor = colorScheme.onBackground,
            ),
            modifier = Modifier
                .heightIn(min = 50.dp)
                .testTag("empty_state_add_button"),
        ) {
            Icon(
                imageVector = Icons.Filled.Add,
                contentDescription = null,
                modifier = Modifier.size(20.dp),
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = stringResource(R.string.home_add_site_button),
                style = MaterialTheme.typography.labelLarge,
            )
        }
    }
}

@Composable
private fun NoSearchResultsState(
    onClearFilters: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colorScheme = MaterialTheme.colorScheme
    Column(
        modifier = modifier.testTag("home_no_results_state"),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Box(
            modifier = Modifier
                .size(68.dp)
                .clip(CircleShape)
                .background(colorScheme.surfaceContainer),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Filled.SearchOff,
                contentDescription = null,
                tint = colorScheme.primary,
                modifier = Modifier.size(34.dp),
            )
        }

        Spacer(modifier = Modifier.height(16.dp))

        Text(
            text = stringResource(R.string.home_no_results_title),
            style = MaterialTheme.typography.titleLarge,
            color = colorScheme.onBackground,
            textAlign = TextAlign.Center,
        )

        Spacer(modifier = Modifier.height(6.dp))

        Text(
            text = stringResource(R.string.home_no_results_subtitle),
            style = MaterialTheme.typography.bodyLarge,
            color = colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )

        Spacer(modifier = Modifier.height(18.dp))

        OutlinedButton(
            onClick = onClearFilters,
            shape = MaterialTheme.shapes.medium,
            border = BorderStroke(1.dp, colorScheme.primary.copy(alpha = 0.7f)),
            modifier = Modifier
                .heightIn(min = 48.dp)
                .testTag("clear_filters_button"),
        ) {
            Text(
                text = stringResource(R.string.home_clear_filters),
                style = MaterialTheme.typography.labelLarge,
                color = colorScheme.primary,
            )
        }
    }
}
