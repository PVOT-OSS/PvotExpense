// SPDX-FileCopyrightText: 2026 Saalim Quadri <danascape@gmail.com>
// SPDX-License-Identifier: Apache-2.0

package org.prauga.expense.backup

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import androidx.core.net.toUri
import java.io.FileNotFoundException
import java.io.IOException
import java.nio.BufferUnderflowException
import java.security.GeneralSecurityException
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import org.prauga.expense.R
import org.prauga.expense.core.data.BackupCrypto
import org.prauga.expense.core.data.Csv
import org.prauga.expense.core.data.LedgerRepository
import org.prauga.expense.core.data.SettingsStore
import org.prauga.expense.core.data.Snapshot
import org.prauga.expense.core.data.WrongPassphraseException
import org.prauga.expense.ui.Message

/** Encrypted backups into a folder the user picked (any storage provider), plus CSV in and out. */
class Backups(
    private val context: Context,
    private val repository: LedgerRepository,
    private val settings: SettingsStore,
) {
    private val resolver = context.contentResolver

    suspend fun backUp(): Result<Unit> =
        withContext(Dispatchers.IO) {
            storageResult {
                val s = settings.now()
                val tree =
                    s.backupUri?.toUri() ?: error(context.getString(R.string.backup_needs_setup))
                val passphrase =
                    settings.passphrase() ?: error(context.getString(R.string.backup_needs_setup))
                val bytes = BackupCrypto.encrypt(repository.snapshot().toJson(), passphrase)
                passphrase.fill(' ')
                val parent =
                    DocumentsContract.buildDocumentUriUsingTree(
                        tree,
                        DocumentsContract.getTreeDocumentId(tree),
                    )
                val name =
                    "ledger-" +
                        LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd-HHmm")) +
                        ".ledger"
                val doc =
                    DocumentsContract.createDocument(
                        resolver,
                        parent,
                        "application/octet-stream",
                        name,
                    ) ?: error("createDocument")
                write(doc, bytes)
                prune(tree)
                settings.setLastBackupAt(System.currentTimeMillis())
                Unit
            }
        }

    /** Keeps the newest ten backups. */
    private fun prune(tree: Uri) {
        val children =
            DocumentsContract.buildChildDocumentsUriUsingTree(
                tree,
                DocumentsContract.getTreeDocumentId(tree),
            )
        val found = mutableListOf<Pair<String, String>>()
        resolver
            .query(
                children,
                arrayOf(
                    DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                    DocumentsContract.Document.COLUMN_DISPLAY_NAME,
                ),
                null,
                null,
                null,
            )
            ?.use { c -> while (c.moveToNext()) found += c.getString(0) to c.getString(1) }
        found
            .filter { it.second.startsWith("ledger-") && it.second.endsWith(".ledger") }
            .sortedByDescending { it.second }
            .drop(KEPT_BACKUPS)
            .forEach {
                try {
                    DocumentsContract.deleteDocument(
                        resolver,
                        DocumentsContract.buildDocumentUriUsingTree(tree, it.first),
                    )
                } catch (_: FileNotFoundException) {
                    // Already gone, which is all pruning wants.
                }
            }
    }

    suspend fun restore(uri: String, passphrase: CharArray): Message =
        withContext(Dispatchers.IO) {
            try {
                storageResult {
                    val bytes = read(uri.toUri())
                    repository.replaceAll(
                        Snapshot.fromJson(BackupCrypto.decrypt(bytes, passphrase))
                    )
                    Message(R.string.restore_done)
                }
                    .getOrElse { Message(R.string.restore_failed, listOf(it.message.orEmpty())) }
            } catch (_: WrongPassphraseException) {
                Message(R.string.restore_wrong_passphrase)
            } finally {
                passphrase.fill(' ')
            }
        }

    suspend fun exportCsv(uri: String): Message =
        withContext(Dispatchers.IO) {
            storageResult {
                val d = repository.data.first()
                val text =
                    Csv.export(d.transactions, d.accounts, d.categories, ZoneId.systemDefault())
                write(uri.toUri(), text.toByteArray())
                Message(R.string.exported)
            }
                .getOrElse { Message(R.string.export_failed, listOf(it.message.orEmpty())) }
        }

    suspend fun importCsv(uri: String): Message =
        withContext(Dispatchers.IO) {
            storageResult {
                val rows = Csv.parse(read(uri.toUri()).decodeToString())
                if (rows.isEmpty()) Message(R.string.import_nothing)
                else {
                    val n =
                        repository.import(
                            rows,
                            settings.now().baseCurrency,
                            ZoneId.systemDefault(),
                        )
                    Message(R.plurals.imported, listOf(n), count = n)
                }
            }
                .getOrElse { Message(R.string.import_failed, listOf(it.message.orEmpty())) }
        }

    private fun read(uri: Uri): ByteArray =
        resolver.openInputStream(uri)?.use { it.readBytes() } ?: throw FileNotFoundException("$uri")

    private fun write(uri: Uri, bytes: ByteArray) {
        resolver.openOutputStream(uri, "wt")?.use { it.write(bytes) }
            ?: throw FileNotFoundException("$uri")
    }

    private companion object {
        const val KEPT_BACKUPS = 10
    }
}

/**
 * Runs [block], turning the failures a storage provider or a damaged file can cause into a result.
 */
private inline fun <T> storageResult(block: () -> T): Result<T> =
    try {
        Result.success(block())
    } catch (e: CancellationException) {
        throw e
    } catch (e: IOException) {
        Result.failure(e)
    } catch (e: GeneralSecurityException) {
        Result.failure(e)
    } catch (e: SecurityException) {
        Result.failure(e)
    } catch (e: IllegalArgumentException) {
        Result.failure(e)
    } catch (e: IllegalStateException) {
        Result.failure(e)
    } catch (e: BufferUnderflowException) {
        Result.failure(e)
    }
