package com.jetpackduba.gitnuro.avatarproviders

private val gitHubNoReplyRegex = Regex("""^(?:(\d+)\+)?([^@+]+)@users\.noreply\.github\.com$""", RegexOption.IGNORE_CASE)

/**
 * Uses the GitHub profile picture for GitHub "noreply" emails (`ID+user@users.noreply.github.com` or
 * `user@users.noreply.github.com`). Only the GitHub user id/name is sent in that case, never a regular email.
 * Any other email falls back to Gravatar.
 */
class GitHubAvatarProvider : AvatarProvider {
    private val gravatarProvider = GravatarAvatarProvider()

    override fun getAvatarUrl(email: String, hashedEmail: String): String {
        val match = gitHubNoReplyRegex.matchEntire(email.trim())

        if (match != null) {
            val (id, user) = match.destructured

            return if (id.isNotEmpty()) {
                "https://avatars.githubusercontent.com/u/$id?s=60&v=4"
            } else {
                "https://github.com/$user.png?size=60"
            }
        }

        return gravatarProvider.getAvatarUrl(email, hashedEmail)
    }
}
