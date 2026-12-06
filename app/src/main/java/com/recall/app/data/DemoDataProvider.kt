package com.recall.app.data

import com.recall.app.data.local.*

object DemoDataProvider {
    val demoThings = listOf(
        ThingEntity(id = -1, name = "Passport", location = "Top drawer, bedroom", note = "Important travel document", createdAt = System.currentTimeMillis() - 86400000, updatedAt = System.currentTimeMillis() - 86400000),
        ThingEntity(id = -2, name = "Spare Keys", location = "Desk drawer", note = "Front door spare keys", createdAt = System.currentTimeMillis() - 172800000, updatedAt = System.currentTimeMillis() - 172800000),
        ThingEntity(id = -3, name = "USB-C Hub", location = "Work desk", note = "Anker 7-in-1 multiport adapter", createdAt = System.currentTimeMillis() - 259200000, updatedAt = System.currentTimeMillis() - 259200000),
        ThingEntity(id = -4, name = "Documents", location = "File cabinet", note = "Tax and insurance folders", createdAt = System.currentTimeMillis() - 345600000, updatedAt = System.currentTimeMillis() - 345600000),
    )

    val demoMemories = listOf(
        MemoryEntity(id = -1, title = "Grocery List", note = "Milk, bananas, oats, coffee", category = "Ideas", createdAt = System.currentTimeMillis() - 3600000, updatedAt = System.currentTimeMillis() - 3600000),
        MemoryEntity(id = -2, title = "Project Idea", note = "Add automatic memory suggestions to Recall.", category = "Work", createdAt = System.currentTimeMillis() - 7200000, updatedAt = System.currentTimeMillis() - 7200000),
        MemoryEntity(id = -3, title = "Gym Workout", note = "Leg day → squats, leg press, hamstring curls.", category = "Health", createdAt = System.currentTimeMillis() - 14400000, updatedAt = System.currentTimeMillis() - 14400000),
    )

    val demoPasswords = listOf(
        PasswordVaultEntry(id = "p1", title = "Google", username = "rishabh@gmail.com", password = "••••••••••••", note = "Main personal account", section = "Personal"),
        PasswordVaultEntry(id = "p2", title = "GitHub", username = "rishabh-dev", password = "••••••••••••", note = "Work repos and keys", section = "Work"),
        PasswordVaultEntry(id = "p3", title = "Discord", username = "rishabh_k", password = "••••••••••••", note = "Community chat", section = "Social"),
        PasswordVaultEntry(id = "p4", title = "Amazon", username = "rishabh@amazon.test", password = "••••••••••••", note = "Shopping vault", section = "Shopping"),
    )
}
