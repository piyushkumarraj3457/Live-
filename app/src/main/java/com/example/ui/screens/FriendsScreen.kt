package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.LocationOff
import androidx.compose.material.icons.rounded.Map
import androidx.compose.material.icons.rounded.PeopleOutline
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.example.R
import com.example.data.FriendEntry
import com.example.data.FriendLiveStatus
import com.example.data.FriendShareState
import com.example.data.MapRepository
import com.example.data.UiState
import com.example.ui.MainViewModel
import com.example.ui.theme.MapBlack
import com.example.ui.theme.MapBlue
import com.example.ui.theme.MapDangerRed
import com.example.ui.theme.MapLiveGreen
import com.example.ui.theme.MapLiveGreenContainer
import com.example.ui.theme.MapWhite
import com.example.ui.theme.MonoFontFamily
import java.text.SimpleDateFormat
import java.util.Locale

@Composable
fun FriendsScreen(
    viewModel: MainViewModel,
    onViewFriendOnMap: (FriendLiveStatus) -> Unit,
    modifier: Modifier = Modifier
) {
    val friendsState by viewModel.friendsState.collectAsStateWithLifecycle()
    val liveStatuses by viewModel.friendLiveStatuses.collectAsStateWithLifecycle()
    val isBusy by viewModel.isBusy.collectAsStateWithLifecycle()
    val cooldownSec by viewModel.addFriendCooldownSec.collectAsStateWithLifecycle()
    val pendingInvite by viewModel.pendingInviteCode.collectAsStateWithLifecycle()

    var codeInput by remember { mutableStateOf("") }
    var friendToRemove by remember { mutableStateOf<FriendEntry?>(null) }

    LaunchedEffect(pendingInvite) {
        if (!pendingInvite.isNullOrBlank()) {
            codeInput = MapRepository.formatCodeForDisplay(pendingInvite!!)
            viewModel.consumePendingInviteCode()
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .padding(horizontal = 20.dp)
                .widthIn(max = 640.dp)
                .align(Alignment.TopCenter),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                Spacer(modifier = Modifier.height(16.dp))
                Text(
                    text = "Friends",
                    style = MaterialTheme.typography.headlineLarge,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Text(
                    text = "Add a friend using their active share code. Locations appear only with consent.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            // Add Friend Card
            item {
                Surface(
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Rounded.PersonAdd,
                                contentDescription = null,
                                tint = MapBlue,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Add Friend by Share Code",
                                style = MaterialTheme.typography.titleSmall
                            )
                        }
                        OutlinedTextField(
                            value = codeInput,
                            onValueChange = { raw ->
                                codeInput = raw.uppercase().take(10)
                            },
                            label = { Text("8-character code (e.g. AB23-CD45)") },
                            singleLine = true,
                            textStyle = MaterialTheme.typography.titleMedium.copy(
                                fontFamily = MonoFontFamily
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("friend_code_input")
                        )
                        Button(
                            onClick = {
                                viewModel.addFriendByCode(codeInput) {
                                    codeInput = ""
                                }
                            },
                            enabled = !isBusy && cooldownSec == 0 && codeInput.isNotBlank(),
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = MapBlue),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("add_friend_button")
                        ) {
                            if (isBusy) {
                                CircularProgressIndicator(
                                    color = MapWhite,
                                    strokeWidth = 2.dp,
                                    modifier = Modifier.size(18.dp)
                                )
                            } else {
                                Text(
                                    text = if (cooldownSec > 0) "Wait ${cooldownSec}s…" else "Validate & Add Friend",
                                    style = MaterialTheme.typography.labelLarge
                                )
                            }
                        }
                    }
                }
            }

            when (val state = friendsState) {
                is UiState.Loading -> {
                    item {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 40.dp)
                        ) {
                            CircularProgressIndicator(color = MapBlue)
                        }
                    }
                }

                is UiState.Error -> {
                    item {
                        Surface(
                            shape = MaterialTheme.shapes.medium,
                            color = MaterialTheme.colorScheme.errorContainer,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = state.message,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                modifier = Modifier.padding(16.dp)
                            )
                        }
                    }
                }

                is UiState.Success -> {
                    if (state.data.isEmpty()) {
                        item {
                            Surface(
                                shape = MaterialTheme.shapes.large,
                                color = MaterialTheme.colorScheme.surface,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    modifier = Modifier.padding(32.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.PeopleOutline,
                                        contentDescription = null,
                                        tint = MapBlue,
                                        modifier = Modifier.size(44.dp)
                                    )
                                    Spacer(modifier = Modifier.height(10.dp))
                                    Text(
                                        text = "No friends connected yet",
                                        style = MaterialTheme.typography.titleMedium
                                    )
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(
                                        text = "Ask a friend to start sharing on MAP and enter their temporary code above.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    } else {
                        val statusMap = liveStatuses.associateBy { it.friend.friendUid }
                        items(state.data, key = { it.friendUid }) { friend ->
                            val live = statusMap[friend.friendUid] ?: FriendLiveStatus(friend)
                            FriendRowCard(
                                liveStatus = live,
                                onViewOnMap = { onViewFriendOnMap(live) },
                                onRemove = { friendToRemove = friend }
                            )
                        }
                    }
                }
            }

            item { Spacer(modifier = Modifier.height(24.dp)) }
        }
    }

    friendToRemove?.let { target ->
        AlertDialog(
            onDismissRequest = { friendToRemove = null },
            title = { Text("Remove ${target.friendName}?") },
            text = { Text("They will be removed from your Friends list. You can re-add them anytime with a new share code.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.removeFriend(target)
                        friendToRemove = null
                    }
                ) {
                    Text("Remove", color = MapDangerRed)
                }
            },
            dismissButton = {
                TextButton(onClick = { friendToRemove = null }) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
        )
    }
}

