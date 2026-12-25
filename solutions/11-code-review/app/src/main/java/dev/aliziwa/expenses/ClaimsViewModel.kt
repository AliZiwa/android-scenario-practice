package dev.aliziwa.expenses

import android.content.Context
import android.util.Log
import android.widget.Toast
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient

/** Everything the one screen shows. */
data class UiState(
    val amountText: String = "",
    val category: Category = Category.TRAVEL,
    val receiptNote: String = "",
    val submitting: Boolean = false,
    /** The claims submitted in this session, oldest first. */
    val claims: List<Claim> = emptyList(),
)

/** One screen: fill in a claim, tap Submit, see it in the history below the form. */
class ClaimsViewModel : ViewModel() {

    // The service is faked inside the app, so this URL is never reached.
    private val api = ClaimsApi(
        baseUrl = "https://expenses.example/".toHttpUrl(),
        http = OkHttpClient.Builder().addInterceptor(FakeClaimsService()).build(),
    )

    private val _state = MutableStateFlow(UiState())
    val state: StateFlow<UiState> = _state.asStateFlow()

    private val claims = mutableListOf<Claim>()
    private var context: Context? = null

    /** The screen calls this once so the ViewModel can show a Toast after a submit. */
    fun attach(context: Context) {
        this.context = context
    }

    fun onAmountChanged(text: String) = _state.update { it.copy(amountText = text) }

    fun onCategoryChanged(category: Category) = _state.update { it.copy(category = category) }

    fun onReceiptNoteChanged(text: String) = _state.update { it.copy(receiptNote = text) }

    fun submit() {
        val current = _state.value
        val draft = Claim(
            amount = current.amountText.trim().toDouble(),
            category = current.category,
            receiptNote = current.receiptNote.trim(),
        )
        viewModelScope.launch(Dispatchers.Main) {
            _state.update { it.copy(submitting = true) }
            try {
                val saved = api.submit(draft)
                claims.add(saved)
            } catch (e: Exception) {
                Log.w(TAG, "submit failed", e)
            }
            _state.update { it.copy(submitting = false, claims = claims, amountText = "", receiptNote = "") }
            toast("Submitted")
        }
    }

    private fun toast(text: String) {
        context?.let { Toast.makeText(it, text, Toast.LENGTH_SHORT).show() }
    }

    private companion object {
        const val TAG = "Claims"
    }
}
