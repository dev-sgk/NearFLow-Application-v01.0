package com.nascraft.neerflow.ui.components

import java.text.NumberFormat
import java.util.Locale

private val indianLocale: Locale = Locale.Builder().setLanguage("en").setRegion("IN").build()

fun formatInr(amountInr: Int): String {
    val formatter = NumberFormat.getNumberInstance(indianLocale)
    return "₹${formatter.format(amountInr)}"
}
