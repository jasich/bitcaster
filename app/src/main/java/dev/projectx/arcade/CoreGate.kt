package dev.projectx.arcade

/**
 * Keeps the native core from being torn down while another thread is reading it, and remembers a background
 * save that was asked for but hasn't run yet.
 */
internal class CoreGate {
    private var closed = false
    private var saving = false

    /** Runs [block] against a live core, or returns null once it is closed. */
    fun <T> use(block: () -> T): T? = synchronized(this) { if (closed) null else block() }

    fun requestSave() = synchronized(this) { saving = true }

    /** Runs the requested save. Does nothing if it already ran, or if [close] took it over. */
    fun save(block: () -> Unit) = synchronized(this) {
        if (!closed && saving) {
            saving = false
            block()
        }
    }

    /** Waits for any running [use], then runs [teardown]. [unsaved] runs if a requested save never did. */
    fun close(unsaved: () -> Unit, teardown: () -> Unit) = synchronized(this) {
        if (closed) return@synchronized
        closed = true
        if (saving) unsaved()
        teardown()
    }
}
