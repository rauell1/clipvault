package com.clipvault.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.clipvault.app.data.model.ReleaseInfo
import com.clipvault.app.ui.theme.ClipVaultColors

/**
 * Shown when GitHub Releases reports a newer ClipVault. Also hosts the download
 * progress and the "install" affordance.
 */
@Composable
fun UpdateDialog(
    release: ReleaseInfo,
    currentVersion: String,
    downloadPercent: Int?,
    installReady: Boolean,
    failureMessage: String?,
    onDownload: () -> Unit,
    onInstall: () -> Unit,
    onOpenReleasePage: () -> Unit,
    onDismiss: () -> Unit,
) {
    val apkSize = if (release.apkSizeBytes > 0) formatBytes(release.apkSizeBytes) else null
    val assetLabel = listOfNotNull(
        release.apkName,
        apkSize,
    ).joinToString(" · ")

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = ClipVaultColors.Surface,
        tonalElevation = 0.dp,
        shape = RoundedCornerShape(28.dp),
        icon = {
            Icon(
                imageVector = Icons.Rounded.SystemUpdate,
                contentDescription = null,
                tint = ClipVaultColors.Primary,
            )
        },
        title = {
            Column {
                Text(
                    text = "ClipVault ${release.version}",
                    style = MaterialTheme.typography.headlineMedium,
                    color = ClipVaultColors.TextPrimary,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "You are on v$currentVersion",
                    style = MaterialTheme.typography.bodySmall,
                    color = ClipVaultColors.TextTertiary,
                )
            }
        },
        text = {
            Column {
                if (release.notesPreview.isNotBlank()) {
                    Column(
                        modifier = Modifier
                            .heightIn(max = 200.dp)
                            .verticalScroll(rememberScrollState()),
                    ) {
                        Text(
                            text = release.notesPreview,
                            style = MaterialTheme.typography.bodySmall,
                            color = ClipVaultColors.TextSecondary,
                        )
                    }
                }
                if (assetLabel.isNotBlank()) {
                    Spacer(Modifier.height(12.dp))
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .background(ClipVaultColors.SurfaceHigh)
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = assetLabel,
                            style = MaterialTheme.typography.labelSmall,
                            color = ClipVaultColors.TextSecondary,
                        )
                    }
                }
                if (downloadPercent != null) {
                    Spacer(Modifier.height(16.dp))
                    VaultProgressBar(progress = downloadPercent)
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = "Downloading… $downloadPercent%",
                        style = MaterialTheme.typography.labelSmall,
                        color = ClipVaultColors.TextTertiary,
                    )
                }
                if (failureMessage != null) {
                    Spacer(Modifier.height(12.dp))
                    Text(
                        text = failureMessage,
                        style = MaterialTheme.typography.bodySmall,
                        color = ClipVaultColors.Error,
                    )
                }
            }
        },
        confirmButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                TextButton(onClick = onOpenReleasePage) {
                    Text("Release notes", color = ClipVaultColors.TextSecondary)
                }
                Button(
                    onClick = when {
                        installReady -> onInstall
                        downloadPercent != null -> onDownload
                        else -> onDownload
                    },
                    enabled = downloadPercent == null,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = ClipVaultColors.Primary,
                        contentColor = ClipVaultColors.OnPrimary,
                    ),
                    shape = RoundedCornerShape(14.dp),
                ) {
                    Text(
                        text = if (installReady) "Install" else "Update",
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Later", color = ClipVaultColors.TextTertiary)
            }
        },
        modifier = Modifier.fillMaxWidth(),
    )
}

/** Compact in-screen row version of the update notice for the Settings screen. */
@Composable
fun UpdateNoticeRow(
    release: ReleaseInfo,
    currentVersion: String,
    onOpen: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(ClipVaultColors.PrimarySoft)
            .rippleClickable(onOpen)
            .padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = Icons.Rounded.SystemUpdate,
            contentDescription = null,
            tint = ClipVaultColors.Primary,
        )
        Column(modifier = Modifier.padding(start = 12.dp)) {
            Text(
                text = "ClipVault ${release.version} is available",
                style = MaterialTheme.typography.titleSmall,
                color = ClipVaultColors.TextPrimary,
            )
            Text(
                text = "You are on v$currentVersion · tap to update",
                style = MaterialTheme.typography.bodySmall,
                color = ClipVaultColors.TextSecondary,
            )
        }
    }
}
