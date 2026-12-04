package com.example.jianji.ui

import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.outlined.BarChart
import androidx.compose.material.icons.filled.Category
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Label
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.graphics.vector.ImageVector
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.CancellationException
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import java.time.LocalDateTime
import java.time.YearMonth
import kotlinx.coroutines.launch
import androidx.compose.ui.unit.dp
import com.example.jianji.data.*
import timber.log.Timber
import com.example.jianji.ui.components.AddTransactionDialog
import com.example.jianji.ui.components.CategoryFormDialog
import com.example.jianji.ui.components.LedgerButton
import com.example.jianji.ui.components.LedgerNavigationSurface
import com.example.jianji.ui.components.LedgerSelection
import com.example.jianji.ui.components.TagFormDialog
import com.example.jianji.ui.screens.*
import com.example.jianji.ui.screens.settings.BudgetSettingsDialog
import java.time.LocalDate
import com.example.jianji.ui.viewmodel.*
import com.example.jianji.data.Transaction as AppTransaction
import org.koin.androidx.compose.koinViewModel
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.rememberNavController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState

enum class Tab(val label: String, val icon: ImageVector, val route: String) {
    HOME("首页", Icons.Outlined.Home, "home"),
    STATISTICS("统计", Icons.Outlined.BarChart, "statistics"),
    CATEGORIES("分类", Icons.Filled.Category, "categories"),
    HISTORY("历史", Icons.Outlined.History, "history"),
    CATEGORY_HISTORY("分类流水", Icons.Outlined.History, "statistics-history/{start}/{end}/{account}/{type}/{category}/{children}"),
    SETTINGS("设置", Icons.Outlined.Settings, "settings"),
    CALENDAR("日历", Icons.Filled.DateRange, "calendar"),
    RECYCLE("回收站", Icons.Filled.DeleteSweep, "recycle"),
    TAGS("标签", Icons.Filled.Label, "tags")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun JianjiApp(
    darkMode: Int = 0,
    onDarkModeChange: (Int) -> Unit = {}
) {
    val scope = rememberCoroutineScope()
    val transactionVM: TransactionViewModel = koinViewModel()
    val categoryVM: CategoryViewModel = koinViewModel()
    val accountVM: AccountViewModel = koinViewModel()
    val budgetVM: BudgetViewModel = koinViewModel()
    val tagVM: TagViewModel = koinViewModel()
    val settingsVM: SettingsViewModel = koinViewModel()
    val categories by categoryVM.categories.collectAsStateWithLifecycle()
    val allAccounts by accountVM.allAccounts.collectAsStateWithLifecycle()
    val allTemplates by settingsVM.allTemplates.collectAsStateWithLifecycle()

    val navController = rememberNavController()
    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = navBackStackEntry?.destination?.route ?: Tab.HOME.route

    // §5 回收站：软删 + 撤销 Snackbar
    val snackbarHostState = remember { SnackbarHostState() }
    // 用 Channel 做撤销队列，避免把 State 当副作用触发源导致的 LaunchedEffect 重入竞态
    // （原实现 LaunchedEffect(pendingUndo) 每次 drop(1) 生成新 list 触发 effect 重启，
    // 会使挂起的 showSnackbar 被取消，可能丢失“撤销”点击。Channel 天然串行消费，无此隐患）。
    val undoChannel = remember { Channel<AppTransaction>(Channel.UNLIMITED) }
    fun deleteTransaction(tx: AppTransaction) {
        scope.launch {
            try {
                transactionVM.softDelete(tx)
                undoChannel.send(tx)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Timber.w(e, "删除交易失败")
                snackbarHostState.showSnackbar("删除失败，请重试")
            }
        }
    }

    var showTagForm by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        for (tx in undoChannel) {
            val result = snackbarHostState.showSnackbar(
                message = "已移入回收站",
                actionLabel = "撤销",
                duration = SnackbarDuration.Short
            )
            if (result == SnackbarResult.ActionPerformed) {
                try {
                    transactionVM.restoreTransaction(tx.id)
                    snackbarHostState.showSnackbar("已撤销删除", duration = SnackbarDuration.Short)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Timber.w(e, "撤销删除失败")
                    snackbarHostState.showSnackbar("撤销失败，可在回收站重试")
                }
            }
        }
    }

