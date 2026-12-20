package com.computerworld.app.billing

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.computerworld.app.auth.AuthManager
import com.computerworld.app.auth.Permission
import com.computerworld.app.auth.Session
import com.computerworld.app.sync.ItemsCsvImporter
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

enum class PayMode { CASH, UPI, SPLIT }

/** What the person typed on the bill screen (kept here so it survives recomposition). */
private data class Inputs(
    val mode: PayMode = PayMode.CASH,
    val cashText: String = "",
    val upiText: String = "",
    val discountText: String = "",
    val customerName: String = "",
    val customerPhone: String = "",
    val saving: Boolean = false,
    val error: BillError? = null,
    val errorDetail: String = ""
)

data class CartUiState(
    val cart: Cart = Cart(),
    val session: Session? = null,
    val canDiscount: Boolean = false,
    val mode: PayMode = PayMode.CASH,
    val cashText: String = "",
    val upiText: String = "",
    val discountText: String = "",
    val customerName: String = "",
    val customerPhone: String = "",
    val cashPaise: Long = 0,
    val upiPaise: Long = 0,
    val duePaise: Long = 0,
    val paymentValid: Boolean = true,
    val discountTooHigh: Boolean = false,
    val needsCustomer: Boolean = false,
    val saving: Boolean = false,
    val error: BillError? = null,
    val errorDetail: String = ""
) {
    val canSave: Boolean
        get() = !saving && !cart.isEmpty && paymentValid && !discountTooHigh && !needsCustomer
}

sealed interface CartEvent {
    data class Saved(val billId: Long) : CartEvent
    data object CartFull : CartEvent
}

@HiltViewModel
class CartViewModel @Inject constructor(
    private val cartManager: CartManager,
    private val repository: BillRepository,
    private val auth: AuthManager
) : ViewModel() {

    private val inputs = MutableStateFlow(
        cartManager.cart.value.let { c ->
            Inputs(
                discountText = if (c.discountPaise > 0) plainRupees(c.discountPaise) else "",
                customerName = c.customerName,
                customerPhone = c.customerPhone
            )
        }
    )

    private val events = Channel<CartEvent>(Channel.BUFFERED)
    val eventFlow: Flow<CartEvent> = events.receiveAsFlow()

    val uiState: StateFlow<CartUiState> = combine(
        cartManager.cart, auth.session, auth.permissions, inputs
    ) { cart, session, permissions, input -> build(cart, session, permissions, input) }
        .stateIn(
            viewModelScope,
            SharingStarted.WhileSubscribed(5_000),
            build(cartManager.cart.value, auth.session.value, auth.permissions.value, inputs.value)
        )

    private fun build(
        cart: Cart,
        session: Session?,
        permissions: Set<Permission>,
        i: Inputs
    ): CartUiState {
        val total = cart.totalPaise
        var cash = 0L
        var upi = 0L
        var valid = true
        when (i.mode) {
            PayMode.CASH -> cash = total
            PayMode.UPI -> upi = total
            PayMode.SPLIT -> {
                val c = parseOrZero(i.cashText)
                val u = parseOrZero(i.upiText)
                if (c == null || u == null || c + u > total) {
                    valid = false
                    cash = c ?: 0
                    upi = u ?: 0
                } else {
                    cash = c
                    upi = u
                }
            }
        }
        val due = if (valid) total - cash - upi else 0L
        val tooHigh = cart.discountPaise > cart.lines.sumOf { it.totalPaise }
        return CartUiState(
            cart = cart,
            session = session,
            canDiscount = Permission.APPLY_DISCOUNT in permissions,
            mode = i.mode,
            cashText = i.cashText,
            upiText = i.upiText,
            discountText = i.discountText,
            customerName = i.customerName,
            customerPhone = i.customerPhone,
            cashPaise = cash,
            upiPaise = upi,
            duePaise = due,
            paymentValid = valid,
            discountTooHigh = tooHigh,
            needsCustomer = valid && due > 0 && i.customerName.isBlank(),
            saving = i.saving,
            error = i.error,
            errorDetail = i.errorDetail
        )
    }

    private fun parseOrZero(text: String): Long? =
        if (text.isBlank()) 0L else ItemsCsvImporter.parseMoneyToPaise(text.trim())

    fun setMode(mode: PayMode) = inputs.update { it.copy(mode = mode, error = null) }

    fun setCashText(text: String) = inputs.update { it.copy(cashText = text.take(12), error = null) }

    fun setUpiText(text: String) = inputs.update { it.copy(upiText = text.take(12), error = null) }

    fun setDiscountText(text: String) {
        val clean = text.take(12)
        inputs.update { it.copy(discountText = clean, error = null) }
        cartManager.setDiscount(if (clean.isBlank()) 0 else ItemsCsvImporter.parseMoneyToPaise(clean.trim()) ?: 0)
    }

    fun setCustomerName(text: String) {
        inputs.update { it.copy(customerName = text.take(40), error = null) }
        cartManager.setCustomer(text, inputs.value.customerPhone)
    }

    fun setCustomerPhone(text: String) {
        val digits = text.filter { it.isDigit() }.take(15)
        inputs.update { it.copy(customerPhone = digits, error = null) }
        cartManager.setCustomer(inputs.value.customerName, digits)
    }

    fun changeQty(key: Long, delta: Int) = cartManager.changeQty(key, delta)

    fun remove(key: Long) = cartManager.remove(key)

    fun clearCart() {
        cartManager.clear()
        inputs.value = Inputs()
    }

    fun addCustom(name: String, priceText: String) {
        val paise = ItemsCsvImporter.parseMoneyToPaise(priceText.trim()) ?: return
        viewModelScope.launch {
            if (!cartManager.addCustom(name, paise)) events.send(CartEvent.CartFull)
        }
    }

    fun overridePrice(key: Long, priceText: String, pin: String?, onResult: (OverrideResult) -> Unit) {
        val paise = ItemsCsvImporter.parseMoneyToPaise(priceText.trim())
        if (paise == null) {
            onResult(OverrideResult.Invalid)
            return
        }
        viewModelScope.launch { onResult(cartManager.overridePrice(key, paise, pin)) }
    }

    fun clearError() = inputs.update { it.copy(error = null, errorDetail = "") }

    fun save() {
        val state = uiState.value
        if (!state.canSave || inputs.value.saving) return
        inputs.update { it.copy(saving = true, error = null) }
        viewModelScope.launch {
            val cart = cartManager.cart.value
            when (val r = repository.createBill(cart, state.cashPaise, state.upiPaise)) {
                is BillResult.Created -> {
                    cartManager.clear()
                    inputs.value = Inputs()
                    events.send(CartEvent.Saved(r.billId))
                }
                is BillResult.Failed -> {
                    inputs.update { it.copy(saving = false, error = r.error, errorDetail = r.detail) }
                }
            }
        }
    }

    private fun plainRupees(paise: Long): String =
        if (paise % 100 == 0L) (paise / 100).toString()
        else (paise / 100).toString() + "." + (paise % 100).toString().padStart(2, '0')
}
