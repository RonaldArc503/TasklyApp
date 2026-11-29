package com.ronaldcolocho.taskly.ui.screen.profile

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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.ContentPaste
import androidx.compose.material.icons.outlined.MusicNote
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.SmartDisplay
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.ronaldcolocho.taskly.domain.model.UserProfile
import com.ronaldcolocho.taskly.ui.state.ProfileUiState

internal val ProfilePagePadding = 24.dp
internal val ProfileControlShape = RoundedCornerShape(14.dp)

@Composable
fun ProfileScreen(
    viewModel: ProfileViewModel = hiltViewModel(),
    onLogout: () -> Unit,
    onEdit: () -> Unit,
    onNavigateToSaved: () -> Unit,
    onNavigateToConverter: () -> Unit,
    onNavigateToSettings: () -> Unit,
    onNavigateToMusic: () -> Unit,
    onNavigateToClipboard: () -> Unit
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val colors = MaterialTheme.colorScheme
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState())
            .padding(horizontal = ProfilePagePadding, vertical = 12.dp)
    ) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = 48.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Perfil", Modifier.weight(1f), style = MaterialTheme.typography.headlineLarge,
                fontSize = 24.sp, lineHeight = 32.sp, fontWeight = FontWeight.SemiBold)
            IconButton(onClick = { viewModel.logout(onLogout) }) {
                Icon(Icons.AutoMirrored.Filled.Logout, "Cerrar sesión", tint = colors.error)
            }
            IconButton(onClick = onNavigateToSettings) {
                Icon(Icons.Outlined.Settings, "Configuración", tint = colors.onSurfaceVariant)
            }
        }
        when (val state = uiState) {
            is ProfileUiState.Success -> {
                val user = state.user
                Spacer(Modifier.height(16.dp))
                Row(
                    Modifier.fillMaxWidth().clip(ProfileControlShape).clickable(role = Role.Button, onClick = onEdit),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    ProfileAvatar(user, Modifier.size(72.dp))
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                        Text(user.username.ifBlank { user.profileDisplayName() },
                            style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold,
                            maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text("Editar perfil", color = colors.primary, style = MaterialTheme.typography.bodyLarge)
                    }
                }
            }
            else -> ProfileStatus(state, Modifier.fillMaxWidth().heightIn(min = 92.dp))
        }
        Spacer(Modifier.height(36.dp))
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(colors.surface)) {
            FeatureRow(Icons.Outlined.BookmarkBorder, "Mis guardados", "Contenido guardado", onNavigateToSaved)
            FeatureDivider()
            FeatureRow(Icons.Outlined.SmartDisplay, "Conversor YouTube", "Descargar en MP3 o MP4", onNavigateToConverter)
            FeatureDivider()
            FeatureRow(Icons.Outlined.ContentPaste, "Copia y pega", "Textos, códigos y enlaces", onNavigateToClipboard)
            FeatureDivider()
            FeatureRow(Icons.Outlined.MusicNote, "Mis músicas", "Tus canciones y listas", onNavigateToMusic)
        }
    }
}

@Composable
internal fun ProfileStatus(state: ProfileUiState, modifier: Modifier) {
    Box(modifier, contentAlignment = Alignment.Center) {
        when (state) {
            ProfileUiState.Loading -> CircularProgressIndicator()
            is ProfileUiState.Error -> Text(state.message, color = MaterialTheme.colorScheme.error)
            is ProfileUiState.Success -> Unit
        }
    }
}

@Composable
internal fun ProfileAvatar(user: UserProfile, modifier: Modifier) {
    val colors = MaterialTheme.colorScheme
    val name = user.profileDisplayName()
    val words = name.split(' ').filter(String::isNotBlank)
    val initials = if (words.size > 1) "${words.first().first()}${words.last().first()}" else name.take(2)
    Box(modifier.clip(CircleShape).background(colors.secondaryContainer), contentAlignment = Alignment.Center) {
        Text(initials.uppercase(), color = colors.onSecondaryContainer,
            style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Medium)
        if (user.photoURL.isNotBlank()) {
            AsyncImage(user.photoURL, "Foto de perfil", Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        }
    }
}

private fun UserProfile.profileDisplayName() =
    displayName.trim().ifBlank { email.substringBefore('@').ifBlank { "Usuario" } }

@Composable
internal fun ProfileHeader(title: String, icon: ImageVector, closeLabel: String, enabled: Boolean, onBack: () -> Unit) {
    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = onBack, enabled = enabled, modifier = Modifier.size(44.dp)) {
            Icon(icon, closeLabel)
        }
        Text(title, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
internal fun ProfileSaveButton(label: String, busy: Boolean, enabled: Boolean = true, onClick: () -> Unit) {
    Button(
        onClick = onClick,
        enabled = enabled && !busy,
        modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
        shape = ProfileControlShape
    ) {
        if (busy) {
            CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
        } else {
            Text(label, style = MaterialTheme.typography.titleMedium)
        }
    }
}

@Composable
private fun FeatureDivider() {
    HorizontalDivider(Modifier.padding(start = 58.dp, end = 19.dp))
}

@Composable
private fun FeatureRow(icon: ImageVector, title: String, description: String, onClick: () -> Unit) {
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    Row(
        Modifier.fillMaxWidth().heightIn(min = 72.dp).clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 18.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, contentDescription = null, modifier = Modifier.size(24.dp), tint = muted)
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(description, color = muted, style = MaterialTheme.typography.bodyMedium)
        }
        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = muted)
    }
}
