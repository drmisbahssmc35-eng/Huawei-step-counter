package com.progresspal.app.money.data

object Defaults {
    fun categories(): List<Category> {
        val e = TxType.EXPENSE
        val i = TxType.INCOME
        return listOf(
            Category(name = "Food & Dining", icon = "🍽️", type = e),
            Category(name = "Groceries", icon = "🛒", type = e),
            Category(name = "Fruits, Milk & Snacks", icon = "🍉", type = e),
            Category(name = "Vegetables", icon = "🥬", type = e),
            Category(name = "Transport", icon = "🚌", type = e),
            Category(name = "House Rent", icon = "🏠", type = e),
            Category(name = "Chamber Rent", icon = "🏥", type = e),
            Category(name = "Bills & Utilities", icon = "💡", type = e),
            Category(name = "Mobile & Internet", icon = "📱", type = e),
            Category(name = "Medical", icon = "💊", type = e),
            Category(name = "Education", icon = "📚", type = e),
            Category(name = "Shopping", icon = "🛍️", type = e),
            Category(name = "Charity / Sadaqah", icon = "❤️", type = e),
            Category(name = "Family", icon = "👨‍👩‍👧", type = e),
            Category(name = "Staff Salary", icon = "💼", type = e),
            Category(name = "Credit Card Payment", icon = "💳", type = e),
            Category(name = "Fees & Charges", icon = "🧾", type = e),
            Category(name = "Gifts", icon = "🎁", type = e),
            Category(name = "Entertainment", icon = "🎮", type = e),
            Category(name = "Other Expense", icon = "💸", type = e),
            Category(name = "Salary", icon = "💰", type = i),
            Category(name = "Hospital Income", icon = "🏥", type = i),
            Category(name = "OT", icon = "🩺", type = i),
            Category(name = "Bonus", icon = "🎉", type = i),
            Category(name = "Cash Back", icon = "💵", type = i),
            Category(name = "Other Income", icon = "➕", type = i),
        ) + systemCategories()
    }

    fun systemCategories(): List<Category> = listOf(
        Category(name = "Debt", icon = "📥", type = TxType.INCOME, groupKind = CatGroup.DEBT_LOAN),
        Category(name = "Debt Collection", icon = "🤲", type = TxType.INCOME, groupKind = CatGroup.DEBT_LOAN),
        Category(name = "Loan", icon = "📤", type = TxType.EXPENSE, groupKind = CatGroup.DEBT_LOAN),
        Category(name = "Repayment", icon = "💸", type = TxType.EXPENSE, groupKind = CatGroup.DEBT_LOAN),
        Category(name = "Outgoing transfer", icon = "⬆️", type = TxType.EXPENSE, groupKind = CatGroup.TRANSFER),
        Category(name = "Incoming transfer", icon = "⬇️", type = TxType.INCOME, groupKind = CatGroup.TRANSFER),
    )

    /** Pick an emoji for a category name (used for imported categories). */
    fun guessIcon(name: String, type: Int): String {
        val n = name.lowercase()
        val rules = listOf(
            listOf("transfer") to "🔁",
            listOf("rent", "house", "home", "bua") to "🏠",
            listOf("chamber", "hospital", "clinic", "center", "centre", "medical service") to "🏥",
            listOf("ot", "surgery", "operation") to "🩺",
            listOf("doctor", "medical", "medicine", "health", "check-up") to "💊",
            listOf("restaurant", "food", "dining", "lunch", "dinner") to "🍽️",
            listOf("snack", "tea", "coffee") to "☕",
            listOf("fruit", "milk", "dudh") to "🍉",
            listOf("vegetable", "bazar", "grocer") to "🛒",
            listOf("transport", "rickshaw", "bus", "uber", "fuel", "car") to "🚌",
            listOf("electric") to "⚡",
            listOf("gas") to "🔥",
            listOf("water") to "💧",
            listOf("internet", "wifi") to "🌐",
            listOf("bill", "utilit") to "💡",
            listOf("mobile", "phone", "bkash", "nagad", "recharge", "accessor", "electronic") to "📱",
            listOf("school", "educat", "book", "academic", "training", "course") to "📚",
            listOf("cloth", "dress", "footwear", "shoe") to "👕",
            listOf("sadkah", "sadaqah", "sadka", "charity", "zakat", "donation", "baitul") to "❤️",
            listOf("gift") to "🎁",
            listOf("bonus", "festival") to "🎉",
            listOf("salary") to "💰",
            listOf("cash back", "cashback", "interest") to "💵",
            listOf("credit card", "mtb", "card") to "💳",
            listOf("loan", "debt", "repay") to "🤝",
            listOf("atm", "fee", "charge") to "🧾",
            listOf("tour", "travel", "trip") to "✈️",
            listOf("invest", "land", "business") to "📈",
            listOf("child", "baby", "fihan", "diaper", "day care") to "🧸",
            listOf("bokshish", "tip") to "🤲",
            listOf("game", "fun", "entertain", "hobby", "stream") to "🎮",
            listOf("furniture", "repair", "improve", "maintenance") to "🛠️",
            listOf("family", "parent") to "👨‍👩‍👧",
        )
        for ((keys, icon) in rules) {
            if (keys.any { k ->
                    if (k.length <= 3) Regex("\\b${Regex.escape(k)}\\b").containsMatchIn(n) else n.contains(k)
                }) return icon
        }
        return if (type == TxType.INCOME) "💰" else "💸"
    }

    fun groupFor(name: String): Int {
        val n = name.trim().lowercase()
        return when {
            n.contains("transfer") && (n.contains("incoming") || n.contains("outgoing") || n == "transfer") -> CatGroup.TRANSFER
            n in setOf("debt", "loan", "repayment", "debt collection") -> CatGroup.DEBT_LOAN
            else -> CatGroup.NORMAL
        }
    }
}