    // 搜索状态
    var searchQuery by remember { mutableStateOf("") }
    var isSearching by remember { mutableStateOf(false) }

    // 对话框 / 表单状态
    var showAddDialog by remember { mutableStateOf(false) }
    var recentCategoryIds by remember { mutableStateOf<Map<TransactionType, Long>>(emptyMap()) }
    var entryLoading by remember { mutableStateOf(false) }
    var topCategoryIds by remember { mutableStateOf<Map<TransactionType, List<Long>>>(emptyMap()) }
    var editingTransaction by remember { mutableStateOf<AppTransaction?>(null) }
    var showAddCategoryQuick by remember { mutableStateOf(false) }
    var addCategoryQuickType by remember { mutableStateOf(TransactionType.EXPENSE) }
    var budgetMonth by remember { mutableStateOf<YearMonth?>(null) }
    var entryDate by remember { mutableStateOf<LocalDate?>(null) }
    var entryTemplate by remember { mutableStateOf<QuickTemplate?>(null) }
    var appliedTemplateId by remember { mutableStateOf<Long?>(null) }
    fun openNewTransaction(date: LocalDate? = null, template: QuickTemplate? = null) {
        if (entryLoading) return
        entryLoading = true
        scope.launch {
            try {
                recentCategoryIds = transactionVM.getRecentCategoryIds()
                topCategoryIds = mapOf(
                    TransactionType.EXPENSE to transactionVM.getTopCategoryIdsByType(TransactionType.EXPENSE),
                    TransactionType.INCOME to transactionVM.getTopCategoryIdsByType(TransactionType.INCOME)
                )
                editingTransaction = null
                entryDate = date
                entryTemplate = template
                appliedTemplateId = template?.id
                showAddDialog = true
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Timber.w(e, "读取默认分类失败")
                snackbarHostState.showSnackbar("读取分类失败，请重试")
            } finally {
                entryLoading = false
            }
        }
    }

