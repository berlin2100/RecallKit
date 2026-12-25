package com.berlin2100.recallkit.core.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.berlin2100.recallkit.core.navigation.RecallKitRoutes
import com.berlin2100.recallkit.core.ui.startup.StartupAnimationHost
import com.berlin2100.recallkit.di.AppContainer
import com.berlin2100.recallkit.feature.dashboard.DashboardScreen
import com.berlin2100.recallkit.feature.dashboard.DashboardViewModel
import com.berlin2100.recallkit.feature.flashcards.DeckDetailsScreen
import com.berlin2100.recallkit.feature.flashcards.DeckDetailsViewModel
import com.berlin2100.recallkit.feature.flashcards.DeckListScreen
import com.berlin2100.recallkit.feature.flashcards.DeckListViewModel
import com.berlin2100.recallkit.feature.flashcards.FlashcardEditorScreen
import com.berlin2100.recallkit.feature.flashcards.FlashcardEditorViewModel
import com.berlin2100.recallkit.feature.flashcards.FlashcardStudyScreen
import com.berlin2100.recallkit.feature.flashcards.FlashcardStudyViewModel
import com.berlin2100.recallkit.feature.documents.DocumentListScreen
import com.berlin2100.recallkit.feature.documents.DocumentListViewModel
import com.berlin2100.recallkit.feature.quiz.QuizAttemptDetailScreen
import com.berlin2100.recallkit.feature.quiz.QuizAttemptDetailViewModel
import com.berlin2100.recallkit.feature.quiz.QuizCenterScreen
import com.berlin2100.recallkit.feature.quiz.QuizCenterViewModel
import com.berlin2100.recallkit.feature.quiz.QuizHistoryScreen
import com.berlin2100.recallkit.feature.quiz.QuizHistoryViewModel
import com.berlin2100.recallkit.feature.quiz.QuizSessionScreen
import com.berlin2100.recallkit.feature.quiz.QuizSessionViewModel
import com.berlin2100.recallkit.feature.reader.PdfReaderScreen
import com.berlin2100.recallkit.feature.reader.PdfReaderViewModel
import com.berlin2100.recallkit.feature.review.ReviewHistoryScreen
import com.berlin2100.recallkit.feature.review.ReviewHistoryViewModel
import com.berlin2100.recallkit.feature.review.ReviewQueueScreen
import com.berlin2100.recallkit.feature.review.ReviewQueueViewModel
import com.berlin2100.recallkit.feature.review.ReviewSessionScreen
import com.berlin2100.recallkit.feature.review.ReviewSessionViewModel
import com.berlin2100.recallkit.feature.search.SearchScreen
import com.berlin2100.recallkit.feature.search.SearchViewModel
import com.berlin2100.recallkit.feature.settings.SettingsScreen
import com.berlin2100.recallkit.feature.settings.SettingsViewModel
import com.berlin2100.recallkit.feature.statistics.StatisticsScreen
import com.berlin2100.recallkit.feature.statistics.StatisticsViewModel

/**
 * Root composable for RecallKit. It hosts the Navigation Compose graph and
 * wires feature destinations to their ViewModels from the manual [AppContainer].
 *
 * Composables never access the database directly; every destination collects
 * its ViewModel's immutable [kotlinx.coroutines.flow.StateFlow] UI state with
 * [collectAsStateWithLifecycle].
 */
