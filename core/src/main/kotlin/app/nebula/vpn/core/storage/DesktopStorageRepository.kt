package app.nebula.vpn.core.storage

import app.nebula.vpn.core.contract.StorageRepository
import app.nebula.vpn.core.model.ProxyProfile
import app.nebula.vpn.core.model.RoutingRule
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption

@Serializable
data class VersionedProfilesFile(
    val schemaVersion: Int = 1,
    val selectedProfileId: String? = null,
    val profiles: List<ProxyProfile> = emptyList()
)

@Serializable
data class VersionedRulesFile(
    val schemaVersion: Int = 1,
    val rules: List<RoutingRule> = emptyList()
)

@Serializable
data class DesktopSubscription(
    val id: String,
    val name: String,
    val url: String,
    val uploadBytes: Long = 0,
    val downloadBytes: Long = 0,
    val totalBytes: Long = 0,
    val expireEpochSeconds: Long = 0,
    val lastUpdatedEpochMs: Long = 0,
    val nodeCount: Int = 0
)

@Serializable
data class VersionedSubscriptionsFile(
    val schemaVersion: Int = 1,
    val subscriptions: List<DesktopSubscription> = emptyList()
)

@Serializable
data class DesktopSettings(
    val schemaVersion: Int = 4,
    val languageCode: String = "ru",
    val themeMode: String = "DARK", // "DARK", "AMOLED", "LIGHT", "SYSTEM"
    val surfaceStyle: String = "GLASS", // "SOLID", "GLASS", "OUTLINED"
    val activeThemeId: String = "emerald_cyber",
    val customAccentHex: String = "#00D084",
    val backgroundImagePath: String? = null,
    val backgroundDimAlpha: Float = 0.45f,
    val alwaysOnTop: Boolean = false,
    val mode: String = "SYSTEM_PROXY", // "TUN" or "SYSTEM_PROXY"
    val autoSelectMode: String = "SINGLE", // "SINGLE", "URL_TEST", "FALLBACK"
    val probeMethod: String = "TCP_HANDSHAKE", // "TCP_HANDSHAKE", "TLS_HANDSHAKE", "HTTP_GET"
    val autoConnectOnLaunch: Boolean = false,
    val startMinimized: Boolean = false,
    val closeToTray: Boolean = true,
    val autoUpdateSubscriptionHours: Int = 24,
    val bypassRu: Boolean = true,
    val blockQuic: Boolean = true,
    val fragmentEnabled: Boolean = true,
    val sniSpoofPreset: String = "rutube.ru",
    val remoteDnsUrl: String = "https://1.1.1.1/dns-query",
    val fakeDnsEnabled: Boolean = false,
    val disableIpv6: Boolean = true,
    val killSwitchEnabled: Boolean = false,
    val tunMtu: Int = 1400,
    val mixedInboundPort: Int = 2080,
    val clashApiPort: Int = 9090,
    val globalHotkeysEnabled: Boolean = true,
    val lanSharingEnabled: Boolean = false,
    val lanSharingPort: Int = 2081,
    val lanSharingPassword: String = ""
)

