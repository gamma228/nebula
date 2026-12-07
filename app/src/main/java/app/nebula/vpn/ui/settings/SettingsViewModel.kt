package app.nebula.vpn.ui.settings

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.nebula.vpn.core.demo.DemoConnectionPreset
import app.nebula.vpn.core.demo.DemoModeManager
import app.nebula.vpn.core.demo.DemoScenario
import app.nebula.vpn.core.model.AppRoutingMode
import app.nebula.vpn.core.model.Result
import app.nebula.vpn.core.model.ThemeConfig
import app.nebula.vpn.data.repository.ProfileRepository
import app.nebula.vpn.data.repository.RoutingRepository
import app.nebula.vpn.data.repository.SettingsRepository
import app.nebula.vpn.data.repository.ThemeRepository
import app.nebula.vpn.data.repository.VpnRepository
import app.nebula.vpn.vpn.SubscriptionSyncWorker
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val settingsRepository: SettingsRepository,
    private val profileRepository: ProfileRepository,
    private val routingRepository: RoutingRepository,
    private val themeRepository: ThemeRepository,
    private val vpnRepository: VpnRepository,
    private val demoModeManager: DemoModeManager,
    @ApplicationContext private val context: Context
) : ViewModel() {

    val isDemoMode: StateFlow<Boolean> = demoModeManager.isDemoMode
    val demoScenario: StateFlow<DemoScenario> = demoModeManager.scenario
    val demoConnectionPreset: StateFlow<DemoConnectionPreset> = demoModeManager.connectionPreset

    fun toggleDemoMode(): Boolean {
        return if (demoModeManager.isDemoMode.value) {
            demoModeManager.disableDemo()
            false
        } else {
            demoModeManager.enableDemo()
            true
        }
    }

    fun setDemoScenario(scenario: DemoScenario) = demoModeManager.applyScenario(scenario)
    fun setDemoConnectionPreset(preset: DemoConnectionPreset) = demoModeManager.applyConnectionPreset(preset)
    fun exitDemoMode() = demoModeManager.disableDemo()

    val killSwitchEnabled: StateFlow<Boolean> = settingsRepository.killSwitchEnabled.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        false
    )

    val ipv6Enabled: StateFlow<Boolean> = settingsRepository.ipv6Enabled.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        false
    )

    val blockQuic: StateFlow<Boolean> = settingsRepository.blockQuic.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        false
    )

    val protectWearable: StateFlow<Boolean> = settingsRepository.protectWearable.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        true
    )

    val allowBypass: StateFlow<Boolean> = settingsRepository.allowBypass.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        true
    )

    val bindUnderlyingNetworks: StateFlow<Boolean> = settingsRepository.bindUnderlyingNetworks.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        true
    )

    val isMetered: StateFlow<Boolean> = settingsRepository.isMetered.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        false
    )

    val lanSharingEnabled: StateFlow<Boolean> = settingsRepository.lanSharingEnabled.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        false
    )

    val lanSharingPort: StateFlow<Int> = settingsRepository.lanSharingPort.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        2081
    )

    val lanSharingPassword: StateFlow<String> = settingsRepository.lanSharingPassword.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        ""
    )

    val ipv6Mode: StateFlow<String> = settingsRepository.ipv6Mode.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        "OFF"
    )

    val autoSelectMode: StateFlow<String> = settingsRepository.autoSelectMode.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        "SINGLE"
    )

    val tlsFragmentEnabled: StateFlow<Boolean> = settingsRepository.tlsFragmentEnabled.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        true
    )

    val clashApiEnabled: StateFlow<Boolean> = settingsRepository.clashApiEnabled.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        true
    )

    val subscriptionAutoUpdateHours: StateFlow<Int> = settingsRepository.subscriptionAutoUpdateHours.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        12
    )

    val fakeDnsEnabled: StateFlow<Boolean> = settingsRepository.fakeDnsEnabled.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        false
    )

    val bypassLanEnabled: StateFlow<Boolean> = settingsRepository.bypassLan.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        true
    )

    val bootAutostartEnabled: StateFlow<Boolean> = settingsRepository.bootAutostartEnabled.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        false
    )

    val remoteDnsUrl: StateFlow<String> = settingsRepository.remoteDnsUrl.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        "https://dns.google/dns-query"
    )

    val routingMode: StateFlow<AppRoutingMode> = settingsRepository.routingMode.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        AppRoutingMode.GLOBAL
    )

    val activeTheme: StateFlow<ThemeConfig> = themeRepository.activeTheme.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        ThemeRepository.DEFAULT_THEME
    )

    val biometricLockEnabled: StateFlow<Boolean> = settingsRepository.biometricLockEnabled.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        false
    )

    val flagSecureEnabled: StateFlow<Boolean> = settingsRepository.flagSecureEnabled.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        false
    )

    val currentLanguageCode: StateFlow<String> = settingsRepository.languageCode.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        "en"
    )

    val pingMode: StateFlow<String> = settingsRepository.pingMode.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        "TCP"
    )

    fun setPingMode(mode: String) {
        viewModelScope.launch {
            settingsRepository.setPingMode(mode)
        }
    }

    fun setKillSwitch(enabled: Boolean) {
        viewModelScope.launch {
            settingsRepository.setKillSwitchEnabled(enabled)
        }
    }

    fun setIpv6Enabled(enabled: Boolean) {
        viewModelScope.launch {
            settingsRepository.setIpv6Enabled(enabled)
            vpnRepository.reloadIfConnected()
        }
    }

    fun setBlockQuic(enabled: Boolean) {
        viewModelScope.launch {
            settingsRepository.setBlockQuic(enabled)
            vpnRepository.reloadIfConnected()
        }
    }

    fun setFakeDns(enabled: Boolean) {
        viewModelScope.launch {
            settingsRepository.setFakeDnsEnabled(enabled)
            vpnRepository.reloadIfConnected()
        }
    }

    fun setBypassLan(enabled: Boolean) {
        viewModelScope.launch {
            settingsRepository.setBypassLan(enabled)
        }
    }

    fun setBootAutostart(enabled: Boolean) {
        viewModelScope.launch {
            settingsRepository.setBootAutostartEnabled(enabled)
        }
    }

    fun setRemoteDns(url: String) {
        viewModelScope.launch {
            settingsRepository.setRemoteDnsUrl(url)
            vpnRepository.reloadIfConnected()
        }
    }

    fun setBiometricLock(enabled: Boolean) {
        viewModelScope.launch {
            settingsRepository.setBiometricLockEnabled(enabled)
        }
    }

    fun setFlagSecure(enabled: Boolean) {
        viewModelScope.launch {
            settingsRepository.setFlagSecureEnabled(enabled)
        }
    }

    fun changeLanguage(langCode: String) {
        viewModelScope.launch {
            settingsRepository.setLanguageCode(langCode)
        }
    }

    fun setProtectWearable(protect: Boolean) {
        viewModelScope.launch {
            settingsRepository.setProtectWearable(protect)
        }
    }

    fun setAllowBypass(enabled: Boolean) {
        viewModelScope.launch {
            settingsRepository.setAllowBypass(enabled)
        }
    }

    fun setBindUnderlyingNetworks(enabled: Boolean) {
        viewModelScope.launch {
            settingsRepository.setBindUnderlyingNetworks(enabled)
        }
    }

    fun setIsMetered(metered: Boolean) {
        viewModelScope.launch {
            settingsRepository.setIsMetered(metered)
        }
    }

    fun setAutoSelectMode(mode: String) {
        viewModelScope.launch {
            settingsRepository.setAutoSelectMode(mode)
            vpnRepository.reloadIfConnected()
        }
    }

    fun setTlsFragmentEnabled(enabled: Boolean) {
        viewModelScope.launch {
            settingsRepository.setTlsFragmentEnabled(enabled)
            vpnRepository.reloadIfConnected()
        }
    }

    fun setClashApiEnabled(enabled: Boolean) {
        viewModelScope.launch {
            settingsRepository.setClashApiEnabled(enabled)
            vpnRepository.reloadIfConnected()
        }
    }

    fun setSubscriptionAutoUpdateHours(hours: Int) {
        viewModelScope.launch {
            settingsRepository.setSubscriptionAutoUpdateHours(hours)
            SubscriptionSyncWorker.schedule(context, hours)
        }
    }

    fun setLanSharingEnabled(enabled: Boolean) {
        viewModelScope.launch {
            settingsRepository.setLanSharingEnabled(enabled)
        }
    }

    fun setLanSharingPort(port: Int) {
        viewModelScope.launch {
            settingsRepository.setLanSharingPort(port)
        }
    }

    fun resetThemeToDefault() {
        viewModelScope.launch {
            themeRepository.setActiveTheme(ThemeRepository.DEFAULT_THEME)
        }
    }

    fun setLanSharingPassword(password: String) {
        viewModelScope.launch {
            settingsRepository.setLanSharingPassword(password)
        }
    }

    fun setIpv6Mode(mode: String) {
        viewModelScope.launch {
            settingsRepository.setIpv6Mode(mode)
        }
    }

    fun panicWipe() {
        viewModelScope.launch {
            vpnRepository.stopVpn()
            profileRepository.deleteAll()
            settingsRepository.clearAll()
        }
    }
}
