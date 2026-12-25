package com.berlin2100.recallkit.domain.usecase

import com.berlin2100.recallkit.domain.exception.ValidationError
import com.berlin2100.recallkit.domain.exception.ValidationException
import com.berlin2100.recallkit.domain.repository.DocumentRepository

class DeleteDocumentUseCase(private val repository: DocumentRepository) {
    suspend operator fun invoke(documentId: Long) {
        if (documentId <= 0L) {
            throw ValidationException(ValidationError.INVALID_DOCUMENT_ID)
        }
        repository.deleteDocument(documentId)
    }
}
