package com.example.jianji.ui.components

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.clickable
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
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
    var showDateTime by remember { mutableStateOf(false) }
    var showTemplatePicker by remember { mutableStateOf(false) }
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
    val frequency = topCategoryIds[selectedType].orEmpty()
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
        val noteFocus = remember { FocusRequester() }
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
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                    enabled = !isSaving
                ) {
                    EntryIcon(EntryGlyph.Calendar, Modifier.size(16.dp))
                    Spacer(Modifier.size(5.dp))
                    Text("$dayLabel ${selectedDate.format(entryTimeFormat)}", style = MaterialTheme.typography.labelLarge)
                    Spacer(Modifier.size(4.dp))
                    EntryIcon(EntryGlyph.Down, Modifier.size(14.dp))
                }
                LedgerButton(onClick = dismiss, enabled = !isSaving, style = LedgerButtonStyle.Text) { Text("取消") }
            }
            Column(
                modifier = Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                LedgerSelection(
                    TransactionType.entries, selectedType, { selectedType = it }, Modifier.fillMaxWidth(),
                    enabled = !isSaving, shape = RoundedCornerShape(13.dp)
                ) { type, active ->
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(5.dp, Alignment.CenterHorizontally),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val (label, glyph) = when (type) {
                            TransactionType.EXPENSE -> "支出" to EntryGlyph.Expense
                            TransactionType.INCOME -> "收入" to EntryGlyph.Income
                            TransactionType.TRANSFER -> "转账" to EntryGlyph.Transfer
                        }
                        EntryIcon(glyph, Modifier.size(16.dp))
                        Text(label, fontWeight = if (active) FontWeight.Bold else FontWeight.Normal)
                    }
                }

                EntryCard(color = EntryTone.Mint.palette().background) {
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        OutlinedTextField(
                            value = amount,
                            onValueChange = {
                                if (it.length <= 16 && (it.isEmpty() || it.matches(Regex("^[0-9.]*$")))) amount = it
                            },
                            label = { Text("金额") },
                            modifier = Modifier.weight(1f).focusRequester(amountFocus).testTag("transaction-amount"),
                            enabled = !isSaving,
                            singleLine = true,
                            prefix = { Text("¥") },
                            shape = RoundedCornerShape(12.dp),
                            colors = OutlinedTextFieldDefaults.colors(unfocusedBorderColor = Color.Transparent),
                            isError = amountError != null,
                            supportingText = amountError?.let { error -> { Text(error) } },
                            textStyle = MaterialTheme.typography.headlineMedium.copy(
                                textAlign = TextAlign.Start, fontFeatureSettings = AMOUNT_FONT_FEATURES
                            ),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Done),
                            keyboardActions = KeyboardActions(onDone = { keyboardController?.hide() })
                        )
                        val tool = EntryTone.Violet.palette()
                        OutlinedButton(
                            onClick = {
                                keyboardController?.hide()
                                showCalculator = true
                            },
                            enabled = !isSaving,
                            modifier = Modifier.padding(top = 8.dp).heightIn(min = 48.dp).testTag("entry-calculator"),
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.outlinedButtonColors(
                                containerColor = tool.background, contentColor = tool.foreground
                            ),
                            border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            contentPadding = PaddingValues(horizontal = 8.dp)
                        ) {
                            EntryIcon(EntryGlyph.Calculator, Modifier.size(16.dp))
                            Spacer(Modifier.size(4.dp))
                            Text("计算器", style = MaterialTheme.typography.labelLarge)
                        }
                    }
                }

                if (!isTransfer) {
                    EntryCard(Modifier.bringIntoViewRequester(categoryPosition)) {
                        FlowRow(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text("常用分类", Modifier.align(Alignment.CenterVertically).semantics { heading() },
                                style = MaterialTheme.typography.titleSmall)
                            LedgerButton(
                                onClick = { keyboardController?.hide(); showCategoryPicker = true },
                                modifier = Modifier.focusRequester(allCategoriesFocus),
                                enabled = !isSaving,
                                style = LedgerButtonStyle.Text,
                                contentPadding = PaddingValues(horizontal = 4.dp)
                            ) {
                                EntryIcon(EntryGlyph.Grid, Modifier.size(17.dp))
                                Spacer(Modifier.size(5.dp))
                                Text("全部分类")
                            }
                        }
                        EntryCategoryGrid(
                            visibleEntryCategories(topCategories, selectedCategory), selectedCategoryId, !isSaving
                        ) { category ->
                            categoryChanged = categoryChanged || selectedCategoryId != category.id
                            selectedCategoryId = category.id
                        }
                        if (submitAttempted && categoryId == null) {
                            Text("请选择分类", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }

                EntryCard(Modifier.bringIntoViewRequester(transferPosition)) {
                    Text("记账详情", Modifier.semantics { heading() }, style = MaterialTheme.typography.titleSmall)
                    Spacer(Modifier.height(4.dp))
                    if (isTransfer) {
                        if (accounts.size >= 2) {
                            EntryAccountPicker(
                                "转出账户", "转出账户", EntryGlyph.Expense, selectedAccountId,
                                accounts, accountBalances, !isSaving, "请选择", "entry-source-account"
                            ) { selectedAccountId = it }
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            EntryAccountPicker(
                                "转入账户", "转入账户", EntryGlyph.Income, selectedToAccountId,
                                accounts, accountBalances, !isSaving, "请选择", "entry-target-account"
                            ) { selectedToAccountId = it }
                        }
                        transferIssue?.takeIf { showTransferIssue }?.let {
                            Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                        }
                    } else if (accounts.isNotEmpty()) {
                        val visibleAccountId = selectedAccountId?.takeIf { id -> accounts.any { it.id == id } }
                            ?: accounts.firstOrNull { editingTransaction == null && it.isDefault }?.id
                        EntryAccountPicker(
                            "账户", "选择账户", EntryGlyph.Wallet, visibleAccountId,
                            accounts, accountBalances, !isSaving, "未指定账户", "entry-account"
                        ) { selectedAccountId = it }
                    }
                    if (isTransfer || accounts.isNotEmpty()) {
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    }

                    Row(
                        Modifier.fillMaxWidth().heightIn(min = 48.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        EntryDetailLabel("标签", EntryGlyph.Tag, EntryTone.Violet)
                        val tagPalette = EntryTone.Violet.palette()
                        LazyRow(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                            items(tags, key = { it.id }) { tag ->
                                val tagged = selectedTagIds?.contains(tag.id) == true
                                FilterChip(
                                    selected = tagged,
                                    enabled = selectedTagIds != null && !isSaving,
                                    onClick = { selectedTagIds = selectedTagIds?.let { if (tagged) it - tag.id else it + tag.id } },
                                    modifier = Modifier.heightIn(min = 48.dp).testTag("entry-tag-${tag.id}"),
                                    label = { Text("${tag.icon} ${tag.name}") },
                                    colors = FilterChipDefaults.filterChipColors(
                                        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                                        selectedContainerColor = tagPalette.background,
                                        selectedLabelColor = tagPalette.foreground
                                    )
                                )
                            }
                        }
                        LedgerButton(
                            onClick = { keyboardController?.hide(); onRequestAddTag() },
                            style = LedgerButtonStyle.Text,
                            enabled = !isSaving,
                            contentPadding = PaddingValues(horizontal = 2.dp)
                        ) { Text("新建标签", style = MaterialTheme.typography.labelSmall) }
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    Row(
                        Modifier.fillMaxWidth().padding(top = 5.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        EntryDetailLabel(
                            "备注", EntryGlyph.Note, EntryTone.Neutral,
                            Modifier.heightIn(min = 48.dp).clickable(enabled = !isSaving) {
                                noteFocus.requestFocus()
                                keyboardController?.show()
                            }
                        )
                        val notePalette = EntryTone.Neutral.palette()
                        OutlinedTextField(
                            value = description,
                            onValueChange = { if (it.length <= 100) description = it },
                            placeholder = { Text("直接输入备注（选填）", style = MaterialTheme.typography.bodySmall) },
                            modifier = Modifier.weight(1f).focusRequester(noteFocus).testTag("entry-note")
                                .semantics { contentDescription = "备注" },
                            enabled = !isSaving,
                            shape = RoundedCornerShape(10.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedContainerColor = notePalette.background,
                                unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                                unfocusedBorderColor = Color.Transparent
                            ),
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Text, imeAction = ImeAction.Done),
                            keyboardActions = KeyboardActions(onDone = { keyboardController?.hide() })
                        )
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
                            showCategoryPicker = false
                            scope.launch {
                                withFrameNanos { }
                                categoryPosition.bringIntoView()
                            }
                        },
                        onRequestAdd = { onRequestAddCategory(selectedType) },
                        onDismiss = {
                            showCategoryPicker = false
                            returnFocus(allCategoriesFocus)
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
                if (showTemplatePicker) {
                    EntryTemplatePicker(
                        templates = filteredTemplates,
                        categories = categories,
                        onDismiss = { showTemplatePicker = false }
                    ) { template ->
                        categoryChanged = categoryChanged || selectedCategoryId != template.categoryId
                        selectedCategoryId = template.categoryId
                        amount = MoneyExpression.formatCents(template.amountCents)
                        description = template.description
                        selectedAccountId = template.accountId
                        showTemplatePicker = false
                        onTemplateApplied(template)
                    }
                }
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    val summary = when (selectedType) {
                        TransactionType.TRANSFER -> {
                            val source = accounts.firstOrNull { it.id == selectedAccountId }?.name
                            val target = accounts.firstOrNull { it.id == selectedToAccountId }?.name
                            if (source != null && target != null) "$source → $target" else "转账"
                        }
                        TransactionType.EXPENSE -> listOfNotNull("支出", selectedCategory?.name).joinToString(" · ")
                        TransactionType.INCOME -> listOfNotNull("收入", selectedCategory?.name).joinToString(" · ")
                    }
                    Text(
                        summary, Modifier.weight(1f),
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (filteredTemplates.isNotEmpty()) {
                        LedgerButton(
                            onClick = {
                                keyboardController?.hide()
                                showTemplatePicker = true
                            },
                            enabled = !isSaving,
                            style = LedgerButtonStyle.Text,
                            contentPadding = PaddingValues(horizontal = 4.dp)
                        ) {
                            EntryIcon(EntryGlyph.Template, Modifier.size(17.dp))
                            Spacer(Modifier.size(5.dp))
                            Text("快捷模板")
                        }
                    }
                }
                if (saveError != null) {
                    Text(saveError, Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                        color = MaterialTheme.colorScheme.error)
                }
                Spacer(Modifier.height(6.dp))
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
                    modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp).testTag("entry-save"),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    if (isSaving) {
                        CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
                    } else {
                        EntryIcon(EntryGlyph.Check, Modifier.size(18.dp))
                    }
                    Spacer(Modifier.size(8.dp))
                    Text(if (isSaving) "保存中…" else if (editingTransaction != null) "保存修改" else "保存记账",
                        style = MaterialTheme.typography.titleMedium)
                }
                Spacer(Modifier.height(16.dp))
            }
            if (showCalculator) {
                EntryCalculatorDialog(
                    initialAmount = amount,
                    onDismiss = { showCalculator = false },
                    onApply = { value ->
                        amount = value
                        showCalculator = false
                    }
                )
            }
        }
    }
    }
}


