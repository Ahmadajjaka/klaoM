package com.example

import android.graphics.Bitmap
import android.net.Uri
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.core.*
import com.example.data.*
import com.example.database.*
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream

private const val TAG = "MoallemViewModel"

sealed interface AiStreamState {
    data object Idle : AiStreamState
    data object Loading : AiStreamState
    data class Streaming(val text: String) : AiStreamState
    data class Error(
        val message: String,
        val failedModelId: String? = null,
        val suggestedModelId: String? = null,
    ) : AiStreamState
}

sealed interface DocumentOcrState {
    data object Idle : DocumentOcrState
    data object Scanning : DocumentOcrState
    data class Success(val result: DocumentOcrResult) : DocumentOcrState
    data class Error(val message: String) : DocumentOcrState
}

sealed interface ExamGenState {
    data object Idle : ExamGenState
    data object Generating : ExamGenState
    data class Success(val examId: Long, val title: String) : ExamGenState
    data class Error(val message: String) : ExamGenState
}

sealed interface GradingAiState {
    data object Idle : GradingAiState
    data object Analyzing : GradingAiState
    data class Ready(val sessionId: Long) : GradingAiState
    data class Error(val message: String) : GradingAiState
}

sealed interface AnswerKeyExtractState {
    data object Idle : AnswerKeyExtractState
    data object Extracting : AnswerKeyExtractState
    data class Ready(val items: List<ReferenceAnswerItem>) : AnswerKeyExtractState
    data class Error(val message: String) : AnswerKeyExtractState
}

sealed interface TemplateLearnState {
    data object Idle : TemplateLearnState
    data class Analyzing(val sourceName: String) : TemplateLearnState
    data class Ready(val blueprint: LearnedTemplateBlueprint) : TemplateLearnState
    data class Error(val message: String) : TemplateLearnState
}

enum class ExtractionApprovalStatus {
    PENDING,
    APPROVED,
    REJECTED,
}

data class ExtractedBookQuestionItem(
    val question: ExtractedBookQuestion,
    val status: ExtractionApprovalStatus = ExtractionApprovalStatus.PENDING,
)

sealed interface BookExtractionProgress {
    data object Idle : BookExtractionProgress
    data class Extracting(
        val currentStep: Int,
        val totalSteps: Int,
        val activePageNumber: Int,
    ) : BookExtractionProgress
    data object Done : BookExtractionProgress
    data class Error(val message: String) : BookExtractionProgress
}

data class BookExtractionUiState(
    val session: LoadedBookSession? = null,
    val progress: BookExtractionProgress = BookExtractionProgress.Idle,
    val pageExtractedTexts: Map<Int, String> = emptyMap(),
    val questions: List<ExtractedBookQuestionItem> = emptyList(),
)

data class NotificationItem(
    val id: String,
    val title: String,
    val detail: String,
    val category: String, // CLASS, EXAM, TASK, GRADING, BACKUP, STORAGE
    val urgent: Boolean = false,
)