    val mainTabs = listOf(Tab.HOME, Tab.HISTORY, Tab.STATISTICS, Tab.SETTINGS)
    val activeTab = when (currentRoute) {
        Tab.CALENDAR.route -> Tab.HOME
        Tab.CATEGORY_HISTORY.route -> Tab.HISTORY
        Tab.RECYCLE.route, Tab.CATEGORIES.route, Tab.TAGS.route -> Tab.SETTINGS
        else -> mainTabs.firstOrNull { it.route == currentRoute }
    }
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        bottomBar = {
            if (activeTab != null && !showAddDialog && editingTransaction == null) {
                LedgerNavigationSurface {
                    Row(
                        Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        LedgerSelection(
                            options = mainTabs,
                            selected = activeTab,
                            onSelect = { tab ->
                                if (tab.route != currentRoute) {
                                    navController.navigate(tab.route) {
                                        popUpTo(navController.graph.startDestinationId) { saveState = true }
                                        launchSingleTop = true
                                        restoreState = true
                                    }
                                }
                                if (tab != Tab.HOME) {
                                    isSearching = false
                                    searchQuery = ""
                                }
                            },
                            modifier = Modifier.weight(1f)
                        ) { tab, selected ->
                            Icon(tab.icon, contentDescription = null, modifier = Modifier.size(21.dp))
                            Text(tab.label, style = MaterialTheme.typography.labelSmall,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium)
                        }
                        if (!isSearching) {
                            LedgerButton(
                                onClick = { openNewTransaction() },
                                modifier = Modifier.width(88.dp),
                                contentPadding = PaddingValues(horizontal = 6.dp, vertical = 6.dp)
                            ) {
                                Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(15.dp))
                                Spacer(Modifier.width(3.dp))
                                Text("记一笔", style = MaterialTheme.typography.labelMedium)
                            }
                        }
                    }
                }
            }
        },
        snackbarHost = { SnackbarHost(snackbarHostState) }
    ) { innerPadding ->
        NavHost(
            navController = navController,
            startDestination = Tab.HOME.route,
            modifier = Modifier.fillMaxSize().padding(innerPadding)
        ) {
            ledgerDestination(Tab.HOME.route) {
                val today by transactionVM.today.collectAsStateWithLifecycle()
                val month = YearMonth.from(today)
                val budgetFlow = remember(month, budgetVM) { budgetVM.getMonthlyBudget(month) }
                HomeScreen(
                    transactionVM = transactionVM,
                    today = today,
                    categories = categories,
                    monthlyIncome = transactionVM.monthlyIncome.collectAsStateWithLifecycle().value,
                    monthlyExpense = transactionVM.monthlyExpense.collectAsStateWithLifecycle().value,
                    monthlyBudget = key(month) { budgetFlow.collectAsStateWithLifecycle(initialValue = null).value },
                    accounts = allAccounts,
                    templates = allTemplates,
                    searchQuery = searchQuery,
                    isSearching = isSearching,
                    onSearchQueryChange = { searchQuery = it },
                    onToggleSearch = { isSearching = !isSearching },
                    onTransactionClick = { editingTransaction = it },
                    onDeleteTransaction = ::deleteTransaction,
                    transactionTagMap = tagVM.transactionTagMap.collectAsStateWithLifecycle().value,
                    onOpenCalendar = { navController.navigate(Tab.CALENDAR.route) },
                    onOpenBudget = { budgetMonth = month },
                    onAddTransaction = { openNewTransaction() },
                    onUseTemplate = { openNewTransaction(template = it) }
                )
            }
            ledgerDestination(Tab.STATISTICS.route) {
                StatisticsScreen(
                    transactionVM = transactionVM,
                    categories = categories,
                    accounts = allAccounts,
                    onOpenHistory = { start, end, account, type, category, includeChildren ->
                        navController.navigate("statistics-history/$start/$end/${account ?: "all"}/" +
                            "${type?.name ?: "cash"}/${category ?: "all"}/$includeChildren")
                    }
                )
            }
            ledgerDestination(Tab.CATEGORIES.route) {
                CategoryManagementScreen(
                    categories = categories,
                    onAddCategory = { name, icon, color, type ->
                        val ct = if (type == TransactionType.EXPENSE) CategoryType.EXPENSE else CategoryType.INCOME
                        categoryVM.addCategory(name, icon, ct, color = color)
                    },
                    onAddSubCategory = { name, icon, color, type, parentId ->
                        val ct = if (type == TransactionType.EXPENSE) CategoryType.EXPENSE else CategoryType.INCOME
                        categoryVM.addCategory(name, icon, ct, parentId, color)
                    },
                    onDeleteCategory = { category ->
                        scope.launch {
                            try {
                                categoryVM.deleteCategory(category)
                            } catch (e: CancellationException) {
                                throw e
                            } catch (e: Exception) {
                                snackbarHostState.showSnackbar(
                                    (e as? IllegalArgumentException)?.message ?: "删除失败，原分类和流水已保留"
                                )
                            }
                        }
                    },
                    onUpdateCategory = { categoryVM.updateCategory(it) },
                    onMoveCategory = { category, delta -> categoryVM.moveCategory(category, delta) },
                    onBack = { navController.popBackStack() }
                )
            }
            listOf(Tab.HISTORY, Tab.CATEGORY_HISTORY).forEach { destination ->
                ledgerDestination(destination.route) { entry ->
                    val args = entry.arguments
                    val categoryId = args?.getString("category")?.toLongOrNull()
                    val fromStatistics = destination == Tab.CATEGORY_HISTORY
                    val initialFilters = remember(entry, categories) {
                        if (!fromStatistics) SearchFilters() else SearchFilters(
                            type = args?.getString("type")?.let { name ->
                                TransactionType.entries.firstOrNull { it.name == name }
                            },
                            startDate = args?.getString("start")?.let(LocalDate::parse)?.atStartOfDay(),
                            endDate = args?.getString("end")?.let(LocalDate::parse)?.atStartOfDay(),
                            accountId = args?.getString("account")?.toLongOrNull(),
                            selectedCategories = categoryId?.let {
                                categories.statisticCategoryIds(it, args.getString("children") == "true")
                            }.orEmpty(),
                            cashFlowOnly = true
                        )
                    }
                    HistoryScreen(
                        transactionVM = transactionVM,
                        categories = categories,
                        accounts = allAccounts,
                        tags = tagVM.tags.collectAsStateWithLifecycle().value,
                        onTransactionClick = { editingTransaction = it },
                        onDeleteTransaction = ::deleteTransaction,
                        onOpenRecycle = { navController.navigate(Tab.RECYCLE.route) },
                        initialFilters = initialFilters,
                        onAddTransaction = { openNewTransaction() },
                        onBackToStatistics = if (fromStatistics) ({ navController.popBackStack(); Unit }) else null,
                        transactionTagMap = tagVM.transactionTagMap.collectAsStateWithLifecycle().value
                    )
                }
            }
            ledgerDestination(Tab.SETTINGS.route) {
                SettingsScreen(
                    categories = categories,
                    accounts = allAccounts,
                    templates = allTemplates,
                    recurringTransactions = settingsVM.recurringTransactions.collectAsStateWithLifecycle().value,
                    transactionVM = transactionVM,
                    categoryVM = categoryVM,
                    accountVM = accountVM,
                    budgetVM = budgetVM,
                    tagVM = tagVM,
                    settingsVM = settingsVM,
                    darkMode = darkMode,
                    onDarkModeChange = onDarkModeChange,
                    onOpenTags = { navController.navigate(Tab.TAGS.route) },
                    onOpenCategories = { navController.navigate(Tab.CATEGORIES.route) }
                )
            }
            ledgerDestination(Tab.CALENDAR.route) {
                CalendarScreen(
                    transactionVM = transactionVM,
                    categories = categories,
                    accounts = allAccounts,
                    transactionTagMap = tagVM.transactionTagMap.collectAsStateWithLifecycle().value,
                    onAddForDate = { openNewTransaction(date = it) },
                    onTransactionClick = { editingTransaction = it },
                    onDeleteTransaction = ::deleteTransaction,
                    onBack = { navController.popBackStack() }
                )
            }
            ledgerDestination(Tab.RECYCLE.route) {
                RecycleBinScreen(
                    transactionVM = transactionVM,
                    categories = categories,
                    onFeedback = { message ->
                        scope.launch { snackbarHostState.showSnackbar(message, duration = SnackbarDuration.Short) }
                    },
                    onBack = { navController.popBackStack() }
                )
            }
            ledgerDestination(Tab.TAGS.route) {
                TagsScreen(
                    tagVM = tagVM,
                    onBack = { navController.popBackStack() }
                )
            }
        }

        budgetMonth?.let { month ->
            BudgetSettingsDialog(budgetVM, month = month, onDismiss = { budgetMonth = null })
        }

        // 交易录入 / 标签 / 分类 弹层：状态驱动，独立于导航栈
        if (showAddDialog || editingTransaction != null) {
            val editing = editingTransaction
            key(editing?.id) {
                var isSaving by remember { mutableStateOf(false) }
                var saveError by remember { mutableStateOf<String?>(null) }
                val initialTags by produceState<List<Long>?>(if (editing == null) emptyList() else null) {
                    if (editing != null) {
                        try {
                            value = tagVM.getTransactionTagIds(editing.id)
                        } catch (e: CancellationException) {
                            throw e
                        } catch (e: Exception) {
                            Timber.w(e, "读取交易标签失败")
                            saveError = "读取标签失败，请关闭后重新打开"
                        }
                    }
                }

                AddTransactionDialog(
                    categories = categories,
                    editingTransaction = editing,
                    initialDate = entryDate.takeIf { editing == null },
                    initialTemplate = entryTemplate.takeIf { editing == null },
                    onTemplateApplied = { appliedTemplateId = it.id },
                    templates = allTemplates,
                    accounts = allAccounts,
                    accountBalances = transactionVM.accountBalances.collectAsStateWithLifecycle().value,
                    tags = tagVM.tags.collectAsStateWithLifecycle().value,
                    initialTagIds = initialTags,
                    isSaving = isSaving,
                    saveError = saveError,
                    onRequestAddTag = { showTagForm = true },
                    onDismiss = {
                        if (!isSaving) {
                            showAddDialog = false
                            editingTransaction = null
                            entryDate = null
                            entryTemplate = null
                            appliedTemplateId = null
                        }
                    },
                    onConfirm = { categoryId, amountCents, type, description, date, accountId, toAccountId, tagIds ->
                        if (!isSaving) {
                            isSaving = true
                            saveError = null
                            val tx = (editing ?: AppTransaction(
                                categoryId = categoryId, amountCents = amountCents, type = type, date = date
                            )).copy(
                                categoryId = categoryId,
                                amountCents = amountCents,
                                type = type,
                                description = description,
                                date = date,
                                accountId = accountId,
                                toAccountId = toAccountId
                            )
                            scope.launch {
                                try {
                                    transactionVM.saveTransaction(tx, tagIds)
                                    showAddDialog = false
                                    editingTransaction = null
                                    entryDate = null
                                    entryTemplate = null
                                    if (editing == null) appliedTemplateId?.let(settingsVM::useTemplate)
                                    appliedTemplateId = null
                                    val message = if (editing == null) "已记一笔" else "已保存修改"
                                    scope.launch { snackbarHostState.showSnackbar(message) }
                                } catch (e: CancellationException) {
                                    throw e
                                } catch (e: IllegalArgumentException) {
                                    saveError = e.message ?: "请检查交易信息"
                                } catch (e: Exception) {
                                    Timber.w(e, "保存交易失败")
                                    saveError = "保存失败，请重试"
                                } finally {
                                    isSaving = false
                                }
                            }
                        }
                    },
                    topCategoryIds = topCategoryIds,
                    recentCategoryIds = recentCategoryIds,
                    onRequestAddCategory = { type ->
                        addCategoryQuickType = type
                        showAddCategoryQuick = true
                    }
                )
            }
        }

        if (showTagForm) {
            TagFormDialog(
                onConfirm = { name, color, icon ->
                    tagVM.addTag(name, color, icon)
                    showTagForm = false
                },
                onDismiss = { showTagForm = false }
            )
        }

        if (showAddCategoryQuick) {
            CategoryFormDialog(
                title = "添加分类",
                categoryType = addCategoryQuickType,
                onConfirm = { name, icon ->
                    val ct = if (addCategoryQuickType == TransactionType.EXPENSE) CategoryType.EXPENSE else CategoryType.INCOME
                    categoryVM.addCategory(name, icon, ct)
                    showAddCategoryQuick = false
                },
                onDismiss = { showAddCategoryQuick = false }
            )
        }
    }
}

private fun NavGraphBuilder.ledgerDestination(
    route: String,
    content: @Composable (NavBackStackEntry) -> Unit
) {
    composable(route) { entry ->
        // Navigation Compose 2.7 provides the older Compose UI local.
        CompositionLocalProvider(LocalLifecycleOwner provides entry) {
            content(entry)
        }
    }
}
