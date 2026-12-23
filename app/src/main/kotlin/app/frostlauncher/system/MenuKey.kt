package app.frostlauncher.system

/**
 * Tells a press of the remote's Menu button from a hold. A hold acts while the button is still
 * down, as soon as it has lasted [holdMillis] (Android repeats a held key); on a remote that sends
 * no repeats it acts on release instead.
 */
class MenuKey(private val holdMillis: Long) {

    /** What letting go of the button means. */
    enum class Release { Press, Hold, None }

    private var isDown = false
    private var isHoldHandled = false

    /** Returns true once per hold, when the button has been down long enough. */
    fun onDown(repeatCount: Int, heldMillis: Long): Boolean {
        if (repeatCount == 0) {
            isDown = true
            isHoldHandled = false
            return false
        }
        if (!isDown || isHoldHandled || heldMillis < holdMillis) return false
        isHoldHandled = true
        return true
    }

    fun onUp(heldMillis: Long): Release {
        // A press that began elsewhere, such as in another app, isn't ours to act on.
        if (!isDown) return Release.None
        isDown = false
        return when {
            isHoldHandled -> Release.None
            heldMillis >= holdMillis -> Release.Hold
            else -> Release.Press
        }
    }
}
