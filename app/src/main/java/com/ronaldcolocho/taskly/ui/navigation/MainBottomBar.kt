package com.ronaldcolocho.taskly.ui.navigation

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.FormatListBulleted
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.NotificationsNone
import androidx.compose.material.icons.outlined.PersonOutline
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ronaldcolocho.taskly.ui.screen.home.HomeBadgePink
import com.ronaldcolocho.taskly.ui.screen.home.HomeColors
import com.ronaldcolocho.taskly.ui.screen.home.HomeSelectionGradient
import com.ronaldcolocho.taskly.ui.screen.home.HomeViolet
import com.ronaldcolocho.taskly.ui.theme.ChatFont

private val MainTabs = listOf(
    Triple(Route.Home, "Inicio", Icons.Outlined.Home),
    Triple(Route.Tasks, "Tareas", Icons.AutoMirrored.Outlined.FormatListBulleted),
    Triple(Route.ChatList, "Chat", Icons.Outlined.ChatBubbleOutline),
    Triple(Route.Reminders, "Avisos", Icons.Outlined.NotificationsNone),
    Triple(Route.Profile, "Perfil", Icons.Outlined.PersonOutline)
)

private val TabLabelStyle = TextStyle(
    fontFamily = ChatFont,
    fontSize = 13.sp,
    lineHeight = 16.sp,
    letterSpacing = 0.sp,
    fontWeight = FontWeight.Bold
)

internal fun mainTabFor(destination: String?): Route? =
    MainTabs.firstOrNull { (route) -> route.route == destination }?.first

@Composable
internal fun MainBottomBar(
    selectedRoute: Route,
    colors: HomeColors,
    activeReminders: Int = 0,
    onSelect: (Route) -> Unit
) {
    BoxWithConstraints(
        Modifier.fillMaxWidth().windowInsetsPadding(WindowInsets.navigationBars),
        contentAlignment = Alignment.Center
    ) {
        val compact = maxWidth < 360.dp
        val margin = if (compact) 8.dp else 16.dp
        val inset = if (compact) 6.dp else 10.dp
        val barWidth = (maxWidth - margin * 2).coerceIn(0.dp, 480.dp)
        val innerWidth = (barWidth - inset * 2).coerceAtLeast(0.dp)
        val selectedWidth = (innerWidth * if (compact) 0.34f else 0.30f)
            .coerceAtMost((innerWidth - 48.dp * 4).coerceAtLeast(0.dp))
        val canExpand = selectedWidth >= 48.dp
        val pillWidth = if (canExpand) selectedWidth else innerWidth / MainTabs.size
        val textMeasurer = rememberTextMeasurer()
        val density = LocalDensity.current
        val iconSize = if (compact) 18.dp else 22.dp
        val gap = if (compact) 5.dp else 8.dp
        val pillPadding = if (compact) 4.dp else 8.dp
        val verticalPadding = 6.dp
        val stackGap = 2.dp
        val labelSizes = remember(textMeasurer) {
            MainTabs.map { (_, label) ->
                textMeasurer.measure(AnnotatedString(label), style = TabLabelStyle).size
            }
        }
        val stackLabels = with(density) {
            val horizontalSpace = pillWidth.roundToPx() - iconSize.roundToPx() - gap.roundToPx() -
                2 * pillPadding.roundToPx()
            labelSizes.any { it.width > horizontalSpace }
        }
        val tabHeight = with(density) {
            val labelHeight = labelSizes.maxOf { it.height }
            val iconHeight = iconSize.roundToPx()
            val contentHeight = if (stackLabels) {
                iconHeight + stackGap.roundToPx() + labelHeight
            } else maxOf(iconHeight, labelHeight)
            maxOf(48.dp.roundToPx(), contentHeight + 2 * verticalPadding.roundToPx()).toDp()
        }
        Row(
            Modifier.padding(top = 4.dp, bottom = 10.dp).width(barWidth)
                .shadow(10.dp, CircleShape, clip = false)
                .background(colors.bar, CircleShape).border(1.dp, colors.border, CircleShape)
                .selectableGroup().padding(horizontal = inset, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            MainTabs.forEach { (route, label, icon) ->
                val selected = route == selectedRoute
                val hasBadge = route == Route.Reminders && activeReminders > 0
                val description = when {
                    !hasBadge -> label
                    activeReminders == 1 -> "$label, 1 recordatorio activo"
                    else -> "$label, $activeReminders recordatorios activos"
                }
                val tabWidth = if (selected && canExpand) {
                    Modifier.width(selectedWidth)
                } else Modifier.weight(1f)
                val tint = if (selected) Color.White else colors.muted
                Box(
                    tabWidth.height(tabHeight)
                        .semantics { contentDescription = description }
                        .selectable(selected, role = Role.Tab) { onSelect(route) },
                    contentAlignment = Alignment.Center
                ) {
                    val pill = if (selected) {
                        Modifier.shadow(11.dp, CircleShape, clip = false, ambientColor = HomeViolet, spotColor = HomeViolet)
                            .background(HomeSelectionGradient, CircleShape)
                    } else Modifier
                    val tabContent: @Composable () -> Unit = {
                        Icon(icon, contentDescription = null, modifier = Modifier.size(iconSize), tint = tint)
                        if (selected) {
                            Text(
                                label,
                                modifier = Modifier.clearAndSetSemantics {},
                                color = tint,
                                style = TabLabelStyle,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    val contentModifier = Modifier.fillMaxSize().then(pill)
                        .padding(horizontal = if (selected) pillPadding else 0.dp, vertical = verticalPadding)
                    if (selected && stackLabels) {
                        Column(
                            contentModifier,
                            verticalArrangement = Arrangement.spacedBy(stackGap, Alignment.CenterVertically),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) { tabContent() }
                    } else {
                        Row(
                            contentModifier,
                            horizontalArrangement = Arrangement.spacedBy(gap, Alignment.CenterHorizontally),
                            verticalAlignment = Alignment.CenterVertically
                        ) { tabContent() }
                    }
                    if (hasBadge) {
                        val badgePosition = if (selected) {
                            Modifier.align(Alignment.TopEnd)
                                .offset(x = 2.dp, y = if (compact) (-6).dp else 3.dp)
                        } else {
                            Modifier.align(Alignment.Center).offset(x = 9.dp, y = (-9).dp)
                        }
                        Text(
                            if (activeReminders > 99) "99+" else activeReminders.toString(),
                            modifier = badgePosition.clearAndSetSemantics {}
                                .clip(RoundedCornerShape(7.dp)).background(HomeBadgePink)
                                .padding(horizontal = 5.dp, vertical = 2.dp),
                            color = Color(0xFF441825),
                            fontFamily = ChatFont,
                            fontSize = 10.sp,
                            lineHeight = 12.sp,
                            letterSpacing = 0.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }
    }
}
