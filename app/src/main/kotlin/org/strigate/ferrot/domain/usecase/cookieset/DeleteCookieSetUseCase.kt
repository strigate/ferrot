package org.strigate.ferrot.domain.usecase.cookieset

import org.strigate.ferrot.domain.files.CookieFileStore
import org.strigate.ferrot.domain.repository.CookieSetRepository
import javax.inject.Inject

class DeleteCookieSetUseCase @Inject constructor(
    private val cookieSetRepository: CookieSetRepository,
    private val cookieFileStore: CookieFileStore,
) {
    suspend operator fun invoke(cookieSetId: Long) {
        cookieFileStore.deleteCookieSet(cookieSetId)
        cookieSetRepository.deleteCookieSetById(cookieSetId)
    }
}
