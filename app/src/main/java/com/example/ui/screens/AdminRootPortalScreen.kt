package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AdminPanelSettings
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.HourglassTop
import androidx.compose.material.icons.rounded.People
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.core.EthioFitnessRules
import com.example.model.EffectiveSubscriptionInfo
import com.example.model.SubscriptionStatus
import com.example.model.UiState
import com.example.model.UserProfile
import com.example.model.VerificationRequest

private data class AdminUserRow(
    val profile: UserProfile,
    val effectiveSub: EffectiveSubscriptionInfo
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AdminRootPortalScreen(
    isSuperAdmin: Boolean,
    usersState: UiState<List<UserProfile>>,
    requestsState: UiState<List<VerificationRequest>>,
    onActivate30DayPremium: (userId: String, fullName: String) -> Unit,
    onRevokePremium: (userId: String, fullName: String) -> Unit,
    onNavigateBack: () -> Unit,
    onUnauthorizedRedirect: () -> Unit
) {
    BackHandler { onNavigateBack() }

    // Strict Single-Admin Lock: immediately block & redirect unauthorized access
    LaunchedEffect(isSuperAdmin) {
        if (!isSuperAdmin) {
            onUnauthorizedRedirect()
        }
    }

    if (!isSuperAdmin) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(24.dp),
            contentAlignment = Alignment.Center
        ) {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.errorContainer
            ) {
                Column(
                    modifier = Modifier.padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Block,
                        contentDescription = "Access Blocked",
                        tint = MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(40.dp)
                    )
                    Text(
                        text = "Super-Admin Access Required",
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onErrorContainer
                    )
                    Text(
                        text = "Only the designated EthioFitness owner account can access /admin-root-portal.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onErrorContainer
                    )
                }
            }
        }
        return
    }

    var searchQuery by remember { mutableStateOf("") }
    var statusFilter by remember { mutableStateOf<SubscriptionStatus?>(null) }

    val users = (usersState as? UiState.Success)?.data ?: emptyList()
    val requests = (requestsState as? UiState.Success)?.data ?: emptyList()
    val requestMap = remember(requests) { requests.associateBy { it.userId } }

    val allRows = remember(users, requestMap) {
        users.map { user ->
            val req = requestMap[user.userId]
            AdminUserRow(
                profile = user,
                effectiveSub = EthioFitnessRules.resolveEffectiveSubscription(user, req)
            )
        }
    }

    val totalUsersCount = allRows.size
    val activePremiumCount = allRows.count { it.effectiveSub.status == SubscriptionStatus.ACTIVE }
    val pendingCount = allRows.count { it.effectiveSub.status == SubscriptionStatus.PENDING_VERIFICATION }
    val expiredCount = allRows.count { it.effectiveSub.status == SubscriptionStatus.EXPIRED }

    val filteredRows = remember(allRows, searchQuery, statusFilter) {
        val q = searchQuery.trim().lowercase()
        allRows.filter { row ->
            val matchesQuery = q.isEmpty() ||
                row.profile.phoneNumber.lowercase().contains(q) ||
                row.profile.email.lowercase().contains(q) ||
                row.profile.fullName.lowercase().contains(q)
            val matchesStatus = statusFilter == null || row.effectiveSub.status == statusFilter
            matchesQuery && matchesStatus
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val isWideScreen = maxWidth >= 720.dp

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 1100.dp)
                .align(Alignment.TopCenter),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        IconButton(
                            onClick = onNavigateBack,
                            modifier = Modifier.testTag("admin_back_button")
                        ) {
                            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                        }
                        Icon(
                            imageVector = Icons.Rounded.AdminPanelSettings,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.size(28.dp)
                        )
                        Column {
                            Text(
                                text = "Super-Admin Root Portal",
                                style = MaterialTheme.typography.headlineMedium
                            )
                            Text(
                                text = "/admin-root-portal • Subscription & Telebirr Verification Engine",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            // 4 Summary KPI Cards
            item {
                if (isWideScreen) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        AdminKpiCard("Total Users", totalUsersCount, Icons.Rounded.People, MaterialTheme.colorScheme.primary, Modifier.weight(1f))
                        AdminKpiCard("Active Premium", activePremiumCount, Icons.Rounded.Verified, MaterialTheme.colorScheme.primary, Modifier.weight(1f))
                        AdminKpiCard("Pending Verify", pendingCount, Icons.Rounded.HourglassTop, MaterialTheme.colorScheme.secondary, Modifier.weight(1f))
                        AdminKpiCard("Expired", expiredCount, Icons.Rounded.Warning, MaterialTheme.colorScheme.error, Modifier.weight(1f))
                    }
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            AdminKpiCard("Total Users", totalUsersCount, Icons.Rounded.People, MaterialTheme.colorScheme.primary, Modifier.weight(1f))
                            AdminKpiCard("Active Premium", activePremiumCount, Icons.Rounded.Verified, MaterialTheme.colorScheme.primary, Modifier.weight(1f))
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            AdminKpiCard("Pending Verify", pendingCount, Icons.Rounded.HourglassTop, MaterialTheme.colorScheme.secondary, Modifier.weight(1f))
                            AdminKpiCard("Expired", expiredCount, Icons.Rounded.Warning, MaterialTheme.colorScheme.error, Modifier.weight(1f))
                        }
                    }
                }
            }

            // Search Bar & Status Filter Chips
            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        label = { Text("Search by Phone Number or Email Address") },
                        placeholder = { Text("e.g. 0923242922 or user@gmail.com") },
                        leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                        trailingIcon = {
                            if (searchQuery.isNotEmpty()) {
                                IconButton(onClick = { searchQuery = "" }) {
                                    Icon(Icons.Rounded.Close, contentDescription = "Clear search")
                                }
                            }
                        },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("admin_search_input")
                    )

                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = statusFilter == null,
                            onClick = { statusFilter = null },
                            label = { Text("All (${allRows.size})") }
                        )
                        SubscriptionStatus.entries.forEach { st ->
                            FilterChip(
                                selected = statusFilter == st,
                                onClick = { statusFilter = if (statusFilter == st) null else st },
                                label = { Text(st.wireValue) }
                            )
                        }
                    }
                }
            }

            when (usersState) {
                is UiState.Loading -> {
                    item {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(32.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            CircularProgressIndicator()
                        }
                    }
                }
                is UiState.Error -> {
                    item {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.errorContainer
                        ) {
                            Text(
                                text = usersState.message,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(16.dp)
                            )
                        }
                    }
                }
                is UiState.Success -> {
                    if (filteredRows.isEmpty()) {
                        item {
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = MaterialTheme.colorScheme.surface
                            ) {
                                Text(
                                    text = "No matching users found.",
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(24.dp)
                                )
                            }
                        }
                    } else if (isWideScreen) {
                        // Desktop / Tablet Table Header
                        item {
                            Surface(
                                shape = RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 16.dp, vertical = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text("Athlete / Email", style = MaterialTheme.typography.labelLarge, modifier = Modifier.weight(1.4f))
                                    Text("Phone", style = MaterialTheme.typography.labelLarge, modifier = Modifier.weight(0.9f))
                                    Text("Plan Status", style = MaterialTheme.typography.labelLarge, modifier = Modifier.weight(1f))
                                    Text("Days Left", style = MaterialTheme.typography.labelLarge, modifier = Modifier.weight(0.6f))
                                    Text("Verification Controls", style = MaterialTheme.typography.labelLarge, modifier = Modifier.weight(1.5f))
                                }
                            }
                        }
                        items(filteredRows, key = { it.profile.userId }) { row ->
                            AdminDesktopTableRow(
                                row = row,
                                onActivate = { onActivate30DayPremium(row.profile.userId, row.profile.fullName) },
                                onRevoke = { onRevokePremium(row.profile.userId, row.profile.fullName) }
                            )
                            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))
                        }
                    } else {
                        items(filteredRows, key = { it.profile.userId }) { row ->
                            AdminMobileUserCard(
                                row = row,
                                onActivate = { onActivate30DayPremium(row.profile.userId, row.profile.fullName) },
                                onRevoke = { onRevokePremium(row.profile.userId, row.profile.fullName) }
                            )
                        }
                    }
                }
            }

            item { Spacer(Modifier.height(24.dp)) }
        }
    }
}

