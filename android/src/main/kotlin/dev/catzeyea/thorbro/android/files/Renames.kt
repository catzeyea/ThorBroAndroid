package dev.catzeyea.thorbro.android.files

import dev.catzeyea.thorbro.android.L10n
import dev.catzeyea.thorbro.android.R

/**
 * The name check of Rename. The typed name is made FAT-safe ([FileNames.safeName], the same rule as
 * Paste), so the dialog can show what will really be saved. Names that can't be saved at all are
 * refused: empty, `.`/`..`, a `/`, or longer than 255 bytes.
 */
object Renames {
    const val MAX_BYTES = 255

    sealed interface Check {
        /** [name]: what will be saved ([changed]: it differs from what was typed). */
        data class Ok(val name: String, val changed: Boolean) : Check
        data class Invalid(val reason: String) : Check
    }

    fun check(typed: String): Check {
        val trimmed = typed.trim()
        return when {
            trimmed.isEmpty() -> Check.Invalid(L10n.s(R.string.ren_enter))
            trimmed == "." || trimmed == ".." -> Check.Invalid(L10n.s(R.string.ren_invalid))
            '/' in trimmed -> Check.Invalid(L10n.s(R.string.ren_slash))
            else -> {
                val safe = FileNames.safeName(trimmed)
                when {
                    safe.toByteArray(Charsets.UTF_8).size > MAX_BYTES -> Check.Invalid(L10n.s(R.string.ren_too_long))
                    else -> Check.Ok(safe, changed = safe != trimmed)
                }
            }
        }
    }

    /**
     * True if renaming [old] to [new] in one folder clashes with another entry. [exists] answers for
     * the folder (case-insensitive on the Thor). A change of upper/lower case only is no clash.
     */
    fun clashes(old: String, new: String, exists: (String) -> Boolean): Boolean =
        !new.equals(old, ignoreCase = true) && exists(new)
}
