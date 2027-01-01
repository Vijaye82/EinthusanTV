package tv.einthusan.app.account

/**
 * Authentication state exposed to the UI. Never store a raw password in preferences or logs.
 */
data class AccountPayment(
    val status: String = "",
    val date: String = "",
    val amount: String = "",
    val purchaserId: String = "",
    val subscription: String = "",
    val expiry: String = "",
    val isActive: Boolean = false
)

data class AccountProfile(
    val email: String? = null,
    val active: String? = null,
    val activeRelative: String? = null,
    val registrationRelative: String? = null,
    val activeAtEpochMs: Long? = null,
    val location: String? = null,
    val ipAddress: String? = null,
    val registration: String? = null,
    val registrationAtEpochMs: Long? = null,
    val isPremiumMember: Boolean = false,
    val paymentHeaders: List<String> = emptyList(),
    val payments: List<AccountPayment> = emptyList()
)

sealed interface AccountState {
    data object SignedOut : AccountState
    data object SigningIn : AccountState
    data class SignedIn(
        val displayName: String? = null,
        val expiresAtEpochMs: Long? = null,
        val membershipExpiresAtEpochMs: Long? = null,
        val membershipSubscriptionLabel: String? = null,
        val membershipExpiryLabel: String? = null,
        val registrationLabel: String? = null,
        val profile: AccountProfile = AccountProfile()
    ) : AccountState
    data class Error(val message: String, val sessionRejected: Boolean = false) : AccountState
}

data class SignInRequest(val usernameOrEmail: String, val password: CharArray, val rememberMe: Boolean = false)

/**
 * Adapter for Einthusan's explicitly approved sign-in/session API.
 * Implementations must use the approved flow, handle session expiry and clear secrets promptly.
 */
interface AccountRepository {
    suspend fun cachedState(): AccountState
    suspend fun currentState(): AccountState
    suspend fun signIn(request: SignInRequest): AccountState
    suspend fun signOut()
}
