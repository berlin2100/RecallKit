package com.berlin2100.recallkit.domain.usecase

import com.berlin2100.recallkit.domain.exception.ValidationError
import com.berlin2100.recallkit.domain.exception.ValidationException
import com.berlin2100.recallkit.domain.repository.DocumentRepository

class UpdateReadingProgressUseCase(private val repository: DocumentRepository) {
    suspend operator fun invoke(documentId: Long, pageIndex: Int) {
        if (documentId <= 0L) {
            throw ValidationException(ValidationError.INVALID_DOCUMENT_ID)
        }
        if (pageIndex < 0) {
            throw ValidationException(ValidationError.INVALID_PAGE_INDEX)
        }
        repository.updateReadingProgress(documentId, pageIndex)
    }
}
