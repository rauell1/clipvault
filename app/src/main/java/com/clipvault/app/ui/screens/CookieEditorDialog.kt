package com.clipvault.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.clipvault.app.ui.components.rippleClickable
import com.clipvault.app.ui.theme.ClipVaultColors

/**
 * Paste box for a Netscape cookies.txt export.
 *
 * ClipVault never touches a browser profile directly (that would need root or
 * unsafe storage access); the user exports the file once and pastes it here.
 */
@Composable
fun CookieEditorDialog(
    value: String,
    onValueChange: (String) -> Unit,
    onSave: () -> Unit,
    onClear: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = ClipVaultColors.Surface,
        shape = RoundedCornerShape(26.dp),
        title = {
            Text(
                text = "Import cookies",
                style = MaterialTheme.typography.headlineMedium,
                color = ClipVaultColors.TextPrimary,
            )
        },
        text = {
            Column {
                Text(
                    text = "Some platforms only serve media to signed-in viewers. Export cookies.txt " +
                        "from your browser in Netscape format and paste it below. The file is stored in " +
                        "ClipVault's private storage and only sent to the source site by yt-dlp.",
                    style = MaterialTheme.typography.bodySmall,
                    color = ClipVaultColors.TextSecondary,
                )
                Spacer(Modifier.height(12.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 140.dp, max = 220.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(ClipVaultColors.Background)
                        .padding(12.dp),
                ) {
                    BasicTextField(
                        value = value,
                        onValueChange = onValueChange,
                        modifier = Modifier
                            .fillMaxWidth()
                            .verticalScroll(rememberScrollState()),
                        textStyle = TextStyle(
                            color = ClipVaultColors.TextPrimary,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 11.sp,
                            lineHeight = 16.sp,
                        ),
                        cursorBrush = SolidColor(ClipVaultColors.Primary),
                        decorationBox = { inner ->
                            Box {
                                if (value.isEmpty()) {
                                    Text(
                                        text = "# Netscape HTTP Cookie File\n.youtube.com\tTRUE\t/\tTRUE\t0\tCOOKIE\tVALUE",
                                        style = TextStyle(
                                            color = ClipVaultColors.TextTertiary,
                                            fontFamily = FontFamily.Monospace,
                                            fontSize = 11.sp,
                                            lineHeight = 16.sp,
                                        ),
                                    )
                                }
                                inner()
                            }
                        },
                    )
                }
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        text = "Clear stored cookies",
                        style = MaterialTheme.typography.labelSmall,
                        color = ClipVaultColors.Error,
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .rippleClickable(onClear)
                            .padding(vertical = 4.dp),
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onSave) {
                Text("Save", color = ClipVaultColors.Primary)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = ClipVaultColors.TextTertiary)
            }
        },
    )
}
