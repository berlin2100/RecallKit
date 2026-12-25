package com.berlin2100.recallkit.domain.usecase

import com.berlin2100.recallkit.domain.exception.ValidationError
import com.berlin2100.recallkit.domain.exception.ValidationException
import com.berlin2100.recallkit.domain.repository.DocumentRepository

class UpdatePageCountUseCase(private val repository: DocumentRepository) {
    suspend operator fun invoke(documentId: Long, pageCount: Int) {
        if (documentId <= 0L) {
            throw ValidationException(ValidationError.INVALID_DOCUMENT_ID)
        }
        if (pageCount <= 0) {
            throw ValidationException(ValidationError.INVALID_PAGE_COUNT)
        }
        repository.updatePageCount(documentId, pageCount)
    }
}
