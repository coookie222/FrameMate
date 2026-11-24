package com.framemate.app.learn

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.framemate.app.R
import com.framemate.app.ui.components.BarIconButton
import com.framemate.app.ui.components.FmRadio
import com.framemate.app.ui.components.FmTopBar
import com.framemate.app.ui.components.PrimaryButton
import com.framemate.app.ui.components.TagChip
import com.framemate.app.ui.components.cornerBrackets
import com.framemate.app.ui.components.fmCard
import com.framemate.app.ui.theme.FmColors
import com.framemate.app.ui.theme.FmType

/** L03 학습 · 목표 선택 */
@Composable
fun LearnGoalScreen(
    initial: LearningGoal,
    onBack: () -> Unit,
    onStart: (LearningGoal) -> Unit,
) {
    var selected by rememberSaveable { mutableStateOf(initial) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(FmColors.SurfaceBase)
            .statusBarsPadding()
            .navigationBarsPadding(),
    ) {
        FmTopBar(
            title = "사진 찍기 학습",
            navigation = { BarIconButton(R.drawable.ic_back, "뒤로", onBack) },
        )
        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp),
        ) {
            Text("어떤 사진을\n연습할까요?", style = FmType.Title)
            Text(
                "고른 목표에 맞춰 코치가 보는 기준이 바뀌어요.",
                style = FmType.Body,
                modifier = Modifier.padding(top = 4.dp),
            )
            Spacer(Modifier.height(18.dp))
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                LearningGoal.entries.forEach { goal ->
                    GoalCard(goal, goal == selected) { selected = goal }
                }
            }
            Spacer(Modifier.height(24.dp))
        }
        PrimaryButton(
            text = "${withRo(selected.label)} 카메라 켜기",
            onClick = { onStart(selected) },
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 20.dp, end = 20.dp, bottom = 28.dp),
        )
    }
}

@Composable
private fun GoalCard(goal: LearningGoal, selected: Boolean, onClick: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .then(if (selected) Modifier.cornerBrackets(outset = 2.dp) else Modifier)
            .fmCard(border = if (selected) Color.Transparent else FmColors.Border08)
            .clickable(onClick = onClick)
            .padding(16.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(goal.label, style = FmType.Section)
            FmRadio(selected)
        }
        Text(goal.description, style = FmType.Body, modifier = Modifier.padding(top = 2.dp))
        Row(
            modifier = Modifier.padding(top = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            goal.kinds.forEach { TagChip(it.chip, strong = selected) }
        }
    }
}
