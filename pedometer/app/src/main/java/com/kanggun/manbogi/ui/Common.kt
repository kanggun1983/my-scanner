package com.kanggun.manbogi.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp

@Composable
fun SectionCard(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
    ) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp), content = content)
    }
}

/** 손가락이 큰 분도 누르기 쉬운 − 값 + 조절기 */
@Composable
fun Stepper(
    value: String,
    onMinus: () -> Unit,
    onPlus: () -> Unit,
    minusLabel: String,
    plusLabel: String,
) {
    Row(
        Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        FilledTonalButton(
            onClick = onMinus,
            modifier = Modifier.size(64.dp).semantics { contentDescription = minusLabel },
            shape = RoundedCornerShape(16.dp),
            contentPadding = PaddingValues(0.dp),
        ) { Text("−", fontSize = fixedSp(30), fontWeight = FontWeight.Bold) }
        Text(
            value,
            modifier = Modifier.weight(1f).padding(horizontal = 8.dp),
            style = MaterialTheme.typography.headlineMedium,
            textAlign = TextAlign.Center,
        )
        FilledTonalButton(
            onClick = onPlus,
            modifier = Modifier.size(64.dp).semantics { contentDescription = plusLabel },
            shape = RoundedCornerShape(16.dp),
            contentPadding = PaddingValues(0.dp),
        ) { Text("+", fontSize = fixedSp(30), fontWeight = FontWeight.Bold) }
    }
}

/** 큰 선택 버튼 (선택된 것은 진한 색) */
@Composable
fun ChoiceButton(
    text: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = if (selected) {
        androidx.compose.material3.ButtonDefaults.buttonColors()
    } else {
        androidx.compose.material3.ButtonDefaults.filledTonalButtonColors()
    }
    androidx.compose.material3.Button(
        onClick = onClick,
        modifier = modifier.heightIn(min = 56.dp).widthIn(min = 56.dp),
        shape = RoundedCornerShape(16.dp),
        colors = colors,
    ) {
        Text(
            (if (selected) "✓ " else "") + text,
            style = MaterialTheme.typography.labelLarge,
            textAlign = TextAlign.Center,
        )
    }
}

/** 글자 크기 설정과 상관없이 일정한 크기 (버튼 안 기호처럼 넘치면 안 되는 곳에 사용) */
@Composable
fun fixedSp(dpValue: Int): TextUnit = with(LocalDensity.current) { dpValue.dp.toSp() }
