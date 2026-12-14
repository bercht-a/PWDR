package app.pwdr.voice

import android.content.Context

/**
 * Einstellungen der Sprachausgabe (PLAN.md 5b). Standard: Sprache an, nur mit Kopfhörer,
 * Speed-Intervall aus, Höchstwert und Abfahrt-Ende an.
 */
data class VoiceSettings(
    val enabled: Boolean = true,
    val headphonesOnly: Boolean = true,
    /** 0 = aus. */
    val speedIntervalSec: Int = 0,
    /** Intervall-Ansage nur, wenn sich die Geschwindigkeit seit der letzten Ansage um so viel änderte. */
    val speedMinChangeKmh: Int = 5,
    val recordEnabled: Boolean = true,
    val runEndEnabled: Boolean = true,
    /** Kopfhörer-Taste auswerten. Hält dafür einen stillen Audio-Strom offen (Akku, Bluetooth-Kanal). */
    val buttonEnabled: Boolean = true,
    /** Ansage, wenn sich ein Freund nähert. */
    val friendsEnabled: Boolean = true,
    /** Neue Meldungen anderer in der Nähe ansagen (wer, wo, was). */
    val reportsEnabled: Boolean = true,
    /** Freunde, die nie angesagt werden. */
    val mutedFriendIds: Set<String> = emptySet(),
    /** Name der gewählten Android-Stimme, null = Standardstimme für Deutsch. */
    val voiceName: String? = null,
    /** Sprechtempo, 1.0 = normal. */
    val rate: Float = 1.0f,
    /** Tonhöhe, 1.0 = normal. */
    val pitch: Float = 1.0f,
    val detail: Detail = Detail.NORMAL,
) {
    companion object {
        val INTERVALS_SEC = listOf(0, 10, 20, 30, 60)
        val RATES = listOf(0.8f to "Langsam", 1.0f to "Normal", 1.25f to "Schnell", 1.5f to "Sehr schnell")
        val PITCHES = listOf(0.85f to "Tiefer", 1.0f to "Normal", 1.15f to "Höher")

        /** Gleiche Stufe? Floats aus den Einstellungen nie exakt vergleichen. */
        fun same(a: Float, b: Float): Boolean = kotlin.math.abs(a - b) < 0.01f
    }
}

/** Wie viel die Ansagen sagen. NORMAL sind die bisherigen Texte. */
enum class Detail(val label: String) {
    SHORT("Kurz"),
    NORMAL("Normal"),
    LONG("Ausführlich"),
    ;

    companion object {
        fun parse(name: String?): Detail = entries.firstOrNull { it.name == name } ?: NORMAL
    }
}

/** Eine installierte Stimme, wie Android sie meldet. */
data class RawVoice(val name: String, val country: String, val network: Boolean, val installed: Boolean = true)

/** Eine Stimme zur Auswahl, mit lesbarem Namen ("Stimme 2 (Schweiz)"). */
data class VoiceOption(val name: String, val label: String)

object VoiceOptions {
    private val COUNTRY_ORDER = listOf("DE", "AT", "CH")
    private val COUNTRY_NAMES = mapOf("DE" to "Deutschland", "AT" to "Österreich", "CH" to "Schweiz", "BE" to "Belgien", "LU" to "Luxemburg")

    /**
     * Android nennt Stimmen etwa "de-de-x-deb-local". Daraus wird eine nummerierte Liste: zuerst Stimmen, die ohne Netz
     * gehen (auf der Piste wichtig), dann nach Land (Deutschland, Österreich, Schweiz, Rest) und Name.
     * Nicht installierte Stimmen fehlen.
     */
    fun build(raw: List<RawVoice>): List<VoiceOption> {
        val sorted = raw.filter { it.installed }.distinctBy { it.name }.sortedWith(
            compareBy<RawVoice> { it.network }
                .thenBy { COUNTRY_ORDER.indexOf(it.country.uppercase()).let { i -> if (i < 0) COUNTRY_ORDER.size else i } }
                .thenBy { it.name },
        )
        return sorted.mapIndexed { i, v ->
            val country = COUNTRY_NAMES[v.country.uppercase()]
            val label = buildString {
                append("Stimme ${i + 1}")
                if (country != null) append(" ($country)")
                if (v.network) append(" · braucht Internet")
            }
            VoiceOption(v.name, label)
        }
    }
}

/** Speichert die Einstellungen in SharedPreferences. Fehler beim Lesen führen zu den Standardwerten. */
class VoiceSettingsStore(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("pwdr_prefs", Context.MODE_PRIVATE)

    fun load(): VoiceSettings {
        val d = VoiceSettings()
        return try {
            VoiceSettings(
                enabled = prefs.getBoolean("voice_enabled", d.enabled),
                headphonesOnly = prefs.getBoolean("voice_headphones_only", d.headphonesOnly),
                speedIntervalSec = prefs.getInt("voice_speed_interval", d.speedIntervalSec),
                speedMinChangeKmh = prefs.getInt("voice_speed_min_change", d.speedMinChangeKmh),
                recordEnabled = prefs.getBoolean("voice_record", d.recordEnabled),
                runEndEnabled = prefs.getBoolean("voice_run_end", d.runEndEnabled),
                buttonEnabled = prefs.getBoolean("voice_button", d.buttonEnabled),
                friendsEnabled = prefs.getBoolean("voice_friends", d.friendsEnabled),
                reportsEnabled = prefs.getBoolean("voice_reports", d.reportsEnabled),
                mutedFriendIds = prefs.getStringSet("voice_muted_friends", emptySet())?.toSet() ?: emptySet(),
                voiceName = prefs.getString("voice_name", null),
                rate = prefs.getFloat("voice_rate", d.rate),
                pitch = prefs.getFloat("voice_pitch", d.pitch),
                detail = Detail.parse(prefs.getString("voice_detail", null)),
            )
        } catch (e: Exception) {
            d
        }
    }

    fun save(s: VoiceSettings) {
        try {
            prefs.edit()
                .putBoolean("voice_enabled", s.enabled)
                .putBoolean("voice_headphones_only", s.headphonesOnly)
                .putInt("voice_speed_interval", s.speedIntervalSec)
                .putInt("voice_speed_min_change", s.speedMinChangeKmh)
                .putBoolean("voice_record", s.recordEnabled)
                .putBoolean("voice_run_end", s.runEndEnabled)
                .putBoolean("voice_button", s.buttonEnabled)
                .putBoolean("voice_friends", s.friendsEnabled)
                .putBoolean("voice_reports", s.reportsEnabled)
                .putStringSet("voice_muted_friends", s.mutedFriendIds)
                .putString("voice_name", s.voiceName)
                .putFloat("voice_rate", s.rate)
                .putFloat("voice_pitch", s.pitch)
                .putString("voice_detail", s.detail.name)
                .apply()
        } catch (_: Exception) {
        }
    }
}
