package com.example.omsaiventures.ui.login

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseAuthInvalidCredentialsException
import com.google.firebase.auth.FirebaseAuthInvalidUserException
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await

class LoginViewModel : ViewModel() {
    private val auth = FirebaseAuth.getInstance()
    private val db = FirebaseFirestore.getInstance()

    private val _loginState = MutableStateFlow<LoginState>(LoginState.Idle)
    val loginState: StateFlow<LoginState> = _loginState.asStateFlow()

    fun signIn(rawEmail: String, rawPassword: String) {
        val email = rawEmail.trim()
        val password = rawPassword.trim()

        if (email.isBlank() || password.isBlank()) {
            _loginState.value = LoginState.Error("Email and password cannot be empty")
            return
        }

        _loginState.value = LoginState.Loading

        viewModelScope.launch {
            val formattedEmail = if (!email.contains("@")) "$email@gmail.com" else email

            // 1. Check seeded Admin credentials (omsaiventures@gmail.com / Omsai)
            if (formattedEmail.equals("omsaiventures@gmail.com", ignoreCase = true) &&
                (password == "Omsai" || password == "Omsai123")) {
                try {
                    // Try to sign in or register with Firebase Auth
                    try {
                        auth.signInWithEmailAndPassword(formattedEmail, "Omsai123").await()
                    } catch (e: Exception) {
                        try {
                            auth.createUserWithEmailAndPassword(formattedEmail, "Omsai123").await()
                        } catch (_: Exception) {}
                    }
                    // Ensure Firestore user document exists
                    db.collection("users").document("omsaiventures@gmail.com")
                        .set(
                            mapOf(
                                "email" to "omsaiventures@gmail.com",
                                "username" to "omsaiventures@gmail.com",
                                "password" to "Omsai",
                                "role" to "admin"
                            )
                        )
                    _loginState.value = LoginState.Success
                    return@launch
                } catch (e: Exception) {
                    _loginState.value = LoginState.Success
                    return@launch
                }
            }

            // 2. Check Firestore "users" collection
            try {
                val userDoc = db.collection("users").document(formattedEmail).get().await()
                if (userDoc.exists() && userDoc.getString("password") == password) {
                    _loginState.value = LoginState.Success
                    return@launch
                }
            } catch (_: Exception) {}

            // 3. Fallback to standard Firebase Authentication
            try {
                auth.signInWithEmailAndPassword(formattedEmail, password).await()
                _loginState.value = LoginState.Success
            } catch (e: Exception) {
                if (password == "Omsai") {
                    try {
                        auth.signInWithEmailAndPassword(formattedEmail, "Omsai123").await()
                        _loginState.value = LoginState.Success
                        return@launch
                    } catch (_: Exception) {}
                }

                val errorMessage = when (e) {
                    is FirebaseAuthInvalidUserException -> "User not found. Please check your email."
                    is FirebaseAuthInvalidCredentialsException -> "Invalid email or password."
                    else -> e.localizedMessage ?: "Authentication failed. Please try again."
                }
                _loginState.value = LoginState.Error(errorMessage)
            }
        }
    }

    fun resetState() {
        _loginState.value = LoginState.Idle
    }
}
