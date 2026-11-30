package com.group.smartfood.ui.customer

import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Color
import android.os.Bundle
import android.view.inputmethod.EditorInfo
import android.widget.EditText
import android.widget.ImageView
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import com.google.android.material.button.MaterialButton
import com.group.smartfood.R

class SearchFilterActivity : AppCompatActivity() {

    private lateinit var etSearchQuery: EditText
    private lateinit var btnSortNearest: MaterialButton
    private lateinit var btnSortTopRated: MaterialButton
    private lateinit var btnSortPopular: MaterialButton
    private lateinit var btnCalorieUnder400: MaterialButton
    private lateinit var btnCalorie400to600: MaterialButton
    private lateinit var btnDietVegan: MaterialButton
    private lateinit var btnDietKeto: MaterialButton
    private lateinit var btnDietLowCarb: MaterialButton
    private lateinit var btnPerkFreeShipping: MaterialButton
    private lateinit var btnPerkDiscount: MaterialButton

    private var selectedSortBy: String = SORT_NEAREST
    private var selectedCalorie: String = ""
    private var selectedDiet: String = ""
    private var isFreeshipOnly: Boolean = false
    private var isDiscountOnly: Boolean = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_search_filter)

        etSearchQuery = findViewById(R.id.etSearchQuery)
        btnSortNearest = findViewById(R.id.btnSortNearest)
        btnSortTopRated = findViewById(R.id.btnSortTopRated)
        btnSortPopular = findViewById(R.id.btnSortPopular)
        btnCalorieUnder400 = findViewById(R.id.btnCalorieUnder400)
        btnCalorie400to600 = findViewById(R.id.btnCalorie400to600)
        btnDietVegan = findViewById(R.id.btnDietVegan)
        btnDietKeto = findViewById(R.id.btnDietKeto)
        btnDietLowCarb = findViewById(R.id.btnDietLowCarb)
        btnPerkFreeShipping = findViewById(R.id.btnPerkFreeShipping)
        btnPerkDiscount = findViewById(R.id.btnPerkDiscount)

        val btnBack = findViewById<ImageView>(R.id.btnBack)
        val btnResetFilter = findViewById<MaterialButton>(R.id.btnResetFilter)
        val btnApplyFilter = findViewById<MaterialButton>(R.id.btnApplyFilter)

        etSearchQuery.setText(intent.getStringExtra(EXTRA_SEARCH_QUERY).orEmpty())
        selectedSortBy = intent.getStringExtra(EXTRA_SORT_BY)
            ?.takeIf { it.isNotBlank() } ?: SORT_NEAREST
        isFreeshipOnly = intent.getBooleanExtra(EXTRA_FREESHIP_ONLY, false)
        isDiscountOnly = intent.getBooleanExtra(EXTRA_DISCOUNT_ONLY, false)
        selectedCalorie = intent.getStringExtra(EXTRA_CALORIE_FILTER).orEmpty()
        selectedDiet = intent.getStringExtra(EXTRA_DIET_FILTER).orEmpty()

        btnSortNearest.setOnClickListener {
            selectedSortBy = SORT_NEAREST
            renderChipStates()
        }
        btnSortTopRated.setOnClickListener {
            selectedSortBy = SORT_TOP_RATED
            renderChipStates()
        }
        btnSortPopular.setOnClickListener {
            selectedSortBy = SORT_POPULAR
            renderChipStates()
        }

        btnCalorieUnder400.setOnClickListener {
            selectedCalorie = if (selectedCalorie == "UNDER_400") "" else "UNDER_400"
            renderChipStates()
        }
        btnCalorie400to600.setOnClickListener {
            selectedCalorie = if (selectedCalorie == "400_600") "" else "400_600"
            renderChipStates()
        }

        btnDietVegan.setOnClickListener {
            selectedDiet = if (selectedDiet == "VEGAN") "" else "VEGAN"
            renderChipStates()
        }
        btnDietKeto.setOnClickListener {
            selectedDiet = if (selectedDiet == "HEALTHY") "" else "HEALTHY"
            renderChipStates()
        }
        btnDietLowCarb.setOnClickListener {
            selectedDiet = if (selectedDiet == "LOW_SUGAR") "" else "LOW_SUGAR"
            renderChipStates()
        }

        btnPerkFreeShipping.setOnClickListener {
            isFreeshipOnly = !isFreeshipOnly
            renderChipStates()
        }
        btnPerkDiscount.setOnClickListener {
            isDiscountOnly = !isDiscountOnly
            renderChipStates()
        }

        etSearchQuery.setOnEditorActionListener { _, actionId, _ ->
            if (actionId == EditorInfo.IME_ACTION_SEARCH) {
                applyAndReturn()
                true
            } else {
                false
            }
        }

        btnResetFilter.setOnClickListener {
            etSearchQuery.setText("")
            selectedSortBy = SORT_NEAREST
            selectedCalorie = ""
            selectedDiet = ""
            isFreeshipOnly = false
            isDiscountOnly = false
            renderChipStates()
        }

        btnBack.setOnClickListener {
            setResult(RESULT_CANCELED)
            finish()
        }

        btnApplyFilter.setOnClickListener {
            applyAndReturn()
        }

        renderChipStates()
    }

    private fun renderChipStates() {
        styleChip(btnSortNearest, selectedSortBy == SORT_NEAREST)
        styleChip(btnSortTopRated, selectedSortBy == SORT_TOP_RATED)
        styleChip(btnSortPopular, selectedSortBy == SORT_POPULAR)

        styleChip(btnCalorieUnder400, selectedCalorie == "UNDER_400")
        styleChip(btnCalorie400to600, selectedCalorie == "400_600")

        styleChip(btnDietVegan, selectedDiet == "VEGAN")
        styleChip(btnDietKeto, selectedDiet == "HEALTHY")
        styleChip(btnDietLowCarb, selectedDiet == "LOW_SUGAR")

        styleChip(btnPerkFreeShipping, isFreeshipOnly)
        styleChip(btnPerkDiscount, isDiscountOnly)
    }

    private fun styleChip(button: MaterialButton, selected: Boolean) {
        val bgColor = if (selected) COLOR_ACTIVE_BG else COLOR_INACTIVE_BG
        val textColor = if (selected) Color.WHITE else COLOR_INACTIVE_TEXT
        ViewCompat.setBackgroundTintList(button, ColorStateList.valueOf(bgColor))
        button.setTextColor(textColor)
    }

    private fun applyAndReturn() {
        val resultIntent = Intent().apply {
            putExtra(EXTRA_SEARCH_QUERY, etSearchQuery.text.toString().trim())
            putExtra(EXTRA_SORT_BY, selectedSortBy)
            putExtra(EXTRA_FREESHIP_ONLY, isFreeshipOnly)
            putExtra(EXTRA_DISCOUNT_ONLY, isDiscountOnly)
            putExtra(EXTRA_CALORIE_FILTER, selectedCalorie)
            putExtra(EXTRA_DIET_FILTER, selectedDiet)
        }
        setResult(RESULT_OK, resultIntent)
        finish()
    }

    companion object {
        const val EXTRA_SEARCH_QUERY = "SEARCH_QUERY"
        const val EXTRA_SORT_BY = "SORT_BY"
        const val EXTRA_FREESHIP_ONLY = "FREESHIP_ONLY"
        const val EXTRA_DISCOUNT_ONLY = "DISCOUNT_ONLY"
        const val EXTRA_CALORIE_FILTER = "CALORIE_FILTER"
        const val EXTRA_DIET_FILTER = "DIET_FILTER"

        const val SORT_NEAREST = "NEAREST"
        const val SORT_TOP_RATED = "TOP_RATED"
        const val SORT_POPULAR = "POPULAR"

        private val COLOR_ACTIVE_BG = Color.parseColor("#FF6A13")
        private val COLOR_INACTIVE_BG = Color.parseColor("#EEEEEE")
        private val COLOR_INACTIVE_TEXT = Color.parseColor("#444444")
    }
}
