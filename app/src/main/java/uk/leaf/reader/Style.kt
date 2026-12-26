package uk.leaf.reader

data class Style(
    val size: Int = 110, val font: Int = 0, val paper: Int = 1,
    val spacing: Int = 1, val margin: Int = 1
) {
    fun resize(delta: Int) = copy(size = (size + delta).coerceIn(70, 240))
    fun encode() = listOf(size, font, paper, spacing, margin).joinToString(",")
    companion object {
        fun decode(raw: String?): Style {
            val values = raw?.split(",")?.map { it.toIntOrNull() ?: return Style() } ?: return Style()
            if (values.size != 5 || values[0] !in 70..240 || values.drop(1).any { it !in 0..2 }) return Style()
            return Style(values[0], values[1], values[2], values[3], values[4])
        }
    }
}
