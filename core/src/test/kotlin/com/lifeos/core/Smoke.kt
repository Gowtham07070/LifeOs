package com.lifeos.core
fun main() {
    var passed = 0
    fun test(name: String, block: () -> Unit) { block(); println("PASS: $name"); passed++ }
    fun rejects(block: () -> Unit) { check(runCatching(block).isFailure) }
    test("exact paise") { check(Money.parseRupees("250.50") == 25050L) }
    test("invalid precision") { rejects { Money.parseRupees("1.001") } }
    test("negative amount") { rejects { Money.parseRupees("-1") } }
    test("zero amount") { rejects { Money.parseRupees("0") } }
    test("zero share in any written form") { check(listOf("0","0.0","0.00"," 0 ","00.00").all { Money.parseShare(it) == 0L }) }
    test("share keeps exact paise") { check(Money.parseShare(" 120.50 ") == 12050L) }
    run {
        val ist = java.time.ZoneId.of("Asia/Kolkata")
        val utc = java.time.ZoneOffset.UTC
        fun at(text: String) = java.time.LocalDateTime.parse(text).atZone(ist).toInstant().toEpochMilli()
        fun utcDay(text: String) = java.time.LocalDate.parse(text).atStartOfDay(utc).toInstant().toEpochMilli()
        test("calendar window is today plus seven days in the person's zone") {
            val (from, until) = CalendarAgenda.window(at("2026-12-14T23:30"), ist)
            check(from == at("2026-12-14T00:00") && until == at("2026-12-21T00:00"))
            rejects { CalendarAgenda.window(0, ist, 0) }
        }
        test("calendar titles and places are cleaned and capped") {
            check(CalendarAgenda.cleanTitle("  Team\n  sync ") == "Team sync")
            check(CalendarAgenda.cleanTitle(null) == CalendarAgenda.UNTITLED && CalendarAgenda.cleanTitle("   ") == CalendarAgenda.UNTITLED)
            check(CalendarAgenda.cleanTitle("x".repeat(500)).length == CalendarAgenda.MAX_TITLE)
            check(CalendarAgenda.cleanLocation(null) == "")
        }
        test("all-day events keep their date in any zone") {
            val holiday = CalendarItem(1, utcDay("2026-12-25"), utcDay("2026-12-26"), "Holiday", true, "", 1)
            check(CalendarAgenda.day(holiday, ist) == java.time.LocalDate.parse("2026-12-25"))
            check(CalendarAgenda.day(holiday, java.time.ZoneId.of("America/Los_Angeles")) == java.time.LocalDate.parse("2026-12-25"))
        }
        test("agenda groups by day, all-day first, then by time") {
            val (from, until) = CalendarAgenda.window(at("2026-12-14T09:00"), ist)
            val items = listOf(
                CalendarItem(3, at("2026-12-15T15:00"), at("2026-12-15T16:00"), "Review", false, "", 1),
                CalendarItem(2, at("2026-12-15T10:00"), at("2026-12-15T11:00"), "Standup", false, "Office", 1),
                CalendarItem(4, utcDay("2026-12-15"), utcDay("2026-12-16"), "Leave", true, "", 2),
                CalendarItem(2, at("2026-12-15T10:00"), at("2026-12-15T11:00"), "Standup", false, "Office", 1),
                CalendarItem(5, at("2026-12-13T10:00"), at("2026-12-13T11:00"), "Yesterday", false, "", 1),
                CalendarItem(6, at("2026-12-21T10:00"), at("2026-12-21T11:00"), "Next week", false, "", 1),
                CalendarItem(7, at("2026-12-13T22:00"), at("2026-12-14T02:00"), "Late night", false, "", 1),
                CalendarItem(8, at("2026-12-16T10:00"), at("2026-12-16T09:00"), "Broken", false, "", 1),
            )
            val agenda = CalendarAgenda.agenda(items, from, until, ist)
            check(agenda.keys.toList() == listOf(java.time.LocalDate.parse("2026-12-14"), java.time.LocalDate.parse("2026-12-15")))
            check(agenda.getValue(java.time.LocalDate.parse("2026-12-15")).map { it.title } == listOf("Leave", "Standup", "Review"))
            check(agenda.getValue(java.time.LocalDate.parse("2026-12-14")).single().title == "Late night")
            rejects { CalendarAgenda.agenda(items, until, from, ist) }
        }
        test("calendar task id is stable per occurrence") {
            val a = CalendarItem(9, at("2026-12-15T10:00"), at("2026-12-15T11:00"), "Gym", false, "", 1)
            check(CalendarAgenda.taskId(a) == CalendarAgenda.taskId(a.copy(title = "Renamed")))
            check(CalendarAgenda.taskId(a) != CalendarAgenda.taskId(a.copy(begin = at("2026-12-22T10:00"))))
        }
        test("calendar task notes show time and place") {
            val time = java.time.format.DateTimeFormatter.ofPattern("HH:mm")
            val meet = CalendarItem(10, at("2026-12-15T10:00"), at("2026-12-15T11:30"), "Vendor call", false, "Koramangala", 1)
            check(CalendarAgenda.taskNotes(meet, ist, time) == "From your calendar: 10:00 to 11:30\nKoramangala")
            check(CalendarAgenda.taskNotes(meet.copy(allDay = true, location = ""), ist, time) == "From your calendar: All day")
        }
    }
    test("negative or sub-paise share rejected") { rejects { Money.parseShare("-1") }; rejects { Money.parseShare("0.001") }; rejects { Money.parseShare("") } }
    test("equal split exact") { check(SplitEngine.equal(100, listOf("c","a","b")) == mapOf("a" to 34L,"b" to 33L,"c" to 33L)) }
    test("duplicate members rejected") { rejects { SplitEngine.equal(100, listOf("a","a")) } }
    test("custom split") { check(SplitEngine.fixed(100, mapOf("a" to 60L,"b" to 40L)).size == 2) }
    test("invalid split rejected") { rejects { SplitEngine.fixed(100, mapOf("a" to 90L)) } }
    test("partial repayment") { check(SplitEngine.outstanding(500, 200) == 300L) }
    test("overpayment rejected") { rejects { SplitEngine.outstanding(500, 501) } }
    test("assignee accepts") { check(TaskWorkflow.transition(AssignmentState.ASSIGNED, AssignmentState.ACCEPTED,true,false)) }
    test("unauthorized acceptance rejected") { check(!TaskWorkflow.transition(AssignmentState.ASSIGNED, AssignmentState.ACCEPTED,false,false)) }
    test("review required") { check(!TaskWorkflow.transition(AssignmentState.SUBMITTED, AssignmentState.COMPLETED,true,false)) }
    test("reviewer can approve") { check(TaskWorkflow.transition(AssignmentState.SUBMITTED, AssignmentState.COMPLETED,false,true)) }
    val parser = PaymentParser(setOf("gpay", "bank"))
    fun candidate(text: String, source: String = "gpay") = (parser.parse(source, text) as PaymentDetection.Detected).candidate
    test("statement evidence requires unique exact reference amount and direction") {
        val records=StatementMatcher.parse("reference,amount,direction\n123456789012,250.50,DEBIT")
        val c=PaymentCandidate(25050,PaymentDirection.DEBIT,"123456789012",true)
        check(StatementMatcher.match(c,records)!=null)
        check(StatementMatcher.match(c.copy(amountPaise=1),records)==null)
        check(StatementMatcher.match(c.copy(direction=PaymentDirection.CREDIT),records)==null)
        check(StatementMatcher.match(c.copy(reference=null),records)==null)
        check(StatementMatcher.match(c,records+records)==null)
    }
    test("payment exact amount and reference") { check(candidate("Paid ₹250.50 to Shop UPI ref 123456789012") == PaymentCandidate(25050, PaymentDirection.DEBIT, "123456789012", true)) }
    test("Indian digit grouping") { check(candidate("Debited INR 1,23,456.78").amountPaise == 12345678L) }
    test("unapproved notification ignored") { check(parser.parse("unknown", "Paid ₹500") == PaymentDetection.Ignored) }
    test("OTP excluded") { check(parser.parse("bank", "OTP 123456 for paid ₹500") == PaymentDetection.Ignored) }
    test("failed and pending excluded") { listOf("Payment failed: paid ₹500", "Paid ₹500 pending").forEach { check(parser.parse("gpay",it) == PaymentDetection.Ignored) } }
    test("credit requires review") { check(candidate("Credited Rs. 10,000").let { it.direction == PaymentDirection.CREDIT && it.requiresReview }) }
    test("refund separated") { check(candidate("Refunded ₹500 UTR 123456789012").direction == PaymentDirection.REFUND) }
    test("unconfirmed refund reviewed") { check(parser.parse("gpay", "Refund ₹500") is PaymentDetection.Review) }
    test("balance ambiguity reviewed") { check(parser.parse("bank", "Debited ₹500.00 Balance ₹4000") is PaymentDetection.Review) }
    test("invalid commas reviewed") { check(parser.parse("bank", "Debited ₹1,2,3") is PaymentDetection.Review) }
    test("invalid precision reviewed") { check(parser.parse("bank", "Debited ₹1.123") is PaymentDetection.Review) }
    test("duplicate across sources") { val a = candidate("Paid ₹500 UTR 123456789012"); val b = candidate("Debited INR 500 UPI ref 123456789012", "bank"); check(PaymentDeduplication.assess(b,listOf(a)) == DuplicateDecision.DUPLICATE) }
    test("different amount same reference conflict") { val a = candidate("Paid ₹500 UTR 123456789012"); val b = candidate("Paid ₹600 UTR 123456789012"); check(PaymentDeduplication.assess(b,listOf(a)) == DuplicateDecision.CONFLICT) }
    test("refund not merged with debit") { val a = candidate("Paid ₹500 UTR 123456789012"); val b = candidate("Refunded ₹500 UTR 123456789012"); check(PaymentDeduplication.assess(b,listOf(a)) == DuplicateDecision.NEW_CANDIDATE) }
    test("missing reference never auto-merged") { val a = candidate("Paid ₹500"); check(PaymentDeduplication.assess(a,listOf(a)) == DuplicateDecision.REVIEW_NO_REFERENCE) }
    test("repeated identical amount in title and body detected once") { check(candidate("₹250.50 paid to Shop Paid ₹250.50 to Shop successfully") == PaymentCandidate(25050, PaymentDirection.DEBIT, null, true)) }
    test("repeated amount with different grouping detected once") { check(candidate("Rs.1,500 received Rs 1500.00 received from Asha").let { it.amountPaise == 150000L && it.direction == PaymentDirection.CREDIT }) }
    test("different amounts still reviewed") { check(parser.parse("gpay", "Paid ₹100 to Shop ₹120") == PaymentDetection.Review(PaymentReviewReason.AMOUNT_AMBIGUOUS)) }
    test("someone paying the user is incoming") { listOf("Asha paid you ₹100", "Asha sent you ₹100.00", "₹100 received Asha paid you ₹100").forEach { check(candidate(it).direction == PaymentDirection.CREDIT) } }
    test("user paying someone stays outgoing") { check(candidate("You paid ₹100 to Asha").direction == PaymentDirection.DEBIT) }
    test("wallet balance as funding source detected") { check(candidate("Paid Rs.100 to Shop from Paytm Balance").let { it.amountPaise == 10000L && it.direction == PaymentDirection.DEBIT }) }
    test("amount attached to balance reviewed") { listOf("Paid to Shop. Avl Bal ₹4,000", "Paid ₹100. Balance: Rs 900", "Paid ₹100 balance is INR 900").forEach { check(parser.parse("gpay", it) == PaymentDetection.Review(PaymentReviewReason.AMOUNT_AMBIGUOUS)) } }
    test("paid and received from the user's side reviewed") { check(parser.parse("gpay", "Paid ₹100 and received ₹100") == PaymentDetection.Review(PaymentReviewReason.MULTIPLE_DIRECTIONS)) }
    test("review reasons are fixed labels") { check(PaymentReviewReason.all.size == PaymentReviewReason.all.toSet().size) }
    test("empty ledger totals") { check(LedgerTotals.summarize(emptyList()) == LedgerSummary(0,0)) }
    test("exact net") { check(LedgerTotals.summarize(listOf(LedgerAmount(EntryKind.INCOME,10005),LedgerAmount(EntryKind.EXPENSE,2002))).net == 8003L) }
    test("negative net") { check(LedgerTotals.summarize(listOf(LedgerAmount(EntryKind.EXPENSE,99))).net == -99L) }
    test("invalid amount") { rejects { LedgerTotals.summarize(listOf(LedgerAmount(EntryKind.INCOME,0))) } }
    test("overflow") { rejects { LedgerTotals.summarize(listOf(LedgerAmount(EntryKind.INCOME,Long.MAX_VALUE),LedgerAmount(EntryKind.INCOME,1))) } }
    test("transfer preserves total account money") {
        val moves=listOf(AccountMovement("bank",EntryKind.EXPENSE,10000))
        val transfers=listOf(AccountTransfer("bank","cash",20000))
        check(AccountMath.balance("bank",100000,moves,transfers)==70000L)
        check(AccountMath.balance("cash",0,moves,transfers)==20000L)
    }
    test("unassigned entries excluded from account balance") { check(AccountMath.balance("bank",0,listOf(AccountMovement(null,EntryKind.INCOME,1000)),emptyList())==0L) }
    test("self transfer invalid") { rejects{AccountMath.balance("bank",0,emptyList(),listOf(AccountTransfer("bank","bank",1)))} }
    test("negative account balance retained") { check(AccountMath.balance("bank",0,listOf(AccountMovement("bank",EntryKind.EXPENSE,100)),emptyList()) == -100L) }
    test("savings allocation withdrawal") { check(PlanningMath.applySavings(50000,-20000)==30000L) }
    test("savings over-withdrawal rejected") { rejects{PlanningMath.applySavings(50000,-50001)} }
    test("budget remaining exact") { check(PlanningMath.remainingBudget(10000,5001)==4999L) }
    test("overspending retained") { check(PlanningMath.remainingBudget(10000,12000)==-2000L) }
    test("goal fraction capped") { check(PlanningMath.fraction(120,100)==1f) }
    test("supported reel marker only") { check(ReelHeuristics.isSupportedMarker("com.google.android.youtube",listOf("com.google.android.youtube:id/reel_recycler")));check(!ReelHeuristics.isSupportedMarker("com.google.android.youtube",listOf("com.google.android.youtube:id/comments")));check(!ReelHeuristics.isSupportedMarker("unknown",listOf("unknown:id/reel_recycler"))) }
    test("independent short-video quota and midnight reset") {
        check(ShortVideoQuota.key(ShortVideoQuota.INSTAGRAM)=="ig")
        check(ShortVideoQuota.key(ShortVideoQuota.YOUTUBE)=="yt")
        check(ShortVideoQuota.key("com.facebook.katana")==null)
        check(ShortVideoQuota.advance(99,100)==100)
        check(ShortVideoQuota.advance(100,100)==100)
        check(ShortVideoQuota.blocked(100,100))
        check(!ShortVideoQuota.blocked(42,100))
        check(ShortVideoQuota.count("2026-12-10","2026-12-11",100)==0)
        check(ShortVideoQuota.limit(200,100)==100)
        check(ShortVideoQuota.limit(50,100)==50)
        check(!ShortVideoQuota.viewer(ShortVideoQuota.YOUTUBE,listOf("com.google.android.youtube:id/comments")))
    }
    test("short pager groups actual index-free YouTube scroll events") {
        val tracker=PagerSwipeTracker()
        listOf(428,395,573,690).forEachIndexed{i,dy->tracker.add(100L+i*110,dy,0,-1,-1,2086)}
        check(tracker.finish())
        check(!tracker.finish())
        listOf(408,402,339,937).forEachIndexed{i,dy->tracker.add(2000L+i*110,dy,0,-1,-1,2086)}
        check(tracker.finish())
        tracker.add(4000L,500,0,-1,-1,2086)
        tracker.add(4100L,-500,0,-1,-1,2086)
        check(!tracker.finish())
        tracker.add(5000L,0,1800,-1,-1,2086)
        check(!tracker.finish())
        tracker.add(6000L,600,0,-1,-1,2086)
        tracker.add(6000L,600,0,-1,-1,2086)
        check(!tracker.finish())
        tracker.add(7000L,-1100,0,-1,-1,2086)
        check(tracker.finish())
    }
    test("YouTube duplicate parent stream counts only one swipe") {
        val t=YouTubeSwipeTracker()
        listOf(428,395,573,690).forEachIndexed{i,dy->
            t.add(true,100L+i*110,dy,0,-1,-1,2086)
            t.add(false,100L+i*110,dy,0,-1,-1,2086)
        }
        check(t.finish());check(!t.finish())
        listOf(401,401,741,543).forEachIndexed{i,dy->t.add(true,2000L+i*110,dy,0,-1,-1,2086)}
        check(t.finish())
        t.add(true,4000,450,0,-1,-1,2086)
        t.add(true,4100,-450,0,-1,-1,2086)
        check(!t.finish())
        t.add(false,5000,1100,0,-1,-1,2086)
        check(t.finish())
        t.add(true,6000,0,1100,-1,-1,2086)
        check(!t.finish())
    }
    test("Instagram actual indexed pager burst counts once") {
        val tracker=PagerSwipeTracker()
        listOf(413,408,298,935,32).forEachIndexed{i,dy->
            val index=if(i<3)3 else 4
            tracker.add(100L+i*125,dy,0,index,index,2086)
        }
        check(tracker.finish());check(!tracker.finish())
        listOf(417,399,477,758,35).forEachIndexed{i,dy->
            val index=if(i<3)4 else 5
            tracker.add(2000L+i*125,dy,0,index,index,2086)
        }
        check(tracker.finish());check(!tracker.finish())
        tracker.add(4000L,0,0,5,5,2086)
        check(!tracker.finish())
    }
    test("reel event debounce") { check(ReelHeuristics.shouldCount(100,-1));check(!ReelHeuristics.shouldCount(1100,100));check(ReelHeuristics.shouldCount(1300,100)) }
    test("Shorts settled pager counts both directions once") {
        val t=ShortsScrollTracker();t.seed(0)
        check(!t.accept(100,0,0,0,0,1000))
        check(t.accept(200,1,1,0,900,1000))
        check(!t.accept(300,1,1,0,0,1000))
        check(t.accept(700,0,0,0,-900,1000))
    }
    test("Shorts unindexed swipe requires page travel") {
        val t=ShortsScrollTracker()
        check(!t.accept(100,-1,-1,0,0,1000))
        check(!t.accept(200,-1,-1,900,20,1000))
        check(!t.accept(300,-1,-1,0,200,1000))
        check(t.accept(450,-1,-1,0,500,1000))
        check(!t.accept(500,-1,-1,0,0,1000))
        check(!t.accept(2000,-1,-1,0,200,1000))
        check(!t.accept(3500,-1,-1,0,500,1000))
    }
    test("Shorts cancelled movement and unknown delta do not count") {
        val t=ShortsScrollTracker()
        check(!t.accept(100,-1,-1,-1,-1,1000))
        check(!t.accept(200,-1,-1,0,350,1000))
        check(!t.accept(300,-1,-1,0,-350,1000))
        t.reset()
        check(!t.accept(400,0,0,0,0,1000))
    }
    test("portable backup authenticated encryption") {
        val secret="sample-recovery-password".toCharArray()
        val source="sample private record".toByteArray()
        val encrypted=BackupCipher.encrypt(source,secret)
        check(BackupCipher.decrypt(encrypted,secret).contentEquals(source))
        rejects{BackupCipher.decrypt(encrypted,"wrong-recovery-password".toCharArray())}
        encrypted[encrypted.lastIndex]=(encrypted.last().toInt() xor 1).toByte()
        rejects{BackupCipher.decrypt(encrypted,secret)}
        secret.fill(' ')
    }
    test("monthly finance report category totals") {
        val zone=java.time.ZoneId.of("Asia/Kolkata")
        val month=java.time.YearMonth.parse("2026-12")
        val at=month.atDay(1).atStartOfDay(zone).toInstant().toEpochMilli()
        val rows=listOf(ReportEntry(EntryKind.INCOME,10000,"Salary",at),ReportEntry(EntryKind.EXPENSE,1500,"Food",at),ReportEntry(EntryKind.EXPENSE,500,"Food",at),ReportEntry(EntryKind.EXPENSE,900,"Other",at-1))
        val report=FinanceReport.monthly(rows,month,zone)
        check(report.net==8000L&&report.categories==mapOf("Food" to 2000L))
    }
    test("focus schedule overnight") {check(FocusSchedule.active(60,1320,420));check(!FocusSchedule.active(800,1320,420));check(!FocusSchedule.active(420,1320,420))}
    test("focus schedule validation") {check(FocusSchedule.parse("09:30")==570);rejects{FocusSchedule.parse("24:00")};rejects{FocusSchedule.active(0,0,0)}}
    println("$passed tests passed")
}
