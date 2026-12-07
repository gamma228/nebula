package app.nebula.vpn.ui.components

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.log10
import kotlin.math.pow

object NebulaFormatters {

    private val countryPatterns: List<Pair<Regex, String>> = listOf(
        Regex("""\b(de|ger|germany|frankfurt|munich|berlin|фрг|герман\w*)\b""", RegexOption.IGNORE_CASE) to "🇩🇪",
        Regex("""\b(nl|nld|netherlands|amsterdam|нидерланд\w*|голланди\w*)\b""", RegexOption.IGNORE_CASE) to "🇳🇱",
        Regex("""\b(us|usa|united states|america|new york|los angeles|miami|dallas|seattle|chicago|сша)\b""", RegexOption.IGNORE_CASE) to "🇺🇸",
        Regex("""\b(fi|fin|finland|helsinki|финлянд\w*)\b""", RegexOption.IGNORE_CASE) to "🇫🇮",
        Regex("""\b(se|swe|sweden|stockholm|швеци\w*)\b""", RegexOption.IGNORE_CASE) to "🇸🇪",
        Regex("""\b(gb|uk|united kingdom|london|britain|британ\w*|лондон\w*)\b""", RegexOption.IGNORE_CASE) to "🇬🇧",
        Regex("""\b(sg|sgp|singapore|сингапур\w*)\b""", RegexOption.IGNORE_CASE) to "🇸🇬",
        Regex("""\b(jp|jpn|japan|tokyo|osaka|япони\w*|токио)\b""", RegexOption.IGNORE_CASE) to "🇯🇵",
        Regex("""\b(tr|tur|turkey|istanbul|ankara|турци\w*|стамбул\w*)\b""", RegexOption.IGNORE_CASE) to "🇹🇷",
        Regex("""\b(fr|fra|france|paris|marseille|франци\w*|париж\w*)\b""", RegexOption.IGNORE_CASE) to "🇫🇷",
        Regex("""\b(ru|rus|russia|moscow|spb|росси\w*|москв\w*)\b""", RegexOption.IGNORE_CASE) to "🇷🇺",
        Regex("""\b(ch|che|switzerland|zurich|geneva|швейцар\w*|цюрих\w*)\b""", RegexOption.IGNORE_CASE) to "🇨🇭",
        Regex("""\b(pl|pol|poland|warsaw|польш\w*|варшав\w*)\b""", RegexOption.IGNORE_CASE) to "🇵🇱",
        Regex("""\b(ca|can|canada|toronto|montreal|канад\w*)\b""", RegexOption.IGNORE_CASE) to "🇨🇦",
        Regex("""\b(hk|hkg|hong kong|гонконг\w*)\b""", RegexOption.IGNORE_CASE) to "🇭🇰",
        Regex("""\b(kr|kor|korea|seoul|коре\w*|сеул\w*)\b""", RegexOption.IGNORE_CASE) to "🇰🇷",
        Regex("""\b(ua|ukr|ukraine|kyiv|украин\w*|киев\w*)\b""", RegexOption.IGNORE_CASE) to "🇺🇦",
        Regex("""\b(ee|est|estonia|tallinn|эстони\w*)\b""", RegexOption.IGNORE_CASE) to "🇪🇪",
        Regex("""\b(lv|lva|latvia|riga|латви\w*)\b""", RegexOption.IGNORE_CASE) to "🇱🇻",
        Regex("""\b(lt|ltu|lithuania|vilnius|литв\w*)\b""", RegexOption.IGNORE_CASE) to "🇱🇹",
        Regex("""\b(at|aut|austria|vienna|австри\w*|вен\w*)\b""", RegexOption.IGNORE_CASE) to "🇦🇹"
    )

    private val regionalIndicatorPairRegex = Regex("""[\uD83C][\uDDE6-\uDDFF][\uD83C][\uDDE6-\uDDFF]""")

    fun getCountryFlag(name: String): String {
        regionalIndicatorPairRegex.find(name)?.value?.let { return it }
        for ((regex, flag) in countryPatterns) {
            if (regex.containsMatchIn(name)) return flag
        }
        return "🌐"
    }

    fun formatBytes(bytes: Long): String {
        if (bytes <= 0L) return "0 B"
        val units = arrayOf("B", "KB", "MB", "GB", "TB")
        val digitGroups = (log10(bytes.toDouble()) / log10(1024.0)).toInt().coerceIn(0, units.lastIndex)
        val value = bytes / 1024.0.pow(digitGroups.toDouble())
        return if (digitGroups == 0) {
            "$bytes B"
        } else {
            String.format(Locale.US, "%.1f %s", value, units[digitGroups])
        }
    }

    fun formatSpeed(bytesPerSec: Long): String {
        if (bytesPerSec <= 0L) return "0 KB/s"
        val kb = bytesPerSec / 1024.0
        return if (kb < 1000.0) {
            String.format(Locale.US, "%.1f KB/s", kb)
        } else {
            val mb = kb / 1024.0
            if (mb < 1000.0) {
                String.format(Locale.US, "%.1f MB/s", mb)
            } else {
                String.format(Locale.US, "%.2f GB/s", mb / 1024.0)
            }
        }
    }

    fun formatDuration(seconds: Long): String {
        val safe = seconds.coerceAtLeast(0L)
        val hrs = safe / 3600L
        val mins = (safe % 3600L) / 60L
        val secs = safe % 60L
        return if (hrs > 0L) {
            String.format(Locale.US, "%d:%02d:%02d", hrs, mins, secs)
        } else {
            String.format(Locale.US, "%02d:%02d", mins, secs)
        }
    }

    fun formatShortDate(epochMs: Long): String {
        if (epochMs <= 0L) return "--"
        val sdf = SimpleDateFormat("dd MMM yyyy", Locale.getDefault())
        return sdf.format(Date(epochMs))
    }
}
