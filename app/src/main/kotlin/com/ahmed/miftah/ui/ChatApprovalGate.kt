package com.ahmed.miftah.ui

import android.content.Context
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.ahmed.miftah.R
import com.ahmed.miftah.agent.ApprovalBundle
import com.ahmed.miftah.agent.ApprovalDecision
import com.ahmed.miftah.agent.ApprovalGate
import com.ahmed.miftah.databinding.ItemApprovalBinding
import com.ahmed.miftah.databinding.SheetApprovalBinding
import com.google.android.material.bottomsheet.BottomSheetDialog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlin.coroutines.resume

/**
 * The chat UI's [ApprovalGate]: shows ONE bottom-sheet card per
 * [ApprovalBundle] — iOS action-sheet style — with the summary line
 * (action + count), destination pill, an item list with a checkbox per
 * item (uncheck = exclude that item), and a single Approve/Reject pair
 * for the whole bundle. Dismissing the sheet without deciding counts as
 * [ApprovalDecision.Dismissed]. Bundle decisions are recorded in the Log
 * tab (kind "approval").
 */
class ChatApprovalGate(private val context: Context) : ApprovalGate {

    private inner class ItemsAdapter(private val bundle: ApprovalBundle) :
        RecyclerView.Adapter<ItemsAdapter.Holder>() {
        /** Items start included; the user unchecks the ones to exclude. */
        val included = BooleanArray(bundle.items.size) { true }

        inner class Holder(val b: ItemApprovalBinding) : RecyclerView.ViewHolder(b.root)

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): Holder =
            Holder(ItemApprovalBinding.inflate(LayoutInflater.from(parent.context), parent, false))

        override fun getItemCount(): Int = bundle.items.size

        override fun onBindViewHolder(holder: Holder, position: Int) {
            val item = bundle.items[position]
            holder.b.approvalItemTitle.text = item.toolName
            holder.b.approvalItemDesc.text = item.description
            holder.b.approvalCheck.setOnCheckedChangeListener(null)
            holder.b.approvalCheck.isChecked = included[position]
            holder.b.approvalCheck.setOnCheckedChangeListener { _, checked ->
                included[position] = checked
            }
        }

        fun excludedIndexes(): Set<Int> =
            included.indices.filter { !included[it] }.toSet()
    }

    override suspend fun approveBundle(bundle: ApprovalBundle): ApprovalDecision =
        withContext(Dispatchers.Main.immediate) {
            suspendCancellableCoroutine { cont ->
                val binding = SheetApprovalBinding.inflate(LayoutInflater.from(context))
                val content = binding.approvalContent
                content.approvalSummary.text =
                    context.getString(R.string.approval_summary, bundle.items.size, bundle.actionLabel)
                if (bundle.destination.isNotBlank()) {
                    content.approvalDestination.visibility = View.VISIBLE
                    content.approvalDestination.text =
                        context.getString(R.string.approval_destination, bundle.destination)
                }
                val adapter = ItemsAdapter(bundle)
                content.approvalList.layoutManager = LinearLayoutManager(context)
                content.approvalList.adapter = adapter

                val dialog = BottomSheetDialog(context)
                dialog.setContentView(binding.root)
                binding.approvalApproveButton.setOnClickListener {
                    if (cont.isActive) {
                        cont.resume(ApprovalDecision.Approved(adapter.excludedIndexes()))
                    }
                    dialog.dismiss()
                }
                binding.approvalRejectButton.setOnClickListener {
                    if (cont.isActive) cont.resume(ApprovalDecision.Rejected)
                    dialog.dismiss()
                }
                dialog.setOnDismissListener {
                    if (cont.isActive) cont.resume(ApprovalDecision.Dismissed)
                }
                cont.invokeOnCancellation { dialog.dismiss() }
                dialog.show()
            }
        }
}