@Composable
private fun FriendRowCard(
    liveStatus: FriendLiveStatus,
    onViewOnMap: () -> Unit,
    onRemove: () -> Unit
) {
    val friend = liveStatus.friend
    val session = liveStatus.session
    val formatter = remember { SimpleDateFormat("hh:mm a, dd MMM", Locale.getDefault()) }

    val (badgeLabel, badgeBg, badgeFg) = when (liveStatus.state) {
        FriendShareState.ACTIVE -> Triple("Live", MapLiveGreenContainer, MapLiveGreen)
        FriendShareState.ACTIVE_NO_FIX -> Triple("Waiting for GPS", MaterialTheme.colorScheme.primaryContainer, MapBlue)
        FriendShareState.EXPIRED_OR_REVOKED -> Triple("Stopped / Expired", MaterialTheme.colorScheme.errorContainer, MapDangerRed)
        FriendShareState.CHECKING -> Triple("Checking…", MaterialTheme.colorScheme.surfaceVariant, MaterialTheme.colorScheme.onSurfaceVariant)
        FriendShareState.ERROR -> Triple("Unavailable", MaterialTheme.colorScheme.surfaceVariant, MaterialTheme.colorScheme.onSurfaceVariant)
    }

    Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (!friend.friendPhotoUrl.isNullOrBlank()) {
                    AsyncImage(
                        model = friend.friendPhotoUrl,
                        contentDescription = friend.friendName,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(44.dp)
                            .clip(CircleShape)
                    )
                } else {
                    Surface(
                        shape = CircleShape,
                        color = MapBlack,
                        modifier = Modifier.size(44.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(
                                text = friend.friendName.take(1).uppercase(),
                                style = MaterialTheme.typography.titleMedium,
                                color = MapWhite,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = friend.friendName,
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "Code: ${MapRepository.formatCodeForDisplay(friend.shareCode)}",
                        fontFamily = MonoFontFamily,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = badgeBg
                ) {
                    Text(
                        text = badgeLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = badgeFg,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }

            if (liveStatus.state == FriendShareState.ACTIVE && session != null) {
                val updatedDate = session.lastLocationAt?.toDate()
                Text(
                    text = if (updatedDate != null) {
                        "Last updated: ${formatter.format(updatedDate)}"
                    } else {
                        "Live location active"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else if (liveStatus.state == FriendShareState.EXPIRED_OR_REVOKED) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Rounded.LocationOff,
                        contentDescription = null,
                        tint = MapDangerRed,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "Sharing permission revoked or expired. Location hidden.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MapDangerRed
                    )
                }
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedButton(
                    onClick = onViewOnMap,
                    enabled = liveStatus.state == FriendShareState.ACTIVE,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("view_friend_map_${friend.friendUid}")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Map,
                        contentDescription = stringResource(R.string.cd_view_friend_map),
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("View on Map")
                }
                IconButton(
                    onClick = onRemove,
                    modifier = Modifier.testTag("remove_friend_${friend.friendUid}")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.DeleteOutline,
                        contentDescription = stringResource(R.string.cd_remove_friend),
                        tint = MaterialTheme.colorScheme.error
                    )
                }
            }
        }
    }
}
