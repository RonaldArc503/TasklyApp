package com.ronaldcolocho.taskly.ui.screen.music

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ronaldcolocho.taskly.domain.model.MusicRelease
import com.ronaldcolocho.taskly.ui.theme.BricolageGrotesque

@Composable
internal fun MusicNewReleases(
    result: Result<List<MusicRelease>>?, colors: MusicHomeColors,
    onRetry: () -> Unit, onRelease: (MusicRelease) -> Unit
) {
    Column {
        MusicHomeHeading("Últimos lanzamientos", colors, "Reintentar".takeIf { result?.isFailure == true }, onRetry)
        val releases = result?.getOrNull().orEmpty()
        when {
            result == null -> MusicCatalogProgress(colors)
            result.isFailure -> MusicCatalogMessage("No se pudieron cargar los lanzamientos.", colors)
            releases.isEmpty() -> MusicCatalogMessage("No hay lanzamientos disponibles en este momento.", colors)
            else -> LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                items(releases, key = MusicRelease::browseId) { release ->
                    MusicCatalogCard(release.title, release.artist, release.thumbnailUrl, colors, "Abrir lanzamiento") {
                        onRelease(release)
                    }
                }
            }
        }
    }
}

@Composable
internal fun MusicCatalogCard(
    title: String, byline: String, thumbnail: String, colors: MusicHomeColors,
    actionLabel: String, onClick: () -> Unit
) {
    Column(
        Modifier.width(128.dp).clip(RoundedCornerShape(12.dp))
            .clickable(role = Role.Button, onClickLabel = actionLabel, onClick = onClick),
        verticalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        MusicHomeCover(thumbnail, colors, size = 128.dp)
        Text(title, color = colors.text, fontFamily = BricolageGrotesque,
            fontWeight = FontWeight.Bold, fontSize = 14.sp, lineHeight = 17.sp,
            maxLines = 2, overflow = TextOverflow.Ellipsis)
        if (byline.isNotBlank()) Text(byline, color = colors.secondary,
            fontFamily = BricolageGrotesque, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
internal fun MusicCatalogProgress(colors: MusicHomeColors) {
    LinearProgressIndicator(Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 10.dp),
        color = colors.accent, trackColor = colors.accent.copy(alpha = 0.15f))
}

@Composable
internal fun MusicCatalogMessage(message: String, colors: MusicHomeColors) {
    Text(message, Modifier.padding(horizontal = 18.dp, vertical = 4.dp), color = colors.secondary,
        fontFamily = BricolageGrotesque, fontSize = 14.sp)
}
