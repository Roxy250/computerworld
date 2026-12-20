package com.computerworld.app.auth.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.computerworld.app.auth.AuthManager
import com.computerworld.app.auth.LoginResult
import com.computerworld.app.auth.UserOpResult
import com.computerworld.app.data.local.UserDao
import com.computerworld.app.data.local.UserEntity
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class LoginViewModel @Inject constructor(
    private val auth: AuthManager,
    userDao: UserDao
) : ViewModel() {

    /** null while loading. An empty list means the first Admin must be created. */
    val users: StateFlow<List<UserEntity>?> = userDao.observeAll()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    private val _busy = MutableStateFlow(false)
    val busy: StateFlow<Boolean> = _busy.asStateFlow()

    fun login(userId: Long, secret: String, usePin: Boolean, onResult: (LoginResult) -> Unit) {
        if (_busy.value) return
        viewModelScope.launch {
            _busy.value = true
            try {
                val result = if (usePin) auth.loginWithPin(userId, secret)
                else auth.loginWithPassword(userId, secret)
                onResult(result)
            } finally {
                _busy.value = false
            }
        }
    }

    fun createAdmin(
        name: String,
        username: String,
        password: String,
        pin: String,
        onResult: (UserOpResult) -> Unit
    ) {
        if (_busy.value) return
        viewModelScope.launch {
            _busy.value = true
            try {
                onResult(auth.createFirstAdmin(name, username, password, pin))
            } finally {
                _busy.value = false
            }
        }
    }

    fun setInitialPin(pin: String, onResult: (UserOpResult) -> Unit) {
        if (_busy.value) return
        viewModelScope.launch {
            _busy.value = true
            try {
                onResult(auth.setInitialPin(pin))
            } finally {
                _busy.value = false
            }
        }
    }
}
