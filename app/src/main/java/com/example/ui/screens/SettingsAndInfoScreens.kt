package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Logout
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.BuildConfig
import com.example.R
import com.example.data.ExpiryOption
import com.example.data.MapMode
import com.example.data.UiState
import com.example.ui.MainViewModel
import com.example.ui.components.MapBrandLogo
import com.example.ui.theme.MapBlue
import com.example.ui.theme.MapDangerRed
import com.example.ui.theme.MapWhite

@Composable
fun SettingsScreen(
    viewModel: MainViewModel,
    authEmail: String?,
    onBack: () -> Unit,
    onLogout: () -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onBack)
    val context = LocalContext.current

    val profileState by viewModel.profileState.collectAsStateWithLifecycle()
    val hasPermission by viewModel.hasLocationPermission.collectAsStateWithLifecycle()
    val mapMode by viewModel.selectedMapMode.collectAsStateWithLifecycle()
    val profile = (profileState as? UiState.Success)?.data

    SecondaryScaffold(
        title = "Settings",
        onBack = onBack,
        modifier = modifier
    ) {
        // Account Section
        SettingsSectionCard(title = "Account") {
            Text(
                text = profile?.displayName ?: "MAP User",
                style = MaterialTheme.typography.titleSmall
            )
            if (!authEmail.isNullOrBlank()) {
                Text(
                    text = authEmail,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "Signed in with Google Sign-In via Firebase Authentication. To switch to Phone Number OTP or add a companion web app hosted on Firebase Hosting, enable Phone Auth and Hosting in the Firebase Console.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        // Location Permissions
        SettingsSectionCard(title = "Location Permissions") {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (hasPermission) "Foreground Location Allowed" else "Permission Not Granted",
                        style = MaterialTheme.typography.titleSmall
                    )
                    Text(
                        text = "MAP only accesses GPS while open in the foreground.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
            OutlinedButton(
                onClick = {
                    val intent = Intent(
                        Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                        Uri.fromParts("package", context.packageName, null)
                    )
                    context.startActivity(intent)
                },
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(
                    imageVector = Icons.Rounded.OpenInNew,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text("Open App Permissions")
            }
        }

        // Privacy & Sharing Preferences
        SettingsSectionCard(title = "Privacy & Sharing") {
            ToggleSettingRow(
                title = "Share GPS Accuracy",
                subtitle = "Show accuracy radius circle to authorized friends.",
                checked = profile?.shareAccuracy ?: true,
                onCheckedChange = viewModel::updateShareAccuracy
            )
            HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
            ToggleSettingRow(
                title = "Opt-in Location History",
                subtitle = "Allow saving locations when you explicitly tap Save.",
                checked = profile?.historyEnabled ?: false,
                onCheckedChange = viewModel::updateHistoryEnabled
            )
            HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
            ToggleSettingRow(
                title = "In-App Notifications",
                subtitle = "Show alerts for sharing status and friend updates.",
                checked = profile?.notificationsEnabled ?: true,
                onCheckedChange = viewModel::updateNotificationsEnabled
            )
            HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
            Text(
                text = "Default Sharing Expiry",
                style = MaterialTheme.typography.titleSmall
            )
            Spacer(modifier = Modifier.height(6.dp))
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                val activeExpiry = ExpiryOption.fromMinutesSafe(profile?.defaultExpiryMinutes ?: 60L)
                ExpiryOption.entries.forEach { opt ->
                    val isSelected = opt == activeExpiry
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = if (isSelected) MapBlue else MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier
                            .weight(1f)
                            .clickable { viewModel.updateDefaultExpiry(opt) }
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier.padding(vertical = 9.dp)
                        ) {
                            Text(
                                text = opt.label,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (isSelected) MapWhite else MaterialTheme.colorScheme.onSurface,
                                maxLines = 1
                            )
                        }
                    }
                }
            }
        }

        // Default Map Layer
        SettingsSectionCard(title = "Map Preferences") {
            MapMode.entries.forEachIndexed { idx, mode ->
                val isSelected = mode == mapMode
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { viewModel.selectMapMode(mode, persistAsDefault = true) }
                        .padding(vertical = 8.dp)
                ) {
                    Icon(
                        imageVector = layerIcon(mode),
                        contentDescription = null,
                        tint = if (isSelected) MapBlue else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(text = mode.displayName, style = MaterialTheme.typography.titleSmall)
                        Text(
                            text = mode.providerLabel,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (isSelected) {
                        Icon(
                            imageVector = Icons.Rounded.Check,
                            contentDescription = "Selected",
                            tint = MapBlue
                        )
                    }
                }
                if (idx < MapMode.entries.lastIndex) {
                    HorizontalDivider()
                }
            }
        }

        Button(
            onClick = onLogout,
            colors = ButtonDefaults.buttonColors(
                containerColor = MaterialTheme.colorScheme.errorContainer,
                contentColor = MapDangerRed
            ),
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier
                .fillMaxWidth()
                .height(50.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.Logout,
                contentDescription = null,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(stringResource(R.string.action_logout))
        }
    }
}

@Composable
fun HelpScreen(onBack: () -> Unit, modifier: Modifier = Modifier) {
    BackHandler(onBack = onBack)
    SecondaryScaffold(title = "Help & Support", onBack = onBack, modifier = modifier) {
        SettingsSectionCard(title = "How live sharing works") {
            Text(
                text = "1. Open the Sharing tab and choose an expiry duration (15 min, 1 hour, 4 hours, or 24 hours).\n" +
                    "2. Tap Start Sharing to generate a unique 8-character code and share link.\n" +
                    "3. Share the code via WhatsApp or any messaging app.\n" +
                    "4. Friends add your code in the Friends tab to view your live location until expiry or until you tap Stop & Revoke.",
                style = MaterialTheme.typography.bodyMedium
            )
        }
        SettingsSectionCard(title = "Map providers & availability") {
            Text(
                text = "MAP uses OpenStreetMap for the default layer, Esri World Imagery for Satellite, OpenTopoMap for Terrain, CARTO Dark Matter for Dark, and CyclOSM for Cycling. If a tile provider fails to respond, an honest warning appears with a Retry button.",
                style = MaterialTheme.typography.bodyMedium
            )
        }
        SettingsSectionCard(title = "Troubleshooting GPS") {
            Text(
                text = "Ensure device Location Services are turned on and MAP has foreground location permission. Indoor environments may reduce accuracy or delay the first GPS fix.",
                style = MaterialTheme.typography.bodyMedium
            )
        }
    }
}

@Composable
fun AboutScreen(onBack: () -> Unit, modifier: Modifier = Modifier) {
    BackHandler(onBack = onBack)
    SecondaryScaffold(title = "About MAP", onBack = onBack, modifier = modifier) {
        Surface(
            shape = MaterialTheme.shapes.large,
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.padding(28.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                MapBrandLogo(size = 68.dp)
                Text(
                    text = "MAP",
                    style = MaterialTheme.typography.displaySmall,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "Explore. Track. Connect.",
                    style = MaterialTheme.typography.labelLarge,
                    color = MapBlue
                )
                Text(
                    text = "Version ${BuildConfig.VERSION_NAME}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        SettingsSectionCard(title = "Architecture & Security") {
            Row(verticalAlignment = Alignment.Top) {
                Icon(
                    imageVector = Icons.Rounded.Info,
                    contentDescription = null,
                    tint = MapBlue,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(10.dp))
                Text(
                    text = "Built with Jetpack Compose, Leaflet.js interactive mapping, OpenStreetMap Nominatim search, Fused Location Provider GPS, Firebase Authentication, and Cloud Firestore with owner-only security rules.",
                    style = MaterialTheme.typography.bodyMedium
                )
            }
        }
    }
}

@Composable
fun PrivacyPolicyScreen(onBack: () -> Unit, modifier: Modifier = Modifier) {
    BackHandler(onBack = onBack)
    SecondaryScaffold(title = "Privacy Policy", onBack = onBack, modifier = modifier) {
        SettingsSectionCard(title = "Voluntary Location Sharing") {
            Row(verticalAlignment = Alignment.Top) {
                Icon(
                    imageVector = Icons.Rounded.Security,
                    contentDescription = null,
                    tint = MapBlue,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(10.dp))
                Text(
                    text = "Your location is private by default. Live coordinates are only published to Firestore while you explicitly start a sharing session. Revoking a code or reaching its expiry immediately blocks further reads at the database rule level.",
                    style = MaterialTheme.typography.bodyMedium
                )
            }
        }
        SettingsSectionCard(title = "Opt-In History & Deletion") {
            Text(
                text = "Location History is turned off by default and never records in the background. When enabled, records are saved only when you choose to save them, and you can delete individual records or clear all history anytime.",
                style = MaterialTheme.typography.bodyMedium
            )
        }
        SettingsSectionCard(title = "Account Data & Security Limits") {
            Text(
                text = "Profile fields, friends, and saved history are isolated to your signed-in account UID. Share codes use 8 random characters with expiry and revocation to reduce guessing risk. While strong protections are applied, no networked system can be guaranteed 100% immune to compromise.",
                style = MaterialTheme.typography.bodyMedium
            )
        }
    }
}

@Composable
private fun SecondaryScaffold(
    title: String,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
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
                .padding(horizontal = 20.dp, vertical = 8.dp)
                .widthIn(max = 640.dp)
                .align(Alignment.TopCenter),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = stringResource(R.string.cd_back)
                    )
                }
                Text(
                    text = title,
                    style = MaterialTheme.typography.headlineMedium
                )
            }
            content()
            Spacer(modifier = Modifier.height(24.dp))
        }
    }
}

@Composable
private fun SettingsSectionCard(
    title: String,
    content: @Composable () -> Unit
) {
    Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(
                text = title.uppercase(),
                style = MaterialTheme.typography.labelSmall,
                color = MapBlue,
                fontWeight = FontWeight.Bold
            )
            Spacer(modifier = Modifier.height(2.dp))
            content()
        }
    }
}

@Composable
private fun ToggleSettingRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(text = title, style = MaterialTheme.typography.titleSmall)
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Spacer(modifier = Modifier.width(8.dp))
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
