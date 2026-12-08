package com.gopinath.friendtrap.data

import com.gopinath.friendtrap.domain.model.Plan
import com.gopinath.friendtrap.domain.model.UserProfile
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.*
import javax.inject.Inject
import javax.inject.Singleton

data class Session(val user: AuthUser?, val profile: UserProfile?, val loaded: Boolean) {
    val uid: String? get() = user?.uid
    val isRegistered: Boolean get() = user != null && !user.isAnonymous && profile != null
    val needsProfile: Boolean get() = user != null && !user.isAnonymous && loaded && profile == null
    val isPremium: Boolean get() = profile?.plan == Plan.PREMIUM
    val plan: Plan get() = profile?.plan ?: Plan.FREE
}

/** One shared view of "who is signed in and what does their profile say". */
@Singleton
class SessionRepository @Inject constructor(auth: AuthRepository, users: UserRepository) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    @OptIn(ExperimentalCoroutinesApi::class)
    val session: StateFlow<Session> = auth.authState
        .flatMapLatest { u ->
            if (u == null || u.isAnonymous) flowOf(Session(u, null, true))
            else users.profile(u.uid).map { Session(u, it, true) }.onStart { emit(Session(u, null, false)) }
        }
        .stateIn(scope, SharingStarted.Eagerly, Session(auth.currentUser, null, false))
}
