package uk.leaf.reader

/** Resolve a reading-order resource to its nearest preceding contents entry. */
class Chapters(order: List<String>, entries: List<Pair<String, String?>>) {
    private val spine = order.mapIndexed { i, url -> url.substringBefore('#') to i }.toMap()
    private val titles = entries.map { it.second }
    private val indices = entries.map { spine[it.first.substringBefore('#')] ?: -1 }

    fun at(href: String, title: String?, last: Int): Int {
        val current = spine[href.substringBefore('#')] ?: return last
        val nearest = indices.filter { it in 0..current }.maxOrNull() ?: return 0
        val matching = indices.indices.filter { indices[it] == nearest }
        return matching.firstOrNull { title != null && titles[it] == title }
            ?: last.takeIf { it in matching } ?: matching.first()
    }
}
