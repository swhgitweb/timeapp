package com.focus.mobile.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.focus.mobile.data.Repo
import com.focus.mobile.data.model.UserVo
import kotlinx.coroutines.launch

sealed interface BootState {
    data object Loading : BootState
    data object Login : BootState
    data class Ready(val user: UserVo) : BootState
}

class AppViewModel : ViewModel() {

    var boot by mutableStateOf<BootState>(BootState.Loading)
        private set

    fun check() {
        viewModelScope.launch {
            boot = BootState.Loading
            boot = try {
                val status = Repo.authStatus()
                val user = status.user
                if (status.authenticated && user != null) BootState.Ready(user) else BootState.Login
            } catch (e: Exception) {
                BootState.Login
            }
        }
    }

    fun onLoggedIn(user: UserVo) {
        boot = BootState.Ready(user)
    }

    fun logout() {
        viewModelScope.launch {
            Repo.logout()
            boot = BootState.Login
        }
    }

    fun forceLogout() {
        boot = BootState.Login
    }
}
