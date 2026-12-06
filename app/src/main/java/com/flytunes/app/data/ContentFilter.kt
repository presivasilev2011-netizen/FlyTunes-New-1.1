package com.flytunes.app.data

/**
 * Blocks NSFW and 18+ content.
 *
 * Audio files carry no reliable "explicit" flag, so this is a best-effort filter:
 * it checks the title, artist and file name for blocked words. Tracks that match
 * are refused on upload and never reach the player, even if they were added earlier.
 */
object ContentFilter {

    private val blockedWords = listOf(
        "nsfw", "nstw", "18+", "18 plus", "adults only", "adult only",
        "xxx", "porn", "nude", "hentai", "onlyfans"
    )

    private val pattern = Regex(
        "(?<![\\p{L}\\p{N}])(" +
            blockedWords.joinToString("|") { Regex.escape(it) } +
            ")(?![\\p{L}\\p{N}])",
        RegexOption.IGNORE_CASE
    )

    fun isAllowed(track: Track): Boolean {
        val text = "${track.title} ${track.artist} ${track.fileName}"
        return !pattern.containsMatchIn(text)
    }
}