@Composable
private fun AdminKpiCard(
    label: String,
    count: Int,
    icon: ImageVector,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier,
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.35f))
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Icon(
                    imageVector = icon,
                    contentDescription = label,
                    tint = accent,
                    modifier = Modifier.size(18.dp)
                )
            }
            Text(
                text = count.toString(),
                style = MaterialTheme.typography.headlineLarge,
                color = accent,
                fontWeight = FontWeight.ExtraBold
            )
        }
    }
}

@Composable
private fun AdminDesktopTableRow(
    row: AdminUserRow,
    onActivate: () -> Unit,
    onRevoke: () -> Unit
) {
    Surface(color = MaterialTheme.colorScheme.surface) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Column(modifier = Modifier.weight(1.4f)) {
                Text(row.profile.fullName, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(row.profile.email, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Text(row.profile.phoneNumber, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(0.9f))
            Box(modifier = Modifier.weight(1f)) {
                StatusChip(row.effectiveSub.status)
            }
            Text(
                text = if (row.effectiveSub.isPremiumActive) "${row.effectiveSub.daysRemaining}d" else "0d",
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.weight(0.6f)
            )
            Row(
                modifier = Modifier.weight(1.5f),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = onActivate,
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                    modifier = Modifier.height(48.dp)
                ) {
                    Text("Activate 30-Day", style = MaterialTheme.typography.labelMedium)
                }
                OutlinedButton(
                    onClick = onRevoke,
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                    modifier = Modifier.height(48.dp)
                ) {
                    Text("Revoke", style = MaterialTheme.typography.labelMedium)
                }
            }
        }
    }
}

