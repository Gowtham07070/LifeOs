@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package com.lifeos.app

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lifeos.core.EntryKind
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.TextStyle
import java.util.Locale

/** Everything Home can open. Kept in one place so LifeScreen owns navigation. */
internal class HomeActions(
    val onMoney: () -> Unit, val onTask: () -> Unit, val onShare: () -> Unit,
    val onTasks: () -> Unit, val onHabits: () -> Unit, val onFocus: () -> Unit, val onReels: () -> Unit,
    val onCaptured: () -> Unit, val onReports: () -> Unit, val onPlanning: () -> Unit, val onLedger: () -> Unit,
    val onSignIn: () -> Unit, val onEdit: (Expense) -> Unit, val onSharedStep: (SharedNeed) -> Unit,
)

/** A habit's current run of check-ins, ending today, or yesterday if today isn't checked yet. */
internal fun currentStreak(checked: Set<String>, today: LocalDate): Int {
    var day = if (today.toString() in checked) today else today.minusDays(1)
    var run = 0
    while (day.toString() in checked && run < 3660) { run++; day = day.minusDays(1) }
    return run
}

/**
 * "November was your best saving month since August": last month's net beat every month after the
 * most recent month that did better. Null when last month saved nothing or the month before it
 * did at least as well, so the win is only shown when it is true.
 */
internal fun bestMonthWin(entries: List<Expense>, today: LocalDate, zone: ZoneId): String? {
    val nets = runCatching {
        entries.groupBy { YearMonth.from(Instant.ofEpochMilli(it.createdAt).atZone(zone)) }.mapValues { (_, rows) ->
            rows.fold(0L) { sum, e -> if (e.kind == "INCOME") Math.addExact(sum, e.amountPaise) else Math.subtractExact(sum, e.amountPaise) }
        }
    }.getOrNull() ?: return null
    val last = YearMonth.from(today).minusMonths(1)
    val lastNet = nets[last] ?: return null
    if (lastNet <= 0) return null
    val earlier = nets.keys.filter { it < last }.sortedDescending()
    if (earlier.isEmpty()) return null
    val name = { m: YearMonth -> m.month.getDisplayName(TextStyle.FULL, Locale.getDefault()) }
    val beaten = earlier.firstOrNull { nets.getValue(it) >= lastNet }
    return when {
        beaten == null -> "${name(last)} was your best saving month so far"
        beaten == last.minusMonths(1) -> null
        else -> "${name(last)} was your best saving month since ${name(beaten)}"
    }
}

