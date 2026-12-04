package com.ronaldcolocho.taskly.ui.screen.home

import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color

internal val HomeViolet = Color(0xFF6248EB)
internal val HomeBadgePink = Color(0xFFF5B8CB)
internal val HomeHeroGradient = Brush.linearGradient(
    listOf(Color(0xFF5745E6), Color(0xFF9342AF), Color(0xFFC34183))
)
internal val HomeSelectionGradient = Brush.linearGradient(listOf(HomeViolet, Color(0xFF9846B4)))

internal data class HomeColors(
    val background: Color,
    val topGlow: Color,
    val sideGlow: Color,
    val text: Color,
    val muted: Color,
    val link: Color,
    val pink: Color,
    val mint: Color,
    val bell: Color,
    val cardTop: Color,
    val cardBottom: Color,
    val border: Color,
    val avatar: Color,
    val bar: Color,
    val pinkBadge: Color,
    val pinkText: Color,
    val violetBadge: Color,
    val violetText: Color,
    val mintBadge: Color,
    val mintText: Color
)

internal val DarkHomeColors = HomeColors(
    background = Color(0xFF0A0D1E),
    topGlow = Color(0xFF2E2863),
    sideGlow = Color(0xFF2B2038),
    text = Color(0xFFFCFAFF),
    muted = Color(0xFFABADC5),
    link = Color(0xFFA799FF),
    pink = HomeBadgePink,
    mint = Color(0xFF68E1CC),
    bell = Color(0xFF1D1E30),
    cardTop = Color(0xFF262943),
    cardBottom = Color(0xFF191C30),
    border = Color(0xFF33364E),
    avatar = Color(0xFF393C53),
    bar = Color(0xFF1A1D33),
    pinkBadge = Color(0xFF693B49),
    pinkText = Color(0xFFFED8E3),
    violetBadge = Color(0xFF2D285F),
    violetText = Color(0xFFD0C7FF),
    mintBadge = Color(0xFF153D39),
    mintText = Color(0xFF92EDD9)
)

internal val LightHomeColors = HomeColors(
    background = Color(0xFFF8F6FF),
    topGlow = Color(0xFFE4DBFF),
    sideGlow = Color(0xFFF6DDEF),
    text = Color(0xFF1B1930),
    muted = Color(0xFF5F5D76),
    link = Color(0xFF5840B7),
    pink = Color(0xFFAA3E68),
    mint = Color(0xFF137258),
    bell = Color(0xFFF3E4F3),
    cardTop = Color(0xFFFFFFFF),
    cardBottom = Color(0xFFF4F1FC),
    border = Color(0xFFE1DBEF),
    avatar = Color(0xFFE8E0F5),
    bar = Color(0xFFFDFBFF),
    pinkBadge = Color(0xFFFFDFE8),
    pinkText = Color(0xFF812C48),
    violetBadge = Color(0xFFEAE2FF),
    violetText = Color(0xFF5038A4),
    mintBadge = Color(0xFFD9F3EB),
    mintText = Color(0xFF12644E)
)
