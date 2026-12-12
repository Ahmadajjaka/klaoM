package com.example.designsystem

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf

@Immutable
data class AppStrings(
    val isArabic: Boolean,
) {
    fun tr(ar: String, en: String): String = if (isArabic) ar else en
}

val LocalAppStrings = staticCompositionLocalOf { AppStrings(isArabic = true) }

@Composable
fun ProvideAppStrings(isArabic: Boolean, content: @Composable () -> Unit) {
    CompositionLocalProvider(LocalAppStrings provides AppStrings(isArabic), content = content)
}

@Composable
fun tr(ar: String, en: String): String = LocalAppStrings.current.tr(ar, en)