class MoallemViewModel(
    val container: AppContainer,
    val currentUserId: String,
) : ViewModel() {

    private val repo = container.repository
    private val prefsRepo = container.preferences
    private val ai = container.aiEngine
    private val adminRepo = container.adminEntitlementRepo

    val isAdmin: StateFlow<Boolean> = Firebase.auth.authStateFlow()
        .map { user -> adminRepo.isUserAdmin(user) }
        .stateIn(
            viewModelScope,
            SharingStarted.WhileSubscribed(5000),
            adminRepo.isUserAdmin(Firebase.auth.currentUser),
        )

    val aiConfig: StateFlow<AiSettingsConfig> = adminRepo.observeAiSettings()
        .catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            emit(AiSettingsConfig())
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), AiSettingsConfig())

    val userEntitlement: StateFlow<UserEntitlementDoc?> = adminRepo.observeUserEntitlement(currentUserId)
        .catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            emit(null)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    val isAccountBannedForCurrentUser: StateFlow<Boolean> = combine(userEntitlement, isAdmin) { doc, admin ->
        !admin && (doc?.accountBanned == true)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)

    val isAiBlockedForCurrentUser: StateFlow<Boolean> = combine(userEntitlement, isAdmin) { doc, admin ->
        !admin && (doc?.aiBlocked == true || doc?.accountBanned == true)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)

    val adminUsersList: StateFlow<List<UserEntitlementDoc>> = adminRepo.observeAllUsersForAdmin()
        .catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            emit(emptyList())
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val adminSyncError: StateFlow<String?> = adminRepo.adminSyncError

    private val _isAdminSaving = MutableStateFlow(false)
    val isAdminSaving: StateFlow<Boolean> = _isAdminSaving.asStateFlow()

    private val _adminLastSuccessMsg = MutableStateFlow<String?>(null)
    val adminLastSuccessMsg: StateFlow<String?> = _adminLastSuccessMsg.asStateFlow()

    private val _proUpgradeReason = MutableStateFlow<String?>(null)
    val proUpgradeReason: StateFlow<String?> = _proUpgradeReason.asStateFlow()

    private val _showAdminFingerprintsDialog = MutableStateFlow(false)
    val showAdminFingerprintsDialog: StateFlow<Boolean> = _showAdminFingerprintsDialog.asStateFlow()

    val preferences: StateFlow<AppPreferences> = prefsRepo.preferences.stateIn(
        viewModelScope, SharingStarted.WhileSubscribed(5000), AppPreferences()
    )
    val profiles: StateFlow<List<TeacherProfileEntity>> = repo.profiles.stateIn(
        viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList()
    )
    val curricula: StateFlow<List<CurriculumEntity>> = repo.curricula.stateIn(
        viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList()
    )
    val classes: StateFlow<List<SchoolClassEntity>> = repo.classes.stateIn(
        viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList()
    )
    val allStudents: StateFlow<List<StudentEntity>> = repo.allStudents.stateIn(
        viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList()
    )
    val allAttendance: StateFlow<List<AttendanceRecordEntity>> = repo.allAttendance.stateIn(
        viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList()
    )
    val allCategories: StateFlow<List<AssessmentCategoryEntity>> = repo.allCategories.stateIn(
        viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList()
    )
    val allGrades: StateFlow<List<GradeEntryEntity>> = repo.allGrades.stateIn(
        viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList()
    )
    val gradeAuditLogs: StateFlow<List<GradeAuditLogEntity>> = repo.gradeAuditLogs.stateIn(
        viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList()
    )
    val questions: StateFlow<List<QuestionBankEntity>> = repo.questions.stateIn(
        viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList()
    )
    val exams: StateFlow<List<ExamPaperEntity>> = repo.exams.stateIn(
        viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList()
    )
    val examTemplates: StateFlow<List<ExamTemplateEntity>> = repo.examTemplates.stateIn(
        viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList()
    )
    val gradingSessions: StateFlow<List<GradingSessionEntity>> = repo.gradingSessions.stateIn(
        viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList()
    )
    val conversations: StateFlow<List<AiConversationEntity>> = repo.conversations.stateIn(
        viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList()
    )
    val libraryResources: StateFlow<List<LibraryResourceEntity>> = repo.libraryResources.stateIn(
        viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList()
    )
    val documents: StateFlow<List<DocumentItemEntity>> = repo.documents.stateIn(
        viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList()
    )
    val scheduleEvents: StateFlow<List<ScheduleEventEntity>> = repo.scheduleEvents.stateIn(
        viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList()
    )
    val auditEvents: StateFlow<List<AuditEventEntity>> = repo.auditEvents.stateIn(
        viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList()
    )

    val activeProfile: StateFlow<TeacherProfileEntity?> = profiles.map { list ->
        list.firstOrNull { it.isActive } ?: list.firstOrNull()
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    private val _selectedConversationId = MutableStateFlow<Long?>(null)
    val selectedConversationId: StateFlow<Long?> = _selectedConversationId.asStateFlow()

    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    val activeMessages: StateFlow<List<AiMessageEntity>> = _selectedConversationId.flatMapLatest { id ->
        if (id == null) flowOf(emptyList()) else repo.observeMessages(id)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _aiStreamState = MutableStateFlow<AiStreamState>(AiStreamState.Idle)
    val aiStreamState: StateFlow<AiStreamState> = _aiStreamState.asStateFlow()

    private val _examGenState = MutableStateFlow<ExamGenState>(ExamGenState.Idle)
    val examGenState: StateFlow<ExamGenState> = _examGenState.asStateFlow()

    private val _gradingAiState = MutableStateFlow<GradingAiState>(GradingAiState.Idle)
    val gradingAiState: StateFlow<GradingAiState> = _gradingAiState.asStateFlow()

    private val _toastMessage = MutableStateFlow<String?>(null)
    val toastMessage: StateFlow<String?> = _toastMessage.asStateFlow()

    val localModels: StateFlow<List<LocalAiModelEntity>> = container.localModelManager.models.stateIn(
        viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList()
    )

    val activeLocalModel: StateFlow<LocalAiModelEntity?> = localModels.map { list ->
        list.firstOrNull { it.isActive && it.status == "DOWNLOADED" }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    private val _folderBackups = MutableStateFlow<List<FolderBackupEntry>>(emptyList())
    val folderBackups: StateFlow<List<FolderBackupEntry>> = _folderBackups.asStateFlow()

    private val _backupBusy = MutableStateFlow(false)
    val backupBusy: StateFlow<Boolean> = _backupBusy.asStateFlow()

    private val _gatewayHealth = MutableStateFlow<GatewayHealthStatus?>(null)
    val gatewayHealth: StateFlow<GatewayHealthStatus?> = _gatewayHealth.asStateFlow()

    private val _gatewayModels = MutableStateFlow<List<GatewayModelInfo>>(MamoGatewayProtocol.INTERNAL_CAPABILITY_PROFILES)
    val gatewayModels: StateFlow<List<GatewayModelInfo>> = _gatewayModels.asStateFlow()

    private val _modelsFromServer = MutableStateFlow(false)
    val modelsFromServer: StateFlow<Boolean> = _modelsFromServer.asStateFlow()

    private val _modelsSyncMessage = MutableStateFlow("")
    val modelsSyncMessage: StateFlow<String> = _modelsSyncMessage.asStateFlow()

    private val _modelTestResults = MutableStateFlow<Map<String, ModelTestResult>>(emptyMap())
    val modelTestResults: StateFlow<Map<String, ModelTestResult>> = _modelTestResults.asStateFlow()

    private val _testingModelId = MutableStateFlow<String?>(null)
    val testingModelId: StateFlow<String?> = _testingModelId.asStateFlow()

    private val _localModelTestResult = MutableStateFlow<ModelTestResult?>(null)
    val localModelTestResult: StateFlow<ModelTestResult?> = _localModelTestResult.asStateFlow()

    private val _isTestingLocalModel = MutableStateFlow(false)
    val isTestingLocalModel: StateFlow<Boolean> = _isTestingLocalModel.asStateFlow()

    private val _adminAvailableModels = MutableStateFlow<List<String>>(emptyList())
    val adminAvailableModels: StateFlow<List<String>> = _adminAvailableModels.asStateFlow()

    private val _isFetchingAdminModels = MutableStateFlow(false)
    val isFetchingAdminModels: StateFlow<Boolean> = _isFetchingAdminModels.asStateFlow()

    private val _adminModelsFetchMsg = MutableStateFlow<String?>(null)
    val adminModelsFetchMsg: StateFlow<String?> = _adminModelsFetchMsg.asStateFlow()

    private val _adminModelTestResult = MutableStateFlow<ModelTestResult?>(null)
    val adminModelTestResult: StateFlow<ModelTestResult?> = _adminModelTestResult.asStateFlow()

    private val _isTestingAdminModel = MutableStateFlow(false)
    val isTestingAdminModel: StateFlow<Boolean> = _isTestingAdminModel.asStateFlow()

    private val _documentOcrState = MutableStateFlow<DocumentOcrState>(DocumentOcrState.Idle)
    val documentOcrState: StateFlow<DocumentOcrState> = _documentOcrState.asStateFlow()

    private val _templateLearnState = MutableStateFlow<TemplateLearnState>(TemplateLearnState.Idle)
    val templateLearnState: StateFlow<TemplateLearnState> = _templateLearnState.asStateFlow()

    private val _answerKeyExtractState = MutableStateFlow<AnswerKeyExtractState>(AnswerKeyExtractState.Idle)
    val answerKeyExtractState: StateFlow<AnswerKeyExtractState> = _answerKeyExtractState.asStateFlow()

    private val _mediaFootprintBytes = MutableStateFlow(ImageStorageOptimizer.calculateAppMediaFootprintBytes(container.appContext))
    val mediaFootprintBytes: StateFlow<Long> = _mediaFootprintBytes.asStateFlow()

    private val _bookExtractionState = MutableStateFlow(BookExtractionUiState())
    val bookExtractionState: StateFlow<BookExtractionUiState> = _bookExtractionState.asStateFlow()

    val deviceReadiness: StateFlow<DeviceAiReadiness> = MutableStateFlow(ai.inspectDeviceReadiness())

    val notifications: StateFlow<List<NotificationItem>> = combine(
        scheduleEvents,
        gradingSessions,
        preferences,
    ) { events, sessions, prefs ->
        val today = MoallemRepository.todayIso()
        val list = mutableListOf<NotificationItem>()
        events.filter { !it.isCompleted && it.dateIso < today }.forEach { ev ->
            list.add(NotificationItem("overdue_${ev.id}", "مهمة متأخرة: ${ev.title}", "${ev.dateIso} • ${ev.startTime}", "TASK", urgent = true))
        }
        events.filter { !it.isCompleted && it.dateIso == today }.forEach { ev ->
            list.add(NotificationItem("today_${ev.id}", "اليوم: ${ev.title}", "${ev.startTime} - ${ev.endTime}", if (ev.eventType == "EXAM") "EXAM" else "CLASS"))
        }
        val pendingApproval = sessions.count { !it.teacherApproved }
        if (pendingApproval > 0) {
            list.add(NotificationItem("grading_pending", "أوراق بانتظار اعتمادك ($pendingApproval)", "راجع نتائج التصحيح الذكي قبل ترحيلها للعلامات", "GRADING", urgent = true))
        }
        val weekMs = 7L * 24 * 60 * 60 * 1000
        if (prefs.lastBackupMs == 0L || System.currentTimeMillis() - prefs.lastBackupMs > weekMs) {
            list.add(NotificationItem("backup_reminder", "تذكير النسخ الاحتياطي", "احفظ نسخة احتياطية في مجلد الهاتف لحماية بيانات صفوفك وطلابك", "BACKUP"))
        }
        val readiness = ai.inspectDeviceReadiness()
        if (readiness.freeStorageGb < 1.0) {
            list.add(NotificationItem("low_storage", "انخفاض مساحة التخزين", "المساحة المتاحة %.2f GB فقط".format(readiness.freeStorageGb), "STORAGE", urgent = true))
        }
        list
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    init {
        viewModelScope.launch {
            repo.ensureBuiltInCurricula()
            repo.ensureBuiltInTemplates()
            container.localModelManager.ensureBuiltInCatalog()
            prefsRepo.ensureCloudflareProxyMigrated()
            val initialPrefs = prefsRepo.preferences.first()
            Firebase.auth.currentUser?.let { user ->
                adminRepo.ensureSignedInDocuments(user)
                if (adminRepo.isUserAdmin(user) && initialPrefs.showAdminFingerprintsOnLogin) {
                    _showAdminFingerprintsDialog.value = true
                }
            }
            val initialServerUrl = MamoGatewayProtocol.normalizeBaseUrl(initialPrefs.gatewayBaseUrl)
            container.mamoGateway.setBaseUrl(initialServerUrl)
            refreshGatewayStatusAndModels()
        }
        viewModelScope.launch {
            aiConfig
                .map { it.effectiveAiServerUrl() }
                .distinctUntilChanged()
                .collect { serverUrl ->
                    container.mamoGateway.setBaseUrl(serverUrl)
                    prefsRepo.setGatewayBaseUrl(serverUrl)
                }
        }
        viewModelScope.launch {
            aiConfig
                .map { it.effectiveChatModelId() to it.effectiveOcrModelId() }
                .distinctUntilChanged()
                .collect { (chatModel, ocrModel) ->
                    prefsRepo.setSelectedCloudModels(chatModel, ocrModel)
                }
        }
    }

    fun openAdminFingerprintsDialog() {
        _showAdminFingerprintsDialog.value = true
    }

    fun dismissAdminFingerprintsDialog() {
        _showAdminFingerprintsDialog.value = false
    }

    fun setShowAdminFingerprintsOnLogin(enabled: Boolean) = viewModelScope.launch {
        prefsRepo.setShowAdminFingerprintsOnLogin(enabled)
    }

    fun openProUpgradeSheet(reason: String = "") {
        _proUpgradeReason.value = reason
    }

    fun dismissProUpgradeSheet() {
        _proUpgradeReason.value = null
    }

    fun submitProUpgradeRequest(note: String) = viewModelScope.launch {
        val res = adminRepo.submitUpgradeRequest(currentUserId, note)
        res.fold(
            onSuccess = {
                showToast("تم إرسال طلب الترقية إلى الأدمن بنجاح")
            },
            onFailure = { e ->
                showToast("تعذر إرسال الطلب: ${e.localizedMessage ?: "تحقق من الاتصال"}")
            },
        )
    }

    fun refreshAdminPanelSync() = viewModelScope.launch {
        Firebase.auth.currentUser?.let { user ->
            adminRepo.ensureSignedInDocuments(user)
        }
        adminRepo.requestRefresh()
        showToast("تمت إعادة مزامنة بيانات لوحة التحكم")
    }

    fun clearAdminStatusMessages() {
        adminRepo.clearSyncError()
        _adminLastSuccessMsg.value = null
    }

    fun saveAdminAiSettings(config: AiSettingsConfig) = viewModelScope.launch {
        _isAdminSaving.value = true
        _adminLastSuccessMsg.value = null
        val res = adminRepo.saveAiSettings(config)
        _isAdminSaving.value = false
        res.fold(
            onSuccess = {
                prefsRepo.setSelectedCloudModels(config.effectiveChatModelId(), config.effectiveOcrModelId())
                _adminLastSuccessMsg.value = "تم حفظ الميزات والنماذج والأسعار والحصص فوراً ✓"
                showToast("تم حفظ إعدادات الذكاء والنماذج والأسعار على السحابة")
            },
            onFailure = { e ->
                showToast("فشل حفظ الإعدادات: ${e.localizedMessage ?: "تحقق من الصلاحيات"}")
            },
        )
    }

    fun fetchAdminServerModels(serverUrlOverride: String? = null) = viewModelScope.launch {
        if (!adminRepo.isUserAdmin(Firebase.auth.currentUser)) return@launch
        _isFetchingAdminModels.value = true
        _adminModelsFetchMsg.value = null
        val previousUrl = container.mamoGateway.getBaseUrl()
        val targetUrl = serverUrlOverride?.trim()?.takeIf { it.isNotBlank() }
            ?.let { MamoGatewayProtocol.normalizeBaseUrl(it) }
            ?: aiConfig.value.effectiveAiServerUrl()
        container.mamoGateway.setBaseUrl(targetUrl)
        val res = container.mamoGateway.fetchAdminModelIds()
        container.mamoGateway.setBaseUrl(previousUrl)
        _isFetchingAdminModels.value = false
        res.fold(
            onSuccess = { models ->
                _adminAvailableModels.value = models
                _adminModelsFetchMsg.value = "تم جلب ${models.size} نموذجاً متاحاً من الخادم بنجاح ✓"
            },
            onFailure = { e ->
                _adminModelsFetchMsg.value = e.message ?: "تعذر جلب قائمة النماذج من /models (يمكنك الاختيار من القائمة أو كتابة أي معرّف نموذج يدوياً)"
            },
        )
    }

    fun testAdminSelectedModel(modelId: String, serverUrlOverride: String? = null) = viewModelScope.launch {
        if (!adminRepo.isUserAdmin(Firebase.auth.currentUser)) return@launch
        _isTestingAdminModel.value = true
        _adminModelTestResult.value = null
        val previousUrl = container.mamoGateway.getBaseUrl()
        val targetUrl = serverUrlOverride?.trim()?.takeIf { it.isNotBlank() }
            ?.let { MamoGatewayProtocol.normalizeBaseUrl(it) }
            ?: aiConfig.value.effectiveAiServerUrl()
        container.mamoGateway.setBaseUrl(targetUrl)
        val effectiveModel = modelId.trim().ifBlank { MamoGatewayProtocol.DEFAULT_CHAT_MODEL_ID }
        val res = container.mamoGateway.testModel(
            modelId = effectiveModel,
            testPrompt = "مرحباً، أجب بجملة عربية واحدة قصيرة لتأكيد جاهزية هذا النموذج.",
        )
        container.mamoGateway.setBaseUrl(previousUrl)
        _isTestingAdminModel.value = false
        _adminModelTestResult.value = res
    }

    fun adminUpdateUser(
        targetUserId: String,
        tier: String,
        usageCount: Long,
        bonusCredits: Long,
        aiBlocked: Boolean,
        accountBanned: Boolean,
        upgradeStatus: String,
        upgradeNote: String,
    ) = viewModelScope.launch {
        _isAdminSaving.value = true
        _adminLastSuccessMsg.value = null
        val res = adminRepo.adminUpdateUserEntitlement(
            targetUserId = targetUserId,
            tier = tier,
            usageCount = usageCount,
            bonusCredits = bonusCredits,
            aiBlocked = aiBlocked,
            accountBanned = accountBanned,
            upgradeStatus = upgradeStatus,
            upgradeNote = upgradeNote,
        )
        _isAdminSaving.value = false
        res.fold(
            onSuccess = {
                _adminLastSuccessMsg.value = "تم تحديث حالة المستخدم وحصته وصلاحياته بنجاح ✓"
                showToast("تم تحديث صلاحيات وحصة المستخدم بنجاح")
            },
            onFailure = { e -> showToast("تعذر التحديث: ${e.localizedMessage ?: "خطأ"}") },
        )
    }

    private fun hasReadyLocalOnDeviceModel(): Boolean {
        val active = activeLocalModel.value ?: return false
        return active.localFilePath.isNotBlank() && File(active.localFilePath).exists()
    }

    private suspend fun ensureAiActionAllowed(
        feature: AiFeatureKind,
        willUseCloud: Boolean,
        onBlockedMessage: (String) -> Unit,
    ): Boolean {
        val config = aiConfig.value
        val entitlement = userEntitlement.value
        val admin = adminRepo.isUserAdmin(Firebase.auth.currentUser)

        if (!admin && entitlement?.accountBanned == true) {
            val msg = "تم حظر هذا الحساب بالكامل من قِبل الإدارة."
            onBlockedMessage(msg)
            showToast(msg)
            return false
        }
        if (!admin && entitlement?.aiBlocked == true) {
            val msg = "تم إيقاف ميزات الذكاء الاصطناعي لهذا الحساب من قِبل الإدارة. يمكنك متابعة إدارة الصفوف والدرجات محلياً."
            onBlockedMessage(msg)
            showToast(msg)
            return false
        }
        if (!willUseCloud) {
            if (!admin && !config.isFeatureEnabled(feature)) {
                val msg = "تم إيقاف ميزة «${feature.titleAr}» مؤقتاً من لوحة تحكم الإدارة."
                onBlockedMessage(msg)
                showToast(msg)
                return false
            }
            return true
        }
        return ensureCloudAiAccessAndConsume(feature, onBlockedMessage)
    }

    private suspend fun ensureCloudAiAccessAndConsume(
        feature: AiFeatureKind,
        onBlockedMessage: (String) -> Unit,
    ): Boolean {
        val config = aiConfig.value
        val entitlement = userEntitlement.value
        val admin = adminRepo.isUserAdmin(Firebase.auth.currentUser)

        return when (val decision = adminRepo.evaluateAccess(feature, config, entitlement, admin)) {
            is AiAccessDecision.Allowed -> {
                if (!decision.isUnlimitedAdmin) {
                    val currentCount = entitlement?.usageCount ?: 0L
                    adminRepo.incrementUsage(currentUserId, currentCount)
                }
                true
            }
            is AiAccessDecision.FeatureDisabledByAdmin -> {
                val msg = "تم إيقاف ميزة «${feature.titleAr}» مؤقتاً من لوحة تحكم الإدارة."
                onBlockedMessage(msg)
                showToast(msg)
                false
            }
            AiAccessDecision.AccountBannedByAdmin -> {
                val msg = "تم حظر هذا الحساب بالكامل من قِبل الإدارة."
                onBlockedMessage(msg)
                showToast(msg)
                false
            }
            AiAccessDecision.BlockedByAdmin -> {
                val msg = "تم إيقاف ميزات الذكاء الاصطناعي لهذا الحساب من قِبل الإدارة. يمكنك المتابعة بالعمل المحلي."
                onBlockedMessage(msg)
                showToast(msg)
                false
            }
            is AiAccessDecision.RequiresProUpgrade -> {
                val msg = "ميزة «${feature.titleAr}» متاحة في باقة مُعلِّم PRO (${config.subscriptionPrice} ${config.currencyCode})."
                _proUpgradeReason.value = msg
                onBlockedMessage(msg)
                false
            }
            is AiAccessDecision.QuotaExhausted -> {
                val msg = "استهلكت كامل الحصة المجانية (${decision.used}/${decision.limit}). قم بالترقية إلى PRO للمتابعة — بيانات صفوفك المحلية مفتوحة دائماً."
                _proUpgradeReason.value = msg
                onBlockedMessage(msg)
                false
            }
        }
    }

    fun consumeToast() {
        _toastMessage.value = null
    }

    fun showToast(msg: String) {
        _toastMessage.value = msg
    }

    fun updateGatewayBaseUrl(rawUrl: String) = viewModelScope.launch {
        val normalized = MamoGatewayProtocol.normalizeBaseUrl(rawUrl)
        prefsRepo.setGatewayBaseUrl(normalized)
        container.mamoGateway.setBaseUrl(normalized)
        showToast("تم تحديث عنوان خادم التطبيق وجارٍ فحص الاتصال...")
        refreshGatewayStatusAndModels()
    }

    fun refreshGatewayStatusAndModels() = viewModelScope.launch {
        val activeUrl = aiConfig.value.effectiveAiServerUrl().ifBlank { preferences.value.gatewayBaseUrl }
        container.mamoGateway.setBaseUrl(activeUrl)
        val health = container.mamoGateway.checkHealth()
        _gatewayHealth.value = health
        _gatewayModels.value = MamoGatewayProtocol.INTERNAL_CAPABILITY_PROFILES
        _modelsFromServer.value = health.isConnected
        _modelsSyncMessage.value = if (preferences.value.isArabic) health.messageAr else health.messageEn
    }

    private fun activeCloudChatModelId(): String =
        aiConfig.value.chatModelId.trim().ifBlank { preferences.value.selectedCloudProfileId }
            .ifBlank { MamoGatewayProtocol.DEFAULT_CHAT_MODEL_ID }

    private fun activeCloudOcrModelId(): String =
        aiConfig.value.ocrModelId.trim().ifBlank { preferences.value.selectedOcrProfileId }
            .ifBlank { MamoGatewayProtocol.DEFAULT_OCR_MODEL_ID }

    fun testGatewayModel(
        modelId: String = MamoGatewayProtocol.DEFAULT_CHAT_MODEL_ID,
        customPrompt: String = "مرحباً، أجب بجملة تعليمية قصيرة لتأكيد عملك.",
    ) = viewModelScope.launch {
        val resolvedModelId = if (modelId == MamoGatewayProtocol.DEFAULT_CHAT_MODEL_ID) {
            activeCloudChatModelId()
        } else {
            modelId
        }
        if (!ensureAiActionAllowed(AiFeatureKind.CHAT, willUseCloud = true) { msg ->
                _modelTestResults.value = _modelTestResults.value + (
                    modelId to ModelTestResult(
                        success = false,
                        requestedModelId = modelId,
                        actualModelId = "خادم مُعلِّم الذكي",
                        latencyMs = 0L,
                        responsePreview = "",
                        errorMessage = msg,
                    )
                )
            }
        ) return@launch
        _testingModelId.value = modelId
        val result = container.mamoGateway.testModel(resolvedModelId, customPrompt)
        _modelTestResults.value = _modelTestResults.value + (modelId to result)
        _testingModelId.value = null
        if (result.success) {
            showToast("نجح الاتصال بخادم مُعلِّم الذكي (${result.latencyMs} ms)")
        } else {
            showToast("تعذر الاتصال بالخادم: ${result.errorMessage ?: "خطأ"}")
        }
    }

    fun resetDocumentOcrState() {
        _documentOcrState.value = DocumentOcrState.Idle
    }

    fun runDocumentOcr(bitmap: Bitmap, scanModeLabel: String) = viewModelScope.launch {
        _documentOcrState.value = DocumentOcrState.Scanning
        if (!ensureAiActionAllowed(AiFeatureKind.OCR_GRADING, willUseCloud = true) { msg ->
                _documentOcrState.value = DocumentOcrState.Error(msg)
            }
        ) return@launch
        try {
            val ocrProfileId = activeCloudOcrModelId()
            val res = ai.scanDocumentOcr(bitmap, scanModeLabel, ocrProfileId)
            _documentOcrState.value = DocumentOcrState.Success(res)
            repo.logAudit("SMART_OCR_SCAN", "مسح $scanModeLabel (${res.latencyMs} ms)")
            showToast("تم استخراج النص بالذكاء الاصطناعي بنجاح")
        } catch (e: GatewayCallException) {
            Log.w(TAG, "OCR scan unavailable: ${e.message}")
            _documentOcrState.value = DocumentOcrState.Error(e.message)
        } catch (e: TimeoutCancellationException) {
            _documentOcrState.value = DocumentOcrState.Error("انتهت مهلة مسح الصورة. تأكد من الاتصال وحاول مجدداً.")
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "OCR scan failed: ${e.message}")
            _documentOcrState.value = DocumentOcrState.Error(e.message ?: "تعذر قراءة النص من الصورة")
        }
    }

    // Preferences Actions
    fun setArabic(isArabic: Boolean) = viewModelScope.launch { prefsRepo.setArabic(isArabic) }
    fun setThemeMode(mode: String) = viewModelScope.launch { prefsRepo.setThemeMode(mode) }
    fun setFontScale(scale: Float) = viewModelScope.launch { prefsRepo.setFontScale(scale) }
    fun setOnboardingCompleted(done: Boolean) = viewModelScope.launch { prefsRepo.setOnboardingCompleted(done) }
    fun setNotificationsEnabled(enabled: Boolean) = viewModelScope.launch { prefsRepo.setNotificationsEnabled(enabled) }
    fun setDefaultPassPct(pct: Double) = viewModelScope.launch { prefsRepo.setDefaultPassPercentage(pct) }
    fun setDefaultExamDuration(min: Int) = viewModelScope.launch { prefsRepo.setDefaultExamDuration(min) }
    fun setPreferredAiMode(mode: String) = viewModelScope.launch { prefsRepo.setPreferredAiMode(mode) }
    fun setAllowCloudAiFallback(allowed: Boolean) = viewModelScope.launch { prefsRepo.setAllowCloudAiFallback(allowed) }
    fun setAutoBackupWeekly(enabled: Boolean) = viewModelScope.launch { prefsRepo.setAutoBackupWeekly(enabled) }
    fun setDefaultQuestionLanguage(languageCode: String) = viewModelScope.launch {
        prefsRepo.setDefaultQuestionLanguage(languageCode)
    }
    fun setDefaultNumeralStyle(styleCode: String) = viewModelScope.launch {
        prefsRepo.setDefaultNumeralStyle(styleCode)
    }
    fun setPinLock(enabled: Boolean, pin: String?) = viewModelScope.launch {
        prefsRepo.setPinLock(enabled, pin)
        showToast(if (enabled) "تم تفعيل قفل التطبيق برمز PIN" else "تم تعطيل رمز PIN")
    }
    fun verifyPin(rawPin: String): Boolean = prefsRepo.verifyPin(rawPin, preferences.value.pinHash)

    // Exam Templates & AI Style Learning
    fun resetTemplateLearnState() {
        _templateLearnState.value = TemplateLearnState.Idle
    }

    fun analyzeTemplateSampleUri(uri: Uri) = viewModelScope.launch {
        val fileName = withContext(Dispatchers.IO) {
            DocumentSampleReader.resolveDisplayName(container.appContext, uri)
        }
        _templateLearnState.value = TemplateLearnState.Analyzing(fileName)
        if (!ensureAiActionAllowed(AiFeatureKind.TEMPLATE_CLONE, willUseCloud = true) { msg ->
                _templateLearnState.value = TemplateLearnState.Error(msg)
            }
        ) return@launch
        try {
            val sample = withContext(Dispatchers.IO) {
                DocumentSampleReader.loadTemplateSample(container.appContext, uri)
            }
            val blueprint = ai.learnTemplateFromSample(
                sampleText = sample.extractedText,
                sampleBitmaps = sample.previewBitmaps,
                fileName = sample.fileName,
                ocrModelId = activeCloudOcrModelId(),
                chatModelId = activeCloudChatModelId(),
            )
            _templateLearnState.value = TemplateLearnState.Ready(blueprint)
            showToast("تم تحليل أسلوب النموذج الجاهز — يمكنك تعديله وحفظه في مكتبة القوالب")
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Template sample analysis failed: ${e.message}")
            _templateLearnState.value = TemplateLearnState.Error(e.message ?: "تعذر تحليل النموذج المرفوع")
        }
    }

    fun analyzeTemplateSampleBitmap(bitmap: Bitmap, label: String = "نموذج ممسوح بالكاميرا") = viewModelScope.launch {
        _templateLearnState.value = TemplateLearnState.Analyzing(label)
        if (!ensureAiActionAllowed(AiFeatureKind.TEMPLATE_CLONE, willUseCloud = true) { msg ->
                _templateLearnState.value = TemplateLearnState.Error(msg)
            }
        ) return@launch
        try {
            val blueprint = ai.learnTemplateFromSample(
                sampleText = null,
                sampleBitmaps = listOf(bitmap),
                fileName = label,
                ocrModelId = activeCloudOcrModelId(),
                chatModelId = activeCloudChatModelId(),
            )
            _templateLearnState.value = TemplateLearnState.Ready(blueprint)
            showToast("تم تحليل صورة النموذج الجاهز بنجاح")
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Template bitmap analysis failed: ${e.message}")
            _templateLearnState.value = TemplateLearnState.Error(e.message ?: "تعذر تحليل صورة النموذج")
        }
    }

    fun analyzeTemplateSampleText(pastedText: String, title: String = "نموذج نصي") = viewModelScope.launch {
        if (pastedText.isBlank()) {
            showToast("أدخل نص النموذج أولاً")
            return@launch
        }
        _templateLearnState.value = TemplateLearnState.Analyzing(title)
        if (!ensureAiActionAllowed(AiFeatureKind.TEMPLATE_CLONE, willUseCloud = true) { msg ->
                _templateLearnState.value = TemplateLearnState.Error(msg)
            }
        ) return@launch
        try {
            val blueprint = ai.learnTemplateFromSample(
                sampleText = pastedText,
                sampleBitmaps = emptyList(),
                fileName = title,
                ocrModelId = activeCloudOcrModelId(),
                chatModelId = activeCloudChatModelId(),
            )
            _templateLearnState.value = TemplateLearnState.Ready(blueprint)
            showToast("تم استخلاص بصمة الأسلوب والهيكل من النص")
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            _templateLearnState.value = TemplateLearnState.Error(e.message ?: "تعذر تحليل النص")
        }
    }

    fun saveExamTemplate(template: ExamTemplateEntity) = viewModelScope.launch {
        repo.saveExamTemplate(template)
        _templateLearnState.value = TemplateLearnState.Idle
        showToast("تم حفظ القالب «${template.name}» في مكتبة القوالب")
    }

    fun deleteExamTemplate(id: Long) = viewModelScope.launch {
        repo.deleteExamTemplate(id)
        showToast("تم حذف القالب")
    }

    // Book / PDF / Image Multi-Page Question Extraction & Teacher Approval
    fun loadBookPdfUri(uri: Uri) = viewModelScope.launch {
        try {
            val session = withContext(Dispatchers.IO) {
                DocumentSampleReader.loadBookPdf(container.appContext, uri)
            }
            _bookExtractionState.value = BookExtractionUiState(session = session)
            showToast("تم تحميل الكتاب (${session.totalPages} صفحة)")
        } catch (e: Exception) {
            showToast("تعذر فتح ملف PDF: ${e.message ?: "خطأ"}")
        }
    }

    fun loadBookImageUris(uris: List<Uri>) = viewModelScope.launch {
        if (uris.isEmpty()) return@launch
        try {
            val session = withContext(Dispatchers.IO) {
                DocumentSampleReader.loadBookImages(container.appContext, uris)
            }
            _bookExtractionState.value = BookExtractionUiState(session = session)
            showToast("تم تحميل ${session.totalPages} صفحة من الصور")
        } catch (e: Exception) {
            showToast("تعذر تحميل الصور: ${e.message ?: "خطأ"}")
        }
    }

    fun loadBookCameraBitmap(bitmap: Bitmap) = viewModelScope.launch {
        val session = withContext(Dispatchers.IO) {
            DocumentSampleReader.loadSingleBookBitmap(bitmap)
        }
        _bookExtractionState.value = BookExtractionUiState(session = session)
        showToast("تم التقاط صفحة الكتاب للفحص")
    }

    fun clearBookSession() {
        _bookExtractionState.value = BookExtractionUiState()
    }

    fun runBookQuestionExtraction(
        pageRangeInput: String,
        focusIdeas: String,
        subject: String,
        gradeLevel: String,
        questionTypes: List<String>,
        questionLanguage: String,
        numeralStyle: String,
        questionsPerPage: Int,
    ) = viewModelScope.launch {
        val session = _bookExtractionState.value.session
        if (session == null) {
            showToast("ارفع ملف PDF أو صور الكتاب أولاً")
            return@launch
        }
        val targetPages = NumeralFormatter.parsePageRange(pageRangeInput, session.totalPages)
        if (targetPages.isEmpty()) {
            showToast("نطاق الصفحات المحدد غير صالح (إجمالي الصفحات: ${session.totalPages})")
            return@launch
        }
        val ocrModel = activeCloudOcrModelId()
        val chatModel = activeCloudChatModelId()

        val accumulatedTexts = _bookExtractionState.value.pageExtractedTexts.toMutableMap()
        val keptOtherPages = _bookExtractionState.value.questions
            .filter { it.question.pageNumber !in targetPages }
            .toMutableList()

        _bookExtractionState.value = _bookExtractionState.value.copy(
            progress = BookExtractionProgress.Extracting(0, targetPages.size, targetPages.first()),
        )

        if (!ensureAiActionAllowed(AiFeatureKind.BOOK_EXTRACTOR, willUseCloud = true) { msg ->
                _bookExtractionState.value = _bookExtractionState.value.copy(
                    progress = BookExtractionProgress.Error(msg),
                )
            }
        ) return@launch

        try {
            targetPages.forEachIndexed { idx, pageNum ->
                _bookExtractionState.value = _bookExtractionState.value.copy(
                    progress = BookExtractionProgress.Extracting(idx + 1, targetPages.size, pageNum),
                )
                val cachedText = accumulatedTexts[pageNum]
                val pageBitmap = if (cachedText.isNullOrBlank()) {
                    withContext(Dispatchers.IO) {
                        DocumentSampleReader.loadPageBitmap(container.appContext, session, pageNum)
                    }
                } else null

                val res = ai.extractQuestionsFromPage(
                    pageNumber = pageNum,
                    pageBitmap = pageBitmap,
                    cachedPageText = cachedText,
                    subject = subject.ifBlank { "عام" },
                    gradeLevel = gradeLevel,
                    focusIdeas = focusIdeas,
                    questionTypes = questionTypes,
                    questionLanguage = questionLanguage,
                    numeralStyle = numeralStyle,
                    questionCount = questionsPerPage.coerceIn(1, 10),
                    ocrModelId = ocrModel,
                    chatModelId = chatModel,
                )
                accumulatedTexts[pageNum] = res.extractedPageText
                res.questions.forEach { q ->
                    keptOtherPages.add(ExtractedBookQuestionItem(q, ExtractionApprovalStatus.PENDING))
                }
                _bookExtractionState.value = _bookExtractionState.value.copy(
                    pageExtractedTexts = accumulatedTexts.toMap(),
                    questions = keptOtherPages.sortedBy { it.question.pageNumber },
                )
            }
            _bookExtractionState.value = _bookExtractionState.value.copy(progress = BookExtractionProgress.Done)
            showToast("اكتمل فحص ${targetPages.size} صفحة — راجع الأسئلة واضغط «موافق» أو «غير موافق»")
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Book page extraction failed: ${e.message}")
            _bookExtractionState.value = _bookExtractionState.value.copy(
                progress = BookExtractionProgress.Error(e.message ?: "حدث خطأ أثناء استخراج الأسئلة من الصفحات"),
            )
        }
    }

    fun regenerateQuestionsForBookPage(
        pageNumber: Int,
        customFocusIdea: String,
        subject: String,
        gradeLevel: String,
        questionTypes: List<String>,
        questionLanguage: String,
        numeralStyle: String,
        questionsPerPage: Int,
    ) = viewModelScope.launch {
        val session = _bookExtractionState.value.session ?: return@launch
        val ocrModel = activeCloudOcrModelId()
        val chatModel = activeCloudChatModelId()
        _bookExtractionState.value = _bookExtractionState.value.copy(
            progress = BookExtractionProgress.Extracting(1, 1, pageNumber),
        )
        if (!ensureAiActionAllowed(AiFeatureKind.BOOK_EXTRACTOR, willUseCloud = true) { msg ->
                _bookExtractionState.value = _bookExtractionState.value.copy(
                    progress = BookExtractionProgress.Error(msg),
                )
            }
        ) return@launch
        try {
            val cachedText = _bookExtractionState.value.pageExtractedTexts[pageNumber]
            val pageBitmap = if (cachedText.isNullOrBlank()) {
                withContext(Dispatchers.IO) {
                    DocumentSampleReader.loadPageBitmap(container.appContext, session, pageNumber)
                }
            } else null

            val res = ai.extractQuestionsFromPage(
                pageNumber = pageNumber,
                pageBitmap = pageBitmap,
                cachedPageText = cachedText,
                subject = subject.ifBlank { "عام" },
                gradeLevel = gradeLevel,
                focusIdeas = customFocusIdea,
                questionTypes = questionTypes,
                questionLanguage = questionLanguage,
                numeralStyle = numeralStyle,
                questionCount = questionsPerPage.coerceIn(1, 10),
                ocrModelId = ocrModel,
                chatModelId = chatModel,
            )
            val updatedTexts = _bookExtractionState.value.pageExtractedTexts + (pageNumber to res.extractedPageText)
            val existingKept = _bookExtractionState.value.questions.filter {
                it.question.pageNumber != pageNumber || it.status == ExtractionApprovalStatus.APPROVED
            }
            val added = res.questions.map { ExtractedBookQuestionItem(it, ExtractionApprovalStatus.PENDING) }
            _bookExtractionState.value = _bookExtractionState.value.copy(
                progress = BookExtractionProgress.Done,
                pageExtractedTexts = updatedTexts,
                questions = (existingKept + added).sortedBy { it.question.pageNumber },
            )
            showToast("تم التركيز على صفحة $pageNumber واستخراج ${added.size} أسئلة جديدة")
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            _bookExtractionState.value = _bookExtractionState.value.copy(
                progress = BookExtractionProgress.Error(e.message ?: "تعذر إعادة استخراج أسئلة الصفحة"),
            )
        }
    }

    fun setBookQuestionApproval(tempId: String, status: ExtractionApprovalStatus) {
        val current = _bookExtractionState.value
        _bookExtractionState.value = current.copy(
            questions = current.questions.map { item ->
                if (item.question.tempId == tempId) item.copy(status = status) else item
            },
        )
    }

    fun approveAllBookQuestionsOnPage(pageNumber: Int) {
        val current = _bookExtractionState.value
        _bookExtractionState.value = current.copy(
            questions = current.questions.map { item ->
                if (item.question.pageNumber == pageNumber && item.status != ExtractionApprovalStatus.REJECTED) {
                    item.copy(status = ExtractionApprovalStatus.APPROVED)
                } else item
            },
        )
        showToast("تمت الموافقة على جميع أسئلة صفحة $pageNumber")
    }

    fun updateBookQuestion(
        tempId: String,
        newText: String,
        newAnswer: String,
        newType: String,
        newPoints: Double,
    ) {
        val current = _bookExtractionState.value
        _bookExtractionState.value = current.copy(
            questions = current.questions.map { item ->
                if (item.question.tempId == tempId) {
                    item.copy(
                        question = item.question.copy(
                            text = newText,
                            correctAnswer = newAnswer,
                            type = newType,
                            points = newPoints.coerceAtLeast(0.5),
                        ),
                    )
                } else item
            },
        )
        showToast("تم تعديل السؤال")
    }

    fun saveApprovedBookQuestionsToBank(subject: String, gradeLevel: String) = viewModelScope.launch {
        val approved = _bookExtractionState.value.questions
            .filter { it.status == ExtractionApprovalStatus.APPROVED }
        if (approved.isEmpty()) {
            showToast("وافق على سؤال واحد على الأقل أولاً")
            return@launch
        }
        val profile = activeProfile.value
        val items = approved.map { item ->
            val q = item.question
            QuestionBankEntity(
                country = profile?.country ?: "سوريا",
                curriculum = profile?.defaultCurriculum ?: "المنهاج السوري الرسمي",
                gradeLevel = gradeLevel,
                subject = subject.ifBlank { "عام" },
                unitName = "صفحة ${q.pageNumber}: ${q.focusIdea}",
                questionType = q.type,
                points = q.points,
                questionText = q.text,
                optionsJson = JSONArray(q.options).toString(),
                correctAnswer = q.correctAnswer,
                rubric = q.rubric,
                tagsCsv = "$subject,صفحة_${q.pageNumber},${q.type}",
            )
        }
        repo.saveQuestions(items)
        showToast("تم حفظ ${items.size} سؤال موافَق عليه في بنك الأسئلة")
    }

    fun buildExamFromApprovedBookQuestions(
        title: String,
        subject: String,
        gradeLevel: String,
        durationMinutes: Int,
        template: ExamTemplateEntity?,
        questionLanguage: String,
        numeralStyle: String,
        onDone: () -> Unit = {},
    ) = viewModelScope.launch {
        val approved = _bookExtractionState.value.questions
            .filter { it.status == ExtractionApprovalStatus.APPROVED }
        if (approved.isEmpty()) {
            showToast("اضغط «موافق» على الأسئلة التي أعجبتك أولاً")
            return@launch
        }
        val numStyle = NumeralStyle.fromCode(numeralStyle)
        val mapped = approved.mapIndexed { idx, item ->
            val q = item.question
            GeneratedExamQuestion(
                number = idx + 1,
                type = q.type,
                text = NumeralFormatter.format(q.text, numStyle),
                options = q.options.map { NumeralFormatter.format(it, numStyle) },
                correctAnswer = NumeralFormatter.format(q.correctAnswer, numStyle),
                rubric = NumeralFormatter.format(q.rubric, numStyle),
                points = q.points,
            )
        }
        val profile = activeProfile.value
        val finalTitle = NumeralFormatter.format(
            title.ifBlank { "امتحان مستخرج: ${subject.ifBlank { "الكتاب" }}" },
            numStyle,
        )
        val examId = repo.saveExam(
            ExamPaperEntity(
                title = finalTitle,
                country = profile?.country ?: "سوريا",
                curriculum = profile?.defaultCurriculum ?: "المنهاج السوري",
                gradeLevel = gradeLevel,
                subject = subject.ifBlank { "عام" },
                unitName = _bookExtractionState.value.session?.sourceName.orEmpty(),
                totalScore = mapped.sumOf { it.points },
                durationMinutes = durationMinutes,
                schoolHeader = template?.headerStructure?.ifBlank { profile?.printHeader ?: profile?.institution.orEmpty() }
                    ?: profile?.printHeader?.ifBlank { profile.institution }.orEmpty(),
                teacherName = profile?.fullName.orEmpty(),
                questionsJson = serializeQuestions(mapped),
                answerKeyJson = serializeAnswerKey(mapped),
                variantsJson = buildVariantsJson(mapped),
                questionLanguage = questionLanguage,
                numeralStyle = numeralStyle,
                templateName = template?.name.orEmpty(),
                styleBlueprint = template?.blueprintPrompt.orEmpty(),
            )
        )
        _examGenState.value = ExamGenState.Success(examId, finalTitle)
        showToast("تم إنشاء الامتحان من الأسئلة الموافَق عليها مع نسخ A/B/C")
        onDone()
    }

    // Profile & Curriculum
    fun saveProfile(profile: TeacherProfileEntity, markOnboardingDone: Boolean = false) = viewModelScope.launch {
        repo.saveProfile(profile, setActive = true)
        if (markOnboardingDone) prefsRepo.setOnboardingCompleted(true)
        showToast("تم حفظ الملف الشخصي للمدرس بنجاح")
    }

    fun switchProfile(id: Long) = viewModelScope.launch {
        repo.switchActiveProfile(id)
        showToast("تم تبديل الملف التعليمي النشط")
    }

    fun deleteProfile(id: Long) = viewModelScope.launch {
        repo.deleteProfile(id)
        showToast("تم حذف الملف التعليمي")
    }

    fun refreshMediaFootprint() {
        _mediaFootprintBytes.value = ImageStorageOptimizer.calculateAppMediaFootprintBytes(container.appContext)
    }

    fun clearImageTempCache() = viewModelScope.launch {
        val freed = withContext(Dispatchers.IO) {
            ImageStorageOptimizer.clearTempImageCaches(container.appContext)
        }
        refreshMediaFootprint()
        val formatted = ImageStorageOptimizer.formatBytesSummary(freed)
        showToast("تم تنظيف ملفات الصور المؤقتة (وفّر $formatted)")
    }

    fun compressAndStoreAvatar(uri: Uri, onStoredPath: (String) -> Unit) = viewModelScope.launch {
        val res = ImageStorageOptimizer.compressUriToWebpFile(
            context = container.appContext,
            uri = uri,
            subFolder = "avatars",
            filePrefix = "teacher_avatar",
            maxDim = 512,
            quality = 76,
        )
        if (res != null) {
            prefsRepo.recordImageCompressionSavings(res.savedBytes)
            refreshMediaFootprint()
            onStoredPath(res.filePath)
            showToast("تم ضغط الصورة الشخصية بصيغة WebP (${ImageStorageOptimizer.formatBytesSummary(res.compressedBytes)} • توفير ${res.savedPercent}%)")
        } else {
            showToast("تعذر معالجة الصورة المحددة")
        }
    }

    fun compressAndStoreGradingImage(
        bitmap: Bitmap,
        rawSourceBytesHint: Long? = null,
        prefix: String = "sheet",
        onReady: (CompressedImageResult) -> Unit,
    ) = viewModelScope.launch {
        val res = ImageStorageOptimizer.compressToWebpFile(
            context = container.appContext,
            bitmap = bitmap,
            subFolder = "grading_sheets",
            filePrefix = prefix,
            maxDim = 1280,
            quality = 74,
            rawSourceBytesHint = rawSourceBytesHint,
        )
        prefsRepo.recordImageCompressionSavings(res.savedBytes)
        refreshMediaFootprint()
        onReady(res)
    }

    fun saveSignatureBitmap(filesDir: File, bitmap: Bitmap) = viewModelScope.launch {
        val res = ImageStorageOptimizer.compressToWebpFile(
            context = container.appContext,
            bitmap = bitmap,
            subFolder = "signatures",
            filePrefix = "teacher_signature",
            maxDim = 900,
            quality = 80,
        )
        prefsRepo.recordImageCompressionSavings(res.savedBytes)
        refreshMediaFootprint()
        val current = activeProfile.value
        if (current != null) {
            repo.saveProfile(current.copy(signaturePath = res.filePath), setActive = true)
        } else {
            repo.saveProfile(TeacherProfileEntity(fullName = "المعلم", signaturePath = res.filePath), setActive = true)
        }
        showToast("تم حفظ توقيع المدرس بصيغة WebP الخفيفة (${ImageStorageOptimizer.formatBytesSummary(res.compressedBytes)})")
    }

    fun addCustomCurriculum(country: String, name: String, stagesCsv: String, subjectsCsv: String) = viewModelScope.launch {
        if (name.isBlank()) return@launch
        repo.addCurriculum(country.ifBlank { "مخصص" }, name, stagesCsv, subjectsCsv)
        showToast("تمت إضافة المنهاج: $name")
    }

    // Classes & Students
    fun saveClass(schoolClass: SchoolClassEntity) = viewModelScope.launch {
        val profileId = activeProfile.value?.id ?: 0L
        repo.saveClass(schoolClass.copy(profileId = profileId))
        showToast("تم حفظ الصف: ${schoolClass.name}")
    }

    fun deleteClass(schoolClass: SchoolClassEntity) = viewModelScope.launch {
        repo.deleteClass(schoolClass.id, schoolClass.name)
        showToast("تم حذف الصف ${schoolClass.name}")
    }

    fun saveStudent(student: StudentEntity) = viewModelScope.launch {
        repo.saveStudent(student)
        showToast("تم حفظ بيانات الطالب ${student.fullName}")
    }

    fun deleteStudent(student: StudentEntity) = viewModelScope.launch {
        repo.deleteStudent(student)
        showToast("تم حذف الطالب ${student.fullName}")
    }

    fun deleteStudents(students: List<StudentEntity>) = viewModelScope.launch {
        repo.deleteStudents(students)
        showToast("تم حذف ${students.size} طلاب")
    }

    fun importStudentsCsv(classId: Long, csvText: String) = viewModelScope.launch {
        val count = repo.importStudentsFromCsv(classId, csvText)
        showToast(if (count > 0) "تم استيراد $count طالب بنجاح" else "لم يتم العثور على أسماء صالحة في الملف")
    }

    // Attendance
    fun setAttendance(classId: Long, studentId: Long, dateIso: String, periodLabel: String, status: String, note: String = "") = viewModelScope.launch {
        repo.setAttendance(classId, studentId, dateIso, periodLabel, status, note)
    }

    fun markAllAttendance(classId: Long, students: List<StudentEntity>, dateIso: String, periodLabel: String, status: String) = viewModelScope.launch {
        repo.markAllAttendance(classId, students, dateIso, periodLabel, status)
        showToast("تم تسجيل الحضور الجماعي لـ ${students.size} طالب")
    }

    fun markStudentAbsentByNameHint(hint: String) = viewModelScope.launch {
        if (hint.isBlank()) {
            showToast("يرجى تحديد اسم الطالب لتسجيل الغياب")
            return@launch
        }
        val match = allStudents.value.firstOrNull { it.fullName.contains(hint, ignoreCase = true) }
        if (match == null) {
            showToast("لم يتم العثور على طالب باسم «$hint»")
            return@launch
        }
        repo.setAttendance(match.classId, match.id, MoallemRepository.todayIso(), "الحصة 1", "ABSENT", "تسجيل صوتي")
        showToast("تم تسجيل غياب الطالب: ${match.fullName} ليوم ${MoallemRepository.todayIso()}")
    }

    // Grades
    fun saveCategory(category: AssessmentCategoryEntity) = viewModelScope.launch {
        repo.saveCategory(category)
        showToast("تم حفظ فئة التقييم: ${category.name}")
    }

    fun deleteCategory(id: Long) = viewModelScope.launch { repo.deleteCategory(id) }

    fun recordGrade(classId: Long, student: StudentEntity, category: AssessmentCategoryEntity, score: Double, notes: String = "", reason: String = "تحديث يدوي") = viewModelScope.launch {
        repo.recordGrade(classId, student, category, score, notes, reason)
    }

    // AI Teaching Assistant
    fun selectConversation(id: Long?) {
        _selectedConversationId.value = id
        _aiStreamState.value = AiStreamState.Idle
    }

    fun deleteConversation(id: Long) = viewModelScope.launch {
        repo.deleteConversation(id)
        if (_selectedConversationId.value == id) _selectedConversationId.value = null
    }

    fun updateAiMessage(msg: AiMessageEntity, editedContent: String) = viewModelScope.launch {
        repo.updateMessage(msg.copy(content = editedContent))
        showToast("تم حفظ تعديل المحتوى")
    }

    fun sendAiPrompt(taskCategory: String, prompt: String, subjectHint: String = "") {
        if (prompt.isBlank()) return
        viewModelScope.launch {
            _aiStreamState.value = AiStreamState.Loading
            try {
                val prefs = preferences.value
                val offlineOnly = prefs.preferredAiMode == "OFFLINE_ONLY"
                val allowCloud = prefs.allowCloudAiFallback
                val localReady = hasReadyLocalOnDeviceModel()
                val useCloudServer = !localReady && !offlineOnly && allowCloud
                if (!ensureAiActionAllowed(AiFeatureKind.CHAT, willUseCloud = useCloudServer) { msg ->
                        _aiStreamState.value = AiStreamState.Error(msg)
                    }
                ) return@launch

                val convId = _selectedConversationId.value ?: repo.createConversation(
                    taskCategory = taskCategory,
                    title = prompt.take(48),
                    subjectContext = subjectHint.ifBlank { activeProfile.value?.specialtiesCsv.orEmpty() },
                ).also { _selectedConversationId.value = it }

                val prior = repo.getMessagesOnce(convId).map { it.role to it.content }
                repo.insertMessage(AiMessageEntity(conversationId = convId, role = "user", content = prompt))

                val profile = activeProfile.value
                val contextText = buildString {
                    if (profile != null) {
                        append("المدرس: ${profile.fullName}، المنهاج: ${profile.defaultCurriculum}، المراحل: ${profile.stagesCsv}، التخصصات: ${profile.specialtiesCsv}.")
                    }
                    if (subjectHint.isNotBlank()) append(" المادة: $subjectHint.")
                }

                val cloudProfileId = activeCloudChatModelId()
                var finalOutput = ""
                if (useCloudServer) {
                    val systemPrompt = """
                        أنت «مُعلِّم PRO»، مساعد تعليمي احترافي للمدرسين.
                        أجب بلغة المدرس، بدقة تربوية وعلمية، ونظّم الإجابة بعناوين ونقاط واضحة.
                        لا تخترع مراجع أو أرقام صفحات رسمية غير متاحة.
                        سياق المدرس والمنهاج: $contextText
                        نوع المهمة: $taskCategory
                    """.trimIndent()
                    val messages = buildList {
                        add("system" to systemPrompt)
                        prior.takeLast(20).forEach { (role, content) ->
                            add((if (role == "model" || role == "assistant") "assistant" else "user") to content)
                        }
                        add("user" to prompt)
                    }
                    val (reply, _) = container.mamoGateway.chat(
                        modelId = cloudProfileId,
                        messages = messages,
                    )
                    finalOutput = reply
                    _aiStreamState.value = AiStreamState.Streaming(finalOutput)
                } else {
                    ai.streamChat(
                        taskCategory, contextText, prior, prompt,
                        offlineOnly, allowCloud, cloudProfileId
                    ).collect { partial ->
                        finalOutput = partial
                        _aiStreamState.value = AiStreamState.Streaming(partial)
                    }
                }

                if (finalOutput.isNotBlank()) {
                    repo.insertMessage(
                        AiMessageEntity(
                            conversationId = convId,
                            role = "model",
                            content = finalOutput,
                            isSuggestedNotice = true,
                        )
                    )
                    _aiStreamState.value = AiStreamState.Idle
                } else {
                    _aiStreamState.value = AiStreamState.Error("لم يتم استلام رد من المساعد.")
                }
            } catch (e: GatewayCallException) {
                Log.e(TAG, "Cloud AI chat failed", e)
                _aiStreamState.value = AiStreamState.Error(message = e.message)
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "AI chat timed out", e)
                _aiStreamState.value = AiStreamState.Error("انتهت مهلة الاستجابة. يرجى المحاولة مرة أخرى.")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "AI chat failed", e)
                _aiStreamState.value = AiStreamState.Error(e.localizedMessage ?: "حدث خطأ أثناء الاتصال بخادم التطبيق الذكي.")
            }
        }
    }

    fun regenerateLastAiResponse(taskCategory: String) {
        val lastUser = activeMessages.value.lastOrNull { it.role == "user" } ?: return
        sendAiPrompt(taskCategory, lastUser.content)
    }

    // Exam Lab & Question Bank
    fun resetExamGenState() {
        _examGenState.value = ExamGenState.Idle
    }

    fun generateExamWithAi(
        classId: Long,
        country: String,
        curriculum: String,
        stage: String,
        grade: String,
        subject: String,
        unitOrLesson: String,
        questionCount: Int,
        totalScore: Double,
        durationMinutes: Int,
        difficulty: String,
        selectedTypes: List<String>,
        learningObjectives: String,
        saveToQuestionBank: Boolean,
        questionLanguage: String = preferences.value.defaultQuestionLanguage,
        numeralStyle: String = preferences.value.defaultNumeralStyle,
        template: ExamTemplateEntity? = null,
    ) {
        viewModelScope.launch {
            _examGenState.value = ExamGenState.Generating
            try {
                val offlineOnly = preferences.value.preferredAiMode == "OFFLINE_ONLY"
                val allowCloud = preferences.value.allowCloudAiFallback
                val willUseCloud = !(offlineOnly || !allowCloud || hasReadyLocalOnDeviceModel())
                if (!ensureAiActionAllowed(AiFeatureKind.EXAM_GEN, willUseCloud = willUseCloud) { msg ->
                        _examGenState.value = ExamGenState.Error(msg)
                    }
                ) return@launch

                val gatewayModelId = activeCloudChatModelId()
                val result = ai.generateExam(
                    country = country,
                    curriculum = curriculum,
                    stage = stage,
                    grade = grade,
                    subject = subject,
                    unitOrLesson = unitOrLesson,
                    questionCount = questionCount,
                    totalScore = totalScore,
                    durationMinutes = durationMinutes,
                    difficulty = difficulty,
                    selectedTypes = selectedTypes,
                    learningObjectives = learningObjectives,
                    offlineOnly = offlineOnly,
                    allowCloudFallback = allowCloud,
                    gatewayModelId = gatewayModelId,
                    questionLanguage = questionLanguage,
                    numeralStyle = numeralStyle,
                    templateBlueprint = template?.blueprintPrompt.orEmpty(),
                    templateHeader = template?.headerStructure.orEmpty(),
                    templateSampleText = template?.sampleExtractedText.orEmpty(),
                )

                val qJson = serializeQuestions(result.questions)
                val keyJson = serializeAnswerKey(result.questions)
                val variantsJson = buildVariantsJson(result.questions)
                val profile = activeProfile.value
                val schoolHeader = template?.headerStructure?.ifBlank {
                    profile?.printHeader?.ifBlank { profile.institution }.orEmpty()
                } ?: profile?.printHeader?.ifBlank { profile.institution }.orEmpty()

                val examId = repo.saveExam(
                    ExamPaperEntity(
                        classId = classId,
                        title = result.title,
                        country = country,
                        curriculum = curriculum,
                        stage = stage,
                        gradeLevel = grade,
                        subject = subject,
                        unitName = unitOrLesson,
                        totalScore = totalScore,
                        durationMinutes = durationMinutes,
                        difficulty = difficulty,
                        schoolHeader = schoolHeader,
                        teacherName = profile?.fullName.orEmpty(),
                        questionsJson = qJson,
                        answerKeyJson = keyJson,
                        variantsJson = variantsJson,
                        questionLanguage = questionLanguage,
                        numeralStyle = numeralStyle,
                        templateName = template?.name.orEmpty(),
                        styleBlueprint = template?.blueprintPrompt.orEmpty(),
                    )
                )

                if (saveToQuestionBank) {
                    val bankItems = result.questions.map { q ->
                        QuestionBankEntity(
                            country = country,
                            curriculum = curriculum,
                            stage = stage,
                            gradeLevel = grade,
                            subject = subject,
                            unitName = unitOrLesson,
                            questionType = q.type,
                            difficulty = difficulty,
                            points = q.points,
                            questionText = q.text,
                            optionsJson = JSONArray(q.options).toString(),
                            correctAnswer = q.correctAnswer,
                            rubric = q.rubric,
                            tagsCsv = "$subject,$grade,$difficulty",
                        )
                    }
                    repo.saveQuestions(bankItems)
                }

                _examGenState.value = ExamGenState.Success(examId, result.title)
                showToast("تم توليد الامتحان مع نسخ A/B/C وسلّم التصحيح")
            } catch (e: GatewayCallException) {
                Log.w(TAG, "Exam generation gateway unavailable: ${e.message}")
                _examGenState.value = ExamGenState.Error(e.message)
            } catch (e: TimeoutCancellationException) {
                _examGenState.value = ExamGenState.Error("انتهت مهلة توليد الامتحان. جرب تقليل عدد الأسئلة أو المحاولة مجدداً.")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Exam generation failed: ${e.message}")
                _examGenState.value = ExamGenState.Error(e.localizedMessage ?: "تعذر توليد الامتحان.")
            }
        }
    }

    fun buildExamFromQuestionBank(
        title: String,
        subject: String,
        grade: String,
        durationMinutes: Int,
        selectedQuestions: List<QuestionBankEntity>,
        questionLanguage: String = preferences.value.defaultQuestionLanguage,
        numeralStyle: String = preferences.value.defaultNumeralStyle,
        template: ExamTemplateEntity? = null,
    ) = viewModelScope.launch {
        if (selectedQuestions.isEmpty()) {
            showToast("اختر سؤالاً واحداً على الأقل من بنك الأسئلة")
            return@launch
        }
        val numEnum = NumeralStyle.fromCode(numeralStyle)
        val mapped = selectedQuestions.mapIndexed { idx, q ->
            val opts = try {
                val arr = JSONArray(q.optionsJson)
                (0 until arr.length()).map { NumeralFormatter.format(arr.getString(it), numEnum) }
            } catch (_: Exception) {
                emptyList()
            }
            GeneratedExamQuestion(
                number = idx + 1,
                type = q.questionType,
                text = NumeralFormatter.format(q.questionText, numEnum),
                options = opts,
                correctAnswer = NumeralFormatter.format(q.correctAnswer, numEnum),
                rubric = NumeralFormatter.format(q.rubric, numEnum),
                points = q.points,
            )
        }
        val profile = activeProfile.value
        val formattedTitle = NumeralFormatter.format(title.ifBlank { "امتحان $subject" }, numEnum)
        val examId = repo.saveExam(
            ExamPaperEntity(
                title = formattedTitle,
                country = profile?.country ?: "سوريا",
                curriculum = profile?.defaultCurriculum ?: "المنهاج السوري",
                gradeLevel = grade,
                subject = subject,
                totalScore = mapped.sumOf { it.points },
                durationMinutes = durationMinutes,
                schoolHeader = template?.headerStructure?.ifBlank { profile?.printHeader ?: profile?.institution.orEmpty() }
                    ?: profile?.printHeader?.ifBlank { profile.institution }.orEmpty(),
                teacherName = profile?.fullName.orEmpty(),
                questionsJson = serializeQuestions(mapped),
                answerKeyJson = serializeAnswerKey(mapped),
                variantsJson = buildVariantsJson(mapped),
                questionLanguage = questionLanguage,
                numeralStyle = numeralStyle,
                templateName = template?.name.orEmpty(),
                styleBlueprint = template?.blueprintPrompt.orEmpty(),
            )
        )
        _examGenState.value = ExamGenState.Success(examId, formattedTitle)
        showToast("تم بناء الامتحان محلياً من بنك الأسئلة مع نسخ A/B/C")
    }

    fun saveQuestion(question: QuestionBankEntity) = viewModelScope.launch {
        repo.saveQuestion(question)
        showToast("تم حفظ السؤال في بنك الأسئلة")
    }

    fun deleteQuestion(id: Long) = viewModelScope.launch { repo.deleteQuestion(id) }
    fun deleteExam(id: Long) = viewModelScope.launch { repo.deleteExam(id) }
    fun updateExam(exam: ExamPaperEntity) = viewModelScope.launch {
        repo.saveExam(exam)
        showToast("تم تحديث ورقة الامتحان")
    }

    // AI Paper Grading (Reference Exam + Official Solution Comparison + Mandatory Human Review)
    fun resetGradingAiState() {
        _gradingAiState.value = GradingAiState.Idle
    }

    fun resetAnswerKeyExtractState() {
        _answerKeyExtractState.value = AnswerKeyExtractState.Idle
    }

    fun extractReferenceAnswerKey(
        textInput: String,
        bitmaps: List<Bitmap>,
        examTitle: String,
        maxScore: Double,
    ) = viewModelScope.launch {
        _answerKeyExtractState.value = AnswerKeyExtractState.Extracting
        if (!ensureAiActionAllowed(AiFeatureKind.OCR_GRADING, willUseCloud = true) { msg ->
                _answerKeyExtractState.value = AnswerKeyExtractState.Error(msg)
            }
        ) return@launch
        try {
            val items = ai.extractReferenceAnswerKey(
                textInput = textInput,
                bitmaps = bitmaps,
                examTitle = examTitle,
                maxScore = maxScore,
                ocrModelId = activeCloudOcrModelId(),
                chatModelId = activeCloudChatModelId(),
            )
            _answerKeyExtractState.value = AnswerKeyExtractState.Ready(items)
            showToast("تم استخراج وهيكلة ${items.size} سؤالاً مع الحل النموذجي المرجعي")
        } catch (e: GatewayCallException) {
            _answerKeyExtractState.value = AnswerKeyExtractState.Error(e.message)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            _answerKeyExtractState.value = AnswerKeyExtractState.Error(e.localizedMessage ?: "تعذر استخراج الحل النموذجي")
        }
    }

    fun analyzeAnswerSheet(
        bitmap: Bitmap,
        imageUri: String,
        classId: Long,
        student: StudentEntity?,
        examTitle: String,
        answerKey: String,
        maxScore: Double,
        allowAlternativePhrasing: Boolean,
    ) {
        viewModelScope.launch {
            _gradingAiState.value = GradingAiState.Analyzing
            if (!ensureAiActionAllowed(AiFeatureKind.OCR_GRADING, willUseCloud = true) { msg ->
                    _gradingAiState.value = GradingAiState.Error(msg)
                }
            ) return@launch
            try {
                val res = ai.gradePaper(
                    paperBitmap = bitmap,
                    examTitle = examTitle,
                    answerKey = answerKey,
                    maxScore = maxScore,
                    allowAlternativePhrasing = allowAlternativePhrasing,
                    ocrModelId = activeCloudOcrModelId(),
                    chatModelId = activeCloudChatModelId(),
                )
                val breakdownArr = JSONArray()
                res.items.forEach { item ->
                    breakdownArr.put(JSONObject().apply {
                        put("questionNumber", item.questionNumber)
                        put("extractedAnswer", item.extractedAnswer)
                        put("officialAnswerSummary", item.officialAnswerSummary)
                        put("matchStatus", item.matchStatus)
                        put("suggestedPoints", item.suggestedPoints)
                        put("maxPoints", item.maxPoints)
                        put("confidencePercent", item.confidencePercent)
                        put("feedback", item.feedback)
                        put("needsTeacherReview", item.needsTeacherReview)
                    })
                }
                val sessionId = repo.saveGradingSession(
                    GradingSessionEntity(
                        classId = classId,
                        studentId = student?.id ?: 0L,
                        studentName = student?.fullName ?: "طالب غير محدد",
                        examTitle = examTitle.ifBlank { "ورقة امتحان" },
                        imageUri = imageUri,
                        extractedText = res.fullExtractedText,
                        answerKeySummary = answerKey,
                        breakdownJson = breakdownArr.toString(),
                        suggestedScore = res.totalSuggestedScore,
                        maxScore = maxScore,
                        confidencePercent = res.overallConfidencePercent,
                        missingAnswers = res.missingAnswersSummary,
                        errorHighlights = res.errorHighlights,
                        alternativeAccepted = allowAlternativePhrasing,
                        teacherApproved = false, // NEVER auto-approve
                        finalScore = res.totalSuggestedScore,
                        syncedToGradebook = false,
                    )
                )
                _gradingAiState.value = GradingAiState.Ready(sessionId)
                showToast("اكتملت مقارنة ورقة الطالب مع الحل النموذجي — راجع النتائج واعتمدها يدوياً")
            } catch (e: GatewayCallException) {
                Log.w(TAG, "AI paper grading gateway unavailable: ${e.message}")
                _gradingAiState.value = GradingAiState.Error(e.message)
            } catch (e: TimeoutCancellationException) {
                _gradingAiState.value = GradingAiState.Error("انتهت مهلة تحليل الورقة. حاول بصورة أوضح أو أعد المحاولة.")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "AI paper grading failed: ${e.message}")
                _gradingAiState.value = GradingAiState.Error(e.localizedMessage ?: "تعذر تحليل ورقة الإجابة.")
            }
        }
    }

    fun approveGradingAndPushToGradebook(
        session: GradingSessionEntity,
        editedExtractedText: String,
        approvedScore: Double,
        targetCategory: AssessmentCategoryEntity?,
    ) = viewModelScope.launch {
        val clampedScore = approvedScore.coerceIn(0.0, session.maxScore)
        val student = allStudents.value.firstOrNull { it.id == session.studentId }
        var pushed = session.syncedToGradebook
        if (student != null && targetCategory != null) {
            val scaled = if (session.maxScore > 0) (clampedScore / session.maxScore) * targetCategory.maxScore else clampedScore
            repo.recordGrade(
                classId = student.classId,
                student = student,
                category = targetCategory,
                newScore = scaled,
                notes = "تصحيح ذكي معتمد: ${session.examTitle}",
                reason = "ترحيل بعد موافقة المدرس",
            )
            pushed = true
        }
        repo.saveGradingSession(
            session.copy(
                extractedText = editedExtractedText,
                finalScore = clampedScore,
                teacherApproved = true,
                syncedToGradebook = pushed,
            )
        )
        repo.logAudit("GRADING_APPROVED", "اعتماد تصحيح ${session.studentName}: $clampedScore / ${session.maxScore}")
        showToast(if (pushed) "تم اعتماد العلامة وترحيلها إلى دفتر العلامات" else "تم اعتماد مراجعة الورقة بنجاح")
    }

    fun deleteGradingSession(id: Long) = viewModelScope.launch { repo.deleteGradingSession(id) }

    // Library & Document Studio
    fun saveLibraryResource(item: LibraryResourceEntity) = viewModelScope.launch {
        repo.saveLibraryResource(item)
        showToast("تم الحفظ في المكتبة التعليمية")
    }
    fun deleteLibraryResource(id: Long) = viewModelScope.launch { repo.deleteLibraryResource(id) }

    fun saveDocument(doc: DocumentItemEntity) = viewModelScope.launch {
        repo.saveDocument(doc)
        showToast("تم حفظ المستند: ${doc.title}")
    }
    fun deleteDocument(id: Long) = viewModelScope.launch { repo.deleteDocument(id) }

    // Schedule
    fun saveScheduleEvent(event: ScheduleEventEntity) = viewModelScope.launch {
        repo.saveScheduleEvent(event)
        showToast("تم حفظ الموعد: ${event.title}")
    }
    fun toggleScheduleCompleted(event: ScheduleEventEntity) = viewModelScope.launch {
        repo.saveScheduleEvent(event.copy(isCompleted = !event.isCompleted))
    }
    fun deleteScheduleEvent(id: Long) = viewModelScope.launch { repo.deleteScheduleEvent(id) }

    // Phone Folder Backup & Restore (100% Local)
    fun selectBackupFolder(folderUri: Uri) = viewModelScope.launch {
        val displayName = container.backupManager.getFolderDisplayName(folderUri)
        prefsRepo.setBackupFolder(folderUri.toString(), displayName)
        repo.logAudit("BACKUP_FOLDER", "تعيين مجلد النسخ الاحتياطي: $displayName")
        showToast("تم تعيين مجلد النسخ الاحتياطي: $displayName")
        refreshFolderBackups(folderUri)
    }

    fun refreshFolderBackups(explicitUri: Uri? = null) = viewModelScope.launch {
        val uriStr = explicitUri?.toString() ?: preferences.value.backupFolderUri
        if (uriStr.isBlank()) {
            _folderBackups.value = emptyList()
            return@launch
        }
        val res = container.backupManager.listBackupsInFolder(Uri.parse(uriStr))
        res.fold(
            onSuccess = { _folderBackups.value = it },
            onFailure = { _folderBackups.value = emptyList() },
        )
    }

    fun saveBackupToSelectedFolder(encrypted: Boolean, passphrase: String) = viewModelScope.launch {
        val uriStr = preferences.value.backupFolderUri
        if (uriStr.isBlank()) {
            showToast("يرجى اختيار مجلد النسخ الاحتياطي على الهاتف أولاً")
            return@launch
        }
        _backupBusy.value = true
        val res = container.backupManager.saveBackupToFolder(Uri.parse(uriStr), encrypted, passphrase)
        _backupBusy.value = false
        res.fold(
            onSuccess = { entry ->
                prefsRepo.setLastBackupMs(System.currentTimeMillis())
                repo.logAudit("BACKUP_FOLDER_SAVE", "حفظ نسخة ${if (encrypted) "مشفّرة" else "سريعة"}: ${entry.name}")
                showToast("تم حفظ النسخة في مجلد الهاتف: ${entry.name}")
                refreshFolderBackups()
            },
            onFailure = { e -> showToast("فشل حفظ النسخة: ${e.message}") },
        )
    }

    fun exportBackupToSingleFile(uri: Uri, encrypted: Boolean, passphrase: String) = viewModelScope.launch {
        _backupBusy.value = true
        val res = container.backupManager.writeBackupToFileUri(uri, encrypted, passphrase)
        _backupBusy.value = false
        res.fold(
            onSuccess = { size ->
                prefsRepo.setLastBackupMs(System.currentTimeMillis())
                repo.logAudit("BACKUP_EXPORT", "تصدير نسخة احتياطية (${size / 1024} KB)")
                showToast("تم حفظ النسخة الاحتياطية بنجاح (${size / 1024} KB)")
            },
            onFailure = { e -> showToast("فشل النسخ الاحتياطي: ${e.message}") },
        )
    }

    fun restoreBackupFromUri(uri: Uri, passphrase: String?) = viewModelScope.launch {
        _backupBusy.value = true
        val res = container.backupManager.restoreBackupFromUri(uri, passphrase)
        _backupBusy.value = false
        res.fold(
            onSuccess = { count ->
                repo.logAudit("BACKUP_RESTORE", "استعادة $count سجل من نسخة محلية")
                showToast("تمت استعادة $count سجل بنجاح")
            },
            onFailure = { e -> showToast("فشل الاسترداد: ${e.message}") },
        )
    }

    fun deleteBackupFromFolder(entry: FolderBackupEntry) = viewModelScope.launch {
        val ok = container.backupManager.deleteBackupFile(Uri.parse(entry.uriString))
        if (ok) {
            showToast("تم حذف النسخة: ${entry.name}")
            refreshFolderBackups()
        } else {
            showToast("تعذر حذف الملف من المجلد")
        }
    }

    // Local On-Device AI Models (Background WorkManager Downloads)
    fun startOrResumeModelDownload(model: LocalAiModelEntity) = viewModelScope.launch {
        val res = container.localModelManager.startOrResumeDownload(model)
        res.fold(
            onSuccess = {
                repo.logAudit("MODEL_DOWNLOAD", "بدء تحميل النموذج المحلي في الخلفية: ${model.name}")
                showToast("بدأ التحميل في الخلفية — سيستمر حتى لو خرجت من التطبيق")
            },
            onFailure = { e -> showToast(e.message ?: "تعذر بدء التحميل") },
        )
    }

    fun saveModelAccessToken(model: LocalAiModelEntity, token: String) = viewModelScope.launch {
        container.localModelManager.updateModelAuthToken(model.modelId, token)
        showToast("تم حفظ رمز الوصول لهذا النموذج على الجهاز")
    }

    fun pauseModelDownload(model: LocalAiModelEntity) = viewModelScope.launch {
        container.localModelManager.pauseDownload(model)
        showToast("تم إيقاف التحميل مؤقتاً — يمكنك الاستئناف من نفس النقطة لاحقاً")
    }

    fun deleteOrCancelModel(model: LocalAiModelEntity) = viewModelScope.launch {
        if (model.isActive) container.localLlmRunner.unload()
        container.localModelManager.cancelAndDeleteDownload(model)
        showToast("تم حذف ملفات النموذج وتوفير المساحة")
    }

    fun activateLocalModel(model: LocalAiModelEntity) = viewModelScope.launch {
        container.localLlmRunner.unload()
        val res = container.localModelManager.activateModel(model)
        res.fold(
            onSuccess = { showToast("تم تفعيل النموذج المحلي: ${model.name}") },
            onFailure = { e -> showToast(e.message ?: "تعذر التفعيل") },
        )
    }

    fun deactivateLocalModel() = viewModelScope.launch {
        container.localLlmRunner.unload()
        container.localModelManager.deactivateLocalModel()
        showToast("تم إلغاء تفعيل النموذج المحلي")
    }

    fun updateLocalModelConfig(config: LocalModelConfig) = viewModelScope.launch {
        prefsRepo.setLocalModelConfig(config)
        showToast("تم حفظ إعدادات النموذج المحلي ومعاملاته بنجاح")
    }

    fun resetLocalModelConfig() = viewModelScope.launch {
        prefsRepo.setLocalModelConfig(LocalModelConfig.balancedDefault())
        showToast("تمت استعادة الإعدادات الافتراضية للنموذج المحلي")
    }

    fun testActiveLocalModel(
        testPrompt: String = "قدّم فكرة سريعة لتحفيز الطلاب في بداية الحصة.",
        configOverride: LocalModelConfig? = null,
    ) = viewModelScope.launch {
        val active = activeLocalModel.value
        if (active == null || active.localFilePath.isBlank() || !File(active.localFilePath).exists()) {
            _localModelTestResult.value = ModelTestResult(
                success = false,
                requestedModelId = "local",
                actualModelId = "محلي",
                latencyMs = 0L,
                responsePreview = "",
                errorMessage = "قم بتحميل نموذج محلي وتفعيله أولاً لتجربة الإعدادات.",
            )
            return@launch
        }
        val cfg = (configOverride ?: preferences.value.localModelConfig).normalized()
        _isTestingLocalModel.value = true
        _localModelTestResult.value = null
        val start = System.currentTimeMillis()
        try {
            val formattedPrompt = LocalModelPromptBuilder.buildChatPrompt(
                config = cfg,
                taskCategory = "اختبار سريع",
                systemContext = activeProfile.value?.let { "${it.defaultCurriculum} • ${it.specialtiesCsv}" }.orEmpty(),
                history = emptyList(),
                userPrompt = testPrompt.ifBlank { "مرحباً" },
            )
            val reply = container.localLlmRunner.generateOnce(active.localFilePath, formattedPrompt, cfg)
            val elapsed = System.currentTimeMillis() - start
            _localModelTestResult.value = ModelTestResult(
                success = reply.isNotBlank(),
                requestedModelId = active.name,
                actualModelId = active.modelId,
                latencyMs = elapsed,
                responsePreview = reply.ifBlank { "أعاد النموذج المحلي رداً فارغاً." },
                errorMessage = if (reply.isBlank()) "أعاد النموذج المحلي رداً فارغاً" else null,
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            _localModelTestResult.value = ModelTestResult(
                success = false,
                requestedModelId = active.name,
                actualModelId = active.modelId,
                latencyMs = System.currentTimeMillis() - start,
                responsePreview = "",
                errorMessage = e.localizedMessage ?: "تعذر تشغيل النموذج المحلي",
            )
        } finally {
            _isTestingLocalModel.value = false
        }
    }

    fun addCustomModelUrl(name: String, url: String, description: String, token: String, autoStart: Boolean) = viewModelScope.launch {
        val res = container.localModelManager.addCustomUrlModel(name, url, description, token)
        res.fold(
            onSuccess = { added ->
                showToast("تمت إضافة النموذج: ${added.name}")
                if (autoStart) startOrResumeModelDownload(added)
            },
            onFailure = { e -> showToast(e.message ?: "رابط غير صالح") },
        )
    }

    fun importLocalModelFile(uri: Uri, customName: String = "") = viewModelScope.launch {
        showToast("جارٍ استيراد ملف النموذج إلى ذاكرة التطبيق...")
        val res = container.localModelManager.importLocalModelFromUri(uri, customName)
        res.fold(
            onSuccess = { imported ->
                repo.logAudit("MODEL_IMPORT", "استيراد نموذج محلي: ${imported.name}")
                showToast("تم استيراد النموذج بنجاح: ${imported.name}")
            },
            onFailure = { e -> showToast("فشل استيراد النموذج: ${e.message}") },
        )
    }

    fun wipeAllLocalData() = viewModelScope.launch {
        repo.wipeAllLocalData()
        repo.ensureBuiltInCurricula()
        repo.ensureBuiltInTemplates()
        prefsRepo.setOnboardingCompleted(false)
        showToast("تم مسح جميع البيانات المحلية بنجاح")
    }

    fun computeAnalyticsForClass(schoolClass: SchoolClassEntity): ClassAnalyticsSummary =
        repo.computeClassAnalytics(
            schoolClass = schoolClass,
            students = allStudents.value,
            categories = allCategories.value,
            grades = allGrades.value,
            attendance = allAttendance.value,
        )

    private fun serializeQuestions(questions: List<GeneratedExamQuestion>): String {
        val arr = JSONArray()
        questions.forEach { q ->
            arr.put(JSONObject().apply {
                put("number", q.number)
                put("type", q.type)
                put("text", q.text)
                put("options", JSONArray(q.options))
                put("correctAnswer", q.correctAnswer)
                put("rubric", q.rubric)
                put("points", q.points)
            })
        }
        return arr.toString()
    }

    private fun serializeAnswerKey(questions: List<GeneratedExamQuestion>): String {
        val arr = JSONArray()
        questions.forEach { q ->
            arr.put(JSONObject().apply {
                put("number", q.number)
                put("points", q.points)
                put("correctAnswer", q.correctAnswer)
                put("rubric", q.rubric)
            })
        }
        return arr.toString()
    }

    private fun buildVariantsJson(questions: List<GeneratedExamQuestion>): String {
        val variants = JSONObject()
        val orderA = questions.map { it.number }
        val orderB = if (questions.size > 1) questions.reversed().map { it.number } else orderA
        val orderC = if (questions.size > 2) {
            val mid = questions.size / 2
            (questions.drop(mid) + questions.take(mid)).map { it.number }
        } else orderB
        variants.put("A", JSONArray(orderA))
        variants.put("B", JSONArray(orderB))
        variants.put("C", JSONArray(orderC))
        return variants.toString()
    }

    override fun onCleared() {
        super.onCleared()
        container.voiceController.release()
        container.localLlmRunner.unload()
    }

    companion object {
        fun factory(container: AppContainer, currentUserId: String): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    return MoallemViewModel(container, currentUserId) as T
                }
            }
    }
}
