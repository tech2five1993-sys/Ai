package com.example.ui.screens

import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.UserGender
import com.example.ui.components.GlowStatusChip
import com.example.ui.components.YasminGlowCard
import com.example.ui.theme.ElectricViolet
import com.example.ui.theme.EmeraldOnline
import com.example.ui.theme.MistLavender
import com.example.ui.theme.NeumorphicOnAccentWhite
import com.example.ui.theme.StarlightWhite
import com.example.viewmodel.YasminViewModel

/**
 * Dedicated Personal Folder storing Name, Gender (Male/Female/Other), Mobile Number,
 * Music Link, YouTube Link, Instagram, Facebook, X/Twitter, Telegram & Personal Notes.
 * Permanently persisted in DataStore and shared with YASMIN's AI Brain.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PersonalProfileSubPanel(viewModel: YasminViewModel) {
    val context = LocalContext.current
    val settings by viewModel.settings.collectAsStateWithLifecycle()

    var name by remember { mutableStateOf(settings.userName) }
    var gender by remember { mutableStateOf(settings.userGender) }
    var mobile by remember { mutableStateOf(settings.userMobileNumber) }
    var musicLink by remember { mutableStateOf(settings.userMusicLink) }
    var youtubeLink by remember { mutableStateOf(settings.userYouTubeLink) }
    var instagramLink by remember { mutableStateOf(settings.userInstagramLink) }
    var facebookLink by remember { mutableStateOf(settings.userFacebookLink) }
    var twitterLink by remember { mutableStateOf(settings.userTwitterLink) }
    var telegramLink by remember { mutableStateOf(settings.userTelegramLink) }
    var notes by remember { mutableStateOf(settings.userPersonalNotes) }
    var savedFeedback by remember { mutableStateOf(false) }

    LaunchedEffect(
        settings.userName,
        settings.userGender,
        settings.userMobileNumber,
        settings.userMusicLink,
        settings.userYouTubeLink,
        settings.userInstagramLink,
        settings.userFacebookLink,
        settings.userTwitterLink,
        settings.userTelegramLink,
        settings.userPersonalNotes
    ) {
        name = settings.userName
        gender = settings.userGender
        mobile = settings.userMobileNumber
        musicLink = settings.userMusicLink
        youtubeLink = settings.userYouTubeLink
        instagramLink = settings.userInstagramLink
        facebookLink = settings.userFacebookLink
        twitterLink = settings.userTwitterLink
        telegramLink = settings.userTelegramLink
        notes = settings.userPersonalNotes
    }

    fun saveAll() {
        viewModel.updateSettings {
            it.copy(
                userName = name.trim().ifBlank { "Boss" },
                userGender = gender,
                userMobileNumber = mobile.trim(),
                userMusicLink = musicLink.trim(),
                userYouTubeLink = youtubeLink.trim(),
                userInstagramLink = instagramLink.trim(),
                userFacebookLink = facebookLink.trim(),
                userTwitterLink = twitterLink.trim(),
                userTelegramLink = telegramLink.trim(),
                userPersonalNotes = notes.trim()
            )
        }
        savedFeedback = true
        Toast.makeText(context, "Personal Folder permanently saved!", Toast.LENGTH_SHORT).show()
    }

    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        YasminGlowCard(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.Person, contentDescription = null, tint = ElectricViolet)
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = "Personal Identity",
                        style = MaterialTheme.typography.titleMedium,
                        color = StarlightWhite,
                        fontWeight = FontWeight.Bold
                    )
                }
                if (savedFeedback) {
                    GlowStatusChip(text = "Saved", color = EmeraldOnline)
                }
            }
            Spacer(Modifier.height(6.dp))
            Text(
                text = "Aapki sabhi personal details YASMIN yaad rakhegi aur voice command par open bhi karegi.",
                style = MaterialTheme.typography.bodySmall,
                color = MistLavender
            )
            Spacer(Modifier.height(12.dp))

            OutlinedTextField(
                value = name,
                onValueChange = { name = it; savedFeedback = false },
                label = { Text("Aapka Naam (Full Name)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("personal_name_input")
            )
            Spacer(Modifier.height(10.dp))

            Text("Gender (Ladka / Ladki)", style = MaterialTheme.typography.labelMedium, color = MistLavender)
            Spacer(Modifier.height(6.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                UserGender.entries.forEach { g ->
                    FilterChip(
                        selected = gender == g,
                        onClick = { gender = g; savedFeedback = false },
                        label = { Text(g.label) },
                        modifier = Modifier.testTag("personal_gender_${g.name.lowercase()}")
                    )
                }
            }
            Spacer(Modifier.height(10.dp))

            OutlinedTextField(
                value = mobile,
                onValueChange = { mobile = it; savedFeedback = false },
                label = { Text("Mobile Number") },
                leadingIcon = { Icon(Icons.Filled.Phone, contentDescription = null, tint = ElectricViolet) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("personal_mobile_input")
            )
        }

        YasminGlowCard(modifier = Modifier.fillMaxWidth()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Filled.Share, contentDescription = null, tint = ElectricViolet)
                Spacer(Modifier.width(8.dp))
                Text(
                    text = "Music, YouTube & Social Links",
                    style = MaterialTheme.typography.titleMedium,
                    color = StarlightWhite,
                    fontWeight = FontWeight.Bold
                )
            }
            Spacer(Modifier.height(10.dp))

            LinkInputRow(
                value = musicLink,
                onValueChange = { musicLink = it; savedFeedback = false },
                label = "Favorite Music / Playlist Link",
                icon = Icons.Filled.MusicNote,
                onOpen = { viewModel.openExternalUrl(musicLink) },
                tag = "personal_music_input"
            )
            Spacer(Modifier.height(8.dp))
            LinkInputRow(
                value = youtubeLink,
                onValueChange = { youtubeLink = it; savedFeedback = false },
                label = "YouTube Channel / Link",
                icon = Icons.Filled.PlayCircle,
                onOpen = { viewModel.openExternalUrl(youtubeLink) },
                tag = "personal_youtube_input"
            )
            Spacer(Modifier.height(8.dp))
            LinkInputRow(
                value = instagramLink,
                onValueChange = { instagramLink = it; savedFeedback = false },
                label = "Instagram Profile Link",
                onOpen = { viewModel.openExternalUrl(instagramLink) },
                tag = "personal_instagram_input"
            )
            Spacer(Modifier.height(8.dp))
            LinkInputRow(
                value = facebookLink,
                onValueChange = { facebookLink = it; savedFeedback = false },
                label = "Facebook Profile Link",
                onOpen = { viewModel.openExternalUrl(facebookLink) },
                tag = "personal_facebook_input"
            )
            Spacer(Modifier.height(8.dp))
            LinkInputRow(
                value = twitterLink,
                onValueChange = { twitterLink = it; savedFeedback = false },
                label = "X / Twitter Link",
                onOpen = { viewModel.openExternalUrl(twitterLink) },
                tag = "personal_twitter_input"
            )
            Spacer(Modifier.height(8.dp))
            LinkInputRow(
                value = telegramLink,
                onValueChange = { telegramLink = it; savedFeedback = false },
                label = "Telegram Profile / Channel Link",
                onOpen = { viewModel.openExternalUrl(telegramLink) },
                tag = "personal_telegram_input"
            )
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(
                value = notes,
                onValueChange = { notes = it; savedFeedback = false },
                label = { Text("Personal Notes / Bio") },
                minLines = 2,
                maxLines = 4,
                modifier = Modifier.fillMaxWidth().testTag("personal_notes_input")
            )
            Spacer(Modifier.height(14.dp))

            Button(
                onClick = { saveAll() },
                colors = ButtonDefaults.buttonColors(
                    containerColor = ElectricViolet,
                    contentColor = NeumorphicOnAccentWhite
                ),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .testTag("save_personal_profile_btn")
            ) {
                Icon(
                    imageVector = if (savedFeedback) Icons.Filled.Check else Icons.Filled.Save,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(8.dp))
                Text(if (savedFeedback) "Saved Successfully!" else "Save Personal Folder", fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

@Composable
private fun LinkInputRow(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector? = null,
    onOpen: () -> Unit,
    tag: String
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        OutlinedTextField(
            value = value,
            onValueChange = onValueChange,
            label = { Text(label) },
            leadingIcon = icon?.let { { Icon(it, contentDescription = null, tint = ElectricViolet) } },
            singleLine = true,
            modifier = Modifier.weight(1f).testTag(tag)
        )
        if (value.isNotBlank()) {
            Spacer(Modifier.width(6.dp))
            IconButton(onClick = onOpen) {
                Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = "Open $label", tint = ElectricViolet)
            }
        }
    }
}
