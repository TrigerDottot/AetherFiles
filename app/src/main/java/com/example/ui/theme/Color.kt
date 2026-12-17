package com.example.ui.theme

import androidx.compose.ui.graphics.Color

/**
 * Calibrated Expressive Crystal surface, ink, hairline, and caustic tokens across all six
 * light/dark preset palettes (`Expressive Crystal`, `Sage & Charcoal`, `Slate Cobalt`,
 * `Editorial Red`, `Terracotta Peach`, and `System Dynamic` fallback).
 */
// Expressive Crystal (@cristal_expresivo) Core Tokens
val SkyMist = Color(0xFFE8F3F8)           // background
val SkyMistSoft = Color(0xFFF3F9FC)       // luminous mid-gradient mist
val CrystalFrostWhite = Color(0xFFF9FCFE) // elevated crystal sheen
val CrystalMint = Color(0xFFCBEAE2)       // primary pastel surface
val SoftLavender = Color(0xFFE2DCFA)      // secondary pastel surface
val PastelCoral = Color(0xFFF7A894)       // accent pastel highlight

// High-Contrast Interactive Crystal Inks & Glossy Teal CTAs (>= 4.5:1 on SkyMist/CrystalFrostWhite)
val CrystalTeal = Color(0xFF1F5460)
val CrystalTealDeep = Color(0xFF143740)
val CrystalInk = Color(0xFF132025)
val CrystalInkMuted = Color(0xFF3E525A)
val CrystalHairline = Color(0xFFB5CDD6)

// Dark Crystal Counterpart
val DarkCrystalBg = Color(0xFF0B1519)
val DarkCrystalElevated = Color(0xFF122027)
val DarkCrystalCard = Color(0xFF1A2D36)

// Sage & Charcoal Preset Tokens
val SageMist = Color(0xFFECF2EE)
val SageMistSoft = Color(0xFFF5F8F6)
val SageSurface = Color(0xFFF9FCFA)
val SageInk = Color(0xFF13201A)
val SageInkMuted = Color(0xFF40544A)
val SageHairline = Color(0xFFB6C7BD)
val SageDarkBg = Color(0xFF101713)
val SageDarkElevated = Color(0xFF17221C)
val SageDarkCard = Color(0xFF1F2D25)
val SageCausticPrimary = Color(0xFFBDE2CE)
val SageCausticSecondary = Color(0xFFD7DFCC)
val SageCausticTertiary = Color(0xFF9EC5B2)

// Slate Cobalt Preset Tokens
val CobaltMist = Color(0xFFEAEFF5)
val CobaltMistSoft = Color(0xFFF4F7FB)
val CobaltSurface = Color(0xFFFAFBFD)
val CobaltInk = Color(0xFF121E2B)
val CobaltInkMuted = Color(0xFF425264)
val CobaltHairline = Color(0xFFB7C5D6)
val CobaltDarkBg = Color(0xFF0C141F)
val CobaltDarkElevated = Color(0xFF142030)
val CobaltDarkCard = Color(0xFF1B2B3F)
val CobaltCausticPrimary = Color(0xFFB7D5F2)
val CobaltCausticSecondary = Color(0xFFD3D9FA)
val CobaltCausticTertiary = Color(0xFF9CC2DB)

// Editorial Red Preset Tokens
val EditorialAlabaster = Color(0xFFF5F0EE)
val EditorialAlabasterSoft = Color(0xFFFAF7F6)
val EditorialSurface = Color(0xFFFFFDFC)
val EditorialInk = Color(0xFF201517)
val EditorialInkMuted = Color(0xFF5A4548)
val EditorialHairline = Color(0xFFD7C4C6)
val EditorialDarkBg = Color(0xFF161112)
val EditorialDarkElevated = Color(0xFF21191B)
val EditorialDarkCard = Color(0xFF2B2123)
val EditorialCausticPrimary = Color(0xFFF5C2C7)
val EditorialCausticSecondary = Color(0xFFE7D4D8)
val EditorialCausticTertiary = Color(0xFFD6E0DF)

// Terracotta Peach Preset Tokens
val PeachIvory = Color(0xFFFBF2EB)
val PeachIvorySoft = Color(0xFFFEF8F4)
val PeachSurface = Color(0xFFFFFCFA)
val PeachInk = Color(0xFF261812)
val PeachInkMuted = Color(0xFF61483E)
val PeachHairline = Color(0xFFDFC7BA)
val PeachDarkBg = Color(0xFF1A120F)
val PeachDarkElevated = Color(0xFF251A16)
val PeachDarkCard = Color(0xFF30221D)
val PeachCausticPrimary = Color(0xFFF7C6B0)
val PeachCausticSecondary = Color(0xFFFAD9B8)
val PeachCausticTertiary = Color(0xFFE5D2F2)

// Dynamic System Pre-API 31 Fallback Tokens (Distinct from Editorial Red)
val DynamicFallbackMist = Color(0xFFECEFF8)
val DynamicFallbackPrimary = Color(0xFF334E9E)
val DynamicFallbackSecondary = Color(0xFF6B5CA5)
val DynamicFallbackTertiary = Color(0xFFD47A6A)
val DynamicFallbackDarkBg = Color(0xFF0E1220)
val DynamicFallbackDarkElevated = Color(0xFF161D30)
val DynamicFallbackDarkCard = Color(0xFF1F2840)

// Secondary Presets & Legacy Named Palette Compatibility
val Charcoal = Color(0xFF171E19)
val CharcoalElevated = Color(0xFF1E2721)
val CharcoalCard = Color(0xFF253029)
val GrayGreen = Color(0xFFB7C6C2)
val VibrantRed = Color(0xFFCA0013)
val FrostWhite = Color(0xFFF3F6FA)
val FrostSurfaceTint = Color(0xFFE5ECF3)
val PureWhite = Color(0xFFFFFFFF)

val AetherPeach = Color(0xFFE1886A)
val AetherPeachDeep = Color(0xFFB65336)
val AetherIvory = Color(0xFFFDF5EA)
val SagePrimary = Color(0xFF345D4F)
val SageSecondary = Color(0xFF53756A)
val CobaltPrimary = Color(0xFF23414D)
val CobaltSecondary = Color(0xFF3B6A88)

// Semantic & Category Tones (Expressive Crystal chromatic harmony, >= 4.5:1 on light cards)
val StatusSuccess = Color(0xFF226956)
val StatusWarning = Color(0xFFA06311)
val StatusError = Color(0xFFC13B47)

val CatDocuments = Color(0xFF255B69)
val CatImages = Color(0xFFC05140)
val CatVideo = Color(0xFF5E5199)
val CatAudio = Color(0xFF276D5E)
val CatArchives = Color(0xFF9E6418)
val CatVault = Color(0xFF143740)
val CatOther = Color(0xFF4B6068)
