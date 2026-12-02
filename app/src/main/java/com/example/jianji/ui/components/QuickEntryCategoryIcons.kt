package com.example.jianji.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.jianji.data.Category
import com.example.jianji.data.defaultCategoryTree

internal data class EntryCategoryIcon(
    val glyph: EntryGlyph,
    val tone: EntryTone,
    val customIcon: String? = null
)

private val originalIcons by lazy {
    defaultCategoryTree().flatMap { listOf(it) + it.subs }.associate { (it.type to it.name) to it.icon }
}

private val defaultIconStyles = buildMap {
    fun style(glyph: EntryGlyph, tone: EntryTone, vararg names: String) {
        names.forEach { put(it, EntryCategoryIcon(glyph, tone)) }
    }
    style(EntryGlyph.Food, EntryTone.Warm, "餐饮", "食材", "零食")
    style(EntryGlyph.Transit, EntryTone.Blue, "公用交通", "交通类", "汽车加油", "汽车充电", "车辆保养", "车辆维修", "过路费", "停车费", "车险", "交通违章")
    style(EntryGlyph.Shopping, EntryTone.Violet, "购物")
    style(EntryGlyph.Home, EntryTone.Amber, "租房", "生活类")
    style(EntryGlyph.Light, EntryTone.Amber, "水电煤气")
    style(EntryGlyph.Supplies, EntryTone.Mint, "日用品")
    style(EntryGlyph.Fruit, EntryTone.Rose, "水果")
    style(EntryGlyph.Phone, EntryTone.Violet, "通讯", "电子产品")
    style(EntryGlyph.Health, EntryTone.Rose, "医疗", "运动")
    style(EntryGlyph.Book, EntryTone.Blue, "学习提升", "教育")
    style(EntryGlyph.Salary, EntryTone.Blue, "工资")
    style(EntryGlyph.Gift, EntryTone.Rose, "奖金", "人情往来")
    style(EntryGlyph.Trend, EntryTone.Mint, "投资收益")
    style(EntryGlyph.Wallet, EntryTone.Amber, "其他收入")
}

internal fun resolveEntryCategoryIcon(category: Category): EntryCategoryIcon {
    if (category.isDefault && category.icon == originalIcons[category.type to category.name]) {
        defaultIconStyles[category.name]?.let { return it }
    }
    return EntryCategoryIcon(EntryGlyph.Folder, EntryTone.Neutral, category.icon.takeIf(String::isNotBlank))
}

@Composable
internal fun EntryCategoryBadge(category: Category, compact: Boolean = false) {
    val icon = resolveEntryCategoryIcon(category)
    if (icon.customIcon == null) {
        EntryBadge(icon.glyph, icon.tone, compact = compact)
    } else {
        Surface(Modifier.size(entryBadgeSize(compact)).clearAndSetSemantics {}, shape = entryBadgeShape(compact),
            color = icon.tone.palette().background) {
            Box(contentAlignment = Alignment.Center) {
                Text(icon.customIcon, fontSize = if (compact) 13.sp else 18.sp, maxLines = 1)
            }
        }
    }
}
