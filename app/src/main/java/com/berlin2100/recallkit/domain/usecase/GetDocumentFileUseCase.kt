package com.berlin2100.recallkit.domain.usecase

import com.berlin2100.recallkit.domain.repository.DocumentRepository
import java.io.File

class GetDocumentFileUseCase(private val repository: DocumentRepository) {
    suspend operator fun invoke(documentId: Long): File? =
        if (documentId <= 0L) null else repository.getDocumentFile(documentId)
}