@Composable internal fun HomeScreen(repo: LifeRepository, shared: SharedSummary, sharedQueued: Set<String>, actions: HomeActions) {
    val context = LocalContext.current
    val entries by repo.expenses.collectAsStateWithLifecycle(initialValue = emptyList())
    val tasks by repo.tasks.collectAsStateWithLifecycle(initialValue = emptyList())
    val habits by repo.habits.habits.collectAsStateWithLifecycle(initialValue = emptyList())
    val days by repo.habits.days.collectAsStateWithLifecycle(initialValue = emptyList())
    val sessions by repo.focusSessions.collectAsStateWithLifecycle(initialValue = emptyList())
    val goals by repo.goals.collectAsStateWithLifecycle(initialValue = emptyList())
    val moves by repo.savingsMovements.collectAsStateWithLifecycle(initialValue = emptyList())
    val detected by repo.detectedPayments.collectAsStateWithLifecycle(initialValue = emptyList())
    val accounts by repo.accounts.collectAsStateWithLifecycle(initialValue = emptyList())
    val videos by rememberVideoCounts()
    val focusGoal = remember { FocusGoal.minutes(context) }
    val zone = remember { ZoneId.systemDefault() }
    val today = LocalDate.now(zone)
    val todayIso = today.toString()

    // Rings: today at a glance.
    val dueToday = tasks.filter { t -> t.dueDate != null && (t.dueDate == todayIso || (t.dueDate < todayIso && !t.done)) }
    val tasksDone = dueToday.count { it.done }
    val active = habits.filter { it.active }
    val checkedToday = days.count { d -> d.day == todayIso && active.any { it.id == d.habitId } }
    val focusToday = focusMinutesOn(sessions, today, zone)
    val watched = videos.sumOf { it.count }
    val allowed = videos.sumOf { it.goal }.coerceAtLeast(1)
    val rings = listOf(
        RingValue("Tasks", if (dueToday.isEmpty()) "Nothing due today" else "$tasksDone of ${dueToday.size} done",
            if (dueToday.isEmpty()) 0f else tasksDone.toFloat() / dueToday.size, Tone.PRIMARY),
        RingValue("Habits", if (active.isEmpty()) "No habits yet" else "$checkedToday of ${active.size} today",
            if (active.isEmpty()) 0f else checkedToday.toFloat() / active.size, Tone.LOTUS),
        RingValue("Focus", "$focusToday of $focusGoal min", focusToday.toFloat() / focusGoal, Tone.GOLD),
        RingValue("Reels and Shorts", "$watched of $allowed allowed", watched.toFloat() / allowed, Tone.SKY),
    )
    val ringActions = listOf(actions.onTasks, actions.onHabits, actions.onFocus, actions.onReels)

    // Small wins.
    val streak = remember(active, days, todayIso) {
        val byHabit = days.groupBy { it.habitId }.mapValues { (_, rows) -> rows.map { it.day }.toSet() }
        active.map { it to currentStreak(byHabit[it.id].orEmpty(), today) }.maxByOrNull { it.second }
    }
    val bestMonth = remember(entries, todayIso) { bestMonthWin(entries, today, zone) }

    // This month's money.
    val month = remember(entries, todayIso) {
        runCatching {
            com.lifeos.core.FinanceReport.monthly(entries.map { com.lifeos.core.ReportEntry(EntryKind.valueOf(it.kind), it.amountPaise, it.category, it.createdAt) }, YearMonth.from(today), zone)
        }.getOrNull()
    }
    val waiting = detected.filter { it.status in awaitingReviewStatuses }

    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        StudioCard(Modifier.fillMaxWidth()) {
            BoxWithConstraints(Modifier.fillMaxWidth().padding(16.dp)) {
                val stack = maxWidth < 320.dp || LocalDensity.current.fontScale > 1.3f
                val legend: @Composable (Modifier) -> Unit = { m ->
                    Column(m, verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        rings.forEachIndexed { i, ring -> RingLegend(ring, ringActions[i]) }
                    }
                }
                if (stack) Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    LifeRings(rings); legend(Modifier.fillMaxWidth())
                } else Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    LifeRings(rings); legend(Modifier.weight(1f))
                }
            }
        }

        if ((streak != null && streak.second >= 2) || bestMonth != null) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (streak != null && streak.second >= 2) WinPill(R.drawable.studio_flame, "${streak.second}-day ${streak.first.title} streak", Tone.GOLD)
                if (bestMonth != null) WinPill(R.drawable.studio_trophy, bestMonth, Tone.WIN)
            }
        }

        SharedCard(shared, sharedQueued, actions)

        if (waiting.isNotEmpty()) {
            val first = waiting.first()
            StudioBanner(
                title = if (waiting.size == 1) "1 captured payment to approve" else "${waiting.size} captured payments to approve",
                detail = first.source + " " + Inr.format(first.amountPaise) + (if (waiting.size > 1) " and ${waiting.size - 1} more" else "") + ", already filled in for you.",
                action = "Review", onClick = actions.onCaptured)
        }

        MonthHero(month)

        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val stack = maxWidth < 300.dp || LocalDensity.current.fontScale > 1.3f
            val buttons: @Composable (Modifier) -> Unit = { m ->
                StudioAccent(onClick = actions.onMoney, modifier = m) { ButtonIcon(R.drawable.studio_plus); Text("Money") }
                StudioSecondary(onClick = actions.onTask, modifier = m) { ButtonIcon(R.drawable.nav_tasks); Text("Task") }
                StudioSecondary(onClick = actions.onShare, modifier = m) { ButtonIcon(R.drawable.studio_share); Text("Share") }
            }
            if (stack) Column(verticalArrangement = Arrangement.spacedBy(10.dp)) { buttons(Modifier.fillMaxWidth()) }
            else Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) { buttons(Modifier.weight(1f)) }
        }

        val history = remember(entries, todayIso) {
            runCatching {
                val rows = entries.map { com.lifeos.core.ReportEntry(EntryKind.valueOf(it.kind), it.amountPaise, it.category, it.createdAt) }
                (5 downTo 0).map { offset ->
                    val m = YearMonth.from(today).minusMonths(offset.toLong())
                    val r = com.lifeos.core.FinanceReport.monthly(rows, m, zone)
                    PlotPoint(m.month.getDisplayName(TextStyle.SHORT, Locale.getDefault()), r.income / 100.0, r.expenses / 100.0)
                }
            }.getOrDefault(emptyList())
        }
        TrendChart("Cash flow", history, "Came in", "Spent", format = { Inr.whole((it * 100).toLong()) }, action = "Reports", onAction = actions.onReports)

        GoalCard(goals.firstOrNull(), moves, actions.onPlanning)

        StudioSection("Recent", "All entries", actions.onLedger)
        StudioCard(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(horizontal = 14.dp, vertical = 4.dp)) {
                if (entries.isEmpty()) Text("Nothing recorded yet. Tap Money to add what came in or what you spent.",
                    modifier = Modifier.padding(vertical = 12.dp), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                entries.take(5).forEachIndexed { i, e ->
                    if (i > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    LedgerRow(e, accounts, onClick = { actions.onEdit(e) })
                }
            }
        }
    }
}

