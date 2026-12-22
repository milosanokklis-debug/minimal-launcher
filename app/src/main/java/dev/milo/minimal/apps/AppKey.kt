package dev.milo.minimal.apps

/** One launchable activity of one user profile. Its string form, `pkg/cls#serial`, is what the settings store. */
data class AppKey(val packageName: String, val className: String, val userSerial: Long) {
    override fun toString() = "$packageName/$className#$userSerial"

    companion object {
        private val FORM = Regex("""([^/#]+)/([^/#]+)#(\d+)""")

        /** The key written as [text], or null when it is not one. */
        fun parse(text: String): AppKey? {
            val (packageName, className, serial) = FORM.matchEntire(text)?.destructured ?: return null
            return serial.toLongOrNull()?.let { AppKey(packageName, className, it) }
        }
    }
}
