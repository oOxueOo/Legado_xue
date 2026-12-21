package io.legado.app.ui.widget.dialog

import android.app.Dialog
import android.content.Context
import io.legado.app.databinding.DialogWaitBinding
import io.legado.app.lib.theme.dialogPanelColor
import io.legado.app.utils.applyRoundedDialogPanel


@Suppress("unused")
class WaitDialog(context: Context) : Dialog(context) {

    val binding = DialogWaitBinding.inflate(layoutInflater)

    init {
        setCanceledOnTouchOutside(false)
        setContentView(binding.root)
    }

    override fun onStart() {
        super.onStart()
        val ctx = binding.root.context
        window?.let { binding.root.applyRoundedDialogPanel(ctx, it, ctx.dialogPanelColor) }
    }

    fun setText(text: String): WaitDialog {
        binding.tvMsg.text = text
        return this
    }

    fun setText(res: Int): WaitDialog {
        binding.tvMsg.setText(res)
        return this
    }

}