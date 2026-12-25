package com.berlin2100.recallkit.domain.usecase

import com.berlin2100.recallkit.domain.model.DocumentImportResult
import com.berlin2100.recallkit.domain.model.DocumentImportSource
import com.berlin2100.recallkit.domain.repository.DocumentRepository

class ImportDocumentUseCase(private val repository: DocumentRepository) {
    suspend operator fun invoke(source: DocumentImportSource): DocumentImportResult =
        repository.importDocument(source)
}
