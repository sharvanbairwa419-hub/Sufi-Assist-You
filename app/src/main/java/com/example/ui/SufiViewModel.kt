package com.example.ui

import android.os.Build
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.AdActionType
import com.example.data.DiagnosticLogEntity
import com.example.data.MediaAppSource
import com.example.data.MonthlyStatsEntity
import com.example.data.ProtectedAppInfo
import com.example.data.ServiceOperationalState
import com.example.data.SufiPreferencesState
import com.example.data.SufiRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

enum class SufiScreenDestination {
    DASHBOARD,
    MANAGE_PROTECTED_APPS,
    CALIBRATION_AND_SAFETY
}

data class SufiDashboardUiState(
    val currentScreen: SufiScreenDestination = SufiScreenDestination.DASHBOARD,
    val preferences: SufiPreferencesState = SufiPreferencesState(),
    val monthlyStatsList: List<MonthlyStatsEntity> = emptyList(),
    val selectedMonthKey: String = SufiRepository.currentMonthKey(),
    val selectedMonthStats: MonthlyStatsEntity = MonthlyStatsEntity(
        monthKey = SufiRepository.currentMonthKey(),
        displayMonth = SufiRepository.formatDisplayMonth(SufiRepository.currentMonthKey())
    ),
    val recentLogs: List<DiagnosticLogEntity> = emptyList(),
    val protectedApps: List<ProtectedAppInfo> = emptyList(),
    val isAccessibilityEnabledInSystem: Boolean = false,
    val isAndroid13OrHigher: Boolean = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU,
    val showRestrictedSettingsGuideModal: Boolean = false,
    val isDiagnosticLogExpanded: Boolean = true,
    val searchQueryProtectedApps: String = "",
    val selectedProtectedCategory: String = "All"
)

