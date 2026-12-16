package com.gopinath.friendtrap.ui.navigation

import kotlinx.serialization.Serializable

@Serializable data object Splash
@Serializable data object Onboarding
@Serializable data class Auth(val reason: String? = null)
@Serializable data object ProfileSetup
@Serializable data object Main

// Tabs (inside Main)
@Serializable data object HomeTab
@Serializable data object ExploreTab
@Serializable data object CreateTab
@Serializable data object LeaderboardTab
@Serializable data object ProfileTab

@Serializable data object Templates
@Serializable data class Editor(val draftId: String? = null, val templateId: String? = null, val copyFromDraftId: String? = null)
@Serializable data class Published(val quizId: String, val slug: String, val accessKey: String? = null)
/** Deep link target: https://<host>/q/<slug>?k=&vs=&ref= */
@Serializable data class Play(val slug: String, val k: String? = null, val vs: String? = null, val ref: String? = null)
@Serializable data class OwnerResults(val quizId: String)
@Serializable data class AttemptDetail(val attemptId: String, val quizId: String)
@Serializable data class Compare(val a: String, val b: String)
@Serializable data object Achievements
@Serializable data object Notifications
@Serializable data object Settings
@Serializable data object EditProfile
@Serializable data object Premium
@Serializable data object PassAndPlay
