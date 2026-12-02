package com.example.jianji.ui.components

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.foundation.background
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.clickable
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Calculate
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import com.example.jianji.data.*
import com.example.jianji.core.common.MoneyExpression
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class, ExperimentalLayoutApi::class)
@Composable
fun AddTransactionDialog(
    categories: List<Category>,
    editingTransaction: Transaction? = null,
    templates: List<QuickTemplate> = emptyList(),
    accounts: List<Account> = emptyList(),
    accountBalances: Map<Long, Double> = emptyMap(),
    tags: List<Tag> = emptyList(),
    initialTagIds: List<Long>? = emptyList(),
    isSaving: Boolean = false,
    saveError: String? = null,
    onRequestAddTag: () -> Unit = {},
    onDismiss: () -> Unit,
    onRequestAddCategory: (TransactionType) -> Unit = {},
    topCategoryIds: Map<TransactionType, List<Long>> = emptyMap(),
    initialDate: LocalDate? = null,
    initialTemplate: QuickTemplate? = null,
    onTemplateApplied: (QuickTemplate) -> Unit = {},
    onConfirm: (categoryId: Long, amountCents: Long, type: TransactionType, description: String, date: LocalDateTime, accountId: Long?, toAccountId: Long?, tagIds: List<Long>) -> Unit
) {
    val initialType = editingTransaction?.type ?: initialTemplate?.type ?: TransactionType.EXPENSE
    val originalCategoryId = editingTransaction?.categoryId ?: initialTemplate?.categoryId
    val originalAccountId = editingTransaction?.accountId ?: initialTemplate?.accountId
    val originalToAccount = editingTransaction?.toAccountId
    val originalAmount = (editingTransaction?.amountCents ?: initialTemplate?.amountCents)
        ?.let(MoneyExpression::formatCents).orEmpty()
    val originalDescription = editingTransaction?.description ?: initialTemplate?.description.orEmpty()
    val originalDate = rememberSaveable {
        editingTransaction?.date ?: initialDate?.atTime(LocalTime.now()) ?: LocalDateTime.now()
    }
    var selectedType by rememberSaveable { mutableStateOf(initialType) }
    var selectedCategoryId by rememberSaveable { mutableStateOf(originalCategoryId) }
    var categoryChanged by rememberSaveable { mutableStateOf(false) }
    var selectedAccountId by rememberSaveable { mutableStateOf(originalAccountId) }
    var selectedToAccountId by rememberSaveable { mutableStateOf(originalToAccount) }
    var amount by rememberSaveable { mutableStateOf(originalAmount) }
    var description by rememberSaveable { mutableStateOf(originalDescription) }
    var selectedDate by rememberSaveable { mutableStateOf(originalDate) }
    var showCategoryPicker by remember { mutableStateOf(false) }
    var scrollToCategory by remember { mutableStateOf<Long?>(null) }
    var showDateTime by remember { mutableStateOf(false) }
    var confirmDiscard by remember { mutableStateOf(false) }
    var selectedTagIds by rememberSaveable { mutableStateOf(initialTagIds?.toSet()) }
    LaunchedEffect(initialTagIds) {
        if (selectedTagIds == null && initialTagIds != null) selectedTagIds = initialTagIds.toSet()
    }

    // 自动选择默认分类
    LaunchedEffect(categories, selectedType) {
        if (categories.isEmpty() || selectedType == TransactionType.TRANSFER) return@LaunchedEffect
        val ct = if (selectedType == TransactionType.EXPENSE) CategoryType.EXPENSE else CategoryType.INCOME
        val current = categories.find { it.id == selectedCategoryId }
        if (current == null || current.type != ct || current.isSystem) {
            val available = categories.filter { it.type == ct && !it.isSystem }
            selectedCategoryId = (available.firstOrNull { !it.isMajor } ?: available.firstOrNull())?.id
        }
    }

    val ct = if (selectedType == TransactionType.EXPENSE) CategoryType.EXPENSE else CategoryType.INCOME
    val filteredCategories = categories.filter { it.type == ct && !it.isSystem }
    val filteredTemplates = templates.filter { it.type == selectedType }
    val selectedCategory = filteredCategories.find { it.id == selectedCategoryId }
    val transferCategory = categories.firstOrNull { it.isSystem && it.name == CategoryRepository.TRANSFER_NAME }
    val context = LocalContext.current
    val preferences = remember(context) {
        context.getSharedPreferences("quick_entry_categories", android.content.Context.MODE_PRIVATE)
    }
    var pinnedIds by remember {
        mutableStateOf(preferences.getString("pinned_ids", "").orEmpty().split(',').mapNotNull(String::toLongOrNull))
    }
    val frequency = remember(selectedType) { topCategoryIds[selectedType].orEmpty() }
    val topCategories = remember(filteredCategories, frequency, pinnedIds) {
        quickEntryCategories(filteredCategories, pinnedIds, frequency)
    }
    val dirty = selectedType != initialType || (categoryChanged && originalCategoryId != selectedCategoryId) ||
        selectedAccountId != originalAccountId || selectedToAccountId != originalToAccount ||
        amount != originalAmount || description != originalDescription || selectedDate != originalDate ||
        (initialTagIds != null && selectedTagIds != null && initialTagIds.toSet() != selectedTagIds)
    val dismiss = {
        if (!isSaving) {
            if (dirty) confirmDiscard = true else onDismiss()
        }
    }
    val calculatedAmount = remember(amount) { MoneyExpression.evaluate(amount) }
    val amountCents = calculatedAmount?.let(MoneyExpression::toCents)
    val isTransfer = selectedType == TransactionType.TRANSFER
    var submitAttempted by remember { mutableStateOf(false) }
    val amountError = when {
        amount.isBlank() && submitAttempted -> "请输入金额"
        amount.isNotBlank() && amountCents == null -> "请输入 0.01 到 99,999,999.99 元之间的有效金额"
        else -> null
    }
    val categoryId = if (isTransfer) transferCategory?.id else selectedCategory?.id
    val transferIssue = if (isTransfer) {
        when {
            accounts.size < 2 -> "转账需要至少两个账户，请先在账户管理中添加"
            selectedAccountId != null && selectedAccountId == selectedToAccountId -> "转出和转入账户须不同"
            accounts.none { it.id == selectedAccountId } -> "请选择转出账户"
            accounts.none { it.id == selectedToAccountId } -> "请选择转入账户"
            transferCategory == null -> "转账分类不可用，请重新打开账本"
            else -> null
        }
    } else null
    val showTransferIssue = submitAttempted || accounts.size < 2 ||
        (selectedAccountId != null && selectedAccountId == selectedToAccountId)

    // 动态计算器键盘：点击 🧮 时弹出（v2 §5.2 渐进披露，不再常驻遮挡描述框）
    var showCalculator by remember { mutableStateOf(false) }
    Dialog(
        onDismissRequest = dismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false, dismissOnClickOutside = false)
    ) {
        val amountFocus = remember { FocusRequester() }
        val dateFocus = remember { FocusRequester() }
        val allCategoriesFocus = remember { FocusRequester() }
        val categoryPosition = remember { BringIntoViewRequester() }
        val transferPosition = remember { BringIntoViewRequester() }
        val keyboardController = LocalSoftwareKeyboardController.current
        val windowInfo = LocalWindowInfo.current
        val scope = rememberCoroutineScope()
        fun returnFocus(target: FocusRequester) {
            scope.launch {
                withFrameNanos { }
                target.requestFocus()
            }
        }
        LaunchedEffect(editingTransaction?.id) {
            if (editingTransaction == null) {
                snapshotFlow { windowInfo.isWindowFocused }.first { it }
                amountFocus.requestFocus()
                withFrameNanos { }
                keyboardController?.show()
            }
        }

        Surface(
            modifier = Modifier.fillMaxSize(),
            color = MaterialTheme.colorScheme.background
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
            Column(
                modifier = Modifier.fillMaxSize()
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .imePadding()
                    .padding(horizontal = 16.dp, vertical = 8.dp)
            ) {
            val day = selectedDate.toLocalDate()
            val dayLabel = if (day == LocalDate.now()) "今天" else day.toString()
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.Start),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(if (editingTransaction != null) "编辑交易" else "记一笔",
                    modifier = Modifier.align(Alignment.CenterVertically),
                    style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                LedgerButton(
                    onClick = { keyboardController?.hide(); showDateTime = true },
                    modifier = Modifier.focusRequester(dateFocus).testTag("entry-date-time"),
                    style = LedgerButtonStyle.Tonal,
                    enabled = !isSaving
                ) {
                    Text("$dayLabel ${selectedDate.format(entryTimeFormat)}")
                    Icon(Icons.Default.ExpandMore, contentDescription = null, modifier = Modifier.size(17.dp))
                }
                LedgerButton(onClick = dismiss, enabled = !isSaving, style = LedgerButtonStyle.Text) { Text("取消") }
            }
            Column(
                modifier = Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                LedgerSelection(
                    TransactionType.entries, selectedType, { selectedType = it }, Modifier.fillMaxWidth(),
                    enabled = !isSaving
                ) { type, active ->
                    Text(when (type) {
                        TransactionType.EXPENSE -> "支出"
                        TransactionType.INCOME -> "收入"
                        TransactionType.TRANSFER -> "转账"
                    }, fontWeight = if (active) FontWeight.Bold else FontWeight.Normal)
                }

                // 金额输入：始终可见，0 点击可输入
                OutlinedTextField(
                    value = amount,
                    onValueChange = {
                        if (it.length <= 16 && (it.isEmpty() || it.matches(Regex("^[0-9.]*$")))) amount = it
                    },
                    label = { Text("金额") },
                    modifier = Modifier.fillMaxWidth().focusRequester(amountFocus).testTag("transaction-amount"),
                    enabled = !isSaving,
                    singleLine = true,
                    prefix = { Text("¥") },
                    shape = MaterialTheme.shapes.large,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                        unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                        unfocusedBorderColor = Color.Transparent,
                        errorContainerColor = MaterialTheme.colorScheme.surfaceContainer
                    ),
                    isError = amountError != null,
                    supportingText = amountError?.let { error -> { Text(error) } },
                    textStyle = MaterialTheme.typography.headlineMedium.copy(textAlign = TextAlign.Start, fontFeatureSettings = AMOUNT_FONT_FEATURES),
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Decimal,
                        imeAction = ImeAction.Done
                    ),
                    keyboardActions = KeyboardActions(onDone = { keyboardController?.hide() }),
                    trailingIcon = {
                        IconButton(onClick = {
                            keyboardController?.hide()
                            showCalculator = true
                        }) {
                            Icon(Icons.Filled.Calculate, contentDescription = "打开计算器")
                        }
                    }
                )

                if (!isTransfer) {
                    FlowRow(
                        Modifier.fillMaxWidth().bringIntoViewRequester(categoryPosition),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("分类", Modifier.align(Alignment.CenterVertically), style = MaterialTheme.typography.titleSmall)
                        if (filteredCategories.size > topCategories.size || filteredCategories.isEmpty()) {
                            LedgerButton(
                                onClick = { keyboardController?.hide(); showCategoryPicker = true },
                                modifier = Modifier.focusRequester(allCategoriesFocus),
                                enabled = !isSaving,
                                style = LedgerButtonStyle.Text
                            ) { Text("全部分类") }
                        }
                    }
                    val visible = selectedCategory?.takeUnless { it in topCategories }?.let { listOf(it) + topCategories }
                        ?: topCategories
                    val categoryListState = rememberLazyListState()
                    LaunchedEffect(scrollToCategory) {
                        val chosen = scrollToCategory ?: return@LaunchedEffect
                        val index = visible.indexOfFirst { it.id == chosen }
                        if (index >= 0) categoryListState.scrollToItem(index)
                        scrollToCategory = null
                    }
                    LazyRow(Modifier.fillMaxWidth(), state = categoryListState, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(visible, key = { it.id }) { category ->
                            LedgerChoice(
                                label = "${category.icon} ${category.name}",
                                selected = category.id == selectedCategoryId,
                                enabled = !isSaving
                            ) {
                                categoryChanged = categoryChanged || selectedCategoryId != category.id
                                selectedCategoryId = category.id
                            }
                        }
                    }
                }

                if (!isTransfer && submitAttempted && categoryId == null) {
                    Text("请选择分类", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                }

                // 账户选择
                if (isTransfer) {
                    Column(
                        Modifier.fillMaxWidth().bringIntoViewRequester(transferPosition),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (accounts.size >= 2) {
                            TransferAccountPicker("转出账户", selectedAccountId, accounts, accountBalances) { selectedAccountId = it }
                            TransferAccountPicker("转入账户", selectedToAccountId, accounts, accountBalances) { selectedToAccountId = it }
                        }
                        transferIssue?.takeIf { showTransferIssue }?.let {
                            Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                } else if (accounts.isNotEmpty()) {
                    var showAccountPicker by remember { mutableStateOf(false) }
                    val selectedAccount = accounts.find { it.id == selectedAccountId }
                        ?: accounts.firstOrNull { editingTransaction == null && it.isDefault }

                    Card(
                        onClick = { showAccountPicker = true },
                        modifier = Modifier.fillMaxWidth(),
                        enabled = !isSaving,
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("账户", Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                            Column(Modifier.weight(2f), horizontalAlignment = Alignment.End) {
                                Text(
                                    "${selectedAccount?.icon ?: "💳"} ${selectedAccount?.name ?: "未指定账户"}",
                                    style = MaterialTheme.typography.bodyMedium,
                                    textAlign = TextAlign.End
                                )
                                selectedAccount?.let { account ->
                                    Text(
                                        formatCurrency(accountBalances[account.id] ?: 0.0),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }

                    if (showAccountPicker) {
                        AlertDialog(
                            onDismissRequest = { showAccountPicker = false },
                            title = { Text("选择账户") },
                            text = {
                                LazyColumn {
                                    items(accounts) { acc ->
                                        Card(
                                            modifier = Modifier.fillMaxWidth()
                                                .clickable {
                                                    selectedAccountId = acc.id
                                                    showAccountPicker = false
                                                }
                                                .padding(vertical = 4.dp),
                                            colors = CardDefaults.cardColors(
                                                containerColor = if (acc.id == selectedAccountId)
                                                    MaterialTheme.colorScheme.primaryContainer
                                                else MaterialTheme.colorScheme.surface
                                            )
                                        ) {
                                            Row(
                                                modifier = Modifier.padding(12.dp),
                                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                                            ) {
                                                Text(acc.icon, style = MaterialTheme.typography.bodyLarge)
                                                Column {
                                                    Text(acc.name, style = MaterialTheme.typography.bodyLarge,
                                                        fontWeight = FontWeight.Bold)
                                                    Text("¥%.2f".format(accountBalances[acc.id] ?: 0.0),
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                                                }
                                            }
                                        }
                                    }
                                }
                            },
                            confirmButton = {},
                            dismissButton = {
                                TextButton(onClick = { showAccountPicker = false }) { Text("取消") }
                            }
                        )
                    }
                }

                Text("标签", style = MaterialTheme.typography.titleSmall)
                LazyRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(tags, key = { it.id }) { tag ->
                        val selected = selectedTagIds?.contains(tag.id) == true
                        LedgerChoice("${tag.icon} ${tag.name}", selected, selectedTagIds != null && !isSaving) {
                            selectedTagIds = selectedTagIds?.let { if (selected) it - tag.id else it + tag.id }
                        }
                    }
                    item {
                        LedgerButton(onClick = { keyboardController?.hide(); onRequestAddTag() },
                            style = LedgerButtonStyle.Outlined, enabled = !isSaving) { Text("新建标签") }
                    }
                }

                // 描述
                OutlinedTextField(
                    value = description,
                    onValueChange = { if (it.length <= 100) description = it },
                    label = { Text("描述（可选）") },
                    modifier = Modifier.fillMaxWidth(),
                    enabled = !isSaving,
                    shape = MaterialTheme.shapes.medium,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                        unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                        unfocusedBorderColor = Color.Transparent
                    ),
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Text,
                        imeAction = ImeAction.Done
                    ),
                    keyboardActions = KeyboardActions(onDone = { keyboardController?.hide() })
                )

                // 快捷模板
                if (filteredTemplates.isNotEmpty()) {
                    Text("快捷模板", style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                    LazyRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(filteredTemplates) { template ->
                            val cat = categories.find { it.id == template.categoryId }
                            Card(
                                modifier = Modifier.clickable(enabled = !isSaving) {
                                    categoryChanged = categoryChanged || selectedCategoryId != template.categoryId
                                    selectedCategoryId = template.categoryId
                                    amount = MoneyExpression.formatCents(template.amountCents)
                                    description = template.description
                                    selectedAccountId = template.accountId
                                    onTemplateApplied(template)
                                },
                                colors = CardDefaults.cardColors(
                                    containerColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.08f)
                                ),
                                shape = RoundedCornerShape(16.dp)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Text(cat?.icon ?: "📁")
                                    Column {
                                        Text(
                                            template.description.ifEmpty { cat?.name ?: "" },
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1
                                        )
                                        Text(
                                            "¥${"%.2f".format(template.amountCents / 100.0)}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (template.type == TransactionType.EXPENSE)
                                                MaterialTheme.colorScheme.error
                                            else MaterialTheme.colorScheme.primary
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // 分类选择器
                if (showCategoryPicker) {
                    CategoryPickerDialog(
                        categories = filteredCategories,
                        selectedId = selectedCategoryId,
                        pinnedIds = pinnedIds,
                        onTogglePin = { id ->
                            pinnedIds = if (id in pinnedIds) pinnedIds - id else pinnedIds + id
                            preferences.edit().putString("pinned_ids", pinnedIds.joinToString(",")).apply()
                        },
                        onSelect = {
                            categoryChanged = categoryChanged || selectedCategoryId != it.id
                            selectedCategoryId = it.id
                            scrollToCategory = it.id
                            showCategoryPicker = false
                        },
                        onRequestAdd = { onRequestAddCategory(selectedType) },
                        onDismiss = {
                            showCategoryPicker = false
                            if (filteredCategories.size > topCategories.size || filteredCategories.isEmpty()) {
                                returnFocus(allCategoriesFocus)
                            }
                        }
                    )
                }

            }
                if (showDateTime) LedgerEntryDateDialog(
                    selectedDate,
                    onApply = {
                        selectedDate = it
                        showDateTime = false
                        returnFocus(dateFocus)
                    },
                    onDismiss = {
                        showDateTime = false
                        returnFocus(dateFocus)
                    }
                )
                if (confirmDiscard) AlertDialog(
                    onDismissRequest = { confirmDiscard = false },
                    modifier = Modifier.ledgerRefresh(Unit),
                    title = { Text("放弃本笔记录？") },
                    text = { Text("已填写的修改将被清除。") },
                    confirmButton = { LedgerButton(onClick = onDismiss, style = LedgerButtonStyle.Danger) { Text("放弃记录") } },
                    dismissButton = {
                        LedgerButton(onClick = { confirmDiscard = false }, style = LedgerButtonStyle.Tonal) { Text("继续编辑") }
                    }
                )
                if (saveError != null) {
                    Text(saveError, Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                        color = MaterialTheme.colorScheme.error)
                }
                // 底部单一保存键（v2 §5.4 / B-5）：去掉取消键，关闭走顶部 X
                Spacer(Modifier.height(8.dp))
                LedgerButton(
                    onClick = {
                        submitAttempted = true
                        val tagIds = selectedTagIds ?: return@LedgerButton
                        when {
                            amountCents == null -> {
                                amountFocus.requestFocus()
                                keyboardController?.show()
                            }
                            transferIssue != null -> {
                                keyboardController?.hide()
                                scope.launch { transferPosition.bringIntoView() }
                            }
                            categoryId == null -> {
                                keyboardController?.hide()
                                scope.launch { categoryPosition.bringIntoView() }
                            }
                            else -> onConfirm(
                                categoryId, amountCents, selectedType, description,
                                selectedDate.withNano(0), selectedAccountId,
                                selectedToAccountId.takeIf { isTransfer }, tagIds.toList()
                            )
                        }
                    },
                    enabled = !isSaving && selectedTagIds != null,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)
                ) {
                    if (isSaving) {
                        CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
                        Spacer(Modifier.size(8.dp))
                    }
                    Text(if (isSaving) "保存中…" else if (editingTransaction != null) "保存修改" else "保存",
                        style = MaterialTheme.typography.titleMedium)
                }
                Spacer(Modifier.height(16.dp))
            }
            if (showCalculator) {
                // 同窗口底部浮层：遮罩 + 底部锚定计算器面板，规避嵌套 ModalBottomSheet 的窗口层级/焦点问题
                Box(
                    modifier = Modifier.fillMaxSize()
                        .clickable { showCalculator = false }
                        .background(MaterialTheme.colorScheme.scrim.copy(alpha = 0.32f))
                ) {
                    Column(
                        modifier = Modifier.fillMaxSize().navigationBarsPadding(),
                        verticalArrangement = Arrangement.Bottom
                    ) {
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            color = MaterialTheme.colorScheme.surface
                        ) {
                            Column(
                                modifier = Modifier.fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 8.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Column(modifier = Modifier.fillMaxWidth(), horizontalAlignment = Alignment.End) {
                                    Text(
                                        text = if (amount.isEmpty()) "0.00" else amount,
                                        modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp),
                                        style = MaterialTheme.typography.headlineMedium,
                                        fontWeight = FontWeight.Bold,
                                        textAlign = TextAlign.End,
                                        maxLines = 1
                                    )
                                    // 实时结果预览：每次输入后自动求值显示
                                    val preview = calculatedAmount
                                    if (preview != null) {
                                        Text(
                                            text = "= ${preview.stripTrailingZeros().toPlainString()}",
                                            modifier = Modifier.padding(start = 16.dp, end = 16.dp),
                                            style = MaterialTheme.typography.titleLarge,
                                            color = MaterialTheme.colorScheme.primary,
                                            textAlign = TextAlign.End,
                                            maxLines = 1
                                        )
                                    }
                                }
                                CalculatorKeypad { key ->
                                    val ops = setOf('+', '−', '×', '÷')
                                    when (key) {
                                        "⌫" -> amount = if (amount.isNotEmpty()) amount.dropLast(1) else ""
                                        "C" -> amount = ""
                                        else -> {
                                            val last = amount.lastOrNull()
                                            when {
                                                key in listOf("+", "−", "×", "÷") -> {
                                                    if (amount.isNotEmpty() && last !in ops && amount.length < 128) amount += key
                                                }
                                                key == "." -> {
                                                    val seg = amount.split('+', '−', '-', '×', '÷').last()
                                                    amount += if (amount.isEmpty() || last in ops) "0." else if ("." !in seg) "." else ""
                                                }
                                                else -> if (amount.length < 128) amount += key
                                            }
                                        }
                                    }
                                }
                                Button(onClick = {
                                    // 完成时自动求值：表达式有结果则代入，无结果则保持原值
                                    val r = calculatedAmount
                                    if (r != null) amount = r.stripTrailingZeros().toPlainString()
                                    showCalculator = false
                                }, modifier = Modifier.fillMaxWidth()) { Text("完成") }
                                Spacer(Modifier.height(8.dp))
                            }
                        }
                    }
                }
            }
            }
        }
    }
    }

// 计算器底层常量与工具函数


// 计算器键盘布局（不含 =，实时求值替代）
private val CALC_KEYPAD_ROWS = listOf(
    listOf("7", "8", "9", "÷"),
    listOf("4", "5", "6", "×"),
    listOf("1", "2", "3", "−"),
    listOf("C", "0", ".", "+"),
    listOf("⌫")
)

@Composable
private fun CalculatorKeypad(onInput: (String) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        CALC_KEYPAD_ROWS.forEach { row ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                row.forEach { key ->
                    OutlinedButton(
                        onClick = { onInput(key) },
                        modifier = Modifier.weight(1f).height(54.dp),
                        colors = ButtonDefaults.outlinedButtonColors(
                            containerColor = if (key in listOf("+", "−", "×", "÷"))
                                MaterialTheme.colorScheme.primaryContainer
                            else MaterialTheme.colorScheme.surface
                        )
                    ) {
                        Text(key, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

@Composable
private fun TransferAccountPicker(
    label: String,
    selectedId: Long?,
    accounts: List<Account>,
    accountBalances: Map<Long, Double>,
    onSelect: (Long) -> Unit
) {
    var show by remember { mutableStateOf(false) }
    val sel = accounts.find { it.id == selectedId }
    OutlinedCard(onClick = { show = true }, modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(label, modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.End) {
                Text(sel?.name ?: "请选择", textAlign = TextAlign.End, style = MaterialTheme.typography.bodyMedium)
                sel?.let {
                    Text(
                        formatCurrency(accountBalances[it.id] ?: 0.0),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
    if (show) {
        AlertDialog(
            onDismissRequest = { show = false },
            title = { Text(label) },
            text = {
                LazyColumn {
                    items(accounts) { acc ->
                        Card(
                            modifier = Modifier.fillMaxWidth()
                                .clickable { onSelect(acc.id); show = false }
                                .padding(vertical = 4.dp),
                            colors = CardDefaults.cardColors(
                                containerColor = if (acc.id == selectedId)
                                    MaterialTheme.colorScheme.primaryContainer
                                else MaterialTheme.colorScheme.surface
                            )
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Text(acc.icon, style = MaterialTheme.typography.bodyLarge)
                                Column {
                                    Text(acc.name, style = MaterialTheme.typography.bodyLarge,
                                        fontWeight = FontWeight.Bold)
                                    Text("¥%.2f".format(accountBalances[acc.id] ?: 0.0),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {},
            dismissButton = { TextButton(onClick = { show = false }) { Text("取消") } }
        )
    }
}

@Composable
fun CategoryPickerDialog(
    categories: List<Category>,
    onSelect: (Category) -> Unit,
    onRequestAdd: () -> Unit,
    onDismiss: () -> Unit,
    selectedId: Long? = null,
    pinnedIds: List<Long> = emptyList(),
    onTogglePin: ((Long) -> Unit)? = null
) {
    var query by rememberSaveable { mutableStateOf("") }
    val rootCategories = categories.filter { it.isMajor }.sortedBy { it.sortOrder }
    val children = categories.filterNot { it.isMajor }.groupBy { it.parentId }
    val rootIds = rootCategories.map { it.id }.toSet()
    val groups = rootCategories.map { it.name to (listOf(it) + children[it.id].orEmpty().sortedBy { child -> child.sortOrder }) } +
        listOf("其他分类" to categories.filter { !it.isMajor && it.parentId !in rootIds })
    val matches = groups.map { (name, entries) ->
        name to entries.filter { query.isBlank() || name.contains(query.trim(), ignoreCase = true) || it.name.contains(query.trim(), ignoreCase = true) }
    }.filter { it.second.isNotEmpty() }
    val pinCount = pinnedIds.count { id -> categories.any { it.id == id } }
    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.ledgerRefresh(Unit),
        title = { Text("全部分类") },
        shape = MaterialTheme.shapes.large,
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = query, onValueChange = { query = it },
                    singleLine = true, modifier = Modifier.fillMaxWidth(), label = { Text("搜索分类") }
                )
                LazyColumn(Modifier.fillMaxWidth().heightIn(max = 340.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    if (matches.isEmpty()) item { Text("没有匹配的分类") }
                    matches.forEach { (group, entries) ->
                        item { Text(group, style = MaterialTheme.typography.labelMedium) }
                        items(entries, key = { it.id }) { category ->
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                LedgerButton(
                                    onClick = { onSelect(category) },
                                    modifier = Modifier.weight(1f),
                                    style = if (category.id == selectedId) LedgerButtonStyle.Tonal else LedgerButtonStyle.Text
                                ) { Text("${category.icon} ${category.name}") }
                                if (onTogglePin != null) {
                                    val pinned = category.id in pinnedIds
                                    LedgerButton(
                                        onClick = { onTogglePin(category.id) },
                                        style = LedgerButtonStyle.Text,
                                        enabled = pinned || pinCount < QUICK_CATEGORY_LIMIT
                                    ) { Text(if (pinned) "取消置顶" else "置顶", style = MaterialTheme.typography.labelMedium) }
                                }
                            }
                        }
                    }
                }
                LedgerButton(onClick = onRequestAdd, style = LedgerButtonStyle.Tonal) { Text("添加新分类") }
            }
        },
        confirmButton = {},
        dismissButton = { LedgerButton(onClick = onDismiss, style = LedgerButtonStyle.Text) { Text("取消") } }
    )
}

@Composable
fun CategoryFormDialog(
    title: String,
    categoryType: TransactionType,
    onConfirm: (name: String, icon: String) -> Unit,
    onDismiss: () -> Unit
) {
    var name by remember { mutableStateOf("") }
    var selectedIcon by remember { mutableStateOf("📁") }
    val icons = listOf("🍔","🍕","🚌","🏥","🎮","📚","👕","💄","🏠","⚡","📱","🎵","✈️","🎁","💊","🏋️","🐱","☕","💻","🚗")
    val iconMap = icons.associateBy { it }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { if (it.length <= 20) name = it },
                    label = { Text("分类名称") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true
                )
                Text("选择图标", style = MaterialTheme.typography.labelMedium)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(icons) { icon ->
                        Card(
                            modifier = Modifier.clickable { selectedIcon = icon },
                            colors = CardDefaults.cardColors(
                                containerColor = if (selectedIcon == icon)
                                    MaterialTheme.colorScheme.primaryContainer
                                else MaterialTheme.colorScheme.surface
                            ),
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Text(icon, modifier = Modifier.padding(8.dp), style = MaterialTheme.typography.headlineSmall)
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { if (name.isNotBlank()) onConfirm(name, selectedIcon) },
                enabled = name.isNotBlank()
            ) { Text("添加") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } }
    )
}
