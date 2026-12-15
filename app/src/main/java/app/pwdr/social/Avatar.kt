package app.pwdr.social

/**
 * Figur, mit der jemand auf der Karte erscheint. Der Schlüssel steht so im Profil (Spalte avatar, 0009_profile_avatar.sql,
 * dort ist die Liste ebenfalls geprüft). Gezeichnet wird in app.pwdr.map.AvatarIcons, in der Profilfarbe.
 */
enum class Avatar(val key: String, val label: String) {
    SKIER("skier", "Carver"),
    RACER("racer", "Rennfahrer"),
    BOARDER("boarder", "Snowboarder"),
    FREESTYLE("freestyle", "Freestyler"),
    TELEMARK("telemark", "Telemark"),
    YETI("yeti", "Yeti"),
    PENGUIN("penguin", "Pinguin"),
    SNOWMAN("snowman", "Schneemann");

    companion object {
        /** Wer noch nichts gewählt hat (oder eine Figur einer neueren App-Version), erscheint als Carver. */
        val DEFAULT = SKIER

        fun of(key: String?): Avatar = entries.firstOrNull { it.key == key } ?: DEFAULT

        /** Name des Bildes im Kartenstil, je Figur und Farbe eines. Die Farbe ist ohne # und klein geschrieben. */
        fun imageName(key: String?, color: String): String {
            val hex = color.removePrefix("#").lowercase().takeIf { it.length == 6 && it.all { c -> c in "0123456789abcdef" } } ?: "4cc9f0"
            return "avatar-${of(key).key}-$hex"
        }
    }
}
