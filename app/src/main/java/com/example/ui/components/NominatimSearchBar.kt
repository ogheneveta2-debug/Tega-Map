package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Directions
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Place
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.SearchHistoryEntity
import com.example.data.local.TegasDatabase
import com.example.data.repository.MapRepository
import com.example.domain.model.SearchCategoryFilter
import com.example.domain.model.SearchResult
import kotlinx.coroutines.delay
import java.util.Locale

/**
 * Reusable Nominatim Geocoding SearchBar with debounced autocomplete suggestions,
 * category filtering, recent search history, coordinate badges, and direct route action.
 */
@Composable
fun NominatimSearchBar(
    query: String,
    onQueryChange: (String) -> Unit,
    onSearchSubmit: () -> Unit,
    isSearching: Boolean,
    isExpanded: Boolean,
    onExpandedChange: (Boolean) -> Unit,
    results: List<SearchResult>,
    onSelectResult: (SearchResult) -> Unit,
    modifier: Modifier = Modifier,
    placeholder: String = "Tega's Map • Search places or lat, lng",
    searchFilter: SearchCategoryFilter = SearchCategoryFilter.ALL,
    onFilterSelected: ((SearchCategoryFilter) -> Unit)? = null,
    searchHistory: List<SearchHistoryEntity> = emptyList(),
    onSelectHistoryItem: ((SearchHistoryEntity) -> Unit)? = null,
    onDeleteHistoryItem: ((String) -> Unit)? = null,
    onClearAllHistory: (() -> Unit)? = null,
    onNavigateToResult: ((SearchResult) -> Unit)? = null,
    errorMessage: String? = null,
    onRetrySearch: (() -> Unit)? = null,
    showCategoryFilters: Boolean = true,
    maxDropdownHeightDp: Int = 280
) {
    val keyboardController = LocalSoftwareKeyboardController.current
    val focusManager = LocalFocusManager.current

    val showDropdown = isExpanded && (
        results.isNotEmpty() ||
            (query.isBlank() && searchHistory.isNotEmpty()) ||
            errorMessage != null ||
            isSearching
        )

    Surface(
        shape = RoundedCornerShape(26.dp),
        tonalElevation = 8.dp,
        shadowElevation = 8.dp,
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.97f),
        modifier = modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            // Search Input Row
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 2.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Search,
                    contentDescription = "Search locations",
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(start = 10.dp)
                )
                TextField(
                    value = query,
                    onValueChange = {
                        onQueryChange(it)
                        onExpandedChange(true)
                    },
                    placeholder = {
                        Text(
                            text = placeholder,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            style = MaterialTheme.typography.bodyMedium
                        )
                    },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(
                        onSearch = {
                            onSearchSubmit()
                            keyboardController?.hide()
                        }
                    ),
                    colors = TextFieldDefaults.colors(
                        focusedContainerColor = Color.Transparent,
                        unfocusedContainerColor = Color.Transparent,
                        focusedIndicatorColor = Color.Transparent,
                        unfocusedIndicatorColor = Color.Transparent
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .onFocusChanged { focusState ->
                            if (focusState.isFocused) onExpandedChange(true)
                        }
                        .testTag("map_search_input")
                )

                if (isSearching) {
                    Box(
                        modifier = Modifier.size(48.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(20.dp),
                            strokeWidth = 2.dp
                        )
                    }
                } else if (query.isNotEmpty() || isExpanded) {
                    IconButton(
                        onClick = {
                            onQueryChange("")
                            onExpandedChange(false)
                            focusManager.clearFocus()
                            keyboardController?.hide()
                        },
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("clear_search_button")
                    ) {
                        Icon(Icons.Rounded.Close, contentDescription = "Clear search")
                    }
                }
            }

            // Autocomplete Suggestions Dropdown
            AnimatedVisibility(
                visible = showDropdown,
                enter = expandVertically() + fadeIn(),
                exit = shrinkVertically() + fadeOut()
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    HorizontalDivider()

                    if (showCategoryFilters && onFilterSelected != null) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState())
                                .padding(horizontal = 12.dp, vertical = 6.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            SearchCategoryFilter.entries.forEach { filter ->
                                FilterChip(
                                    selected = searchFilter == filter,
                                    onClick = { onFilterSelected(filter) },
                                    label = {
                                        Text(filter.label, style = MaterialTheme.typography.labelMedium)
                                    },
                                    modifier = Modifier.testTag("search_filter_${filter.name}")
                                )
                            }
                        }
                    }

                    if (errorMessage != null && results.isEmpty() && !isSearching) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = errorMessage,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error,
                                modifier = Modifier.weight(1f)
                            )
                            if (onRetrySearch != null) {
                                TextButton(onClick = onRetrySearch) {
                                    Icon(
                                        Icons.Rounded.Refresh,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Retry")
                                }
                            }
                        }
                    }

                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = maxDropdownHeightDp.dp)
                            .testTag("nominatim_autocomplete_list")
                    ) {
                        if (results.isNotEmpty()) {
                            items(results, key = { it.id }) { item ->
                                NominatimSuggestionRow(
                                    result = item,
                                    onClick = {
                                        onExpandedChange(false)
                                        focusManager.clearFocus()
                                        keyboardController?.hide()
                                        onSelectResult(item)
                                    },
                                    onNavigateClick = onNavigateToResult?.let { navAction ->
                                        {
                                            onExpandedChange(false)
                                            focusManager.clearFocus()
                                            keyboardController?.hide()
                                            navAction(item)
                                        }
                                    }
                                )
                                HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
                            }
                        } else if (query.isBlank() && searchHistory.isNotEmpty() && onSelectHistoryItem != null) {
                            if (onClearAllHistory != null) {
                                item(key = "history_header") {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 16.dp, vertical = 4.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = "Recent Searches",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        TextButton(onClick = onClearAllHistory) {
                                            Text("Clear")
                                        }
                                    }
                                }
                            }
                            items(searchHistory.take(6), key = { it.queryKey }) { hist ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            onExpandedChange(false)
                                            focusManager.clearFocus()
                                            keyboardController?.hide()
                                            onSelectHistoryItem(hist)
                                        }
                                        .padding(start = 16.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.History,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Spacer(modifier = Modifier.width(12.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = hist.displayName,
                                            style = MaterialTheme.typography.bodyMedium,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = hist.subtitle,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    if (onDeleteHistoryItem != null) {
                                        IconButton(
                                            onClick = { onDeleteHistoryItem(hist.queryKey) },
                                            modifier = Modifier.minimumInteractiveComponentSize()
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.Close,
                                                contentDescription = "Remove history item",
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun NominatimSuggestionRow(
    result: SearchResult,
    onClick: () -> Unit,
    onNavigateClick: (() -> Unit)?
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(start = 14.dp, end = 6.dp, top = 10.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = Icons.Rounded.Place,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary
        )
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = result.title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer
                ) {
                    Text(
                        text = result.category.replace("_", " "),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                        maxLines = 1,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
            }
            Text(
                text = result.subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = String.format(
                    Locale.US,
                    "%.5f, %.5f",
                    result.point.latitude,
                    result.point.longitude
                ),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary
            )
        }
        if (onNavigateClick != null) {
            IconButton(
                onClick = onNavigateClick,
                modifier = Modifier.minimumInteractiveComponentSize()
            ) {
                Icon(
                    imageVector = Icons.Rounded.Directions,
                    contentDescription = "Navigate to ${result.title}",
                    tint = MaterialTheme.colorScheme.primary
                )
            }
        }
    }
}

/**
 * Self-contained Nominatim autocomplete SearchBar that manages its own debounced
 * Nominatim API requests via MapRepository. Ideal for dialogs or standalone pickers.
 */
@Composable
fun StandaloneNominatimSearchBar(
    placeholder: String = "Search address, place, or lat, lng…",
    onResultSelected: (SearchResult) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val repository = remember { MapRepository(TegasDatabase.getInstance(context)) }

    var query by remember { mutableStateOf("") }
    var filter by remember { mutableStateOf(SearchCategoryFilter.ALL) }
    var isExpanded by remember { mutableStateOf(false) }
    var isSearching by remember { mutableStateOf(false) }
    var results by remember { mutableStateOf<List<SearchResult>>(emptyList()) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var retryNonce by remember { mutableStateOf(0) }

    LaunchedEffect(query, filter, retryNonce) {
        val trimmed = query.trim()
        if (trimmed.length < 2) {
            results = emptyList()
            errorMessage = null
            isSearching = false
            return@LaunchedEffect
        }
        delay(450L)
        isSearching = true
        errorMessage = null
        repository.searchLocations(trimmed, filter)
            .onSuccess { list ->
                results = list
                errorMessage = if (list.isEmpty()) "No matching locations found." else null
            }
            .onFailure { err ->
                errorMessage = err.localizedMessage ?: "Geocoding search failed."
            }
        isSearching = false
    }

    NominatimSearchBar(
        query = query,
        onQueryChange = { query = it },
        onSearchSubmit = { retryNonce++ },
        isSearching = isSearching,
        isExpanded = isExpanded,
        onExpandedChange = { isExpanded = it },
        results = results,
        onSelectResult = { selected ->
            query = selected.title
            isExpanded = false
            onResultSelected(selected)
        },
        placeholder = placeholder,
        searchFilter = filter,
        onFilterSelected = { filter = it },
        errorMessage = errorMessage,
        onRetrySearch = { retryNonce++ },
        showCategoryFilters = false,
        maxDropdownHeightDp = 210,
        modifier = modifier
    )
}