class DesktopStorageRepository(
    private val baseDir: File = File(
        System.getenv("APPDATA")?.let { "$it${File.separator}Nebula" }
            ?: (System.getProperty("user.home") + "${File.separator}.nebula")
    ),
    private val cipher: SecretCipher = WindowsDpapiCipher
) : StorageRepository {

    private val json = Json {
        prettyPrint = true
        ignoreUnknownKeys = true
    }

    private val mutex = Mutex()
    private val profilesFile = File(baseDir, "profiles.json")
    private val rulesFile = File(baseDir, "rules.json")
    private val settingsFile = File(baseDir, "settings.json")
    private val subscriptionsFile = File(baseDir, "subscriptions.json")

    init {
        if (!baseDir.exists()) {
            baseDir.mkdirs()
        }
    }

    // Build the complete encrypted document before replacing the last good version.
    private fun File.replaceContents(contents: String) {
        val temp = File.createTempFile("nebula-", ".tmp", baseDir)
        try {
            temp.outputStream().use {
                it.write(contents.toByteArray(Charsets.UTF_8))
                it.fd.sync()
            }
            Files.move(temp.toPath(), toPath(), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
        } finally {
            temp.delete()
        }
    }

    override suspend fun getAllProfiles(): List<ProxyProfile> = withContext(Dispatchers.IO) {
        mutex.withLock {
            readProfilesLocked()
        }
    }

    override suspend fun getProfileById(id: String): ProxyProfile? = withContext(Dispatchers.IO) {
        mutex.withLock {
            readProfilesLocked().firstOrNull { it.id == id }
        }
    }

    override suspend fun saveProfile(profile: ProxyProfile): Unit = withContext(Dispatchers.IO) {
        mutex.withLock {
            val current = readProfilesLocked().toMutableList()
            val index = current.indexOfFirst { it.id == profile.id }
            if (index >= 0) {
                current[index] = profile
            } else {
                current.add(profile)
            }
            writeProfilesLocked(current)
        }
    }

    override suspend fun saveProfiles(profiles: List<ProxyProfile>): Unit = withContext(Dispatchers.IO) {
        mutex.withLock {
            val current = readProfilesLocked().associateBy { it.id }.toMutableMap()
            for (p in profiles) {
                current[p.id] = p
            }
            writeProfilesLocked(current.values.toList())
        }
    }

    suspend fun replaceAllProfiles(profiles: List<ProxyProfile>): Unit = withContext(Dispatchers.IO) {
        mutex.withLock {
            writeProfilesLocked(profiles)
        }
    }

    override suspend fun deleteProfile(id: String): Unit = withContext(Dispatchers.IO) {
        mutex.withLock {
            val current = readProfilesLocked().filter { it.id != id }
            writeProfilesLocked(current)
        }
    }

    override suspend fun getSelectedProfileId(): String? = withContext(Dispatchers.IO) {
        mutex.withLock {
            if (!profilesFile.exists()) return@withLock null
            try {
                val content = profilesFile.readText()
                val parsed = json.decodeFromString<VersionedProfilesFile>(content)
                parsed.selectedProfileId
            } catch (e: Exception) {
                null
            }
        }
    }

    override suspend fun setSelectedProfileId(id: String?): Unit = withContext(Dispatchers.IO) {
        mutex.withLock {
            val currentProfiles = readProfilesLocked()
            writeProfilesLocked(currentProfiles, selectedId = id)
        }
    }

    override suspend fun getAllRules(): List<RoutingRule> = withContext(Dispatchers.IO) {
        mutex.withLock {
            readRulesLocked()
        }
    }

    override suspend fun saveRule(rule: RoutingRule): Unit = withContext(Dispatchers.IO) {
        mutex.withLock {
            val current = readRulesLocked().toMutableList()
            val index = current.indexOfFirst { it.id == rule.id }
            if (index >= 0) {
                current[index] = rule
            } else {
                current.add(rule)
            }
            writeRulesLocked(current)
        }
    }

    override suspend fun deleteRule(id: String): Unit = withContext(Dispatchers.IO) {
        mutex.withLock {
            val current = readRulesLocked().filter { it.id != id }
            writeRulesLocked(current)
        }
    }

    override suspend fun updateRulePriorities(ruleIdsInOrder: List<String>): Unit = withContext(Dispatchers.IO) {
        mutex.withLock {
            val current = readRulesLocked()
            val map = current.associateBy { it.id }
            val reordered = ruleIdsInOrder.mapNotNull { map[it] }
            writeRulesLocked(reordered)
        }
    }

    private fun readSubscriptionsLocked(): List<DesktopSubscription> {
        if (!subscriptionsFile.exists()) return emptyList()
        val data = json.decodeFromString<VersionedSubscriptionsFile>(subscriptionsFile.readText())
        require(data.schemaVersion in 1..2)
        if (data.schemaVersion == 1) {
            // Previous releases stored complete subscription URLs, including access tokens.
            writeSubscriptionsLocked(data.subscriptions)
            return data.subscriptions
        }
        return data.subscriptions.map { it.copy(url = cipher.decrypt(it.url)) }
    }

    private fun writeSubscriptionsLocked(items: List<DesktopSubscription>) {
        val stored = items.map { it.copy(url = cipher.encrypt(it.url)) }
        subscriptionsFile.replaceContents(json.encodeToString(VersionedSubscriptionsFile(2, stored)))
    }

    suspend fun getAllSubscriptions(): List<DesktopSubscription> = withContext(Dispatchers.IO) {
        mutex.withLock { readSubscriptionsLocked() }
    }

    suspend fun saveSubscription(sub: DesktopSubscription): Unit = withContext(Dispatchers.IO) {
        mutex.withLock {
            val current = readSubscriptionsLocked().toMutableList()
            val idx = current.indexOfFirst { it.id == sub.id }
            if (idx >= 0) current[idx] = sub else current.add(sub)
            writeSubscriptionsLocked(current)
        }
    }

    suspend fun deleteSubscription(id: String): Unit = withContext(Dispatchers.IO) {
        mutex.withLock {
            val current = readSubscriptionsLocked()
            val remainingProfiles = readProfilesLocked().filter { it.subscriptionId != id }
            writeSubscriptionsLocked(current.filter { it.id != id })
            writeProfilesLocked(remainingProfiles)
        }
    }

    suspend fun replaceProfilesForSubscription(subscriptionId: String, newProfiles: List<ProxyProfile>): Unit = withContext(Dispatchers.IO) {
        mutex.withLock {
            val kept = readProfilesLocked().filter { it.subscriptionId != subscriptionId }
            val tagged = newProfiles.map { it.copy(subscriptionId = subscriptionId) }
            writeProfilesLocked(kept + tagged)
        }
    }

    private fun readSettingsLocked(): DesktopSettings {
        if (!settingsFile.exists()) return DesktopSettings()
        val stored = json.decodeFromString<DesktopSettings>(settingsFile.readText())
        val settings = stored.copy(lanSharingPassword = cipher.decrypt(stored.lanSharingPassword))
        val current = if (settings.schemaVersion < 4) settings.copy(schemaVersion = 4, fakeDnsEnabled = false)
            else settings
        if (current != settings || stored.lanSharingPassword.startsWith("PLAIN:")) writeSettingsLocked(current)
        return current
    }

    private fun writeSettingsLocked(settings: DesktopSettings) {
        val stored = settings.copy(lanSharingPassword = cipher.encrypt(settings.lanSharingPassword))
        settingsFile.replaceContents(json.encodeToString(stored))
    }

    suspend fun getSettings(): DesktopSettings = withContext(Dispatchers.IO) {
        mutex.withLock { readSettingsLocked() }
    }

    suspend fun updateSettings(transform: (DesktopSettings) -> DesktopSettings): DesktopSettings = withContext(Dispatchers.IO) {
        mutex.withLock { transform(readSettingsLocked()).also(::writeSettingsLocked) }
    }

    private fun readProfilesLocked(): List<ProxyProfile> {
        if (!profilesFile.exists()) return emptyList()
        val data = json.decodeFromString<VersionedProfilesFile>(profilesFile.readText())
        require(data.schemaVersion in 1..2)
        val profiles = data.profiles.map { p ->
            p.copy(
                authSecret = cipher.decrypt(p.authSecret),
                obfsPassword = cipher.decrypt(p.obfsPassword),
                transport = if (data.schemaVersion == 1) p.transport else
                    p.transport.copy(path = cipher.decrypt(p.transport.path)),
                tls = p.tls.copy(
                    realityPublicKey = cipher.decrypt(p.tls.realityPublicKey),
                    realityShortId = if (data.schemaVersion == 1) p.tls.realityShortId else
                        cipher.decrypt(p.tls.realityShortId)
                ),
                wireGuard = p.wireGuard.copy(preSharedKey = cipher.decrypt(p.wireGuard.preSharedKey))
            )
        }
        if (data.schemaVersion == 1) writeProfilesLocked(profiles, data.selectedProfileId)
        return profiles
    }

    private fun writeProfilesLocked(profiles: List<ProxyProfile>, selectedId: String? = null) {
        val encryptedProfiles = profiles.map { p ->
            p.copy(
                authSecret = cipher.encrypt(p.authSecret),
                obfsPassword = cipher.encrypt(p.obfsPassword),
                transport = p.transport.copy(path = cipher.encrypt(p.transport.path)),
                tls = p.tls.copy(
                    realityShortId = cipher.encrypt(p.tls.realityShortId),
                    realityPublicKey = cipher.encrypt(p.tls.realityPublicKey)
                ),
                wireGuard = p.wireGuard.copy(
                    preSharedKey = cipher.encrypt(p.wireGuard.preSharedKey)
                )
            )
        }
        val currentSelected = selectedId ?: (if (profilesFile.exists()) {
            try {
                json.decodeFromString<VersionedProfilesFile>(profilesFile.readText()).selectedProfileId
            } catch (_: Exception) { null }
        } else null)

        val fileData = VersionedProfilesFile(
            schemaVersion = 2,
            selectedProfileId = currentSelected,
            profiles = encryptedProfiles
        )
        profilesFile.replaceContents(json.encodeToString(fileData))
    }

    private fun readRulesLocked(): List<RoutingRule> {
        if (!rulesFile.exists()) return emptyList()
        return json.decodeFromString<VersionedRulesFile>(rulesFile.readText()).rules
    }

    private fun writeRulesLocked(rules: List<RoutingRule>) {
        val fileData = VersionedRulesFile(
            schemaVersion = 1,
            rules = rules
        )
        rulesFile.replaceContents(json.encodeToString(fileData))
    }
}
