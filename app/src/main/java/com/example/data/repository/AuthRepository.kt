package com.example.data.repository

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import com.example.data.local.SessionPreferences
import com.example.data.local.UserDao
import com.example.data.local.UserEntity
import com.example.domain.model.UserProfile
import com.example.domain.util.PasswordHasher
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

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
                salt = salt,
                photoPath = null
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

    suspend fun updateProfile(
        userId: Long,
        fullName: String,
        organization: String
    ): Result<UserProfile> {
        return try {
            val cleanName = fullName.trim()
            val cleanOrg = organization.trim().ifBlank { "Independent Counsel" }
            require(cleanName.length >= 2) { "Full name must be at least 2 characters." }
            userDao.updateProfile(userId, cleanName, cleanOrg)
            val updated = userDao.getUserById(userId)
                ?: return Result.failure(IllegalStateException("Account record not found."))
            Result.success(updated.toProfile())
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * Copies a picked gallery photo into per-account private storage (`filesDir/avatars/user_<id>_<ts>.jpg`)
     * so URI permissions never expire and accounts never share profile images.
     */
    suspend fun updateProfilePhoto(
        context: Context,
        userId: Long,
        sourceUri: Uri
    ): Result<UserProfile> = withContext(Dispatchers.IO) {
        try {
            val user = userDao.getUserById(userId)
                ?: return@withContext Result.failure(IllegalStateException("Account record not found."))

            val avatarDir = File(context.filesDir, "avatars").apply { mkdirs() }
            // Delete any prior photo belonging to this user
            user.photoPath?.let { oldPath ->
                runCatching { File(oldPath).delete() }
            }

            val destFile = File(avatarDir, "user_${userId}_${System.currentTimeMillis()}.jpg")
            val decoded = context.contentResolver.openInputStream(sourceUri)?.use { input ->
                BitmapFactory.decodeStream(input)
            } ?: return@withContext Result.failure(IllegalStateException("Could not read selected image."))

            val maxDim = 512
            val scale = minOf(1f, maxDim.toFloat() / maxOf(decoded.width, decoded.height).coerceAtLeast(1))
            val finalBitmap = if (scale < 1f) {
                Bitmap.createScaledBitmap(
                    decoded,
                    (decoded.width * scale).toInt().coerceAtLeast(1),
                    (decoded.height * scale).toInt().coerceAtLeast(1),
                    true
                ).also { if (it != decoded) decoded.recycle() }
            } else {
                decoded
            }

            FileOutputStream(destFile).use { out ->
                finalBitmap.compress(Bitmap.CompressFormat.JPEG, 88, out)
            }
            finalBitmap.recycle()

            userDao.updatePhotoPath(userId, destFile.absolutePath)
            val updated = userDao.getUserById(userId)
                ?: return@withContext Result.failure(IllegalStateException("Account record not found."))
            Result.success(updated.toProfile())
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun removeProfilePhoto(userId: Long): Result<UserProfile> = withContext(Dispatchers.IO) {
        try {
            val user = userDao.getUserById(userId)
                ?: return@withContext Result.failure(IllegalStateException("Account record not found."))
            user.photoPath?.let { path ->
                runCatching { File(path).delete() }
            }
            userDao.updatePhotoPath(userId, null)
            val updated = userDao.getUserById(userId)
                ?: return@withContext Result.failure(IllegalStateException("Account record not found."))
            Result.success(updated.toProfile())
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun changePassword(
        userId: Long,
        currentPassword: String,
        newPassword: String
    ): Result<Unit> {
        return try {
            require(currentPassword.isNotBlank()) { "Please enter your current password." }
            require(newPassword.length >= 6) { "New password must be at least 6 characters long." }
            val user = userDao.getUserById(userId)
                ?: return Result.failure(IllegalStateException("Account record not found."))

            val valid = PasswordHasher.verifyPassword(currentPassword, user.salt, user.passwordHash)
            if (!valid) {
                return Result.failure(IllegalStateException("Current password is incorrect."))
            }

            val newSalt = PasswordHasher.generateSalt()
            val newHash = PasswordHasher.hashPassword(newPassword, newSalt)
            userDao.updatePassword(userId, newHash, newSalt)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun deleteAccount(userId: Long, password: String): Result<Unit> {
        return try {
            require(password.isNotBlank()) { "Please confirm your password to delete your account." }
            val user = userDao.getUserById(userId)
                ?: return Result.failure(IllegalStateException("Account record not found."))

            val valid = PasswordHasher.verifyPassword(password, user.salt, user.passwordHash)
            if (!valid) {
                return Result.failure(IllegalStateException("Password verification failed. Account was not deleted."))
            }

            user.photoPath?.let { path ->
                runCatching { File(path).delete() }
            }
            userDao.deleteUserById(userId)
            preferences.setLoggedInUserId(null)
            Result.success(Unit)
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
        createdAt = createdAt,
        photoPath = photoPath
    )
}