@Composable
fun RecallKitApp(
    container: AppContainer,
    modifier: Modifier = Modifier,
) {
    val navController = rememberNavController()

    Box(modifier = modifier.fillMaxSize()) {
        NavHost(
            navController = navController,
            startDestination = RecallKitRoutes.DASHBOARD,
            modifier = Modifier.fillMaxSize(),
        ) {
            composable(route = RecallKitRoutes.DASHBOARD) {
                val viewModel: DashboardViewModel = viewModel(
                    factory = viewModelFactory {
                        initializer {
                            DashboardViewModel(
                                getDecksUseCase = container.getDecksUseCase,
                                getReviewSummaryUseCase = container.getReviewSummaryUseCase,
                                getStatisticsUseCase = container.getStatisticsUseCase,
                            )
                        }
                    },
                )
                val uiState = viewModel.uiState.collectAsStateWithLifecycle().value
                DashboardScreen(
                    uiState = uiState,
                    onRetry = viewModel::onRetry,
                    onSearchClick = {
                        navController.navigate(RecallKitRoutes.search())
                    },
                    onBrowseDecksClick = {
                        navController.navigate(RecallKitRoutes.decks())
                    },
                    onNewDeckClick = {
                        navController.navigate(RecallKitRoutes.decks(openCreate = true))
                    },
                    onDeckClick = { summary ->
                        navController.navigate(RecallKitRoutes.deckDetails(summary.deck.id))
                    },
                    onStartReviewClick = {
                        navController.navigate(RecallKitRoutes.reviewSession())
                    },
                    onReviewQueueClick = {
                        navController.navigate(RecallKitRoutes.reviewQueue())
                    },
                    onReviewHistoryClick = {
                        navController.navigate(RecallKitRoutes.reviewHistory())
                    },
                    onQuizCenterClick = {
                        navController.navigate(RecallKitRoutes.quizCenter())
                    },
                    onQuizHistoryClick = {
                        navController.navigate(RecallKitRoutes.quizHistory())
                    },
                    onStatisticsClick = {
                        navController.navigate(RecallKitRoutes.statistics())
                    },
                    onDocumentsClick = {
                        navController.navigate(RecallKitRoutes.documents())
                    },
                    onSettingsClick = {
                        navController.navigate(RecallKitRoutes.settings())
                    },
                )
            }

            composable(
                route = RecallKitRoutes.DECKS_PATTERN,
                arguments = listOf(
                    navArgument(RecallKitRoutes.ARG_OPEN_CREATE) {
                        type = NavType.StringType
                        defaultValue = RecallKitRoutes.DEFAULT_OPEN_CREATE
                    },
                ),
            ) { backStackEntry ->
                val openCreate = RecallKitRoutes.parseOpenCreate(
                    backStackEntry.arguments?.getString(RecallKitRoutes.ARG_OPEN_CREATE),
                )
                val viewModel: DeckListViewModel = viewModel(
                    factory = viewModelFactory {
                        initializer {
                            DeckListViewModel(
                                getDecksUseCase = container.getDecksUseCase,
                                createDeckUseCase = container.createDeckUseCase,
                                updateDeckUseCase = container.updateDeckUseCase,
                                deleteDeckUseCase = container.deleteDeckUseCase,
                                openCreateOnStart = openCreate,
                            )
                        }
                    },
                )
                val uiState = viewModel.uiState.collectAsStateWithLifecycle().value
                DeckListScreen(
                    uiState = uiState,
                    onBackClick = { navController.popBackStack() },
                    onSearchClick = {
                        navController.navigate(RecallKitRoutes.search())
                    },
                    onRetry = viewModel::onRetry,
                    onNewDeckClick = viewModel::onNewDeckClick,
                    onDeckClick = { summary ->
                        navController.navigate(RecallKitRoutes.deckDetails(summary.deck.id))
                    },
                    onSortOptionSelected = viewModel::onSortOptionSelected,
                    onToggleSortDirection = viewModel::onToggleSortDirection,
                    onEditDeckClick = viewModel::onEditDeckClick,
                    onDeleteDeckRequest = viewModel::onDeleteDeckRequest,
                    onDismissDelete = viewModel::onDismissDelete,
                    onConfirmDelete = viewModel::onConfirmDelete,
                    onTitleChange = viewModel::onTitleChange,
                    onDescriptionChange = viewModel::onDescriptionChange,
                    onSaveDeck = viewModel::onSaveDeck,
                    onDismissEditor = viewModel::onDismissEditor,
                    onOperationErrorShown = viewModel::onOperationErrorShown,
                )
            }

            composable(
                route = RecallKitRoutes.DECK_DETAILS_PATTERN,
                arguments = listOf(
                    navArgument(RecallKitRoutes.ARG_DECK_ID) {
                        type = NavType.StringType
                    },
                ),
            ) { backStackEntry ->
                val deckId = RecallKitRoutes.parsePositiveId(
                    backStackEntry.arguments?.getString(RecallKitRoutes.ARG_DECK_ID),
                ) ?: -1L
                val viewModel: DeckDetailsViewModel = viewModel(
                    factory = viewModelFactory {
                        initializer {
                            DeckDetailsViewModel(
                                deckId = deckId,
                                getDeckUseCase = container.getDeckUseCase,
                                getDeckCardsUseCase = container.getDeckCardsUseCase,
                                updateDeckUseCase = container.updateDeckUseCase,
                                deleteDeckUseCase = container.deleteDeckUseCase,
                                deleteFlashcardUseCase = container.deleteFlashcardUseCase,
                            )
                        }
                    },
                )
                val uiState = viewModel.uiState.collectAsStateWithLifecycle().value
                DeckDetailsScreen(
                    uiState = uiState,
                    onBackClick = { navController.popBackStack() },
                    onRetry = viewModel::onRetry,
                    onAddCardClick = {
                        if (deckId > 0L) {
                            navController.navigate(RecallKitRoutes.flashcardEditor(deckId))
                        }
                    },
                    onEditCardClick = { card ->
                        if (deckId > 0L) {
                            navController.navigate(
                                RecallKitRoutes.flashcardEditor(deckId, card.id),
                            )
                        }
                    },
                    onDeleteCardRequest = viewModel::onDeleteCardRequest,
                    onDismissDeleteCard = viewModel::onDismissDeleteCard,
                    onConfirmDeleteCard = viewModel::onConfirmDeleteCard,
                    onSearchClick = {
                        if (deckId > 0L) {
                            navController.navigate(RecallKitRoutes.search(deckId))
                        }
                    },
                    onFilterSelected = viewModel::onFilterSelected,
                    onSortOptionSelected = viewModel::onSortOptionSelected,
                    onToggleSortDirection = viewModel::onToggleSortDirection,
                    onStudyClick = {
                        if (deckId > 0L) {
                            navController.navigate(RecallKitRoutes.flashcardStudy(deckId))
                        }
                    },
                    onEditDeckClick = viewModel::onEditDeckClick,
                    onDeleteDeckRequest = viewModel::onDeleteDeckRequest,
                    onDismissDeleteDeck = viewModel::onDismissDeleteDeck,
                    onConfirmDeleteDeck = viewModel::onConfirmDeleteDeck,
                    onDeckDeleted = { navController.popBackStack() },
                    onDeckDeletedHandled = viewModel::onDeckDeletedHandled,
                    onTitleChange = viewModel::onTitleChange,
                    onDescriptionChange = viewModel::onDescriptionChange,
                    onSaveDeck = viewModel::onSaveDeck,
                    onDismissEditor = viewModel::onDismissEditor,
                    onOperationErrorShown = viewModel::onOperationErrorShown,
                )
            }

            composable(
                route = RecallKitRoutes.FLASHCARD_EDITOR_PATTERN,
                arguments = listOf(
                    navArgument(RecallKitRoutes.ARG_DECK_ID) {
                        type = NavType.StringType
                    },
                    navArgument(RecallKitRoutes.ARG_FLASHCARD_ID) {
                        type = NavType.StringType
                        defaultValue = RecallKitRoutes.DEFAULT_FLASHCARD_ID
                    },
                ),
            ) { backStackEntry ->
                val deckId = RecallKitRoutes.parsePositiveId(
                    backStackEntry.arguments?.getString(RecallKitRoutes.ARG_DECK_ID),
                ) ?: -1L
                val flashcardId = RecallKitRoutes.parsePositiveId(
                    backStackEntry.arguments?.getString(RecallKitRoutes.ARG_FLASHCARD_ID),
                )
                val isEditing = flashcardId != null
                val viewModel: FlashcardEditorViewModel = viewModel(
                    factory = viewModelFactory {
                        initializer {
                            FlashcardEditorViewModel(
                                deckId = deckId,
                                flashcardId = flashcardId,
                                getDeckUseCase = container.getDeckUseCase,
                                getFlashcardUseCase = container.getFlashcardUseCase,
                                createFlashcardUseCase = container.createFlashcardUseCase,
                                updateFlashcardUseCase = container.updateFlashcardUseCase,
                            )
                        }
                    },
                )
                val uiState = viewModel.uiState.collectAsStateWithLifecycle().value
                FlashcardEditorScreen(
                    uiState = uiState,
                    isEditing = isEditing,
                    onBackClick = { navController.popBackStack() },
                    onRetry = viewModel::onRetry,
                    onQuestionChange = viewModel::onQuestionChange,
                    onAnswerChange = viewModel::onAnswerChange,
                    onSave = viewModel::onSave,
                    onSaved = { navController.popBackStack() },
                    onSavedHandled = viewModel::onSavedHandled,
                )
            }

            composable(
                route = RecallKitRoutes.FLASHCARD_STUDY_PATTERN,
                arguments = listOf(
                    navArgument(RecallKitRoutes.ARG_DECK_ID) {
                        type = NavType.StringType
                    },
                ),
            ) { backStackEntry ->
                val deckId = RecallKitRoutes.parsePositiveId(
                    backStackEntry.arguments?.getString(RecallKitRoutes.ARG_DECK_ID),
                ) ?: -1L
                val viewModel: FlashcardStudyViewModel = viewModel(
                    factory = viewModelFactory {
                        initializer {
                            FlashcardStudyViewModel(
                                deckId = deckId,
                                getDeckUseCase = container.getDeckUseCase,
                                getFlashcardsUseCase = container.getFlashcardsUseCase,
                            )
                        }
                    },
                )
                val uiState = viewModel.uiState.collectAsStateWithLifecycle().value
                FlashcardStudyScreen(
                    uiState = uiState,
                    onBackClick = { navController.popBackStack() },
                    onRetry = viewModel::onRetry,
                    onToggleAnswer = viewModel::onToggleAnswer,
                    onPreviousCard = viewModel::onPreviousCard,
                    onNextCard = viewModel::onNextCard,
                    onDone = { navController.popBackStack() },
                    onAddCardClick = {
                        if (deckId > 0L) {
                            navController.navigate(RecallKitRoutes.flashcardEditor(deckId))
                        }
                    },
                )
            }

            composable(route = RecallKitRoutes.REVIEW_QUEUE) {
                val viewModel: ReviewQueueViewModel = viewModel(
                    factory = viewModelFactory {
                        initializer {
                            ReviewQueueViewModel(
                                getDueFlashcardsUseCase = container.getDueFlashcardsUseCase,
                                getReviewSummaryUseCase = container.getReviewSummaryUseCase,
                            )
                        }
                    },
                )
                val uiState = viewModel.uiState.collectAsStateWithLifecycle().value
                ReviewQueueScreen(
                    uiState = uiState,
                    onBackClick = { navController.popBackStack() },
                    onRetry = viewModel::onRetry,
                    onStartReviewClick = {
                        navController.navigate(RecallKitRoutes.reviewSession())
                    },
                    onHistoryClick = {
                        navController.navigate(RecallKitRoutes.reviewHistory())
                    },
                )
            }

            composable(route = RecallKitRoutes.REVIEW_SESSION) {
                val viewModel: ReviewSessionViewModel = viewModel(
                    factory = viewModelFactory {
                        initializer {
                            ReviewSessionViewModel(
                                getDueFlashcardsUseCase = container.getDueFlashcardsUseCase,
                                submitReviewUseCase = container.submitReviewUseCase,
                            )
                        }
                    },
                )
                val uiState = viewModel.uiState.collectAsStateWithLifecycle().value
                ReviewSessionScreen(
                    uiState = uiState,
                    onBackClick = { navController.popBackStack() },
                    onRetry = viewModel::onRetry,
                    onRevealAnswer = viewModel::onRevealAnswer,
                    onRatingSelected = viewModel::onRatingSelected,
                    onDone = {
                        navController.navigate(RecallKitRoutes.DASHBOARD) {
                            popUpTo(RecallKitRoutes.DASHBOARD) { inclusive = false }
                            launchSingleTop = true
                        }
                    },
                    onHistoryClick = {
                        navController.navigate(RecallKitRoutes.reviewHistory())
                    },
                )
            }

            composable(route = RecallKitRoutes.REVIEW_HISTORY) {
                val viewModel: ReviewHistoryViewModel = viewModel(
                    factory = viewModelFactory {
                        initializer {
                            ReviewHistoryViewModel(
                                getReviewHistoryUseCase = container.getReviewHistoryUseCase,
                            )
                        }
                    },
                )
                val uiState = viewModel.uiState.collectAsStateWithLifecycle().value
                ReviewHistoryScreen(
                    uiState = uiState,
                    onBackClick = { navController.popBackStack() },
                    onRetry = viewModel::onRetry,
                )
            }

            composable(route = RecallKitRoutes.DOCUMENTS) {
                val viewModel: DocumentListViewModel = viewModel(
                    factory = viewModelFactory {
                        initializer {
                            DocumentListViewModel(
                                getDocumentsUseCase = container.getDocumentsUseCase,
                                importDocumentUseCase = container.importDocumentUseCase,
                                deleteDocumentUseCase = container.deleteDocumentUseCase,
                            )
                        }
                    },
                )
                val uiState = viewModel.uiState.collectAsStateWithLifecycle().value
                DocumentListScreen(
                    uiState = uiState,
                    onBackClick = { navController.popBackStack() },
                    onRetry = viewModel::onRetry,
                    onImportDocument = viewModel::onImportDocument,
                    onDocumentClick = { document ->
                        navController.navigate(RecallKitRoutes.documentReader(document.id))
                    },
                    onDeleteRequest = viewModel::onDeleteRequest,
                    onDismissDelete = viewModel::onDismissDelete,
                    onConfirmDelete = viewModel::onConfirmDelete,
                    onNoticeShown = viewModel::onNoticeShown,
                )
            }

            composable(
                route = RecallKitRoutes.PDF_READER_PATTERN,
                arguments = listOf(
                    navArgument(RecallKitRoutes.ARG_DOCUMENT_ID) {
                        type = NavType.StringType
                    },
                ),
            ) { backStackEntry ->
                val documentId = RecallKitRoutes.parsePositiveId(
                    backStackEntry.arguments?.getString(RecallKitRoutes.ARG_DOCUMENT_ID),
                ) ?: -1L
                val viewModel: PdfReaderViewModel = viewModel(
                    factory = viewModelFactory {
                        initializer {
                            PdfReaderViewModel(
                                documentId = documentId,
                                getDocumentUseCase = container.getDocumentUseCase,
                                getDocumentFileUseCase = container.getDocumentFileUseCase,
                                updateReadingProgressUseCase = container.updateReadingProgressUseCase,
                                updatePageCountUseCase = container.updatePageCountUseCase,
                                renderer = container.pdfDocumentRenderer,
                            )
                        }
                    },
                )
                val uiState = viewModel.uiState.collectAsStateWithLifecycle().value
                PdfReaderScreen(
                    uiState = uiState,
                    onBackClick = { navController.popBackStack() },
                    onRetry = viewModel::onRetry,
                    onPreviousPage = viewModel::onPreviousPage,
                    onNextPage = viewModel::onNextPage,
                    onPageVisible = viewModel::onPageVisible,
                    onRenderPage = { pageIndex, width -> viewModel.renderPage(pageIndex, width) },
                )
            }

            composable(route = RecallKitRoutes.QUIZ_CENTER) {
                val viewModel: QuizCenterViewModel = viewModel(
                    factory = viewModelFactory {
                        initializer {
                            QuizCenterViewModel(
                                getQuizDecksUseCase = container.getQuizDecksUseCase,
                            )
                        }
                    },
                )
                val uiState = viewModel.uiState.collectAsStateWithLifecycle().value
                QuizCenterScreen(
                    uiState = uiState,
                    onBackClick = { navController.popBackStack() },
                    onRetry = viewModel::onRetry,
                    onSelectDeck = viewModel::onSelectDeck,
                    onIncrementQuestionCount = viewModel::onIncrementQuestionCount,
                    onDecrementQuestionCount = viewModel::onDecrementQuestionCount,
                    onStartQuiz = { deckId, questionCount ->
                        navController.navigate(
                            RecallKitRoutes.quizSession(deckId, questionCount),
                        )
                    },
                    onHistoryClick = {
                        navController.navigate(RecallKitRoutes.quizHistory())
                    },
                    onStatisticsClick = {
                        navController.navigate(RecallKitRoutes.statistics())
                    },
                )
            }

            composable(
                route = RecallKitRoutes.QUIZ_SESSION_PATTERN,
                arguments = listOf(
                    navArgument(RecallKitRoutes.ARG_DECK_ID) {
                        type = NavType.StringType
                    },
                    navArgument(RecallKitRoutes.ARG_QUESTION_COUNT) {
                        type = NavType.StringType
                        defaultValue = RecallKitRoutes.DEFAULT_QUESTION_COUNT.toString()
                    },
                ),
            ) { backStackEntry ->
                val deckId = RecallKitRoutes.parsePositiveId(
                    backStackEntry.arguments?.getString(RecallKitRoutes.ARG_DECK_ID),
                ) ?: -1L
                val questionCount = RecallKitRoutes.parseQuestionCount(
                    backStackEntry.arguments?.getString(RecallKitRoutes.ARG_QUESTION_COUNT),
                ) ?: -1
                val viewModel: QuizSessionViewModel = viewModel(
                    factory = viewModelFactory {
                        initializer {
                            QuizSessionViewModel(
                                deckId = deckId,
                                questionCount = questionCount,
                                generateQuizUseCase = container.generateQuizUseCase,
                                saveQuizAttemptUseCase = container.saveQuizAttemptUseCase,
                            )
                        }
                    },
                )
                val uiState = viewModel.uiState.collectAsStateWithLifecycle().value
                QuizSessionScreen(
                    uiState = uiState,
                    onBackClick = { navController.popBackStack() },
                    onRetryLoad = viewModel::retryLoad,
                    onSelectOption = viewModel::onSelectOption,
                    onNext = viewModel::onNext,
                    onRetrySave = viewModel::retrySave,
                    onRestart = viewModel::restartQuiz,
                    onHistoryClick = {
                        navController.navigate(RecallKitRoutes.quizHistory())
                    },
                    onBackToCenterClick = {
                        navController.navigate(RecallKitRoutes.quizCenter()) {
                            popUpTo(RecallKitRoutes.DASHBOARD) { inclusive = false }
                            launchSingleTop = true
                        }
                    },
                )
            }

            composable(route = RecallKitRoutes.QUIZ_HISTORY) {
                val viewModel: QuizHistoryViewModel = viewModel(
                    factory = viewModelFactory {
                        initializer {
                            QuizHistoryViewModel(
                                getQuizHistoryUseCase = container.getQuizHistoryUseCase,
                            )
                        }
                    },
                )
                val uiState = viewModel.uiState.collectAsStateWithLifecycle().value
                QuizHistoryScreen(
                    uiState = uiState,
                    onBackClick = { navController.popBackStack() },
                    onRetry = viewModel::onRetry,
                    onAttemptClick = { attemptId ->
                        navController.navigate(RecallKitRoutes.quizAttemptDetail(attemptId))
                    },
                )
            }

            composable(
                route = RecallKitRoutes.QUIZ_ATTEMPT_DETAIL_PATTERN,
                arguments = listOf(
                    navArgument(RecallKitRoutes.ARG_ATTEMPT_ID) {
                        type = NavType.StringType
                    },
                ),
            ) { backStackEntry ->
                val attemptId = RecallKitRoutes.parsePositiveId(
                    backStackEntry.arguments?.getString(RecallKitRoutes.ARG_ATTEMPT_ID),
                ) ?: -1L
                val viewModel: QuizAttemptDetailViewModel = viewModel(
                    factory = viewModelFactory {
                        initializer {
                            QuizAttemptDetailViewModel(
                                attemptId = attemptId,
                                getQuizAttemptDetailUseCase = container.getQuizAttemptDetailUseCase,
                            )
                        }
                    },
                )
                val uiState = viewModel.uiState.collectAsStateWithLifecycle().value
                QuizAttemptDetailScreen(
                    uiState = uiState,
                    onBackClick = { navController.popBackStack() },
                    onRetry = viewModel::onRetry,
                    onBackToHistoryClick = {
                        navController.navigate(RecallKitRoutes.quizHistory()) {
                            popUpTo(RecallKitRoutes.DASHBOARD) { inclusive = false }
                            launchSingleTop = true
                        }
                    },
                )
            }

            composable(
                route = RecallKitRoutes.SEARCH_PATTERN,
                arguments = listOf(
                    navArgument(RecallKitRoutes.ARG_DECK_ID) {
                        type = NavType.StringType
                        defaultValue = RecallKitRoutes.DEFAULT_SEARCH_DECK_ID
                    },
                ),
            ) { backStackEntry ->
                val scopedDeckId = RecallKitRoutes.parsePositiveId(
                    backStackEntry.arguments?.getString(RecallKitRoutes.ARG_DECK_ID),
                )
                val viewModel: SearchViewModel = viewModel(
                    factory = viewModelFactory {
                        initializer {
                            SearchViewModel(
                                deckId = scopedDeckId,
                                searchUseCase = container.searchUseCase,
                                getDeckUseCase = container.getDeckUseCase,
                            )
                        }
                    },
                )
                val uiState = viewModel.uiState.collectAsStateWithLifecycle().value
                SearchScreen(
                    uiState = uiState,
                    onBackClick = { navController.popBackStack() },
                    onQueryChange = viewModel::onQueryChange,
                    onRetry = viewModel::onRetry,
                    onDeckClick = { summary ->
                        navController.navigate(RecallKitRoutes.deckDetails(summary.deck.id))
                    },
                    onCardClick = { match ->
                        navController.navigate(
                            RecallKitRoutes.flashcardEditor(
                                deckId = match.flashcard.deckId,
                                flashcardId = match.flashcard.id,
                            ),
                        )
                    },
                )
            }

            composable(route = RecallKitRoutes.SETTINGS) {
                val viewModel: SettingsViewModel = viewModel(
                    factory = viewModelFactory {
                        initializer {
                            SettingsViewModel(
                                getSettingsUseCase = container.getSettingsUseCase,
                                setLanguageUseCase = container.setLanguageUseCase,
                                setThemeUseCase = container.setThemeUseCase,
                                createBackupUseCase = container.createBackupUseCase,
                                prepareRestoreUseCase = container.prepareRestoreUseCase,
                                applyRestoreUseCase = container.applyRestoreUseCase,
                                cancelRestoreUseCase = container.cancelRestoreUseCase,
                                appVersion = com.berlin2100.recallkit.BuildConfig.VERSION_NAME,
                            )
                        }
                    },
                )
                val uiState = viewModel.uiState.collectAsStateWithLifecycle().value
                SettingsScreen(
                    uiState = uiState,
                    onBackClick = { navController.popBackStack() },
                    onRetry = viewModel::onRetry,
                    onLanguageSelected = viewModel::onLanguageSelected,
                    onThemeSelected = viewModel::onThemeSelected,
                    onBackupRequested = viewModel::onBackupRequested,
                    onRestoreRequested = viewModel::onRestoreRequested,
                    onConfirmRestore = viewModel::onConfirmRestore,
                    onCancelRestore = viewModel::onCancelRestore,
                    onNoticeDismissed = viewModel::onNoticeDismissed,
                    onBackupPickerFailed = viewModel::onBackupPickerFailed,
                    onRestorePickerFailed = viewModel::onRestorePickerFailed,
                )
            }

            composable(route = RecallKitRoutes.STATISTICS) {
                val viewModel: StatisticsViewModel = viewModel(
                    factory = viewModelFactory {
                        initializer {
                            StatisticsViewModel(
                                getStatisticsUseCase = container.getStatisticsUseCase,
                            )
                        }
                    },
                )
                val uiState = viewModel.uiState.collectAsStateWithLifecycle().value
                StatisticsScreen(
                    uiState = uiState,
                    onBackClick = { navController.popBackStack() },
                    onRetry = viewModel::onRetry,
                    onQuizAttemptClick = { attemptId ->
                        navController.navigate(RecallKitRoutes.quizAttemptDetail(attemptId))
                    },
                )
            }
        }

        StartupAnimationHost(modifier = Modifier.matchParentSize())
    }
}
