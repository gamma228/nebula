package app.nebula.vpn.core.proxy

import app.nebula.vpn.core.model.ProtocolType
import app.nebula.vpn.core.model.ProxyProfile

enum class ValidationErrorCode {
    NULL_PROFILE,
    DEMO_PROFILE,
    STUB_PROFILE,
    INVALID_HOST,
    INVALID_PORT,
    MISSING_SECRET,
    INVALID_SECRET_FORMAT
}

sealed interface ProfileValidationResult {
    data object Valid : ProfileValidationResult
    data class Invalid(
        val code: ValidationErrorCode,
        val reason: String
    ) : ProfileValidationResult
}

/**
 * Validates a [ProxyProfile] before saving, pinging, or starting a VPN tunnel so that
 * broken/stub/demo/invalid profiles fail immediately with an explicit actionable error
 * instead of silently bringing up a dead TUN interface.
 */
object ProxyProfileValidator {

    fun validate(profile: ProxyProfile?, allowDemo: Boolean = false): ProfileValidationResult {
        if (profile == null) {
            return ProfileValidationResult.Invalid(
                code = ValidationErrorCode.NULL_PROFILE,
                reason = "No server selected"
            )
        }

        val isDemo = profile.id.startsWith("demo-", ignoreCase = true) ||
            profile.subscriptionId?.startsWith("demo-", ignoreCase = true) == true
        if (!allowDemo && isDemo) {
            return ProfileValidationResult.Invalid(
                code = ValidationErrorCode.DEMO_PROFILE,
                reason = "Demo profile cannot establish a real VPN tunnel"
            )
        }

        if (profile.isStub) {
            return ProfileValidationResult.Invalid(
                code = ValidationErrorCode.STUB_PROFILE,
                reason = "Server '${profile.name}' is an informational placeholder, not a proxy node"
            )
        }

        if (!AddressValidator.isValidServerHost(profile.server)) {
            return ProfileValidationResult.Invalid(
                code = ValidationErrorCode.INVALID_HOST,
                reason = "Invalid server host: ${AddressValidator.maskHost(profile.server)}"
            )
        }

        if (!AddressValidator.isValidServerPort(profile.port)) {
            return ProfileValidationResult.Invalid(
                code = ValidationErrorCode.INVALID_PORT,
                reason = "Invalid server port: ${profile.port}"
            )
        }

        val secret = profile.authSecret.trim()
        val authOptional = profile.protocol == ProtocolType.SOCKS || profile.protocol == ProtocolType.HTTP

        if (!authOptional && secret.isEmpty()) {
            return ProfileValidationResult.Invalid(
                code = ValidationErrorCode.MISSING_SECRET,
                reason = "Missing credentials for ${profile.protocol.name} server"
            )
        }

        if (secret.any { it == '\n' || it == '\r' || it.isISOControl() }) {
            return ProfileValidationResult.Invalid(
                code = ValidationErrorCode.INVALID_SECRET_FORMAT,
                reason = "Malformed credentials for ${profile.protocol.name} server"
            )
        }

        when (profile.protocol) {
            ProtocolType.TUIC -> {
                val uuidPart = secret.substringBefore(':').trim()
                if (uuidPart.isEmpty()) {
                    return ProfileValidationResult.Invalid(
                        code = ValidationErrorCode.INVALID_SECRET_FORMAT,
                        reason = "Missing TUIC UUID"
                    )
                }
            }
            ProtocolType.WIREGUARD -> {
                if (profile.wireGuard.peerPublicKey.isBlank()) {
                    return ProfileValidationResult.Invalid(
                        code = ValidationErrorCode.MISSING_SECRET,
                        reason = "Missing WireGuard peer public key"
                    )
                }
                if (profile.wireGuard.localAddresses.isEmpty()) {
                    return ProfileValidationResult.Invalid(
                        code = ValidationErrorCode.INVALID_SECRET_FORMAT,
                        reason = "Missing WireGuard local interface address"
                    )
                }
            }
            else -> {}
        }

        return ProfileValidationResult.Valid
    }
}