@Composable private fun ButtonIcon(id: Int) {
    Icon(painterResource(id), contentDescription = null, modifier = Modifier.size(18.dp))
    Spacer(Modifier.width(6.dp))
}

@Composable private fun RingLegend(ring: RingValue, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).clip(RoundedCornerShape(12.dp)).clickable(role = Role.Button, onClick = onClick)
        .padding(horizontal = 6.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Box(Modifier.size(10.dp).background(ring.tone.solid(), CircleShape))
        Column(Modifier.weight(1f)) {
            Text(ring.label, style = MaterialTheme.typography.titleSmall)
            Text(ring.detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable private fun WinPill(icon: Int, text: String, tone: Tone) {
    Row(Modifier.clip(RoundedCornerShape(19.dp)).background(tone.soft()).padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Icon(painterResource(icon), contentDescription = null, tint = tone.ink(), modifier = Modifier.size(16.dp))
        Text(text, style = MaterialTheme.typography.labelLarge, color = tone.ink())
    }
}

private fun initials(name: String?): String =
    name?.trim()?.split(Regex("\\s+"))?.filter { it.isNotEmpty() }?.take(2)?.joinToString("") { it.take(1).uppercase() }?.ifEmpty { null } ?: "?"

@Composable private fun SharedCard(shared: SharedSummary, queued: Set<String>, actions: HomeActions) {
    val needs = shared.needs.filter { it.stepKey !in queued }
    StudioCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Shared with friends", style = MaterialTheme.typography.headlineSmall, modifier = Modifier.weight(1f))
                if (shared.signedIn) TextButton(onClick = actions.onShare) { Text("Open") }
            }
            when {
                !shared.signedIn -> {
                    Text("Sign in with Google to hand tasks to friends and see what they send you.", style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                    StudioSecondary(onClick = actions.onSignIn, small = true) { Text("Sign in") }
                }
                needs.isEmpty() && shared.requests == 0 -> Text("Nothing is waiting on you.", style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                else -> {
                    needs.take(3).forEachIndexed { i, need ->
                        val tone = if (i % 2 == 0) Tone.GOLD else Tone.LOTUS
                        val friend = need.friend ?: "A friend"
                        val detail = if (need.actionLabel == "Approve") "$friend handed it back"
                            else "From $friend" + (need.task.due?.let { ", due " + displayDate(it) } ?: "")
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            Box(Modifier.size(40.dp).background(tone.soft(), CircleShape), contentAlignment = Alignment.Center) {
                                Text(initials(need.friend), style = MaterialTheme.typography.labelLarge, color = tone.ink())
                            }
                            Column(Modifier.weight(1f)) {
                                Text(need.task.title, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                Text(detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            StudioSecondary(onClick = { actions.onSharedStep(need) }, small = true) { Text(need.actionLabel) }
                        }
                    }
                    val more = needs.size - 3
                    if (more > 0) Text("$more more in Shared", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    if (shared.requests > 0) Text(if (shared.requests == 1) "1 friend request is waiting in Shared." else "${shared.requests} friend requests are waiting in Shared.",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

/** The month's colour card, used on Home and on the Finance ledger. */
@Composable internal fun MonthHero(month: com.lifeos.core.ReportMonth?) {
    val mute = Life.tones.heroMute
    StudioHero {
        Text("Net this month", style = MaterialTheme.typography.bodySmall, color = mute)
        Text(month?.let { Inr.whole(it.net) } ?: "Check your entries", style = MoneyStyle.copy(
            fontSize = MaterialTheme.typography.displayMedium.fontSize, lineHeight = MaterialTheme.typography.displayMedium.lineHeight))
        Row(Modifier.fillMaxWidth().padding(top = 6.dp)) {
            Column(Modifier.weight(1f)) {
                Text("Came in", style = MaterialTheme.typography.bodySmall, color = mute)
                Text(month?.let { Inr.whole(it.income) } ?: "–", style = MoneyStyle.copy(fontSize = MaterialTheme.typography.headlineSmall.fontSize))
            }
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.End) {
                Text("Spent", style = MaterialTheme.typography.bodySmall, color = mute)
                Text(month?.let { Inr.whole(it.expenses) } ?: "–", style = MoneyStyle.copy(fontSize = MaterialTheme.typography.headlineSmall.fontSize))
            }
        }
        val line = when {
            month == null -> "Some entries couldn't be added up. Open the ledger to check them."
            month.income <= 0 -> "Nothing has come in yet this month."
            month.net <= 0 -> "You spent more than came in this month."
            else -> "You kept " + (month.net * 100 / month.income) + "% of what came in."
        }
        Text("$line From your ledger, not your bank balance.", style = MaterialTheme.typography.bodySmall, color = mute,
            modifier = Modifier.padding(top = 8.dp))
    }
}

@Composable private fun GoalCard(goal: SavingsGoal?, moves: List<SavingsMovement>, onOpen: () -> Unit) {
    StudioCard(onClick = onOpen, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (goal == null) {
                Text("Savings goal", style = MaterialTheme.typography.headlineSmall)
                Text("Pick something to save for, like a trip or a new laptop.", style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            } else {
                val saved = runCatching { moves.filter { it.goalId == goal.id }.fold(0L) { a, m -> Math.addExact(a, m.deltaPaise) } }.getOrDefault(0L)
                val share = (saved.toDouble() / goal.targetPaise.coerceAtLeast(1)).coerceIn(0.0, 1.0)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(goal.name, style = MaterialTheme.typography.headlineSmall, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (share >= 1.0) StudioTag("Reached", Tone.WIN) else Text("${(share * 100).toInt()}%", style = MoneyText)
                }
                Text(Inr.whole(saved) + " saved of " + Inr.whole(goal.targetPaise), style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                StudioProgress(share.toFloat(), tone = if (share >= 1.0) Tone.WIN else Tone.GOLD)
            }
        }
    }
}

/** One ledger entry; tapping it opens the edit sheet. */
@Composable internal fun LedgerRow(e: Expense, accounts: List<Account>, onClick: () -> Unit) {
    val income = e.kind == "INCOME"
    val account = accounts.firstOrNull { it.id == e.accountId }?.name
    StudioRow(e.title, if (income) "Income" + (account?.let { ", $it" } ?: "") else e.category + (account?.let { ", $it" } ?: ""),
        e.signedAmount(), R.drawable.nav_wallet,
        modifier = Modifier.clip(RoundedCornerShape(12.dp)).clickable(role = Role.Button, onClickLabel = "Edit", onClick = onClick),
        tone = if (income) Tone.WIN else Tone.GOLD, valueColor = if (income) Life.tones.winText else androidx.compose.ui.graphics.Color.Unspecified)
}
