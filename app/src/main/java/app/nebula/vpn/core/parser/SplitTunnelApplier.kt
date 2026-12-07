package app.nebula.vpn.core.parser

import android.content.pm.PackageManager
import android.net.VpnService
import app.nebula.vpn.core.model.AppRoutingMode

/**
 * Applies split-tunneling package rules to [VpnService.Builder].
 *
 * Rules:
 * - Whitelist mode (FORWARD_APPS): calls ONLY [VpnService.Builder.addAllowedApplication].
 * - Blacklist mode (BYPASS_APPS): calls ONLY [VpnService.Builder.addDisallowedApplication].
 * - Allowed and Disallowed applications MUST NEVER be mixed on the same Builder.
 * - An empty whitelist NEVER tunnels all apps — it safely falls back to only allowing own app package.
 * - [PackageManager.NameNotFoundException] is caught per package and skipped safely.
 */
object SplitTunnelApplier {

    data class ApplyResult(
        val appliedPackages: List<String>,
        val missingPackages: List<String>
    )

    fun apply(
        builder: VpnService.Builder,
        packageManager: PackageManager,
        ownPackageName: String,
        mode: AppRoutingMode,
        targetPackages: Collection<String>,
        knownInstalledPackages: Set<String>? = null,
        protectWearableServices: Boolean = false
    ): ApplyResult {
        val applied = mutableListOf<String>()
        val missing = mutableListOf<String>()

        val companionPackages = listOf(
            "com.google.android.gms",
            "com.samsung.accessory",
            "com.samsung.android.app.watchmanager",
            "com.sec.android.app.shealth",
            "com.android.bluetooth"
        )

        when (mode) {
            AppRoutingMode.GLOBAL -> {
                // Disallow own package to eliminate kernel loopback for app's internal probes/traffic
                if (knownInstalledPackages != null && !knownInstalledPackages.contains(ownPackageName)) {
                    missing.add(ownPackageName)
                } else {
                    try {
                        packageManager.getPackageInfo(ownPackageName, 0)
                        builder.addDisallowedApplication(ownPackageName)
                        applied.add(ownPackageName)
                    } catch (e: PackageManager.NameNotFoundException) {
                        missing.add(ownPackageName)
                    }
                }
            }
            AppRoutingMode.FORWARD_APPS -> {
                // Whitelist: ONLY addAllowedApplication
                val basePackages = if (targetPackages.isEmpty()) {
                    // Safety: empty whitelist falls back to own package, never all apps
                    listOf(ownPackageName)
                } else {
                    targetPackages.toList()
                }

                // If protectWearableServices is true, include wearable companion services so paired smartwatch traffic is not dropped
                val packagesToAllow = if (protectWearableServices) {
                    (basePackages + companionPackages).distinct()
                } else {
                    basePackages
                }

                for (pkg in packagesToAllow) {
                    if (knownInstalledPackages != null) {
                        if (knownInstalledPackages.contains(pkg)) {
                            builder.addAllowedApplication(pkg)
                            applied.add(pkg)
                        } else {
                            missing.add(pkg)
                        }
                    } else {
                        try {
                            packageManager.getPackageInfo(pkg, 0)
                            builder.addAllowedApplication(pkg)
                            applied.add(pkg)
                        } catch (e: PackageManager.NameNotFoundException) {
                            missing.add(pkg)
                        }
                    }
                }
            }
            AppRoutingMode.BYPASS_APPS -> {
                // Blacklist: ONLY addDisallowedApplication (including own package)
                val packagesToDisallow = (targetPackages + ownPackageName).distinct()
                for (pkg in packagesToDisallow) {
                    if (knownInstalledPackages != null) {
                        if (knownInstalledPackages.contains(pkg)) {
                            builder.addDisallowedApplication(pkg)
                            applied.add(pkg)
                        } else {
                            missing.add(pkg)
                        }
                    } else {
                        try {
                            packageManager.getPackageInfo(pkg, 0)
                            builder.addDisallowedApplication(pkg)
                            applied.add(pkg)
                        } catch (e: PackageManager.NameNotFoundException) {
                            missing.add(pkg)
                        }
                    }
                }
            }
        }

        return ApplyResult(appliedPackages = applied, missingPackages = missing)
    }
}
