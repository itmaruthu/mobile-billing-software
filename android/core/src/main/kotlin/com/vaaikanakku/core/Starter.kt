package com.vaaikanakku.core

/** The item names a new shop starts with. They carry no prices, so the first sale of each one asks. */
fun starterItems(): List<Item> = Item::class.java.getResourceAsStream("/starter-items.txt")!!.bufferedReader().useLines { rows ->
    rows.filter { it.isNotBlank() && !it.startsWith("#") }.mapIndexed { i, row ->
        val (ta, en, base, also) = row.split('|')
        Item(i + 1L, ta, en, Base.valueOf(base), aliases = also.split(',').filter { it.isNotBlank() })
    }.toList()
}
