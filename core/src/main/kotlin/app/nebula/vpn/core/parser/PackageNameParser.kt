package app.nebula.vpn.core.parser

/**
 * Parses Android package names and wildcard prefixes from user input or mass-import text areas.
 * Supports plain lists, comma/semicolon/whitespace separators, '#' and '//' comments,
 * JSON arrays, quotes, YAML list dashes ('- '), client prefixes ('package:', 'app:', 'process_name:'),
 * and wildcard prefixes such as 'ru.yandex.*' or 'ru.yandex*'.
 */
object PackageNameParser {

    private val PACKAGE_REGEX = Regex("^[a-zA-Z][a-zA-Z0-9_-]*(\\.[a-zA-Z0-9_-]+)+$")
    private val PREFIX_REGEX = Regex("^[a-zA-Z][a-zA-Z0-9_-]*(\\.[a-zA-Z0-9_-]+)*$")

    data class ParsedPackages(
        val exactPackages: List<String>,
        val prefixes: List<String>
    ) {
        val totalEntries: Int get() = exactPackages.size + prefixes.size
    }

    fun parse(rawInput: String): List<String> {
        return parseWithPatterns(rawInput).exactPackages
    }

    fun parseWithPatterns(rawInput: String): ParsedPackages {
        val exact = mutableSetOf<String>()
        val prefixes = mutableSetOf<String>()

        for (rawLine in rawInput.lines()) {
            val cleanLine = rawLine
                .substringBefore('#')
                .substringBefore("//")
                .trim()
            if (cleanLine.isEmpty()) continue

            // Strip JSON brackets, quotes, YAML leading dashes, and split on separators
            val tokens = cleanLine
                .replace("[", " ")
                .replace("]", " ")
                .replace("{", " ")
                .replace("}", " ")
                .replace("\"", " ")
                .replace("'", " ")
                .split(Regex("[,;\\s]+"))

            for (rawToken in tokens) {
                var candidate = rawToken.trim().trimStart('-').trim()
                if (candidate.isEmpty()) continue

                // Strip common client rule prefixes (v2rayNG, sing-box, Clash, Hiddify, NekoBox)
                val lower = candidate.lowercase()
                for (prefix in listOf("package:", "package_name:", "process_name:", "app:", "pkg:", "android:")) {
                    if (lower.startsWith(prefix)) {
                        candidate = candidate.substring(prefix.length).trim()
                        break
                    }
                }
                if (candidate.isEmpty()) continue

                when {
                    candidate.endsWith(".*") -> {
                        val base = candidate.removeSuffix(".*").trimEnd('.')
                        if (base.contains('.') && PREFIX_REGEX.matches(base)) {
                            prefixes.add("$base.")
                        }
                    }
                    candidate.endsWith("*") -> {
                        val base = candidate.removeSuffix("*")
                        if (base.contains('.') && PREFIX_REGEX.matches(base.trimEnd('.'))) {
                            prefixes.add(base)
                        }
                    }
                    candidate.endsWith(".") -> {
                        val base = candidate.trimEnd('.')
                        if (base.contains('.') && PREFIX_REGEX.matches(base)) {
                            prefixes.add("$base.")
                        }
                    }
                    isValidPackageName(candidate) -> {
                        exact.add(candidate)
                    }
                }
            }
        }
        return ParsedPackages(
            exactPackages = exact.sorted(),
            prefixes = prefixes.sorted()
        )
    }

    /**
     * Resolves exact package names AND wildcard prefixes (e.g. "ru.yandex.*")
     * against the device's installed package list.
     * Exact packages are always preserved even if not currently installed.
     */
    fun resolveAgainstInstalled(rawInput: String, installedPackages: Collection<String>): List<String> {
        val parsed = parseWithPatterns(rawInput)
        val resolved = linkedSetOf<String>()
        resolved.addAll(parsed.exactPackages)
        if (parsed.prefixes.isNotEmpty()) {
            for (installed in installedPackages) {
                if (parsed.prefixes.any { p -> installed.startsWith(p, ignoreCase = true) || installed.equals(p.trimEnd('.'), ignoreCase = true) }) {
                    resolved.add(installed)
                }
            }
        }
        return resolved.sorted()
    }

    fun isValidPackageName(packageName: String): Boolean {
        return PACKAGE_REGEX.matches(packageName)
    }
}
