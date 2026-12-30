package com.ptut.expense.importer

import com.ptut.expense.domain.ImportFailureKind
import com.ptut.expense.platform.photos.SlipCandidate

/**
 * A slip source that cannot scan throws this, so the journal keeps the [kind] beside the sentence.
 * Any other throwable journals as [ImportFailureKind.Other].
 */
open class ScanStopped(val kind: ImportFailureKind, message: String) : IllegalStateException(message)

/** One place could not be scanned and the others could: the run reads [found], and still fails for [because]. */
class PartlyScanned(val found: List<SlipCandidate>, because: Throwable) :
    ScanStopped((because as? ScanStopped)?.kind ?: ImportFailureKind.Other, because.message ?: because::class.simpleName.orEmpty())
