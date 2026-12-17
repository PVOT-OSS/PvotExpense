// SPDX-FileCopyrightText: 2026 Saalim Quadri <danascape@gmail.com>
// SPDX-License-Identifier: Apache-2.0

package org.prauga.expense.quality

import com.lemonappdev.konsist.api.Konsist
import com.lemonappdev.konsist.api.verify.assertFalse
import com.lemonappdev.konsist.api.verify.assertTrue
import org.junit.Test

/** The code rules that the compiler and Lint don't check. */
class HouseRulesTest {
    private val scope =
        Konsist.scopeFromProject().slice {
            !it.projectPath.removePrefix("/").startsWith("PvotLib/")
        }

    /** Types are imported, never written out as `org.example.Type` in code. */
    @Test
    fun codeNeverSpellsOutAFullyQualifiedName() {
        scope.files.assertFalse { file ->
            file.text
                .lineSequence()
                .filterNot { it.startsWith("package ") || it.startsWith("import ") }
                .map(::code)
                .any(QUALIFIED::containsMatchIn)
        }
    }

    /** Payment texts and amounts must not reach logcat. */
    @Test
    fun codeNeverLogsThroughAndroidLog() {
        scope.files.assertFalse { file -> file.hasImport { it.name == "android.util.Log" } }
    }

    @Test
    fun viewModelsAreNamedSo() {
        scope
            .classes()
            .filter { cls -> cls.parents().any { it.name == VIEW_MODEL } }
            .assertTrue { it.name.endsWith(VIEW_MODEL) }
    }

    /** The model, ledger maths and parsers stay plain Kotlin, testable on the JVM. */
    @Test
    fun pureModulesStayFreeOfAndroid() {
        scope.files
            .filter { file ->
                PURE_MODULES.any { file.projectPath.removePrefix("/").startsWith(it) }
            }
            .assertFalse { file ->
                file.hasImport { it.name.startsWith("android.") } ||
                    file.hasImport {
                        it.name.startsWith("androidx.") && !it.name.startsWith("androidx.room.")
                    }
            }
    }

    /** The UI reads the ledger through AppViewModel, never the database or DAO. */
    @Test
    fun uiNeverTalksToTheDatabase() {
        scope.files
            .filter { it.packagee?.name?.split('.')?.contains("ui") == true }
            .assertFalse { file ->
                file.hasImport {
                    it.name.startsWith("androidx.room.") ||
                        it.name.startsWith("net.zetetic.") ||
                        it.name == "org.prauga.expense.core.data.LedgerDao" ||
                        it.name == "org.prauga.expense.core.data.LedgerDatabase"
                }
            }
    }

    private companion object {
        const val VIEW_MODEL = "ViewModel"
        val PURE_MODULES = listOf("core/model/", "core/ledger/", "core/capture/")

        /** A package path then a capitalised type, as in `org.prauga.expense.Foo`. */
        val QUALIFIED =
            Regex(
                """\b(?:org|com|android|androidx|java|javax|kotlinx|dagger)""" +
                    """(?:\.[a-z][a-z0-9_]*)+\.[A-Z]"""
            )

        /** [line] without string literals and comments, which may name types freely. */
        fun code(line: String): String =
            line.replace(Regex(""""(?:[^"\\]|\\.)*""""), "\"\"").substringBefore("//").let {
                val start = it.trimStart()
                if (start.startsWith("*") || start.startsWith("/*")) "" else it
            }
    }
}
