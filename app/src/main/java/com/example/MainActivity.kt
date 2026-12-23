package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.FactCheck
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.filled.TableChart
import androidx.compose.material.icons.outlined.Dashboard
import androidx.compose.material.icons.outlined.FactCheck
import androidx.compose.material.icons.outlined.People
import androidx.compose.material.icons.outlined.TableChart
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.auth.signOutUser
import com.example.data.LeaveRepository
import com.example.model.Employee
import com.example.model.LeavePermitRequest
import com.example.model.RecordKind
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.DashboardScreen
import com.example.ui.screens.EmployeeFormSheet
import com.example.ui.screens.EmployeesScreen
import com.example.ui.screens.ReportScreen
import com.example.ui.screens.RequestDetailDecisionSheet
import com.example.ui.screens.RequestFormSheet
import com.example.ui.screens.RequestsScreen
import com.example.ui.theme.LeaveReportTheme
import com.example.viewmodel.LeaveViewModel
import com.example.viewmodel.UiState
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore

private enum class AppTab(
    val title: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String
) {
    DASHBOARD("الرئيسية", Icons.Filled.Dashboard, Icons.Outlined.Dashboard, "nav_dashboard"),
    REQUESTS("السجلات", Icons.Filled.FactCheck, Icons.Outlined.FactCheck, "nav_requests"),
    REPORT("التقرير", Icons.Filled.TableChart, Icons.Outlined.TableChart, "nav_report"),
    EMPLOYEES("العاملون", Icons.Filled.People, Icons.Outlined.People, "nav_employees")
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                LeaveReportTheme {
                    AppRoot()
                }
            }
        }
    }
}

