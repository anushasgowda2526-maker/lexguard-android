package com.example.data.repository

import com.example.data.local.SessionPreferences
import com.example.data.local.UserDao
import com.example.data.local.UserEntity
import com.example.domain.model.UserProfile
import com.example.domain.util.PasswordHasher
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map

class AuthRepository(
    private val userDao: UserDao,
    private val preferences: SessionPreferences
) {
    @OptIn(ExperimentalCoroutinesApi::class)
    fun observeCurrentUser(): Flow<UserProfile?> =
        preferences.loggedInUserId.flatMapLatest { uid ->
            if (uid == null) {
                flowOf(null)
            } else {
                userDao.observeUserById(uid).map { it?.toProfile() }
            }
        }

    suspend fun register(
        fullName: String,
        organization: String,
        email: String,
        password: String
    ): Result<UserProfile> {
        return try {
            val cleanName = fullName.trim()
            val cleanOrg = organization.trim()
            val cleanEmail = email.trim().lowercase()

            require(cleanName.length >= 2) { "Please enter your full name." }
            require(cleanEmail.contains("@") && cleanEmail.contains(".")) { "Please enter a valid work email address." }
            require(password.length >= 6) { "Password must be at least 6 characters long." }

            val existing = userDao.findByEmail(cleanEmail)
            if (existing != null) {
                return Result.failure(IllegalStateException("An account with this email already exists."))
            }

            val salt = PasswordHasher.generateSalt()
            val hash = PasswordHasher.hashPassword(password, salt)
            val entity = UserEntity(
                fullName = cleanName,
                email = cleanEmail,
                organization = cleanOrg.ifBlank { "Independent Counsel" },
                passwordHash = hash,
                salt = salt
            )
            val newId = userDao.insertUser(entity)
            preferences.setLoggedInUserId(newId)
            Result.success(entity.copy(id = newId).toProfile())
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun login(email: String, password: String): Result<UserProfile> {
        return try {
            val cleanEmail = email.trim().lowercase()
            require(cleanEmail.isNotBlank() && password.isNotBlank()) { "Email and password are required." }

            val user = userDao.findByEmail(cleanEmail)
                ?: return Result.failure(IllegalStateException("No account found for $cleanEmail."))

            val valid = PasswordHasher.verifyPassword(password, user.salt, user.passwordHash)
            if (!valid) {
                return Result.failure(IllegalStateException("Incorrect password. Please try again."))
            }

            preferences.setLoggedInUserId(user.id)
            Result.success(user.toProfile())
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun logout() {
        preferences.setLoggedInUserId(null)
    }

    private fun UserEntity.toProfile(): UserProfile = UserProfile(
        id = id,
        fullName = fullName,
        email = email,
        organization = organization,
        createdAt = createdAt
    )
}
