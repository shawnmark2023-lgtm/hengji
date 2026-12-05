package com.hengji.app.navigation

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.automirrored.outlined.ReceiptLong
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.ui.graphics.vector.ImageVector

enum class AppDestination(
    val label: String,
    val supportingLabel: String,
    val icon: ImageVector,
    val selectedIcon: ImageVector = icon,
) {
    Overview("首页", "这个月花了多少", Icons.Outlined.Home, Icons.Filled.Home),
    Ledger("账单", "每一笔收入和支出", Icons.AutoMirrored.Outlined.ReceiptLong, Icons.AutoMirrored.Filled.ReceiptLong),
    Assets("我的物品", "买了多久、还值多少", Icons.Outlined.Inventory2, Icons.Filled.Inventory2),
    Insights("智能分析", "看懂钱花到哪里", Icons.Outlined.AutoAwesome, Icons.Filled.AutoAwesome),
    Settings("设置", "数据、外观和隐私", Icons.Outlined.Settings, Icons.Filled.Settings),
}
