package com.example.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.LocationOff
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.ShareLocation
import androidx.compose.material.icons.rounded.StopCircle
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.ExpiryOption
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
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun SharingScreen(
    viewModel: MainViewModel,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val activeSession by viewModel.activeShareSession.collectAsStateWithLifecycle()
    val profileState by viewModel.profileState.collectAsStateWithLifecycle()
    val myLocation by viewModel.myLocation.collectAsStateWithLifecycle()
    val isBusy by viewModel.isBusy.collectAsStateWithLifecycle()

    val profile = (profileState as? UiState.Success)?.data
    var selectedExpiry by remember(profile?.defaultExpiryMinutes) {
        mutableStateOf(ExpiryOption.fromMinutesSafe(profile?.defaultExpiryMinutes ?: 60L))
    }

    val isSharing = activeSession != null
    val timeFormatter = remember { SimpleDateFormat("hh:mm a, dd MMM", Locale.getDefault()) }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 16.dp)
                .widthIn(max = 640.dp)
                .align(Alignment.TopCenter),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Column {
                Text(
                    text = "Live Sharing",
                    style = MaterialTheme.typography.headlineLarge,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Text(
                    text = "Share your GPS position voluntarily with temporary codes.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            // Status Hero Card
            Surface(
                shape = MaterialTheme.shapes.large,
                color = if (isSharing) MapLiveGreenContainer else MaterialTheme.colorScheme.surface,
                border = BorderStroke(
                    1.dp,
                    if (isSharing) MapLiveGreen.copy(alpha = 0.45f)
                    else MaterialTheme.colorScheme.outlineVariant
                ),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Surface(
                            shape = CircleShape,
                            color = if (isSharing) MapLiveGreen else MaterialTheme.colorScheme.surfaceVariant,
                            modifier = Modifier.size(48.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = if (isSharing) Icons.Rounded.ShareLocation else Icons.Rounded.LocationOff,
                                    contentDescription = null,
                                    tint = if (isSharing) MapWhite else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(24.dp)
                                )
                            }
                        }
                        Spacer(modifier = Modifier.width(14.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (isSharing) "Sharing Active" else "Not Sharing",
                                style = MaterialTheme.typography.titleLarge,
                                color = if (isSharing) MapLiveGreen else MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = if (isSharing) {
                                    "Expires ${timeFormatter.format(Date(activeSession!!.expiresAtEpochMs))}"
                                } else {
                                    "Your location is completely private right now."
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    if (isSharing) {
                        val lastUpdate = activeSession?.lastLocationAt?.toDate()
                            ?: myLocation?.let { Date(it.timestampMs) }
                        Text(
                            text = if (lastUpdate != null) {
                                "Last update: ${timeFormatter.format(lastUpdate)}"
                            } else {
                                "Waiting for GPS fix to publish coordinates…"
                            },
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }

                    if (!isSharing) {
                        Button(
                            onClick = { viewModel.startSharing(selectedExpiry) },
                            enabled = !isBusy,
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = MapBlue),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(52.dp)
                                .testTag("start_sharing_button")
                        ) {
                            if (isBusy) {
                                CircularProgressIndicator(
                                    color = MapWhite,
                                    strokeWidth = 2.dp,
                                    modifier = Modifier.size(20.dp)
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Rounded.ShareLocation,
                                    contentDescription = null,
                                    modifier = Modifier.size(20.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Start Sharing", style = MaterialTheme.typography.labelLarge)
                            }
                        }
                    } else {
                        Button(
                            onClick = { viewModel.stopSharing() },
                            enabled = !isBusy,
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = MapDangerRed),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(52.dp)
                                .testTag("stop_sharing_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.StopCircle,
                                contentDescription = null,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Stop & Revoke Immediately", style = MaterialTheme.typography.labelLarge)
                        }
                    }
                }
            }

            // Expiry selector
            Surface(
                shape = MaterialTheme.shapes.large,
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Rounded.Schedule,
                            contentDescription = null,
                            tint = MapBlue,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Sharing Expiry",
                            style = MaterialTheme.typography.titleSmall
                        )
                    }
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        ExpiryOption.entries.forEach { option ->
                            val selected = option == selectedExpiry
                            FilterChip(
                                selected = selected,
                                onClick = {
                                    selectedExpiry = option
                                    if (isSharing) {
                                        viewModel.updateActiveExpiry(option)
                                    } else {
                                        viewModel.updateDefaultExpiry(option)
                                    }
                                },
                                label = {
                                    Text(
                                        text = option.label,
                                        style = MaterialTheme.typography.labelMedium,
                                        maxLines = 1
                                    )
                                },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = MapBlue,
                                    selectedLabelColor = MapWhite
                                ),
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }

            // Active Share Code & Share Link cards
            AnimatedVisibility(visible = activeSession != null) {
                val session = activeSession ?: return@AnimatedVisibility
                val formattedCode = MapRepository.formatCodeForDisplay(session.code)
                val shareLink = MapRepository.buildShareLink(session.code)
                val shareMessage =
                    "Track my live location on MAP using code $formattedCode (expires ${timeFormatter.format(Date(session.expiresAtEpochMs))}): $shareLink"

                Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    // Share Code Card
                    Surface(
                        shape = MaterialTheme.shapes.large,
                        color = MapBlack,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(20.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Text(
                                text = "TEMPORARY SHARE CODE",
                                style = MaterialTheme.typography.labelSmall,
                                color = MapWhite.copy(alpha = 0.7f)
                            )
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = formattedCode,
                                    fontFamily = MonoFontFamily,
                                    style = MaterialTheme.typography.headlineLarge,
                                    color = MapWhite,
                                    fontWeight = FontWeight.Bold
                                )
                                IconButton(
                                    onClick = {
                                        copyToClipboard(context, "MAP Share Code", session.code)
                                        viewModel.emitMessage("Share code copied.")
                                    },
                                    modifier = Modifier.testTag("copy_share_code_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.ContentCopy,
                                        contentDescription = stringResource(R.string.cd_copy_code),
                                        tint = MapWhite
                                    )
                                }
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                OutlinedButton(
                                    onClick = {
                                        viewModel.startSharing(selectedExpiry, replaceExisting = true)
                                    },
                                    border = BorderStroke(1.dp, MapWhite.copy(alpha = 0.35f)),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Refresh,
                                        contentDescription = null,
                                        tint = MapWhite,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("New Code", color = MapWhite)
                                }
                                Button(
                                    onClick = {
                                        copyToClipboard(context, "MAP Share Code", session.code)
                                        viewModel.emitMessage("Share code copied.")
                                    },
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = MapBlue,
                                        contentColor = MapWhite
                                    ),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text("Copy Code")
                                }
                            }
                        }
                    }

                    // Share Link & WhatsApp Card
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
                                    imageVector = Icons.Rounded.Link,
                                    contentDescription = null,
                                    tint = MapBlue,
                                    modifier = Modifier.size(20.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Secure Share Link", style = MaterialTheme.typography.titleSmall)
                            }
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        copyToClipboard(context, "MAP Share Link", shareLink)
                                        viewModel.emitMessage("Share link copied.")
                                    }
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                                ) {
                                    Text(
                                        text = shareLink,
                                        fontFamily = MonoFontFamily,
                                        style = MaterialTheme.typography.bodySmall,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Icon(
                                        imageVector = Icons.Rounded.ContentCopy,
                                        contentDescription = stringResource(R.string.cd_copy_link),
                                        tint = MapBlue,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                Button(
                                    onClick = { shareViaWhatsApp(context, shareMessage) },
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = MapLiveGreen,
                                        contentColor = MapWhite
                                    ),
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("share_whatsapp_button")
                                ) {
                                    Text("WhatsApp", maxLines = 1)
                                }
                                OutlinedButton(
                                    onClick = { shareViaSystem(context, shareMessage) },
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("share_link_system_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Share,
                                        contentDescription = stringResource(R.string.cd_share_system),
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Share", maxLines = 1)
                                }
                            }
                        }
                    }
                }
            }

            // Accuracy & Foreground Honesty Card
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
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Share GPS Accuracy Radius",
                                style = MaterialTheme.typography.titleSmall
                            )
                            Text(
                                text = "Allow authorized friends to see accuracy circle in meters.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = profile?.shareAccuracy ?: true,
                            onCheckedChange = viewModel::updateShareAccuracy
                        )
                    }
                    Row(
                        verticalAlignment = Alignment.Top,
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(
                                MaterialTheme.colorScheme.surfaceVariant,
                                RoundedCornerShape(12.dp)
                            )
                            .padding(12.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Security,
                            contentDescription = null,
                            tint = MapBlue,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Live GPS updates transmit only while MAP is open in the foreground. Stopping or letting a code expire immediately blocks access on the backend.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.height(12.dp))
        }
    }
}

private fun copyToClipboard(context: Context, label: String, text: String) {
    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
    cm?.setPrimaryClip(ClipData.newPlainText(label, text))
}

private fun shareViaWhatsApp(context: Context, text: String) {
    val waIntent = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        setPackage("com.whatsapp")
        putExtra(Intent.EXTRA_TEXT, text)
    }
    try {
        context.startActivity(waIntent)
    } catch (_: Exception) {
        val fallback = Intent(
            Intent.ACTION_VIEW,
            Uri.parse("https://api.whatsapp.com/send?text=${URLEncoder.encode(text, "UTF-8")}")
        )
        try {
            context.startActivity(fallback)
        } catch (_: Exception) {
            shareViaSystem(context, text)
        }
    }
}

private fun shareViaSystem(context: Context, text: String) {
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_TEXT, text)
    }
    context.startActivity(Intent.createChooser(intent, "Share MAP Live Location"))
}
