package com.aryan.expensetracker.feature.transactions

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import com.aryan.expensetracker.core.config.AppConfig
import com.aryan.expensetracker.core.db.entity.TransactionEntity
import com.aryan.expensetracker.core.ui.theme.LineIcons
import com.aryan.expensetracker.core.ui.theme.LocalExtraColors

// a wallet for cash, the UPI mark for upi, a bank for every other bank row, a checkbox while selecting
@Composable
fun RowAvatar(row: TransactionEntity, selection: RowSelection) {
    if (selection.isActive) {
        Box(modifier = Modifier.size(44.dp), contentAlignment = Alignment.Center) {
            Checkbox(checked = selection.isSelected, onCheckedChange = null)
        }
        return
    }
    val isCash = row.entrySource == AppConfig.ENTRY_CASH
    val circle = if (isCash) {
        Modifier.size(44.dp).clip(CircleShape).background(MaterialTheme.colorScheme.surface)
            .border(1.5.dp, LocalExtraColors.current.accentLine, CircleShape)
    } else {
        Modifier.size(44.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primaryContainer)
    }
    Box(modifier = circle, contentAlignment = Alignment.Center) {
        Icon(avatarIconOf(row), contentDescription = null, tint = LocalExtraColors.current.greenText, modifier = Modifier.size(20.dp))
    }
}

private fun avatarIconOf(row: TransactionEntity): ImageVector {
    if (row.entrySource == AppConfig.ENTRY_CASH) return LineIcons.Wallet
    if (row.method == AppConfig.METHOD_UPI) return LineIcons.Upi
    return LineIcons.Bank
}