@Composable
private fun EntryTemplatePicker(
    templates: List<QuickTemplate>,
    categories: List<Category>,
    onDismiss: () -> Unit,
    onSelect: (QuickTemplate) -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("快捷模板") },
        text = {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                items(templates, key = { it.id }) { template ->
                    val category = categories.firstOrNull { it.id == template.categoryId }
                    Surface(
                        onClick = { onSelect(template) },
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("entry-template-${template.id}"),
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow
                    ) {
                        Row(
                            Modifier.padding(9.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            if (category == null) EntryBadge(EntryGlyph.Template, EntryTone.Mint) else EntryCategoryBadge(category)
                            Text(template.description.ifBlank { category?.name ?: "记账模板" }, Modifier.weight(1f))
                            Text(formatCurrencyCents(template.amountCents), fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = { LedgerButton(onClick = onDismiss, style = LedgerButtonStyle.Text) { Text("关闭") } }
    )
}

@Composable
private fun EntryDetailLabel(
    label: String,
    glyph: EntryGlyph,
    tone: EntryTone,
    modifier: Modifier = Modifier
) {
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(7.dp), verticalAlignment = Alignment.CenterVertically) {
        EntryBadge(glyph, tone)
        Text(label, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun EntryAccountPicker(
    label: String,
    title: String,
    glyph: EntryGlyph,
    selectedId: Long?,
    accounts: List<Account>,
    balances: Map<Long, Double>,
    enabled: Boolean,
    placeholder: String,
    tag: String,
    onSelect: (Long) -> Unit
) {
    var show by remember { mutableStateOf(false) }
    val currentAccount = accounts.firstOrNull { it.id == selectedId }
    val keyboardController = LocalSoftwareKeyboardController.current
    Surface(
        onClick = {
            keyboardController?.hide()
            show = true
        },
        enabled = enabled,
        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag(tag),
        color = MaterialTheme.colorScheme.surface
    ) {
        Row(
            Modifier.padding(vertical = 5.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            EntryDetailLabel(label, glyph, EntryTone.Blue)
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.End) {
                Text(currentAccount?.name ?: placeholder, textAlign = TextAlign.End, style = MaterialTheme.typography.bodyMedium)
                currentAccount?.let {
                    Text(
                        formatCurrency(balances[it.id] ?: 0.0),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            EntryIcon(EntryGlyph.Next, Modifier.size(14.dp), MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
    if (show && enabled) {
        AlertDialog(
            onDismissRequest = { show = false },
            title = { Text(title) },
            text = {
                LazyColumn(Modifier.fillMaxWidth().heightIn(max = 320.dp).testTag("$tag-options")) {
                    items(accounts, key = { it.id }) { account ->
                        Surface(
                            onClick = { onSelect(account.id); show = false },
                            modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)
                                .heightIn(min = 48.dp).testTag("$tag-option-${account.id}")
                                .semantics { selected = account.id == selectedId },
                            shape = RoundedCornerShape(12.dp),
                            color = if (account.id == selectedId) MaterialTheme.colorScheme.primaryContainer
                                else MaterialTheme.colorScheme.surfaceContainerLow
                        ) {
                            Row(
                                Modifier.padding(8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                EntryBadge(EntryGlyph.Wallet, EntryTone.Blue)
                                Column(Modifier.weight(1f)) {
                                    Text(account.name, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                                    Text(formatCurrency(balances[account.id] ?: 0.0), style = MaterialTheme.typography.labelSmall)
                                }
                                if (account.id == selectedId) EntryIcon(EntryGlyph.Check, Modifier.size(16.dp))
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
                    singleLine = true, modifier = Modifier.fillMaxWidth().testTag("entry-category-search"), label = { Text("搜索分类") }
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
                                    modifier = Modifier.weight(1f).testTag("entry-picker-category-${category.id}")
                                        .semantics { selected = category.id == selectedId },
                                    style = if (category.id == selectedId) LedgerButtonStyle.Tonal else LedgerButtonStyle.Text,
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp)
                                ) {
                                    EntryCategoryBadge(category)
                                    Spacer(Modifier.size(7.dp))
                                    Text(category.name, Modifier.weight(1f))
                                    if (category.id == selectedId) EntryIcon(EntryGlyph.Check, Modifier.size(16.dp))
                                }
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
