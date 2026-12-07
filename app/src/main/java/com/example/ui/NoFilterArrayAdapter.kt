package com.example.ui

import android.content.Context
import android.widget.ArrayAdapter
import android.widget.Filter
import com.example.R

/**
 * ArrayAdapter sin filtrado para menús desplegables Material 3 (ExposedDropdownMenu).
 * Evita que AutoCompleteTextView oculte las demás opciones tras seleccionar un valor.
 */
class NoFilterArrayAdapter(
    context: Context,
    items: List<String>,
) : ArrayAdapter<String>(context, R.layout.item_dropdown_option, items.toMutableList()) {

    private val allItems: List<String> = items.toList()

    private val noOpFilter = object : Filter() {
        override fun performFiltering(constraint: CharSequence?): FilterResults {
            return FilterResults().apply {
                values = allItems
                count = allItems.size
            }
        }

        override fun publishResults(constraint: CharSequence?, results: FilterResults?) {
            notifyDataSetChanged()
        }

        override fun convertResultToString(resultValue: Any?): CharSequence {
            return resultValue?.toString().orEmpty()
        }
    }

    override fun getFilter(): Filter = noOpFilter
}
