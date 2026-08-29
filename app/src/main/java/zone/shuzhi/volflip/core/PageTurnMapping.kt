package zone.shuzhi.volflip.core

enum class HardwareButton {
    VOLUME_UP,
    VOLUME_DOWN,
}

enum class PageAction {
    NEXT,
    PREVIOUS,
}

enum class KeyMode {
    PAGE_KEYS,
    ARROW_KEYS,
}

enum class HidUsage(val code: Byte) {
    PAGE_UP(0x4B),
    PAGE_DOWN(0x4E),
    ARROW_RIGHT(0x4F),
    ARROW_LEFT(0x50),
}

object PageTurnMapping {
    fun resolve(button: HardwareButton, flipped: Boolean): PageAction = when (button) {
        HardwareButton.VOLUME_UP -> if (flipped) PageAction.PREVIOUS else PageAction.NEXT
        HardwareButton.VOLUME_DOWN -> if (flipped) PageAction.NEXT else PageAction.PREVIOUS
    }

    fun usage(action: PageAction, mode: KeyMode): HidUsage = when (mode) {
        KeyMode.PAGE_KEYS -> when (action) {
            PageAction.NEXT -> HidUsage.PAGE_DOWN
            PageAction.PREVIOUS -> HidUsage.PAGE_UP
        }

        KeyMode.ARROW_KEYS -> when (action) {
            PageAction.NEXT -> HidUsage.ARROW_RIGHT
            PageAction.PREVIOUS -> HidUsage.ARROW_LEFT
        }
    }
}
