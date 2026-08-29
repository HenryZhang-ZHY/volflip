package zone.shuzhi.volflip.core

enum class KeyPhase { DOWN, UP }

data class KeyFilterDecision(
    val consumed: Boolean,
    val turnPage: HardwareButton?,
) {
    companion object {
        val PASS_THROUGH = KeyFilterDecision(consumed = false, turnPage = null)
    }
}

object VolumeKeyFilter {
    fun evaluate(
        button: HardwareButton,
        phase: KeyPhase,
        repeatCount: Int,
        connected: Boolean,
    ): KeyFilterDecision {
        if (!connected) return KeyFilterDecision.PASS_THROUGH
        val turnPage = button.takeIf { phase == KeyPhase.DOWN && repeatCount == 0 }
        return KeyFilterDecision(consumed = true, turnPage = turnPage)
    }
}
