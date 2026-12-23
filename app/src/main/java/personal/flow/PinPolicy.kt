package personal.flow

internal object PinPolicy {
    const val length = 4
    fun accepts(value: String) = value.length <= length && value.all { it in '0'..'9' }
    fun complete(value: String) = value.length == length && accepts(value)
}
