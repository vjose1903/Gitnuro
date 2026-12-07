package com.jetpackduba.gitnuro.avatarproviders

interface AvatarProvider {
    /**
     * @param email the author's raw email. Providers should avoid sending it to third parties, prefer [hashedEmail].
     * @param hashedEmail SHA-256 of the email.
     */
    fun getAvatarUrl(email: String, hashedEmail: String): String?
}
