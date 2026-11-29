package com.group.smartfood.ui.customer
import android.content.Intent
import android.os.Bundle
import android.widget.Button
import android.widget.RadioButton
import android.widget.RadioGroup
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import com.group.smartfood.R

class GroupSplitActivity : AppCompatActivity() {
    private data class MemberShare(val name: String, val itemSummary: String, val amountVnd: Int)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_group_split)
        val tvTotalBill = findViewById<TextView>(R.id.tvTotalBill)
        val rgSplitMode = findViewById<RadioGroup>(R.id.rgSplitMode)
        val rbSplitEqual = findViewById<RadioButton>(R.id.rbSplitEqual)
        val rbByItem = findViewById<RadioButton>(R.id.rbByItem)
        val tvMemberBreakdown = findViewById<TextView>(R.id.tvMemberBreakdown)
        val tvPerPersonShare = findViewById<TextView>(R.id.tvPerPersonShare)
        val btnConfirmSplit = findViewById<Button>(R.id.btnConfirmSplit)
        val membersByItem = listOf(
            MemberShare("Trung", "1x Phin Sữa Đá", 45000),
            MemberShare("Nam", "1x Cơm Tấm Sườn", 65000),
            MemberShare("Linh", "1x Bánh Mì Đặc Biệt", 70000)
        )
        val totalBill = membersByItem.sumOf { it.amountVnd }
        tvTotalBill.text = "Total Bill: ${formatVnd(totalBill)}"

        fun renderSplit(byItem: Boolean) {
            if (byItem) {
                tvMemberBreakdown.text = membersByItem.joinToString("\n") {
                    "• ${it.name} (${it.itemSummary}): ${formatVnd(it.amountVnd)}"
                }
                tvPerPersonShare.text = "Mode: By Item (3 members)"
            } else {
                val perPerson = totalBill / membersByItem.size
                tvMemberBreakdown.text = membersByItem.joinToString("\n") {
                    "• ${it.name}: ${formatVnd(perPerson)}"
                }
                tvPerPersonShare.text = "Equal Share: ${formatVnd(perPerson)} / person"
            }
        }

        renderSplit(byItem = false)

        rgSplitMode.setOnCheckedChangeListener { _, checkedId ->
            when (checkedId) {
                R.id.rbByItem -> renderSplit(byItem = true)
                R.id.rbSplitEqual -> renderSplit(byItem = false)
            }
        }
        rbSplitEqual.setOnClickListener { renderSplit(byItem = false) }
        rbByItem.setOnClickListener { renderSplit(byItem = true) }

        btnConfirmSplit.setOnClickListener {
            Toast.makeText(this, "Bill split confirmed", Toast.LENGTH_SHORT).show()
            startActivity(Intent(this, CartActivity::class.java))
        }
    }
    private fun formatVnd(amount: Int): String = "${"%,d".format(amount).replace(',', '.')} VNĐ"
}