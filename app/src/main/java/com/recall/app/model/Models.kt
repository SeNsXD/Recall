package com.recall.app.model

enum class MemoryType(val label: String) {
    Note("Memory"),
    Thing("Thing"),
    Screenshot("Screenshot"),
    Receipt("Receipt"),
    Reminder("Reminder"),
    File("File"),
}

/** Filter options on the Recall screen. A null type means "All". */
enum class RecallFilter(val label: String, val type: MemoryType?) {
    All("All", null),
    Memories("Memories", MemoryType.Note),
    Things("Where I Put It", MemoryType.Thing),
    Screenshots("Screenshots", MemoryType.Screenshot),
    Receipts("Receipts", MemoryType.Receipt),
    Reminders("Reminders", MemoryType.Reminder),
    Files("Files", MemoryType.File),
}

enum class QuickActionType(val label: String) {
    RemindMe("Remind Me"),
    SaveSomething("Save Something"),
    ScanReceipt("Add Receipt Image"),
    RememberLocation("Remember Location"),
    DropFile("Drop a File"),
}

// ---- UI models (will be backed by real storage in later features) ----

enum class ReminderTrigger(val label: String) {
    Time("Time"),
    Location("Location"),
    AppOpen("When I open an app"),
    Custom("Custom"),
}

data class ReminderItem(
    val id: String,
    val title: String,
    val detail: String,        // e.g. "Tomorrow · 9:00 AM"
    val note: String? = null,
    val trigger: ReminderTrigger = ReminderTrigger.Time,
    val date: String = "Tomorrow",
    val time: String = "9:00 AM",
    val enabled: Boolean = true,
)

enum class ReplayKind { Memory, Thing, Reminder, Receipt, Warranty, Subscription, File, Snap }

enum class ReplayFilter(val label: String, val kind: ReplayKind?) {
    All("All", null),
    Memories("Notes", ReplayKind.Memory),
    Things("Where I put it", ReplayKind.Thing),
    Reminders("Reminders", ReplayKind.Reminder),
    Receipts("Receipts", ReplayKind.Receipt),
    Warranties("Warranties", ReplayKind.Warranty),
    Subscriptions("Subscriptions", ReplayKind.Subscription),
    Files("Files", ReplayKind.File),
    Snaps("Snaps", ReplayKind.Snap)
}

enum class ReplayRange(val label: String, val dayKey: Int?) {
    AllTime("All time", null),
    Today("Today", 0),
    Yesterday("Yesterday", 1),
    Earlier("Earlier", 2),
}

/** One row on the Replay screen, built from a persisted event. */
data class ReplayEvent(
    val id: String,
    val dayKey: Int,           // 0 = today, 1 = yesterday, 2 = earlier
    val dayLabel: String,
    val time: String,
    val action: String,        // "Saved Memory"
    val detail: String,        // the title snapshot, e.g. "Wi-Fi Password"
    val kind: ReplayKind,
    val secondary: String? = null, // category (Memory) or location (Thing)
    val targetRoute: String? = null, // where tapping goes; null if the item no longer exists
    val tag: String = "",      // "Saved", "Updated", "Deleted"
    val deleted: Boolean = false,
    val badge: String? = null, // e.g. a receipt amount, shown on the right of the card
)
