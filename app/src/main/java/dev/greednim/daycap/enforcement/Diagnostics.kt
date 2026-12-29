package dev.greednim.daycap.enforcement

import dev.greednim.daycap.domain.model.BlockDecision
import dev.greednim.daycap.domain.model.BlockPresentation
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/** Runtime enforcement state surfaced in-app under Protection / Diagnostics. */
data class DiagnosticsSnapshot(
    val serviceConnected: Boolean = false,
    val profileId: String? = null,
    val rulesCount: Int = 0,
    val lastForegroundPackage: String? = null,
    val lastForegroundAtMs: Long? = null,
    val lastDecision: String? = null,
    val lastDecisionAtMs: Long? = null,
    val blockedPackage: String? = null,
    val presentation: BlockPresentation? = null,
    val degradedReasons: List<String> = emptyList(),
    val nextBoundaryAtMs: Long? = null,
    val activeOverlayPackage: String? = null,
    val activeOverlayStartedAtMs: Long? = null,
    val updatedAtMs: Long = 0L,
)

enum class ProtectionLevel {
    PROTECTED,
    LIMITED,
    OFF,
}

/** Live permissions + runtime state combined for headers, Today and Settings. */
data class ProtectionStatus(
    val permissions: PermissionStatus,
    val runtime: DiagnosticsSnapshot,
    val strictArmed: Boolean = false,
    val strictAutoHome: Boolean = false,
) {
    val blockingActive: Boolean
        get() = permissions.blockingReady && runtime.serviceConnected

    val degraded: Boolean
        get() = runtime.degradedReasons.isNotEmpty()

    /** Strict mode needs overlay permission for BlockActivity unless it auto-returns Home. */
    val requiresOverlayForStrict: Boolean
        get() = strictArmed && !strictAutoHome && !permissions.overlayGranted

    val needsAttention: Boolean
        get() = !blockingActive || degraded || requiresOverlayForStrict

    val level: ProtectionLevel
        get() = when {
            !blockingActive -> ProtectionLevel.OFF
            degraded || requiresOverlayForStrict -> ProtectionLevel.LIMITED
            else -> ProtectionLevel.PROTECTED
        }

    val summary: String
        get() = when {
            !permissions.accessibilityEnabled -> "Accessibility is off"
            !permissions.usageAccessGranted -> "Usage access is off"
            !runtime.serviceConnected -> "Accessibility is not connected"
            runtime.degradedReasons.isNotEmpty() -> "Protection is limited"
            requiresOverlayForStrict -> "Strict mode needs Display over other apps"
            else -> "Protection active"
        }

    val headerLabel: String
        get() = when (level) {
            ProtectionLevel.OFF -> "PROTECTION OFF"
            ProtectionLevel.LIMITED -> "PROTECTION LIMITED"
            ProtectionLevel.PROTECTED ->
                if (strictArmed) "PROTECTED · STRICT" else "PROTECTED · STANDARD"
        }

    val headerActive: Boolean
        get() = level == ProtectionLevel.PROTECTED
}

/**
 * Small process-wide state holder shared by the AccessibilityService and the
 * app UI. All enforcement writes happen on the main thread; StateFlow keeps
 * reads from Compose safe.
 */
class Diagnostics(
    private val permissionChecker: PermissionChecker,
    private val clock: () -> Long = System::currentTimeMillis,
) {
    private val _snapshot = MutableStateFlow(DiagnosticsSnapshot())
    val snapshot: StateFlow<DiagnosticsSnapshot> = _snapshot.asStateFlow()

    fun protectionStatus(): ProtectionStatus =
        ProtectionStatus(permissions = permissionChecker.status(), runtime = _snapshot.value)

    fun serviceConnected(profileId: String) {
        update {
            it.copy(
                serviceConnected = true,
                profileId = profileId,
                blockedPackage = null,
                presentation = null,
                activeOverlayPackage = null,
                activeOverlayStartedAtMs = null,
                nextBoundaryAtMs = null,
                degradedReasons = emptyList(),
            )
        }
    }

    fun serviceDisconnected() {
        update {
            it.copy(
                serviceConnected = false,
                profileId = null,
                blockedPackage = null,
                presentation = null,
                activeOverlayPackage = null,
                activeOverlayStartedAtMs = null,
                nextBoundaryAtMs = null,
            )
        }
    }

    fun rulesCount(count: Int) {
        update { it.copy(rulesCount = count) }
    }

    fun foreground(packageName: String, atMs: Long) {
        update {
            it.copy(
                lastForegroundPackage = packageName,
                lastForegroundAtMs = atMs,
            )
        }
    }

    fun decision(decision: BlockDecision, packageName: String, atMs: Long) {
        update {
            it.copy(
                lastDecision = describeDecision(decision, packageName),
                lastDecisionAtMs = atMs,
            )
        }
    }

    fun blockShown(packageName: String, presentation: BlockPresentation) {
        update {
            it.copy(
                blockedPackage = packageName,
                presentation = presentation,
            )
        }
    }

    fun blockCleared() {
        update {
            it.copy(
                blockedPackage = null,
                presentation = null,
            )
        }
    }

    fun overlayStarted(packageName: String, atMs: Long) {
        update {
            it.copy(
                activeOverlayPackage = packageName,
                activeOverlayStartedAtMs = atMs,
            )
        }
    }

    fun overlayClosed() {
        update {
            it.copy(
                activeOverlayPackage = null,
                activeOverlayStartedAtMs = null,
            )
        }
    }

    fun nextBoundary(atMs: Long?) {
        update { it.copy(nextBoundaryAtMs = atMs) }
    }

    fun addDegraded(reason: String) {
        update {
            if (reason in it.degradedReasons) {
                it
            } else {
                it.copy(degradedReasons = it.degradedReasons + reason)
            }
        }
    }

    fun removeDegraded(reason: String) {
        update {
            if (reason !in it.degradedReasons) {
                it
            } else {
                it.copy(degradedReasons = it.degradedReasons - reason)
            }
        }
    }

    private fun update(transform: (DiagnosticsSnapshot) -> DiagnosticsSnapshot) {
        val now = clock()
        _snapshot.update { current -> transform(current).copy(updatedAtMs = now) }
    }

    private fun describeDecision(decision: BlockDecision, packageName: String): String = when (decision) {
        BlockDecision.Allow -> "Allowed $packageName"
        is BlockDecision.BlockLimit ->
            "Blocked ${decision.packageName}: daily limit ${decision.limitMinutes} min " +
                "(${decision.usageMs / 60_000L} min used)"
        is BlockDecision.BlockSchedule ->
            "Blocked ${decision.packageName}: quiet hours"
    }
}