@Composable
private fun AppRoot() {
    var currentUser by remember { mutableStateOf(Firebase.auth.currentUser) }

    DisposableEffect(Unit) {
        val listener = FirebaseAuth.AuthStateListener { auth ->
            currentUser = auth.currentUser
        }
        Firebase.auth.addAuthStateListener(listener)
        onDispose { Firebase.auth.removeAuthStateListener(listener) }
    }

    val user = currentUser
    if (user == null) {
        AuthScreen(onAuthSuccess = { currentUser = Firebase.auth.currentUser })
    } else {
        val uid = user.uid
        key(uid) {
            MainWorkspace(
                currentUserId = uid,
                userEmail = user.email ?: ""
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MainWorkspace(
    currentUserId: String,
    userEmail: String
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember { CredentialManager.create(context) }

    val viewModel: LeaveViewModel = viewModel(
        key = currentUserId,
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY])
                val databaseId = app.getString(R.string.firestore_database_id)
                val db = FirebaseFirestore.getInstance(databaseId)
                LeaveViewModel(LeaveRepository(db), currentUserId)
            }
        }
    )

    val employeesState by viewModel.employeesState.collectAsStateWithLifecycle()
    val requestsState by viewModel.requestsState.collectAsStateWithLifecycle()
    val reportData by viewModel.reportData.collectAsStateWithLifecycle()
    val isBusy by viewModel.isBusy.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }
    var activeTab by remember { mutableStateOf(AppTab.DASHBOARD) }
    var showAccountMenu by remember { mutableStateOf(false) }

    // Modal state
    var showRequestForm by remember { mutableStateOf(false) }
    var editingRequest by remember { mutableStateOf<LeavePermitRequest?>(null) }
    var defaultFormKind by remember { mutableStateOf(RecordKind.LEAVE) }
    var selectedDetailRequestId by remember { mutableStateOf<String?>(null) }
    var showEmployeeForm by remember { mutableStateOf(false) }
    var editingEmployee by remember { mutableStateOf<Employee?>(null) }

    val selectedDetailRequest = (requestsState as? UiState.Success)?.data
        ?.firstOrNull { it.id == selectedDetailRequestId }

    LaunchedEffect(Unit) {
        viewModel.messages.collect { msg ->
            snackbarHostState.showSnackbar(msg)
        }
    }

    // Back handler returns to Dashboard tab before exiting app
    BackHandler(enabled = activeTab != AppTab.DASHBOARD) {
        activeTab = AppTab.DASHBOARD
    }

    val employees = (employeesState as? UiState.Success)?.data ?: emptyList()

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 700.dp

        Scaffold(
            topBar = {
                TopAppBar(
                    title = {
                        Text(
                            text = when (activeTab) {
                                AppTab.DASHBOARD -> "تقارير الإجازات والتصاريح"
                                AppTab.REQUESTS -> "سجلات الإجازات والتصاريح"
                                AppTab.REPORT -> "تقرير بين فترتين"
                                AppTab.EMPLOYEES -> "دليل العاملين"
                            },
                            fontWeight = FontWeight.Bold
                        )
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.surface,
                        titleContentColor = MaterialTheme.colorScheme.primary
                    ),
                    actions = {
                        Box {
                            IconButton(
                                onClick = { showAccountMenu = true },
                                modifier = Modifier.testTag("top_account_menu_btn")
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.Logout,
                                    contentDescription = "الحساب وتسجيل الخروج"
                                )
                            }
                            DropdownMenu(
                                expanded = showAccountMenu,
                                onDismissRequest = { showAccountMenu = false }
                            ) {
                                if (userEmail.isNotBlank()) {
                                    DropdownMenuItem(
                                        text = { Text(userEmail, style = MaterialTheme.typography.bodySmall) },
                                        onClick = {},
                                        enabled = false
                                    )
                                }
                                DropdownMenuItem(
                                    text = { Text("تسجيل الخروج") },
                                    leadingIcon = {
                                        Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = "خروج")
                                    },
                                    onClick = {
                                        showAccountMenu = false
                                        signOutUser(credentialManager, scope)
                                    }
                                )
                            }
                        }
                    }
                )
            },
            snackbarHost = { SnackbarHost(snackbarHostState) },
            floatingActionButton = {
                when (activeTab) {
                    AppTab.REQUESTS -> ExtendedFloatingActionButton(
                        onClick = {
                            editingRequest = null
                            defaultFormKind = RecordKind.LEAVE
                            showRequestForm = true
                        },
                        icon = { Icon(Icons.Filled.Add, contentDescription = "طلب جديد") },
                        text = { Text("طلب جديد") },
                        modifier = Modifier.testTag("fab_add_request")
                    )
                    AppTab.EMPLOYEES -> ExtendedFloatingActionButton(
                        onClick = {
                            editingEmployee = null
                            showEmployeeForm = true
                        },
                        icon = { Icon(Icons.Filled.Add, contentDescription = "عامل جديد") },
                        text = { Text("عامل جديد") },
                        modifier = Modifier.testTag("fab_add_employee")
                    )
                    else -> {}
                }
            },
            bottomBar = {
                if (!useRail) {
                    NavigationBar {
                        AppTab.entries.forEach { tab ->
                            val selected = activeTab == tab
                            NavigationBarItem(
                                selected = selected,
                                onClick = { activeTab = tab },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = tab.title
                                    )
                                },
                                label = { Text(tab.title) },
                                modifier = Modifier.testTag(tab.testTag)
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (useRail) {
                    NavigationRail {
                        AppTab.entries.forEach { tab ->
                            val selected = activeTab == tab
                            NavigationRailItem(
                                selected = selected,
                                onClick = { activeTab = tab },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = tab.title
                                    )
                                },
                                label = { Text(tab.title) },
                                modifier = Modifier.testTag(tab.testTag)
                            )
                        }
                    }
                }

                Box(modifier = Modifier.weight(1f)) {
                    when (activeTab) {
                        AppTab.DASHBOARD -> DashboardScreen(
                            requestsState = requestsState,
                            employeesState = employeesState,
                            isBusy = isBusy,
                            onAddLeave = {
                                editingRequest = null
                                defaultFormKind = RecordKind.LEAVE
                                showRequestForm = true
                            },
                            onAddPermit = {
                                editingRequest = null
                                defaultFormKind = RecordKind.PERMIT
                                showRequestForm = true
                            },
                            onOpenReport = { activeTab = AppTab.REPORT },
                            onOpenRequestDetail = { selectedDetailRequestId = it.id },
                            onSeedDemo = { viewModel.seedDemoRecords() }
                        )
                        AppTab.REQUESTS -> RequestsScreen(
                            requestsState = requestsState,
                            onOpenDetail = { selectedDetailRequestId = it.id },
                            onAddNew = { kind ->
                                editingRequest = null
                                defaultFormKind = kind
                                showRequestForm = true
                            },
                            onSeedDemo = { viewModel.seedDemoRecords() }
                        )
                        AppTab.REPORT -> ReportScreen(
                            reportData = reportData,
                            onUpdatePeriod = { from, to -> viewModel.updatePeriod(from, to) },
                            onSetKindFilter = { viewModel.setKindFilter(it) },
                            onSetStatusFilter = { viewModel.setStatusFilter(it) },
                            onSetDepartmentFilter = { viewModel.setDepartmentFilter(it) },
                            onSetSearchQuery = { viewModel.setReportSearchQuery(it) },
                            onResetFilters = { viewModel.resetReportFilters() },
                            onOpenRequestDetail = { selectedDetailRequestId = it.id },
                            onNotify = { viewModel.notifyMessage(it) }
                        )
                        AppTab.EMPLOYEES -> EmployeesScreen(
                            employeesState = employeesState,
                            requestsState = requestsState,
                            onEditEmployee = {
                                editingEmployee = it
                                showEmployeeForm = true
                            },
                            onDeleteEmployee = { viewModel.deleteEmployee(it.id) },
                            onAddEmployee = {
                                editingEmployee = null
                                showEmployeeForm = true
                            },
                            onSeedDemo = { viewModel.seedDemoRecords() }
                        )
                    }
                }
            }
        }
    }

    if (showRequestForm) {
        RequestFormSheet(
            initialRequest = editingRequest,
            initialKind = defaultFormKind,
            employees = employees,
            onSave = { req ->
                viewModel.saveRequest(req) {
                    showRequestForm = false
                    editingRequest = null
                }
            },
            onDismiss = {
                showRequestForm = false
                editingRequest = null
            }
        )
    }

    if (selectedDetailRequest != null) {
        RequestDetailDecisionSheet(
            request = selectedDetailRequest,
            onSaveSteps = { steps ->
                viewModel.updateWorkflowSteps(selectedDetailRequest.id, steps) {
                    selectedDetailRequestId = null
                }
            },
            onEditRequest = {
                editingRequest = selectedDetailRequest
                defaultFormKind = selectedDetailRequest.kindEnum
                selectedDetailRequestId = null
                showRequestForm = true
            },
            onDeleteRequest = {
                viewModel.deleteRequest(selectedDetailRequest.id) {
                    selectedDetailRequestId = null
                }
            },
            onDismiss = { selectedDetailRequestId = null }
        )
    }

    if (showEmployeeForm) {
        EmployeeFormSheet(
            initialEmployee = editingEmployee,
            onSave = { emp ->
                viewModel.saveEmployee(emp) {
                    showEmployeeForm = false
                    editingEmployee = null
                }
            },
            onDismiss = {
                showEmployeeForm = false
                editingEmployee = null
            }
        )
    }
}