@Composable
private fun AdminMobileUserCard(
    row: AdminUserRow,
    onActivate: () -> Unit,
    onRevoke: () -> Unit
) {
    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(row.profile.fullName, style = MaterialTheme.typography.titleMedium)
                    Text(row.profile.email, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(row.profile.phoneNumber, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                }
                Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    StatusChip(row.effectiveSub.status)
                    Text(
                        text = if (row.effectiveSub.isPremiumActive) "${row.effectiveSub.daysRemaining} days left" else "0 days left",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = onActivate,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("admin_activate_${row.profile.userId}")
                ) {
                    Icon(Icons.Rounded.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Activate 30-Day Premium", maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                OutlinedButton(
                    onClick = onRevoke,
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("admin_revoke_${row.profile.userId}")
                ) {
                    Icon(Icons.Rounded.Block, contentDescription = "Revoke / Lock Plan", modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Revoke / Lock")
                }
            }
        }
    }
}

@Composable
private fun StatusChip(status: SubscriptionStatus) {
    val (bg, fg) = when (status) {
        SubscriptionStatus.ACTIVE -> MaterialTheme.colorScheme.primaryContainer to MaterialTheme.colorScheme.primary
        SubscriptionStatus.PENDING_VERIFICATION -> MaterialTheme.colorScheme.secondaryContainer to MaterialTheme.colorScheme.secondary
        SubscriptionStatus.EXPIRED -> MaterialTheme.colorScheme.errorContainer to MaterialTheme.colorScheme.error
        SubscriptionStatus.FREE -> MaterialTheme.colorScheme.surfaceVariant to MaterialTheme.colorScheme.onSurfaceVariant
    }
    Surface(color = bg, shape = RoundedCornerShape(50)) {
        Text(
            text = status.wireValue,
            style = MaterialTheme.typography.labelMedium,
            color = fg,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
        )
    }
}