class SufiViewModel(
    private val repository: SufiRepository
) : ViewModel() {

    private val _currentScreen = MutableStateFlow(SufiScreenDestination.DASHBOARD)
    private val _selectedMonthKey = MutableStateFlow(SufiRepository.currentMonthKey())
    private val _isAccessibilityEnabled = MutableStateFlow(repository.isAccessibilityServiceEnabledInSystem())
    private val _showRestrictedModal = MutableStateFlow(false)
    private val _isDiagnosticExpanded = MutableStateFlow(true)
    private val _searchQuery = MutableStateFlow("")
    private val _selectedCategory = MutableStateFlow("All")

    val uiState: StateFlow<SufiDashboardUiState> = combine(
        repository.preferencesFlow,
        repository.allMonthlyStatsFlow,
        repository.recentDiagnosticLogsFlow,
        repository.observeProtectedAppsCatalog(),
        combine(
            _currentScreen,
            _selectedMonthKey,
            _isAccessibilityEnabled,
            _showRestrictedModal,
            _isDiagnosticExpanded
        ) { screen, monthKey, accEnabled, showModal, logExpanded ->
            Quint(screen, monthKey, accEnabled, showModal, logExpanded)
        },
        combine(_searchQuery, _selectedCategory) { q, cat -> q to cat }
    ) { values ->
        @Suppress("UNCHECKED_CAST")
        val prefs = values[0] as SufiPreferencesState
        @Suppress("UNCHECKED_CAST")
        val statsList = values[1] as List<MonthlyStatsEntity>
        @Suppress("UNCHECKED_CAST")
        val logs = values[2] as List<DiagnosticLogEntity>
        @Suppress("UNCHECKED_CAST")
        val protectedList = values[3] as List<ProtectedAppInfo>
        @Suppress("UNCHECKED_CAST")
        val navMeta = values[4] as Quint<SufiScreenDestination, String, Boolean, Boolean, Boolean>
        @Suppress("UNCHECKED_CAST")
        val filterPair = values[5] as Pair<String, String>

        val targetMonthKey = navMeta.second
        val activeStats = statsList.firstOrNull { it.monthKey == targetMonthKey }
            ?: statsList.firstOrNull()
            ?: MonthlyStatsEntity(
                monthKey = targetMonthKey,
                displayMonth = SufiRepository.formatDisplayMonth(targetMonthKey)
            )

        SufiDashboardUiState(
            currentScreen = navMeta.first,
            preferences = prefs,
            monthlyStatsList = statsList,
            selectedMonthKey = activeStats.monthKey,
            selectedMonthStats = activeStats,
            recentLogs = logs,
            protectedApps = protectedList,
            isAccessibilityEnabledInSystem = navMeta.third,
            isAndroid13OrHigher = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU,
            showRestrictedSettingsGuideModal = navMeta.fourth,
            isDiagnosticLogExpanded = navMeta.fifth,
            searchQueryProtectedApps = filterPair.first,
            selectedProtectedCategory = filterPair.second
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = SufiDashboardUiState()
    )

    private data class Quint<A, B, C, D, E>(
        val first: A,
        val second: B,
        val third: C,
        val fourth: D,
        val fifth: E
    )

    fun refreshAccessibilityStatus() {
        _isAccessibilityEnabled.value = repository.isAccessibilityServiceEnabledInSystem()
    }

    fun navigateTo(screen: SufiScreenDestination) {
        _currentScreen.value = screen
    }

    fun selectMonth(monthKey: String) {
        _selectedMonthKey.value = monthKey
    }

    fun toggleDiagnosticLogExpanded() {
        _isDiagnosticExpanded.value = !_isDiagnosticExpanded.value
    }

    fun setRestrictedSettingsModalVisible(visible: Boolean) {
        _showRestrictedModal.value = visible
    }

    fun setServiceActive(active: Boolean) {
        viewModelScope.launch {
            repository.setServiceActive(active, "Dashboard Toggle")
        }
    }

    fun simulateUpiSleepToggle() {
        viewModelScope.launch {
            val prefs = repository.preferencesFlow.value
            if (!prefs.isServiceActive) {
                repository.setServiceActive(true, "Dashboard")
            }
            val currentlySleeping = prefs.operationalState == ServiceOperationalState.SLEEPING_FOR_UPI
            if (currentlySleeping) {
                repository.setUpiSleepMode(sleeping = false)
            } else {
                repository.setUpiSleepMode(
                    sleeping = true,
                    foregroundPackage = "com.google.android.apps.nbu.paisa.user"
                )
            }
        }
    }

    fun simulateAdEvent(source: MediaAppSource, actionType: AdActionType) {
        viewModelScope.launch {
            // Switch selected month to current month so the user sees the counter increment live
            _selectedMonthKey.value = SufiRepository.currentMonthKey()
            repository.recordAdAction(
                appSource = source,
                actionType = actionType,
                nodeDetails = if (actionType == AdActionType.SKIPPED) "Simulated Skip Trigger" else "Simulated Ad Audio Mute"
            )
        }
    }

    fun toggleProtectedApp(packageName: String, protected: Boolean) {
        viewModelScope.launch {
            repository.toggleProtectedPackage(packageName, protected)
        }
    }

    fun addCustomProtectedPackage(packageName: String, displayName: String, onResult: (Boolean) -> Unit) {
        viewModelScope.launch {
            val ok = repository.addCustomProtectedPackage(packageName, displayName)
            onResult(ok)
        }
    }

    fun removeCustomProtectedPackage(packageName: String) {
        viewModelScope.launch {
            repository.removeCustomProtectedPackage(packageName)
        }
    }

    fun updateSearchQuery(query: String) {
        _searchQuery.value = query
    }

    fun updateSelectedCategory(category: String) {
        _selectedCategory.value = category
    }

    fun updateCalibrationSettings(
        ytSkip: Boolean,
        ytMute: Boolean,
        spSkip: Boolean,
        spMute: Boolean,
        skipSecondsEstimate: Int,
        muteSecondsEstimate: Int,
        targetAdVolumePercent: Int = 0
    ) {
        viewModelScope.launch {
            repository.updateRuleAndCalibrationSettings(
                ytSkip = ytSkip,
                ytMute = ytMute,
                spSkip = spSkip,
                spMute = spMute,
                skipSecondsEstimate = skipSecondsEstimate,
                muteSecondsEstimate = muteSecondsEstimate,
                targetAdVolumePercent = targetAdVolumePercent
            )
        }
    }

    fun clearDiagnosticLogs() {
        viewModelScope.launch {
            repository.clearDiagnosticLogs()
        }
    }

    companion object {
        fun provideFactory(repository: SufiRepository): ViewModelProvider.Factory {
            return object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    return SufiViewModel(repository) as T
                }
            }
        }
    }
}
